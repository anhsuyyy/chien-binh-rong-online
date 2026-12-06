/**
 * MoveThenAttackAbh (extends ym TaskGame):
 * Smoothly walks/flies the local player into skill cast range when targeting an attackable Boss or Player (abh)
 * (including smart cliff-edge & one-way platform descent via yk.navigateToCombatTarget), then stops, faces target, and casts!
 */
public class MoveThenAttackAbh extends ym {
    private abh target;

    public MoveThenAttackAbh(abh target) {
        this.target = target;
    }

    @Override
    public boolean a() {
        abh me = abh.aa();
        if (me == null || me.u == null || me.u.a == null || me.u.a.at == null) {
            return true;
        }
        if (this.target == null || !this.target.f() || this.target.q() || this.target.j()) {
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

        float effRange = yk.computeEffectiveCastRangeMeters(me);
        float maxDy = Math.max(1.05f, effRange * 0.75f);
        if (me.d(this.target) > effRange || me.e(this.target) > maxDy) {
            float targetFootY = this.target.e().y - this.target.g().height * 0.5f;
            yk.navigateToCombatTarget(me, this.target.e().x, this.target.g().width * 0.5f, targetFootY, effRange);
            return false;
        }

        me.ad().a(-1.0f, -1.0f, false);
        if (me.k() != null) {
            me.k().setLinearVelocity(0.0f, me.k().getLinearVelocity().y);
        }
        me.i = this.target.e().x < me.e().x;
        if (!sk.a()) {
            return false;
        }
        if (!isHeal && !atk.b(this.target)) {
            return true;
        }
        if (!me.u.c()) {
            return true;
        }
        adz.a().a(sk.at.c, sk.at.a, 1, this.target.a);
        return true;
    }

    @Override
    public void b() {
        this.target = null;
    }
}
