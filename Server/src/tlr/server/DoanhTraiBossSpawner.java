package tlr.server;

import java.util.*;

/**
 * Instance-scoped 5 Red Ribbon 101-pose Bosses for Doanh Trại Độc Nhãn (#68 -> #67 -> #66 -> #69 -> #70).
 */
final class DoanhTraiBossSpawner {
    private DoanhTraiBossSpawner() {}

    static void clearDoanhTraiInstanceBosses(int instanceSlotId) {
        synchronized (BossAiManager.BOSS_LOCK) {
            clearDoanhTraiInstanceBossesLocked(instanceSlotId);
        }
    }

    private static void clearDoanhTraiInstanceBossesLocked(int instanceSlotId) {
        Iterator<Map.Entry<Integer, BossAiManager.BossRuntime>> it =
            BossSpawnSyncService.RUNTIMES_BY_PLAYER_ID.entrySet().iterator();
        while (it.hasNext()) {
            BossRuntime rt = it.next().getValue();
            if (rt.isDungeonBoss && rt.dungeonInstanceId == instanceSlotId) {
                GameWorld.ZoneInstance z = GameWorld.getZoneIfPresent(rt.actor.mapId, rt.actor.zoneId);
                if (z != null) BossPacketBroadcaster.broadcastBossExitMap(z, rt.actor.playerId, (byte) 0);
                it.remove();
            }
        }
    }

    static int countAliveDungeonBossesInZone(GameWorld.ZoneInstance z) {
        if (z == null) return 0;
        synchronized (BossAiManager.BOSS_LOCK) {
            int alive = 0;
            for (BossRuntime rt : BossSpawnSyncService.RUNTIMES_BY_PLAYER_ID.values()) {
                if (rt.isDungeonBoss
                    && rt.actor.mapId == z.mapId
                    && rt.actor.zoneId == z.zoneId
                    && rt.actor.hp > 0L
                    && rt.state != BossRuntime.STATE_REST
                    && rt.state != BossRuntime.STATE_DYING) {
                    alive++;
                }
            }
            return alive;
        }
    }

    static void spawnDoanhTraiInstanceBosses(int instanceSlotId, long now) {
        spawnDoanhTraiInstanceBosses(instanceSlotId, 1.0f, now);
    }

    static void spawnDoanhTraiInstanceBosses(int instanceSlotId, float powerScale, long now) {
        float scale = Math.max(1.0f, Math.min(3.0f, Float.isFinite(powerScale) ? powerScale : 1.0f));
        long eqHp = Math.round(DoanhTraiScalingHelper.MIN_PEAK_HP * Math.pow(scale, 3.0));
        long eqAtk = (scale <= 1.0f) ? DoanhTraiScalingHelper.MIN_PEAK_ATK : Math.round(15_000.0 * scale);
        spawnDoanhTraiInstanceBosses(instanceSlotId, eqHp, eqAtk, now);
    }

