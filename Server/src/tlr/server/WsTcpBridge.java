package tlr.server;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Unified front-door multiplexer on 127.0.0.1:7552 for Cloudflare Tunnel (cloudflared):
 *  - WebSocket Upgrade requests (/ws) -> RFC 6455 binary frames <-> raw KryoNet TCP (127.0.0.1:7550)
 *  - Standard HTTP requests (/res/*, /update-version/*, /resources/*, /api/*) -> HTTP server (127.0.0.1:7551)
 */
public final class WsTcpBridge {
    public static final int MAX_TOTAL_CONNECTIONS = 1500;
    public static final int MAX_CONNECTIONS_PER_IP = 32;
    public static final int MAX_WS_FRAME_BYTES = 65536;

    private static final String WS_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11";
    private static final String REJECTED_MARKER = "__REJECTED__";
    private static final Map<Integer, String> LOCAL_PORT_TO_PUBLIC_HTTPS = new ConcurrentHashMap<>();
    private static final Map<Integer, String> LOCAL_PORT_TO_REAL_IP = new ConcurrentHashMap<>();
    private static final AtomicInteger activeTotal = new AtomicInteger(0);
    private static final ConcurrentHashMap<String, AtomicInteger> activePerIp = new ConcurrentHashMap<>();
    private static volatile boolean started = false;

    private WsTcpBridge() {}

    public static String getPublicHttpsForRemotePort(int localClientPort) {
        return LOCAL_PORT_TO_PUBLIC_HTTPS.get(localClientPort);
    }

    public static String getRealClientIpForRemotePort(int localClientPort) {
        return LOCAL_PORT_TO_REAL_IP.get(localClientPort);
    }

    public static String parseRealIpFromHeaders(String headerStr, String remoteIp) {
        String fallback = cleanIpValue(remoteIp);
        if (fallback.isEmpty()) fallback = "unknown";
        if (headerStr == null || headerStr.isEmpty()) return fallback;
        String cfIp = null, xffIp = null;
        for (String rawLine : headerStr.split("\r?\n")) {
            int colon = rawLine.indexOf(':');
            if (colon <= 0) continue;
            String k = rawLine.substring(0, colon).trim().toLowerCase(Locale.ROOT);
            String v = rawLine.substring(colon + 1).trim();
            if ("cf-connecting-ip".equals(k) && cfIp == null) {
                String c = cleanIpValue(v);
                if (!c.isEmpty()) cfIp = c;
            } else if ("x-forwarded-for".equals(k) && xffIp == null) {
                String c = cleanIpValue(v);
                if (!c.isEmpty()) xffIp = c;
            }
        }
        return cfIp != null ? cfIp : (xffIp != null ? xffIp : fallback);
    }

    static byte[] injectProxiedIpHeader(byte[] headerBytes, String realIp) {
        return buildForwardedHeaders(headerBytes, realIp, true);
    }

    private static byte[] buildForwardedHeaders(byte[] headerBytes, String realIp, boolean keepClientProxyHeaders) {
        if (headerBytes == null || headerBytes.length == 0) return new byte[0];
        String safeIp = cleanIpValue(realIp);
        if (safeIp.isEmpty()) safeIp = "unknown";
        String raw = new String(headerBytes, StandardCharsets.ISO_8859_1);
        int endIdx = raw.indexOf("\r\n\r\n");
        String[] lines = (endIdx >= 0 ? raw.substring(0, endIdx) : raw).split("\r?\n", -1);
        StringBuilder sb = new StringBuilder(headerBytes.length + 64);
        for (int i = 0; i < lines.length; i++) {
            String line = stripCrLf(lines[i]);
            if (i == 0) {
                sb.append(line);
                continue;
            }
            if (line.isEmpty()) continue;
            int colon = line.indexOf(':');
            if (colon > 0) {
                String key = line.substring(0, colon).trim().toLowerCase(Locale.ROOT);
                if ("x-tlr-proxied-ip".equals(key) || "connection".equals(key) || "keep-alive".equals(key)) continue;
                if (!keepClientProxyHeaders && ("cf-connecting-ip".equals(key) || "x-forwarded-for".equals(key)
                        || "x-real-ip".equals(key) || "forwarded".equals(key))) continue;
            }
            sb.append("\r\n").append(line);
        }
        sb.append("\r\nConnection: close\r\nX-Tlr-Proxied-Ip: ").append(safeIp).append("\r\n\r\n");
        return sb.toString().getBytes(StandardCharsets.ISO_8859_1);
    }

    private static String stripCrLf(String s) {
        if (s == null || s.isEmpty()) return "";
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != '\r' && c != '\n') out.append(c);
        }
        return out.toString();
    }

    private static String cleanIpValue(String raw) {
        if (raw == null) return "";
        int comma = raw.indexOf(',');
        String part = (comma >= 0 ? raw.substring(0, comma) : raw).trim();
        StringBuilder sb = new StringBuilder(Math.min(part.length(), 64));
        for (int i = 0; i < part.length() && sb.length() < 64; i++) {
            char c = part.charAt(i);
            if ((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F') || c == '.' || c == ':') sb.append(c);
        }
        return sb.toString();
    }

    public static synchronized void start(final int bridgePort, final int kryoTcpPort, final int httpPort) {
        if (started) return;
        started = true;
        Thread acceptThread = new Thread(() -> {
            String bindHost = System.getProperty("tlr.wsBindHost", "0.0.0.0");
            try (ServerSocket serverSocket = new ServerSocket(bridgePort, 128, InetAddress.getByName(bindHost))) {
                System.out.println("[TLR WsTcpBridge] Listening on " + bindHost + ":" + bridgePort + " (WebSocket /ws -> :" + kryoTcpPort + ", HTTP -> :" + httpPort + ")");
                while (true) {
                    final Socket clientSock = serverSocket.accept();
                    final String preTrackedIp = tryAcquireAcceptSlot(clientSock);
                    if (preTrackedIp == REJECTED_MARKER) { closeQuietly(clientSock); continue; }
                    Thread worker = new Thread(() -> handleIncoming(clientSock, kryoTcpPort, httpPort, preTrackedIp), "TLR-WsBridgeConn");
                    worker.setDaemon(true);
                    try { worker.start(); } catch (Throwable t) {
                        releasePerIpSlot(preTrackedIp); activeTotal.decrementAndGet(); closeQuietly(clientSock);
                    }
                }
            } catch (Exception e) {
                System.err.println("[TLR WsTcpBridge] Listener error: " + e);
            }
        }, "TLR-WsTcpBridge");
        acceptThread.setDaemon(true);
        acceptThread.start();
    }

    private static String tryAcquireAcceptSlot(Socket sock) {
        if (activeTotal.incrementAndGet() > MAX_TOTAL_CONNECTIONS) { activeTotal.decrementAndGet(); return REJECTED_MARKER; }
        InetAddress addr = sock.getInetAddress();
        if (addr != null && !addr.isLoopbackAddress()) {
            String remoteIp = cleanIpValue(addr.getHostAddress());
            if (remoteIp.isEmpty()) remoteIp = "unknown";
            if (!acquirePerIpSlot(remoteIp)) { activeTotal.decrementAndGet(); return REJECTED_MARKER; }
            return remoteIp;
        }
        return null;
    }

    private static boolean acquirePerIpSlot(String ip) {
        final int[] countHolder = new int[1];
        activePerIp.compute(ip, (k, v) -> {
            if (v == null) v = new AtomicInteger(0);
            int cur = v.incrementAndGet();
            countHolder[0] = cur;
            return cur > MAX_CONNECTIONS_PER_IP ? (v.decrementAndGet() <= 0 ? null : v) : v;
        });
        return countHolder[0] <= MAX_CONNECTIONS_PER_IP;
    }

    private static void releasePerIpSlot(String ip) {
        if (ip != null) activePerIp.computeIfPresent(ip, (k, v) -> v.decrementAndGet() <= 0 ? null : v);
    }

    private static void closeQuietly(Socket s) {
        if (s != null) { try { s.close(); } catch (Exception ignored) {} }
    }

    private static void handleIncoming(Socket extSock, int kryoTcpPort, int httpPort, String preTrackedIp) {
        String trackedIp = preTrackedIp;
        try {
            extSock.setTcpNoDelay(true);
            extSock.setSoTimeout(10_000);
            BufferedInputStream extIn = new BufferedInputStream(extSock.getInputStream(), 32768);
            OutputStream extOut = extSock.getOutputStream();
            byte[] headerBytes = readHttpHeaderBytes(extIn, 8192);
            if (headerBytes == null || headerBytes.length == 0) return;

            String headerStr = new String(headerBytes, StandardCharsets.ISO_8859_1);
            boolean fromLoopback = extSock.getInetAddress() != null && extSock.getInetAddress().isLoopbackAddress();
            String remoteIp = extSock.getInetAddress() != null ? extSock.getInetAddress().getHostAddress() : "unknown";
            String realIp = fromLoopback ? parseRealIpFromHeaders(headerStr, remoteIp) : cleanIpValue(remoteIp);
            if (realIp.isEmpty()) realIp = "unknown";

            if (trackedIp == null) {
                if (!acquirePerIpSlot(realIp)) return;
                trackedIp = realIp;
            }
            if (headerStr.toLowerCase(Locale.ROOT).contains("upgrade: websocket")) {
                handleWebSocketUpgrade(extSock, extIn, extOut, headerStr, realIp, kryoTcpPort);
            } else {
                handlePlainHttpForward(extSock, extIn, extOut, headerBytes, realIp, fromLoopback, httpPort);
            }
        } catch (Throwable ignored) {
        } finally {
            releasePerIpSlot(trackedIp);
            activeTotal.decrementAndGet();
            closeQuietly(extSock);
        }
    }

    private static byte[] readHttpHeaderBytes(InputStream in, int maxBytes) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream(512);
        int state = 0;
        while (bos.size() < maxBytes) {
            int b = in.read();
            if (b == -1) return bos.size() == 0 ? null : bos.toByteArray();
            bos.write(b);
            if (state == 0 && b == '\r') state = 1;
            else if (state == 1 && b == '\n') state = 2;
            else if (state == 2 && b == '\r') state = 3;
            else if (state == 3 && b == '\n') return bos.toByteArray();
            else state = (b == '\r') ? 1 : 0;
        }
        throw new IOException("HTTP header too large");
    }

    private static void handlePlainHttpForward(Socket extSock, InputStream extIn, OutputStream extOut,
                                               byte[] headerBytes, String realIp, boolean fromLoopback, int httpPort) {
        Socket httpSock = null;
        try {
            extSock.setSoTimeout(15_000);
            httpSock = new Socket();
            httpSock.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(), httpPort), 10_000);
            httpSock.setTcpNoDelay(true);
            httpSock.setSoTimeout(15_000);
            final Socket finalHttpSock = httpSock;
            final OutputStream httpOut = httpSock.getOutputStream();
            final InputStream httpIn = httpSock.getInputStream();
            httpOut.write(buildForwardedHeaders(headerBytes, realIp, fromLoopback));
            httpOut.flush();

            Thread upPipe = new Thread(() -> {
                byte[] buf = new byte[16384];
                try {
                    int n;
                    while ((n = extIn.read(buf)) != -1) { httpOut.write(buf, 0, n); httpOut.flush(); }
                } catch (Exception ignored) {
                } finally { try { finalHttpSock.shutdownOutput(); } catch (Exception ignored) {} }
            }, "TLR-HttpUp");
            upPipe.setDaemon(true);
            upPipe.start();

            byte[] buf = new byte[32768];
            int n;
            while ((n = httpIn.read(buf)) != -1) { extOut.write(buf, 0, n); extOut.flush(); }
        } catch (Exception ignored) {
        } finally {
            closeQuietly(httpSock);
            closeQuietly(extSock);
        }
    }

    private static void handleWebSocketUpgrade(Socket extSock, InputStream extIn, final OutputStream extOut,
                                               String headerStr, String realIp, int kryoTcpPort) throws Exception {
        String wsKey = null, hostHeader = null, protoHeader = "https";
        for (String rawLine : headerStr.split("\r\n")) {
            int colon = rawLine.indexOf(':');
            if (colon <= 0) continue;
            String k = rawLine.substring(0, colon).trim().toLowerCase(Locale.ROOT);
            String v = rawLine.substring(colon + 1).trim();
            if ("sec-websocket-key".equals(k)) wsKey = v;
            else if ("host".equals(k)) hostHeader = v;
            else if ("x-forwarded-proto".equals(k) && !v.isEmpty()) protoHeader = v.split(",")[0].trim();
        }
        if (wsKey == null || wsKey.isEmpty()) return;

        String accept = Base64.getEncoder().encodeToString(
            MessageDigest.getInstance("SHA-1").digest((wsKey + WS_GUID).getBytes(StandardCharsets.US_ASCII)));
        String resp = "HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: " + accept + "\r\n\r\n";
        synchronized (extOut) { extOut.write(resp.getBytes(StandardCharsets.US_ASCII)); extOut.flush(); }
        extSock.setSoTimeout(120_000);

        final Socket kryoSock = new Socket();
        kryoSock.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0));
        kryoSock.setTcpNoDelay(true);
        final int localPortKey = kryoSock.getLocalPort();
        final AtomicBoolean cleaned = new AtomicBoolean(false);
        final Runnable cleanupLocalMaps = () -> {
            if (cleaned.compareAndSet(false, true)) {
                LOCAL_PORT_TO_PUBLIC_HTTPS.remove(localPortKey);
                LOCAL_PORT_TO_REAL_IP.remove(localPortKey);
            }
        };
        LOCAL_PORT_TO_REAL_IP.put(localPortKey, realIp);
        if (hostHeader != null && !hostHeader.isEmpty() && !hostHeader.startsWith("127.0.0.1") && !hostHeader.startsWith("localhost")) {
            LOCAL_PORT_TO_PUBLIC_HTTPS.put(localPortKey, protoHeader + "://" + hostHeader);
        }
        try {
            kryoSock.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(), kryoTcpPort), 10_000);
        } catch (IOException e) {
            cleanupLocalMaps.run();
            closeQuietly(kryoSock);
            throw e;
        }

        final InputStream kryoIn = kryoSock.getInputStream();
        final OutputStream kryoOut = kryoSock.getOutputStream();
        Thread tcpToWs = new Thread(() -> {
            byte[] buf = new byte[16384];
            try {
                int n;
                while ((n = kryoIn.read(buf)) != -1) writeServerWsFrame(extOut, 0x2, buf, 0, n);
            } catch (Exception ignored) {
            } finally {
                cleanupLocalMaps.run();
                closeQuietly(kryoSock);
                closeQuietly(extSock);
            }
        }, "TLR-TcpToWs");
        tcpToWs.setDaemon(true);
        tcpToWs.start();

        DataInputStream wsDataIn = new DataInputStream(extIn);
        byte[] mask = new byte[4];
        try {
            while (true) {
                int b0 = wsDataIn.read();
                if (b0 == -1) break;
                int b1 = wsDataIn.read();
                if (b1 == -1) break;
                int opcode = b0 & 0x0F;
                boolean isMasked = (b1 & 0x80) != 0;
                long payloadLen = b1 & 0x7F;
                if (payloadLen == 126) payloadLen = wsDataIn.readUnsignedShort();
                else if (payloadLen == 127) payloadLen = wsDataIn.readLong();
                if (payloadLen < 0 || payloadLen > MAX_WS_FRAME_BYTES) throw new IOException("Invalid WS frame length: " + payloadLen);
                if (isMasked) wsDataIn.readFully(mask);
                byte[] payload = new byte[(int) payloadLen];
                if (payloadLen > 0) {
                    wsDataIn.readFully(payload);
                    if (isMasked) for (int i = 0; i < payload.length; i++) payload[i] ^= mask[i & 3];
                }
                if (opcode == 0x2 || opcode == 0x0 || opcode == 0x1) {
                    if (payload.length > 0) { kryoOut.write(payload); kryoOut.flush(); }
                } else if (opcode == 0x9) writeServerWsFrame(extOut, 0xA, payload, 0, payload.length);
                else if (opcode == 0x8) break;
            }
        } catch (EOFException ignored) {
        } finally {
            cleanupLocalMaps.run();
            closeQuietly(kryoSock);
            closeQuietly(extSock);
        }
    }

    private static void writeServerWsFrame(OutputStream out, int opcode, byte[] data, int off, int len) throws IOException {
        synchronized (out) {
            out.write(0x80 | (opcode & 0x0F));
            if (len < 126) out.write(len);
            else if (len <= 65535) { out.write(126); out.write((len >>> 8) & 0xFF); out.write(len & 0xFF); }
            else {
                out.write(127);
                for (int shift = 56; shift >= 0; shift -= 8) out.write((int) (((long) len >>> shift) & 0xFF));
            }
            if (len > 0) out.write(data, off, len);
            out.flush();
        }
    }
}
