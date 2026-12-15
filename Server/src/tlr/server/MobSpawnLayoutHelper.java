package tlr.server;

import java.util.*;

/**
 * Quy chuẩn phân bổ vị trí Quái đất & Quái bay toàn Server (<= 380 dòng):
 *  - Quái bay ngoài trời: tầng trời thống nhất +400px trên sàn chơi (sàn rắn + bục oneWay không sát trần),
 *    giãn cách >= 480px; map trần thấp (#67, #68, #73) giữ khoảng trống dưới gác mái >= 240px trên sàn rắn.
 *  - Quái mặt đất: chia quota theo chiều rộng hữu dụng, lọc NPC Safe Zone >= 500px,
 *    giãn cách >= 360px cùng tầng & >= 300px 2D; appendExtraGroundMobs dịch/thay thế tránh đè chồng.
 */
public final class MobSpawnLayoutHelper {
    public static final float SKY_ALTITUDE_TARGET_PX = 400.0f;
    public static final float SKY_MIN_CLEARANCE_OUTDOOR_PX = 320.0f;
    public static final float SKY_MIN_CLEARANCE_INDOOR_PX = 240.0f;
    public static final float MIN_GROUND_SPACING_PX = 360.0f;
    public static final float MIN_GROUND_2D_SPACING_PX = 300.0f;
    public static final float MIN_SKY_SPACING_PX = 480.0f;
    public static final float SKY_CEILING_MARGIN_PX = 130.0f;
    private static final float SAME_ELEV_DY = 150.0f;
    private static final float STEP_PX = 40.0f;

    private static final class Seg { final float x1, x2, topY; Seg(float x1, float x2, float topY) { this.x1 = x1; this.x2 = x2; this.topY = topY; } }
    private static final class Pos { final float x, y; Pos(float x, float y) { this.x = x; this.y = y; } }

    private MobSpawnLayoutHelper() {}

    public static void placeRelayMapMobs(int mapId, int westMobId, int westLv, int eastMobId, int eastLv,
            int skyMobId, int skyLv, float minX, float maxX, boolean allowOneWayLedges) {
        DataMain.MapDef md = DataMain.MAPS.get(mapId);
        if (md == null) return;
        float lo = Math.max(220f, minX), hi = Math.min(md.pixelW - 220f, maxX), usableW = hi - lo;
        if (usableW < 400f) return;

        float midX = (lo + hi) * 0.5f, halfGap = Math.min(180f, Math.max(60f, usableW * 0.06f));
        int halfQuota = usableW < 1200f ? 2 : (usableW < 2800f ? 3 : (usableW < 5000f ? 4 : 5));
        DataMain.MobTemplateDef westTpl = westMobId > 0 ? DataMain.MOBS.get(westMobId) : null;
        DataMain.MobTemplateDef eastTpl = eastMobId > 0 ? DataMain.MOBS.get(eastMobId) : null;
        boolean westSky = westTpl != null && westTpl.moveType == 2, eastSky = eastTpl != null && eastTpl.moveType == 2;

        List<WorldConfig.MobSpawnSpec> spawns = WorldConfig.MAP_MOBS.computeIfAbsent(mapId, k -> new ArrayList<>());
        if (westTpl != null && !westSky) placeGroundHalf(md, spawns, westMobId, westLv, lo, eastTpl != null ? midX - halfGap : hi, halfQuota, allowOneWayLedges, usableW);
        if (eastTpl != null && !eastSky) placeGroundHalf(md, spawns, eastMobId, eastLv, westTpl != null ? midX + halfGap : lo, hi, halfQuota, allowOneWayLedges, usableW);

        int nrsdSkyQuota = md.pixelW >= 6400 ? 4 : (md.pixelW >= 4800 ? 3 : 2);
        if (westSky) placeSkyMobs(md, spawns, westMobId, westLv, lo, eastTpl != null ? midX - halfGap : hi, nrsdSkyQuota);
        if (eastSky) placeSkyMobs(md, spawns, eastMobId, eastLv, westTpl != null ? midX + halfGap : lo, hi, nrsdSkyQuota);
        if (skyMobId > 0 && DataMain.MOBS.containsKey(skyMobId)) {
            placeSkyMobs(md, spawns, skyMobId, skyLv, lo, hi, usableW < 2000f ? 2 : (usableW < 5000f ? 3 : 4));
        }
    }

