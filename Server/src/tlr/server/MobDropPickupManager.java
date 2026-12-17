package tlr.server;

import java.util.*;
import java.util.concurrent.*;

import static tlr.server.GameWorld.*;

/**
 * Quản lý Rơi Đồ Khi Hạ Quái / Boss & Nhặt Vật Phẩm Dưới Đất.
 */
public final class MobDropPickupManager {
    public static final float MAX_PICKUP_RANGE_PX = 340f;
    private static final int[] ELITE_DBS  = { ForgeConfig.DRAGON_BALL_7, ForgeConfig.DRAGON_BALL_6, ForgeConfig.DRAGON_BALL_5 };
    private static final int[] ELITE_PCTS = { 20, 35, 45 };
    private static final int[] LEADER_DBS  = { ForgeConfig.DRAGON_BALL_7, ForgeConfig.DRAGON_BALL_6, ForgeConfig.DRAGON_BALL_5, ForgeConfig.DRAGON_BALL_4 };
    private static final int[] LEADER_PCTS = { 80, 140, 170, 200 };
    private static final ThreadLocal<float[]> ACTIVE_DROP_ANCHOR = new ThreadLocal<>();

    private MobDropPickupManager() {}

    /** Cấp nhấp nháy đồ rớt: 0=Trắng, 1=Vàng (+6..+15%), 2=Đỏ (+16..+30%). */
    public static int resolveDropGlowTier(GroundDrop d) {
        if (d == null) return 0;
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(d.templateId);
        return (tpl != null && tpl.type >= 1 && tpl.type <= 4 && (d.equipQuality == 1 || d.equipQuality == 2)) ? d.equipQuality : 0;
    }

    /** Đóng gói thời gian tồn tại (ms) kèm chữ số cuối là cấp nhấp nháy (0/1/2). */
    public static int encodeDropTimeWithTier(GroundDrop d, long now) {
        long rem = (d != null) ? Math.max(1000L, d.expireAtMs - now) : 1000L;
        int baseMs = (int) Math.min((long) (Integer.MAX_VALUE - 10), (rem / 10L) * 10L);
        return Math.max(1000, baseMs) + resolveDropGlowTier(d);
    }

    /** Tỷ lệ cấp Đá Ngũ Sắc khi rớt từ quái: Cấp 1 (75%) · Cấp 2 (18%) · Cấp 3 (6%) · Cấp 4 (1%). */
    public static int rollDroppedStoneLevel(int roll0To99) {
        if (roll0To99 < 75) return 1;
        if (roll0To99 < 93) return 2;
        if (roll0To99 < 99) return 3;
        return 4;
    }

    /** Phẩm chất trang bị rớt: 0=Trắng (-5..+5%), 1=Vàng (+6..+15%), 2=Đỏ (+16..+30%). */
    public static int rollDroppedEquipQuality(int variantId, boolean isWorldBoss, int roll0To99) {
        if (isWorldBoss) return roll0To99 < 65 ? 1 : 2;
        if (variantId == 2) return roll0To99 < 25 ? 0 : (roll0To99 < 75 ? 1 : 2);
        if (variantId == 1) return roll0To99 < 50 ? 0 : (roll0To99 < 90 ? 1 : 2);
        return roll0To99 < 80 ? 0 : (roll0To99 < 98 ? 1 : 2);
    }

    /** Chọn Ngọc Rồng theo bậc cấp World Boss (Roll Index 0..2). */
    public static int rollBossDragonBallId(int bossLevel, int rollIndex) {
        int[] pool = bossLevel >= 60 ? new int[]{182, 183, 184}
            : (bossLevel >= 40 ? new int[]{183, 184, 185}
            : (bossLevel >= 25 ? new int[]{184, 185, 186} : new int[]{186, 187, 188}));
        return pool[Math.floorMod(rollIndex, pool.length)];
    }

    /** Tỉ lệ rơi độc lập #337 Trứng Đệ tử Ưu Tú ở Broly Vampa Phase 3: đúng 20% (roll0To99 0..19). */
    public static boolean rollBrolyVampaP3EliteEgg(int roll0To99) {
        return roll0To99 >= 0 && roll0To99 < 20;
    }