    static void spawnDoanhTraiInstanceBosses(int instanceSlotId, long peakMaxHp, long peakMaxAtk, long now) {
        long safeHp = DoanhTraiScalingHelper.clamp(peakMaxHp, DoanhTraiScalingHelper.MIN_PEAK_HP, DoanhTraiScalingHelper.MAX_PEAK_HP);
        long safeAtk = DoanhTraiScalingHelper.clamp(peakMaxAtk, DoanhTraiScalingHelper.MIN_PEAK_ATK, DoanhTraiScalingHelper.MAX_PEAK_ATK);
        synchronized (BossAiManager.BOSS_LOCK) {
            clearDoanhTraiInstanceBossesLocked(instanceSlotId);
            int zId = instanceSlotId;

            Object[][] floors = new Object[][]{
                {0, 68, 3050f, 87,  "Đại tá Silver",  54, 194, 119400, new int[]{377, 102, 245}, new int[]{36, 17, 8, 15, 23},
                    new String[]{"Kẻ nào dám xông vào Tháp Cơ Bắp?!", "Đỡ cú đấm tốc độ của Đại tá Silver đây!"},
                    new String[]{"Cấp trên... có kẻ đột nhập lên tầng 2 rồi..."}},
                {1, 67, 3050f, 79,  "Đại tướng Blue", 56, 148, 114800, new int[]{269, 102, 204}, new int[]{36, 17, 14, 25, 23},
                    new String[]{"Quân đoàn Độc Nhãn sẽ chôn vùi ngươi tại đây!", "Nếm thử tuyệt kỹ của Đại tướng Blue!"},
                    new String[]{"Không thể nào... sao ngươi phá được chiêu thức của ta?!"}},
                {2, 66, 3050f, 80,  "Ninja Murasaki", 57, 191, 119100, new int[]{375, 102, 204}, new int[]{36, 26, 5, 15, 23},
                    new String[]{"Nhẫn thuật tối thượng của Ninja Murasaki!", "Đừng hòng bước qua Tầng 3!"},
                    new String[]{"Ái da... nhẫn thuật thất bại mất rồi..."}},
                {3, 69, 3050f, 74,  "Đại tá Violet",  59, 149, 114900, new int[]{270, 102, 205}, new int[]{36, 17, 2, 10, 19},
                    new String[]{"Ngươi đi được tới Tầng 4 cũng khá đấy!", "Nhưng đây là điểm dừng cuối cùng của ngươi!"},
                    new String[]{"Cẩn thận... dưới Hầm quái vật là con quái vật Buyon..."}},
                {4, 70, 1420f, 133, "Buyon",          60, 193, 119300, new int[]{185, 186, 102}, new int[]{36, 17, 14, 25, 19, 20},
                    new String[]{"Bư... Buyon!! Đói quá, thịt ngon tự tìm tới cửa!!", "Gừaaaa!! Ta sẽ nuốt chửng ngươi!!"},
                    new String[]{"Bư... ự... thân thể đàn hồi của ta bị phá vỡ rồi..."}}
            };

            for (Object[] f : floors) {
                int floorIdx = (Integer) f[0];
                int mapId = (Integer) f[1];
                float sx = (Float) f[2];
                int mobTplId = (Integer) f[3];
                String name = (String) f[4];
                int lv = (Integer) f[5];
                long dame = DoanhTraiScalingHelper.computeBossAtk(floorIdx, safeHp);
                long maxHp = DoanhTraiScalingHelper.computeBossHp(floorIdx, safeAtk);
                int charDataId = (Integer) f[6];
                int iconId = (Integer) f[7];
                int[] drops = (int[]) f[8];
                int[] skillSet = (int[]) f[9];
                String[] tBefore = (String[]) f[10];
                String[] tAfter = (String[]) f[11];

                DataMain.MapDef md = DataMain.MAPS.get(mapId);
                if (md == null) continue;

                int customSpecId = 1000 + instanceSlotId * 10 + floorIdx;
                WorldConfig.WorldBossSpec spec = new WorldConfig.WorldBossSpec(
                    customSpecId, mobTplId, 0, name, mapId, sx, lv, dame, maxHp, 999, drops
                ).withAppearance(charDataId, 0, iconId, 0);

                PlayerAccount actor = BossRuntime.createBossPlayerAccount(spec);
                actor.playerId = BossRuntime.BOSS_DUNGEON_ID_BASE + instanceSlotId * 10 + floorIdx;
                actor.zoneId = zId;
                float clampedX = Math.max(180f, Math.min(md.pixelW - 180f, sx));
                float gy = BossRuntime.charGroundY(md, clampedX);
                actor.x = clampedX;
                actor.y = gy;
                actor.hp = maxHp;
                actor.maxHp = maxHp;
                actor.pkType = 0;

                GameWorld.LiveMob meta = new GameWorld.LiveMob();
                meta.mobId = actor.playerId;
                meta.templateId = mobTplId;
                meta.variantId = 0;
                meta.level = lv;
                meta.baseMaxHp = maxHp;
                meta.maxHp = maxHp;
                meta.hp = maxHp;
                meta.x = clampedX;
                meta.y = gy;
                meta.noRespawn = true;
                meta.isWorldBoss = false;
                meta.bossDisplayName = name;
                meta.bossMapId = mapId;
                meta.bossZoneId = zId;
                meta.bossSpecialDrops = drops;

                BossAiManager.BossRuntime rt = new BossAiManager.BossRuntime(spec, actor, meta);
                rt.isDungeonBoss = true;
                rt.dungeonInstanceId = instanceSlotId;
                rt.homeX = clampedX;
                rt.homeY = gy;
                rt.buildCharacterSkills(skillSet);
                System.arraycopy(tBefore, 0, rt.talkBefore, 0, Math.min(tBefore.length, rt.talkBefore.length));
                if (tAfter.length > 0 && rt.talkAfter.length > 0) {
                    rt.talkAfter[rt.talkAfter.length - 1] = tAfter[0];
                }
                rt.state = BossRuntime.STATE_TALK_BEFORE;
                rt.talkStep = 0;
                rt.stateUntilMs = 0L;

                BossSpawnSyncService.RUNTIMES_BY_PLAYER_ID.put(actor.playerId, rt);
            }
        }
    }

