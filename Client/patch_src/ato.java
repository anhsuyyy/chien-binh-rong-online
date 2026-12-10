import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Align;
import com.github.tommyettinger.textra.TextraLabel;

/**
 * PopupConfirm (ato, ato$a, ato$b, ato$c in tlr103):
 *  - Upgrades "Xác nhận" & "Hủy bỏ" buttons from 23pt + 3.0f Saira-Bold offset to 26pt centered on mainimg/19..21 & 28..30 (+1.5f).
 *  - Normalizes confirmation message tags and enforces crisp [1.32..1.42] line spacing.
 */
public class ato extends auh {
    private static ato a;

    private Stage b;
    private TextraLabel c;
    private a d;
    private b e;
    private acy f = acy.a("mainimg/43", 20);
    private c g;
    private Object i;

    public static ato a() {
        if (a == null) {
            a = new ato(xk.a.a().x());
        }
        return a;
    }

    public ato(acw graphics) {
        super(graphics);
        this.setSize(640.0f, 309.0f);
        this.setPosition((float) (ye.i / 2) - this.getWidth() / 2.0f, (float) (ye.j / 2) - this.getHeight() / 2.0f);
        this.b();
        this.setTouchable(Touchable.enabled);
        this.setVisible(false);
    }

    private void b() {
        this.pad(30.0f);
        Table msgTable = new Table();
        this.c = new TextraLabel("", aeh.a(aeh.g, 26, Color.WHITE, 2.15f));
        this.c.setWrap(true);
        this.c.setAlignment(Align.center);
        msgTable.add(this.c).grow().padBottom(10.0f);
        ScrollPane sp = avb.d(msgTable, false);
        this.add(sp).height(200.0f).expandX().fill().colspan(2).padBottom(10.0f).row();

        this.e = new b(this.h);
        this.add(this.e).height(49.0f).expandX().maxWidth(126.0f).fill().padRight(10.0f).right().uniform();

        this.d = new a(this.h);
        this.add(this.d).height(49.0f).expandX().maxWidth(126.0f).fill().padLeft(10.0f).left().uniform();

        this.d.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                ato.a().c();
            }
        });
        this.e.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                ato.a().setVisible(false);
            }
        });
    }

    private void c() {
        if (this.g != null) {
            this.g.a(this.i);
        }
        this.setVisible(false);
    }

    public void a(String message, Object payload, c callback) {
        this.c.setText(UiPalette.normalizeMarkupTags(message));
        this.i = payload;
        this.g = callback;
        this.toFront();
        this.setVisible(true);
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        this.h.a(this.f.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
        super.draw(batch, parentAlpha);
    }

    @Override
    public void setVisible(boolean visible) {
        this.clearActions();
        if (visible) {
            this.d();
        }
        super.setVisible(visible);
    }

    private void d() {
        this.setParent(null);
        if (this.b != null) {
            this.b.getActors().removeValue(this, true);
        }
        com.badlogic.gdx.Screen scr = xk.a.getScreen();
        if (!(scr instanceof ajy)) {
            return;
        }
        this.b = ((ajy) scr).w();
        this.h.a(this.b.getBatch());
        this.b.addActor(this);
        this.addAction(Actions.sequence(
            Actions.moveTo(this.getX(), this.getHeight() / 3.0f - 20.0f),
            Actions.moveTo(this.getX(), this.getHeight() / 3.0f, 0.5f, Interpolation.swingOut)
        ));
    }

    public interface c {
        void a(Object obj);
    }

    static class a extends akz {
        private ada b = new ada("mainimg/19", "mainimg/20", "mainimg/21", false);

        public a(acw graphics) {
            super(graphics);
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            this.a.d();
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

    static class b extends akz {
        private ada b = new ada("mainimg/28", "mainimg/29", "mainimg/30", false);

        public b(acw graphics) {
            super(graphics);
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            this.a.d();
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
}