    static boolean isBrolyVampaP3Drop(LiveMob m) {
        if (m == null || !m.isWorldBoss) return false;
        if (m.bossDisplayName != null && (m.bossDisplayName.contains("Super Broly Vampa") || m.bossDisplayName.contains("Broly Huyền Thoại Vampa"))) return true;
        if (m.bossSpecialDrops != null) for (int id : m.bossSpecialDrops) if (id == 337) return true;
        return false;
    }

    static void onMobKilled(ZoneInstance z, PlayerAccount killer, LiveMob m) { onMobKilled(z, killer, m, null); }

    static void onMobKilled(ZoneInstance z, PlayerAccount killer, LiveMob m, Set<Integer> bossDamagers) {
        if (m.isWorldBoss) {
            DataMain.MapDef md = DataMain.MAPS.get(z.mapId);
            PacketWriter.sendToast(killer.conn, "Chiến công hiển hách! Bạn đã hạ gục Boss "
                + (m.bossDisplayName != null ? m.bossDisplayName : "") + " tại " + (md != null ? md.name : "") + "!");
        }
        if (FeatureFlags.ENABLE_STORY_QUESTS) QuestManager.onMobKilled(killer, m);
        if (FeatureFlags.ENABLE_CLAN_SYSTEM) ClanPartyFarmService.onMobKilledByClanMember(z, killer, m, bossDamagers);
        if (m.templateId == 20 || m.templateId == 95) return;

        DataMain.MapDef md = DataMain.MAPS.get(z.mapId);
        float[] basePos = MobAiNroService.clampDropPosition(md, m.x, 0f, m.y);
        float dropX = basePos[0], dropY = basePos[1];
        long now = System.currentTimeMillis();
        List<GroundDrop> spawned = new ArrayList<>();
        ACTIVE_DROP_ANCHOR.set(new float[]{m.x, m.y});
        try {
            if (m.worldBossId <= -100_000) {
                PrivateDuelBossManager.tryDropDuelBonus(z, spawned, killer, m, dropX, dropY, now);
            } else {
                double dMult = DataMain.studioDropMultiplier;
                ThreadLocalRandom rng = ThreadLocalRandom.current();
                boolean weakZone = !m.isWorldBoss && (killer.level - m.level > 10);
                double dropScale = dMult * (weakZone ? (1.0 / 3.0) : 1.0);
                long goldMult = m.isWorldBoss ? 25L : (m.variantId == 2 ? 8L : (m.variantId == 1 ? 4L : 1L));
                long baseGold = (120L + (long) m.level * 150L + rng.nextInt(100)) * goldMult;
                int partyGoldPct = FeatureFlags.ENABLE_CLAN_SYSTEM ? ClanPartyFarmService.getPartyGoldDropBonusPct(z, killer) : 0;
                double goldBonusMult = 1.0 + (Math.max(0, killer.bonusGoldPct) + partyGoldPct) / 100.0;
                if (weakZone) baseGold = Math.max(10L, baseGold / 2L);
                long finalGold = Math.max(1L, Math.round(baseGold * dMult * goldBonusMult));
                if (FeatureFlags.ENABLE_STORY_QUESTS) {
                    int questItem = QuestManager.rollQuestItemDrop(killer, m);
                    if (questItem > 0 && DataMain.ITEMS.containsKey(questItem)) spawnDrop(z, spawned, questItem, 1, 0L, dropX - 30f, dropY, killer.playerId, now);
                }
                if (m.isWorldBoss) dropWorldBossLoot(z, spawned, killer, m, finalGold, dMult, dropX, dropY, now, rng);
                else if (m.variantId == 2) dropLeaderLoot(z, spawned, killer, m, finalGold, dropScale, dropX, dropY, now, rng);
                else if (m.variantId == 1) dropEliteLoot(z, spawned, killer, m, finalGold, dropScale, dropX, dropY, now, rng);
                else dropRegularLoot(z, spawned, killer, m, finalGold, dropScale, dropX, dropY, now, rng);
                if (FeatureFlags.ENABLE_PETS) PetGearTierManager.tryDropPetGearAndStones(z, spawned, killer, m, dropScale, dMult, dropX, dropY, now);
                if (FeatureFlags.ENABLE_COSTUME_SOUL) CostumeSoulManager.tryDropSoulStone(z, spawned, killer, m, dropScale, dMult, dropX, dropY, now);
                MysteryCapsuleManager.tryDropMysteryCapsule(z, spawned, killer, m, dropX, dropY, now);
                if (FeatureFlags.ENABLE_DOANH_TRAI) DoanhTraiDungeon.onDungeonMobKilled(z, killer, m, spawned, now);
            }
        } finally {
            ACTIVE_DROP_ANCHOR.remove();
        }
        broadcastSpawnedDrops(z, m, spawned, now);
    }

