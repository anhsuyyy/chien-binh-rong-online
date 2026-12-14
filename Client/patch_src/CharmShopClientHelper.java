import com.badlogic.gdx.scenes.scene2d.Actor;

/**
 * Helper Client cho Cửa Hàng Bùa chuẩn NRO (#506..#515, shopId [700000..799999]):
 *  - Giữ mở ShopPanel & giữ tab đang chọn khi Server gửi gói refresh sau khi mua.
 *  - Ẩn nút "Mua nhiều" trên PopupInfoItem (chỉ giữ nút "Mua" qty = 1).
 *  - Hiển thị trạng thái kích hoạt / thời gian còn lại theo chuẩn UiPalette (>= 24pt).
 */
public final class CharmShopClientHelper {
    public static final int CHARM_SHOP_ID_MIN = 700_000;
    public static final int CHARM_SHOP_ID_MAX = 799_999;
    public static final int CHARM_ITEM_ID_MIN = 506;
    public static final int CHARM_ITEM_ID_MAX = 515;

    private static final String EXPIRE_LINE_PREFIX = "\nHạn sử dụng:";
    private static final String ACTIVE_PREFIX =
        UiPalette.DESC_SCALE_TAG + UiPalette.TAG_GREEN + "Đang kích hoạt - Còn lại: ";
    private static final String INACTIVE_LINE =
        UiPalette.DESC_SCALE_TAG + UiPalette.TAG_ICE + "Chưa kích hoạt - bấm Mua để dùng ngay"
            + UiPalette.RESET_SCALE_TAG;

    private CharmShopClientHelper() {}

    public static boolean isCharmShopId(int shopId) {
        return shopId >= CHARM_SHOP_ID_MIN && shopId <= CHARM_SHOP_ID_MAX;
    }

    public static boolean isCharmItemId(int tplId) {
        return tplId >= CHARM_ITEM_ID_MIN && tplId <= CHARM_ITEM_ID_MAX;
    }

    public static boolean isCharmItem(agh item) {
        return item != null && item.c != null && isCharmItemId(item.c.a);
    }

    public static boolean shouldKeepShopOpenOnRefresh(alv shopPanel) {
        return shopPanel != null && shopPanel.isVisible()
            && afz.al != null && isCharmShopId(afz.al.a);
    }

    /** Hooked from ye.r() replacing alv.b(): giữ Shop Bùa luôn mở và làm mới ngay hạn dùng. */
    public static void refreshOrToggleShop(alv shopPanel) {
        if (shopPanel == null) return;
        if (shouldKeepShopOpenOnRefresh(shopPanel)) {
            if (shopPanel instanceof aqu) {
                aqw tabs = ((aqu) shopPanel).j();
                if (tabs != null) {
                    tabs.a(0.0f);
                    return;
                }
            }
            shopPanel.b(0.0f);
            return;
        }
        shopPanel.b();
    }

    public static atq.a[] buildShopPopupButtons(ait itemShop) {
        boolean charmShop = itemShop != null && itemShop.a != null && itemShop.a.a != null
            && isCharmShopId(itemShop.a.a.a);
        if (charmShop) {
            return new atq.a[]{ atq.u.a(itemShop) };
        }
        return new atq.a[]{ atq.v.a(itemShop), atq.u.a(itemShop) };
    }

    /** Hooked from aqv$a$1.clicked(): mở PopupInfoItem không có "Mua nhiều" cho Shop Bùa. */
    public static void showShopItemPopup(aqv.a card) {
        if (card == null) return;
        ait itemShop = card.a();
        if (itemShop == null || itemShop.c == null) return;
        atq.a().a((Actor) card, itemShop.c, amc.ATQ_MODE_C, buildShopPopupButtons(itemShop));
    }

    public static String formatRemain(long remainMs) {
        if (remainMs <= 0L) return "0 phút";
        long totalMins = Math.max(1L, (remainMs + 59_999L) / 60_000L);
        long days = totalMins / 1440L;
        long hrs = (totalMins % 1440L) / 60L;
        long mins = totalMins % 60L;
        if (days > 0L) return days + " ngày " + hrs + " giờ";
        if (hrs > 0L) return hrs + " giờ " + mins + " phút";
        return mins + " phút";
    }

    public static void appendCharmTooltipLine(agh item, StringBuilder sb) {
        if (!isCharmItem(item) || sb == null) return;
        long now = System.currentTimeMillis();
        if (item.g > now) {
            if (sb.length() > 0 && sb.charAt(sb.length() - 1) != '\n') {
                sb.append('\n');
            }
            sb.append(ACTIVE_PREFIX).append(formatRemain(item.g - now)).append(UiPalette.RESET_SCALE_TAG);
            return;
        }
        int expIdx = sb.indexOf(EXPIRE_LINE_PREFIX);
        if (expIdx >= 0) {
            int lineEnd = sb.indexOf("\n", expIdx + 1);
            if (lineEnd < 0) lineEnd = sb.length();
            sb.delete(expIdx, lineEnd);
        }
        if (sb.length() > 0 && sb.charAt(sb.length() - 1) != '\n') {
            sb.append('\n');
        }
        sb.append(INACTIVE_LINE);
    }
}
