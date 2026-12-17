/**
 * Client-side equip tooltip notes & color/scale formatting helper:
 *  - Uses UiPalette tags (#FFE040 gold, #FFFFFF white, #7CFF5B green, #7AE8FF ice, #FF6B5B red).
 *  - Tints drop quality names (#FFE040 rare/yellow, #FF5555 mythic/red) and +N enhance (#D68FFF).
 *  - Wraps item description in [#FFFFFF]...[reset] and highlights stat bonus numbers in [#FFE040] (uniform 27pt in atq.cf; never [%90]).
 */
public final class ExtendedEquipTooltipHelper {
    private static final int OPT_QUALITY = 124;
    private static final int OPT_PET_GEAR_TIER = 125;
    private static final int OPT_PET_GEAR_REQ_LV = 126;
    private static final int OPT_QUALITY_PCT = 127;
    private static final String QUALITY_MARKER_PREFIX = "__TLR_Q__";
    private static final String QUALITY_PCT_PREFIX = "Hệ số phẩm chất gốc:";
    private static final String COLD_RESIST_LINE =
        "\n" + UiPalette.DESC_SCALE_TAG + UiPalette.TAG_ICE + "Không bị lạnh ở Hành tinh Cold" + UiPalette.RESET_SCALE_TAG;
    private static final String FREE_FLIGHT_LINE =
        "\n" + UiPalette.DESC_SCALE_TAG + UiPalette.TAG_ICE + "Bay không tốn KI" + UiPalette.RESET_SCALE_TAG;
    private static final String LOCKED_TRADE_LINE =
        "\n" + UiPalette.DESC_SCALE_TAG + UiPalette.TAG_RED + "Không thể giao dịch" + UiPalette.RESET_SCALE_TAG;
    private static final String CONSIGNMENT_SKIN_ONLY_LINE =
        "\n" + UiPalette.DESC_SCALE_TAG + UiPalette.TAG_ICE + "Không thể GD trực tiếp (Ký gửi Ngọc tại Siêu Thị)" + UiPalette.RESET_SCALE_TAG;

    private static boolean isSkinConsignmentOnly(agh item) {
        return item != null && item.h && item.c != null && (item.c.b == 5 || item.c.b == 6 || item.c.b == 17) && item.g <= 0L;
    }

    private ExtendedEquipTooltipHelper() {}

    public static boolean isWinterCoatId(int tplId) {
        return tplId >= 432 && tplId <= 436;
    }

    public static boolean isTrainingArmorId(int tplId) {
        return tplId == 219 || tplId == 220 || tplId == 221 || tplId == 449 || tplId == 450;
    }

    public static boolean isColdResistCostumeId(int tplId) {
        switch (tplId) {
            // Bậc 2: Chiến binh / Boss Trung (200 Ngọc, +22% — 30 cải trang)
            case 152: case 153: case 154:
            case 208: case 209: case 210: case 211: case 212:
            case 253: case 263: case 280:
            case 381: case 386: case 387: case 426: case 431:
            case 465: case 467: case 468: case 469: case 470:
            case 471: case 472: case 473: case 475: case 487: case 488: case 494: case 496: case 497:
            // Bậc 3A: Huyền thoại (400 Ngọc, +28% — 17 cải trang)
            case 264: case 281: case 310: case 311:
            case 404: case 405: case 406: case 407: case 408:
            case 474: case 476: case 477: case 492: case 495: case 498: case 499: case 501:
            // Bậc 3B: Thần / Tối thượng (450-500 Ngọc, +30% — 21 cải trang)
            case 312: case 329: case 380: case 409: case 411:
            case 466: case 478: case 479: case 480: case 481:
            case 482: case 483: case 484: case 485: case 486: case 489: case 493:
            case 500: case 502: case 503: case 504:
                return true;
            default:
                return false;
        }
    }

    private static boolean containsItemRef(com.badlogic.gdx.utils.Array<agh> arr, agh item) {
        if (arr == null) return false;
        for (int i = 0; i < arr.size; i++) {
            if (arr.get(i) == item) return true;
        }
        return false;
    }

    private static boolean isEmbeddedCostumePreview(agh item) {
        if (item == null) return false;
        return (afz.at != null && containsItemRef(afz.at.c, item))
            || (afz.au != null && containsItemRef(afz.au.c, item));
    }

    public static boolean isColdResistEquip(agh item) {
        if (item == null || item.c == null || isEmbeddedCostumePreview(item)) return false;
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
        CharmShopClientHelper.appendCharmTooltipLine(item, sb);
    }

