package tlr.server;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Hệ thống Đập đồ chuẩn GDD §2B (NPC Thầy Bói Baba #10):
 *  1. Cường hóa (+1 -> +7, cmd=46): hiện [+1]..[+7] cạnh tên vật phẩm (opt 40), +8%/cấp chỉ số gốc (+56% ở +7),
 *     dùng #102 Đá cực quang xanh + Vàng, từ +5..+7 hỗ trợ #239 Đá bảo vệ chống tụt cấp, không bao giờ nổ đồ.
 *  2. Linh Hồn Hóa (1 -> 5 sao, cmd=103): tối đa 5 sao, mỗi lần thành công +1 sao = +1 lỗ Linh Hồn Rồng (opt 3 = 1..5),
 *     chỉ dùng Vàng (500k -> 25M, 80% -> 5%), bỏ hoàn toàn ô Đá bảo thạch thừa, thất bại không nổ không tụt sao.
 *  3. Khảm 7 Linh Hồn Rồng (cmd=1): tỷ lệ 100%, cố định vĩnh viễn không tháo, mở theo số sao Linh Hồn Hóa (1..5 lỗ).
 *  4. Khảm & Tháo 5 Loại Đá Ngũ Sắc (cmd=11): 5 ô tích hợp riêng không cần đục lỗ, tối đa 1 viên/màu,
 *     tháo bằng #448 Bùa gỡ đá khảm (KHÔNG ghi đè làm sai lệch số sao của trang bị!).
 *  5. Ghép Đá Khảm (cmd=43, 3 viên cùng màu Lv.N + 500k Vàng -> 1 viên Lv.N+1, 100%)
 *     & Ghép Đá Cực Quang (cmd=68, 10 Mảnh #101 + 200k Vàng -> 1 Đá #102, 100%).
 */
public final class ForgeSystem {
    private ForgeSystem() {}

    public static final int NPC_BABA = 10;

    // 5 loại trang bị chuẩn được phép Đập đồ / Linh Hồn Hóa / Khảm Đá (GDD §2B)
    public static boolean isForgeableEquip(int templateId) {
        DataMain.ItemTemplateDef id = DataMain.ITEMS.get(templateId);
        if (id == null) return false;
        int t = id.type;
        return t == 1 || t == 2 || t == 3 || t == 4 || t == 27;
    }

    // --- Bảng Cường hóa (+1 -> +7) ---
    public static final int[] UPGRADE_GOLD      = { 0, 100_000, 300_000, 800_000, 2_000_000, 5_000_000, 12_000_000, 25_000_000 };
    public static final int[] UPGRADE_STONE_QTY = { 0, 1, 2, 3, 5, 8, 12, 18 };
    public static final int[] UPGRADE_RATE      = { 0, 90, 80, 65, 50, 35, 22, 12 }; // %

    // --- Bảng Linh Hồn Hóa (1 -> 5 sao / lỗ Linh Hồn) ---
    public static final int[] SOUL_SLOT_GOLD = { 0, 500_000, 1_500_000, 4_000_000, 10_000_000, 25_000_000 };
    public static final int[] SOUL_SLOT_RATE = { 0, 80, 50, 25, 10, 5 }; // %

    // --- Option IDs chuẩn khớp Client PopupInfoItem (atq.java) & version_item ---
    public static final int OPT_UPGRADE_LEVEL      = 40;  // Client atq.java case 40 -> hiện " [+1]".." [+7]" cạnh tên trang bị!
    public static final int OPT_LEGACY_UPGRADE_LV  = 2;   // ID cũ (di trú tự động sang opt 40)
    public static final int OPT_STAR_SLOTS         = 3;   // Số sao Linh Hồn Hóa: 1..5 sao (tối đa 5 sao, +1 sao/lần!)
    public static final int OPT_SOUL_SLOTS         = 101; // Linh Hồn Hóa: #/5 lỗ
    public static final int OPT_SOUL_USED          = 102; // Linh Hồn Rồng đã khảm: # viên (cố định)

    // --- 7 Linh Hồn Rồng (#103..#109) ---
    public static final int SOUL_EXP_GOLD = 103; // +5% TNSM & Vàng
    public static final int SOUL_HP       = 104; // +5% Max HP
    public static final int SOUL_KI       = 105; // +5% Max KI
    public static final int SOUL_LEECH    = 106; // +5% Hút HP & KI
    public static final int SOUL_DODGE    = 107; // +2% Né đòn
    public static final int SOUL_REFLECT  = 108; // +5% Phản sát thương
    public static final int SOUL_DMG      = 109; // +3% Sức đánh

    // --- Bùa & Đá cường hóa ---
    public static final int ITEM_AURORA_SHARD  = 101;
    public static final int ITEM_AURORA_STONE  = 102;
    public static final int ITEM_PROTECT_STONE = 239;
    public static final int ITEM_REMOVE_CHARM  = 448;

    // --- 5 Màu Đá chuẩn GDD §2B.4 (0=Đỏ, 1=Xanh dương, 2=Vàng, 3=Cam, 4=Xanh lá) ---
    public static int getStoneColor(int templateId) {
        if ((templateId >= 145 && templateId <= 151) || templateId == 368) return 0; // Đỏ (HP)
        if ((templateId >= 124 && templateId <= 130) || templateId == 366) return 1; // Xanh dương (KI)
        if ((templateId >= 131 && templateId <= 137) || templateId == 365) return 2; // Vàng (SD)
        if ((templateId >= 138 && templateId <= 144) || templateId == 371) return 3; // Cam (ST Chí mạng %)
        if ((templateId >= 117 && templateId <= 123) || templateId == 370) return 4; // Xanh lá (Chí mạng %)
        return -1;
    }

    public static int getStoneLevel(int templateId) {
        if (templateId >= 145 && templateId <= 151) return templateId - 144;
        if (templateId >= 124 && templateId <= 130) return templateId - 123;
        if (templateId >= 131 && templateId <= 137) return templateId - 130;
        if (templateId >= 138 && templateId <= 144) return templateId - 137;
        if (templateId >= 117 && templateId <= 123) return templateId - 116;
        if (templateId == 368 || templateId == 366 || templateId == 365 || templateId == 371 || templateId == 370) return 4;
        return 0;
    }

    public static boolean isValidSocketStone(int templateId) {
        return getStoneColor(templateId) >= 0 && getStoneLevel(templateId) > 0;
    }

    public static boolean isDeprecatedJunkForgeItem(int templateId) {
        // GDD §2B.6: Đá pha lê hồng (#110..116), Đá pha lê tím (#163..169), Bảo hiểm cũ (#214..215),
        // Mảnh luyện tập (#218), Bùa chuyển hóa (#278), Đá Titan/Lục bảo/Zircon (#364, #367, #369), Vé tẩy đá (#437), Đá linh hồn (#457)
        if (templateId >= 110 && templateId <= 116) return true;
        if (templateId >= 163 && templateId <= 169) return true;
        return templateId == 214 || templateId == 215 || templateId == 218 || templateId == 278
            || templateId == 364 || templateId == 367 || templateId == 369 || templateId == 437 || templateId == 457;
    }

    public static int convertDeprecatedForgeItemId(int templateId) {
        if (templateId >= 110 && templateId <= 116) return 145 + (templateId - 110); // Hồng -> Đỏ (HP) cùng cấp
        if (templateId >= 163 && templateId <= 169) return 124 + (templateId - 163); // Tím -> Xanh dương (KI) cùng cấp
        if (templateId == 214 || templateId == 215) return ITEM_PROTECT_STONE;       // Bảo hiểm cũ -> #239 Đá bảo vệ
        if (templateId == 218 || templateId == 457) return ITEM_AURORA_STONE;        // Mảnh luyện tập / Đá LH -> #102 Đá cực quang xanh
        if (templateId == 364) return 134; // Titan -> Đá vàng cấp 4
        if (templateId == 367) return 120; // Lục bảo -> Đá xanh lá cấp 4
        if (templateId == 369) return 141; // Zircon -> Đá cam cấp 4
        if (templateId == 437) return ITEM_REMOVE_CHARM; // Vé tẩy đá -> #448 Bùa gỡ đá khảm
        return templateId;
    }

    public static String getColorName(int color) {
        switch (color) {
            case 0: return "Đỏ (HP)";
            case 1: return "Xanh dương (KI)";
            case 2: return "Vàng (Sức đánh)";
            case 3: return "Cam (ST Chí mạng)";
            case 4: return "Xanh lá (Chí mạng)";
            default: return "Không rõ";
        }
    }

    public static int getOptParam(PlayerAccount.ItemInst item, int optId) {
        if (item == null || item.options == null) return 0;
        for (PlayerAccount.ItemOpt op : item.options) {
            if (op.id == optId) return op.param;
        }
        return 0;
    }

    public static void setOptParam(PlayerAccount.ItemInst item, int optId, int param) {
        if (item == null) return;
        if (param <= 0) {
            item.options.removeIf(o -> o.id == optId);
            return;
        }
        for (PlayerAccount.ItemOpt op : item.options) {
            if (op.id == optId) { op.param = param; return; }
        }
        item.options.add(new PlayerAccount.ItemOpt(optId, param));
    }

    public static void addOptParam(PlayerAccount.ItemInst item, int optId, int delta) {
        int cur = getOptParam(item, optId);
        int next = cur + delta;
        if (next <= 0) {
            item.options.removeIf(o -> o.id == optId);
        } else {
            setOptParam(item, optId, next);
        }
    }

    public static int getUpgradeLevel(PlayerAccount.ItemInst item) {
        if (item == null) return 0;
        int lv = getOptParam(item, OPT_UPGRADE_LEVEL);
        if (lv <= 0) lv = getOptParam(item, OPT_LEGACY_UPGRADE_LV);
        return Math.max(0, Math.min(7, lv));
    }

    public static int getSoulStarCount(PlayerAccount.ItemInst item) {
        if (item == null) return 0;
        int soulSlots = getOptParam(item, OPT_SOUL_SLOTS);
        int rawStars = getOptParam(item, OPT_STAR_SLOTS);
        int normalizedStars = rawStars > 5 ? (rawStars + 1) / 2 : rawStars;
        int socketedSouls = (item.socketSouls != null) ? item.socketSouls.size() : 0;
        int best = soulSlots > 0 ? soulSlots : normalizedStars;
        best = Math.max(best, socketedSouls);
        return Math.max(0, Math.min(5, best));
    }

    public static int countItem(PlayerAccount p, int templateId) {
        int sum = 0;
        for (PlayerAccount.ItemInst it : p.bagItems) {
            if (it != null && it.templateId == templateId) sum += Math.max(1, it.quantity);
        }
        return sum;
    }

    public static int findFirstBagIndex(PlayerAccount p, int templateId) {
        if (p == null || p.bagItems == null) return -1;
        for (int i = 0; i < p.bagItems.length; i++) {
            PlayerAccount.ItemInst it = p.bagItems[i];
            if (it != null && it.templateId == templateId && it.quantity > 0) return i;
        }
        return -1;
    }

    public static boolean consumeItem(PlayerAccount p, int templateId, int qty) {
        if (countItem(p, templateId) < qty) return false;
        int rem = qty;
        for (int i = 0; i < p.bagItems.length && rem > 0; i++) {
            PlayerAccount.ItemInst inst = p.bagItems[i];
            if (inst == null || inst.templateId != templateId) continue;
            if (inst.quantity <= rem) {
                rem -= inst.quantity;
                p.bagItems[i] = null;
            } else {
                inst.quantity -= rem;
                rem = 0;
            }
        }
        return true;
    }

    public static int[] getStoneStat(int color, int lv) {
        int idx = Math.max(1, Math.min(7, lv)) - 1;
        switch (color) {
            case 0: return new int[] { 11, new int[]{ 1500, 3500, 6500, 10000, 14000, 19000, 25000 }[idx] }; // +HP
            case 1: return new int[] { 12, new int[]{ 1500, 3500, 6500, 10000, 14000, 19000, 25000 }[idx] }; // +KI
            case 2: return new int[] { 13, new int[]{ 100, 250, 450, 700, 950, 1200, 1500 }[idx] };          // +Sức đánh
            case 3: return new int[] { 103 + idx, new int[]{ 5, 10, 15, 22, 30, 38, 45 }[idx] };             // +0.5%..+4.5% ST chí mạng (tenths)
            case 4: return new int[] { 110 + idx, new int[]{ 2, 4, 7, 10, 13, 16, 20 }[idx] };               // +0.2%..+2.0% Chí mạng (tenths)
            default: return null;
        }
    }

    private static boolean isForgedGeneratedOption(int optId) {
        if (optId == OPT_UPGRADE_LEVEL || optId == OPT_LEGACY_UPGRADE_LV || optId == OPT_STAR_SLOTS
                || optId == OPT_SOUL_SLOTS || optId == OPT_SOUL_USED) {
            return true;
        }
        if (optId >= 103 && optId <= 116) return true; // Stone Crit / CritDmg decimal options
        // 7 Dragon Soul % options on forgeable armor/gloves/pants/boots/training-armor
        return optId == 28 || optId == 41 || optId == 42 || optId == 89 || optId == 88 || optId == 23 || optId == 43;
    }

    /**
     * Chuẩn hóa toàn bộ option hiển thị trên trang bị từ trạng thái gốc + Cường hóa (+1..+7) + Sao Linh Hồn (1..5)
     * + socketSouls + socketStones:
     *  - Chuyển đổi mọi vật phẩm đá thừa (GDD §2B.6) sang đá chuẩn 5 màu.
     *  - Di trú cấp cường hóa cũ (opt 2) sang opt 40 để hiển thị [+1]..[+7] cạnh tên.
     *  - Giới hạn chuẩn tối đa 5 sao (1 sao = 1 lỗ Linh Hồn, tuyệt đối không nhân 2 thành 10 sao!).
     *  - Bảo toàn các dòng phụ đặc biệt trên trang bị (ví dụ opt 90..99 sát thương theo hệ nhân vật).
     *  - Hiển thị trực tiếp chỉ số gốc đã nhân (+8% x cấp cường hóa) + chỉ số đá khảm trên tooltip!
     */
    public static void repairLegacyForgedOptions(PlayerAccount.ItemInst eq) {
        if (eq == null) return;
        if (isDeprecatedJunkForgeItem(eq.templateId)) {
            eq.templateId = convertDeprecatedForgeItemId(eq.templateId);
        }
        if (!isForgeableEquip(eq.templateId)) return;

        // Sanitize socketed stones (keep max 1 per color, convert deprecated stone IDs if any)
        if (eq.socketStones != null && !eq.socketStones.isEmpty()) {
            List<PlayerAccount.ItemInst> cleanStones = new ArrayList<>();
            Set<Integer> seenColors = new HashSet<>();
            for (PlayerAccount.ItemInst st : eq.socketStones) {
                if (st == null) continue;
                int tid = convertDeprecatedForgeItemId(st.templateId);
                int c = getStoneColor(tid);
                int lv = getStoneLevel(tid);
                if (c >= 0 && lv > 0 && seenColors.add(c) && cleanStones.size() < 5) {
                    cleanStones.add(new PlayerAccount.ItemInst(tid, 1));
                }
            }
            eq.socketStones = cleanStones;
        }
        if (eq.socketSouls != null && !eq.socketSouls.isEmpty()) {
            List<PlayerAccount.ItemInst> cleanSouls = new ArrayList<>();
            for (PlayerAccount.ItemInst sl : eq.socketSouls) {
                if (sl != null && sl.templateId >= 103 && sl.templateId <= 109 && cleanSouls.size() < 5) {
                    cleanSouls.add(new PlayerAccount.ItemInst(sl.templateId, 1));
                }
            }
            eq.socketSouls = cleanSouls;
        }

        int legacy107 = getOptParam(eq, 107);
        int legacyStarHalf = getOptParam(eq, OPT_STAR_SLOTS) / 2;
        if (legacy107 > 0 && getOptParam(eq, OPT_SOUL_SLOTS) == 0 && legacy107 <= 5 && legacyStarHalf == legacy107) {
            eq.options.removeIf(o -> o.id == 107 || o.id == 108);
            setOptParam(eq, OPT_SOUL_SLOTS, legacy107);
        }

        int upLv = getUpgradeLevel(eq);
        int soulStars = getSoulStarCount(eq);
        boolean hasStones = eq.socketStones != null && !eq.socketStones.isEmpty();
        boolean hasSouls = eq.socketSouls != null && !eq.socketSouls.isEmpty();

        // Preserve any extra non-standard innate options (e.g. opt 90..99 class bonus) that aren't in standard base options
        PlayerAccount.ItemInst std = PlayerAccount.createStandardEquipItem(eq.templateId);
        Set<Integer> stdIds = new HashSet<>();
        for (PlayerAccount.ItemOpt bo : std.options) stdIds.add(bo.id);

        List<PlayerAccount.ItemOpt> preservedExtra = new ArrayList<>();
        if (eq.options != null) {
            for (PlayerAccount.ItemOpt oldOp : eq.options) {
                if (oldOp == null) continue;
                if (!stdIds.contains(oldOp.id) && !isForgedGeneratedOption(oldOp.id)
                        && oldOp.id != 11 && oldOp.id != 12 && oldOp.id != 13
                        && oldOp.id != 15 && oldOp.id != 16 && oldOp.id != 17 && oldOp.id != 20) {
                    preservedExtra.add(new PlayerAccount.ItemOpt(oldOp.id, oldOp.param));
                }
            }
        }

        // Rebuild clean authoritative options list:
        //  1) Base item options scaled by +8%/upgradeLv so tooltip numbers immediately reflect +1..+7!
        double upMult = 1.0 + 0.08 * upLv;
        eq.options.clear();
        for (PlayerAccount.ItemOpt baseOp : std.options) {
            int val = baseOp.param;
            if (upLv > 0 && (baseOp.id == 11 || baseOp.id == 12 || baseOp.id == 13
                    || baseOp.id == 15 || baseOp.id == 17 || baseOp.id == 20)) {
                val = (int) Math.round(val * upMult);
            }
            eq.options.add(new PlayerAccount.ItemOpt(baseOp.id, val));
        }
        for (PlayerAccount.ItemOpt ex : preservedExtra) {
            eq.options.add(ex);
        }

        //  2) Upgrade [+1..+7] next to item name (opt 40)
        if (upLv > 0) {
            setOptParam(eq, OPT_UPGRADE_LEVEL, upLv);
        }

        //  3) Stars / Linh Hồn slots (MAX 5 stars, 1 star = 1 slot!)
        if (soulStars > 0) {
            setOptParam(eq, OPT_STAR_SLOTS, soulStars);
            setOptParam(eq, OPT_SOUL_SLOTS, soulStars);
        }

        //  4) Socketed 7 Dragon Souls (#103..#109)
        if (hasSouls) {
            setOptParam(eq, OPT_SOUL_USED, eq.socketSouls.size());
            for (PlayerAccount.ItemInst sl : eq.socketSouls) {
                if (sl != null) applySoulOptionTooltip(eq, sl.templateId);
            }
        }

        //  5) Socketed 5-color Stones
        if (hasStones) {
            for (PlayerAccount.ItemInst st : eq.socketStones) {
                if (st != null) applyStoneOptionTooltip(eq, st.templateId, true);
            }
        }
    }

    public static void sanitizeAllPlayerForgeItems(PlayerAccount p) {
        if (p == null) return;
        for (PlayerAccount.ItemInst it : p.bodyItems) if (it != null) repairLegacyForgedOptions(it);
        for (PlayerAccount.ItemInst it : p.bagItems) if (it != null) repairLegacyForgedOptions(it);
        for (PlayerAccount.ItemInst it : p.boxItems) if (it != null) repairLegacyForgedOptions(it);
        if (p.pet != null && p.pet.bodyItems != null) {
            for (PlayerAccount.ItemInst it : p.pet.bodyItems) if (it != null) repairLegacyForgedOptions(it);
        }
    }

    public static void applySoulOptionTooltip(PlayerAccount.ItemInst eq, int soulTplId) {
        switch (soulTplId) {
            case SOUL_EXP_GOLD: addOptParam(eq, 28, 5); break; // +5% TNSM & Vàng rơi từ quái
            case SOUL_HP:       addOptParam(eq, 41, 5); break; // +5% Max HP
            case SOUL_KI:       addOptParam(eq, 42, 5); break; // +5% Max KI
            case SOUL_LEECH:    addOptParam(eq, 89, 5); break; // +5% Hút HP & KI
            case SOUL_DODGE:    addOptParam(eq, 88, 2); break; // +2% Né đòn
            case SOUL_REFLECT:  addOptParam(eq, 23, 5); break; // +5% Phản sát thương
            case SOUL_DMG:      addOptParam(eq, 43, 3); break; // +3% Sức đánh
        }
    }

    public static void applyStoneOptionTooltip(PlayerAccount.ItemInst eq, int stoneTplId, boolean adding) {
        int color = getStoneColor(stoneTplId);
        int lv = getStoneLevel(stoneTplId);
        int[] stat = getStoneStat(color, lv);
        if (stat == null) return;
        if (color >= 3) {
            // Decimal Crit / CritDmg options 103..116 display fixed decimal labels directly!
            if (adding) setOptParam(eq, stat[0], 1);
            else eq.options.removeIf(o -> o.id == stat[0]);
        } else {
            addOptParam(eq, stat[0], adding ? stat[1] : -stat[1]);
        }
    }

    private static List<PlayerAccount.ItemInst> ensureStones(PlayerAccount.ItemInst equip) {
        if (equip.socketStones == null) equip.socketStones = new ArrayList<>();
        return equip.socketStones;
    }

    private static List<PlayerAccount.ItemInst> ensureSouls(PlayerAccount.ItemInst equip) {
        if (equip.socketSouls == null) equip.socketSouls = new ArrayList<>();
        return equip.socketSouls;
    }

    private static PlayerAccount.ItemInst getBagItem(PlayerAccount p, int idx) {
        if (p == null || idx < 0 || idx >= p.bagItems.length) return null;
        return p.bagItems[idx];
    }

    // ==================== PER-PLAYER FORGE SESSION ====================
    public static final class ForgeSession {
        public int upEquipIdx = -1;
        public int upMatIdx = -1;
        public int upMatQty = 0;
        public int upInsIdx = -1;

        public int awakenEquipIdx = -1;
        public int soulEquipIdx = -1;
        public int stoneEquipIdx = -1;
        public int mergeStoneIdx = -1;
        public int mergeAuroraIdx = -1;
    }

    private static final Map<Integer, ForgeSession> SESSIONS = new ConcurrentHashMap<>();

    public static ForgeSession session(PlayerAccount p) {
        return SESSIONS.computeIfAbsent(p.playerId, k -> new ForgeSession());
    }

    private static void syncPlayerAfterForge(PlayerAccount p) {
        if (p == null || p.conn == null) return;
        p.recalcStats(false);
        p.save();
        PacketWriter.sendBagItems(p.conn, p);
        PacketWriter.sendCurrencies(p.conn, p);
        PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
    }

    // ==================== 1. CMD 46: CƯỜNG HÓA TRANG BỊ (+1 -> +7) ====================
    public static void openUpgradeUi(PlayerAccount p) {
        sanitizeAllPlayerForgeItems(p);
        PacketWriter.sendBagItems(p.conn, p);
        ForgeSession s = session(p);
        s.upEquipIdx = s.upMatIdx = s.upInsIdx = -1;
        s.upMatQty = 0;
        PacketWriter.send(p.conn, 46, out -> out.writeByte(3));
        sendUpgradePreview(p);
    }

    private static void autoFillUpgradeMaterials(PlayerAccount p, ForgeSession s, PlayerAccount.ItemInst eq) {
        if (eq == null) {
            s.upMatIdx = -1;
            s.upMatQty = 0;
            return;
        }
        int curLv = getUpgradeLevel(eq);
        if (curLv >= 7) {
            s.upMatIdx = -1;
            s.upMatQty = 0;
            s.upInsIdx = -1;
            return;
        }
        int needMat = UPGRADE_STONE_QTY[curLv + 1];
        PlayerAccount.ItemInst curMat = getBagItem(p, s.upMatIdx);
        if (curMat == null || curMat.templateId != ITEM_AURORA_STONE) {
            int autoIdx = findFirstBagIndex(p, ITEM_AURORA_STONE);
            if (autoIdx >= 0) {
                s.upMatIdx = autoIdx;
                s.upMatQty = needMat;
            }
        } else {
            s.upMatQty = needMat;
        }
    }

    private static void sendUpgradePreview(PlayerAccount p) {
        ForgeSession s = session(p);
        PlayerAccount.ItemInst eq = getBagItem(p, s.upEquipIdx);
        if (eq == null || !isForgeableEquip(eq.templateId)) { s.upEquipIdx = -1; eq = null; }
        if (eq != null) {
            repairLegacyForgedOptions(eq);
            autoFillUpgradeMaterials(p, s, eq);
        }
        PlayerAccount.ItemInst mat = getBagItem(p, s.upMatIdx);
        if (mat == null || mat.templateId != ITEM_AURORA_STONE) { s.upMatIdx = -1; s.upMatQty = 0; mat = null; }
        PlayerAccount.ItemInst ins = getBagItem(p, s.upInsIdx);
        if (ins == null || ins.templateId != ITEM_PROTECT_STONE) { s.upInsIdx = -1; ins = null; }

        int curLv = eq != null ? getUpgradeLevel(eq) : 0;
        int nextLv = Math.min(7, curLv + 1);
        final int goldCost = (eq != null && curLv < 7) ? UPGRADE_GOLD[nextLv] : 0;
        final int needMat = (eq != null && curLv < 7) ? UPGRADE_STONE_QTY[nextLv] : 0;
        final int ownedMat = countItem(p, ITEM_AURORA_STONE);
        final float ratePct = (eq != null && curLv < 7) ? UPGRADE_RATE[nextLv] : 0f;

        final PlayerAccount.ItemInst eqOut = eq;
        final PlayerAccount.ItemInst matPreview = (mat != null && curLv < 7 && ownedMat >= needMat)
                ? new PlayerAccount.ItemInst(ITEM_AURORA_STONE, needMat)
                : (mat != null && curLv < 7 ? new PlayerAccount.ItemInst(ITEM_AURORA_STONE, Math.max(1, ownedMat)) : null);
        final PlayerAccount.ItemInst insPreview = (ins != null && curLv < 7) ? new PlayerAccount.ItemInst(ins.templateId, 1) : null;
        final float activeRate = (matPreview != null && ownedMat >= needMat) ? ratePct : 0f;

        PacketWriter.send(p.conn, 46, out -> {
            out.writeByte(0);
            PacketWriter.writeItem(out, eqOut);
            PacketWriter.writeItem(out, matPreview);
            PacketWriter.writeItem(out, insPreview);
            out.writeInt(goldCost);
            out.writeFloat(activeRate);
            out.writeFloat(ratePct);
            out.writeInt(needMat);
        });
    }

    public static void handleCmd46(PlayerAccount p, DataInputStream in) throws IOException {
        ForgeSession s = session(p);
        byte sub = in.readByte();
        if (sub == 0) {
            int bagIdx = in.readInt();
            int qty = in.readInt();
            PlayerAccount.ItemInst it = getBagItem(p, bagIdx);
            if (it == null) return;
            if (isForgeableEquip(it.templateId)) {
                s.upEquipIdx = bagIdx;
                repairLegacyForgedOptions(it);
                // Auto-slot #239 Đá bảo vệ when upgrading +4 -> +5..+7 if player has one in bag
                if (getUpgradeLevel(it) >= 4 && s.upInsIdx < 0) {
                    int protIdx = findFirstBagIndex(p, ITEM_PROTECT_STONE);
                    if (protIdx >= 0) s.upInsIdx = protIdx;
                }
            } else if (it.templateId == ITEM_AURORA_STONE) {
                s.upMatIdx = bagIdx;
                s.upMatQty = Math.max(1, qty);
            } else if (it.templateId == ITEM_PROTECT_STONE) {
                s.upInsIdx = bagIdx;
            } else {
                PacketWriter.sendToast(p.conn, "Chỉ chọn 5 món trang bị (Áo/Quần/Găng/Giày/Giáp LT), Đá cực quang xanh (#102) hoặc Đá bảo vệ (#239)!");
            }
            sendUpgradePreview(p);
        } else if (sub == 1) {
            int tplId = in.readInt();
            PlayerAccount.ItemInst eq = getBagItem(p, s.upEquipIdx);
            if (eq != null && eq.templateId == tplId) {
                s.upEquipIdx = -1;
                s.upMatIdx = -1;
                s.upInsIdx = -1;
            } else if (tplId == ITEM_AURORA_STONE) {
                s.upMatIdx = -1;
                s.upMatQty = 0;
            } else if (tplId == ITEM_PROTECT_STONE) {
                s.upInsIdx = -1;
            }
            sendUpgradePreview(p);
        } else if (sub == 2) {
            PlayerAccount.ItemInst eq = getBagItem(p, s.upEquipIdx);
            if (eq == null || !isForgeableEquip(eq.templateId)) {
                PacketWriter.sendToast(p.conn, "Hãy chọn trang bị cần cường hóa!");
                return;
            }
            repairLegacyForgedOptions(eq);
            int curLv = getUpgradeLevel(eq);
            if (curLv >= 7) {
                PacketWriter.sendToast(p.conn, "Trang bị đã đạt cấp cường hóa tối đa [+7]!");
                return;
            }
            int nextLv = curLv + 1;
            int gold = UPGRADE_GOLD[nextLv];
            int stones = UPGRADE_STONE_QTY[nextLv];
            int rate = UPGRADE_RATE[nextLv];
            if (p.gold < gold) {
                PacketWriter.sendToast(p.conn, "Không đủ " + String.format("%,d", gold) + " Vàng!");
                return;
            }
            if (countItem(p, ITEM_AURORA_STONE) < stones) {
                PacketWriter.sendToast(p.conn, "Cần đủ " + stones + " viên Đá cực quang xanh (#102)!");
                return;
            }
            p.gold -= gold;
            consumeItem(p, ITEM_AURORA_STONE, stones);

            boolean hasProtect = (s.upInsIdx >= 0 && getBagItem(p, s.upInsIdx) != null)
                    || (nextLv >= 5 && countItem(p, ITEM_PROTECT_STONE) > 0);
            boolean ok = ThreadLocalRandom.current().nextInt(100) < rate;
            if (ok) {
                setOptParam(eq, OPT_UPGRADE_LEVEL, nextLv);
                repairLegacyForgedOptions(eq);
                PacketWriter.send(p.conn, 46, out -> out.writeByte(2));
                PacketWriter.sendToast(p.conn, "Cường hóa THÀNH CÔNG lên [+" + nextLv + "] (+" + (nextLv * 8) + "% chỉ số gốc)!");
            } else {
                if (nextLv >= 5) {
                    if (hasProtect && consumeItem(p, ITEM_PROTECT_STONE, 1)) {
                        PacketWriter.sendToast(p.conn, "Cường hóa thất bại! Đá bảo vệ (#239) đã bảo toàn cấp [+" + curLv + "].");
                    } else {
                        int dropLv = Math.max(0, curLv - 1);
                        setOptParam(eq, OPT_UPGRADE_LEVEL, dropLv);
                        repairLegacyForgedOptions(eq);
                        PacketWriter.sendToast(p.conn, "Cường hóa thất bại! Trang bị bị rớt xuống [+" + dropLv + "].");
                    }
                } else {
                    PacketWriter.sendToast(p.conn, "Cường hóa thất bại! Giữ nguyên cấp [+" + curLv + "].");
                }
                PacketWriter.send(p.conn, 46, out -> out.writeByte(1));
            }
            syncPlayerAfterForge(p);
            sendUpgradePreview(p);
        }
    }

    // ==================== 2. CMD 103: LINH HỒN HÓA (1 -> 5 SAO / LỖ) ====================
    public static void openSoulAwakenUi(PlayerAccount p) {
        sanitizeAllPlayerForgeItems(p);
        PacketWriter.sendBagItems(p.conn, p);
        ForgeSession s = session(p);
        s.awakenEquipIdx = -1;
        PacketWriter.send(p.conn, 103, out -> out.writeByte(2));
        sendSoulAwakenPreview(p);
    }

    private static void sendSoulAwakenPreview(PlayerAccount p) {
        ForgeSession s = session(p);
        PlayerAccount.ItemInst eq = getBagItem(p, s.awakenEquipIdx);
        if (eq == null || !isForgeableEquip(eq.templateId)) { s.awakenEquipIdx = -1; eq = null; }
        if (eq != null) repairLegacyForgedOptions(eq);

        final PlayerAccount.ItemInst eqOut = eq;
        final String slotLabel;
        final String detail;
        if (eq == null) {
            slotLabel = "[#FFFFFF]Chưa chọn trang bị";
            detail = "[#FFF600]CÔNG DỤNG LINH HỒN HÓA:[#FFFFFF]\n"
                   + "• Đập tối đa [#85FF4D]5 sao[#FFFFFF] (mỗi lần thành công [#85FF4D]+1 sao[#FFFFFF] = mở [#85FF4D]+1 lỗ[#FFFFFF] khảm Linh Hồn Rồng).\n"
                   + "• Chỉ tốn [#FFF600]Vàng[#FFFFFF] — thất bại [#85FF4D]không nổ đồ, không tụt sao[#FFFFFF]!\n"
                   + "• Hãy chọn 1 món trang bị (Áo, Quần, Găng, Giày, Giáp luyện tập) ở bên phải.";
        } else {
            int cur = getSoulStarCount(eq);
            if (cur >= 5) {
                slotLabel = "[#85FF4D]Đã đạt tối đa 5/5 sao ★";
                detail = "[#85FF4D]Trang bị đã đạt tối đa 5/5 sao (5 lỗ Linh Hồn Rồng)![#FFFFFF]\n"
                       + "• Bạn có thể sang mục [#FFF600]Khảm Linh Hồn Rồng[#FFFFFF] tại Thầy bói Baba để khảm đủ 5 viên Linh Hồn.";
            } else {
                int next = cur + 1;
                slotLabel = "[#FFF600]" + cur + "/5 sao  →  " + next + "/5 sao (+1 sao)";
                detail = "[#FFFFFF]Cấp sao hiện tại: [#85FF4D]" + cur + "/5 sao[#FFFFFF]  →  Đập lên: [#FFF600]" + next + " sao[#FFFFFF] (mở lỗ thứ " + next + ")\n"
                       + "Chi phí đập: [#FFF600]" + String.format("%,d", SOUL_SLOT_GOLD[next]) + " Vàng[#FFFFFF]\n"
                       + "Tỷ lệ thành công: [#85FF4D]" + SOUL_SLOT_RATE[next] + "%[#FFFFFF]\n"
                       + "[#B8FFE0]An toàn 100%: Thất bại không nổ đồ, không bị tụt sao!";
            }
        }
        PacketWriter.send(p.conn, 103, out -> {
            out.writeByte(0);
            PacketWriter.writeItem(out, eqOut);
            PacketWriter.writeItem(out, null);
            out.writeUTF(slotLabel);
            out.writeUTF("");
            out.writeUTF(detail);
        });
    }

    public static void handleCmd103(PlayerAccount p, DataInputStream in) throws IOException {
        ForgeSession s = session(p);
        byte sub = in.readByte();
        if (sub == 0) {
            int bagIdx = in.readInt();
            PlayerAccount.ItemInst it = getBagItem(p, bagIdx);
            if (it == null) return;
            if (isForgeableEquip(it.templateId)) {
                s.awakenEquipIdx = bagIdx;
                repairLegacyForgedOptions(it);
            } else {
                PacketWriter.sendToast(p.conn, "Chỉ chọn 5 món trang bị (Áo/Quần/Găng/Giày/Giáp LT) để Linh Hồn Hóa!");
            }
            sendSoulAwakenPreview(p);
        } else if (sub == 1) {
            in.readInt();
            s.awakenEquipIdx = -1;
            sendSoulAwakenPreview(p);
        } else if (sub == 2) {
            PlayerAccount.ItemInst eq = getBagItem(p, s.awakenEquipIdx);
            if (eq == null || !isForgeableEquip(eq.templateId)) {
                PacketWriter.sendToast(p.conn, "Hãy chọn trang bị cần Linh Hồn Hóa!");
                return;
            }
            repairLegacyForgedOptions(eq);
            int cur = getSoulStarCount(eq);
            if (cur >= 5) {
                PacketWriter.sendToast(p.conn, "Trang bị đã đạt tối đa 5 sao (5 lỗ Linh Hồn)!");
                return;
            }
            int next = cur + 1;
            int gold = SOUL_SLOT_GOLD[next];
            int rate = SOUL_SLOT_RATE[next];
            if (p.gold < gold) {
                PacketWriter.sendToast(p.conn, "Không đủ " + String.format("%,d", gold) + " Vàng!");
                return;
            }
            p.gold -= gold;
            if (ThreadLocalRandom.current().nextInt(100) < rate) {
                setOptParam(eq, OPT_SOUL_SLOTS, next);
                setOptParam(eq, OPT_STAR_SLOTS, next); // Chuẩn 1:1 -> 1..5 sao tối đa!
                repairLegacyForgedOptions(eq);
                PacketWriter.send(p.conn, 103, out -> out.writeByte(1));
                PacketWriter.sendToast(p.conn, "Linh Hồn Hóa THÀNH CÔNG! Trang bị lên " + next + "/5 sao (+1 lỗ Linh Hồn).");
            } else {
                PacketWriter.sendToast(p.conn, "Linh Hồn Hóa thất bại! Trang bị giữ nguyên " + cur + "/5 sao.");
            }
            syncPlayerAfterForge(p);
            sendSoulAwakenPreview(p);
        }
    }

    // ==================== 3. CMD 1: KHẢM 7 LINH HỒN RỒNG (CỐ ĐỊNH) ====================
    public static void openSocketSoulUi(PlayerAccount p) {
        sanitizeAllPlayerForgeItems(p);
        PacketWriter.sendBagItems(p.conn, p);
        ForgeSession s = session(p);
        s.soulEquipIdx = -1;
        PacketWriter.send(p.conn, 1, out -> out.writeByte(2));
        sendSocketSoulPreview(p);
    }

    private static void sendSocketSoulPreview(PlayerAccount p) {
        ForgeSession s = session(p);
        PlayerAccount.ItemInst eq = getBagItem(p, s.soulEquipIdx);
        if (eq == null || !isForgeableEquip(eq.templateId)) { s.soulEquipIdx = -1; eq = null; }
        if (eq != null) repairLegacyForgedOptions(eq);
        final PlayerAccount.ItemInst eqOut = eq;
        final List<PlayerAccount.ItemInst> souls = (eq != null) ? ensureSouls(eq) : Collections.emptyList();

        PacketWriter.send(p.conn, 1, out -> {
            out.writeByte(0);
            PacketWriter.writeItem(out, eqOut);
            for (int i = 0; i < 5; i++) {
                PacketWriter.writeItem(out, i < souls.size() ? souls.get(i) : null);
            }
        });
    }

    public static void handleCmd1(PlayerAccount p, DataInputStream in) throws IOException {
        ForgeSession s = session(p);
        byte sub = in.readByte();
        if (sub == 0) {
            int bagIdx = in.readInt();
            PlayerAccount.ItemInst it = getBagItem(p, bagIdx);
            if (it == null || !isForgeableEquip(it.templateId)) {
                PacketWriter.sendToast(p.conn, "Hãy chọn 1 trong 5 món trang bị chuẩn (Áo/Quần/Găng/Giày/Giáp LT)!");
                return;
            }
            repairLegacyForgedOptions(it);
            s.soulEquipIdx = bagIdx;
            sendSocketSoulPreview(p);
        } else if (sub == 1) {
            s.soulEquipIdx = -1;
            sendSocketSoulPreview(p);
        } else if (sub == 2) {
            int bagIdx = in.readInt();
            PlayerAccount.ItemInst eq = getBagItem(p, s.soulEquipIdx);
            PlayerAccount.ItemInst soul = getBagItem(p, bagIdx);
            if (eq == null) { PacketWriter.sendToast(p.conn, "Hãy đặt trang bị vào ô giữa trước!"); return; }
            if (soul == null || soul.templateId < 103 || soul.templateId > 109) {
                PacketWriter.sendToast(p.conn, "Chỉ được khảm 7 loại Linh Hồn Rồng (#103..#109)!");
                return;
            }
            repairLegacyForgedOptions(eq);
            int slots = getSoulStarCount(eq);
            List<PlayerAccount.ItemInst> souls = ensureSouls(eq);
            if (slots <= 0) {
                PacketWriter.sendToast(p.conn, "Trang bị chưa có sao Linh Hồn! Hãy Linh Hồn Hóa mở 1..5 sao trước.");
                return;
            }
            if (souls.size() >= slots) {
                PacketWriter.sendToast(p.conn, "Đã khảm kín " + souls.size() + "/" + slots + " lỗ Linh Hồn! Hãy Linh Hồn Hóa thêm sao.");
                return;
            }
            int sid = soul.templateId;
            if (!consumeItem(p, sid, 1)) return;
            souls.add(new PlayerAccount.ItemInst(sid, 1));
            repairLegacyForgedOptions(eq);
            PacketWriter.send(p.conn, 1, out -> out.writeByte(1));
            PacketWriter.sendToast(p.conn, "Khảm Linh Hồn Rồng THÀNH CÔNG (" + souls.size() + "/" + slots + " lỗ cố định vĩnh viễn)!");
            syncPlayerAfterForge(p);
            sendSocketSoulPreview(p);
        } else if (sub == 3) {
            in.readInt();
            PacketWriter.sendToast(p.conn, "Linh Hồn Rồng đã khảm cố định vĩnh viễn, không thể tháo!");
        }
    }

    // ==================== 4. CMD 11: KHẢM & THÁO 5 LOẠI ĐÁ NGŨ SẮC (5 Ô RIÊNG) ====================
    public static void openSocketStoneUi(PlayerAccount p) {
        sanitizeAllPlayerForgeItems(p);
        PacketWriter.sendBagItems(p.conn, p);
        ForgeSession s = session(p);
        s.stoneEquipIdx = -1;
        PacketWriter.send(p.conn, 11, out -> out.writeByte(2));
        sendSocketStonePreview(p);
    }

    private static void sendSocketStonePreview(PlayerAccount p) {
        ForgeSession s = session(p);
        PlayerAccount.ItemInst eq = getBagItem(p, s.stoneEquipIdx);
        if (eq == null || !isForgeableEquip(eq.templateId)) { s.stoneEquipIdx = -1; eq = null; }
        if (eq != null) repairLegacyForgedOptions(eq);
        // Gửi nguyên bản trang bị thật (KHÔNG gán giả opt 3 = 10 sao!), vì Client asx.java đã mở sẵn 5 ô đá riêng!
        final PlayerAccount.ItemInst eqOut = eq;
        final List<PlayerAccount.ItemInst> stones = (eq != null) ? ensureStones(eq) : Collections.emptyList();

        PacketWriter.send(p.conn, 11, out -> {
            out.writeByte(0);
            PacketWriter.writeItem(out, eqOut);
            for (int i = 0; i < 5; i++) {
                PacketWriter.writeItem(out, i < stones.size() ? stones.get(i) : null);
            }
        });
    }

    public static void handleCmd11(PlayerAccount p, DataInputStream in) throws IOException {
        ForgeSession s = session(p);
        byte sub = in.readByte();
        if (sub == 0) {
            int bagIdx = in.readInt();
            PlayerAccount.ItemInst it = getBagItem(p, bagIdx);
            if (it == null || !isForgeableEquip(it.templateId)) {
                PacketWriter.sendToast(p.conn, "Hãy chọn 1 trong 5 món trang bị chuẩn (Áo/Quần/Găng/Giày/Giáp LT)!");
                return;
            }
            repairLegacyForgedOptions(it);
            s.stoneEquipIdx = bagIdx;
            sendSocketStonePreview(p);
        } else if (sub == 1) {
            s.stoneEquipIdx = -1;
            sendSocketStonePreview(p);
        } else if (sub == 2) {
            int bagIdx = in.readInt();
            PlayerAccount.ItemInst eq = getBagItem(p, s.stoneEquipIdx);
            PlayerAccount.ItemInst st = getBagItem(p, bagIdx);
            if (eq == null) { PacketWriter.sendToast(p.conn, "Hãy đặt trang bị vào ô giữa trước!"); return; }
            if (st == null) return;
            int color = getStoneColor(st.templateId);
            int lv = getStoneLevel(st.templateId);
            if (color < 0 || lv <= 0) {
                PacketWriter.sendToast(p.conn, "Chỉ được khảm 5 loại đá chuẩn (Đỏ/Xanh dương/Vàng/Cam/Xanh lá)!");
                return;
            }
            List<PlayerAccount.ItemInst> stones = ensureStones(eq);
            if (stones.size() >= 5) {
                PacketWriter.sendToast(p.conn, "Trang bị đã khảm đủ 5/5 ô đá ngũ sắc!");
                return;
            }
            for (PlayerAccount.ItemInst ex : stones) {
                if (getStoneColor(ex.templateId) == color) {
                    PacketWriter.sendToast(p.conn, "Đã có đá màu " + getColorName(color) + "! Mỗi màu chỉ khảm tối đa 1 viên.");
                    return;
                }
            }
            int stId = st.templateId;
            if (!consumeItem(p, stId, 1)) return;
            stones.add(new PlayerAccount.ItemInst(stId, 1));
            repairLegacyForgedOptions(eq);
            PacketWriter.send(p.conn, 11, out -> out.writeByte(1));
            PacketWriter.sendToast(p.conn, "Khảm đá " + getColorName(color) + " Cấp " + lv + " THÀNH CÔNG!");
            syncPlayerAfterForge(p);
            sendSocketStonePreview(p);
        } else if (sub == 3) {
            int slotIdx = in.readInt();
            PlayerAccount.ItemInst eq = getBagItem(p, s.stoneEquipIdx);
            if (eq == null) return;
            List<PlayerAccount.ItemInst> stones = ensureStones(eq);
            if (slotIdx < 0 || slotIdx >= stones.size()) return;
            if (countItem(p, ITEM_REMOVE_CHARM) < 1) {
                PacketWriter.sendToast(p.conn, "Cần 1 Bùa gỡ đá khảm (#448) trong hành trang để tháo đá!");
                return;
            }
            if (!p.canFitInBag(stones.get(slotIdx).templateId)) {
                PacketWriter.sendToast(p.conn, "Hành trang đã đầy, hãy dọn trống ít nhất 1 ô trước khi tháo đá!");
                return;
            }
            if (!consumeItem(p, ITEM_REMOVE_CHARM, 1)) return;
            PlayerAccount.ItemInst removed = stones.remove(slotIdx);
            int color = getStoneColor(removed.templateId);
            int lv = getStoneLevel(removed.templateId);
            repairLegacyForgedOptions(eq);
            p.addItemToBag(new PlayerAccount.ItemInst(removed.templateId, 1));
            PacketWriter.sendToast(p.conn, "Đã tháo đá " + getColorName(color) + " Cấp " + lv + " về hành trang!");
            syncPlayerAfterForge(p);
            sendSocketStonePreview(p);
        }
    }

    // ==================== 5. CMD 43: GHÉP ĐÁ KHẢM (3 -> 1) ====================
    public static void openMergeStoneUi(PlayerAccount p) {
        sanitizeAllPlayerForgeItems(p);
        PacketWriter.sendBagItems(p.conn, p);
        ForgeSession s = session(p);
        s.mergeStoneIdx = -1;
        PacketWriter.send(p.conn, 43, out -> out.writeByte(3));
        sendMergeStonePreview(p);
    }

    public static int getNextLevelStoneTemplateId(int templateId) {
        int color = getStoneColor(templateId);
        int lv = getStoneLevel(templateId);
        if (color < 0 || lv <= 0 || lv >= 7) return -1;
        // Các đá Đệ tử cố định cấp 4 (#365..371) không ghép cấp
        if (templateId >= 365 && templateId <= 371) return -1;
        int nextLv = lv + 1;
        switch (color) {
            case 0: return 144 + nextLv; // Đỏ: 145..151
            case 1: return 123 + nextLv; // Xanh dương: 124..130
            case 2: return 130 + nextLv; // Vàng: 131..137
            case 3: return 137 + nextLv; // Cam: 138..144
            case 4: return 116 + nextLv; // Xanh lá: 117..123
            default: return -1;
        }
    }

    private static void sendMergeStonePreview(PlayerAccount p) {
        ForgeSession s = session(p);
        PlayerAccount.ItemInst st = getBagItem(p, s.mergeStoneIdx);
        int nextStoneTpl = st != null ? getNextLevelStoneTemplateId(st.templateId) : -1;
        if (st == null || nextStoneTpl <= 0) {
            s.mergeStoneIdx = -1;
            st = null;
        }
        final int totalOwned = (st != null) ? countItem(p, st.templateId) : 0;
        final PlayerAccount.ItemInst stOut = (st != null) ? new PlayerAccount.ItemInst(st.templateId, totalOwned) : null;
        final PlayerAccount.ItemInst resOut = (st != null) ? new PlayerAccount.ItemInst(nextStoneTpl, 1) : null;
        PacketWriter.send(p.conn, 43, out -> {
            out.writeByte(0);
            PacketWriter.writeItem(out, stOut);
            PacketWriter.writeItem(out, null); // Không cần Đá bảo vệ (tỷ lệ 100%)
            PacketWriter.writeItem(out, resOut);
            out.writeInt(stOut != null ? 3 : 0);
            out.writeInt(stOut != null ? 1 : 0);
            out.writeInt(stOut != null ? 500_000 : 0);
            out.writeFloat(stOut != null ? 100f : 0f);
        });
    }

    public static void handleCmd43(PlayerAccount p, DataInputStream in) throws IOException {
        ForgeSession s = session(p);
        byte sub = in.readByte();
        if (sub == 0) {
            int bagIdx = in.readInt();
            PlayerAccount.ItemInst it = getBagItem(p, bagIdx);
            if (it == null || getNextLevelStoneTemplateId(it.templateId) <= 0) {
                PacketWriter.sendToast(p.conn, "Hãy chọn Đá khảm 5 màu Cấp 1..6 để ghép lên cấp kế tiếp!");
                return;
            }
            s.mergeStoneIdx = bagIdx;
            sendMergeStonePreview(p);
        } else if (sub == 2 || sub == 3) {
            s.mergeStoneIdx = -1;
            sendMergeStonePreview(p);
        } else if (sub == 1 || sub == 4) {
            PlayerAccount.ItemInst st = getBagItem(p, s.mergeStoneIdx);
            if (st == null) { PacketWriter.sendToast(p.conn, "Hãy chọn Đá khảm cần ghép!"); return; }
            int tplId = st.templateId;
            int outTplId = getNextLevelStoneTemplateId(tplId);
            if (outTplId <= 0) return;
            int maxTimes = (sub == 4) ? Math.min(countItem(p, tplId) / 3, (int) Math.min(Integer.MAX_VALUE, p.gold / 500_000L)) : 1;
            if (maxTimes <= 0 || countItem(p, tplId) < 3 || p.gold < 500_000L) {
                PacketWriter.sendToast(p.conn, "Cần ít nhất 3 viên cùng màu cùng cấp và 500,000 Vàng!");
                return;
            }
            if (!p.canFitInBag(outTplId) && countItem(p, tplId) > 3 * maxTimes) {
                PacketWriter.sendToast(p.conn, "Hành trang đã đầy!");
                return;
            }
            p.gold -= 500_000L * maxTimes;
            consumeItem(p, tplId, 3 * maxTimes);
            p.addItemToBag(new PlayerAccount.ItemInst(outTplId, maxTimes));
            // Update mergeStoneIdx to remaining stack if still present
            s.mergeStoneIdx = findFirstBagIndex(p, tplId);
            PacketWriter.send(p.conn, 43, out -> out.writeByte(2));
            PacketWriter.sendToast(p.conn, "Ghép THÀNH CÔNG " + maxTimes + " viên Đá " + getColorName(getStoneColor(outTplId)) + " Cấp " + getStoneLevel(outTplId) + "!");
            syncPlayerAfterForge(p);
            sendMergeStonePreview(p);
        }
    }

    // ==================== 6. CMD 68: GHÉP ĐÁ CỰC QUANG (10 -> 1) ====================
    public static void openMergeAuroraUi(PlayerAccount p) {
        sanitizeAllPlayerForgeItems(p);
        PacketWriter.sendBagItems(p.conn, p);
        ForgeSession s = session(p);
        // Tự động điền #101 Mảnh đá cực quang nếu có trong hành trang!
        s.mergeAuroraIdx = findFirstBagIndex(p, ITEM_AURORA_SHARD);
        PacketWriter.send(p.conn, 68, out -> out.writeByte(3));
        sendMergeAuroraPreview(p);
    }

    private static void sendMergeAuroraPreview(PlayerAccount p) {
        ForgeSession s = session(p);
        PlayerAccount.ItemInst mat = getBagItem(p, s.mergeAuroraIdx);
        if (mat == null || mat.templateId != ITEM_AURORA_SHARD) { s.mergeAuroraIdx = -1; mat = null; }
        final int totalOwned = (mat != null) ? countItem(p, ITEM_AURORA_SHARD) : 0;
        final PlayerAccount.ItemInst matOut = (mat != null) ? new PlayerAccount.ItemInst(ITEM_AURORA_SHARD, totalOwned) : null;
        final PlayerAccount.ItemInst resOut = (mat != null) ? new PlayerAccount.ItemInst(ITEM_AURORA_STONE, 1) : null;
        PacketWriter.send(p.conn, 68, out -> {
            out.writeByte(0);
            PacketWriter.writeItem(out, matOut);
            PacketWriter.writeItem(out, resOut);
            out.writeInt(matOut != null ? 10 : 0);
            out.writeInt(matOut != null ? 1 : 0);
            out.writeInt(matOut != null ? 200_000 : 0);
            out.writeInt(0);
        });
    }

    public static void handleCmd68(PlayerAccount p, DataInputStream in) throws IOException {
        ForgeSession s = session(p);
        byte sub = in.readByte();
        if (sub == 0) {
            int bagIdx = in.readInt();
            PlayerAccount.ItemInst it = getBagItem(p, bagIdx);
            if (it == null || it.templateId != ITEM_AURORA_SHARD) {
                PacketWriter.sendToast(p.conn, "Hãy chọn Mảnh đá cực quang xanh (#101)!");
                return;
            }
            s.mergeAuroraIdx = bagIdx;
            sendMergeAuroraPreview(p);
        } else if (sub == 2) {
            s.mergeAuroraIdx = -1;
            sendMergeAuroraPreview(p);
        } else if (sub == 1 || sub == 3) {
            in.readInt(); // payType (luôn dùng Vàng theo GDD §2B.5)
            int maxTimes = (sub == 3) ? Math.min(countItem(p, ITEM_AURORA_SHARD) / 10, (int) Math.min(Integer.MAX_VALUE, p.gold / 200_000L)) : 1;
            if (maxTimes <= 0 || countItem(p, ITEM_AURORA_SHARD) < 10 || p.gold < 200_000L) {
                PacketWriter.sendToast(p.conn, "Cần ít nhất 10 Mảnh đá cực quang (#101) và 200,000 Vàng!");
                return;
            }
            p.gold -= 200_000L * maxTimes;
            consumeItem(p, ITEM_AURORA_SHARD, 10 * maxTimes);
            p.addItemToBag(new PlayerAccount.ItemInst(ITEM_AURORA_STONE, maxTimes));
            s.mergeAuroraIdx = findFirstBagIndex(p, ITEM_AURORA_SHARD);
            PacketWriter.send(p.conn, 68, out -> out.writeByte(2));
            PacketWriter.sendToast(p.conn, "Ghép THÀNH CÔNG " + maxTimes + " viên Đá cực quang xanh (#102)!");
            syncPlayerAfterForge(p);
            sendMergeAuroraPreview(p);
        }
    }
}
