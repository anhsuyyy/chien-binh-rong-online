/**
 * Helper UI Client cho Chợ Ký Gửi (cmd=33/111), Vòng Quay May Mắn (cmd=19) (<= 100 dòng):
 *  - Mở bảng amz (cmd=33 sub=1 -> ye.ae()) và anc (cmd=111 sub=1 -> ye.af()) khi chọn từ Mr. Satan (#25).
 *  - Đồng bộ mô tả & nhãn nút quay từ Server (cmd=19 sub=4 -> afz.br.a/b/c).
 *  - Cho phép chọn Cải trang (6), Phụ kiện (5) & Thú cưỡi (17) trong túi vào ô bán Chợ Cải Trang (atq$27).
 */
public final class ConsignmentWheelUiHelper {
    private static final atr.f SKIN_QTY_CB = new atr.f() {
        @Override
        public void a(String text, Object tag) {
            if (!(tag instanceof agh)) return;
            agh src = (agh) tag;
            int qty;
            try {
                qty = Integer.parseInt(text != null ? text.trim() : "");
            } catch (Exception e) {
                return;
            }
            if (qty < 1 || qty > src.e) return;
            applyPickedSkinItem(src, qty);
        }
    };

    private ConsignmentWheelUiHelper() {}

    public static void handleCmd33Extra(ajx screen, int sub, aee msg) {
        if (sub == 1 && screen != null && screen.k() != null) {
            screen.k().ae();
        }
    }

    public static void handleCmd111Extra(ajx screen, int sub, aee msg) {
        if (sub == 1 && screen != null && screen.k() != null) {
            screen.k().af();
        }
    }

    public static void handleCmd19Extra(ajx screen, int sub, aee msg) {
        if (sub == 4 && msg != null && afz.br != null) {
            afz.br.a = msg.j();
            afz.br.b = msg.j();
            afz.br.c = msg.j();
            if (screen != null && screen.k() != null) {
                screen.k().az();
            }
        }
    }

    public static void onPickBagItemForSkinConsign(agh chosen) {
        if (chosen == null || chosen.b() || chosen.c == null) return;
        int type = chosen.c.b;
        if (type != 6 && type != 5 && type != 17) {
            SocialActionPopupHelper.toast("Chợ này chỉ nhận Cải trang, Phụ kiện hoặc Thú cưỡi!");
            return;
        }
        if (chosen.e <= 1) {
            applyPickedSkinItem(chosen, 1);
            return;
        }
        atr.a().a("Chọn số lượng vật phẩm", chosen, 1L, (long) chosen.e, SKIN_QTY_CB);
    }

    private static void applyPickedSkinItem(agh src, int qty) {
        afz.ak = new agh(src);
        afz.ak.e = qty;
        ye ui = SocialActionPopupHelper.getCanvas();
        if (ui != null) ui.az();
    }
}
