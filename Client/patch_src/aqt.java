import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.ui.Button;
import com.badlogic.gdx.scenes.scene2d.ui.ButtonGroup;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.ObjectSet;
import com.badlogic.gdx.utils.Pool;
import com.github.tommyettinger.textra.TextraLabel;
import java.util.Iterator;

/**
 * Patched TuDongTable (aqt in tlr103):
 *  - Preserves 100% original skill-slot 1..7 + "Không đánh người" + "Loại quái tàn sát" UI & getters.
 *  - Adds 3 new persistent checkboxes requested by user:
 *      + [Đánh Quái]
 *      + [Đánh Boss]
 *      + [Né Boss] (auto switches to a Boss-free zone or retreats away from Bosses)
 *  - Persists selected mob template across map reloads & game restarts!
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public class aqt extends aly {
    private Button a;
    private Button b;
    private Button c;
    private Button d;
    private Button e;
    private Button f;
    private Button g;
    private Button i;
    private Button chkAttackMob;
    private Button chkAttackBoss;
    private Button chkAvoidBoss;
    private Table innerRoot;
    private Table j;

    private Pool<a> k = new Pool<a>() {
        private ButtonGroup<a> group = new ButtonGroup();

        protected a a() {
            final a item = new a(aqt.this.h, "", 30.0f, 24.0f);
            this.group.add(item);
            item.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent inputEvent, float f2, float f3) {
                    if (abh.aa() != null && abh.aa().b(abj.class) != null) {
                        abh.aa().b(abj.class).a(item.g);
                    }
                    AutoSettingsExt.targetMobTemplateId = (item.g != null) ? item.g.a : -1;
                    AutoSettingsExt.saveAndSyncServer();
                }
            });
            return item;
        }

        @Override
        protected a newObject() {
            return this.a();
        }
    };

    public aqt(acw acw2) {
        super(acw2);
        AutoSettingsExt.ensureLoaded();
        this.m();
    }

    private Button makeSkillChk(final int slotIdx, String label) {
        Button btn = new ala(this.h, label, 30.0f, 24.0f);
        btn.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent inputEvent, float f2, float f3) {
                aek.ae[slotIdx] = !aek.ae[slotIdx];
                xk.a.a().k().ax();
                adz.a().a(aek.ae, aek.af);
            }
        });
        return btn;
    }

    private void m() {
        this.top().left();
        this.innerRoot = new Table();
        this.innerRoot.top().left().pad(22.0f, 28.0f, 22.0f, 28.0f);

        final float rowPad = 20.0f;

        this.a = makeSkillChk(0, "Tự động dùng kĩ năng ô 1");
        this.b = makeSkillChk(1, "Tự động dùng kĩ năng ô 2");
        this.c = makeSkillChk(2, "Tự động dùng kĩ năng ô 3");
        this.d = makeSkillChk(3, "Tự động dùng kĩ năng ô 4");
        this.e = makeSkillChk(4, "Tự động dùng kĩ năng ô 5");
        this.f = makeSkillChk(5, "Tự động dùng kĩ năng ô 6");
        this.g = makeSkillChk(6, "Tự động dùng kĩ năng ô 7");

        this.i = new ala(this.h, "Không đánh người", 30.0f, 24.0f);
        this.i.setChecked(aek.af);
        this.i.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent inputEvent, float f2, float f3) {
                aek.af = !aek.af;
                xk.a.a().k().ax();
                adz.a().a(aek.ae, aek.af);
            }
        });

        this.chkAttackMob = new ala(this.h, "Đánh Quái", 30.0f, 24.0f);
        this.chkAttackMob.setChecked(AutoSettingsExt.attackMob);
        this.chkAttackMob.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent inputEvent, float f2, float f3) {
                AutoSettingsExt.attackMob = !AutoSettingsExt.attackMob;
                aqt.this.chkAttackMob.setChecked(AutoSettingsExt.attackMob);
                AutoSettingsExt.saveAndSyncServer();
            }
        });

        this.chkAttackBoss = new ala(this.h, "Đánh Boss", 30.0f, 24.0f);
        this.chkAttackBoss.setChecked(AutoSettingsExt.attackBoss);
        this.chkAttackBoss.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent inputEvent, float f2, float f3) {
                AutoSettingsExt.attackBoss = !AutoSettingsExt.attackBoss;
                aqt.this.chkAttackBoss.setChecked(AutoSettingsExt.attackBoss);
                AutoSettingsExt.saveAndSyncServer();
            }
        });

        this.chkAvoidBoss = new ala(this.h, "Né Boss (Đổi khu an toàn)", 30.0f, 24.0f);
        this.chkAvoidBoss.setChecked(AutoSettingsExt.avoidBoss);
        this.chkAvoidBoss.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent inputEvent, float f2, float f3) {
                AutoSettingsExt.avoidBoss = !AutoSettingsExt.avoidBoss;
                aqt.this.chkAvoidBoss.setChecked(AutoSettingsExt.avoidBoss);
                AutoSettingsExt.saveAndSyncServer();
            }
        });

        this.innerRoot.add(this.a).size(this.a.getWidth(), this.a.getHeight()).expandX().uniform().padBottom(rowPad).left();
        this.innerRoot.add(this.b).size(this.b.getWidth(), this.b.getHeight()).expandX().uniform().padBottom(rowPad).left().row();

        this.innerRoot.add(this.c).size(this.c.getWidth(), this.c.getHeight()).expandX().uniform().padBottom(rowPad).left();
        this.innerRoot.add(this.d).size(this.d.getWidth(), this.d.getHeight()).expandX().uniform().padBottom(rowPad).left().row();

        this.innerRoot.add(this.e).size(this.e.getWidth(), this.e.getHeight()).expandX().uniform().padBottom(rowPad).left();
        this.innerRoot.add(this.f).size(this.f.getWidth(), this.f.getHeight()).expandX().uniform().padBottom(rowPad).left().row();

        this.innerRoot.add(this.g).size(this.g.getWidth(), this.g.getHeight()).expandX().uniform().padBottom(rowPad).left();
        this.innerRoot.add(this.i).size(this.i.getWidth(), this.i.getHeight()).expandX().uniform().padBottom(rowPad).left().row();

        this.innerRoot.add(this.chkAttackMob).size(this.chkAttackMob.getWidth(), this.chkAttackMob.getHeight()).expandX().uniform().padBottom(rowPad).left();
        this.innerRoot.add(this.chkAttackBoss).size(this.chkAttackBoss.getWidth(), this.chkAttackBoss.getHeight()).expandX().uniform().padBottom(rowPad).left().row();
        this.innerRoot.add(this.chkAvoidBoss).size(this.chkAvoidBoss.getWidth(), this.chkAvoidBoss.getHeight()).colspan(2).padBottom(rowPad).left().row();

        this.n();

        ScrollPane outerScroll = avb.c(this.innerRoot, false);
        outerScroll.setFadeScrollBars(false);
        this.add(outerScroll).expand().fill();
    }

    private void n() {
        auh box = new auh(this.h);
        this.j = new Table();
        ScrollPane scrollPane = avb.d(this.j, false);
        this.j.top().left();
        TextraLabel title = new TextraLabel("[#602B05FF]Loại quái tàn sát:", aeh.a(aeh.e, 28));
        title.setAlignment(10);
        box.add(title).expandX().height(30.0f).fill().padBottom(20.0f).row();
        box.add(scrollPane).grow();
        this.innerRoot.add(box).expandX().height(185.0f).colspan(2).fill();
    }

    @Override
    public void a(float f2) {
        AutoSettingsExt.ensureLoaded();
        this.a.setChecked(aek.ae[0]);
        this.b.setChecked(aek.ae[1]);
        this.c.setChecked(aek.ae[2]);
        this.d.setChecked(aek.ae[3]);
        this.e.setChecked(aek.ae[4]);
        this.f.setChecked(aek.ae[5]);
        this.g.setChecked(aek.ae[6]);
        this.i.setChecked(aek.af);
        this.chkAttackMob.setChecked(AutoSettingsExt.attackMob);
        this.chkAttackBoss.setChecked(AutoSettingsExt.attackBoss);
        this.chkAvoidBoss.setChecked(AutoSettingsExt.avoidBoss);

        for (Actor child : this.j.getChildren()) {
            if (child instanceof a) {
                this.k.free((a) child);
            }
        }
        this.j.clear();

        ObjectSet set = new ObjectSet();
        for (aat mob : xk.a.a().o()) {
            if (mob != null && mob.aa() != null) {
                set.add(mob.aa());
            }
        }
        Array<aht> array = new Array<aht>();
        Iterator it = set.iterator();
        while (it.hasNext()) {
            array.add((aht) it.next());
        }

        a allBtn = this.k.obtain();
        allBtn.a("Tất cả");
        allBtn.a((aht) null);
        this.j.add(allBtn).size(allBtn.getWidth(), allBtn.getHeight()).expandX().uniform().padBottom(24.0f).left();

        int idx = 0;
        for (; idx < 2 && idx < array.size; idx++) {
            aht tpl = array.get(idx);
            a item = this.k.obtain();
            item.a(tpl.b);
            item.a(tpl);
            this.j.add(item).size(item.getWidth(), item.getHeight()).expandX().uniform().padBottom(24.0f).left();
        }
        this.j.row();

        int col = 0;
        while (idx < array.size) {
            aht tpl = array.get(idx);
            a item = this.k.obtain();
            item.a(tpl.b);
            item.a(tpl);
            this.j.add(item).size(item.getWidth(), item.getHeight()).expandX().uniform().padBottom(24.0f).left();
            if (++col == 3) {
                this.j.row();
                col = 0;
            }
            idx++;
        }

        abj atkComp = (abh.aa() != null) ? abh.aa().b(abj.class) : null;
        aht selectedTpl = (atkComp != null) ? atkComp.o() : null;
        if (selectedTpl == null && AutoSettingsExt.targetMobTemplateId > 0) {
            for (int m = 0; m < array.size; m++) {
                if (array.get(m).a == AutoSettingsExt.targetMobTemplateId) {
                    selectedTpl = array.get(m);
                    if (atkComp != null) atkComp.a(selectedTpl);
                    break;
                }
            }
        }

        boolean matched = false;
        for (Actor actor : this.j.getChildren()) {
            if (!(actor instanceof a)) continue;
            a radio = (a) actor;
            if (radio.g == selectedTpl) {
                radio.setChecked(true);
                matched = true;
                break;
            }
        }
        if (!matched) {
            allBtn.setChecked(true);
            if (atkComp != null) atkComp.a((aht) null);
        }
    }

    public Button a() { return this.a; }
    public Button c() { return this.b; }
    public Button d() { return this.c; }
    public Button e() { return this.d; }
    public Button f() { return this.e; }
    public Button j() { return this.f; }
    public Button k() { return this.g; }
    public Button l() { return this.i; }

    static class a extends akz {
        private acx b;
        private acx c;
        private GlyphLayout d = new GlyphLayout();
        private String e;
        private float f;
        aht g;

        public a(acw acw2) {
            super(acw2);
            this.b = acx.a("mainimg/bgcheckboxchecked");
            this.c = acx.a("mainimg/bgcheckbox");
        }

        public a(acw acw2, String text, float boxSize, float fontSize) {
            this(acw2);
            this.e = text;
            this.f = fontSize;
            this.d.setText(aeh.a(aeh.e, fontSize, Color.WHITE), this.e);
            this.setSize(boxSize * 1.5f + this.d.width, boxSize);
        }

        public void a(String text) {
            this.e = text;
            this.d.setText(aeh.a(aeh.e, this.f, Color.WHITE), this.e);
            this.setSize(this.getHeight() * 1.5f + this.d.width, this.getHeight());
        }

        public void a(aht tpl) {
            this.g = tpl;
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            this.a.d();
            float inset = 0.0f;
            if (this.isPressed()) {
                inset = 1.0f;
                this.a.a(akx.a.b);
            }
            this.a.b(
                this.isChecked() ? this.b : this.c,
                this.getX() + this.getHeight() / 2.0f,
                this.getY() + this.getHeight() / 2.0f,
                this.getHeight() - inset * 2.0f,
                this.getHeight() - inset * 2.0f,
                0.0f,
                acv.e
            );
            this.a.d();
            if (this.e != null) {
                this.a.a(
                    aeh.e,
                    this.e,
                    this.getX() + this.getHeight() + 14.0f,
                    this.getY() + this.getHeight() / 2.0f,
                    acv.d,
                    this.f,
                    akx.a.q
                );
            }
        }
    }
}
