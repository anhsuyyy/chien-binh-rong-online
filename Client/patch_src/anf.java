import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Button;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;

/**
 * GamePanel (anf in tlr103):
 *  - Giữ nguyên 100% chữ ký public/field cho ye, aeq, ady, anq...
 *  - Ẩn hoàn toàn bảng xám 12 icon góc phải trên (p = any) và nút chat xanh dưới đáy (h = ani).
 *  - Gắn cụm HUD mới (WorldChatTopHudHelper) ở góc phải trên: Thẻ Trắng Chat Thế Giới 15s + Nút Tròn Cam Icon Mess (R).
 */
public class anf extends Table {
    private ye d;
    private Button e;
    private Button f;
    private alt g;
    private ani h;
    public anq a;
    public ann[] b;
    private Button i;
    private anj[] j;
    private Button k;
    private Button l;
    private Button m;
    private Button n;
    private Button o;
    private any p;
    private Button q;
    private anu r;
    public ans c;
    private ant s;
    private anr t;
    private aoa u;
    private Button v;
    private anv w;
    private anw z;
    private aoc aa;
    private aob ab;
    private Button ac;
    private Actor worldChatHud;
    private boolean lastHideZoneHud = false;
    private final com.badlogic.gdx.math.Vector2 tmpTouchpadVec = new com.badlogic.gdx.math.Vector2();

    public anf(ye canvas) {
        this.d = canvas;
        this.m();
    }

    private void m() {
        this.o();
        this.t();
        this.u();
        this.v();
        this.w();
        this.x();
        this.y();
        this.z();
        this.ac();
        this.aa();
        this.ab();
        this.ad();
        this.n();
        this.ae();
        this.af();
        this.p();
        this.s();
        this.r();
        this.q();
        UiStageLayerPipeline.enforceAnfZOrder(this);
    }

    private void n() {
        this.f = new ank(this.d.m);
        this.f.setSize(302.0f, 49.0f);
        this.f.setPosition((float) (ye.i - 210) - this.f.getWidth(), (float) (ye.j - 53));
        this.addActor(this.f);

        this.e = new anl(this.d.m);
        this.e.setSize(185.0f, 49.0f);
        this.e.setPosition((float) (ye.i - 12) - this.e.getWidth(), (float) (ye.j - 53));
        this.addActor(this.e);
    }

    private void o() {
    }

    private void p() {
        this.u = new aoa(this.d.m);
        this.addActor(this.u);
        this.v = new anz(this.d.m, this.u);
        this.v.setPosition(20.0f, (float) (ye.j - 380));
        this.addActor(this.v);
    }

