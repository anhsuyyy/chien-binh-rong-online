import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;

/**
 * Tab Cộng điểm 5 chỉ số thủ công cho Đệ tử (cmd=100 sub=3, rawCode = statId * 1000 + pts).
 *  - Đọc live điểm tự do từ afz.d.ax (tiemNang trong aga.java).
 *  - Tuân thủ 100% UiPalette 4 tầng (>= 24pt, aeh.g, 0-GC mỗi frame).
 */
public class PetStatUpgradeTab extends aly {
    private static final int STAT_COUNT = 5;
    private static final int[] STAT_IDS = { 1, 2, 3, 5, 4 };
    private static final int[] ICON_IDS = { 735301, 735302, 735303, 735304, 735305 };
    private static final String[] STAT_NAMES = { "HP", "KI", "Sức đánh", "Giáp", "Chí mạng" };
    private static final String[] GAIN_NUMS = { "400", "400", "20", "2", "0.1%" };
    private static final long SEND_COOLDOWN_MS = 120L;

    private final acy bg = acy.a("mainimg/46", 12);
    private HeaderBar headerBar;
    private final StatRow[] rows = new StatRow[STAT_COUNT];
    private final alg[][] plusBtns = new alg[STAT_COUNT][3];
    private long lastFreePts = -1L;
    private final long[] lastVals = { -1L, -1L, -1L, -1L, -1L };
    private final int[] lastAllocs = { -1, -1, -1, -1, -1 };
    private long lastSendMs = 0L;

    public PetStatUpgradeTab(acw graphics) {
        super(graphics);
        initLayout();
    }

    private void initLayout() {
        this.top().pad(10.0f);
        this.headerBar = new HeaderBar(this.h);
        this.add(this.headerBar).height(56.0f).expandX().fillX().padBottom(8.0f).row();

        Table list = new Table();
        list.top().left();
        int[] mults = { 1, 5, 10 };
        for (int idx = 0; idx < STAT_COUNT; idx++) {
            final int statId = STAT_IDS[idx];
            StatRow row = new StatRow(this.h, idx);
            row.pad(6.0f, 10.0f, 6.0f, 10.0f);
            row.add(row.infoActor).expand().fill().padRight(8.0f);
            for (int b = 0; b < mults.length; b++) {
                final int pts = mults[b];
                final alg btn = new alg(this.h, aeh.g, (int) UiPalette.SIZE_BTN, "+" + pts);
                btn.addListener(new ClickListener() {
                    @Override
                    public void clicked(InputEvent event, float x, float y) {
                        if (!btn.isDisabled()) {
                            requestUpgrade(statId, pts);
                        }
                    }
                });
                this.plusBtns[idx][b] = btn;
                float bw = (pts >= 10) ? 88.0f : 76.0f;
                float padR = (b < mults.length - 1) ? 6.0f : 0.0f;
                row.add(btn).size(bw, 52.0f).padRight(padR);
            }
            this.rows[idx] = row;
            list.add(row).height(94.0f).expandX().fillX().padBottom(6.0f).row();
        }
        ScrollPane sp = avb.a(list, false);
        this.add(sp).grow();
    }

    private void requestUpgrade(int statId, int pts) {
        aga d = afz.d;
        if (d == null || d.ax <= 0L) return;
        long now = System.currentTimeMillis();
        if (now - this.lastSendMs < SEND_COOLDOWN_MS) return;
        if (adz.a() == null || adz.a().b() == null) return;
        this.lastSendMs = now;
        aee pkt = new aee(100);
        pkt.b(3);
        pkt.d(statId * 1000 + pts);
        adz.a().b().a(pkt);
        pkt.r();
    }

    @Override
    public void a(float dt) {
        aga d = afz.d;
        long freePts = (d != null) ? Math.max(0L, d.ax) : 0L;
        int lv = (d != null) ? Math.max(1, Math.min(80, d.t)) : 1;
        if (freePts != this.lastFreePts) {
            this.lastFreePts = freePts;
            this.headerBar.setFreePtsText(aop.fmt(freePts));
            boolean disable = (freePts <= 0L);
            for (int i = 0; i < STAT_COUNT; i++) {
                for (int b = 0; b < 3; b++) {
                    this.plusBtns[i][b].setDisabled(disable);
                }
            }
        }

        long hpg = (d != null) ? Math.max(400L, d.ay) : 400L;
        long mpg = (d != null) ? Math.max(400L, (long) d.az) : 400L;
        long dameg = (d != null) ? Math.max(20L, (long) d.ba) : 20L;
        long defg = (d != null && d.bc != null && d.bc.length > 1 && d.bc[1] > 0) ? (long) d.bc[1] : (lv * 2L);
        long critTenths = (d != null && d.bb != null && d.bb.length > 2 && d.bb[2] > 0) ? (long) d.bb[2] : (long) lv;

        int allocHp = (d != null && d.bb != null && d.bb.length > 1) ? Math.max(0, d.bb[1]) : 0;
        int allocKi = (d != null && d.bb != null && d.bb.length > 3) ? Math.max(0, d.bb[3]) : 0;
        int allocSd = (d != null && d.bb != null && d.bb.length > 4) ? Math.max(0, d.bb[4]) : 0;
        int allocDef = (d != null && d.bc != null && d.bc.length > 2) ? Math.max(0, d.bc[2]) : 0;
        int allocCm = (d != null && d.bb != null && d.bb.length > 5) ? Math.max(0, d.bb[5]) : 0;

        syncRow(0, hpg, allocHp, false);
        syncRow(1, mpg, allocKi, false);
        syncRow(2, dameg, allocSd, false);
        syncRow(3, defg, allocDef, false);
        syncRow(4, critTenths, allocCm, true);
    }

