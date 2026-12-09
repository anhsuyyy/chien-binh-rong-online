import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.utils.Array;

/**
 * Cleaned PointCharacterTable (aok):
 * Displays complete active NRO/DBZ character identity, level cap, power, EXP, combat & forging stats.
 */
public class aok extends aly {
    private static final int ROW_COUNT = 21;

    private abh a;
    private aga b;
    private final aga liveCopy = new aga();
    private final acy c;
    private Array<aoh> d;
    private ScrollPane e;
    private long f;

    public aok(acw g) {
        super(g);
        this.c = acy.a("mainimg/46", 12);
        this.initRows();
    }

    private void initRows() {
        Table list = new Table();
        list.top().left();
        this.e = avb.c(list, true);
        this.add(this.e).grow().pad(12.0f).padRight(0.0f);
        this.d = new Array<aoh>();
        for (int idx = 0; idx < ROW_COUNT; idx++) {
            aoh row = new aoh(this.h);
            this.d.add(row);
            list.add(row).height(39.0f).expandX().fill().padBottom(0.0f).row();
        }
    }

    private static String fmt(long v) {
        return aop.fmt(v);
    }

    void forceRefresh() {
        this.f = 0L;
        this.b(0.0f);
    }

    private static String resolveCharacterLabel(aga src) {
        if (src != null && src.h != null) {
            String trimmed = src.h.trim();
            if (!trimmed.isEmpty()) {
                return trimmed;
            }
        }
        int cls = src != null ? src.s : 1;
        switch (cls) {
            case 1: return "Son Goku (Trái Đất)";
            case 2: return "Vegeta (Xayda)";
            case 3: return "Piccolo (Namếc)";
            case 4: return "Son Gohan (Trái Đất)";
            case 5: return "Trunks (Trái Đất)";
            default: return "Chiến binh";
        }
    }

