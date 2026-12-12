import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.TextureData;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.GdxRuntimeException;

/**
 * Renders classic 700113 gold glow behind every ground drop and adds
 * 4-point twinkling stars in front of tiered equipment (0=White, 1=Gold, 2=Red).
 */
public final class DropGlowHelper {
    private static final float ITEM_SCALE = 0.7f;
    private static final int SPARKLE_SIZE = 64;
    private static acx sparkleAcx;

    private DropGlowHelper() {}

    public static boolean isTieredEquipment(aaj owner) {
        agn tpl = (owner != null) ? owner.aa() : null;
        return tpl != null && tpl.b >= 1 && tpl.b <= 4;
    }

    public static boolean isBlackStarDrop(aaj owner) {
        agn tpl = (owner != null) ? owner.aa() : null;
        return tpl != null && tpl.a >= 289 && tpl.a <= 295;
    }

    public static void renderDropGlow(acw g, aaj owner, float drawX, float visBottomY, float visWPx, float visHPx, float alpha) {
        if (g == null || owner == null) return;
        acx gold = acx.a(113);
        if (gold == null || gold.d() == null || gold.b() <= 0 || gold.c() <= 0) return;
        boolean isBs = isBlackStarDrop(owner);
        float glowScale = isBs ? 1.85f : ITEM_SCALE;
        float ppm = (xk.f > 0.0f) ? xk.f : 100.0f;
        float cy = visBottomY + (visHPx / ppm) * 0.5f;
        float a = Math.max(0.0f, Math.min(1.0f, alpha));
        if (isBs) g.a(1.0f, 0.65f, 0.25f, 0.55f + 0.45f * a);
        else g.a(1.0f, 1.0f, 1.0f, a);
        g.a(gold, drawX, cy, gold.b() * glowScale, gold.c() * glowScale, 0.0f, acv.e);
        g.d();
    }

    public static void renderDropOverlay(acw g, aaj owner, float drawX, float visBottomY, float visWPx, float visHPx, float alpha) {
        boolean isBs = isBlackStarDrop(owner);
        if (g == null || (!isTieredEquipment(owner) && !isBs)) return;
        Batch batch = g.j();
        if (batch == null) return;
        acx sparkle = getSparkleAcx();
        if (sparkle == null || sparkle.d() == null) return;
        int prevSrc = batch.getBlendSrcFunc(), prevDst = batch.getBlendDstFunc();
        int prevSrcA = batch.getBlendSrcFuncAlpha(), prevDstA = batch.getBlendDstFuncAlpha();
        try {
            int tier = isBs ? 2 : owner.getDropQualityTier();
            double phase = computePhase(owner, tier, alpha, System.currentTimeMillis());
            float ppm = (xk.f > 0.0f) ? xk.f : 100.0f;
            float visW_m = visWPx / ppm, visH_m = visHPx / ppm;
            float glint1 = 0.5f + 0.5f * (float) Math.sin(phase * 1.45);
            float glint2 = 0.5f + 0.5f * (float) Math.sin(phase * 1.45 + 2.1);
            float rot1 = (float) Math.sin(phase * 0.55) * 28.0f;
            float rot2 = -rot1 * 0.8f;
            float size1 = (tier == 2) ? (42.0f + 12.0f * glint1) : (tier == 1 ? (38.0f + 12.0f * glint1) : (34.0f + 10.0f * glint1));
            float size2 = (tier == 2) ? (30.0f + 10.0f * glint2) : (28.0f + 8.0f * glint2);
            float sx1 = drawX + visW_m * 0.34f, sy1 = visBottomY + visH_m * 0.80f;
            float sx2 = drawX - visW_m * 0.34f, sy2 = visBottomY + visH_m * 0.22f;

            batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
            drawTierPass(g, sparkle, tier, false, sx1, sy1, size1, rot1, glint1, sx2, sy2, size2, rot2, glint2);
            batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
            drawTierPass(g, sparkle, tier, true, sx1, sy1, size1, rot1, glint1, sx2, sy2, size2, rot2, glint2);
        } finally {
            restoreBatch(g, batch, prevSrc, prevDst, prevSrcA, prevDstA);
        }
    }

