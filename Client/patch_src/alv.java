import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import com.badlogic.gdx.scenes.scene2d.ui.Button;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.utils.NinePatchDrawable;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.utils.Align;

/**
 * AbsPanel (alv & inner classes in tlr103):
 *  - Fixes single-tab header alv$b: removes +4f offset on symmetric mainimg/119, uses outlined aeh.g & auto-fit.
 *  - Fixes top tab buttons alv$c (Shop, Chest, Clan): uses exact +3f bright face mid on 93px mainimg/59 & 60 and auto-fits wide titles.
 *  - Keeps private field names (h, i, g) and enum alv$d constants a..aq identical for all callers/reflection.
 */
public abstract class alv extends Table {
    protected ye a;
    private alz f;
    protected final Group b = new Group();
    private aly g;
    private Table h;
    private Button i;
    protected boolean c;
    public a d;
    private aky j;
    public final d e;
    private boolean k;

    private alv(d panelType) {
        this.e = panelType;
    }

    public alv(ye canvas, alz style, d panelType, boolean addContentGroup) {
        this(panelType);
        this.a = canvas;
        this.f = style;
        this.a.a(this);
        this.pad((float) style.j, (float) style.h, (float) style.k, (float) style.i);
        this.top().left();
        this.setWidth((float) style.d);
        this.setHeight((float) style.e);
        if (style.f != null) {
            this.setBackground(new NinePatchDrawable(style.f.a()));
        } else {
            this.setBackground(new TextureRegionDrawable(style.g.d()));
        }
        this.setPosition((float) (ye.i / 2) - this.getWidth() / 2.0f, -this.getHeight());
        this.setTouchable(Touchable.enabled);
        this.h = new Table();
        this.add(this.h).height(110.0f).expandX().fill().row();
        if (addContentGroup) {
            this.add(this.b).expand().fill().padTop(30.0f);
        }
        this.i();
        this.addListener(new InputListener() {
            @Override public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) { return true; }
        });
        this.setVisible(true);
    }

    public aky a() { return this.j; }

    public void a(a closeListener) { this.d = closeListener; }

    protected void a(float x, float y, float w, float h) {
        this.j = new aky(this.a.m, this, true);
        this.j.setSize(w, h);
        this.j.setPosition(x, y);
        this.j.addListener(new ClickListener() {
            @Override public void clicked(InputEvent event, float px, float py) {
                if (alv.this.d != null) alv.this.d.a();
            }
        });
        this.addActor(this.j);
    }

    public void a(int idx) {
        if (this.b == null) return;
        for (int n = 0; n < this.b.getChildren().size; n++) {
            if (n != idx) continue;
            for (com.badlogic.gdx.scenes.scene2d.EventListener l : this.h.getChild(n).getListeners()) {
                if (l instanceof ClickListener) ((ClickListener) l).clicked(null, 0.0f, 0.0f);
            }
        }
        if (!this.isVisible()) this.b();
    }

    @Override
    public void setVisible(boolean visible) {
        if (visible) {
            this.a.b(this);
            this.toFront();
            if (this.g != null) {
                this.g.b();
                if (this.g instanceof alx) ((alx) this.g).b();
            }
            this.b(Gdx.graphics.getDeltaTime());
            this.e();
        } else {
            this.clearActions();
            this.c = false;
            Stage stage = this.getStage();
            if (stage != null) stage.setKeyboardFocus(null);
            for (Actor child : this.b.getChildren()) {
                if (child instanceof aly) ((aly) child).h();
            }
            this.f();
            this.setPosition(this.getX(), -this.getHeight());
        }
        super.setVisible(visible);
    }

    public void b() {
        if (this.c) return;
        this.c = true;
        this.clearActions();
        if (!this.isVisible()) {
            this.c();
            this.addAction(Actions.sequence(
                Actions.visible(true),
                Actions.moveTo(this.getX(), -this.getHeight()),
                Actions.moveTo(this.getX(), (float) ye.j / 2.0f - this.getHeight() / 2.0f, 0.2f, Interpolation.exp5),
                Actions.run(new Runnable() { @Override public void run() { alv.this.c = false; } })
            ));
        } else {
            this.d();
            this.addAction(Actions.sequence(
                Actions.moveTo(this.getX(), -this.getHeight(), 0.2f, Interpolation.exp5),
                Actions.run(new Runnable() { @Override public void run() { alv.this.c = false; } }),
                Actions.visible(false)
            ));
        }
    }

    protected void c() { aem.a().a(xm.d); }
    protected void d() { aem.a().a(xm.e); }
    protected void e() {}

    protected void f() {
        for (Actor child : this.b.getChildren()) {
            if (child instanceof aly) ((aly) child).g();
        }
    }

    protected void a(String title, aly content) {
        content.setFillParent(true);
        b tabBtn = new b(this.a.m, title, content);
        content.setVisible(true);
        this.b.addActor(content);
        this.h.add(tabBtn).height(89.0f).expandX().fill();
        if (this.g == null) this.g = content;
        if (this.i == null) this.i = tabBtn;
        this.j();
    }

    protected void b(String title, aly content) {
        content.setFillParent(true);
        c tabBtn = new c(this.a.m, title, this.b, content, this.h);
        if (this.b.getChildren().isEmpty()) {
            content.setVisible(true);
            tabBtn.setDisabled(true);
        } else {
            content.setVisible(false);
        }
        this.b.addActor(content);
        this.h.addActor(tabBtn);
        if (this.g == null) this.g = content;
        if (this.i == null) this.i = tabBtn;
        this.j();
    }

    public void a(int idx, boolean visible) {
        if (idx < 0 || idx > this.h.getChildren().size - 1) return;
        this.h.getChild(idx).setVisible(visible);
        if (!visible && this.g() == idx) this.a(0);
        this.j();
    }

    public Actor b(int idx) {
        if (idx < 0 || idx > this.h.getChildren().size - 1) return null;
        return this.h.getChild(idx);
    }

    public int g() { return this.b.getChildren().indexOf(this.g, true); }
    public aly h() { return this.g; }

    private void j() {
        float gap = 17.0f, totalW = 0.0f;
        int count = this.h.getChildren().size;
        for (int idx = 0; idx < count; idx++) {
            Actor child = this.h.getChild(idx);
            if (child.isVisible() && child instanceof Button) {
                totalW += child.getWidth() + (idx < count - 1 ? gap : 0.0f);
            }
        }
        float curX = (this.getWidth() - (float) (this.f.h + this.f.i)) / 2.0f - totalW / 2.0f;
        for (Actor child : this.h.getChildren()) {
            if (child instanceof Button && child.isVisible()) {
                child.setX(curX);
                curX += child.getWidth() + gap;
            }
        }
    }

    protected abstract void i();

    public void a(float dt) {
        if (this.g != null && this.g.isVisible()) this.g.b(dt);
    }

    public final void b(float dt) {
        if (this.g == null) return;
        this.g.a(dt);
        if (this.g instanceof alx) ((alx) this.g).a(dt);
    }

    public interface a {
        void a();
    }

    class b extends akz {
        private final Color b = UiPalette.CREAM_BROWN;
        private acy c = acy.a("mainimg/119", 15);
        private com.badlogic.gdx.graphics.g2d.BitmapFont d = aeh.g;
        private String e;

        public b(acw graphics, String title, final aly content) {
            super(graphics);
            this.e = title;
            this.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    if (content.isVisible()) return;
                    content.setVisible(true);
                    b.this.setDisabled(true);
                    alv.this.i = b.this;
                    alv.this.g = content;
                    alv.this.g.b();
                    alv.this.b(Gdx.graphics.getDeltaTime());
                }
            });
        }

        @Override
        public void draw(com.badlogic.gdx.graphics.g2d.Batch batch, float parentAlpha) {
            this.a.a(this.c.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
            HudTextUtil.drawFittedCentered(
                this.a,
                this.d,
                this.e,
                this.getX() + this.getWidth() * 0.5f,
                this.getY() + this.getHeight() * 0.5f,
                41.0f,
                UiPalette.SIZE_TITLE,
                Math.max(80.0f, this.getWidth() - 32.0f),
                Color.WHITE
            );
            super.draw(batch, parentAlpha);
        }
    }

    class c extends akz {
        private final Color b = Color.WHITE;
        private acx c = acx.a("mainimg/59");
        private acx d = acx.a("mainimg/60");
        private com.badlogic.gdx.graphics.g2d.BitmapFont e = aeh.g;
        private String f;

        public c(acw graphics, String title, final Group container, final aly content, final Table bar) {
            super(graphics);
            this.setSize((float) this.d.b(), (float) this.d.c());
            this.f = title;
            this.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    if (content.isVisible()) return;
                    for (Actor actor : bar.getChildren()) {
                        if (actor instanceof Button) {
                            ((Button) actor).setDisabled(false);
                        }
                    }
                    for (Actor actor : container.getChildren()) {
                        actor.setVisible(false);
                    }
                    content.setVisible(true);
                    c.this.setDisabled(true);
                    alv.this.i = c.this;
                    alv.this.g = content;
                    alv.this.g.b();
                    alv.this.g.a(0.0f);
                    alv.this.b(Gdx.graphics.getDeltaTime());
                }
            });
        }

        @Override
        public void draw(com.badlogic.gdx.graphics.g2d.Batch batch, float parentAlpha) {
            this.a.d();
            if (this.isPressed()) {
                this.a.a(akx.a.b);
            }
            acx bg = !this.isDisabled() ? this.d : this.c;
            Color col = !this.isDisabled() ? akx.a.b : this.b;
            this.a.b(bg, this.getX(), this.getY(), (float) bg.b(), (float) bg.c(), 0.0f, acv.g);
            HudTextUtil.drawFittedCentered(
                this.a,
                this.e,
                this.f,
                this.getX() + this.getWidth() * 0.5f,
                this.getY() + this.getHeight() * 0.5f + 3.0f,
                33.0f,
                24.0f,
                Math.max(80.0f, this.getWidth() - 28.0f),
                col
            );
            this.a.d();
            super.draw(batch, parentAlpha);
        }
    }

    public enum d {
        a, b, c, d, e, f, g, h, i, j, k, l, m, n, o, p, q, r, s, t, u, v, w,
        x, y, z, aa, ab, ac, ad, ae, af, ag, ah, ai, aj, ak, al, am, an, ao, ap, aq
    }
}
