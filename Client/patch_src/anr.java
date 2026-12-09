import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.Touchable;

/**
 * Mob & Boss Target HUD (anr in tlr103):
 *  - Mob mode (this.a != null): preserves compact tlr103 frame (mainimg/68, 67, 69) with >=24pt crisp centered fonts.
 *  - Boss mode (this.bossTarget != null): centered top 720x96 orange NRO glossy [BOSS] bar (Z12) matching mainimg/99,
 *    SDF anti-aliased rounded frames (UiCrispUtil), aeh.j heavy-outlined >=26pt fonts, and Zero-GC 60 FPS caching.
 */
public class anr extends auh {
    private static final float BOSS_BAR_W = 720.0f, BOSS_BAR_H = 96.0f, BOSS_TOP_OFFSET = 112.0f;
    private static final int BOSS_PILL_W = 86, BOSS_PILL_H = 32;
    private static final int HP_TRACK_W = 684, HP_TRACK_H = 30, HP_FILL_W = 676, HP_FILL_H = 22;
    private static final Color BOSS_COMBAT_RED = new Color(1.0f, 0.141f, 0.141f, 1.0f);
    private static final Color BOSS_LV_GOLD = new Color(1.0f, 0.878f, 0.251f, 1.0f);

    private static TextureRegion bossFrameBg, bossBadgeBg, hpTrackBg, hpTrailBg, hpRedBg;
    private static anr ACTIVE_INSTANCE;

    private aat a;
    private abh bossTarget;
    private acx b, c, d;
    private float e;

    private long lastMobHp = -1L, lastMobMaxHp = -1L;
    private int lastMobLv = -1;
    private String cachedMobHpText = "", cachedMobLvText = "";

    private float trailPct = -1.0f;
    private long lastBossHp = -1L, lastBossMaxHp = -1L;
    private int lastBossLv = -1;
    private byte lastBossPk = -1;
    private String lastBossRawName = null;
    private String cachedHpText = "", cachedLvText = "", cachedName = "";
    private float cachedNameFontSize = 30.0f;

    private boolean badgeLayoutReady = false;
    private final GlyphLayout badgeLayout = new GlyphLayout(), nameLayout = new GlyphLayout();
    private final GlyphLayout lvLayout = new GlyphLayout(), hpLayout = new GlyphLayout();

    public anr(acw graphics) {
        super(graphics);
        this.b = acx.a("mainimg/67");
        this.c = acx.a("mainimg/68");
        this.d = acx.a("mainimg/69");
        this.setTouchable(Touchable.disabled);
        this.applyMobLayout();
        ACTIVE_INSTANCE = this;
    }

    public static void setBossTargetGlobal(abh boss) {
        if (ACTIVE_INSTANCE != null) ACTIVE_INSTANCE.setBossTargetInternal(boss);
    }

    public static void clearBossTargetGlobal() {
        if (ACTIVE_INSTANCE != null) ACTIVE_INSTANCE.clearBossOnly();
    }

    private void applyMobLayout() {
        float w = (this.c != null) ? (float) (this.c.b() + 32) : 220.0f;
        this.applyLayout(w, 74.0f, (float) ye.i / 2.0f - w / 2.0f, (float) (ye.j - 144));
    }

    private void applyBossLayout() {
        this.applyLayout(BOSS_BAR_W, BOSS_BAR_H, ((float) ye.i - BOSS_BAR_W) * 0.5f, (float) ye.j - BOSS_TOP_OFFSET);
    }

    private void applyLayout(float w, float hgt, float x, float y) {
        if (this.getWidth() != w || this.getHeight() != hgt) this.setSize(w, hgt);
        if (this.getX() != x || this.getY() != y) this.setPosition(x, y);
    }

    private void resetBossCache() {
        this.trailPct = -1.0f;
        this.lastBossHp = this.lastBossMaxHp = -1L;
        this.lastBossLv = -1;
        this.lastBossPk = -1;
        this.lastBossRawName = null;
        this.cachedHpText = this.cachedLvText = this.cachedName = "";
        this.cachedNameFontSize = 30.0f;
    }

