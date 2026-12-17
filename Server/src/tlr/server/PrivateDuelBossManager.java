package tlr.server;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Boss Khiêu chiến riêng 1v1 Chương 1 (#14 Bora -> Tàu Pảy Pảy, #18 Thượng đế -> Raditz, #16 Thần mèo -> Yajirobe).
 * Cô lập tuyệt đối dưới BossAiManager.BOSS_LOCK: tối đa 1 Boss 1v1/khu, khóa 2 chiều duelOwnerPlayerId, tự hủy sạch khi chết/rời khu/5 phút.
 */
public final class PrivateDuelBossManager {
    public static final int PRIVATE_DUEL_PLAYER_ID_BASE = 300_000;
    public static final long DUEL_TIMEOUT_MS = 5L * 60_000L;
    public static final long DUEL_LOOT_COOLDOWN_MS = 15L * 60_000L;

    public static final int BOSS_TAU_PAY_PAY = 1;
    public static final int BOSS_RADITZ = 2;
    public static final int BOSS_YAJIROBE = 3;

    private static final AtomicInteger DUEL_SEQ = new AtomicInteger(1);
    private static final Map<Integer, Long> LAST_DENY_TOAST_MS = new ConcurrentHashMap<>();
    private static final Map<String, Long> LAST_DUEL_LOOT_MS = new ConcurrentHashMap<>();

    private PrivateDuelBossManager() {}

    private static final class DuelSpec {
        final int expectedMapId, charDataId, avatarIconId, mobTplId, level;
        final long maxHp, atk;
        final float spawnX;
        final String name;
        final int[] drops;
        final String[] talkBefore, talkMiddle, talkAfter;

        DuelSpec(int expectedMapId, String name, int charDataId, int avatarIconId, int mobTplId, int level,
                 long maxHp, long atk, float spawnX, int[] drops,
                 String[] talkBefore, String[] talkMiddle, String[] talkAfter) {
            this.expectedMapId = expectedMapId; this.name = name; this.charDataId = charDataId;
            this.avatarIconId = avatarIconId; this.mobTplId = mobTplId; this.level = level;
            this.maxHp = maxHp; this.atk = atk; this.spawnX = spawnX;
            this.drops = drops;
            this.talkBefore = talkBefore; this.talkMiddle = talkMiddle; this.talkAfter = talkAfter;
        }
    }

    private static DuelSpec getSpec(int bossKey) {
        switch (bossKey) {
            case BOSS_TAU_PAY_PAY:
                return new DuelSpec(16, "Tàu Pảy Pảy", 269, 126900, 31, 14, 35_000L, 420L, 1650f,
                    new int[]{102, 204, 491},
                    new String[]{"Ai to gan dám thách đấu sát thủ Tàu Pảy Pảy?!", "Đỡ lấy tuyệt kỹ Dodon của ta đây!!"},
                    new String[]{"Coi thường sát thủ đệ nhất thiên hạ là sai lầm đấy!", "Quá chậm chạp!"},
                    new String[]{"Không thể tin nổi... sát thủ như ta lại bại dưới tay ngươi..."});
            case BOSS_RADITZ:
                return new DuelSpec(18, "Raditz", 130, 113000, 38, 15, 65_000L, 620L, 1520f,
                    new int[]{102, 204, 249},
                    new String[]{"Hừ! Một tên sâu kiến dám đối đầu chiến binh Saiyan sao?!", "Nếm thử sức mạnh của Raditz đi!!"},
                    new String[]{"Đỡ lấy chưởng lực Saiyan đây!!", "Sức chiến đấu của ngươi chỉ có bấy nhiêu thôi à?!"},
                    new String[]{"Khá lắm... hãy coi chừng đồng đội Saiyan của ta..."});
            case BOSS_YAJIROBE:
                return new DuelSpec(17, "Yajirobe", 143, 114300, 31, 13, 22_000L, 280L, 1560f,
                    new int[]{193, 102},
                    new String[]{"Muốn rèn luyện với kiếm sĩ Yajirobe à? Lên đi!!", "Đừng để ta đói bụng giữa chừng nhé!"},
                    new String[]{"Đỡ nhát chém này xem sao!!", "Khá đấy nhóc!"},
                    new String[]{"Ôi chao... mệt quá, ta đi ăn cơm đây!"});
            default:
                return null;
        }
    }

    public static boolean tryHandleDuelNpcTalk(
        PlayerAccount p, int npcTemplateId, String portraitStr, String npcName, boolean isQuestTarget
    ) {
        if (p == null) return false;
        if (npcTemplateId == 14 && p.mapId == 16) {
            NpcDialogueManager.openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                "Ta là Bora! Sát thủ Tàu Pảy Pảy đang ẩn nấp gần Thánh địa Karin, ngươi dám khiêu chiến 1v1 không?",
                NpcDialogueManager.withOptionalQuest(isQuestTarget, "Khiêu chiến Tàu Pảy Pảy", "Đóng"));
            return true;
        }
        if (npcTemplateId == 18 && p.mapId == 18) {
            NpcDialogueManager.openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                "Ta là Thượng đế! Chiến binh Saiyan Raditz đang tìm đến Thần điện, hãy chứng tỏ bản lĩnh 1v1 của con!",
                NpcDialogueManager.withOptionalQuest(isQuestTarget, "Khiêu chiến Raditz", "Đóng"));
            return true;
        }
        if (npcTemplateId == 16 && p.mapId == 17) {
            NpcDialogueManager.openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                "Meow! Leo được lên Tháp Karin là khá lắm, có thể tập luyện đấu 1v1 với Yajirobe tại đây.",
                NpcDialogueManager.withOptionalQuest(isQuestTarget, "Tập luyện Yajirobe", "Đóng"));
            return true;
        }
        return false;
    }

    public static boolean tryHandleDuelNpcSelect(PlayerAccount p, int npcId, String chosen) {
        if (p == null || chosen == null) return false;
        if (npcId == 14 && "Khiêu chiến Tàu Pảy Pảy".equals(chosen)) {
            trySpawnPrivateDuel(p, BOSS_TAU_PAY_PAY);
            return true;
        }
        if (npcId == 18 && "Khiêu chiến Raditz".equals(chosen)) {
            trySpawnPrivateDuel(p, BOSS_RADITZ);
            return true;
        }
        if (npcId == 16 && "Tập luyện Yajirobe".equals(chosen)) {
            trySpawnPrivateDuel(p, BOSS_YAJIROBE);
            return true;
        }
        return false;
    }

    public static BossAiManager.BossRuntime trySpawnPrivateDuel(PlayerAccount p, int bossKey) {
        if (!FeatureFlags.ENABLE_PRIVATE_DUEL_BOSS || p == null) return null;
        if (p.hp <= 0L) {
            PacketWriter.sendToast(p.conn, "Không thể khiêu chiến khi đang kiệt sức!");
            return null;
        }
        DuelSpec ds = getSpec(bossKey);
        if (ds == null || p.mapId != ds.expectedMapId) {
            PacketWriter.sendToast(p.conn, "Cần đứng tại đúng bản đồ của NPC để khiêu chiến Boss này!");
            return null;
        }
        DataMain.MapDef md = DataMain.MAPS.get(p.mapId);
        if (md == null) return null;

        GameWorld.ZoneInstance z = GameWorld.getZone(p.mapId, p.zoneId);
        long now = System.currentTimeMillis();
        synchronized (BossAiManager.BOSS_LOCK) {
            for (BossAiManager.BossRuntime existing : BossSpawnSyncService.RUNTIMES_BY_PLAYER_ID.values()) {
                if (existing.isPrivateDuel()
                        && existing.actor.mapId == z.mapId && existing.actor.zoneId == z.zoneId
                        && existing.actor.hp > 0L
                        && existing.state != BossRuntime.STATE_REST
                        && existing.state != BossRuntime.STATE_DYING) {
                    if (existing.duelOwnerPlayerId == p.playerId) {
                        PacketWriter.sendToast(p.conn, "Bạn đang khiêu chiến " + existing.actor.name + " trong khu này rồi!");
                    } else {
                        PacketWriter.sendToast(p.conn, "Khu vực này đang có người khiêu chiến Boss, hãy chuyển khu khác hoặc chờ kết thúc!");
                    }
                    return null;
                }
            }

            int seq = allocateUniqueDuelSeqLocked();
            if (seq < 0) return null;
            int specId = -100_000 - seq;
            float sx = Math.max(180f, Math.min(md.pixelW - 180f, ds.spawnX));
            float gy = BossRuntime.charGroundY(md, sx);

            WorldConfig.WorldBossSpec spec = new WorldConfig.WorldBossSpec(
                specId, ds.mobTplId, 0, ds.name, z.mapId, sx, ds.level, ds.atk, ds.maxHp, 999, ds.drops
            ).withAppearance(ds.charDataId, 0, ds.avatarIconId, 0);

            PlayerAccount actor = BossRuntime.createBossPlayerAccount(spec);
            actor.playerId = PRIVATE_DUEL_PLAYER_ID_BASE + seq;
            actor.bossWorldId = specId;
            actor.zoneId = z.zoneId;
            actor.x = sx;
            actor.y = gy;
            actor.hp = ds.maxHp;
            actor.maxHp = ds.maxHp;
            actor.pkType = 0;

            GameWorld.LiveMob meta = new GameWorld.LiveMob();
            meta.mobId = actor.playerId;
            meta.templateId = ds.mobTplId;
            meta.variantId = 1;
            meta.level = ds.level;
            meta.baseMaxHp = ds.maxHp;
            meta.maxHp = ds.maxHp;
            meta.hp = ds.maxHp;
            meta.x = sx;
            meta.y = gy;
            meta.noRespawn = true;
            meta.isWorldBoss = false;
            meta.worldBossId = specId;
            meta.bossDisplayName = ds.name;
            meta.bossMapId = z.mapId;
            meta.bossZoneId = z.zoneId;
            meta.bossSpecialDrops = ds.drops;

            BossAiManager.BossRuntime rt = new BossAiManager.BossRuntime(spec, actor, meta);
            rt.duelOwnerPlayerId = p.playerId;
            rt.duelExpireAtMs = now + DUEL_TIMEOUT_MS;
            rt.buildCharacterSkills(spec.allowedSkills);
            rt.homeX = sx;
            rt.homeY = gy;
            copyDialogue(ds.talkBefore, rt.talkBefore);
            copyDialogue(ds.talkMiddle, rt.talkMiddle);
            copyDialogue(ds.talkAfter, rt.talkAfter);
            rt.state = BossRuntime.STATE_JOIN_ARRIVE;
            rt.stateUntilMs = now + 750L;
            rt.talkStep = 0;
            rt.lastCombatActivityMs = now;
            rt.lastPlayerDamageAtMs = now;

            BossSpawnSyncService.RUNTIMES_BY_PLAYER_ID.put(actor.playerId, rt);
            BossPacketBroadcaster.broadcastBossSpawn(z, rt, true);
            PacketWriter.sendToast(p.conn, "Đã triệu hồi " + ds.name + " (khiêu chiến 1v1 tối đa 5 phút)!");
            return rt;
        }
    }

    private static void copyDialogue(String[] src, String[] dst) {
        if (src == null || dst == null) return;
        System.arraycopy(src, 0, dst, 0, Math.min(src.length, dst.length));
    }

    private static int allocateUniqueDuelSeqLocked() {
        for (int i = 0; i < 90_000; i++) {
            int seq = DUEL_SEQ.getAndUpdate(v -> (v >= 89_999 ? 1 : v + 1));
            int pid = PRIVATE_DUEL_PLAYER_ID_BASE + seq;
            if (!BossSpawnSyncService.RUNTIMES_BY_PLAYER_ID.containsKey(pid)) return seq;
        }
        return -1;
    }

    public static boolean canPlayerDamageBoss(BossRuntime rt, PlayerAccount attacker) {
        return canPlayerDamageBoss(rt, attacker, true, attacker != null && attacker.petOwnerMaster == null);
    }

    public static boolean canPlayerDamageBoss(BossRuntime rt, PlayerAccount attacker, boolean sendToast) {
        return canPlayerDamageBoss(rt, attacker, sendToast, attacker != null && attacker.petOwnerMaster == null);
    }

    public static boolean canPlayerDamageBoss(
        BossRuntime rt, PlayerAccount attacker, boolean sendToast, boolean attackerIsPlayer
    ) {
        if (rt == null) return false;
        if (!rt.isPrivateDuel()) return true;
        if (!attackerIsPlayer || attacker == null || attacker.petOwnerMaster != null) return false;
        if (attacker.playerId == rt.duelOwnerPlayerId) return true;
        if (sendToast && attacker.conn != null) {
            long now = System.currentTimeMillis();
            long prev = LAST_DENY_TOAST_MS.getOrDefault(attacker.playerId, 0L);
            if (now - prev >= 1500L) {
                LAST_DENY_TOAST_MS.put(attacker.playerId, now);
                PacketWriter.sendToast(attacker.conn, rt.isArenaBoss
                    ? "Đây là đối thủ Đại Hội Võ Thuật của người chơi khác!"
                    : "Đây là Boss khiêu chiến riêng của người chơi khác!");
            }
        }
        return false;
    }

    public static PlayerAccount pickDuelTargetLocked(GameWorld.ZoneInstance z, BossRuntime rt, long now) {
        if (rt == null || !rt.isPrivateDuel()) return null;
        if (z == null) {
            despawnPrivateDuelLocked(null, rt, null);
            return null;
        }
        PlayerAccount owner = findOwnerInZone(z, rt.duelOwnerPlayerId);
        if (owner == null || owner.conn == null || !owner.conn.isConnected() || owner.mapId != z.mapId || owner.zoneId != z.zoneId) {
            despawnPrivateDuelLocked(z, rt, null);
            return null;
        }
        if (owner.hp <= 0L) {
            despawnPrivateDuelLocked(z, rt, "Bạn đã kiệt sức, " + rt.actor.name + " đã rời khỏi khu vực!");
            return null;
        }
        if (now >= rt.duelExpireAtMs) {
            despawnPrivateDuelLocked(z, rt, "Hết thời gian khiêu chiến (5 phút), " + rt.actor.name + " đã rời đi!");
            return null;
        }
        return owner;
    }

    public static void despawnPrivateDuelLocked(GameWorld.ZoneInstance z, BossRuntime rt, String reason) {
        if (rt == null) return;
        int ownerId = rt.duelOwnerPlayerId;
        rt.state = BossRuntime.STATE_REST;
        rt.actor.hp = 0L;
        rt.targetPlayerId = 0;
        rt.mob.respawnAtMs = 0L;
        rt.mob.noRespawn = true;
        BossRuntime.syncMetadataMirror(rt);
        BossPhaseDeathManager.clearAllBossStatusDebuffsLocked(z, rt);
        BossSpawnSyncService.RUNTIMES_BY_PLAYER_ID.remove(rt.actor.playerId);
        if (z != null) {
            BossPacketBroadcaster.broadcastBossExitMap(z, rt.actor.playerId, (byte) 0);
            if (reason != null && !reason.isEmpty()) {
                PlayerAccount owner = findOwnerInZone(z, ownerId);
                if (owner != null && owner.conn != null) {
                    PacketWriter.sendToast(owner.conn, reason);
                }
            }
        }
    }

    public static void despawnByOwner(int playerId) {
        if (playerId <= 0) return;
        LAST_DENY_TOAST_MS.remove(playerId);
        synchronized (BossAiManager.BOSS_LOCK) {
            List<BossAiManager.BossRuntime> toDespawn = null;
            for (BossAiManager.BossRuntime rt : BossSpawnSyncService.RUNTIMES_BY_PLAYER_ID.values()) {
                if (!rt.isArenaBoss && rt.isPrivateDuel() && rt.duelOwnerPlayerId == playerId) {
                    if (toDespawn == null) toDespawn = new ArrayList<>(2);
                    toDespawn.add(rt);
                }
            }
            if (toDespawn != null) {
                for (BossAiManager.BossRuntime rt : toDespawn) {
                    GameWorld.ZoneInstance z = GameWorld.getZone(rt.actor.mapId, rt.actor.zoneId);
                    despawnPrivateDuelLocked(z, rt, null);
                }
            }
        }
    }

    static void clearLootCooldownForTest() {
        LAST_DUEL_LOOT_MS.clear();
    }

    private static int resolveDuelBossKey(GameWorld.LiveMob m) {
        if ("Tàu Pảy Pảy".equals(m.bossDisplayName) || m.bossMapId == 16) return BOSS_TAU_PAY_PAY;
        if ("Raditz".equals(m.bossDisplayName) || m.bossMapId == 18) return BOSS_RADITZ;
        if ("Yajirobe".equals(m.bossDisplayName) || m.bossMapId == 17) return BOSS_YAJIROBE;
        return m.templateId;
    }

    static void tryDropDuelBonus(GameWorld.ZoneInstance z, List<GameWorld.GroundDrop> spawned,
                                 PlayerAccount killer, GameWorld.LiveMob m, float dropX, float dropY, long now) {
        if (z == null || spawned == null || killer == null || m == null || m.isWorldBoss) return;
        if (m.worldBossId > -100_000 || m.worldBossId <= -300_000) return;
        String lootKey = killer.playerId + ":" + resolveDuelBossKey(m);
        final boolean[] allowed = new boolean[1];
        LAST_DUEL_LOOT_MS.compute(lootKey, (k, prev) -> {
            if (prev != null && (now - prev) < DUEL_LOOT_COOLDOWN_MS) return prev;
            allowed[0] = true;
            return now;
        });
        if (!allowed[0]) return;
        MobDropPickupManager.spawnDrop(z, spawned, 172, 1, 50_000L, dropX, dropY, killer.playerId, now);
        if (m.bossSpecialDrops != null && m.bossSpecialDrops.length > 0 && ThreadLocalRandom.current().nextInt(100) < 35) {
            int itemId = m.bossSpecialDrops[ThreadLocalRandom.current().nextInt(m.bossSpecialDrops.length)];
            if (DataMain.ITEMS.containsKey(itemId)) {
                MobDropPickupManager.spawnDrop(z, spawned, itemId, 1, 0L, dropX + 38f, dropY, killer.playerId, now);
            }
        }
    }

    private static PlayerAccount findOwnerInZone(GameWorld.ZoneInstance z, int ownerPlayerId) {
        if (z == null || ownerPlayerId <= 0) return null;
        for (PlayerAccount pl : z.players) {
            if (pl != null && pl.playerId == ownerPlayerId && !pl.isBoss) return pl;
        }
        return null;
    }
}
