package tlr.server;

/**
 * Hệ thống Bộ Cờ Ngọc Rồng (9 lựa chọn chuẩn NRO gốc: Tắt cờ, Cờ Đen & 7 Cờ màu).
 * Giữ tương thích ngược 100% với PK_DUEL_INTERNAL (1), PK_BLACK_STAR_INTERNAL (2) và Boss active (3).
 */
public final class NroPkFlagHelper {
    public static final byte FLAG_OFF = 0;
    public static final byte PK_DUEL_INTERNAL = 1;
    public static final byte PK_BLACK_STAR_INTERNAL = 2;
    public static final byte FLAG_BLACK = 3;
    public static final byte FLAG_BLUE = 4;
    public static final byte FLAG_RED = 5;
    public static final byte FLAG_PURPLE = 6;
    public static final byte FLAG_YELLOW = 7;
    public static final byte FLAG_GREEN = 8;
    public static final byte FLAG_PINK = 9;
    public static final byte FLAG_ORANGE = 10;

    private NroPkFlagHelper() {}

    public static boolean isSelectableFlag(int pk) {
        return pk == FLAG_OFF || pk == FLAG_BLACK || (pk >= FLAG_BLUE && pk <= FLAG_ORANGE);
    }

    public static boolean isColorFlag(int pk) {
        return pk >= FLAG_BLUE && pk <= FLAG_ORANGE;
    }

    public static boolean isActivePkFlag(int pk) {
        return pk == FLAG_BLACK || (pk >= FLAG_BLUE && pk <= FLAG_ORANGE);
    }

    public static String flagName(int pk) {
        switch (pk) {
            case FLAG_OFF: return "Tắt cờ";
            case FLAG_BLACK: return "Cờ Đen";
            case FLAG_BLUE: return "Cờ Xanh dương";
            case FLAG_RED: return "Cờ Đỏ";
            case FLAG_PURPLE: return "Cờ Tím";
            case FLAG_YELLOW: return "Cờ Vàng";
            case FLAG_GREEN: return "Cờ Xanh lá";
            case FLAG_PINK: return "Cờ Hồng";
            case FLAG_ORANGE: return "Cờ Cam";
            default: return "Tắt cờ";
        }
    }

    public static boolean canFlagsAttack(int mapId, byte pkA, byte pkB) {
        if (WorldRegions.isBlackStarMap(mapId)) {
            return true;
        }
        if (pkA == FLAG_OFF || pkB == FLAG_OFF) {
            return false;
        }
        if (pkA == FLAG_BLACK || pkB == FLAG_BLACK) {
            return true;
        }
        if (isColorFlag(pkA) && isColorFlag(pkB)) {
            return pkA != pkB;
        }
        return false;
    }
}
