import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.TextureData;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.Gdx2DPixmap;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.GdxRuntimeException;
import java.io.InputStream;

/**
 * Renders 3-tier ground drop glow (0=White, 1=Gold, 2=Red) with icon auto-scaling,
 * additive blending, vertical loot beams (Gold/Red), and front 4-point sparkles (zero-GC, Android-safe).
 */
public final class DropGlowHelper {
    private static final int KIND_HALO = 0, KIND_BEAM = 1, KIND_SPARKLE = 2;
    private static final String[] CACHE_PATHS = {"resources/server_cache/images/700113.png", "resources/server_cache/icon/700113.png", "resources/images/700113.png", "resources/icon/700113.png"};
    private static final String[] INTERNAL_PATHS = {"images/700113.png", "icon/700113.png"};
    private static acx whiteGlowAcx, beamAcx, sparkleAcx;
    private static boolean builtFromRealAsset = false;
    private static long nextUpgradeCheckMs = 0L;

    private DropGlowHelper() {}

    public static void renderDropGlow(acw g, aaj owner, float drawX, float visBottomY, float visWPx, float visHPx, float alpha) {
        if (g == null || owner == null) return;
        Batch batch = g.j();
        if (batch == null) return;
        int prevSrc = batch.getBlendSrcFunc(), prevDst = batch.getBlendDstFunc();
        int prevSrcA = batch.getBlendSrcFuncAlpha(), prevDstA = batch.getBlendDstFuncAlpha();
        try {
            int tier = owner.getDropQualityTier();
            double phase = computePhase(owner, tier, alpha, System.currentTimeMillis());
            float pulse = 0.5f + 0.5f * (float) Math.sin(phase);
            float baseAlpha = computeBaseAlpha(tier, pulse);
            float iconRef = computeIconRef(visWPx, visHPx);
            float cy = visBottomY + (visHPx / xk.f) * 0.5f;
            float haloSize = (tier == 2 ? Math.max(108.0f, iconRef * 2.25f) * (0.96f + 0.14f * pulse)
                : (tier == 1 ? Math.max(96.0f, iconRef * 2.05f) * (0.95f + 0.12f * pulse)
                : Math.max(82.0f, iconRef * 1.85f) * (0.94f + 0.10f * pulse)));
            acx white = getWhiteGlowAcx();
            acx beam = (tier >= 1) ? getBeamAcx() : null;

            // Normal-blend contrast backing keeps bright grass or sky from washing out White/Red glow
            if (tier != 1) {
                batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
                if (white != null && white.d() != null) {
                    g.a(tier == 2 ? 0.88f : 0.86f, tier == 2 ? 0.06f : 0.94f, tier == 2 ? 0.06f : 1.0f, (tier == 2 ? 0.42f : 0.26f) * baseAlpha);
                    g.a(white, drawX, cy, haloSize, haloSize, 0.0f, acv.e);
                }
                if (tier == 2 && beam != null && beam.d() != null) {
                    g.a(0.88f, 0.06f, 0.06f, 0.34f * baseAlpha);
                    g.a(beam, drawX, visBottomY - 0.02f, Math.max(58.0f, visWPx * 1.12f), Math.max(185.0f, visHPx * 3.3f), 0.0f, acv.h);
                }
            }
            batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
            if (white != null && white.d() != null) {
                g.a(tier == 0 ? 0.92f : 1.0f, tier == 2 ? 0.18f : (tier == 1 ? 0.90f : 0.97f), tier == 2 ? 0.14f : (tier == 1 ? 0.28f : 1.0f),
                    (tier == 2 ? 0.68f : (tier == 1 ? 0.56f : 0.44f)) * baseAlpha);
                g.a(white, drawX, visBottomY, haloSize * (tier == 2 ? 0.85f : (tier == 1 ? 0.78f : 0.72f)),
                    haloSize * (tier == 2 ? 0.28f : (tier == 1 ? 0.26f : 0.24f)), 0.0f, acv.e);
            }
            if (tier >= 1 && beam != null && beam.d() != null) {
                float bw = Math.max(tier == 2 ? 58.0f : 46.0f, visWPx * (tier == 2 ? 1.12f : 0.90f));
                float bh = Math.max(tier == 2 ? 185.0f : 125.0f, visHPx * (tier == 2 ? 3.3f : 2.4f));
                if (tier == 2) drawBeamPair(g, beam, drawX, visBottomY - 0.02f, bw, bh, 1.0f, 0.16f, 0.14f, (0.72f + 0.24f * pulse) * baseAlpha, 1.0f, 0.60f, 0.52f, (0.52f + 0.28f * pulse) * baseAlpha, 0.35f);
                else drawBeamPair(g, beam, drawX, visBottomY - 0.02f, bw, bh, 1.0f, 0.84f, 0.18f, (0.58f + 0.24f * pulse) * baseAlpha, 1.0f, 0.97f, 0.74f, (0.48f + 0.26f * pulse) * baseAlpha, 0.36f);
            }
            acx halo = (tier == 1) ? acx.a(113) : white;
            if (halo == null || halo.d() == null) halo = white;
            if (halo != null && halo.d() != null) {
                g.a(tier == 0 ? 0.96f : 1.0f, tier == 2 ? 0.16f : (tier == 1 ? 0.92f : 0.99f), tier == 2 ? 0.14f : (tier == 1 ? 0.35f : 1.0f), baseAlpha);
                g.a(halo, drawX, cy, haloSize, haloSize, 0.0f, acv.e);
            }
        } finally {
            restoreBatch(g, batch, prevSrc, prevDst, prevSrcA, prevDstA);
        }
    }

