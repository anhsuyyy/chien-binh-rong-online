package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

import static tlr.server.GameWorld.*;
import static tlr.server.CombatDamageEngine.*;

/**
 * Bộ Máy Tính Toán Tầm Đánh, Xác Định Mục Tiêu (Quái / Boss / PvP), Trừ Máu & Hút HP-KI.
 */
public final class CombatDamageEngine {
    private CombatDamageEngine() {}

    static boolean hasValidCombatTargetInRange(ZoneInstance z, PlayerAccount p, int skillId, int learnedLv, int targetType, int targetId) {
        long now = System.currentTimeMillis();
        if (targetType == 1) {
            if (targetId < 0) {
                return (skillId == 42 || skillId == 45 || skillId == 47)
                    && NroSkillPvpHelper.resolveTargetPvpPetMasterInRange(z, p, skillId, learnedLv, targetType, targetId, now) != null;
            }
            if (resolveTargetBossInRange(z, p, skillId, learnedLv, targetType, targetId) != null) return true;
            return resolveTargetPvpPlayerInRange(z, p, skillId, learnedLv, targetType, targetId, now) != null;
        }
        if (resolveTargetMobInRange(z, p, skillId, learnedLv, targetType, targetId, true) != null) {
            return true;
        }
        return resolveTargetBossInRange(z, p, skillId, learnedLv, targetType, targetId) != null;
    }

    /** Authoritative PK check matching Client abj.a(abh) + PvP 1v1 Duel + Party protection! */
    public static boolean canPvp(PlayerAccount attacker, PlayerAccount victim, long now) {
        return canPlayerAttackPlayer(attacker, victim, now);
    }

    /** Authoritative PK check matching Client abj.a(abh) + retaliation window for Master & Disciple! */
    public static boolean canPlayerAttackPlayer(PlayerAccount attacker, PlayerAccount victim, long now) {
        if (attacker == null || victim == null || attacker.playerId == victim.playerId) return false;
        if (victim.isBoss || victim.playerId <= 0 || victim.playerId >= 100_000 || victim.hp <= 0L) return false;
        if (FeatureFlags.ENABLE_MARTIAL_ARTS_ARENA
                && (MartialArtsArenaManager.isPlayerInArena(attacker.playerId) || MartialArtsArenaManager.isPlayerInArena(victim.playerId))) return false;
        if (SurvivalPkGuardHelper.isReviveImmune(victim, now)) return false;
        if (FeatureFlags.ENABLE_PVP_DUEL) {
            if (PlayerPvpDuelManager.areDuelOpponents(attacker.playerId, victim.playerId)) return true;
            if (PlayerPvpDuelManager.isInActiveDuel(attacker.playerId) || PlayerPvpDuelManager.isInActiveDuel(victim.playerId)) return false;
        }
        if (SurvivalPkGuardHelper.isPkSafeMap(attacker.mapId) || SurvivalPkGuardHelper.isPkSafeMap(victim.mapId)) return false;
        if (FeatureFlags.ENABLE_CLAN_SYSTEM && ClanPartyFarmService.isSameClanAlly(attacker, victim)) return false;
        if (FeatureFlags.ENABLE_PARTY_TEAM && PartyTeamManager.areSameParty(attacker.playerId, victim.playerId)
                && attacker.pkType != 3 && victim.pkType != 3) return false;
        if (NroPkFlagHelper.canFlagsAttack(attacker.mapId, attacker.pkType, victim.pkType)) return true;
        return attacker.pkType != 0 && victim.pkType != 0
                && attacker.lastPvpAttackerId == victim.playerId && now < attacker.lastPvpAttackedUntilMs;
    }

    public static PlayerAccount findPlayerInZone(ZoneInstance z, int playerId) {
        if (z == null || playerId <= 0 || playerId >= 100_000) return null;
        for (PlayerAccount other : z.players) {
            if (other != null && other.playerId == playerId && !other.isBoss) {
                return other;
            }
        }
        return null;
    }

