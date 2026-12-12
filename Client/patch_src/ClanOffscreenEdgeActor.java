import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.utils.Array;

/**
 * Hiển thị thành viên Bang hội & người đang ôm Ngọc Rồng Sao Đen ở rìa trái / rìa phải màn hình khi đi vượt khung hình:
 *  - Gắn vào anf tại tầng Z12_FLOATING_HUD_MARQUEE, Touchable.disabled, 0-GC mỗi frame.
 *  - Người ôm Sao Đen ưu tiên hàng đầu: icon 439288+star (28x28) + < Tên (4:32) / Tên (4:32) > (26pt, UiPalette.GOLD hoặc RED nếu Phù hộ).
 */
public final class ClanOffscreenEdgeActor extends Actor {
    private static final float START_Y_LEFT = (float) ye.j - 255.0f;
    private static final float START_Y_RIGHT = (float) ye.j - 255.0f;
    private static final float ROW_STEP = 36.0f;
    private static final int MAX_ROWS_PER_SIDE = 8;
    private static final float DOT_SIZE = 14.0f;
    private static final Color DOT_BORDER = new Color(0.08f, 0.08f, 0.10f, 1.0f);
    private static TextureRegion dotTex;

    private final ye canvas;

    public ClanOffscreenEdgeActor(ye canvas) {
        this.canvas = canvas;
        this.setBounds(0.0f, 0.0f, (float) ye.i, (float) ye.j);
        this.setTouchable(Touchable.disabled);
    }

