package tlr.server;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Cấu hình chuẩn, Toán học Lãi Kép +10% (Half-Up) & Bộ lọc Vật phẩm Hệ thống Đập Đồ (<= 400 dòng).
 */
public final class ForgeConfig {
    private ForgeConfig() {}

    public static final int NPC_BABA = 10;
    public static final int MAX_UPGRADE_LEVEL = 10;

    // --- Cường hóa (+1 -> +10): 2 cấp đổi 1 màu viền; +1..+4 xịt không sao; từ +4 xịt về +4 & -10% gốc; từ +7 xịt về +7 & -10% gốc ---
    public static final int[] UPGRADE_GOLD = {
        0, 50_000, 150_000, 400_000, 800_000, 2_000_000, 4_000_000, 8_000_000, 15_000_000, 28_000_000, 50_000_000
    };
    public static final int[] UPGRADE_STONE_QTY = { 0, 2, 4, 6, 9, 12, 16, 20, 26, 32, 40 };
    public static final int[] UPGRADE_RATE      = { 0, 85, 70, 55, 40, 28, 20, 14, 9, 5, 3 }; // %

    // --- Linh Hồn Hóa (1 -> 5 sao / lỗ Linh Hồn) ---
    public static final int[] SOUL_SLOT_GOLD = { 0, 500_000, 1_500_000, 4_000_000, 10_000_000, 25_000_000 };
    public static final int[] SOUL_SLOT_RATE = { 0, 80, 50, 25, 10, 5 }; // %

    // --- Giá Vàng Ghép Đá Ngũ Sắc nội suy theo cấp đá đầu vào (Cấp 1->2: 100k ... Cấp 6->7: 5M) ---
    public static final int[] MERGE_STONE_GOLD = { 0, 100_000, 250_000, 500_000, 1_000_000, 2_500_000, 5_000_000 };

    // --- Option IDs chuẩn khớp version_item ---
    public static final int OPT_UPGRADE_LEVEL     = 40;  // Hiện [+1]..[+7] cạnh tên trang bị
    public static final int OPT_LEGACY_UPGRADE_LV = 2;
    public static final int OPT_STAR_SLOTS        = 3;   // Số sao Linh Hồn Hóa (1..5 sao)
    public static final int OPT_SOUL_SLOTS        = 101; // Linh Hồn Hóa: #/5 lỗ
    public static final int OPT_SOUL_USED         = 102; // Linh Hồn Rồng đã khảm: # viên (cố định)
    public static final int OPT_TRAINING_MINUTES  = 38;  // Thời gian hiệu lực: # phút (0..1000)
    public static final int OPT_WEAR_ATK_PENALTY  = 59;  // Giảm #% Tấn công khi mặc vào
    public static final int OPT_UNWEAR_ATK_BONUS  = 60;  // Tăng #% Tấn công khi tháo ra
    public static final int OPT_QUALITY           = 124; // Phẩm chất đồ rớt: 0=Trắng, 1=Vàng, 2=Đỏ
    public static final int OPT_PET_GEAR_TIER     = 125; // Bậc trang bị Đệ tử: #/5
    public static final int OPT_PET_GEAR_REQ_LV   = 126; // Yêu cầu Đệ tử: Lv.#
    public static final int OPT_QUALITY_PCT       = 127; // Hệ số phẩm chất gốc: #% (Client ẩn dòng raw này)

    // --- 7 Linh Hồn Rồng (#103..#109 = 7 Sao Pha Lê NRO, khớp 100% màu PNG thực tế) ---
    public static final int SOUL_REFLECT      = 103; // Hồng: +5% Phản sát thương
    public static final int SOUL_EXP          = 104; // Xanh lá: +5% TNSM
    public static final int SOUL_LEECH_KI     = 105; // Xanh dương: +5% Hút KI
    public static final int SOUL_LEECH_HP     = 106; // Đỏ: +5% Hút HP
    public static final int SOUL_GOLD         = 107; // Vàng: +5% Vàng rơi từ quái
    public static final int SOUL_PIERCE_MELEE = 108; // Tím: +5% Xuyên giáp cận chiến
    public static final int SOUL_PIERCE_KI    = 109; // Cam: +5% Xuyên giáp chưởng
    public static final int[] ALL_DRAGON_SOULS = { 103, 104, 105, 106, 107, 108, 109 };

