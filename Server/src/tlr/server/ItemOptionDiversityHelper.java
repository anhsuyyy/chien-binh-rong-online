package tlr.server;

/**
 * Diversity stat accumulator & combat/utility hooks for 15 Item Options (version_item v179).
 */
public final class ItemOptionDiversityHelper {
    public static final int OPT_FLAT_MOB_ATK       = 14;
    public static final int OPT_FLAT_PIERCE        = 22;
    public static final int OPT_PCT_MOVE_SPEED     = 44;
    public static final int OPT_CRIT_DMG_TAKEN_RED = 49;
    public static final int OPT_BLIND_DUR_RED      = 50;
    public static final int OPT_LOW_HP_ATK20       = 70;
    public static final int OPT_CLAN_PROX_DEF      = 71;
    public static final int OPT_CDR_20             = 73;
    public static final int OPT_ABSORB_DMG_KI      = 74;
    public static final int OPT_CLAN_PROX_EXP      = 75;
    public static final int OPT_MOB_ATK_25         = 76;
    public static final int OPT_SOCOLA_DUR_RED     = 85;
    public static final int OPT_PCT_MOB_ATK        = 128;
    public static final int OPT_PET_TNSM_BONUS     = 129;
    public static final int OPT_PCT_CDR            = 130;

    public static final int CAP_PCT_MOB_ATK        = 60;
    public static final int CAP_FLAT_PIERCE        = 1500;
    public static final int CAP_PCT_MOVE_SPEED     = 30;
    public static final int CAP_CRIT_DMG_TAKEN_RED = 35;
    public static final int CAP_BLIND_DUR_RED      = 60;
    public static final int CAP_SOCOLA_DUR_RED     = 60;
    public static final int CAP_SKILL_CDR          = 25;
    public static final int CAP_PET_TNSM_BONUS     = 50;
    public static final int CAP_ABSORB_DMG_TO_KI   = 6;

    public static final double CLAN_PROXIMITY_RANGE_PX = 500.0;
    public static final long CLAN_PROX_DEF_PER_MATE    = 100L;
    public static final long CLAN_PROX_DEF_MAX         = 2_000L;
    public static final int CLAN_PROX_EXP_PER_MATE     = 2;
    public static final int CLAN_PROX_EXP_MAX          = 50;

    private ItemOptionDiversityHelper() {}

    /** Reusable Zero-GC holder stored on PlayerAccount and cleared during recalcStats(). */
    public static final class DiversityStats {
        public long flatMobAtk;
        public int pctMobAtk;          // cap 60
        public int flatPierce;         // cap 1500
        public int pctMoveSpeed;       // cap 30
        public int critDmgTakenRedPct; // cap 35
        public int blindDurRedPct;     // cap 60
        public int socolaDurRedPct;    // cap 60
        public int skillCdrPct;        // cap 25
        public int petTnsmBonusPct;    // cap 50
        public boolean lowHpAtkBoost20;
        public int absorbDmgToKiPct;   // cap 6
        public boolean clanProximityDef;
        public boolean clanProximityExp;

        public void reset() {
            flatMobAtk = 0L;
            pctMobAtk = 0;
            flatPierce = 0;
            pctMoveSpeed = 0;
            critDmgTakenRedPct = 0;
            blindDurRedPct = 0;
            socolaDurRedPct = 0;
            skillCdrPct = 0;
            petTnsmBonusPct = 0;
            lowHpAtkBoost20 = false;
            absorbDmgToKiPct = 0;
            clanProximityDef = false;
            clanProximityExp = false;
        }

        public void clampAll() {
            if (flatMobAtk < 0L) flatMobAtk = 0L;
            pctMobAtk = clampInt(pctMobAtk, CAP_PCT_MOB_ATK);
            flatPierce = clampInt(flatPierce, CAP_FLAT_PIERCE);
            pctMoveSpeed = clampInt(pctMoveSpeed, CAP_PCT_MOVE_SPEED);
            critDmgTakenRedPct = clampInt(critDmgTakenRedPct, CAP_CRIT_DMG_TAKEN_RED);
            blindDurRedPct = clampInt(blindDurRedPct, CAP_BLIND_DUR_RED);
            socolaDurRedPct = clampInt(socolaDurRedPct, CAP_SOCOLA_DUR_RED);
            skillCdrPct = clampInt(skillCdrPct, CAP_SKILL_CDR);
            petTnsmBonusPct = clampInt(petTnsmBonusPct, CAP_PET_TNSM_BONUS);
            absorbDmgToKiPct = clampInt(absorbDmgToKiPct, CAP_ABSORB_DMG_TO_KI);
        }
    }

    private static int clampInt(int v, int max) {
        return v <= 0 ? 0 : Math.min(max, v);
    }

