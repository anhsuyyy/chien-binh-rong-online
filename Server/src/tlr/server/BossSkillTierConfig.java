package tlr.server;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Phân tầng kỹ năng Boss (100% nằm trong ALL_19_TLR_BOSS_SKILLS), chọn tọa độ đất spawn ngẫu nhiên
 * né NPC >= 500px / né vực, hỗ trợ vượt vật cản rắn & rơi đồ riêng Xên Con (<= 300 dòng).
 */
public final class BossSkillTierConfig {
    private BossSkillTierConfig() {}

    public static final int[] TIER1_BASIC = {36, 17, 8, 14, 2};
    public static final int[] TIER2_MID = {36, 17, 8, 14, 2, 10, 11, 25, 5, 13, 23, 6};
    public static final int[] TIER2_FIDE_P3 = {36, 17, 8, 14, 2, 10, 11, 25, 5, 13, 23, 6, 19};
    public static final int[] TIER3_CELL = {36, 2, 10, 11, 13, 15, 19, 20, 23, 25, 21};
    public static final int[] TIER3_BROLY = {36, 17, 8, 10, 11, 13, 19, 6, 21};

    public static int[] resolveAllowedSkills(
        WorldConfig.WorldBossSpec spec, int phaseIdx,
        boolean isPrivateDuel, boolean isArenaBoss, int arenaRound,
        boolean isCellJr, int[] customAllowed
    ) {
        if (customAllowed != null && customAllowed.length > 0) return customAllowed;
        if (isArenaBoss) {
            if (arenaRound >= 1 && arenaRound <= 2) return TIER1_BASIC;
            if (arenaRound >= 3 && arenaRound <= 4) return TIER2_MID;
            return BossRuntime.ALL_19_TLR_BOSS_SKILLS;
        }
        if (isPrivateDuel) return TIER1_BASIC;
        if (isCellJr) return TIER3_CELL;
        if (spec == null) return BossRuntime.ALL_19_TLR_BOSS_SKILLS;

        String nm = spec.displayName != null ? spec.displayName : "";
        if ("Broly".equals(nm) || "Broly Type A".equals(nm) || spec.mobTemplateId == 33) {
            return TIER3_BROLY;
        }
        if (nm.contains("Xên") || nm.contains("Cell") || spec.summonCellJrAtHalfHp) {
            return TIER3_CELL;
        }
        if ("GINYU".equals(spec.squadKey)) {
            return spec.squadOrder >= 4 ? TIER2_MID : TIER1_BASIC;
        }
        if (nm.contains("Guldo") || nm.contains("Recoome") || nm.contains("Burter") || nm.contains("Jeice")
            || nm.contains("Kuku") || nm.contains("Mập Đầu Đinh") || nm.contains("Rambo")
            || ("Nappa".equals(nm) && !"BARDOCK".equals(spec.squadKey) && spec.level < 50)) {
            return TIER1_BASIC;
        }
        if (nm.contains("Đội Trưởng Ginyu") || nm.contains("Piccolo")
            || "APK_19_20".equals(spec.squadKey) || nm.contains("APK 19") || nm.contains("APK 20")
            || "PIC_POC_KK".equals(spec.squadKey) || "Pic".equals(nm) || "Poc".equals(nm) || "King Kong".equals(nm)) {
            return TIER2_MID;
        }
        if (nm.contains("Fide") && !nm.contains("Golden") && !BossRuntime.isBlackStarBossSpec(spec)) {
            return phaseIdx >= 2 ? TIER2_FIDE_P3 : TIER2_MID;
        }
        return BossRuntime.ALL_19_TLR_BOSS_SKILLS;
    }

    public static boolean hasGroundBoundAt(DataMain.MapDef md, float x) {
        if (md == null) return false;
        for (DataMain.BoundRect b : md.bounds) {
            if (b.type == 0 || b.type == 1) {
                if (b.w < 25f || b.h <= 5f) continue;
                float top = b.cy + b.h / 2f;
                if (top <= md.pixelH - 80f && x >= b.cx - b.w / 2f && x <= b.cx + b.w / 2f) return true;
            } else if (b.type == 2 && b.poly != null && b.poly.length >= 4) {
                for (int i = 0; i + 3 < b.poly.length; i += 2) {
                    float x1 = b.cx + b.poly[i], y1 = b.cy + b.poly[i + 1];
                    float x2 = b.cx + b.poly[i + 2], y2 = b.cy + b.poly[i + 3];
                    float minX = Math.min(x1, x2), maxX = Math.max(x1, x2);
                    if (maxX - minX >= 20f && x >= minX && x <= maxX) {
                        float y = y1 + ((x - x1) / (x2 - x1)) * (y2 - y1);
                        if (y > 20f && y < md.pixelH - 80f) return true;
                    }
                }
            }
        }
        return false;
    }