    static PlayerAccount resolveTargetPvpPlayerInRange(ZoneInstance z, PlayerAccount p, int skillId, int learnedLv, int targetType, int targetId, long now) {
        if (targetType != 1 || targetId <= 0 || targetId >= 100_000) return null;
        PlayerAccount victim = findPlayerInZone(z, targetId);
        if (!canPlayerAttackPlayer(p, victim, now)) return null;
        return checkActorSkillRangeAndMeleeStep(p, victim.x, victim.y, skillId, learnedLv, true) ? victim : null;
    }

    /**
     * Applies PvP (Player -> Player) or Disciple Revenge (Pet -> Player) damage to a real online PlayerAccount,
     * respecting Defense, Dodge (#107), Shield (#16), Item DR, Socola, Sleep wake-up, and Disciple Revenge!
     */
    public static long applyActorHitToPlayer(ZoneInstance z, int attackerActorId, String attackerName,
                                             PlayerAccount victim, long rawDmg, boolean isCrit, int syncDelayMs,
                                             long now, boolean notifyVictimPetRevenge) {
        return applyActorHitToPlayer(z, attackerActorId, attackerName, victim, rawDmg, isCrit, syncDelayMs, now, notifyVictimPetRevenge, false);
    }

    public static int getSkillPiercePct(PlayerAccount attacker, int skillId) {
        if (attacker == null || attacker.isBoss) return 0;
        if (WorldConfig.isPlayerMeleeSkill(skillId) || skillId == 6 || skillId == 40 || skillId == 41 || skillId == 44) {
            return Math.min(60, Math.max(0, attacker.pierceMeleePct));
        }
        if (BossRuntime.isBeamPlayerSkill(skillId) || skillId == 43) {
            return Math.min(60, Math.max(0, attacker.pierceKiPct));
        }
        return 0;
    }

    public static long applyActorHitToPlayer(ZoneInstance z, int attackerActorId, String attackerName,
                                             PlayerAccount victim, long rawDmg, boolean isCrit, int syncDelayMs,
                                             long now, boolean notifyVictimPetRevenge, boolean fixedPiercing) {
        return applyActorHitToPlayer(z, attackerActorId, attackerName, victim, rawDmg, isCrit, syncDelayMs, now, notifyVictimPetRevenge, fixedPiercing, 0);
    }

