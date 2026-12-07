import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.utils.Array;

/**
 * 1:1 port of NRO mFont.cs (31 TeaMobi colorJava palette, barmeneb/chelthm/staccato x4 TTF,
 * exact align LEFT=0, RIGHT=1, CENTER=2, shadow font pass, and splitFontArray).
 */
public class NroMFont {
    public static final int LEFT = 0, RIGHT = 1, CENTER = 2;

    public static final int[] colorJava = new int[] {
        0, 16711680, 6520319, 16777215, 16755200, 5449989, 21285, 52224, 7386228, 16771788,
        0, 65535, 21285, 16776960, 5592405, 16742263, 33023, 8701737, 15723503, 7999781,
        16768815, 14961237, 4124899, 4671303, 16096312, 16711680, 16755200, 52224, 16777215, 6520319,
        16096312
    };

    public static final NroMFont gI = new NroMFont(0);
    public static final NroMFont tahoma_7b_red = new NroMFont(1);
    public static final NroMFont tahoma_7b_blue = new NroMFont(2);
    public static final NroMFont tahoma_7b_white = new NroMFont(3);
    public static final NroMFont tahoma_7b_yellow = new NroMFont(4);
    public static final NroMFont tahoma_7b_yellowSmall = tahoma_7b_yellow;
    public static final NroMFont tahoma_7b_dark = new NroMFont(5);
    public static final NroMFont tahoma_7b_green2 = new NroMFont(6);
    public static final NroMFont tahoma_7b_green = new NroMFont(7);
    public static final NroMFont tahoma_7b_focus = new NroMFont(8);
    public static final NroMFont tahoma_7b_unfocus = new NroMFont(9);
    public static final NroMFont tahoma_7 = new NroMFont(10);
    public static final NroMFont tahoma_7_blue1 = new NroMFont(11);
    public static final NroMFont tahoma_7_blue1Small = tahoma_7_blue1;
    public static final NroMFont tahoma_7_green2 = new NroMFont(12);
    public static final NroMFont tahoma_7_yellow = new NroMFont(13);
    public static final NroMFont tahoma_7_grey = new NroMFont(14);
    public static final NroMFont tahoma_7_red = new NroMFont(15);
    public static final NroMFont tahoma_7_blue = new NroMFont(16);
    public static final NroMFont tahoma_7_green = new NroMFont(17);
    public static final NroMFont tahoma_7_white = new NroMFont(18);
    public static final NroMFont tahoma_8b = new NroMFont(19);
    public static final NroMFont number_yellow = new NroMFont(20);
    public static final NroMFont number_red = new NroMFont(21);
    public static final NroMFont number_green = new NroMFont(22);
    public static final NroMFont number_gray = new NroMFont(23);
    public static final NroMFont number_orange = new NroMFont(24);
    public static final NroMFont bigNumber_red = new NroMFont(25);
    public static final NroMFont bigNumber_yellow = new NroMFont(26);
    public static final NroMFont bigNumber_green = new NroMFont(27);
    public static final NroMFont bigNumber_While = new NroMFont(28);
    public static final NroMFont bigNumber_blue = new NroMFont(29);
    public static final NroMFont bigNumber_orange = new NroMFont(30);
    public static final NroMFont bigNumber_black = new NroMFont(31);
    public static final NroMFont tahoma_8b_white = new NroMFont(32);
    public static final NroMFont tahoma_7_greySmall = tahoma_7_grey;
    public static final NroMFont tahoma_7b_yellowSmall2 = tahoma_7_yellow;
    public static final NroMFont tahoma_7b_green2Small = tahoma_7b_green2;
    public static final NroMFont tahoma_7_whiteSmall = tahoma_7_white;
    public static final NroMFont tahoma_7b_greenSmall = tahoma_7b_green;

    private static BitmapFont fontBarmeneb, fontChelthm;
    private static int loadedZoom = -1;
    private static final GlyphLayout sharedLayout = new GlyphLayout();

    public final int id;
    private final Color color;
    private final int yAdd;
    private final Color borderColor;

