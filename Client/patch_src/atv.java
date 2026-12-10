import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import com.badlogic.gdx.scenes.scene2d.ui.Button;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.Window;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.utils.NinePatchDrawable;
import com.badlogic.gdx.utils.Align;
import com.github.tommyettinger.textra.TextraLabel;

/**
 * PopupMyPlayerDead (atv in tlr103):
 *  - Fixes death dialog label alignment from Align.top (2) to Align.center (1) with clean [1.32..1.42] line spacing.
 *  - Buttons inherit alj center alignment (alg/ali).
 */
public final class atv extends Window {
    private static atv a;

    private acw b = new acw();
    private Stage c;
    private TextraLabel d;
    private Button e;
    private Button f;
    private Button g;

    public static atv a() {
        if (a == null) {
            a = new atv();
        }
        return a;
    }

    public atv() {
        super("", new Window.WindowStyle(aeh.g, Color.WHITE, new NinePatchDrawable(acy.a("mainimg/43", 12).a())));
        this.pad(15.0f, 20.0f, 20.0f, 20.0f);
        this.setSize(800.0f, 200.0f);
        this.e();
        this.setVisible(false);
        this.setKeepWithinStage(false);
        this.setMovable(false);
    }

    private void e() {
        Table topTable = new Table();
        topTable.top();
        this.add(topTable).expand().fill();

        this.d = new TextraLabel("", aeh.a(aeh.g, 30, Color.WHITE, 2.15f));
        this.d.setWrap(true);
        this.d.setAlignment(Align.center);
        topTable.add(this.d).expandX().fillX();

        this.e = new alg(this.b, aeh.g, 24, "Chờ");
        this.e.setSize(230.0f, 49.0f);
        this.e.setPosition(40.0f, 40.0f);
        this.addActor(this.e);
        this.e.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                atv.this.d();
            }
        });

        this.f = new alg(this.b, aeh.g, 24, "Hồi sinh (1 ngọc)");
        this.f.setSize(230.0f, 49.0f);
        this.f.setPosition(this.getWidth() / 2.0f - this.f.getWidth() / 2.0f, 40.0f);
        this.addActor(this.f);
        this.f.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                adz.a().v();
            }
        });

        this.g = new ali(this.b, aeh.g, 24, "Quay về");
        this.g.setSize(230.0f, 49.0f);
        this.g.setPosition(this.getWidth() - this.g.getWidth() - 40.0f, 40.0f);
        this.addActor(this.g);
        this.g.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                atv.this.d();
                adz.a().w();
            }
        });
    }

    public void b() {
        if (abh.aa() == null) {
            return;
        }
        if (abh.aa().q() && !this.isVisible()) {
            this.c();
        }
        if (!abh.aa().q() && this.isVisible()) {
            this.d();
        }
    }

    public void a(String message) {
        this.d.setText(UiPalette.normalizeMarkupTags(message));
    }

    public void c() {
        this.clearActions();
        this.addAction(Actions.sequence(
            Actions.moveTo((float) (ye.i / 2) - this.getWidth() / 2.0f, -this.getHeight()),
            Actions.moveBy(0.0f, this.getHeight() + 100.0f, 0.2f, Interpolation.exp5)
        ));
        this.setVisible(true);
    }

    public void d() {
        this.clearActions();
        this.addAction(Actions.sequence(
            Actions.moveTo((float) (ye.i / 2) - this.getWidth() / 2.0f, -this.getHeight(), 0.2f, Interpolation.exp5),
            Actions.run(new Runnable() {
                @Override
                public void run() {
                    atv.this.setVisible(false);
                }
            })
        ));
    }

    @Override
    public void setVisible(boolean visible) {
        if (visible) {
            this.f();
        } else {
            this.g();
        }
        super.setVisible(visible);
    }

    private void f() {
        this.setParent(null);
        super.setVisible(false);
        if (this.c != null) {
            this.c.getActors().removeValue(this, true);
        }
        com.badlogic.gdx.Screen scr = xk.a.getScreen();
        if (!(scr instanceof ajy)) {
            return;
        }
        this.c = ((ajy) scr).w();
        this.b.a(this.c.getBatch());
        this.c.addActor(this);
    }

    private void g() {
        if (this.c != null) {
            this.c.setKeyboardFocus(null);
        }
    }
}
