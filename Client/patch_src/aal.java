import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.g2d.Gdx2DPixmap;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.IntIntMap;
import java.io.InputStream;

/** Patched ItemMapModel (aal): caches alpha padding once, snaps item bottom to (bodyBottomY - 0.022f). */
public class aal extends xz {
    private static final float ITEM_SCALE = 0.7f;
    private static final float GROUND_CONTACT_OFFSET = 0.022f;
    private static final int ALPHA_THRESHOLD = 20;
    private static final IntIntMap EMPTY_BELOW_CACHE = new IntIntMap(128);
    private static final IntIntMap EMPTY_ABOVE_CACHE = new IntIntMap(128);

    private boolean s = true;
    private float t;
    private boolean u;
    private long v;
    private int w = 40;

    public aal(aaj owner) {
        super(owner);
    }

    @Override
    protected void b(float dt) {
        super.b(dt);
        if (this.b instanceof xy) {
            this.e().set(((xy) this.b).e());
        }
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
        int eb = EMPTY_BELOW_CACHE.get(key, 0);
        int ea = EMPTY_ABOVE_CACHE.get(key, 0);
        float drawX = owner.e().x + this.d.x;
        float visBottomY = computeBodyBottomY(owner) - GROUND_CONTACT_OFFSET;
        float drawY = visBottomY - (eb * ITEM_SCALE) / xk.f;
        float visH = (Math.max(1, img.c() - eb - ea) * ITEM_SCALE) / xk.f;
        acx glow = acx.a(113);
        if (glow != null && glow.d() != null) {
            g.a(1.0f, 1.0f, 1.0f, this.t);
            g.a(glow, drawX, visBottomY + visH * 0.5f, glow.b() * ITEM_SCALE, glow.c() * ITEM_SCALE, 0.0f, acv.e);
            g.d();
        }
        img.a(owner.i);
        g.a(img, drawX, drawY, img.b() * ITEM_SCALE, img.c() * ITEM_SCALE, 0.0f, acv.h);
        img.e();
    }

    @Override
    protected void l() {
        aaj owner = (aaj) this.b;
        if (owner != null && owner.aa() != null) {
            this.l = acx.a(owner.aa().f);
        }
    }

    public static float getVisualTopY(aaj owner) {
        if (owner == null) return 0.0f;
        float visBottomY = computeBodyBottomY(owner) - GROUND_CONTACT_OFFSET;
        agn tpl = owner.aa();
        acx img = tpl != null ? acx.a(tpl.f) : null;
        if (img == null || img.d() == null || img.c() <= 0) return visBottomY + 0.35f;
        int key = measurePadding(owner, img);
        int eb = EMPTY_BELOW_CACHE.get(key, 0);
        int ea = EMPTY_ABOVE_CACHE.get(key, 0);
        return visBottomY + (Math.max(1, img.c() - eb - ea) * ITEM_SCALE) / xk.f;
    }

    private static float computeBodyBottomY(aaj owner) {
        Rectangle rect = owner.g();
        float halfH = (rect != null && rect.height > 0.0f) ? (rect.height * 0.5f) : 0.20f;
        return owner.e().y - halfH;
    }

    private static int measurePadding(aaj owner, acx img) {
        int key = (img != null && img.a > 0) ? img.a : ((owner != null && owner.aa() != null) ? owner.aa().f : 0);
        if (key > 0 && key < 100000) key += 700000;
        if (key <= 0 || EMPTY_BELOW_CACHE.containsKey(key)) return key;
        FileHandle fh = resolveIconFile(key);
        if (fh == null && owner != null && owner.aa() != null && owner.aa().f != key) {
            fh = resolveIconFile(owner.aa().f);
        }
        if (fh == null || !fh.exists()) {
            if (img != null && img.d() != null) {
                EMPTY_BELOW_CACHE.put(key, 0);
                EMPTY_ABOVE_CACHE.put(key, 0);
            }
            return key;
        }
        int eb = 0, ea = 0;
        Gdx2DPixmap pm = null;
        InputStream in = null;
        try {
            in = fh.read();
            pm = Gdx2DPixmap.newPixmap(in, Gdx2DPixmap.GDX2D_FORMAT_RGBA8888);
            if (pm != null) {
                int pw = pm.getWidth(), ph = pm.getHeight(), minY = ph, maxY = -1;
                for (int py = 0; py < ph; py++) {
                    for (int px = 0; px < pw; px++) {
                        if ((pm.getPixel(px, py) & 0xFF) > ALPHA_THRESHOLD) {
                            if (py < minY) minY = py;
                            if (py > maxY) maxY = py;
                            break;
                        }
                    }
                }
                if (maxY >= minY) { eb = (ph - 1) - maxY; ea = minY; }
            }
        } catch (Throwable ignored) {
            eb = 0; ea = 0;
        } finally {
            if (pm != null) pm.dispose();
            if (in != null) { try { in.close(); } catch (Throwable ignored) {} }
        }
        EMPTY_BELOW_CACHE.put(key, eb);
        EMPTY_ABOVE_CACHE.put(key, ea);
        return key;
    }

    private static FileHandle resolveIconFile(int iconKey) {
        if (iconKey <= 0) return null;
        String idStr = String.valueOf(iconKey);
        FileHandle fh = auy.f("resources/server_cache/icon/" + idStr + ".png");
        if (fh != null && fh.exists()) return fh;
        fh = auy.f("resources/server_cache/images/" + idStr + ".png");
        if (fh != null && fh.exists()) return fh;
        fh = auy.f("resources/images/" + idStr + ".png");
        if (fh != null && fh.exists()) return fh;
        fh = auy.f("resources/icon/" + idStr + ".png");
        if (fh != null && fh.exists()) return fh;
        if (Gdx.files != null) {
            fh = Gdx.files.internal("images/" + idStr + ".png");
            if (fh != null && fh.exists()) return fh;
            fh = Gdx.files.internal("icon/" + idStr + ".png");
            if (fh != null && fh.exists()) return fh;
        }
        return null;
    }
}