    private NroMFont(int id) {
        this.id = id;
        if ((id > 0 && id < 10) || id == 19) this.yAdd = 1;
        else if (id >= 10 && id <= 18) this.yAdd = 2;
        else this.yAdd = 0;

        if (id == 32) {
            this.color = Color.WHITE.cpy();
            this.borderColor = null;
        } else if (id < 25) {
            this.color = fromRgb(colorJava[Math.max(0, Math.min(30, id))]);
            this.borderColor = null;
        } else {
            this.color = bigColor(id);
            this.borderColor = bigBorderColor(id);
        }
    }

    private static Color fromRgb(int rgb) {
        return new Color(((rgb >> 16) & 0xFF) / 255f, ((rgb >> 8) & 0xFF) / 255f, (rgb & 0xFF) / 255f, 1f);
    }

    private static Color bigColor(int id) {
        switch (id) {
            case 25: return Color.RED.cpy();
            case 26: return Color.YELLOW.cpy();
            case 27: return Color.GREEN.cpy();
            case 28: return Color.WHITE.cpy();
            case 29: return fromRgb(40404);
            case 30: return Color.RED.cpy();
            default: return Color.BLACK.cpy();
        }
    }

    private static Color bigBorderColor(int id) {
        switch (id) {
            case 25: return fromRgb(6029312);
            case 26: return fromRgb(7169025);
            case 27: return fromRgb(7680);
            case 28: return fromRgb(0);
            case 29: return fromRgb(9264);
            default: return fromRgb(6029312);
        }
    }

    private BitmapFont getBitmapFont() {
        ensureFontsLoaded();
        if (id == 32 || (id > 0 && id < 10) || id == 19 || id > 24) return fontBarmeneb;
        return fontChelthm;
    }

    private static synchronized void ensureFontsLoaded() {
        int z = Math.max(2, NroMGraphics.zoomLevel());
        if (fontBarmeneb != null && loadedZoom == z) return;
        disposeIfOwned(fontBarmeneb);
        disposeIfOwned(fontChelthm);
        loadedZoom = z;
        fontBarmeneb = loadTtf("barmeneb", Math.max(14, Math.round(16f * z / 2f)));
        fontChelthm = loadTtf("chelthm", Math.max(12, Math.round(14f * z / 2f)));
    }

    private static void disposeIfOwned(BitmapFont bf) {
        if (bf != null && bf != aeh.e) {
            try { bf.dispose(); } catch (Throwable ignored) {}
        }
    }

    private static BitmapFont loadTtf(String name, int sizePx) {
        if (Gdx.files != null) {
            FileHandle fh = Gdx.files.internal("nro_x4/fontsys/" + name + ".ttf");
            if (!fh.exists()) fh = Gdx.files.internal("fonts/" + name + ".ttf");
            if (fh.exists()) {
                try {
                    FreeTypeFontGenerator gen = new FreeTypeFontGenerator(fh);
                    FreeTypeFontGenerator.FreeTypeFontParameter p = new FreeTypeFontGenerator.FreeTypeFontParameter();
                    p.size = sizePx;
                    p.hinting = FreeTypeFontGenerator.Hinting.Slight;
                    p.gamma = 1.15f;
                    p.borderGamma = 1.15f;
                    p.renderCount = 1;
                    p.kerning = true;
                    p.color = Color.WHITE;
                    p.characters = aeh.a;
                    p.genMipMaps = false;
                    p.minFilter = Texture.TextureFilter.Linear;
                    p.magFilter = Texture.TextureFilter.Linear;
                    BitmapFont bf = gen.generateFont(p);
                    bf.setUseIntegerPositions(false);
                    gen.dispose();
                    return bf;
                } catch (Throwable ignored) {}
            }
        }
        return aeh.e != null ? aeh.e : new BitmapFont();
    }

    public int getWidth(String s) {
        if (s == null || s.isEmpty()) return 0;
        BitmapFont bf = getBitmapFont();
        if (bf == null) return s.length() * 6;
        bf.getData().setScale(1f, 1f);
        sharedLayout.setText(bf, s);
        return Math.round(sharedLayout.width / (float) Math.max(2, NroMGraphics.zoomLevel()));
    }