    public static void appendExtraGroundMobs(int mapId, int mobId, int level, float[] xs) {
        DataMain.MapDef md = DataMain.MAPS.get(mapId);
        DataMain.MobTemplateDef tpl = DataMain.MOBS.get(mobId);
        if (md == null || tpl == null || xs == null || xs.length == 0) return;
        List<WorldConfig.MobSpawnSpec> list = WorldConfig.MAP_MOBS.computeIfAbsent(mapId, k -> new ArrayList<>());
        float halfBody = Math.max(38f, tpl.bodySize * 0.5f + 3f);
        for (float rawX : xs) {
            float sx = Math.max(180f, Math.min(md.pixelW - 180f, rawX));
            Pos chosen = findExtraPos(md, list, mobId, sx, halfBody, 360f, false);
            if (chosen == null) chosen = findExtraPos(md, list, mobId, sx, halfBody, 360f, true);
            if (chosen == null && countSpecies(list, mobId) < 2) {
                chosen = findExtraPos(md, list, mobId, md.pixelW * 0.5f, halfBody, md.pixelW * 0.5f, false);
                if (chosen == null) chosen = findExtraPos(md, list, mobId, md.pixelW * 0.5f, halfBody, md.pixelW * 0.5f, true);
            }
            if (chosen != null) list.add(makeSpec(mobId, tpl, level, chosen.x, chosen.y));
        }
    }

    private static void placeGroundHalf(DataMain.MapDef md, List<WorldConfig.MobSpawnSpec> out, int mobId, int level,
            float rangeStart, float rangeEnd, int quota, boolean allowOneWay, float usableW) {
        DataMain.MobTemplateDef tpl = DataMain.MOBS.get(mobId);
        if (tpl == null || rangeEnd <= rangeStart) return;
        List<Seg> solids = new ArrayList<>(), ledges = new ArrayList<>();
        for (DataMain.BoundRect b : md.bounds) {
            if ((b.type != 0 && b.type != 1) || (!b.oneWay && b.h <= 5f)) continue;
            float left = Math.max(rangeStart, b.cx - b.w * 0.5f + 70f), right = Math.min(rangeEnd, b.cx + b.w * 0.5f - 70f), top = b.cy + b.h * 0.5f;
            if (top <= 25f || right - left < 40f) continue;
            if (b.oneWay) { if (allowOneWay && b.w >= 200f && top < md.pixelH - 360f) ledges.add(new Seg(left, right, top)); }
            else if (b.w >= 180f && top < md.pixelH - 150f) solids.add(new Seg(left, right, top));
        }
        solids.sort(Comparator.comparingDouble(s -> s.x1));
        ledges.sort(Comparator.comparingDouble(s -> s.x1));
        float halfBody = Math.max(38f, tpl.bodySize * 0.5f + 3f);
        List<Pos> solidCands = buildSolidCandidates(md, solids, rangeStart, rangeEnd, halfBody);
        if (solidCands.isEmpty()) return;

        int maxLedge = (allowOneWay && !ledges.isEmpty() && quota >= 3) ? Math.min(ledges.size(), quota >= 4 ? 2 : 1) : 0, placedLedge = 0;
        for (int i = 0; i < maxLedge; i++) {
            Pos lp = findLedgePos(md, out, ledges.get(Math.min(ledges.size() - 1, (int) Math.floor(((i + 0.5f) * ledges.size()) / maxLedge))), halfBody);
            if (lp != null) { out.add(makeSpec(mobId, tpl, level, lp.x, lp.y)); placedLedge++; }
        }
        int remain = quota - placedLedge;
        boolean narrow = usableW < 1200f;
        List<Pos> targetPool = new ArrayList<>();
        if (!narrow) for (Pos c : solidCands) if (minSameElevDx(out, c.x, c.y) >= MIN_GROUND_SPACING_PX && min2DDist(out, c.x, c.y) >= MIN_GROUND_2D_SPACING_PX) targetPool.add(c);
        float minCX = solidCands.get(0).x, maxCX = solidCands.get(solidCands.size() - 1).x;
        for (int i = 0; i < remain; i++) {
            float targetX = (!narrow && targetPool.size() >= remain)
                ? targetPool.get(Math.min(targetPool.size() - 1, (int) Math.floor(((i + 0.5f) * targetPool.size()) / remain))).x
                : minCX + (maxCX - minCX) * (narrow ? (remain == 1 ? 0.5f : (0.12f + 0.76f * i / (remain - 1f))) : ((i + 0.5f) / remain));
            Pos picked = pickGroundCandidate(out, solidCands, targetX, narrow);
            if (picked != null) out.add(makeSpec(mobId, tpl, level, picked.x, picked.y));
        }
    }