    public static void accumulateOption(DiversityStats ds, int optId, int param) {
        if (ds == null) return;
        int p = Math.max(0, param);
        switch (optId) {
            case OPT_FLAT_MOB_ATK:       ds.flatMobAtk += p; break;
            case OPT_FLAT_PIERCE:        ds.flatPierce += p; break;
            case OPT_PCT_MOVE_SPEED:     ds.pctMoveSpeed += p; break;
            case OPT_CRIT_DMG_TAKEN_RED: ds.critDmgTakenRedPct += p; break;
            case OPT_BLIND_DUR_RED:      ds.blindDurRedPct += p; break;
            case OPT_LOW_HP_ATK20:       ds.lowHpAtkBoost20 = true; break;
            case OPT_CLAN_PROX_DEF:      ds.clanProximityDef = true; break;
            case OPT_CDR_20:             ds.skillCdrPct += 20; break;
            case OPT_ABSORB_DMG_KI:      ds.absorbDmgToKiPct += 2; break;
            case OPT_CLAN_PROX_EXP:      ds.clanProximityExp = true; break;
            case OPT_MOB_ATK_25:         ds.pctMobAtk += 25; break;
            case OPT_SOCOLA_DUR_RED:     ds.socolaDurRedPct += p; break;
            case OPT_PCT_MOB_ATK:        ds.pctMobAtk += p; break;
            case OPT_PET_TNSM_BONUS:     ds.petTnsmBonusPct += p; break;
            case OPT_PCT_CDR:            ds.skillCdrPct += p; break;
            default: return;
        }
        ds.clampAll();
    }

    public static int getFlatPierce(PlayerAccount p) {
        if (p == null || p.isBoss || p.diversityStats == null) return 0;
        return clampInt(p.diversityStats.flatPierce, CAP_FLAT_PIERCE);
    }

    public static long applyPvEMobBonus(PlayerAccount p, long baseDmg, long now) {
        if (p == null || p.isBoss || baseDmg <= 0L) return baseDmg;
        DiversityStats ds = p.diversityStats;
        long flatBonus = (ds != null ? Math.max(0L, ds.flatMobAtk) : 0L)
            + ConsumableBuffDiversityHelper.getActiveFlatMobAtk(p, now);
        int pctBonus = (ds != null ? clampInt(ds.pctMobAtk, CAP_PCT_MOB_ATK) : 0)
            + ConsumableBuffDiversityHelper.getActivePctMobAtk(p, now);
        if (flatBonus == 0L && pctBonus == 0) return baseDmg;
        long sum = (baseDmg > Long.MAX_VALUE - flatBonus) ? Long.MAX_VALUE : (baseDmg + flatBonus);
        return pctBonus <= 0 ? sum : Math.max(1L, Math.round(sum * (1.0 + pctBonus / 100.0)));
    }

    public static long applyLowHpAtkBoost(PlayerAccount p, long dmg) {
        if (p == null || p.isBoss || dmg <= 0L || p.diversityStats == null) return dmg;
        if (p.diversityStats.lowHpAtkBoost20 && p.hp > 0L && p.maxHp > 0L && p.hp * 2L < p.maxHp) {
            return Math.max(1L, Math.round(dmg * 1.20));
        }
        return dmg;
    }

    public static long applyCritDmgTakenReduction(PlayerAccount victim, long dmg, boolean wasCrit) {
        if (!wasCrit || victim == null || victim.isBoss || dmg <= 0L || victim.diversityStats == null) return dmg;
        int red = clampInt(victim.diversityStats.critDmgTakenRedPct, CAP_CRIT_DMG_TAKEN_RED);
        if (red <= 0) return dmg;
        return Math.max(1L, Math.round(dmg * (100 - red) / 100.0));
    }

    public static long reduceBlindDurationMs(PlayerAccount victim, long baseMs) {
        if (baseMs <= 0L) return 0L;
        if (victim == null || victim.isBoss || victim.diversityStats == null) return baseMs;
        int red = clampInt(victim.diversityStats.blindDurRedPct, CAP_BLIND_DUR_RED);
        if (red <= 0) return baseMs;
        long scaled = Math.round(baseMs * (100 - red) / 100.0);
        return Math.min(baseMs, Math.max(800L, scaled));
    }

    public static long reduceSocolaDurationMs(PlayerAccount victim, long baseMs) {
        if (baseMs <= 0L) return 0L;
        if (victim == null || victim.isBoss || victim.diversityStats == null) return baseMs;
        int red = clampInt(victim.diversityStats.socolaDurRedPct, CAP_SOCOLA_DUR_RED);
        if (red <= 0) return baseMs;
        long scaled = Math.round(baseMs * (100 - red) / 100.0);
        return Math.min(baseMs, Math.max(2000L, scaled));
    }

