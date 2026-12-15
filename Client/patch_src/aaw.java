import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.g2d.Animation;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.utils.Array;

/**
 * Patched MobModel (aaw in tlr103 — <= 200 lines, Zero-GC 60 FPS):
 *  - Preserves original tlr103 MobModel & aaw$1 animation/combat listener behavior.
 *  - Softens normal mob "run" (xp.dc) animation from 15 FPS -> 8 FPS to match 100 px/s walk pace
 *    while keeping Bosses at 15 FPS.
 */
public class aaw extends xz {
    private adb s;
    private ahr t;
    private float u;
    private float v = 1.0f;
    private float w = 0.25f;
    private float x;

    public aaw(aat mob) {
        super(mob);
        this.m = acv.h;
        this.n = acv.h;
        aht tpl = ((aat) this.b).aa();
        if (tpl != null) {
            this.d.x = (float) tpl.f / xk.f;
            this.d.y = (float) tpl.g / xk.f;
        }
    }

    @Override
    protected void a(xx evt) {
        this.s = new adb() {
            @Override
            public void a(float stateTime) {
                aat mob = (aat) aaw.this.b;
                if (mob == null || mob.h() != xp.c) return;
                if (mob.x != null && mob.x.ak != null && !mob.x.ak.isEmpty()) {
                    for (int i = 0, n = mob.x.ak.size; i < n; i++) {
                        ajb info = mob.x.ak.get(i);
                        acb dart = aew.a().a(-1, info, mob.e().x, mob.e().y);
                        ((ajx) mob.b).a((xv) dart);
                    }
                    mob.x.b();
                }
            }

            @Override
            public void b(float stateTime) {
                final aat mob = (aat) aaw.this.b;
                if (mob == null) return;
                xp st = mob.h();
                if (st == xp.b) {
                    if (mob.x != null && mob.x.ak != null) {
                        for (int i = 0, n = mob.x.ak.size; i < n; i++) {
                            ajb info = mob.x.ak.get(i);
                            info.a(mob);
                            zr eff = zr.t.obtain();
                            eff.a(zr.r, 0.3f, 0.2f);
                            eff.b(info.a);
                            eff.c(((xy) aaw.this.b).i);
                            info.a.a(new xv[]{ eff });
                        }
                        mob.x.b();
                    }
                    mob.a(xp.db);
                } else if (st == xp.c) {
                    mob.a(xp.db);
                } else if (st == xp.cz || st == xp.da) {
                    if (stateTime > 0.1f) mob.a(xp.db);
                } else if (st == xp.cx || st == xp.cy) {
                    if (stateTime > 0.3f) {
                        mob.a(false);
                        if (mob.ab) {
                            Gdx.app.postRunnable(new Runnable() {
                                @Override
                                public void run() {
                                    ((ajx) mob.b).a(mob, true);
                                }
                            });
                        }
                    }
                }
            }
        };
    }

    public void a(ahr info) {
        if (info == null || info.equals(this.t)) return;
        this.t = info;
        ahq mobData = ahq.a(info.d);
        if (mobData == null) return;
        Array<acx> frames = new Array<acx>();
        int runFps = BossEngine.isBoss((aat) this.b) ? 15 : 8;
        this.a(frames, mobData, "idle", 10, xp.db, Animation.PlayMode.LOOP);
        this.a(frames, mobData, "run", runFps, xp.dc, Animation.PlayMode.LOOP);
        this.a(frames, mobData, "attack_1", 12, xp.b, Animation.PlayMode.LOOP);
        this.a(frames, mobData, "attack_2", 12, xp.c, Animation.PlayMode.LOOP);
        this.a(frames, mobData, "hurt_1", 25, xp.cz, Animation.PlayMode.LOOP);
        this.a(frames, mobData, "hurt_2", 25, xp.da, Animation.PlayMode.LOOP);
        this.a(frames, mobData, "die_1", 25, xp.cx, Animation.PlayMode.LOOP);
        this.a(frames, mobData, "die_2", 25, xp.cy, Animation.PlayMode.LOOP);
    }

    private add a(Array<acx> frames, ahq mobData, String action, int fps, xp state, Animation.PlayMode playMode) {
        ahn act = (mobData.b != null) ? mobData.b.get(action) : null;
        if (act == null || act.b == null) return null;
        for (int id : act.b) {
            frames.add(acx.a(id));
        }
        add anim = new add(fps, frames);
        anim.a(this.s);
        anim.setPlayMode(playMode);
        this.i.a(state, anim);
        return anim;
    }

    @Override
    protected void b(float delta) {
        super.b(delta);
        if (this.i.b() == 0 && this.t != null) {
            this.a(this.t);
        }
        aat mob = (aat) this.b;
        if (mob != null && mob.aa() != null && mob.aa().c == 2) {
            this.u += delta;
            float alpha = this.u / this.v;
            if (alpha >= 1.0f) {
                this.u = 0.0f;
                this.w *= -1.0f;
                this.x = this.r.y;
                alpha = 0.0f;
            }
            this.r.y = Interpolation.sine.apply(this.x, this.w, alpha);
        }
    }

    @Override
    protected void c(acw g) {
        aat mob = (aat) this.b;
        if (mob != null && mob.z != null) mob.z.a(g, this.r);
        super.c(g);
        if (mob != null && mob.z != null) mob.z.b(g, this.r);
    }
}
