package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

import static tlr.server.GameWorld.*;
import static tlr.server.CombatDamageEngine.*;

/**
 * Thực thi Đấm Cận Chiến (#1 Dragon, #38 Demon, #39 Galick) & 3 Chưởng V2 (#33 Kamejoko, #34 Masenko, #35 Antomic).
 */
public final class BasicAttackBeamSkills {
    private BasicAttackBeamSkills() {}

    private static final int[] EARTH_PREP_GROUND_MS = {120, 160, 260, 280, 440, 380, 450};
    private static final int[] EARTH_PREP_AIR_MS    = {120, 160, 200, 280, 240, 220, 260};
    private static final int[] NAMEK_PREP_GROUND_MS = {110, 260, 260, 280, 280, 280, 240};
    private static final int[] NAMEK_PREP_AIR_MS    = {110, 160, 120, 160, 210, 240, 240};
    private static final int[] XAYDA_PREP_GROUND_MS = {160, 190, 240, 220, 220, 300, 420};
    private static final int[] XAYDA_PREP_AIR_MS    = {160, 190, 170, 170, 220, 220, 240};

    /** Đồng bộ thời điểm nổ sát thương Chưởng V2 với Client V2SkillEngine (trừ 20ms đệm 1 frame/ping). */
    static int computeV2BeamImpactDelayMs(int skillId, int clampedLv, boolean isFlying,
                                          float casterX, float casterY, float targetX, float targetY) {
        int lv = Math.max(1, Math.min(7, clampedLv));
        int idx = lv - 1;
        int prepMs;
        if (skillId == 34) {
            prepMs = isFlying ? NAMEK_PREP_AIR_MS[idx] : NAMEK_PREP_GROUND_MS[idx];
        } else if (skillId == 35) {
            prepMs = isFlying ? XAYDA_PREP_AIR_MS[idx] : XAYDA_PREP_GROUND_MS[idx];
        } else {
            prepMs = isFlying ? EARTH_PREP_AIR_MS[idx] : EARTH_PREP_GROUND_MS[idx];
        }
        float dartScale = (lv <= 3) ? 0.40f : (lv <= 6 ? 0.70f : 1.00f);
        double launchPx = 142.0 * dartScale;
        double distPx = Math.hypot(targetX - casterX, targetY - casterY);
        if (!Double.isFinite(distPx)) return Math.max(0, prepMs + 33 - 20);
        int flightMs = (launchPx >= distPx - 15.0)
            ? 33
            : (int) Math.round(((distPx - launchPx) / 1550.0) * 1000.0);
        flightMs = Math.max(33, Math.min(600, flightMs));
        return Math.max(0, prepMs + flightMs - 20);
    }

