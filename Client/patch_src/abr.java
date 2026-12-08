import com.badlogic.gdx.math.Vector2;

public class abr extends xv<abh> {
    private static final int[] FLY_WIND_FRAMES = {11717, 11718, 11719};
    private static final int[] i = {77, 78, 79};
    private static final int[] j = {77, 78, 79};
    private static final int[] k = {19, 20, 21, 22};
    private static final int[] l = {175, 176, 177, 178, 179};
    private static final int[] REGEN_AURA_129_140 = {129, 130, 131, 132, 133, 134, 135, 136, 137, 138, 139, 140};
    private static final int[] REGEN_KI_STREAKS = {45, 46, 47, 48};
    private static final int[][][] m = {
        {
            {0},
            {0},
            {0},
            {145, 146, 147, 148},
            {153, 154, 155, 156},
            {18712, 18713, 18714, 18715}
        },
        {
            {0},
            {0},
            {0},
            {145, 146, 147, 148},
            {153, 154, 155, 156},
            {0}
        },
        {
            {0},
            {0},
            {0},
            {12602, 12603, 12604, 12605},
            {12610, 12611, 12612, 12613},
            {0}
        },
        {
            {0},
            {0},
            {0},
            {145, 146, 147, 148},
            {153, 154, 155, 156},
            {18728, 18729, 18730, 18731}
        },
        {
            {0},
            {0},
            {0},
            {145, 146, 147, 148},
            {153, 154, 155, 156},
            {0}
        }
    };

    private int n;
    private long o;
    private int p = 50;
    private int q;
    private long r;
    private int s = 50;
    private int t;
    private long u;
    private int v = 50;
    private int w;
    private long x;
    private int y = 50;
    private int z;
    private long aa;
    private int ab = 50;
    private int regenSwirlIdx;
    private int flyWindIdx;
    private long flyWindTick;
    private final Vector2 tmpBodyCenter = new Vector2();

    public abr(abh player) {
        super(player);
    }

    @Override
    protected void b(float dt) {
        abh pl = (abh) this.b;
        if (pl.h() == xp.q && avc.b(this.flyWindTick, 50)) {
            this.flyWindTick = System.currentTimeMillis();
            this.flyWindIdx++;
            if (this.flyWindIdx > FLY_WIND_FRAMES.length - 1) {
                this.flyWindIdx = 0;
            }
        }
        if (pl.v.ag && avc.b(this.o, this.p)) {
            this.o = System.currentTimeMillis();
            this.n++;
            if (this.n > i.length - 1) {
                this.n = 0;
            }
        }
        if ((pl.h() == xp.ch || pl.h() == xp.ci) && avc.b(this.r, this.s)) {
            this.r = System.currentTimeMillis();
            this.q++;
            if (this.q > j.length - 1) {
                this.q = 0;
            }
        }
        // Biến khỉ (#7) tụ lực: chạy dải frame 19-22 suốt quá trình gồng (xp.dk / xp.dl / zm)!
        boolean isAlreadyMonkey = pl.aa || pl.w == 1;
        if (isAlreadyMonkey && !pl.q() && (pl.h() == xp.dk || pl.h() == xp.dl)) {
            // Safety unlock: once transformed into Monkey, NEVER stay stuck in charge pose!
            pl.a(pl.x ? xp.de : xp.db);
        }
        boolean monkeyCharging = !isAlreadyMonkey && (pl.h() == xp.dk || pl.h() == xp.dl
            || pl.b(zm.class) != null);
        if (monkeyCharging && avc.b(this.u, 45)) {
            this.u = System.currentTimeMillis();
            this.t++;
            if (this.t > k.length - 1) {
                this.t = 0;
            }
        }
        if (pl.v.x && avc.b(this.x, this.y)) {
            this.x = System.currentTimeMillis();
            this.w++;
            if (this.w > l.length - 1) {
                this.w = 0;
            }
        }
        if (pl.ab > 0) {
            if (avc.b(this.aa, this.ab)) {
                this.aa = System.currentTimeMillis();
                this.z++;
            }
            if (this.z > m[pl.t.f.a - 1][pl.ab - 1].length - 1) {
                this.z = 0;
            }
        }
    }

