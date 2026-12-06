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
                // NRO Trị thương (Studio-editable % HP & KI heal, revives knocked-out teammate!)
                PlayerAccount targetPlayer = p;
                if (targetType == 1 && targetId > 0) {
                    for (PlayerAccount other : z.players) if (other.playerId == targetId) targetPlayer = other;
                }
                final PlayerAccount healed = targetPlayer;
                boolean wasDead = (healed.hp <= 0);
                long healPct = DataMain.getSkillExtraEffectPct(18, clampedLv, 45 + clampedLv * 5);
                if (wasDead) {
                    ensureHumanFormOnRevive(z, healed);
                    healed.hp = Math.max(1L, (healed.maxHp * healPct) / 100L);
                    healed.mp = Math.max(1L, (healed.maxMp * healPct) / 100L);
                    if (healed.conn != null) PacketWriter.send(healed.conn, 30, out -> out.writeByte(0));
                    z.broadcast(17, out -> { out.writeByte(1); out.writeInt(healed.playerId); });
                } else {
                    healed.hp = Math.min(healed.maxHp, healed.hp + (healed.maxHp * healPct) / 100L);
                    healed.mp = Math.min(healed.maxMp, healed.mp + (healed.maxMp * healPct) / 100L);
                }
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(18);
                    out.writeInt(healed.playerId);
                });
                PacketWriter.sendHpMpUpdate(healed.conn, healed);
                break;
            }
            case 22: {
                // NRO Makankosappo (id=77..83): 2.0s locked 2-finger forehead charge -> drains 100% current KI,
                // dealing strictly KI hành trang (equipMaxMp) * (200%->500%) * (drainedKi/maxMp) — NO buffs/debuffs/crit!
                BossAiManager.BossRuntime bossTarget = resolveTargetBoss(z, p, targetType, targetId);
                LiveMob mobTarget = resolveTargetMob(z, p, targetType, targetId);
                final boolean hitBoss = (bossTarget != null && (targetType == 1 || mobTarget == null));
                if (!hitBoss && mobTarget == null) break;
                final int makanLv = clampedLv;
                final int makanPct = (lvDef != null && lvDef.damagePercent > 0) ? lvDef.damagePercent : (150 + makanLv * 50);
                final byte primType = (byte) (hitBoss ? 1 : 0);
                final int primId = hitBoss ? bossTarget.actor.playerId : mobTarget.mobId;
                p.skillLockUntilMs = now + 2000L;
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(22);
                    out.writeByte(0);
                    out.writeByte(primType);
                    out.writeInt(primId);
                });
                schedule(() -> {
                    p.skillLockUntilMs = 0L;
                    if (p.hp <= 0 || getZone(p.mapId, p.zoneId) != z) {
                        z.broadcast(18, out -> { out.writeInt(p.playerId); out.writeByte(22); out.writeByte(2); });
                        return;
                    }
                    long nowLaser = System.currentTimeMillis();
                    long drainedKi = p.mp;
                    double kiRatio = Math.min(1.0, Math.max(0.05, (double) drainedKi / Math.max(1.0, (double) p.maxMp)));
                    p.mp = 0L;
                    p.lastSkillUseMs.put(22, nowLaser);
                    PacketWriter.sendHpMpUpdate(p.conn, p);
                    PacketWriter.send(p.conn, 28, out -> {
                        out.writeByte(0);
                        out.writeByte(22);
                        out.writeInt(0);
                    });
                    final long fixedMakanDmg = Math.max(50L, Math.round(p.equipMaxMp * (makanPct / 100.0) * kiRatio));
                    final long dmg;
                    if (hitBoss) {
                        dmg = BossAiManager.applyPlayerHitToBoss(z, p, bossTarget, fixedMakanDmg, true, 200, nowLaser, 22, true);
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
                }, 2000);
                break;
            }
            case 43: {
                // #43 Đẻ trứng (Namếc, NRO tid=12): Slams Namekian Egg onto ground -> hatches into NRO MobMe Lv.1..7 (60s -> 180s = 1p..3p)!
                final int eggLv = clampedLv;
                final int mobMeDurMs = DataMain.getSkillExtraDurationMs(43, eggLv, (60 + (eggLv - 1) * 20) * 1000);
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
                    boolean forceCrit = (now < bossTarget.actor.bindUntilMs);
                    boolean isCrit = forceCrit || (ThreadLocalRandom.current().nextInt(1000) < p.crit);
                    long raw = computeRawPlayerSkillDamage(p, lhPct, isCrit);
                    long mainDmg = BossAiManager.applyPlayerHitToBoss(z, p, bossTarget, raw, false, finishDelayMs, now);
                    bossHits.add(new long[]{primId, mainDmg, isCrit ? 1L : 0L});
                    if (p.mobMeUntilMs > now && p.mobMeLevel > 0 && BossAiManager.isBossAttackableInZone(bossTarget, z)) {
                        int mobMePct = DataMain.getSkillExtraEffectPct(43, p.mobMeLevel, 45 + Math.min(7, p.mobMeLevel) * 5);
                        long mRaw = computeRawPlayerSkillDamage(p, mobMePct, false);
                        long mobMeDmg = BossAiManager.applyPlayerHitToBoss(z, p, bossTarget, mRaw, false, finishDelayMs + 60, now);
                        if (mobMeDmg > 0L) bossHits.add(new long[]{primId, mobMeDmg, 0L});
                    }
                } else if (hitPvp) {
                    boolean forceCrit = (now < pvpTarget.bindUntilMs);
                    boolean isCrit = forceCrit || (ThreadLocalRandom.current().nextInt(1000) < p.crit);
                    long raw = computeRawPlayerSkillDamage(p, lhPct, isCrit);
                    long mainDmg = CombatDamageEngine.applyActorHitToPlayer(z, p.playerId, p.name, pvpTarget, raw, isCrit, finishDelayMs, now, true);
                    bossHits.add(new long[]{primId, mainDmg, isCrit ? 1L : 0L});
                    if (p.mobMeUntilMs > now && p.mobMeLevel > 0 && pvpTarget.hp > 0L) {
                        int mobMePct = DataMain.getSkillExtraEffectPct(43, p.mobMeLevel, 45 + Math.min(7, p.mobMeLevel) * 5);
                        long mRaw = computeRawPlayerSkillDamage(p, mobMePct, false);
                        long mobMeDmg = CombatDamageEngine.applyActorHitToPlayer(z, p.playerId, p.name, pvpTarget, mRaw, false, finishDelayMs + 60, now, true);
                        if (mobMeDmg > 0L) bossHits.add(new long[]{primId, mobMeDmg, 0L});
                    }
                } else {
                    boolean forceCrit = (now < mobTarget.bindUntilMs);
                    boolean isCrit = forceCrit || (ThreadLocalRandom.current().nextInt(1000) < p.crit);
                    long mainDmg = applyMobDamage(z, p, mobTarget, lhPct, isCrit, finishDelayMs);
                    mobHits.add(new long[]{primId, mainDmg, isCrit ? 1L : 0L});
                    if (p.mobMeUntilMs > now && p.mobMeLevel > 0 && mobTarget.hp > 0) {
                        int mobMePct = DataMain.getSkillExtraEffectPct(43, p.mobMeLevel, 45 + Math.min(7, p.mobMeLevel) * 5);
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
                // #45 Biến Sôcôla (Namếc, NRO tid=18): Transforms target into NRO Sôcôla (#4133 / 35334) for (13+lv*2)s = 15s..27s!
                BossAiManager.BossRuntime bossTarget = resolveTargetBossInRange(z, p, 45, clampedLv, targetType, targetId);
                LiveMob mobTarget = resolveTargetMobInRange(z, p, 45, clampedLv, targetType, targetId, false);
                boolean hitBoss = (bossTarget != null && (targetType == 1 || mobTarget == null));
                if (!hitBoss && mobTarget == null) break;

                final int socolaMs = DataMain.getSkillExtraDurationMs(45, clampedLv, (13 + clampedLv * 2) * 1000);
                final int bonusPct = DataMain.getSkillExtraEffectPct(45, clampedLv, 25 + clampedLv * 5);
                final byte primType = (byte) (hitBoss ? 1 : 0);
                final int primId = hitBoss ? bossTarget.actor.playerId : mobTarget.mobId;

                if (hitBoss && bossTarget.spec.immuneCc) {
                    BossAiManager.notifyCcImmuneBoss(z, bossTarget);
                    break;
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
                        if (!BossAiManager.isBossAttackableInZone(bossTarget, z)) return;
                        bossTarget.actor.socolaUntilMs = tNow + socolaMs;
                        bossTarget.actor.socolaBonusPct = bonusPct;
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
