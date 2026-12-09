import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import com.badlogic.gdx.scenes.scene2d.ui.ButtonGroup;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.github.tommyettinger.textra.Font;
import com.github.tommyettinger.textra.TextraLabel;

/**
 * MiniPanel (aoa in tlr103):
 *  - Hộp theo dõi nhanh ở mép trái màn hình.
 *  - Đã xóa sạch tab [Tổ đội], chỉ giữ duy nhất [Nhiệm vụ] gọn gàng.
 */
public class aoa extends Table {
    private static final int b = ye.j - 597;
    private acw e;
    private boolean f = false;
    private float g;
    private float h = 120.0f;
    private acy i;
    private boolean j = true;
    private float k;
    private float l;
    private ButtonGroup<a> m = new ButtonGroup<a>();
    private a n;
    private final Group p;
    private aly q;
    private c r;
    private boolean autoOpenedOnce = false;

    public aoa(acw graphics) {
        this.top().pad(10.0f);
        this.e = graphics;
        this.setSize(317.0f, 210.0f);
        this.setPosition(-337.0f, (float) b);
        this.i = acy.a("mainimg/95", 12);
        this.p = new Group();
        this.setTouchable(Touchable.enabled);
        this.addListener(new ClickListener() {
            @Override
            public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
                aoa.this.g = 0.0f;
                return true;
            }
        });
        this.f();
    }

    private void f() {
        this.add(this.p).expand().fill();

        this.r = new c(this.e);
        this.r.setFillParent(true);
        this.n = new a(this, this.e, "Nhiệm vụ", this.p, this.r);
        this.n.setSize(134.0f, 52.0f);
        this.n.setPosition(55.0f, 218.0f);
        this.m.add(this.n);
        this.n.setChecked(true);
        this.addActor(this.n);

        this.r.setVisible(this.p.getChildren().isEmpty());
        this.p.addActor(this.r);
        if (this.q == null) {
            this.q = this.r;
        }
    }

    @Override
    public void setPosition(float x, float y) {
        this.k = x;
        this.l = y;
        super.setPosition(x, y);
    }

    public void a() {
        if (this.f) {
            this.c();
        } else {
            this.b();
        }
    }

    public void a(float dt) {
        if (!this.f) {
            return;
        }
        this.g += dt;
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        this.e.a(this.i.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
        super.draw(batch, parentAlpha);
    }

    public void b() {
        if (this.f) {
            return;
        }
        this.clearActions();
        this.f = true;
        this.e();
        this.addAction(Actions.sequence(
            Actions.run(new Runnable() {
                @Override
                public void run() {
                    aoa.this.setVisible(true);
                }
            }),
            Actions.moveTo(20.0f, (float) b, 0.5f, Interpolation.swingOut)
        ));
        this.g = 0.0f;
    }

    public void c() {
        if (!this.f) {
            return;
        }
        this.clearActions();
        this.f = false;
        this.addAction(Actions.sequence(
            Actions.moveTo(-this.getWidth() - 20.0f, (float) b, 0.5f, Interpolation.swingIn),
            Actions.run(new Runnable() {
                @Override
                public void run() {
                    aoa.this.setVisible(false);
                }
            })
        ));
    }

    public boolean d() {
        return this.f;
    }

    public void e() {
        if (this.q != null) {
            this.q.a(Gdx.graphics.getDeltaTime());
        }
        if (!this.autoOpenedOnce && hasActiveMainQuest()) {
            this.autoOpenedOnce = true;
            if (!this.f) {
                this.b();
            }
        }
    }

    private static boolean hasActiveMainQuest() {
        aim qInfo = afz.ce;
        return qInfo != null && qInfo.e != null && qInfo.c != null && !qInfo.c.trim().isEmpty();
    }

    static float a(aoa panel, float val) {
        panel.g = val;
        return val;
    }

    static aly a(aoa panel, aly tab) {
        panel.q = tab;
        return tab;
    }

    static aly a(aoa panel) {
        return panel.q;
    }

    static class a extends akz {
        private final ada b;
        private final ada c;
        private final String d;

        public a(final aoa owner, acw graphics, String title, final Group container, final aly tabContent) {
            super(graphics);
            this.b = new ada("mainimg/19", "mainimg/20", "mainimg/21", false);
            this.c = new ada("mainimg/31", "mainimg/32", "mainimg/33", false);
            this.d = title;
            this.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    if (tabContent.isVisible()) {
                        return;
                    }
                    for (Actor child : container.getChildren()) {
                        child.setVisible(false);
                    }
                    tabContent.setVisible(true);
                    aoa.a(owner, tabContent);
                    aoa.a(owner).b();
                    owner.e();
                }
            });
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            this.a.d();
            if (this.isPressed()) {
                this.a.a(akx.a.b);
            }
            this.a.a(this.isChecked() ? this.b : this.c, this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
            this.a.d();
            this.a.a(
                aeh.g,
                this.d,
                UiCrispUtil.snap(this, this.getX() + this.getWidth() / 2.0f),
                UiCrispUtil.snap(this, this.getY() + (this.getHeight() * 5.0f) / 9.0f),
                acv.e,
                24.0f,
                Color.WHITE
            );
        }
    }

    static class c extends aly {
        private TextraLabel a;
        private TextraLabel b;
        private TextraLabel c;

        public c(acw graphics) {
            super(graphics);
            this.a();
        }

        private void a() {
            Table tbl = new Table();
            tbl.top().left();
            ScrollPane sp = avb.c(tbl, false);
            sp.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    if (xk.a != null && xk.a.a() != null && xk.a.a().k() != null) {
                        xk.a.a().k().z();
                    }
                }
            });
            this.add(sp).expand().fill();

            Font fTitle = aeh.a(aeh.g, (int) UiPalette.SIZE_STAT, 1.85f);
            Font fSub = aeh.a(aeh.g, (int) UiPalette.SIZE_DESC, 1.85f);
            Font fHint = aeh.a(aeh.g, (int) UiPalette.SIZE_DESC, 1.85f);

            this.a = new TextraLabel("", fTitle);
            this.a.setWrap(true);
            this.a.setAlignment(10);
            tbl.add(this.a).expandX().fillX().top().left().pad(2.0f, 10.0f, 4.0f, 10.0f).row();

            this.b = new TextraLabel("", fSub);
            this.b.setWrap(true);
            this.b.setAlignment(10);
            tbl.add(this.b).expandX().fillX().top().left().pad(4.0f, 10.0f, 4.0f, 10.0f).row();

            this.c = new TextraLabel("", fHint);
            this.c.setWrap(true);
            this.c.setAlignment(10);
            tbl.add(this.c).expandX().fillX().top().left().pad(6.0f, 10.0f, 10.0f, 10.0f);
        }

        @Override
        public void a(float dt) {
            aim qInfo = afz.ce;
            ain task = (qInfo != null) ? qInfo.e : null;
            if (task == null) {
                this.a.setText("");
                this.b.setText("");
                this.c.setText("");
                return;
            }
            this.a.setText((qInfo.c != null && !qInfo.c.isEmpty()) ? UiPalette.TAG_GOLD + qInfo.c : "");
            String progress = task.d > 1 ? (" " + UiPalette.TAG_GOLD + "(" + task.e + "/" + task.d + ")") : "";
            this.b.setText((task.b != null ? UiPalette.TAG_WHITE + task.b : "") + progress);
            this.c.setText((task.c != null && !task.c.trim().isEmpty()) ? UiPalette.TAG_GREEN + "Gợi ý: " + task.c : "");
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            super.draw(batch, parentAlpha);
        }
    }
}
