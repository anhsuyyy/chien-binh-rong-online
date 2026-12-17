package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

import static tlr.server.GameWorld.*;
import static tlr.server.CombatDamageEngine.*;

/**
 * Thực thi Kỹ Năng Hệ Namếc (#18 Trị Thương, #22 Makankosappo, #43 Đẻ Trứng MobMe, #44 Liên Hoàn, #45 Biến Sôcôla).
 */
public final class NamekSkillExecutor {
    private NamekSkillExecutor() {}

    static boolean tryExecute(ZoneInstance z, PlayerAccount p, int skillId, int learnedLv, int clampedLv,
                               DataMain.SkillLevelDef lvDef, int dmgPct, long mpCost, int targetType, int targetId, long now) {
        switch (skillId) {
            case 18: {
                // NRO Trị thương: hồi AoE 50..80% HP & KI cho MỌI nhân vật và Đệ tử trong phạm vi (hồi sinh nếu gục) và tự hồi bản thân!
                final float healRadius = 200f + clampedLv * 100f;
                final long healPct = DataMain.getSkillExtraEffectPct(18, clampedLv, 45 + clampedLv * 5);
                final boolean isBsMap = WorldRegions.isBlackStarMap(z.mapId);
                Set<PlayerAccount> allySet = new LinkedHashSet<>();
                if (targetType == 1 && targetId > 0 && targetId != p.playerId) {
                    PlayerAccount tp = CombatDamageEngine.findPlayerInZone(z, targetId);
                    if (tp != null && !tp.isBoss && (!isBsMap || !NroSkillPvpHelper.isHostilePk(p, tp, now))
                            && !(FeatureFlags.ENABLE_PVP_DUEL && PlayerPvpDuelManager.isInActiveDuel(tp.playerId))
                            && (tp.hp <= 0L || tp.hp < tp.maxHp || tp.mp < tp.maxMp)
                            && Math.hypot(tp.x - p.x, tp.y - p.y) <= Math.max(healRadius, 360f)) {
                        allySet.add(tp);
                    }
                }
                for (PlayerAccount other : z.players) {
                    if (other == null || other.playerId == p.playerId || other.isBoss) continue;
                    if (isBsMap && NroSkillPvpHelper.isHostilePk(p, other, now)) continue;
                    if (FeatureFlags.ENABLE_PVP_DUEL && PlayerPvpDuelManager.isInActiveDuel(other.playerId)) continue;
                    if ((other.hp <= 0L || other.hp < other.maxHp || other.mp < other.maxMp)
                            && Math.hypot(other.x - p.x, other.y - p.y) <= healRadius) {
                        allySet.add(other);
                    }
                }
                int healedAllies = 0;
                for (PlayerAccount ally : allySet) {
                    if (ally != p && FeatureFlags.ENABLE_PVP_DUEL && PlayerPvpDuelManager.isInActiveDuel(ally.playerId)) continue;
                    boolean wasDead = (ally.hp <= 0L);
                    if (wasDead) {
                        ensureHumanFormOnRevive(z, ally);
                        ally.isFlying = false;
                        ally.hp = Math.max(1L, (ally.maxHp * healPct) / 100L);
                        ally.mp = Math.max(1L, (ally.maxMp * healPct) / 100L);
                        if (ally.conn != null) PacketWriter.send(ally.conn, 30, out -> out.writeByte(0));
                        z.broadcast(79, out -> { out.writeByte(0); out.writeInt(ally.playerId); out.writeByte(0); });
                        z.broadcast(17, out -> { out.writeByte(1); out.writeInt(ally.playerId); });
                        PacketWriter.sendHudBuffTimers(ally);
                    } else {
                        ally.hp = Math.min(ally.maxHp, ally.hp + (ally.maxHp * healPct) / 100L);
                        ally.mp = Math.min(ally.maxMp, ally.mp + (ally.maxMp * healPct) / 100L);
                    }
                    z.broadcast(18, out -> { out.writeInt(p.playerId); out.writeByte(18); out.writeInt(ally.playerId); });
                    PacketWriter.sendHpMpUpdate(ally.conn, ally);
                    if (wasDead) PacketWriter.syncPlayerHpMpToZone(ally);
                    healedAllies++;
                }
                int healedPets = 0;
                if (FeatureFlags.ENABLE_PETS) {
                    for (PlayerAccount owner : z.players) {
                        if (owner == null || owner.isBoss || owner.pet == null || !owner.pet.exists) continue;
                        if (isBsMap && NroSkillPvpHelper.isHostilePk(p, owner, now)) continue;
                        if (!PetZoneSyncService.isPetVisibleInWorld(owner)) continue;
                        PlayerAccount.PetData pet = owner.pet;
                        final int petActorId = -Math.abs(owner.playerId);
                        float maxDist = (targetType == 1 && targetId == petActorId) ? Math.max(healRadius, 360f) : healRadius;
                        if ((pet.hp <= 0L || pet.hp < pet.maxHp || pet.mp < pet.maxMp)
                                && Math.hypot(pet.x - p.x, pet.y - p.y) <= maxDist) {
                            boolean wasDead = (pet.hp <= 0L);
                            if (wasDead) {
                                pet.reviveAtMs = 0L;
                                pet.hp = Math.max(1L, (pet.maxHp * healPct) / 100L);
                                pet.mp = Math.max(1L, (pet.maxMp * healPct) / 100L);
                                PetZoneSyncService.despawnPetFromZone(z, owner, (byte) 0);
                                PetZoneSyncService.spawnPetInZone(z, owner);
                                PetZoneSyncService.sendPetFullInfo(owner.conn, owner);
                            } else {
                                pet.hp = Math.min(pet.maxHp, pet.hp + (pet.maxHp * healPct) / 100L);
                                pet.mp = Math.min(pet.maxMp, pet.mp + (pet.maxMp * healPct) / 100L);
                                PetZoneSyncService.syncPetHpMpToZone(z, owner);
                                PetZoneSyncService.sendPetStatsOnly(owner.conn, owner);
                            }
                            z.broadcast(18, out -> { out.writeInt(p.playerId); out.writeByte(18); out.writeInt(petActorId); });
                            healedPets++;
                        }
                    }
                }
                if (healedAllies == 0 && healedPets == 0) {
                    p.hp = Math.min(p.maxHp, p.hp + (p.maxHp * healPct) / 100L);
                    p.mp = Math.min(p.maxMp, p.mp + (p.maxMp * healPct) / 100L);
                } else {
                    p.hp = Math.min(p.maxHp, p.hp + Math.max(1L, (p.hp * healPct) / 100L));
                }
                z.broadcast(18, out -> { out.writeInt(p.playerId); out.writeByte(18); out.writeInt(p.playerId); });
                PacketWriter.sendHpMpUpdate(p.conn, p);
                break;
            }
            case 22: {
                // NRO Makankosappo: 3.0s tụ lực -> rút 100% KI, gây 70%..130% KI hành trang xuyên giáp (950x550px, hỗ trợ PvP!)
                BossAiManager.BossRuntime bossTarget = resolveTargetBossInRange(z, p, 22, clampedLv, targetType, targetId);
                PlayerAccount pvpTarget = (bossTarget == null && targetType == 1)
                    ? resolveTargetPvpPlayerInRange(z, p, 22, clampedLv, targetType, targetId, now) : null;
                LiveMob mobTarget = resolveTargetMobInRange(z, p, 22, clampedLv, targetType, targetId, false);
                final boolean hitBoss = (bossTarget != null && (targetType == 1 || mobTarget == null));
                final boolean hitPvp = (!hitBoss && pvpTarget != null && (targetType == 1 || mobTarget == null));
                if (!hitBoss && !hitPvp && mobTarget == null) break;
                final int makanLv = clampedLv;
                final int makanPct = (lvDef != null && lvDef.damagePercent > 0) ? lvDef.damagePercent : (60 + makanLv * 10);
                final byte primType = (byte) ((hitBoss || hitPvp) ? 1 : 0);
                final int primId = hitBoss ? bossTarget.actor.playerId : (hitPvp ? pvpTarget.playerId : mobTarget.mobId);
                final long expectedChargeUntil = now + 3000L;
                p.skillLockUntilMs = expectedChargeUntil;
                p.chargingBigSkillUntilMs = expectedChargeUntil;
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(22);
                    out.writeByte(0);
                    out.writeByte(primType);
                    out.writeInt(primId);
                });
                schedule(() -> {
                    if (p.chargingBigSkillUntilMs != expectedChargeUntil) {
                        return;
                    }
                    p.skillLockUntilMs = 0L;
                    p.chargingBigSkillUntilMs = 0L;
                    if (p.hp <= 0 || getZone(p.mapId, p.zoneId) != z) {
                        return;
                    }
                    long nowLaser = System.currentTimeMillis();
                    long drainedKi = p.mp;
                    double kiRatio = Math.min(1.0, Math.max(0.05, (double) drainedKi / Math.max(1.0, (double) p.maxMp)));
                    p.mp = 0L;
                    p.lastSkillUseMs.put(22, nowLaser);
                    final int cdOff22 = SkillCastDispatcher.computeCooldownOffsetMs(p, 22, makanLv);
                    PacketWriter.sendHpMpUpdate(p.conn, p);
                    PacketWriter.send(p.conn, 28, out -> { out.writeByte(0); out.writeByte(22); out.writeInt(cdOff22); });
                    final long fixedMakanDmg = Math.max(50L, Math.round(p.equipMaxMp * (makanPct / 100.0) * kiRatio));
                    final long dmg;
                    if (hitBoss) {
                        dmg = BossAiManager.applyPlayerHitToBoss(z, p, bossTarget, fixedMakanDmg, true, 200, nowLaser, 22, true);
                    } else if (hitPvp) {
                        dmg = (getZone(pvpTarget.mapId, pvpTarget.zoneId) == z && CombatDamageEngine.canPlayerAttackPlayer(p, pvpTarget, nowLaser))
                            ? applyActorHitToPlayer(z, p.playerId, p.name, pvpTarget, fixedMakanDmg, false, 200, nowLaser, true, true)
                            : 0L;
                    } else {
                        dmg = applyFixedEquipMobDamage(z, p, mobTarget, fixedMakanDmg, 200);
                    }
                    z.broadcast(18, out -> {
                        out.writeInt(p.playerId);
                        out.writeByte(22);
                        out.writeByte(1);
                        out.writeByte(primType);
                        out.writeInt(primId);
                        out.writeLong(dmg);
                    });
                    if (p.mobMeUntilMs > nowLaser && p.mobMeLevel > 0) {
                        BasicAttackBeamSkills.broadcastMobMeVisualShot(z, p.playerId, primType, primId);
                    }
                    schedule(() -> z.broadcast(18, out -> { out.writeInt(p.playerId); out.writeByte(22); out.writeByte(2); }), 450);
                }, 3000);
                break;
            }
            case 43: {
                // #43 Đẻ trứng (Namếc, NRO tid=12): 120s -> 240s, sát thương MobMe 30% -> 90%!
                final int eggLv = clampedLv;
                final int mobMeDurMs = DataMain.getSkillExtraDurationMs(43, eggLv, (eggLv + 5) * 20_000);
                p.isHuge = false;
                p.hugeUntilMs = 0L;
                p.mobMeLevel = (byte) eggLv;
                p.mobMeUntilMs = now + mobMeDurMs;
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(43);
                    out.writeByte(0); // Full egg-slam + hatch animation!
                    out.writeByte((byte) eggLv);
                    out.writeInt(mobMeDurMs);
                });
                PacketWriter.sendHudBuffTimers(p);
                break;
            }
            case 44: {
                // #44 Liên hoàn (Namếc, NRO tid=17): Rapid multi-strike combo with dedicated NRO poses & shockwaves (160% -> 190%)!
                final int lhPct = (lvDef != null && lvDef.damagePercent > 0) ? lvDef.damagePercent : (155 + clampedLv * 5);
                final int finishDelayMs = 220;
                BossAiManager.BossRuntime bossTarget = resolveTargetBossInRange(z, p, 44, clampedLv, targetType, targetId);
                PlayerAccount pvpTarget = (bossTarget == null && targetType == 1)
                    ? resolveTargetPvpPlayerInRange(z, p, 44, clampedLv, targetType, targetId, now) : null;
                LiveMob mobTarget = resolveTargetMobInRange(z, p, 44, clampedLv, targetType, targetId, false);
                boolean hitBoss = (bossTarget != null && (targetType == 1 || mobTarget == null));
                boolean hitPvp = (!hitBoss && pvpTarget != null && (targetType == 1 || mobTarget == null));
                if (!hitBoss && !hitPvp && mobTarget == null) break;

                List<long[]> mobHits = new ArrayList<>();
                List<long[]> bossHits = new ArrayList<>();
                final byte primType = (byte) ((hitBoss || hitPvp) ? 1 : 0);
                final int primId = hitBoss ? bossTarget.actor.playerId : (hitPvp ? pvpTarget.playerId : mobTarget.mobId);

                if (hitBoss) {
                    boolean isCrit = NroSkillPvpHelper.rollPlayerSkillCrit(p, bossTarget.actor.bindUntilMs, now);
                    long raw = computeRawPlayerSkillDamage(p, lhPct, isCrit);
                    long mainDmg = BossAiManager.applyPlayerHitToBoss(z, p, bossTarget, raw, false, finishDelayMs, now, 44, false);
                    bossHits.add(new long[]{primId, mainDmg, isCrit ? 1L : 0L});
                    if (p.mobMeUntilMs > now && p.mobMeLevel > 0 && BossAiManager.isBossAttackableInZone(bossTarget, z)) {
                        int mobMePct = NroSkillPvpHelper.getMobMeDamagePct(p.mobMeLevel);
                        long mRaw = computeRawPlayerSkillDamage(p, mobMePct, false);
                        long mobMeDmg = BossAiManager.applyPlayerHitToBoss(z, p, bossTarget, mRaw, false, finishDelayMs + 60, now, 43, false);
                        if (mobMeDmg > 0L) bossHits.add(new long[]{primId, mobMeDmg, 0L});
                    }
                } else if (hitPvp) {
                    boolean isCrit = NroSkillPvpHelper.rollPlayerSkillCrit(p, pvpTarget.bindUntilMs, now);
                    long raw = computeRawPlayerSkillDamage(p, lhPct, isCrit);
                    long mainDmg = CombatDamageEngine.applyActorHitToPlayer(z, p.playerId, p.name, pvpTarget, raw, isCrit, finishDelayMs, now, true, false, getSkillPiercePct(p, 44));
                    bossHits.add(new long[]{primId, mainDmg, isCrit ? 1L : 0L});
                    if (p.mobMeUntilMs > now && p.mobMeLevel > 0 && pvpTarget.hp > 0L) {
                        int mobMePct = NroSkillPvpHelper.getMobMeDamagePct(p.mobMeLevel);
                        long mRaw = computeRawPlayerSkillDamage(p, mobMePct, false);
                        long mobMeDmg = CombatDamageEngine.applyActorHitToPlayer(z, p.playerId, p.name, pvpTarget, mRaw, false, finishDelayMs + 60, now, true, false, getSkillPiercePct(p, 43));
                        if (mobMeDmg > 0L) bossHits.add(new long[]{primId, mobMeDmg, 0L});
                    }
                } else {
                    boolean isCrit = NroSkillPvpHelper.rollPlayerSkillCrit(p, mobTarget.bindUntilMs, now);
                    long mainDmg = applyMobDamage(z, p, mobTarget, lhPct, isCrit, finishDelayMs);
                    mobHits.add(new long[]{primId, mainDmg, isCrit ? 1L : 0L});
                    if (p.mobMeUntilMs > now && p.mobMeLevel > 0 && mobTarget.hp > 0) {
                        int mobMePct = NroSkillPvpHelper.getMobMeDamagePct(p.mobMeLevel);
                        long mobMeDmg = applyMobDamage(z, p, mobTarget, mobMePct, false, finishDelayMs + 60);
                        if (mobMeDmg > 0L) mobHits.add(new long[]{primId, mobMeDmg, 0L});
                    }
                }

                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(44);
                    out.writeByte((byte) clampedLv);
                    out.writeByte(primType);
                    out.writeInt(primId);
                    out.writeByte(mobHits.size());
                    for (long[] r : mobHits) {
                        out.writeInt((int) r[0]);
                        out.writeLong(r[1]);
                        out.writeByte((byte) r[2]);
                    }
                    out.writeByte(bossHits.size());
                    for (long[] r : bossHits) {
                        out.writeInt((int) r[0]);
                        out.writeLong(r[1]);
                        out.writeByte((byte) r[2]);
                    }
                });
                if (p.mobMeUntilMs > now && p.mobMeLevel > 0) {
                    BasicAttackBeamSkills.broadcastMobMeVisualShot(z, p.playerId, primType, primId);
                }
                break;
            }
            case 45: {
                // #45 Biến Sôcôla (Namếc, 30s cố định, +10% -> +40% sát thương phải nhận, hỗ trợ PvP!)
                final int socolaMs = DataMain.getSkillExtraDurationMs(45, clampedLv, 30_000);
                final int bonusPct = DataMain.getSkillExtraEffectPct(45, clampedLv, 5 + clampedLv * 5);
                if (targetType == 1 && targetId < 0) {
                    NroSkillPvpHelper.tryApplySingleTargetPvpCcToPet(z, p, 45, clampedLv, targetType, targetId, socolaMs, bonusPct, now);
                    break;
                }
                BossAiManager.BossRuntime bossTarget = resolveTargetBossInRange(z, p, 45, clampedLv, targetType, targetId);
                PlayerAccount pvpTarget = (bossTarget == null && targetType == 1)
                    ? resolveTargetPvpPlayerInRange(z, p, 45, clampedLv, targetType, targetId, now) : null;
                LiveMob mobTarget = resolveTargetMobInRange(z, p, 45, clampedLv, targetType, targetId, false);
                boolean hitBoss = (bossTarget != null && (targetType == 1 || mobTarget == null));
                boolean hitPvp = (!hitBoss && pvpTarget != null && (targetType == 1 || mobTarget == null));
                if (!hitBoss && !hitPvp && mobTarget == null) break;

                if (hitPvp) {
                    NroSkillPvpHelper.applySingleTargetPvpCc(z, p, pvpTarget, 45, socolaMs, bonusPct, now);
                    break;
                }
                final byte primType = (byte) (hitBoss ? 1 : 0);
                final int primId = hitBoss ? bossTarget.actor.playerId : mobTarget.mobId;

                if (hitBoss) {
                    if (BossAiManager.isBossImmuneCc(bossTarget)) {
                        BossAiManager.notifyCcImmuneBoss(z, bossTarget);
                        break;
                    }
                    if (BossRuntime.isBossShieldActive(bossTarget, now)) break;
                }
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(45);
                    out.writeByte(0);
                    out.writeByte(primType);
                    out.writeInt(primId);
                    out.writeInt(socolaMs);
                });
                schedule(() -> {
                    long tNow = System.currentTimeMillis();
                    if (hitBoss) {
                        synchronized (BossAiManager.BOSS_LOCK) {
                            if (!BossAiManager.isBossAttackableInZone(bossTarget, z)
                                || BossAiManager.isBossImmuneCc(bossTarget)
                                || BossRuntime.isBossShieldActive(bossTarget, tNow)) return;
                            bossTarget.actor.socolaUntilMs = tNow + socolaMs;
                            bossTarget.actor.socolaBonusPct = bonusPct;
                        }
                    } else {
                        if (mobTarget.hp <= 0) return;
                        mobTarget.socolaUntilMs = tNow + socolaMs;
                        mobTarget.socolaBonusPct = bonusPct;
                    }
                }, 320);
                break;
            }

            default:
                return false;
        }
        return true;
    }
}
