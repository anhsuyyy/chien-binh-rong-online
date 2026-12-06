import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.physics.box2d.Fixture;
import com.badlogic.gdx.physics.box2d.RayCastCallback;

/**
 * Patched MoveThenAttackMob (yk in tlr103):
 *  - Uses true horizontal skill radius (au.b * 0.93 / xk.f) instead of broken vanilla sqrt(b^2 + c^2).
 *  - Fixes cliff / upper-ledge stall when a mob or Boss is directly below the player's feet:
 *      + If standing on a oneWay platform (xr.b), drops straight down via me.ad().m().
 *      + If standing on a solid cliff (xr.a), scans horizontally past the cliff edge where solid ground drops away,
 *        walks/flies off the cliff edge, descends to the target's floor, and attacks!
 */
public class yk extends ym {
    private static final Vector2 RAY_START = new Vector2();
    private static final Vector2 RAY_END = new Vector2();

    private aat a;
    private float b;

    public yk(aat mob, float rangeMeters) {
        this.a = mob;
        this.b = rangeMeters;
    }

    public static float computeEffectiveCastRangeMeters(abh me) {
        if (me == null || me.u == null || me.u.a == null || me.u.a.au == null || me.u.a.at == null) {
            return 1.15f;
        }
        aje sk = me.u.a;
        int sid = sk.at.a;
        float rawPx = sk.au.b;
        if (sid == 1 || sid == 38 || sid == 39 || sid == 40 || sid == 44 || sk.at.c == 1) {
            float meleePx = rawPx > 0.0f ? rawPx * 0.92f : 112.0f;
            float clampedPx = Math.max(100.0f, Math.min(135.0f, meleePx));
            return clampedPx / xk.f;
        }
        if (sid == 41 || sid == 27) {
            float telePx = rawPx > 0.0f ? rawPx * 0.96f : 440.0f;
            return Math.max(320.0f, Math.min(600.0f, telePx)) / xk.f;
        }
        float rangedPx = rawPx > 0.0f ? rawPx * 0.93f : 310.0f;
        float clampedRangedPx = Math.max(135.0f, Math.min(1100.0f, rangedPx));
        return clampedRangedPx / xk.f;
    }

    private static float querySolidTopBelow(abh me, float wx, float maxTopY) {
        if (me == null || me.l() == null || me.l().f() == null) return -9999.0f;
        final float[] top = new float[]{-9999.0f};
        RAY_START.set(wx, maxTopY + 0.15f);
        RAY_END.set(wx, -2.0f);
        me.l().f().rayCast(new RayCastCallback() {
            @Override
            public float reportRayFixture(Fixture fixture, Vector2 point, Vector2 normal, float fraction) {
                if (fixture.getUserData() == xr.a && (normal == null || normal.y > 0.5f) && point.y <= maxTopY) {
                    if (point.y > top[0]) {
                        top[0] = point.y;
                    }
                }
                return 1.0f;
            }
        }, RAY_START, RAY_END);
        return top[0];
    }

    private static boolean hasOneWayRightUnderFeet(abh me, float wx, float footY) {
        if (me == null || me.l() == null || me.l().f() == null) return false;
        final boolean[] found = new boolean[]{false};
        RAY_START.set(wx, footY + 0.20f);
        RAY_END.set(wx, footY - 0.32f);
        me.l().f().rayCast(new RayCastCallback() {
            @Override
            public float reportRayFixture(Fixture fixture, Vector2 point, Vector2 normal, float fraction) {
                if (fixture.getUserData() == xr.b) {
                    found[0] = true;
                    return 0.0f;
                }
                return 1.0f;
            }
        }, RAY_START, RAY_END);
        return found[0];
    }

