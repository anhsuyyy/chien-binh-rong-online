package tlr.server;

import java.util.*;

/**
 * Phân loại toàn bộ 85 Cải trang (type=6) theo 5 Archetype chuyên biệt + T1 Tân Thủ (Archetype 6):
 *  - ARCH_WARRIOR (1): Chiến Binh / Bùng Nổ SĐ
 *  - ARCH_TANK    (2): Tank / Giáp / Phản Đòn
 *  - ARCH_MAGE    (3): Pháp Sư KI / Hồi Chiêu
 *  - ARCH_FARMER  (4): Nông Dân / Săn Quái / Up Đệ
 *  - ARCH_ASSASSIN(5): Sát Thủ / Hút Máu / Kháng CC
 */
public final class CostumeArchetypeCatalog {
    public static final int ARCH_WARRIOR  = 1;
    public static final int ARCH_TANK     = 2;
    public static final int ARCH_MAGE     = 3;
    public static final int ARCH_FARMER   = 4;
    public static final int ARCH_ASSASSIN = 5;

    static final int FLAG_ALT_CRIT_DMG     = 1 << 0; // A1: +STCM (opt 18) thay cho +CM (opt 83)
    static final int FLAG_DESPERATION      = 1 << 1; // A1 T3B: thêm +20% SĐ khi dưới 50% HP (opt 70)
    static final int FLAG_TANK_REDUCE_CDMG = 1 << 2; // A2: Giảm %STCM nhận (opt 49) thay cho Phản ST (opt 23)
    static final int FLAG_MAGE_ABSORB_KI   = 1 << 3; // A3: Hấp thụ 2% ST thành KI (opt 74) thay cho giảm hồi chiêu (opt 130)
    static final int FLAG_FARM_MENTOR      = 1 << 4; // A4: thêm +% TNSM cho Đệ tử (opt 129)
    static final int FLAG_ASSASSIN_CHOCO   = 1 << 5; // A5: Giảm % Sôcôla (opt 85) thay cho Giảm % Mù (opt 50)

    private static final int[] WAR_FLAT_ATK = {350, 800, 1500, 2200};
    private static final int[] WAR_PCT_ATK  = {12, 18, 22, 26};
    private static final int[] WAR_PCT_HPKI = {10, 16, 20, 24};
    private static final int[] WAR_PCT_CM   = {2, 4, 6, 8};
    private static final int[] WAR_PCT_STCM = {5, 10, 14, 18};

    private static final int[] TNK_FLAT_HP  = {4000, 10000, 20000, 30000};
    private static final int[] TNK_FLAT_DEF = {120, 250, 400, 550};
    private static final int[] TNK_PCT_HP   = {18, 28, 34, 38};
    private static final int[] TNK_PCT_KI   = {12, 18, 22, 26};
    private static final int[] TNK_PCT_ATK  = {8, 12, 15, 17};
    private static final int[] TNK_PCT_REF  = {5, 8, 12, 15};
    private static final int[] TNK_PCT_RCM  = {8, 12, 16, 20};

    private static final int[] MAG_FLAT_KI  = {4000, 10000, 20000, 30000};
    private static final int[] MAG_PCT_KI   = {18, 28, 34, 38};
    private static final int[] MAG_PCT_HP   = {12, 18, 22, 26};
    private static final int[] MAG_PCT_ATK  = {10, 14, 18, 20};
    private static final int[] MAG_PCT_PRC  = {5, 8, 12, 15};
    private static final int[] MAG_PCT_CDR  = {5, 8, 12, 15};

    private static final int[] FRM_FLAT_MOB = {500, 1000, 1800, 2500};
    private static final int[] FRM_PCT_MOB  = {8, 12, 16, 20};
    private static final int[] FRM_PCT_HPKI = {10, 15, 17, 18};
    private static final int[] FRM_PCT_ATK  = {10, 12, 14, 16};
    private static final int[] FRM_PCT_GOLD = {12, 18, 24, 30};
    private static final int[] FRM_PCT_SPD  = {8, 12, 15, 20};
    private static final int[] FRM_PCT_PET  = {10, 15, 20, 25};

