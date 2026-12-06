import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.NinePatch;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.SnapshotArray;

/**
 * Redesigned MyPlayerHud (top-left):
 *  - Widened cleanly via 3-slice NinePatch (547x151) with zero distortion on avatar or level badge.
 *  - Crisp +2px spaced Saira-Bold digits with dot separators & automatic width fitting (zero overflow).
 *  - Nudges sibling PK flag icon slightly right so nothing overlaps.
 */
public class ans extends akz {
    private static final float TARGET_HUD_W = 547.0f;
    private static final float TARGET_HUD_H = 151.0f;
    private static final Color b = new Color(0.2901961f, 0.20784314f, 0.14901961f, 1.0f);

    private acx c;
    private acx d;
    private acx e;
    private acx f;
    private acz g;
    private float h;
    private float i;
    private float j;
    private a k;
    private long l;
    private long m;

    private NinePatch framePatch;
    private NinePatch hpPatch;
    private NinePatch mpPatch;
    private boolean siblingsAdjusted = false;

    public ans(acw graphics) {
        super(graphics);
        this.c = acx.a("mainimg/103");
        this.d = acx.a("mainimg/102");
        this.e = acx.a("mainimg/101");
        this.f = acx.a("mainimg/99");

        if (this.f != null && this.f.d() != null) {
            this.framePatch = new NinePatch(this.f.d(), 195, 30, 0, 0);
        }
        if (this.d != null && this.d.d() != null) {
            this.hpPatch = new NinePatch(this.d.d(), 11, 11, 0, 0);
        }
        if (this.e != null && this.e.d() != null) {
            this.mpPatch = new NinePatch(this.e.d(), 11, 11, 0, 0);
        }

        this.g = new acz(acx.a("mainimg/103").d());
        this.g.a(true);
        this.g.a(true, true);
        this.g.a(new Color(1.0f, 0.9019608f, 0.2509804f, 1.0f));

        this.k = new a(this.a);
        this.k.setSize(335.0f, 32.0f);
        this.k.setPosition(180.0f, 22.0f);
        this.addActor(this.k);

        this.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                xk.a.a().k().k();
            }
        });
    }

    private void ensureExpandedLayout() {
        if (this.getWidth() < TARGET_HUD_W) {
            this.setSize(TARGET_HUD_W, TARGET_HUD_H);
        }
        float pillW = Math.max(219.0f, this.getWidth() - 212.0f);
        if (Math.abs(this.k.getWidth() - pillW) > 0.5f) {
            this.k.setSize(pillW, 32.0f);
            this.k.setPosition(180.0f, 22.0f);
        }
        if (!this.siblingsAdjusted && this.getParent() != null) {
            Group parent = this.getParent();
            SnapshotArray<Actor> children = parent.getChildren();
            float minSafeX = this.getX() + this.getWidth() + 14.0f;
            for (int idx = 0; idx < children.size; idx++) {
                Actor sib = children.get(idx);
                if (sib == null || sib == this) continue;
                // Nudge PK flag / top-left status icon (originally at x=450, w=60) cleanly right of widened HUD
                if (sib.getX() >= 430.0f && sib.getX() < minSafeX && sib.getY() >= this.getY() + 40.0f && sib.getWidth() <= 90.0f) {
                    sib.setX(minSafeX);
                }
            }
            this.siblingsAdjusted = true;
        }
    }

    private void a(float dt) {
        if (abh.aa() == null || abh.aa().t == null) {
            return;
        }
        long maxHp = Math.max(1L, abh.aa().t.o);
        long maxMp = Math.max(1L, abh.aa().t.p);
        this.h = Math.max(0.0f, Math.min(1.0f, (float) abh.aa().t.j / (float) maxHp));
        this.i = Math.max(0.0f, Math.min(1.0f, (float) abh.aa().t.k / (float) maxMp));
        this.a(abh.aa().t.h, abh.aa().t.i);
    }

    private void a(long exp, long maxExp) {
        if (this.l == exp && this.m == maxExp) {
            return;
        }
        this.l = exp;
        this.m = Math.max(1L, maxExp);
        this.j = ((float) this.l / (float) this.m) * 360.0f;
        if (this.j > 360.0f || this.j == 0.0f) {
            this.j = 1.0E-4f;
        }
    }

    private void drawBarFill(NinePatch patch, acx tex, float x, float y, float fullW, float ratio) {
        float fillW = fullW * Math.max(0.0f, Math.min(1.0f, ratio));
        if (fillW <= 0.5f) return;
        if (patch != null && fillW >= 24.0f) {
            this.a.a(patch, x, y, fillW, 26.0f, acv.g);
        } else if (tex != null) {
            this.a.a(tex, x, y, 0.0f, 0.0f, Math.min(fillW, (float) tex.b()), 26.0f, acv.g);
        }
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        ensureExpandedLayout();
        this.a(Gdx.graphics.getDeltaTime());
        if (abh.aa() == null || abh.aa().t == null) {
            return;
        }
        float x = this.getX();
        float y = this.getY();
        float w = this.getWidth();
        float hgt = this.getHeight();
        float barW = Math.max(254.0f, w - 177.0f);

        if (this.isPressed()) {
            this.a.a(akx.a.b);
        }
        this.a.a(b);
        this.a.b(this.c, x + 73.0f, y + 77.0f, 0.0f, acv.e);
        this.a.d();
        this.a.a(this.g, x + 73.0f, y + 77.0f, (float) this.c.b(), (float) this.c.c(), acv.e, this.j);
        this.a.b(acx.a(abh.aa().t.c), x + 74.5f, y + 77.0f, 0.0f, acv.e);

        if (this.framePatch != null) {
            this.a.a(this.framePatch, x, y, w, hgt, acv.g);
        } else {
            this.a.b(this.f, x, y, w, hgt, 0.0f, acv.g);
        }

        // HP bar & crisp dot-formatted HP text
        float hpX = x + 161.0f;
        float hpY = y + 106.0f;
        drawBarFill(this.hpPatch, this.d, hpX, hpY, barW, this.h);
        HudTextUtil.drawFittedCentered(
            this.a,
            HudTextUtil.getBarFont(),
            HudTextUtil.formatPair(abh.aa().t.j, abh.aa().t.o),
            hpX + barW * 0.5f,
            hpY + 13.5f,
            23.0f,
            15.0f,
            barW - 18.0f,
            Color.WHITE
        );

        // KI bar & crisp dot-formatted KI text
        float mpX = x + 161.0f;
        float mpY = y + 72.0f;
        drawBarFill(this.mpPatch, this.e, mpX, mpY, barW, this.i);
        HudTextUtil.drawFittedCentered(
            this.a,
            HudTextUtil.getBarFont(),
            HudTextUtil.formatPair(abh.aa().t.k, abh.aa().t.p),
            mpX + barW * 0.5f,
            mpY + 13.5f,
            23.0f,
            15.0f,
            barW - 18.0f,
            Color.WHITE
        );

        // Level badge inside green circle
        String lvStr = Integer.toString(abh.aa().t.g);
        HudTextUtil.drawFittedCentered(
            this.a,
            HudTextUtil.getBarFont(),
            lvStr,
            x + 144.0f,
            y + 25.0f,
            lvStr.length() >= 3 ? 19.5f : 22.0f,
            15.0f,
            38.0f,
            Color.WHITE
        );

        this.a.d();
        super.draw(batch, parentAlpha);
        // Active skill & status timers cleanly separated below the bottom border of MyPlayerHud:
        BossEngine.drawHudBuffTimers(this.a, x + 180.0f, y - 31.0f);
    }

    static class a extends auh {
        private acx a;
        private NinePatch pillPatch;

        public a(acw graphics) {
            super(graphics);
            this.a = acx.a("mainimg/100");
            if (this.a != null && this.a.d() != null) {
                this.pillPatch = new NinePatch(this.a.d(), 16, 16, 6, 6);
            }
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            if (this.pillPatch != null) {
                this.h.a(this.pillPatch, this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
            } else {
                this.h.b(this.a, this.getX(), this.getY(), this.getWidth(), this.getHeight(), 0.0f, acv.g);
            }
            if (abh.aa() == null) {
                return;
            }
            String name = abh.aa().r();
            HudTextUtil.drawFittedCentered(
                this.h,
                HudTextUtil.getPillFont(),
                name,
                this.getX() + this.getWidth() * 0.5f,
                this.getY() + this.getHeight() * 0.53f,
                23.5f,
                15.0f,
                this.getWidth() - 22.0f,
                akx.a.d
            );
        }
    }
}
