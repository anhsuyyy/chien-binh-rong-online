package tlr.server;

import com.esotericsoftware.kryonet.Connection;
import com.esotericsoftware.kryonet.Listener;
import com.esotericsoftware.kryonet.Server;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.*;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;

public final class TlrServerMain {
    public static final int TCP_PORT = Integer.getInteger("tlr.port", 7550);
    public static final int HTTP_PORT = Integer.getInteger("tlr.httpPort", 7551);
    public static final int WS_BRIDGE_PORT = Integer.getInteger("tlr.wsPort", 7552);

    private static Path baseDir;
    private static Path versionsDir;
    private static Path studioJsonPath;
    private static final Map<Integer, PlayerAccount> CONN_PLAYERS = new ConcurrentHashMap<>();
    private static final Map<Integer, String> CONN_CAPTCHA = new ConcurrentHashMap<>();
    private static final Object WORLD_RELOAD_LOCK = new Object();

    static Collection<PlayerAccount> getOnlinePlayers() {
        return CONN_PLAYERS.values();
    }

    static Path resolveDataFile(String fileName) {
        if (baseDir != null) return baseDir.resolve("data").resolve(fileName);
        if (Files.isDirectory(Paths.get("data/versions"))) return Paths.get("data").resolve(fileName).toAbsolutePath().normalize();
        return Paths.get("Server/data").resolve(fileName).toAbsolutePath().normalize();
    }

    public static void main(String[] args) throws Exception {
        System.setOut(new PrintStream(System.out, true, StandardCharsets.UTF_8));
        System.setErr(new PrintStream(System.err, true, StandardCharsets.UTF_8));

        String configuredDir = System.getProperty("tlr.serverDir");
        if (configuredDir != null && !configuredDir.trim().isEmpty()) {
            baseDir = Paths.get(configuredDir.trim()).toAbsolutePath().normalize();
        } else if (Files.isDirectory(Paths.get("data/versions"))) {
            baseDir = Paths.get(".").toAbsolutePath().normalize();
        } else if (Files.isDirectory(Paths.get("Server/data/versions"))) {
            baseDir = Paths.get("Server").toAbsolutePath().normalize();
        } else {
            baseDir = Paths.get("d:/VibeCode/TLR/Server").toAbsolutePath().normalize();
        }
        versionsDir = baseDir.resolve("data/versions");
        studioJsonPath = baseDir.resolve("data/studio-overrides.json");

        DataMain.loadAll(versionsDir, studioJsonPath);
        WorldConfig.buildWorld();
        PlayerAccount.initStorage(baseDir.resolve("data/players"));
        if (FeatureFlags.ENABLE_CLAN_SYSTEM) ClanDataStore.loadAll();
        if (FeatureFlags.ENABLE_DOANH_TRAI) DoanhTraiDailyStore.load();
        if (FeatureFlags.ENABLE_MAILBOX) MailboxDataStore.load();
        if (FeatureFlags.ENABLE_WELFARE) WelfareDataStore.loadGiftcodes();
        if (FeatureFlags.ENABLE_BLACK_STAR_EVENT) BlackStarEventManager.load();
        if (FeatureFlags.ENABLE_MARTIAL_ARTS_ARENA) MartialArtsArenaManager.load();
        if (FeatureFlags.ENABLE_CONSIGNMENT) ConsignmentDataStore.load();
        if (FeatureFlags.ENABLE_PASSWORD2) Password2Manager.load();
        if (FeatureFlags.ENABLE_TITLES_WINGS) RankingTitleRewardManager.load();
        if (FeatureFlags.ENABLE_SERVER_ANTI_SPAM) PlayerSaveScheduler.start();
        GameWorld.init();

        ResourceSyncService.init(
            baseDir,
            versionsDir,
            newHash -> notifyOnlineResourceUpdate(newHash),
            () -> reloadServerResourcesAndData("Tự động cập nhật dữ liệu version_* từ Server!", false)
        );

        startHttpServer();
        startKryoServer();
        WsTcpBridge.start(WS_BRIDGE_PORT, TCP_PORT, HTTP_PORT);
    }