    private static final int[] ASN_FLAT_ATK = {300, 700, 1200, 1800};
    private static final int[] ASN_PCT_ATK  = {12, 16, 20, 24};
    private static final int[] ASN_PCT_HPKI = {10, 16, 20, 24};
    private static final int[] ASN_PCT_DDG  = {4, 6, 9, 12};
    private static final int[] ASN_PCT_LCH  = {5, 8, 12, 15};
    private static final int[] ASN_PCT_CC   = {20, 30, 40, 50};

    private static final class Entry {
        final int tierIdx, tier, gemPrice, archetype, flags;
        final boolean coldResist;
        final ExtendedEquipManager.CostumeSpec spec;

        Entry(int tierIdx, int gemPrice, int archetype, int flags) {
            this.tierIdx = tierIdx;
            this.tier = (tierIdx == 0) ? 1 : (tierIdx == 1 ? 2 : 3);
            this.gemPrice = gemPrice;
            this.archetype = archetype;
            this.flags = flags;
            this.coldResist = (tierIdx >= 1);
            this.spec = new ExtendedEquipManager.CostumeSpec(
                this.tier, calcSpecAtkPct(tierIdx, archetype), calcSpecHpKiPct(tierIdx, archetype), gemPrice, this.coldResist);
        }
    }

    private static final Map<Integer, Entry> ENTRIES = new HashMap<>(96);
    private static final Entry FALLBACK_ENTRY = new Entry(0, 80, ARCH_WARRIOR, 0);

    static {
        // --- Bậc 1 (80 Ngọc, không kháng lạnh, có đủ chỉ số phẳng Tân Thủ Bậc 1 — 17 cải trang) ---
        reg(0, 80, ARCH_FARMER,   0,               157, 158, 159, 261, 262, 396);
        reg(0, 80, ARCH_FARMER,   FLAG_FARM_MENTOR, 397);
        reg(0, 80, ARCH_WARRIOR,  0,               160);
        reg(0, 80, ARCH_WARRIOR,  FLAG_ALT_CRIT_DMG, 161);
        reg(0, 80, ARCH_TANK,     0,               377);
        reg(0, 80, ARCH_ASSASSIN, 0,               269, 270, 375, 413, 491);
        reg(0, 80, ARCH_ASSASSIN, FLAG_ASSASSIN_CHOCO, 277, 490);

        // --- Bậc 2 (200 Ngọc, kháng lạnh — 30 cải trang) ---
        reg(1, 200, ARCH_MAGE,     0,               152, 153, 154, 496, 497);
        reg(1, 200, ARCH_MAGE,     FLAG_MAGE_ABSORB_KI, 386);
        reg(1, 200, ARCH_ASSASSIN, 0,               208, 209, 212, 387, 469, 470, 475);
        reg(1, 200, ARCH_ASSASSIN, FLAG_ASSASSIN_CHOCO, 210, 263, 467, 468);
        reg(1, 200, ARCH_TANK,     0,               211, 381, 471, 472, 494);
        reg(1, 200, ARCH_TANK,     FLAG_TANK_REDUCE_CDMG, 280, 473);
        reg(1, 200, ARCH_WARRIOR,  0,               253, 487);
        reg(1, 200, ARCH_WARRIOR,  FLAG_ALT_CRIT_DMG, 465, 488);
        reg(1, 200, ARCH_FARMER,   FLAG_FARM_MENTOR, 426, 431);

        // --- Bậc 3A (400 Ngọc, kháng lạnh — 17 cải trang) ---
        reg(2, 400, ARCH_WARRIOR,  0,               404, 406, 492);
        reg(2, 400, ARCH_WARRIOR,  FLAG_ALT_CRIT_DMG, 310, 311, 405);
        reg(2, 400, ARCH_TANK,     0,               474, 495);
        reg(2, 400, ARCH_TANK,     FLAG_TANK_REDUCE_CDMG, 281, 476, 501);
        reg(2, 400, ARCH_MAGE,     0,               408);
        reg(2, 400, ARCH_ASSASSIN, 0,               407);
        reg(2, 400, ARCH_ASSASSIN, FLAG_ASSASSIN_CHOCO, 264, 477, 498, 499);

        // --- Bậc 3B (450 / 480 / 500 Ngọc, kháng lạnh — 21 cải trang) ---
        reg(3, 450, ARCH_WARRIOR,  FLAG_ALT_CRIT_DMG | FLAG_DESPERATION, 312);
        reg(3, 450, ARCH_TANK,     0,               483, 489);
        reg(3, 450, ARCH_TANK,     FLAG_TANK_REDUCE_CDMG, 329, 409);
        reg(3, 450, ARCH_ASSASSIN, FLAG_ASSASSIN_CHOCO, 380, 411);
        reg(3, 480, ARCH_TANK,     0,               484);
        reg(3, 500, ARCH_WARRIOR,  FLAG_DESPERATION, 480, 493);
        reg(3, 500, ARCH_WARRIOR,  FLAG_ALT_CRIT_DMG | FLAG_DESPERATION, 466);
        reg(3, 500, ARCH_TANK,     0,               485, 486);
        reg(3, 500, ARCH_TANK,     FLAG_TANK_REDUCE_CDMG, 502);
        reg(3, 500, ARCH_MAGE,     0,               479, 481, 504);
        reg(3, 500, ARCH_MAGE,     FLAG_MAGE_ABSORB_KI, 500, 503);
        reg(3, 500, ARCH_ASSASSIN, 0,               482);
        reg(3, 500, ARCH_ASSASSIN, FLAG_ASSASSIN_CHOCO, 478);
    }

