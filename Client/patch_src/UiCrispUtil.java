import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.TextureData;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.utils.GdxRuntimeException;
import com.badlogic.gdx.utils.viewport.Viewport;

/**
 * Tiện ích chuẩn hóa độ nét UI (UiCrispUtil):
 *  - Làm tròn tọa độ theo bước pixel vật lý (physScale) để chữ & viền nét căng ở 1280x720 và 1920x1080.
 *  - Khử răng cưa SDF (radial alpha = clamp(r - dist + 0.5f, 0, 1)) cho khung bo góc vẽ bằng Pixmap.
 */
public final class UiCrispUtil {
    private UiCrispUtil() {}

    public static float physScale(Actor actor) {
        if (actor != null) {
            Stage st = actor.getStage();
            if (st != null && st.getViewport() != null) {
                Viewport vp = st.getViewport();
                float worldW = vp.getWorldWidth();
                int screenW = vp.getScreenWidth();
                if (worldW > 0.0f && screenW > 0) {
                    return (float) screenW / worldW;
                }
            }
        }
        if (Gdx.graphics != null && ye.i > 0) {
            int bbW = Gdx.graphics.getBackBufferWidth();
            if (bbW > 0) {
                return (float) bbW / (float) ye.i;
            }
        }
        return 1.0f;
    }

    public static float snap(float v, float physScale) {
        if (physScale <= 0.0f) {
            return v;
        }
        return Math.round(v * physScale) / physScale;
    }

    public static float snap(Actor actor, float v) {
        return snap(v, physScale(actor));
    }