    static boolean tryExecute(ZoneInstance z, PlayerAccount p, int skillId, int learnedLv, int clampedLv,
                               DataMain.SkillLevelDef lvDef, int dmgPct, long mpCost, int targetType, int targetId, long now) {
        switch (skillId) {
            case 1: case 38: case 39: case 2: case 8: case 10: case 11: case 14: {
                float splashRadius = 0f;
                int effPct = dmgPct;
                int impactDropDelayMs = 0;
                if (WorldConfig.isPlayerMeleeSkill(skillId)) {
                    // Reads live Studio-configured damagePercent from version_skill (NRO defaults: Dragon 100->160%, Demon 95->155%, Galick 110->170%)!
                    if (lvDef != null && lvDef.damagePercent > 0) {
                        effPct = lvDef.damagePercent;
                    } else if (skillId == 38) {
                        effPct = 85 + clampedLv * 10;
                    } else if (skillId == 39) {
                        effPct = 100 + clampedLv * 10;
                    } else {
                        effPct = 90 + clampedLv * 10;
                    }
                    splashRadius = 0f; // Authentic NRO: Biến khỉ đấm đơn mục tiêu, không lan sang mục tiêu cạnh bên!
                    impactDropDelayMs = 0;
                } else if (skillId == 2) {
                    // Kamejoko: reads live Studio-configured damagePercent from version_skill!
                    effPct = dmgPct;
                    impactDropDelayMs = 450 + clampedLv * 65;
                } else if (skillId == 8) {
                    // Antomic: reads live Studio-configured damagePercent from version_skill!
                    splashRadius = 0f;
                    impactDropDelayMs = p.isMonkey ? 920 : (400 + clampedLv * 65);
                } else if (skillId == 14) {
                    // Masenko: reads live Studio-configured damagePercent from version_skill!
                    effPct = dmgPct;
                    impactDropDelayMs = 340 + clampedLv * 30;
                } else if (skillId == 10) {
                    splashRadius = 300f;
                    effPct = Math.max(100, dmgPct);
                    impactDropDelayMs = 350;
                } else {
                    splashRadius = 240f;
                    impactDropDelayMs = 350;
                }
                executeStandardAttack(z, p, skillId, targetType, targetId, effPct, splashRadius, impactDropDelayMs);
                break;
            }
            case 33: case 34: case 35: {
                // V2 Energy Waves (#33 Kamejoko V2, #34 Masenko V2, #35 Antomic V2):
                // Reads live damage %, MP, cooldown, and range directly from Studio-editable version_skill!
                executeV2WaveAttack(z, p, skillId, clampedLv, targetType, targetId, dmgPct);
                break;
            }

            default:
                return false;
        }
        return true;
    }

    static void executeStandardAttack(ZoneInstance z, PlayerAccount p, int skillId, int targetType, int targetId, int dmgPct, float splashRadius, int impactDropDelayMs) {
        executeStandardAttack(z, p, skillId, targetType, targetId, dmgPct, splashRadius, impactDropDelayMs, false);
    }

