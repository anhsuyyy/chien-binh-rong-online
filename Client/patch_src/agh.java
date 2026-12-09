import com.badlogic.gdx.utils.Array;

/**
 * Item model (agh in tlr103):
 *  - Clamps star count c() (opt 3) to 0..5 (max 5 sao, +1 sao per Linh Hồn Hóa!).
 *  - 5-color Stone sockets d() are ALWAYS active (independent 5-color slots, no star requirement!).
 *  - 7 Dragon Soul sockets f() unlock 1:1 with star count 1..5 ((i + 1) <= starCount)!
 *  - Exposes upgradeLevel() (opt 40) for SlotItem [+1..+7] badge & border glow!
 */
public class agh {
    public static final agh a = new agh();
    public int b;
    public agn c;
    public Array<agi> d;
    public int e;
    public a f;
    public long g;
    public boolean h;
    private int q = -1;
    public agh[] i;
    public Array<agk> j;
    public agh[] k;
    public Array<agm> l;
    public agh[] m;
    public Array<agl> n;
    public agg[] o;
    public agh[] p;

    public agh(int n2, int n3, int n4, a a2) {
        this.b = n2;
        this.c = agn.a(n3);
        this.d = new Array<agi>();
        this.e = n4;
        this.f = a2;
    }

    public agh(agh other) {
        int idx;
        this.b = other.b;
        this.c = other.c;
        this.d = new Array<agi>();
        if (other.d != null) {
            this.d.addAll(other.d);
        }
        this.e = other.e;
        this.f = other.f;
        this.g = other.g;
        this.h = other.h;
        if (other.i != null) {
            this.i = new agh[other.i.length];
            for (idx = 0; idx < this.i.length; ++idx) {
                this.i[idx] = other.i[idx] == null || other.i[idx].b() ? a : new agh(other.i[idx]);
            }
        }
        if (other.k != null) {
            this.k = new agh[other.k.length];
            for (idx = 0; idx < this.k.length; ++idx) {
                this.k[idx] = other.k[idx] == null || other.k[idx].b() ? a : new agh(other.k[idx]);
            }
        }
        if (other.m != null) {
            this.m = new agh[other.m.length];
            for (idx = 0; idx < this.m.length; ++idx) {
                this.m[idx] = other.m[idx] == null || other.m[idx].b() ? a : new agh(other.m[idx]);
            }
        }
        if (other.p != null) {
            this.p = new agh[other.p.length];
            for (idx = 0; idx < this.p.length; ++idx) {
                this.p[idx] = other.p[idx] == null || other.p[idx].b() ? a : new agh(other.p[idx]);
            }
        }
    }

    private agh() {
        this.b = -1;
        this.d = new Array<agi>();
    }

    public void a() {
        if (this.i != null) {
            for (agh it : this.i) {
                if (it == null || it.b()) continue;
                it.a();
            }
            this.i = null;
        }
        if (this.k != null) {
            for (agh it : this.k) {
                if (it == null || it.b()) continue;
                it.a();
            }
            this.k = null;
        }
        if (this.m != null) {
            for (agh it : this.m) {
                if (it == null || it.b()) continue;
                it.a();
            }
            this.m = null;
        }
        if (this.p != null) {
            for (agh it : this.p) {
                if (it == null || it.b()) continue;
                it.a();
            }
            this.p = null;
        }
        this.c = null;
        if (this.d != null) {
            for (agi op : this.d) {
                op.dispose();
            }
            this.d.clear();
        }
        this.d = null;
        if (this.j != null) {
            for (agk s : this.j) {
                s.a();
            }
            this.j.clear();
            this.j = null;
        }
        if (this.l != null) {
            for (agm s : this.l) {
                s.a();
            }
            this.l.clear();
            this.l = null;
        }
        if (this.n != null) {
            for (agl s : this.n) {
                s.a();
            }
            this.n.clear();
            this.n = null;
        }
    }

    public final boolean b() {
        return this.c == null || this.equals(a);
    }

    /** Star count (Linh Hồn Hóa): strictly 0..5 stars! */
    public int c() {
        if (this.q == -1) {
            this.q = 0;
            if (!this.b() && this.d != null) {
                for (agi op : this.d) {
                    if (op == null || op.a == null || op.a.a != 3) continue;
                    int raw = op.b;
                    if (raw > 5) raw = (raw + 1) / 2;
                    this.q = Math.max(0, Math.min(5, raw));
                    break;
                }
            }
        }
        return this.q;
    }

