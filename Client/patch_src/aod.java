import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.ui.Button;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.SnapshotArray;

import java.lang.reflect.Field;

/**
 * Unified Character Dialog (aod / GenericPanel):
 *  - Tabs: [Nhân vật] | [Hành trang] | [Kỹ năng] | [Đệ tử (ẩn theo cờ)] | [Bang hội] | [Chức năng]
 *  - Dùng NinePatch thu gọn (240x88) để 5 nút Tab nằm gọn trong lòng khung cam, không tràn mép hay đè nút X.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public class aod extends alv {
    private static final float TAB_MAX_W = 240.0f;
    private static final float TAB_H = 88.0f;
    private static final float TAB_GAP = 14.0f;

    private static Field tabBarField;
    private static Field activeBtnField;
    private static Field activeTabField;

    private aom f;
    private aop g;
    private aoo petTab;
    private aml clanTab;
    private CharacterFunctionTab funcTab;
    private boolean lastHasPet = false;

    @SuppressWarnings({"rawtypes", "unchecked"})
    static <E extends Enum<E>> E resolveObfEnum(String binaryClassName, String constName) {
        try {
            Class cls = Class.forName(binaryClassName);
            java.lang.reflect.Field f = cls.getDeclaredField(constName);
            f.setAccessible(true);
            return (E) f.get(null);
        } catch (Throwable t) {
            throw new RuntimeException(t);
        }
    }

    private static Field getAlvField(String name) throws NoSuchFieldException {
        Field field = alv.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static Table getTabBar(alv panel) {
        try {
            if (tabBarField == null) {
                tabBarField = getAlvField("h");
            }
            return (Table) tabBarField.get(panel);
        } catch (Throwable t) {
            throw new RuntimeException(t);
        }
    }

    private static void setActiveTabState(alv panel, Button btn, aly content) {
        try {
            if (activeBtnField == null) {
                activeBtnField = getAlvField("i");
            }
            if (activeTabField == null) {
                activeTabField = getAlvField("g");
            }
            activeBtnField.set(panel, btn);
            activeTabField.set(panel, content);
        } catch (Throwable t) {
            throw new RuntimeException(t);
        }
    }

    public aod(ye canvas) {
        super(canvas, alz.a, aod.resolveObfEnum("alv$d", "b"), true);
        this.a(this.getWidth() - 45.0f, this.getHeight() - 45.0f, 60.0f, 60.0f);
    }

    @Override
    protected void i() {
        addCompactTab("Nhân vật", new aol(this.a.m));
        this.f = new aom(this.a.m, aod.resolveObfEnum("amc$b", "a"));
        addCompactTab("Hành trang", this.f);
        this.g = new aop(this.a.m);
        addCompactTab("Kỹ năng", this.g);

        this.petTab = new aoo(this.a.m);
        addCompactTab("Đệ tử", this.petTab);
        this.lastHasPet = false;
        this.a(3, false);
        syncPetTabVisibility();

        this.clanTab = new aml(this.a.m);
        addCompactTab("Bang hội", this.clanTab);
        Actor clanBtn = this.b(4);
        if (clanBtn != null) {
            clanBtn.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    ClanUiHelper.onOpenClanTab();
                }
            });
        }

        this.funcTab = new CharacterFunctionTab(this.a);
        addCompactTab("Chức năng", this.funcTab);
        layoutCompactTabs();
    }

    private void addCompactTab(String title, final aly content) {
        content.setFillParent(true);
        final Table tabBar = getTabBar(this);
        boolean first = this.b.getChildren().isEmpty();
        final CompactTabBtn btn = new CompactTabBtn(this.a.m, title);
        content.setVisible(first);
        btn.setDisabled(first);
        this.b.addActor(content);
        tabBar.addActor(btn);
        if (first) {
            setActiveTabState(this, btn, content);
        }
        btn.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                if (content.isVisible()) {
                    return;
                }
                for (Actor child : tabBar.getChildren()) {
                    if (child instanceof Button) {
                        ((Button) child).setDisabled(false);
                    }
                }
                for (Actor child : aod.this.b.getChildren()) {
                    child.setVisible(false);
                }
                content.setVisible(true);
                btn.setDisabled(true);
                setActiveTabState(aod.this, btn, content);
                content.b();
                content.a(0.0f);
                aod.this.b(Gdx.graphics.getDeltaTime());
            }
        });
        layoutCompactTabs();
    }

    private void layoutCompactTabs() {
        Table tabBar = getTabBar(this);
        if (tabBar == null) {
            return;
        }
        SnapshotArray<Actor> children = tabBar.getChildren();
        int visibleCount = 0;
        for (int idx = 0; idx < children.size; idx++) {
            Actor child = children.get(idx);
            if (child instanceof Button && child.isVisible()) {
                visibleCount++;
            }
        }
        if (visibleCount <= 0) {
            return;
        }
        float innerW = Math.max(400.0f, this.getWidth() - 128.0f);
        float btnW = Math.min(TAB_MAX_W, (innerW - 36.0f - (visibleCount - 1) * TAB_GAP) / visibleCount);
        float totalW = visibleCount * btnW + (visibleCount - 1) * TAB_GAP;
        float x = (innerW - totalW) * 0.5f;
        for (int idx = 0; idx < children.size; idx++) {
            Actor child = children.get(idx);
            if (child instanceof Button && child.isVisible()) {
                child.setSize(btnW, TAB_H);
                child.setPosition(x, 8.0f);
                x += btnW + TAB_GAP;
            }
        }
    }

    @Override
    public void a(int idx, boolean visible) {
        super.a(idx, visible);
        layoutCompactTabs();
    }

    private void syncPetTabVisibility() {
        boolean hasPet = (afz.d != null && afz.d.f < 0);
        if (hasPet != this.lastHasPet) {
            this.lastHasPet = hasPet;
            this.a(3, hasPet);
        }
    }

    @Override
    public void b() {
        ClanUiHelper.syncClanSkillTemplates();
        syncPetTabVisibility();
        layoutCompactTabs();
        super.b();
    }

    @Override
    public void a(float dt) {
        syncPetTabVisibility();
        super.a(dt);
    }

    public aom j() {
        return this.f;
    }

    public aop k() {
        return this.g;
    }

    public aoo l() {
        return this.petTab;
    }

    public aml m() {
        return this.clanTab;
    }

    private static final class CompactTabBtn extends akz {
        private final acy activePatch = acy.a("mainimg/59", 24);
        private final acy inactivePatch = acy.a("mainimg/60", 24);
        private final String title;

        public CompactTabBtn(acw graphics, String title) {
            super(graphics);
            this.title = title != null ? title : "";
            this.setSize(TAB_MAX_W, TAB_H);
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            this.a.d();
            if (this.isPressed() && !this.isDisabled()) {
                this.a.a(akx.a.b);
            }
            acy patch = this.isDisabled() ? this.activePatch : this.inactivePatch;
            this.a.a(patch.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
            this.a.a(
                aeh.g,
                this.title,
                UiCrispUtil.snap(this, this.getX() + this.getWidth() * 0.5f),
                UiCrispUtil.snap(this, this.getY() + this.getHeight() * 0.52f),
                acv.e,
                29.0f,
                Color.WHITE
            );
            this.a.d();
            super.draw(batch, parentAlpha);
        }
    }
}
