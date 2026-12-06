package tlr.server;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Unified front-door multiplexer on 127.0.0.1:7552 for Cloudflare Tunnel (cloudflared):
 *  - WebSocket Upgrade requests (/ws) -> RFC 6455 binary frames <-> raw KryoNet TCP (127.0.0.1:7550)
 *  - Standard HTTP requests (/res/*, /update-version/*, /resources/*, /api/*) -> HTTP server (127.0.0.1:7551)
 */
public final class WsTcpBridge {
    private static final String WS_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11";
    private static final Map<Integer, String> LOCAL_PORT_TO_PUBLIC_HTTPS = new ConcurrentHashMap<>();
    private static volatile boolean started = false;

    private WsTcpBridge() {
    }

    public static String getPublicHttpsForRemotePort(int localClientPort) {
        return LOCAL_PORT_TO_PUBLIC_HTTPS.get(localClientPort);
    }

    public static synchronized void start(final int bridgePort, final int kryoTcpPort, final int httpPort) {
        if (started) {
            return;
        }
        started = true;
        Thread acceptThread = new Thread(() -> {
            String bindHost = System.getProperty("tlr.wsBindHost", "0.0.0.0");
            try (ServerSocket serverSocket = new ServerSocket(bridgePort, 128, InetAddress.getByName(bindHost))) {
                System.out.println("[TLR WsTcpBridge] Listening on " + bindHost + ":" + bridgePort + " (WebSocket /ws -> :" + kryoTcpPort + ", HTTP -> :" + httpPort + ")");
                while (true) {
                    final Socket clientSock = serverSocket.accept();
                    Thread worker = new Thread(() -> handleIncoming(clientSock, kryoTcpPort, httpPort), "TLR-WsBridgeConn");
                    worker.setDaemon(true);
                    worker.start();
                }
            } catch (Exception e) {
                System.err.println("[TLR WsTcpBridge] Listener error: " + e);
            }
        }, "TLR-WsTcpBridge");
        acceptThread.setDaemon(true);
        acceptThread.start();
    }

    private static void handleIncoming(Socket extSock, int kryoTcpPort, int httpPort) {
        try {
            extSock.setTcpNoDelay(true);
            extSock.setSoTimeout(0);
            BufferedInputStream extIn = new BufferedInputStream(extSock.getInputStream(), 32768);
            OutputStream extOut = extSock.getOutputStream();

            byte[] headerBytes = readHttpHeaderBytes(extIn, 16384);
            if (headerBytes == null || headerBytes.length == 0) {
                extSock.close();
                return;
            }
            String headerStr = new String(headerBytes, StandardCharsets.ISO_8859_1);
            String lower = headerStr.toLowerCase(Locale.ROOT);

            if (lower.contains("upgrade: websocket")) {
                handleWebSocketUpgrade(extSock, extIn, extOut, headerStr, kryoTcpPort);
            } else {
                handlePlainHttpForward(extSock, extIn, extOut, headerBytes, httpPort);
            }
        } catch (Throwable t) {
            try { extSock.close(); } catch (Exception ignored) {}
        }
    }

    private static byte[] readHttpHeaderBytes(InputStream in, int maxBytes) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream(512);
        int state = 0;
        while (bos.size() < maxBytes) {
            int b = in.read();
            if (b == -1) {
                return bos.size() == 0 ? null : bos.toByteArray();
            }
            bos.write(b);
            if (state == 0 && b == '\r') state = 1;
            else if (state == 1 && b == '\n') state = 2;
            else if (state == 2 && b == '\r') state = 3;
            else if (state == 3 && b == '\n') return bos.toByteArray();
            else state = (b == '\r') ? 1 : 0;
        }
        throw new IOException("HTTP header too large");
    }

    private static void handlePlainHttpForward(Socket extSock, InputStream extIn, OutputStream extOut, byte[] headerBytes, int httpPort) {
        Socket httpSock = null;
        try {
            httpSock = new Socket("127.0.0.1", httpPort);
            httpSock.setTcpNoDelay(true);
            final Socket finalHttpSock = httpSock;
            final OutputStream httpOut = httpSock.getOutputStream();
            final InputStream httpIn = httpSock.getInputStream();

            httpOut.write(headerBytes);
            httpOut.flush();

            Thread upPipe = new Thread(() -> {
                byte[] buf = new byte[16384];
                try {
                    int n;
                    while ((n = extIn.read(buf)) != -1) {
                        httpOut.write(buf, 0, n);
                        httpOut.flush();
                    }
                } catch (Exception ignored) {
                } finally {
                    try { finalHttpSock.shutdownOutput(); } catch (Exception ignored) {}
                }
            }, "TLR-HttpUp");
            upPipe.setDaemon(true);
            upPipe.start();

            byte[] buf = new byte[32768];
            int n;
            while ((n = httpIn.read(buf)) != -1) {
                extOut.write(buf, 0, n);
                extOut.flush();
            }
        } catch (Exception ignored) {
        } finally {
            try { if (httpSock != null) httpSock.close(); } catch (Exception ignored) {}
            try { extSock.close(); } catch (Exception ignored) {}
        }
    }

    private static void handleWebSocketUpgrade(Socket extSock, InputStream extIn, final OutputStream extOut, String headerStr, int kryoTcpPort) throws Exception {
        String wsKey = null;
        String hostHeader = null;
        String protoHeader = "https";
        for (String rawLine : headerStr.split("\r\n")) {
            int colon = rawLine.indexOf(':');
            if (colon <= 0) continue;
            String k = rawLine.substring(0, colon).trim().toLowerCase(Locale.ROOT);
            String v = rawLine.substring(colon + 1).trim();
            if ("sec-websocket-key".equals(k)) {
                wsKey = v;
            } else if ("host".equals(k)) {
                hostHeader = v;
            } else if ("x-forwarded-proto".equals(k) && !v.isEmpty()) {
                protoHeader = v.split(",")[0].trim();
            }
        }
        if (wsKey == null || wsKey.isEmpty()) {
            extSock.close();
            return;
        }
        MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
        String accept = Base64.getEncoder().encodeToString(sha1.digest((wsKey + WS_GUID).getBytes(StandardCharsets.US_ASCII)));
        String resp = "HTTP/1.1 101 Switching Protocols\r\n"
            + "Upgrade: websocket\r\n"
            + "Connection: Upgrade\r\n"
            + "Sec-WebSocket-Accept: " + accept + "\r\n\r\n";
        synchronized (extOut) {
            extOut.write(resp.getBytes(StandardCharsets.US_ASCII));
            extOut.flush();
        }

        final Socket kryoSock = new Socket("127.0.0.1", kryoTcpPort);
        kryoSock.setTcpNoDelay(true);
        final int localPortKey = kryoSock.getLocalPort();
        if (hostHeader != null && !hostHeader.isEmpty() && !hostHeader.startsWith("127.0.0.1") && !hostHeader.startsWith("localhost")) {
            LOCAL_PORT_TO_PUBLIC_HTTPS.put(localPortKey, protoHeader + "://" + hostHeader);
        }

        final InputStream kryoIn = kryoSock.getInputStream();
        final OutputStream kryoOut = kryoSock.getOutputStream();

        // KryoNet TCP -> WebSocket Binary frames (Server -> Client, unmasked)
        Thread tcpToWs = new Thread(() -> {
            byte[] buf = new byte[16384];
            try {
                int n;
                while ((n = kryoIn.read(buf)) != -1) {
                    writeServerWsFrame(extOut, 0x2, buf, 0, n);
                }
            } catch (Exception ignored) {
            } finally {
                LOCAL_PORT_TO_PUBLIC_HTTPS.remove(localPortKey);
                try { kryoSock.close(); } catch (Exception ignored) {}
                try { extSock.close(); } catch (Exception ignored) {}
            }
        }, "TLR-TcpToWs");
        tcpToWs.setDaemon(true);
        tcpToWs.start();

        // WebSocket Binary frames -> KryoNet TCP (Client -> Server, masked)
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
                if (payloadLen == 126) {
                    payloadLen = wsDataIn.readUnsignedShort();
                } else if (payloadLen == 127) {
                    payloadLen = wsDataIn.readLong();
                }
                if (payloadLen < 0 || payloadLen > 4 * 1024 * 1024) {
                    throw new IOException("Invalid WS frame length: " + payloadLen);
                }
                if (isMasked) {
                    wsDataIn.readFully(mask);
                }
                byte[] payload = new byte[(int) payloadLen];
                if (payloadLen > 0) {
                    wsDataIn.readFully(payload);
                    if (isMasked) {
                        for (int i = 0; i < payload.length; i++) {
                            payload[i] ^= mask[i & 3];
                        }
                    }
                }
                if (opcode == 0x2 || opcode == 0x0 || opcode == 0x1) {
                    if (payload.length > 0) {
                        kryoOut.write(payload);
                        kryoOut.flush();
                    }
                } else if (opcode == 0x9) { // Ping -> Pong
                    writeServerWsFrame(extOut, 0xA, payload, 0, payload.length);
                } else if (opcode == 0x8) { // Close
                    break;
                }
            }
        } catch (EOFException ignored) {
        } finally {
            LOCAL_PORT_TO_PUBLIC_HTTPS.remove(localPortKey);
            try { kryoSock.close(); } catch (Exception ignored) {}
            try { extSock.close(); } catch (Exception ignored) {}
        }
    }

    private static void writeServerWsFrame(OutputStream out, int opcode, byte[] data, int off, int len) throws IOException {
        synchronized (out) {
            out.write(0x80 | (opcode & 0x0F));
            if (len < 126) {
                out.write(len);
            } else if (len <= 65535) {
                out.write(126);
                out.write((len >>> 8) & 0xFF);
                out.write(len & 0xFF);
            } else {
                out.write(127);
                long l = len;
                for (int shift = 56; shift >= 0; shift -= 8) {
                    out.write((int) ((l >>> shift) & 0xFF));
                }
            }
            if (len > 0) {
                out.write(data, off, len);
            }
            out.flush();
        }
    }
}
