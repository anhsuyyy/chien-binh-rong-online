package tlr.server;

/**
 * Cấu hình Biểu tượng Bang 3 Bậc (chỉ quyết định sức mạnh 5 Kỹ năng Bang, không tự cộng stat lẻ),
 * bảng 5 Kỹ năng Bang mở tuần tự bằng Cờ lệnh bang (#247), sức chứa (10..15) & mốc EXP Bang (Lv.1..10).
 */
public final class ClanIconSkillConfig {
    public static final int SKILL_COUNT = 5;
    public static final int MAX_CLAN_LEVEL = 10;

    // 7 Biểu tượng Bang chuẩn:
    //  Bậc 1 (100 Ngọc): id=1 (#302 Mầm xanh), id=6 (#314 Cỏ 4 lá)
    //  Bậc 2 (300 Ngọc): id=5 (#301 Oozaru), id=3 (#299 Hirudegarn)
    //  Bậc 3 (800 Ngọc): id=2 (#298 Porunga), id=4 (#300 Cell Max), id=7 (#313 BA)
    public static final int[] LOGO_SHOP_TEMPLATE_IDS = { 302, 314, 301, 299, 298, 300, 313 };
    public static final int[] LOGO_SHOP_GEM_PRICES   = { 100, 100, 300, 300, 800, 800, 800 };

    public static final int[] SKILL_REQ_CLAN_LV = { 1, 3, 5, 7, 10 };
    public static final int[] SKILL_REQ_FLAGS   = { 1, 5, 10, 15, 30 };

    public static final String[] SKILL_NAMES = {
        "TNSM & Vàng",
        "HP & KI tối đa",
        "Sức đánh",
        "Chí mạng",
        "Né đòn"
    };

    // [slot 0..4][tier 0..3] (tier 0 = chưa mở; tier 1..3 = Bậc Biểu tượng 1..3)
    public static final int[][] SKILL_VALUES_BY_TIER = {
        { 0,  5, 10, 15 }, // Ô 1: TNSM & Vàng
        { 0, 10, 15, 25 }, // Ô 2: HP & KI tối đa
        { 0,  5, 10, 15 }, // Ô 3: Sức đánh
        { 0,  2,  4,  6 }, // Ô 4: Chí mạng
        { 0,  3,  6, 10 }  // Ô 5: Né đòn
    };

    // Mốc EXP Bang (contributionPoints) từ Lv.1 -> Lv.10
    public static final long[] LEVEL_EXP_THRESHOLDS = {
        0L, 0L, 500_000L, 2_000_000L, 6_000_000L, 15_000_000L,
        35_000_000L, 80_000_000L, 180_000_000L, 400_000_000L, 1_000_000_000L
    };

    private ClanIconSkillConfig() {}

    public static int clampTier(int tier) {
        return Math.max(1, Math.min(3, tier));
    }

    public static int getIconTier(int iconId) {
        switch (iconId) {
            case 2: // #298 Porunga
            case 4: // #300 Cell Max
            case 7: // #313 BA
                return 3;
            case 3: // #299 Hirudegarn
            case 5: // #301 Oozaru
                return 2;
            case 1: // #302 Mầm xanh
            case 6: // #314 Cỏ 4 lá
            default:
                return 1;
        }
    }

    public static int getIconGemPrice(int iconId) {
        int tier = getIconTier(iconId);
        if (tier == 3) return 800;
        if (tier == 2) return 300;
        return 100;
    }

    public static String getIconTierName(int tier) {
        return "Bậc " + clampTier(tier);
    }

    public static int logoIdFromItemTemplate(int tplId) {
        switch (tplId) {
            case 302: return 1; // Mầm xanh
            case 298: return 2; // Porunga
            case 299: return 3; // Hirudegarn
            case 300: return 4; // Cell Max
            case 301: return 5; // Oozaru
            case 314: return 6; // Cỏ 4 lá
            case 313: return 7; // BA
            default: return -1;
        }
    }

    public static int templateIdFromLogoId(int logoId) {
        switch (logoId) {
            case 1: return 302;
            case 2: return 298;
            case 3: return 299;
            case 4: return 300;
            case 5: return 301;
            case 6: return 314;
            case 7: return 313;
            default: return -1;
        }
    }

    public static int getMaxMembers(int clanLevel) {
        int lv = Math.max(1, Math.min(MAX_CLAN_LEVEL, clanLevel));
        return 10 + lv / 2;
    }

    public static int getSkillValue(int slotIdx, int iconTier) {
        if (slotIdx < 0 || slotIdx >= SKILL_COUNT) return 0;
        return SKILL_VALUES_BY_TIER[slotIdx][clampTier(iconTier)];
    }
}