    public static void renderDropOverlay(acw g, aaj owner, float drawX, float visBottomY, float visWPx, float visHPx, float alpha) {
        if (g == null || owner == null) return;
        Batch batch = g.j();
        if (batch == null) return;
        int prevSrc = batch.getBlendSrcFunc(), prevDst = batch.getBlendDstFunc();
        int prevSrcA = batch.getBlendSrcFuncAlpha(), prevDstA = batch.getBlendDstFuncAlpha();
        try {
            int tier = owner.getDropQualityTier();
            double phase = computePhase(owner, tier, alpha, System.currentTimeMillis());
            float pulse = 0.5f + 0.5f * (float) Math.sin(phase), iconRef = computeIconRef(visWPx, visHPx);
            float visW_m = visWPx / xk.f, visH_m = visHPx / xk.f;
            batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
            acx white = getWhiteGlowAcx();
            if (white != null && white.d() != null) {
                float shimmerSize = iconRef * 1.15f;
                float shimmerA = (tier == 2 ? 0.26f : (tier == 1 ? 0.21f : 0.15f)) * (0.65f + 0.35f * pulse);
                g.a(tier == 0 ? 0.96f : 1.0f, tier == 2 ? 0.26f : (tier == 1 ? 0.92f : 0.99f), tier == 2 ? 0.20f : (tier == 1 ? 0.35f : 1.0f), shimmerA);
                g.a(white, drawX, visBottomY + visH_m * 0.5f, shimmerSize, shimmerSize, 0.0f, acv.e);
            }
            acx sparkle = getSparkleAcx();
            if (sparkle != null && sparkle.d() != null) {
                float baseStar = (tier == 2 ? 44.0f : (tier == 1 ? 37.0f : 29.0f)) + Math.min(9.0f, iconRef * 0.08f);
                float rot = (float) Math.sin(phase * 0.55) * 28.0f;
                float glint1 = 0.5f + 0.5f * (float) Math.sin(phase * 1.45);
                drawSparkle(g, sparkle, tier, drawX + visW_m * 0.34f, visBottomY + visH_m * 0.80f, Math.max(28.0f, Math.min(56.0f, baseStar * (0.82f + 0.24f * glint1))), rot, glint1);
                if (tier >= 1) {
                    float glint2 = 0.5f + 0.5f * (float) Math.sin(phase * 1.45 + 2.1);
                    drawSparkle(g, sparkle, tier, drawX - visW_m * 0.34f, visBottomY + visH_m * 0.22f, Math.max(28.0f, Math.min(56.0f, baseStar * 0.78f * (0.82f + 0.24f * glint2))), -rot * 0.8f, glint2);
                }
            }
        } finally {
            restoreBatch(g, batch, prevSrc, prevDst, prevSrcA, prevDstA);
        }
    }

    private static void drawBeamPair(acw g, acx beam, float x, float y, float w, float h,
            float r1, float g1, float b1, float a1, float r2, float g2, float b2, float a2, float coreRatio) {
        g.a(r1, g1, b1, a1); g.a(beam, x, y, w, h, 0.0f, acv.h);
        g.a(r2, g2, b2, a2); g.a(beam, x, y, w * coreRatio, h * 0.90f, 0.0f, acv.h);
    }

    private static void drawSparkle(acw g, acx sparkle, int tier, float sx, float sy, float sizePx, float rotDeg, float glint) {
        if (tier == 2) g.a(1.0f, 0.68f, 0.62f, 0.55f + 0.45f * glint);
        else if (tier == 1) g.a(1.0f, 0.95f, 0.60f, 0.50f + 0.50f * glint);
        else g.a(0.96f, 0.99f, 1.0f, 0.45f + 0.55f * glint);
        g.a(sparkle, sx, sy, sizePx, sizePx, rotDeg, acv.e);
    }

