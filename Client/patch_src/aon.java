import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.ui.Button;
import com.badlogic.gdx.scenes.scene2d.ui.ButtonGroup;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;

/**
 * PetInfoTab (aon): 4 sub-tab cân đối [Thông tin] | [Cộng điểm] | [Kỹ năng] | [Trạng thái].
 * Dùng font viền aeh.g >= 24pt và màu UiPalette (bỏ hẳn aeh.e nâu trên nền nâu tối).
 */
public class aon extends aly {
    private Table a;
    private Group b;
    private aok c;
    private PetStatUpgradeTab statTab;
    private aoi d;
    private aoj e;
    private Button f;
    private Button statBtn;
    private Button g;
    private Button i;

    public aon(acw graphics) {
        super(graphics);
        this.a();
    }

    private void a() {
        this.top();
        this.a = new auh(this.h) {
            private final acy bg = acy.a("mainimg/46", 20);

            @Override
            public void draw(Batch batch, float parentAlpha) {
                this.h.d();
                this.h.a(this.bg.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
                super.draw(batch, parentAlpha);
            }
        };
        this.a.left().padLeft(5.0f).padRight(5.0f);
        this.add(this.a).height(66.0f).expandX().fill().padBottom(10.0f).row();

        this.b = new Group();
        this.add(this.b).grow();

        this.c = new aok(this.h);
        this.c.setFillParent(true);
        this.b.addActor(this.c);

        this.statTab = new PetStatUpgradeTab(this.h);
        this.statTab.setFillParent(true);
        this.statTab.setVisible(false);
        this.b.addActor(this.statTab);

        this.d = new aoi(this.h);
        this.d.setFillParent(true);
        this.d.setVisible(false);
        this.b.addActor(this.d);

        this.e = new aoj(this.h);
        this.e.setFillParent(true);
        this.e.setVisible(false);
        this.b.addActor(this.e);

        ButtonGroup<Button> grp = new ButtonGroup<Button>();
        this.f = addSubTab(grp, "Thông tin", new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                showPane(0);
            }
        });
        this.statBtn = addSubTab(grp, "Cộng điểm", new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                showPane(1);
            }
        });
        this.g = addSubTab(grp, "Kỹ năng", new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                showPane(2);
            }
        });
        this.i = addSubTab(grp, "Trạng thái", new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                showPane(3);
            }
        });
        this.f.setChecked(true);
    }

    private Button addSubTab(ButtonGroup<Button> grp, String title, ClickListener listener) {
        SubTabBtn btn = new SubTabBtn(this.h, title);
        grp.add(btn);
        this.a.add(btn).height(58.0f).expandX().fillX().uniformX();
        btn.addListener(listener);
        return btn;
    }

    private void showPane(int paneIdx) {
        this.c.setVisible(paneIdx == 0);
        this.statTab.setVisible(paneIdx == 1);
        this.d.setVisible(paneIdx == 2);
        this.e.setVisible(paneIdx == 3);
        float dt = Gdx.graphics.getDeltaTime();
        if (paneIdx == 0) {
            this.c.a(dt);
            this.c.b(dt);
        } else if (paneIdx == 1) {
            this.statTab.a(dt);
            this.statTab.b(dt);
        } else if (paneIdx == 2) {
            this.d.a(dt);
        } else {
            this.e.a(dt);
        }
    }

    @Override
    public void b(float dt) {
        if (this.c.isVisible()) {
            this.c.b(dt);
        }
        if (this.statTab.isVisible()) {
            this.statTab.b(dt);
        }
    }

    @Override
    public void a(float dt) {
        this.c.a(abh.ab());
        this.c.a(afz.d);
        this.statTab.a(dt);
        this.d.a(dt);
        this.e.a(dt);
    }

    static aok a(aon tab) {
        return tab.c;
    }

    static aoi b(aon tab) {
        return tab.d;
    }

    static aoj c(aon tab) {
        return tab.e;
    }

    private static final class SubTabBtn extends akz {
        private final acy activeBg = acy.a("mainimg/50", 20);
        private final String label;

        SubTabBtn(acw graphics, String label) {
            super(graphics);
            this.label = (label != null) ? label : "";
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            this.a.d();
            if (this.isChecked()) {
                this.a.a(this.activeBg.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
            }
            float ps = UiCrispUtil.physScale(this);
            this.a.a(
                aeh.g,
                this.label,
                UiCrispUtil.snap(this.getX() + this.getWidth() * 0.5f, ps),
                UiCrispUtil.snap(this.getY() + this.getHeight() * 0.5f, ps),
                acv.e,
                UiPalette.SIZE_BTN,
                this.isChecked() ? UiPalette.GOLD : UiPalette.WHITE
            );
            this.a.d();
        }
    }
}