    private void setBossTargetInternal(abh boss) {
        boolean changed = (this.bossTarget != boss);
        this.bossTarget = boss;
        if (boss != null) {
            this.a = null;
            if (changed) this.resetBossCache();
            this.applyBossLayout();
            this.setVisible(boss.t != null && !boss.q());
            return;
        }
        this.resetBossCache();
        this.applyMobLayout();
        this.setVisible(this.a != null);
    }

    private void clearBossOnly() {
        if (this.bossTarget == null && this.getWidth() != BOSS_BAR_W) return;
        this.bossTarget = null;
        this.resetBossCache();
        this.applyMobLayout();
        this.setVisible(this.a != null);
    }

    private void a(float dt) {
        if (this.a != null) this.e = this.a.t();
    }

    public void a(aat mob) {
        this.a = mob;
        if (mob != null) {
            this.bossTarget = null;
            this.resetBossCache();
            this.applyMobLayout();
            this.setVisible(true);
        } else if (this.bossTarget != null) {
            this.applyBossLayout();
            this.setVisible(this.bossTarget.t != null && !this.bossTarget.q());
        } else {
            this.applyMobLayout();
            this.setVisible(false);
        }
    }

    private static String stripLeadingHash(String s) {
        if (s == null) return "";
        return (!s.isEmpty() && s.charAt(0) == '#') ? s.substring(1) : s;
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        if (this.bossTarget != null) {
            if (this.bossTarget.t == null || this.bossTarget.b == null || !this.bossTarget.f() || this.bossTarget.q()) {
                this.bossTarget = null; this.resetBossCache(); this.applyMobLayout(); this.setVisible(false); return;
            }
            this.applyBossLayout(); this.drawBossBar(batch, parentAlpha); return;
        }
        if (this.a != null) { this.applyMobLayout(); this.drawMobBar(); }
    }

    private void drawMobBar() {
        long curHp = this.a.w(), maxHp = this.a.x();
        int lv = this.a.s();
        float pct = Math.max(0.0f, Math.min(100.0f, this.a.t()));
        if (curHp != this.lastMobHp || maxHp != this.lastMobMaxHp) {
            this.lastMobHp = curHp; this.lastMobMaxHp = maxHp; this.cachedMobHpText = curHp + "/" + maxHp;
        }
        if (lv != this.lastMobLv) { this.lastMobLv = lv; this.cachedMobLvText = "Lv" + lv; }
        float x = this.getX(), y = this.getY(), w = this.getWidth(), hgt = this.getHeight();
        float ps = UiCrispUtil.physScale(this);
        if (this.c != null) this.h.b(this.c, x + w, y, 0.0f, acv.i);
        if (this.d != null) this.h.a(this.d, x + w - 5.0f - (float) this.d.b(), y + 5.0f, 0.0f, 0.0f, ((float) this.d.b() * pct) / 100.0f, (float) this.d.c(), acv.g);
        if (this.b != null) this.h.b(this.b, x, y, 0.0f, acv.g);
        float barCy = UiCrispUtil.snap(y + 17.5f, ps);
        this.h.a(aeh.g, this.cachedMobHpText, UiCrispUtil.snap(x + 68.0f + (w - 68.0f) * 0.5f, ps), barCy, acv.e, 24.0f, Color.WHITE);
        this.h.a(aeh.g, this.a.r(), UiCrispUtil.snap(x + w * 0.5f, ps), UiCrispUtil.snap(y + hgt, ps), acv.b, 29.0f, Color.WHITE);
        this.h.a(aeh.e, this.cachedMobLvText, UiCrispUtil.snap(x + 34.0f, ps), barCy, acv.e, 24.0f, akx.a.d);
    }

