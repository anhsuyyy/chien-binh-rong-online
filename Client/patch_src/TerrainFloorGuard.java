import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Array;

/**
 * Pure geometric floor & solid-platform guard across all 71 maps (zero-GC 60 FPS).
 * Prevents falling underground or teleporting inside solid platforms (e.g. Karin Tower, Doanh Trai).
 */
public final class TerrainFloorGuard {
    private static final float DEF_HALF_W_M = 0.30f;
    private static final float DEF_HALF_H_M = 0.675f;
    private static final Vector2 TMP_RESCUE = new Vector2();

    private TerrainFloorGuard() {}

    private static float scalePxPerM() {
        return (xk.f > 0.0f) ? xk.f : 100.0f;
    }

    private static float getMapWidthPx(aar map) {
        if (map == null) return 0.0f;
        if (map.m > 0) return (float) map.m;
        return (map.i != null) ? (float) (map.i.c * map.i.e) : 0.0f;
    }

    private static float getMapHeightPx(aar map) {
        if (map == null) return 0.0f;
        if (map.n > 0) return (float) map.n;
        return (map.i != null) ? (float) (map.i.d * map.i.f) : 0.0f;
    }

    private static boolean isSolidRect(ahg b, float mapHPx) {
        if (b == null || b.f || b.d < 20.0f || b.e <= 5.0f) return false;
        float topPx = b.c + b.e * 0.5f;
        return mapHPx <= 0.0f || topPx < mapHPx - 20.0f;
    }

    private static float halfW(abh pl) {
        Rectangle r = (pl != null) ? pl.g() : null;
        return (r != null && r.width > 0.05f) ? (r.width * 0.5f) : DEF_HALF_W_M;
    }

    private static float halfH(abh pl) {
        Rectangle r = (pl != null) ? pl.g() : null;
        return (r != null && r.height > 0.1f) ? (r.height * 0.5f) : DEF_HALF_H_M;
    }

    public static float getBottomFloorTopM(aar map, float xM) {
        if (map == null || map.i == null || map.i.h == null) return -1.0f;
        float scale = scalePxPerM();
        float xPx = xM * scale;
        float mapHPx = getMapHeightPx(map);
        Array<ahg> bounds = map.i.h;
        float floorTopPx = -1.0f;

        for (int i = 0, n = bounds.size; i < n; i++) {
            ahg b = bounds.get(i);
            if (!isSolidRect(b, mapHPx)) continue;
            float hw = b.d * 0.5f;
            if (xPx < b.b - hw || xPx > b.b + hw) continue;
            float hh = b.e * 0.5f;
            float botPx = b.c - hh;
            float topPx = b.c + hh;
            if (botPx <= 40.0f && topPx > floorTopPx) floorTopPx = topPx;
        }
        if (floorTopPx > 0.0f) {
            for (int pass = 0; pass < 4; pass++) {
                boolean grew = false;
                for (int i = 0, n = bounds.size; i < n; i++) {
                    ahg b = bounds.get(i);
                    if (!isSolidRect(b, mapHPx)) continue;
                    float hw = b.d * 0.5f;
                    if (xPx < b.b - hw || xPx > b.b + hw) continue;
                    float hh = b.e * 0.5f;
                    float botPx = b.c - hh;
                    float topPx = b.c + hh;
                    if (botPx <= floorTopPx + 16.0f && topPx > floorTopPx) {
                        floorTopPx = topPx;
                        grew = true;
                    }
                }
                if (!grew) break;
            }
        }
        return floorTopPx > 0.0f ? floorTopPx / scale : -1.0f;
    }

    public static float getContainingSolidTopM(aar map, float xM, float footYM, float headYM) {
        if (map == null || map.i == null || map.i.h == null) return -1.0f;
        float scale = scalePxPerM();
        float xPx = xM * scale;
        float footYPx = footYM * scale;
        float headYPx = headYM * scale;
        float mapHPx = getMapHeightPx(map);
        Array<ahg> bounds = map.i.h;
        float maxTopPx = -1.0f;

        for (int i = 0, n = bounds.size; i < n; i++) {
            ahg b = bounds.get(i);
            if (!isSolidRect(b, mapHPx)) continue;
            float hw = b.d * 0.5f;
            if (xPx < b.b - hw || xPx > b.b + hw) continue;
            float hh = b.e * 0.5f;
            float botPx = b.c - hh;
            float topPx = b.c + hh;
            if (footYPx < topPx - 2.0f && headYPx > botPx + 4.0f && topPx > maxTopPx) {
                maxTopPx = topPx;
            }
        }
        return maxTopPx > 0.0f ? maxTopPx / scale : -1.0f;
    }