    private static List<Pos> buildSolidCandidates(DataMain.MapDef md, List<Seg> solids, float rangeStart, float rangeEnd, float halfBody) {
        List<Seg> segs = solids.isEmpty() ? List.of(new Seg(rangeStart, rangeEnd, -1f)) : solids;
        List<Pos> cands = new ArrayList<>();
        for (Seg s : segs) {
            for (float x = s.x1; ; x += STEP_PX) {
                float cx = Math.min(x, s.x2);
                if (!MobAiNroService.isInsideNpcSafeZone(md.id, cx)) {
                    float surf = (s.topY < 0f) ? md.findGroundY(cx) : Math.max(s.topY, findSolidSurfaceInSpan(md, cx, 0f));
                    float sy = surf + halfBody;
                    if (!hitsSolidBody(md, cx, sy)) cands.add(new Pos(cx, sy));
                }
                if (cx >= s.x2 - 0.1f) break;
            }
        }
        return cands;
    }

    private static Pos findLedgePos(DataMain.MapDef md, List<WorldConfig.MobSpawnSpec> out, Seg l, float halfBody) {
        float mid = (l.x1 + l.x2) * 0.5f, halfSpan = (l.x2 - l.x1) * 0.5f;
        for (int step = 0; step * STEP_PX <= halfSpan + 1f; step++) {
            for (int d = 0; d < (step == 0 ? 1 : 2); d++) {
                float cx = mid + (d == 0 ? 1f : -1f) * step * STEP_PX;
                if (cx < l.x1 || cx > l.x2 || MobAiNroService.isInsideNpcSafeZone(md.id, cx)) continue;
                float cy = l.topY + halfBody;
                if (!hitsSolidBody(md, cx, cy) && minSameElevDx(out, cx, cy) >= MIN_GROUND_SPACING_PX && min2DDist(out, cx, cy) >= MIN_GROUND_2D_SPACING_PX) return new Pos(cx, cy);
            }
        }
        return null;
    }

    private static Pos pickGroundCandidate(List<WorldConfig.MobSpawnSpec> out, List<Pos> cands, float targetX, boolean narrow) {
        float[][] tiers = narrow ? new float[][]{{235f, 235f}, {200f, 200f}}
            : new float[][]{{MIN_GROUND_SPACING_PX, MIN_GROUND_2D_SPACING_PX}, {320f, 280f}, {260f, 240f}, {200f, 200f}};
        for (float[] tier : tiers) {
            Pos best = null; float bestDiff = Float.MAX_VALUE;
            for (Pos c : cands) {
                if (minSameElevDx(out, c.x, c.y) >= tier[0] && min2DDist(out, c.x, c.y) >= tier[1]) {
                    float diff = Math.abs(c.x - targetX);
                    if (diff < bestDiff) { bestDiff = diff; best = c; }
                }
            }
            if (best != null) return best;
        }
        Pos fb = null; float bestClr = -1f, bestDiff = Float.MAX_VALUE;
        for (Pos c : cands) {
            float clr = Math.min(minSameElevDx(out, c.x, c.y), min2DDist(out, c.x, c.y)), diff = Math.abs(c.x - targetX);
            if (clr > bestClr + 0.5f || (Math.abs(clr - bestClr) <= 0.5f && diff < bestDiff)) { bestClr = clr; bestDiff = diff; fb = c; }
        }
        return bestClr >= 200f ? fb : null;
    }