    private static int inferLevelCap(int lv, int rawBc3) {
        int cap = rawBc3 & 0xFFFF;
        if (cap >= 50) return cap;
        if (lv > 70) return 80;
        if (lv > 60) return 70;
        if (lv > 50) return 60;
        return 50;
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        this.h.a(this.c.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
        super.draw(batch, parentAlpha);
    }

    public void a(aga data) {
        this.b = data;
    }

    public void a(abh player) {
        this.a = player;
    }

    @Override
    public void b(float delta) {
        if (this.f != 0L && !avc.b(this.f, 100)) return;
        this.f = System.currentTimeMillis();

        aga src = this.b;
        if (this.b != null) {
            this.liveCopy.f = this.b.f;
            this.liveCopy.h = this.b.h;
            this.liveCopy.t = this.b.t;
            this.liveCopy.u = this.b.u;
            this.liveCopy.v = this.b.v;
            this.liveCopy.s = this.b.s;
            this.liveCopy.ae = this.b.ae;
            this.liveCopy.ag = this.b.ag;
            this.liveCopy.af = this.b.af;
            this.liveCopy.ah = this.b.ah;
            this.liveCopy.ai = this.b.ai;
            this.liveCopy.al = this.b.al;
            this.liveCopy.ao = this.b.ao;
            this.liveCopy.ak = this.b.ak;
            this.liveCopy.ap = this.b.ap;
            this.liveCopy.aq = this.b.aq;
            this.liveCopy.ar = this.b.ar;
            this.liveCopy.aj = this.b.aj;
            this.liveCopy.at = this.b.at;
            this.liveCopy.an = this.b.an;
            this.liveCopy.av = this.b.av;
            this.liveCopy.ax = this.b.ax;
            java.util.Arrays.fill(this.liveCopy.bc, 0);
            if (this.b.bc != null) {
                for (int i = 0; i < this.liveCopy.bc.length && i < this.b.bc.length; i++) {
                    this.liveCopy.bc[i] = this.b.bc[i];
                }
            }
            if (this.a != null && this.a.t != null) {
                aih t = this.a.t;
                boolean syncLiveFull = (this.b.f >= 0 || this.a == abh.aa());
                if (syncLiveFull) {
                    if (t.o > 0L) {
                        this.liveCopy.ae = t.j;
                        this.liveCopy.ag = t.o;
                        this.liveCopy.ak = t.r;
                        this.liveCopy.al = t.s;
                        this.liveCopy.ao = t.v;
                        this.liveCopy.ap = t.w;
                        this.liveCopy.aq = t.x;
                        this.liveCopy.ar = t.y;
                        this.liveCopy.aj = t.z;
                        this.liveCopy.at = t.aa;
                        this.liveCopy.an = t.u;
                        this.liveCopy.ax = t.ae;
                        if (t.aj != null) {
                            for (int i = 1; i <= 5 && i < this.liveCopy.bc.length && i < t.aj.length; i++) {
                                this.liveCopy.bc[i] = t.aj[i];
                            }
                        }
                    }
                    if (t.p > 0L) {
                        this.liveCopy.af = t.k;
                        this.liveCopy.ah = t.p;
                    }
                    if (t.q > 0L) {
                        this.liveCopy.ai = t.q;
                    }
                    if (t.ac > 0L) {
                        this.liveCopy.av = t.ac;
                    }
                } else {
                    if (t.o > 0L && t.o == this.b.ag) {
                        this.liveCopy.ae = t.j;
                    }
                    if (t.p > 0L && t.p == this.b.ah) {
                        this.liveCopy.af = t.k;
                    }
                }
            }
            src = this.liveCopy;
        } else if (this.a != null && this.a.t != null) {
            aih t = this.a.t;
            this.liveCopy.f = (this.a.a != 0) ? this.a.a : 1;
            this.liveCopy.h = t.b;
            this.liveCopy.t = t.g;
            this.liveCopy.u = t.h;
            this.liveCopy.v = t.i;
            if (t.f != null) {
                this.liveCopy.s = (byte) t.f.a;
            }
            this.liveCopy.ae = t.j;
            this.liveCopy.ag = t.o;
            this.liveCopy.af = t.k;
            this.liveCopy.ah = t.p;
            this.liveCopy.ai = t.q;
            this.liveCopy.al = t.s;
            this.liveCopy.ao = t.v;
            this.liveCopy.ak = t.r;
            this.liveCopy.ap = t.w;
            this.liveCopy.aq = t.x;
            this.liveCopy.ar = t.y;
            this.liveCopy.aj = t.z;
            this.liveCopy.at = t.aa;
            this.liveCopy.an = t.u;
            this.liveCopy.av = t.ac;
            this.liveCopy.ax = t.ae;
            java.util.Arrays.fill(this.liveCopy.bc, 0);
            if (t.aj != null) {
                for (int i = 0; i < this.liveCopy.bc.length && i < t.aj.length; i++) {
                    this.liveCopy.bc[i] = t.aj[i];
                }
            }
            src = this.liveCopy;
        }

        if (src == null) return;

        long clientTotalPower = 0L;
        if (agq.a != null) {
            for (int idx = 0; idx < agq.a.size; idx++) {
                agq lv = agq.a.get(idx);
                if (lv != null && lv.b >= src.t) break;
                if (lv != null) clientTotalPower += lv.c;
            }
        }
        clientTotalPower += Math.max(0L, src.u);
        long totalPower = (src.av > 0L) ? src.av : clientTotalPower;

        int rawBc3 = (src.bc != null && src.bc.length > 3) ? src.bc[3] : 0;
        int rawBc4 = (src.bc != null && src.bc.length > 4) ? src.bc[4] : 0;
        int rawBc5 = (src.bc != null && src.bc.length > 5) ? src.bc[5] : 0;
        int levelCap = inferLevelCap(src.t, rawBc3);
        int expGoldPct = (rawBc3 >>> 16) & 0xFFFF;
        int hpLeechPct = rawBc4 & 0xFF;
        int kiLeechPct = (rawBc4 >>> 8) & 0xFF;
        int reflectPct = (rawBc4 >>> 16) & 0xFFFF;
        int dodgePct = rawBc5 & 0xFFFF;
        int bc5Gold = (rawBc5 >>> 16) & 0xFFFF;

        long packedCombat = src.at;
        int bonusExpPct = (int) (packedCombat & 0xFFFFL);
        if (bonusExpPct == 0 && expGoldPct > 0) bonusExpPct = expGoldPct;
        int bonusGoldPct = (int) ((packedCombat >>> 16) & 0xFFFFL);
        if (bonusGoldPct == 0 && bc5Gold > 0) bonusGoldPct = bc5Gold;
        int pierceMeleePct = (int) ((packedCombat >>> 32) & 0xFFFFL);
        int pierceKiPct = (int) ((packedCombat >>> 48) & 0xFFFFL);

        long packedRegen30s = src.an;
        int regen30sHpPct = (int) (packedRegen30s & 0xFFFFL);
        int regen30sKiPct = (int) ((packedRegen30s >>> 16) & 0xFFFFL);
        long hpRegen5s = Math.max(0L, src.ar);
        long kiRegen5s = Math.max(0L, src.aj);

        String lvText = (src.f < 0) ? ("Lv." + Math.max(1, src.t) + " / 80") : ("Lv." + Math.max(1, src.t) + " / " + levelCap);
        String expText = (src.t >= 80) ? "Tối đa" : (fmt(Math.max(0L, src.u)) + " / " + fmt(Math.max(1L, src.v)));
        String hpRegenText = fmt(hpRegen5s) + "/5s" + (regen30sHpPct > 0 ? " (+" + regen30sHpPct + "%/30s)" : "");
        String kiRegenText = fmt(kiRegen5s) + "/5s" + (regen30sKiPct > 0 ? " (+" + regen30sKiPct + "%/30s)" : "");

        this.d.get(0).a("- Nhân vật", resolveCharacterLabel(src));
        this.d.get(1).a("- Cấp độ", lvText);
        this.d.get(2).a("- Sức mạnh", fmt(totalPower));
        this.d.get(3).a("- Kinh nghiệm", expText);
        this.d.get(4).a("- Điểm tự do", fmt(Math.max(0L, src.ax)));
        this.d.get(5).a("- HP", fmt(src.ae) + " / " + fmt(src.ag));
        this.d.get(6).a("- KI", fmt(src.af) + " / " + fmt(src.ah));
        this.d.get(7).a("- Sức đánh", fmt(src.ai));
        this.d.get(8).a("- Giáp", fmt(src.ak));
        this.d.get(9).a("- Chí mạng", aop.fmtTenthsPct(src.al));
        this.d.get(10).a("- Sát thương chí mạng", aop.fmtTenthsPct(src.ao));
        this.d.get(11).a("- Né tránh", dodgePct + "%");
        this.d.get(12).a("- Xuyên giáp", pierceMeleePct + "%");
        this.d.get(13).a("- Xuyên chưởng", pierceKiPct + "%");
        this.d.get(14).a("- Hút HP / KI", hpLeechPct + "% / " + kiLeechPct + "%");
        this.d.get(15).a("- Phản sát thương", reflectPct + "%");
        this.d.get(16).a("- Hồi HP", hpRegenText);
        this.d.get(17).a("- Hồi KI", kiRegenText);
        this.d.get(18).a("- TNSM", "+" + bonusExpPct + "%");
        this.d.get(19).a("- Vàng rớt từ quái", "+" + bonusGoldPct + "%");
        this.d.get(20).a("- Tốc độ chạy / bay", src.ap + " / " + src.aq);
    }
}