    private static void drawTierPass(acw g, acx sparkle, int tier, boolean core,
            float sx1, float sy1, float size1, float rot1, float g1,
            float sx2, float sy2, float size2, float rot2, float g2) {
        float scale = core ? (tier == 2 ? 0.60f : (tier == 1 ? 0.68f : 0.72f)) : 1.0f;
        float r, gr, b, baseA, ampA;
        if (tier == 2) {
            r = core ? 1.0f : 0.96f; gr = core ? 0.36f : 0.07f; b = core ? 0.28f : 0.07f;
            baseA = core ? 0.45f : 0.55f; ampA = core ? 0.52f : 0.42f;
        } else if (tier == 1) {
            r = 1.0f; gr = core ? 0.96f : 0.82f; b = core ? 0.65f : 0.10f;
            baseA = core ? 0.42f : 0.50f; ampA = core ? 0.55f : 0.45f;
        } else {
            r = core ? 0.96f : 1.0f; gr = core ? 0.99f : 1.0f; b = 1.0f;
            baseA = core ? 0.40f : 0.48f; ampA = core ? 0.55f : 0.47f;
        }
        g.a(r, gr, b, baseA + ampA * g1);
        g.a(sparkle, sx1, sy1, size1 * scale, size1 * scale, rot1, acv.e);
        if (tier >= 1) {
            g.a(r, gr, b, baseA + ampA * g2);
            g.a(sparkle, sx2, sy2, size2 * scale, size2 * scale, rot2, acv.e);
        }
    }

    private static double computePhase(aaj owner, int tier, float fallbackAlpha, long nowMs) {
        Vector2 pos = owner.e();
        double offset = (pos != null) ? (pos.x * 1.3 + pos.y * 0.7) : (fallbackAlpha * 3.14);
        // Modulo avoids float precision loss from raw epoch millis inside Math.sin
        return ((nowMs % 600000L) * 0.001) * (2.0 * Math.PI / (tier == 2 ? 1.15 : 1.40)) + offset;
    }

    private static void restoreBatch(acw g, Batch batch, int prevSrc, int prevDst, int prevSrcA, int prevDstA) {
        if (batch.getBlendSrcFunc() != prevSrc || batch.getBlendDstFunc() != prevDst
            || batch.getBlendSrcFuncAlpha() != prevSrcA || batch.getBlendDstFuncAlpha() != prevDstA) {
            batch.setBlendFunctionSeparate(prevSrc, prevDst, prevSrcA, prevDstA);
        }
        g.d();
    }

    private static acx getSparkleAcx() {
        if (sparkleAcx == null) {
            Texture tex = new Texture(new ManagedSparkleTextureData());
            tex.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
            sparkleAcx = new acx(tex);
        }
        return sparkleAcx;
    }

    private static Pixmap buildSparklePixmap(int w, int h) {
        Pixmap pm = new Pixmap(w, h, Pixmap.Format.RGBA8888);
        pm.setBlending(Pixmap.Blending.None);
        float cx = w * 0.5f, cy = h * 0.5f, r = w * 0.47f;
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            float dx = (x + 0.5f - cx) / r, dy = (y + 0.5f - cy) / r, adx = Math.abs(dx), ady = Math.abs(dy);
            float tipFade = Math.max(0.0f, 1.0f - (float) Math.pow(Math.max(adx, ady), 3.0));
            double arms = Math.exp(-adx * 7.5 - ady * 1.2) + Math.exp(-ady * 7.5 - adx * 1.2);
            float a = Math.min(1.0f, (float) (arms + Math.exp(-(dx * dx + dy * dy) * 12.0)) * tipFade);
            pm.drawPixel(x, y, a > 0.002f ? Color.rgba8888(1.0f, 1.0f, 1.0f, a) : 0);
        }
        return pm;
    }

    private static final class ManagedSparkleTextureData implements TextureData {
        private Pixmap pixmap;
        private boolean prepared;
        @Override public TextureData.TextureDataType getType() { return TextureData.TextureDataType.Pixmap; }
        @Override public boolean isPrepared() { return prepared; }
        @Override public void prepare() { if (!prepared) { this.pixmap = buildSparklePixmap(SPARKLE_SIZE, SPARKLE_SIZE); this.prepared = true; } }
        @Override public Pixmap consumePixmap() {
            if (!prepared || pixmap == null) throw new GdxRuntimeException("Call prepare() before consumePixmap()");
            Pixmap pm = pixmap; pixmap = null; prepared = false; return pm;
        }
        @Override public boolean disposePixmap() { return true; }
        @Override public void consumeCustomData(int target) { throw new GdxRuntimeException("Unsupported"); }
        @Override public int getWidth() { return SPARKLE_SIZE; }
        @Override public int getHeight() { return SPARKLE_SIZE; }
        @Override public Pixmap.Format getFormat() { return Pixmap.Format.RGBA8888; }
        @Override public boolean useMipMaps() { return false; }
        @Override public boolean isManaged() { return true; }
    }
}
