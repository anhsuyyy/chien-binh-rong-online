package tlr.server;

/**
 * Chính sách khóa giao dịch vật phẩm (Trade-Lock Policy, <= 160 dòng):
 *  - Trả true -> khóa giao dịch (gửi locked=true qua PacketWriter.writeItem, hiện icon ổ khóa 11561).
 *  - Trả false -> giao dịch tự do (4 món chính kể cả đã đập/khảm/ép sao, đá, linh hồn, ngọc rồng thường, tiện ích).
 */
public final class ItemTradePolicy {
    private ItemTradePolicy() {}

    public static boolean isNonTradable(PlayerAccount.ItemInst item) {
        return item != null && (item.locked || isNonTradable(item.templateId));
    }

    public static boolean isNonTradable(int templateId) {
        if (templateId <= 0) return false;
        // Ngoại lệ giao dịch tự do nằm trong các nhóm bị khóa theo type
        if (templateId == ForgeConfig.ITEM_REMOVE_CHARM
                || templateId == 175
                || templateId == ClanManager.ITEM_CLAN_FLAG
                || templateId == MysteryCapsuleManager.ITEM_CAPSULE_DETECTOR
                || templateId == MysteryCapsuleManager.ITEM_MYSTERY_CAPSULE
                || templateId == PetCardService.ITEM_MASTER_POT_BOOK
                || templateId == PetCardService.ITEM_PET_POT_BOOK) {
            return false; // #448 Bùa gỡ đá khảm, #175 Thỏi vàng, #247 Cờ lệnh bang, #316, #505, #207 & #428 Sách Tiềm Năng
        }
        if (isExplicitNonTradableId(templateId)) {
            return true;
        }
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(templateId);
        if (tpl == null) return false;
        switch (tpl.type) {
            case 5:  // Phụ kiện (#248, #249, #274, #309)
            case 6:  // Cải trang
            case 17: // Thú cưỡi / Ván bay
            case 27: // Giáp luyện tập & Áo khoác mùa đông
            case 75: // Vật phẩm nhiệm vụ / sự kiện (trừ #448 đã lọc trên)
            case 15: // Rương quà, hộp SK, Đệ tử, Capsule đặc biệt (trừ #175 đã lọc trên)
            case 23: // Huy hiệu VIP (#241)
            case 24: // Túi đậu thần (#244)
            case 25: // Mở rộng hành trang (#243)
            case 26: // Vé doanh trại (#250)
            case 28: // Vé tẩy điểm (#235)
            case 34: // Linh hồn cải trang (#176, #458)
            case 36: // Pet bay
            case 37: // Đeo lưng
            case 38: // Vé chiến trường (#275)
            case 39: // Ngọc rồng Sao đen (#289..#295)
            case 40: // Biểu tượng bang hội
            case 42: // Thẻ Đệ tử
            case 44: // Bông tai Potara (#374)
            case 45: // Thú cưng
            case 46: // Danh hiệu
            case 47: // Ngọc rồng Namếc (#388..#394)
            case 48: // Hồn ma Gotenks (#412)
            case 49: // Loại mở sau
                return true;
            default:
                return false;
        }
    }

    private static boolean isExplicitNonTradableId(int id) {
        if ((id >= 289 && id <= 295) || (id >= 388 && id <= 394) || (id >= 432 && id <= 436)
                || CharmShopManager.isCharmItemId(id) || PetCardService.isPetCardItem(id)) {
            return true;
        }
        switch (id) {
            case 192: // Chiến thuyền Tenis (Phi thuyền vĩnh viễn)
            case 235: // Vé tẩy điểm
            case 250: // Vé doanh trại
            case 275: // Vé chiến trường
            case 178: // Viên Capsule Độc nhãn
            case 315: // Viên Capsule Vampa
            case 378: // Viên Capsule Muscle
            case 241: // Huy hiệu Tinh Linh Rồng (VIP)
            case 243: // Mở rộng hành trang
            case 244: // Túi đậu thần
            case 273: // Bùa bảo vệ (type=19 ngoại lệ khóa)
            case 374: // Bông tai Potara
            case 219: case 220: case 221: case 449: case 450: // Giáp luyện tập
            case 248: case 249: case 274: case 309:           // Phụ kiện
            case 203: case 204: case 205: case 337: case 338: // Rương quà & Đệ tử
            case 162: case 177: case 180: case 181: case 279: case 372: // NV & Thẻ
                return true;
            default:
                return false;
        }
    }
}
