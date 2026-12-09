import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.TextureData;
import com.badlogic.gdx.graphics.g2d.Gdx2DPixmap;
import com.badlogic.gdx.utils.GdxRuntimeException;
import java.io.InputStream;

/**
 * Renders 3-tier ground drop glow (0=White, 1=Gold, 2=Red) using a lazy,
 * Android-safe managed white TextureData mask derived from 700113.png (zero-GC per frame).
 */
public final class DropGlowHelper {
    private static final String[] CACHE_PATHS = {"resources/server_cache/images/700113.png", "resources/server_cache/icon/700113.png", "resources/images/700113.png", "resources/icon/700113.png"};
    private static final String[] INTERNAL_PATHS = {"images/700113.png", "icon/700113.png"};
    private static acx whiteGlowAcx;
    private static boolean builtFromRealAsset = false;
    private static long nextUpgradeCheckMs = 0L;

    private DropGlowHelper() {}

    public static void renderDropGlow(acw g, aaj owner, float cx, float cy, float itemScale, float alpha) {
        if (g == null || owner == null || alpha <= 0.001f) return;
        int tier = owner.getDropQualityTier();
        if (tier == 1) {
            acx gold = acx.a(113);
            if (gold != null && gold.d() != null) {
                g.a(1.0f, 1.0f, 1.0f, alpha);
                g.a(gold, cx, cy, gold.b() * itemScale, gold.c() * itemScale, 0.0f, acv.e);
                g.d();
            }
            return;
        }
        acx white = getWhiteGlowAcx();
        if (white == null || white.d() == null) return;
        g.a(1.0f, tier == 2 ? 0.16f : 1.0f, tier == 2 ? 0.14f : 1.0f, tier == 2 ? alpha : alpha * 0.92f);
        g.a(white, cx, cy, white.b() * itemScale, white.c() * itemScale, 0.0f, acv.e);
        g.d();
    }

    private static acx buildWhiteGlowAcx(WhiteGlowTextureData td) {
        Texture tex = new Texture(td);
        tex.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        return new acx(tex);
    }

    private static acx getWhiteGlowAcx() {
        if (whiteGlowAcx == null) {
            acx.a(113);
            WhiteGlowTextureData td = new WhiteGlowTextureData();
            whiteGlowAcx = buildWhiteGlowAcx(td);
            builtFromRealAsset = td.loadedRealAsset;
            return whiteGlowAcx;
        }
        long now = System.currentTimeMillis();
        if (builtFromRealAsset || now < nextUpgradeCheckMs) return whiteGlowAcx;
        nextUpgradeCheckMs = now + 2000L;
        if (acx.a(113) != null && resolveGlowSourceFile() != null) {
            WhiteGlowTextureData td = new WhiteGlowTextureData();
            acx upgraded = buildWhiteGlowAcx(td);
            if (td.loadedRealAsset) {
                whiteGlowAcx.g();
                whiteGlowAcx = upgraded;
                builtFromRealAsset = true;
            } else upgraded.g();
        }
        return whiteGlowAcx;
    }

    private static FileHandle resolveGlowSourceFile() {
        for (String p : CACHE_PATHS) { FileHandle fh = auy.c(p) ? auy.f(p) : null; if (fh != null && fh.exists()) return fh; }
        if (Gdx.files != null) for (String p : INTERNAL_PATHS) { FileHandle fh = Gdx.files.internal(p); if (fh != null && fh.exists()) return fh; }
        return null;
    }

    private static Pixmap buildWhiteGlowPixmap(WhiteGlowTextureData owner) {
        if (owner != null) owner.loadedRealAsset = false;
        FileHandle fh = resolveGlowSourceFile();
        if (fh == null || !fh.exists()) return buildFallbackRadialGlow(98, 100);
        try (InputStream in = fh.read()) {
            Gdx2DPixmap g2d = Gdx2DPixmap.newPixmap(in, Gdx2DPixmap.GDX2D_FORMAT_RGBA8888);
            Pixmap src = (g2d != null) ? new Pixmap(g2d) : null;
            if (src != null) try {
                int w = src.getWidth(), h = src.getHeight();
                if (w > 0 && h > 0) {
                    Pixmap dst = new Pixmap(w, h, Pixmap.Format.RGBA8888);
                    dst.setBlending(Pixmap.Blending.None);
                    for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                        int a = src.getPixel(x, y) & 0xFF;
                        dst.drawPixel(x, y, a > 0 ? (0xFFFFFF00 | a) : 0);
                    }
                    if (owner != null) owner.loadedRealAsset = true;
                    return dst;
                }
            } finally { if (!src.isDisposed()) src.dispose(); }
        } catch (Throwable ignored) {}
        return buildFallbackRadialGlow(98, 100);
    }

    private static Pixmap buildFallbackRadialGlow(int w, int h) {
        Pixmap pm = new Pixmap(w, h, Pixmap.Format.RGBA8888);
        pm.setBlending(Pixmap.Blending.None);
        float cx = w * 0.5f, cy = h * 0.5f, rx = w * 0.48f, ry = h * 0.48f;
        for (int y = 0; y < h; y++) {
            float dy = (y + 0.5f - cy) / ry;
            for (int x = 0; x < w; x++) {
                float dx = (x + 0.5f - cx) / rx, falloff = Math.max(0.0f, 1.0f - (float) Math.sqrt(dx * dx + dy * dy)), a = falloff * falloff;
                pm.drawPixel(x, y, a > 0.002f ? Color.rgba8888(1.0f, 1.0f, 1.0f, a) : 0);
            }
        }
        return pm;
    }

    private static final class WhiteGlowTextureData implements TextureData {
        private int width = 98, height = 100;
        private Pixmap pixmap;
        private boolean prepared, loadedRealAsset;
        @Override public TextureData.TextureDataType getType() { return TextureData.TextureDataType.Pixmap; }
        @Override public boolean isPrepared() { return prepared; }
        @Override public void prepare() {
            if (prepared) return;
            this.pixmap = buildWhiteGlowPixmap(this); this.width = this.pixmap.getWidth(); this.height = this.pixmap.getHeight(); this.prepared = true;
        }
        @Override public Pixmap consumePixmap() {
            if (!prepared || pixmap == null) throw new GdxRuntimeException("Call prepare() before consumePixmap()");
            Pixmap pm = pixmap; pixmap = null; prepared = false; return pm;
        }
        @Override public boolean disposePixmap() { return true; }
        @Override public void consumeCustomData(int target) { throw new GdxRuntimeException("Unsupported"); }
        @Override public int getWidth() { return width; }
        @Override public int getHeight() { return height; }
        @Override public Pixmap.Format getFormat() { return Pixmap.Format.RGBA8888; }
        @Override public boolean useMipMaps() { return false; }
        @Override public boolean isManaged() { return true; }
    }
}
