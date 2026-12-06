import com.badlogic.gdx.math.Vector2;

/**
 * Authentic Tinh Linh Rồng MobAuraComponent (aav):
 *  - Renders the original Tinh Linh Rồng aura (ahp from version_map) on living Tinh Anh (variantId=1)
 *    and Thủ Lĩnh (variantId=2) field mobs.
 *  - Keeps normal mobs, dead mobs, and Bosses aura-free.
 */
public class aav extends xv<aat> {
    private ahp i;
    private int j;
    private long k;
    private int l;

    public aav(aat mob) {
        super(mob);
    }

    public void a(ahp auraDef) {
        this.i = auraDef;
        if (this.i == null || this.i.c <= 0 || this.i.d == null || this.i.d.length == 0) {
            this.i = null;
            return;
        }
        this.j = 0;
        this.l = Math.max(16, 1000 / this.i.c);
    }

    private boolean shouldRenderEliteLeaderAura(aat mob) {
        if (this.i == null || mob == null || mob.q() || mob.w == null) {
            return false;
        }
        // Only Tinh Anh (variantId == 1) and Thủ Lĩnh (variantId == 2) display mob aura
        return mob.w.a == 1 || mob.w.a == 2;
    }

    @Override
    protected void b(float dt) {
        if (this.i == null || this.i.d == null || this.i.d.length == 0) {
            return;
        }
        if (avc.b(this.k, this.l)) {
            this.j++;
            this.k = System.currentTimeMillis();
            if (this.j > this.i.d.length - 1) {
                this.j = 0;
            }
        }
    }

    public void a(acw g, Vector2 offset) {
        aat mob = (aat) this.b;
        if (!shouldRenderEliteLeaderAura(mob) || this.i.b == 1) {
            return;
        }
        int frameIdx = Math.max(0, Math.min(this.i.d.length - 1, this.j));
        g.a(
            acx.a(this.i.d[frameIdx]),
            mob.e().x + offset.x,
            mob.e().y - mob.g().height / 2.0f + offset.y - 0.17f,
            0.0f,
            acv.h
        );
    }

    public void b(acw g, Vector2 offset) {
        aat mob = (aat) this.b;
        if (!shouldRenderEliteLeaderAura(mob) || this.i.b == 0) {
            return;
        }
        int frameIdx = Math.max(0, Math.min(this.i.d.length - 1, this.j));
        g.a(
            acx.a(this.i.d[frameIdx]),
            mob.e().x + offset.x,
            mob.e().y - mob.g().height / 2.0f + offset.y - 0.17f,
            0.0f,
            acv.h
        );
    }
}
