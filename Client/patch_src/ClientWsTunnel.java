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
import java.security.SecureRandom;
import java.util.Locale;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * Pure Java 8 (0 reflection) local TCP-to-WebSocket (WSS/WS) tunnel for PC & Android:
 * Allows KryoNet to connect seamlessly over Cloudflare Tunnel (https://*.trycloudflare.com or custom domain).
 */
public final class ClientWsTunnel {
    private static final char[] B64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/".toCharArray();
    private static final SecureRandom RNG = new SecureRandom();

    private static ServerSocket localServer;
    private static int localPort = -1;
    private static volatile String targetHost = "";
    private static volatile int targetPort = 443;
    private static volatile boolean targetTls = true;
    private static volatile String targetPath = "/ws";
    private static volatile Socket activeLocalSock;
    private static volatile Socket activeRemoteSock;

    private ClientWsTunnel() {
    }

    public static void closeActiveBridgeSockets() {
        Socket ls = activeLocalSock;
        Socket rs = activeRemoteSock;
        activeLocalSock = null;
        activeRemoteSock = null;
        try { if (rs != null) rs.close(); } catch (Exception ignored) {}
        try { if (ls != null) ls.close(); } catch (Exception ignored) {}
    }

    public static boolean isWebSocketEndpoint(String raw) {
        if (raw == null) {
            return false;
        }
        String s = raw.trim().toLowerCase(Locale.ROOT);
        if (s.isEmpty()) {
            return false;
        }
        return s.startsWith("https://")
            || s.startsWith("wss://")
            || s.startsWith("ws://")
            || s.startsWith("http://")
            || s.contains("trycloudflare.com")
            || s.contains("cfargotunnel.com")
            || s.contains("ngrok-free.")
            || s.contains("ngrok.app")
            || s.contains("ngrok.dev")
            || s.endsWith("/ws");
    }

    public static ParsedWs parseEndpoint(String raw) {
        String s = raw == null ? "" : raw.trim();
        boolean tls = true;
        if (s.regionMatches(true, 0, "wss://", 0, 6)) {
            tls = true;
            s = s.substring(6);
        } else if (s.regionMatches(true, 0, "https://", 0, 8)) {
            tls = true;
            s = s.substring(8);
        } else if (s.regionMatches(true, 0, "ws://", 0, 5)) {
            tls = false;
            s = s.substring(5);
        } else if (s.regionMatches(true, 0, "http://", 0, 7)) {
            tls = false;
            s = s.substring(7);
        }
        int slash = s.indexOf('/');
        String hostPort = slash >= 0 ? s.substring(0, slash) : s;
        String path = slash >= 0 ? s.substring(slash) : "/ws";
        if (path.isEmpty() || "/".equals(path)) {
            path = "/ws";
        }
        String host = hostPort;
        int port = tls ? 443 : 80;
        int colon = hostPort.lastIndexOf(':');
        if (colon > 0 && colon < hostPort.length() - 1) {
            try {
                port = Integer.parseInt(hostPort.substring(colon + 1).trim());
                host = hostPort.substring(0, colon).trim();
            } catch (NumberFormatException ignored) {}
        }
        return new ParsedWs(host, port, tls, path);
    }

    public static String getHttpsResourceBase(String raw) {
        ParsedWs p = parseEndpoint(raw);
        String scheme = p.tls ? "https://" : "http://";
        boolean defaultPort = (p.tls && p.port == 443) || (!p.tls && p.port == 80);
        return defaultPort ? (scheme + p.host) : (scheme + p.host + ":" + p.port);
    }

    public static synchronized int ensureLocalPortFor(String rawEndpoint) {
        ParsedWs p = parseEndpoint(rawEndpoint);
        boolean endpointChanged = !p.host.equalsIgnoreCase(targetHost)
            || p.port != targetPort
            || p.tls != targetTls
            || !p.path.equals(targetPath);
        targetHost = p.host;
        targetPort = p.port;
        targetTls = p.tls;
        targetPath = p.path;
        if (endpointChanged) {
            closeActiveBridgeSockets();
        }

        if (localServer == null || localServer.isClosed()) {
            try {
                localServer = new ServerSocket(0, 32, InetAddress.getByName("127.0.0.1"));
                localPort = localServer.getLocalPort();
                final ServerSocket srv = localServer;
                Thread acceptThread = new Thread(new Runnable() {
                    @Override
                    public void run() {
                        while (!srv.isClosed()) {
                            try {
                                final Socket localSock = srv.accept();
                                Thread worker = new Thread(new Runnable() {
                                    @Override
                                    public void run() {
                                        bridgeSingleConnection(localSock, targetHost, targetPort, targetTls, targetPath);
                                    }
                                }, "TLR-ClientWsConn");
                                worker.setDaemon(true);
                                worker.start();
                            } catch (Exception e) {
                                if (srv.isClosed()) break;
                            }
                        }
                    }
                }, "TLR-ClientWsAccept");
                acceptThread.setDaemon(true);
                acceptThread.start();
            } catch (IOException e) {
                throw new RuntimeException("Failed to open local WS bridge socket", e);
            }
        }
        return localPort;
    }

    private static void bridgeSingleConnection(final Socket localSock, String host, int port, boolean tls, String path) {
        Socket remoteSock = null;
        try {
            localSock.setTcpNoDelay(true);
            if (tls) {
                SSLSocket ssl = (SSLSocket) SSLSocketFactory.getDefault().createSocket(host, port);
                ssl.setTcpNoDelay(true);
                ssl.startHandshake();
                remoteSock = ssl;
            } else {
                remoteSock = new Socket(host, port);
                remoteSock.setTcpNoDelay(true);
            }

            final Socket finalRemote = remoteSock;
            activeLocalSock = localSock;
            activeRemoteSock = remoteSock;
            final BufferedInputStream remoteIn = new BufferedInputStream(remoteSock.getInputStream(), 32768);
            final OutputStream remoteOut = remoteSock.getOutputStream();

            byte[] keyBytes = new byte[16];
            RNG.nextBytes(keyBytes);
            String secKey = base64Encode(keyBytes);
            String hostHdr = ((tls && port == 443) || (!tls && port == 80)) ? host : (host + ":" + port);
            String req = "GET " + path + " HTTP/1.1\r\n"
                + "Host: " + hostHdr + "\r\n"
                + "Upgrade: websocket\r\n"
                + "Connection: Upgrade\r\n"
                + "Sec-WebSocket-Key: " + secKey + "\r\n"
                + "Sec-WebSocket-Version: 13\r\n\r\n";
            remoteOut.write(req.getBytes(StandardCharsets.US_ASCII));
            remoteOut.flush();

            String statusHdr = readHttpHeaderString(remoteIn);
            if (statusHdr == null || !statusHdr.startsWith("HTTP/1.1 101")) {
                throw new IOException("WebSocket upgrade rejected: " + (statusHdr == null ? "EOF" : statusHdr.split("\r\n")[0]));
            }

            final InputStream localIn = localSock.getInputStream();
            final OutputStream localOut = localSock.getOutputStream();

            // Local KryoNet TCP -> Masked Binary WebSocket frames
            Thread upThread = new Thread(new Runnable() {
                @Override
                public void run() {
                    byte[] buf = new byte[16384];
                    byte[] mask = new byte[4];
                    try {
                        int n;
                        while ((n = localIn.read(buf)) != -1) {
                            RNG.nextBytes(mask);
                            writeClientMaskedFrame(remoteOut, 0x2, buf, 0, n, mask);
                        }
                    } catch (Exception ignored) {
                    } finally {
                        try { finalRemote.close(); } catch (Exception ignored) {}
                        try { localSock.close(); } catch (Exception ignored) {}
                    }
                }
            }, "TLR-WsUp");
            upThread.setDaemon(true);
            upThread.start();

            // Remote WebSocket frames -> Local KryoNet TCP
            DataInputStream wsIn = new DataInputStream(remoteIn);
            byte[] srvMask = new byte[4];
            byte[] pongMask = new byte[4];
            while (true) {
                int b0 = wsIn.read();
                if (b0 == -1) break;
                int b1 = wsIn.read();
                if (b1 == -1) break;
                int opcode = b0 & 0x0F;
                boolean masked = (b1 & 0x80) != 0;
                long len = b1 & 0x7F;
                if (len == 126) {
                    len = wsIn.readUnsignedShort();
                } else if (len == 127) {
                    len = wsIn.readLong();
                }
                if (len < 0 || len > 4 * 1024 * 1024) {
                    throw new IOException("WS frame too large: " + len);
                }
                if (masked) {
                    wsIn.readFully(srvMask);
                }
                byte[] payload = new byte[(int) len];
                if (len > 0) {
                    wsIn.readFully(payload);
                    if (masked) {
                        for (int i = 0; i < payload.length; i++) {
                            payload[i] ^= srvMask[i & 3];
                        }
                    }
                }
                if (opcode == 0x2 || opcode == 0x0 || opcode == 0x1) {
                    if (payload.length > 0) {
                        localOut.write(payload);
                        localOut.flush();
                    }
                } else if (opcode == 0x9) { // Ping -> Masked Pong
                    RNG.nextBytes(pongMask);
                    writeClientMaskedFrame(remoteOut, 0xA, payload, 0, payload.length, pongMask);
                } else if (opcode == 0x8) {
                    break;
                }
            }
        } catch (EOFException ignored) {
        } catch (Exception e) {
            System.err.println("[ClientWsTunnel] Error: " + e.getMessage());
        } finally {
            try { if (remoteSock != null) remoteSock.close(); } catch (Exception ignored) {}
            try { localSock.close(); } catch (Exception ignored) {}
        }
    }

    private static String readHttpHeaderString(InputStream in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream(256);
        int state = 0;
        while (bos.size() < 16384) {
            int b = in.read();
            if (b == -1) return bos.size() == 0 ? null : new String(bos.toByteArray(), StandardCharsets.ISO_8859_1);
            bos.write(b);
            if (state == 0 && b == '\r') state = 1;
            else if (state == 1 && b == '\n') state = 2;
            else if (state == 2 && b == '\r') state = 3;
            else if (state == 3 && b == '\n') return new String(bos.toByteArray(), StandardCharsets.ISO_8859_1);
            else state = (b == '\r') ? 1 : 0;
        }
        throw new IOException("WS response header too large");
    }

    private static void writeClientMaskedFrame(OutputStream out, int opcode, byte[] data, int off, int len, byte[] mask) throws IOException {
        synchronized (out) {
            out.write(0x80 | (opcode & 0x0F));
            if (len < 126) {
                out.write(0x80 | len);
            } else if (len <= 65535) {
                out.write(0x80 | 126);
                out.write((len >>> 8) & 0xFF);
                out.write(len & 0xFF);
            } else {
                out.write(0x80 | 127);
                long l = len;
                for (int shift = 56; shift >= 0; shift -= 8) {
                    out.write((int) ((l >>> shift) & 0xFF));
                }
            }
            out.write(mask, 0, 4);
            if (len > 0) {
                byte[] masked = new byte[len];
                for (int i = 0; i < len; i++) {
                    masked[i] = (byte) (data[off + i] ^ mask[i & 3]);
                }
                out.write(masked, 0, len);
            }
            out.flush();
        }
    }

    private static String base64Encode(byte[] src) {
        StringBuilder sb = new StringBuilder(((src.length + 2) / 3) * 4);
        int i = 0;
        while (i < src.length) {
            int b0 = src[i++] & 0xFF;
            int b1 = (i < src.length) ? (src[i++] & 0xFF) : -1;
            int b2 = (i < src.length) ? (src[i++] & 0xFF) : -1;
            sb.append(B64[b0 >>> 2]);
            if (b1 < 0) {
                sb.append(B64[(b0 & 0x03) << 4]).append("==");
            } else if (b2 < 0) {
                sb.append(B64[((b0 & 0x03) << 4) | (b1 >>> 4)])
                  .append(B64[(b1 & 0x0F) << 2])
                  .append('=');
            } else {
                sb.append(B64[((b0 & 0x03) << 4) | (b1 >>> 4)])
                  .append(B64[((b1 & 0x0F) << 2) | (b2 >>> 6)])
                  .append(B64[b2 & 0x3F]);
            }
        }
        return sb.toString();
    }

    public static final class ParsedWs {
        public final String host;
        public final int port;
        public final boolean tls;
        public final String path;

        public ParsedWs(String host, int port, boolean tls, String path) {
            this.host = host;
            this.port = port;
            this.tls = tls;
            this.path = path;
        }
    }
}
