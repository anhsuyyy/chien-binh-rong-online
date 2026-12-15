import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.physics.box2d.Fixture;
import com.badlogic.gdx.physics.box2d.RayCastCallback;

/**
 * Patched MoveThenAttackMob (yk in tlr103):
 *  - Splits cast range into true horizontal (computeEffectiveCastRangeX) and vertical (computeEffectiveCastRangeY).
 *  - Nudges once out of sprite overlap on open terrain without infinite oscillation.
 *  - Cancels manual chase cleanly if stuck >= 2.5s without progress.
 */
public class yk extends ym {
    private static final Vector2 RAY_START = new Vector2();
    private static final Vector2 RAY_END = new Vector2();
    private static final float[] CLIFF_STEPS = new float[]{0.45f, 0.85f, 1.30f, 1.85f, 2.50f, 3.30f, 4.30f, 5.60f, 7.20f};

    private static volatile yk activeTask;
    private static float rayTopResult = -9999.0f;
    private static float rayMaxTopY = 0.0f;
    private static boolean rayFoundResult = false;
    private static float rayBottomLimitY = 0.0f;

    private static final RayCastCallback CB_SOLID_TOP = new RayCastCallback() {
        @Override
        public float reportRayFixture(Fixture fixture, Vector2 point, Vector2 normal, float fraction) {
            if (fixture.getUserData() == xr.a && (normal == null || normal.y > 0.5f) && point.y <= rayMaxTopY) {
                if (point.y > rayTopResult) rayTopResult = point.y;
            }
            return 1.0f;
        }
    };

    private static final RayCastCallback CB_ONE_WAY = new RayCastCallback() {
        @Override
        public float reportRayFixture(Fixture fixture, Vector2 point, Vector2 normal, float fraction) {
            if (fixture.getUserData() == xr.b) {
                rayFoundResult = true;
                return 0.0f;
            }
            return 1.0f;
        }
    };

    private static final RayCastCallback CB_ANY_GROUND = new RayCastCallback() {
        @Override
        public float reportRayFixture(Fixture fixture, Vector2 point, Vector2 normal, float fraction) {
            Object ud = fixture.getUserData();
            if ((ud == xr.a || ud == xr.b) && (normal == null || normal.y > 0.5f)
                    && point.y <= rayMaxTopY && point.y >= rayBottomLimitY) {
                rayFoundResult = true;
                return 0.0f;
            }
            return 1.0f;
        }
    };

    private static final RayCastCallback CB_SOLID_WALL = new RayCastCallback() {
        @Override
        public float reportRayFixture(Fixture fixture, Vector2 point, Vector2 normal, float fraction) {
            Object ud = fixture.getUserData();
            if (ud == xr.a || ud == xr.c) {
                rayFoundResult = true;
                return 0.0f;
            }
            return 1.0f;
        }
    };

    private aat a;
    private float b;
    private float lastProgressX;
    private float lastProgressY;
    private long lastProgressMs = 0L;
    private boolean edgeAdjusted = false;
    private long nudgeUntilMs = 0L;

    public yk(aat mob, float rangeMeters) {
        this.a = mob;
        this.b = rangeMeters;
        activeTask = this;
    }

    public static boolean isTrackingTarget(aat candidate) {
        yk t = activeTask;
        return t != null && candidate != null && t.a == candidate && !candidate.q() && candidate.f();
    }

    public static float computeEffectiveCastRangeMeters(abh me) {
        return computeEffectiveCastRangeX(me);
    }

