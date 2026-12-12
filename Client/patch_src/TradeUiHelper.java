import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.utils.Array;

/**
 * Helper giao dịch trực tiếp Client (<= 400 dòng):
 *  - Chặn sớm vật phẩm khóa giao dịch (item.h == true) kèm toast rõ ràng khi chọn từ Hành trang.
 *  - Chặn thay đổi vật phẩm / Vàng sau khi đã Khoá (ajq.l == true) & hỗ trợ "Bỏ ra" trước khi Khoá.
 *  - Giữ nút Xác nhận không bị kẹt tắt khi Server từ chối trước 3 giây (cmd=91 sub=4/5).
 */
public final class TradeUiHelper {
    public static final long MAX_TRADE_GOLD = 2_000_000_000L;

    private static final atq.a REMOVE_ITEM_ACT = new atq.a(amc.ATQ_BTN_ORANGE, "Bỏ ra") {
        @Override
        public void a(agh chosen) {
            ajq tr = afz.u;
            if (tr == null || tr.l || tr.j == null || chosen == null) {
                return;
            }
            int idx = tr.j.indexOf(chosen, true);
            if (idx >= 0) {
                tr.j.set(idx, agh.a);
                ye ui = SocialActionPopupHelper.getCanvas();
                if (ui != null) {
                    ui.az();
                }
            }
        }
    };

    private static final atr.f QTY_INPUT_CB = new atr.f() {
        @Override
        public void a(String text, Object tag) {
            if (!(tag instanceof agh)) {
                return;
            }
            agh chosen = (agh) tag;
            if (chosen.h) {
                SocialActionPopupHelper.toast("Vật phẩm này không thể giao dịch!");
                return;
            }
            ajq tr = afz.u;
            if (tr == null || tr.l) {
                SocialActionPopupHelper.toast("Đã khoá giao dịch, không thể thay đổi vật phẩm!");
                return;
            }
            int qty;
            try {
                qty = Integer.parseInt(text != null ? text.trim() : "");
            } catch (Exception e) {
                return;
            }
            if (qty < 1 || qty > chosen.e) {
                SocialActionPopupHelper.toast("Số lượng giao dịch phải từ 1 đến " + chosen.e + "!");
                return;
            }
            if (hasBagSlotInOffer(tr, chosen.b)) {
                SocialActionPopupHelper.toast("Đã có vật phẩm này trong ô giao dịch!");
                return;
            }
            if (tr.b() <= 0) {
                SocialActionPopupHelper.toast("Ô giao dịch đã đầy (tối đa 12 món)!");
                return;
            }
            tr.a(chosen, qty);
            ye ui = SocialActionPopupHelper.getCanvas();
            if (ui != null) {
                ui.az();
            }
        }
    };

    private static final atr.f GOLD_INPUT_CB = new atr.f() {
        @Override
        public void a(String text, Object tag) {
            ajq tr = afz.u;
            if (tr == null) {
                return;
            }
            if (tr.l) {
                SocialActionPopupHelper.toast("Đã khoá giao dịch, không thể đổi số vàng!");
                return;
            }
            long val;
            try {
                val = Long.parseLong(text != null ? text.trim() : "0");
            } catch (Exception e) {
                return;
            }
            long maxAllowed = Math.min(MAX_TRADE_GOLD, Math.max(0L, afz.i));
            if (val < 0L || val > maxAllowed) {
                SocialActionPopupHelper.toast("Số vàng hợp lệ từ 0 đến 2.000.000.000 (không vượt số dư)!");
                return;
            }
            tr.h = val;
            ye ui = SocialActionPopupHelper.getCanvas();
            if (ui != null) {
                ui.az();
            }
        }
    };

    private TradeUiHelper() {}

    public static void onPickBagItemForTrade(agh item) {
        if (item == null || item.b() || item.c == null) {
            return;
        }
        if (item.h) {
            SocialActionPopupHelper.toast("Vật phẩm này không thể giao dịch!");
            return;
        }
        ajq tr = afz.u;
        if (tr == null) {
            return;
        }
        if (tr.l) {
            SocialActionPopupHelper.toast("Đã khoá giao dịch, không thể thay đổi vật phẩm!");
            return;
        }
        if (hasBagSlotInOffer(tr, item.b)) {
            SocialActionPopupHelper.toast("Đã có vật phẩm này trong ô giao dịch!");
            return;
        }
        if (tr.b() <= 0) {
            SocialActionPopupHelper.toast("Ô giao dịch đã đầy (tối đa 12 món)!");
            return;
        }
        if (item.e > 1) {
            atr.a().a("Số lượng bạn muốn giao dịch", item, 1L, (long) item.e, QTY_INPUT_CB);
            return;
        }
        tr.a(item, Math.max(1, item.e));
        ye ui = SocialActionPopupHelper.getCanvas();
        if (ui != null) {
            ui.az();
        }
    }

    public static void onClickTradeSlot(all slot) {
        agh item = (slot != null) ? slot.a() : null;
        if (item == null || item.b()) {
            return;
        }
        ajq tr = afz.u;
        boolean canRemove = (tr != null && !tr.l && tr.j != null && tr.j.indexOf(item, true) >= 0);
        if (canRemove) {
            atq.a().a(REMOVE_ITEM_ACT, (Actor) slot, item, amc.ATQ_MODE_C, REMOVE_ITEM_ACT, atq.m);
        } else {
            atq.a().a((Actor) slot, item, amc.ATQ_MODE_C, atq.m);
        }
    }

    public static void onClickMyGoldBox() {
        ajq tr = afz.u;
        if (tr == null) {
            return;
        }
        if (tr.l) {
            SocialActionPopupHelper.toast("Đã khoá giao dịch, không thể đổi số vàng!");
            return;
        }
        long maxAllowed = Math.min(MAX_TRADE_GOLD, Math.max(0L, afz.i));
        atr.a().a("Nhập số vàng bạn muốn giao dịch", null, 0L, maxAllowed, GOLD_INPUT_CB);
    }

    public static void onClickTradeAction(atc tab, ajq tr) {
        if (tab == null || tr == null) {
            return;
        }
        if (!tr.l) {
            tr.l = true;
            adz.a().a(tr.b, tr.h, tr.c());
            tab.a(0.0f);
            return;
        }
        if (!tr.n) {
            if (!tr.m) {
                SocialActionPopupHelper.toast("Chờ đối phương khoá giao dịch!");
                return;
            }
            tr.n = true;
            adz.a().ae(tr.b);
            tab.a(0.0f);
        }
    }

    public static void handleCmd91Extra(ajx screen, int sub, aee in) {
        ajq tr = afz.u;
        if (tr == null) {
            return;
        }
        if (sub == 4) {
            tr.n = false;
        } else if (sub == 5) {
            tr.l = false;
            tr.n = false;
        }
        if (screen != null && screen.k() != null) {
            screen.k().az();
        }
    }

    private static boolean hasBagSlotInOffer(ajq tr, int bagSlot) {
        if (tr == null || tr.j == null) {
            return false;
        }
        Array<agh> list = tr.j;
        for (int i = 0; i < list.size; i++) {
            agh cur = list.get(i);
            if (cur != null && !cur.b() && cur.b == bagSlot) {
                return true;
            }
        }
        return false;
    }
}
