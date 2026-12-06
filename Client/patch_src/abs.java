public class abs extends xv<abh> {
    private static final int[] i = {11717, 11718, 11719};
    private static final int[] j = {207, 208, 209, 210};
    private static final int[] k = {37, 38, 39, 40};
    private static final int[] l = {37, 38, 39, 40};
    private static final int[] m = {15, 16, 17, 18};
    private static final int[] n = {45, 46, 47, 48};
    private static final int[] REGEN_SWIRL = {168, 169, 170, 171, 172, 173};
    private static final int[] REGEN_AURA_129_140 = {129, 130, 131, 132, 133, 134, 135, 136, 137, 138, 139, 140};
    private static final int[] o = {45, 46, 47, 48};
    private static final int[] p = {77, 78, 79};
    private static final int[][][] q = {
        {
            {129, 130, 131, 132},
            {133, 134, 135, 136},
            {137, 138, 139, 140},
            {141, 142, 143, 144},
            {149, 150, 151, 152},
            {18716, 18717, 18718, 18719}
        },
        {
            {129, 130, 131, 132},
            {133, 134, 135, 136},
            {137, 138, 139, 140},
            {141, 142, 143, 144},
            {149, 150, 151, 152},
            {18724, 18725, 18726, 18727}
        },
        {
            {12586, 12587, 12588, 12589},
            {12590, 12591, 12592, 12593},
            {12594, 12595, 12596, 12597},
            {12598, 12599, 12600, 12601},
            {12606, 12607, 12608, 12609},
            {18720, 18721, 18722, 18723}
        },
        {
            {129, 130, 131, 132},
            {133, 134, 135, 136},
            {137, 138, 139, 140},
            {141, 142, 143, 144},
            {149, 150, 151, 152},
            {18732, 18733, 18734, 18735}
        },
        {
            {129, 130, 131, 132},
            {133, 134, 135, 136},
            {137, 138, 139, 140},
            {141, 142, 143, 144},
            {149, 150, 151, 152},
            {18736, 18737, 18738, 18739}
        }
    };
    private static final int[] r = {833, 834, 835, 836, 837, 838, 839};
    private static final int[] s = {216, 217, 218, 219, 220, 221, 222};

    private int t;
    private long u;
    private int v = 50;
    private int w;
    private long x;
    private int y;
    private long z;
    private int aa = 50;
    private int ab;
    private long ac;
    private int ad = 50;
    private int ae;
    private long af;
    private int ag = 50;
    private int ah;
    private long ai;
    private int aj = 50;
    private int ak;
    private long al;
    private int am = 50;
    private int an;
    private long ao;
    private int ap = 50;
    private int aq;
    private long ar;
    private int as = 50;
    private int at;
    private long au;
    private int av = 70;
    private long aw;
    private int ax = 50;
    private int ay;
    private int regenSwirlIdx;
    private long regenSwirlTick;
    private final com.badlogic.gdx.math.Vector2 tmpBodyCenter = new com.badlogic.gdx.math.Vector2();

    public abs(abh player) {
        super(player);
    }

    @Override
    protected void b(float dt) {
        abh pl = (abh) this.b;
        if (avc.b(this.u, this.v)) {
            this.u = System.currentTimeMillis();
            this.t++;
            if (this.t > i.length - 1) {
                this.t = 0;
            }
        }
        if (pl.ab > 0) {
            if (avc.b(this.ar, this.as)) {
                this.ar = System.currentTimeMillis();
                this.aq++;
            }
            if (this.aq > q[pl.t.f.a - 1][pl.ab - 1].length - 1) {
                this.aq = 0;
            }
        }
        if (pl.v.h && avc.b(this.ac, this.ad)) {
            this.ac = System.currentTimeMillis();
            this.ab++;
            if (this.ab > k.length - 1) {
                this.ab = 0;
            }
        }
        if (pl.v.b && avc.b(this.z, this.aa)) {
            this.z = System.currentTimeMillis();
            this.y++;
            if (this.y > l.length - 1) {
                this.y = 0;
            }
        }
        if (pl.v.n && avc.b(this.af, this.ag)) {
            this.af = System.currentTimeMillis();
            this.ae++;
            if (this.ae > m.length - 1) {
                this.ae = 0;
            }
        }
        if (pl.v.al) {
            if (avc.b(this.ai, this.aj)) {
                this.ai = System.currentTimeMillis();
                this.ah++;
                if (this.ah > n.length - 1) {
                    this.ah = 0;
                }
            }
            if (avc.b(this.regenSwirlTick, 55)) {
                this.regenSwirlTick = System.currentTimeMillis();
                this.regenSwirlIdx++;
                if (this.regenSwirlIdx > REGEN_SWIRL.length - 1) {
                    this.regenSwirlIdx = 0;
                }
            }
        }
        if (pl.v.ag && avc.b(this.al, this.am)) {
            this.al = System.currentTimeMillis();
            this.ak++;
            if (this.ak > o.length - 1) {
                this.ak = 0;
            }
        }
        if (pl.v.e && avc.b(this.au, this.av)) {
            this.au = System.currentTimeMillis();
            this.at++;
            if (this.at > s.length - 1) {
                this.at = 0;
            }
        }
        if (pl.v.k && avc.b(this.aw, this.ax)) {
            this.aw = System.currentTimeMillis();
            this.ay++;
            if (this.ay > r.length - 1) {
                this.ay = 0;
            }
        }
    }

    @Override
    protected void c(acw g) {
        abh pl = (abh) this.b;
        if (pl.s) {
            return;
        }
        if (pl.h() == xp.q && avc.b(pl.y, 500)) {
            acx img = acx.a(i[this.t]);
            float sc = avc.c(pl.v.aa, pl.v.ab) * 25.0f;
            float maxSc = pl.aa ? 1.5f : (pl.z ? 1.4f : 1.0f);
            if (sc > maxSc) {
                sc = maxSc;
            }
            float xOff = pl.aa ? -0.55f : (pl.z ? -0.55f : -0.6f);
            float yOff = pl.aa ? -0.55f : (pl.z ? -0.75f : -0.65f);
            float w = img.b() * sc;
            float h = img.c() * sc;
            if (pl.h() == xp.q) {
                if (pl.i) {
                    img.a(true);
                    g.a(img, pl.e().x - pl.g().width * 0.6f - xOff, pl.e().y + yOff, w, h, 0.0f, acv.h);
                } else {
                    img.a(false);
                    g.a(img, pl.e().x + pl.g().width * 0.6f + xOff, pl.e().y + yOff, w, h, 0.0f, acv.h);
                }
            }
            img.e();
        }
        if (pl.v == null) {
            return;
        }
        if (pl.v.ag) {
            acx img = acx.a(o[this.ak]);
            float sc = pl.z ? 1.5f : 1.0f;
            float w = img.b() * sc;
            float h = img.c() * sc;
            g.a(img, pl.e().x, pl.e().y, w, h, 0.0f, acv.e);
            img.e();
        }
        if (pl.v.al) {
            V2SkillEngine.getBodyCenterWorld(pl, this.tmpBodyCenter);
            float bodyRatio = V2SkillEngine.bodyScaleRatio(pl);
            float dynRatio = bodyRatio * V2SkillEngine.silhouetteBulkFactor(pl);
            // Layer 0: Full 129..140 golden-lightning SSJ aura rising from feet during Tái Tạo Năng Lượng!
            int aura129Id = REGEN_AURA_129_140[(int) ((System.currentTimeMillis() / 55L) % REGEN_AURA_129_140.length)];
            float halfH = (pl.g() != null && pl.g().height > 0f) ? (pl.g().height * 0.5f) : 0.675f;
            float footY = pl.e().y - halfH - ((pl.aa || pl.z) ? 0.46f : 0.30f);
            V2SkillEngine.drawIconScaled(
                g, aura129Id,
                pl.e().x, footY,
                1.05f * dynRatio, 0.0f, pl.i, acv.h
            );
            // Layer 1: Rising golden Ki streaks (45..48) around body center
            V2SkillEngine.drawIconScaled(
                g, n[this.ah % n.length],
                this.tmpBodyCenter.x, this.tmpBodyCenter.y,
                1.0f * dynRatio, 0.0f, pl.i, acv.e
            );
            // Layer 2: Green healing '+' swirl (168..173) around body center
            V2SkillEngine.drawIconScaled(
                g, REGEN_SWIRL[this.regenSwirlIdx % REGEN_SWIRL.length],
                this.tmpBodyCenter.x, this.tmpBodyCenter.y,
                1.25f * dynRatio, 0.0f, pl.i, acv.e
            );
        }
        if (pl.v.ad) {
            acx img = acx.a(j[this.w]);
            if (pl.h() == xp.q) {
                if (pl.i) {
                    g.a(img, pl.e().x, pl.e().y + 0.15f, 270.0f, acv.e);
                } else {
                    g.a(img, pl.e().x, pl.e().y + 0.15f, 90.0f, acv.e);
                }
            } else {
                g.a(img, pl.e().x, pl.e().y + 0.05f, 0.0f, acv.e);
            }
            if (avc.b(this.x, 60)) {
                this.x = System.currentTimeMillis();
                this.w++;
                if (this.w > j.length - 1) {
                    this.w = 0;
                }
            }
        }
        if (pl.v.h) {
            g.a(acx.a(k[this.ab]), pl.e().x, pl.e().y + pl.g().height / 2.0f, 0.0f, acv.e);
        }
        if (pl.v.b) {
            g.a(acx.a(l[this.y]), pl.e().x, pl.e().y + pl.g().height / 2.0f, 0.0f, acv.e);
        }
        if (pl.v.n) {
            acx img = acx.a(m[this.ae]);
            if (pl.h() == xp.q) {
                if (pl.i) {
                    g.a(img, pl.e().x - pl.g().width * 2.0f + 0.3f, pl.e().y + 0.2f, 270.0f, acv.h);
                } else {
                    g.a(img, pl.e().x + pl.g().width * 2.0f - 0.3f, pl.e().y + 0.2f, 90.0f, acv.h);
                }
            } else {
                g.a(img, pl.e().x, pl.e().y - pl.g().height / 2.0f - 0.25f, 0.0f, acv.h);
            }
            img.e();
        }
        // Skip native hardcoded (0.17f, 0.17f) Makankosappo spark (762..766) when V2CastEffect is active!
        if ((pl.h() == xp.cn || pl.h() == xp.co) && pl.b(V2SkillEngine.V2CastEffect.class) == null) {
            acx img = acx.a(avc.a(762, 766));
            img.a(pl.i);
            float sx = pl.e().x;
            float sy = pl.e().y + 0.17f;
            if (pl.z) {
                sy += 0.5f;
            }
            sx += 0.17f * (pl.i ? -1.0f : 1.0f);
            g.a(img, sx, sy, 0.0f, acv.e);
            img.e();
        }
        if ((pl.h() == xp.cj || pl.h() == xp.ck) && pl.b(V2SkillEngine.V2CastEffect.class) == null) {
            acx img = acx.a(p[this.an]);
            float w = img.b();
            float h = img.c();
            g.a(img, pl.e().x, pl.e().y, w, h, 0.0f, acv.e);
            if (avc.b(this.ao, this.ap)) {
                this.ao = System.currentTimeMillis();
                this.an++;
                if (this.an > p.length - 1) {
                    this.an = 0;
                }
            }
        }
        if (pl.ab > 0 && pl.ac().f()) {
            acx img = acx.a(q[pl.t.f.a - 1][pl.ab - 1][this.aq]);
            float sc = avc.c(pl.v.aa, pl.v.ab) * 25.0f;
            float maxSc = (pl.aa || pl.z) ? 1.3f : 1.0f;
            if (sc <= 0.05f || sc > maxSc) {
                sc = maxSc;
            }
            float xOff = pl.aa ? 0.2f : -0.3f;
            float yOff = pl.aa ? 0.6f : 0.2f;
            float w = img.b() * sc;
            float h = img.c() * sc;
            if (pl.h() == xp.q) {
                if (pl.i) {
                    g.a(img, pl.e().x - pl.g().width * 2.0f - xOff, pl.e().y + yOff, w, h, 270.0f, acv.h);
                } else {
                    g.a(img, pl.e().x + pl.g().width * 2.0f + xOff, pl.e().y + yOff, w, h, 90.0f, acv.h);
                }
            } else {
                float yFoot = (pl.aa || pl.z) ? 0.48f : 0.3f;
                g.a(img, pl.e().x, pl.e().y - pl.g().height / 2.0f - yFoot, w, h, 0.0f, acv.h);
            }
            img.e();
        }
        if (pl.v.k) {
            g.a(acx.a(r[this.ay]), pl.e().x, pl.e().y, 0.0f, acv.e);
        }
        if (pl.v.e) {
            g.a(acx.a(s[this.at]), pl.e().x, pl.e().y, 0.0f, acv.e);
        }
    }
}