    // --- 7 Ngọc Rồng thường (#182..#188) dùng ép lỗ sao (1..5 sao) ---
    public static final int DRAGON_BALL_1 = 182; // +2% Né đòn
    public static final int DRAGON_BALL_2 = 183; // +2% Giáp
    public static final int DRAGON_BALL_3 = 184; // +3% Sức đánh
    public static final int DRAGON_BALL_4 = 185; // Hồi +5% MaxKI mỗi 30s
    public static final int DRAGON_BALL_5 = 186; // Hồi +5% MaxHP mỗi 30s
    public static final int DRAGON_BALL_6 = 187; // +5% Max KI
    public static final int DRAGON_BALL_7 = 188; // +5% Max HP

    public static boolean isDragonBallSocketId(int id) {
        return id >= DRAGON_BALL_1 && id <= DRAGON_BALL_7;
    }

    public static boolean isValidStarSocketGem(int id) {
        return (id >= SOUL_REFLECT && id <= SOUL_PIERCE_KI) || isDragonBallSocketId(id);
    }

    /** Cộng dồn chỉ số của 1 viên Linh Hồn Rồng (#103..#109) hoặc Ngọc Rồng (#182..#188) vào EquipBonus. */
    public static void accumulateStarGem(int gemId, PlayerAccount.EquipBonus eb) {
        if (eb == null) return;
        switch (gemId) {
            case SOUL_REFLECT:      eb.reflectPct += 5; break;
            case SOUL_EXP:          eb.expPct += 5; break;
            case SOUL_LEECH_KI:     eb.leechKiPct += 5; break;
            case SOUL_LEECH_HP:     eb.leechHpPct += 5; break;
            case SOUL_GOLD:         eb.goldPct += 5; break;
            case SOUL_PIERCE_MELEE: eb.pierceMeleePct += 5; break;
            case SOUL_PIERCE_KI:    eb.pierceKiPct += 5; break;
            case DRAGON_BALL_1:     eb.dodgePct += 2; break;
            case DRAGON_BALL_2:     eb.pctDef += 2; break;
            case DRAGON_BALL_3:     eb.pctAtk += 3; break;
            case DRAGON_BALL_4:     eb.regen30sKiPct += 5; break;
            case DRAGON_BALL_5:     eb.regen30sHpPct += 5; break;
            case DRAGON_BALL_6:     eb.pctMp += 5; break;
            case DRAGON_BALL_7:     eb.pctHp += 5; break;
        }
    }

    // --- Nguyên liệu & Tiện ích chuẩn ---
    public static final int ITEM_AURORA_SHARD  = 101;
    public static final int ITEM_AURORA_STONE  = 102;
    public static final int ITEM_PROTECT_STONE = 239;
    public static final int ITEM_REMOVE_CHARM  = 448;

    /** Chỉ 4 món chiến đấu mặc cố định (Áo, Quần, Găng, Giày) mới được Cường hóa (+1..+7) & Khảm Đá Ngũ Sắc! */
    public static boolean isMain4ForgeEquip(int templateId) {
        DataMain.ItemTemplateDef d = DataMain.ITEMS.get(templateId);
        return d != null && d.type >= 1 && d.type <= 4;
    }

    /** Cả 4 món chính + Giáp luyện tập (type == 27) đều được Linh Hồn Hóa (1..5 sao) & Ép Linh Hồn Rồng! */
    public static boolean isSoulForgeEquip(int templateId) {
        DataMain.ItemTemplateDef d = DataMain.ITEMS.get(templateId);
        if (d == null) return false;
        return (d.type >= 1 && d.type <= 4) || TrainingArmorManager.isTrainingArmorId(templateId);
    }

    // ==================== TOÁN HỌC LÃI KÉP +10% & LÀM TRÒN HALF-UP ====================
    /** Cộng +10% làm tròn Half-Up (>= .5 làm tròn lên, < .5 làm tròn xuống; VD: 1005 -> 1106). */
    public static int plus10PctHalfUp(int val) {
        if (val <= 0) return 0;
        long next = (val * 11L + 5L) / 10L;
        return (int) Math.min(Integer.MAX_VALUE, next);
    }

    /** Giảm -10% chỉ số gốc khi đập xịt từ +5 trở lên mà không có Đá bảo vệ (tối thiểu còn 1; VD: 1000 -> 900). */
    public static int minus10PctHalfUp(int val) {
        if (val <= 1) return 1;
        long next = (val * 9L + 5L) / 10L;
        return (int) Math.max(1L, Math.min(Integer.MAX_VALUE, next));
    }

