import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.ui.Button;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.utils.Array;

/**
 * Helper UI an toàn cho 3 Tab Chức năng (BXH, Hòm thư, Phúc lợi <= 120 dòng):
 *  - Chặn sớm vật phẩm khóa giao dịch (item.h == true) khi đính kèm gửi thư & giới hạn 5 món.
 *  - Chặn xóa rỗng khi chưa tick thư, chống NPE click dòng thư / dòng BXH / aey.a(classId) == null.
 */
public final class FunctionTabsUiHelper {
    public static final int MAX_MAIL_ATTACH_ITEMS = 5;

    private static final atr.f MAIL_QTY_CB = new atr.f() {
        @Override
        public void a(String text, Object tag) {
            if (!(tag instanceof agh)) return;
            agh chosen = (agh) tag;
            if (chosen.h) {
                SocialActionPopupHelper.toast("Vật phẩm này không thể gửi qua thư!");
                return;
            }
            int qty;
            try {
                qty = Integer.parseInt(text != null ? text.trim() : "");
            } catch (Exception e) {
                return;
            }
            if (qty < 1 || qty > chosen.e) {
                SocialActionPopupHelper.toast("Số lượng đính kèm phải từ 1 đến " + chosen.e + "!");
                return;
            }
            attachBagItem(chosen, qty);
        }
    };

    private FunctionTabsUiHelper() {}

    public static void onPickBagItemForMail(agh chosen) {
        if (chosen == null || chosen.b() || chosen.c == null || afz.cb == null) return;
        if (chosen.h) {
            SocialActionPopupHelper.toast("Vật phẩm này không thể gửi qua thư!");
            return;
        }
        if (findByBagSlot(afz.cb, chosen.b) == null && afz.cb.size >= MAX_MAIL_ATTACH_ITEMS) {
            SocialActionPopupHelper.toast("Chỉ được đính kèm tối đa 5 vật phẩm!");
            return;
        }
        if (chosen.e <= 1) {
            attachBagItem(chosen, 1);
            return;
        }
        atr.a().a("Số lượng", chosen, 1L, (long) chosen.e, MAIL_QTY_CB);
    }

    private static void attachBagItem(agh chosen, int qty) {
        Array<agh> list = afz.cb;
        if (list == null) return;
        agh existing = findByBagSlot(list, chosen.b);
        if (existing != null) {
            existing.e = qty;
            refreshCanvas();
            return;
        }
        if (list.size >= MAX_MAIL_ATTACH_ITEMS) {
            SocialActionPopupHelper.toast("Chỉ được đính kèm tối đa 5 vật phẩm!");
            return;
        }
        agh copy = new agh(chosen);
        copy.e = qty;
        list.add(copy);
        refreshCanvas();
    }

    private static agh findByBagSlot(Array<agh> list, int bagSlot) {
        for (int i = 0; i < list.size; i++) {
            agh cur = list.get(i);
            if (cur != null && cur.b == bagSlot) return cur;
        }
        return null;
    }

    private static void refreshCanvas() {
        ye ui = SocialActionPopupHelper.getCanvas();
        if (ui != null) ui.az();
    }

    public static boolean deleteSelectedMails(int boxType, int[] ids) {
        if (ids == null || ids.length == 0) {
            SocialActionPopupHelper.toast("Vui lòng chọn ít nhất 1 thư để xóa!");
            return false;
        }
        adz.a().a(boxType, ids);
        return true;
    }

    public static agu prepareClickMailRow(aow row) {
        if (row == null || row.c == null) return null;
        if (row.c.b == 0 && !row.c.j) adz.a().bm(row.c.a);
        return row.c;
    }

    public static boolean isClanRankingRow(apx row, aio info) {
        if (row == null || info == null || info.d == null || !info.d.endsWith(" EXP")) {
            return false;
        }
        Actor cur = row.getParent();
        for (int hops = 0; cur != null && hops < 6; hops++) {
            if (cur instanceof apw) {
                Table tab = (Table) cur;
                if (tab.getChildren().size == 0) return false;
                Actor leftBox = tab.getChildren().get(0);
                if (!(leftBox instanceof Table) || ((Table) leftBox).getChildren().size == 0) return false;
                Actor catTable = ((Table) leftBox).getChildren().get(0);
                if (!(catTable instanceof Table) || afz.bn == null) return false;
                Array<Actor> btns = ((Table) catTable).getChildren();
                int n = Math.min(btns.size, afz.bn.size);
                for (int i = 0; i < n; i++) {
                    Actor b = btns.get(i);
                    aip cat = afz.bn.get(i);
                    if (b instanceof Button && ((Button) b).isChecked() && cat != null && cat.a == 7) {
                        return true;
                    }
                }
                return false;
            }
            cur = cur.getParent();
        }
        return false;
    }

    public static void onClickRankRow(apx row, aio info, float x, float y) {
        if (row == null || info == null || info.b <= 0 || isClanRankingRow(row, info)) return;
        SocialActionPopupHelper.openPlayerPopup(
            row, Math.max(20.0f, x), Math.max(10.0f, y), info.b, info.c, false, false
        );
    }

    public static String formatRankClassName(aio info, apx row) {
        if (info == null) return "";
        if (isClanRankingRow(row, info)) return "-";
        return safeClassName(info.e);
    }

    public static String safeClassName(int classId) {
        aey cls = aey.a(classId);
        return (cls != null && cls.b != null) ? cls.b : "";
    }

    public static void widenMailDeleteButton(Button btn) {
        if (btn != null) btn.setSize(136.0f, 49.0f);
    }
}