    static void broadcastSpawnedDrops(ZoneInstance z, LiveMob m, List<GroundDrop> spawned, long now) {
        if (spawned == null) return;
        spawned.removeIf(d -> d == null || !z.drops.containsKey(d.dropId));
        if (spawned.isEmpty()) return;
        if (m.isWorldBoss || z.findMob(m.mobId) == null) {
            for (GroundDrop d : spawned) {
                z.broadcast(20, out -> {
                    out.writeByte(0);
                    out.writeInt(d.dropId);
                    out.writeInt(d.templateId);
                    out.writeFloat(d.x);
                    out.writeFloat(d.y);
                    out.writeInt(encodeDropTimeWithTier(d, now));
                });
            }
        } else {
            z.broadcast(92, out -> {
                out.writeByte(5);
                out.writeInt(m.mobId);
                out.writeByte(spawned.size());
                for (GroundDrop d : spawned) {
                    out.writeInt(d.dropId);
                    out.writeInt(d.templateId);
                    out.writeFloat(d.x);
                    out.writeFloat(d.y);
                    out.writeInt(encodeDropTimeWithTier(d, now));
                }
            });
        }
    }

    private static void dropRegularLoot(ZoneInstance z, List<GroundDrop> spawned, PlayerAccount killer, LiveMob m,
                                        long finalGold, double dropScale, float dropX, float dropY, long now, ThreadLocalRandom rng) {
        int r1 = rng.nextInt(100);
        if (r1 < 45) spawnGoldDrop(z, spawned, finalGold, dropX, dropY, killer.playerId, now);
        else if (r1 < 48) spawnBeanDrop(z, spawned, m.level, dropX + 28f, dropY, killer.playerId, now);

        int r2 = rng.nextInt(10000);
        int cursor = 0;
        if (FeatureFlags.ENABLE_FORGE) {
            cursor += (int) Math.round(1800 * dropScale);
            if (r2 < cursor) { spawnDrop(z, spawned, ForgeConfig.ITEM_AURORA_SHARD, 1, 0L, dropX + 46f, dropY, killer.playerId, now); return; }
            cursor += (int) Math.round(500 * dropScale);
            if (r2 < cursor) { spawnDrop(z, spawned, ForgeConfig.ITEM_AURORA_STONE, 1, 0L, dropX + 68f, dropY, killer.playerId, now); return; }
            cursor += (int) Math.round(400 * dropScale);
            if (r2 < cursor) { spawnColorStone(z, spawned, dropX - 50f, dropY, killer.playerId, now, rng); return; }
        }
        cursor += (int) Math.round(120 * dropScale);
        if (r2 < cursor) { spawnDroppedClassEquip(z, spawned, killer, m, dropX - 48f, dropY, now, rng); return; }
        if (FeatureFlags.ENABLE_FORGE) {
            cursor += (int) Math.round(50 * dropScale);
            if (r2 < cursor) { spawnRandomSoul(z, spawned, dropX - 28f, dropY, killer.playerId, now, rng); return; }
        }
        cursor += (int) Math.round(15 * dropScale);
        if (r2 < cursor) { spawnDrop(z, spawned, ForgeConfig.DRAGON_BALL_7, 1, 0L, dropX - 66f, dropY, killer.playerId, now); return; }
        cursor += (int) Math.round(10 * dropScale);
        if (r2 < cursor) spawnDrop(z, spawned, ForgeConfig.DRAGON_BALL_6, 1, 0L, dropX - 66f, dropY, killer.playerId, now);
    }