    /** Upgrade level (+1..+10 from option 40). */
    public int upgradeLevel() {
        if (this.b() || this.d == null) return 0;
        for (agi op : this.d) {
            if (op != null && op.a != null && op.a.a == 40) {
                return Math.max(0, Math.min(10, op.b));
            }
        }
        return 0;
    }

    /**
     * Gộp gọn toàn bộ Linh Hồn Rồng (#103..#109) & Ngọc Rồng (#182..#188) đã ép (this.k) thành 1 mục duy nhất.
     */
    public Array<agm> d() {
        if (this.l == null) {
            this.l = new Array<agm>();
            if (this.k == null) {
                return this.l;
            }
            int[] optOrder = new int[14];
            int[] optSum   = new int[14];
            int uniqueCnt  = 0;
            for (int idx = 0; idx < this.k.length; ++idx) {
                agh sub = this.k[idx];
                if (sub == null || sub.b() || sub.c == null) continue;
                int optId = -1;
                int delta = 0;
                switch (sub.c.a) {
                    case 103: optId = 23;  delta = 5; break; // +5% Phản sát thương
                    case 104: optId = 117; delta = 5; break; // +5% TNSM khi đánh quái
                    case 105: optId = 25;  delta = 5; break; // +5% Hút KI
                    case 106: optId = 24;  delta = 5; break; // +5% Hút HP
                    case 107: optId = 118; delta = 5; break; // +5% Vàng rơi từ quái
                    case 108: optId = 119; delta = 5; break; // +5% Xuyên giáp cận chiến
                    case 109: optId = 120; delta = 5; break; // +5% Xuyên giáp chưởng
                    case 182: optId = 88;  delta = 2; break; // +2% Né đòn
                    case 183: optId = 123; delta = 2; break; // +2% Giáp
                    case 184: optId = 43;  delta = 3; break; // +3% Sức đánh
                    case 185: optId = 122; delta = 5; break; // Hồi 5% KI mỗi 30 giây
                    case 186: optId = 121; delta = 5; break; // Hồi 5% HP mỗi 30 giây
                    case 187: optId = 42;  delta = 5; break; // +5% Max KI
                    case 188: optId = 41;  delta = 5; break; // +5% Max HP
                }
                if (optId < 0) continue;
                int found = -1;
                for (int u = 0; u < uniqueCnt; u++) {
                    if (optOrder[u] == optId) { found = u; break; }
                }
                if (found >= 0) {
                    optSum[found] += delta;
                } else if (uniqueCnt < optOrder.length) {
                    optOrder[uniqueCnt] = optId;
                    optSum[uniqueCnt] = delta;
                    uniqueCnt++;
                }
            }
            if (uniqueCnt > 0) {
                agm entry = new agm(UiPalette.TAG_ICE + "Ngọc & Linh hồn đã ép:[reset]", true);
                for (int u = 0; u < uniqueCnt; u++) {
                    entry.b.add(new agi(optOrder[u], optSum[u]));
                }
                this.l.add(entry);
            }
        }
        return this.l;
    }

    public Array<agl> e() {
        if (this.n == null) {
            this.n = new Array<agl>();
            if (this.m == null) {
                return this.n;
            }
            int stars = this.c();
            for (int idx = 0; idx < this.m.length; ++idx) {
                agh sub = this.m[idx];
                if (sub == null || sub.b() || sub.c == null) continue;
                agl entry = new agl(sub.c.d, (idx + 1) <= stars);
                if (sub.d != null) {
                    for (agi op : sub.d) {
                        entry.b.add(new agi(op));
                    }
                }
                this.n.add(entry);
            }
        }
        return this.n;
    }

    public Array<agk> f() {
        if (this.j == null) {
            this.j = new Array<agk>();
            if (this.i == null) {
                return this.j;
            }
            int stars = this.c();
            for (int idx = 0; idx < this.i.length; ++idx) {
                agh sub = this.i[idx];
                if (sub == null || sub.b() || sub.c == null) continue;
                boolean active = ((sub.c.a >= 103 && sub.c.a <= 109) || (sub.c.a >= 182 && sub.c.a <= 188)) ? ((idx + 1) <= Math.max(stars, idx + 1)) : true;
                agk entry = new agk(sub.c.d, active);
                if (sub.d != null) {
                    for (agi op : sub.d) {
                        entry.b.add(new agi(op));
                    }
                }
                this.j.add(entry);
            }
        }
        return this.j;
    }

    public static enum a {
        a,
        b,
        c,
        d;
    }
}
