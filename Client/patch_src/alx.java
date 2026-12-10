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
 * AbsSubTabsVetical (alx & alx$a in tlr103):
 *  - Auto-fits long vertical Shop sub-tab titles ("Cải trang", "Phụ kiện", "Đặc quyền", "Giáp luyện tập")
 *    inside 250x62 tab pills (27pt down to 24pt, 0-GC) so text never clips/overflows right edge.
 *  - Uses CREAM_BROWN on mainimg/58 when checked and outlined aeh.g white when unchecked.
 */
public class alx extends aly {
    private ButtonGroup<a> a = new ButtonGroup<a>();
    private acy b = acy.a("mainimg/46", 12);
    private Table c;
    private ScrollPane d;
    private Group e;

    public alx(acw graphics) {
        super(graphics);
        this.j();
    }

    private void j() {
        this.top().left();
        this.c = new Table();
        this.c.top().left().padTop(50.0f).padBottom(30.0f);
        this.d = avb.b(this.c, false);
        this.add(this.d).width(286.0f).expandY().fill();
        this.e = new Group();
        this.add(this.e).expand().padLeft(5.0f).fill();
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
            return null;
        }
        tabBtn.e.setFillParent(true);
        this.e.addActor(tabBtn.e);
        this.c.add(tabBtn).width(250.0f).height(62.0f).fill().padBottom(5.0f).row();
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
        return this.a(btn);
    }

    public a a(String title, aly pane) {
        return this.a(title, pane, null);
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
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
        private acx b = acx.a("mainimg/58");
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
            this.a.b(checked ? this.b : null, this.getX(), this.getY(), this.getWidth(), this.getHeight(), 0.0f, acv.g);
            String label = (this.d != null) ? this.d : "";
            BitmapFont font = checked ? this.c : aeh.g;
            Color col = checked ? UiPalette.CREAM_BROWN : Color.WHITE;
            float availW = Math.max(40.0f, this.getWidth() - (this.f != null ? 46.0f : 24.0f));
            float fontSize = UiPalette.SIZE_STAT;
            aeh.a(font, fontSize, col);
            this.gl.setText(font, label);
            if (this.gl.width > availW && this.gl.width > 1.0f) {
                fontSize = Math.max(UiPalette.SIZE_DESC, fontSize * (availW / this.gl.width));
            }
            this.a.a(font, label, this.getX() + 16.0f, this.getY() + this.getHeight() * 0.5f, acv.d, fontSize, col);
            this.a.d();
            if (this.f != null) {
                this.f.a(this.a, this.getX() + this.getWidth() - 30.0f, this.getY() + this.getHeight() * 0.5f);
            }
            super.draw(batch, parentAlpha);
        }

        public aly a() {
            return this.e;
        }
    }
}
