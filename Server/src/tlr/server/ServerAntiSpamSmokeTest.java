package tlr.server;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpContext;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpPrincipal;
import tlr.server.ServerRateLimiter.PacketDecision;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Comparator;
import java.util.stream.Stream;

/**
 * Kiểm thử hồi quy 10 nhóm cho hệ thống Chống Spam, Chống Flood, Chống Sập & Ghi đĩa Bất đồng bộ.
 */
public final class ServerAntiSpamSmokeTest {
    private static int checks = 0;

    private ServerAntiSpamSmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("ANTI_SPAM_SMOKE_FAIL: " + msg);
        checks++;
    }

    public static void main(String[] args) throws Exception {
        boolean serverOnly = args != null && args.length > 0 && "--server-only".equals(args[0]);
        Path root = Paths.get("").toAbsolutePath();
        if (root.getFileName() != null && "Server".equalsIgnoreCase(root.getFileName().toString())) root = root.getParent();
        DataMain.loadAll(root.resolve("Server/data/versions"), root.resolve("Server/data/studio-overrides.json"));
        WorldConfig.buildWorld();
        int n = serverOnly ? runServerChecks() : runAll(root);
        System.out.println("SERVER_ANTI_SPAM_SMOKE_PASSED=" + n);
    }

    public static int runAll(Path root) throws Exception {
        checks = 0;
        runServerChecks();
        verifyAehFontContract(root);
        return checks + PickupAntiSpamSmokeTest.runAll(root);
    }

    static int runServerChecks() throws Exception {
        checks = 0;
        check(FeatureFlags.ENABLE_SERVER_ANTI_SPAM, "ENABLE_SERVER_ANTI_SPAM phải bật true");
        testGlobalPps();
        testPerCommandCooldowns();
        testAuthRateLimitAndLockout();
        testOneTimeCaptcha();
        testAdminHttpGuard();
        testCoordAndChatSanitize();
        testMobDropPickupRange();
        testWsTcpBridgeHardening();
        testPlayerSaveSchedulerAtomic();
        testSkillRebuildAndNoMutate();
        PasswordAuthHelper.verifySmokeTests();
        checks++;
        return checks;
    }

    private static void testGlobalPps() {
        long t0 = System.currentTimeMillis();
        int c1 = 880101, c2 = 880102, c3 = 880103;
        try {
            for (int w = 0; w < 3; w++) {
                long wt = t0 + w * 1000L;
                for (int i = 0; i < 60; i++) {
                    check(ServerRateLimiter.checkPacket(c1, (byte) 93, (byte) 0, 16, wt + i) == PacketDecision.ALLOW,
                        "Window " + w + " packet " + i + " phải ALLOW");
                }
                PacketDecision d61 = ServerRateLimiter.checkPacket(c1, (byte) 93, (byte) 0, 16, wt + 700);
                check(d61 == (w < 2 ? PacketDecision.DROP : PacketDecision.DISCONNECT),
                    "Window " + w + " gói 61 sai quyết định: " + d61);
            }
            for (int i = 0; i < 60; i++) check(ServerRateLimiter.checkPacket(c2, (byte) 93, (byte) 0, 16, t0) == PacketDecision.ALLOW, "Burst <=60 phải ALLOW");
            for (int i = 60; i < 150; i++) check(ServerRateLimiter.checkPacket(c2, (byte) 93, (byte) 0, 16, t0) == PacketDecision.DROP, "Burst 61..150 phải DROP");
            check(ServerRateLimiter.checkPacket(c2, (byte) 93, (byte) 0, 16, t0) == PacketDecision.DISCONNECT, "Burst >150 phải DISCONNECT");
            check(ServerRateLimiter.checkPacket(c3, (byte) 93, (byte) 0, 65537, t0) == PacketDecision.DISCONNECT, "Payload >65536 phải DISCONNECT");
        } finally {
            ServerRateLimiter.onConnectionClosed(c1);
            ServerRateLimiter.onConnectionClosed(c2);
            ServerRateLimiter.onConnectionClosed(c3);
        }
    }

    private static void testPerCommandCooldowns() {
        long t = System.currentTimeMillis();
        int c1 = 880104, c2 = 880105;
        try {
            check(ServerRateLimiter.checkPacket(c1, (byte) 20, (byte) 0, 8, t) == PacketDecision.ALLOW, "cmd=20 lần 1");
            check(ServerRateLimiter.checkPacket(c1, (byte) 20, (byte) 0, 8, t + 199) == PacketDecision.DROP, "cmd=20 <200ms phải DROP");
            check(ServerRateLimiter.checkPacket(c1, (byte) 20, (byte) 0, 8, t + 200) == PacketDecision.ALLOW, "cmd=20 >=200ms phải ALLOW");
            check(ServerRateLimiter.checkPacket(c1, (byte) 41, (byte) 0, 8, t) == PacketDecision.ALLOW, "cmd=41 lần 1");
            check(ServerRateLimiter.checkPacket(c1, (byte) 41, (byte) 0, 8, t + 119) == PacketDecision.DROP, "cmd=41 <120ms phải DROP");
            check(ServerRateLimiter.checkPacket(c1, (byte) 41, (byte) 0, 8, t + 120) == PacketDecision.ALLOW, "cmd=41 >=120ms phải ALLOW");

            check(ServerRateLimiter.checkPacket(c1, (byte) 5, (byte) 0, 12, t) == PacketDecision.ALLOW, "cmd=5 sub=0 lần 1");
            check(ServerRateLimiter.checkPacket(c1, (byte) 5, (byte) 0, 12, t + 799) == PacketDecision.DROP, "cmd=5 <800ms phải DROP");
            check(ServerRateLimiter.checkPacket(c1, (byte) 5, (byte) 9, 12, t + 10) == PacketDecision.ALLOW, "cmd=5 sub=9 không kẹt sub=0");
            check(ServerRateLimiter.checkPacket(c1, (byte) 5, (byte) 9, 12, t + 299) == PacketDecision.DROP, "cmd=5 sub=9 <300ms phải DROP");
            check(ServerRateLimiter.checkPacket(c1, (byte) 5, (byte) 9, 12, t + 310) == PacketDecision.ALLOW, "cmd=5 sub=9 >=300ms phải ALLOW");
            check(ServerRateLimiter.checkPacket(c1, (byte) 5, (byte) 0, 12, t + 800) == PacketDecision.ALLOW, "cmd=5 >=800ms phải ALLOW");

            check(ServerRateLimiter.checkPacket(c1, (byte) 61, (byte) 0, 8, t) == PacketDecision.ALLOW, "cmd=61 lần 1");
            check(ServerRateLimiter.checkPacket(c1, (byte) 61, (byte) 0, 8, t + 179) == PacketDecision.DROP, "cmd=61 <180ms phải DROP");
            check(ServerRateLimiter.checkPacket(c1, (byte) 61, (byte) 0, 8, t + 180) == PacketDecision.ALLOW, "cmd=61 >=180ms phải ALLOW");

            check(ServerRateLimiter.checkPacket(c1, (byte) 46, (byte) 0, 8, t) == PacketDecision.ALLOW, "cmd=46 lần 1");
            check(ServerRateLimiter.checkPacket(c1, (byte) 46, (byte) 0, 8, t + 249) == PacketDecision.DROP, "cmd=46 <250ms phải DROP");
            check(ServerRateLimiter.checkPacket(c1, (byte) 46, (byte) 0, 8, t + 250) == PacketDecision.ALLOW, "cmd=46 >=250ms phải ALLOW");

            check(ServerRateLimiter.checkPacket(c1, (byte) 31, (byte) 0, 4, t) == PacketDecision.ALLOW, "cmd=31 lần 1");
            check(ServerRateLimiter.checkPacket(c1, (byte) 31, (byte) 0, 4, t + 799) == PacketDecision.DROP, "cmd=31 <800ms phải DROP");
            check(ServerRateLimiter.checkPacket(c1, (byte) 31, (byte) 0, 4, t + 800) == PacketDecision.ALLOW, "cmd=31 >=800ms phải ALLOW");

            check(ServerRateLimiter.checkPacket(c1, (byte) 18, (byte) 0, 10, t) == PacketDecision.ALLOW, "cmd=18 lần 1");
            check(ServerRateLimiter.checkPacket(c1, (byte) 18, (byte) 0, 10, t + 59) == PacketDecision.DROP, "cmd=18 <60ms phải DROP");
            check(ServerRateLimiter.checkPacket(c1, (byte) 18, (byte) 0, 10, t + 60) == PacketDecision.ALLOW, "cmd=18 >=60ms phải ALLOW");
            check(ServerRateLimiter.checkPacket(c1, (byte) 18, (byte) 0, 10, t + 480) == PacketDecision.ALLOW, "cmd=18 sau 0.42s phải mượt");

            for (int i = 0; i < 100; i++) check(ServerRateLimiter.checkPacket(c2, (byte) 82, (byte) 0, 18, t) == PacketDecision.ALLOW, "cmd=82 100/s phải ALLOW");
            for (int i = 0; i < 10; i++) check(ServerRateLimiter.checkPacket(c2, (byte) 93, (byte) 0, 16, t) == PacketDecision.ALLOW, "cmd=82 không tính vào GLOBAL_PPS");
            for (int i = 100; i < 130; i++) check(ServerRateLimiter.checkPacket(c2, (byte) 82, (byte) 0, 18, t) == PacketDecision.ALLOW, "cmd=82 <=130/s phải ALLOW");
            for (int i = 130; i < 240; i++) check(ServerRateLimiter.checkPacket(c2, (byte) 82, (byte) 0, 18, t) == PacketDecision.DROP, "cmd=82 131..240 phải DROP êm");
            check(ServerRateLimiter.checkPacket(c2, (byte) 82, (byte) 0, 18, t) == PacketDecision.DISCONNECT, "cmd=82 >240 phải DISCONNECT");

            check(ServerRateLimiter.checkPacket(c1, (byte) 67, (byte) 1, 4, t + 900) == PacketDecision.ALLOW, "cmd=67 sub=1 ALLOW");
            check(ServerRateLimiter.checkPacket(c1, (byte) 67, (byte) 2, 4, t + 900) == PacketDecision.ALLOW, "cmd=67 sub=2 <1ms ALLOW");
            check(ServerRateLimiter.checkPacket(c1, (byte) 67, (byte) 3, 4, t + 900) == PacketDecision.ALLOW, "cmd=67 sub=3 <1ms ALLOW");
            check(ServerRateLimiter.checkPacket(c1, (byte) 67, (byte) 0, 8, t + 900) == PacketDecision.ALLOW, "cmd=67 sub=0 lần 1");
            check(ServerRateLimiter.checkPacket(c1, (byte) 67, (byte) 4, 8, t + 910) == PacketDecision.DROP, "cmd=67 ghi <300ms phải DROP");
            check(ServerRateLimiter.checkPacket(c1, (byte) 3, (byte) 20, 8, t + 900) == PacketDecision.ALLOW, "cmd=3 sub=20");
            check(ServerRateLimiter.checkPacket(c1, (byte) 3, (byte) 21, 4, t + 901) == PacketDecision.ALLOW, "cmd=3 sub=21 Né Boss miễn cooldown");
            check(ServerRateLimiter.checkPacket(c1, (byte) 79, (byte) 0, 4, t + 900) == PacketDecision.ALLOW, "cmd=79 sub=0");
            check(ServerRateLimiter.checkPacket(c1, (byte) 79, (byte) 1, 4, t + 901) == PacketDecision.ALLOW && ServerRateLimiter.checkPacket(c1, (byte) 79, (byte) 2, 4, t + 901) == PacketDecision.ALLOW && ServerRateLimiter.checkPacket(c1, (byte) 79, (byte) 5, 4, t + 901) == PacketDecision.ALLOW, "cmd=79 sub!=0 miễn cooldown");
        } finally {
            ServerRateLimiter.onConnectionClosed(c1);
            ServerRateLimiter.onConnectionClosed(c2);
        }
    }

    private static void testAuthRateLimitAndLockout() {
        long t = System.currentTimeMillis();
        String ipBurst = "198.51.100.10", ipLock = "198.51.100.11";
        for (int i = 0; i < 12; i++) check(ServerRateLimiter.checkAuthBurstAllowed(ipBurst, t + i * 100L), "Burst #" + i + " phải ALLOW");
        check(!ServerRateLimiter.checkAuthBurstAllowed(ipBurst, t + 2000L), "Burst #13 trong 30s phải bị chặn");
        check(ServerRateLimiter.checkAuthBurstAllowed(ipBurst, t + 30_001L), "Sau 30s phải mở lại burst");

        for (int i = 0; i < 4; i++) {
            ServerRateLimiter.recordLoginFailure(ipLock, "smokeuser", t + i * 100L);
            check(ServerRateLimiter.getLoginLockRemainingSec(ipLock, "smokeuser", t + i * 100L) == 0L, "Chưa đủ 5 lần sai không được khóa");
        }
        ServerRateLimiter.recordLoginFailure(ipLock, "smokeuser", t + 500L);
        long rem = ServerRateLimiter.getLoginLockRemainingSec(ipLock, "smokeuser", t + 600L);
        check(rem >= 59L && rem <= 60L, "Sai 5 lần phải khóa 60s, thực tế=" + rem);
        check(ServerRateLimiter.getLoginLockRemainingSec(ipLock, "smokeuser", t + 60_501L) == 0L, "Hết 60s phải tự mở khóa");
        ServerRateLimiter.clearLoginFailure(ipLock, "smokeuser");

        for (int i = 0; i < 3; i++) {
            check(ServerRateLimiter.checkRegisterQuotaAllowed(ipLock, t + i * 1000L), "Register #" + i + " phải ALLOW");
            ServerRateLimiter.recordRegisterSuccess(ipLock, t + i * 1000L);
        }
        check(!ServerRateLimiter.checkRegisterQuotaAllowed(ipLock, t + 4000L), "Register #4 trong 10 phút phải bị chặn");
        check(ServerRateLimiter.checkRegisterQuotaAllowed(ipLock, t + 603_001L), "Sau 10 phút phải mở lại quota đăng ký");
        long tOld = System.currentTimeMillis() - 40_000L;
        for (int i = 0; i < ServerRateLimiter.MAX_TRACKED_IPS; i++) {
            ServerRateLimiter.checkAuthBurstAllowed("198.18." + ((i >> 8) & 0xFF) + "." + (i & 0xFF), tOld);
        }
        check(ServerRateLimiter.checkAuthBurstAllowed("198.19.99.99", System.currentTimeMillis()), "Chạm trần 20k phải ép dọn burst hết hạn 30s");
    }

    private static void testOneTimeCaptcha() {
        long t = System.currentTimeMillis();
        int cid = 880106;
        try {
            check(!ServerRateLimiter.verifyAndConsumeCaptcha(cid, "1234", t), "Chưa cấp mã captcha phải fail");
            String c1 = ServerRateLimiter.issueCaptcha(cid, t);
            check(c1.length() == 4 && Integer.parseInt(c1) >= 1000 && Integer.parseInt(c1) <= 9999, "Mã captcha phải 4 chữ số: " + c1);
            check(!ServerRateLimiter.verifyAndConsumeCaptcha(cid, "0000", t + 100L), "Sai mã phải fail");
            check(!ServerRateLimiter.verifyAndConsumeCaptcha(cid, c1, t + 200L), "Sau khi nhập sai mã cũ phải bị hủy ngay");

            String c2 = ServerRateLimiter.issueCaptcha(cid, t);
            check(ServerRateLimiter.verifyAndConsumeCaptcha(cid, c2, t + 1000L), "Đúng mã lần 1 phải pass");
            check(!ServerRateLimiter.verifyAndConsumeCaptcha(cid, c2, t + 1500L), "Replay mã cũ lần 2 phải fail");

            String c3 = ServerRateLimiter.issueCaptcha(cid, t);
            check(!ServerRateLimiter.verifyAndConsumeCaptcha(cid, c3, t + 120_001L), "Quá 120s phải hết hạn fail");
        } finally {
            ServerRateLimiter.onConnectionClosed(cid);
        }
    }

    private static void testAdminHttpGuard() throws Exception {
        String prevTok = System.getProperty("tlr.adminToken");
        try {
            System.setProperty("tlr.adminToken", "");
            check(ServerRateLimiter.isAdminHttpAuthorized(new StubHttpExchange("127.0.0.1", new Headers())), "Loopback sạch phải được phép");

            Headers h1 = new Headers(); h1.add("X-Tlr-Proxied-Ip", "203.0.113.5");
            check(!ServerRateLimiter.isAdminHttpAuthorized(new StubHttpExchange("127.0.0.1", h1)), "Loopback kèm X-Tlr-Proxied-Ip phải 403");
            Headers h2 = new Headers(); h2.add("CF-Connecting-IP", "203.0.113.6");
            check(!ServerRateLimiter.isAdminHttpAuthorized(new StubHttpExchange("127.0.0.1", h2)), "Loopback kèm CF-Connecting-IP phải 403");
            check("203.0.113.6".equals(ServerRateLimiter.resolveHttpClientIp(new StubHttpExchange("127.0.0.1", h2))), "Sai trích xuất CF-Connecting-IP");
            Headers h3 = new Headers(); h3.add("X-Forwarded-For", "198.51.100.9, 10.0.0.1");
            check(!ServerRateLimiter.isAdminHttpAuthorized(new StubHttpExchange("127.0.0.1", h3)), "Loopback kèm X-Forwarded-For phải 403");
            check("198.51.100.9".equals(ServerRateLimiter.resolveHttpClientIp(new StubHttpExchange("127.0.0.1", h3))), "Sai trích xuất XFF");

            check(!ServerRateLimiter.isAdminHttpAuthorized(new StubHttpExchange("203.0.113.99", new Headers())), "IP public không token phải 403");
            check("203.0.113.99".equals(ServerRateLimiter.resolveHttpClientIp(new StubHttpExchange("203.0.113.99", h2))), "IP public phải bỏ qua header giả");

            System.setProperty("tlr.adminToken", "tlr_smoke_secret_token");
            Headers hTok = new Headers(); hTok.add("X-Admin-Token", "tlr_smoke_secret_token");
            check(ServerRateLimiter.isAdminHttpAuthorized(new StubHttpExchange("203.0.113.99", hTok)), "Đúng X-Admin-Token phải được phép");
            Headers hBad = new Headers(); hBad.add("X-Admin-Token", "wrong");
            check(!ServerRateLimiter.isAdminHttpAuthorized(new StubHttpExchange("203.0.113.99", hBad)), "Sai X-Admin-Token phải 403");

            byte[] okBody = ServerRateLimiter.readLimitedBody(new ByteArrayInputStream(new byte[]{1, 2, 3}), 16);
            check(okBody.length == 3, "readLimitedBody <= max phải trả đủ bytes");
            boolean threw = false;
            try { ServerRateLimiter.readLimitedBody(new ByteArrayInputStream(new byte[32]), 16); } catch (IOException expected) { threw = true; }
            check(threw, "readLimitedBody > max phải ném IOException");
        } finally {
            if (prevTok == null) System.clearProperty("tlr.adminToken");
            else System.setProperty("tlr.adminToken", prevTok);
        }
    }

    private static void testCoordAndChatSanitize() {
        DataMain.MapDef md = new DataMain.MapDef(); md.pixelW = 2000; md.pixelH = 1200;
        check(ServerRateLimiter.isValidMapCoord(500f, 300f, md), "Tọa độ hợp lệ phải pass");
        check(ServerRateLimiter.isValidMapCoord(-200f, -100f, md), "Biên rơi -200px phải pass để rescue");
        check(!ServerRateLimiter.isValidMapCoord(Float.NaN, 300f, md), "NaN phải bị chặn");
        check(!ServerRateLimiter.isValidMapCoord(500f, Float.POSITIVE_INFINITY, md), "Infinity phải bị chặn");
        check(!ServerRateLimiter.isValidMapCoord(-500f, 300f, md) && !ServerRateLimiter.isValidMapCoord(2500f, 300f, md), "Ngoài biên X phải bị chặn");
        check(!ServerRateLimiter.isValidMapCoord(500f, 3000f, md), "Ngoài biên Y phải bị chặn");

        check("hiworld".equals(ServerRateLimiter.sanitizeChatText("  hi\r\n\0world  ", 160)), "Phải xóa ký tự điều khiển");
        check(ServerRateLimiter.sanitizeChatText("a".repeat(220), 160).length() == 160, "Phải cắt chat tối đa 160 ký tự");
    }

    private static void testMobDropPickupRange() {
        check(MobDropPickupManager.MAX_PICKUP_RANGE_PX == 340f, "MAX_PICKUP_RANGE_PX phải là 340f");
        GameWorld.ZoneInstance z = GameWorld.getZone(1, (byte) 0);
        z.drops.clear();
        try {
            PlayerAccount p = new PlayerAccount();
            p.initCharacter("PickTester", 3);
            p.playerId = 880199; p.mapId = 1; p.zoneId = 0; p.gold = 0L;
            java.util.List<GameWorld.GroundDrop> list = new java.util.ArrayList<>();
            MobDropPickupManager.spawnDrop(z, list, 170, 1, 500L, 1000f, 500f, p.playerId, System.currentTimeMillis());
            GameWorld.GroundDrop gd = list.get(0);

            p.x = 1400f; p.y = 500f;
            check(!MobDropPickupManager.isWithinPickupRange(p, gd), ">340px phải trả false");
            MobDropPickupManager.handlePickItem(p, gd.dropId);
            check(z.drops.containsKey(gd.dropId) && p.gold == 0L, ">340px không được nhặt và phải giữ nguyên drop");

            p.x = 1200f; p.y = 500f;
            check(MobDropPickupManager.isWithinPickupRange(p, gd), "<=340px phải trả true");
            MobDropPickupManager.handlePickItem(p, gd.dropId);
            check(!z.drops.containsKey(gd.dropId) && p.gold == 500L, "<=340px phải nhặt thành công");
        } finally {
            z.drops.clear();
            PickupAntiSpamGuard.onPlayerRemoved(880199);
        }
    }

    private static void testWsTcpBridgeHardening() {
        check(WsTcpBridge.MAX_WS_FRAME_BYTES == 65536, "MAX_WS_FRAME_BYTES phải là 65536");
        check(WsTcpBridge.MAX_TOTAL_CONNECTIONS == 1500, "MAX_TOTAL_CONNECTIONS phải là 1500");
        check(WsTcpBridge.MAX_CONNECTIONS_PER_IP == 32, "MAX_CONNECTIONS_PER_IP phải là 32");
        check("203.0.113.10".equals(WsTcpBridge.parseRealIpFromHeaders("GET / HTTP/1.1\r\nCF-Connecting-IP: 203.0.113.10\r\nX-Forwarded-For: 1.1.1.1\r\n\r\n", "127.0.0.1")), "Ưu tiên CF-Connecting-IP");
        check("198.51.100.7".equals(WsTcpBridge.parseRealIpFromHeaders("GET / HTTP/1.1\r\nX-Forwarded-For: 198.51.100.7, 10.0.0.1\r\n\r\n", "127.0.0.1")), "Fallback X-Forwarded-For");
        check("192.0.2.5".equals(WsTcpBridge.parseRealIpFromHeaders("GET / HTTP/1.1\r\n\r\n", "192.0.2.5\r\n")), "Fallback remoteIp sạch");

        byte[] raw = "POST /api/reload HTTP/1.1\r\nHost: localhost\r\nConnection: keep-alive\r\nKeep-Alive: timeout=15\r\nX-Tlr-Proxied-Ip: 127.0.0.1\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1);
        String injected = new String(WsTcpBridge.injectProxiedIpHeader(raw, "203.0.113.8"), StandardCharsets.ISO_8859_1);
        check(injected.contains("Connection: close\r\nX-Tlr-Proxied-Ip: 203.0.113.8\r\n\r\n")
            && !injected.toLowerCase().contains("keep-alive")
            && !injected.contains("X-Tlr-Proxied-Ip: 127.0.0.1"),
            "Phải lọc Connection/Keep-Alive cũ và chèn Connection: close + X-Tlr-Proxied-Ip chuẩn");
    }

    private static void testPlayerSaveSchedulerAtomic() throws Exception {
        Path prevSaveDir = PlayerAccount.saveDir;
        Path tmpDir = Files.createTempDirectory("tlr_save_smoke_");
        try {
            PlayerAccount.saveDir = tmpDir;
            PlayerSaveScheduler.start();
            check(PlayerSaveScheduler.isRunning(), "PlayerSaveScheduler phải đang chạy");

            PlayerAccount pa = new PlayerAccount();
            pa.username = "smoke_sched_u1";
            pa.initCharacter("SchedHero", 1);
            pa.gold = 12345L;
            pa.save();
            pa.save();
            check(PlayerSaveScheduler.getPendingCount() == 1, "Dirty coalesce phải gộp còn 1");
            int flushed = PlayerSaveScheduler.flushDirty();
            Path jsonFile = tmpDir.resolve("smoke_sched_u1.json");
            check(flushed == 1 && PlayerSaveScheduler.getPendingCount() == 0 && Files.isRegularFile(jsonFile), "flushDirty phải ghi ra .json");
            check(!Files.exists(tmpDir.resolve("smoke_sched_u1.json.tmp")), "Không được để sót file .tmp");
            PlayerAccount loaded1 = PlayerAccount.loadFromJson(jsonFile);
            check(loaded1 != null && loaded1.gold == 12345L, "JSON đọc lại phải khớp 12345 Vàng");

            pa.gold = 99999L;
            pa.save();
            check(PlayerSaveScheduler.getPendingCount() == 1, "Lần save thứ 2 phải đưa lại vào dirty set");
            pa.saveNow();
            check(PlayerSaveScheduler.getPendingCount() == 0, "saveNow phải xóa khỏi dirty set ngay");
            PlayerAccount loaded2 = PlayerAccount.loadFromJson(jsonFile);
            check(loaded2 != null && loaded2.gold == 99999L && pa.saveImmediate(), "saveNow phải ghi ngay lập tức 99999 Vàng");
        } finally {
            PlayerSaveScheduler.shutdownForTest();
            PlayerAccount.saveDir = prevSaveDir;
            try (Stream<Path> walk = Files.walk(tmpDir)) {
                walk.sorted(Comparator.reverseOrder()).forEach(p -> { try { Files.deleteIfExists(p); } catch (IOException ignored) {} });
            }
        }
    }

    private static void testSkillRebuildAndNoMutate() throws Exception {
        PlayerAccount p = new PlayerAccount();
        p.initCharacter("SkillSafe", 1);
        int origSize = p.skills.size();
        check(origSize > 0, "Nhân vật mới phải có skill");
        java.io.ByteArrayOutputStream bEmpty = new java.io.ByteArrayOutputStream(), bFull = new java.io.ByteArrayOutputStream();
        PacketWriter.writePlayerDataDivery(new java.io.DataOutputStream(bEmpty), p, true, (byte) 0, true);
        PacketWriter.writePlayerDataDivery(new java.io.DataOutputStream(bFull), p, true, (byte) 0, false);
        PacketWriter.sendForceSkillListRebuild(null, p);
        check(p.skills.size() == origSize && bEmpty.size() < bFull.size(), "forceEmptySkills và sendForceSkillListRebuild không được xóa p.skills");
    }

    private static void verifyAehFontContract(Path root) throws Exception {
        String aehSrc = Files.readString(root.resolve("Client/patch_src/aeh.java"), StandardCharsets.UTF_8);
        check(aehSrc.contains("nro_x4/fontsys/barmeneb"), "aeh.java phải dùng nro_x4/fontsys/barmeneb");
        check(aehSrc.contains("effLineHeight"), "aeh.java phải giữ effLineHeight");
        check(aehSrc.contains("fonts/damage/damage.fnt") && aehSrc.contains("fonts/miss/miss.fnt")
            && aehSrc.contains("fonts/exp/exp.fnt") && aehSrc.contains("fonts/crit/crit.fnt"),
            "aeh.java phải giữ đủ 4 combat .fnt fonts");
        verifyLoginOverrideAndThreadSafety(root);
    }

    private static void verifyLoginOverrideAndThreadSafety(Path root) throws Exception {
        PlayerAccount acc = new PlayerAccount();
        acc.initCharacter("OverrideTest", 1);
        long t0 = 5_000_000L;
        acc.itemBuffUntilMs.put(306, t0 + 600_000L);
        acc.levelCapUnlockUntilMs = t0 + 18_000_000L;
        acc.freezeItemBuffTimersOnLogout(t0 + 200_000L);
        acc.resumeItemBuffTimersOnLogin(t0 + 205_000L);
        long buffRem = acc.itemBuffUntilMs.getOrDefault(306, 0L) - (t0 + 205_000L);
        long capRem = acc.levelCapUnlockUntilMs - (t0 + 205_000L);
        check(buffRem == 400_000L, "Login đè freeze/resume phải giữ đúng 400s buff còn lại (thực tế: " + buffRem + ")");
        check(capRem == 17_800_000L, "Login đè freeze/resume phải giữ đúng 17800s mở cấp (thực tế: " + capRem + ")");
        String mainSrc = Files.readString(root.resolve("Server/src/tlr/server/TlrServerMain.java"), StandardCharsets.UTF_8);
        String pwSrc = Files.readString(root.resolve("Server/src/tlr/server/PacketWriter.java"), StandardCharsets.UTF_8);
        check(mainSrc.contains("if (acc.hasCharacter) acc.freezeItemBuffTimersOnLogout(now);"), "TlrServerMain phải freeze buff trước khi login đè");
        check(pwSrc.contains("optSnap = new ArrayList<>(item.options)"), "PacketWriter.writeItem phải snapshot item.options chống TOCTOU");
    }

    private static final class StubHttpExchange extends HttpExchange {
        private final InetSocketAddress remote;
        private final Headers reqHeaders;
        private final Headers respHeaders = new Headers();
        StubHttpExchange(String ip, Headers h) { this.remote = new InetSocketAddress(ip, 50000); this.reqHeaders = h; }
        @Override public Headers getRequestHeaders() { return reqHeaders; }
        @Override public Headers getResponseHeaders() { return respHeaders; }
        @Override public URI getRequestURI() { return URI.create("/api/reload"); }
        @Override public String getRequestMethod() { return "POST"; }
        @Override public HttpContext getHttpContext() { return null; }
        @Override public void close() {}
        @Override public InputStream getRequestBody() { return InputStream.nullInputStream(); }
        @Override public OutputStream getResponseBody() { return OutputStream.nullOutputStream(); }
        @Override public void sendResponseHeaders(int rCode, long responseLength) {}
        @Override public InetSocketAddress getRemoteAddress() { return remote; }
        @Override public int getResponseCode() { return 200; }
        @Override public InetSocketAddress getLocalAddress() { return new InetSocketAddress("127.0.0.1", 7551); }
        @Override public String getProtocol() { return "HTTP/1.1"; }
        @Override public Object getAttribute(String name) { return null; }
        @Override public void setAttribute(String name, Object value) {}
        @Override public void setStreams(InputStream i, OutputStream o) {}
        @Override public HttpPrincipal getPrincipal() { return null; }
    }
}
