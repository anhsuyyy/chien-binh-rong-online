import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Array;

/**
 * Overhead VerticalHolder:
 *  - Deferred to Front Pass (yb.d) via FRONT_PASS so overhead names are never occluded by hair/sprites.
 *  - Computes exact visible head/hair top Y per character/Boss sprite (#1..#248) and per NPC sprite,
 *    so short Bosses (Guldo, Buyon, Thỏ đại ca, Garlic Jr.) have names snug right above their heads
 *    while tall Bosses (Super Broly, Oozaru) clear their spiky hair cleanly.
 *  - Preserves natural (X, Y) positions without artificial vertical splitting.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public class yj extends xv {
    public static boolean FRONT_PASS = false;

    /** Normalized visible head/hair top (in 365px logical canvas units from bottom) for charSet #0..#248. */
    private static final short[] CHAR_HEAD_PX = new short[]{
        272,279,279,293,297,280,279,293,279,293,297,280,279,293,279,293,297,280,280,293,279,293,297,280,279,293,279,293,297,280,279,293,
        287,287,287,280,287,287,287,287,287,280,287,287,287,272,272,280,287,287,287,287,287,280,287,287,287,287,287,280,287,287,244,244,
        250,244,244,280,278,290,280,277,278,280,277,290,279,277,277,280,277,290,280,277,277,280,277,290,280,277,277,280,277,290,280,277,
        277,261,280,289,280,261,289,261,280,289,280,261,289,261,280,289,280,261,289,261,280,289,280,261,289,261,280,289,280,261,289,320,
        269,231,280,244,255,244,241,298,264,275,265,284,228,251,279,255,261,295,279,279,269,266,249,256,256,261,255,249,256,256,261,255,
        249,256,256,261,255,249,256,256,260,254,249,256,256,261,255,277,230,303,278,307,325,267,245,283,260,273,275,304,250,280,265,276,
        297,234,274,261,244,181,269,261,279,279,309,238,247,301,284,303,287,281,280,279,264,253,296,296,296,296,296,295,295,295,295,295,
        268,268,268,268,268,314,314,314,314,313,303,303,303,303,303,226,287,202,249,287,297,248,278,249,275
    };

    private boolean i;
    private Array<Float> j;
    private b k;
    private a l;
    private float m;
    private float n;

    public yj(xv owner, Vector2 offset, b pos, a dir, float defaultItemH) {
        super(owner);
        this.d.set(offset);
        this.l = dir;
        this.k = pos;
        this.m = defaultItemH * 2.0f / xk.f;
        this.j = new Array<Float>();
    }

    @Override
    protected boolean f_() {
        return FRONT_PASS;
    }

    /** Computes exact world Y right above the owner sprite's visible head/hair tip. */
    private float computeExactTopAnchorY(Rectangle rect) {
        xv owner = (xv) this.b;
        float baseTop = owner.e().y + rect.height / 2.0f + this.d.y;

        if (owner instanceof abh) {
            abh pl = (abh) owner;
            abm model = pl.ac();
            boolean dead = pl.q() || pl.h() == xp.h;
            int cid = pl.w;
            float headPx = (cid >= 1 && cid < CHAR_HEAD_PX.length) ? (float) CHAR_HEAD_PX[cid] : 272.0f;
            if (dead) {
                headPx = Math.max(175.0f, headPx - 48.0f);
            }
            float fallbackScale = dead ? (pl.ai() ? 0.6f : 0.7f) : ((pl.aa || pl.z) ? 1.0f : (pl.ai() ? 0.6f : 0.7f));
            float scale = (!dead && model != null) ? model.p() : (model != null ? Math.min(model.p(), fallbackScale) : fallbackScale);
            float fallbackDy = dead ? (pl.ai() ? -0.448f : -0.519f) : ((pl.aa || pl.z) ? -0.755f : (pl.ai() ? -0.469f : -0.5435f));
            float dy = (!dead && model != null) ? model.d.y : (model != null ? Math.max(model.d.y, fallbackDy) : fallbackDy);
            float feetWorldY = pl.e().y - rect.height / 2.0f + dy;
            return feetWorldY + (headPx * scale) / xk.f + 0.06f;
        }

        if (owner instanceof aba) {
            aba npc = (aba) owner;
            ahw tpl = npc.aa();
            if (tpl != null && tpl.c != null && tpl.c.length > 0) {
                acx tex = acx.a(tpl.c[0]);
                if (tex != null && tex.c() > 0 && tex.c() < 340) {
                    float bottomY = npc.e().y - rect.height / 2.0f + (float) tpl.e / xk.f;
                    return bottomY + ((float) tex.c() * 0.7f) / xk.f + 0.06f;
                }
            }
            return baseTop + 0.08f;
        }

        if (owner instanceof aaj) {
            return aal.getVisualTopY((aaj) owner) + 0.06f;
        }

        return baseTop + 0.05f;
    }

    @Override
    protected void b(float dt) {
        this.n = 0.0f;
        if (this.b == null) return;
        xv owner = (xv) this.b;
        this.e.set(owner.e());
        Rectangle rect = owner.g();
        Vector2 anchor = owner.e().cpy();
        anchor.x += this.d.x;

        float vanillaTop = owner.e().y + rect.height / 2.0f;
        switch (this.k) {
            case a: {
                anchor.y = computeExactTopAnchorY(rect);
                this.n = Math.max(0.0f, anchor.y - vanillaTop);
                break;
            }
            case c: {
                anchor.y = owner.e().y - rect.height / 2.0f + this.d.y;
                break;
            }
            default: {
                anchor.y = owner.e().y + this.d.y;
                break;
            }
        }

        int start = -1;
        int end = -1;
        int step = 0;
        switch (this.l) {
            case a: {
                start = this.d().size - 1;
                end = 0;
                step = -1;
                break;
            }
            case b: {
                start = 0;
                end = this.d().size - 1;
                step = 1;
                break;
            }
        }
        if (step == 0 || this.d().size == 0) {
            return;
        }
        for (int idx = start; idx != end + step; idx += step) {
            xv child = (xv) this.d().get(idx);
            if (!child.f()) continue;
            float itemH = this.j.get(idx).floatValue();
            this.n += itemH;
            float deltaY = itemH * (float) (-step);
            anchor.y += deltaY;
            child.e.set(anchor.x, anchor.y - deltaY / 2.0f);
        }
    }

    public void b(boolean flag) {
        this.i = flag;
    }

    public void e(acw g) {
        if (this.b == null) return;
        xv owner = (xv) this.b;
        Rectangle rect = owner.g();
        float y = (this.k != null && this.k.ordinal() == 0) ? computeExactTopAnchorY(rect) : (owner.e().y + this.d.y);
        g.q().line(owner.e().x - 0.2f, y, owner.e().x + 0.2f, y, 0.01f);
    }

    public void a(xv child, float heightPx) {
        super.a(new xv[]{child});
        this.j.add(Float.valueOf(heightPx * 2.0f / xk.f));
    }

    public void b(xv child, float heightPx) {
        int idx = this.b(child);
        if (idx == -1) return;
        this.j.set(idx, Float.valueOf(heightPx * 2.0f / xk.f));
    }

    @Override
    public void a(xv... children) {
        super.a(children);
        for (int idx = 0; idx < children.length; idx++) {
            this.j.add(Float.valueOf(this.m));
        }
    }

    public float k() {
        return this.n;
    }

    public static enum a {
        a,
        b;
    }

    public static enum b {
        a,
        b,
        c;
    }
}