    public static long applySkillCooldownReduction(PlayerAccount p, long baseCdMs) {
        if (baseCdMs <= 0L || p == null || p.isBoss || p.diversityStats == null) return baseCdMs;
        int cdr = clampInt(p.diversityStats.skillCdrPct, CAP_SKILL_CDR);
        if (cdr <= 0) return baseCdMs;
        long scaled = Math.round(baseCdMs * (100 - cdr) / 100.0);
        return Math.min(baseCdMs, Math.max(300L, scaled));
    }

    public static void applyAbsorbDmgToKi(PlayerAccount victim, long dmgTaken) {
        if (victim == null || victim.isBoss || dmgTaken <= 0L || victim.hp <= 0L || victim.maxMp <= 0L) return;
        DiversityStats ds = victim.diversityStats;
        if (ds == null) return;
        int pct = clampInt(ds.absorbDmgToKiPct, CAP_ABSORB_DMG_TO_KI);
        if (pct <= 0 || victim.mp >= victim.maxMp) return;
        long restore = (dmgTaken <= Long.MAX_VALUE / pct)
            ? Math.max(1L, (dmgTaken * pct) / 100L)
            : Math.max(1L, Math.round(dmgTaken * (pct / 100.0)));
        victim.mp = Math.min(victim.maxMp, Math.max(0L, victim.mp) + restore);
    }

    public static int getPetTnsmBonusPct(PlayerAccount master) {
        if (master == null || master.isBoss || master.diversityStats == null) return 0;
        return clampInt(master.diversityStats.petTnsmBonusPct, CAP_PET_TNSM_BONUS);
    }

    public static int computeEffectiveSpeed(int baseSpeed, PlayerAccount p) {
        if (baseSpeed <= 0 || p == null || p.isBoss || p.diversityStats == null) return baseSpeed;
        int pct = clampInt(p.diversityStats.pctMoveSpeed, CAP_PCT_MOVE_SPEED);
        if (pct <= 0) return baseSpeed;
        return Math.max(1, (int) Math.round(baseSpeed * (1.0 + pct / 100.0)));
    }

    public static long computeEffectiveSpeed(long baseSpeed, PlayerAccount p) {
        if (baseSpeed <= 0L || p == null || p.isBoss || p.diversityStats == null) return baseSpeed;
        int pct = clampInt(p.diversityStats.pctMoveSpeed, CAP_PCT_MOVE_SPEED);
        if (pct <= 0) return baseSpeed;
        return Math.max(1L, Math.round(baseSpeed * (1.0 + pct / 100.0)));
    }

    public static int countNearbyAliveClanmates(GameWorld.ZoneInstance z, PlayerAccount p) {
        if (z == null || p == null || p.isBoss || p.hp <= 0L || p.clanId <= 0) return 0;
        double maxDistSq = CLAN_PROXIMITY_RANGE_PX * CLAN_PROXIMITY_RANGE_PX;
        int count = 0;
        for (PlayerAccount other : z.players) {
            if (other == null || other == p || other.isBoss) continue;
            if (other.clanId != p.clanId || other.hp <= 0L) continue;
            if (other.conn != null && !other.conn.isConnected()) continue;
            double dx = other.x - p.x;
            double dy = other.y - p.y;
            if (dx * dx + dy * dy <= maxDistSq) count++;
        }
        return count;
    }

    public static long getClanProximityDefBonus(GameWorld.ZoneInstance z, PlayerAccount p) {
        if (p == null || p.isBoss || p.clanId <= 0) return 0L;
        boolean enabled = (p.diversityStats != null && p.diversityStats.clanProximityDef)
            || hasClanSkillUnlocked(p, 1);
        if (!enabled) return 0L;
        int mates = countNearbyAliveClanmates(z, p);
        return mates <= 0 ? 0L : Math.min(CLAN_PROX_DEF_MAX, mates * CLAN_PROX_DEF_PER_MATE);
    }

    public static int getClanProximityExpPct(GameWorld.ZoneInstance z, PlayerAccount p) {
        if (p == null || p.isBoss || p.clanId <= 0) return 0;
        boolean enabled = (p.diversityStats != null && p.diversityStats.clanProximityExp)
            || hasClanSkillUnlocked(p, 0);
        if (!enabled) return 0;
        int mates = countNearbyAliveClanmates(z, p);
        return mates <= 0 ? 0 : Math.min(CLAN_PROX_EXP_MAX, mates * CLAN_PROX_EXP_PER_MATE);
    }

    private static boolean hasClanSkillUnlocked(PlayerAccount p, int slotIdx) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || p.clanId <= 0) return false;
        ClanDataStore.ClanRecord clan = ClanDataStore.CLANS_BY_ID.get(p.clanId);
        if (clan == null) return false;
        int[] tiers = clan.skillTiers;
        return tiers != null && slotIdx >= 0 && slotIdx < tiers.length && tiers[slotIdx] > 0;
    }
}
