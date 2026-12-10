import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.InputMultiplexer;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.utils.Array;

/**
 * Patched MainScreen (ake in tlr103):
 * Renders NRO 7-Dragon-Ball login background (750050, lazy fallback mainimg/113), routes outer Login/Modals
 * through NroLoginCreateUi, and delegates Splash/Download/Loading/CreateChar (5 classes) to native panels.
 */
public class ake extends ajy {
    public static volatile boolean suppressNextDisconnectToMenu = false;

    public enum d {
        a, b, c, d, e, f, g, h, i, j, k, l, m
    }

    private acx a = acx.a("750050");
    private acx fallbackBg;
    private acx b = acx.a("mainimg/165");
    private Group c;
    private Array<aki> panels;
    private aki e;
    private aki l;
    private aki m;
    private aki n;
    private aki o;
    private aki p;
    private aki q;
    private aki r;
    private aki s;
    private aki t;
    private aki u;
    private aki v;
    private aki w;
    private aki x;
    private NroLoginCreateUi nroUi;

    @Override
    protected void a() {
        this.panels = new Array<aki>();
        Table root = new Table();
        root.setFillParent(true);
        this.k.addActor(root);

        this.c = new Group();
        root.add(this.c).grow();

        this.nroUi = new NroLoginCreateUi(this);
        this.k.addActor(this.nroUi);

        auu.f();
        this.j();
    }

    @Override
    public void show() {
        InputMultiplexer mux = new InputMultiplexer();
        mux.addProcessor(aep.a());
        mux.addProcessor(this.k);
        Gdx.input.setInputProcessor(mux);
        if (this.b() != ake.d.h) {
            aem.a().b(xm.a, true);
        }
    }

    @Override
    protected void a(float dt) {
        if (this.c != null) {
            for (Actor actor : this.c.getChildren()) {
                if (actor.isVisible() && actor instanceof aly) {
                    ((aly) actor).b(dt);
                }
            }
        }
        if (this.nroUi != null) {
            this.nroUi.syncFromScreenState(this.b());
            boolean owns = this.nroUi.handlesOwnUi();
            this.nroUi.setVisible(owns);
            if (this.c != null) {
                this.c.setVisible(!owns);
            }
        }
        if (this.b() == ake.d.e && adz.a().a(4000)) {
            this.c();
        }
    }

    @Override
    protected void b(float dt) {
        this.f.d();
        this.f.f();
        acx bg = this.a;
        if (bg == null || bg.d() == null) {
            if (this.fallbackBg == null) {
                this.fallbackBg = acx.a("mainimg/113");
            }
            bg = this.fallbackBg;
        }
        if (bg != null) {
            this.f.a(bg);
        }
        this.p();
        this.f.i();
    }

    @Override
    protected void c(float dt) {
        // Logo & Login overlays are drawn inside NroLoginCreateUi; CreateChar uses native aks art.
    }

    private void p() {
        if (this.b() != ake.d.h && !adz.a().d()) {
            boolean connecting = (xk.j % 100 == 0) ? adz.a().a(500) : adz.a().c();
            if (connecting) {
                aux.b(Gdx.graphics.getDeltaTime());
            }
        }
    }

    public d b() {
        return this.e != null ? this.e.a : ake.d.h;
    }

    private void a(aki next) {
        if (this.e != null && this.e != next) {
            this.e.clearActions();
            this.e.addAction(Actions.sequence(Actions.visible(false)));
        }
        if (next != null) {
            next.setPosition(0f, 0f);
            next.clearActions();
            this.e = next;
            this.e.setVisible(true);
            if (this.nroUi != null) {
                this.nroUi.syncFromScreenState(next.a);
                boolean owns = this.nroUi.handlesOwnUi();
                this.nroUi.setVisible(owns);
                if (this.c != null) {
                    this.c.setVisible(!owns);
                }
            }
        }
    }

    private void showPanel(aki panel) {
        if (panel == null) return;
        panel.setFillParent(true);
        if (!this.panels.contains(panel, true)) {
            this.c.addActor(panel);
            this.panels.add(panel);
        }
        panel.a(Gdx.graphics.getDeltaTime());
        this.a(panel);
    }

    public void c() {
        if (this.m == null) this.m = new akq(this);
        showPanel(this.m);
        if (this.nroUi != null) this.nroUi.openModal(NroLoginCreateUi.Mode.MENU);
    }

    public void d() {
        if (this.r == null) this.r = new akl(this);
        showPanel(this.r);
    }

    public void e() {
        if (this.q == null) this.q = new akk(this);
        showPanel(this.q);
    }

    public void f() {
        if (this.s == null) this.s = new akn(this);
        showPanel(this.s);
    }

    public void g() {
        if (suppressNextDisconnectToMenu) {
            suppressNextDisconnectToMenu = false;
            this.c();
            return;
        }
        if (this.t == null) this.t = new akm(this);
        showPanel(this.t);
        if (this.nroUi != null) this.nroUi.openModal(NroLoginCreateUi.Mode.DISCONNECT);
    }

    public void h() {
        if (this.u == null) this.u = new aku(this);
        showPanel(this.u);
        if (this.nroUi != null) this.nroUi.openModal(NroLoginCreateUi.Mode.SERVER);
    }

    public void i() {
        if (this.v == null) this.v = new aks(this);
        showPanel(this.v);
        if (this.nroUi != null) this.nroUi.openModal(NroLoginCreateUi.Mode.EXTERNAL_OVERLAY);
    }

    public void j() {
        if (this.l == null) this.l = new akv(this);
        showPanel(this.l);
    }

    public void k() {
        if (this.n == null) this.n = new akt(this);
        showPanel(this.n);
        if (this.nroUi != null) this.nroUi.openModal(NroLoginCreateUi.Mode.REGISTER);
    }

    public void l() {
        if (this.w == null) this.w = new akp(this);
        showPanel(this.w);
    }

    public void m() {
        if (this.x == null) this.x = new akw(this);
        showPanel(this.x);
    }

    public void n() {
        if (this.o == null) this.o = new akj(this);
        showPanel(this.o);
    }

    public void o() {
        if (this.p == null) this.p = new ako(this);
        showPanel(this.p);
        if (this.nroUi != null) this.nroUi.openModal(NroLoginCreateUi.Mode.FORGET);
    }

    @Override
    public void s() {
        super.s();
        aem.a().b(xm.a, false);
    }
}