    static void executeStandardAttack(ZoneInstance z, PlayerAccount p, int skillId, int targetType, int targetId, int dmgPct, float splashRadius, int impactDropDelayMs, boolean skipRangeCheck) {
        int learnedLv = Math.max(1, p.skills.getOrDefault(skillId, 1));
        long now = System.currentTimeMillis();

        BossAiManager.BossRuntime bossPrimary = skipRangeCheck
            ? resolveTargetBoss(z, p, targetType, targetId)
            : resolveTargetBossInRange(z, p, skillId, learnedLv, targetType, targetId);
        PlayerAccount pvpPrimary = (bossPrimary == null && targetType == 1)
            ? resolveTargetPvpPlayerInRange(z, p, skillId, learnedLv, targetType, targetId, now)
            : null;
        LiveMob mobPrimary = skipRangeCheck
            ? resolveTargetMob(z, p, targetType, targetId)
            : resolveTargetMobInRange(z, p, skillId, learnedLv, targetType, targetId, false);

        boolean useBossPrimary = (bossPrimary != null && (targetType == 1 || mobPrimary == null));
        boolean usePvpPrimary = (!useBossPrimary && pvpPrimary != null && (targetType == 1 || mobPrimary == null));
        if (!useBossPrimary && !usePvpPrimary && mobPrimary == null) return;

        float centerX = useBossPrimary ? bossPrimary.actor.x : (usePvpPrimary ? pvpPrimary.x : mobPrimary.x);
        float centerY = useBossPrimary ? bossPrimary.actor.y : (usePvpPrimary ? pvpPrimary.y : mobPrimary.y);

        List<long[]> mobResults = new ArrayList<>();
        List<long[]> playerResults = new ArrayList<>();
        final int bossImpactDelayMs = Math.max(100, impactDropDelayMs);

        if (useBossPrimary) {
            boolean isCrit = NroSkillPvpHelper.rollPlayerSkillCrit(p, bossPrimary.actor.bindUntilMs, now);
            long raw = computeRawPlayerSkillDamage(p, dmgPct, isCrit);
            long dealt = BossAiManager.applyPlayerHitToBoss(z, p, bossPrimary, raw, false, bossImpactDelayMs, now, skillId, false);
            playerResults.add(new long[]{bossPrimary.actor.playerId, dealt, isCrit ? 1L : 0L});

            if (p.mobMeUntilMs > now && p.mobMeLevel > 0 && BossAiManager.isBossAttackableInZone(bossPrimary, z)) {
                int mobMePct = NroSkillPvpHelper.getMobMeDamagePct(p.mobMeLevel);
                long mRaw = computeRawPlayerSkillDamage(p, mobMePct, false);
                long mobMeDmg = BossAiManager.applyPlayerHitToBoss(z, p, bossPrimary, mRaw, false, bossImpactDelayMs, now, 43, false);
                if (mobMeDmg > 0L) {
                    playerResults.add(new long[]{bossPrimary.actor.playerId, mobMeDmg, 0L});
                }
            }
        } else if (usePvpPrimary) {
            boolean isCrit = NroSkillPvpHelper.rollPlayerSkillCrit(p, pvpPrimary.bindUntilMs, now);
            long raw = computeRawPlayerSkillDamage(p, dmgPct, isCrit);
            long dealt = CombatDamageEngine.applyActorHitToPlayer(z, p.playerId, p.name, pvpPrimary, raw, isCrit, impactDropDelayMs, now, true, false, getSkillPiercePct(p, skillId));
            playerResults.add(new long[]{pvpPrimary.playerId, dealt, isCrit ? 1L : 0L});

            if (p.mobMeUntilMs > now && p.mobMeLevel > 0 && pvpPrimary.hp > 0L) {
                int mobMePct = NroSkillPvpHelper.getMobMeDamagePct(p.mobMeLevel);
                long mRaw = computeRawPlayerSkillDamage(p, mobMePct, false);
                long mobMeDmg = CombatDamageEngine.applyActorHitToPlayer(z, p.playerId, p.name, pvpPrimary, mRaw, false, impactDropDelayMs, now, true, false, getSkillPiercePct(p, 43));
                if (mobMeDmg > 0L) {
                    playerResults.add(new long[]{pvpPrimary.playerId, mobMeDmg, 0L});
                }
            }
        } else {
            boolean isCrit = NroSkillPvpHelper.rollPlayerSkillCrit(p, mobPrimary.bindUntilMs, now);
            long dmg = applyMobDamage(z, p, mobPrimary, dmgPct, isCrit, impactDropDelayMs);
            mobResults.add(new long[]{mobPrimary.mobId, dmg, isCrit ? 1L : 0L});

            if (p.mobMeUntilMs > now && p.mobMeLevel > 0 && mobPrimary.hp > 0) {
                int mobMePct = NroSkillPvpHelper.getMobMeDamagePct(p.mobMeLevel);
                long mobMeDmg = applyMobDamage(z, p, mobPrimary, mobMePct, false, impactDropDelayMs);
                if (mobMeDmg > 0) {
                    mobResults.add(new long[]{mobPrimary.mobId, mobMeDmg, 0L});
                }
            }
        }

        if (splashRadius > 0f) {
            int mobCap = mobResults.size();
            for (LiveMob other : z.mobs) {
                if (!useBossPrimary && !usePvpPrimary && other.mobId == mobPrimary.mobId) continue;
                if (other.hp > 0 && Math.hypot(other.x - centerX, other.y - centerY) <= splashRadius) {
                    boolean isCrit = ThreadLocalRandom.current().nextInt(1000) < p.crit;
                    long dmg = applyMobDamage(z, p, other, dmgPct, isCrit, impactDropDelayMs);
                    mobResults.add(new long[]{other.mobId, dmg, isCrit ? 1L : 0L});
                    if (++mobCap >= 6) break;
                }
            }
            for (BossAiManager.BossRuntime br : BossAiManager.findAttackableBossesNear(z, centerX, centerY, splashRadius, p.playerId)) {
                if (useBossPrimary && br.actor.playerId == bossPrimary.actor.playerId) continue;
                boolean isCrit = ThreadLocalRandom.current().nextInt(1000) < p.crit;
                long raw = computeRawPlayerSkillDamage(p, dmgPct, isCrit);
                long dealt = BossAiManager.applyPlayerHitToBoss(z, p, br, raw, false, bossImpactDelayMs, now, skillId, false);
                playerResults.add(new long[]{br.actor.playerId, dealt, isCrit ? 1L : 0L});
            }
        }

        final byte primType = (byte) ((useBossPrimary || usePvpPrimary) ? 1 : 0);
        final int primId = useBossPrimary ? bossPrimary.actor.playerId : (usePvpPrimary ? pvpPrimary.playerId : mobPrimary.mobId);

        z.broadcast(18, out -> {
            out.writeInt(p.playerId);
            out.writeByte(skillId);
            out.writeByte(primType);
            out.writeInt(primId);
            out.writeByte(mobResults.size());
            for (long[] r : mobResults) {
                out.writeInt((int) r[0]);
                out.writeLong(r[1]);
                out.writeByte((byte) r[2]);
            }
            out.writeByte(playerResults.size());
            for (long[] r : playerResults) {
                out.writeInt((int) r[0]);
                out.writeLong(r[1]);
                out.writeByte((byte) r[2]);
            }
        });
        if (p.mobMeUntilMs > now && p.mobMeLevel > 0) {
            broadcastMobMeVisualShot(z, p.playerId, primType, primId);
        }
    }

