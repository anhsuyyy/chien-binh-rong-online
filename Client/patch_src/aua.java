import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import com.badlogic.gdx.scenes.scene2d.ui.Button;
import com.badlogic.gdx.scenes.scene2d.ui.ButtonGroup;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Pool;
import com.github.tommyettinger.textra.TextraLabel;

/**
 * PopupSelectItem (aua & aua$a in tlr103):
 *  - Fixes header label Align.top (2) -> Align.center (1) with crisp outlined aeh.g and 26pt Đồng ý button.
 */
public class aua extends auh {
    private static aua a;

    private Pool<all> b = new Pool<all>() {
        private ButtonGroup<Button> btnGroup = new ButtonGroup<Button>();
        final atq.a selectAction = new atq.a(amc.ATQ_BTN_ORANGE, "Chọn") {
            @Override
            public void a(agh item) {
                aua.this.d();
            }
        };

        @Override
        protected all newObject() {
            final all slot = new all(aua.this.h);
            slot.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    aua.this.j = slot.a();
                    atq.a().a(selectAction, aua.this, slot.a(), amc.ATQ_MODE_C, selectAction);
                }
            });
            this.btnGroup.add(slot);
            return slot;
        }
    };

    private acy c = acy.a("mainimg/43", 15);
    private Stage d;
    private TextraLabel e;
    private Table f;
    private Button g;
    private a i;
    private agh j;

    public static aua a() {
        if (a == null) {
            a = new aua(xk.a.a().x());
        }
        return a;
    }

    public aua(acw graphics) {
        super(graphics);
        this.c();
        this.setVisible(false);
    }

    private void c() {
        this.setSize(600.0f, 500.0f);
        this.top();
        this.e = new TextraLabel("", aeh.a(aeh.g, 32, Color.WHITE, 1.08f));
        this.e.setWrap(true);
        this.e.setAlignment(Align.center);
        this.add(this.e).minHeight(40.0f).expandX().fill().row();

        this.f = new Table().top().left();
        ScrollPane sp = avb.c(this.f, false);
        this.add(sp).grow().pad(10.0f).row();

        this.g = new alg(this.h, aeh.g, (int) UiPalette.SIZE_BTN, "Đồng ý");
        this.g.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                aua.this.d();
            }
        });
        this.add(this.g).size(150.0f, 49.0f).padBottom(15.0f);
    }

    private void d() {
        if (this.i != null && this.j != null && !this.j.b()) {
            this.i.a(this.j);
        }
        this.b();
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        this.h.a(this.c.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
        super.draw(batch, parentAlpha);
    }

    public void a(String title, Array<agh> items, a callback) {
        this.i = callback;
        this.e.setText(UiPalette.normalizeMarkupTags(title));
        for (Actor child : this.f.getChildren()) {
            if (child instanceof all) {
                this.b.free((all) child);
            }
        }
        this.f.clear();
        for (agh item : items) {
            all slot = this.b.obtain();
            slot.a(item);
            this.f.add(slot).size(100.0f).pad(8.0f);
            if (this.f.getChildren().size % 5 == 0) {
                this.f.row();
            }
            if (this.j == null) {
                slot.setChecked(true);
                this.j = item;
            }
        }
        this.setVisible(true);
    }

    public void b() {
        this.clearActions();
        this.j = null;
        this.setVisible(false);
    }

    @Override
    public void setVisible(boolean visible) {
        this.clearActions();
        if (visible) {
            this.e();
        }
        super.setVisible(visible);
    }

    private void e() {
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
        this.clearActions();
        this.setPosition((float) (ye.i / 2) - this.getWidth() / 2.0f, 100.0f);
        this.addAction(Actions.sequence(Actions.moveBy(0.0f, 50.0f, 0.5f, Interpolation.swingOut)));
    }

    public interface a {
        void a(agh item);
    }
}
