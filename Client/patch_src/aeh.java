import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.utils.ObjectMap;
import com.github.tommyettinger.textra.Font;

public class aeh {
    public static final String a = "AÀÁẢÃẠĂẰẮẲẴẶÂẦẤẨẪẬBCDĐEÈÉẺẼẸÊỀẾỂỄỆFGHIÌÍỈĨỊJKLMN\nOÒÓỎÕỌÔỒỐỔỖỘƠỜỚỞỠỢPQRSTUÙÚỦŨỤŨƯỪỨỬỮỰVWXYÝỲỶỸỴZaàá\nảãạăằắẳẵặâầấẩẫậbcdđeèéẻẽẹêềếểễệfghiìíỉĩịjklmnoòó\nỏõọôồốổỗộơờớởỡợpqrstuùúủũụũưừứửữựvwxyýỳỷỹỵz012345\n6789~`!@#$%^&*()_-+=[{]}\\|;:'\",<.>/?";
    public static final String b = "0123456789";
    public static final String c = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
    public static final String d = "~`!@#$%^&*()_-+=[{]}\\|;:'\",<.>/?";

    public static BitmapFont e;
    public static BitmapFont f;
    public static BitmapFont g;
    public static BitmapFont h;
    public static BitmapFont i;
    public static BitmapFont j;
    public static BitmapFont k;
    public static BitmapFont l;
    public static BitmapFont m;
    public static BitmapFont n;
    public static BitmapFont o;
    public static BitmapFont p;
    public static BitmapFont q;
    private static final ObjectMap<String, Font> r = new ObjectMap<String, Font>();
    private static final ObjectMap<BitmapFont, Float> BASE_SIZE = new ObjectMap<BitmapFont, Float>();
    // 32px width ratio vs Saira-Bold is 0.923x (capHeight 23==23) and chelthm vs JosefinSans-Medium is 0.996x -> 1.0f prevents overflow & preserves >=24pt sharpness
    private static final float FONT_SCALE_CAL = 1.0f;

    static {
        e = a("nro_x4/fontsys/barmeneb", 50, Color.WHITE, 0.0f, Color.BLACK, a, 0, 0, Color.WHITE, 0, 0);
        f = a("nro_x4/fontsys/barmeneb", 50, Color.WHITE, 2.4f, Color.BLACK, a);
        g = a("nro_x4/fontsys/barmeneb", 50, Color.WHITE, 1.2f, new Color(0.18f, 0.09f, 0.02f, 0.95f), a, 1, 1, new Color(0.2784314f, 0.16470589f, 0.0f, 1.0f));
        h = a("nro_x4/fontsys/barmeneb", 50, Color.WHITE, 0.0f, Color.BLACK, a, 0, 0, Color.WHITE, 0, 0);

        i = a("nro_x4/fontsys/barmeneb", 50, Color.WHITE, 0.0f, Color.BLACK, a, 0, 0, Color.WHITE, 0, 0);
        j = a("nro_x4/fontsys/barmeneb", 50, Color.WHITE, 2.8f, Color.BLACK, a, 0, 0, Color.WHITE, 0, 0);
        k = a("nro_x4/fontsys/chelthm", 50, Color.WHITE, 0.0f, Color.BLACK, a, 0, 0, Color.WHITE, 0, 0);
        l = a("nro_x4/fontsys/chelthm", 50, Color.WHITE, 0.0f, Color.BROWN, a, 0, 0, Color.WHITE, 0, 0);
        m = a("nro_x4/fontsys/chelthm", 50, Color.WHITE, 1.0f, Color.BROWN, a, 0, 0, Color.WHITE, 0, 0);

        n = a("fonts/damage/damage.fnt");
        o = a("fonts/miss/miss.fnt");
        p = a("fonts/exp/exp.fnt");
        q = a("fonts/crit/crit.fnt");
    }

    public aeh() {
    }

    public static BitmapFont a(String path) {
        FileHandle fh = Gdx.files.internal(path);
        return new BitmapFont(fh, false);
    }

    private static FileHandle resolveTtfFile(String fontName) {
        String path = "nro_x4/fontsys/barmeneb.ttf";
        if (fontName != null && !fontName.isEmpty()) {
            if ("Saira-Bold".equals(fontName) || "JosefinSans-Bold".equals(fontName)) {
                path = "nro_x4/fontsys/barmeneb.ttf";
            } else if ("JosefinSans-Medium".equals(fontName) || "JosefinSans-SemiBold".equals(fontName)) {
                path = "nro_x4/fontsys/chelthm.ttf";
            } else {
                String withExt = fontName.endsWith(".ttf") ? fontName : (fontName + ".ttf");
                path = (fontName.startsWith("nro_x4/") || fontName.indexOf('/') >= 0) ? withExt : ("fonts/" + withExt);
            }
        }
        FileHandle fh = Gdx.files.internal(path);
        if (!fh.exists()) {
            fh = Gdx.files.internal("fonts/Saira-Bold.ttf");
        }
        return fh;
    }

    private static int scaleShadowOffset(int offset, float scaleRatio) {
        if (offset == 0) {
            return 0;
        }
        int scaled = Math.round(offset * scaleRatio);
        if (scaled == 0) {
            return offset > 0 ? 1 : -1;
        }
        return scaled;
    }

