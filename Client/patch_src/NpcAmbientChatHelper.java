import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.NinePatch;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Array;

/**
 * Bong bóng chat tự nổi trên đầu 7 nhóm NPC tại Z10_WORLD_OVERLAYS (Java 8, Zero-GC 60 FPS, <= 280 dòng).
 */
public final class NpcAmbientChatHelper {
    private static final float CYCLE_SEC = 11.0f;
    private static final float SHOW_SEC = 4.5f;
    private static final float PHASE_PER_ID = 2.7f;
    private static final float FONT_SIZE = 24.0f;
    private static final float MAX_TEXT_W = 285.0f;
    private static final float PAD_X = 18.0f;
    private static final float PAD_Y = 12.0f;
    private static final float GAP_NO_QUEST_PX = 44.0f;
    private static final float GAP_WITH_QUEST_PX = 54.0f;

    private static final String[] LINES = {
        // 0..1: #32 Omega Shenron (trong map Sao Đen)
        "Kẻ giữ ngọc hãy tìm ta để nhận Phù hộ x3, x7!",
        "Trụ vững 5 phút để đoạt sức mạnh Sao Đen!",
        // 2..3: #32 Omega Shenron (ngoài map, sự kiện mở)
        "Ngọc Rồng Sao Đen đã mở cửa, mau tham gia!",
        "7 hành tinh Sao Đen đang chờ kẻ xứng đáng!",
        // 4..5: #32 Omega Shenron (ngoài map, sự kiện đóng)
        "Ngọc Rồng Sao Đen mở cửa 20:00 - 21:00 hằng ngày!",
        "Hãy rèn luyện chờ giờ Ngọc Rồng Sao Đen mở cửa!",
        // 6..7: #26 Trọng tài
        "Đại Hội Võ Thuật 7 vòng đang mở đăng ký!",
        "Thử sức tại võ đài để khẳng định bản lĩnh!",
        // 8..9: #35 Lính canh tháp & #29 Độc nhãn
        "Phó bản Doanh Trại Độc Nhãn đầy rẫy hiểm nguy!",
        "Tập hợp đồng đội bang hội để đột kích Doanh Trại!",
        // 10..11: #25 Mr. Satan
        "Haha! Ghé ta quay Vòng quay may mắn và Chợ Ký Gửi!",
        "Mua Giáp luyện tập để tăng sức mạnh mỗi ngày!",
        // 12..13: #10 Bà Hạt Mít
        "Cường hóa trang bị và khảm Đá Ngũ Sắc tại đây!",
        "Mang đủ Ngọc Rồng tới ta ghép lên bậc cao hơn!",
        // 14..15: #8 Quốc Vương Namek
        "Ta giữ bí thuật Linh Hồn Hóa và Mở giới hạn cấp!",
        "Thu thập 7 Linh Hồn Rồng để đánh thức sức mạnh!",
        // 16..17: #41 Trunks Tương Lai
        "Cỗ máy thời gian sẵn sàng đưa cậu tới Tương Lai!",
        "Hãy tới Tương Lai săn Android và Capsule Kỳ Bí!"
    };

    private static final GlyphLayout[] LAYOUTS = new GlyphLayout[LINES.length];
    private static final float[] TEXT_W = new float[LINES.length];
    private static final float[] TEXT_H = new float[LINES.length];
    private static final float[] BOX_W = new float[LINES.length];
    private static final float[] BOX_H = new float[LINES.length];
    private static final Vector3 TMP_POS = new Vector3();
    private static final long START_MS = System.currentTimeMillis();

    private static boolean initialized;
    private static acy bubblePatch;

    private NpcAmbientChatHelper() {}

    private static boolean ensureInit() {
        if (initialized) {
            return bubblePatch != null && aeh.e != null;
        }
        if (aeh.e == null) {
            return false;
        }
        bubblePatch = acy.a("mainimg/52", 14);
        BitmapFont font = aeh.e;
        GlyphLayout probe = new GlyphLayout();
        for (int i = 0; i < LINES.length; i++) {
            aeh.a(font, FONT_SIZE, UiPalette.CREAM_BROWN);
            probe.setText(font, LINES[i], UiPalette.CREAM_BROWN, MAX_TEXT_W, Align.center, true);
            float actualW = Math.max(96.0f, (float) Math.ceil(probe.width) + 2.0f);
            GlyphLayout cached = new GlyphLayout();
            cached.setText(font, LINES[i], UiPalette.CREAM_BROWN, actualW, Align.center, true);
            LAYOUTS[i] = cached;
            TEXT_W[i] = actualW;
            TEXT_H[i] = cached.height;
            BOX_W[i] = Math.max(130.0f, actualW + PAD_X * 2.0f);
            BOX_H[i] = Math.max(54.0f, cached.height + PAD_Y * 2.0f);
        }
        initialized = true;
        return bubblePatch != null;
    }