    private static float computeIconRef(float w, float h) { return Math.max(36.0f, Math.min(Math.max(h, Math.min(w, h * 1.45f)), 140.0f)); }

    private static double computePhase(aaj owner, int tier, float fallbackAlpha, long nowMs) {
        Vector2 pos = owner.e();
        double offset = (pos != null) ? (pos.x * 1.3 + pos.y * 0.7) : (fallbackAlpha * 3.14);
        // Modulo avoids float precision loss from raw epoch millis inside Math.sin
        return ((nowMs % 600000L) * 0.001) * (2.0 * Math.PI / (tier == 2 ? 1.15 : 1.40)) + offset;
    }

    private static float computeBaseAlpha(int tier, float pulse) {
        return (tier == 2) ? (0.60f + 0.40f * pulse) : (tier == 1 ? (0.52f + 0.48f * pulse) : (0.42f + 0.52f * pulse));
    }

    private static void restoreBatch(acw g, Batch batch, int prevSrc, int prevDst, int prevSrcA, int prevDstA) {
        if (batch.getBlendSrcFunc() != prevSrc || batch.getBlendDstFunc() != prevDst
            || batch.getBlendSrcFuncAlpha() != prevSrcA || batch.getBlendDstFuncAlpha() != prevDstA) {
            batch.setBlendFunctionSeparate(prevSrc, prevDst, prevSrcA, prevDstA);
        }
        g.d();
    }

    private static acx buildManagedAcx(ManagedGlowTextureData td) {
        Texture tex = new Texture(td);
        tex.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        return new acx(tex);
    }

    private static acx getWhiteGlowAcx() {
        if (whiteGlowAcx == null) {
            acx.a(113);
            ManagedGlowTextureData td = new ManagedGlowTextureData(KIND_HALO);
            whiteGlowAcx = buildManagedAcx(td);
            builtFromRealAsset = td.loadedRealAsset;
            return whiteGlowAcx;
        }
        long now = System.currentTimeMillis();
        if (builtFromRealAsset || now < nextUpgradeCheckMs) return whiteGlowAcx;
        nextUpgradeCheckMs = now + 2000L;
        if (acx.a(113) != null && resolveGlowSourceFile() != null) {
            ManagedGlowTextureData td = new ManagedGlowTextureData(KIND_HALO);
            acx upgraded = buildManagedAcx(td);
            if (td.loadedRealAsset) { whiteGlowAcx.g(); whiteGlowAcx = upgraded; builtFromRealAsset = true; }
            else upgraded.g();
        }
        return whiteGlowAcx;
    }

    private static acx getBeamAcx() {
        return (beamAcx != null) ? beamAcx : (beamAcx = buildManagedAcx(new ManagedGlowTextureData(KIND_BEAM)));
    }

    private static acx getSparkleAcx() {
        return (sparkleAcx != null) ? sparkleAcx : (sparkleAcx = buildManagedAcx(new ManagedGlowTextureData(KIND_SPARKLE)));
    }

    private static FileHandle resolveGlowSourceFile() {
        for (String p : CACHE_PATHS) { FileHandle fh = auy.c(p) ? auy.f(p) : null; if (fh != null && fh.exists()) return fh; }
        if (Gdx.files != null) for (String p : INTERNAL_PATHS) { FileHandle fh = Gdx.files.internal(p); if (fh != null && fh.exists()) return fh; }
        return null;
    }

    private static Pixmap buildPixmapForKind(ManagedGlowTextureData owner) {
        if (owner.kind == KIND_BEAM) return buildBeamPixmap(64, 128);
        if (owner.kind == KIND_SPARKLE) return buildSparklePixmap(64, 64);
        return buildWhiteGlowPixmap(owner);
    }

