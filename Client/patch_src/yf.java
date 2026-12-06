import com.badlogic.gdx.graphics.g2d.NinePatch;
import com.badlogic.gdx.math.Vector3;

/**
 * Overhead HPBar disabled globally per user request:
 * No red HP bar above Players, Bosses, Normal Mobs, Tinh Anh, or Thủ Lĩnh.
 */
public class yf extends xv<xy> {
    private float i = 90.0f;
    private float j = 8.0f;
    private Vector3 k = new Vector3();
    private long l;
    private long m;
    private int n;
    private float o;
    private float p = 0.0f;
    private float q = 0.2f;
    private float r = 0.0f;
    private float s;
    private NinePatch t;
    private NinePatch u;
    private NinePatch v;
    private NinePatch w;
    private NinePatch x;
    private NinePatch y;
    private NinePatch z;

    public yf(xy owner, long hp, long maxHp) {
        super(owner);
        this.l = hp;
        this.m = Math.max(1L, maxHp);
        this.i = 90.0f;
        this.j = 8.0f;
        this.a(false);
    }

    @Override
    protected void a(xx args) {
        this.a(false);
    }

    public yf a(yf.a style) {
        if (style != null && style.ordinal() == 0) {
            this.i = 130.0f;
            this.j = 16.0f;
        } else {
            this.i = 90.0f;
            this.j = 8.0f;
        }
        this.a(false);
        return this;
    }

    @Override
    protected boolean f_() {
        return false;
    }

    @Override
    protected void b(float dt) {
        this.l = this.l;
        if (this.f()) {
            this.a(false);
        }
    }

    @Override
    protected void c(acw g) {
        // Never draw overhead red HP bars.
    }

    public void a(long hp, long maxHp) {
        this.l = hp;
        this.m = Math.max(1L, maxHp);
        this.a(false);
    }

    public static enum a {
        a,
        b;
    }
}