    /**
     * Broadcasts MobMe's auxiliary dart shot via cmd=92 sub=96 (BossEngine.SUB_MOBME_SHOT) instead of cmd=18!
     * Sending cmd=18 with skillId=43 caused Client ady.bd to overwrite abh.u.c mid-swing on Namek #38/#34!
     */
    static void broadcastMobMeVisualShot(ZoneInstance z, int casterId, byte targetType, int targetId) {
        if (z == null) return;
        z.broadcast(92, out -> {
            out.writeByte(96);
            out.writeInt(casterId);
            out.writeByte(targetType);
            out.writeInt(targetId);
        });
    }

    static void executeV2WaveAttack(ZoneInstance z, PlayerAccount p, int skillId, int clampedLv, int targetType, int targetId, int dmgPct) {
        long now = System.currentTimeMillis();
        BossAiManager.BossRuntime bossPrimary = resolveTargetBossInRange(z, p, skillId, clampedLv, targetType, targetId);
        PlayerAccount pvpPrimary = (bossPrimary == null && targetType == 1)
            ? resolveTargetPvpPlayerInRange(z, p, skillId, clampedLv, targetType, targetId, now)
            : null;
        LiveMob mobPrimary = resolveTargetMobInRange(z, p, skillId, clampedLv, targetType, targetId, false);
        boolean useBossPrimary = (bossPrimary != null && (targetType == 1 || mobPrimary == null));
        boolean usePvpPrimary = (!useBossPrimary && pvpPrimary != null && (targetType == 1 || mobPrimary == null));
        if (!useBossPrimary && !usePvpPrimary && mobPrimary == null) return;

        float targetX = useBossPrimary ? bossPrimary.actor.x : (usePvpPrimary ? pvpPrimary.x : mobPrimary.x);
        float targetY = useBossPrimary ? bossPrimary.actor.y : (usePvpPrimary ? pvpPrimary.y : mobPrimary.y);
        int impactDropDelayMs = computeV2BeamImpactDelayMs(skillId, clampedLv, p.isFlying, p.x, p.y, targetX, targetY);

        List<long[]> mobResults = new ArrayList<>();
        List<long[]> playerResults = new ArrayList<>();

        if (useBossPrimary) {
            boolean isCrit = NroSkillPvpHelper.rollPlayerSkillCrit(p, bossPrimary.actor.bindUntilMs, now);
            long raw = computeRawPlayerSkillDamage(p, dmgPct, isCrit);
            long dealt = BossAiManager.applyPlayerHitToBoss(z, p, bossPrimary, raw, false, impactDropDelayMs, now, skillId, false);
            playerResults.add(new long[]{bossPrimary.actor.playerId, dealt, isCrit ? 1L : 0L});

            if (p.mobMeUntilMs > now && p.mobMeLevel > 0 && BossAiManager.isBossAttackableInZone(bossPrimary, z)) {
                int mobMePct = NroSkillPvpHelper.getMobMeDamagePct(p.mobMeLevel);
                long mRaw = computeRawPlayerSkillDamage(p, mobMePct, false);
                long mobMeDmg = BossAiManager.applyPlayerHitToBoss(z, p, bossPrimary, mRaw, false, impactDropDelayMs, now, 43, false);
                if (mobMeDmg > 0L) {
                    playerResults.add(new long[]{bossPrimary.actor.playerId, mobMeDmg, 0L});
                }
            }
        } else if (usePvpPrimary) {
            boolean isCrit = NroSkillPvpHelper.rollPlayerSkillCrit(p, pvpPrimary.bindUntilMs, now);
            long raw = computeRawPlayerSkillDamage(p, dmgPct, isCrit);
            long dealt = CombatDamageEngine.applyActorHitToPlayer(z, p.playerId, p.name, pvpPrimary, raw, isCrit, impactDropDelayMs, now, true, false, getSkillPiercePct(p, skillId));
            playerResults.add(new long[]{pvpPrimary.playerId, dealt, isCrit ? 1L : 0L});

            if (p.mobMeUntilMs > now && p.mobMeLevel > 0 && pvpPrimary.hp > 0L) {
                int mobMePct = NroSkillPvpHelper.getMobMeDamagePct(p.mobMeLevel);
                long mRaw = computeRawPlayerSkillDamage(p, mobMePct, false);
                long mobMeDmg = CombatDamageEngine.applyActorHitToPlayer(z, p.playerId, p.name, pvpPrimary, mRaw, false, impactDropDelayMs, now, true, false, getSkillPiercePct(p, 43));
                if (mobMeDmg > 0L) {
                    playerResults.add(new long[]{pvpPrimary.playerId, mobMeDmg, 0L});
                }
            }
        } else {
            boolean isCrit = NroSkillPvpHelper.rollPlayerSkillCrit(p, mobPrimary.bindUntilMs, now);
            long dmg = applyMobDamage(z, p, mobPrimary, dmgPct, isCrit, impactDropDelayMs);
            mobResults.add(new long[]{mobPrimary.mobId, dmg, isCrit ? 1L : 0L});

            if (p.mobMeUntilMs > now && p.mobMeLevel > 0 && mobPrimary.hp > 0) {
                int mobMePct = NroSkillPvpHelper.getMobMeDamagePct(p.mobMeLevel);
                long mobMeDmg = applyMobDamage(z, p, mobPrimary, mobMePct, false, impactDropDelayMs);
                if (mobMeDmg > 0) {
                    mobResults.add(new long[]{mobPrimary.mobId, mobMeDmg, 0L});
                }
            }
        }

        final byte primType = (byte) ((useBossPrimary || usePvpPrimary) ? 1 : 0);
        final int primId = useBossPrimary ? bossPrimary.actor.playerId : (usePvpPrimary ? pvpPrimary.playerId : mobPrimary.mobId);

        z.broadcast(18, out -> {
            out.writeInt(p.playerId);
            out.writeByte(skillId);
            out.writeByte((byte) clampedLv);
            out.writeByte(primType);
            out.writeInt(primId);
            out.writeByte(mobResults.size());
            for (long[] r : mobResults) {
                out.writeInt((int) r[0]);
                out.writeLong(r[1]);
                out.writeByte((byte) r[2]);
            }
            out.writeByte(playerResults.size());
            for (long[] r : playerResults) {
                out.writeInt((int) r[0]);
                out.writeLong(r[1]);
                out.writeByte((byte) r[2]);
            }
        });
        if (p.mobMeUntilMs > now && p.mobMeLevel > 0) {
            broadcastMobMeVisualShot(z, p.playerId, primType, primId);
        }
    }
}