    static void upgradeUntouchedBosses(int instanceSlotId, long peakMaxHp, long peakMaxAtk) {
        long safeHp = DoanhTraiScalingHelper.clamp(peakMaxHp, DoanhTraiScalingHelper.MIN_PEAK_HP, DoanhTraiScalingHelper.MAX_PEAK_HP);
        long safeAtk = DoanhTraiScalingHelper.clamp(peakMaxAtk, DoanhTraiScalingHelper.MIN_PEAK_ATK, DoanhTraiScalingHelper.MAX_PEAK_ATK);
        int idBase = BossRuntime.BOSS_DUNGEON_ID_BASE + instanceSlotId * 10;
        synchronized (BossAiManager.BOSS_LOCK) {
            for (BossAiManager.BossRuntime rt : BossSpawnSyncService.RUNTIMES_BY_PLAYER_ID.values()) {
                if (!rt.isDungeonBoss || rt.dungeonInstanceId != instanceSlotId) continue;
                if (rt.state == BossRuntime.STATE_DYING || rt.state == BossRuntime.STATE_REST) continue;
                if (rt.actor == null || rt.actor.hp <= 0L || rt.actor.hp != rt.actor.maxHp) continue;
                int floorIdx = rt.actor.playerId - idBase;
                if (floorIdx < 0 || floorIdx > 4) continue;
                long newHp = Math.max(rt.actor.maxHp, DoanhTraiScalingHelper.computeBossHp(floorIdx, safeAtk));
                long newDame = Math.max(rt.currentDame, DoanhTraiScalingHelper.computeBossAtk(floorIdx, safeHp));
                boolean hpUp = newHp > rt.actor.maxHp;
                if (!hpUp && newDame <= rt.currentDame) continue;
                rt.actor.maxHp = newHp;
                rt.actor.hp = newHp;
                rt.mob.baseMaxHp = newHp;
                rt.currentDame = newDame;
                rt.actor.attack = newDame;
                if (rt.spec != null) { rt.spec.maxHp = newHp; rt.spec.dame = newDame; }
                BossRuntime.syncMetadataMirror(rt);
                if (hpUp) {
                    GameWorld.ZoneInstance z = GameWorld.getZoneIfPresent(rt.actor.mapId, rt.actor.zoneId);
                    if (z != null && !z.players.isEmpty()) BossPacketBroadcaster.broadcastBossHpUpdate(z, rt);
                }
            }
        }
    }
}