    private static int resolveOptParam(agh item, int optId, int fallback) {
        if (item == null || item.d == null) return fallback;
        for (int i = 0; i < item.d.size; i++) {
            agi op = item.d.get(i);
            if (op != null && op.a != null && op.a.a == optId) {
                return op.b;
            }
        }
        return fallback;
    }

    private static int resolveQualityTier(agh item) {
        return resolveOptParam(item, OPT_QUALITY, 0);
    }

    private static int resolveOwnPetLevel() {
        if (afz.d != null && afz.d.f < 0 && afz.d.t > 0) {
            return afz.d.t;
        }
        abh petActor = abh.ab();
        if (petActor != null && petActor.a < 0 && petActor.t != null && petActor.t.g > 0) {
            return petActor.t.g;
        }
        return 0;
    }

    private static void stripLinesContaining(StringBuilder sb, int minIdx, String needle) {
        int from = Math.max(0, minIdx);
        int idx;
        while ((idx = sb.indexOf(needle, from)) >= 0) {
            int lineStart = idx;
            while (lineStart > from && sb.charAt(lineStart - 1) != '\n') {
                lineStart--;
            }
            int deleteStart = lineStart;
            boolean hadLeadingNl = false;
            if (deleteStart > 0 && sb.charAt(deleteStart - 1) == '\n') {
                deleteStart--;
                hadLeadingNl = true;
            }
            int end = idx + needle.length();
            while (end < sb.length() && sb.charAt(end) != '\n' && sb.charAt(end) != '\r') {
                end++;
            }
            if (!hadLeadingNl && end < sb.length() && sb.charAt(end) == '\n') {
                end++;
            }
            sb.delete(deleteStart, end);
        }
    }

    private static void replaceLineContaining(StringBuilder sb, int minIdx, String needle, String replacement) {
        int from = Math.max(0, minIdx);
        int idx = sb.indexOf(needle, from);
        if (idx < 0) return;
        int lineStart = idx;
        while (lineStart > from && sb.charAt(lineStart - 1) != '\n') {
            lineStart--;
        }
        int lineEnd = idx + needle.length();
        while (lineEnd < sb.length() && sb.charAt(lineEnd) != '\n' && sb.charAt(lineEnd) != '\r') {
            lineEnd++;
        }
        sb.replace(lineStart, lineEnd, replacement);
    }

    private static void formatPetGearOptions(agh item, StringBuilder sb, int bodyOffset) {
        int petTier = resolveOptParam(item, OPT_PET_GEAR_TIER, -1);
        int petReqLv = resolveOptParam(item, OPT_PET_GEAR_REQ_LV, -1);
        boolean isPetGearTemplate = item != null && item.c != null
            && item.c.b >= 1 && item.c.b <= 4 && item.c.c >= 6 && item.c.c <= 11;
        if (petReqLv > 0 || isPetGearTemplate) {
            stripLinesContaining(sb, bodyOffset, "Cấp độ yêu cầu:");
            stripLinesContaining(sb, bodyOffset, "Yêu cầu cấp độ:");
        }
        if (petTier >= 0) {
            String tierText = UiPalette.TAG_WHITE + "Bậc trang bị Đệ tử: " + UiPalette.TAG_GOLD + petTier + "/5"
                + (petTier >= 5 ? (" " + UiPalette.TAG_GREEN + "(Tối đa)") : "") + "[reset]";
            replaceLineContaining(sb, bodyOffset, "Bậc trang bị Đệ tử:", tierText);
        }
        if (petReqLv > 0) {
            boolean met = resolveOwnPetLevel() >= petReqLv;
            String reqText = met
                ? (UiPalette.TAG_WHITE + "Yêu cầu Đệ tử: " + UiPalette.TAG_GOLD + "Lv." + petReqLv + "[reset]")
                : (UiPalette.TAG_RED + "Yêu cầu Đệ tử: Lv." + petReqLv + "[reset]");
            replaceLineContaining(sb, bodyOffset, "Yêu cầu Đệ tử:", reqText);
        }
    }

    /** Called from patched atq.a(agh) before ce.setText(...); tints drop quality & +N enhance. */
    public static String buildTooltipTitle(agh item, String rawTitle) {
        if (rawTitle == null) return "";
        String baseTitle = rawTitle.replace(" [purple][[+", " " + UiPalette.TAG_ENHANCE_PURPLE + "[[+");
        int quality = resolveQualityTier(item);
        if (quality != 1 && quality != 2) {
            return baseTitle;
        }
        String colorTag = (quality == 2) ? UiPalette.TAG_QUAL_MYTHIC : UiPalette.TAG_QUAL_RARE;
        int upIdx = baseTitle.indexOf(" " + UiPalette.TAG_ENHANCE_PURPLE + "[[+");
        if (upIdx >= 0) {
            return colorTag + baseTitle.substring(0, upIdx) + "[reset]" + baseTitle.substring(upIdx);
        }
        return colorTag + baseTitle + "[reset]";
    }

