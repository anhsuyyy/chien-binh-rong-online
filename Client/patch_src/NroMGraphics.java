import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.HdpiUtils;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.utils.ObjectMap;
import com.badlogic.gdx.utils.viewport.Viewport;

/**
 * 1:1 TeaMobi J2ME/Unity mGraphics emulation (zoomLevel = 4, Top-Left origin).
 * Uses real Stage viewport dimensions + HdpiUtils/Viewport-projected Scissor clipping.
 */
public class NroMGraphics {
    public static final int ASSET_SCALE = 4;
    public static int ZOOM = 2;
    public static final int HCENTER = 1, VCENTER = 2, LEFT = 4, RIGHT = 8, TOP = 16, BOTTOM = 32;
    public static final int TRANS_NONE = 0, TRANS_MIRROR_ROT180 = 1, TRANS_MIRROR = 2, TRANS_ROT180 = 3;
    public static final int TRANS_MIRROR_ROT270 = 4, TRANS_ROT90 = 5, TRANS_ROT270 = 6, TRANS_MIRROR_ROT90 = 7;

    public static final class NroImage {
        public final Texture texture;
        public final int w, h;
        public NroImage(Texture tex) {
            this.texture = tex;
            this.w = Math.max(1, tex.getWidth() / ASSET_SCALE);
            this.h = Math.max(1, tex.getHeight() / ASSET_SCALE);
        }
        public int getWidth() { return w; }
        public int getHeight() { return h; }
    }

    public abstract static class NroActor extends Actor {
        protected final NroMGraphics g = new NroMGraphics();
        @Override public void draw(Batch batch, float parentAlpha) {
            Stage st = getStage();
            if (st != null && st.getViewport() != null) {
                Viewport vp = st.getViewport();
                setSize(vp.getWorldWidth(), vp.getWorldHeight());
                g.begin(batch, vp);
                try { paintNro(g); } finally { g.end(); }
            }
        }
        public int toNroX(float stageX) { return (int) Math.floor(stageX / NroMGraphics.unitX()); }
        public int toNroY(float stageY) {
            float sh = (getStage() != null && getStage().getViewport() != null)
                ? getStage().getViewport().getWorldHeight() : Math.max(1f, getHeight());
            return (int) Math.floor((sh - stageY) / NroMGraphics.unitY());
        }
        protected abstract void paintNro(NroMGraphics g);
    }

    private static final ObjectMap<String, NroImage> imgCache = new ObjectMap<String, NroImage>();
    private static Texture pixelTex;
    private static int gameW = 512, gameH = 300;
    private static float curStagePerPhysX = 1920f / 1024f, curStagePerPhysY = 1080f / 600f;
    private static float curUnitX = curStagePerPhysX * 2f, curUnitY = curStagePerPhysY * 2f;

    private Batch batch;
    private Viewport viewport;
    private float stageW = 1920f, stageH = 1080f;
    private int translateX = 0, translateY = 0;
    private boolean isTranslate = false;
    private boolean isClip = false;
    private int clipX, clipY, clipW, clipH, clipTX, clipTY;
    private float r = 1f, g = 1f, b = 1f, a = 1f;
    private final Vector3 tmpA = new Vector3(), tmpB = new Vector3();

    public static int w() { return gameW; }
    public static int h() { return gameH; }
    public static int hw() { return gameW / 2; }
    public static int hh() { return gameH / 2; }
    public static int zoomLevel() { return ZOOM; }
    public static float unitX() { return curUnitX; }
    public static float unitY() { return curUnitY; }
    public static float stagePerPhysX() { return curStagePerPhysX; }
    public static float stagePerPhysY() { return curStagePerPhysY; }
    public static float snapStageX(float sx) { return Math.round(sx / curStagePerPhysX) * curStagePerPhysX; }
    public static float snapStageY(float sy) { return Math.round(sy / curStagePerPhysY) * curStagePerPhysY; }

    public static NroImage loadImage(String path) { return loadImage(path, true); }

