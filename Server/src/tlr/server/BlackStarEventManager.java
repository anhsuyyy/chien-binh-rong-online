package tlr.server;

import java.nio.file.Path;
import java.time.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Sự kiện Ngọc Rồng Sao Đen hằng ngày 20:00 -> 21:00 giờ VN (7 map #111..#117 x 5 khu = 35 viên, <= 390 dòng).
 */
public final class BlackStarEventManager {
    public static final int[] EVENT_MAP_BY_STAR = {0, 111, 112, 113, 114, 115, 116, 117};
    public static final int STAR_ITEM_BASE = 288;
    public static final long HOLD_WIN_MS = 300_000L, GROUND_EXPIRE_MS = 3_600_000L;
    private static final int ZONES = BlackStarMapNpcHelper.BLACK_STAR_ZONES;
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    static final class BallState {
        final int star, mapId;
        final byte zoneId;
        volatile int groundDropId = -1, holderPlayerId = 0;
        int lastAnnouncedMin = 0;
        String holderName = "";
        volatile long holdStartMs = 0L;
        volatile boolean won = false;
        BallState(int star, int mapId, byte zoneId) { this.star = star; this.mapId = mapId; this.zoneId = zoneId; }
    }

    private static final Object EVENT_LOCK = new Object();
    private static final BallState[][] BALLS = new BallState[8][ZONES];
    private static final ConcurrentHashMap<Integer, Integer> HOLDER_TO_KEY = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Integer, Long> PENDING_DEATH_EJECT = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Integer, Map<Integer, Long>> PLAYER_REWARDS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Integer, Long> HOLD_TOAST_CD = new ConcurrentHashMap<>();
    private static final List<String> HISTORY = new ArrayList<>();
    private static volatile boolean eventActive = false, manualSession = false;
    private static volatile String lastScheduledDate = "", suppressedDate = "";
    private static volatile long lastTickCheckMs = 0L, lastRewardCleanupMs = 0L;
    private static long saveSeq = 0L;

    private BlackStarEventManager() {}
    public static void setStorageFileForTest(Path path) { BlackStarRewardStore.setOverridePath(path); resetInMemoryState(); }

    public static void resetInMemoryState() {
        List<Runnable> post = new ArrayList<>();
        synchronized (EVENT_LOCK) {
            clearActiveSessionLocked(post);
            PENDING_DEATH_EJECT.clear(); PLAYER_REWARDS.clear(); HOLD_TOAST_CD.clear(); HISTORY.clear();
            lastScheduledDate = ""; suppressedDate = ""; lastTickCheckMs = 0L; lastRewardCleanupMs = 0L;
        }
        runPost(post);
    }

    public static void load() { load(BlackStarRewardStore.resolveStorePath()); }
    public static void load(Path path) {
        BlackStarRewardStore.LoadedState loaded = BlackStarRewardStore.readFromDisk(path, System.currentTimeMillis());
        synchronized (EVENT_LOCK) {
            PLAYER_REWARDS.clear(); HISTORY.clear();
            lastScheduledDate = loaded.lastScheduledDate; PLAYER_REWARDS.putAll(loaded.rewards); HISTORY.addAll(loaded.history);
        }
    }

    private static BlackStarRewardStore.Snapshot captureSnapshotLocked(long now) {
        Path path = BlackStarRewardStore.resolveStorePath();
        return path == null ? null : new BlackStarRewardStore.Snapshot(path, ++saveSeq,
            BlackStarRewardStore.buildSnapshotJson(lastScheduledDate, PLAYER_REWARDS, HISTORY, now));
    }

    public static boolean isEventActive() { return eventActive; }
    public static boolean isPlayerHoldingBall(int playerId) { return HOLDER_TO_KEY.containsKey(playerId); }
    static void cancelPendingDeathEject(int playerId) { PENDING_DEATH_EJECT.remove(playerId); }
    static void startEventForTest(long now) { startEventInternal(now, true); }
    static BallState getBallState(int star, int zi) { return (star >= 1 && star <= 7 && zi >= 0 && zi < ZONES) ? BALLS[star][zi] : null; }
    static String formatPlayerBuffSummary(int pid) { return BlackStarRewardStore.formatPlayerBuffSummary(PLAYER_REWARDS.get(pid), System.currentTimeMillis()); }

    public static boolean rejectPkChangeIfHolding(PlayerAccount p) {
        if (!FeatureFlags.ENABLE_BLACK_STAR_EVENT || p == null) return false;
        boolean hold = isPlayerHoldingBall(p.playerId);
        if (!hold && !WorldRegions.isBlackStarMap(p.mapId)) return false;
        syncPkToPlayerAndZone(GameWorld.ZONES != null ? GameWorld.getZone(p.mapId, p.zoneId) : null, p, (byte) (hold ? 3 : 2));
        PacketWriter.sendToast(p.conn, hold ? "Đang ôm Ngọc Rồng Sao Đen — không thể tắt cờ PK!" : "Trong Hành tinh Sao Đen luôn bật cờ PK, không thể tắt!");
        return true;
    }

    public static boolean isEventBallDrop(int mapId, byte zoneId, int dropId) {
        if (!FeatureFlags.ENABLE_BLACK_STAR_EVENT || !eventActive || !WorldRegions.isBlackStarMap(mapId) || zoneId < 0 || zoneId >= ZONES || dropId <= 0) return false;
        BallState bs = BALLS[mapId - BlackStarMapNpcHelper.MAP_BASE][zoneId];
        return bs != null && !bs.won && bs.groundDropId == dropId;
    }

    public static void adminStartEvent(PlayerAccount p) {
        if (!FeatureFlags.ENABLE_BLACK_STAR_EVENT) return;
        startEventInternal(System.currentTimeMillis(), true);
        if (p != null) PacketWriter.sendToast(p.conn, "Đã kích hoạt Sự kiện Ngọc Rồng Sao Đen trên 7 bản đồ (5 khu/map)!");
    }

    public static void adminStopEvent(PlayerAccount p) {
        if (!FeatureFlags.ENABLE_BLACK_STAR_EVENT) return;
        long now = System.currentTimeMillis();
        List<Runnable> post = new ArrayList<>(); BlackStarRewardStore.Snapshot snap;
        synchronized (EVENT_LOCK) { suppressedDate = LocalDate.now(VN_ZONE).toString(); clearActiveSessionLocked(post); snap = captureSnapshotLocked(now); }
        runPost(post); BlackStarRewardStore.writeSnapshot(snap);
        BlackStarMapNpcHelper.ejectAllPlayersToKame("Sự kiện Ngọc Rồng Sao Đen đã tạm đóng, bạn được đưa về Đảo Kame!");
        TlrServerMain.broadcastWorldNotice("Sự kiện Ngọc Rồng Sao Đen đã tạm đóng bởi Quản trị viên!");
        if (p != null) PacketWriter.sendToast(p.conn, "Đã kết thúc Sự kiện Ngọc Rồng Sao Đen!");
    }

    public static void adminSendStatus(PlayerAccount p) {
        if (p == null) return;
        StringBuilder sb = new StringBuilder(eventActive ? "NR Sao Đen: ĐANG MỞ | " : "NR Sao Đen: ĐANG ĐÓNG (20h-21h) | ");
        if (eventActive) {
            for (int s = 1; s <= 7; s++) sb.append(s).append("s:").append(BlackStarMapNpcHelper.countRemainingZonesForStar(s)).append("/").append(ZONES).append(" ");
        } else {
            Map<Integer, Long> rw = PLAYER_REWARDS.get(p.playerId);
            sb.append("Buff đang hưởng: ").append(rw == null ? 0 : rw.size()).append(" viên");
        }
        PacketWriter.sendToast(p.conn, sb.toString());
    }

    private static void startEventInternal(long now, boolean manual) {
        List<Runnable> post = new ArrayList<>(); BlackStarRewardStore.Snapshot snap;
        synchronized (EVENT_LOCK) {
            clearActiveSessionLocked(post); eventActive = true; manualSession = manual;
            if (!manual) lastScheduledDate = LocalDate.now(VN_ZONE).toString();
            for (int star = 1; star <= 7; star++) for (byte zi = 0; zi < ZONES; zi++) {
                BallState bs = new BallState(star, EVENT_MAP_BY_STAR[star], zi);
                BALLS[star][zi] = bs; spawnGroundBallLocked(bs, -1f, now, post);
            }
            snap = captureSnapshotLocked(now);
        }
        runPost(post); BlackStarRewardStore.writeSnapshot(snap);
        TlrServerMain.broadcastWorldNotice("Ngọc Rồng Sao Đen đã xuất hiện trên 7 hành tinh (mỗi map 5 khu)! Gặp Rồng Thần Sao Đen tại Đảo Kame để vào và giữ đủ 5 phút!");
    }

    private static void spawnGroundBallLocked(BallState bs, float customX, long now, List<Runnable> post) {
        if (GameWorld.ZONES == null) return;
        GameWorld.ZoneInstance z = GameWorld.getZone(bs.mapId, bs.zoneId); DataMain.MapDef md = DataMain.MAPS.get(bs.mapId);
        if (z == null || md == null) return;
        float x = (customX > 80f && customX < md.pixelW - 80f) ? customX : Math.max(250f, Math.min(md.pixelW - 250f, 4200f));
        GameWorld.GroundDrop d = new GameWorld.GroundDrop();
        d.dropId = GameWorld.NEXT_DROP_ID.getAndIncrement(); d.templateId = STAR_ITEM_BASE + bs.star;
        d.quantity = 1; d.x = x; d.y = md.findSurfaceBelow(x, md.pixelH * 0.5f) + 22f;
        d.ownerPlayerId = 0; d.createdAtMs = now; d.expireAtMs = now + GROUND_EXPIRE_MS; z.drops.put(d.dropId, d);
        bs.groundDropId = d.dropId; bs.holderPlayerId = 0; bs.holderName = ""; bs.holdStartMs = 0L; bs.lastAnnouncedMin = 0;
        post.add(() -> z.broadcast(20, out -> { out.writeByte(0); out.writeInt(d.dropId); out.writeInt(d.templateId); out.writeFloat(d.x); out.writeFloat(d.y); out.writeInt(MobDropPickupManager.encodeDropTimeWithTier(d, now)); }));
    }

    public static boolean tryPickupEventBall(PlayerAccount p, GameWorld.ZoneInstance z, GameWorld.GroundDrop d, long now) {
        if (!FeatureFlags.ENABLE_BLACK_STAR_EVENT || p == null || z == null || d == null) return false;
        int star = d.templateId - STAR_ITEM_BASE;
        if (star < 1 || star > 7 || z.zoneId < 0 || z.zoneId >= ZONES) return false;
        boolean sendHoldingToast = false, sendDuelToast = false;
        synchronized (EVENT_LOCK) {
            BallState bs = eventActive ? BALLS[star][z.zoneId] : null;
            if (bs == null || bs.won || bs.groundDropId != d.dropId || z.mapId != bs.mapId || z.zoneId != bs.zoneId) return false;
            if (p.hp <= 0L) return true;
            if (FeatureFlags.ENABLE_PVP_DUEL && PlayerPvpDuelManager.isInActiveDuel(p.playerId)) sendDuelToast = true;
            else if (HOLDER_TO_KEY.containsKey(p.playerId)) {
                if (now - HOLD_TOAST_CD.getOrDefault(p.playerId, 0L) >= 1500L) { HOLD_TOAST_CD.put(p.playerId, now); sendHoldingToast = true; }
                else return true;
            } else {
                if (!z.drops.remove(d.dropId, d)) return true;
                bs.groundDropId = -1; bs.holderPlayerId = p.playerId; bs.holderName = p.name != null ? p.name : ("#" + p.playerId);
                bs.holdStartMs = now; bs.lastAnnouncedMin = 0; HOLDER_TO_KEY.put(p.playerId, star * 10 + bs.zoneId);
            }
        }
        if (sendDuelToast) { PacketWriter.sendToast(p.conn, "Đang thách đấu PvP 1v1, không thể nhặt Ngọc Rồng Sao Đen!"); return true; }
        if (sendHoldingToast) { PacketWriter.sendToast(p.conn, "Bạn đang giữ Ngọc Rồng Sao Đen, hãy bảo vệ đủ 5 phút trước khi nhặt viên khác!"); return true; }
        z.broadcast(20, out -> { out.writeByte(2); out.writeInt(d.dropId); out.writeInt(p.playerId); });
        syncPkToPlayerAndZone(z, p, (byte) 3); PacketWriter.sendHudBuffTimers(p);
        DataMain.MapDef md = DataMain.MAPS.get(z.mapId);
        String msg = p.name + " đã nhặt Ngọc Rồng Sao Đen " + star + " sao tại " + (md != null ? md.name : ("#" + z.mapId)) + " Khu " + z.zoneId + "! Hãy giữ đủ 5 phút!";
        PacketWriter.sendToast(p.conn, msg); TlrServerMain.broadcastWorldNotice(msg);
        return true;
    }

    public static void onPlayerDeath(GameWorld.ZoneInstance z, PlayerAccount p) {
        long now = System.currentTimeMillis();
        dropHeldBall(p, z, "đã gục và đánh rơi", now);
        if (FeatureFlags.ENABLE_BLACK_STAR_EVENT && p != null && WorldRegions.isBlackStarMap(p.mapId)) PENDING_DEATH_EJECT.put(p.playerId, now + 1_200L);
    }

    public static void onPlayerLeaveOrDisconnect(PlayerAccount p) {
        if (p == null) return;
        PENDING_DEATH_EJECT.remove(p.playerId);
        dropHeldBall(p, GameWorld.ZONES != null ? GameWorld.getZone(p.mapId, p.zoneId) : null, "đã rời khu và đánh rơi", System.currentTimeMillis());
    }

    private static void dropHeldBall(PlayerAccount p, GameWorld.ZoneInstance z, String reason, long now) {
        if (!FeatureFlags.ENABLE_BLACK_STAR_EVENT || p == null) return;
        int star, zi, dropMapId; boolean resetPk; List<Runnable> post = new ArrayList<>(1);
        synchronized (EVENT_LOCK) {
            Integer keyObj = HOLDER_TO_KEY.get(p.playerId);
            if (keyObj == null) return;
            star = keyObj / 10; zi = keyObj % 10;
            BallState bs = (star >= 1 && star <= 7 && zi >= 0 && zi < ZONES) ? BALLS[star][zi] : null;
            if (!eventActive || bs == null || bs.won || bs.holderPlayerId != p.playerId) return;
            HOLDER_TO_KEY.remove(p.playerId, keyObj); resetPk = !HOLDER_TO_KEY.containsKey(p.playerId); dropMapId = bs.mapId;
            spawnGroundBallLocked(bs, (p.mapId == dropMapId && p.zoneId == zi) ? p.x : -1f, now, post);
        }
        runPost(post);
        if (resetPk) syncPkToPlayerAndZone((z != null && z.mapId == dropMapId && z.zoneId == zi) ? z : GameWorld.getZone(dropMapId, (byte) zi), p, WorldRegions.isBlackStarMap(p.mapId) ? (byte) 2 : (byte) 0);
        PacketWriter.sendHudBuffTimers(p); DataMain.MapDef md = DataMain.MAPS.get(dropMapId);
        TlrServerMain.broadcastWorldNotice(p.name + " " + reason + " Ngọc Rồng Sao Đen " + star + " sao tại " + (md != null ? md.name : ("#" + dropMapId)) + " Khu " + zi + "!");
    }

    public static void tick(long now) {
        if (!FeatureFlags.ENABLE_BLACK_STAR_EVENT) return;
        if (lastRewardCleanupMs == 0L || now < lastRewardCleanupMs || (now - lastRewardCleanupMs) >= 5_000L) { lastRewardCleanupMs = now; cleanupExpiredRewards(now); }
        for (Integer pid : PENDING_DEATH_EJECT.keySet()) {
            Long exp = PENDING_DEATH_EJECT.get(pid);
            if (exp != null && now >= exp && PENDING_DEATH_EJECT.remove(pid, exp)) {
                PlayerAccount pl = PlayerTradeExecutor.findOnlinePlayer(pid);
                if (pl != null && pl.hp <= 0L && WorldRegions.isBlackStarMap(pl.mapId)) BlackStarMapNpcHelper.ejectDeadPlayerToKame(pl);
            }
        }
        ZonedDateTime vn = Instant.ofEpochMilli(now).atZone(VN_ZONE); String today = vn.toLocalDate().toString();
        if (!eventActive) { if (vn.getHour() == 20 && !today.equals(lastScheduledDate) && !today.equals(suppressedDate)) startEventInternal(now, false); return; }
        if (!manualSession && vn.getHour() >= 21) {
            List<int[]> holders = new ArrayList<>();
            synchronized (EVENT_LOCK) {
                for (int s = 1; s <= 7; s++) for (int zi = 0; zi < ZONES; zi++) if (BALLS[s][zi] != null && !BALLS[s][zi].won && BALLS[s][zi].holderPlayerId > 0) holders.add(new int[]{s, zi, BALLS[s][zi].holderPlayerId});
            }
            for (int[] h : holders) grantStarReward(h[0], h[1], h[2], now);
            List<Runnable> post = new ArrayList<>(); BlackStarRewardStore.Snapshot snap;
            synchronized (EVENT_LOCK) { clearActiveSessionLocked(post); snap = captureSnapshotLocked(now); }
            runPost(post); BlackStarRewardStore.writeSnapshot(snap);
            BlackStarMapNpcHelper.ejectAllPlayersToKame("Sự kiện Ngọc Rồng Sao Đen 20:00-21:00 đã kết thúc, bạn được đưa về Đảo Kame!");
            TlrServerMain.broadcastWorldNotice("Sự kiện Ngọc Rồng Sao Đen 20:00-21:00 đã kết thúc! Phần thưởng đã trao cho người đang giữ ngọc.");
            return;
        }
        if (now - lastTickCheckMs < 500L) return;
        lastTickCheckMs = now; boolean wonAny = false;
        for (int s = 1; s <= 7; s++) for (int zi = 0; zi < ZONES; zi++) {
            int winPid = 0, announceMapId = 0; String zoneAnnounce = null;
            synchronized (EVENT_LOCK) {
                BallState bs = BALLS[s][zi];
                if (bs == null || bs.won || bs.holderPlayerId <= 0) continue;
                long heldMs = now - bs.holdStartMs;
                if (heldMs >= HOLD_WIN_MS) winPid = bs.holderPlayerId;
                else {
                    int minDone = (int) (heldMs / 60_000L);
                    if (minDone > bs.lastAnnouncedMin && minDone >= 1 && minDone <= 4) { bs.lastAnnouncedMin = minDone; announceMapId = bs.mapId; zoneAnnounce = bs.holderName + " đang ôm Ngọc Rồng Sao Đen " + s + " sao — còn " + (5 - minDone) + " phút!"; }
                }
            }
            if (zoneAnnounce != null && GameWorld.ZONES != null) {
                GameWorld.ZoneInstance z = GameWorld.getZone(announceMapId, (byte) zi);
                if (z != null) {
                    final String notice = zoneAnnounce;
                    for (PlayerAccount pl : z.players) if (pl != null && pl.conn != null && pl.conn.isConnected()) PacketWriter.sendToast(pl.conn, notice);
                    z.broadcast(5, out -> { out.writeByte(2); out.writeInt(0); out.writeUTF("THÔNG BÁO"); out.writeUTF(notice); });
                }
            }
            if (winPid > 0) { grantStarReward(s, zi, winPid, now); wonAny = true; }
        }
        if (wonAny) checkAllBallsDone();
    }

    private static void cleanupExpiredRewards(long now) {
        if (PLAYER_REWARDS.isEmpty()) return;
        List<Integer> expiredPids = new ArrayList<>();
        synchronized (EVENT_LOCK) {
            Iterator<Map.Entry<Integer, Map<Integer, Long>>> it = PLAYER_REWARDS.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<Integer, Map<Integer, Long>> e = it.next();
                if (e.getValue().entrySet().removeIf(se -> se.getValue() <= now)) expiredPids.add(e.getKey());
                if (e.getValue().isEmpty()) it.remove();
            }
        }
        for (int pid : expiredPids) {
            PlayerAccount pl = PlayerTradeExecutor.findOnlinePlayer(pid);
            if (pl != null) { pl.recalcStats(false); if (pl.conn != null && pl.conn.isConnected()) PacketWriter.sendFullMyPlayerRefresh(pl.conn, pl); }
        }
    }

    private static void grantStarReward(int star, int zi, int winnerPid, long now) {
        PlayerAccount winner = PlayerTradeExecutor.findOnlinePlayer(winnerPid);
        String winnerName, clanName = ""; int clanId = 0, mapId;
        synchronized (EVENT_LOCK) {
            BallState bs = BALLS[star][zi];
            if (bs == null || bs.won || bs.holderPlayerId != winnerPid) return;
            bs.won = true; bs.holderPlayerId = 0; mapId = bs.mapId;
            winnerName = (winner != null && winner.name != null) ? winner.name : bs.holderName;
            HOLDER_TO_KEY.remove(winnerPid);
        }
        long expiresAt = computeRewardExpiryMs(now); Set<Integer> recipients = new LinkedHashSet<>(); recipients.add(winnerPid);
        if (FeatureFlags.ENABLE_CLAN_SYSTEM && winner != null && winner.clanId > 0) {
            ClanDataStore.ClanRecord clan = ClanManager.getClanById(winner.clanId);
            if (clan != null) {
                clanId = clan.id; clanName = clan.name != null ? clan.name : "";
                synchronized (ClanDataStore.CLAN_LOCK) { for (ClanDataStore.ClanMember m : clan.members) if (m != null && m.playerId > 0) recipients.add(m.playerId); }
            }
        }
        BlackStarRewardStore.Snapshot snap;
        synchronized (EVENT_LOCK) {
            for (int pid : recipients) PLAYER_REWARDS.computeIfAbsent(pid, k -> new ConcurrentHashMap<>()).put(star, expiresAt);
            HISTORY.add(0, now + "|" + star + "|" + winnerPid + "|" + winnerName + "|" + clanId + "|" + expiresAt);
            if (HISTORY.size() > 100) HISTORY.remove(HISTORY.size() - 1);
            snap = captureSnapshotLocked(now);
        }
        BlackStarRewardStore.writeSnapshot(snap);
        if (winner != null && !HOLDER_TO_KEY.containsKey(winnerPid)) {
            syncPkToPlayerAndZone(GameWorld.ZONES != null ? GameWorld.getZone(winner.mapId, winner.zoneId) : GameWorld.getZone(mapId, (byte) zi), winner, WorldRegions.isBlackStarMap(winner.mapId) ? (byte) 2 : (byte) 0);
        }
        for (int pid : recipients) {
            PlayerAccount online = PlayerTradeExecutor.findOnlinePlayer(pid);
            if (online != null) { online.recalcStats(false); if (online.conn != null && online.conn.isConnected()) { PacketWriter.sendFullMyPlayerRefresh(online.conn, online); PacketWriter.sendHudBuffTimers(online); PacketWriter.sendToast(online.conn, "Chiến thắng Ngọc Rồng Sao Đen " + star + " sao (" + describeStarBuff(star) + " trong 24h)!"); } }
        }
        TlrServerMain.broadcastWorldNotice("Chúc mừng " + winnerName + (clanName.isEmpty() ? "" : (" (Bang " + clanName + ")")) + " đã giữ thành công Ngọc Rồng Sao Đen " + star + " sao Khu " + zi + " (" + describeStarBuff(star) + ")!");
    }

    private static void checkAllBallsDone() {
        boolean allDone = true;
        synchronized (EVENT_LOCK) {
            if (!eventActive) return;
            outer: for (int s = 1; s <= 7; s++) for (int zi = 0; zi < ZONES; zi++) if (BALLS[s][zi] != null && !BALLS[s][zi].won) { allDone = false; break outer; }
            if (allDone) eventActive = false;
        }
        if (allDone) {
            TlrServerMain.broadcastWorldNotice("Toàn bộ 35 viên Ngọc Rồng Sao Đen hôm nay đã có chủ!");
            BlackStarMapNpcHelper.ejectAllPlayersToKame("Toàn bộ 35 viên Ngọc Rồng Sao Đen đã có chủ, bạn được đưa về Đảo Kame!");
        }
    }

    private static void clearActiveSessionLocked(List<Runnable> post) {
        eventActive = false; PENDING_DEATH_EJECT.clear();
        List<Integer> oldHolders = new ArrayList<>(HOLDER_TO_KEY.keySet()); HOLDER_TO_KEY.clear();
        for (int pid : oldHolders) post.add(() -> {
            PlayerAccount pl = PlayerTradeExecutor.findOnlinePlayer(pid);
            if (pl != null) { syncPkToPlayerAndZone(GameWorld.ZONES != null ? GameWorld.getZone(pl.mapId, pl.zoneId) : null, pl, WorldRegions.isBlackStarMap(pl.mapId) ? (byte) 2 : (byte) 0); PacketWriter.sendHudBuffTimers(pl); }
        });
        for (int s = 1; s <= 7; s++) for (int zi = 0; zi < ZONES; zi++) {
            BallState bs = BALLS[s][zi];
            if (bs != null && bs.groundDropId > 0 && GameWorld.ZONES != null) {
                GameWorld.ZoneInstance z = GameWorld.getZone(bs.mapId, bs.zoneId);
                if (z != null && z.drops.remove(bs.groundDropId) != null) { final int did = bs.groundDropId; post.add(() -> z.broadcast(20, out -> { out.writeByte(2); out.writeInt(did); out.writeInt(0); })); }
            }
            BALLS[s][zi] = null;
        }
    }

    private static void runPost(List<Runnable> post) { for (Runnable r : post) r.run(); }
    public static void applyActiveBuffs(PlayerAccount p, PlayerAccount.EquipBonus eb) { applyActiveBuffs(p, eb, System.currentTimeMillis()); }
    static void applyActiveBuffs(PlayerAccount p, PlayerAccount.EquipBonus eb, long now) {
        if (FeatureFlags.ENABLE_BLACK_STAR_EVENT && p != null && eb != null) BlackStarRewardStore.applyBuffMap(PLAYER_REWARDS.get(p.playerId), eb, now);
    }

    static void appendHudBuffs(PlayerAccount p, long now, List<int[]> entries) {
        if (!FeatureFlags.ENABLE_BLACK_STAR_EVENT || p == null) return;
        int holdingStar = 0; Integer hk = HOLDER_TO_KEY.get(p.playerId);
        if (hk != null) {
            BallState bs = getBallState(hk / 10, hk % 10);
            if (bs != null && bs.holderPlayerId == p.playerId) { holdingStar = bs.star; entries.add(new int[]{439288 + bs.star, (int) Math.max(500L, (bs.holdStartMs + HOLD_WIN_MS) - now)}); }
        }
        Map<Integer, Long> rw = PLAYER_REWARDS.get(p.playerId);
        if (rw != null) for (int s = 1; s <= 7; s++) if (s != holdingStar) { long exp = rw.getOrDefault(s, 0L); if (exp > now) entries.add(new int[]{439288 + s, (int) Math.min(Integer.MAX_VALUE, exp - now)}); }
    }

    static long getHudSig(PlayerAccount p, long now) {
        if (!FeatureFlags.ENABLE_BLACK_STAR_EVENT || p == null) return 0L;
        long h = HOLDER_TO_KEY.getOrDefault(p.playerId, 0) * 131L;
        Map<Integer, Long> rw = PLAYER_REWARDS.get(p.playerId);
        if (rw != null) for (int s = 1; s <= 7; s++) { long exp = rw.getOrDefault(s, 0L); if (exp > now) h ^= (s * 997L + exp / 1000L); }
        return h;
    }

    static int getGroundDropIdForStarTest(int star) { return getGroundDropIdForStarZoneTest(star, 0); }
    static int getGroundDropIdForStarZoneTest(int star, int zone) {
        synchronized (EVENT_LOCK) { BallState bs = getBallState(star, zone); return bs != null ? bs.groundDropId : -1; }
    }

    static void syncPkToPlayerAndZone(GameWorld.ZoneInstance z, PlayerAccount p, byte pkType) {
        p.pkType = pkType;
        if (z != null && !z.players.isEmpty()) z.broadcast(79, out -> { out.writeByte(3); out.writeInt(p.playerId); out.writeByte(pkType); });
        if (p.conn != null && p.conn.isConnected() && (z == null || !z.players.contains(p))) PacketWriter.send(p.conn, 79, out -> { out.writeByte(3); out.writeInt(p.playerId); out.writeByte(pkType); });
    }

    static long computeRewardExpiryMs(long now) { return BlackStarRewardStore.computeRewardExpiryMs(now); }
    static String describeStarBuff(int star) { return BlackStarRewardStore.describeStarBuff(star); }
}