    private static ahg findRescuePlatform(aar map, float xPx) {
        if (map == null || map.i == null || map.i.h == null) return null;
        float mapHPx = getMapHeightPx(map);
        Array<ahg> bounds = map.i.h;
        ahg best = null;
        float bestDx = Float.MAX_VALUE;
        for (int i = 0, n = bounds.size; i < n; i++) {
            ahg b = bounds.get(i);
            if (b == null || b.f || b.d < 60.0f || b.e <= 5.0f) continue;
            float topPx = b.c + b.e * 0.5f;
            if (mapHPx > 0.0f && topPx >= mapHPx - 20.0f) continue;
            float hw = b.d * 0.5f;
            float leftPx = b.b - hw;
            float rightPx = b.b + hw;
            float dx = (xPx < leftPx) ? (leftPx - xPx) : ((xPx > rightPx) ? (xPx - rightPx) : 0.0f);
            if (best == null || dx < bestDx - 1.0f || (Math.abs(dx - bestDx) <= 1.0f && b.d > best.d)) {
                best = b;
                bestDx = dx;
            }
        }
        return best;
    }

    private static void placeOnPlatform(ahg plat, float scale, float hw, float hh, float curX, aar map, Vector2 out) {
        float platLeftM = (plat.b - plat.d * 0.5f) / scale;
        float platRightM = (plat.b + plat.d * 0.5f) / scale;
        float platTopM = (plat.c + plat.e * 0.5f) / scale;
        float minX = platLeftM + hw + 0.25f;
        float maxX = platRightM - hw - 0.25f;
        float safeX = (minX <= maxX) ? Math.max(minX, Math.min(maxX, curX)) : (plat.b / scale);
        float safeY = platTopM + hh + 0.02f;
        float extraTop = getContainingSolidTopM(map, safeX, safeY - hh, safeY + hh);
        if (extraTop > 0.0f) safeY = Math.max(safeY, extraTop + hh + 0.02f);
        out.set(safeX, safeY);
    }

    public static void clampTeleportTarget(abh pl, aar map, Vector2 outTarget) {
        if (outTarget == null) return;
        float scale = scalePxPerM();
        float hw = halfW(pl);
        float hh = halfH(pl);
        float mapW = getMapWidthPx(map) / scale;
        float mapH = getMapHeightPx(map) / scale;

        if (mapW > (hw * 2.0f + 0.24f)) {
            float minX = hw + 0.12f;
            outTarget.x = Math.max(minX, Math.min(Math.max(minX, mapW - hw - 0.12f), outTarget.x));
        }
        if (mapH > (hh * 2.0f + 0.24f)) {
            outTarget.y = Math.min(Math.max(hh + 0.12f, mapH - hh - 0.12f), outTarget.y);
        }

        float floorTop = getBottomFloorTopM(map, outTarget.x);
        if (floorTop > 0.0f) outTarget.y = Math.max(outTarget.y, floorTop + hh + 0.02f);

        float solidTop = getContainingSolidTopM(map, outTarget.x, outTarget.y - hh, outTarget.y + hh);
        if (solidTop > 0.0f) outTarget.y = Math.max(outTarget.y, solidTop + hh + 0.02f);

        if (floorTop <= 0.0f && (outTarget.y - hh) <= 0.28f) {
            ahg plat = findRescuePlatform(map, outTarget.x * scale);
            if (plat != null) placeOnPlatform(plat, scale, hw, hh, outTarget.x, map, outTarget);
        }
    }

    public static boolean enforceLocalPlayerAboveGround(abh pl, aar map) {
        if (pl == null || pl.k() == null || map == null || map.i == null || map.i.h == null) return false;
        if (!map.s || map.t) return false;
        Vector2 pos = pl.k().getPosition();
        Vector2 vel = pl.k().getLinearVelocity();
        float hw = halfW(pl);
        float hh = halfH(pl);
        float footY = pos.y - hh;
        float safeX = pos.x;
        float safeY = pos.y;
        boolean lifted = false;
        boolean voidRescued = false;

        float floorTop = getBottomFloorTopM(map, pos.x);
        if (floorTop > 0.0f && footY < floorTop - 0.02f) {
            safeY = floorTop + hh + 0.02f;
            lifted = true;
        }
        float curFoot = lifted ? (safeY - hh) : footY;
        float solidTop = getContainingSolidTopM(map, pos.x, curFoot, curFoot + hh * 2.0f);
        if (solidTop > 0.0f && curFoot < solidTop - 0.02f) {
            float candY = solidTop + hh + 0.02f;
            if (!lifted || candY > safeY) {
                safeY = candY;
                lifted = true;
            }
        }
        if (floorTop <= 0.0f && footY < 0.25f) {
            float scale = scalePxPerM();
            ahg plat = findRescuePlatform(map, pos.x * scale);
            if (plat != null) {
                placeOnPlatform(plat, scale, hw, hh, pos.x, map, TMP_RESCUE);
                safeX = TMP_RESCUE.x;
                safeY = TMP_RESCUE.y;
                lifted = true;
                voidRescued = true;
            }
        }
        if (!lifted) return false;
        pl.a(safeX, safeY, 0.0f);
        if (vel.y < 0.0f) pl.k().setLinearVelocity(vel.x, 0.0f);
        if (voidRescued && pl.x) pl.c(false);
        if (!pl.x) pl.b(false);
        return true;
    }
}