    private static boolean isBlackStarMap(aar map) {
        if (map == null) {
            return false;
        }
        if (map.j >= 111 && map.j <= 117) {
            return true;
        }
        return map.j != 28 && map.k != null && map.k.startsWith("Hành tinh Sao Đen");
    }

    private static int resolveBaseIndex(int npcId, boolean inBlackStar, boolean bsActive) {
        switch (npcId) {
            case 32:
                return inBlackStar ? 0 : (bsActive ? 2 : 4);
            case 26:
                return 6;
            case 35:
            case 29:
                return 8;
            case 25:
                return 10;
            case 10:
                return 12;
            case 8:
                return 14;
            case 41:
                return 16;
            default:
                return -1;
        }
    }

    public static void renderNpcBubbles(ajx screen, Array<aba> npcs, acw g) {
        if (screen == null || npcs == null || npcs.size == 0 || g == null || g.a == null || g.b == null) {
            return;
        }
        if (!ensureInit()) {
            return;
        }
        NinePatch np = bubblePatch.a();
        if (np == null) {
            return;
        }
        long nowMs = System.currentTimeMillis();
        float nowSec = (float) (nowMs - START_MS) * 0.001f;
        boolean inBlackStar = isBlackStarMap(screen.h());
        boolean bsActive = BlackStarClientState.isEventActive();
        float ps = UiCrispUtil.physScale(null);

        for (int i = 0, n = npcs.size; i < n; i++) {
            aba npc = npcs.get(i);
            if (npc == null || !npc.f() || !screen.a(npc)) {
                continue;
            }
            ahw tpl = npc.aa();
            if (tpl == null) {
                continue;
            }
            int baseIdx = resolveBaseIndex(tpl.a, inBlackStar, bsActive);
            if (baseIdx < 0) {
                continue;
            }
            float shifted = nowSec + (float) tpl.a * PHASE_PER_ID;
            int cycle = (int) (shifted / CYCLE_SEC);
            if (shifted - (float) cycle * CYCLE_SEC >= SHOW_SEC) {
                continue;
            }
            Vector2 pos = npc.e();
            if (pos == null) {
                continue;
            }
            Rectangle rect = npc.g();
            yj holder = null;
            Array<xv> npcCh = npc.d();
            if (npcCh != null) {
                for (int j = 0; j < npcCh.size; j++) {
                    xv c = npcCh.get(j);
                    if (c instanceof yj) {
                        holder = (yj) c;
                        break;
                    }
                }
            }
            float worldTopY = pos.y + (rect != null ? rect.height * 0.5f : 0.4f)
                + ((holder != null && holder.k() > 0.0f) ? holder.k() : 0.55f);
            TMP_POS.set(pos.x, worldTopY, 0.0f);
            g.b(TMP_POS);
            if (TMP_POS.y < -120.0f || TMP_POS.y > (float) ye.j + 120.0f) {
                continue;
            }
            abe quest = null;
            if (holder != null) {
                Array<xv> hCh = holder.d();
                if (hCh != null) {
                    for (int j = 0; j < hCh.size; j++) {
                        xv c = hCh.get(j);
                        if (c instanceof abe) {
                            quest = (abe) c;
                            break;
                        }
                    }
                }
            }
            float gapY = (quest != null && quest.f()) ? GAP_WITH_QUEST_PX : GAP_NO_QUEST_PX;
            int msgIdx = baseIdx + (cycle & 1);
            float boxW = BOX_W[msgIdx];
            float boxH = BOX_H[msgIdx];
            float halfW = boxW * 0.5f;
            float cx = Math.max(halfW + 12.0f, Math.min((float) ye.i - halfW - 12.0f, TMP_POS.x));
            float boxLeftX = UiCrispUtil.snap(cx - halfW, ps);
            float bottomY = UiCrispUtil.snap(TMP_POS.y + gapY, ps);
            float textLeftX = UiCrispUtil.snap(cx - TEXT_W[msgIdx] * 0.5f, ps);
            float textTopY = UiCrispUtil.snap(bottomY + (boxH + TEXT_H[msgIdx]) * 0.5f + 1.0f, ps);

            g.b();
            try {
                g.d();
                g.a(np, boxLeftX, bottomY, boxW, boxH, acv.g);
                aeh.a(aeh.e, FONT_SIZE, UiPalette.CREAM_BROWN);
                aeh.e.draw(g.j(), LAYOUTS[msgIdx], textLeftX, textTopY);
                g.d();
            } finally {
                g.a();
            }
        }
    }
}