    public static long applyActorHitToPlayer(ZoneInstance z, int attackerActorId, String attackerName,
                                             PlayerAccount victim, long rawDmg, boolean isCrit, int syncDelayMs,
                                             long now, boolean notifyVictimPetRevenge, boolean fixedPiercing, int piercePct) {
        if (z == null || victim == null || victim.hp <= 0L || SurvivalPkGuardHelper.isReviveImmune(victim, now)) return 0L;
        if (attackerActorId > 0 && attackerActorId < 100_000 && attackerActorId != victim.playerId) {
            victim.lastPvpAttackerId = attackerActorId;
            victim.lastPvpAttackedUntilMs = now + 60_000L;
        }
        if (notifyVictimPetRevenge && attackerActorId > 0 && attackerActorId != victim.playerId) {
            PetManager.onMasterAttackedByActor(z, victim, attackerActorId, attackerName, now);
        }
        if (now < victim.sleepUntilMs) {
            victim.sleepUntilMs = 0L;
            final int vid = victim.playerId;
            z.broadcast(80, out -> { out.writeByte(5); out.writeByte(0); out.writeInt(vid); out.writeInt(0); });
            z.broadcast(18, out -> {
                out.writeInt(vid); out.writeByte(42); out.writeByte(2); out.writeByte(1); out.writeInt(vid);
            });
            PacketWriter.sendHudBuffTimers(victim);
        }
        long dealt;
        PlayerAccount attacker = (attackerActorId > 0 && attackerActorId < 100_000) ? findPvpAttacker(z, attackerActorId) : null;
        if (fixedPiercing) {
            dealt = Math.max(1L, rawDmg);
        } else {
            if (victim.dodgePct > 0 && ThreadLocalRandom.current().nextInt(100) < victim.dodgePct) {
                return 0L;
            }
            long boostedRaw = attacker != null ? ItemOptionDiversityHelper.applyLowHpAtkBoost(attacker, rawDmg) : rawDmg;
            long victimDef = Math.max(0L, Math.max(0L, victim.defense)
                + ItemOptionDiversityHelper.getClanProximityDefBonus(z, victim)
                - (attacker != null ? ItemOptionDiversityHelper.getFlatPierce(attacker) : 0));
            int clampedPierce = Math.min(60, Math.max(0, piercePct));
            long effVictimDef = clampedPierce > 0 ? Math.round(victimDef * (100 - clampedPierce) / 100.0) : victimDef;
            dealt = Math.max(1L, boostedRaw - effVictimDef);
            int itemDrPct = victim.getItemDamageReductionPct(now);
            if (itemDrPct > 0) {
                dealt = Math.max(1L, Math.round(dealt * (100 - itemDrPct) / 100.0));
            }
            if (now < victim.socolaUntilMs && victim.socolaBonusPct > 0) {
                dealt = Math.max(1L, Math.round(dealt * (1.0 + victim.socolaBonusPct / 100.0)));
            }
            dealt = ItemOptionDiversityHelper.applyCritDmgTakenReduction(victim, dealt, isCrit);
        }
        if (victim.shieldUntilMs > now) {
            if (dealt > victim.maxHp) {
                victim.shieldUntilMs = 0L;
                final int vid = victim.playerId;
                z.broadcast(18, out -> {
                    out.writeInt(vid);
                    out.writeByte(16);
                    out.writeByte(1);
                });
                PacketWriter.sendHudBuffTimers(victim);
                if (victim.conn != null) {
                    PacketWriter.sendToast(victim.conn, "Khiên năng lượng đã vỡ vì sát thương vượt quá 100% HP tối đa!");
                }
            }
            victim.hp = Math.max(1L, victim.hp - 1L);
            if (victim.conn != null && victim.conn.isConnected()) {
                PacketWriter.sendHpMpUpdate(victim.conn, victim);
            } else {
                PacketWriter.syncPlayerHpMpToZone(victim);
            }
            return 1L;
        }
        victim.hp = Math.max(0L, victim.hp - dealt);
        ItemOptionDiversityHelper.applyAbsorbDmgToKi(victim, dealt);
        final boolean died = (victim.hp <= 0L);
        if (died) {
            XaydaSkillExecutor.clearMonkeyOnDeathIfActive(victim);
            clearMonkeyAndMobMeOnDeath(z, victim);
        }
        PacketWriter.syncPlayerHpMpToZone(victim);
        if (dealt > 1L && victim.reflectPct > 0 && attackerActorId != 0 && attackerActorId != victim.playerId) {
            if (attackerActorId > 0 && attackerActorId < 100_000) {
                if (attacker != null && attacker.hp > 1L && !attacker.isBoss && !SurvivalPkGuardHelper.isReviveImmune(attacker, now)) {
                    int reflPct = Math.min(60, victim.reflectPct);
                    long refl = Math.max(1L, (dealt * reflPct) / 100L);
                    attacker.hp = Math.max(1L, attacker.hp - refl);
                    if (attacker.conn != null && attacker.conn.isConnected()) PacketWriter.sendHpMpUpdate(attacker.conn, attacker);
                    else PacketWriter.syncPlayerHpMpToZone(attacker);
                }
            } else if (attackerActorId < 0 && FeatureFlags.ENABLE_PETS) {
                PetNroParityHelper.applyPvpReflectToPet(z, attackerActorId, victim, dealt);
            }
        }
        schedule(() -> {
            if (victim.conn != null && victim.conn.isConnected()) {
                PacketWriter.sendHpMpUpdate(victim.conn, victim);
                if (died && victim.hp <= 0L) {
                    PacketWriter.send(victim.conn, 30, out -> {
                        out.writeByte(1);
                        out.writeUTF("Bạn đã kiệt sức! Chọn hồi sinh hoặc quay về!");
                    });
                }
            }
        }, Math.max(120, syncDelayMs));
        return dealt;
    }

