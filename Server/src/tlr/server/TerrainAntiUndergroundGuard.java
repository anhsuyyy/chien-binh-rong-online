package tlr.server;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Geometric anti-underground & floating-platform guard matching Client TerrainFloorGuard (71 maps).
 */
public final class TerrainAntiUndergroundGuard {
    public static final float PLAYER_HALF_H_PX = 68.0f;
    private static final float PLAYER_HALF_W_PX = 30.0f;
    private static final float MOVE_TOLERANCE_PX = 22.0f;
    private static final long RESCUE_BROADCAST_MIN_MS = 250L;
    private static final ConcurrentHashMap<Integer, Long> LAST_RESCUE_MS = new ConcurrentHashMap<>();

    private TerrainAntiUndergroundGuard() {}

    private static boolean isSolidFloorRect(DataMain.BoundRect b, int pixelH) {
        if (b == null || b.oneWay || (b.type != 0 && b.type != 1)) return false;
        if (b.w < 20.0f || b.h <= 5.0f) return false;
        float top = b.cy + b.h * 0.5f;
        return pixelH <= 0 || top < pixelH - 20.0f;
    }

    public static float findBottomFloorTopPx(DataMain.MapDef md, float xPx) {
        if (md == null || md.bounds.isEmpty()) return -1.0f;
        float floorTop = -1.0f;
        for (int i = 0, n = md.bounds.size(); i < n; i++) {
            DataMain.BoundRect b = md.bounds.get(i);
            if (!isSolidFloorRect(b, md.pixelH)) continue;
            float hw = b.w * 0.5f;
            if (xPx < b.cx - hw || xPx > b.cx + hw) continue;
            float hh = b.h * 0.5f;
            if (b.cy - hh <= 40.0f && b.cy + hh > floorTop) floorTop = b.cy + hh;
        }
        if (floorTop > 0.0f) {
            for (int pass = 0; pass < 4; pass++) {
                boolean grew = false;
                for (int i = 0, n = md.bounds.size(); i < n; i++) {
                    DataMain.BoundRect b = md.bounds.get(i);
                    if (!isSolidFloorRect(b, md.pixelH)) continue;
                    float hw = b.w * 0.5f;
                    if (xPx < b.cx - hw || xPx > b.cx + hw) continue;
                    float hh = b.h * 0.5f;
                    if (b.cy - hh <= floorTop + 16.0f && b.cy + hh > floorTop) {
                        floorTop = b.cy + hh;
                        grew = true;
                    }
                }
                if (!grew) break;
            }
        }
        return floorTop > 0.0f ? floorTop : -1.0f;
    }

    public static float findContainingSolidTopPx(DataMain.MapDef md, float xPx, float footYPx, float headYPx) {
        return findContainingSolidTopPx(md, xPx, footYPx, headYPx, 2.0f, 8.0f);
    }

    private static float findContainingSolidTopPx(
        DataMain.MapDef md, float xPx, float footYPx, float headYPx, float topMargin, float botMargin
    ) {
        if (md == null || md.bounds.isEmpty()) return -1.0f;
        float maxTop = -1.0f;
        for (int i = 0, n = md.bounds.size(); i < n; i++) {
            DataMain.BoundRect b = md.bounds.get(i);
            if (!isSolidFloorRect(b, md.pixelH)) continue;
            float hw = b.w * 0.5f;
            if (xPx < b.cx - hw || xPx > b.cx + hw) continue;
            float hh = b.h * 0.5f;
            float bot = b.cy - hh;
            float top = b.cy + hh;
            if (footYPx < top - topMargin && headYPx > bot + botMargin && top > maxTop) maxTop = top;
        }
        return maxTop > 0.0f ? maxTop : -1.0f;
    }

    private static DataMain.BoundRect findNearestSolidPlatform(DataMain.MapDef md, float xPx) {
        DataMain.BoundRect best = null;
        float bestDx = Float.MAX_VALUE;
        for (int i = 0, n = md.bounds.size(); i < n; i++) {
            DataMain.BoundRect b = md.bounds.get(i);
            if (b == null || b.oneWay || (b.type != 0 && b.type != 1) || b.w < 60.0f || b.h <= 5.0f) continue;
            if (md.pixelH > 0 && (b.cy + b.h * 0.5f) >= md.pixelH - 20.0f) continue;
            float hw = b.w * 0.5f;
            float left = b.cx - hw, right = b.cx + hw;
            float dx = (xPx < left) ? (left - xPx) : ((xPx > right) ? (xPx - right) : 0.0f);
            if (best == null || dx < bestDx - 1.0f || (Math.abs(dx - bestDx) <= 1.0f && b.w > best.w)) {
                best = b;
                bestDx = dx;
            }
        }
        return best;
    }