    private void drawBossBar(Batch batch, float parentAlpha) {
        long curHp = Math.max(0L, this.bossTarget.t.j), maxHp = Math.max(1L, this.bossTarget.t.o);
        int lv = Math.max(1, this.bossTarget.t.g);
        float pct = Math.max(0.0f, Math.min(100.0f, ((float) curHp / (float) maxHp) * 100.0f));
        byte pkType = (this.bossTarget.t.d != null) ? this.bossTarget.t.d.f : 0;
        String rawName = (this.bossTarget.r() != null) ? this.bossTarget.r() : "Boss";
        Color nameColor = (pkType == 3) ? BOSS_COMBAT_RED : Color.WHITE;

        float dt = (Gdx.graphics != null) ? Math.min(0.05f, Math.max(0.0f, Gdx.graphics.getDeltaTime())) : 0.016f;
        if (this.trailPct < 0.0f || pct >= this.trailPct) this.trailPct = pct;
        else this.trailPct = Math.max(pct, this.trailPct - Math.max(10.0f, (this.trailPct - pct) * 6.5f) * dt);

        this.syncBossTextCache(curHp, maxHp, pct, lv, pkType, rawName, nameColor);
        ensureBossTextures();

        float ps = UiCrispUtil.physScale(this);
        float x = UiCrispUtil.snap(this.getX(), ps), y = UiCrispUtil.snap(this.getY(), ps);
        float pillX = UiCrispUtil.snap(x + 18.0f, ps), pillY = UiCrispUtil.snap(y + 52.0f, ps);
        float trackX = UiCrispUtil.snap(x + 18.0f, ps), trackY = UiCrispUtil.snap(y + 12.0f, ps);
        float fillX = UiCrispUtil.snap(trackX + 4.0f, ps), fillY = UiCrispUtil.snap(trackY + 4.0f, ps);

        this.h.d();
        batch.setColor(1.0f, 1.0f, 1.0f, parentAlpha);
        batch.draw(bossFrameBg, x, y, BOSS_BAR_W, BOSS_BAR_H);
        batch.draw(bossBadgeBg, pillX, pillY, (float) BOSS_PILL_W, (float) BOSS_PILL_H);
        batch.draw(hpTrackBg, trackX, trackY, (float) HP_TRACK_W, (float) HP_TRACK_H);
        if (this.trailPct > pct + 0.05f) {
            int tw = Math.max(2, Math.min(HP_FILL_W, Math.round((float) HP_FILL_W * (this.trailPct / 100.0f))));
            batch.draw(hpTrailBg.getTexture(), fillX, fillY, (float) tw, (float) HP_FILL_H, 0, 0, tw, HP_FILL_H, false, false);
        }
        if (curHp > 0L) {
            int cw = Math.max(2, Math.min(HP_FILL_W, Math.round((float) HP_FILL_W * (pct / 100.0f))));
            batch.draw(hpRedBg.getTexture(), fillX, fillY, (float) cw, (float) HP_FILL_H, 0, 0, cw, HP_FILL_H, false, false);
        }

        float topCy = pillY + BOSS_PILL_H * 0.5f;
        drawCached(batch, aeh.j, this.badgeLayout, 26.0f, Color.WHITE, pillX + BOSS_PILL_W * 0.5f, topCy, 0, ps);
        drawCached(batch, aeh.j, this.nameLayout, this.cachedNameFontSize, nameColor, x + BOSS_BAR_W * 0.5f, topCy, 0, ps);
        drawCached(batch, aeh.j, this.lvLayout, 26.0f, BOSS_LV_GOLD, x + BOSS_BAR_W - 20.0f, topCy, 1, ps);
        drawCached(batch, aeh.j, this.hpLayout, 26.0f, Color.WHITE, trackX + HP_TRACK_W * 0.5f, trackY + HP_TRACK_H * 0.5f, 0, ps);
        this.h.d();
    }