    private static PlayerAccount findPvpAttacker(ZoneInstance z, int attackerActorId) {
        if (z != null) for (PlayerAccount pl : z.players) if (pl != null && !pl.isBoss && pl.playerId == attackerActorId) return pl;
        return GameWorld.ZONES != null ? PlayerTradeExecutor.findOnlinePlayer(attackerActorId) : null;
    }

    // On-screen combat range ceiling & Boss/PvP movement latency allowance (aligned with Client yk / MoveThenAttackAbh)
    static final float MAX_PLAYER_RANGED_DIST = 1350.0f;
    static final float MAX_PLAYER_MELEE_STEP_DIST = 225.0f;
    static final float BOSS_PVP_LATENCY_ALLOW_X = 90.0f;
    static final float BOSS_PVP_LATENCY_ALLOW_Y = 65.0f;

    static boolean checkActorSkillRangeAndMeleeStep(
            PlayerAccount p, float tx, float ty, int skillId, int learnedLv, boolean allowStep) {
        float maxRx = computeMaxSkillRangeX(p, skillId, learnedLv);
        float maxRy = computeMaxSkillRangeY(p, skillId, learnedLv);
        float maxDist = computeMaxSkillDist(p, skillId, learnedLv);
        double dx = Math.abs(tx - p.x);
        double dy = Math.abs(ty - p.y);
        double effDx = Math.max(0.0, dx - BOSS_PVP_LATENCY_ALLOW_X);
        double effDy = Math.max(0.0, dy - BOSS_PVP_LATENCY_ALLOW_Y);
        double dist = Math.hypot(dx, dy);
        if (WorldConfig.isPlayerMeleeSkill(skillId) || skillId == 6 || skillId == 40 || skillId == 44) {
            if (effDx <= maxRx && effDy <= maxRy) {
                return true;
            }
            if (allowStep && dist <= MAX_PLAYER_MELEE_STEP_DIST && dy <= 145f) {
                DataMain.MapDef md = DataMain.MAPS.get(p.mapId);
                float standX = tx + (p.x <= tx ? -54f : 54f);
                p.x = Math.max(60f, Math.min((md != null ? md.pixelW : 1600) - 60f, standX));
                p.y = ty;
                return true;
            }
            return false;
        }
        return dist <= MAX_PLAYER_RANGED_DIST
            && Math.hypot(effDx, effDy) <= maxDist
            && effDx <= maxRx
            && effDy <= maxRy;
    }

    static float computeMaxSkillDist(PlayerAccount p, int skillId, int learnedLv) {
        float rx = computeMaxSkillRangeX(p, skillId, learnedLv);
        float ry = computeMaxSkillRangeY(p, skillId, learnedLv);
        return Math.min(MAX_PLAYER_RANGED_DIST, (float) Math.hypot(rx, ry));
    }

    static BossAiManager.BossRuntime resolveTargetBossInRange(ZoneInstance z, PlayerAccount p, int skillId, int learnedLv, int targetType, int targetId) {
        if (targetType == 1 && targetId < 0) return null;
        float maxRx = computeMaxSkillRangeX(p, skillId, learnedLv);
        float maxRy = computeMaxSkillRangeY(p, skillId, learnedLv);
        if (targetType == 1 && targetId > 0) {
            BossAiManager.BossRuntime rt = BossAiManager.findAttackableBossInZone(z, targetId);
            if (rt == null || !PrivateDuelBossManager.canPlayerDamageBoss(rt, p)) return null;
            return checkActorSkillRangeAndMeleeStep(p, rt.actor.x, rt.actor.y, skillId, learnedLv, true) ? rt : null;
        }
        return BossAiManager.findNearestAttackableBossInZone(z, p.x, p.y, maxRx, maxRy, p.playerId);
    }

