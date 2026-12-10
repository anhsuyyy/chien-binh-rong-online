import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Pool;
import com.github.tommyettinger.textra.TextraLabel;

/**
 * PopupNpc (aty & aty$a in tlr103):
 *  - Fixes NPC menu option buttons (Nói chuyện, Hồi phục, Đóng, etc.) clinging to top edge:
 *    replaces Align.top (2) & padTop(10f) with Align.center (1) + compact 1.08f lineHeight centered in bright face.
 *  - Normalizes legacy color markup tags and enforces UiPalette >= 24pt with dark outline (aeh.g).
 */
public class aty extends auh {
    private static aty b;

    private Pool<a > c = new Pool<a>() {
        @Override
        protected a newObject() {
            return new a(xk.a.a().x());
        }
    };
    private Stage d;
    private acx e = acx.a("mainimg/bgnpc");
    private TextraLabel f;
    private Table g;
    private ScrollPane i;
    private TextraLabel j;
    private acx k = acx.a(555555);
    private ScrollPane l;
    private Table m;
    private boolean n;
    public ahw a;

    public static aty a() {
        if (b == null) {
            b = new aty(xk.a.a().x());
        }
        return b;
    }

    public aty(acw graphics) {
        super(graphics);
        this.setSize((float) ye.i, 390.0f);
        this.setTouchable(Touchable.enabled);
        this.addListener(new ClickListener() {
            @Override
            public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
                return true;
            }
        });
        this.c();
        this.setVisible(false);
    }

    private void c() {
        this.f = new TextraLabel("", aeh.a(aeh.g, (int) UiPalette.SIZE_TITLE, Color.WHITE, 1.08f));
        this.f.setAlignment(Align.left);
        this.f.setPosition(438.0f, 326.0f);
        this.f.setHeight(34.0f);
        this.addActor(this.f);

        this.g = new Table();
        this.j = new TextraLabel("", aeh.a(aeh.g, 26, Color.WHITE, 2.0f));
        this.j.setWrap(true);
        this.j.setAlignment(Align.topLeft);
        this.g.add(this.j).expand().fill();

        this.i = avb.d(this.g, false);
        this.i.setSize(1400.0f, 160.0f);
        this.i.setPosition(438.0f, 142.0f);
        this.addActor(this.i);

        this.m = new Table();
        this.m.top().left();
        this.l = avb.d(this.m, false);
        this.l.setSize(1470.0f, 128.0f);
        this.l.setPosition(438.0f, 0.0f);
        this.addActor(this.l);
    }

    @Override
    public void setVisible(boolean visible) {
        if (visible) {
            this.d();
        } else {
            this.n = false;
        }
        super.setVisible(visible);
    }

    private void d() {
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
    }

    public void a(boolean unused, int npcTempId, String avatar, String npcName, String dialogue, String... options) {
        this.a = ahw.a(npcTempId);
        this.n = false;
        this.clearActions();
        this.addAction(Actions.moveTo(this.getX(), 0.0f));
        this.k = acx.a(avatar);

        String cleanName = UiPalette.normalizeMarkupTags(npcName);
        if (!cleanName.isEmpty() && cleanName.indexOf('[') < 0) {
            cleanName = UiPalette.TAG_GOLD + cleanName + "[reset]";
        }
        this.f.setText(cleanName);
        this.j.setText(UiPalette.normalizeMarkupTags(dialogue));

        for (Actor child : this.m.getChildren()) {
            child.clearActions();
            if (child instanceof a) {
                this.c.free((a) child);
            }
        }
        this.m.clear();

        if (options != null && options.length != 0) {
            for (int idx = 0; idx < options.length; idx++) {
                a btn = this.c.obtain();
                btn.b = idx;
                btn.a(options[idx]);
                this.m.add(btn).size(360.0f, 95.0f).padRight(10.0f);
            }
        } else {
            a closeBtn = this.c.obtain();
            closeBtn.b = -1;
            closeBtn.a("Đóng");
            this.m.add(closeBtn).size(360.0f, 95.0f).padRight(10.0f);
        }

        this.m.layout();
        for (int idx = 0; idx < this.m.getChildren().size; idx++) {
            Actor btn = this.m.getChildren().get(idx);
            btn.addAction(Actions.sequence(
                Actions.moveTo(btn.getX(), -200.0f),
                Actions.delay((float) idx * 0.1f),
                Actions.moveTo(btn.getX(), 32.0f, 0.2f, Interpolation.circle)
            ));
        }
        this.setVisible(true);
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        this.h.b(this.e, this.getX(), this.getY(), this.getWidth(), this.getHeight(), 0.0f, acv.g);
        this.h.b(this.k, 200.0f, this.getY() + 350.0f, 0.0f, acv.e);
        super.draw(batch, parentAlpha);
    }

    public void b() {
        if (this.n) {
            return;
        }
        this.n = true;
        if (this.m != null && !this.m.getChildren().isEmpty()) {
            this.clearActions();
            this.addAction(Actions.sequence(
                Actions.moveTo(this.getX(), -this.getHeight() * 2.0f, 0.2f, Interpolation.exp5In),
                Actions.run(new Runnable() {
                    @Override
                    public void run() {
                        aty.a().setVisible(false);
                    }
                })
            ));
        } else {
            this.setVisible(false);
        }
    }

    public a a(int index) {
        if (index < 0 || index > this.m.getChildren().size - 1) {
            return null;
        }
        return (a) this.m.getChild(index);
    }

    public static class a extends akz {
        private int b;
        private TextraLabel c;
        private String d;
        private ada e = new ada("mainimg/25", "mainimg/26", "mainimg/27", false);
        private ada f = new ada("mainimg/37", "mainimg/38", "mainimg/39", false);

        public a(acw graphics) {
            super(graphics);
            this.c = new TextraLabel("", aeh.a(aeh.g, 28, Color.WHITE, 1.08f));
            this.c.setWrap(true);
            this.c.setAlignment(Align.center);
            this.add(this.c).center().padLeft(10.0f).padRight(10.0f).padBottom(5.0f).grow();
            this.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    a.this.b();
                }
            });
        }

        private void b() {
            if (this.b != -1) {
                adz.a().z(this.b);
            }
            aty.a().addAction(Actions.sequence(
                Actions.delay(0.01f),
                Actions.run(new Runnable() {
                    @Override
                    public void run() {
                        aty.a().b();
                    }
                })
            ));
        }

        public void a(String text) {
            this.d = text;
            this.c.setText(UiPalette.normalizeMarkupTags(text));
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            this.a.d();
            this.a.a(1.0f, 1.0f, 1.0f, parentAlpha);
            this.a.a(this.isPressed() ? this.f : this.e, this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
            super.draw(batch, parentAlpha);
        }

        public String a() {
            return this.d;
        }
    }
}
