package tlr.server;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Phó bản Bang hội Doanh Trại Độc Nhãn (7 phòng: #38 -> #39 -> #68 -> #67 -> #66 -> #69 -> #70):
 *  - 30 phút/phiên, mỗi Bang mở là 1 phó bản riêng không có Khu (không giới hạn 5 phòng), 1 lượt/Bang/ngày & 1 lượt/nhân vật/ngày.
 *  - Chống deadlock: không bao giờ giữ DUNGEON_LOCK khi gọi BossAiManager.*, ClanManager.* hoặc joinZoneAndSendMap.
 */
public final class DoanhTraiDungeon {
    /** Trần kỹ thuật bảo vệ dải ID Boss (200_000..249_999); thay cho trần cũ 5 phòng. */
    public static final int MAX_ACTIVE_INSTANCES = 4999;
    public static final long DURATION_MS = 30L * 60_000L;
    public static final long POST_CLEAR_GRACE_MS = 60_000L;
    public static final int ENTRY_NPC_MAP_ID = 19;
    public static final float EXIT_X = 1400f;
    public static final long CLEAR_GOLD_REWARD = 10_000_000L;
    public static final long CLEAR_EXP_REWARD = 5_000_000L;
    public static final long CLEAR_CLAN_EXP_REWARD = 200_000L;

    public static final class Instance {
        public final int id;
        public boolean active, cleared, closing, warned5Min, warned1Min;
        public int clanId, ownerPlayerId;
        public String clanName, ownerName;
        public float powerScale = 1.0f;
        long peakMaxHp, peakMaxAtk;
        public long openedAtMs, expiresAtMs, closeAtMs;
        public final boolean[] roomClearedAnnounced = new boolean[WorldRegions.DOANH_TRAI_ROOMS.length];
        public final Set<Integer> participantPlayerIds = new HashSet<>();
        public final Set<Integer> rewardedPlayerIds = new HashSet<>();

        public Instance(int id) { this.id = id; }
    }

    static final Object DUNGEON_LOCK = new Object();
    private static final Map<Integer, Instance> ACTIVE_BY_ID = new LinkedHashMap<>();
    private DoanhTraiDungeon() {}
    public static int activeInstanceCount() { synchronized (DUNGEON_LOCK) { return ACTIVE_BY_ID.size(); } }
    private static int allocateInstanceIdLocked() {
        for (int id = 1; id <= MAX_ACTIVE_INSTANCES; id++) if (!ACTIVE_BY_ID.containsKey(id)) return id;
        return -1;
    }

    public static void resetAll() {
        List<Integer> ids;
        synchronized (DUNGEON_LOCK) {
            ids = new ArrayList<>(ACTIVE_BY_ID.keySet());
            for (Instance inst : ACTIVE_BY_ID.values()) resetInstanceFieldsLocked(inst);
            ACTIVE_BY_ID.clear();
        }
        for (int id : ids) { BossAiManager.clearDoanhTraiInstanceBosses(id); cleanupInstanceZones(id); }
        if (GameWorld.ZONES != null) {
            GameWorld.ZONES.entrySet().removeIf(e -> e.getValue() != null && WorldRegions.isDoanhTraiMap(e.getValue().mapId));
        }
    }

    private static void cleanupInstanceZones(int instId) {
        if (instId <= 0) return;
        for (int mapId : WorldRegions.DOANH_TRAI_ROOMS) GameWorld.removePrivateZone(mapId, instId);
    }

    private static void resetInstanceFieldsLocked(Instance inst) {
        inst.active = inst.cleared = inst.closing = inst.warned5Min = inst.warned1Min = false;
        inst.clanId = inst.ownerPlayerId = 0; inst.clanName = inst.ownerName = null; inst.powerScale = 1.0f;
        inst.peakMaxHp = inst.peakMaxAtk = 0L;
        inst.openedAtMs = inst.expiresAtMs = inst.closeAtMs = 0L;
        inst.participantPlayerIds.clear(); inst.rewardedPlayerIds.clear(); Arrays.fill(inst.roomClearedAnnounced, false);
    }

    public static Instance getInstance(int instId) {
        if (instId <= 0) return null;
        synchronized (DUNGEON_LOCK) { return ACTIVE_BY_ID.get(instId); }
    }

    public static Instance findActiveForClan(int clanId) {
        if (clanId <= 0) return null;
        synchronized (DUNGEON_LOCK) { return findActiveForClanLocked(clanId); }
    }

    private static Instance findActiveForClanLocked(int clanId) {
        for (Instance inst : ACTIVE_BY_ID.values()) {
            if (inst.active && !inst.closing && inst.clanId == clanId) return inst;
        }
        return null;
    }

    public static Instance findActiveForPlayer(PlayerAccount p) {
        if (p == null || p.clanId <= 0) return null;
        synchronized (DUNGEON_LOCK) {
            if (p.doanhTraiInstanceId > 0) {
                Instance inst = ACTIVE_BY_ID.get(p.doanhTraiInstanceId);
                if (inst != null && inst.active && !inst.closing && inst.clanId == p.clanId) return inst;
            }
            return findActiveForClanLocked(p.clanId);
        }
    }

    public static Instance findReconnectableInstance(PlayerAccount p) {
        if (p == null || p.clanId <= 0 || p.playerId <= 0) return null;
        long now = System.currentTimeMillis();
        synchronized (DUNGEON_LOCK) {
            Instance inst = findActiveForClanLocked(p.clanId);
            return (inst != null && !inst.cleared && now < inst.expiresAtMs && inst.participantPlayerIds.contains(p.playerId)) ? inst : null;
        }
    }

    /** Mở phiên mới cho Bang hội hoặc đưa thành viên vào phiên Bang đang hoạt động. Trả false nếu bị từ chối. */
    public static boolean openOrEnter(PlayerAccount p) {
        if (!FeatureFlags.ENABLE_DOANH_TRAI || p == null) return false;
        if (FeatureFlags.ENABLE_PLAYER_TRADE && PlayerTradeManager.rejectIfTrading(p)) return false;
        if (p.hp <= 0L) { PacketWriter.sendToast(p.conn, "Không thể vào Phó bản Trại Độc Nhãn khi đang kiệt sức!"); return false; }
        if (p.isCrowdControlled(System.currentTimeMillis())) { PacketWriter.sendToast(p.conn, "Đang bị khống chế, không thể vào Phó bản!"); return false; }
        String gateReason = QuestManager.checkMapGateReason(p, WorldRegions.DOANH_TRAI_ROOMS[0]);
        if (gateReason != null) { PacketWriter.sendToast(p.conn, gateReason); return false; }
        ClanDataStore.ClanRecord clan = (p.clanId > 0) ? ClanManager.getClanById(p.clanId) : null;
        if (clan == null || ClanManager.getPlayerClan(p) == null) { PacketWriter.sendToast(p.conn, "Bạn cần gia nhập Bang hội để mở Phó bản Doanh Trại Độc Nhãn!"); return false; }

        DoanhTraiScalingHelper.ScaleSnapshot initScale = DoanhTraiScalingHelper.computeInitialScale(clan, p);
        long now = System.currentTimeMillis(), remMin = 0L;
        int slotToEnter = -1; boolean openedNew = false; String denyMsg = null;
        Instance existingToScale = null;

        synchronized (DUNGEON_LOCK) {
            Instance existing = findActiveForClanLocked(clan.id);
            if (existing != null) {
                if (existing.cleared || now >= existing.expiresAtMs) denyMsg = "Phó bản Trại Độc Nhãn của Bang đã kết thúc, vui lòng chờ đóng phòng!";
                else if (DoanhTraiDailyStore.hasPlayerRunToday(p.playerId) && !existing.participantPlayerIds.contains(p.playerId)) denyMsg = "Bạn đã tham gia Doanh Trại Độc Nhãn ở Bang khác hôm nay rồi!";
                else {
                    existing.participantPlayerIds.add(p.playerId); DoanhTraiDailyStore.markPlayerRunToday(p.playerId);
                    p.doanhTraiInstanceId = existing.id; slotToEnter = existing.id; existingToScale = existing;
                    remMin = Math.max(1L, (existing.expiresAtMs - now + 59_999L) / 60_000L);
                }
            } else if (DoanhTraiDailyStore.hasClanRunToday(clan.id)) denyMsg = "Bang hội của bạn đã hết lượt Doanh Trại Độc Nhãn hôm nay! Hãy quay lại sau 00:00.";
            else if (DoanhTraiDailyStore.hasPlayerRunToday(p.playerId)) denyMsg = "Bạn đã tham gia Doanh Trại Độc Nhãn hôm nay rồi! Hãy quay lại sau 00:00.";
            else {
                int newId = allocateInstanceIdLocked();
                if (newId <= 0) denyMsg = "Hệ thống Phó bản Trại Độc Nhãn đang quá tải, vui lòng thử lại sau!";
                else {
                    Instance free = new Instance(newId);
                    resetDungeonRoomsAndMobs(free.id, initScale.peakMaxHp, initScale.peakMaxAtk);
                    free.active = true; free.clanId = clan.id; free.clanName = clan.name;
                    free.ownerPlayerId = p.playerId; free.ownerName = p.name;
                    free.peakMaxHp = initScale.peakMaxHp; free.peakMaxAtk = initScale.peakMaxAtk;
                    free.powerScale = DoanhTraiScalingHelper.computeLegacyPowerScale(initScale.peakMaxHp, initScale.peakMaxAtk);
                    free.openedAtMs = now; free.expiresAtMs = now + DURATION_MS;
                    free.participantPlayerIds.add(p.playerId); ACTIVE_BY_ID.put(free.id, free);
                    p.doanhTraiInstanceId = free.id; DoanhTraiDailyStore.markClanAndPlayerRunToday(clan.id, p.playerId);
                    slotToEnter = free.id; openedNew = true;
                }
            }
        }

        if (denyMsg != null) { PacketWriter.sendToast(p.conn, denyMsg); return false; }
        if (openedNew) {
            Instance openedInst; long spawnHp, spawnAtk;
            synchronized (DUNGEON_LOCK) {
                openedInst = ACTIVE_BY_ID.get(slotToEnter);
                spawnHp = openedInst != null ? openedInst.peakMaxHp : initScale.peakMaxHp;
                spawnAtk = openedInst != null ? openedInst.peakMaxAtk : initScale.peakMaxAtk;
            }
            DoanhTraiBossSpawner.spawnDoanhTraiInstanceBosses(slotToEnter, spawnHp, spawnAtk, now);
            DoanhTraiScalingHelper.syncBossesIfPeakRaised(openedInst, slotToEnter, spawnHp, spawnAtk);
            enterRoom0(p, slotToEnter);
            ClanManager.broadcastClanToast(clan.id,
                "Bang " + clan.name + " đã mở Phó bản Doanh Trại Độc Nhãn (30 phút)! Gặp Lính canh tháp ở Rừng Karin để vào chiến cùng đồng đội!");
        } else {
            if (existingToScale != null) DoanhTraiScalingHelper.raiseScaleIfStronger(existingToScale, p, slotToEnter);
            enterRoom0(p, slotToEnter);
            PacketWriter.sendToast(p.conn, "Vào Phó bản Trại Độc Nhãn của Bang (còn " + remMin + " phút)!");
        }
        return true;
    }

    static long getActivePeakMaxHp(int clanId) {
        synchronized (DUNGEON_LOCK) { Instance st = findActiveForClanLocked(clanId); return st != null ? st.peakMaxHp : 0L; }
    }

    static long getActivePeakMaxAtk(int clanId) {
        synchronized (DUNGEON_LOCK) { Instance st = findActiveForClanLocked(clanId); return st != null ? st.peakMaxAtk : 0L; }
    }

    private static void resetDungeonRoomsAndMobs(int instId, long peakMaxHp, long peakMaxAtk) {
        for (int roomIdx = 0; roomIdx < WorldRegions.DOANH_TRAI_ROOMS.length; roomIdx++) {
            GameWorld.ZoneInstance z = GameWorld.getZone(WorldRegions.DOANH_TRAI_ROOMS[roomIdx], instId);
            z.drops.clear();
            z.rebuildMobs();
            DoanhTraiScalingHelper.applyRoomMobScale(z, roomIdx, peakMaxHp, peakMaxAtk, false);
        }
    }

    private static void enterRoom0(PlayerAccount p, int instanceId) {
        int startMap = WorldRegions.DOANH_TRAI_ROOMS[0];
        DataMain.MapDef md = DataMain.MAPS.get(startMap);
        if (md != null) GameWorld.joinZoneAndSendMap(p, startMap, instanceId, 420f, md.findGroundY(420f) + 68f, false);
    }

    public static String checkForwardPortalLock(PlayerAccount p, int fromMapId, int toMapId) {
        int fromIdx = WorldRegions.doanhTraiRoomIndex(fromMapId), toIdx = WorldRegions.doanhTraiRoomIndex(toMapId);
        if (fromIdx < 0 || toIdx <= fromIdx) return null;
        Instance st = findActiveForPlayer(p);
        if (st != null && p.zoneId == st.id) DoanhTraiScalingHelper.raiseScaleIfStronger(st, p, st.id);
        int alive = countAliveMobs(GameWorld.getZone(fromMapId, p.zoneId));
        if (alive <= 0) return null;
        DataMain.MapDef nextMd = DataMain.MAPS.get(toMapId);
        String nextName = nextMd != null ? nextMd.name : ("Phòng #" + toMapId);
        return "Còn " + alive + " quân Độc Nhãn trong phòng! Hãy tiêu diệt hết để mở cửa sang " + nextName + "!";
    }

    public static int countAliveMobs(GameWorld.ZoneInstance z) {
        if (z == null) return 0;
        int alive = 0;
        for (GameWorld.LiveMob m : z.mobs) if (m.hp > 0) alive++;
        return alive + BossAiManager.countAliveDungeonBossesInZone(z);
    }

    public static void onDungeonMobKilled(GameWorld.ZoneInstance z, PlayerAccount killer, GameWorld.LiveMob m,
                                          List<GameWorld.GroundDrop> spawned, long now) {
        if (!FeatureFlags.ENABLE_DOANH_TRAI || z == null) return;
        int roomIdx = WorldRegions.doanhTraiRoomIndex(z.mapId);
        if (roomIdx < 0 || (m != null && m.mobId >= BossRuntime.BOSS_DUNGEON_ID_BASE)) return;
        if (m != null) { m.noRespawn = true; m.respawnAtMs = 0L; }
        handleRoomEnemyCleared(z, roomIdx, killer, m, spawned, now);
    }

    public static void onDungeonBossKilled(GameWorld.ZoneInstance z, PlayerAccount killer, GameWorld.LiveMob bossMob, long now) {
        if (!FeatureFlags.ENABLE_DOANH_TRAI || z == null) return;
        int roomIdx = WorldRegions.doanhTraiRoomIndex(z.mapId);
        if (roomIdx < 0) return;

        List<GameWorld.GroundDrop> spawned = new ArrayList<>();
        if (roomIdx >= 2 && roomIdx <= 5 && FeatureFlags.ENABLE_CLAN_SYSTEM
                && DataMain.ITEMS.containsKey(ClanManager.ITEM_CLAN_FLAG)
                && ThreadLocalRandom.current().nextInt(100) < 20) {
            DataMain.MapDef curMd = DataMain.MAPS.get(z.mapId); float dropX = bossMob != null ? bossMob.x : 1400f;
            float dropY = resolveDropY(curMd, dropX, bossMob != null ? bossMob.y : 300f);
            GameWorld.spawnDrop(z, spawned, ClanManager.ITEM_CLAN_FLAG, 1, 0L, dropX + 22f, dropY, killer != null ? killer.playerId : -1, now);
        }
        if (FeatureFlags.ENABLE_PETS) PetGearTierManager.tryDropDungeonBossPetLoot(z, spawned, killer, bossMob, roomIdx == WorldRegions.DOANH_TRAI_ROOMS.length - 1, now);
        if (FeatureFlags.ENABLE_COSTUME_SOUL) CostumeSoulManager.tryDropSoulStoneFromDungeonBoss(z, spawned, killer, bossMob, now);
        handleRoomEnemyCleared(z, roomIdx, killer, bossMob, spawned, now);
        if (!spawned.isEmpty()) MobDropPickupManager.broadcastSpawnedDrops(z, bossMob != null ? bossMob : new GameWorld.LiveMob(), spawned, now);
    }

    private static float resolveDropY(DataMain.MapDef md, float x, float rawY) { return (md != null ? md.findSurfaceBelow(x, rawY) : rawY) + 22f; }

    private static void handleRoomEnemyCleared(GameWorld.ZoneInstance z, int roomIdx, PlayerAccount killer,
                                               GameWorld.LiveMob refMob, List<GameWorld.GroundDrop> spawned, long now) {
        if (countAliveMobs(z) > 0) return;
        int slotId, clanId;
        boolean isFinalRoom = (roomIdx == WorldRegions.DOANH_TRAI_ROOMS.length - 1);
        List<PlayerAccount> playersToReward = Collections.emptyList();
        synchronized (DUNGEON_LOCK) {
            Instance inst = ACTIVE_BY_ID.get(z.zoneId);
            if (inst == null || !inst.active || inst.closing || inst.roomClearedAnnounced[roomIdx]) return;
            inst.roomClearedAnnounced[roomIdx] = true;
            slotId = inst.id; clanId = inst.clanId;
            if (isFinalRoom) {
                inst.cleared = true; inst.closeAtMs = now + POST_CLEAR_GRACE_MS;
                playersToReward = new ArrayList<>();
                for (PlayerAccount pl : collectPlayersInInstance(inst.id))
                    if (pl != null && !pl.isBoss && pl.clanId == inst.clanId && inst.rewardedPlayerIds.add(pl.playerId)) playersToReward.add(pl);
            }
        }

        DataMain.MapDef curMd = DataMain.MAPS.get(z.mapId);
        String curName = curMd != null ? curMd.name : ("Phòng " + (roomIdx + 1));
        if (!isFinalRoom) {
            DataMain.MapDef nextMd = DataMain.MAPS.get(WorldRegions.DOANH_TRAI_ROOMS[roomIdx + 1]);
            broadcastInstanceToast(slotId, "Đã dọn sạch " + curName + "! Cổng tiến vào " + (nextMd != null ? nextMd.name : ("Phòng " + (roomIdx + 2))) + " đã mở!");
            return;
        }

        float dropX = refMob != null ? refMob.x : 1400f;
        float dropY = resolveDropY(curMd, dropX, refMob != null ? refMob.y : 300f);
        int ownerId = killer != null ? killer.playerId : -1;
        int db1 = 185 + ThreadLocalRandom.current().nextInt(4), db2 = 185 + ThreadLocalRandom.current().nextInt(4);
        if (DataMain.ITEMS.containsKey(db1)) GameWorld.spawnDrop(z, spawned, db1, 1, 0L, dropX - 42f, dropY, ownerId, now);
        if (DataMain.ITEMS.containsKey(db2)) GameWorld.spawnDrop(z, spawned, db2, 1, 0L, dropX + 42f, dropY, ownerId, now);
        if (FeatureFlags.ENABLE_CLAN_SYSTEM && DataMain.ITEMS.containsKey(ClanManager.ITEM_CLAN_FLAG)) GameWorld.spawnDrop(z, spawned, ClanManager.ITEM_CLAN_FLAG, 1, 0L, dropX + 18f, dropY, ownerId, now);
        if (DataMain.ITEMS.containsKey(102)) GameWorld.spawnDrop(z, spawned, 102, 3, 0L, dropX, dropY, ownerId, now);

        for (PlayerAccount pl : playersToReward) { pl.gold += CLEAR_GOLD_REWARD; GameWorld.addPlayerExp(pl, CLEAR_EXP_REWARD); PacketWriter.sendCurrencies(pl.conn, pl); pl.save(); }
        if (clanId > 0) ClanManager.addClanBonusExp(clanId, CLEAR_CLAN_EXP_REWARD);
        broadcastInstanceToast(slotId,
            "CHIẾN THẮNG! Đã phá đảo Phó bản Trại Độc Nhãn (+10.000.000 Vàng, +5.000.000 EXP, +200.000 EXP Bang, Cờ lệnh bang & Ngọc Rồng)! Phó bản đóng sau 60 giây.");
    }

    public static void leaveDungeon(PlayerAccount p, String toast) {
        if (p == null) return;
        int prevSlot = WorldRegions.isDoanhTraiMap(p.mapId) ? p.zoneId : p.doanhTraiInstanceId;
        p.doanhTraiInstanceId = -1;
        DataMain.MapDef exitMd = DataMain.MAPS.get(ENTRY_NPC_MAP_ID);
        if (exitMd != null) GameWorld.joinZoneAndSendMap(p, ENTRY_NPC_MAP_ID, GameWorld.pickZoneForMapChange(ENTRY_NPC_MAP_ID), EXIT_X, exitMd.findGroundY(EXIT_X) + 68f, false);
        if (toast != null) PacketWriter.sendToast(p.conn, toast);

        boolean clearBosses = false;
        synchronized (DUNGEON_LOCK) {
            Instance inst = ACTIVE_BY_ID.get(prevSlot);
            if (inst != null && inst.active && !inst.closing && inst.cleared && collectPlayersInInstance(inst.id).isEmpty()) { ACTIVE_BY_ID.remove(inst.id); resetInstanceFieldsLocked(inst); clearBosses = true; }
        }
        if (clearBosses) { BossAiManager.clearDoanhTraiInstanceBosses(prevSlot); cleanupInstanceZones(prevSlot); }
    }

    public static String describeStatusForPlayer(PlayerAccount p) {
        Instance inst = findActiveForPlayer(p);
        if (inst == null || !inst.active) {
            return "Phó bản Bang hội Doanh Trại Độc Nhãn (7 phòng, 30 phút, 1 lượt/ngày). Diệt sạch quái và 5 Boss giữ tầng để nhận Ngọc Rồng & Cờ lệnh bang!";
        }
        long remMin = Math.max(1L, (inst.expiresAtMs - System.currentTimeMillis() + 59_999L) / 60_000L);
        if (WorldRegions.isDoanhTraiMap(p.mapId)) {
            int alive = countAliveMobs(GameWorld.getZone(p.mapId, p.zoneId));
            return "Phó bản Trại Độc Nhãn [" + inst.clanName + "] - Phòng " + (WorldRegions.doanhTraiRoomIndex(p.mapId) + 1) + "/7 | Còn lại: " + remMin + " phút | Kẻ địch: " + alive + ".";
        }
        return "Bang [" + inst.clanName + "] đang mở Phó bản Trại Độc Nhãn (còn " + remMin + " phút). Muốn vào chiến đấu cùng đồng đội không?";
    }

    public static void tick(long now) {
        List<Integer> closeSlots = null, toastSlots = null;
        List<String> closeToasts = null, toastMsgs = null;
        List<PlayerAccount> nonMembers = null;
        List<Object[]> scaleChecks = null;

        synchronized (DUNGEON_LOCK) {
            for (Instance inst : ACTIVE_BY_ID.values()) {
                if (!inst.active || inst.closing) continue;
                if ((inst.cleared && inst.closeAtMs > 0 && now >= inst.closeAtMs) || (!inst.cleared && now >= inst.expiresAtMs)) {
                    inst.closing = true;
                    if (closeSlots == null) { closeSlots = new ArrayList<>(); closeToasts = new ArrayList<>(); }
                    closeSlots.add(inst.id);
                    closeToasts.add(inst.cleared ? "Phó bản Trại Độc Nhãn đã kết thúc! Bạn được đưa về Rừng Karin." : "Hết 30 phút Phó bản Trại Độc Nhãn! Bạn được đưa về Rừng Karin.");
                    continue;
                }
                long rem = inst.expiresAtMs - now;
                if (!inst.warned5Min && rem <= 5L * 60_000L && rem > 60_000L) {
                    inst.warned5Min = true;
                    if (toastSlots == null) { toastSlots = new ArrayList<>(); toastMsgs = new ArrayList<>(); }
                    toastSlots.add(inst.id); toastMsgs.add("Phó bản Trại Độc Nhãn chỉ còn 5 phút!");
                } else if (!inst.warned1Min && rem <= 60_000L) {
                    inst.warned1Min = true;
                    if (toastSlots == null) { toastSlots = new ArrayList<>(); toastMsgs = new ArrayList<>(); }
                    toastSlots.add(inst.id); toastMsgs.add("Phó bản Trại Độc Nhãn chỉ còn 1 phút! Hãy khẩn trương!");
                }
                for (PlayerAccount pl : collectPlayersInInstance(inst.id)) {
                    if (pl == null || pl.isBoss) continue;
                    if (pl.clanId != inst.clanId) {
                        if (nonMembers == null) nonMembers = new ArrayList<>();
                        nonMembers.add(pl);
                    } else if (DoanhTraiScalingHelper.exceedsPeak(inst, pl)) {
                        if (scaleChecks == null) scaleChecks = new ArrayList<>();
                        scaleChecks.add(new Object[]{inst, pl});
                    }
                }
            }
        }
        if (scaleChecks != null) for (Object[] sc : scaleChecks) DoanhTraiScalingHelper.raiseScaleIfStronger((Instance) sc[0], (PlayerAccount) sc[1], ((Instance) sc[0]).id);
        if (nonMembers != null) for (PlayerAccount pl : nonMembers) leaveDungeon(pl, "Bạn không còn thuộc Bang chủ phiên Phó bản Trại Độc Nhãn.");
        if (toastSlots != null) for (int i = 0; i < toastSlots.size(); i++) broadcastInstanceToast(toastSlots.get(i), toastMsgs.get(i));
        if (closeSlots != null) for (int i = 0; i < closeSlots.size(); i++) closeInstanceOutsideLock(closeSlots.get(i), closeToasts.get(i));
    }

    private static void closeInstanceOutsideLock(int slotId, String toast) {
        DataMain.MapDef exitMd = DataMain.MAPS.get(ENTRY_NPC_MAP_ID);
        float exitY = exitMd != null ? (exitMd.findGroundY(EXIT_X) + 68f) : 360f;
        for (PlayerAccount pl : collectPlayersInInstance(slotId)) {
            pl.doanhTraiInstanceId = -1;
            if (exitMd != null) GameWorld.joinZoneAndSendMap(pl, ENTRY_NPC_MAP_ID, GameWorld.pickZoneForMapChange(ENTRY_NPC_MAP_ID), EXIT_X, exitY, false);
            PacketWriter.sendToast(pl.conn, toast);
        }
        BossAiManager.clearDoanhTraiInstanceBosses(slotId);
        cleanupInstanceZones(slotId);
        synchronized (DUNGEON_LOCK) { Instance inst = ACTIVE_BY_ID.remove(slotId); if (inst != null) resetInstanceFieldsLocked(inst); }
    }

    private static List<PlayerAccount> collectPlayersInInstance(int instId) {
        List<PlayerAccount> out = new ArrayList<>();
        for (int mapId : WorldRegions.DOANH_TRAI_ROOMS) {
            GameWorld.ZoneInstance z = GameWorld.getZoneIfPresent(mapId, instId);
            if (z != null && !z.players.isEmpty()) out.addAll(z.players);
        }
        return out;
    }

    private static void broadcastInstanceToast(int slotId, String msg) {
        for (PlayerAccount pl : collectPlayersInInstance(slotId)) PacketWriter.sendToast(pl.conn, msg);
    }
}