    static BossAiManager.BossRuntime resolveTargetBoss(ZoneInstance z, PlayerAccount p, int targetType, int targetId) {
        if (targetType == 1 && targetId > 0) {
            BossAiManager.BossRuntime rt = BossAiManager.findAttackableBossInZone(z, targetId);
            if (rt == null || !PrivateDuelBossManager.canPlayerDamageBoss(rt, p)) return null;
            double dist = Math.hypot(rt.actor.x - p.x, rt.actor.y - p.y);
            return dist <= MAX_PLAYER_RANGED_DIST ? rt : null;
        }
        return BossAiManager.findNearestAttackableBossInZone(z, p.x, p.y, 480f, 340f, p.playerId);
    }

    static long computeRawPlayerSkillDamage(PlayerAccount p, int dmgPct, boolean isCrit) {
        double raw = p.attack * (dmgPct / 100.0);
        if (isCrit) raw *= (1.0 + p.critDmgPct / 1000.0); // p.critDmgPct in 0.1% tenths (1000 = +100.0%, 1045 = +104.5%)
        raw *= (0.95 + ThreadLocalRandom.current().nextDouble() * 0.10);
        return Math.max(1L, Math.round(raw));
    }

    static float computeMaxSkillRangeX(PlayerAccount p, int skillId, int learnedLv) {
        if (skillId == 33 || skillId == 34 || skillId == 35) {
            // Chưởng (Kamejoko / Masenko / Antomic) ALWAYS has fixed constant 500px range across all levels!
            return 500f + 85f;
        }
        DataMain.SkillTemplateDef st = DataMain.SKILLS.get(skillId);
        DataMain.SkillLevelDef lvDef = st != null ? st.getLevel(Math.max(1, learnedLv)) : null;
        float defaultRad = (skillId == 41) ? 1100f : ((skillId == 22) ? 950f
            : ((lvDef != null && lvDef.rangeX > 0f) ? lvDef.rangeX : ((WorldConfig.isPlayerMeleeSkill(skillId) || skillId == 6 || skillId == 40 || skillId == 44) ? 120f : 340f)));
        float customRad = DataMain.getSkillExtraRadiusPx(skillId, Math.max(1, learnedLv), -1f);
        float baseRad = customRad > 0f ? Math.max(defaultRad, customRad) : defaultRad;
        if (WorldConfig.isPlayerMeleeSkill(skillId) || skillId == 6 || skillId == 40 || skillId == 44) {
            return Math.min(240f, baseRad + (p.isMonkey ? 85f : 65f));
        }
        return Math.min(1185f, baseRad + 85f);
    }

    static float computeMaxSkillRangeY(PlayerAccount p, int skillId, int learnedLv) {
        if (skillId == 47) return 380f; // Allow airborne #47 Trói onto ground targets!
        if (skillId == 27 || skillId == 41) return 715f; // #41 DCTT 650px (+65 latency buffer)
        if (skillId == 22) return 615f; // #22 Makankosappo 550px (+65 latency buffer)
        DataMain.SkillTemplateDef st = DataMain.SKILLS.get(skillId);
        DataMain.SkillLevelDef lvDef = st != null ? st.getLevel(Math.max(1, learnedLv)) : null;
        float customRad = DataMain.getSkillExtraRadiusPx(skillId, Math.max(1, learnedLv), -1f);
        if (customRad > 0f) {
            return Math.min(860f, customRad * 0.80f + 75f);
        }
        float base = (lvDef != null && lvDef.rangeY > 0f) ? lvDef.rangeY : ((WorldConfig.isPlayerMeleeSkill(skillId) || skillId == 6 || skillId == 40 || skillId == 44) ? 105f : 230f);
        if (WorldConfig.isPlayerMeleeSkill(skillId) || skillId == 6 || skillId == 40 || skillId == 44) {
            return base + (p.isMonkey ? 85f : 65f);
        }
        return Math.min(860f, Math.max(base, computeMaxSkillRangeX(p, skillId, learnedLv) * 0.72f) + 65f);
    }

