package tlr.server;

import com.esotericsoftware.kryonet.Connection;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Bộ bảo vệ chống spam/flood 5 lớp cho Server:
 *  - Real IP resolution & bảo vệ Admin HTTP routes
 *  - Auth rate-limit (12 req/30s/IP, 3 đăng ký/10m/IP, khóa 60s sau 5 lần sai)
 *  - Captcha 1 lần (SecureRandom, TTL 120s)
 *  - KryoNet Global PPS cap (60/s non-move, >150 hoặc 3s -> ngắt), cmd=82 tách riêng (130/s mềm, 240/s ngắt) & cooldown
 *  - Sanitize chat & kiểm tra biên tọa độ map cmd=82.
 */
public final class ServerRateLimiter {
    public enum PacketDecision { ALLOW, DROP, DISCONNECT }

    public static final int MAX_TRACKED_IPS = 20_000;
    public static final int MAX_TRACKED_CONNS = 4_096;
    public static final int MAX_DIRECT_CONNS_PER_IP = 12;
    public static final int MAX_PACKET_BYTES = 65_536;
    public static final int GLOBAL_PPS_LIMIT = 60;
    public static final int GLOBAL_PPS_DISCONNECT = 150;
    public static final int MOVE_CMD82_PPS_LIMIT = 130;
    public static final int MOVE_CMD82_DISCONNECT_LIMIT = 240;
    public static final int AUTH_BURST_LIMIT = 12;
    public static final long AUTH_BURST_WINDOW_MS = 30_000L;
    public static final int REGISTER_QUOTA_LIMIT = 3;
    public static final long REGISTER_QUOTA_WINDOW_MS = 600_000L;
    public static final int LOGIN_FAIL_LIMIT = 5;
    public static final long LOGIN_FAIL_WINDOW_MS = 600_000L;
    public static final long LOGIN_LOCK_DURATION_MS = 60_000L;
    public static final long CAPTCHA_TTL_MS = 120_000L;
    public static final int MAX_CHAT_LEN = 160;

    private static final SecureRandom CAPTCHA_RNG = new SecureRandom();
    private static final ConcurrentHashMap<String, IpAuthState> IP_AUTH_STATES = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, FailureState> FAIL_STATES = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Integer, CaptchaEntry> CAPTCHAS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Integer, ConnRateState> CONN_STATES = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Integer, String> CONN_IPS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, AtomicInteger> IP_ACTIVE_CONNS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Integer, Long> DISCONNECT_LOG_AT = new ConcurrentHashMap<>();
    private static volatile long lastCleanupAtMs = 0L;

    private static final class IpAuthState {
        long burstWindowStartMs = Long.MIN_VALUE; volatile long lastSeenMs = Long.MIN_VALUE; int burstCount;
        final long[] regSuccessAt = new long[REGISTER_QUOTA_LIMIT];
        IpAuthState() { Arrays.fill(regSuccessAt, Long.MIN_VALUE); }
    }
    private static final class FailureState {
        int fails; long firstFailAtMs = Long.MIN_VALUE;
        volatile long lockedUntilMs = Long.MIN_VALUE, lastSeenMs = Long.MIN_VALUE;
    }
    private static final class CaptchaEntry {
        final String code; final long issuedAtMs;
        CaptchaEntry(String code, long issuedAtMs) { this.code = code; this.issuedAtMs = issuedAtMs; }
    }
    private static final class ConnRateState {
        long windowStartMs = Long.MIN_VALUE, lastOpenPmAt = Long.MIN_VALUE; volatile long lastSeenMs = Long.MIN_VALUE;
        int nonMoveCount, moveCount, consecutiveOver60; boolean over60InWindow;
        final long[] lastCmdAt = new long[128];
        ConnRateState() { Arrays.fill(lastCmdAt, Long.MIN_VALUE); }
    }

    private ServerRateLimiter() {}

    public static String resolveHttpClientIp(HttpExchange ex) {
        if (ex == null || ex.getRemoteAddress() == null || ex.getRemoteAddress().getAddress() == null) return "unknown";
        InetAddress addr = ex.getRemoteAddress().getAddress();
        if (addr.isLoopbackAddress()) {
            Headers h = ex.getRequestHeaders();
            for (String hdr : new String[]{"CF-Connecting-IP", "X-Forwarded-For", "X-Tlr-Proxied-Ip"}) {
                String c = cleanIpHeader(h.getFirst(hdr));
                if (!c.isEmpty()) return c;
            }
        }
        String cleaned = cleanIpHeader(addr.getHostAddress());
        return cleaned.isEmpty() ? "unknown" : cleaned;
    }