    private static void normalizeNewlines(StringBuilder sb) {
        for (int i = sb.length() - 1; i >= 0; i--) {
            if (sb.charAt(i) == '\r') {
                if (i + 1 < sb.length() && sb.charAt(i + 1) == '\n') sb.deleteCharAt(i);
                else sb.setCharAt(i, '\n');
            }
        }
    }

    private static boolean startsWithRange(StringBuilder sb, String prefix, int len) {
        for (int i = 0; i < len; i++) {
            if (sb.charAt(i) != prefix.charAt(i)) return false;
        }
        return true;
    }

    private static final String[] STAT_UNIT_PREFIXES = {
        "hp", "ki", "mp", "sức đánh", "tấn công", "chí mạng", "sát thương",
        "giáp", "né tránh", "chính xác", "thể lực", "tnsm", "tiềm năng",
        "vàng", "ngọc", "phút", "giây", "giờ", "ngày"
    };

    private static boolean isDigit(char ch) {
        return ch >= '0' && ch <= '9';
    }

    private static boolean isWordOrNumChar(char ch) {
        return isDigit(ch) || Character.isLetter(ch);
    }

    private static int scanNumberToken(String s, int start) {
        int n = s.length();
        int p = start;
        while (p < n) {
            char ch = s.charAt(p);
            if (isDigit(ch)) {
                p++;
            } else if ((ch == '.' || ch == ',') && p + 1 < n && isDigit(s.charAt(p + 1))) {
                p++;
            } else {
                break;
            }
        }
        if (p < n && s.charAt(p) == '%') p++;
        return p;
    }

    private static boolean startsWithStatUnit(String s, int pos) {
        int n = s.length();
        while (pos < n && s.charAt(pos) == ' ') pos++;
        if (pos >= n) return false;
        int remain = n - pos;
        for (int u = 0; u < STAT_UNIT_PREFIXES.length; u++) {
            String unit = STAT_UNIT_PREFIXES[u];
            int ulen = unit.length();
            if (remain < ulen) continue;
            if (!s.regionMatches(true, pos, unit, 0, ulen)) continue;
            int after = pos + ulen;
            if (after >= n || !Character.isLetter(s.charAt(after))) {
                return true;
            }
        }
        return false;
    }

    private static boolean isFollowedByRangeTilde(String s, int pos) {
        int n = s.length();
        int p = pos;
        while (p < n && s.charAt(p) == ' ') p++;
        if (p >= n || s.charAt(p) != '~') return false;
        p++;
        while (p < n && s.charAt(p) == ' ') p++;
        return p < n && isDigit(s.charAt(p));
    }

    /** Highlights stat bonus numbers (+5%, + 2.500 KI, 60%, 1.000 phút, 100 ~ 1.500) in Gold #FFE040 while keeping prose White. */
    static String highlightDescStatNumbers(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        String s = UiPalette.normalizeMarkupTags(raw);
        int n = s.length();
        StringBuilder out = new StringBuilder(n + 48);
        boolean afterRangeTilde = false;
        int i = 0;
        while (i < n) {
            char ch = s.charAt(i);
            if (ch == '[') {
                int close = s.indexOf(']', i + 1);
                if (close > i && close - i <= 24) {
                    out.append(s, i, close + 1);
                    i = close + 1;
                    continue;
                }
            }
            if ((ch == '+' || ch == '-') && (i == 0 || !isWordOrNumChar(s.charAt(i - 1)))) {
                int numStart = i + 1;
                if (numStart < n && s.charAt(numStart) == ' ') numStart++;
                if (numStart < n && isDigit(s.charAt(numStart))) {
                    int numEnd = scanNumberToken(s, numStart);
                    out.append(s, i, numStart);
                    out.append(UiPalette.TAG_GOLD).append(s, numStart, numEnd).append(UiPalette.TAG_WHITE);
                    afterRangeTilde = false;
                    i = numEnd;
                    continue;
                }
            }
            if (isDigit(ch) && (i == 0 || (!isWordOrNumChar(s.charAt(i - 1)) && s.charAt(i - 1) != '.' && s.charAt(i - 1) != ',' && s.charAt(i - 1) != '#'))) {
                int numEnd = scanNumberToken(s, i);
                boolean isPct = (numEnd > i && s.charAt(numEnd - 1) == '%');
                if (isPct || afterRangeTilde || isFollowedByRangeTilde(s, numEnd) || startsWithStatUnit(s, numEnd)) {
                    out.append(UiPalette.TAG_GOLD).append(s, i, numEnd).append(UiPalette.TAG_WHITE);
                } else {
                    out.append(s, i, numEnd);
                }
                afterRangeTilde = false;
                i = numEnd;
                continue;
            }
            if (ch == '~') {
                afterRangeTilde = true;
            } else if (ch != ' ') {
                afterRangeTilde = false;
            }
            out.append(ch);
            i++;
        }
        return out.toString();
    }