    @Override
    protected boolean f_() {
        return WorldLayerPipeline.IN_Z4_PASS;
    }

    @Override
    protected void c(acw g) {
        abh pl = (abh) this.b;
        if (pl.s || pl.v == null || pl.q()) {
            return;
        }
        if (pl.h() == xp.q && avc.b(pl.y, 500)) {
            acx img = acx.a(FLY_WIND_FRAMES[this.flyWindIdx]);
            if (img != null && img.d() != null) {
                float sc = avc.c(pl.v.aa, pl.v.ab) * 25.0f;
                float maxSc = pl.aa ? 1.5f : (pl.z ? 1.4f : 1.0f);
                if (sc > maxSc) {
                    sc = maxSc;
                }
                if (sc > 0.01f) {
                    float xOff = (pl.aa || pl.z) ? -0.55f : -0.60f;
                    float dir = pl.i ? -1.0f : 1.0f;
                    float drawX = pl.e().x + dir * (pl.g().width * 0.6f + xOff);
                    float bobY = (pl.ac() != null && pl.ac().r != null) ? pl.ac().r.y : 0.0f;
                    float yCenterOff = pl.aa ? 0.18f : (pl.z ? 0.36f : 0.22f);
                    float drawY = pl.e().y + yCenterOff + bobY;
                    float w = img.b() * sc;
                    float h = img.c() * sc;
                    img.a(pl.i);
                    g.a(img, drawX, drawY, w, h, 0.0f, acv.e);
                    img.e();
                }
            }
        }
        // Z4: Tái Tạo Năng Lượng golden aura (129..140) & Ki streaks (45..48) behind character
        if (pl.v.al) {
            V2SkillEngine.getBodyCenterWorld(pl, this.tmpBodyCenter);
            float dynRatio = V2SkillEngine.bodyScaleRatio(pl) * V2SkillEngine.silhouetteBulkFactor(pl);
            long nowMs = System.currentTimeMillis();
            int aura129Id = REGEN_AURA_129_140[(int) ((nowMs / 55L) % REGEN_AURA_129_140.length)];
            int streakId = REGEN_KI_STREAKS[(int) ((nowMs / 50L) % REGEN_KI_STREAKS.length)];
            float halfH = (pl.g() != null && pl.g().height > 0f) ? (pl.g().height * 0.5f) : 0.675f;
            float footY = pl.e().y - halfH - ((pl.aa || pl.z) ? 0.46f : 0.30f);
            V2SkillEngine.drawIconScaled(
                g, aura129Id,
                pl.e().x, footY,
                1.05f * dynRatio, 0.0f, pl.i, acv.h
            );
            V2SkillEngine.drawIconScaled(
                g, streakId,
                this.tmpBodyCenter.x, this.tmpBodyCenter.y,
                1.0f * dynRatio, 0.0f, pl.i, acv.e
            );
        }
        // Z4: V2BehindAuraEffect (Kame/Masenko/Galick/Kaioken) always behind body/face (zero iterator GC)
        com.badlogic.gdx.utils.Array<xv> kids = pl.d();
        if (kids != null) {
            for (int idx = 0, nKids = kids.size; idx < nKids; idx++) {
                xv child = kids.get(idx);
                if (child instanceof V2SkillEngine.V2BehindAuraEffect) {
                    ((V2SkillEngine.V2BehindAuraEffect) child).renderBehind(g);
                }
            }
        }
        if (pl.v.ag) {
            acx img = acx.a(i[this.n]);
            if (img != null && img.d() != null) {
                float sc = pl.z ? 1.5f : 1.0f;
                g.a(img, pl.e().x, pl.e().y, img.b() * sc, img.c() * sc, 0.0f, acv.e);
                img.e();
            }
        }
        // Skip native demon_wave circle (77..79) when V2CastEffect is active so only Gold Aura renders!
        if ((pl.h() == xp.ch || pl.h() == xp.ci) && pl.b(V2SkillEngine.V2CastEffect.class) == null) {
            acx img = acx.a(j[this.q]);
            if (img != null && img.d() != null) {
                float sc = pl.z ? 1.5f : 1.0f;
                g.a(img, pl.e().x, pl.e().y, img.b() * sc, img.c() * sc, 0.0f, acv.e);
                img.e();
            }
        }
        // Biến khỉ (#7) tụ lực: vẽ dải hào quang tia vàng 19-22 sau lưng căn chuẩn tâm thân nhân vật!
        boolean monkeyCharging = !(pl.aa || pl.w == 1) && (pl.h() == xp.dk || pl.h() == xp.dl
            || pl.b(zm.class) != null);
        if (monkeyCharging) {
            V2SkillEngine.getBodyCenterWorld(pl, this.tmpBodyCenter);
            float dynScale = 1.46f * V2SkillEngine.bodyScaleRatio(pl) * V2SkillEngine.silhouetteBulkFactor(pl);
            V2SkillEngine.drawIconScaled(
                g, k[this.t % k.length],
                this.tmpBodyCenter.x, this.tmpBodyCenter.y,
                dynScale, 0.0f, pl.i, acv.e
            );
        }
        if (pl.v.x) {
            acx img = acx.a(l[this.w]);
            if (img != null && img.d() != null) {
                if (pl.h() == xp.q) {
                    float xPush = pl.aa ? 0.35f : 0.0f;
                    float yFly = pl.z ? 0.40f : 0.20f;
                    if (pl.i) {
                        g.a(img, pl.e().x - pl.g().width * 2.0f + 0.3f - xPush, pl.e().y + yFly, 270.0f, acv.h);
                    } else {
                        img.a(true);
                        g.a(img, pl.e().x + pl.g().width * 2.0f - 0.3f + xPush, pl.e().y + yFly, 90.0f, acv.h);
                    }
                } else {
                    g.a(img, pl.e().x, pl.e().y - pl.g().height / 2.0f - 0.2f, 0.0f, acv.h);
                }
                img.e();
            }
        }
        if (pl.ab > 0 && pl.ac().f()) {
            int frameId = m[pl.t.f.a - 1][pl.ab - 1][this.z];
            if (frameId > 0) {
                acx img = acx.a(frameId);
                if (img != null && img.d() != null) {
                    float sc = avc.c(pl.v.aa, pl.v.ab) * 25.0f;
                    float maxSc = (pl.aa || pl.z) ? 1.5f : 1.0f;
                    if (sc <= 0.05f || sc > maxSc) {
                        sc = maxSc;
                    }
                    boolean giant = pl.aa || pl.z;
                    float xOff = (pl.ab == 5) ? (giant ? 0.35f : -0.15f) : (giant ? 0.20f : -0.30f);
                    float yFly = pl.z ? 0.40f : 0.20f;
                    float yFoot = (pl.ab == 5) ? (giant ? 0.6f : 0.3f) : (giant ? 0.45f : 0.3f);
                    float w = img.b() * sc;
                    float h = img.c() * sc;
                    if (pl.h() == xp.q) {
                        if (pl.i) {
                            g.a(img, pl.e().x - pl.g().width * 2.0f - xOff, pl.e().y + yFly, w, h, 270.0f, acv.h);
                        } else {
                            g.a(img, pl.e().x + pl.g().width * 2.0f + xOff, pl.e().y + yFly, w, h, 90.0f, acv.h);
                        }
                    } else {
                        g.a(img, pl.e().x, pl.e().y - pl.g().height / 2.0f - yFoot, w, h, 0.0f, acv.h);
                    }
                    img.e();
                }
            }
        }
    }
}