    private static void dropEliteLoot(ZoneInstance z, List<GroundDrop> spawned, PlayerAccount killer, LiveMob m,
                                      long finalGold, double dropScale, float dropX, float dropY, long now, ThreadLocalRandom rng) {
        spawnGoldDrop(z, spawned, finalGold, dropX, dropY, killer.playerId, now);
        if (rng.nextInt(100) < 5) spawnBeanDrop(z, spawned, m.level, dropX + 28f, dropY, killer.playerId, now);
        if (FeatureFlags.ENABLE_FORGE) {
            if (rollPer1000(rng, 450 * dropScale)) spawnDrop(z, spawned, ForgeConfig.ITEM_AURORA_SHARD, 1, 0L, dropX + 46f, dropY, killer.playerId, now);
            if (rollPer1000(rng, 200 * dropScale)) spawnDrop(z, spawned, ForgeConfig.ITEM_AURORA_STONE, 1, 0L, dropX + 68f, dropY, killer.playerId, now);
            if (rollPer1000(rng, 180 * dropScale)) spawnColorStone(z, spawned, dropX - 50f, dropY, killer.playerId, now, rng);
            if (rollPer1000(rng, 60 * dropScale))  spawnRandomSoul(z, spawned, dropX - 28f, dropY, killer.playerId, now, rng);
        }
        if (rollPer1000(rng, 120 * dropScale)) spawnDroppedClassEquip(z, spawned, killer, m, dropX - 72f, dropY, now, rng);
        spawnTieredDragonBall(z, spawned, dropX + 86f, dropY, killer.playerId, now, rng, dropScale, ELITE_PCTS, ELITE_DBS);
    }

    private static void dropLeaderLoot(ZoneInstance z, List<GroundDrop> spawned, PlayerAccount killer, LiveMob m,
                                       long finalGold, double dropScale, float dropX, float dropY, long now, ThreadLocalRandom rng) {
        spawnGoldDrop(z, spawned, finalGold, dropX, dropY, killer.playerId, now);
        if (FeatureFlags.ENABLE_FORGE) {
            if (rollPer1000(rng, 600 * dropScale)) spawnDrop(z, spawned, ForgeConfig.ITEM_AURORA_STONE, 1 + rng.nextInt(2), 0L, dropX + 52f, dropY, killer.playerId, now);
            if (rollPer1000(rng, 350 * dropScale)) spawnColorStone(z, spawned, dropX - 50f, dropY, killer.playerId, now, rng);
            if (rollPer1000(rng, 180 * dropScale)) spawnRandomSoul(z, spawned, dropX - 28f, dropY, killer.playerId, now, rng);
        }
        if (rollPer1000(rng, 350 * dropScale)) spawnDroppedClassEquip(z, spawned, killer, m, dropX - 72f, dropY, now, rng);
        spawnTieredDragonBall(z, spawned, dropX + 86f, dropY, killer.playerId, now, rng, dropScale, LEADER_PCTS, LEADER_DBS);
        if (rollPer1000(rng, 250 * dropScale)) spawnDrop(z, spawned, 174, 1 + rng.nextInt(2), 0L, dropX + 76f, dropY, killer.playerId, now);
    }