    public static NroImage loadImage(String path, boolean nearest) {
        if (path == null || path.isEmpty() || Gdx.files == null || Gdx.gl == null) return null;
        String clean = path.replace('\\', '/');
        while (clean.startsWith("/")) clean = clean.substring(1);
        if (!clean.startsWith("nro_x4/")) clean = "nro_x4/" + clean;
        String key = (nearest ? "N:" : "L:") + clean;
        NroImage cached = imgCache.get(key);
        if (cached != null) return cached;
        try {
            FileHandle fh = Gdx.files.internal(clean);
            if (!fh.exists()) return null;
            Texture tex = new Texture(fh);
            tex.setFilter(nearest ? Texture.TextureFilter.Nearest : Texture.TextureFilter.Linear,
                          nearest ? Texture.TextureFilter.Nearest : Texture.TextureFilter.Linear);
            tex.setWrap(Texture.TextureWrap.ClampToEdge, Texture.TextureWrap.ClampToEdge);
            NroImage ni = new NroImage(tex);
            imgCache.put(key, ni);
            return ni;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Texture px() {
        if (pixelTex != null) return pixelTex;
        if (Gdx.gl == null) return null;
        Pixmap pm = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        pm.setColor(Color.WHITE);
        pm.fill();
        pixelTex = new Texture(pm);
        pixelTex.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        pm.dispose();
        return pixelTex;
    }

    public void begin(Batch batch, Viewport vp) {
        this.batch = batch;
        this.viewport = vp;
        this.stageW = vp.getWorldWidth();
        this.stageH = vp.getWorldHeight();
        int scrW = vp.getScreenWidth() > 0 ? vp.getScreenWidth() : (Gdx.graphics != null ? Math.max(1, Gdx.graphics.getBackBufferWidth()) : 1024);
        int scrH = vp.getScreenHeight() > 0 ? vp.getScreenHeight() : (Gdx.graphics != null ? Math.max(1, Gdx.graphics.getBackBufferHeight()) : 600);
        int physZoom = Math.max(2, Math.min(4, Math.round(scrH / 280f)));
        ZOOM = physZoom;
        curStagePerPhysX = this.stageW / Math.max(1f, (float) scrW);
        curStagePerPhysY = this.stageH / Math.max(1f, (float) scrH);
        curUnitX = physZoom * curStagePerPhysX;
        curUnitY = physZoom * curStagePerPhysY;
        gameW = Math.max(240, Math.round(scrW / (float) physZoom));
        gameH = Math.max(160, Math.round(scrH / (float) physZoom));
        reset();
    }

    public void end() {
        resetClip();
        reset();
        if (batch != null) batch.setColor(Color.WHITE);
    }

    public Batch getBatch() { return batch; }
    public float getStageW() { return stageW; }
    public float getStageH() { return stageH; }
    public int getTranslateX() { return translateX; }
    public int getTranslateY() { return translateY; }

    public void translate(int tx, int ty) {
        translateX += tx;
        translateY += ty;
        isTranslate = (translateX != 0 || translateY != 0);
    }

    public void reset() {
        resetClip();
        translateX = 0;
        translateY = 0;
        isTranslate = false;
    }

    public void resetTrans() {
        translate(-getTranslateX(), -getTranslateY());
    }

    public void setColor(int rgb) {
        this.r = ((rgb >> 16) & 0xFF) / 255f;
        this.g = ((rgb >> 8) & 0xFF) / 255f;
        this.b = (rgb & 0xFF) / 255f;
        this.a = 1f;
    }

    public void setColor(int rgb, float alpha) {
        this.r = ((rgb >> 16) & 0xFF) / 255f;
        this.g = ((rgb >> 8) & 0xFF) / 255f;
        this.b = (rgb & 0xFF) / 255f;
        this.a = alpha > 1f ? Math.min(1f, alpha / 255f) : Math.max(0f, alpha);
    }

    public void setClip(int x, int y, int w, int h) {
        if (batch != null) batch.flush();
        clipTX = translateX;
        clipTY = translateY;
        clipX = x;
        clipY = y;
        clipW = w;
        clipH = h;
        isClip = true;
        applyGlScissor();
    }

    public void resetClip() {
        if (!isClip) return;
        if (batch != null) batch.flush();
        isClip = false;
        Gdx.gl.glDisable(GL20.GL_SCISSOR_TEST);
    }

    private void applyGlScissor() {
        if (viewport == null) return;
        float wx = (clipX + (isTranslate ? clipTX : 0)) * curUnitX;
        float wyTop = (clipY + (isTranslate ? clipTY : 0)) * curUnitY;
        float wyBot = stageH - wyTop - clipH * curUnitY;
        tmpA.set(wx, wyBot, 0f);
        tmpB.set(wx + clipW * curUnitX, wyBot + clipH * curUnitY, 0f);
        viewport.project(tmpA);
        viewport.project(tmpB);
        int vpX = viewport.getScreenX(), vpY = viewport.getScreenY();
        int vpW = viewport.getScreenWidth(), vpH = viewport.getScreenHeight();
        int x0 = Math.max(vpX, Math.round(tmpA.x));
        int y0 = Math.max(vpY, Math.round(tmpA.y));
        int x1 = Math.min(vpX + vpW, Math.round(tmpB.x));
        int y1 = Math.min(vpY + vpH, Math.round(tmpB.y));
        int sw = Math.max(0, x1 - x0);
        int sh = Math.max(0, y1 - y0);
        Gdx.gl.glEnable(GL20.GL_SCISSOR_TEST);
        HdpiUtils.glScissor(x0, y0, sw, sh);
    }

    public float toStageX(int x) { return (x + (isTranslate ? translateX : 0)) * curUnitX; }
    public float toStageYTop(int y) { return stageH - (y + (isTranslate ? translateY : 0)) * curUnitY; }

    public void fillRect(int x, int y, int w, int h) {
        Texture p = px();
        if (batch == null || p == null || w <= 0 || h <= 0) return;
        float pxX = snapStageX((x + (isTranslate ? translateX : 0)) * curUnitX);
        float pxY = snapStageY(stageH - (y + (isTranslate ? translateY : 0) + h) * curUnitY);
        batch.setColor(r, g, b, a);
        batch.draw(p, pxX, pxY, Math.max(curStagePerPhysX, snapStageX(w * curUnitX)), Math.max(curStagePerPhysY, snapStageY(h * curUnitY)));
        batch.setColor(Color.WHITE);
    }

    public void fillRect(int x, int y, int w, int h, int color, int alpha255) {
        float prevR = r, prevG = g, prevB = b, prevA = a;
        setColor(color, alpha255 <= 1 ? alpha255 : Math.min(1f, alpha255 / 255f));
        fillRect(x, y, w, h);
        r = prevR; g = prevG; b = prevB; a = prevA;
    }

    public void drawRect(int x, int y, int w, int h) {
        int t = 1;
        fillRect(x, y, w, t);
        fillRect(x, y, t, h);
        fillRect(x + w, y, t, h + 1);
        fillRect(x, y + h, w + 1, t);
    }

    public void drawLine(int x1, int y1, int x2, int y2) {
        if (y1 == y2) {
            int lx = Math.min(x1, x2), lw = Math.abs(x2 - x1);
            fillRect(lx, y1, Math.max(1, lw), 1);
        } else if (x1 == x2) {
            int ly = Math.min(y1, y2), lh = Math.abs(y2 - y1);
            fillRect(x1, ly, 1, Math.max(1, lh));
        } else {
            fillRect(Math.min(x1, x2), Math.min(y1, y2), Math.max(1, Math.abs(x2 - x1)), 1);
        }
    }

    public void drawImage(NroImage img, int x, int y, int anchor) {
        if (img == null) return;
        drawRegion(img, 0, 0, img.w, img.h, TRANS_NONE, x, y, anchor);
    }

    public void drawImage(NroImage img, int x, int y) {
        if (img != null) drawImage(img, x, y, TOP | LEFT);
    }

    public void drawRegion(NroImage img, int x0, int y0, int w0, int h0, int transform, int x, int y, int anchor) {
        if (batch == null || img == null || img.texture == null || w0 <= 0 || h0 <= 0) return;
        float pxX = (x + (isTranslate ? translateX : 0)) * curUnitX;
        float pxYTop = (y + (isTranslate ? translateY : 0)) * curUnitY;
        boolean swapWH = (transform >= 4 && transform <= 7);
        float dw = (swapWH ? h0 : w0) * curUnitX;
        float dh = (swapWH ? w0 : h0) * curUnitY;
        if ((anchor & HCENTER) == HCENTER) pxX -= dw * 0.5f;
        else if ((anchor & RIGHT) == RIGHT) pxX -= dw;
        if ((anchor & VCENTER) == VCENTER) pxYTop -= dh * 0.5f;
        else if ((anchor & BOTTOM) == BOTTOM) pxYTop -= dh;
        pxX = snapStageX(pxX);
        float dstY = snapStageY(stageH - pxYTop - dh);

        int sx = x0 * ASSET_SCALE, sy = y0 * ASSET_SCALE, sw = w0 * ASSET_SCALE, sh = h0 * ASSET_SCALE;
        if (sx < 0) sx = 0;
        if (sy < 0) sy = 0;
        if (sx + sw > img.texture.getWidth()) sw = Math.max(1, img.texture.getWidth() - sx);
        if (sy + sh > img.texture.getHeight()) sh = Math.max(1, img.texture.getHeight() - sy);

        boolean flipX = (transform == TRANS_MIRROR || transform == TRANS_ROT180 || transform == TRANS_MIRROR_ROT270);
        boolean flipY = (transform == TRANS_MIRROR_ROT180 || transform == TRANS_ROT180 || transform == TRANS_MIRROR_ROT90);
        float rot = 0f;
        float drawW = w0 * curUnitX, drawH = h0 * curUnitY;
        if (transform == TRANS_ROT90) rot = -90f;
        else if (transform == TRANS_ROT270 || transform == TRANS_MIRROR_ROT270 || transform == TRANS_MIRROR_ROT90) rot = 90f;

        batch.setColor(Color.WHITE);
        if (rot == 0f) {
            float tw = img.texture.getWidth(), th = img.texture.getHeight();
            float ex = (sx > 0 || sw < img.texture.getWidth()) ? 0.35f : 0f;
            float ey = (sy > 0 || sh < img.texture.getHeight()) ? 0.35f : 0f;
            float u = (sx + ex) / tw, u2 = (sx + sw - ex) / tw;
            float vTop = (sy + ey) / th, vBot = (sy + sh - ey) / th;
            if (flipX) { float t = u; u = u2; u2 = t; }
            if (flipY) { float t = vTop; vTop = vBot; vBot = t; }
            batch.draw(img.texture, pxX, dstY, drawW, drawH, u, vBot, u2, vTop);
        } else {
            float cx = pxX + dw * 0.5f - drawW * 0.5f;
            float cy = dstY + dh * 0.5f - drawH * 0.5f;
            batch.draw(img.texture, cx, cy, drawW * 0.5f, drawH * 0.5f, drawW, drawH, 1f, 1f, rot, sx, sy, sw, sh, flipX, flipY);
        }
    }

    public void drawScaled(NroImage img, int x, int y, int w, int h, int anchor) {
        if (batch == null || img == null || img.texture == null) return;
        float pxX = (x + (isTranslate ? translateX : 0)) * curUnitX;
        float pxYTop = (y + (isTranslate ? translateY : 0)) * curUnitY;
        float dw = w * curUnitX, dh = h * curUnitY;
        if ((anchor & HCENTER) == HCENTER) pxX -= dw * 0.5f;
        else if ((anchor & RIGHT) == RIGHT) pxX -= dw;
        if ((anchor & VCENTER) == VCENTER) pxYTop -= dh * 0.5f;
        else if ((anchor & BOTTOM) == BOTTOM) pxYTop -= dh;
        batch.setColor(Color.WHITE);
        batch.draw(img.texture, snapStageX(pxX), snapStageY(stageH - pxYTop - dh), dw, dh);
    }

    public void drawAcxFit(int iconId, int cx, int cy, int maxW, int maxH) {
        if (iconId <= 0 || batch == null) return;
        NroImage hd = loadImage("icon/Small" + iconId + ".png", false);
        if (hd != null) {
            float sc = Math.min(1f, Math.min((float) maxW / hd.w, (float) maxH / hd.h));
            drawScaled(hd, cx, cy, Math.max(1, Math.round(hd.w * sc)), Math.max(1, Math.round(hd.h * sc)), HCENTER | VCENTER);
            return;
        }
        acx s = acx.a(iconId);
        TextureRegion tr = s != null ? s.d() : null;
        if (tr == null) return;
        if (tr.getTexture() != null) tr.getTexture().setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        drawTextureRegionFit(tr, cx, cy, maxW, maxH);
    }

    public void drawTextureRegionFit(TextureRegion tr, int cx, int cy, int maxW, int maxH) {
        if (batch == null || tr == null) return;
        float rw = Math.max(1f, tr.getRegionWidth()), rh = Math.max(1f, tr.getRegionHeight());
        float sc = Math.min((maxW * (float) ZOOM) / rw, (maxH * (float) ZOOM) / rh);
        float dw = Math.max(curStagePerPhysX, Math.round(rw * sc) * curStagePerPhysX);
        float dh = Math.max(curStagePerPhysY, Math.round(rh * sc) * curStagePerPhysY);
        float sx = snapStageX((cx + (isTranslate ? translateX : 0)) * curUnitX - dw * 0.5f);
        float sy = snapStageY(stageH - (cy + (isTranslate ? translateY : 0)) * curUnitY - dh * 0.5f);
        batch.setColor(Color.WHITE);
        batch.draw(tr, sx, sy, dw, dh);
    }
}