    /**
     * Normal mobs patrol client-side (aay.java) within +-wanderRange around their spawn anchor (m.x, m.y).
     * Accounting for wanderRange prevents false range rejections (which caused the player to stall next to moving mobs!).
     */
    static float getMobPatrolAllowanceX(LiveMob m) {
        if (m == null || m.isWorldBoss) return 0f;
        if (m.chaseMode == 1 || m.chaseMode == 2) return 160f;
        DataMain.MobTemplateDef tpl = DataMain.MOBS.get(m.templateId);
        int wr = (tpl != null) ? Math.max(0, tpl.wanderRange) : 160;
        return Math.min(360f, wr);
    }

    static LiveMob resolveTargetMobInRange(ZoneInstance z, PlayerAccount p, int skillId, int learnedLv, int targetType, int targetId, boolean notifyOutOfRange) {
        float maxRx = computeMaxSkillRangeX(p, skillId, learnedLv);
        float maxRy = computeMaxSkillRangeY(p, skillId, learnedLv);
        float maxDist = computeMaxSkillDist(p, skillId, learnedLv);
        if (targetType == 0 && targetId > 0) {
            LiveMob m = z.findMob(targetId);
            if (m == null || m.hp <= 0) {
                return null;
            }
            float patrolAllowX = getMobPatrolAllowanceX(m);
            double effDx = Math.max(0.0, Math.abs(m.x - p.x) - patrolAllowX);
            double effDy = Math.max(0.0, Math.abs(m.y - p.y) - 75.0);
            double effDist = Math.hypot(effDx, effDy);
            if (WorldConfig.isPlayerMeleeSkill(skillId) || skillId == 6 || skillId == 40 || skillId == 44) {
                if ((effDx <= maxRx && effDy <= maxRy)
                        || (effDist <= MAX_PLAYER_MELEE_STEP_DIST && effDy <= 155.0)) {
                    return m;
                }
                return null;
            }
            if (effDist <= maxDist && effDx <= maxRx && effDy <= maxRy) {
                return m;
            }
            return null;
        }
        LiveMob best = null;
        double bestDist = Double.MAX_VALUE;
        for (LiveMob m : z.mobs) {
            if (m.hp <= 0) continue;
            float patrolAllowX = getMobPatrolAllowanceX(m);
            double effDx = Math.max(0.0, Math.abs(m.x - p.x) - patrolAllowX);
            double effDy = Math.max(0.0, Math.abs(m.y - p.y) - 75.0);
            if (effDx > maxRx || effDy > maxRy) continue;
            double d = Math.hypot(effDx, effDy);
            if (d <= maxDist && d < bestDist) {
                bestDist = d;
                best = m;
            }
        }
        return best;
    }

    static LiveMob resolveTargetMob(ZoneInstance z, PlayerAccount p, int targetType, int targetId) {
        if (targetType == 0 && targetId > 0) {
            LiveMob m = z.findMob(targetId);
            if (m == null || m.hp <= 0) return null;
            float patrolAllowX = getMobPatrolAllowanceX(m);
            double effDx = Math.max(0.0, Math.abs(m.x - p.x) - patrolAllowX);
            double effDy = Math.max(0.0, Math.abs(m.y - p.y) - 75.0);
            return Math.hypot(effDx, effDy) <= MAX_PLAYER_RANGED_DIST + 45.0 ? m : null;
        }
        LiveMob best = null;
        double bestDist = MAX_PLAYER_RANGED_DIST + 45.0;
        for (LiveMob m : z.mobs) {
            if (m.hp <= 0) continue;
            float patrolAllowX = getMobPatrolAllowanceX(m);
            double effDx = Math.max(0.0, Math.abs(m.x - p.x) - patrolAllowX);
            double effDy = Math.max(0.0, Math.abs(m.y - p.y) - 75.0);
            double d = Math.hypot(effDx, effDy);
            if (d < bestDist) {
                bestDist = d;
                best = m;
            }
        }
        return best;
    }