    private CostumeArchetypeCatalog() {}

    private static void reg(int tierIdx, int gemPrice, int archetype, int flags, int... ids) {
        Entry e = new Entry(tierIdx, gemPrice, archetype, flags);
        for (int id : ids) ENTRIES.put(id, e);
    }

    private static int calcSpecAtkPct(int t, int arch) {
        switch (arch) {
            case ARCH_WARRIOR:  return WAR_PCT_ATK[t];
            case ARCH_TANK:     return TNK_PCT_ATK[t];
            case ARCH_MAGE:     return MAG_PCT_ATK[t];
            case ARCH_FARMER:   return FRM_PCT_ATK[t];
            case ARCH_ASSASSIN: return ASN_PCT_ATK[t];
            default:            return WAR_PCT_ATK[t];
        }
    }

    private static int calcSpecHpKiPct(int t, int arch) {
        switch (arch) {
            case ARCH_WARRIOR:  return WAR_PCT_HPKI[t];
            case ARCH_TANK:     return TNK_PCT_HP[t];
            case ARCH_MAGE:     return MAG_PCT_KI[t];
            case ARCH_FARMER:   return FRM_PCT_HPKI[t];
            case ARCH_ASSASSIN: return ASN_PCT_HPKI[t];
            default:            return WAR_PCT_HPKI[t];
        }
    }

    public static ExtendedEquipManager.CostumeSpec getCostumeSpec(int templateId) {
        return ENTRIES.getOrDefault(templateId, FALLBACK_ENTRY).spec;
    }

    public static boolean containsCostumeId(int templateId) {
        return ENTRIES.containsKey(templateId);
    }