    private void syncRow(int idx, long val, int alloc, boolean isTenthsPct) {
        if (this.lastVals[idx] != val || this.lastAllocs[idx] != alloc) {
            this.lastVals[idx] = val;
            this.lastAllocs[idx] = alloc;
            String valStr = isTenthsPct ? aop.fmtTenthsPct(val) : aop.fmt(val);
            String allocStr = Integer.toString(alloc);
            this.rows[idx].infoActor.setDisplay(valStr, allocStr);
        }
    }

    @Override
    public void b(float dt) {
        this.a(dt);
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        this.h.d();
        this.h.a(this.bg.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
        super.draw(batch, parentAlpha);
    }

    private static final class HeaderBar extends akz {
        private static final String PREFIX = "Điểm tự do: ";
        private final acy bannerBg = acy.a("mainimg/71", 12);
        private final GlyphLayout gl1 = new GlyphLayout();
        private final GlyphLayout gl2 = new GlyphLayout();
        private String freeText = "0";

        HeaderBar(acw graphics) {
            super(graphics);
            this.setTouchable(Touchable.disabled);
        }

        void setFreePtsText(String txt) {
            this.freeText = (txt != null) ? txt : "0";
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            this.a.d();
            this.a.a(this.bannerBg.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
            float ps = UiCrispUtil.physScale(this);
            float fs = UiPalette.SIZE_STAT;
            float cx = UiCrispUtil.snap(this.getX() + this.getWidth() * 0.5f, ps);
            float cy = UiCrispUtil.snap(this.getY() + this.getHeight() * 0.5f, ps);
            aeh.a(aeh.g, fs, UiPalette.WHITE);
            this.gl1.setText(aeh.g, PREFIX);
            this.gl2.setText(aeh.g, this.freeText);
            float startX = cx - (this.gl1.width + this.gl2.width) * 0.5f;
            GlyphLayout d1 = this.a.a(aeh.g, PREFIX, startX, cy, acv.d, fs, UiPalette.WHITE);
            float w1 = (d1 != null) ? d1.width : this.gl1.width;
            this.a.a(aeh.g, this.freeText, startX + w1, cy, acv.d, fs, UiPalette.GOLD);
            this.a.d();
        }
    }

    private static final class StatRow extends Table {
        private final acy rowBg = acy.a("mainimg/45", 12);
        private final acw graphics;
        final StatInfoActor infoActor;

        StatRow(acw graphics, int idx) {
            this.graphics = graphics;
            this.infoActor = new StatInfoActor(graphics, idx);
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            this.graphics.d();
            this.graphics.a(this.rowBg.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
            super.draw(batch, parentAlpha);
        }
    }

    private static final class StatInfoActor extends akz {
        private final int idx;
        private final acy iconBox = acy.a("mainimg/45", 10);
        private final String titlePrefix;
        private final String gainNum;
        private String valText = "0";
        private String allocText = "0";

        StatInfoActor(acw graphics, int idx) {
            super(graphics);
            this.idx = idx;
            this.titlePrefix = STAT_NAMES[idx] + ": ";
            this.gainNum = GAIN_NUMS[idx];
            this.setTouchable(Touchable.disabled);
        }

        void setDisplay(String val, String alloc) {
            this.valText = (val != null) ? val : "0";
            this.allocText = (alloc != null) ? alloc : "0";
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            this.a.d();
            float ps = UiCrispUtil.physScale(this);
            float iconSz = 56.0f;
            float ix = this.getX();
            float iy = this.getY() + (this.getHeight() - iconSz) * 0.5f;
            this.a.a(this.iconBox.a(), ix, iy, iconSz, iconSz, acv.g);
            acx tex = acx.a(ICON_IDS[this.idx]);
            if (tex != null) {
                this.a.b(tex, ix + 3.0f, iy + 3.0f, iconSz - 6.0f, iconSz - 6.0f, 0.0f, acv.g);
            }
            float tx = UiCrispUtil.snap(ix + iconSz + 12.0f, ps);
            float yTop = UiCrispUtil.snap(this.getY() + this.getHeight() * 0.70f, ps);
            float yBot = UiCrispUtil.snap(this.getY() + this.getHeight() * 0.28f, ps);

            GlyphLayout g1 = this.a.a(aeh.g, this.titlePrefix, tx, yTop, acv.d, UiPalette.SIZE_STAT, UiPalette.WHITE);
            float xVal = tx + (g1 != null ? g1.width : 0.0f);
            this.a.a(aeh.g, this.valText, xVal, yTop, acv.d, UiPalette.SIZE_STAT, UiPalette.GOLD);

            float xSub = tx;
            GlyphLayout gs = this.a.a(aeh.g, "+", xSub, yBot, acv.d, UiPalette.SIZE_DESC, UiPalette.WHITE);
            xSub += (gs != null ? gs.width : 0.0f);
            gs = this.a.a(aeh.g, this.gainNum, xSub, yBot, acv.d, UiPalette.SIZE_DESC, UiPalette.GOLD);
            xSub += (gs != null ? gs.width : 0.0f);
            gs = this.a.a(aeh.g, "/điểm · Đã cộng: ", xSub, yBot, acv.d, UiPalette.SIZE_DESC, UiPalette.WHITE);
            xSub += (gs != null ? gs.width : 0.0f);
            this.a.a(aeh.g, this.allocText, xSub, yBot, acv.d, UiPalette.SIZE_DESC, UiPalette.GOLD);
            this.a.d();
        }
    }
}
