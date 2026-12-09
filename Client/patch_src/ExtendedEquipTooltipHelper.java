/**
 * Client-side equip tooltip notes & soul-forge filter helper (<= 150 lines):
 *  - Appends ice-blue "[#8CE6FF]Không bị lạnh ở Hành tinh Cold[reset]" on Cold-resist Cải trang (tier 2/3)
 *    & Áo khoác mùa đông (#432..#436).
 *  - Appends "[#8CE6FF]Bay không tốn KI[reset]" on Thú cưỡi / Ván bay (type == 17).
 *  - Syncs 1:1 with Server ExtendedEquipManager & TrainingArmorManager IDs.
 */
public final class ExtendedEquipTooltipHelper {
    private static final String COLD_RESIST_LINE = "\n[#8CE6FF]Không bị lạnh ở Hành tinh Cold[reset]";
    private static final String FREE_FLIGHT_LINE = "\n[#8CE6FF]Bay không tốn KI[reset]";

    private ExtendedEquipTooltipHelper() {}

    public static boolean isWinterCoatId(int tplId) {
        return tplId >= 432 && tplId <= 436;
    }

    public static boolean isTrainingArmorId(int tplId) {
        return tplId == 219 || tplId == 220 || tplId == 221 || tplId == 449 || tplId == 450;
    }

    public static boolean isColdResistCostumeId(int tplId) {
        switch (tplId) {
            // Bậc 2: Chiến binh / Boss Trung
            case 152: case 153: case 154:
            case 208: case 209: case 210: case 211: case 212: case 216:
            case 253: case 263: case 280:
            case 381: case 386: case 387: case 426: case 431:
            case 468: case 469: case 470: case 471: case 472: case 473: case 474:
            case 477: case 483: case 484:
            // Bậc 3A: Huyền thoại
            case 404: case 405: case 406: case 407: case 408:
            case 264: case 281: case 475: case 155: case 310: case 311:
            case 478: case 479:
            // Bậc 3B: Thần / Tối thượng
            case 303: case 156: case 312: case 411: case 329: case 380: case 409:
            case 485: case 486: case 487: case 304:
            case 455: case 456: case 465: case 466: case 467: case 476:
            case 480: case 481: case 482:
                return true;
            default:
                return false;
        }
    }

    public static boolean isColdResistEquip(agh item) {
        if (item == null || item.c == null) return false;
        int type = item.c.b;
        int tplId = item.c.a;
        return (type == 6 && isColdResistCostumeId(tplId))
            || (type == 27 && isWinterCoatId(tplId));
    }

    public static boolean isFreeFlightMount(agh item) {
        return item != null && item.c != null && item.c.b == 17;
    }

    public static void appendEquipNotes(agh item, StringBuilder sb) {
        if (item == null || item.c == null || sb == null) return;
        if (isColdResistEquip(item)) {
            sb.append(COLD_RESIST_LINE);
        }
        if (isFreeFlightMount(item)) {
            sb.append(FREE_FLIGHT_LINE);
        }
    }

    /** Called from patched atq.a(agh) before cf.setText(...); uses TypingLabel 26pt outlined aeh.g font. */
    public static String buildTooltipBody(agh item, StringBuilder sb) {
        if (sb == null) return "\n";
        appendEquipNotes(item, sb);
        sb.append('\n');
        return sb.toString();
    }
}
