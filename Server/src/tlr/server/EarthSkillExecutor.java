package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

import static tlr.server.GameWorld.*;
import static tlr.server.CombatDamageEngine.*;

/**
 * Thực thi Kỹ Năng Hệ Trái Đất (#3 Thái Dương Hạ San, #40 Kaioken, #9 Quả Cầu Kênh Khi, #41 DCTT, #42 Thôi Miên).
 */
public final class EarthSkillExecutor {
    private EarthSkillExecutor() {}

    static boolean tryExecute(ZoneInstance z, PlayerAccount p, int skillId, int learnedLv, int clampedLv,
                               DataMain.SkillLevelDef lvDef, int dmgPct, long mpCost, int targetType, int targetId, long now) {
        switch (skillId) {
            case 3: {
                // NRO Thái Dương Hạ San (Studio-editable stun duration & radius!)
                int blindMs = DataMain.getSkillExtraDurationMs(3, clampedLv, (clampedLv + 2) * 1000);
                float defaultBlindRad = (lvDef != null && lvDef.rangeX > 0f) ? lvDef.rangeX : (260f + clampedLv * 62f);
                float blindRadius = DataMain.getSkillExtraRadiusPx(3, clampedLv, defaultBlindRad);
                List<LiveMob> hitMobs = findMobsNear(z, p.x, p.y, blindRadius);
                List<BossAiManager.BossRuntime> rawBosses = BossAiManager.findAttackableBossesNear(z, p.x, p.y, blindRadius);
                List<BossAiManager.BossRuntime> hitBosses = new ArrayList<>();
                for (BossAiManager.BossRuntime br : rawBosses) {
                    if (br.spec.immuneCc) {
                        BossAiManager.notifyCcImmuneBoss(z, br);
                    } else {
                        br.actor.blindUntilMs = now + blindMs;
                        hitBosses.add(br);
                    }
                }
                for (LiveMob m : hitMobs) m.blindUntilMs = now + blindMs;
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(3);
                    out.writeByte(hitBosses.size());
                    for (BossAiManager.BossRuntime br : hitBosses) {
                        out.writeInt(br.actor.playerId);
                        out.writeInt(blindMs);
                    }
                    out.writeByte(hitMobs.size());
                    for (LiveMob m : hitMobs) {
                        out.writeInt(m.mobId);
                        out.writeInt(blindMs);
                    }
                });
                for (BossAiManager.BossRuntime br : hitBosses) {
                    final int bid = br.actor.playerId;
                    z.broadcast(80, out -> {
                        out.writeByte(0);
                        out.writeByte(0);
                        out.writeInt(bid);
                        out.writeInt(blindMs);
                    });
                }
                for (LiveMob m : hitMobs) {
                    z.broadcast(80, out -> {
                        out.writeByte(0);
                        out.writeByte(1);
                        out.writeInt(m.mobId);
                        out.writeInt(blindMs);
                    });
                }
                break;
            }
            case 6:
            case 40: {
                // NRO Kaioken (#40 cloned 7-level Earth skill: 160%->220%, CD 0.5s, burns 10% HP & 10% MP):
                final int kaioPct = (lvDef != null && lvDef.damagePercent > 0) ? lvDef.damagePercent : (150 + clampedLv * 10);
                final int finishDelayMs = 240;
                final byte wireSid = (byte) (skillId == 40 ? 40 : 1);
                BossAiManager.BossRuntime bossTarget = resolveTargetBossInRange(z, p, skillId, clampedLv, targetType, targetId);
                PlayerAccount pvpTarget = (bossTarget == null && targetType == 1)
                    ? resolveTargetPvpPlayerInRange(z, p, skillId, clampedLv, targetType, targetId, now) : null;
                if ((bossTarget != null || pvpTarget != null) && (targetType == 1 || resolveTargetMob(z, p, targetType, targetId) == null)) {
                    long hpBurn = Math.max(1L, p.maxHp / 10L);
                    p.hp = Math.max(1L, p.hp - hpBurn);
                    PacketWriter.sendHpMpUpdate(p.conn, p);
                    boolean isCrit = ThreadLocalRandom.current().nextInt(1000) < p.crit;
                    long raw = computeRawPlayerSkillDamage(p, kaioPct, isCrit);
                    final int bId = bossTarget != null ? bossTarget.actor.playerId : pvpTarget.playerId;
                    long mainDmg = bossTarget != null
                        ? BossAiManager.applyPlayerHitToBoss(z, p, bossTarget, raw, false, finishDelayMs, now)
                        : CombatDamageEngine.applyActorHitToPlayer(z, p.playerId, p.name, pvpTarget, raw, isCrit, finishDelayMs, now, true);
                    List<long[]> bossHits = new ArrayList<>();
                    bossHits.add(new long[]{bId, mainDmg, isCrit ? 1L : 0L});
                    if (p.mobMeUntilMs > now && p.mobMeLevel > 0) {
                        int mobMePct = 45 + Math.min(7, p.mobMeLevel) * 5;
                        long mRaw = computeRawPlayerSkillDamage(p, mobMePct, false);
                        long mobMeDmg = 0L;
                        if (bossTarget != null && BossAiManager.isBossAttackableInZone(bossTarget, z)) {
                            mobMeDmg = BossAiManager.applyPlayerHitToBoss(z, p, bossTarget, mRaw, false, finishDelayMs, now);
                        } else if (pvpTarget != null && pvpTarget.hp > 0L) {
                            mobMeDmg = CombatDamageEngine.applyActorHitToPlayer(z, p.playerId, p.name, pvpTarget, mRaw, false, finishDelayMs, now, true);
                        }
                        if (mobMeDmg > 0L) bossHits.add(new long[]{bId, mobMeDmg, 0L});
                    }
                    if (skillId == 40) {
                        z.broadcast(18, out -> {
                            out.writeInt(p.playerId);
                            out.writeByte(40);
                            out.writeByte(clampedLv);
                            out.writeByte(1);
                            out.writeInt(bId);
                            out.writeByte(0);
                            out.writeByte(bossHits.size());
                            for (long[] r : bossHits) {
                                out.writeInt((int) r[0]);
                                out.writeLong(r[1]);
                                out.writeByte((byte) r[2]);
                            }
                        });
                    } else {
                        z.broadcast(18, out -> {
                            out.writeInt(p.playerId);
                            out.writeByte(wireSid);
                            out.writeByte(1);
                            out.writeInt(bId);
                            out.writeByte(0);
                            out.writeByte(bossHits.size());
                            for (long[] r : bossHits) {
                                out.writeInt((int) r[0]);
                                out.writeLong(r[1]);
                                out.writeByte((byte) r[2]);
                            }
                        });
                        z.broadcast(18, out -> {
                            out.writeInt(p.playerId);
                            out.writeByte(6);
                            out.writeByte(0);
                            out.writeInt(700 + clampedLv);
                        });
                    }
                    if (p.mobMeUntilMs > now && p.mobMeLevel > 0) {
                        BasicAttackBeamSkills.broadcastMobMeVisualShot(z, p.playerId, (byte) 1, bId);
                    }
                    break;
                }
                LiveMob kaioTarget = resolveTargetMobInRange(z, p, skillId, clampedLv, targetType, targetId, false);
                if (kaioTarget == null) kaioTarget = resolveTargetMob(z, p, targetType, targetId);
                if (kaioTarget == null) break;
                long hpBurn = Math.max(1L, p.maxHp / 10L);
                p.hp = Math.max(1L, p.hp - hpBurn);
                PacketWriter.sendHpMpUpdate(p.conn, p);
                boolean isCrit = ThreadLocalRandom.current().nextInt(100) < p.crit;
                long mainDmg = applyMobDamage(z, p, kaioTarget, kaioPct, isCrit, finishDelayMs);
                List<long[]> kaioHits = new ArrayList<>();
                kaioHits.add(new long[]{kaioTarget.mobId, mainDmg, isCrit ? 1L : 0L});
                if (p.mobMeUntilMs > now && p.mobMeLevel > 0 && kaioTarget.hp > 0) {
                    int mobMePct = 45 + Math.min(7, p.mobMeLevel) * 5;
                    long mobMeDmg = applyMobDamage(z, p, kaioTarget, mobMePct, false, finishDelayMs);
                    if (mobMeDmg > 0) {
                        kaioHits.add(new long[]{kaioTarget.mobId, mobMeDmg, 0L});
                    }
                }
                final int mId = kaioTarget.mobId;
                final byte mLv = p.mobMeLevel;
                if (skillId == 40) {
                    z.broadcast(18, out -> {
                        out.writeInt(p.playerId);
                        out.writeByte(40);
                        out.writeByte(clampedLv);
                        out.writeByte(0);
                        out.writeInt(mId);
                        out.writeByte(kaioHits.size());
                        for (long[] r : kaioHits) {
                            out.writeInt((int) r[0]);
                            out.writeLong(r[1]);
                            out.writeByte((byte) r[2]);
                        }
                        out.writeByte(0);
                    });
                } else {
                    z.broadcast(18, out -> {
                        out.writeInt(p.playerId);
                        out.writeByte(1);
                        out.writeByte(0);
                        out.writeInt(mId);
                        out.writeByte(kaioHits.size());
                        for (long[] r : kaioHits) {
                            out.writeInt((int) r[0]);
                            out.writeLong(r[1]);
                            out.writeByte((byte) r[2]);
                        }
                        out.writeByte(0);
                    });
                    z.broadcast(18, out -> {
                        out.writeInt(p.playerId);
                        out.writeByte(6);
                        out.writeByte(0);
                        out.writeInt(700 + clampedLv);
                    });
                }
                if (p.mobMeUntilMs > now && mLv > 0) {
                    BasicAttackBeamSkills.broadcastMobMeVisualShot(z, p.playerId, (byte) 0, mId);
                }
                break;
            }
            case 9: {
                // NRO Quả cầu kênh khi (id=70..76): 450ms fly-up + 2000ms overhead Spirit Bomb -> hurl at EXACT primary target (Mob OR Character-Boss)!
                BossAiManager.BossRuntime bossPrimary = resolveTargetBoss(z, p, targetType, targetId);
                LiveMob mobPrimary = resolveTargetMob(z, p, targetType, targetId);
                final boolean useBossPrimary = (bossPrimary != null && (targetType == 1 || mobPrimary == null));
                if (!useBossPrimary && mobPrimary == null) break;

                final int qckkLv = clampedLv;
                final int chargeMs = 2450;
                final int flightImpactMs = 380;
                final float aoeRadius = DataMain.getSkillExtraRadiusPx(9, qckkLv, 350f + qckkLv * 30f);
                final int qckkPct = (lvDef != null && lvDef.damagePercent > 0) ? lvDef.damagePercent : (400 + qckkLv * 100);
                final long qckkMpCost = mpCost;
                final byte primType = (byte) (useBossPrimary ? 1 : 0);
                final int primId = useBossPrimary ? bossPrimary.actor.playerId : mobPrimary.mobId;

                p.skillLockUntilMs = now + chargeMs;
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(9);
                    out.writeByte(0);
                    out.writeInt(chargeMs);
                    out.writeByte(primType);
                    out.writeInt(primId);
                });
                schedule(() -> {
                    p.skillLockUntilMs = 0L;
                    if (p.hp <= 0 || getZone(p.mapId, p.zoneId) != z) {
                        z.broadcast(18, out -> { out.writeInt(p.playerId); out.writeByte(9); out.writeByte(3); });
                        return;
                    }
                    long nowThrow = System.currentTimeMillis();
                    p.mp = Math.max(0L, p.mp - qckkMpCost);
                    p.lastSkillUseMs.put(9, nowThrow);
                    PacketWriter.sendHpMpUpdate(p.conn, p);
                    PacketWriter.send(p.conn, 28, out -> {
                        out.writeByte(0);
                        out.writeByte(9);
                        out.writeInt(0);
                    });
                    float cx = useBossPrimary ? bossPrimary.actor.x : mobPrimary.x;
                    float cy = useBossPrimary ? bossPrimary.actor.y : mobPrimary.y;

                    List<LiveMob> hits = findMobsNear(z, cx, cy, aoeRadius);
                    if (!useBossPrimary && mobPrimary != null) {
                        hits.remove(mobPrimary);
                        if (mobPrimary.hp > 0) hits.add(0, mobPrimary);
                    }
                    // Authentic NRO Quả cầu kênh khi: strictly SĐ hành trang (equipAttack) * % + 10% surrounding normal mob MaxHP, NO buffs/debuffs/crit!
                    long surroundingMobHpBonus = 0L;
                    for (LiveMob hm : hits) {
                        if (!hm.isWorldBoss && hm.templateId != 95 && hm.hp > 0) {
                            surroundingMobHpBonus += hm.maxHp / 10L;
                        }
                    }
                    final long fixedQckkDmg = Math.max(50L, Math.round(p.equipAttack * (qckkPct / 100.0)) + surroundingMobHpBonus);

                    Map<Integer, Long> mobDmgs = new LinkedHashMap<>();
                    for (LiveMob hm : hits) {
                        mobDmgs.put(hm.mobId, applyFixedEquipMobDamage(z, p, hm, fixedQckkDmg, flightImpactMs));
                    }

                    List<BossAiManager.BossRuntime> bHits = BossAiManager.findAttackableBossesNear(z, cx, cy, aoeRadius);
                    if (useBossPrimary && BossAiManager.isBossAttackableInZone(bossPrimary, z)) {
                        bHits.remove(bossPrimary);
                        bHits.add(0, bossPrimary);
                    }
                    Map<Integer, Long> bossDmgs = new LinkedHashMap<>();
                    for (BossAiManager.BossRuntime br : bHits) {
                        bossDmgs.put(br.actor.playerId, BossAiManager.applyPlayerHitToBoss(z, p, br, fixedQckkDmg, true, flightImpactMs, nowThrow, 9, true));
                    }

                    z.broadcast(18, out -> {
                        out.writeInt(p.playerId);
                        out.writeByte(9);
                        out.writeByte(1);
                        out.writeFloat(1.35f + qckkLv * 0.08f);
                        out.writeByte(primType);
                        out.writeInt(primId);
                        out.writeByte(mobDmgs.size());
                        for (Map.Entry<Integer, Long> e : mobDmgs.entrySet()) {
                            out.writeInt(e.getKey());
                            out.writeLong(e.getValue());
                            out.writeByte(0);
                        }
                        out.writeByte(bossDmgs.size());
                        for (Map.Entry<Integer, Long> e : bossDmgs.entrySet()) {
                            out.writeInt(e.getKey());
                            out.writeLong(e.getValue());
                            out.writeByte(0);
                        }
                    });
                    schedule(() -> z.broadcast(18, out -> {
                        out.writeInt(p.playerId);
                        out.writeByte(9);
                        out.writeByte(3);
                    }), 600);
                }, chargeMs);
                break;
            }
            case 41: {
                // #41 Dịch chuyển tức thời (Trái Đất, NRO tid=20): Instant teleport to target + 200% Crit strike + Stun (lv+1)*500ms!
                BossAiManager.BossRuntime bossTarget = resolveTargetBossInRange(z, p, 41, clampedLv, targetType, targetId);
                PlayerAccount pvpTarget = (bossTarget == null && targetType == 1)
                    ? resolveTargetPvpPlayerInRange(z, p, 41, clampedLv, targetType, targetId, now) : null;
                LiveMob mobTarget = resolveTargetMobInRange(z, p, 41, clampedLv, targetType, targetId, false);
                boolean hitBoss = (bossTarget != null && (targetType == 1 || mobTarget == null));
                boolean hitPvp = (!hitBoss && pvpTarget != null && (targetType == 1 || mobTarget == null));
                if (!hitBoss && !hitPvp && mobTarget == null) break;

                DataMain.MapDef md = DataMain.MAPS.get(p.mapId);
                final float oldX = p.x;
                final float oldY = p.y;
                float destX;
                float destY;
                if (hitBoss) {
                    destX = bossTarget.actor.x + (p.x < bossTarget.actor.x ? -54f : 54f);
                    destX = Math.max(70f, Math.min((md != null ? md.pixelW : 1600) - 70f, destX));
                    destY = bossTarget.actor.y;
                } else if (hitPvp) {
                    destX = pvpTarget.x + (p.x < pvpTarget.x ? -54f : 54f);
                    destX = Math.max(70f, Math.min((md != null ? md.pixelW : 1600) - 70f, destX));
                    destY = pvpTarget.y;
                } else {
                    destX = mobTarget.x + (p.x < mobTarget.x ? -52f : 52f);
                    destX = Math.max(70f, Math.min((md != null ? md.pixelW : 1600) - 70f, destX));
                    destY = mobTarget.y;
                }
                p.x = destX;
                p.y = destY;
                z.broadcast(16, out -> {
                    out.writeInt(p.playerId);
                    out.writeFloat(p.x);
                    out.writeFloat(p.y);
                });

                final int stunMs = DataMain.getSkillExtraDurationMs(41, clampedLv, (clampedLv + 1) * 500);
                final int strikePct = (lvDef != null && lvDef.damagePercent > 0) ? lvDef.damagePercent : 200;
                List<long[]> mobHits = new ArrayList<>();
                List<long[]> bossHits = new ArrayList<>();
                final byte primType = (byte) ((hitBoss || hitPvp) ? 1 : 0);
                final int primId = hitBoss ? bossTarget.actor.playerId : (hitPvp ? pvpTarget.playerId : mobTarget.mobId);

                if (hitBoss) {
                    long raw = computeRawPlayerSkillDamage(p, strikePct, true);
                    long dealt = BossAiManager.applyPlayerHitToBoss(z, p, bossTarget, raw, false, 180, now, 41, false);
                    bossHits.add(new long[]{primId, dealt, 1L});
                    if (bossTarget.spec.immuneCc) {
                        BossAiManager.notifyCcImmuneBoss(z, bossTarget);
                    } else {
                        bossTarget.actor.blindUntilMs = Math.max(bossTarget.actor.blindUntilMs, now + stunMs);
                        z.broadcast(80, out -> {
                            out.writeByte(4);
                            out.writeByte(0);
                            out.writeInt(primId);
                            out.writeInt(stunMs);
                        });
                    }
                    if (p.mobMeUntilMs > now && p.mobMeLevel > 0 && BossAiManager.isBossAttackableInZone(bossTarget, z)) {
                        int mobMePct = 45 + Math.min(7, p.mobMeLevel) * 5;
                        long mRaw = computeRawPlayerSkillDamage(p, mobMePct, false);
                        long mobMeDmg = BossAiManager.applyPlayerHitToBoss(z, p, bossTarget, mRaw, false, 240, now, 43, false);
                        if (mobMeDmg > 0L) bossHits.add(new long[]{primId, mobMeDmg, 0L});
                    }
                } else if (hitPvp) {
                    long raw = computeRawPlayerSkillDamage(p, strikePct, true);
                    long dealt = CombatDamageEngine.applyActorHitToPlayer(z, p.playerId, p.name, pvpTarget, raw, true, 180, now, true);
                    bossHits.add(new long[]{primId, dealt, 1L});
                    if (now >= pvpTarget.shieldUntilMs) {
                        pvpTarget.blindUntilMs = Math.max(pvpTarget.blindUntilMs, now + stunMs);
                        z.broadcast(80, out -> {
                            out.writeByte(4);
                            out.writeByte(0);
                            out.writeInt(primId);
                            out.writeInt(stunMs);
                        });
                        PacketWriter.sendHudBuffTimers(pvpTarget);
                    }
                } else {
                    long dealt = applyMobDamage(z, p, mobTarget, strikePct, true, 180);
                    mobHits.add(new long[]{primId, dealt, 1L});
                    mobTarget.blindUntilMs = Math.max(mobTarget.blindUntilMs, now + stunMs);
                    if (p.mobMeUntilMs > now && p.mobMeLevel > 0 && mobTarget.hp > 0) {
                        int mobMePct = 45 + Math.min(7, p.mobMeLevel) * 5;
                        long mobMeDmg = applyMobDamage(z, p, mobTarget, mobMePct, false, 240);
                        if (mobMeDmg > 0L) mobHits.add(new long[]{primId, mobMeDmg, 0L});
                    }
                    z.broadcast(80, out -> {
                        out.writeByte(4);
                        out.writeByte(1);
                        out.writeInt(primId);
                        out.writeInt(stunMs);
                    });
                }

                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(41);
                    out.writeByte(clampedLv);
                    out.writeFloat(oldX);
                    out.writeFloat(oldY);
                    out.writeByte(primType);
                    out.writeInt(primId);
                    out.writeInt(stunMs);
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
            case 42: {
                // #42 Thôi miên (Trái Đất, NRO tid=22): Puts target to sleep (lv+4)*1000ms (5s->11s) + NRO red Zzz!
                BossAiManager.BossRuntime bossTarget = resolveTargetBossInRange(z, p, 42, clampedLv, targetType, targetId);
                LiveMob mobTarget = resolveTargetMobInRange(z, p, 42, clampedLv, targetType, targetId, false);
                boolean hitBoss = (bossTarget != null && (targetType == 1 || mobTarget == null));
                if (!hitBoss && mobTarget == null) break;

                final int sleepMs = DataMain.getSkillExtraDurationMs(42, clampedLv, (clampedLv + 4) * 1000);
                final int wakeBonus = DataMain.getSkillExtraEffectPct(42, clampedLv, 40 + clampedLv * 10);
                final byte primType = (byte) (hitBoss ? 1 : 0);
                final int primId = hitBoss ? bossTarget.actor.playerId : mobTarget.mobId;

                if (hitBoss) {
                    if (bossTarget.spec.immuneCc) {
                        BossAiManager.notifyCcImmuneBoss(z, bossTarget);
                        break;
                    }
                    bossTarget.actor.sleepUntilMs = now + sleepMs;
                    bossTarget.actor.sleepWakeBonusPct = wakeBonus;
                    z.broadcast(80, out -> {
                        out.writeByte(5);
                        out.writeByte(0);
                        out.writeInt(primId);
                        out.writeInt(sleepMs);
                    });
                } else {
                    mobTarget.sleepUntilMs = now + sleepMs;
                    mobTarget.sleepWakeBonusPct = wakeBonus;
                    z.broadcast(80, out -> {
                        out.writeByte(5);
                        out.writeByte(1);
                        out.writeInt(primId);
                        out.writeInt(sleepMs);
                    });
                }
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(42);
                    out.writeByte(0);
                    out.writeByte(primType);
                    out.writeInt(primId);
                    out.writeInt(sleepMs);
                });
                break;
            }

            default:
                return false;
        }
        return true;
    }
}
