import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.NinePatch;

/**
 * Top-center horizontal HP bar HUD (MobTargetHud):
 *  - Normal Mob / Tinh Anh / Thủ Lĩnh (aat): 520px wide, crisp name cleanly above the bar (no overlap!).
 *  - Character Boss (abh, playerId >= 100_000): wide 760px Boss HP bar matching original TLR style,
 *    with a clear "BOSS " prefix badge above the bar so players immediately distinguish Bosses from Mobs.
 */
public class anr extends auh {
    private static final float MOB_BAR_W = 520.0f;
    private static final float BOSS_BAR_W = 760.0f;
    private static final float TARGET_H = 88.0f;
    private static final Color BOSS_TAG_RED = new Color(1.0f, 0.25f, 0.20f, 1.0f);
    private static final Color BOSS_TAG_GOLD = new Color(1.0f, 0.86f, 0.24f, 1.0f);

    private static anr ACTIVE_INSTANCE;

    private aat a;
    private abh bossTarget;
    private acx b;
    private acx c;
    private acx d;
    private float e;

    private NinePatch bgPatch;
    private NinePatch fillPatch;
    private final GlyphLayout prefixLayout = new GlyphLayout();
    private final GlyphLayout nameLayout = new GlyphLayout();

    public anr(acw graphics) {
        super(graphics);
        this.b = acx.a("mainimg/67");
        this.c = acx.a("mainimg/68");
        this.d = acx.a("mainimg/69");
        if (this.c != null && this.c.d() != null) {
            this.bgPatch = new NinePatch(this.c.d(), 20, 20, 0, 0);
        }
        if (this.d != null && this.d.d() != null) {
            this.fillPatch = new NinePatch(this.d.d(), 12, 12, 0, 0);
        }
        this.setSize(MOB_BAR_W, TARGET_H);
        ACTIVE_INSTANCE = this;
    }

    public static void setBossTargetGlobal(abh boss) {
        if (ACTIVE_INSTANCE != null) {
            ACTIVE_INSTANCE.setBossTargetInternal(boss);
        }
    }

    public static void clearBossTargetGlobal() {
        if (ACTIVE_INSTANCE != null) {
            ACTIVE_INSTANCE.clearBossOnly();
        }
    }

    private void setBossTargetInternal(abh boss) {
        this.bossTarget = boss;
        if (boss != null) {
            this.a = null;
        }
        refreshLayoutAndVisibility();
    }

    private void clearBossOnly() {
        if (this.bossTarget != null) {
            this.bossTarget = null;
            refreshLayoutAndVisibility();
        }
    }

    private void refreshLayoutAndVisibility() {
        boolean hasBoss = (this.bossTarget != null && this.bossTarget.t != null);
        boolean hasMob = (!hasBoss && this.a != null);
        if (!hasBoss && !hasMob) {
            this.setVisible(false);
            return;
        }
        float desiredW = hasBoss ? BOSS_BAR_W : MOB_BAR_W;
        if (Math.abs(this.getWidth() - desiredW) > 0.5f || Math.abs(this.getHeight() - TARGET_H) > 0.5f) {
            this.setSize(desiredW, TARGET_H);
        }
        this.setX(((float) ye.i - desiredW) * 0.5f);
        this.setVisible(true);
    }

    private void a(float dt) {
        if (this.a != null) {
            this.e = this.a.t();
        }
    }

    public void a(aat mob) {
        this.a = mob;
        if (mob != null) {
            this.bossTarget = null;
        }
        refreshLayoutAndVisibility();
    }

    private static String stripLeadingHash(String s) {
        if (s == null) return "";
        if (!s.isEmpty() && s.charAt(0) == '#') {
            return s.substring(1).trim();
        }
        return s.trim();
    }