    private void q() {
        this.ac = new alg(this.d.m, aeh.g, 24, "Thoát");
        this.ac.setSize(106.0f, 50.0f);
        this.ac.setPosition((float) (ye.i - 10), (float) (ye.j - 420), 18);
        this.ac.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                adz.a().x();
            }
        });
        this.addActor(this.ac);
    }

    private void r() {
        this.aa = new aoc(this.d.m);
        this.aa.setSize(420.0f, 140.0f);
        this.aa.setPosition(10.0f, (float) (ye.j - 190), 10);
        this.addActor(this.aa);

        this.ab = new aob(this.d.m);
        this.ab.setSize(420.0f, 140.0f);
        this.ab.setPosition(10.0f, (float) (ye.j - 190), 10);
        this.ab.setVisible(false);
        this.addActor(this.ab);
    }

    private void s() {
        this.z = new anw(this.d.m);
        this.z.setSize(192.0f, 192.0f);
        this.z.setPosition(514.0f, (float) ye.j, 12);
        this.addActor(this.z);

        this.w = new anv(this.d.m);
        this.w.setSize(60.0f, 60.0f);
        this.w.setPosition(514.0f, (float) (ye.j - 5), 10);
        this.addActor(this.w);
        this.w.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                if (!anf.this.z.a()) {
                    anf.this.z.b();
                } else {
                    anf.this.z.c();
                }
            }
        });
    }

    private void t() {
        this.g = new alt(5.0f);
        this.g.setPosition(60.0f, 60.0f);
        this.g.setSize(300.0f, 300.0f);
        this.addActor(this.g);
    }

    private void u() {
        // Ẩn nút chat xanh cũ dưới đáy màn hình (đã chuyển lên Nút Tròn Cam góc phải trên)
        this.h = new ani(this.d.m);
        this.h.setSize(66.0f, 59.0f);
        this.h.setVisible(false);
        this.h.setTouchable(Touchable.disabled);
    }

    private void v() {
        float w = 832.0f;
        float h = 220.0f;
        this.a = new anq(this.d.m);
        this.a.setSize(w, h);
        this.a.setPosition(((float) ye.i - w) * 0.5f, 135.0f);
        this.addActor(this.a);
        this.a.setVisible(false);
    }

    private void w() {
        this.b = new ann[7];
        int gap = 12;
        int sz = 118;
        int totalW = sz * this.b.length + gap * (this.b.length - 1);
        int startX = (ye.i - totalW) / 2;
        for (int idx = 0; idx < this.b.length; idx++) {
            this.b[idx] = new ann(this.d.m, aek.p[idx]);
            this.b[idx].setSize((float) sz, (float) sz);
            this.b[idx].setPosition((float) (startX + idx * (gap + sz)), 30.0f);
            this.addActor(this.b[idx]);
        }
    }

    private void x() {
        this.i = new ang(this.d.m);
        this.i.setPosition((float) (ye.i - 245), 35.0f);
        this.addActor(this.i);
    }

    private void y() {
        this.j = new anj[3];
        this.j[0] = new anj(this.d.m);
        this.j[0].setPosition((float) (ye.i - 382), 95.0f);
        this.addActor(this.j[0]);

        this.j[1] = new anj(this.d.m);
        this.j[1].setPosition((float) (ye.i - 340), 218.0f);
        this.addActor(this.j[1]);

        this.j[2] = new anj(this.d.m);
        this.j[2].setPosition((float) (ye.i - 217), 260.0f);
        this.addActor(this.j[2]);
    }

    private void z() {
        this.k = new ano(this.d.m);
        this.k.setPosition((float) (ye.i - 318), 15.0f);
        this.addActor(this.k);
    }

    private void aa() {
        this.m = new anp(this.d.m);
        this.m.setPosition((float) (ye.i - 86), 333.0f);
        this.addActor(this.m);
    }

    private void ab() {
        this.n = new anm(this.d.m);
        this.n.setPosition((float) (ye.i - 86), 410.0f);
        this.addActor(this.n);
    }

    private void ac() {
        this.l = new anh(this.d.m);
        this.l.setPosition((float) (ye.i - 93), 235.0f);
        this.addActor(this.l);
    }

    private void ad() {
        // Ẩn hoàn toàn bảng xám 12 icon góc phải trên (any), thay bằng Thẻ Trắng Chat Thế Giới + Nút Tròn Cam
        this.p = new any(this.d.m);
        this.p.setVisible(false);
        this.p.setTouchable(Touchable.disabled);

        this.worldChatHud = WorldChatTopHudHelper.attachToGamePanel(this, this.d);

        this.r = new anu(this.d.m);
        this.r.setSize(416.0f, 50.0f);
        this.r.setPosition((float) (ye.i - 96) - this.r.getWidth(), (float) (ye.j - 314));
        this.addActor(this.r);
    }

    private void ae() {
        this.c = new ans(this.d.m);
        this.c.setSize(496.0f, 174.0f);
        this.c.setPosition(4.0f, (float) (ye.j - 4) - this.c.getHeight());
        this.addActor(this.c);
        this.addActor(new BossEngine.HudBuffActor(this.d.m, this.c));
        this.addActor(new ClanOffscreenEdgeActor(this.d));
    }

    private void af() {
        this.t = new anr(this.d.m);
        this.t.setVisible(false);
        this.t.setPosition((float) ye.i / 2.0f - this.t.getWidth() / 2.0f, (float) (ye.j - 144));
        this.addActor(this.t);

        this.s = new ant(this.d.m);
        this.s.setVisible(false);
        this.s.setSize(496.0f, 174.0f);
        this.s.setPosition(((float) ye.i - 496.0f) * 0.5f, (float) (ye.j - 4) - this.s.getHeight());
        this.addActor(this.s);
    }

    public void a(float dt) {
        boolean chatOpen = this.a != null && this.a.isVisible();
        this.g.setVisible(!aek.i && !chatOpen);
        if (this.g != null) {
            if (chatOpen) {
                this.tmpTouchpadVec.set(0.0f, 0.0f);
            } else {
                this.tmpTouchpadVec.set(this.g.f(), this.g.g());
            }
            aeq.a().a(this.tmpTouchpadVec);
        }
        if (this.b != null) {
            for (int idx = 0; idx < this.b.length; idx++) {
                if (this.b[idx] != null) {
                    this.b[idx].setVisible(!chatOpen);
                }
            }
        }
        if (this.i != null) {
            this.i.setVisible(!chatOpen);
        }
        if (this.j != null) {
            for (int idx = 0; idx < this.j.length; idx++) {
                if (this.j[idx] != null) {
                    this.j[idx].setVisible(!chatOpen);
                }
            }
        }
        if (this.k != null) {
            this.k.setVisible(!chatOpen);
        }
        if (this.l != null) {
            this.l.setVisible(!chatOpen);
        }
        if (chatOpen && aeq.a().b(111)) {
            this.a.setVisible(false);
            chatOpen = false;
        }
        if (this.u != null) {
            this.u.a(dt);
        }
        if (this.z != null) {
            this.z.a(dt);
        }
        this.ac.setVisible(afz.ci);
        if (abh.aa() != null) {
            this.m.setVisible(!chatOpen && afz.bw > 0);
            this.n.setVisible(!chatOpen && afz.d != null);
        }
        aar curMap = (xk.a != null && xk.a.a() != null) ? xk.a.a().h() : null;
        boolean hideZone = curMap != null && curMap.l < 0;
        if (hideZone != this.lastHideZoneHud) {
            this.lastHideZoneHud = hideZone;
            if (this.e != null) {
                this.e.setVisible(!hideZone);
                this.e.setTouchable(hideZone ? Touchable.disabled : Touchable.enabled);
            }
            if (this.f != null) {
                float rightPad = hideZone ? 12.0f : 210.0f;
                this.f.setPosition((float) ye.i - rightPad - this.f.getWidth(), (float) (ye.j - 53));
            }
        }
        WorldChatTopHudHelper.update(this.worldChatHud, dt);
    }

    public void a() {
        if (this.u != null) {
            this.u.e();
        }
        if (this.a.isVisible()) {
            this.a.a();
        }
        if (this.aa != null) {
            this.aa.a();
        }
        for (int idx = 0; idx < this.j.length; idx++) {
            this.j[idx].a(afz.bd[idx]);
        }
    }

    public void a(xy entity) {
        if (entity == null) {
            NroTargetingHelper.onFocusCleared();
            this.s.a((abh) null);
            this.t.a((aat) null);
            return;
        }
        if (!NroTargetingHelper.isPassiveFocusSwitch()) {
            abh me = abh.aa();
            abj atk = (me != null) ? (me.at != null ? me.at : me.b(abj.class)) : null;
            if (atk == null || !atk.n()) {
                NroTargetingHelper.onManualFocusSelected(entity);
            }
        }
        if (entity.k == xq.j) {
            this.t.a((aat) entity);
            this.s.a((abh) null);
        } else if (entity.k == xq.a) {
            this.s.a((abh) entity);
            this.t.a((aat) null);
        } else {
            this.s.a((abh) null);
            this.t.a((aat) null);
            if (ye.n && entity instanceof aaj && !NroTargetingHelper.isSuppressAutoPick()) {
                MoveThenPickItem.onItemSelected((aaj) entity);
            }
        }
    }

    public boolean b() {
        return !this.a.isVisible();
    }

    public void c() {
        boolean next = !this.a.isVisible();
        this.a.setVisible(next);
        if (next) {
            this.a.toFront();
        }
    }

    public anj[] d() {
        return this.j;
    }

    public void e() {
        this.a.setVisible(false);
    }

    public any f() {
        return this.p;
    }

    public aoa g() {
        return this.u;
    }

    public Button h() {
        return this.l;
    }

    public alt i() {
        return this.g;
    }

    public Button j() {
        return this.i;
    }

    public Button k() {
        return this.k;
    }

    public Button l() {
        return this.o;
    }

    static anw a(anf panel) {
        return panel.z;
    }
}