    private static void dropWorldBossLoot(ZoneInstance z, List<GroundDrop> spawned, PlayerAccount killer, LiveMob m,
                                          long finalGold, double dMult, float dropX, float dropY, long now, ThreadLocalRandom rng) {
        spawnGoldDrop(z, spawned, finalGold, dropX, dropY, killer.playerId, now);
        boolean isBojack = m.bossDisplayName != null && m.bossDisplayName.contains("Bojack");
        boolean isBojackP2 = isBojack && m.bossDisplayName.contains("Hủy Diệt");
        int gemQty = isBojack
            ? (isBojackP2 ? rng.nextInt(22, 31) : rng.nextInt(15, 24))
            : Math.max(5, Math.min(15, 5 + m.level / 7));
        spawnDrop(z, spawned, 174, gemQty, 0L, dropX - 52f, dropY, killer.playerId, now);
        if (FeatureFlags.ENABLE_FORGE) {
            spawnDrop(z, spawned, ForgeConfig.ITEM_AURORA_STONE, 3, 0L, dropX + 52f, dropY, killer.playerId, now);
            if (rollPer1000(rng, 300 * dMult)) spawnRandomSoul(z, spawned, dropX - 28f, dropY, killer.playerId, now, rng);
        }
        if (rollPer1000(rng, 400 * dMult)) spawnDroppedClassEquip(z, spawned, killer, m, dropX - 72f, dropY, now, rng);
        if (rollPer1000(rng, 250 * dMult)) {
            int dbId = rollBossDragonBallId(m.level, rng.nextInt(3));
            if (DataMain.ITEMS.containsKey(dbId)) spawnDrop(z, spawned, dbId, 1, 0L, dropX + 84f, dropY, killer.playerId, now);
        }
        if (isBrolyVampaP3Drop(m) && FeatureFlags.ENABLE_PETS && DataMain.ITEMS.containsKey(337)
                && rollBrolyVampaP3EliteEgg(rng.nextInt(100))) {
            spawnDrop(z, spawned, 337, 1, 0L, dropX - 42f, dropY, killer.playerId, now);
        }
        int[] specialPool = StudioDataExportService.spawnBossCustomRateDrops(z, spawned, killer, m, dMult, dropX, dropY, now, rng);
        if (specialPool != null && specialPool.length > 0 && rollPer1000(rng, 250 * dMult)) {
            int s1 = specialPool[rng.nextInt(specialPool.length)];
            if (!(isBojack && s1 == 175) && DataMain.ITEMS.containsKey(s1)) {
                GroundDrop sd = addDrop(z, spawned, s1, 1, 0L, dropX - 76f, dropY, killer.playerId, now);
                DataMain.ItemTemplateDef stpl = DataMain.ITEMS.get(s1);
                if (stpl != null && stpl.type >= 1 && stpl.type <= 4) {
                    sd.equipQuality = rollDroppedEquipQuality(m.variantId, true, rng.nextInt(100));
                }
            }
        }
        if (isBojack && DataMain.ITEMS.containsKey(175)) {
            int goldBarQty = isBojackP2 ? (2 + rng.nextInt(2)) : 1;
            spawnDrop(z, spawned, 175, goldBarQty, 0L, dropX + 74f, dropY, killer.playerId, now);
        } else if (m.level >= 40 && rollPer1000(rng, 150 * dMult)) {
            spawnDrop(z, spawned, 175, 1, 0L, dropX + 74f, dropY, killer.playerId, now);
        }
        if (rollPer1000(rng, 60 * dMult)) {
            int bookId = rng.nextBoolean() ? PetCardService.ITEM_MASTER_POT_BOOK : PetCardService.ITEM_PET_POT_BOOK;
            if (DataMain.ITEMS.containsKey(bookId)) spawnDrop(z, spawned, bookId, 1, 0L, dropX + 36f, dropY, killer.playerId, now);
        }
    }

    private static void spawnTieredDragonBall(ZoneInstance z, List<GroundDrop> spawned, float x, float y, int ownerId,
                                              long now, ThreadLocalRandom rng, double dropScale, int[] thresholds, int[] ids) {
        int roll = rng.nextInt(1000);
        for (int i = 0; i < thresholds.length; i++) {
            if (roll < Math.round(thresholds[i] * dropScale)) {
                spawnDrop(z, spawned, ids[i], 1, 0L, x, y, ownerId, now);
                return;
            }
        }
    }

    private static boolean rollPer1000(ThreadLocalRandom rng, double threshold) {
        return rng.nextInt(1000) < Math.min(1000L, Math.round(threshold));
    }