    private void drawBossHeaderLabel(float centerX, float bottomY, String rawBossName, boolean inCombat) {
        BitmapFont font = abn.getCrispWorldNameFont();
        String clean = stripLeadingHash(rawBossName);
        if (clean.regionMatches(true, 0, "Boss ", 0, 5)) {
            clean = clean.substring(5).trim();
        }
        String prefix = "[BOSS] ";
        aeh.a(font, 28.0f, Color.WHITE);
        this.prefixLayout.setText(font, prefix);
        this.nameLayout.setText(font, clean);

        float totalW = this.prefixLayout.width + this.nameLayout.width;
        float maxH = Math.max(this.prefixLayout.height, this.nameLayout.height);
        float startX = centerX - totalW * 0.5f;
        float topY = bottomY + maxH;
        Color tagColor = inCombat ? BOSS_TAG_RED : BOSS_TAG_GOLD;

        this.h.a(font, prefix, startX, topY, acv.a, 28.0f, tagColor);
        this.h.a(font, clean, startX + this.prefixLayout.width, topY, acv.a, 28.0f, Color.WHITE);
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        boolean isBoss = (this.bossTarget != null);
        if (isBoss) {
            if (this.bossTarget.t == null || this.bossTarget.b == null) {
                this.bossTarget = null;
                refreshLayoutAndVisibility();
                return;
            }
        } else if (this.a == null) {
            return;
        }

        refreshLayoutAndVisibility();

        long curHp;
        long maxHp;
        int lv;
        float pct;
        if (isBoss) {
            curHp = Math.max(0L, this.bossTarget.t.j);
            maxHp = Math.max(1L, this.bossTarget.t.o);
            lv = this.bossTarget.t.g;
            pct = Math.max(0.0f, Math.min(100.0f, ((float) curHp / (float) maxHp) * 100.0f));
        } else {
            curHp = Math.max(0L, this.a.w());
            maxHp = Math.max(1L, this.a.x());
            lv = this.a.s();
            pct = Math.max(0.0f, Math.min(100.0f, this.a.t()));
        }

        float x = this.getX();
        float y = this.getY();
        float w = this.getWidth();
        float barOuterW = w - 32.0f;
        float barInnerW = barOuterW - 10.0f;
        float barX = x + 37.0f;
        float barY = y + 6.0f;

        if (this.bgPatch != null) {
            this.h.a(this.bgPatch, x + 32.0f, y, barOuterW, 38.0f, acv.g);
        } else {
            this.h.b(this.c, x + w, y, 0.0f, acv.i);
        }

        float fillW = barInnerW * (pct / 100.0f);
        if (fillW > 0.5f) {
            if (this.fillPatch != null && fillW >= 24.0f) {
                this.h.a(this.fillPatch, barX, barY, fillW, 26.0f, acv.g);
            } else {
                this.h.a(this.d, barX, barY, 0.0f, 0.0f, Math.min(fillW, (float) this.d.b()), 26.0f, acv.g);
            }
        }

        // Lv badge on left
        this.h.b(this.b, x, y + 1.5f, 0.0f, acv.g);
        HudTextUtil.drawFittedCentered(
            this.h,
            HudTextUtil.getPillFont(),
            "Lv" + lv,
            x + 34.0f,
            y + 19.5f,
            21.0f,
            14.5f,
            56.0f,
            Color.BROWN
        );

        // Centered crisp HP / MaxHP inside bar
        float textAreaLeft = x + 68.0f;
        float textAreaW = (x + w - 8.0f) - textAreaLeft;
        HudTextUtil.drawFittedCentered(
            this.h,
            HudTextUtil.getBarFont(),
            HudTextUtil.formatPair(curHp, maxHp),
            textAreaLeft + textAreaW * 0.5f,
            y + 19.5f,
            22.5f,
            14.5f,
            textAreaW - 14.0f,
            Color.WHITE
        );

        // Crisp Name positioned cleanly ABOVE top border of HP bar (bottom-aligned at y + 48.0f -> 10px above 38px bar!)
        float labelCenterX = x + 32.0f + barOuterW * 0.5f;
        float labelBottomY = y + 48.0f;
        if (isBoss) {
            boolean inCombat = (this.bossTarget.t.d != null && this.bossTarget.t.d.f == 3);
            drawBossHeaderLabel(labelCenterX, labelBottomY, this.bossTarget.r(), inCombat);
        } else {
            String mobName = this.a.r();
            if (mobName != null && !mobName.isEmpty()) {
                this.h.a(
                    abn.getCrispWorldNameFont(),
                    mobName,
                    labelCenterX,
                    labelBottomY,
                    acv.h,
                    27.5f,
                    Color.WHITE
                );
            }
        }
    }
}