    private static void placeSkyMobs(DataMain.MapDef md, List<WorldConfig.MobSpawnSpec> out, int skyMobId, int skyLv, float skyLo, float skyHi, int skyCount) {
        DataMain.MobTemplateDef tpl = DataMain.MOBS.get(skyMobId);
        if (tpl == null || skyCount <= 0 || skyHi <= skyLo) return;
        boolean outdoor = md.pixelH >= 1500;
        float ceilingY = md.pixelH - SKY_CEILING_MARGIN_PX;
        float minClr = outdoor ? SKY_MIN_CLEARANCE_OUTDOOR_PX : SKY_MIN_CLEARANCE_INDOOR_PX;
        float minSkyDx = Math.min(MIN_SKY_SPACING_PX, Math.max(360f, (skyHi - skyLo) / Math.max(1f, skyCount)));

        List<Float> validXs = new ArrayList<>();
        for (float x = skyLo; ; x += STEP_PX) {
            float cx = Math.min(x, skyHi);
            if (!MobAiNroService.isInsideNpcSafeZone(md.id, cx)) validXs.add(cx);
            if (cx >= skyHi - 0.1f) break;
        }
        if (validXs.isEmpty()) return;

        float[] sx = new float[skyCount];
        int placed = 0;
        for (int i = 0; i < skyCount; i++) {
            float picked = pickSkyX(md, validXs, sx, placed, skyLo + (skyHi - skyLo) * ((i + 0.5f) / skyCount), minSkyDx, ceilingY, minClr, outdoor);
            if (!Float.isNaN(picked)) sx[placed++] = picked;
        }
        if (placed == 0) return;

        float[] sy = new float[placed];
        if (outdoor) resolveOutdoorSkyAltitudes(md, validXs, sx, sy, placed, ceilingY, minSkyDx);
        else resolveIndoorSkyAltitudes(md, validXs, sx, sy, placed, ceilingY, minSkyDx);
        for (int i = 0; i < placed; i++) out.add(makeSpec(skyMobId, tpl, skyLv, sx[i], sy[i]));
    }

    private static float pickSkyX(DataMain.MapDef md, List<Float> validXs, float[] prevXs, int prevCount, float targetX, float minDx, float ceilingY, float minClr, boolean outdoor) {
        for (int pass = 0; pass < 3; pass++) {
            float reqDx = (pass == 0) ? minDx : (pass == 1 ? minDx * 0.75f : 320f);
            float best = Float.NaN, bestDiff = Float.MAX_VALUE;
            for (float x : validXs) {
                if (!farFromOthers(prevXs, prevCount, -1, x, reqDx)) continue;
                float base = outdoor ? findPlayableFloorForSky(md, x) : findSolidSurfaceInSpan(md, x, 60f);
                if (ceilingY - base < minClr || isInsideSolidBound(md, x, Math.min(ceilingY, base + SKY_ALTITUDE_TARGET_PX))) continue;
                float diff = Math.abs(x - targetX);
                if (diff < bestDiff) { bestDiff = diff; best = x; }
            }
            if (!Float.isNaN(best)) return best;
        }
        return validXs.get(Math.min(validXs.size() - 1, prevCount));
    }

