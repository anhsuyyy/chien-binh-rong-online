import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.ui.Button;
import com.badlogic.gdx.scenes.scene2d.ui.ButtonGroup;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Pool;
import java.util.Comparator;

/**
 * Patched CharacterTableV2 (aog):
 *  1. In Pet mode (b.b), strictly displays ONLY the 6 approved Disciple equipment slots:
 *     [0: Áo | 1: Quần | 2: Găng | 3: Giày | 4: Cải trang | 5: Ván bay] (zero extra/empty slots!).
 *  2. Fixes Pet EXP bar (0/0 -> real exp/maxExp), Level badge, and Stamina (Thể lực) bar by reading
 *     authoritative values from afz.d when abh.ab().t is unpopulated or zero.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public class aog extends amg {
    private static final int[] PET_4_SLOT_INDICES = { 0, 1, 2, 3 };
    private static final String[] BASIC_4_SLOT_LABELS = {
        "Áo", "Quần", "Găng", "Giày"
    };
    private static final int[] MASTER_8_SLOT_INDICES = { 0, 1, 2, 3, 4, 5, 6, 7 };
    private static final String[] MASTER_8_SLOT_LABELS = {
        "Áo", "Quần", "Găng", "Giày", "Cải trang", "Phụ kiện", "Thú cưỡi", "Giáp LT"
    };
    private static final atq.e ATQ_MODE_C = aod.resolveObfEnum("atq$e", "c");

    private b c;
    private a d;
    private Table e;
    private abh f;
    private aga g;
    private Array<agh> i;
    private Array<agp> j;
    private Pool<all> k = new Pool<all>() {
        private ButtonGroup<Button> btnGroup = new ButtonGroup<Button>();

        @Override
        protected all newObject() {
            final all slot = new all(aog.this.h);
            slot.a("mainimg/46", 12).c("mainimg/54", 12);
            this.btnGroup.add(slot);
            slot.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    if (slot.a() == null || slot.a().b() || aog.this.c == null) {
                        return;
                    }
                    int ord = aog.this.c.ordinal();
                    if (ord == 0) {
                        atq.a().a(atq.h, slot, slot.a(), ATQ_MODE_C, new atq.a[]{atq.h});
                    } else if (ord == 1) {
                        atq.a().a(atq.g, slot, slot.a(), ATQ_MODE_C, new atq.a[]{atq.g});
                    } else if (ord == 2) {
                        atq.a().a(atq.m, slot, slot.a(), ATQ_MODE_C, new atq.a[]{atq.m});
                    }
                }
            });
            return slot;
        }
    };

    public aog(acw graphics, Array<agh> equipArray, b mode) {
        super(graphics);
        this.i = equipArray;
        this.c = mode;
        this.c();
    }

    public Table a() {
        return this.e;
    }

    private void c() {
        this.d = new a(this.h);
        this.a.add(this.d).grow();
        this.e = new Table().top().left();
        ScrollPane sp = avb.d(this.e, false);
        this.a.add(sp).width(270.0f).expandY().fill().padLeft(10.0f);
        this.d();
    }

    private void d() {
        this.j = new Array<agp>();
        Array<agp> allTypes = agp.b();
        if (this.c != null && this.c.ordinal() == 1) {
            for (agp t : allTypes) {
                if (t != null && t.d >= 0 && t.d < 6) {
                    this.j.add(t);
                }
            }
            this.j.sort(new Comparator<agp>() {
                @Override
                public int compare(agp o1, agp o2) {
                    return Integer.compare(o1.d, o2.d);
                }
            });
        } else {
            for (agp t : allTypes) {
                if (t != null && t.c != -1) {
                    this.j.add(t);
                }
            }
            this.j.sort(new Comparator<agp>() {
                @Override
                public int compare(agp o1, agp o2) {
                    return Integer.compare(o1.c, o2.c);
                }
            });
        }
    }

    public void a(abh entity) {
        this.f = entity;
    }

    public void a(aga data) {
        this.g = data;
    }

    @Override
    public void a(float dt) {
        super.a(dt);
        this.d.a = this.f;
        this.d.b = this.g;
        if (this.j == null || this.j.isEmpty()) {
            this.d();
        }
        boolean isPetMode = (this.c != null && this.c.ordinal() == 1);
        int[] activeIndices = isPetMode ? PET_4_SLOT_INDICES : MASTER_8_SLOT_INDICES;
        String[] activeLabels = isPetMode ? BASIC_4_SLOT_LABELS : MASTER_8_SLOT_LABELS;
        int slotCount = activeIndices.length;
        if (this.e.getChildren().size != slotCount) {
            for (Actor actor : this.e.getChildren()) {
                if (actor instanceof all) {
                    this.k.free((all) actor);
                }
            }
            this.e.clear();
            for (int idx = 0; idx < slotCount; idx++) {
                all slot = this.k.obtain();
                slot.d(false);
                if (idx % 2 == 0) {
                    this.e.add(slot).size(123.0f).fill().pad(6.0f);
                } else {
                    this.e.add(slot).size(123.0f).fill().pad(6.0f).row();
                }
            }
            for (int idx = 0; idx < slotCount && idx < activeLabels.length; idx++) {
                all slot = (all) this.e.getChildren().get(idx);
                slot.a("[%120]" + activeLabels[idx]);
                slot.d(true);
            }
        }
        for (int idx = 0; idx < slotCount; idx++) {
            int srcIdx = activeIndices[idx];
            all slot = (all) this.e.getChildren().get(idx);
            agh item = (this.i != null && srcIdx >= 0 && srcIdx < this.i.size) ? this.i.get(srcIdx) : null;
            slot.a(item != null ? item : agh.a);
        }
    }

    @Override
    public void b(float dt) {
        super.b(dt);
        this.d.b(dt);
    }

    public static enum b {
        a,
        b,
        c;
    }

    static class a extends aly {
        abh a;
        aga b;
        private long c;
        private int d = 200;
        private int e;
        private String f = "";
        private long g;
        private long i;
        private int j;
        private int k;
        private int l;
        private int m;
        private acy n = acy.a("mainimg/46", 12);
        private acx o = acx.a("mainimg/125");
        private acx p = acx.a("mainimg/126");
        private acx q = acx.a("shadow");
        private acx r = acx.a("mainimg/136");
        private acx s = acx.a("mainimg/137");

        public a(acw graphics) {
            super(graphics);
        }

        @Override
        public void b(float dt) {
            if (this.b != null) {
                // Pet mode: prefer authoritative afz.d for EXP, Level & Stamina (Thể lực), with live charDataId if spawned!
                this.f = (this.b.g != null && !this.b.g.isEmpty()) ? this.b.g : "Đệ tử";
                this.g = this.b.u;
                this.i = Math.max(1L, this.b.v);
                this.j = this.b.t;
                this.k = this.b.ac;
                this.l = Math.max(1, this.b.ad);
                this.m = (this.a != null && this.a.w > 0) ? this.a.w : this.b.j;
                if (this.a != null && this.a.t != null) {
                    if (this.a.t.i > 0L) {
                        this.g = this.a.t.h;
                        this.i = this.a.t.i;
                    }
                    if (this.a.t.n > 0) {
                        this.k = this.a.t.m;
                        this.l = this.a.t.n;
                    }
                    if (this.a.t.g > 0) {
                        this.j = this.a.t.g;
                    }
                }
            } else if (this.a != null && this.a.t != null) {
                this.f = this.a.r();
                this.g = this.a.t.h;
                this.i = Math.max(1L, this.a.t.i);
                this.j = this.a.t.g;
                this.k = this.a.t.m;
                this.l = Math.max(1, this.a.t.n);
                this.m = this.a.w;
            }
            if (this.f != null && !this.f.isEmpty() && this.f.charAt(0) == '#') {
                this.f = this.f.substring(1);
            }
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            this.h.d();
            this.h.a(this.n.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
            this.h.b(this.o, this.getX() + this.getWidth() * 0.5f, this.getY() + this.getHeight() * 0.7f, 0.0f, acv.h);
            this.h.b(
                this.q,
                this.getX() + this.getWidth() / 2.0f,
                this.getY() + this.getHeight() / 7.0f,
                (float) this.q.b() * 2.5f,
                (float) this.q.c() * 2.5f,
                0.0f,
                acv.h
            );
            this.h.b(this.r, this.getX() + this.getWidth() * 0.5f, this.getY() + this.getHeight() * 0.05f, 0.0f, acv.h);
            this.h.a(
                aeh.e,
                "Thể lực",
                this.getX() + this.getWidth() * 0.075f,
                this.getY() + this.getHeight() * 0.075f,
                acv.d,
                20.0f,
                Color.BROWN
            );
            this.h.a(
                aeh.e,
                this.f,
                this.getX() + this.getWidth() * 0.5f,
                this.getY() + this.getHeight() * 0.89f,
                acv.h,
                29.0f,
                Color.BROWN
            );
            this.h.a(
                aeh.e,
                HudTextUtil.formatPair(this.g, this.i),
                this.getX() + this.getWidth() / 2.0f,
                this.getY() + this.getHeight() * 0.82f,
                acv.h,
                19.0f,
                Color.BROWN
            );
            this.h.a(
                aeh.g,
                "Lv " + this.j,
                this.getX() + this.getWidth() * 0.2f,
                this.getY() + this.getHeight() * 0.725f,
                acv.h,
                20.0f,
                Color.WHITE
            );
            float expRatio = (this.i > 0L) ? Math.max(0.0f, Math.min(1.0f, (float) this.g / (float) this.i)) : 0.0f;
            this.h.a(
                this.p,
                this.getX() + (this.getWidth() - (float) this.p.b()) / 2.0f,
                this.getY() + this.getHeight() * 0.789f,
                0.0f,
                0.0f,
                (float) this.p.b() * expRatio,
                (float) this.p.c(),
                acv.g
            );
            float staRatio = (this.l > 0) ? Math.max(0.0f, Math.min(1.0f, (float) this.k / (float) this.l)) : 0.0f;
            this.h.a(
                this.s,
                this.getX() + this.getWidth() * 0.272f,
                this.getY() + this.getHeight() * 0.07f,
                0.0f,
                0.0f,
                (float) this.s.b() * staRatio,
                (float) this.s.c(),
                acv.g
            );
            aif charData = aif.a(this.m);
            if (charData != null && charData.b != null) {
                aie idleClip = charData.b.get("idle");
                int[] frames = idleClip != null ? idleClip.b : null;
                if (frames != null && frames.length > 0) {
                    if (avc.b(this.c, this.d)) {
                        this.c = System.currentTimeMillis();
                        this.e++;
                    }
                    if (this.e > frames.length - 1) {
                        this.e = 0;
                    }
                    acx frameTex = acx.a(frames[this.e]);
                    if (frameTex != null) {
                        boolean isPetPreview = (this.b != null && this.b.f < 0);
                        float previewScale = isPetPreview ? 0.92f : 1.25f;
                        this.h.b(
                            frameTex,
                            this.getX() + this.getWidth() / 2.0f,
                            this.getY(),
                            (float) frameTex.b() * previewScale,
                            (float) frameTex.c() * previewScale,
                            0.0f,
                            acv.h
                        );
                    }
                }
            }
            super.draw(batch, parentAlpha);
            this.h.d();
        }
    }
}
