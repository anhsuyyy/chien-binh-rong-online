import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.ButtonGroup;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.utils.Array;

/**
 * AbsSubTabsHorizontal (alw & alw$a in tlr103):
 *  - Auto-fits label inside sub-tab width (27pt down to 24pt, 0-GC) to avoid right-edge overflow.
 *  - Uses CREAM_BROWN on checked cream background (mainimg/50) and outlined aeh.g white when unchecked.
 */
public class alw extends aly {
    private ButtonGroup<a> a = new ButtonGroup<a>();
    private acy b = acy.a("mainimg/46", 12);
    private Table c;
    private ScrollPane d;
    private Group e;

    public alw(acw graphics) {
        super(graphics);
        this.j();
    }

    private void j() {
        this.top().left();
        this.c = new Table().top().left();
        this.d = avb.b(this.c, false);
        this.add(this.d).height(66.0f).expandX().fill().row();
        this.e = new Group();
        this.add(this.e).grow().padTop(5.0f);
    }

    public Array<a> a() {
        Array<a> removed = new Array<a>();
        for (Actor child : this.c.getChildren()) {
            if (child instanceof a) {
                a btn = (a) child;
                this.a.remove(btn);
                removed.add(btn);
            }
        }
        this.c.clear();
        this.e.clear();
        return removed;
    }

    public a a(a tabBtn) {
        if (tabBtn == null) {
            return tabBtn;
        }
        tabBtn.e.setFillParent(true);
        this.e.addActor(tabBtn.e);
        this.c.add(tabBtn).size(200.0f, 58.0f).pad(4.0f);
        if (this.e.getChildren().size > 1) {
            tabBtn.e.setVisible(false);
        }
        this.a.add(tabBtn);
        return tabBtn;
    }

    public a a(String title, aly pane, afc badge) {
        if (pane == null) {
            pane = new amb(this.h, title);
        }
        a btn = new a(this.h, title, pane, badge);
        this.a(btn);
        return btn;
    }

    public a a(String title, aly pane) {
        return this.a(title, pane, null);
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        this.h.d();
        this.h.a(this.b.a(), this.d.getX(), this.d.getY(), this.d.getWidth(), this.d.getHeight(), acv.g);
        super.draw(batch, parentAlpha);
    }

    @Override
    public void b(float dt) {
        super.b(dt);
        for (Actor child : this.e.getChildren()) {
            if (child.isVisible() && child instanceof aly) {
                ((aly) child).b(dt);
            }
        }
    }

    @Override
    public void a(float dt) {
        super.a(dt);
        for (Actor child : this.e.getChildren()) {
            if (child.isVisible() && child instanceof aly) {
                ((aly) child).a(0.0f);
            }
        }
    }

    @Override
    public void b() {
        for (Actor child : this.e.getChildren()) {
            if (child.isVisible() && child instanceof aly) {
                ((aly) child).b();
            }
        }
    }

    public a c() {
        for (int idx = 0; idx < this.c.getChildren().size; idx++) {
            a btn = (a) this.c.getChild(idx);
            if (btn.isChecked()) {
                return btn;
            }
        }
        return null;
    }

    public a a(int idx) {
        if (idx < 0 || idx > this.c.getChildren().size - 1) {
            return null;
        }
        return (a) this.c.getChild(idx);
    }

    public int d() {
        for (int idx = 0; idx < this.c.getChildren().size; idx++) {
            a btn = (a) this.c.getChild(idx);
            if (btn.isChecked()) {
                return idx;
            }
        }
        return -1;
    }

    public aly e() {
        for (int idx = 0; idx < this.c.getChildren().size; idx++) {
            a btn = (a) this.c.getChild(idx);
            if (btn.isChecked()) {
                return btn.e;
            }
        }
        return null;
    }

    public void b(int idx) {
        if (idx < 0 || idx > this.c.getChildren().size - 1) {
            return;
        }
        ((a) this.c.getChild(idx)).setChecked(true);
    }

    public int f() {
        return this.e.getChildren().size;
    }

    public static class a extends akz {
        private acy b = acy.a("mainimg/50", 20);
        private BitmapFont c = aeh.e;
        private String d;
        private aly e;
        private afc f;
        private final GlyphLayout gl = new GlyphLayout();

        public a(acw graphics, String title, aly pane, afc badge) {
            super(graphics);
            this.d = title;
            this.e = pane;
            this.f = badge;
        }

        public void a(String title) {
            this.d = title;
        }

        private void b() {
            if (this.isChecked() && !this.e.isVisible()) {
                this.e.b();
                this.e.a(0.0f);
                this.e.setVisible(true);
            } else if (!this.isChecked() && this.e.isVisible()) {
                this.e.setVisible(false);
            }
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            this.b();
            boolean checked = this.isChecked();
            float ps = UiCrispUtil.physScale(this);
            float x = this.getX();
            float y = this.getY();
            float w = this.getWidth();
            float h = this.getHeight();
            if (checked) {
                this.a.a(this.b.a(), UiCrispUtil.snap(x, ps), UiCrispUtil.snap(y, ps), w, h, acv.g);
            }
            String label = (this.d != null) ? this.d : "";
            BitmapFont font = checked ? this.c : aeh.g;
            Color col = checked ? UiPalette.CREAM_BROWN : Color.WHITE;
            float availW = Math.max(40.0f, w - (this.f != null ? 52.0f : 20.0f));
            float fontSize = UiPalette.SIZE_STAT;
            aeh.a(font, fontSize, col);
            this.gl.setText(font, label);
            if (this.gl.width > availW && this.gl.width > 1.0f) {
                fontSize = Math.max(UiPalette.SIZE_DESC, fontSize * (availW / this.gl.width));
            }
            float cx = UiCrispUtil.snap(x + w * 0.5f, ps);
            float cy = UiCrispUtil.snap(y + h * 0.5f, ps);
            this.a.a(font, label, cx, cy, acv.e, fontSize, col);
            this.a.d();
            if (this.f != null) {
                this.f.a(this.a, UiCrispUtil.snap(x + w - 26.0f, ps), cy);
            }
            super.draw(batch, parentAlpha);
        }

        public aly a() {
            return this.e;
        }
    }
}
