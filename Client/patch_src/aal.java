import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.TextureData;
import com.badlogic.gdx.graphics.g2d.Gdx2DPixmap;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.IntIntMap;
import java.io.InputStream;

/** Patched ItemMapModel (aal): caches alpha padding once (TextureData + FileHandle), snaps item bottom to (bodyBottomY - 0.022f). */
public class aal extends xz {
    private static final float ITEM_SCALE = 0.7f;
    private static final float BLACK_STAR_ITEM_SCALE = 1.75f;
    private static final float GROUND_CONTACT_OFFSET = 0.022f;
    private static final int ALPHA_THRESHOLD = 20;
    private static final IntIntMap EMPTY_BELOW_CACHE = new IntIntMap(128);
    private static final IntIntMap EMPTY_ABOVE_CACHE = new IntIntMap(128);

    private boolean s = true, u;
    private float t;
    private long v;
    private int w = 40;

    public aal(aaj owner) { super(owner); }

    @Override
    protected void b(float dt) {
        super.b(dt);
        if (this.b instanceof xy) this.e().set(((xy) this.b).e());
        if (this.s) {
            if ((this.t += 0.1f) >= 1.0f) { this.t = 1.0f; this.s = false; }
        } else if ((this.t -= 0.1f) <= 0.0f) {
            this.t = 0.0f; this.s = true;
        }
    }

    @Override
    protected void c(acw g) {
        if (!(this.b instanceof aaj)) return;
        aaj owner = (aaj) this.b;
        acx img = this.n();
        if (img == null || img.d() == null || img.b() <= 0 || img.c() <= 0) return;
        int key = measurePadding(owner, img);
        int eb = EMPTY_BELOW_CACHE.get(key, 0), ea = EMPTY_ABOVE_CACHE.get(key, 0);
        float scale = DropGlowHelper.isBlackStarDrop(owner) ? BLACK_STAR_ITEM_SCALE : ITEM_SCALE;
        float drawX = owner.e().x + this.d.x;
        float visBottomY = computeBodyBottomY(owner) - GROUND_CONTACT_OFFSET;
        float drawY = visBottomY - (eb * scale) / xk.f;
        float visWPx = img.b() * scale;
        float visHPx = Math.max(1, img.c() - eb - ea) * scale;
        DropGlowHelper.renderDropGlow(g, owner, drawX, visBottomY, visWPx, visHPx, this.t);
        img.a(owner.i);
        g.a(img, drawX, drawY, visWPx, img.c() * scale, 0.0f, acv.h);
        img.e();
        DropGlowHelper.renderDropOverlay(g, owner, drawX, visBottomY, visWPx, visHPx, this.t);
    }

    @Override
    protected void l() {
        aaj owner = (this.b instanceof aaj) ? (aaj) this.b : null;
        if (owner != null && owner.aa() != null) this.l = acx.a(owner.aa().f);
    }

    public static float getVisualTopY(aaj owner) {
        if (owner == null) return 0.0f;
        float visBottomY = computeBodyBottomY(owner) - GROUND_CONTACT_OFFSET;
        agn tpl = owner.aa();
        acx img = tpl != null ? acx.a(tpl.f) : null;
        if (img == null || img.d() == null || img.c() <= 0) return visBottomY + 0.35f;
        int key = measurePadding(owner, img);
        int eb = EMPTY_BELOW_CACHE.get(key, 0), ea = EMPTY_ABOVE_CACHE.get(key, 0);
        float scale = DropGlowHelper.isBlackStarDrop(owner) ? BLACK_STAR_ITEM_SCALE : ITEM_SCALE;
        return visBottomY + (Math.max(1, img.c() - eb - ea) * scale) / xk.f;
    }

    private static float computeBodyBottomY(aaj owner) {
        Rectangle rect = owner.g();
        return owner.e().y - ((rect != null && rect.height > 0.0f) ? (rect.height * 0.5f) : 0.20f);
    }

