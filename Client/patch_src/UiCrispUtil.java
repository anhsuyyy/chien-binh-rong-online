import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Stage;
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
     * Tạo TextureRegion khung bo góc khử răng cưa mượt bằng SDF signed distance.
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
        Pixmap pm = new Pixmap(w, h, Pixmap.Format.RGBA8888);
        pm.setBlending(Pixmap.Blending.None);
        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float hx = w * 0.5f - 0.5f;
        float hy = h * 0.5f - 0.5f;
        float r = Math.min(radius, Math.min(hx, hy));
        float innerStart = borderW + (hiliteCol != null && hiliteW > 0.0f ? hiliteW : 0.0f);
        float bandStartY = h - innerStart - bottomBandH;

        for (int y = 0; y < h; y++) {
            float py = y + 0.5f;
            float bandT = (bottomBandCol != null && bottomBandH > 0)
                ? clamp01((py - bandStartY) + 0.5f)
                : 0.0f;
            for (int x = 0; x < w; x++) {
                float px = x + 0.5f;
                float qx = Math.abs(px - cx) - (hx - r);
                float qy = Math.abs(py - cy) - (hy - r);
                float dist = (float) Math.hypot(Math.max(qx, 0.0f), Math.max(qy, 0.0f))
                    + Math.min(Math.max(qx, qy), 0.0f);
                float edge = r - dist;
                float outerAlpha = clamp01(edge + 0.5f);
                if (outerAlpha <= 0.0f) {
                    pm.drawPixel(x, y, Color.rgba8888(borderCol.r, borderCol.g, borderCol.b, 0.0f));
                    continue;
                }

                float cr = borderCol.r;
                float cg = borderCol.g;
                float cb = borderCol.b;
                float ca = borderCol.a;

                float fillR = fillCol.r;
                float fillG = fillCol.g;
                float fillB = fillCol.b;
                float fillA = fillCol.a;
                if (bandT > 0.0f && bottomBandCol != null) {
                    fillR = lerp(fillR, bottomBandCol.r, bandT);
                    fillG = lerp(fillG, bottomBandCol.g, bandT);
                    fillB = lerp(fillB, bottomBandCol.b, bandT);
                }

                if (hiliteCol != null && hiliteW > 0.0f) {
                    float t1 = clamp01((edge - borderW) + 0.5f);
                    cr = lerp(cr, hiliteCol.r, t1);
                    cg = lerp(cg, hiliteCol.g, t1);
                    cb = lerp(cb, hiliteCol.b, t1);
                    ca = lerp(ca, hiliteCol.a, t1);

                    float t2 = clamp01((edge - (borderW + hiliteW)) + 0.5f);
                    cr = lerp(cr, fillR, t2);
                    cg = lerp(cg, fillG, t2);
                    cb = lerp(cb, fillB, t2);
                    ca = lerp(ca, fillA, t2);
                } else {
                    float t1 = clamp01((edge - borderW) + 0.5f);
                    cr = lerp(cr, fillR, t1);
                    cg = lerp(cg, fillG, t1);
                    cb = lerp(cb, fillB, t1);
                    ca = lerp(ca, fillA, t1);
                }

                pm.drawPixel(x, y, Color.rgba8888(cr, cg, cb, ca * outerAlpha));
            }
        }

        Texture tex = new Texture(pm);
        tex.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        pm.dispose();
        return new TextureRegion(tex);
    }
}
