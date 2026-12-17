import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Array;

/**
 * Patched PlayerDataDivery (aga):
 * Preserves 100% of packet decoding and player stat sync while ALSO syncing
 * live skill order changes (e.g. from Studio classSkills reordering) without losing
 * active cooldowns (aje.av) or hotkey references!
 */
public final class aga {
    public boolean a;
    public boolean b;
    public boolean c;
    public byte d;
    public byte e;
    public int f;
    public String g;
    public String h;
    public int i;
    public int j;
    public int k;
    public int l;
    public int m;
    public boolean n;
    public int o;
    public int p;
    public float q;
    public float r;
    public byte s;
    public int t;
    public long u;
    public long v;
    public int w;
    public byte x;
    public boolean y;
    public byte z;
    public boolean aa;
    public int ab;
    public int ac;
    public int ad;
    public long ae;
    public long af;
    public long ag;
    public long ah;
    public long ai;
    public long aj;
    public long ak;
    public long al;
    public long am;
    public long an;
    public long ao;
    public long ap;
    public long aq;
    public long ar;
    public long as;
    public long at;
    public long au;
    public long av;
    public long aw;
    public long ax;
    public long ay;
    public int az;
    public int ba;
    public int[] bb = new int[6];
    public int[] bc = new int[6];
    public int[][] bd = new int[0][];
    private int bi;
    public byte be;
    public int bf;
    public int bg;
    public Array<aez.a> bh;

    public aga(aed in) {
        this.a(in);
    }

    public aga() {
    }

    public void a(aed in) {
        try {
            boolean full = in.b();
            this.f = in.e();
            this.g = in.j();
            this.h = "";
            this.h = in.j();
            this.i = in.e();
            this.j = in.e();
            this.k = in.e();
            this.l = in.e();
            this.m = in.e();
            this.n = in.b();
            this.o = in.e();
            this.q = in.g() / 100.0f;
            this.r = in.g() / 100.0f;
            this.s = in.c();
            this.t = in.e();
            if (full) {
                this.u = in.f();
                this.v = in.f();
                this.w = in.e();
            }
            this.ap = in.f();
            this.aq = in.f();
            this.ae = in.f();
            this.ag = in.f();
            if (full) {
                this.ab = in.e();
                this.ac = in.e();
                this.ad = in.e();
                this.af = in.f();
                this.ah = in.f();
                this.ai = in.f();
                this.aj = in.f();
                this.ak = in.f();
                this.at = in.f();
                this.an = in.f();
                this.am = in.f();
                this.al = in.f();
                this.ao = in.f();
                this.ar = in.f();
                this.ar = in.f();
                this.av = in.f();
                this.aw = in.f();
                this.ax = in.f();
                this.ay = in.f();
                this.az = in.e();
                this.ba = in.e();
                for (int idx = 1; idx <= 5; idx++) {
                    this.bb[idx] = in.e();
                }
                for (int idx = 1; idx <= 5; idx++) {
                    this.bc[idx] = in.e();
                }
            }
            this.a = in.b();
            this.b = in.b();
            this.c = in.b();
            this.d = in.c();
            this.e = in.c();
            this.x = in.c();
            this.y = in.b();
            this.z = in.c();
            this.aa = in.b();
            int skCount = in.c() & 0xFF;
            this.bd = new int[skCount][2];
            for (int idx = 0; idx < this.bd.length; idx++) {
                this.bd[idx][0] = in.e();
                this.bd[idx][1] = in.c();
            }
            this.bi = in.e();
            this.be = in.c();
            this.bf = in.e();
            this.bg = in.e();
            this.p = in.e();
        } catch (Exception ex) {
            ex.printStackTrace();
        }
    }

    public void a(abh p) {
        if (p == null || p.t == null) return;
        p.t.b = this.h;
        p.t.c = this.i;
        p.t.g = this.t;
        p.t.h = this.u;
        p.t.i = this.v;
        p.t.am = this.w;
        p.t.w = this.ap;
        p.t.x = this.aq;
        p.t.r = this.ak;
        p.t.aa = this.at;
        p.t.u = this.an;
        p.t.t = this.am;
        p.t.s = this.al;
        p.t.v = this.ao;
        p.t.y = this.ar;
        p.t.z = this.aj;
        p.t.ac = this.av;
        p.t.ad = this.aw;
        p.t.ae = this.ax;
        p.t.af = this.ay;
        p.t.l = 0;
        p.t.ag = this.az;
        p.t.ah = this.ba;
        if (p.t.ai == null || p.t.ai.length < 6) p.t.ai = new int[6];
        if (p.t.aj == null || p.t.aj.length < 6) p.t.aj = new int[6];
        for (int idx = 1; idx <= 5; idx++) {
            p.t.ai[idx] = this.bb[idx];
            p.t.aj[idx] = this.bc[idx];
        }
        p.t.m = this.ac;
        p.t.n = this.ad;
        p.t.j = this.ae;
        p.t.k = this.af;
        p.t.o = this.ag;
        p.t.p = this.ah;
        p.t.q = this.ai;
        p.t.ak = 0L;
        p.t.d.f = this.x;
        p.t.d.g = this.y;
        p.au.a(this.z);
        p.ag.b(this.k);
        p.ah.b(this.l);
        p.aj.b(this.o);

        Array<aje> curList = p.u.b();
        boolean orderMismatch = (this.bd.length != curList.size)
            || (p.t.f != null && this.s != p.t.f.a);
        if (!orderMismatch) {
            for (int idx = 0; idx < this.bd.length; idx++) {
                aje existing = curList.get(idx);
                if (existing == null || existing.at == null || existing.at.a != this.bd[idx][0]) {
                    orderMismatch = true;
                    break;
                }
            }
        }

        if (orderMismatch) {
            Array<aje> snapshot = new Array<aje>(curList);
            curList.clear();
            for (int[] pair : this.bd) {
                int skId = pair[0];
                byte skLv = (byte) pair[1];
                aje reused = null;
                for (int kIdx = 0; kIdx < snapshot.size; kIdx++) {
                    aje cand = snapshot.get(kIdx);
                    if (cand != null && cand.at != null && cand.at.a == skId) {
                        reused = cand;
                        break;
                    }
                }
                if (reused != null) {
                    reused.at = ajf.a(skId);
                    reused.a(skLv);
                    p.u.a(reused);
                } else {
                    p.u.a(new aje(skId, skLv));
                }
            }
        } else {
            for (int idx = 0; idx < this.bd.length; idx++) {
                aje existing = curList.get(idx);
                if (existing != null) {
                    existing.at = ajf.a(this.bd[idx][0]);
                    existing.a((byte) this.bd[idx][1]);
                }
            }
        }

        p.u.a(this.bi);
        p.x = this.a;
        p.z = this.b;
        p.aa = this.c;
        p.ab = this.d;
        p.ac = this.e;
        p.ad = this.aa;
        p.ak = this.be;
        p.al = this.bf;
        p.am = this.bg;
        p.as.b(this.p);
        p.ai.a(this.m, this.n);
    }

    public abh a() {
        abh player = new abh(this.f, this.g, new Vector2(this.q, this.r), this.s, this.j);
        this.a(player);
        return player;
    }

    public int b() {
        return this.f;
    }
}