    public static float computeEffectiveCastRangeX(abh me) {
        if (me == null || me.u == null || me.u.a == null || me.u.a.au == null || me.u.a.at == null) {
            return 1.15f;
        }
        aje sk = me.u.a;
        int sid = sk.at.a;
        float rawPx = sk.au.b;
        if (sid == 1 || sid == 38 || sid == 39 || sid == 40 || sid == 44 || sk.at.c == 1) {
            float meleePx = rawPx > 0.0f ? rawPx * 0.92f : 112.0f;
            return Math.max(100.0f, Math.min(135.0f, meleePx)) / xk.f;
        }
        if (sid == 41 || sid == 27) {
            float telePx = rawPx > 0.0f ? rawPx * 0.96f : 1056.0f;
            return Math.max(320.0f, Math.min(1100.0f, telePx)) / xk.f;
        }
        float rangedPx = rawPx > 0.0f ? rawPx * 0.93f : 310.0f;
        return Math.max(135.0f, Math.min(1100.0f, rangedPx)) / xk.f;
    }

    public static float computeEffectiveCastRangeY(abh me) {
        float effX = computeEffectiveCastRangeX(me);
        if (me == null || me.u == null || me.u.a == null || me.u.a.au == null || me.u.a.at == null) {
            return Math.max(1.05f, effX * 0.72f);
        }
        aje sk = me.u.a;
        int sid = sk.at.a;
        float rawPy = sk.au.c;
        if (sid == 1 || sid == 38 || sid == 39 || sid == 40 || sid == 44 || sk.at.c == 1) {
            float meleePy = rawPy > 0.0f ? rawPy * 0.92f : Math.max(105.0f, effX * xk.f * 0.72f);
            return Math.max(95.0f, Math.min(155.0f, meleePy)) / xk.f;
        }
        if (sid == 41 || sid == 27) {
            float telePy = rawPy > 0.0f ? rawPy * 0.92f : 598.0f;
            return Math.max(120.0f, Math.min(650.0f, telePy)) / xk.f;
        }
        float rangedMeters = rawPy > 0.0f ? (rawPy * 0.93f / xk.f) : Math.max(1.05f, effX * 0.72f);
        float serverSafeMax = Math.min(7.80f, Math.max(2.10f, effX * 0.78f + 0.50f));
        return Math.max(1.05f, Math.min(serverSafeMax, rangedMeters));
    }

    private static float querySolidTopBelow(abh me, float wx, float maxTopY) {
        if (me == null || me.l() == null || me.l().f() == null) return -9999.0f;
        rayTopResult = -9999.0f;
        rayMaxTopY = maxTopY;
        RAY_START.set(wx, maxTopY + 0.15f);
        RAY_END.set(wx, -2.0f);
        me.l().f().rayCast(CB_SOLID_TOP, RAY_START, RAY_END);
        return rayTopResult;
    }

    private static boolean hasOneWayRightUnderFeet(abh me, float wx, float footY) {
        if (me == null || me.l() == null || me.l().f() == null) return false;
        rayFoundResult = false;
        RAY_START.set(wx, footY + 0.20f);
        RAY_END.set(wx, footY - 0.32f);
        me.l().f().rayCast(CB_ONE_WAY, RAY_START, RAY_END);
        return rayFoundResult;
    }

    private static boolean isOpenForNudge(abh me, float targetX, float mapW) {
        if (targetX < 0.55f || targetX > mapW - 0.55f || me.l() == null || me.l().f() == null) {
            return false;
        }
        float curX = me.e().x;
        float curY = me.e().y;
        float footY = curY - me.g().height * 0.5f;
        if (Math.abs(targetX - curX) > 0.04f) {
            rayFoundResult = false;
            RAY_START.set(curX, curY);
            RAY_END.set(targetX + (targetX > curX ? 0.18f : -0.18f), curY);
            me.l().f().rayCast(CB_SOLID_WALL, RAY_START, RAY_END);
            if (rayFoundResult) return false;
        }
        if (me.x) return true;
        rayFoundResult = false;
        rayMaxTopY = footY + 0.20f;
        rayBottomLimitY = footY - 0.55f;
        RAY_START.set(targetX, footY + 0.25f);
        RAY_END.set(targetX, footY - 0.60f);
        me.l().f().rayCast(CB_ANY_GROUND, RAY_START, RAY_END);
        return rayFoundResult;
    }