    public int getHeight() {
        BitmapFont bf = getBitmapFont();
        if (bf == null) return 12;
        int z = Math.max(2, NroMGraphics.zoomLevel());
        return Math.max(10, Math.round(bf.getLineHeight() / (float) z));
    }

    public void drawString(NroMGraphics g, String st, int x, int y, int align) {
        if (st == null || st.isEmpty()) return;
        if (id > 24 && borderColor != null) {
            for (int dxPhys = -1; dxPhys <= 1; dxPhys++) {
                for (int dyPhys = -1; dyPhys <= 1; dyPhys++) {
                    if (dxPhys != 0 || dyPhys != 0) {
                        this.drawWithColor(g, st, x, y, dxPhys, dyPhys, align, borderColor);
                    }
                }
            }
        }
        this.drawWithColor(g, st, x, y, 0, 0, align, color);
    }

    public void drawString(NroMGraphics g, String st, int x, int y, int align, NroMFont shadow) {
        if (st == null || st.isEmpty()) return;
        if (shadow != null) this.drawWithColor(g, st, x, y, 1, 1, align, shadow.color);
        drawString(g, st, x, y, align);
    }

    public void drawStringBorder(NroMGraphics g, String st, int x, int y, int align) {
        drawStringBorder(g, st, x, y, align, null);
    }

    public void drawStringBorder(NroMGraphics g, String st, int x, int y, int align, NroMFont borderFont) {
        if (st == null || st.isEmpty()) return;
        Color bdCol = borderFont != null ? borderFont.color : Color.BLACK;
        for (int dxPhys = -1; dxPhys <= 1; dxPhys++) {
            for (int dyPhys = -1; dyPhys <= 1; dyPhys++) {
                if (dxPhys != 0 || dyPhys != 0) {
                    this.drawWithColor(g, st, x, y, dxPhys, dyPhys, align, bdCol);
                }
            }
        }
        this.drawWithColor(g, st, x, y, 0, 0, align, color);
    }

    private void drawWithColor(NroMGraphics gr, String st, int x, int y, int dxPhys, int dyPhys, int align, Color col) {
        Batch batch = gr != null ? gr.getBatch() : null;
        BitmapFont bf = getBitmapFont();
        if (batch == null || bf == null) return;
        int z = Math.max(2, NroMGraphics.zoomLevel());
        bf.getData().setScale(1f, 1f);
        sharedLayout.setText(bf, st);
        float wPhys = sharedLayout.width;
        float physX = (x + gr.getTranslateX()) * z;
        if (align == RIGHT) physX -= wPhys;
        else if (align == CENTER) physX -= wPhys * 0.5f;
        physX = Math.round(physX) + dxPhys;
        float physYTop = Math.round((y + gr.getTranslateY() + yAdd + 1) * z) + dyPhys;

        bf.getData().setScale(NroMGraphics.stagePerPhysX(), NroMGraphics.stagePerPhysY());
        bf.setColor(col);
        sharedLayout.setText(bf, st);
        bf.draw(batch, sharedLayout, physX * NroMGraphics.stagePerPhysX(), gr.getStageH() - physYTop * NroMGraphics.stagePerPhysY());
        bf.getData().setScale(1f, 1f);
        bf.setColor(Color.WHITE);
    }

    public String[] splitFontArray(String src, int lineWidth) {
        if (src == null || src.isEmpty()) return new String[0];
        Array<String> lines = new Array<String>();
        StringBuilder cur = new StringBuilder();
        for (int i = 0; i < src.length(); i++) {
            char ch = src.charAt(i);
            if (ch == '\n' || ch == '\b') {
                lines.add(cur.toString());
                cur.setLength(0);
                continue;
            }
            cur.append(ch);
            if (getWidth(cur.toString()) > lineWidth) {
                String s = cur.toString();
                int sp = s.lastIndexOf(' ');
                if (sp <= 0) sp = s.length() - 1;
                lines.add(s.substring(0, sp));
                i -= (s.length() - sp) - 1;
                if (s.charAt(sp) != ' ') i--;
                cur.setLength(0);
            }
        }
        if (cur.length() > 0) lines.add(cur.toString());
        if (lines.size == 0) lines.add("");
        return lines.toArray(String.class);
    }
}