    private static void resolveOutdoorSkyAltitudes(DataMain.MapDef md, List<Float> validXs, float[] sx, float[] sy, int n, float ceilingY, float minDx) {
        float[] base = new float[n];
        for (int i = 0; i < n; i++) base[i] = findPlayableFloorForSky(md, sx[i]);
        float[] sorted = Arrays.copyOf(base, n);
        Arrays.sort(sorted);
        float med = sorted[n / 2];

        for (int i = 0; i < n; i++) {
            if (Math.abs(base[i] - med) <= 180f) continue;
            float bestX = sx[i], bestBase = base[i], bestScore = Math.abs(base[i] - med);
            for (float cx : validXs) {
                if (Math.abs(cx - sx[i]) > 440f || !farFromOthers(sx, n, i, cx, minDx)) continue;
                float nb = findPlayableFloorForSky(md, cx);
                if (ceilingY - nb < SKY_MIN_CLEARANCE_OUTDOOR_PX) continue;
                float sc = Math.abs(nb - med);
                if (sc + 5f < bestScore || (Math.abs(sc - bestScore) <= 5f && Math.abs(cx - sx[i]) < Math.abs(bestX - sx[i]))) { bestScore = sc; bestX = cx; bestBase = nb; }
            }
            sx[i] = bestX; base[i] = bestBase;
        }

        float minS = Float.MAX_VALUE, maxS = -Float.MAX_VALUE;
        for (int i = 0; i < n; i++) { minS = Math.min(minS, base[i]); maxS = Math.max(maxS, base[i]); }
        float uniformY = Math.min(ceilingY, maxS + SKY_ALTITUDE_TARGET_PX);
        boolean uniformOk = (uniformY - minS <= 760f);
        for (int i = 0; uniformOk && i < n; i++) if (uniformY - base[i] < SKY_MIN_CLEARANCE_OUTDOOR_PX || isInsideSolidBound(md, sx[i], uniformY)) uniformOk = false;
        if (uniformOk) { Arrays.fill(sy, uniformY); return; }

        for (int i = 0; i < n; i++) {
            sy[i] = Math.min(ceilingY, base[i] + SKY_ALTITUDE_TARGET_PX);
            if (!isInsideSolidBound(md, sx[i], sy[i])) continue;
            for (float cx : validXs) {
                if (Math.abs(cx - sx[i]) > 240f || !farFromOthers(sx, n, i, cx, minDx)) continue;
                float nb = findPlayableFloorForSky(md, cx), ny = Math.min(ceilingY, nb + SKY_ALTITUDE_TARGET_PX);
                if (ny - nb >= SKY_MIN_CLEARANCE_OUTDOOR_PX && !isInsideSolidBound(md, cx, ny)) { sx[i] = cx; sy[i] = ny; break; }
            }
        }
    }

    private static void resolveIndoorSkyAltitudes(DataMain.MapDef md, List<Float> validXs, float[] sx, float[] sy, int n, float ceilingY, float minDx) {
        float minOverhang = Float.MAX_VALUE;
        for (DataMain.BoundRect b : md.bounds) {
            if (b.oneWay && (b.type == 0 || b.type == 1) && b.w >= 40f) {
                float top = b.cy + b.h * 0.5f;
                if (top > md.pixelH - 420f && top < md.pixelH - 90f && top < minOverhang) minOverhang = top;
            }
        }
        if (minOverhang < Float.MAX_VALUE && md.pixelH <= 1200) {
            float bandY = Math.min(ceilingY, minOverhang - 95f);
            for (int i = 0; i < n; i++) {
                if (bandY - findSolidSurfaceInSpan(md, sx[i], 60f) < SKY_MIN_CLEARANCE_INDOOR_PX) {
                    for (float cx : validXs) {
                        if (Math.abs(cx - sx[i]) <= 220f && farFromOthers(sx, n, i, cx, minDx)
                                && bandY - findSolidSurfaceInSpan(md, cx, 60f) >= SKY_MIN_CLEARANCE_INDOOR_PX) { sx[i] = cx; break; }
                    }
                }
                sy[i] = bandY;
            }
            return;
        }
        for (int i = 0; i < n; i++) {
            float solidY = findSolidSurfaceInSpan(md, sx[i], 60f), overY = findOverhangAbove(md, sx[i], solidY);
            if (overY > 0f) {
                for (float cx : validXs) {
                    if (Math.abs(cx - sx[i]) > 320f || !farFromOthers(sx, n, i, cx, minDx)) continue;
                    float cs = findSolidSurfaceInSpan(md, cx, 60f), ov = findOverhangAbove(md, cx, cs);
                    if (findPlayableFloorForSky(md, cx) <= cs + 10f && (ov <= 0f || ov - cs >= 340f)) { sx[i] = cx; solidY = cs; overY = ov; break; }
                }
            }
            float target = Math.min(ceilingY, findPlayableFloorForSky(md, sx[i]) + SKY_ALTITUDE_TARGET_PX);
            sy[i] = (overY > 0f) ? Math.max(solidY + SKY_MIN_CLEARANCE_INDOOR_PX, Math.min(overY - 95f, solidY + SKY_ALTITUDE_TARGET_PX)) : target;
        }
    }

