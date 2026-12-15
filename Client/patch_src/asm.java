import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.ui.Button;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Pool;
import com.github.tommyettinger.textra.TextraLabel;

/**
 * GhepCaiTrangDeTuTab (asm in tlr103, cmd=112):
 *  - Pet Costume Soul (#458) tab with Zero-GC state updates, progressive Stone/Gold cost display,
 *    20-Gem unsocket confirm dialog, and UiPalette >= 24pt typography (fixed legacy 23pt).
 */
public class asm extends aly {
    private amg a;
    private amc b;
    private a c;

    public asm(acw graphics) {
        super(graphics);
        this.d();
    }

    private void d() {
        this.a = new amg(this.h);
        this.c = new a(this.h);
        this.a.a.add(this.c).expand().fill();
        this.add(this.a).expand().fill().uniform();
        this.b = new amc(this.h, amc.b.o);
        this.add(this.b).expand().fill().uniform().padLeft(26.0f);
    }

    public a a() {
        return this.c;
    }

    @Override
    public void a(float dt) {
        this.a.a(dt);
        this.b.a(dt);
    }

    public amc c() {
        return this.b;
    }

    public static class a extends aly {
        private final Pool<all> b;
        private final acy c = acy.a("mainimg/46", 12);
        private final acx d = acx.a("mainimg/bgarrow");
        private final CostumeSoulUiHelper.UiState uiState = new CostumeSoulUiHelper.UiState();
        private all e;
        private all f;
        private TextraLabel g;
        private Table i;
        private Button j;

        public a(acw graphics) {
            super(graphics);
            this.b = CostumeSoulUiHelper.createEmbeddedPool(this.h, true);
            this.c();
        }

        public Button a() {
            return this.j;
        }

        private void c() {
            this.e = new all(this.h);
            this.e.a(UiPalette.TAG_WHITE + "Cải trang");
            this.e.setSize(115.0f, 115.0f);
            this.e.setPosition(83.0f, 369.0f);
            this.addActor(this.e);
            this.e.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    atq.a().a(atq.al, (Actor) a.this.e, a.this.e.a(), amc.ATQ_MODE_C, atq.al);
                }
            });

            this.f = new all(this.h);
            this.f.a(UiPalette.TAG_WHITE + "Linh hồn\nđệ tử");
            this.f.setSize(115.0f, 115.0f);
            this.f.setPosition(464.0f, 369.0f);
            this.addActor(this.f);
            this.f.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    atq.a().a(atq.al, (Actor) a.this.f, a.this.f.a(), amc.ATQ_MODE_C, atq.al);
                }
            });

            this.j = new ale(this.h, aeh.g, (int) UiPalette.SIZE_BTN, "Ghép");
            this.j.setSize(190.0f, 74.0f);
            this.j.setPosition(236.0f, 268.0f);
            this.j.setDisabled(true);
            this.addActor(this.j);
            this.j.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    if (a.this.j.isDisabled()) return;
                    adz.a().bc();
                }
            });

            this.g = new TextraLabel("", aeh.a(aeh.f, (int) UiPalette.SIZE_DESC, Color.WHITE, 2.15f));
            this.g.setAlignment(Align.center);
            this.g.setSize(615.0f, 76.0f);
            this.g.setPosition(23.5f, 184.0f);
            this.g.setWrap(true);
            this.addActor(this.g);

            CostumeSoulUiHelper.BackdropTable box = new CostumeSoulUiHelper.BackdropTable(this.h);
            box.setSize(635.0f, 165.0f);
            box.setPosition(13.5f, 13.5f);
            this.i = new Table();
            this.i.top().left();
            ScrollPane sp = avb.c(this.i, false);
            sp.setScrollingDisabled(true, false);
            box.add(sp).expand().fill().pad(5.0f);
            this.addActor(box);
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            this.h.d();
            this.h.a(this.c.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
            this.h.b(this.d, this.getX() + 266.0f, this.getY() + 409.07f, 0.0f, acv.g);
            super.draw(batch, parentAlpha);
            this.h.d();
        }

        @Override
        public void a(float dt) {
            afm data = afz.au;
            if (data == null) return;
            CostumeSoulUiHelper.syncTabState(
                this.uiState, true, data.a, data.b, data.c,
                this.e, this.f, this.j, this.g, this.i, this.b
            );
            if (data.d == 1) {
                data.d = -1;
                this.f.a(alr.b.obtain());
            }
        }
    }
}