    public static float resolveOverlapNudgeX(abh me, xy target, float effRangeX) {
        if (me == null || target == null || V2SkillEngine.isHoldingTroi(me) || me.ad() == null) {
            return Float.NaN;
        }
        float minStand = (effRangeX > 1.80f) ? 0.52f : 0.20f;
        if (me.d(target) >= minStand) {
            return Float.NaN;
        }
        float dx = me.e().x - target.e().x;
        float stepDir = (Math.abs(dx) >= 0.01f) ? (dx > 0.0f ? 1.0f : -1.0f) : (me.i ? 1.0f : -1.0f);
        float mapW = 60.0f;
        if (me.b instanceof ajx && ((ajx) me.b).h() != null) {
            mapW = ((float) ((ajx) me.b).h().m) / xk.f;
        }
        float offset = minStand + 0.14f;
        float cand1 = target.e().x + stepDir * offset;
        if (isOpenForNudge(me, cand1, mapW)) return cand1;
        float cand2 = target.e().x - stepDir * offset;
        if (isOpenForNudge(me, cand2, mapW)) return cand2;
        return Float.NaN;
    }

    private static float clampCombatDestY(aar mapComp, float chosenX, float destY, float meHalfH) {
        float floorTop = TerrainFloorGuard.getBottomFloorTopM(mapComp, chosenX);
        return (floorTop > 0.0f) ? Math.max(destY, floorTop + meHalfH + 0.02f) : destY;
    }

    public static void navigateToCombatTarget(
        abh me, float targetX, float targetHalfW, float targetFootY, float effRange
    ) {
        float meX = me.e().x;
        float meHalfH = me.g().height * 0.5f;
        float meFootY = me.e().y - meHalfH;
        float destY = targetFootY + meHalfH;
        aar mapComp = (me.b instanceof ajx) ? ((ajx) me.b).h() : null;

        float prefSide = (targetX < meX) ? 1.0f : -1.0f;
        float minStand = (effRange > 1.80f) ? 0.52f : 0.22f;
        float standOffset = Math.max(minStand, Math.min(Math.max(minStand, targetHalfW * 0.84f), Math.max(0.32f, effRange * 0.62f)));
        float candX1 = targetX + standOffset * prefSide;
        float candX2 = targetX - standOffset * prefSide;
        if (me.b instanceof ajx && ((ajx) me.b).h() != null && ((ajx) me.b).h().m > 0) {
            float mapW = ((float) ((ajx) me.b).h().m) / xk.f;
            if (mapW > 0.90f) {
                candX1 = Math.max(0.45f, Math.min(mapW - 0.45f, candX1));
                candX2 = Math.max(0.45f, Math.min(mapW - 0.45f, candX2));
            }
        }

        float solid1 = querySolidTopBelow(me, candX1, meFootY + 1.5f);
        float solid2 = querySolidTopBelow(me, candX2, meFootY + 1.5f);
        float destX = candX1;
        if (solid1 > targetFootY + 0.45f && solid2 <= targetFootY + 0.45f) {
            destX = candX2;
        }

        if (meFootY - targetFootY > 0.55f) {
            float solidUnderMe = querySolidTopBelow(me, meX, meFootY + 0.25f);
            boolean onSolidCliff = (solidUnderMe > -9000.0f && (meFootY - solidUnderMe) <= 0.38f && solidUnderMe > targetFootY + 0.45f);
            if (!onSolidCliff && hasOneWayRightUnderFeet(me, meX, meFootY)) {
                me.ad().m();
                me.ad().a(destX, clampCombatDestY(mapComp, destX, destY, meHalfH), false);
                return;
            }
            if (onSolidCliff) {
                float mapW = 60.0f;
                if (me.b instanceof ajx && ((ajx) me.b).h() != null) {
                    mapW = ((float) ((ajx) me.b).h().m) / xk.f;
                }
                float bestClearX = Float.NaN;
                float bestScore = Float.MAX_VALUE;
                for (int i = 0; i < CLIFF_STEPS.length; i++) {
                    float d = CLIFF_STEPS[i];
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
                    if (!me.x && abx.canLocalPlayerFly(me)) me.c(true);
                    me.ad().a(bestClearX, clampCombatDestY(mapComp, bestClearX, destY, meHalfH), false);
                    return;
                }
            }
        }
        me.ad().a(destX, clampCombatDestY(mapComp, destX, destY, meHalfH), false);
    }

