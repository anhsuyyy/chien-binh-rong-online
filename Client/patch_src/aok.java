import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.utils.Array;

/**
 * Cleaned PointCharacterTable (aok):
 * Removes all obsolete TLR stats (Tấn công lên quái cộng thêm, Chính xác, Xuyên giáp,
 * Sát thương suy yếu, Sát thương choáng váng, Biến hình cà rốt, Điểm năng động,
 * Tăng ST lên Goku..Trunks, Giảm ST từ Goku..Trunks) and displays only active NRO/DBZ stats.
 */
public class aok extends aly {
    private static final int ROW_COUNT = 13;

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
        this.add(this.e).grow().pad(15.0f).padRight(0.0f);
        this.d = new Array<aoh>();
        for (int idx = 0; idx < ROW_COUNT; idx++) {
            aoh row = new aoh(this.h);
            this.d.add(row);
            list.add(row).height(45.0f).expandX().fill().padBottom(0.0f).row();
        }
    }

    private static String fmt(long v) {
        return aop.fmt(v);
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
        if (!avc.b(this.f, 100)) return;
        this.f = System.currentTimeMillis();

        aga src = this.b;
        if (this.b != null) {
            // Pet mode (aon passes afz.d): preserve authoritative Pet stats (Tiềm năng, Sức đánh, Giáp, Chí mạng, Tốc độ...)
            // from afz.d and ONLY overlay live HP/KI from abh.ab() if non-zero!
            this.liveCopy.h = this.b.h;
            this.liveCopy.t = this.b.t;
            this.liveCopy.u = this.b.u;
            this.liveCopy.s = this.b.s;
            this.liveCopy.ae = this.b.ae;
            this.liveCopy.ag = this.b.ag;
            this.liveCopy.af = this.b.af;
            this.liveCopy.ah = this.b.ah;
            this.liveCopy.ai = this.b.ai;
            this.liveCopy.al = this.b.al;
            this.liveCopy.ao = this.b.ao;
            this.liveCopy.ak = this.b.ak;
            this.liveCopy.am = this.b.am;
            this.liveCopy.ap = this.b.ap;
            this.liveCopy.aq = this.b.aq;
            this.liveCopy.ar = this.b.ar;
            this.liveCopy.ax = this.b.ax;
            if (this.a != null && this.a.t != null) {
                aih t = this.a.t;
                if (t.o > 0L) {
                    this.liveCopy.ae = t.j;
                    this.liveCopy.ag = t.o;
                }
                if (t.p > 0L) {
                    this.liveCopy.af = t.k;
                    this.liveCopy.ah = t.p;
                }
                if (t.q > 0L) {
                    this.liveCopy.ai = t.q;
                }
                if (t.ae > 0L) {
                    this.liveCopy.ax = t.ae;
                }
            }
            src = this.liveCopy;
        } else if (this.a != null && this.a.t != null) {
            aih t = this.a.t;
            this.liveCopy.h = t.b;
            this.liveCopy.t = t.g;
            this.liveCopy.u = t.h;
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
            this.liveCopy.am = t.t;
            this.liveCopy.ap = t.w;
            this.liveCopy.aq = t.x;
            this.liveCopy.ar = t.y;
            this.liveCopy.ax = t.ae;
            src = this.liveCopy;
        }

        if (src == null) return;

        long totalPower = 0L;
        if (agq.a != null) {
            for (int idx = 0; idx < agq.a.size; idx++) {
                agq lv = agq.a.get(idx);
                if (lv != null && lv.b >= src.t) break;
                if (lv != null) totalPower += lv.c;
            }
        }
        totalPower += src.u;

        this.d.get(0).a("- Nhân vật", src.h != null ? src.h : "");
        this.d.get(1).a("- Sức mạnh", fmt(totalPower));
        this.d.get(2).a("- Điểm tự do", fmt(Math.max(0L, src.ax)));
        this.d.get(3).a("- HP", fmt(src.ae) + " / " + fmt(src.ag));
        this.d.get(4).a("- KI", fmt(src.af) + " / " + fmt(src.ah));
        this.d.get(5).a("- Sức đánh", fmt(src.ai));
        this.d.get(6).a("- Giáp", fmt(src.ak));
        this.d.get(7).a("- Chí mạng", aop.fmtTenthsPct(src.al));
        this.d.get(8).a("- Sát thương chí mạng", aop.fmtTenthsPct(src.ao));
        this.d.get(9).a("- Né tránh", fmt(src.am));
        this.d.get(10).a("- Tốc độ di chuyển", String.valueOf(src.ap));
        this.d.get(11).a("- Tốc độ bay", String.valueOf(src.aq));
        this.d.get(12).a("- Hồi phục", fmt(src.ar) + " HP/5s");
    }
}
