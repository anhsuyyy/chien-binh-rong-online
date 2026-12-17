/**
 * Zero-GC Client helper for NRO 9-flag PK system (Off, Black flag, and 7 Color flags).
 */
public final class NroPkFlagHelper {
    public static final int FLAG_OFF = 0;
    public static final int PK_DUEL_INTERNAL = 1;
    public static final int PK_BLACK_STAR_INTERNAL = 2;
    public static final int FLAG_BLACK = 3;
    public static final int FLAG_BLUE = 4;
    public static final int FLAG_RED = 5;
    public static final int FLAG_PURPLE = 6;
    public static final int FLAG_YELLOW = 7;
    public static final int FLAG_GREEN = 8;
    public static final int FLAG_PINK = 9;
    public static final int FLAG_ORANGE = 10;

    public static final int[] SELECTABLE_FLAGS = {
        FLAG_OFF, FLAG_BLUE, FLAG_RED,
        FLAG_PURPLE, FLAG_YELLOW, FLAG_GREEN,
        FLAG_PINK, FLAG_ORANGE, FLAG_BLACK
    };

    private static final acx[] FLAG_ICONS = new acx[9];

    private NroPkFlagHelper() {}

    public static int iconIdForPkType(int pk) {
        switch (pk) {
            case FLAG_OFF:
            case PK_DUEL_INTERNAL:
                return 750060;
            case PK_BLACK_STAR_INTERNAL:
            case FLAG_BLACK:
                return 750061;
            case FLAG_BLUE:
                return 750062;
            case FLAG_RED:
                return 750063;
            case FLAG_PURPLE:
                return 750064;
            case FLAG_YELLOW:
                return 750065;
            case FLAG_GREEN:
                return 750066;
            case FLAG_PINK:
                return 750067;
            case FLAG_ORANGE:
                return 750068;
            default:
                return 750060;
        }
    }

    public static int overheadIconId(int pk) {
        switch (pk) {
            case PK_BLACK_STAR_INTERNAL:
            case FLAG_BLACK:
                return 750061;
            case FLAG_BLUE:
                return 750062;
            case FLAG_RED:
                return 750063;
            case FLAG_PURPLE:
                return 750064;
            case FLAG_YELLOW:
                return 750065;
            case FLAG_GREEN:
                return 750066;
            case FLAG_PINK:
                return 750067;
            case FLAG_ORANGE:
                return 750068;
            default:
                return 0;
        }
    }

    public static acx getIconById(int iconId) {
        int idx = iconId - 750060;
        if (idx < 0 || idx >= FLAG_ICONS.length) {
            return acx.a(iconId);
        }
        acx cached = FLAG_ICONS[idx];
        if (cached == null) {
            cached = acx.a(iconId);
            FLAG_ICONS[idx] = cached;
        }
        return cached;
    }

    private static aar currentMap() {
        ajx screen = (xk.a != null) ? xk.a.a() : null;
        return (screen != null) ? screen.h() : null;
    }

    public static boolean isPkSafeMap(int mapId) {
        return mapId == 1 || mapId == 3 || mapId == 6 || mapId == 8 || mapId == 11 || mapId == 13 || mapId == 79;
    }

    public static boolean isInBlackStarMap() {
        aar map = currentMap();
        if (map == null) {
            return false;
        }
        if (map.j >= 111 && map.j <= 117) {
            return true;
        }
        return map.j != 28 && map.k != null && map.k.startsWith("Hành tinh Sao Đen");
    }

    public static boolean canAttackPlayer(abh me, abh other) {
        if (me == null || other == null || me.t == null || me.t.d == null || other.t == null || other.t.d == null) {
            return false;
        }
        if (other.a >= 100_000) {
            return other.t.d.f == FLAG_BLACK;
        }
        if (me.t.d.f == PK_DUEL_INTERNAL && other.t.d.f == PK_DUEL_INTERNAL
                && afz.bc != null && afz.bc.c == other.a) {
            return true;
        }
        aar map = currentMap();
        if (map != null && isPkSafeMap(map.j)) {
            return false;
        }
        if (abn.isSameClanPlayer(other)) {
            return false;
        }
        if (other.an || other.ao) {
            return true;
        }
        if (isInBlackStarMap()) {
            return true;
        }
        int a = me.t.d.f;
        int b = other.t.d.f;
        if (a == FLAG_OFF || b == FLAG_OFF || a == PK_DUEL_INTERNAL || b == PK_DUEL_INTERNAL) {
            return false;
        }
        if (a == FLAG_BLACK || b == FLAG_BLACK) {
            return true;
        }
        if (a >= FLAG_BLUE && a <= FLAG_ORANGE && b >= FLAG_BLUE && b <= FLAG_ORANGE) {
            return a != b;
        }
        return false;
    }
}
