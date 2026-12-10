import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Button;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.Window;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.utils.NinePatchDrawable;
import com.badlogic.gdx.utils.Align;
import com.github.tommyettinger.textra.TextraLabel;

/**
 * PopupShortcutItem (auc in tlr103):
 *  - Fixes title Align.top (2) -> Align.center (1) with compact 1.08f lineHeight.
 */
public class auc extends Window {
    private static auc a;

    private acw b = new acw();
    private Stage c;
    private TextraLabel d;
    private Button e;
    private Button f;
    private Button g;
    private agh h;

    public static auc a() {
        if (a == null) {
            a = new auc();
        }
        return a;
    }

    public auc() {
        super("", new Window.WindowStyle(aeh.g, Color.WHITE, new NinePatchDrawable(acy.a("mainimg/43", 12).a())));
        this.pad(15.0f, 20.0f, 20.0f, 20.0f);
        this.setSize(700.0f, 200.0f);
        this.setPosition((float) (ye.i / 2) - this.getWidth() / 2.0f, (float) (ye.j / 2) - this.getHeight() / 2.0f);
        this.e();
        this.setTouchable(Touchable.enabled);
        this.setVisible(false);
    }

    private void e() {
        Table topTable = new Table();
        topTable.top();
        this.add(topTable).expand().fill();

        this.d = new TextraLabel("[white]Chọn phím tắt", aeh.a(aeh.g, (int) UiPalette.SIZE_TITLE, Color.WHITE, 1.08f));
        this.d.setAlignment(Align.center);
        topTable.add(this.d).expandX().fillX();

        this.e = new alg(this.b, aeh.g, 24, "Phím tắt 1");
        this.e.setSize(180.0f, 49.0f);
        this.e.setPosition(45.0f, 45.0f);
        this.addActor(this.e);
        this.e.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                auc.this.a(0);
            }
        });

        this.f = new alg(this.b, aeh.g, 24, "Phím tắt 2");
        this.f.setSize(180.0f, 49.0f);
        this.f.setPosition(this.getWidth() / 2.0f - this.f.getWidth() / 2.0f, 45.0f);
        this.addActor(this.f);
        this.f.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                auc.this.a(1);
            }
        });

        this.g = new alg(this.b, aeh.g, 24, "Phím tắt 3");
        this.g.setSize(180.0f, 49.0f);
        this.g.setPosition(this.getWidth() - this.g.getWidth() - 45.0f, 45.0f);
        this.addActor(this.g);
        this.g.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                auc.this.a(2);
            }
        });
    }

    public Button b() {
        return this.e;
    }

    public agh c() {
        return this.h;
    }

    private void a(int slotIdx) {
        if (this.h != null && !this.h.b()) {
            adz.a().d(this.h.b, slotIdx);
        }
        this.d();
    }

    public void a(agh item) {
        this.h = item;
        this.setVisible(true);
    }

    public void d() {
        this.setVisible(false);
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