    private static int measurePadding(aaj owner, acx img) {
        int key = (img != null && img.a > 0) ? img.a : ((owner != null && owner.aa() != null) ? owner.aa().f : 0);
        if (key > 0 && key < 100000) key += 700000;
        if (key <= 0 || EMPTY_BELOW_CACHE.containsKey(key)) return key;
        TextureRegion tr = (img != null) ? img.d() : null;
        if (tr == null) return key;
        if (tryMeasureTextureData(key, tr)) return key;
        FileHandle fh = resolveIconFile(key);
        if (fh == null && owner != null && owner.aa() != null && owner.aa().f != key) fh = resolveIconFile(owner.aa().f);
        if (fh != null && fh.exists()) {
            try (InputStream in = fh.read()) {
                Gdx2DPixmap g2d = Gdx2DPixmap.newPixmap(in, Gdx2DPixmap.GDX2D_FORMAT_RGBA8888);
                if (g2d != null) {
                    Pixmap pm = new Pixmap(g2d);
                    try { cachePaddingFromPixmap(key, pm, 0, 0, pm.getWidth(), pm.getHeight()); return key; }
                    finally { if (!pm.isDisposed()) pm.dispose(); }
                }
            } catch (Throwable ignored) {}
        }
        EMPTY_BELOW_CACHE.put(key, 0); EMPTY_ABOVE_CACHE.put(key, 0);
        return key;
    }

    private static boolean tryMeasureTextureData(int key, TextureRegion tr) {
        TextureData td = (tr.getTexture() != null) ? tr.getTexture().getTextureData() : null;
        if (td == null) return false;
        Pixmap pm = null;
        boolean disposePm = false;
        try {
            if (!td.isPrepared()) td.prepare();
            pm = td.consumePixmap();
            disposePm = td.disposePixmap();
            if (pm != null && !pm.isDisposed()) {
                int rx = Math.max(0, tr.getRegionX()), ry = Math.max(0, tr.getRegionY());
                int rw = Math.min(tr.getRegionWidth(), pm.getWidth() - rx);
                int rh = Math.min(tr.getRegionHeight(), pm.getHeight() - ry);
                if (rw > 0 && rh > 0) { cachePaddingFromPixmap(key, pm, rx, ry, rw, rh); return true; }
            }
        } catch (Throwable ignored) {
        } finally {
            if (disposePm && pm != null && !pm.isDisposed()) pm.dispose();
        }
        return false;
    }

    private static void cachePaddingFromPixmap(int key, Pixmap pm, int rx, int ry, int rw, int rh) {
        Pixmap.Format fmt = pm.getFormat();
        int eb = 0, ea = 0;
        if (fmt != Pixmap.Format.RGB888 && fmt != Pixmap.Format.RGB565) {
            int minY = rh, maxY = -1;
            boolean rgba4 = (fmt == Pixmap.Format.RGBA4444);
            for (int py = 0; py < rh; py++) {
                for (int px = 0; px < rw; px++) {
                    int val = pm.getPixel(rx + px, ry + py);
                    int alpha = rgba4 ? ((val & 0xF) * 17) : (val & 0xFF);
                    if (alpha > ALPHA_THRESHOLD) { if (py < minY) minY = py; if (py > maxY) maxY = py; break; }
                }
            }
            if (maxY >= minY) { eb = (rh - 1) - maxY; ea = minY; }
        }
        EMPTY_BELOW_CACHE.put(key, eb); EMPTY_ABOVE_CACHE.put(key, ea);
    }

    private static FileHandle resolveIconFile(int iconKey) {
        if (iconKey <= 0) return null;
        String id = String.valueOf(iconKey), p;
        if (auy.c(p = "resources/server_cache/icon/" + id + ".png")) return auy.f(p);
        if (auy.c(p = "resources/server_cache/images/" + id + ".png")) return auy.f(p);
        if (auy.c(p = "resources/images/" + id + ".png")) return auy.f(p);
        if (auy.c(p = "resources/icon/" + id + ".png")) return auy.f(p);
        FileHandle fh;
        if (Gdx.files != null && (fh = Gdx.files.internal("images/" + id + ".png")) != null && fh.exists()) return fh;
        if (Gdx.files != null && (fh = Gdx.files.internal("icon/" + id + ".png")) != null && fh.exists()) return fh;
        return null;
    }
}