    @Override
    public boolean a() {
        abh me = abh.aa();
        if (me == null || me.q() || me.u == null || this.a == null || !this.a.f() || this.a.q() || this.a.j()
                || V2SkillEngine.isPlayerStunned(me) || V2SkillEngine.isChargingBigSkillPose(me)) {
            if (me != null && me.ad() != null && (V2SkillEngine.isPlayerStunned(me) || V2SkillEngine.isChargingBigSkillPose(me))) {
                me.ad().a(-1.0f, -1.0f, false);
            }
            return true;
        }
        abj atk = me.b(abj.class);
        if (atk == null || !atk.m()) {
            return true;
        }
        float effRangeX = computeEffectiveCastRangeX(me);
        float effRangeY = computeEffectiveCastRangeY(me);
        long now = System.currentTimeMillis();
        if (me.d(this.a) > effRangeX || me.e(this.a) > effRangeY) {
            this.nudgeUntilMs = 0L;
            if (this.lastProgressMs == 0L) {
                this.lastProgressX = me.e().x;
                this.lastProgressY = me.e().y;
                this.lastProgressMs = now;
            } else if (Math.abs(me.e().x - this.lastProgressX) >= 0.08f || Math.abs(me.e().y - this.lastProgressY) >= 0.08f) {
                this.lastProgressX = me.e().x;
                this.lastProgressY = me.e().y;
                this.lastProgressMs = now;
            } else if (!atk.n() && (now - this.lastProgressMs) >= 2500L) {
                me.ad().a(-1.0f, -1.0f, false);
                if (me.k() != null) me.k().setLinearVelocity(0.0f, me.k().getLinearVelocity().y);
                return true;
            }
            float targetFootY = this.a.e().y - this.a.g().height * 0.5f;
            navigateToCombatTarget(me, this.a.e().x, this.a.g().width * 0.5f, targetFootY, effRangeX);
            return false;
        }
        this.lastProgressMs = 0L;
        float minStand = (effRangeX > 1.80f) ? 0.52f : 0.20f;
        if (this.nudgeUntilMs > 0L) {
            if (me.d(this.a) < minStand && now < this.nudgeUntilMs && !V2SkillEngine.isHoldingTroi(me)) {
                return false;
            }
            this.nudgeUntilMs = 0L;
        } else if (!this.edgeAdjusted && me.d(this.a) < minStand) {
            this.edgeAdjusted = true;
            float nudgeX = resolveOverlapNudgeX(me, this.a, effRangeX);
            if (!Float.isNaN(nudgeX)) {
                this.nudgeUntilMs = now + 200L;
                me.ad().a(nudgeX, me.e().y, false);
                return false;
            }
        }
        me.ad().a(-1.0f, -1.0f, false);
        if (me.k() != null) {
            me.k().setLinearVelocity(0.0f, me.k().getLinearVelocity().y);
        }
        me.i = this.a.e().x < me.e().x;
        aje sk = me.u.a;
        if (sk == null || sk.at == null || sk.at.c == 4 || sk.at.c == 6 || sk.at.c == 9) {
            return true;
        }
        if (!sk.a()) {
            return atk.n();
        }
        if (!me.u.c()) {
            return true;
        }
        adz.a().a(sk.at.c, sk.at.a, 0, this.a.a);
        abj.markAutoCastSent(sk.at.a);
        return true;
    }

    @Override
    public void b() {
        if (activeTask == this) activeTask = null;
        this.a = null;
    }
}