    private static BitmapFont generateTtf(
            String fontName,
            int size,
            Color color,
            float borderWidth,
            Color borderColor,
            String characters,
            int spaceX,
            int spaceY,
            Color shadowColor,
            int shadowOffsetX,
            int shadowOffsetY) {
        FreeTypeFontGenerator generator = new FreeTypeFontGenerator(resolveTtfFile(fontName));
        try {
            int bakeSize = (size >= 45) ? Math.max(16, Math.round(size * 0.64f)) : Math.max(1, size);
            float scaleRatio = (size >= 45 && size > 0) ? ((float) bakeSize / (float) size) : 1.0f;
            FreeTypeFontGenerator.FreeTypeFontParameter param = new FreeTypeFontGenerator.FreeTypeFontParameter();
            param.characters = characters;
            param.size = bakeSize;
            param.color = color;
            param.minFilter = Texture.TextureFilter.Linear;
            param.magFilter = Texture.TextureFilter.Linear;
            param.genMipMaps = false;
            param.gamma = 1.15f;
            param.borderGamma = 1.15f;
            param.renderCount = 1;
            param.kerning = true;
            param.hinting = FreeTypeFontGenerator.Hinting.Slight;
            param.borderWidth = borderWidth * scaleRatio;
            param.borderColor = borderColor;
            param.spaceX = spaceX;
            param.spaceY = spaceY;
            if (shadowOffsetX != 0 || shadowOffsetY != 0) {
                param.shadowColor = shadowColor;
                param.shadowOffsetX = scaleShadowOffset(shadowOffsetX, scaleRatio);
                param.shadowOffsetY = scaleShadowOffset(shadowOffsetY, scaleRatio);
            }
            BitmapFont bmp = generator.generateFont(param);
            bmp.setUseIntegerPositions(false);
            BASE_SIZE.put(bmp, (float) bakeSize);
            return bmp;
        } finally {
            generator.dispose();
        }
    }

    public static BitmapFont a(
            String fontName,
            int size,
            Color color,
            float borderWidth,
            Color borderColor,
            String characters,
            int shadowOffsetX,
            int shadowOffsetY,
            Color shadowColor) {
        return generateTtf(fontName, size, color, borderWidth, borderColor, characters, 0, 0, shadowColor, shadowOffsetX, shadowOffsetY);
    }

    public static BitmapFont a(
            String fontName,
            int size,
            Color color,
            float borderWidth,
            Color borderColor,
            String characters) {
        return generateTtf(fontName, size, color, borderWidth, borderColor, characters, 0, 0, null, 0, 0);
    }

    public static BitmapFont a(
            String fontName,
            int size,
            Color color,
            float borderWidth,
            Color borderColor,
            String characters,
            int spaceX,
            int spaceY,
            Color shadowColor,
            int shadowOffsetX,
            int shadowOffsetY) {
        return generateTtf(fontName, size, color, borderWidth, borderColor, characters, spaceX, spaceY, shadowColor, shadowOffsetX, shadowOffsetY);
    }

    public static BitmapFont a(BitmapFont font, float size, Color color) {
        return a(font, size, color.r, color.g, color.b, color.a);
    }

    public static BitmapFont a(BitmapFont font, float size, float r, float g, float b, float a) {
        if (font == null) {
            return null;
        }
        float denom = BASE_SIZE.get(font, 50.0f);
        font.getData().setScale((size * FONT_SCALE_CAL) / denom);
        font.setColor(r, g, b, a);
        return font;
    }

    public static Font a(BitmapFont font, int size) {
        return a(font, size, Color.WHITE);
    }

    public static Font a(BitmapFont font, int size, Color color) {
        String key = font.hashCode() + "_" + size;
        Font textraFont = r.get(key);
        if (textraFont == null) {
            a(font, (float) size, color);
            textraFont = new Font(font);
            textraFont.useIntegerPositions(false);
            r.put(key, textraFont);
        }
        return textraFont;
    }

    public static Font a(BitmapFont font, int size, float lineHeight) {
        return a(font, size, Color.WHITE, lineHeight);
    }

    public static Font a(BitmapFont font, int size, Color color, float lineHeight) {
        a(font, (float) size, color);
        float denom = BASE_SIZE.get(font, 50.0f);
        float sy = (denom > 0.0f) ? ((size * FONT_SCALE_CAL) / denom) : 1.0f;
        float effLineHeight = lineHeight;
        boolean compactSingleLine = (lineHeight > 0.0f && lineHeight < 1.25f);
        if (compactSingleLine) {
            effLineHeight = (sy > 0.1f && sy < 0.99f) ? (lineHeight / sy) : lineHeight;
        } else if (denom > 0.0f && denom < 49.5f && lineHeight > 0.0f) {
            effLineHeight = lineHeight * (denom / 50.0f);
            if (effLineHeight < 1.32f) effLineHeight = 1.32f;
            if (effLineHeight > 1.42f) effLineHeight = 1.42f;
        }
        float yAdj = compactSingleLine ? (font != null ? font.getDescent() * 0.5f : 0.0f) : 0.0f;
        Font textraFont = new Font(font, Font.DistanceFieldType.STANDARD, 0.0f, yAdj, 0.0f, 0.0f, false);
        if (effLineHeight > 0.0f) {
            textraFont.adjustLineHeight(effLineHeight);
        }
        textraFont.useIntegerPositions(false);
        return textraFont;
    }
}
