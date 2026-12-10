import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Align;
import com.github.tommyettinger.textra.TextraLabel;

/**
 * PopupInput (atr & atr$a..f in tlr103):
 *  - Fixes "Xác nhận" & "Hủy bỏ" buttons from 23pt + 3.0f Saira-Bold offset to 26pt centered on mainimg/19..21 & 28..30 (+1.5f).
 *  - Normalizes prompt markup tags and enforces [1.32..1.42] multi-line spacing.
 */
public class atr extends auh {
    private static atr a;

    private long b;
    private TextField.TextFieldFilter.DigitsOnlyFilter c = new TextField.TextFieldFilter.DigitsOnlyFilter();
    private Stage d;
    private TextraLabel e;
    private akg f;
    private a g;
    private c i;
    private acy j = acy.a("mainimg/43", 20);
    private boolean k;
    private e l;
    private b m;
    private d n;
    private long o = Integer.MIN_VALUE;
    private long p = Integer.MAX_VALUE;
    private f q;
    private Object r;

    public static atr a() {
        if (a == null) {
            a = new atr(xk.a.a().x());
        }
        return a;
    }

    public atr(acw graphics) {
        super(graphics);
        this.setSize(640.0f, 300.0f);
        this.setPosition((float) (ye.i / 2) - this.getWidth() / 2.0f, (float) (ye.j / 2) - this.getHeight() / 2.0f);
        this.d();
        this.setTouchable(Touchable.enabled);
        this.setVisible(false);
    }

    public a b() {
        return this.g;
    }

    public agh c() {
        return (this.r instanceof agh) ? (agh) this.r : null;
    }