    public static float findPlayableFloorForSky(DataMain.MapDef md, float x) {
        float best = -1f;
        for (DataMain.BoundRect b : md.bounds) {
            float pad = b.oneWay ? 40f : 60f, minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
            if ((b.type == 0 || b.type == 1) && b.w >= 40f && (b.oneWay || b.h > 5f)) {
                minX = b.cx - b.w * 0.5f; maxX = b.cx + b.w * 0.5f; maxY = b.cy + b.h * 0.5f;
            } else if (b.type == 2 && b.poly != null && b.poly.length >= 4) {
                for (int k = 0; k + 1 < b.poly.length; k += 2) { minX = Math.min(minX, b.cx + b.poly[k]); maxX = Math.max(maxX, b.cx + b.poly[k]); maxY = Math.max(maxY, b.cy + b.poly[k + 1]); }
            } else continue;
            if (maxX - minX >= 40f && maxY > 25f && maxY < md.pixelH - 120f && (!b.oneWay || maxY <= md.pixelH - 420f)
                    && x >= minX - pad && x <= maxX + pad && maxY > best) best = maxY;
        }
        return best > 0f ? best : md.findGroundY(x);
    }

    public static float findSolidSurfaceInSpan(DataMain.MapDef md, float x, float pad) {
        float best = -1f;
        for (DataMain.BoundRect b : md.bounds) {
            if (!b.oneWay && (b.type == 0 || b.type == 1) && b.w >= 40f && b.h > 5f) {
                float top = b.cy + b.h * 0.5f;
                if (x >= b.cx - b.w * 0.5f - pad && x <= b.cx + b.w * 0.5f + pad && top > 25f && top < md.pixelH - 120f && top > best) best = top;
            }
        }
        return best > 0f ? best : md.findGroundY(x);
    }

    private static float findOverhangAbove(DataMain.MapDef md, float x, float floorY) {
        float best = -1f;
        for (DataMain.BoundRect b : md.bounds) {
            if (b.oneWay && (b.type == 0 || b.type == 1) && b.w >= 40f) {
                float top = b.cy + b.h * 0.5f;
                if (x >= b.cx - b.w * 0.5f - 60f && x <= b.cx + b.w * 0.5f + 60f
                        && top > md.pixelH - 420f && top < md.pixelH - 90f && top > floorY + 120f && (best < 0f || top < best)) best = top;
            }
        }
        return best;
    }

    public static boolean isInsideSolidBound(DataMain.MapDef md, float x, float y) {
        for (DataMain.BoundRect b : md.bounds) {
            if (b.oneWay || (b.type != 0 && b.type != 1) || b.w < 20f || b.h < 20f) continue;
            float bt = b.cy + b.h * 0.5f, bb = b.cy - b.h * 0.5f;
            if (bt < md.pixelH - 80f && bt > 25f && x > b.cx - b.w * 0.5f + 2f && x < b.cx + b.w * 0.5f - 2f && y > bb + 2f && y < bt - 2f) return true;
        }
        return false;
    }