    private void syncBossTextCache(long curHp, long maxHp, float pct, int lv, byte pkType, String rawName, Color nameColor) {
        if (!this.badgeLayoutReady) {
            setLayout(this.badgeLayout, aeh.j, 26.0f, Color.WHITE, "BOSS");
            this.badgeLayoutReady = true;
        }
        if (this.lastBossRawName == null || !this.lastBossRawName.equals(rawName) || this.lastBossPk != pkType) {
            this.lastBossRawName = rawName;
            this.lastBossPk = pkType;
            String clean = stripLeadingHash(rawName);
            this.cachedName = (pkType == 0) ? (clean + " [Chờ chiến]") : clean;
            this.cachedNameFontSize = 30.0f;
            setLayout(this.nameLayout, aeh.j, 30.0f, nameColor, this.cachedName);
            if (this.nameLayout.width > 472.0f) {
                this.cachedNameFontSize = Math.max(24.0f, 30.0f * (472.0f / this.nameLayout.width));
                setLayout(this.nameLayout, aeh.j, this.cachedNameFontSize, nameColor, this.cachedName);
            }
        }
        if (this.lastBossLv != lv) {
            this.lastBossLv = lv;
            setLayout(this.lvLayout, aeh.j, 26.0f, BOSS_LV_GOLD, this.cachedLvText = "Lv." + lv);
        }
        if (this.lastBossHp != curHp || this.lastBossMaxHp != maxHp) {
            this.lastBossHp = curHp;
            this.lastBossMaxHp = maxHp;
            this.cachedHpText = HudTextUtil.formatPair(curHp, maxHp) + " (" + Math.max(0, Math.min(100, (int) Math.round(pct))) + "%)";
            setLayout(this.hpLayout, aeh.j, 26.0f, Color.WHITE, this.cachedHpText);
        }
    }

    private static void setLayout(GlyphLayout layout, BitmapFont font, float size, Color col, String text) {
        aeh.a(font, size, col);
        layout.setText(font, text);
    }

    private static void drawCached(Batch batch, BitmapFont font, GlyphLayout layout, float size, Color col, float ax, float cy, int align, float ps) {
        aeh.a(font, size, col);
        float dx = (align == 0) ? (ax - layout.width * 0.5f) : (align > 0 ? (ax - layout.width) : ax);
        font.draw(batch, layout, UiCrispUtil.snap(dx, ps), UiCrispUtil.snap(cy + layout.height * 0.5f, ps));
    }

    private static void ensureBossTextures() {
        if (bossFrameBg != null) return;
        bossFrameBg = UiCrispUtil.buildSdfGlossGradientRegion((int) BOSS_BAR_W, (int) BOSS_BAR_H, 14.0f, 3.5f,
            new Color(0x2D1405FF), new Color(0xFFD47AFF), 2.0f,
            new Color(0xFA9F28FF), new Color(0xEC7B12FF), new Color(0xD15B06FF),
            new Color(1.0f, 0.94f, 0.72f, 0.28f), 0.30f);
        bossBadgeBg = UiCrispUtil.buildSdfRoundedRegion(BOSS_PILL_W, BOSS_PILL_H, 8.0f, 1.5f,
            new Color(0x2D1405FF), new Color(0xFFD47AFF), 1.5f,
            HudTextUtil.BOSS_PILL_CRIMSON, new Color(0x660707FF), 14);
        hpTrackBg = UiCrispUtil.buildSdfRoundedRegion(HP_TRACK_W, HP_TRACK_H, 8.0f, 1.5f,
            new Color(0x52250AFF), null, 0.0f,
            new Color(0x2D1405FF), new Color(0x220E03FF), 12);
        Color trailC = new Color(1.0f, 0.74f, 0.18f, 0.96f);
        hpTrailBg = UiCrispUtil.buildSdfRoundedRegion(HP_FILL_W, HP_FILL_H, 6.0f, 0.5f,
            trailC, null, 0.0f, trailC, new Color(0.84f, 0.44f, 0.06f, 0.96f), 10);
        hpRedBg = UiCrispUtil.buildSdfRoundedRegion(HP_FILL_W, HP_FILL_H, 6.0f, 0.5f,
            new Color(1.0f, 0.42f, 0.38f, 0.98f), null, 0.0f,
            new Color(0xE81C1CFF), new Color(0xB01010FF), 10);
    }
}