    private static boolean rescueOntoNearestPlatform(DataMain.MapDef md, float curX, float[] outXY) {
        DataMain.BoundRect plat = findNearestSolidPlatform(md, curX);
        if (plat == null) return false;
        float minX = (plat.cx - plat.w * 0.5f) + PLAYER_HALF_W_PX + 25.0f;
        float maxX = (plat.cx + plat.w * 0.5f) - PLAYER_HALF_W_PX - 25.0f;
        float safeX = (minX <= maxX) ? Math.max(minX, Math.min(maxX, curX)) : plat.cx;
        float safeY = (plat.cy + plat.h * 0.5f) + PLAYER_HALF_H_PX + 2.0f;
        float extraTop = findContainingSolidTopPx(md, safeX, safeY - PLAYER_HALF_H_PX, safeY + PLAYER_HALF_H_PX);
        if (extraTop > 0.0f) safeY = Math.max(safeY, extraTop + PLAYER_HALF_H_PX + 2.0f);
        outXY[0] = safeX;
        outXY[1] = safeY;
        return true;
    }

    public static boolean sanitizePlayerPosition(DataMain.MapDef md, float px, float py, float[] outXY) {
        if (md == null || outXY == null || outXY.length < 2 || !Float.isFinite(px) || !Float.isFinite(py)) return false;
        float safeX = (md.pixelW > 80) ? Math.max(40.0f, Math.min(md.pixelW - 40.0f, px)) : px;
        float safeY = py;
        boolean corrected = false;

        float floorTop = findBottomFloorTopPx(md, safeX);
        if (floorTop > 0.0f && (safeY - PLAYER_HALF_H_PX) < floorTop - MOVE_TOLERANCE_PX) {
            safeY = floorTop + PLAYER_HALF_H_PX + 2.0f;
            corrected = true;
        }
        float footY = safeY - PLAYER_HALF_H_PX;
        float solidTop = findContainingSolidTopPx(md, safeX, footY, safeY + PLAYER_HALF_H_PX, MOVE_TOLERANCE_PX, 16.0f);
        if (solidTop > 0.0f && footY < solidTop - MOVE_TOLERANCE_PX) {
            safeY = Math.max(safeY, solidTop + PLAYER_HALF_H_PX + 2.0f);
            corrected = true;
        }
        if (floorTop <= 0.0f && py < 40.0f) {
            outXY[0] = safeX;
            outXY[1] = safeY;
            if (rescueOntoNearestPlatform(md, safeX, outXY)) return true;
        }
        if (safeY < 20.0f) {
            safeY = md.findGroundY(safeX) + PLAYER_HALF_H_PX + 2.0f;
            corrected = true;
        }
        outXY[0] = safeX;
        outXY[1] = safeY;
        return corrected;
    }

    public static void sanitizeTeleportPosition(DataMain.MapDef md, float tx, float ty, float[] outXY) {
        if (outXY == null || outXY.length < 2) return;
        if (md == null || !Float.isFinite(tx) || !Float.isFinite(ty)) {
            float safeX = (md != null && md.pixelW > 0) ? md.pixelW * 0.5f : (Float.isFinite(tx) ? tx : 200.0f);
            float floorTop = (md != null) ? findBottomFloorTopPx(md, safeX) : -1.0f;
            float safeY = (floorTop > 0.0f) ? (floorTop + PLAYER_HALF_H_PX + 2.0f)
                    : ((md != null) ? (md.findGroundY(safeX) + PLAYER_HALF_H_PX + 2.0f) : (Float.isFinite(ty) ? ty : 200.0f));
            outXY[0] = safeX;
            outXY[1] = safeY;
            return;
        }
        float safeX = (md.pixelW > 84) ? Math.max(42.0f, Math.min(md.pixelW - 42.0f, tx)) : tx;
        float safeY = (md.pixelH > 160) ? Math.min(md.pixelH - PLAYER_HALF_H_PX - 12.0f, ty) : ty;

        float floorTop = findBottomFloorTopPx(md, safeX);
        if (floorTop > 0.0f) safeY = Math.max(safeY, floorTop + PLAYER_HALF_H_PX + 2.0f);
        float solidTop = findContainingSolidTopPx(md, safeX, safeY - PLAYER_HALF_H_PX, safeY + PLAYER_HALF_H_PX);
        if (solidTop > 0.0f) safeY = Math.max(safeY, solidTop + PLAYER_HALF_H_PX + 2.0f);

        outXY[0] = safeX;
        outXY[1] = safeY;
        if (floorTop <= 0.0f && (safeY - PLAYER_HALF_H_PX) <= 28.0f) rescueOntoNearestPlatform(md, safeX, outXY);
        if (outXY[1] < 20.0f) outXY[1] = md.findGroundY(outXY[0]) + PLAYER_HALF_H_PX + 2.0f;
    }

    public static boolean allowRescueBroadcast(int playerId, long nowMs) {
        Long prev = LAST_RESCUE_MS.get(playerId);
        if (prev != null && nowMs >= prev && (nowMs - prev) < RESCUE_BROADCAST_MIN_MS) return false;
        if (LAST_RESCUE_MS.size() >= 4096 && prev == null) {
            LAST_RESCUE_MS.values().removeIf(ts -> ts == null || nowMs < ts || (nowMs - ts) > 60_000L);
            if (LAST_RESCUE_MS.size() >= 4096) LAST_RESCUE_MS.clear();
        }
        LAST_RESCUE_MS.put(playerId, nowMs);
        return true;
    }

    public static void onPlayerRemoved(int playerId) {
        LAST_RESCUE_MS.remove(playerId);
    }
}
