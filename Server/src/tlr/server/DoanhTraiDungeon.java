package tlr.server;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Authentic NRO-style Phó bản Doanh Trại Độc Nhãn (7-room timed instance dungeon):
 *   Room 0: #38 Trại độc nhãn (Lính canh, Lính độc nhãn, Không tặc)
 *   Room 1: #39 Tháp canh (Sói đỏ, Lính cảnh vệ, Máy giám sát)
 *   Room 2: #68 Tầng 1 (Lính canh tháp, Tướng Copper, Robot thép)
 *   Room 3: #67 Tầng 2 (Robot titan, Vệ sĩ Metallitron, Robot thép)
 *   Room 4: #66 Tầng 3 (Lính canh tháp, Ninja Murasaki)
 *   Room 5: #69 Tầng 4 (Robot titan, Đại tá Violet, Đại tướng Blue)
 *   Room 6: #70 Hầm quái vật (Buyon & Boss cuối Đại tướng White)
 *
 * Rules matching NRO DoanhTrai + DoanhTraiService:
 *  - Entered ONLY via Lính canh tháp (#35) at Rừng Karin (#19) — NOT reachable by open-world portals or Capsule.
 *  - 30-minute timer per instance (up to 5 parallel instances using zone slots 0..4).
 *  - Dungeon mobs do NOT respawn during a run; clearing ALL mobs in a room unlocks the portal to the next room.
 *  - Clearing Room 6 (#70 Hầm quái vật) drops Dragon Balls (4-7 sao) + awards Gold & EXP/Tiềm năng + closes in 60s.
 */
public final class DoanhTraiDungeon {

    public static final int MAX_INSTANCES = GameWorld.ZONES_PER_MAP; // 5 parallel instances (zoneId 0..4)
    public static final long DURATION_MS = 30L * 60_000L;            // 30 minutes
    public static final long POST_CLEAR_GRACE_MS = 60_000L;          // 60s to loot after clearing #70
    public static final int ENTRY_NPC_MAP_ID = 19;                   // Rừng Karin
    public static final float EXIT_X = 1400f;

    public static final class Instance {
        public final int id;
        public boolean active;
        public boolean cleared;
        public int ownerPlayerId;
        public String ownerName;
        public long openedAtMs;
        public long expiresAtMs;
        public long closeAtMs;
        public boolean warned5Min;
        public boolean warned1Min;
        public final boolean[] roomClearedAnnounced = new boolean[WorldRegions.DOANH_TRAI_ROOMS.length];

        public Instance(int id) {
            this.id = id;
        }
    }

    private static final Instance[] INSTANCES = new Instance[MAX_INSTANCES];
    static {
        for (int i = 0; i < MAX_INSTANCES; i++) INSTANCES[i] = new Instance(i);
    }

    private DoanhTraiDungeon() {}

    public static synchronized void resetAll() {
        for (Instance inst : INSTANCES) {
            BossAiManager.clearDoanhTraiInstanceBosses(inst.id);
            inst.active = false;
            inst.cleared = false;
            inst.ownerPlayerId = 0;
            inst.ownerName = null;
            inst.openedAtMs = 0L;
            inst.expiresAtMs = 0L;
            inst.closeAtMs = 0L;
            inst.warned5Min = false;
            inst.warned1Min = false;
            Arrays.fill(inst.roomClearedAnnounced, false);
        }
    }

    public static Instance getInstance(int slotId) {
        if (slotId < 0 || slotId >= MAX_INSTANCES) return null;
        return INSTANCES[slotId];
    }

    public static synchronized Instance findActiveForPlayer(PlayerAccount p) {
        if (p == null) return null;
        if (p.doanhTraiInstanceId >= 0 && p.doanhTraiInstanceId < MAX_INSTANCES) {
            Instance inst = INSTANCES[p.doanhTraiInstanceId];
            if (inst.active) return inst;
        }
        for (Instance inst : INSTANCES) {
            if (inst.active && inst.ownerPlayerId == p.playerId) return inst;
        }
        return null;
    }

    /** Opens a fresh 30-minute Doanh Trại instance or re-enters the player's currently active run. */
    public static synchronized void openOrEnter(PlayerAccount p) {
        if (p == null || p.conn == null) return;
        if (p.hp <= 0) {
            PacketWriter.sendToast(p.conn, "Không thể vào Phó bản Trại Độc Nhãn khi đang kiệt sức!");
            return;
        }
        String gateReason = QuestManager.checkMapGateReason(p, WorldRegions.DOANH_TRAI_ROOMS[0]);
        if (gateReason != null) {
            PacketWriter.sendToast(p.conn, gateReason);
            return;
        }

        long now = System.currentTimeMillis();
        Instance existing = findActiveForPlayer(p);
        if (existing != null && !existing.cleared && now < existing.expiresAtMs) {
            p.doanhTraiInstanceId = existing.id;
            enterRoom0(p, existing.id);
            long remMin = Math.max(1L, (existing.expiresAtMs - now + 59_999L) / 60_000L);
            PacketWriter.sendToast(p.conn, "Quay lại Phó bản Trại Độc Nhãn (còn " + remMin + " phút)!");
            return;
        }

        Instance free = null;
        for (Instance inst : INSTANCES) {
            if (!inst.active) { free = inst; break; }
        }
        if (free == null) {
            PacketWriter.sendToast(p.conn, "Phó bản Trại Độc Nhãn hiện đã đầy (5/5 phòng), vui lòng thử lại sau!");
            return;
        }

        // Reset all 7 rooms in this instance slot and disable mob auto-respawn
        for (int mapId : WorldRegions.DOANH_TRAI_ROOMS) {
            GameWorld.ZoneInstance z = GameWorld.getZone(mapId, (byte) free.id);
            z.drops.clear();
            z.rebuildMobs();
            for (GameWorld.LiveMob m : z.mobs) {
                m.noRespawn = true;
                m.respawnAtMs = 0L;
            }
        }
        // Spawn the 5 Red Ribbon 101-pose Floor Bosses (Silver, Blue, Murasaki, Violet, Buyon)!
        BossAiManager.spawnDoanhTraiInstanceBosses(free.id, now);

        free.active = true;
        free.cleared = false;
        free.ownerPlayerId = p.playerId;
        free.ownerName = p.name;
        free.openedAtMs = now;
        free.expiresAtMs = now + DURATION_MS;
        free.closeAtMs = 0L;
        free.warned5Min = false;
        free.warned1Min = false;
        Arrays.fill(free.roomClearedAnnounced, false);
        p.doanhTraiInstanceId = free.id;

        enterRoom0(p, free.id);
        PacketWriter.sendToast(p.conn, "Đã mở Phó bản Trại Độc Nhãn (30 phút)! Diệt sạch lính gác & 5 Boss giữ tầng để phá đảo Hầm Buyon!");
    }

    private static void enterRoom0(PlayerAccount p, int instanceId) {
        int startMap = WorldRegions.DOANH_TRAI_ROOMS[0]; // #38 Trại độc nhãn
        DataMain.MapDef md = DataMain.MAPS.get(startMap);
        if (md == null) return;
        float sx = 420f;
        float sy = md.findGroundY(sx) + 68f;
        GameWorld.joinZoneAndSendMap(p, startMap, (byte) instanceId, sx, sy, false);
    }

    /** NRO DoanhTraiService.getMapDoanhTrai: forward movement requires killing ALL mobs in the current dungeon room. */
    public static String checkForwardPortalLock(PlayerAccount p, int fromMapId, int toMapId) {
        int fromIdx = WorldRegions.doanhTraiRoomIndex(fromMapId);
        int toIdx = WorldRegions.doanhTraiRoomIndex(toMapId);
        if (fromIdx < 0 || toIdx <= fromIdx) return null; // Not a dungeon room or stepping backward -> allowed

        GameWorld.ZoneInstance z = GameWorld.getZone(fromMapId, p.zoneId);
        int alive = countAliveMobs(z);
        if (alive > 0) {
            DataMain.MapDef nextMd = DataMain.MAPS.get(toMapId);
            String nextName = nextMd != null ? nextMd.name : ("Phòng #" + toMapId);
            return "Còn " + alive + " quân Độc Nhãn trong phòng! Hãy tiêu diệt hết để mở cửa sang " + nextName + "!";
        }
        return null;
    }

    public static int countAliveMobs(GameWorld.ZoneInstance z) {
        if (z == null) return 0;
        int alive = 0;
        for (GameWorld.LiveMob m : z.mobs) {
            if (m.hp > 0) alive++;
        }
        alive += BossAiManager.countAliveDungeonBossesInZone(z);
        return alive;
    }

    /** Called inside GameWorld.onMobKilled before drops are broadcast. Handles room-clear alerts and final boss Dragon Ball drops. */
    public static synchronized void onDungeonMobKilled(GameWorld.ZoneInstance z, PlayerAccount killer, GameWorld.LiveMob m,
                                                       List<GameWorld.GroundDrop> spawned, long now) {
        int roomIdx = WorldRegions.doanhTraiRoomIndex(z.mapId);
        if (roomIdx < 0) return;

        // Dungeon enemies never auto-respawn while the run is in progress
        m.noRespawn = true;
        m.respawnAtMs = 0L;

        Instance inst = getInstance(z.zoneId);
        if (inst == null || !inst.active) return;

        int alive = countAliveMobs(z);
        if (alive > 0) return;
        if (inst.roomClearedAnnounced[roomIdx]) return;
        inst.roomClearedAnnounced[roomIdx] = true;

        DataMain.MapDef curMd = DataMain.MAPS.get(z.mapId);
        String curName = curMd != null ? curMd.name : ("Phòng " + (roomIdx + 1));

        if (roomIdx < WorldRegions.DOANH_TRAI_ROOMS.length - 1) {
            int nextMap = WorldRegions.DOANH_TRAI_ROOMS[roomIdx + 1];
            DataMain.MapDef nextMd = DataMain.MAPS.get(nextMap);
            String nextName = nextMd != null ? nextMd.name : ("Phòng " + (roomIdx + 2));
            broadcastInstanceToast(inst.id, "Đã dọn sạch " + curName + "! Cổng tiến vào " + nextName + " đã mở!");
            return;
        }

        // FINAL ROOM (#70 Hầm quái vật: Buyon + Đại tướng White) CLEARED!
        inst.cleared = true;
        inst.closeAtMs = now + POST_CLEAR_GRACE_MS;

        // Drop authentic NRO Doanh Trại Dragon Balls (Ngọc rồng 4-7 sao: #185..#188) + Đá cực quang (#102)
        float dropX = m.x;
        float dropY = (curMd != null ? curMd.findSurfaceBelow(dropX, m.y) : m.y) + 22f;
        int ownerId = killer != null ? killer.playerId : -1;
        int db1 = 185 + ThreadLocalRandom.current().nextInt(4); // 4..7 sao
        int db2 = 185 + ThreadLocalRandom.current().nextInt(4);
        if (DataMain.ITEMS.containsKey(db1)) GameWorld.spawnDrop(z, spawned, db1, 1, 0L, dropX - 42f, dropY, ownerId, now);
        if (DataMain.ITEMS.containsKey(db2)) GameWorld.spawnDrop(z, spawned, db2, 1, 0L, dropX + 42f, dropY, ownerId, now);
        if (DataMain.ITEMS.containsKey(102)) GameWorld.spawnDrop(z, spawned, 102, 3, 0L, dropX, dropY, ownerId, now);

        // Reward all players currently inside this Doanh Trại instance
        for (PlayerAccount pl : collectPlayersInInstance(inst.id)) {
            pl.gold += 15_000_000L;
            GameWorld.addPlayerExp(pl, 3_000_000L);
            PacketWriter.sendCurrencies(pl.conn, pl);
            // Auto-complete Quest 24 step 1 ("Phó bản Trại Độc Nhãn") if active!
            if (pl.mainQuestId == 24 && pl.mainQuestStep == 1) {
                pl.mainQuestStep = 2;
                pl.mainQuestProgress = 1;
                PacketWriter.sendMainQuest(pl.conn, pl);
            }
            pl.save();
        }
        broadcastInstanceToast(inst.id, "CHIẾN THẮNG! Đã phá đảo Phó bản Trại Độc Nhãn (+15.000.000 Vàng, +3.000.000 EXP & Ngọc Rồng)! Phó bản đóng sau 60 giây.");
    }

    /** Leaves the dungeon cleanly back to Rừng Karin (#19). Frees the instance if it is now empty. */
    public static synchronized void leaveDungeon(PlayerAccount p, String toast) {
        if (p == null || p.conn == null) return;
        int prevSlot = WorldRegions.isDoanhTraiMap(p.mapId) ? p.zoneId : p.doanhTraiInstanceId;
        p.doanhTraiInstanceId = -1;
        DataMain.MapDef exitMd = DataMain.MAPS.get(ENTRY_NPC_MAP_ID);
        if (exitMd != null) {
            float sy = exitMd.findGroundY(EXIT_X) + 68f;
            GameWorld.joinZoneAndSendMap(p, ENTRY_NPC_MAP_ID, GameWorld.pickZoneForMapChange(ENTRY_NPC_MAP_ID), EXIT_X, sy, false);
        }
        if (toast != null) PacketWriter.sendToast(p.conn, toast);

        // If the instance now has 0 players left and was cleared (or owner explicitly abandoned), free it immediately
        Instance inst = getInstance(prevSlot);
        if (inst != null && inst.active && collectPlayersInInstance(inst.id).isEmpty()) {
            freeInstance(inst);
        }
    }

    public static String describeStatusForPlayer(PlayerAccount p) {
        Instance inst = findActiveForPlayer(p);
        if (inst == null || !inst.active) {
            return "Phó bản Doanh Trại Độc Nhãn gồm 7 phòng (Trại Độc Nhãn → Tháp Canh → Tháp Cơ Bắp Tầng 1..4 → Hầm quái vật), giới hạn 30 phút. Diệt sạch quái & 5 Boss giữ tầng (Silver, Blue, Murasaki, Violet, Buyon) để nhận Ngọc Rồng!";
        }
        long now = System.currentTimeMillis();
        long remMin = Math.max(1L, (inst.expiresAtMs - now + 59_999L) / 60_000L);
        if (WorldRegions.isDoanhTraiMap(p.mapId)) {
            int alive = countAliveMobs(GameWorld.getZone(p.mapId, p.zoneId));
            int roomNo = WorldRegions.doanhTraiRoomIndex(p.mapId) + 1;
            return "Phó bản Trại Độc Nhãn — Phòng " + roomNo + "/7 | Còn lại: " + remMin + " phút | Kẻ địch trong phòng: " + alive + ".";
        }
        return "Bạn đang có phiên Phó bản Trại Độc Nhãn mở (còn " + remMin + " phút). Muốn quay vào chiến đấu tiếp không?";
    }

    public static synchronized void tick(long now) {
        for (Instance inst : INSTANCES) {
            if (!inst.active) continue;
            if (inst.cleared && inst.closeAtMs > 0 && now >= inst.closeAtMs) {
                closeInstance(inst, "Phó bản Trại Độc Nhãn đã kết thúc! Bạn được đưa về Rừng Karin.");
                continue;
            }
            if (!inst.cleared && now >= inst.expiresAtMs) {
                closeInstance(inst, "Hết 30 phút Phó bản Trại Độc Nhãn! Bạn được đưa về Rừng Karin.");
                continue;
            }
            if (!inst.cleared) {
                long rem = inst.expiresAtMs - now;
                if (!inst.warned5Min && rem <= 5L * 60_000L && rem > 60_000L) {
                    inst.warned5Min = true;
                    broadcastInstanceToast(inst.id, "Phó bản Trại Độc Nhãn chỉ còn 5 phút!");
                } else if (!inst.warned1Min && rem <= 60_000L) {
                    inst.warned1Min = true;
                    broadcastInstanceToast(inst.id, "Phó bản Trại Độc Nhãn chỉ còn 1 phút! Hãy khẩn trương!");
                }
            }
        }
    }

    private static void closeInstance(Instance inst, String toast) {
        DataMain.MapDef exitMd = DataMain.MAPS.get(ENTRY_NPC_MAP_ID);
        float exitY = exitMd != null ? (exitMd.findGroundY(EXIT_X) + 68f) : 360f;
        for (PlayerAccount pl : collectPlayersInInstance(inst.id)) {
            pl.doanhTraiInstanceId = -1;
            if (exitMd != null) {
                GameWorld.joinZoneAndSendMap(pl, ENTRY_NPC_MAP_ID, GameWorld.pickZoneForMapChange(ENTRY_NPC_MAP_ID), EXIT_X, exitY, false);
            }
            if (pl.conn != null) PacketWriter.sendToast(pl.conn, toast);
        }
        freeInstance(inst);
    }

    private static void freeInstance(Instance inst) {
        BossAiManager.clearDoanhTraiInstanceBosses(inst.id);
        inst.active = false;
        inst.cleared = false;
        inst.ownerPlayerId = 0;
        inst.ownerName = null;
        inst.openedAtMs = 0L;
        inst.expiresAtMs = 0L;
        inst.closeAtMs = 0L;
        inst.warned5Min = false;
        inst.warned1Min = false;
        Arrays.fill(inst.roomClearedAnnounced, false);
    }

    private static List<PlayerAccount> collectPlayersInInstance(int slotId) {
        List<PlayerAccount> out = new ArrayList<>();
        for (int mapId : WorldRegions.DOANH_TRAI_ROOMS) {
            GameWorld.ZoneInstance z = GameWorld.getZone(mapId, (byte) slotId);
            out.addAll(z.players);
        }
        return out;
    }

    private static void broadcastInstanceToast(int slotId, String msg) {
        for (PlayerAccount pl : collectPlayersInInstance(slotId)) {
            if (pl.conn != null) PacketWriter.sendToast(pl.conn, msg);
        }
    }
}