    private static int formatDescSection(agh item, StringBuilder sb) {
        if (item == null || item.c == null || item.c.e == null || item.c.e.trim().isEmpty()) return 0;
        String desc = item.c.e.replace("\r\n", "\n").replace('\r', '\n');
        int end = desc.length();
        while (end > 0 && desc.charAt(end - 1) == '\n') end--;
        if (end <= 0 || sb.length() < end || !startsWithRange(sb, desc, end)) return 0;
        if (sb.length() > end && sb.charAt(end) != '\n') return 0;
        String wrapped = UiPalette.wrapDesc(highlightDescStatNumbers(desc.substring(0, end)));
        sb.replace(0, end, wrapped);
        int bodyOffset = wrapped.length();
        if (bodyOffset + 1 < sb.length() && sb.charAt(bodyOffset) == '\n' && sb.charAt(bodyOffset + 1) != '\n') {
            sb.insert(bodyOffset, '\n');
            bodyOffset++;
        }
        return bodyOffset;
    }

    private static void replaceInRange(StringBuilder sb, int start, String target, String replacement) {
        int idx = start;
        while ((idx = sb.indexOf(target, idx)) >= 0) {
            sb.replace(idx, idx + target.length(), replacement);
            idx += replacement.length();
        }
    }

    private static void normalizeBodyTags(StringBuilder sb, int start) {
        replaceInRange(sb, start, "[#85ff4d]Cấp độ yêu cầu: ", UiPalette.TAG_WHITE + "Cấp độ yêu cầu: " + UiPalette.TAG_GOLD);
        replaceInRange(sb, start, "[red]Cấp độ yêu cầu: ", UiPalette.TAG_RED + "Cấp độ yêu cầu: ");
        replaceInRange(sb, start, "[red]Yêu cầu cấp độ: ", UiPalette.TAG_RED + "Yêu cầu cấp độ: ");
        replaceInRange(sb, start, "[#fff600]", UiPalette.TAG_GOLD);
        replaceInRange(sb, start, "[#FFF600]", UiPalette.TAG_GOLD);
        replaceInRange(sb, start, "[yellow]", UiPalette.TAG_GOLD);
        replaceInRange(sb, start, "[#ffffff]", UiPalette.TAG_WHITE);
        replaceInRange(sb, start, "[#85ff4d]", UiPalette.TAG_GREEN);
        replaceInRange(sb, start, "[red]", UiPalette.TAG_RED);
    }

    /** Called from patched atq.a(agh) before cf.setText(...); uses TypingLabel 27pt outlined aeh.g font. */
    public static String buildTooltipBody(agh item, StringBuilder sb) {
        if (sb == null) return "\n";
        normalizeNewlines(sb);
        int bodyOffset = formatDescSection(item, sb);
        stripLinesContaining(sb, bodyOffset, QUALITY_MARKER_PREFIX);
        stripLinesContaining(sb, bodyOffset, QUALITY_PCT_PREFIX);
        formatPetGearOptions(item, sb, bodyOffset);
        normalizeBodyTags(sb, bodyOffset);
        boolean hasNotes = isColdResistEquip(item) || isFreeFlightMount(item)
            || CharmShopClientHelper.isCharmItem(item) || (item != null && item.h);
        if (hasNotes) {
            int len = sb.length();
            if (len > 0) {
                if (sb.charAt(len - 1) != '\n') sb.append('\n');
                else if (len >= 2 && sb.charAt(len - 2) == '\n') sb.deleteCharAt(len - 1);
            }
            appendEquipNotes(item, sb);
            if (item != null && item.h) sb.append(isSkinConsignmentOnly(item) ? CONSIGNMENT_SKIN_ONLY_LINE : LOCKED_TRADE_LINE);
        }
        sb.append('\n');
        return sb.toString();
    }
}