    private static String resolveHttpRootForConnection(Connection conn) {
        try {
            String customHttp = System.getProperty("tlr.publicHttp", System.getenv("TLR_PUBLIC_HTTP"));
            if (customHttp != null && !customHttp.trim().isEmpty()) {
                String trimmed = customHttp.trim();
                return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
            }
            if (conn != null) {
                InetSocketAddress remoteAddr = conn.getRemoteAddressTCP();
                if (remoteAddr != null) {
                    String publicHttps = WsTcpBridge.getPublicHttpsForRemotePort(remoteAddr.getPort());
                    if (publicHttps != null && !publicHttps.isEmpty()) {
                        return publicHttps;
                    }
                    if (remoteAddr.getAddress() != null && remoteAddr.getAddress().isLoopbackAddress()) {
                        return "http://127.0.0.1:" + HTTP_PORT;
                    }
                }
            }
            String vpsHost = System.getProperty("tlr.publicHost", System.getenv("VPS_IP"));
            if (vpsHost != null && !vpsHost.trim().isEmpty()) {
                return "http://" + vpsHost.trim() + ":" + HTTP_PORT;
            }
            byte[] remoteBytes = (conn != null && conn.getRemoteAddressTCP() != null && conn.getRemoteAddressTCP().getAddress() != null)
                ? conn.getRemoteAddressTCP().getAddress().getAddress()
                : null;
            String bestLanIp = null;
            java.util.Enumeration<java.net.NetworkInterface> nics = java.net.NetworkInterface.getNetworkInterfaces();
            while (nics != null && nics.hasMoreElements()) {
                java.net.NetworkInterface nic = nics.nextElement();
                if (!nic.isUp() || nic.isLoopback() || nic.isVirtual()) continue;
                java.util.Enumeration<java.net.InetAddress> addrs = nic.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    java.net.InetAddress ia = addrs.nextElement();
                    if (ia instanceof java.net.Inet4Address && !ia.isLoopbackAddress()) {
                        byte[] lb = ia.getAddress();
                        String ipStr = ia.getHostAddress();
                        if (remoteBytes != null && remoteBytes.length == 4
                            && lb[0] == remoteBytes[0] && lb[1] == remoteBytes[1] && lb[2] == remoteBytes[2]) {
                            return "http://" + ipStr + ":" + HTTP_PORT;
                        }
                        if (bestLanIp == null && ia.isSiteLocalAddress()) {
                            bestLanIp = ipStr;
                        }
                    }
                }
            }
            if (bestLanIp != null) {
                return "http://" + bestLanIp + ":" + HTTP_PORT;
            }
        } catch (Throwable ignored) {}
        return "http://127.0.0.1:" + HTTP_PORT;
    }

    public static synchronized void reloadServerResourcesAndData(String toastMsg) {
        reloadServerResourcesAndData(toastMsg, true);
    }

    public static synchronized void reloadServerResourcesAndData(String toastMsg, boolean scanAssets) {
        try {
            boolean mapChanged;
            synchronized (WORLD_RELOAD_LOCK) {
                int oldMapVer = DataMain.mapVersion;
                if (scanAssets) ResourceSyncService.scanNow(false);
                DataMain.loadAll(versionsDir, studioJsonPath);
                WorldConfig.buildWorld();
                GameWorld.reloadWorldSpawns();
                mapChanged = (DataMain.mapVersion != oldMapVer);
            }
            for (PlayerAccount p : CONN_PLAYERS.values()) {
                if (p.hasCharacter && p.conn != null && p.conn.isConnected()) {
                    String connBaseHttp = resolveHttpRootForConnection(p.conn) + "/update-version/";
                    p.syncSkillsWithConfig();
                    p.recalcStats(false);
                    p.saveNow();
                    PacketWriter.send(p.conn, 21, out -> out.writeUTF(connBaseHttp + "version_skill"));
                    if (mapChanged) {
                        PacketWriter.send(p.conn, 36, out -> out.writeUTF(connBaseHttp + "version_map"));
                    }
                    PacketWriter.sendForceSkillListRebuild(p.conn, p);
                    new Timer(true).schedule(new TimerTask() {
                        @Override
                        public void run() {
                            if (p.conn != null && p.conn.isConnected()) {
                                PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
                            }
                        }
                    }, 400L);
                    if (toastMsg != null && !toastMsg.isEmpty()) {
                        PacketWriter.sendToast(p.conn, toastMsg);
                    }
                }
            }
        } catch (Exception e) {
            System.err.println("[TlrServerMain] reloadServerResourcesAndData error: " + e);
            throw (e instanceof RuntimeException) ? (RuntimeException) e : new RuntimeException(e);
        }
    }

    private static void notifyOnlineResourceUpdate(String newHash) {
        for (PlayerAccount p : CONN_PLAYERS.values()) {
            if (p.hasCharacter && p.conn != null && p.conn.isConnected()) {
                PacketWriter.sendToast(p.conn, "Server vừa cập nhật Resource mới [" + newHash.substring(0, 6) + "] - đang tự động đồng bộ!");
            }
        }
    }

    public static void broadcastWorldNotice(String message) {
        if (message == null || message.isEmpty()) return;
        for (PlayerAccount online : CONN_PLAYERS.values()) {
            if (online != null && online.hasCharacter && online.conn != null && online.conn.isConnected()) {
                PacketWriter.send(online.conn, 5, out -> {
                    out.writeByte(2);
                    out.writeInt(0);
                    out.writeUTF("THÔNG BÁO");
                    out.writeUTF(message);
                });
            }
        }
    }

    private static void startHttpServer() throws Exception {
        HttpServer http = HttpServer.create(new InetSocketAddress("0.0.0.0", HTTP_PORT), 0);
        http.setExecutor(Executors.newFixedThreadPool(6));
        ResourceSyncService.registerHttpRoutes(http);
        ClientResourcePackService.registerHttpRoutes(http, baseDir);
        if (FeatureFlags.ENABLE_PLAYER_POWER_RANKING) PlayerPowerRankingManager.registerHttpRoutes(http);

        http.createContext("/resources/", ex -> {
            String rel = ex.getRequestURI().getPath().substring("/resources/".length());
            Path file = ResourceSyncService.resolveVirtualPath(rel);
            if (file == null || !Files.isRegularFile(file)) {
                ex.sendResponseHeaders(404, -1);
                ex.close();
                return;
            }
            byte[] bytes = ResourceSyncService.normalizeAssetBytes(rel, Files.readAllBytes(file));
            ex.getResponseHeaders().set("Content-Type", "application/octet-stream");
            ex.sendResponseHeaders(200, bytes.length);
            ex.getResponseBody().write(bytes);
            ex.close();
        });

        http.createContext("/update-version/", ex -> {
            String name = ex.getRequestURI().getPath().substring("/update-version/".length());
            Path file = versionsDir.resolve(name).normalize();
            if (!file.startsWith(versionsDir) || !Files.exists(file)) {
                ex.sendResponseHeaders(404, -1);
                ex.close();
                return;
            }
            byte[] bytes = Files.readAllBytes(file);
            ex.getResponseHeaders().set("Content-Type", "application/octet-stream");
            ex.sendResponseHeaders(200, bytes.length);
            ex.getResponseBody().write(bytes);
            ex.close();
        });

        http.createContext("/api/status", ex -> {
            addCors(ex);
            if ("OPTIONS".equalsIgnoreCase(ex.getRequestMethod())) { ex.sendResponseHeaders(204, -1); ex.close(); return; }
            String serverMode = System.getProperty("tlr.serverMode", "Online");
            String json = String.format(Locale.US,
                "{\"ok\":true,\"mode\":\"%s\",\"tcpPort\":%d,\"httpPort\":%d,\"accounts\":%d,\"online\":%d,\"maps\":%d,\"items\":%d,\"skills\":%d,\"mobs\":%d,\"bosses\":%d,\"resourceCount\":%d,\"resourceHash\":\"%s\",\"expMultiplier\":%.2f,\"dropMultiplier\":%.2f,\"unlockAllMaps\":%s}",
                serverMode.replace("\"", "'"),
                TCP_PORT, HTTP_PORT, PlayerAccount.ACCOUNTS.size(), CONN_PLAYERS.size(),
                DataMain.MAPS.size(), DataMain.ITEMS.size(), DataMain.SKILLS.size(), DataMain.MOBS.size(),
                GameWorld.ACTIVE_WORLD_BOSSES.size(), ResourceSyncService.getAssetCount(), ResourceSyncService.getGlobalHash(),
                DataMain.studioExpMultiplier, DataMain.studioDropMultiplier, DataMain.studioUnlockAllMaps
            );
            sendJson(ex, 200, json);
        });

        http.createContext("/api/register", ex -> {
            addCors(ex);
            if ("OPTIONS".equalsIgnoreCase(ex.getRequestMethod())) { ex.sendResponseHeaders(204, -1); ex.close(); return; }
            if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) {
                sendJson(ex, 405, "{\"ok\":false,\"error\":\"Chỉ hỗ trợ phương thức POST!\"}");
                return;
            }
            try {
                long now = System.currentTimeMillis();
                String clientIp = FeatureFlags.ENABLE_SERVER_ANTI_SPAM ? ServerRateLimiter.resolveHttpClientIp(ex) : "";
                if (FeatureFlags.ENABLE_SERVER_ANTI_SPAM && !ServerRateLimiter.checkAuthBurstAllowed(clientIp, now)) { sendJson(ex, 429, "{\"ok\":false,\"error\":\"Thao tác quá nhanh, thử lại sau!\"}"); return; }
                if (FeatureFlags.ENABLE_SERVER_ANTI_SPAM && !ServerRateLimiter.checkRegisterQuotaAllowed(clientIp, now)) { sendJson(ex, 429, "{\"ok\":false,\"error\":\"IP đã đạt giới hạn đăng ký (3 tài khoản/10 phút)!\"}"); return; }
                String body = new String(ServerRateLimiter.readLimitedBody(ex.getRequestBody(), 4096), StandardCharsets.UTF_8);
                com.badlogic.gdx.utils.JsonValue jv = new com.badlogic.gdx.utils.JsonReader().parse(body);
                String user = jv != null ? jv.getString("username", "").trim() : "";
                String pass = jv != null ? jv.getString("password", "") : "";
                if (!user.matches("^[a-zA-Z0-9_]{3,20}$")) {
                    sendJson(ex, 400, "{\"ok\":false,\"error\":\"Tên tài khoản phải từ 3-20 ký tự (chỉ chữ không dấu, số hoặc dấu _).\"}");
                    return;
                }
                if (pass == null || pass.length() < 4 || pass.length() > 32) {
                    sendJson(ex, 400, "{\"ok\":false,\"error\":\"Mật khẩu phải từ 4-32 ký tự!\"}");
                    return;
                }
                String key = user.toLowerCase(Locale.ROOT);
                synchronized (PlayerAccount.ACCOUNTS) {
                    if (PlayerAccount.ACCOUNTS.containsKey(key)) {
                        sendJson(ex, 409, "{\"ok\":false,\"error\":\"Tài khoản [" + user + "] đã có người đăng ký!\"}");
                        return;
                    }
                    PlayerAccount acc = new PlayerAccount();
                    acc.username = key;
                    acc.password = pass;
                    acc.hasCharacter = false;
                    PlayerAccount.ACCOUNTS.put(key, acc);
                    acc.saveNow();
                }
                if (FeatureFlags.ENABLE_SERVER_ANTI_SPAM) ServerRateLimiter.recordRegisterSuccess(clientIp, now);
                sendJson(ex, 200, "{\"ok\":true,\"username\":\"" + key + "\",\"totalAccounts\":" + PlayerAccount.ACCOUNTS.size() + ",\"message\":\"Đăng ký tài khoản [" + key + "] thành công! Vào game chọn SV Promax để đăng nhập.\"}");
            } catch (Exception e) {
                sendJson(ex, 500, "{\"ok\":false,\"error\":\"Lỗi xử lý đăng ký: " + String.valueOf(e.getMessage()).replace("\"", "'") + "\"}");
            }
        });

        http.createContext("/api/change-password", ex -> {
            addCors(ex);
            if ("OPTIONS".equalsIgnoreCase(ex.getRequestMethod())) { ex.sendResponseHeaders(204, -1); ex.close(); return; }
            if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) {
                sendJson(ex, 405, "{\"ok\":false,\"error\":\"Chỉ hỗ trợ phương thức POST!\"}");
                return;
            }
            try {
                long now = System.currentTimeMillis();
                String clientIp = FeatureFlags.ENABLE_SERVER_ANTI_SPAM ? ServerRateLimiter.resolveHttpClientIp(ex) : "";
                if (FeatureFlags.ENABLE_SERVER_ANTI_SPAM && !ServerRateLimiter.checkAuthBurstAllowed(clientIp, now)) { sendJson(ex, 429, "{\"ok\":false,\"error\":\"Thao tác quá nhanh, thử lại sau!\"}"); return; }
                String body = new String(ServerRateLimiter.readLimitedBody(ex.getRequestBody(), 4096), StandardCharsets.UTF_8);
                com.badlogic.gdx.utils.JsonValue jv = new com.badlogic.gdx.utils.JsonReader().parse(body);
                String user = jv != null ? jv.getString("username", "").trim().toLowerCase(Locale.ROOT) : "";
                String oldP = jv != null ? jv.getString("oldPassword", "") : "";
                String newP = jv != null ? jv.getString("newPassword", "") : "";
                if (newP == null || newP.length() < 4 || newP.length() > 32) { sendJson(ex, 400, "{\"ok\":false,\"error\":\"Mật khẩu mới phải từ 4-32 ký tự!\"}"); return; }
                long lockSec = FeatureFlags.ENABLE_SERVER_ANTI_SPAM ? ServerRateLimiter.getLoginLockRemainingSec(clientIp, user, now) : 0L;
                if (lockSec > 0L) { sendJson(ex, 429, "{\"ok\":false,\"error\":\"Nhập sai quá 5 lần! Thử lại sau " + lockSec + " giây.\"}"); return; }
                synchronized (PlayerAccount.ACCOUNTS) {
                    PlayerAccount acc = PlayerAccount.ACCOUNTS.get(user);
                    if (acc == null || !acc.password.equals(oldP)) {
                        if (FeatureFlags.ENABLE_SERVER_ANTI_SPAM) ServerRateLimiter.recordLoginFailure(clientIp, user, now);
                        sendJson(ex, 401, "{\"ok\":false,\"error\":\"Tài khoản hoặc mật khẩu hiện tại không đúng!\"}");
                        return;
                    }
                    if (FeatureFlags.ENABLE_SERVER_ANTI_SPAM) ServerRateLimiter.clearLoginFailure(clientIp, user);
                    acc.password = newP; acc.saveNow();
                }
                sendJson(ex, 200, "{\"ok\":true,\"message\":\"Đổi mật khẩu tài khoản [" + user + "] thành công!\"}");
            } catch (Exception e) {
                sendJson(ex, 500, "{\"ok\":false,\"error\":\"Lỗi đổi mật khẩu: " + String.valueOf(e.getMessage()).replace("\"", "'") + "\"}");
            }
        });

        http.createContext("/api/world-spawns", ex -> {
            addCors(ex);
            if ("OPTIONS".equalsIgnoreCase(ex.getRequestMethod())) { ex.sendResponseHeaders(204, -1); ex.close(); return; }
            try {
                sendJson(ex, 200, buildWorldSpawnsJson());
            } catch (Exception e) {
                sendJson(ex, 500, "{\"ok\":false,\"error\":" + StudioDataExportService.q(String.valueOf(e.getMessage())) + "}");
            }
        });

        http.createContext("/api/studio-meta", StudioDataExportService::handleStudioMeta);

        http.createContext("/api/reload", ex -> {
            addCors(ex);
            if ("OPTIONS".equalsIgnoreCase(ex.getRequestMethod())) { ex.sendResponseHeaders(204, -1); ex.close(); return; }
            if (FeatureFlags.ENABLE_SERVER_ANTI_SPAM && !ServerRateLimiter.isAdminHttpAuthorized(ex)) { sendJson(ex, 403, "{\"ok\":false,\"error\":\"Forbidden\"}"); return; }
            try {
                String q = ex.getRequestURI().getQuery();
                boolean dataOnly = q != null && q.contains("dataOnly=1");
                reloadServerResourcesAndData("Đã đồng bộ thiết lập và Resource từ Server!", !dataOnly);
                sendJson(ex, 200, "{\"ok\":true,\"reloadedOnline\":" + CONN_PLAYERS.size() + ",\"resourceCount\":" + ResourceSyncService.getAssetCount() + ",\"resourceHash\":\"" + ResourceSyncService.getGlobalHash() + "\"}");
            } catch (Exception e) {
                sendJson(ex, 500, "{\"ok\":false,\"error\":" + StudioDataExportService.q(String.valueOf(e.getMessage())) + "}");
            }
        });

        http.createContext("/api/account/hot-reload", StudioAccountApiHandler::handleHotReload);

        http.createContext("/api/boss/force-spawn", ex -> {
            addCors(ex);
            if ("OPTIONS".equalsIgnoreCase(ex.getRequestMethod())) { ex.sendResponseHeaders(204, -1); ex.close(); return; }
            if (FeatureFlags.ENABLE_SERVER_ANTI_SPAM && !ServerRateLimiter.isAdminHttpAuthorized(ex)) { sendJson(ex, 403, "{\"ok\":false,\"error\":\"Forbidden\"}"); return; }
            try {
                if (!FeatureFlags.ENABLE_WORLD_BOSSES) {
                    sendJson(ex, 403, "{\"ok\":false,\"error\":\"Hệ thống Boss Thế Giới đang tạm tắt (ENABLE_WORLD_BOSSES=false)\"}");
                    return;
                }
                String body = new String(ServerRateLimiter.readLimitedBody(ex.getRequestBody(), 65536), StandardCharsets.UTF_8);
                com.badlogic.gdx.utils.JsonValue jv = new com.badlogic.gdx.utils.JsonReader().parse(body);
                int bossId = jv != null ? jv.getInt("id", 0) : 0;
                WorldConfig.WorldBossSpec spec = null;
                synchronized (WORLD_RELOAD_LOCK) {
                    for (WorldConfig.WorldBossSpec bs : WorldConfig.WORLD_BOSSES) {
                        if (bs.id == bossId) { spec = bs; break; }
                    }
                }
                if (spec != null && !BossRuntime.isWorldBossSpecEnabled(spec)) {
                    String reason = BossRuntime.isBrolyBossSpec(spec)
                        ? "Boss Broly đang tạm khóa (ENABLE_BROLY_BOSSES=false)"
                        : (BossRuntime.isBlackStarBossSpec(spec)
                            ? "Boss Ngọc Rồng Sao Đen đang tạm khóa (ENABLE_BLACK_STAR_BOSSES=false)"
                            : "Boss đang bị khóa cờ cấu hình");
                    sendJson(ex, 403, "{\"ok\":false,\"error\":\"" + reason + "\"}");
                    return;
                }
                BossAiManager.BossRuntime rt = BossAiManager.getRuntimeByWorldBossId(bossId);
                if (rt == null) {
                    sendJson(ex, 404, "{\"ok\":false,\"error\":\"Không tìm thấy Boss ID #" + bossId + "\"}");
                    return;
                }
                BossAiManager.forceSpawnNow(rt);
                sendJson(ex, 200, "{\"ok\":true,\"id\":" + bossId + ",\"mapId\":" + rt.actor.mapId + ",\"zoneId\":" + rt.actor.zoneId + ",\"name\":\"" + rt.actor.name.replace("\"", "'") + "\"}");
            } catch (Exception e) {
                sendJson(ex, 500, "{\"ok\":false,\"error\":\"" + String.valueOf(e.getMessage()).replace("\"", "'") + "\"}");
            }
        });

        http.start();
        System.out.println("[TLR HTTP] Ready at http://127.0.0.1:" + HTTP_PORT);
    }

    static void addCors(HttpExchange ex) {
        ex.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        ex.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        ex.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type, X-Admin-Token");
    }

    static String buildWorldSpawnsJson() {
        synchronized (WORLD_RELOAD_LOCK) {
            StringBuilder sb = new StringBuilder(65536);
        sb.append("{\"ok\":true,\"maps\":{");
        boolean firstMap = true;
        for (Integer mid : DataMain.MAPS.keySet()) {
            if (!firstMap) sb.append(',');
            firstMap = false;
            sb.append('"').append(mid).append("\":{\"mobs\":[");
            List<WorldConfig.MobSpawnSpec> mobs = WorldConfig.MAP_MOBS.getOrDefault(mid, Collections.emptyList());
            for (int i = 0; i < mobs.size(); i++) {
                if (i > 0) sb.append(',');
                WorldConfig.MobSpawnSpec m = mobs.get(i);
                sb.append(String.format(Locale.US,
                    "{\"mobTemplateId\":%d,\"variantId\":%d,\"x\":%.1f,\"y\":%.1f,\"level\":%d,\"maxHp\":%d}",
                    m.mobTemplateId, m.variantId, m.x, m.y, m.level, m.maxHp));
            }
            sb.append("],\"npcs\":[");
            List<WorldConfig.NpcSpawnSpec> npcs = WorldConfig.MAP_NPCS.getOrDefault(mid, Collections.emptyList());
            for (int i = 0; i < npcs.size(); i++) {
                if (i > 0) sb.append(',');
                WorldConfig.NpcSpawnSpec n = npcs.get(i);
                sb.append(String.format(Locale.US,
                    "{\"npcTemplateId\":%d,\"x\":%.1f,\"y\":%.1f,\"w\":%.1f,\"h\":%.1f}",
                    n.npcTemplateId, n.x, n.y, n.w, n.h));
            }
            sb.append("],\"waypoints\":[");
            List<WorldConfig.WaypointSpec> wps = WorldConfig.MAP_WAYPOINTS.getOrDefault(mid, Collections.emptyList());
            for (int i = 0; i < wps.size(); i++) {
                if (i > 0) sb.append(',');
                WorldConfig.WaypointSpec w = wps.get(i);
                sb.append(String.format(Locale.US,
                    "{\"id\":%d,\"toMapId\":%d,\"name\":\"%s\",\"x\":%.1f,\"y\":%.1f,\"enterOnClick\":%s}",
                    w.id, w.toMapId, w.name.replace("\"", "'"), w.x, w.y, w.enterOnClick));
            }
            sb.append("]}");
        }
        sb.append("},\"bosses\":[");
        long nowMs = System.currentTimeMillis();
        for (int i = 0; i < WorldConfig.WORLD_BOSSES.size(); i++) {
            if (i > 0) sb.append(',');
            WorldConfig.WorldBossSpec bs = WorldConfig.WORLD_BOSSES.get(i);
            BossAiManager.BossRuntime rt = BossAiManager.getRuntimeByWorldBossId(bs.id);
            GameWorld.LiveMob m = rt != null ? rt.mob : null;
            int liveMap = rt != null ? rt.actor.mapId : bs.mapId;
            int liveZone = rt != null ? rt.actor.zoneId : 0;
            float lx = rt != null ? rt.actor.x : bs.x;
            float ly = rt != null ? rt.actor.y : 350f;
            long lhp = rt != null ? rt.actor.hp : 0L;
            long lmaxHp = rt != null ? rt.actor.maxHp : bs.maxHp;
            long respawnRemSec = (m != null && m.respawnAtMs > nowMs) ? ((m.respawnAtMs - nowMs) / 1000L) : 0L;
            String liveName = (rt != null && rt.actor.name != null ? rt.actor.name : bs.displayName).replace("\"", "'");
            String baseName = (bs.displayName != null ? bs.displayName : "Boss").replace("\"", "'");

            sb.append(String.format(Locale.US,
                "{\"id\":%d,\"templateId\":%d,\"mobTemplateId\":%d,\"hasOverride\":%s,\"name\":\"%s\",\"displayName\":\"%s\",\"mapId\":%d,\"zoneId\":%d,\"x\":%.1f,\"y\":%.1f,\"level\":%d,\"dame\":%d,\"hp\":%d,\"maxHp\":%d,\"baseMaxHp\":%d,\"respawnMinutes\":%d,\"respawnRemainSec\":%d,\"charDataId\":%d,\"avatarIconId\":%d,\"squadKey\":%s,\"squadOrder\":%d,\"summonCellJrAtHalfHp\":%s,\"immuneBeam\":%s,\"absorbBeamPct\":%d,\"maxDmgPctHp\":%.2f,\"fixedDmgTaken\":%d,\"drainHpPct\":%d,\"drainMinSec\":%d,\"drainMaxSec\":%d,\"immuneCc\":%s,\"reflectDmgPct\":%d,\"berserkHpPct\":%d,\"berserkBonusDmgPct\":%d,\"burnKiPct\":%d,\"regenIdlePct\":%d,\"regenIdleEverySec\":%d,\"currentPhaseIdx\":%d",
                bs.id, bs.mobTemplateId, bs.mobTemplateId, DataMain.studioBossOverrides.containsKey(bs.id),
                liveName, baseName,
                liveMap, liveZone, lx, ly, bs.level, bs.dame, lhp, lmaxHp, bs.maxHp,
                bs.respawnMinutes, respawnRemSec, bs.charDataId, bs.avatarIconId,
                bs.squadKey != null ? ("\"" + bs.squadKey.replace("\"", "'") + "\"") : "null",
                bs.squadOrder, bs.summonCellJrAtHalfHp,
                bs.immuneBeam, bs.absorbBeamPct, bs.maxDmgPctHp, bs.fixedDmgTaken,
                bs.drainHpPct, bs.drainMinSec, bs.drainMaxSec,
                bs.immuneCc, bs.reflectDmgPct, bs.berserkHpPct, bs.berserkBonusDmgPct,
                bs.burnKiPct, bs.regenIdlePct, bs.regenIdleEverySec,
                rt != null ? rt.currentPhaseIdx : 0
            ));

            sb.append(",\"specialDropItems\":[");
            if (bs.specialDropItems != null) {
                for (int k = 0; k < bs.specialDropItems.length; k++) {
                    if (k > 0) sb.append(',');
                    sb.append(bs.specialDropItems[k]);
                }
            }
            sb.append("],\"specialDropRates\":[");
            if (bs.specialDropItems != null) {
                for (int k = 0; k < bs.specialDropItems.length; k++) {
                    if (k > 0) sb.append(',');
                    sb.append((bs.specialDropRates != null && k < bs.specialDropRates.length) ? bs.specialDropRates[k] : 0);
                }
            }
            sb.append("],\"allowedSkills\":[");
            int[] sids = (bs.allowedSkills != null && bs.allowedSkills.length > 0) ? bs.allowedSkills : BossAiManager.ALL_19_TLR_BOSS_SKILLS;
            for (int k = 0; k < sids.length; k++) {
                if (k > 0) sb.append(',');
                sb.append(sids[k]);
            }
            sb.append("],\"spawnLocations\":[");
            for (int k = 0; k < bs.spawnLocations.size(); k++) {
                if (k > 0) sb.append(',');
                WorldConfig.SpawnLocation loc = bs.spawnLocations.get(k);
                sb.append(String.format(Locale.US, "{\"mapId\":%d,\"x\":%.1f}", loc.mapId, loc.x));
            }
            sb.append("],\"phases\":[");
            List<WorldConfig.BossPhaseSpec> phs = bs.effectivePhases();
            for (int k = 0; k < phs.size(); k++) {
                if (k > 0) sb.append(',');
                WorldConfig.BossPhaseSpec ps = phs.get(k);
                sb.append(String.format(Locale.US,
                    "{\"displayName\":\"%s\",\"charDataId\":%d,\"avatarIconId\":%d,\"mobTemplateId\":%d,\"dame\":%d,\"maxHp\":%d,\"armor\":%d,\"dropItems\":[",
                    (ps.displayName != null ? ps.displayName : baseName).replace("\"", "'"),
                    ps.charDataId, ps.avatarIconId, ps.mobTemplateId, ps.dame, ps.maxHp, ps.armor
                ));
                if (ps.dropItems != null) {
                    for (int d = 0; d < ps.dropItems.length; d++) {
                        if (d > 0) sb.append(',');
                        sb.append(ps.dropItems[d]);
                    }
                }
                sb.append("],\"dropRates\":[");
                if (ps.dropItems != null) {
                    for (int d = 0; d < ps.dropItems.length; d++) {
                        if (d > 0) sb.append(',');
                        sb.append((ps.dropRates != null && d < ps.dropRates.length) ? ps.dropRates[d] : 0);
                    }
                }
                sb.append("]}");
            }
            sb.append("]}");
        }
            sb.append("]}");
            return sb.toString();
        }
    }

    static void sendJson(HttpExchange ex, int code, String json) throws IOException {
        byte[] b = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(code, b.length);
        ex.getResponseBody().write(b);
        ex.close();
    }

    private static void startKryoServer() throws Exception {
        Server server = new Server(524288, 524288);
        Class.forName("NetBridge").getMethod("registerKryo", com.esotericsoftware.kryo.Kryo.class).invoke(null, server.getKryo());
        server.start();
        server.bind(TCP_PORT);

        Class<?> bridge = Class.forName("NetBridge");
        java.lang.reflect.Method isPkt = bridge.getMethod("isPacket", Object.class);
        java.lang.reflect.Method getCmd = bridge.getMethod("getCmd", Object.class);
        java.lang.reflect.Method getData = bridge.getMethod("getData", Object.class);

        server.addListener(new Listener() {
            @Override
            public void connected(Connection connection) {
                if (FeatureFlags.ENABLE_SERVER_ANTI_SPAM) { if (!ServerRateLimiter.onConnectionOpened(connection)) { connection.close(); return; } }
                else CONN_CAPTCHA.put(connection.getID(), "1234");
                System.out.println("[KryoNet] Client connected: #" + connection.getID() + " from " + connection.getRemoteAddressTCP());
            }

            @Override
            public void disconnected(Connection connection) {
                CONN_CAPTCHA.remove(connection.getID());
                ServerRateLimiter.onConnectionClosed(connection.getID());
                PlayerAccount p = CONN_PLAYERS.remove(connection.getID());
                if (p != null && p.conn == connection) {
                    long logoutNow = System.currentTimeMillis();
                    p.freezeItemBuffTimersOnLogout(logoutNow); p.clearAllSkillBuffFieldsOnly();
                    if (FeatureFlags.ENABLE_PLAYER_TRADE) PlayerTradeManager.onPlayerDisconnect(p);
                    if (FeatureFlags.ENABLE_SHENRON) { DragonShenronManager.onPlayerLeaveMapOrDisconnect(p); DragonBallFusionManager.clearSession(p.playerId); }
                    if (FeatureFlags.ENABLE_BLACK_STAR_EVENT) BlackStarEventManager.onPlayerLeaveOrDisconnect(p);
                    if (FeatureFlags.ENABLE_PRIVATE_DUEL_BOSS) PrivateDuelBossManager.despawnByOwner(p.playerId);
                    if (FeatureFlags.ENABLE_PVP_DUEL) PlayerPvpDuelManager.onPlayerLeaveOrDisconnect(p);
                    if (FeatureFlags.ENABLE_MARTIAL_ARTS_ARENA) MartialArtsArenaManager.onPlayerLeaveOrDisconnect(p);
                    if (FeatureFlags.ENABLE_PARTY_TEAM) PartyTeamManager.onPlayerDisconnect(p);
                    if (FeatureFlags.ENABLE_PASSWORD2) Password2Manager.onPlayerDisconnect(p);
                    GameWorld.removeFromCurrentZone(p, (byte) 0);
                    p.recalcStats(false); p.conn = null; p.saveNow();
                    PickupAntiSpamGuard.onPlayerRemoved(p.playerId);
                    TerrainAntiUndergroundGuard.onPlayerRemoved(p.playerId);
                    if (FeatureFlags.ENABLE_SOCIAL_FRIENDS_PM) FriendSocialManager.onPlayerOffline(p);
                    if (FeatureFlags.ENABLE_CLAN_SYSTEM) ClanManager.onPlayerOffline(p);
                    if (FeatureFlags.ENABLE_WELFARE) WelfareManager.onPlayerOffline(p);
                    System.out.println("[KryoNet] Player disconnected: " + p.name + " (" + p.username + ")");
                }
            }

            @Override
            public void received(Connection connection, Object object) {
                try {
                    if (!(Boolean) isPkt.invoke(null, object)) return;
                    byte cmd = (Byte) getCmd.invoke(null, object);
                    byte[] payload = (byte[]) getData.invoke(null, object);
                    if (FeatureFlags.ENABLE_SERVER_ANTI_SPAM && !ServerRateLimiter.allowKryoPacket(connection, cmd, payload)) return;
                    handlePacket(connection, cmd, new DataInputStream(new ByteArrayInputStream(payload != null ? payload : new byte[0])));
                } catch (Exception e) {
                    System.err.println("[KryoNet] Packet error from #" + connection.getID() + ": " + e);
                    e.printStackTrace();
                }
            }
        });

        System.out.println("[TLR KryoNet Server] Listening on TCP 127.0.0.1:" + TCP_PORT + " (Chuẩn setup102 v1.0.2)");
    }

    private static void handlePacket(Connection conn, byte cmd, DataInputStream in) throws Exception {
        if (cmd == 63) {
            long nano = in.readLong();
            PacketWriter.send(conn, 63, out -> out.writeLong(nano));
            return;
        }

        if (cmd == 85) {
            String platform = in.readUTF();
            int zoom = in.readInt();
            int sw = in.readInt();
            int sh = in.readInt();
            String resVerStr = in.readUTF();
            int vItem = in.readInt();
            int vMap = in.readInt();
            int vSkill = in.readInt();
            int vChar = in.readInt();
            int vMob = in.readInt();
            int vRes = in.readInt();
            String gameVer = in.readUTF();
            System.out.printf("[Handshake] #%d %s %dx%d (z=%d) ver=%s [res=%d,item=%d,map=%d,skill=%d,char=%d,mob=%d]%n",
                conn.getID(), platform, sw, sh, zoom, gameVer, vRes, vItem, vMap, vSkill, vChar, vMob);

            PacketWriter.sendServerList(conn, "127.0.0.1", TCP_PORT);
            String httpRoot = resolveHttpRootForConnection(conn);
            String baseHttp = httpRoot + "/update-version/";
            String androidResBase = httpRoot + "/android-res/";
            if (resVerStr == null || !resVerStr.contains("ver_1")) {
                PacketWriter.send(conn, 55, out -> {
                    out.writeByte(0);
                    out.writeUTF(androidResBase + "info.txt");
                    out.writeUTF(androidResBase);
                    out.writeUTF(baseHttp + "version_resources");
                });
            } else if (vRes > 0 && vRes != DataMain.resourceVersion) {
                PacketWriter.send(conn, 55, out -> {
                    out.writeByte(1);
                    out.writeUTF(baseHttp + "version_resources");
                });
            }
            if (vItem != DataMain.itemVersion) {
                PacketWriter.send(conn, 6, out -> out.writeUTF(baseHttp + "version_item"));
            }
            if (vMap != DataMain.mapVersion) {
                PacketWriter.send(conn, 36, out -> out.writeUTF(baseHttp + "version_map"));
            }
            if (vSkill != DataMain.skillVersion) {
                PacketWriter.send(conn, 21, out -> out.writeUTF(baseHttp + "version_skill"));
            }
            if (vChar != DataMain.charVersion) {
                PacketWriter.send(conn, 38, out -> out.writeUTF(baseHttp + "version_character"));
            }
            if (vMob != DataMain.mobVersion) {
                PacketWriter.send(conn, 90, out -> out.writeUTF(baseHttp + "version_mob"));
            }
            return;
        }

        if (cmd == 72) {
            String code = FeatureFlags.ENABLE_SERVER_ANTI_SPAM ? ServerRateLimiter.issueCaptcha(conn.getID(), System.currentTimeMillis()) : String.valueOf(1000 + new Random().nextInt(9000));
            if (!FeatureFlags.ENABLE_SERVER_ANTI_SPAM) CONN_CAPTCHA.put(conn.getID(), code);
            PacketWriter.sendCaptcha(conn, code);
            return;
        }

        if (cmd == 84) {
            long now = System.currentTimeMillis();
            String clientIp = FeatureFlags.ENABLE_SERVER_ANTI_SPAM ? ServerRateLimiter.resolveKryoClientIp(conn) : "";
            if (FeatureFlags.ENABLE_SERVER_ANTI_SPAM && !ServerRateLimiter.checkAuthBurstAllowed(clientIp, now)) { PacketWriter.sendToast(conn, "Thao tác quá nhanh, thử lại sau vài giây!"); return; }
            byte sub = in.readByte();
            if (sub == 0) { // Login
                String user = in.readUTF().trim(), pass = in.readUTF();
                if (user.isEmpty()) { PacketWriter.sendToast(conn, "Vui lòng nhập tài khoản!"); return; }
                String key = user.toLowerCase(Locale.ROOT);
                long lockSec = FeatureFlags.ENABLE_SERVER_ANTI_SPAM ? ServerRateLimiter.getLoginLockRemainingSec(clientIp, key, now) : 0L;
                if (lockSec > 0L) { PacketWriter.sendToast(conn, "Bạn nhập sai quá 5 lần! Thử lại sau " + lockSec + " giây."); return; }
                PlayerAccount acc = PlayerAccount.ACCOUNTS.get(key);
                if (acc == null) {
                    if (FeatureFlags.ENABLE_SERVER_ANTI_SPAM) ServerRateLimiter.recordLoginFailure(clientIp, key, now);
                    PacketWriter.sendToast(conn, "Tài khoản chưa tồn tại! Hãy đăng ký trên Trang chủ hoặc bấm Đăng ký."); return;
                } else if (!acc.password.equals(pass)) {
                    if (FeatureFlags.ENABLE_SERVER_ANTI_SPAM) ServerRateLimiter.recordLoginFailure(clientIp, key, now);
                    PacketWriter.sendToast(conn, "Tài khoản hoặc mật khẩu không chính xác!"); return;
                }
                if (FeatureFlags.ENABLE_SERVER_ANTI_SPAM) ServerRateLimiter.clearLoginFailure(clientIp, key);
                Connection oldConn = acc.conn;
                if (oldConn != null && oldConn != conn) {
                    PlayerAccount oldP = CONN_PLAYERS.remove(oldConn.getID());
                    if (acc.hasCharacter) acc.freezeItemBuffTimersOnLogout(now);
                    if (FeatureFlags.ENABLE_SHENRON) { DragonShenronManager.onPlayerLeaveMapOrDisconnect(acc); DragonBallFusionManager.clearSession(acc.playerId); }
                    if (FeatureFlags.ENABLE_BLACK_STAR_EVENT) BlackStarEventManager.onPlayerLeaveOrDisconnect(acc);
                    if (FeatureFlags.ENABLE_PARTY_TEAM) PartyTeamManager.onPlayerDisconnect(acc);
                    if (FeatureFlags.ENABLE_PASSWORD2) Password2Manager.onPlayerDisconnect(acc);
                    int kickedPid = (oldP != null) ? oldP.playerId : acc.playerId;
                    PickupAntiSpamGuard.onPlayerRemoved(kickedPid); TerrainAntiUndergroundGuard.onPlayerRemoved(kickedPid);
                }
                acc.conn = conn; CONN_PLAYERS.put(conn.getID(), acc);
                if (oldConn != null && oldConn != conn && oldConn.isConnected()) oldConn.close();
                if (!acc.hasCharacter) PacketWriter.send(conn, 77, null);
                else GameWorld.enterGame(acc, false);
            } else if (sub == 1) { // Register
                String user = in.readUTF().trim(), pass = in.readUTF(), cap = in.readUTF().trim();
                if (user.length() < 2) { PacketWriter.sendToast(conn, "Tên tài khoản quá ngắn!"); return; }
                if (pass.isEmpty()) { PacketWriter.sendToast(conn, "Vui lòng nhập mật khẩu!"); return; }
                if (FeatureFlags.ENABLE_SERVER_ANTI_SPAM) {
                    if (!ServerRateLimiter.checkRegisterQuotaAllowed(clientIp, now)) { PacketWriter.sendToast(conn, "IP này đã đạt giới hạn đăng ký (3 tài khoản/10 phút)!"); return; }
                    if (!ServerRateLimiter.verifyAndConsumeCaptcha(conn.getID(), cap, now)) {
                        PacketWriter.sendToast(conn, "Mã xác nhận không đúng hoặc đã hết hạn!");
                        PacketWriter.sendCaptcha(conn, ServerRateLimiter.issueCaptcha(conn.getID(), now));
                        return;
                    }
                } else {
                    String expected = CONN_CAPTCHA.getOrDefault(conn.getID(), "");
                    if (!expected.isEmpty() && !expected.equalsIgnoreCase(cap)) { PacketWriter.sendToast(conn, "Mã xác nhận chưa đúng!"); return; }
                }
                String key = user.toLowerCase(Locale.ROOT);
                synchronized (PlayerAccount.ACCOUNTS) {
                    if (PlayerAccount.ACCOUNTS.containsKey(key)) {
                        PacketWriter.sendToast(conn, "Tài khoản đã tồn tại!");
                        if (FeatureFlags.ENABLE_SERVER_ANTI_SPAM) {
                            PacketWriter.sendCaptcha(conn, ServerRateLimiter.issueCaptcha(conn.getID(), now));
                        }
                        return;
                    }
                    PlayerAccount acc = new PlayerAccount(); acc.username = user; acc.password = pass; acc.hasCharacter = false;
                    PlayerAccount.ACCOUNTS.put(key, acc); acc.saveNow();
                }
                if (FeatureFlags.ENABLE_SERVER_ANTI_SPAM) ServerRateLimiter.recordRegisterSuccess(clientIp, now);
                PacketWriter.sendPopupOk(conn, "Đăng ký tài khoản [" + user + "] thành công! Hãy đăng nhập.");
            } else if (sub == 2) { // Change password
                String user = in.readUTF().trim().toLowerCase(Locale.ROOT), oldP = in.readUTF(), newP = in.readUTF();
                long lockSec = FeatureFlags.ENABLE_SERVER_ANTI_SPAM ? ServerRateLimiter.getLoginLockRemainingSec(clientIp, user, now) : 0L;
                if (lockSec > 0L) { PacketWriter.sendToast(conn, "Bạn nhập sai quá 5 lần! Thử lại sau " + lockSec + " giây."); return; }
                PlayerAccount acc = PlayerAccount.ACCOUNTS.get(user);
                if (acc == null || !acc.password.equals(oldP)) {
                    if (FeatureFlags.ENABLE_SERVER_ANTI_SPAM) ServerRateLimiter.recordLoginFailure(clientIp, user, now);
                    PacketWriter.sendToast(conn, "Tài khoản hoặc mật khẩu cũ không đúng!"); return;
                }
                if (FeatureFlags.ENABLE_SERVER_ANTI_SPAM) ServerRateLimiter.clearLoginFailure(clientIp, user);
                acc.password = newP; acc.saveNow();
                PacketWriter.sendPopupOk(conn, "Đổi mật khẩu thành công!");
            }
            return;
        }

        PlayerAccount p = CONN_PLAYERS.get(conn.getID());
        if (p == null || p.conn != conn) return;

        if (cmd == 62) {
            String charName = in.readUTF().trim();
            byte classId = in.readByte();
            if (charName.length() < 2 || charName.length() > 16) {
                PacketWriter.sendToast(conn, "Tên nhân vật phải từ 2 đến 16 ký tự!");
                return;
            }
            if (FeatureFlags.ENABLE_SOCIAL_FRIENDS_PM && FriendSocialManager.isCharacterNameTaken(charName, p.playerId)) {
                PacketWriter.sendToast(conn, "Tên nhân vật này đã tồn tại, hãy chọn tên khác!");
                return;
            }
            p.initCharacter(charName, classId);
            p.saveNow();
            GameWorld.enterGame(p, true);
            return;
        }

        if (!p.hasCharacter) return;

        switch (cmd) {
            case 93: {
                int reqMapId = in.readInt();
                PacketWriter.send(conn, 93, out -> {
                    out.writeInt(reqMapId);
                    out.writeByte(0);
                });
                break;
            }
            case 91: {
                if (FeatureFlags.ENABLE_PLAYER_TRADE) PlayerTradeManager.handleCmd91(p, in);
                break;
            }
            case 95: case 96: case 98: {
                if (FeatureFlags.ENABLE_CLAN_SYSTEM) ClanPacketHandler.handlePacket(p, cmd, in);
                break;
            }
            case 82: {
                float px = in.readFloat();
                float py = in.readFloat();
                boolean flying = in.readBoolean();
                boolean sensor = in.readBoolean();
                if (in.available() >= 8) {
                    in.readFloat(); // Box2D body.x
                    in.readFloat(); // Box2D body.y
                }
                DataMain.MapDef curMd = DataMain.MAPS.get(p.mapId);
                if (FeatureFlags.ENABLE_SERVER_ANTI_SPAM && !ServerRateLimiter.isValidMapCoord(px, py, curMd)) break;
                long nowMove = System.currentTimeMillis();
                if (NroSkillPvpHelper.rejectMoveWhileCc(p, px, py, nowMove)) break;
                float[] safeXY = new float[2];
                if (curMd != null && TerrainAntiUndergroundGuard.sanitizePlayerPosition(curMd, px, py, safeXY)) {
                    p.x = safeXY[0];
                    p.y = safeXY[1];
                    p.isFlying = false;
                    if (TerrainAntiUndergroundGuard.allowRescueBroadcast(p.playerId, nowMove)) {
                        GameWorld.getZone(p.mapId, p.zoneId).broadcast(16, out -> {
                            out.writeInt(p.playerId);
                            out.writeFloat(safeXY[0]);
                            out.writeFloat(safeXY[1]);
                        });
                    }
                    break;
                }
                // Authentic NRO movement sync: never drop cmd=82 movement packets on the Server (zero post-cast rubber-banding!)
                p.x = px;
                p.y = py;
                p.isFlying = flying;
                if (p.energyRecovUntilMs > 0 && Math.hypot(px - p.energyRecovStartX, py - p.energyRecovStartY) > 14.0) {
                    GameWorld.cancelEnergyRecovery(p);
                }
                if (p.holdingTroiUntilMs > 0) {
                    if (nowMove - p.holdingTroiStartedAtMs < 180L && Math.hypot(px - p.holdingTroiStartX, py - p.holdingTroiStartY) <= 18.0) {
                        p.holdingTroiStartX = px;
                        p.holdingTroiStartY = py;
                    } else if (Math.hypot(px - p.holdingTroiStartX, py - p.holdingTroiStartY) > 14.0) {
                        GameWorld.releaseCasterTroi(p);
                    }
                }
                // Authentic NRO edge Waypoint auto-transition: walking into a map-edge Waypoint (!enterOnClick) transitions immediately without needing to click!
                if (p.hp > 0 && System.currentTimeMillis() - p.lastMapChangeMs >= 1200L) {
                    List<WorldConfig.WaypointSpec> wps = WorldConfig.MAP_WAYPOINTS.getOrDefault(p.mapId, Collections.emptyList());
                    boolean transitioned = false;
                    for (WorldConfig.WaypointSpec w : wps) {
                        if (!w.enterOnClick && GameWorld.isPlayerInsideWaypoint(p, w, px, py, false)) {
                            transitioned = GameWorld.tryUseWaypoint(p, w, false);
                            break;
                        }
                    }
                    if (transitioned) {
                        break;
                    }
                }
                GameWorld.getZone(p.mapId, p.zoneId).broadcastExcept(p.playerId, 82, out -> {
                    out.writeInt(p.playerId);
                    out.writeFloat(px);
                    out.writeFloat(py);
                    out.writeBoolean(flying);
                    out.writeBoolean(sensor);
                });
                break;
            }
            case 47: {
                byte act = in.readByte();
                if (p.hp <= 0L || p.isCrowdControlled(System.currentTimeMillis())) break;
                if (p.energyRecovUntilMs > 0) {
                    GameWorld.cancelEnergyRecovery(p);
                }
                if (p.holdingTroiUntilMs > 0) {
                    GameWorld.releaseCasterTroi(p);
                }
                // Client abx.t() waits for Server cmd=47 echo before applying vy=19.0f jump impulse!
                GameWorld.getZone(p.mapId, p.zoneId).broadcast(47, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(act);
                });
                break;
            }
            case 79: {
                byte sub = in.readByte();
                GameWorld.ZoneInstance z = GameWorld.getZone(p.mapId, p.zoneId);
                if (sub == 0) {
                    boolean wantFly = in.readByte() == 1;
                    if (p.hp <= 0L || p.isCrowdControlled(System.currentTimeMillis())) break;
                    if (p.energyRecovUntilMs > 0) {
                        GameWorld.cancelEnergyRecovery(p);
                    }
                    if (p.holdingTroiUntilMs > 0) {
                        GameWorld.releaseCasterTroi(p);
                    }
                    boolean wasFlying = p.isFlying;
                    boolean fly = wantFly;
                    boolean freeFlight = ExtendedEquipManager.isFreeFlightMount(p);
                    if (wantFly && !freeFlight && p.mp <= 0) {
                        fly = false;
                    } else if (wantFly && !wasFlying && !freeFlight) {
                        p.mp = Math.max(0L, p.mp - 5L);
                        PacketWriter.sendHpMpUpdate(conn, p);
                    }
                    p.isFlying = fly;
                    final boolean finalFly = fly;
                    // Client abx.e()/g() waits for Server cmd=79 sub=0 echo to toggle gravity on/off!
                    z.broadcast(79, out -> {
                        out.writeByte(0);
                        out.writeInt(p.playerId);
                        out.writeByte(finalFly ? 1 : 0);
                    });
                } else if (sub == 1 || sub == 2) {
                    handleDeathReviveAction(p, z, sub);
                } else if (sub == 3) {
                    handlePkTypeChange(p, z, (byte) in.readInt());
                } else if (sub == 4) {
                    in.readBoolean();
                } else if (sub == 5) {
                    // HUD/Settings "Thoát" logout button -> disconnect cleanly back to Login screen
                    conn.close();
                }
                break;
            }
            case 32: {
                int curMapId = in.readInt();
                byte wpId = in.readByte();
                DataMain.MapDef curMd = DataMain.MAPS.get(p.mapId);
                if (curMd == null || (curMapId != p.mapId && curMapId != curMd.visualMapId)) {
                    break;
                }
                List<WorldConfig.WaypointSpec> wps = WorldConfig.MAP_WAYPOINTS.getOrDefault(p.mapId, Collections.emptyList());
                for (WorldConfig.WaypointSpec w : wps) {
                    if (w.id == wpId) {
                        // Authentic NRO requestChangeMap: only honored when the player really stands inside the waypoint rectangle.
                        GameWorld.tryUseWaypoint(p, w, true);
                        break;
                    }
                }
                break;
            }
            case 76: {
                ClanHallInstanceManager.handleZoneListRequest(p);
                break;
            }
            case 31: {
                handleZoneChange(p, in.readByte());
                break;
            }
            case 18: {
                byte sType = in.readByte();
                byte sId = in.readByte();
                byte tType = in.readByte();
                int tId = in.readInt();
                GameWorld.handleUseSkill(p, sType, sId, tType, tId);
                break;
            }
            case 28: {
                byte sub = in.readByte();
                if (sub == 0) {
                    byte sid = in.readByte();
                    byte slot = in.readByte();
                    if (slot >= 0 && slot < 7 && p.skills.getOrDefault((int) sid, 0) > 0) {
                        p.skillShortcuts[slot] = sid;
                        PacketWriter.sendSkillBarAndCooldowns(conn, p);
                        p.save();
                    }
                } else if (sub == 1) {
                    int sid = in.readByte();
                    if (p.skills.getOrDefault(sid, 0) > 0) {
                        p.selectedSkillId = sid;
                        PacketWriter.send(conn, 28, out -> {
                            out.writeByte(2);
                            out.writeByte(p.selectedSkillId);
                        });
                    }
                } else if (sub == 2 || sub == 3) {
                    int sid = in.readInt();
                    GameWorld.handleLearnOrUpgradeSkill(p, sid);
                } else if (sub == 4) {
                    int potId = in.readInt();
                    GameWorld.handleUpgradePotential(p, potId);
                }
                break;
            }
            case 20: {
                in.readByte();
                int dropId = in.readInt();
                GameWorld.handlePickItem(p, dropId);
                break;
            }
            case 41: {
                byte sub = in.readByte();
                int idx1 = -1, idx2 = -1;
                if (sub == 0 || sub == 1 || sub == 3 || sub == 6 || sub == 7 || sub == 10 || sub == 11 || sub == 12 || sub == 13) {
                    idx1 = in.readInt();
                } else if (sub == 2) {
                    idx1 = in.readInt();
                    idx2 = in.readInt();
                } else if (sub == 9) {
                    idx1 = in.readInt();
                    idx2 = in.readByte();
                }
                GameWorld.handleInventoryAction(p, sub, idx1, idx2);
                break;
            }
            case 54: {
                byte sub = in.readByte();
                if (sub == 0) {
                    in.readByte();
                    int npcTplId = in.readInt();
                    GameWorld.handleNpcTalk(p, npcTplId);
                } else if (sub == 1) {
                    byte optIdx = in.readByte();
                    GameWorld.handleNpcMenuSelect(p, optIdx);
                }
                break;
            }
            case 89: {
                in.readByte();
                byte destIdx = in.readByte();
                GameWorld.handleSpaceshipTravel(p, destIdx);
                break;
            }
            case 61: {
                byte sub = in.readByte();
                if (sub == 0) {
                    int itemSlotIdx = in.readInt();
                    int tabIdx = in.readInt();
                    int shopId = in.readInt();
                    int itemTplId = in.readInt();
                    int qty = in.readInt();
                    if (FeatureFlags.ENABLE_CHARM_SHOP && CharmShopManager.isCharmShopId(shopId)) {
                        CharmShopManager.handleCharmShopBuy(p, tabIdx, itemTplId, qty);
                    } else if (FeatureFlags.ENABLE_CLAN_SYSTEM && shopId == ClanSkillChestService.CLAN_SHOP_ID) {
                        ClanSkillChestService.handleClanShopBuy(p, tabIdx, itemTplId, qty);
                    } else {
                        GameWorld.handleShopBuy(p, tabIdx, itemTplId, qty);
                    }
                } else if (sub == 1) {
                    int slotIdx = in.readInt();
                    byte container = in.readByte();
                    ShopManager.handleShopSell(p, slotIdx, container);
                } else if (sub == 4 && FeatureFlags.ENABLE_CLAN_SYSTEM) {
                    ClanSkillChestService.openClanShop(p);
                }
                break;
            }
            case 100: {
                byte sub = in.readByte();
                if (FeatureFlags.ENABLE_PETS) {
                    // sub=0: status, sub=1: open/reroll skill, sub=2: upgrade skill, sub=3: upgrade pet stat (rawCode)
                    PetManager.handlePetCommand(p, sub, in);
                }
                break;
            }
            case 5: {
                byte sub = in.readByte();
                if (sub == 0) {
                    String text = in.readUTF();
                    if (FeatureFlags.ENABLE_SERVER_ANTI_SPAM) { text = ServerRateLimiter.sanitizeChatText(text, 160); if (text.isEmpty()) break; }
                    final String chatText = text;
                    if (!GameWorld.handleChatCommand(p, chatText)) {
                        GameWorld.getZone(p.mapId, p.zoneId).broadcast(5, out -> {
                            out.writeByte(0);
                            out.writeInt(p.playerId);
                            out.writeUTF(chatText);
                        });
                        if (FeatureFlags.ENABLE_PETS) {
                            PetManager.tryHandlePetChatCommand(p, chatText);
                        }
                    }
                } else if (sub == 1 && FeatureFlags.ENABLE_SOCIAL_FRIENDS_PM) {
                    PrivateChatInspectManager.handleSendPrivateChat(p, in);
                } else if (sub == 2) {
                    String text = in.readUTF();
                    if (FeatureFlags.ENABLE_SERVER_ANTI_SPAM) { text = ServerRateLimiter.sanitizeChatText(text, 160); if (text.isEmpty()) break; }
                    final String worldText = text;
                    if (!GameWorld.handleChatCommand(p, worldText)) {
                        if (FeatureFlags.ENABLE_WORLD_CHAT_CARD) {
                            WorldChatManager.tryHandleWorldChat(p, worldText, CONN_PLAYERS.values());
                        } else {
                            for (PlayerAccount online : CONN_PLAYERS.values()) {
                                PacketWriter.send(online.conn, 5, out -> {
                                    out.writeByte(2);
                                    out.writeInt(p.playerId);
                                    out.writeUTF(p.name);
                                    out.writeUTF(worldText);
                                });
                            }
                        }
                    }
                } else if (sub == 9 && FeatureFlags.ENABLE_SOCIAL_FRIENDS_PM) {
                    PrivateChatInspectManager.handleOpenPrivateChat(p, in);
                } else if (sub == 3) {
                    if (FeatureFlags.ENABLE_PARTY_TEAM) PartyTeamManager.handleCmd5TeamChat(p, in);
                    else if (FeatureFlags.ENABLE_CLAN_SYSTEM) ClanPacketHandler.handleCmd5ClanChat(p, in);
                } else if (sub == 4 && FeatureFlags.ENABLE_CLAN_SYSTEM) {
                    ClanPacketHandler.handleCmd5ClanChat(p, in);
                }
                break;
            }
            case 7: { if (FeatureFlags.ENABLE_PVP_DUEL) PlayerPvpDuelManager.handleCmd7(p, in); break; }
            case 10: { if (FeatureFlags.ENABLE_PARTY_TEAM) PartyTeamManager.handleCmd10(p, in); break; }
            case 67: {
                if (FeatureFlags.ENABLE_SOCIAL_FRIENDS_PM) FriendSocialManager.handleCmd67(p, in);
                break;
            }
            case 56: {
                byte sub = in.readByte();
                if (sub == 2) {
                    float tx = in.readFloat();
                    float ty = in.readFloat();
                    long now = System.currentTimeMillis();
                    if (p.hp <= 0L || p.isCrowdControlled(now) || now < p.socolaUntilMs
                            || now < p.holdingTroiUntilMs || p.countItemInBag(241) <= 0) break;
                    DataMain.MapDef curMd = DataMain.MAPS.get(p.mapId);
                    if (!ServerRateLimiter.isValidMapCoord(tx, ty, curMd)) break;
                    float[] safeXY = new float[2];
                    if (curMd != null) {
                        TerrainAntiUndergroundGuard.sanitizeTeleportPosition(curMd, tx, ty, safeXY);
                    } else {
                        safeXY[0] = tx;
                        safeXY[1] = ty;
                    }
                    p.x = safeXY[0];
                    p.y = safeXY[1];
                    GameWorld.getZone(p.mapId, p.zoneId).broadcast(16, out -> {
                        out.writeInt(p.playerId);
                        out.writeFloat(safeXY[0]);
                        out.writeFloat(safeXY[1]);
                    });
                }
                break;
            }
            case 53: {
                int targetId = in.readInt();
                GameWorld.ZoneInstance z = GameWorld.getZone(p.mapId, p.zoneId);
                if (targetId < 0) {
                    if (!FeatureFlags.ENABLE_PETS) break;
                    // Inspecting a Disciple (petId = -masterId) -> send Disciple's full stats, learned skills & 6 equipment slots!
                    int masterId = -targetId;
                    PlayerAccount targetMaster = null;
                    if (p.playerId == masterId) {
                        targetMaster = p;
                    } else {
                        for (PlayerAccount pl : z.players) {
                            if (pl.playerId == masterId) {
                                targetMaster = pl;
                                break;
                            }
                        }
                        if (targetMaster == null) {
                            for (PlayerAccount online : CONN_PLAYERS.values()) {
                                if (online.playerId == masterId) {
                                    targetMaster = online;
                                    break;
                                }
                            }
                        }
                    }
                    if (targetMaster == null || targetMaster.pet == null || !targetMaster.pet.exists) {
                        PacketWriter.sendToast(conn, "Không tìm thấy thông tin Đệ tử này!");
                        break;
                    }
                    final PlayerAccount petView = PetManager.buildPetAccountView(targetMaster, false);
                    final PlayerAccount.PetData petRef = targetMaster.pet;
                    final int[] petSlots = PetManager.PET_STORAGE_SLOTS;
                    PacketWriter.send(conn, 53, out -> {
                        PacketWriter.writePlayerDataDivery(out, petView, true, (byte) 0);
                        out.writeInt(0);
                        out.writeByte(petSlots.length);
                        for (int sIdx : petSlots) {
                            PlayerAccount.ItemInst it = (sIdx >= 0 && sIdx < petRef.bodyItems.length) ? petRef.bodyItems[sIdx] : null;
                            PacketWriter.writeItem(out, it);
                        }
                    });
                } else if (FeatureFlags.ENABLE_SOCIAL_FRIENDS_PM) {
                    PrivateChatInspectManager.handleInspectPlayer(conn, p, z, targetId);
                } else {
                    PlayerAccount targetPl = null;
                    for (PlayerAccount pl : z.players) {
                        if (pl.playerId == targetId) {
                            targetPl = pl;
                            break;
                        }
                    }
                    if (targetPl == null) {
                        for (PlayerAccount online : CONN_PLAYERS.values()) {
                            if (online.playerId == targetId) {
                                targetPl = online;
                                break;
                            }
                        }
                    }
                    if (targetPl == null) {
                        PacketWriter.sendToast(conn, "Không tìm thấy người chơi này!");
                        break;
                    }
                    targetPl.recalcStats(false);
                    final PlayerAccount viewPl = targetPl;
                    PacketWriter.send(conn, 53, out -> {
                        PacketWriter.writePlayerDataDivery(out, viewPl, true, (byte) 0);
                        out.writeInt(0);
                        out.writeByte(viewPl.bodyItems.length);
                        for (int i = 0; i < viewPl.bodyItems.length; i++) {
                            PlayerAccount.ItemInst it = TitleWingEquipManager.isBodySlotExposed(i) ? viewPl.bodyItems[i] : null;
                            PacketWriter.writeItem(out, it);
                        }
                    });
                }
                break;
            }
            case 48: {
                if (FeatureFlags.ENABLE_STORY_QUESTS) {
                    PacketWriter.sendDailyQuests(conn, p);
                }
                break;
            }
            case 110: {
                if (FeatureFlags.ENABLE_WORLD_BOSSES) {
                    GameWorld.sendBossList(conn);
                }
                break;
            }
            case 33: case 111: { if (FeatureFlags.ENABLE_CONSIGNMENT) ConsignmentManager.handlePacket(p, cmd, in); break; }
            case 46: {
                if (FeatureFlags.ENABLE_FORGE) ForgeSystem.handleCmd46(p, in);
                break;
            }
            case 103: {
                if (FeatureFlags.ENABLE_FORGE) ForgeSystem.handleCmd103(p, in);
                break;
            }
            case 1: {
                if (FeatureFlags.ENABLE_FORGE) ForgeSystem.handleCmd1(p, in);
                break;
            }
            case 11: {
                if (FeatureFlags.ENABLE_FORGE) ForgeSystem.handleCmd11(p, in);
                break;
            }
            case 43: {
                if (FeatureFlags.ENABLE_FORGE) ForgeSystem.handleCmd43(p, in);
                break;
            }
            case 68: {
                if (FeatureFlags.ENABLE_FORGE) ForgeSystem.handleCmd68(p, in);
                break;
            }
            case 40: {
                if (FeatureFlags.ENABLE_IN_GAME_RANKINGS) InGameRankingManager.handlePacket(p, in);
                break;
            }
            case 60: {
                if (FeatureFlags.ENABLE_MAILBOX) MailboxManager.handlePacket(p, in);
                break;
            }
            case 75: {
                if (FeatureFlags.ENABLE_WELFARE) WelfareManager.handleOnlinePacket(p, in);
                break;
            }
            case 39: {
                if (FeatureFlags.ENABLE_WELFARE) WelfareManager.handleRechargePacket(p, in);
                break;
            }
            case 59: {
                if (FeatureFlags.ENABLE_WELFARE) WelfareManager.handleAttendancePacket(p, in);
                break;
            }
            case 44: {
                if (FeatureFlags.ENABLE_WELFARE) WelfareManager.handleGiftcodePacket(p, in);
                break;
            }
            case 66: { if (FeatureFlags.ENABLE_SHENRON) DragonBallFusionManager.handleCmd66(p, in); break; }
            case 97: { if (FeatureFlags.ENABLE_SHENRON) DragonBallFusionManager.handleCmd97(p, in); break; }
            case 106: { if (FeatureFlags.ENABLE_SHENRON) DragonBallFusionManager.handleCmd106(p, in); break; }
            case 19: { if (FeatureFlags.ENABLE_LUCKY_WHEEL) LuckyWheelManager.handleCmd19(p, in); break; }
            case 29: { if (FeatureFlags.ENABLE_PASSWORD2) Password2Manager.handleCmd29(p, in); break; }
            case 3: {
                byte sub = in.readByte();
                if (sub == 1) {
                    p.autoRevive = in.readBoolean();
                } else if (sub == 2) {
                    p.autoPickItem = in.readBoolean();
                } else if (sub == 3) {
                    p.autoUseApple = in.readBoolean();
                } else if (sub == 4) {
                    p.autoUseBean = in.readBoolean();
                    p.autoBeanHpPct = in.readByte();
                    p.autoBeanMpPct = in.readByte();
                    if (p.autoUseBean && p.autoBeanHpPct <= 0 && p.autoBeanMpPct <= 0) {
                        p.autoBeanHpPct = 30;
                        p.autoBeanMpPct = 30;
                    }
                } else if (sub == 11) {
                    p.petAutoBean = in.readBoolean();
                    p.petBeanHpPct = in.readByte();
                    p.petBeanMpPct = in.readByte();
                    if (p.petAutoBean && p.petBeanHpPct <= 0 && p.petBeanMpPct <= 0) {
                        p.petBeanHpPct = 30;
                        p.petBeanMpPct = 30;
                    }
                } else if (sub == 5) {
                    for (int i = 0; i < 7; i++) p.autoSkills[i] = in.readBoolean();
                    p.autoIgnorePlayers = in.readBoolean();
                } else if (sub == 6) {
                    p.keyUp = in.readInt();
                    p.keyDown = in.readInt();
                    p.keyLeft = in.readInt();
                    p.keyRight = in.readInt();
                    for (int i = 0; i < 7; i++) p.keySkills[i] = in.readInt();
                    p.keyBasicAttack = in.readInt();
                    p.keyChangeTarget = in.readInt();
                    p.keyUseBean = in.readInt();
                    p.keyAutoAttack = in.readInt();
                    p.keyChat = in.readInt();
                } else if (sub == 7) {
                    p.resetDefaultKeybinds();
                } else if (sub == 8) {
                    p.lowGraphics = !p.lowGraphics;
                } else if (sub == 9) {
                    p.hideOtherPlayers = !p.hideOtherPlayers;
                } else if (sub == 20) {
                    p.autoAvoidBoss = in.readBoolean();
                    p.autoAttackMob = in.readBoolean();
                    p.autoAttackBoss = in.readBoolean();
                    p.autoMobTemplateId = in.readInt();
                } else if (sub == 21) {
                    GameWorld.handleAvoidBossEscape(p);
                    break;
                }
                PacketWriter.sendSettings(conn, p);
                p.save();
                break;
            }
        }
    }

    static void handleZoneChange(PlayerAccount p, byte targetZ) {
        if (p == null || p.conn == null) return;
        Connection conn = p.conn;
        synchronized (p) {
            if (p.hp <= 0L) { PacketWriter.sendToast(conn, "Không thể đổi khu khi đang kiệt sức!"); return; }
            if (WorldRegions.isDoanhTraiMap(p.mapId)) { PacketWriter.sendToast(conn, "Không thể đổi khu bên trong Phó bản Trại Độc Nhãn!"); return; }
            if (WorldRegions.isClanHallMap(p.mapId)) { PacketWriter.sendToast(conn, "Doanh Trại Bang Hội là bản đồ riêng của Bang, không có khu!"); return; }
            if (WorldRegions.isBlackStarMap(p.mapId) && !BlackStarEventManager.isEventActive()) {
                PacketWriter.sendToast(conn, "Sự kiện Ngọc Rồng Sao Đen đã kết thúc!"); return;
            }
            if (targetZ >= 0 && targetZ < GameWorld.getMaxZones(p.mapId) && targetZ != p.zoneId) {
                GameWorld.joinZoneAndSendMap(p, p.mapId, targetZ, p.x, p.y, false);
            }
        }
    }

    static void handleDeathReviveAction(PlayerAccount p, GameWorld.ZoneInstance z, byte sub) {
        if (p == null || p.conn == null) return;
        Connection conn = p.conn;
        if (sub == 1) {
            synchronized (p) {
                if (p.hp > 0L) return;
                GameWorld.ZoneInstance curZ = GameWorld.getZone(p.mapId, p.zoneId);
                if (p.gem < 1L) { PacketWriter.sendToast(conn, "Không đủ 1 Ngọc để hồi sinh tại chỗ!"); return; }
                p.gem -= 1L;
                GameWorld.ensureHumanFormOnRevive(curZ, p);
                p.isFlying = false; p.hp = p.maxHp; p.mp = p.maxMp;
                PacketWriter.sendCurrencies(conn, p); PacketWriter.sendHpMpUpdate(conn, p);
                PacketWriter.send(conn, 30, out -> out.writeByte(0));
                curZ.broadcast(79, out -> { out.writeByte(0); out.writeInt(p.playerId); out.writeByte(0); });
                curZ.broadcast(17, out -> { out.writeByte(1); out.writeInt(p.playerId); });
                p.save();
            }
        } else if (sub == 2) {
            synchronized (p) {
                if (p.hp > 0L) return;
                boolean fromBs = WorldRegions.isBlackStarMap(p.mapId);
                if (fromBs) p.pkType = 0;
                GameWorld.ensureHumanFormOnRevive(GameWorld.getZone(p.mapId, p.zoneId), p);
                p.hp = 1L; p.mp = 1L;
                int dest = fromBs ? BlackStarMapNpcHelper.returnMapFor(p) : WorldConfig.homeMapForClass(p.classId);
                byte destZone = MapTransferManager.pickZoneForMapChange(dest);
                float sx = fromBs ? BlackStarMapNpcHelper.RETURN_X : WorldConfig.homeSpawnXForClass(p.classId);
                float sy = fromBs ? BlackStarMapNpcHelper.RETURN_Y : WorldConfig.homeSpawnYForClass(p.classId);
                GameWorld.joinZoneAndSendMap(p, dest, destZone, sx, sy, false);
                PacketWriter.sendHpMpUpdate(conn, p);
                PacketWriter.send(conn, 30, out -> out.writeByte(0));
                GameWorld.getZone(p.mapId, p.zoneId).broadcast(17, out -> { out.writeByte(1); out.writeInt(p.playerId); });
                PacketWriter.sendToast(conn, fromBs
                    ? (FeatureFlags.ENABLE_HUB_MAPS ? "Đã quay về Trạm tàu vũ trụ!" : "Đã quay về Đảo Kame!")
                    : "Đã quay về nhà! Hãy ăn Đậu thần hoặc gặp Trưởng lão để hồi phục 100% HP và KI.");
                p.save();
            }
        }
    }

    static void handlePkTypeChange(PlayerAccount p, GameWorld.ZoneInstance z, byte reqPk) {
        if (p == null || reqPk < 0 || reqPk > 3) return;
        if (reqPk == 1) { PacketWriter.send(p.conn, 79, out -> { out.writeByte(3); out.writeInt(p.playerId); out.writeByte(p.pkType); }); return; }
        if (BlackStarEventManager.rejectPkChangeIfHolding(p)
                || PlayerPvpDuelManager.rejectPkChangeIfDueling(p) || MartialArtsArenaManager.rejectPkChangeIfInArena(p)) return;
        p.pkType = reqPk;
        if (z != null) z.broadcast(79, out -> { out.writeByte(3); out.writeInt(p.playerId); out.writeByte(p.pkType); });
        if (z == null || !z.players.contains(p)) PacketWriter.send(p.conn, 79, out -> { out.writeByte(3); out.writeInt(p.playerId); out.writeByte(p.pkType); });
    }
}