    /** Tính chỉ số tại cấp cường hóa upLv (0..10) từ chỉ số gốc hiện tại curBase. */
    public static int calcCompoundUpgradedStat(int curBase, int upLv) {
        int v = Math.max(0, curBase);
        int clampedLv = Math.max(0, Math.min(MAX_UPGRADE_LEVEL, upLv));
        for (int i = 0; i < clampedLv; i++) {
            v = plus10PctHalfUp(v);
        }
        return v;
    }

    /** Mốc cấp trở về khi đập xịt không Đá bảo vệ (#239): curLv < 4 giữ nguyên; curLv 4..6 về +4; curLv >= 7 về +7. */
    public static int calcUpgradeFailCheckpointLevel(int curLv) {
        if (curLv >= 7) return 7;
        if (curLv >= 4) return 4;
        return Math.max(0, curLv);
    }

    public static boolean isScalableBaseStatOpt(int optId) {
        return optId == 11 || optId == 12 || optId == 13 || optId == 15 || optId == 17 || optId == 20 || optId == 21;
    }

    public static boolean isPetTierMetaOpt(int optId) {
        return optId == OPT_PET_GEAR_TIER || optId == OPT_PET_GEAR_REQ_LV || optId == OPT_QUALITY_PCT;
    }

    public static void recalculateUpgradedStats(PlayerAccount.ItemInst item) {
        ForgeSystem.repairLegacyForgedOptions(item);
    }

    /** Lấy danh sách chỉ số gốc hiện tại của trang bị (ưu tiên eq.baseOpts nếu đã từng bị phạt giảm gốc). */
    public static List<PlayerAccount.ItemOpt> getEffectiveBaseOptions(PlayerAccount.ItemInst eq) {
        PlayerAccount.ItemInst std = PlayerAccount.createStandardEquipItem(eq.templateId);
        if (eq.baseOpts == null || eq.baseOpts.isEmpty()) {
            if (!PetGearTierManager.isPetDedicatedEquip(eq.templateId)) return std.options;
            List<PlayerAccount.ItemOpt> out = new ArrayList<>(std.options.size());
            for (PlayerAccount.ItemOpt so : std.options) {
                if (!isPetTierMetaOpt(so.id)) out.add(so);
            }
            return out;
        }
        Map<Integer, Integer> overrideMap = new HashMap<>();
        for (PlayerAccount.ItemOpt bo : eq.baseOpts) {
            if (bo != null && !isPetTierMetaOpt(bo.id)) overrideMap.put(bo.id, bo.param);
        }
        List<PlayerAccount.ItemOpt> out = new ArrayList<>(std.options.size());
        for (PlayerAccount.ItemOpt so : std.options) {
            if (isPetTierMetaOpt(so.id)) continue;
            int val = overrideMap.getOrDefault(so.id, so.param);
            out.add(new PlayerAccount.ItemOpt(so.id, val));
        }
        return out;
    }

    /** Áp hình phạt giảm -10% vào toàn bộ dòng chỉ số gốc hiện tại của trang bị (giữ nguyên cấp cường hóa). */
    public static void applyFailBasePenalty10Pct(PlayerAccount.ItemInst eq) {
        if (eq == null || !isMain4ForgeEquip(eq.templateId)) return;
        if (PetGearTierManager.isPetDedicatedEquip(eq.templateId)) {
            PetGearTierManager.ensurePetTierOptions(eq);
        }
        List<PlayerAccount.ItemOpt> curBases = getEffectiveBaseOptions(eq);
        List<PlayerAccount.ItemOpt> penalized = new java.util.concurrent.CopyOnWriteArrayList<>();
        for (PlayerAccount.ItemOpt op : curBases) {
            int nextVal = isScalableBaseStatOpt(op.id) ? minus10PctHalfUp(op.param) : op.param;
            penalized.add(new PlayerAccount.ItemOpt(op.id, nextVal));
        }
        eq.baseOpts = penalized;
        if (PetGearTierManager.isPetDedicatedEquip(eq.templateId)) {
            PetGearTierManager.applyForgeFailPenaltyToQualityPct(eq);
        }
    }