    private static TextureRegion getDotTex() {
        if (dotTex == null) {
            dotTex = UiCrispUtil.buildSdfRoundedRegion(14, 14, 7.0f, 2.0f, DOT_BORDER, null, 0.0f, Color.WHITE, null, 0);
        }
        return dotTex;
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        if (this.canvas == null || this.canvas.m == null) return;
        ajx screen = (xk.a != null) ? xk.a.a() : null;
        abh me = abh.aa();
        if (screen == null || me == null) return;
        Rectangle cam = screen.r();
        Array<abh> players = screen.n();
        if (cam == null || players == null || players.size == 0) return;

        Vector2 mePos = me.e();
        float meX = (mePos != null) ? mePos.x : (cam.x + cam.width * 0.5f);
        float ps = UiCrispUtil.physScale(this);
        acw g = this.canvas.m;
        Batch prevBatch = g.j();
        boolean swapped = (batch != null && prevBatch != batch);
        if (swapped) g.a(batch);

        try {
            TextureRegion dot = getDotTex();
            int leftCount = 0, rightCount = 0;
            float camRight = cam.x + cam.width, camTop = cam.y + cam.height;
            long nowMs = System.currentTimeMillis();

            for (int i = 0, n = players.size; i < n; i++) {
                abh other = players.get(i);
                if (other == null || other == me || other.a <= 0 || other.a >= 100_000 || !other.f() || other.s) continue;
                int bsStar = BlackStarClientState.getStar(other.a);
                if (bsStar <= 0) continue;
                Vector2 pos = other.e();
                if (pos == null) continue;
                boolean outLeft = pos.x < cam.x, outRight = pos.x > camRight, outY = pos.y < cam.y || pos.y > camTop;
                if (!outLeft && !outRight && !outY) continue;
                boolean onLeft = outLeft || (!outRight && pos.x < meX);
                String name = other.r();
                if (name == null || name.isEmpty()) continue;
                Color col = (BlackStarClientState.getProtMult(other.a) > 1) ? UiPalette.RED : UiPalette.GOLD;
                String lbl = BlackStarClientState.getEdgeLabel(other.a, name, onLeft, nowMs);
                acx bsTex = BlackStarClientState.getStarIcon(bsStar);
                if (onLeft) {
                    if (leftCount >= MAX_ROWS_PER_SIDE) continue;
                    float cy = UiCrispUtil.snap(START_Y_LEFT - leftCount * ROW_STEP, ps);
                    g.d();
                    if (bsTex != null && bsTex.d() != null) g.b(bsTex, UiCrispUtil.snap(12.0f, ps), cy, 28.0f, 28.0f, 0.0f, acv.d);
                    g.a(aeh.g, lbl, UiCrispUtil.snap(46.0f, ps), cy, acv.d, 26.0f, col);
                    leftCount++;
                } else {
                    if (rightCount >= MAX_ROWS_PER_SIDE) continue;
                    float cy = UiCrispUtil.snap(START_Y_RIGHT - rightCount * ROW_STEP, ps);
                    g.d();
                    if (bsTex != null && bsTex.d() != null) g.b(bsTex, UiCrispUtil.snap((float) ye.i - 12.0f, ps), cy, 28.0f, 28.0f, 0.0f, acv.f);
                    g.a(aeh.g, lbl, UiCrispUtil.snap((float) ye.i - 46.0f, ps), cy, acv.f, 26.0f, col);
                    rightCount++;
                }
            }

            if (afz.cm != null) {
                for (int i = 0, n = players.size; i < n; i++) {
                    abh other = players.get(i);
                    if (other == null || BlackStarClientState.getStar(other.a) > 0) continue;
                    if (!abn.isSameClanPlayer(other) || !other.f() || other.s) continue;
                    Vector2 pos = other.e();
                    if (pos == null) continue;
                    boolean outLeft = pos.x < cam.x, outRight = pos.x > camRight, outY = pos.y < cam.y || pos.y > camTop;
                    if (!outLeft && !outRight && !outY) continue;
                    boolean onLeft = outLeft || (!outRight && pos.x < meX);
                    String name = other.r();
                    if (name == null || name.isEmpty()) continue;
                    Color hpCol = resolveHpDotColor(other);
                    if (onLeft) {
                        if (leftCount >= MAX_ROWS_PER_SIDE) continue;
                        float cy = UiCrispUtil.snap(START_Y_LEFT - leftCount * ROW_STEP, ps);
                        drawHpDot(batch, dot, UiCrispUtil.snap(14.0f, ps), UiCrispUtil.snap(cy - DOT_SIZE * 0.5f, ps), hpCol, parentAlpha);
                        g.d();
                        g.a(aeh.g, "<", UiCrispUtil.snap(34.0f, ps), cy, acv.d, 26.0f, UiPalette.GREEN);
                        g.a(aeh.g, name, UiCrispUtil.snap(54.0f, ps), cy, acv.d, 26.0f, UiPalette.GREEN);
                        leftCount++;
                    } else {
                        if (rightCount >= MAX_ROWS_PER_SIDE) continue;
                        float cy = UiCrispUtil.snap(START_Y_RIGHT - rightCount * ROW_STEP, ps);
                        drawHpDot(batch, dot, UiCrispUtil.snap((float) ye.i - 28.0f, ps), UiCrispUtil.snap(cy - DOT_SIZE * 0.5f, ps), hpCol, parentAlpha);
                        g.d();
                        g.a(aeh.g, ">", UiCrispUtil.snap((float) ye.i - 34.0f, ps), cy, acv.f, 26.0f, UiPalette.GREEN);
                        g.a(aeh.g, name, UiCrispUtil.snap((float) ye.i - 54.0f, ps), cy, acv.f, 26.0f, UiPalette.GREEN);
                        rightCount++;
                    }
                }
            }
            g.d();
        } finally {
            if (swapped) g.a(prevBatch);
            if (batch != null) batch.setColor(1.0f, 1.0f, 1.0f, 1.0f);
        }
    }

    private static void drawHpDot(Batch batch, TextureRegion dot, float x, float y, Color col, float alpha) {
        if (dot == null) return;
        batch.setColor(col.r, col.g, col.b, col.a * alpha);
        batch.draw(dot, x, y, DOT_SIZE, DOT_SIZE);
    }

    private static Color resolveHpDotColor(abh pl) {
        if (pl == null || pl.q() || pl.t == null) return UiPalette.RED;
        long cur = pl.t.j, max = Math.max(1L, pl.t.o);
        if (cur <= 0L) return UiPalette.RED;
        if (cur * 100L <= max * 30L) return UiPalette.GOLD;
        return UiPalette.GREEN;
    }
}