    private static float clamp01(float v) {
        return v < 0.0f ? 0.0f : (v > 1.0f ? 1.0f : v);
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    /**
     * Tạo TextureRegion khung bo góc khử răng cưa mượt bằng SDF signed distance (managed cho Android GL reload).
     */
    public static TextureRegion buildSdfRoundedRegion(
            int w,
            int h,
            float radius,
            float borderW,
            Color borderCol,
            Color hiliteCol,
            float hiliteW,
            Color fillCol,
            Color bottomBandCol,
            int bottomBandH) {
        return createSdfRegion(
            w, h, radius, borderW, borderCol, hiliteCol, hiliteW,
            fillCol, 0, bottomBandCol, bottomBandH, false, false, 0, 0.0f
        );
    }

    /**
     * Tạo TextureRegion bo góc SDF có gradient dọc 3 mốc (đỉnh -> giữa -> đáy) kèm dải sáng bóng đỉnh (gloss).
     */
    public static TextureRegion buildSdfGlossGradientRegion(
            int w,
            int h,
            float radius,
            float borderW,
            Color borderCol,
            Color hiliteCol,
            float hiliteW,
            Color topCol,
            Color midCol,
            Color bottomCol,
            Color glossCol,
            float glossRatio) {
        Color safeTop = (topCol != null) ? topCol : Color.ORANGE;
        int midRgba = (midCol != null) ? Color.rgba8888(midCol) : Color.rgba8888(safeTop);
        Color safeBottom = (bottomCol != null) ? bottomCol : (midCol != null ? midCol : safeTop);
        boolean hasGloss = glossCol != null && glossRatio > 0.0f;
        int glossRgba = hasGloss ? Color.rgba8888(glossCol) : 0;
        return createSdfRegion(
            w, h, radius, borderW, borderCol, hiliteCol, hiliteW,
            safeTop, midRgba, safeBottom, 1, true, hasGloss, glossRgba, glossRatio
        );
    }

    private static TextureRegion createSdfRegion(
            int w,
            int h,
            float radius,
            float borderW,
            Color borderCol,
            Color hiliteCol,
            float hiliteW,
            Color fillCol,
            int midRgba,
            Color bottomBandCol,
            int bottomBandH,
            boolean useGradient,
            boolean hasGloss,
            int glossRgba,
            float glossRatio) {
        int borderRgba = borderCol != null ? Color.rgba8888(borderCol) : 0;
        boolean hasHilite = hiliteCol != null && hiliteW > 0.0f;
        int hiliteRgba = hasHilite ? Color.rgba8888(hiliteCol) : 0;
        int fillRgba = fillCol != null ? Color.rgba8888(fillCol) : 0;
        boolean hasBottomBand = bottomBandCol != null && bottomBandH > 0;
        int bottomBandRgba = hasBottomBand ? Color.rgba8888(bottomBandCol) : 0;
        Texture tex = new Texture(new SdfRoundedTextureData(
            w, h, radius, borderW, borderRgba,
            hasHilite, hiliteRgba, hiliteW,
            fillRgba, midRgba, hasBottomBand, bottomBandRgba, bottomBandH,
            useGradient, hasGloss, glossRgba, glossRatio
        ));
        tex.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        return new TextureRegion(tex);
    }

    private static Pixmap renderSdfPixmap(
            int w,
            int h,
            float radius,
            float borderW,
            int borderRgba,
            boolean hasHilite,
            int hiliteRgba,
            float hiliteW,
            int fillRgba,
            int midRgba,
            boolean hasBottomBand,
            int bottomBandRgba,
            int bottomBandH,
            boolean useGradient,
            boolean hasGloss,
            int glossRgba,
            float glossRatio) {
        float bR = ((borderRgba >>> 24) & 0xff) / 255.0f;
        float bG = ((borderRgba >>> 16) & 0xff) / 255.0f;
        float bB = ((borderRgba >>> 8) & 0xff) / 255.0f;
        float bA = (borderRgba & 0xff) / 255.0f;

        float hR = ((hiliteRgba >>> 24) & 0xff) / 255.0f;
        float hG = ((hiliteRgba >>> 16) & 0xff) / 255.0f;
        float hB = ((hiliteRgba >>> 8) & 0xff) / 255.0f;
        float hA = (hiliteRgba & 0xff) / 255.0f;

        float fR = ((fillRgba >>> 24) & 0xff) / 255.0f;
        float fG = ((fillRgba >>> 16) & 0xff) / 255.0f;
        float fB = ((fillRgba >>> 8) & 0xff) / 255.0f;
        float fA = (fillRgba & 0xff) / 255.0f;

        float mR = ((midRgba >>> 24) & 0xff) / 255.0f;
        float mG = ((midRgba >>> 16) & 0xff) / 255.0f;
        float mB = ((midRgba >>> 8) & 0xff) / 255.0f;

        float bbR = ((bottomBandRgba >>> 24) & 0xff) / 255.0f;
        float bbG = ((bottomBandRgba >>> 16) & 0xff) / 255.0f;
        float bbB = ((bottomBandRgba >>> 8) & 0xff) / 255.0f;

        float gR = ((glossRgba >>> 24) & 0xff) / 255.0f;
        float gG = ((glossRgba >>> 16) & 0xff) / 255.0f;
        float gB = ((glossRgba >>> 8) & 0xff) / 255.0f;
        float gA = (glossRgba & 0xff) / 255.0f;

        Pixmap pm = new Pixmap(w, h, Pixmap.Format.RGBA8888);
        pm.setBlending(Pixmap.Blending.None);
        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float hx = w * 0.5f - 0.5f;
        float hy = h * 0.5f - 0.5f;
        float r = Math.min(radius, Math.min(hx, hy));
        float innerStart = borderW + (hasHilite ? hiliteW : 0.0f);
        float innerH = Math.max(1.0f, h - 2.0f * innerStart);
        float bandStartY = h - innerStart - bottomBandH;

        for (int y = 0; y < h; y++) {
            float py = y + 0.5f;
            float gradT = useGradient ? clamp01((py - innerStart) / innerH) : 0.0f;
            float bandT = (!useGradient && hasBottomBand) ? clamp01((py - bandStartY) + 0.5f) : 0.0f;
            float rowR = fR, rowG = fG, rowB = fB;
            if (useGradient) {
                if (gradT <= 0.5f) {
                    float u = gradT * 2.0f;
                    rowR = lerp(fR, mR, u);
                    rowG = lerp(fG, mG, u);
                    rowB = lerp(fB, mB, u);
                } else {
                    float u = (gradT - 0.5f) * 2.0f;
                    rowR = lerp(mR, bbR, u);
                    rowG = lerp(mG, bbG, u);
                    rowB = lerp(mB, bbB, u);
                }
                if (hasGloss && glossRatio > 0.0f && gradT < glossRatio) {
                    float gl = 1.0f - (gradT / glossRatio);
                    float glossBlend = gl * gl * gA;
                    rowR = lerp(rowR, gR, glossBlend);
                    rowG = lerp(rowG, gG, glossBlend);
                    rowB = lerp(rowB, gB, glossBlend);
                }
            } else if (bandT > 0.0f && hasBottomBand) {
                rowR = lerp(rowR, bbR, bandT);
                rowG = lerp(rowG, bbG, bandT);
                rowB = lerp(rowB, bbB, bandT);
            }
            for (int x = 0; x < w; x++) {
                float px = x + 0.5f;
                float qx = Math.abs(px - cx) - (hx - r);
                float qy = Math.abs(py - cy) - (hy - r);
                float dist = (float) Math.hypot(Math.max(qx, 0.0f), Math.max(qy, 0.0f))
                    + Math.min(Math.max(qx, qy), 0.0f);
                float edge = r - dist;
                float outerAlpha = clamp01(edge + 0.5f);
                if (outerAlpha <= 0.0f) {
                    pm.drawPixel(x, y, borderRgba & 0xffffff00);
                    continue;
                }

                float cr = bR, cg = bG, cb = bB, ca = bA;
                if (hasHilite) {
                    float t1 = clamp01((edge - borderW) + 0.5f);
                    cr = lerp(cr, hR, t1);
                    cg = lerp(cg, hG, t1);
                    cb = lerp(cb, hB, t1);
                    ca = lerp(ca, hA, t1);

                    float t2 = clamp01((edge - (borderW + hiliteW)) + 0.5f);
                    cr = lerp(cr, rowR, t2);
                    cg = lerp(cg, rowG, t2);
                    cb = lerp(cb, rowB, t2);
                    ca = lerp(ca, fA, t2);
                } else {
                    float t1 = clamp01((edge - borderW) + 0.5f);
                    cr = lerp(cr, rowR, t1);
                    cg = lerp(cg, rowG, t1);
                    cb = lerp(cb, rowB, t1);
                    ca = lerp(ca, fA, t1);
                }

                pm.drawPixel(x, y, Color.rgba8888(cr, cg, cb, ca * outerAlpha));
            }
        }
        return pm;
    }

    private static final class SdfRoundedTextureData implements TextureData {
        private final int w;
        private final int h;
        private final float radius;
        private final float borderW;
        private final int borderRgba;
        private final boolean hasHilite;
        private final int hiliteRgba;
        private final float hiliteW;
        private final int fillRgba;
        private final int midRgba;
        private final boolean hasBottomBand;
        private final int bottomBandRgba;
        private final int bottomBandH;
        private final boolean useGradient;
        private final boolean hasGloss;
        private final int glossRgba;
        private final float glossRatio;
        private Pixmap pixmap;
        private boolean prepared;

        SdfRoundedTextureData(
                int w,
                int h,
                float radius,
                float borderW,
                int borderRgba,
                boolean hasHilite,
                int hiliteRgba,
                float hiliteW,
                int fillRgba,
                int midRgba,
                boolean hasBottomBand,
                int bottomBandRgba,
                int bottomBandH,
                boolean useGradient,
                boolean hasGloss,
                int glossRgba,
                float glossRatio) {
            this.w = w;
            this.h = h;
            this.radius = radius;
            this.borderW = borderW;
            this.borderRgba = borderRgba;
            this.hasHilite = hasHilite;
            this.hiliteRgba = hiliteRgba;
            this.hiliteW = hiliteW;
            this.fillRgba = fillRgba;
            this.midRgba = midRgba;
            this.hasBottomBand = hasBottomBand;
            this.bottomBandRgba = bottomBandRgba;
            this.bottomBandH = bottomBandH;
            this.useGradient = useGradient;
            this.hasGloss = hasGloss;
            this.glossRgba = glossRgba;
            this.glossRatio = glossRatio;
        }

        @Override
        public TextureData.TextureDataType getType() {
            return TextureData.TextureDataType.Pixmap;
        }

        @Override
        public boolean isPrepared() {
            return prepared;
        }

        @Override
        public void prepare() {
            if (prepared) {
                return;
            }
            this.pixmap = renderSdfPixmap(
                w, h, radius, borderW, borderRgba,
                hasHilite, hiliteRgba, hiliteW,
                fillRgba, midRgba, hasBottomBand, bottomBandRgba, bottomBandH,
                useGradient, hasGloss, glossRgba, glossRatio
            );
            this.prepared = true;
        }

        @Override
        public Pixmap consumePixmap() {
            if (!prepared || pixmap == null) {
                throw new GdxRuntimeException("Call prepare() before calling consumePixmap()");
            }
            Pixmap pm = pixmap;
            pixmap = null;
            prepared = false;
            return pm;
        }

        @Override
        public boolean disposePixmap() {
            return true;
        }

        @Override
        public void consumeCustomData(int target) {
            throw new GdxRuntimeException("SdfRoundedTextureData does not support consumeCustomData");
        }

        @Override
        public int getWidth() {
            return w;
        }

        @Override
        public int getHeight() {
            return h;
        }

        @Override
        public Pixmap.Format getFormat() {
            return Pixmap.Format.RGBA8888;
        }

        @Override
        public boolean useMipMaps() {
            return false;
        }

        @Override
        public boolean isManaged() {
            return true;
        }
    }
}