    private static void spawnGoldDrop(ZoneInstance z, List<GroundDrop> spawned, long gold, float x, float y, int ownerId, long now) { spawnDrop(z, spawned, gold >= 5000 ? 172 : 170, 1, gold, x, y, ownerId, now); }
    private static void spawnBeanDrop(ZoneInstance z, List<GroundDrop> spawned, int mobLv, float x, float y, int ownerId, long now) { spawnDrop(z, spawned, mobLv >= 60 ? 196 : (mobLv >= 30 ? 195 : 193), 1, 0L, x, y, ownerId, now); }
    private static void spawnRandomSoul(ZoneInstance z, List<GroundDrop> spawned, float x, float y, int ownerId, long now, ThreadLocalRandom rng) { spawnDrop(z, spawned, ForgeConfig.ALL_DRAGON_SOULS[rng.nextInt(ForgeConfig.ALL_DRAGON_SOULS.length)], 1, 0L, x, y, ownerId, now); }
    private static void spawnColorStone(ZoneInstance z, List<GroundDrop> spawned, float x, float y, int ownerId, long now, ThreadLocalRandom rng) { spawnDrop(z, spawned, ForgeConfig.getStoneTemplateId(rng.nextInt(5), rollDroppedStoneLevel(rng.nextInt(100))), 1, 0L, x, y, ownerId, now); }

    private static void spawnDroppedClassEquip(ZoneInstance z, List<GroundDrop> spawned, PlayerAccount killer, LiveMob m,
                                               float x, float y, long now, ThreadLocalRandom rng) {
        int gearId = rollClassEquipForLevel(killer.classId, m.level);
        if (gearId > 0) {
            GroundDrop d = addDrop(z, spawned, gearId, 1, 0L, x, y, killer.playerId, now);
            d.equipQuality = rollDroppedEquipQuality(m.variantId, m.isWorldBoss, rng.nextInt(100));
        }
    }

    static void spawnDrop(ZoneInstance z, List<GroundDrop> list, int tplId, int qty, long goldAmt, float x, float y, int ownerId, long now) {
        addDrop(z, list, tplId, qty, goldAmt, x, y, ownerId, now);
    }

    static GroundDrop addDrop(ZoneInstance z, List<GroundDrop> list, int tplId, int qty, long goldAmt, float x, float y, int ownerId, long now) {
        float[] anchor = ACTIVE_DROP_ANCHOR.get();
        if (anchor != null && z != null) {
            DataMain.MapDef md = DataMain.MAPS.get(z.mapId);
            if (md != null) {
                float[] safe = MobAiNroService.clampDropPosition(md, anchor[0], x - anchor[0], anchor[1]);
                x = safe[0]; y = safe[1];
            }
        }
        GroundDrop d = new GroundDrop();
        d.dropId = NEXT_DROP_ID.getAndIncrement(); d.templateId = tplId; d.quantity = Math.max(1, qty);
        d.goldAmount = goldAmt; d.x = x; d.y = y; d.ownerPlayerId = ownerId; d.createdAtMs = now; d.expireAtMs = now + 60_000L;
        if (FeatureFlags.ENABLE_SERVER_ANTI_SPAM) PickupAntiSpamGuard.enforceZoneDropCap(z, now);
        z.drops.put(d.dropId, d); list.add(d);
        return d;
    }

    private static int rollClassEquipForLevel(int classId, int mobLevel) {
        int targetTier = mobLevel >= 55 ? 50 : mobLevel >= 35 ? 30 : mobLevel >= 22 ? 20 : mobLevel >= 10 ? 10 : 0;
        List<Integer> matches = new ArrayList<>();
        for (DataMain.ItemTemplateDef it : DataMain.ITEMS.values()) {
            if (it.classId == classId && it.type >= 1 && it.type <= 4 && it.levelReq == targetTier) matches.add(it.id);
        }
        return matches.isEmpty() ? -1 : matches.get(ThreadLocalRandom.current().nextInt(matches.size()));
    }

    public static boolean isWithinPickupRange(PlayerAccount p, GroundDrop d) {
        if (p == null || d == null) return false;
        if (!Float.isFinite(p.x) || !Float.isFinite(p.y)) return false;
        return Math.hypot(p.x - d.x, p.y - d.y) <= MAX_PICKUP_RANGE_PX;
    }

    public static void handlePickItem(PlayerAccount p, int itemMapId) {
        pickDrop(p, itemMapId, true);
    }

    static void handleAutoPickItem(PlayerAccount p, int itemMapId) {
        pickDrop(p, itemMapId, false);
    }