    public static String resolveKryoClientIp(Connection conn) {
        if (conn == null) return "unknown";
        InetSocketAddress remoteAddr = conn.getRemoteAddressTCP();
        if (remoteAddr == null) return "unknown";
        String bridged = WsTcpBridge.getRealClientIpForRemotePort(remoteAddr.getPort());
        if (bridged != null && !bridged.isEmpty()) return bridged;
        return remoteAddr.getAddress() != null ? remoteAddr.getAddress().getHostAddress() : "unknown";
    }

    private static String cleanIpHeader(String raw) {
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

    public static boolean isAdminHttpAuthorized(HttpExchange ex) {
        if (ex == null || ex.getRemoteAddress() == null || ex.getRemoteAddress().getAddress() == null) return false;
        String token = System.getProperty("tlr.adminToken");
        if (token == null || token.trim().isEmpty()) token = System.getenv("TLR_ADMIN_TOKEN");
        if (token != null && !token.trim().isEmpty()) {
            String provided = ex.getRequestHeaders().getFirst("X-Admin-Token");
            if (provided != null && MessageDigest.isEqual(
                    token.trim().getBytes(StandardCharsets.UTF_8), provided.trim().getBytes(StandardCharsets.UTF_8))) return true;
        }
        if (!ex.getRemoteAddress().getAddress().isLoopbackAddress()) return false;
        Headers h = ex.getRequestHeaders();
        return !h.containsKey("CF-Connecting-IP") && !h.containsKey("X-Forwarded-For")
            && !h.containsKey("X-Real-IP") && !h.containsKey("Forwarded") && !h.containsKey("X-Tlr-Proxied-Ip");
    }

    public static byte[] readLimitedBody(InputStream in, int maxBytes) throws IOException {
        if (in == null) return new byte[0];
        ByteArrayOutputStream bos = new ByteArrayOutputStream(Math.min(1024, Math.max(64, maxBytes)));
        byte[] buf = new byte[Math.min(4096, Math.max(256, maxBytes))];
        int total = 0, n;
        while ((n = in.read(buf)) != -1) {
            total += n;
            if (total > maxBytes) throw new IOException("Body quá lớn");
            bos.write(buf, 0, n);
        }
        return bos.toByteArray();
    }

    public static boolean checkAuthBurstAllowed(String ip, long nowMs) {
        cleanupIfNeeded(nowMs);
        IpAuthState st = getOrCreateIpAuthState(ip, nowMs);
        if (st == null) return false;
        synchronized (st) {
            st.lastSeenMs = nowMs;
            if (st.burstWindowStartMs == Long.MIN_VALUE || (nowMs - st.burstWindowStartMs) >= AUTH_BURST_WINDOW_MS) {
                st.burstWindowStartMs = nowMs;
                st.burstCount = 0;
            }
            if (st.burstCount >= AUTH_BURST_LIMIT) return false;
            st.burstCount++;
            return true;
        }
    }

    public static boolean checkRegisterQuotaAllowed(String ip, long nowMs) {
        cleanupIfNeeded(nowMs);
        IpAuthState st = IP_AUTH_STATES.get(normalizeIpKey(ip));
        if (st == null) return true;
        synchronized (st) {
            int active = 0;
            for (long ts : st.regSuccessAt) {
                if (ts != Long.MIN_VALUE && nowMs >= ts && (nowMs - ts) < REGISTER_QUOTA_WINDOW_MS) active++;
            }
            return active < REGISTER_QUOTA_LIMIT;
        }
    }

    public static void recordRegisterSuccess(String ip, long nowMs) {
        IpAuthState st = getOrCreateIpAuthState(ip, nowMs);
        if (st == null) return;
        synchronized (st) {
            st.lastSeenMs = nowMs;
            int replaceIdx = 0;
            long oldest = Long.MAX_VALUE;
            for (int i = 0; i < st.regSuccessAt.length; i++) {
                long ts = st.regSuccessAt[i];
                if (ts == Long.MIN_VALUE || (nowMs - ts) >= REGISTER_QUOTA_WINDOW_MS) { replaceIdx = i; break; }
                if (ts < oldest) { oldest = ts; replaceIdx = i; }
            }
            st.regSuccessAt[replaceIdx] = nowMs;
        }
    }

    public static long getLoginLockRemainingSec(String ip, String userKey, long nowMs) {
        String safeIp = normalizeIpKey(ip);
        long maxRem = getRemainingLockMs(FAIL_STATES.get("ip:" + safeIp), nowMs);
        if (userKey != null && !userKey.trim().isEmpty()) {
            maxRem = Math.max(maxRem, getRemainingLockMs(FAIL_STATES.get("pair:" + safeIp + ":" + userKey.trim().toLowerCase()), nowMs));
        }
        return maxRem > 0L ? (maxRem + 999L) / 1000L : 0L;
    }

    public static void recordLoginFailure(String ip, String userKey, long nowMs) {
        cleanupIfNeeded(nowMs);
        String safeIp = normalizeIpKey(ip);
        recordFailureKey("ip:" + safeIp, nowMs);
        if (userKey != null && !userKey.trim().isEmpty()) {
            recordFailureKey("pair:" + safeIp + ":" + userKey.trim().toLowerCase(), nowMs);
        }
    }

    public static void clearLoginFailure(String ip, String userKey) {
        String safeIp = normalizeIpKey(ip);
        FAIL_STATES.remove("ip:" + safeIp);
        if (userKey != null && !userKey.trim().isEmpty()) FAIL_STATES.remove("pair:" + safeIp + ":" + userKey.trim().toLowerCase());
    }

    private static long getRemainingLockMs(FailureState st, long nowMs) {
        if (st == null) return 0L;
        synchronized (st) { return (st.lockedUntilMs > nowMs) ? (st.lockedUntilMs - nowMs) : 0L; }
    }
    private static void recordFailureKey(String key, long nowMs) {
        FailureState st = FAIL_STATES.get(key);
        if (st == null) {
            if (FAIL_STATES.size() >= MAX_TRACKED_IPS) return;
            st = FAIL_STATES.computeIfAbsent(key, k -> new FailureState());
        }
        synchronized (st) {
            st.lastSeenMs = nowMs;
            if (st.lockedUntilMs > nowMs) return;
            if (st.firstFailAtMs == Long.MIN_VALUE || (nowMs - st.firstFailAtMs) > LOGIN_FAIL_WINDOW_MS) { st.fails = 0; st.firstFailAtMs = nowMs; }
            if (++st.fails >= LOGIN_FAIL_LIMIT) { st.lockedUntilMs = nowMs + LOGIN_LOCK_DURATION_MS; st.fails = 0; st.firstFailAtMs = Long.MIN_VALUE; }
        }
    }

    public static String issueCaptcha(int connId, long nowMs) {
        cleanupIfNeeded(nowMs);
        String code = String.valueOf(1000 + CAPTCHA_RNG.nextInt(9000));
        if (CAPTCHAS.size() < MAX_TRACKED_CONNS || CAPTCHAS.containsKey(connId)) CAPTCHAS.put(connId, new CaptchaEntry(code, nowMs));
        return code;
    }

    public static boolean verifyAndConsumeCaptcha(int connId, String input, long nowMs) {
        CaptchaEntry entry = CAPTCHAS.remove(connId);
        if (entry == null || input == null) return false;
        if (nowMs < entry.issuedAtMs || (nowMs - entry.issuedAtMs) > CAPTCHA_TTL_MS) return false;
        return entry.code.equalsIgnoreCase(input.trim());
    }

    public static boolean onConnectionOpened(Connection conn) {
        if (conn == null || conn.getRemoteAddressTCP() == null) return true;
        String ip = resolveKryoClientIp(conn);
        if ("unknown".equals(ip)) return true;
        final int[] countHolder = new int[1];
        IP_ACTIVE_CONNS.compute(ip, (k, v) -> {
            if (v == null) v = new AtomicInteger(0);
            int cur = v.incrementAndGet();
            countHolder[0] = cur;
            return cur > MAX_DIRECT_CONNS_PER_IP ? (v.decrementAndGet() <= 0 ? null : v) : v;
        });
        if (countHolder[0] > MAX_DIRECT_CONNS_PER_IP) return false;
        CONN_IPS.put(conn.getID(), ip);
        return true;
    }
    public static void onConnectionClosed(int connId) {
        CONN_STATES.remove(connId); CAPTCHAS.remove(connId); DISCONNECT_LOG_AT.remove(connId);
        String ip = CONN_IPS.remove(connId);
        if (ip != null) IP_ACTIVE_CONNS.computeIfPresent(ip, (k, v) -> v.decrementAndGet() <= 0 ? null : v);
    }

    static boolean allowKryoPacket(Connection conn, byte cmd, byte[] payload) {
        byte sub = (payload != null && payload.length > 0) ? payload[0] : (byte) -1;
        long now = System.currentTimeMillis();
        PacketDecision dec = checkPacket(conn.getID(), cmd, sub, payload == null ? 0 : payload.length, now);
        if (dec == PacketDecision.DISCONNECT) {
            Long prev = DISCONNECT_LOG_AT.get(conn.getID());
            if ((prev == null || (now - prev) >= 5000L) && (DISCONNECT_LOG_AT.size() < MAX_TRACKED_CONNS || prev != null)) {
                DISCONNECT_LOG_AT.put(conn.getID(), now);
                System.err.println("[AntiSpam] Disconnect #" + conn.getID() + " ip=" + resolveKryoClientIp(conn) + " cmd=" + cmd);
            }
            conn.close();
            return false;
        }
        return dec == PacketDecision.ALLOW;
    }

    public static PacketDecision checkPacket(int connId, byte cmd, byte sub, int payloadLen, long nowMs) {
        if (payloadLen < 0 || payloadLen > MAX_PACKET_BYTES) return PacketDecision.DISCONNECT;
        if (cmd < 0 || cmd >= 128) return PacketDecision.DROP;
        cleanupIfNeeded(nowMs);
        ConnRateState st = CONN_STATES.get(connId);
        if (st == null) {
            if (CONN_STATES.size() >= MAX_TRACKED_CONNS) return PacketDecision.DISCONNECT;
            st = CONN_STATES.computeIfAbsent(connId, k -> new ConnRateState());
        }
        synchronized (st) {
            st.lastSeenMs = nowMs;
            if (st.windowStartMs == Long.MIN_VALUE || (nowMs - st.windowStartMs) >= 1000L) {
                if (st.windowStartMs == Long.MIN_VALUE || (nowMs - st.windowStartMs) >= 2000L || !st.over60InWindow) st.consecutiveOver60 = 0;
                st.windowStartMs = nowMs; st.nonMoveCount = 0; st.moveCount = 0; st.over60InWindow = false;
            }
            if (cmd == 82) {
                int mc = ++st.moveCount;
                if (mc > MOVE_CMD82_DISCONNECT_LIMIT) return PacketDecision.DISCONNECT;
                return (mc > MOVE_CMD82_PPS_LIMIT) ? PacketDecision.DROP : PacketDecision.ALLOW;
            }
            int nm = ++st.nonMoveCount;
            if (nm > GLOBAL_PPS_DISCONNECT) return PacketDecision.DISCONNECT;
            if (nm > GLOBAL_PPS_LIMIT) {
                if (!st.over60InWindow) { st.over60InWindow = true; st.consecutiveOver60++; }
                return (st.consecutiveOver60 >= 3) ? PacketDecision.DISCONNECT : PacketDecision.DROP;
            }
            if (cmd == 5 && sub == 9) {
                if (st.lastOpenPmAt != Long.MIN_VALUE && (nowMs - st.lastOpenPmAt) < 300L) return PacketDecision.DROP;
                st.lastOpenPmAt = nowMs;
                return PacketDecision.ALLOW;
            }
            long cd = cooldownMsFor(cmd, sub);
            if (cd > 0L) {
                long last = st.lastCmdAt[cmd];
                if (last != Long.MIN_VALUE && (nowMs - last) < cd) return PacketDecision.DROP;
                st.lastCmdAt[cmd] = nowMs;
            }
            return PacketDecision.ALLOW;
        }
    }

    static long cooldownMsFor(int cmd) { return cooldownMsFor((byte) cmd, (byte) 0); }
    static long cooldownMsFor(byte cmd, byte sub) {
        switch (cmd) {
            case 20: return 200L;
            case 41: return 120L;
            case 5: return (sub == 9) ? 300L : 800L;
            case 61: return (sub == 4) ? 0L : 180L;
            case 46: case 103: case 1: case 11: case 43: case 68: return 250L;
            case 28: return (sub == 2 || sub == 3 || sub == 4) ? 80L : ((sub == 0 || sub == 1) ? 60L : 0L);
            case 54: case 63: return 200L;
            case 56: return 500L;
            case 31: case 89: return 800L;
            case 76: case 110: case 48: case 53: return 300L;
            case 67: return (sub == 1 || sub == 2 || sub == 3) ? 0L : 300L;
            case 3: return (sub == 21) ? 0L : 150L;
            case 72: return 1500L; case 85: return 2000L; case 18: return 60L; case 47: return 50L;
            case 79: return (sub == 0) ? 50L : 0L;
            case 100: return (sub == 3) ? 80L : 200L;
            case 91: return (sub == 2) ? 0L : 100L;
            case 95: return (sub == 1 || sub == 26 || sub == 29) ? 0L : 150L;
            case 96: case 98: return 150L;
            case 40: case 60: case 75: case 39: return (sub == 0) ? 0L : 300L;
            case 59: return 300L;
            case 44: return (sub == 0) ? 0L : 500L;
            case 66: case 97: case 106: return 250L;
            case 7: return 300L;
            case 10: return (sub == 1 || sub == 2) ? 0L : 200L;
            case 33: case 111: return (sub == 0) ? 0L : 300L;
            case 19: return (sub == 0) ? 0L : 400L;
            case 29: return 500L;
            default: return 0L;
        }
    }

    public static String sanitizeChatText(String raw, int maxLen) {
        if (raw == null || maxLen <= 0) return "";
        StringBuilder sb = new StringBuilder(Math.min(raw.length(), maxLen));
        for (int i = 0; i < raw.length(); i++) {
            char ch = raw.charAt(i);
            if (ch >= 0x20 && ch != 0x7F) sb.append(ch);
            else if (ch == '\t') sb.append(' ');
        }
        String trimmed = sb.toString().trim();
        return trimmed.length() > maxLen ? trimmed.substring(0, maxLen) : trimmed;
    }

    public static boolean isValidMapCoord(float px, float py, DataMain.MapDef md) {
        if (!Float.isFinite(px) || !Float.isFinite(py)) return false;
        float mapW = (md != null && md.pixelW > 0) ? md.pixelW : 4000f;
        float mapH = (md != null && md.pixelH > 0) ? md.pixelH : 1600f;
        return px >= -250f && px <= mapW + 250f && py >= -250f && py <= Math.max(2400f, mapH + 800f);
    }

    private static String normalizeIpKey(String ip) { return (ip == null || ip.trim().isEmpty()) ? "unknown" : ip.trim(); }
    private static IpAuthState getOrCreateIpAuthState(String ip, long nowMs) {
        String key = normalizeIpKey(ip);
        IpAuthState st = IP_AUTH_STATES.get(key);
        if (st != null) return st;
        if (IP_AUTH_STATES.size() >= MAX_TRACKED_IPS) {
            for (String k : IP_AUTH_STATES.keySet()) IP_AUTH_STATES.computeIfPresent(k, (ek, es) -> isEvictableIpAuth(ek, es, nowMs) ? null : es);
            if (IP_AUTH_STATES.size() >= MAX_TRACKED_IPS) return null;
        }
        IpAuthState c = IP_AUTH_STATES.computeIfAbsent(key, k -> new IpAuthState());
        synchronized (c) { if (c.lastSeenMs == Long.MIN_VALUE) c.lastSeenMs = nowMs; }
        return c;
    }
    private static boolean isEvictableIpAuth(String ipKey, IpAuthState s, long nowMs) {
        synchronized (s) {
            if (s.burstWindowStartMs != Long.MIN_VALUE && (nowMs < s.burstWindowStartMs || (nowMs - s.burstWindowStartMs) < AUTH_BURST_WINDOW_MS)) return false;
            for (long ts : s.regSuccessAt) if (ts != Long.MIN_VALUE && nowMs >= ts && (nowMs - ts) < REGISTER_QUOTA_WINDOW_MS) return false;
        }
        return getRemainingLockMs(FAIL_STATES.get("ip:" + ipKey), nowMs) <= 0L;
    }

    public static void cleanupIfNeeded(long nowMs) {
        if (nowMs <= lastCleanupAtMs || (nowMs - lastCleanupAtMs) < 60_000L) return;
        lastCleanupAtMs = nowMs;
        IP_AUTH_STATES.values().removeIf(s -> s.lastSeenMs != Long.MIN_VALUE && nowMs > s.lastSeenMs && (nowMs - s.lastSeenMs) > 900_000L);
        FAIL_STATES.values().removeIf(s -> s.lastSeenMs != Long.MIN_VALUE && nowMs > s.lastSeenMs && (nowMs - s.lastSeenMs) > 900_000L && s.lockedUntilMs <= nowMs);
        CAPTCHAS.values().removeIf(c -> nowMs > c.issuedAtMs && (nowMs - c.issuedAtMs) > CAPTCHA_TTL_MS);
        CONN_STATES.values().removeIf(s -> s.lastSeenMs != Long.MIN_VALUE && nowMs > s.lastSeenMs && (nowMs - s.lastSeenMs) > 600_000L);
    }
}