    private void d() {
        this.pad(30.0f);
        this.e = new TextraLabel("", aeh.a(aeh.g, 26, Color.WHITE, 2.15f));
        this.e.setWrap(true);
        this.e.setAlignment(Align.center);
        this.add(this.e).expandX().height(50.0f).fill().colspan(2).padTop(-10.0f).row();

        Table rowTable = new Table();
        this.f = new akg(this.h, aeh.h, "", akx.a.d, 26);
        this.l = new e(this.h);
        this.m = new b(this.h);
        this.n = new d(this.h);
        rowTable.add(this.l).size(50.0f, 50.0f).expand().fill();
        rowTable.add(this.f).minWidth(400.0f).expandX().height(60.0f).fill();
        rowTable.add(this.m).size(50.0f, 50.0f).expand().fill();
        rowTable.add(this.n).size(50.0f, 50.0f).expand().fill();
        this.add(rowTable).maxHeight(50.0f).expand().fill().colspan(2).uniform().row();

        this.i = new c(this.h);
        this.add(this.i).height(49.0f).expandX().maxWidth(126.0f).fill().padRight(10.0f).right().uniform();
        this.g = new a(this.h);
        this.add(this.g).height(49.0f).expandX().maxWidth(126.0f).fill().padLeft(10.0f).left().uniform();

        this.g.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                atr.a().e();
            }
        });
        this.i.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                atr.a().setVisible(false);
            }
        });
        this.l.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                atr.this.adjustQuantity(-1L);
            }
        });
        this.m.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                atr.this.adjustQuantity(1L);
            }
        });
        this.n.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                if (atr.this.k) {
                    atr.this.f.setText(atr.this.p + "");
                }
            }
        });
    }

    private void adjustQuantity(long delta) {
        if (!this.k) {
            return;
        }
        long val = 1L;
        try {
            val = Long.parseLong(this.f.getText());
        } catch (Exception ignored) {
        }
        val += delta;
        if (val < this.o) {
            val = this.o;
        } else if (val > this.p) {
            val = this.p;
        }
        this.f.setText(val + "");
    }

    private void e() {
        if (this.q != null) {
            this.q.a(this.f.getText(), this.r);
        }
        if (avc.b(this.b, 500)) {
            this.setVisible(false);
        }
    }

    public void a(String title, Object payload, long minVal, long maxVal, f callback) {
        this.o = minVal;
        this.p = maxVal;
        this.l.setVisible(true);
        this.m.setVisible(true);
        this.k = true;
        this.f.setTextFieldFilter(this.c);
        this.r = payload;
        this.q = callback;
        this.f.setText("");
        this.e.setText(UiPalette.normalizeMarkupTags(title));
        this.toFront();
        this.setVisible(true);
        if (this.d != null) this.d.setKeyboardFocus(this.f);
        this.f.setAlignment(Align.center);
        this.f.setPasswordMode(false);
    }

    public void a(String title, Object payload, f callback) {
        this.l.setVisible(false);
        this.m.setVisible(false);
        this.k = false;
        this.f.setTextFieldFilter(null);
        this.r = payload;
        this.q = callback;
        this.f.setText("");
        this.e.setText(UiPalette.normalizeMarkupTags(title));
        this.toFront();
        this.setVisible(true);
        if (this.d != null) this.d.setKeyboardFocus(this.f);
        this.f.setAlignment(Align.left);
        this.f.setPasswordMode(false);
    }

    public void b(String title, Object payload, f callback) {
        this.l.setVisible(false);
        this.m.setVisible(false);
        this.k = false;
        this.f.setTextFieldFilter(null);
        this.r = payload;
        this.q = callback;
        this.f.setText("");
        this.e.setText(UiPalette.normalizeMarkupTags(title));
        this.toFront();
        this.setVisible(true);
        if (this.d != null) this.d.setKeyboardFocus(this.f);
        this.f.setAlignment(Align.left);
        this.f.setPasswordMode(true);
        this.f.setPasswordCharacter('*');
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        this.h.a(this.j.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
        super.draw(batch, parentAlpha);
    }

    @Override
    public void setVisible(boolean visible) {
        this.clearActions();
        if (visible) {
            this.b = System.currentTimeMillis();
            this.f();
        }
        super.setVisible(visible);
    }

    private void f() {
        this.setParent(null);
        if (this.d != null) {
            this.d.getActors().removeValue(this, true);
        }
        com.badlogic.gdx.Screen scr = xk.a.getScreen();
        if (!(scr instanceof ajy)) {
            return;
        }
        this.d = ((ajy) scr).w();
        this.h.a(this.d.getBatch());
        this.d.addActor(this);
        this.addAction(Actions.sequence(
            Actions.moveTo(this.getX(), this.getHeight() / 3.0f - 20.0f),
            Actions.moveTo(this.getX(), this.getHeight() / 3.0f, 0.5f, Interpolation.swingOut)
        ));
    }

    public interface f {
        void a(String text, Object payload);
    }

    static class a extends akz {
        private ada b = new ada("mainimg/19", "mainimg/20", "mainimg/21", false);

        public a(acw graphics) {
            super(graphics);
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            if (this.isPressed()) {
                this.a.a(akx.a.b);
            }
            this.a.a(this.b, this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
            this.a.a(
                aeh.g,
                "Xác nhận",
                this.getX() + this.getWidth() / 2.0f,
                this.getY() + this.getHeight() * 0.5f + 1.5f,
                acv.e,
                UiPalette.SIZE_BTN,
                Color.WHITE
            );
            this.a.d();
            super.draw(batch, parentAlpha);
        }
    }

    static class c extends akz {
        private ada b = new ada("mainimg/28", "mainimg/29", "mainimg/30", false);

        public c(acw graphics) {
            super(graphics);
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            if (this.isPressed()) {
                this.a.a(akx.a.b);
            }
            this.a.a(this.b, this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
            this.a.a(
                aeh.g,
                "Hủy bỏ",
                this.getX() + this.getWidth() / 2.0f,
                this.getY() + this.getHeight() * 0.5f + 1.5f,
                acv.e,
                UiPalette.SIZE_BTN,
                Color.WHITE
            );
            this.a.d();
            super.draw(batch, parentAlpha);
        }
    }

    static class b extends akz {
        private acx b = acx.a("mainimg/76");

        public b(acw graphics) {
            super(graphics);
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            if (this.isPressed()) {
                this.a.a(akx.a.b);
            }
            this.a.b(this.b, this.getX(), this.getY(), this.getWidth(), this.getHeight(), 0.0f, acv.g);
            this.a.d();
            super.draw(batch, parentAlpha);
        }
    }

    static class d extends akz {
        private acx b = acx.a("mainimg/118");

        public d(acw graphics) {
            super(graphics);
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            if (this.isPressed()) {
                this.a.a(akx.a.b);
            }
            this.a.b(this.b, this.getX(), this.getY(), this.getWidth(), this.getHeight(), 0.0f, acv.g);
            this.a.d();
            super.draw(batch, parentAlpha);
        }
    }

    static class e extends akz {
        private acx b = acx.a("mainimg/75");

        public e(acw graphics) {
            super(graphics);
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            if (this.isPressed()) {
                this.a.a(akx.a.b);
            }
            this.a.b(this.b, this.getX(), this.getY(), this.getWidth(), this.getHeight(), 0.0f, acv.g);
            this.a.d();
            super.draw(batch, parentAlpha);
        }
    }
}
