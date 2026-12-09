import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.TextureRegion;

/**
 * Shared crisp typography & number formatting helpers for top HUD bars (ans, ant, anr).
 */
public final class HudTextUtil {
    public static final Color BOSS_PILL_CRIMSON = new Color(0.78f, 0.09f, 0.09f, 1.0f);

    private static BitmapFont HUD_BAR_FONT;
    private static BitmapFont HUD_PILL_FONT;
    private static BitmapFont HUD_TIMER_FONT;
    private static final GlyphLayout MEASURE = new GlyphLayout();

    private HudTextUtil() {}

    /** Crisp 50pt Saira-Bold font (matching getBarFont's native scale) with thick dark outline for sharp ItemTime labels. */
    public static BitmapFont getTimerFont() {
        if (HUD_TIMER_FONT == null) {
            try {
                HUD_TIMER_FONT = aeh.a(
                    "Saira-Bold",
                    50,
                    Color.WHITE,
                    2.8f,
                    new Color(0.08f, 0.04f, 0.01f, 0.98f),
                    aeh.a,
                    1,
                    0,
                    Color.CLEAR,
                    0,
                    0
                );
            } catch (Throwable t1) {
                HUD_TIMER_FONT = getBarFont();
            }
        }
        return HUD_TIMER_FONT;
    }

    /**
     * Compact human-readable countdown string for ItemTime timeline badges:
     *  - < 60s       -> "45s"
     *  - 60s..3599s  -> "1p5s" (or "2p" when sec == 0)
     *  - 1h..23h59m  -> "1h30p" (or "2h" when min == 0)
     *  - >= 1d       -> "1d5h" (or "2d" when hr == 0)
     */
    public static String formatCompactDuration(int totalSec) {
        int sec = Math.max(1, totalSec);
        if (sec < 60) {
            return sec + "s";
        }
        if (sec < 3600) {
            int m = sec / 60;
            int s = sec % 60;
            return (s == 0) ? (m + "p") : (m + "p" + s + "s");
        }
        if (sec < 86400) {
            int h = sec / 3600;
            int m = (sec % 3600) / 60;
            return (m == 0) ? (h + "h") : (h + "h" + m + "p");
        }
        int d = sec / 86400;
        int h = (sec % 86400) / 3600;
        return (h == 0) ? (d + "d") : (d + "d" + h + "h");
    }

    /** Crisp Saira-Bold font with +2px digit spacing & clean dark outline (no smeared 5px shadow). */
    public static BitmapFont getBarFont() {
        if (HUD_BAR_FONT == null) {
            try {
                HUD_BAR_FONT = aeh.a(
                    "Saira-Bold",
                    50,
                    Color.WHITE,
                    2.6f,
                    new Color(0.16f, 0.07f, 0.02f, 0.96f),
                    aeh.a,
                    2,
                    0,
                    Color.CLEAR,
                    0,
                    0
                );
            } catch (Throwable t) {
                HUD_BAR_FONT = aeh.f != null ? aeh.f : aeh.g;
            }
        }
        return HUD_BAR_FONT;
    }

    /** Clean Saira-Bold font with +1px letter spacing for white name pills & badges. */
    public static BitmapFont getPillFont() {
        if (HUD_PILL_FONT == null) {
            try {
                HUD_PILL_FONT = aeh.a(
                    "Saira-Bold",
                    50,
                    Color.WHITE,
                    0.0f,
                    Color.CLEAR,
                    aeh.a,
                    1,
                    0,
                    Color.CLEAR,
                    0,
                    0
                );
            } catch (Throwable t) {
                HUD_PILL_FONT = aeh.e;
            }
        }
        return HUD_PILL_FONT;
    }

    /** Formats numbers with thousand dots (e.g. 499999991 -> "499.999.991") for instant readability. */
    public static String formatDots(long val) {
        boolean neg = val < 0L;
        String raw = Long.toString(Math.abs(val));
        int len = raw.length();
        if (len <= 3) {
            return neg ? ("-" + raw) : raw;
        }
        StringBuilder sb = new StringBuilder(len + len / 3 + 1);
        if (neg) sb.append('-');
        int firstGroup = len % 3;
        if (firstGroup == 0) firstGroup = 3;
        sb.append(raw, 0, firstGroup);
        for (int i = firstGroup; i < len; i += 3) {
            sb.append('.').append(raw, i, i + 3);
        }
        return sb.toString();
    }

    public static String formatPair(long cur, long max) {
        return formatDots(Math.max(0L, cur)) + " / " + formatDots(Math.max(1L, max));
    }

    /** Draws centered text at targetSize, automatically scaling down if width exceeds maxWidth. */
    public static void drawFittedCentered(
        acw g, BitmapFont font, String text,
        float centerX, float centerY,
        float preferredSize, float minSize, float maxWidth,
        Color color
    ) {
        if (g == null || font == null || text == null || text.isEmpty()) return;
        float size = preferredSize;
        aeh.a(font, size, Color.WHITE);
        MEASURE.setText(font, text);
        if (maxWidth > 10.0f && MEASURE.width > maxWidth) {
            size = Math.max(minSize, size * (maxWidth / MEASURE.width));
        }
        g.a(font, text, centerX, centerY, acv.e, size, color);
    }

    /** Draws a clipped horizontal HUD fill bar scaled cleanly without stretching texture UV. */
    public static void drawScaledBar(acw g, acx barTex, float bx, float by, float fullW, float barH, float ratio) {
        if (g == null || barTex == null || ratio <= 0.0f) return;
        TextureRegion reg = barTex.d();
        if (reg == null) return;
        float clamped = Math.max(0.0f, Math.min(1.0f, ratio));
        int srcW = Math.max(1, Math.round((float) reg.getRegionWidth() * clamped));
        g.j().draw(
            reg.getTexture(),
            bx, by,
            fullW * clamped, barH,
            reg.getRegionX(), reg.getRegionY(),
            srcW, reg.getRegionHeight(),
            reg.isFlipX(), reg.isFlipY()
        );
    }
}