    static List<LiveMob> findMobsNear(ZoneInstance z, float cx, float cy, float radius) {
        List<LiveMob> list = new ArrayList<>();
        for (LiveMob m : z.mobs) {
            if (m.hp > 0 && Math.hypot(m.x - cx, m.y - cy) <= radius) list.add(m);
        }
        return list;
    }

    static long applyMobDamage(ZoneInstance z, PlayerAccount p, LiveMob m, int dmgPct, boolean isCrit) {
        return applyMobDamage(z, p, m, dmgPct, isCrit, 0);
    }

    /**
     * Authentic NRO Mob.getTiemNangForPlayer (Mob.java:123..153):
     * Grants +Tiềm năng / +Sức mạnh on EVERY hit (including Người rơm #20 and Cọc gỗ #95),
     * scaled by damage dealt & level difference (+10%/lv against stronger mobs, -15%/lv if >3 levels below).
     */

    public static void applyPlayerLeechOnHit(PlayerAccount p, long dealt) {
        if (p == null || p.isBoss || p.hp <= 0L || dealt <= 0L) return;
        if (p.leechHpPct <= 0 && p.leechKiPct <= 0) return;
        long prevHp = p.hp;
        long prevMp = p.mp;
        if (p.leechHpPct > 0) {
            long leechHp = Math.max(1L, Math.round(dealt * (p.leechHpPct / 100.0)));
            p.hp = Math.min(p.maxHp, p.hp + Math.min(leechHp, p.maxHp / 5L));
        }
        if (p.leechKiPct > 0) {
            long leechKi = Math.max(1L, Math.round(dealt * (p.leechKiPct / 100.0)));
            p.mp = Math.min(p.maxMp, p.mp + Math.min(leechKi, p.maxMp / 5L));
        }
        if ((p.hp != prevHp || p.mp != prevMp) && p.conn != null) {
            PacketWriter.sendHpMpUpdate(p.conn, p);
        }
    }

    private static void wakeSleepingMobOnHit(ZoneInstance z, PlayerAccount p, LiveMob m, long now) {
        if (now >= m.sleepUntilMs) return;
        m.sleepUntilMs = 0L;
        z.broadcast(80, out -> { out.writeByte(5); out.writeByte(1); out.writeInt(m.mobId); out.writeInt(0); });
        z.broadcast(18, out -> {
            out.writeInt(p.playerId); out.writeByte(42); out.writeByte(2); out.writeByte(0); out.writeInt(m.mobId);
        });
    }

    private static void dispatchMobHitExp(ZoneInstance z, PlayerAccount p, LiveMob m, long dealt, long tnGain, int impactDropDelayMs) {
        if (impactDropDelayMs > 0) {
            schedule(() -> {
                if (z != null && z.players.contains(p) && p.conn != null && p.conn.isConnected()) ClanPartyFarmService.grantHitExpOnImpact(z, p, m, dealt, tnGain);
            }, impactDropDelayMs);
        } else {
            ClanPartyFarmService.grantHitExpOnImpact(z, p, m, dealt, tnGain);
        }
    }

    /**
     * Applies pure Equipment-based fixed damage (used by #9 Quả cầu kênh khi, #12 Tự phát nổ, #22 Makankosappo):
     * NEVER crits, NEVER consumes dcttNextHitCrit, and NEVER multiplies by Sôcôla or Thôi miên wake bonus!
     */
    static long applyFixedEquipMobDamage(ZoneInstance z, PlayerAccount p, LiveMob m, long fixedDmg, int impactDropDelayMs) {
        if (m.hp <= 0) return 0L;
        long now = System.currentTimeMillis();
        if (FeatureFlags.ENABLE_CHARM_SHOP && p != null && p.hp <= 1L
                && CharmShopManager.hasCharm(p, CharmShopManager.CHARM_IMMORTAL, now)) {
            return 0L;
        }
        long dmg = (m.templateId == 20) ? 1L : Math.max(1L, fixedDmg);
        wakeSleepingMobOnHit(z, p, m, now);
        return commitMobHit(z, p, m, dmg, now, impactDropDelayMs);
    }