    private static Pixmap buildWhiteGlowPixmap(ManagedGlowTextureData owner) {
        owner.loadedRealAsset = false;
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
                        int sa = (a > 0) ? Math.min(255, (int) Math.round(Math.pow(a / 255.0, 0.72) * 255.0)) : 0;
                        dst.drawPixel(x, y, sa > 0 ? (0xFFFFFF00 | sa) : 0);
                    }
                    owner.loadedRealAsset = true;
                    return dst;
                }
            } finally { if (!src.isDisposed()) src.dispose(); }
        } catch (Throwable ignored) {}
        return buildFallbackRadialGlow(98, 100);
    }

    private static Pixmap newRgbaPixmap(int w, int h) {
        Pixmap pm = new Pixmap(w, h, Pixmap.Format.RGBA8888);
        pm.setBlending(Pixmap.Blending.None);
        return pm;
    }

    private static Pixmap buildFallbackRadialGlow(int w, int h) {
        Pixmap pm = newRgbaPixmap(w, h);
        float cx = w * 0.5f, cy = h * 0.5f, rx = w * 0.48f, ry = h * 0.48f;
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            float dx = (x + 0.5f - cx) / rx, dy = (y + 0.5f - cy) / ry;
            float falloff = Math.max(0.0f, 1.0f - (float) Math.sqrt(dx * dx + dy * dy));
            float a = (falloff > 0.0f) ? (float) Math.pow(falloff * falloff, 0.72) : 0.0f;
            pm.drawPixel(x, y, a > 0.002f ? Color.rgba8888(1.0f, 1.0f, 1.0f, a) : 0);
        }
        return pm;
    }

    private static Pixmap buildBeamPixmap(int w, int h) {
        Pixmap pm = newRgbaPixmap(w, h);
        for (int y = 0; y < h; y++) {
            float v = 1.0f - (y + 0.5f) / h; // Pixmap y=h-1 is bottom (v=0), y=0 is top (v=1)
            float foot = (v < 0.10f) ? (v / 0.10f) : 1.0f;
            float vert = (foot * foot * (3.0f - 2.0f * foot)) * (float) Math.pow(Math.max(0.0f, 1.0f - v), 1.50);
            for (int x = 0; x < w; x++) {
                float nx = ((x + 0.5f) - w * 0.5f) / (w * 0.5f), edge = Math.max(0.0f, 1.0f - nx * nx);
                float horiz = Math.min(1.0f, ((float) Math.exp(-nx * nx * 16.0) + (float) Math.exp(-nx * nx * 4.2) * 0.55f) * edge);
                float a = Math.min(1.0f, vert * horiz);
                pm.drawPixel(x, y, a > 0.002f ? Color.rgba8888(1.0f, 1.0f, 1.0f, a) : 0);
            }
        }
        return pm;
    }

    private static Pixmap buildSparklePixmap(int w, int h) {
        Pixmap pm = newRgbaPixmap(w, h);
        float cx = w * 0.5f, cy = h * 0.5f, r = w * 0.47f;
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            float dx = (x + 0.5f - cx) / r, dy = (y + 0.5f - cy) / r, adx = Math.abs(dx), ady = Math.abs(dy);
            float tipFade = Math.max(0.0f, 1.0f - (float) Math.pow(Math.max(adx, ady), 3.0));
            double arms = Math.exp(-adx * 10.0 - ady * 1.4) + Math.exp(-ady * 10.0 - adx * 1.4);
            float a = Math.min(1.0f, (float) (arms + Math.exp(-(dx * dx + dy * dy) * 18.0)) * tipFade);
            pm.drawPixel(x, y, a > 0.002f ? Color.rgba8888(1.0f, 1.0f, 1.0f, a) : 0);
        }
        return pm;
    }

    private static final class ManagedGlowTextureData implements TextureData {
        private final int kind;
        private int width, height;
        private Pixmap pixmap;
        private boolean prepared, loadedRealAsset;
        private ManagedGlowTextureData(int kind) {
            this.kind = kind;
            this.width = (kind == KIND_BEAM || kind == KIND_SPARKLE) ? 64 : 98;
            this.height = (kind == KIND_BEAM) ? 128 : (kind == KIND_SPARKLE ? 64 : 100);
        }
        @Override public TextureData.TextureDataType getType() { return TextureData.TextureDataType.Pixmap; }
        @Override public boolean isPrepared() { return prepared; }
        @Override public void prepare() {
            if (prepared) return;
            this.pixmap = buildPixmapForKind(this); this.width = this.pixmap.getWidth(); this.height = this.pixmap.getHeight(); this.prepared = true;
        }
        @Override public Pixmap consumePixmap() {
            if (!prepared || pixmap == null) throw new GdxRuntimeException("Call prepare() before consumePixmap()");
            Pixmap pm = pixmap; pixmap = null; prepared = false; return pm;
        }
        @Override public boolean disposePixmap() { return true; }
        @Override public void consumeCustomData(int target) { throw new GdxRuntimeException("Unsupported"); }
        @Override public int getWidth() { return width; } @Override public int getHeight() { return height; }
        @Override public Pixmap.Format getFormat() { return Pixmap.Format.RGBA8888; }
        @Override public boolean useMipMaps() { return false; } @Override public boolean isManaged() { return true; }
    }
}