    /**
     * Shared smart approach helper for both Mobs (yk) and Bosses/Players (MoveThenAttackAbh).
     * Never gets stuck on upper one-way platforms OR solid rocky cliffs above a target!
     */
    public static void navigateToCombatTarget(
        abh me, float targetX, float targetHalfW, float targetFootY, float effRange
    ) {
        float meX = me.e().x;
        float meHalfH = me.g().height * 0.5f;
        float meFootY = me.e().y - meHalfH;
        float destY = targetFootY + meHalfH;

        float prefSide = (targetX < meX) ? 1.0f : -1.0f;
        float standOffset = Math.min(targetHalfW * 0.84f, Math.max(0.32f, effRange * 0.62f));
        float candX1 = targetX + standOffset * prefSide;
        float candX2 = targetX - standOffset * prefSide;

        // Pick the side around targetX that is NOT elevated up on top of a solid cliff overhang!
        float solid1 = querySolidTopBelow(me, candX1, meFootY + 1.5f);
        float solid2 = querySolidTopBelow(me, candX2, meFootY + 1.5f);
        float destX = candX1;
        if (solid1 > targetFootY + 0.45f && solid2 <= targetFootY + 0.45f) {
            destX = candX2;
        }

        // Check if we are currently standing on a higher ledge/cliff ABOVE the target (> 55px higher)!
        if (meFootY - targetFootY > 0.55f) {
            float solidUnderMe = querySolidTopBelow(me, meX, meFootY + 0.25f);
            boolean onSolidCliff = (solidUnderMe > -9000.0f && (meFootY - solidUnderMe) <= 0.38f && solidUnderMe > targetFootY + 0.45f);
            if (!onSolidCliff && hasOneWayRightUnderFeet(me, meX, meFootY)) {
                // One-way platform (xr.b): drop straight through!
                me.ad().m();
                me.ad().a(destX, destY, false);
                return;
            }
            if (onSolidCliff) {
                // Solid rocky cliff (xr.a): scan left & right to find the nearest cliff lip past the overhang!
                float mapW = 60.0f;
                if (me.b instanceof ajx && ((ajx) me.b).h() != null) {
                    mapW = ((float) ((ajx) me.b).h().m) / xk.f;
                }
                float bestClearX = Float.NaN;
                float bestScore = Float.MAX_VALUE;
                float[] steps = new float[]{0.45f, 0.85f, 1.30f, 1.85f, 2.50f, 3.30f, 4.30f, 5.60f, 7.20f};
                for (int i = 0; i < steps.length; i++) {
                    float d = steps[i];
                    for (int dir = -1; dir <= 1; dir += 2) {
                        float probeX = meX + dir * d;
                        if (probeX < 0.45f || probeX > mapW - 0.45f) continue;
                        float topAtProbe = querySolidTopBelow(me, probeX, meFootY + 0.25f);
                        if (topAtProbe < solidUnderMe - 0.50f) {
                            float score = d + Math.abs(probeX - targetX) * 0.35f;
                            if (score < bestScore) {
                                bestScore = score;
                                bestClearX = probeX;
                            }
                        }
                    }
                    if (!Float.isNaN(bestClearX)) break;
                }
                if (!Float.isNaN(bestClearX)) {
                    if (!me.x) {
                        me.c(true);
                    }
                    me.ad().a(bestClearX, destY, false);
                    return;
                }
            }
        }

        me.ad().a(destX, destY, false);
    }

    @Override
    public boolean a() {
        abh me = abh.aa();
        if (me == null || this.a == null || this.a.q() || this.a.j()) {
            return true;
        }
        abj atk = me.b(abj.class);
        if (atk == null || !atk.m()) {
            return true;
        }
        float effRange = computeEffectiveCastRangeMeters(me);
        float maxDy = Math.max(1.05f, effRange * 0.75f);
        if (me.d(this.a) > effRange || me.e(this.a) > maxDy) {
            float targetFootY = this.a.e().y - this.a.g().height * 0.5f;
            navigateToCombatTarget(me, this.a.e().x, this.a.g().width * 0.5f, targetFootY, effRange);
            return false;
        }
        me.ad().a(-1.0f, -1.0f, false);
        if (me.k() != null) {
            me.k().setLinearVelocity(0.0f, me.k().getLinearVelocity().y);
        }
        me.i = this.a.e().x < me.e().x;
        aje sk = me.u.a;
        if (!sk.a()) {
            return false;
        }
        if (!me.u.c()) {
            return true;
        }
        adz.a().a(sk.at.c, sk.at.a, 0, this.a.a);
        return true;
    }

    @Override
    public void b() {
        this.a = null;
    }
}