    // ==================== 5 MÀU ĐÁ NGŨ SẮC & BỘ LỌC RÁC ====================
    public static int getStoneColor(int templateId) {
        if (templateId >= 145 && templateId <= 151) return 0; // Đỏ (HP)
        if (templateId >= 124 && templateId <= 130) return 1; // Xanh dương (KI)
        if (templateId >= 131 && templateId <= 137) return 2; // Vàng (SD)
        if (templateId >= 138 && templateId <= 144) return 3; // Cam (ST Chí mạng %)
        if (templateId >= 117 && templateId <= 123) return 4; // Xanh lá (Chí mạng %)
        return -1;
    }

    public static int getStoneLevel(int templateId) {
        if (templateId >= 145 && templateId <= 151) return templateId - 144;
        if (templateId >= 124 && templateId <= 130) return templateId - 123;
        if (templateId >= 131 && templateId <= 137) return templateId - 130;
        if (templateId >= 138 && templateId <= 144) return templateId - 137;
        if (templateId >= 117 && templateId <= 123) return templateId - 116;
        return 0;
    }

    public static int getStoneTemplateId(int color, int level) {
        int lv = Math.max(1, Math.min(7, level));
        switch (color) {
            case 0: return 144 + lv; // Đỏ: 145..151
            case 1: return 123 + lv; // Xanh dương: 124..130
            case 2: return 130 + lv; // Vàng: 131..137
            case 3: return 137 + lv; // Cam: 138..144
            case 4: return 116 + lv; // Xanh lá: 117..123
            default: return 145;
        }
    }

    public static int getMergeGoldForStoneLevel(int stoneLevel) {
        int idx = Math.max(1, Math.min(6, stoneLevel));
        return MERGE_STONE_GOLD[idx];
    }

    public static boolean isDeprecatedJunkForgeItem(int templateId) {
        if (templateId >= 110 && templateId <= 116) return true;
        if (templateId >= 163 && templateId <= 169) return true;
        if (templateId == 364 || templateId == 367 || templateId == 369) return true;
        return templateId == 214 || templateId == 215 || templateId == 218 || templateId == 278
            || templateId == 437 || templateId == 457;
    }

    public static int convertDeprecatedForgeItemId(int templateId) {
        if (templateId >= 110 && templateId <= 116) return 145 + (templateId - 110);
        if (templateId >= 163 && templateId <= 169) return 124 + (templateId - 163);
        if (templateId == 214 || templateId == 215) return ITEM_PROTECT_STONE;
        if (templateId == 218 || templateId == 457) return ITEM_AURORA_STONE;
        if (templateId == 364) return 134;
        if (templateId == 367) return 120;
        if (templateId == 369) return 141;
        if (templateId == 437) return ITEM_REMOVE_CHARM;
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

    public static int[] getStoneStat(int color, int lv) {
        int idx = Math.max(1, Math.min(7, lv)) - 1;
        switch (color) {
            case 0: return new int[] { 11, new int[]{ 1000, 2500, 5000, 8500, 13000, 18500, 25000 }[idx] };
            case 1: return new int[] { 12, new int[]{ 1000, 2500, 5000, 8500, 13000, 18500, 25000 }[idx] };
            case 2: return new int[] { 13, new int[]{ 60, 150, 300, 500, 750, 1050, 1400 }[idx] };
            case 3: return new int[] { 103 + idx, new int[]{ 5, 10, 15, 22, 30, 38, 45 }[idx] };
            case 4: return new int[] { 110 + idx, new int[]{ 2, 4, 7, 10, 13, 16, 20 }[idx] };
            default: return null;
        }
    }

    // ==================== PHIÊN LÀM VIỆC & TIỆN ÍCH TÚI ĐỒ ====================
    public static final class ForgeSession {
        public int upEquipIdx = -1;
        public int upMatIdx = -1;
        public int upMatQty = 0;
        public int upInsIdx = -1;
        public boolean upUserRemovedProtect = false;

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

    public static PlayerAccount.ItemInst getBagItem(PlayerAccount p, int idx) {
        if (p == null || idx < 0 || idx >= p.bagItems.length) return null;
        return p.bagItems[idx];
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

    public static void syncPlayerAfterForge(PlayerAccount p) {
        if (p == null || p.conn == null) return;
        p.recalcStats(false);
        p.save();
        PacketWriter.sendBagItems(p.conn, p);
        PacketWriter.sendCurrencies(p.conn, p);
        PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
    }
}