    private static void pickDrop(PlayerAccount p, int itemMapId, boolean checkRange) {
        if (p == null) return;
        long now = System.currentTimeMillis();
        boolean guardManual = checkRange && FeatureFlags.ENABLE_SERVER_ANTI_SPAM;
        if (FeatureFlags.ENABLE_PLAYER_TRADE && PlayerTradeManager.isInActiveTrade(p.playerId)) {
            if (checkRange && (!guardManual || PickupAntiSpamGuard.shouldSendErrorToast(p.playerId, now)))
                PacketWriter.sendToast(p.conn, "Đang giao dịch, không thể thực hiện thao tác này!");
            return;
        }
        if (guardManual && !PickupAntiSpamGuard.allowManualPickup(p.playerId, itemMapId, now)) return;

        ZoneInstance z = getZone(p.mapId, p.zoneId);
        GroundDrop d = z.drops.get(itemMapId);
        if (d == null || (guardManual && !isWithinPickupRange(p, d))) { if (guardManual) PickupAntiSpamGuard.recordPickupFailure(p.playerId, now); return; }

        // 30s đầu chỉ người kết liễu (ownerPlayerId) được nhặt; từ 30s..60s ai cũng nhặt được; sau 60s tự biến mất!
        if (d.ownerPlayerId > 0 && d.ownerPlayerId != p.playerId && (now - d.createdAtMs) < 30_000L) {
            if (!guardManual || PickupAntiSpamGuard.shouldSendErrorToast(p.playerId, now)) {
                long secLeft = Math.max(1L, (30_000L - (now - d.createdAtMs) + 999L) / 1000L);
                PacketWriter.sendToast(p.conn, "Vật phẩm của người khác! Chờ " + secLeft + "s nữa.");
            }
            if (guardManual) PickupAntiSpamGuard.recordPickupFailure(p.playerId, now);
            return;
        }
        if (FeatureFlags.ENABLE_BLACK_STAR_EVENT && d.templateId >= 289 && d.templateId <= 295
                && BlackStarEventManager.tryPickupEventBall(p, z, d, now)) {
            return;
        }
        if (d.goldAmount <= 0 && d.templateId != 174 && !p.canFitInBag(d.templateId)) {
            if (!guardManual || PickupAntiSpamGuard.shouldSendErrorToast(p.playerId, now)) PacketWriter.sendToast(p.conn, "Hành trang đã đầy!");
            if (guardManual) PickupAntiSpamGuard.recordPickupFailure(p.playerId, now);
            return;
        }
        if (!z.drops.remove(itemMapId, d)) return;

        z.broadcast(20, out -> { out.writeByte(2); out.writeInt(d.dropId); out.writeInt(p.playerId); });
        QuestManager.incrementDaily(p, 3, 1);

        if (d.goldAmount > 0) {
            p.gold += d.goldAmount;
            PacketWriter.sendCurrencies(p.conn, p);
            PacketWriter.sendToast(p.conn, "+" + d.goldAmount + " Vàng");
        } else if (d.templateId == 174) {
            p.gem += d.quantity;
            PacketWriter.sendCurrencies(p.conn, p);
            PacketWriter.sendToast(p.conn, "+" + d.quantity + " Ngọc!");
        } else {
            DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(d.templateId);
            PlayerAccount.ItemInst inst;
            if (tpl != null && tpl.type >= 1 && tpl.type <= 4 && d.equipQuality >= 0) {
                inst = PlayerAccount.createDroppedEquipItem(d.templateId, d.equipQuality);
            } else if (tpl != null && ((tpl.type >= 1 && tpl.type <= 6) || tpl.type == 17 || tpl.type == 27)) {
                inst = PlayerAccount.createStandardEquipItem(d.templateId);
            } else {
                inst = new PlayerAccount.ItemInst(d.templateId, d.quantity);
            }
            if (p.addItemToBag(inst) >= 0) {
                PacketWriter.sendBagItems(p.conn, p);
                PacketWriter.sendItemShortcuts(p.conn, p);
                PacketWriter.sendToast(p.conn, "Nhặt được " + d.quantity + " " + (tpl != null ? tpl.name : "vật phẩm"));
                QuestManager.onQuestItemPicked(p, d.templateId);
            }
        }
        p.save();
    }
}
