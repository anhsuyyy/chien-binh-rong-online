/**
 * MoveThenAttackAbh (extends ym TaskGame):
 * Walks/flies local player into true X/Y cast range for attackable Boss/Player (abh),
 * supports 1-shot overlap edge nudge, manual 2.5s anti-stuck cancel, and deduplicated tracking.
 */
public class MoveThenAttackAbh extends ym {
    private static volatile MoveThenAttackAbh activeTask;

    private abh target;
    private float lastProgressX;
    private float lastProgressY;
    private long lastProgressMs = 0L;
    private boolean edgeAdjusted = false;
    private long nudgeUntilMs = 0L;

    public MoveThenAttackAbh(abh target) {
        this.target = target;
        activeTask = this;
    }

    public static boolean isTrackingTarget(abh candidate) {
        MoveThenAttackAbh t = activeTask;
        return t != null && candidate != null && t.target == candidate
            && candidate.f() && !candidate.q() && candidate.ak != 2 && !candidate.s;
    }

    @Override
    public boolean a() {
        abh me = abh.aa();
        if (me == null || me.q() || me.u == null || me.u.a == null || me.u.a.at == null
                || V2SkillEngine.isPlayerStunned(me) || V2SkillEngine.isChargingBigSkillPose(me)) {
            if (me != null && me.ad() != null && (V2SkillEngine.isPlayerStunned(me) || V2SkillEngine.isChargingBigSkillPose(me))) {
                me.ad().a(-1.0f, -1.0f, false);
            }
            return true;
        }
        if (this.target == null || !this.target.f() || this.target.q() || this.target.j()
                || this.target.ak == 2 || this.target.s) {
            return true;
        }
        abj atk = me.b(abj.class);
        if (atk == null) {
            return true;
        }
        aje sk = me.u.a;
        boolean isHeal = (sk.at.c == 3 && this.target.a < 100_000);
        if (!isHeal && !atk.a(this.target)) {
            return true;
        }
        if (!atk.m()) {
            return true;
        }

        float effRangeX = yk.computeEffectiveCastRangeX(me);
        float effRangeY = yk.computeEffectiveCastRangeY(me);
        long now = System.currentTimeMillis();
        if (me.d(this.target) > effRangeX || me.e(this.target) > effRangeY) {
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
            float targetFootY = this.target.e().y - this.target.g().height * 0.5f;
            yk.navigateToCombatTarget(me, this.target.e().x, this.target.g().width * 0.5f, targetFootY, effRangeX);
            return false;
        }

        this.lastProgressMs = 0L;
        float minStand = (effRangeX > 1.80f) ? 0.52f : 0.20f;
        if (this.nudgeUntilMs > 0L) {
            if (me.d(this.target) < minStand && now < this.nudgeUntilMs && !V2SkillEngine.isHoldingTroi(me)) {
                return false;
            }
            this.nudgeUntilMs = 0L;
        } else if (!this.edgeAdjusted && me.d(this.target) < minStand) {
            this.edgeAdjusted = true;
            float nudgeX = yk.resolveOverlapNudgeX(me, this.target, effRangeX);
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
        me.i = this.target.e().x < me.e().x;
        if (sk.at.c == 4 || sk.at.c == 6 || sk.at.c == 9) {
            return true;
        }
        if (!sk.a()) {
            return atk.n();
        }
        if (!isHeal && !atk.b(this.target)) {
            return true;
        }
        if (!me.u.c()) {
            return true;
        }
        adz.a().a(sk.at.c, sk.at.a, 1, this.target.a);
        abj.markAutoCastSent(sk.at.a);
        return true;
    }

    @Override
    public void b() {
        if (activeTask == this) activeTask = null;
        this.target = null;
    }
}