    private static Pos findExtraPos(DataMain.MapDef md, List<WorldConfig.MobSpawnSpec> list, int mobId, float sx, float halfBody, float maxDelta, boolean allowReplace) {
        List<WorldConfig.MobSpawnSpec> bestRem = null; Pos bestPos = null;
        for (int step = 0; step * STEP_PX <= maxDelta + 0.1f; step++) {
            for (int d = 0; d < (step == 0 ? 1 : 2); d++) {
                float tx = sx + (d == 0 ? 1f : -1f) * step * STEP_PX;
                if (tx < 180f || tx > md.pixelW - 180f || MobAiNroService.isInsideNpcSafeZone(md.id, tx)) continue;
                float sy = findSolidSurfaceInSpan(md, tx, 0f) + halfBody;
                if (hitsSolidBody(md, tx, sy)) continue;
                if (!allowReplace) {
                    if (minSameElevDx(list, tx, sy) >= MIN_GROUND_SPACING_PX && min2DDist(list, tx, sy) >= MIN_GROUND_2D_SPACING_PX) return new Pos(tx, sy);
                } else {
                    List<WorldConfig.MobSpawnSpec> conflicts = findRemovableConflicts(list, mobId, tx, sy);
                    if (conflicts != null && (bestRem == null || conflicts.size() < bestRem.size())) {
                        bestRem = conflicts; bestPos = new Pos(tx, sy);
                        if (conflicts.size() == 1) { list.removeAll(bestRem); return bestPos; }
                    }
                }
            }
        }
        if (bestPos != null && bestRem != null) list.removeAll(bestRem);
        return bestPos;
    }

    private static List<WorldConfig.MobSpawnSpec> findRemovableConflicts(List<WorldConfig.MobSpawnSpec> list, int newMobId, float x, float y) {
        List<WorldConfig.MobSpawnSpec> conflicts = new ArrayList<>();
        for (WorldConfig.MobSpawnSpec o : list) {
            if ((Math.abs(o.y - y) < SAME_ELEV_DY && Math.abs(o.x - x) < MIN_GROUND_SPACING_PX) || Math.hypot(o.x - x, o.y - y) < MIN_GROUND_2D_SPACING_PX) {
                if (o.mobTemplateId == newMobId || o.mobTemplateId == 20 || o.mobTemplateId == 95) return null;
                conflicts.add(o);
            }
        }
        for (WorldConfig.MobSpawnSpec c : conflicts) {
            int remSame = 0;
            for (WorldConfig.MobSpawnSpec c2 : conflicts) if (c2.mobTemplateId == c.mobTemplateId) remSame++;
            if (countSpecies(list, c.mobTemplateId) - remSame < 2) return null;
        }
        return conflicts;
    }

    private static boolean hitsSolidBody(DataMain.MapDef md, float x, float y) { return isInsideSolidBound(md, x, y) || isInsideSolidBound(md, x - 20f, y) || isInsideSolidBound(md, x + 20f, y); }
    private static int countSpecies(List<WorldConfig.MobSpawnSpec> list, int mobId) { int c = 0; for (WorldConfig.MobSpawnSpec m : list) if (m.mobTemplateId == mobId) c++; return c; }
    private static float minSameElevDx(List<WorldConfig.MobSpawnSpec> list, float x, float y) { float b = Float.MAX_VALUE; for (WorldConfig.MobSpawnSpec o : list) if (Math.abs(o.y - y) < SAME_ELEV_DY) b = Math.min(b, Math.abs(o.x - x)); return b; }
    private static float min2DDist(List<WorldConfig.MobSpawnSpec> list, float x, float y) { float b = Float.MAX_VALUE; for (WorldConfig.MobSpawnSpec o : list) b = Math.min(b, (float) Math.hypot(o.x - x, o.y - y)); return b; }
    private static boolean farFromOthers(float[] xs, int n, int skipIdx, float x, float minDx) { for (int i = 0; i < n; i++) if (i != skipIdx && Math.abs(xs[i] - x) < minDx) return false; return true; }

    private static WorldConfig.MobSpawnSpec makeSpec(int mobId, DataMain.MobTemplateDef tpl, int level, float x, float y) {
        WorldConfig.MobSpawnSpec ms = new WorldConfig.MobSpawnSpec();
        ms.mobTemplateId = mobId; ms.variantId = tpl.defaultVariantId(); ms.x = x; ms.y = y; ms.level = level;
        ms.maxHp = WorldConfig.computeStandardMobHp(mobId, level);
        return ms;
    }
}