    public static void populateCostumeOptions(PlayerAccount.ItemInst it, int templateId) {
        if (it == null) return;
        Entry e = ENTRIES.getOrDefault(templateId, FALLBACK_ENTRY);
        int t = e.tierIdx;
        int f = e.flags;
        List<PlayerAccount.ItemOpt> opts = it.options;
        switch (e.archetype) {
            case ARCH_WARRIOR:
                if (t == 0) addStarterFlat(opts, 3500, 3500, WAR_FLAT_ATK[0], 90);
                else addOpt(opts, 13, WAR_FLAT_ATK[t]);
                addOpt(opts, 43, WAR_PCT_ATK[t]);
                addOpt(opts, 41, WAR_PCT_HPKI[t]);
                addOpt(opts, 42, WAR_PCT_HPKI[t]);
                addOpt(opts, (f & FLAG_ALT_CRIT_DMG) != 0 ? 18 : 83,
                    (f & FLAG_ALT_CRIT_DMG) != 0 ? WAR_PCT_STCM[t] : WAR_PCT_CM[t]);
                if (t == 3 && (f & FLAG_DESPERATION) != 0) addOpt(opts, 70, 1);
                break;
            case ARCH_TANK:
                if (t == 0) addStarterFlat(opts, TNK_FLAT_HP[0], 3000, 250, TNK_FLAT_DEF[0]);
                else { addOpt(opts, 11, TNK_FLAT_HP[t]); addOpt(opts, 15, TNK_FLAT_DEF[t]); }
                addOpt(opts, 41, TNK_PCT_HP[t]);
                addOpt(opts, 42, TNK_PCT_KI[t]);
                addOpt(opts, 43, TNK_PCT_ATK[t]);
                addOpt(opts, (f & FLAG_TANK_REDUCE_CDMG) != 0 ? 49 : 23,
                    (f & FLAG_TANK_REDUCE_CDMG) != 0 ? TNK_PCT_RCM[t] : TNK_PCT_REF[t]);
                break;
            case ARCH_MAGE:
                if (t == 0) addStarterFlat(opts, 3000, MAG_FLAT_KI[0], 280, 80);
                else addOpt(opts, 12, MAG_FLAT_KI[t]);
                addOpt(opts, 42, MAG_PCT_KI[t]);
                addOpt(opts, 41, MAG_PCT_HP[t]);
                addOpt(opts, 43, MAG_PCT_ATK[t]);
                addOpt(opts, 120, MAG_PCT_PRC[t]);
                if ((f & FLAG_MAGE_ABSORB_KI) != 0) addOpt(opts, 74, 1);
                else addOpt(opts, 130, MAG_PCT_CDR[t]);
                break;
            case ARCH_FARMER:
                if (t == 0) addStarterFlat(opts, 3500, 3500, 300, 90);
                addOpt(opts, 14, FRM_FLAT_MOB[t]);
                addOpt(opts, 128, FRM_PCT_MOB[t]);
                addOpt(opts, 41, FRM_PCT_HPKI[t]);
                addOpt(opts, 42, FRM_PCT_HPKI[t]);
                addOpt(opts, 43, FRM_PCT_ATK[t]);
                addOpt(opts, 28, FRM_PCT_GOLD[t]);
                addOpt(opts, 44, FRM_PCT_SPD[t]);
                if ((f & FLAG_FARM_MENTOR) != 0) addOpt(opts, 129, FRM_PCT_PET[t]);
                break;
            case ARCH_ASSASSIN:
                if (t == 0) addStarterFlat(opts, 3200, 3200, ASN_FLAT_ATK[0], 90);
                else addOpt(opts, 13, ASN_FLAT_ATK[t]);
                addOpt(opts, 43, ASN_PCT_ATK[t]);
                addOpt(opts, 41, ASN_PCT_HPKI[t]);
                addOpt(opts, 42, ASN_PCT_HPKI[t]);
                addOpt(opts, 88, ASN_PCT_DDG[t]);
                addOpt(opts, 89, ASN_PCT_LCH[t]);
                addOpt(opts, (f & FLAG_ASSASSIN_CHOCO) != 0 ? 85 : 50, ASN_PCT_CC[t]);
                break;
        }
    }

    private static void addStarterFlat(List<PlayerAccount.ItemOpt> opts, int hp, int ki, int atk, int def) {
        addOpt(opts, 11, hp);
        addOpt(opts, 12, ki);
        addOpt(opts, 13, atk);
        addOpt(opts, 15, def);
    }

    private static void addOpt(List<PlayerAccount.ItemOpt> opts, int id, int val) {
        opts.add(new PlayerAccount.ItemOpt(id, val));
    }
}
