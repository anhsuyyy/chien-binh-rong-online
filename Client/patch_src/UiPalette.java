import com.badlogic.gdx.graphics.Color;

/**
 * Shared NRO typography hierarchy and color palette (Java 8 compatible, <= 120 lines).
 */
public final class UiPalette {
    // 4-tier virtual 1920x1080 font sizes (strictly >= 24.0f)
    public static final float SIZE_WORLD_NAME = 34.0f;
    public static final float SIZE_NPC_NAME = 30.0f;
    public static final float SIZE_TITLE_LG = 32.0f;
    public static final float SIZE_TITLE = 30.0f;
    public static final float SIZE_STAT = 27.0f;
    public static final float SIZE_BTN = 26.0f;
    public static final float SIZE_SLOT = 25.0f;
    public static final float SIZE_DESC = 24.0f;

    // Textra markup tags (TextraTypist quantizes [%N] to 25% steps; use separate 24-25pt TextraLabels instead of [%90] to stay >=24pt!)
    public static final String DESC_SCALE_TAG = "";
    public static final String RESET_SCALE_TAG = "[reset]";
    public static final String TAG_GOLD = "[#FFE040]";
    public static final String TAG_WHITE = "[#FFFFFF]";
    public static final String TAG_CREAM_BROWN = "[#562705]";
    public static final String TAG_GREEN = "[#7CFF5B]";
    public static final String TAG_ICE = "[#7AE8FF]";
    public static final String TAG_RED = "[#FF6B5B]";
    public static final String TAG_UNLEARNED = "[#CCCCCC]";
    public static final String TAG_QUAL_NORMAL = "[#FFFFFF]";
    public static final String TAG_QUAL_RARE = "[#4DFF88]";
    public static final String TAG_QUAL_MYTHIC = "[#FF5555]";
    public static final String TAG_ENHANCE_PURPLE = "[#D68FFF]";

    // LibGDX Color constants
    public static final Color GOLD = new Color(1.0f, 0.8784314f, 0.2509804f, 1.0f);
    public static final Color WHITE = Color.WHITE;
    public static final Color CREAM_BROWN = new Color(0.3372549f, 0.15294118f, 0.019607844f, 1.0f);
    public static final Color GREEN = new Color(0.4862745f, 1.0f, 0.35686275f, 1.0f);
    public static final Color ICE = new Color(0.47843137f, 0.9098039f, 1.0f, 1.0f);
    public static final Color RED = new Color(1.0f, 0.41960785f, 0.35686275f, 1.0f);
    public static final Color UNLEARNED = new Color(0.8f, 0.8f, 0.8f, 1.0f);
    public static final Color CREAM_TEXT = new Color(0.92f, 0.86f, 0.72f, 1.0f);
    public static final Color QUAL_RARE = new Color(0.3019608f, 1.0f, 0.53333336f, 1.0f);
    public static final Color QUAL_MYTHIC = new Color(1.0f, 0.33333334f, 0.33333334f, 1.0f);
    public static final Color ENHANCE_PURPLE = new Color(0.8392157f, 0.56078434f, 1.0f, 1.0f);

    private UiPalette() {}

    public static Color levelColor(boolean met) {
        return met ? GOLD : RED;
    }

    public static String levelTag(boolean met) {
        return met ? TAG_GOLD : TAG_RED;
    }

    public static String levelLine(String label, int level, boolean met) {
        String safeLabel = (label != null) ? label : "";
        return met
            ? (TAG_WHITE + safeLabel + TAG_GOLD + level + "[reset]")
            : (TAG_RED + safeLabel + level + "[reset]");
    }

    public static String wrapDesc(String desc) {
        if (desc == null || desc.isEmpty()) return "";
        return DESC_SCALE_TAG + TAG_WHITE + desc + RESET_SCALE_TAG;
    }

    public static String normalizeMarkupTags(String text) {
        if (text == null || text.isEmpty()) return "";
        String out = text;
        if (out.indexOf("[#fff600]") >= 0) out = out.replace("[#fff600]", TAG_GOLD);
        if (out.indexOf("[#FFF600]") >= 0) out = out.replace("[#FFF600]", TAG_GOLD);
        if (out.indexOf("[yellow]") >= 0) out = out.replace("[yellow]", TAG_GOLD);
        if (out.indexOf("[#ffffff]") >= 0) out = out.replace("[#ffffff]", TAG_WHITE);
        if (out.indexOf("[#85ff4d]") >= 0) out = out.replace("[#85ff4d]", TAG_GREEN);
        if (out.indexOf("[#ff6b6b]") >= 0) out = out.replace("[#ff6b6b]", TAG_RED);
        if (out.indexOf("[red]") >= 0) out = out.replace("[red]", TAG_RED);
        return out;
    }
}
