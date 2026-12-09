/**
 * Client-side equip tooltip notes & soul-forge filter helper (<= 150 lines):
 *  - Appends ice-blue "[#8CE6FF]Không bị lạnh ở Hành tinh Cold[reset]" on Cold-resist Cải trang (tier 2/3)
 *    & Áo khoác mùa đông (#432..#436).
 *  - Appends "[#8CE6FF]Bay không tốn KI[reset]" on Thú cưỡi / Ván bay (type == 17).
 *  - Syncs 1:1 with Server ExtendedEquipManager & TrainingArmorManager IDs.
 */
public final class ExtendedEquipTooltipHelper {
    private static final int OPT_QUALITY = 124;
    private static final String QUALITY_MARKER_PREFIX = "__TLR_Q__";
    private static final String COLD_RESIST_LINE = "\n[#8CE6FF]Không bị lạnh ở Hành tinh Cold[reset]";
    private static final String FREE_FLIGHT_LINE = "\n[#8CE6FF]Bay không tốn KI[reset]";
    private static final String LOCKED_TRADE_LINE = "\n[#FF8066]Không thể giao dịch[reset]";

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

    private static int resolveQualityTier(agh item) {
        if (item == null || item.d == null) return 0;
        for (int i = 0; i < item.d.size; i++) {
            agi op = item.d.get(i);
            if (op != null && op.a != null && op.a.a == OPT_QUALITY) {
                return op.b;
            }
        }
        return 0;
    }

    private static void stripHiddenQualityMarkers(StringBuilder sb) {
        int idx;
        while ((idx = sb.indexOf(QUALITY_MARKER_PREFIX)) >= 0) {
            int start = idx;
            boolean hadLeadingNl = false;
            if (start > 0 && sb.charAt(start - 1) == '\n') {
                start--;
                hadLeadingNl = true;
            }
            int end = idx + QUALITY_MARKER_PREFIX.length();
            while (end < sb.length()) {
                char ch = sb.charAt(end);
                if (ch == '\n' || ch == '\r') break;
                end++;
            }
            if (!hadLeadingNl && end < sb.length() && sb.charAt(end) == '\n') {
                end++;
            }
            sb.delete(start, end);
        }
    }

    /** Called from patched atq.a(agh) before ce.setText(...); tints base item name for Green/Red drop quality. */
    public static String buildTooltipTitle(agh item, String rawTitle) {
        if (rawTitle == null) return "";
        int quality = resolveQualityTier(item);
        if (quality != 1 && quality != 2) {
            return rawTitle;
        }
        String colorTag = (quality == 2) ? "[#FF4D4D]" : "[#4DFF88]";
        int upIdx = rawTitle.indexOf(" [purple][[+");
        if (upIdx >= 0) {
            return colorTag + rawTitle.substring(0, upIdx) + "[reset]" + rawTitle.substring(upIdx);
        }
        return colorTag + rawTitle + "[reset]";
    }

    private static void normalizeNewlines(StringBuilder sb) {
        for (int i = sb.length() - 1; i >= 0; i--) {
            if (sb.charAt(i) == '\r') {
                if (i + 1 < sb.length() && sb.charAt(i + 1) == '\n') sb.deleteCharAt(i);
                else sb.setCharAt(i, '\n');
            }
        }
    }

    private static void separateDescSection(agh item, StringBuilder sb) {
        if (item == null || item.c == null || item.c.e == null || item.c.e.trim().isEmpty()) return;
        String desc = item.c.e.replace("\r\n", "\n").replace('\r', '\n');
        int end = desc.length();
        while (end > 0 && desc.charAt(end - 1) == '\n') end--;
        if (end <= 0 || sb.length() <= end + 1) return;
        for (int i = 0; i < end; i++) {
            if (sb.charAt(i) != desc.charAt(i)) return;
        }
        if (sb.charAt(end) == '\n' && sb.charAt(end + 1) != '\n') sb.insert(end, '\n');
    }

    /** Called from patched atq.a(agh) before cf.setText(...); uses TypingLabel 26pt outlined aeh.g font. */
    public static String buildTooltipBody(agh item, StringBuilder sb) {
        if (sb == null) return "\n";
        normalizeNewlines(sb);
        stripHiddenQualityMarkers(sb);
        separateDescSection(item, sb);
        boolean hasNotes = isColdResistEquip(item) || isFreeFlightMount(item) || (item != null && item.h);
        if (hasNotes) {
            int len = sb.length();
            if (len > 0) {
                if (sb.charAt(len - 1) != '\n') sb.append('\n');
                else if (len >= 2 && sb.charAt(len - 2) == '\n') sb.deleteCharAt(len - 1);
            }
            appendEquipNotes(item, sb);
            if (item != null && item.h) sb.append(LOCKED_TRADE_LINE);
        }
        sb.append('\n');
        return sb.toString();
    }
}
