import com.badlogic.gdx.utils.Pool;

/**
 * Fusion1Effect (zo) — Hợp thể Lưỡng Long Nhất Thể VFX (509001..509010).
 */
public class zo extends yn {
    public static final Pool<zo> r = new Pool<zo>() {
        @Override
        protected zo newObject() {
            return new zo();
        }
    };

    private static final int[] s = new int[]{
        509001, 509002, 509003, 509004, 509005,
        509006, 509007, 509008, 509009, 509010
    };
    private long t;
    private int u = 50;
    private int v;

    @Override
    protected void b(float f2) {
        if (avc.b(this.t, this.u)) {
            this.t = System.currentTimeMillis();
            ++this.v;
            if (this.v > s.length - 1) {
                this.v = 0;
                this.aa();
            }
        }
    }

    @Override
    public yn b(xy xy2) {
        if (xy2.k == xq.a) {
            abh abh2 = (abh) xy2;
            abh2.s = true;
            abh2.ad().i = false;
        }
        this.t = System.currentTimeMillis();
        return super.b(xy2);
    }

    @Override
    public void aa() {
        if (this.q.k == xq.a) {
            abh abh2 = (abh) this.q;
            abh2.s = false;
            abh2.ad().i = true;
        }
        super.aa();
    }

    @Override
    protected void c(acw acw2) {
        acx acx2 = acx.a(s[this.v]);
        float f2 = this.q.e().x;
        float f3 = this.q.e().y;
        acx2.a(this.q.i);
        acw2.a(acx2, f2, f3, 0.0f, acv.e);
        acx2.e();
    }

    @Override
    public void ab() {
        r.free(this);
    }
}
