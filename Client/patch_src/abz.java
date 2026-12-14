import com.badlogic.gdx.math.Vector2;

/**
 * Patched PetFly (abz):
 *  1. Resets frame index (this.j = 0) and timer (this.k) on pet swap in b(int),
 *     fixing ArrayIndexOutOfBoundsException when switching 5-frame -> 4-frame pets.
 *  2. Guards this.i.b / this.i.b.length bounds in b(float) and e(acw) with zero GC per frame.
 */
public class abz extends xv<abh> {
    private aic i;
    private int j;
    private long k;
    private final Vector2 l;
    private final Vector2 m;
    private final Vector2 tmpDir;
    private final Vector2 tmpTarget;
    private boolean n;

    public abz(abh owner) {
        super(owner);
        this.l = new Vector2();
        this.m = new Vector2();
        this.tmpDir = new Vector2();
        this.tmpTarget = new Vector2();
    }

    public void b(int id) {
        this.i = aic.a(id);
        this.j = 0;
        this.k = System.currentTimeMillis();
    }

    @Override
    protected void b(float dt) {
        if (this.i == null || this.b == null) {
            this.e().set(Vector2.Zero);
            return;
        }
        Vector2 pos = this.e();
        Vector2 ownerPos = ((abh) this.b).e();
        if (pos.dst2(ownerPos) >= 4.2f) {
            this.tmpDir.set(pos).sub(ownerPos).nor();
            this.tmpTarget.set(ownerPos).add(this.tmpDir.scl(2.0f));
            pos.lerp(this.tmpTarget, 0.05f);
            this.n = (this.tmpTarget.x < pos.x);
        } else {
            if (this.m.dst2(ownerPos) > 4.0f || pos.dst2(this.m) <= 0.01f) {
                this.m.set(avc.a(ownerPos, 2.0f));
            }
            pos.lerp(this.m, 0.005f);
            this.n = (this.m.x < pos.x);
        }
        this.l.set(pos);
        if (this.i.b == null || this.i.b.length == 0) {
            this.j = 0;
            return;
        }
        int fps = Math.max(1, this.i.c);
        if (avc.b(this.k, 1000 / fps)) {
            this.k = System.currentTimeMillis();
            this.j++;
            if (this.j > this.i.b.length - 1 || this.j < 0) {
                this.j = 0;
            }
        }
    }

    @Override
    protected void c(acw g) {
    }

    public void e(acw g) {
        if (g == null || this.i == null || this.i.b == null || this.i.b.length == 0) {
            return;
        }
        if (this.b == null || ((abh) this.b).ad) {
            return;
        }
        int fIdx = (this.j >= 0 && this.j < this.i.b.length) ? this.j : 0;
        acx tex = acx.a(this.i.b[fIdx]);
        if (tex == null) {
            return;
        }
        tex.a(this.n);
        g.a(tex, this.l.x, this.l.y, 0.0f, acv.e);
        tex.e();
    }
}