    public static boolean isNearAnyNpc(int mapId, float x, float minDist) {
        List<WorldConfig.NpcSpawnSpec> npcs = WorldConfig.MAP_NPCS.get(mapId);
        if (npcs == null || npcs.isEmpty()) return false;
        for (WorldConfig.NpcSpawnSpec npc : npcs) {
            if (npc != null && Math.abs(x - npc.x) < minDist) return true;
        }
        return false;
    }

    public static float pickRandomGroundSpawnX(DataMain.MapDef md, int mapId, float fallbackX) {
        if (md == null) return fallbackX;
        float lo = Math.max(220f, 120f);
        float hi = Math.max(240f, md.pixelW - 220f);
        if (hi > lo + 20f) {
            for (int i = 0; i < 24; i++) {
                float cand = lo + ThreadLocalRandom.current().nextFloat() * (hi - lo);
                if (!hasGroundBoundAt(md, cand) || isNearAnyNpc(mapId, cand, 500f)) continue;
                float gy = md.findGroundY(cand);
                if (gy > 20f && gy < md.pixelH - 80f) return cand;
            }
        }
        return Math.max(180f, Math.min(Math.max(200f, md.pixelW - 180f), fallbackX));
    }

    static float resolveSafeGroundXNear(DataMain.MapDef md, int mapId, float targetX, float fallbackX) {
        if (md == null) return targetX;
        float clamped = Math.max(180f, Math.min(Math.max(200f, md.pixelW - 180f), targetX));
        if (hasGroundBoundAt(md, clamped) && !isNearAnyNpc(mapId, clamped, 500f)) return clamped;
        for (int step = 1; step <= 4; step++) {
            float off = step * 110f;
            for (float cand : new float[]{clamped - off, clamped + off}) {
                if (cand >= 180f && cand <= md.pixelW - 180f && hasGroundBoundAt(md, cand) && !isNearAnyNpc(mapId, cand, 500f)) {
                    return cand;
                }
            }
        }
        return pickRandomGroundSpawnX(md, mapId, fallbackX);
    }

    /** Tìm đỉnh cao nhất của vật cản rắn (!oneWay) giữa (x1,y1) và (x2,y2) — KHÔNG quét bục trời oneWay. */
    static float findSolidObstacleClearTop(DataMain.MapDef md, float x1, float x2, float y1, float y2) {
        float minX = Math.min(x1, x2) + 8f;
        float maxX = Math.max(x1, x2) - 8f;
        float bodyBottom = Math.min(y1, y2) - 38f;
        float bodyTop = Math.max(y1, y2) + 28f;
        float maxClearY = -1f;
        for (DataMain.BoundRect b : md.bounds) {
            if (b.oneWay || (b.type != 0 && b.type != 1) || b.w < 24f || b.h < 28f) continue;
            float bl = b.cx - b.w * 0.5f, br = b.cx + b.w * 0.5f;
            float bb = b.cy - b.h * 0.5f, bt = b.cy + b.h * 0.5f;
            if (bt >= md.pixelH - 80f || bt <= 25f) continue;
            if (br > minX && bl < maxX && bt > bodyBottom + 24f && bb < bodyTop) {
                float clearY = bt + 76f;
                if (clearY > maxClearY) maxClearY = clearY;
            }
        }
        return maxClearY;
    }

    /** Rơi bảng drop riêng của Xên Con (isWorldBoss=false nên vẫn giữ EXP thường nhưng không mất bossSpecialDrops). */
    static void dropCellJrSpecialLoot(GameWorld.ZoneInstance z, PlayerAccount killer, GameWorld.LiveMob m) {
        if (z == null || killer == null || m == null || m.bossSpecialDrops == null || m.bossSpecialDrops.length == 0) return;
        long now = System.currentTimeMillis();
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        DataMain.MapDef md = DataMain.MAPS.get(z.mapId);
        float dropY = (md != null ? md.findSurfaceBelow(m.x, m.y) : m.y) + 22f;
        List<GameWorld.GroundDrop> spawned = new ArrayList<>();
        int[] pool = StudioDataExportService.spawnBossCustomRateDrops(z, spawned, killer, m, DataMain.studioDropMultiplier, m.x, dropY, now, rng);
        if (pool != null && pool.length > 0 && rng.nextInt(1000) < Math.min(1000L, Math.round(250 * DataMain.studioDropMultiplier))) {
            int sid = pool[rng.nextInt(pool.length)];
            if (DataMain.ITEMS.containsKey(sid)) {
                MobDropPickupManager.addDrop(z, spawned, sid, 1, 0L, m.x + 28f, dropY, killer.playerId, now);
            }
        }
        MobDropPickupManager.broadcastSpawnedDrops(z, m, spawned, now);
    }
}