    static long applyMobDamage(ZoneInstance z, PlayerAccount p, LiveMob m, int dmgPct, boolean isCrit, int impactDropDelayMs) {
        if (m.hp <= 0) return 0L;
        long now = System.currentTimeMillis();
        if (FeatureFlags.ENABLE_CHARM_SHOP && p != null && p.hp <= 1L
                && CharmShopManager.hasCharm(p, CharmShopManager.CHARM_IMMORTAL, now)) {
            return 0L;
        }
        long dmg;
        if (m.templateId == 20) {
            // Exact live setup102 behavior: Người rơm (10/10 HP) always takes 1 damage per hit!
            dmg = 1L;
        } else {
            double raw = p.attack * (dmgPct / 100.0);
            if (isCrit) raw *= (1.0 + p.critDmgPct / 1000.0);
            if (now < m.socolaUntilMs && m.socolaBonusPct > 0) {
                raw *= (1.0 + m.socolaBonusPct / 100.0); // Biến Sôcôla bonus damage!
            }
            if (FeatureFlags.ENABLE_CHARM_SHOP && !m.isWorldBoss && CharmShopManager.hasCharm(p, CharmShopManager.CHARM_POWER, now)) {
                raw *= 2.5;
            }
            wakeSleepingMobOnHit(z, p, m, now);
            raw *= (0.95 + ThreadLocalRandom.current().nextDouble() * 0.10);
            dmg = Math.max(1L, Math.round(raw));
            dmg = ItemOptionDiversityHelper.applyLowHpAtkBoost(p, dmg);
            dmg = ItemOptionDiversityHelper.applyPvEMobBonus(p, dmg, now);
        }
        return commitMobHit(z, p, m, dmg, now, impactDropDelayMs);
    }

    private static long commitMobHit(ZoneInstance z, PlayerAccount p, LiveMob m, long dmg, long now, int impactDropDelayMs) {
        final long tnGain = PlayerExpLevelManager.computeNroHitTiemNang(p, m, dmg);
        if (m.templateId == 95) {
            // Punching machine / Cọc gỗ (#95) measures damage AND grants NRO per-hit Tiềm năng ON IMPACT without dying!
            m.hp = m.maxHp;
            dispatchMobHitExp(z, p, m, dmg, tnGain, impactDropDelayMs);
            return dmg;
        }
        m.aggroPlayerId = p.playerId;
        m.aggroUntilMs = now + 20_000L;
        long actualDealtToMob = Math.min(m.hp, dmg);
        m.hp = Math.max(0L, m.hp - dmg);
        applyPlayerLeechOnHit(p, actualDealtToMob);
        // Credit +Tiềm năng STRICTLY when the skill explodes/hits the target, NEVER while charging!
        dispatchMobHitExp(z, p, m, dmg, tnGain, impactDropDelayMs);
        if (m.hp <= 0L) {
            m.aggroPlayerId = -1;
            m.aggroUntilMs = 0L;
            m.bindUntilMs = 0L;
            m.chaseMode = 0;
            m.chaseTargetId = 0;
            releaseTroiOnTarget(z, (byte) 0, m.mobId);
            long extraWait = Math.max(0, impactDropDelayMs);
            m.respawnAtMs = now + extraWait + (m.templateId == 20 ? 3000L : 5000L);
            if (impactDropDelayMs > 0) {
                schedule(() -> MobDropPickupManager.onMobKilled(z, p, m), impactDropDelayMs);
            } else {
                MobDropPickupManager.onMobKilled(z, p, m);
            }
        }
        return dmg;
    }
}
