import com.badlogic.gdx.utils.Array;

/**
 * Patched EffectSkillModel (aii in tlr103):
 * Fixes c() to treat #42 Thôi miên (e/f/g) as an active CC freeze alongside
 * TDHS (h/i/j), Trói victim (k/l/m), and Stun (b/c/d).
 */
public class aii {
    public xy a;
    public boolean b;
    public long c;
    public int d;
    public boolean e;
    public long f;
    public int g;
    public boolean h;
    public long i;
    public int j;
    public boolean k;
    public long l;
    public int m;
    public boolean n;
    public long o;
    public int p;
    public boolean q;
    public long r;
    public int s;
    public boolean t;
    public long u;
    public int v;
    public float w;
    public boolean x;
    public long y;
    public int z;
    public long aa;
    public int ab;
    public boolean ac;
    public boolean ad;
    public long ae;
    public int af;
    public boolean ag;
    public boolean ah;
    public long ai;
    public int aj;
    public Array<ajb> ak = new Array<ajb>(5);
    public boolean al;
    public long am;
    public int an;

    public void a() {
        this.a = null;
        this.ak.clear();
        this.ak = null;
    }

    public void b() {
        this.ak.clear();
    }

    public boolean c() {
        return (this.h && !avc.b(this.i, this.j))
            || (this.k && !avc.b(this.l, this.m))
            || (this.b && !avc.b(this.c, this.d))
            || (this.e && !avc.b(this.f, this.g));
    }
}
