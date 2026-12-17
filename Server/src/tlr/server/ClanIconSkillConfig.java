package tlr.server;

/**
 * Cấu hình Biểu tượng Bang 3 Bậc (quyết định nội tại riêng từng Biểu tượng + sức mạnh 5 Kỹ năng Bang),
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

    // Chỉ số bổ trợ phẳng theo Bậc Biểu tượng (B1/B2/B3) cho Kỹ năng 2..5
    public static final int[] SKILL_FLAT_HP_KI_BY_TIER  = { 0, 2_000, 5_000, 10_000 }; // Ô 2: +HP & +KI
    public static final int[] SKILL_FLAT_ATK_BY_TIER    = { 0,   150,   350,    700 }; // Ô 3: +Sức đánh
    public static final int[] SKILL_CRIT_DMG_BY_TIER    = { 0,     2,     4,      6 }; // Ô 4: +% ST Chí mạng
    public static final int[] SKILL_FLAT_DEF_BY_TIER    = { 0,   100,   200,    400 }; // Ô 5: +Giáp

    /** Tổng hợp nội tại riêng của Biểu tượng Bang & phần thưởng phẳng/hào quang của 5 Kỹ năng Bang. */
    public static final class ClanPassiveBonus {
        public long flatHp;
        public long flatMp;
        public long flatAtk;
        public long flatDef;
        public int expPct;
        public int goldPct;
        public int critDmgPct;
        public int regen30sPct;
        public int piercePct;
        public int reflectPct;
        public boolean clanProximityDef;
        public boolean clanProximityExp;

        public void reset() {
            flatHp = flatMp = flatAtk = flatDef = 0L;
            expPct = goldPct = critDmgPct = regen30sPct = piercePct = reflectPct = 0;
            clanProximityDef = false;
            clanProximityExp = false;
        }
    }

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

    public static void accumulateIconPassive(int iconId, ClanPassiveBonus out) {
        if (out == null) return;
        switch (iconId) {
            case 2: // #298 Porunga (B3)
                out.flatHp += 8_000L; out.flatMp += 8_000L; out.regen30sPct += 4;
                break;
            case 3: // #299 Hirudegarn (B2)
                out.flatHp += 5_000L; out.flatMp += 5_000L; out.flatDef += 150L;
                break;
            case 4: // #300 Cell Max (B3)
                out.flatAtk += 800L; out.piercePct += 6;
                break;
            case 5: // #301 Oozaru (B2)
                out.flatAtk += 450L; out.critDmgPct += 4;
                break;
            case 6: // #314 Cỏ 4 lá (B1)
                out.flatAtk += 150L; out.goldPct += 5;
                break;
            case 7: // #313 BA (B3)
                out.flatHp += 6_000L; out.flatDef += 300L; out.reflectPct += 6;
                break;
            case 1: // #302 Mầm xanh (B1)
            default:
                out.flatHp += 2_000L; out.expPct += 5;
                break;
        }
    }

    public static void applyMemberPassiveToEquipBonus(int clanId, PlayerAccount.EquipBonus eb,
                                                    ItemOptionDiversityHelper.DiversityStats ds) {
        if (clanId <= 0 || eb == null) return;
        ClanDataStore.ClanRecord clan = ClanDataStore.CLANS_BY_ID.get(clanId);
        if (clan == null) return;
        ClanPassiveBonus cp = computeMemberPassiveBonus(clan);
        eb.flatHp += cp.flatHp; eb.flatMp += cp.flatMp; eb.flatAtk += cp.flatAtk; eb.flatDef += cp.flatDef;
        eb.expPct += cp.expPct; eb.goldPct += cp.goldPct; eb.critDmgTenths += cp.critDmgPct * 10;
        eb.regen30sHpPct += cp.regen30sPct; eb.regen30sKiPct += cp.regen30sPct;
        eb.pierceMeleePct += cp.piercePct; eb.pierceKiPct += cp.piercePct; eb.reflectPct += cp.reflectPct;
        if (ds != null) { ds.clanProximityDef |= cp.clanProximityDef; ds.clanProximityExp |= cp.clanProximityExp; }
    }

    public static ClanPassiveBonus computeMemberPassiveBonus(ClanDataStore.ClanRecord clan) {
        ClanPassiveBonus bonus = new ClanPassiveBonus();
        computeMemberPassiveBonus(clan, bonus);
        return bonus;
    }

    public static void computeMemberPassiveBonus(ClanDataStore.ClanRecord clan, ClanPassiveBonus out) {
        if (out == null) return;
        out.reset();
        if (clan == null) return;
        accumulateIconPassive(clan.iconId, out);
        int tier = getIconTier(clan.iconId);
        if (isSkillUnlocked(clan, 0)) out.clanProximityExp = true;
        if (isSkillUnlocked(clan, 1)) {
            int hpKi = SKILL_FLAT_HP_KI_BY_TIER[tier];
            out.flatHp += hpKi;
            out.flatMp += hpKi;
            out.clanProximityDef = true;
        }
        if (isSkillUnlocked(clan, 2)) out.flatAtk += SKILL_FLAT_ATK_BY_TIER[tier];
        if (isSkillUnlocked(clan, 3)) out.critDmgPct += SKILL_CRIT_DMG_BY_TIER[tier];
        if (isSkillUnlocked(clan, 4)) out.flatDef += SKILL_FLAT_DEF_BY_TIER[tier];
    }

    private static boolean isSkillUnlocked(ClanDataStore.ClanRecord clan, int slotIdx) {
        int[] tiers = clan.skillTiers;
        if (tiers != null && slotIdx < tiers.length && tiers[slotIdx] > 0) return true;
        return clan.skills != null && slotIdx < clan.skills.size() && clan.skills.get(slotIdx).level > 0;
    }
}
