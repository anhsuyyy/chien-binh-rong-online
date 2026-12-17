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
                List<BossAiManager.BossRuntime> rawBosses = BossAiManager.findAttackableBossesNear(z, p.x, p.y, blindRadius, p.playerId);
                List<BossAiManager.BossRuntime> hitBosses = new ArrayList<>();
                for (BossAiManager.BossRuntime br : rawBosses) {
                    if (BossAiManager.isBossImmuneCc(br)) {
                        BossAiManager.notifyCcImmuneBoss(z, br);
                    } else {
                        boolean applied = false;
                        synchronized (BossAiManager.BOSS_LOCK) {
                            if (!BossRuntime.isBossShieldActive(br, now)) {
                                br.actor.blindUntilMs = now + blindMs;
                                applied = true;
                            }
                        }
                        if (applied) hitBosses.add(br);
                    }
                }
                for (LiveMob m : hitMobs) m.blindUntilMs = now + blindMs;
                List<PlayerAccount> hitPvp = NroSkillPvpHelper.applyPvpTaiyokenBlind(z, p, blindRadius, blindMs, now);
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(3);
                    out.writeByte(hitBosses.size() + hitPvp.size());
                    for (BossAiManager.BossRuntime br : hitBosses) {
                        out.writeInt(br.actor.playerId);
                        out.writeInt(blindMs);
                    }
                    for (PlayerAccount sp : hitPvp) {
                        out.writeInt(sp.playerId);
                        out.writeInt(sp.petOwnerMaster == null ? (int) ItemOptionDiversityHelper.reduceBlindDurationMs(sp, blindMs) : blindMs);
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
                NroSkillPvpHelper.broadcastPvpTaiyokenEffects(z, p, hitPvp, blindMs, now);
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
                    long tBind = bossTarget != null ? bossTarget.actor.bindUntilMs : pvpTarget.bindUntilMs;
                    boolean isCrit = NroSkillPvpHelper.rollPlayerSkillCrit(p, tBind, now);
                    long raw = computeRawPlayerSkillDamage(p, kaioPct, isCrit);
                    final int bId = bossTarget != null ? bossTarget.actor.playerId : pvpTarget.playerId;
                    long mainDmg = bossTarget != null
                        ? BossAiManager.applyPlayerHitToBoss(z, p, bossTarget, raw, false, finishDelayMs, now, skillId, false)
                        : CombatDamageEngine.applyActorHitToPlayer(z, p.playerId, p.name, pvpTarget, raw, isCrit, finishDelayMs, now, true, false, getSkillPiercePct(p, skillId));
                    List<long[]> bossHits = new ArrayList<>();
                    bossHits.add(new long[]{bId, mainDmg, isCrit ? 1L : 0L});
                    if (p.mobMeUntilMs > now && p.mobMeLevel > 0) {
                        int mobMePct = NroSkillPvpHelper.getMobMeDamagePct(p.mobMeLevel);
                        long mRaw = computeRawPlayerSkillDamage(p, mobMePct, false);
                        long mobMeDmg = 0L;
                        if (bossTarget != null && BossAiManager.isBossAttackableInZone(bossTarget, z)) {
                            mobMeDmg = BossAiManager.applyPlayerHitToBoss(z, p, bossTarget, mRaw, false, finishDelayMs, now, 43, false);
                        } else if (pvpTarget != null && pvpTarget.hp > 0L) {
                            mobMeDmg = CombatDamageEngine.applyActorHitToPlayer(z, p.playerId, p.name, pvpTarget, mRaw, false, finishDelayMs, now, true, false, getSkillPiercePct(p, 43));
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
                boolean isCrit = NroSkillPvpHelper.rollPlayerSkillCrit(p, kaioTarget.bindUntilMs, now);
                long mainDmg = applyMobDamage(z, p, kaioTarget, kaioPct, isCrit, finishDelayMs);
                List<long[]> kaioHits = new ArrayList<>();
                kaioHits.add(new long[]{kaioTarget.mobId, mainDmg, isCrit ? 1L : 0L});
                if (p.mobMeUntilMs > now && p.mobMeLevel > 0 && kaioTarget.hp > 0) {
                    int mobMePct = NroSkillPvpHelper.getMobMeDamagePct(p.mobMeLevel);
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
                // NRO Quả cầu kênh khi: SĐ hành trang * % + 10% tổng HP quái thường & người chơi trong khu (nổ lan 380..560px)!
                BossAiManager.BossRuntime bossPrimary = resolveTargetBossInRange(z, p, 9, clampedLv, targetType, targetId);
                PlayerAccount pvpPrimary = (bossPrimary == null && targetType == 1)
                    ? resolveTargetPvpPlayerInRange(z, p, 9, clampedLv, targetType, targetId, now) : null;
                LiveMob mobPrimary = resolveTargetMobInRange(z, p, 9, clampedLv, targetType, targetId, false);
                final boolean useBossPrimary = (bossPrimary != null && (targetType == 1 || mobPrimary == null));
                final boolean usePvpPrimary = (!useBossPrimary && pvpPrimary != null && (targetType == 1 || mobPrimary == null));
                if (!useBossPrimary && !usePvpPrimary && mobPrimary == null) break;

                final int qckkLv = clampedLv;
                final int chargeMs = 4000;
                final int flightImpactMs = 380;
                final float aoeRadius = DataMain.getSkillExtraRadiusPx(9, qckkLv, 350f + qckkLv * 30f);
                final int qckkPct = (lvDef != null && lvDef.damagePercent > 0) ? lvDef.damagePercent : (400 + qckkLv * 100);
                final long qckkMpCost = mpCost;
                final byte primType = (byte) ((useBossPrimary || usePvpPrimary) ? 1 : 0);
                final int primId = useBossPrimary ? bossPrimary.actor.playerId : (usePvpPrimary ? pvpPrimary.playerId : mobPrimary.mobId);
                final float initTx = useBossPrimary ? bossPrimary.actor.x : (usePvpPrimary ? pvpPrimary.x : mobPrimary.x);
                final float initTy = useBossPrimary ? bossPrimary.actor.y : (usePvpPrimary ? pvpPrimary.y : mobPrimary.y);

                final long expectedChargeUntil = now + chargeMs;
                p.skillLockUntilMs = expectedChargeUntil;
                p.chargingBigSkillUntilMs = expectedChargeUntil;
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(9);
                    out.writeByte(0);
                    out.writeInt(chargeMs);
                    out.writeByte(primType);
                    out.writeInt(primId);
                });
                schedule(() -> {
                    if (p.chargingBigSkillUntilMs != expectedChargeUntil) {
                        if (p.chargingBigSkillUntilMs == 0L) {
                            z.broadcast(18, out -> { out.writeInt(p.playerId); out.writeByte(9); out.writeByte(3); });
                        }
                        return;
                    }
                    p.skillLockUntilMs = 0L;
                    p.chargingBigSkillUntilMs = 0L;
                    if (p.hp <= 0 || getZone(p.mapId, p.zoneId) != z) {
                        z.broadcast(18, out -> { out.writeInt(p.playerId); out.writeByte(9); out.writeByte(3); });
                        return;
                    }
                    long nowThrow = System.currentTimeMillis();
                    p.mp = Math.max(0L, p.mp - qckkMpCost);
                    p.lastSkillUseMs.put(9, nowThrow);
                    final int cdOff9 = SkillCastDispatcher.computeCooldownOffsetMs(p, 9, qckkLv);
                    PacketWriter.sendHpMpUpdate(p.conn, p);
                    PacketWriter.send(p.conn, 28, out -> { out.writeByte(0); out.writeByte(9); out.writeInt(cdOff9); });
                    final boolean bossStillInZone = useBossPrimary && BossAiManager.isBossAttackableInZone(bossPrimary, z);
                    final boolean pvpStillInZone = usePvpPrimary && getZone(pvpPrimary.mapId, pvpPrimary.zoneId) == z && pvpPrimary.hp > 0L;
                    float cx = bossStillInZone ? bossPrimary.actor.x : (pvpStillInZone ? pvpPrimary.x : ((!useBossPrimary && !usePvpPrimary && mobPrimary.hp > 0L) ? mobPrimary.x : initTx));
                    float cy = bossStillInZone ? bossPrimary.actor.y : (pvpStillInZone ? pvpPrimary.y : ((!useBossPrimary && !usePvpPrimary && mobPrimary.hp > 0L) ? mobPrimary.y : initTy));

                    List<LiveMob> hits = findMobsNear(z, cx, cy, aoeRadius);
                    if (!useBossPrimary && !usePvpPrimary && mobPrimary != null) {
                        hits.remove(mobPrimary);
                        if (mobPrimary.hp > 0) hits.add(0, mobPrimary);
                    }
                    long zoneHpBonus = NroSkillPvpHelper.computeQckkZoneHpBonus(z);
                    final long fixedQckkDmg = Math.max(50L, Math.round(p.equipAttack * (qckkPct / 100.0)) + zoneHpBonus);

                    Map<Integer, Long> mobDmgs = new LinkedHashMap<>();
                    for (LiveMob hm : hits) {
                        mobDmgs.put(hm.mobId, applyFixedEquipMobDamage(z, p, hm, fixedQckkDmg, flightImpactMs));
                    }

                    List<BossAiManager.BossRuntime> bHits = BossAiManager.findAttackableBossesNear(z, cx, cy, aoeRadius, p.playerId);
                    if (useBossPrimary && BossAiManager.isBossAttackableInZone(bossPrimary, z)) {
                        bHits.remove(bossPrimary);
                        bHits.add(0, bossPrimary);
                    }
                    Map<Integer, Long> playerDmgs = new LinkedHashMap<>();
                    for (BossAiManager.BossRuntime br : bHits) {
                        playerDmgs.put(br.actor.playerId, BossAiManager.applyPlayerHitToBoss(z, p, br, fixedQckkDmg, true, flightImpactMs, nowThrow, 9, true));
                    }
                    NroSkillPvpHelper.applyQckkPvpBlast(z, p, pvpStillInZone ? pvpPrimary : null, cx, cy, aoeRadius, fixedQckkDmg, flightImpactMs, nowThrow, playerDmgs);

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
                        out.writeByte(playerDmgs.size());
                        for (Map.Entry<Integer, Long> e : playerDmgs.entrySet()) {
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
                // #41 Dịch chuyển tức thời: Teleport 1100x650px, 200% SĐ (không ép Crit sẵn), choáng (lv+1)*500ms, bật 100% Crit đòn kế!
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
                int appliedStunMs = stunMs;

                if (hitBoss) {
                    final boolean bossHadShield = BossAiManager.isBossShieldActiveLocked(bossTarget, now);
                    boolean isCrit = NroSkillPvpHelper.rollPlayerSkillCrit(p, bossTarget.actor.bindUntilMs, now);
                    long raw = computeRawPlayerSkillDamage(p, strikePct, isCrit);
                    long dealt = BossAiManager.applyPlayerHitToBoss(z, p, bossTarget, raw, false, 180, now, 41, false);
                    bossHits.add(new long[]{primId, dealt, isCrit ? 1L : 0L});
                    if (BossAiManager.isBossImmuneCc(bossTarget)) {
                        appliedStunMs = 0;
                        BossAiManager.notifyCcImmuneBoss(z, bossTarget);
                    } else if (!bossHadShield && dealt > 0L && bossTarget.actor.hp > 0L) {
                        boolean shieldBlocked;
                        synchronized (BossAiManager.BOSS_LOCK) {
                            shieldBlocked = BossRuntime.isBossShieldActive(bossTarget, now);
                            if (!shieldBlocked) {
                                bossTarget.actor.blindUntilMs = Math.max(bossTarget.actor.blindUntilMs, now + stunMs);
                            }
                        }
                        if (shieldBlocked) {
                            appliedStunMs = 0;
                        } else {
                            z.broadcast(80, out -> { out.writeByte(4); out.writeByte(0); out.writeInt(primId); out.writeInt(stunMs); });
                        }
                    } else {
                        appliedStunMs = 0;
                    }
                    if (p.mobMeUntilMs > now && p.mobMeLevel > 0 && BossAiManager.isBossAttackableInZone(bossTarget, z)) {
                        int mobMePct = NroSkillPvpHelper.getMobMeDamagePct(p.mobMeLevel);
                        long mRaw = computeRawPlayerSkillDamage(p, mobMePct, false);
                        long mobMeDmg = BossAiManager.applyPlayerHitToBoss(z, p, bossTarget, mRaw, false, 240, now, 43, false);
                        if (mobMeDmg > 0L) bossHits.add(new long[]{primId, mobMeDmg, 0L});
                    }
                } else if (hitPvp) {
                    final boolean pvpHadShield = (now < pvpTarget.shieldUntilMs);
                    final boolean pvpChargingBig = pvpTarget.isChargingBigSkill(now);
                    boolean isCrit = NroSkillPvpHelper.rollPlayerSkillCrit(p, pvpTarget.bindUntilMs, now);
                    long raw = computeRawPlayerSkillDamage(p, strikePct, isCrit);
                    long dealt = CombatDamageEngine.applyActorHitToPlayer(z, p.playerId, p.name, pvpTarget, raw, isCrit, 180, now, true, false, getSkillPiercePct(p, 41));
                    bossHits.add(new long[]{primId, dealt, isCrit ? 1L : 0L});
                    if (!pvpHadShield && !pvpChargingBig && dealt > 0L && pvpTarget.hp > 0L) {
                        final int pvpStunMs = (int) ItemOptionDiversityHelper.reduceBlindDurationMs(pvpTarget, stunMs);
                        appliedStunMs = pvpStunMs;
                        pvpTarget.blindUntilMs = Math.max(pvpTarget.blindUntilMs, now + pvpStunMs);
                        pvpTarget.clientStunLocked = true;
                        NroSkillPvpHelper.applyPvpCcCleanup(z, pvpTarget);
                        z.broadcast(79, out -> { out.writeByte(12); out.writeInt(primId); out.writeBoolean(true); });
                        z.broadcast(80, out -> { out.writeByte(4); out.writeByte(0); out.writeInt(primId); out.writeInt(pvpStunMs); });
                        PacketWriter.sendHudBuffTimers(pvpTarget);
                    } else {
                        appliedStunMs = 0;
                    }
                } else {
                    boolean isCrit = NroSkillPvpHelper.rollPlayerSkillCrit(p, mobTarget.bindUntilMs, now);
                    long dealt = applyMobDamage(z, p, mobTarget, strikePct, isCrit, 180);
                    mobHits.add(new long[]{primId, dealt, isCrit ? 1L : 0L});
                    if (mobTarget.hp > 0L) {
                        mobTarget.blindUntilMs = Math.max(mobTarget.blindUntilMs, now + stunMs);
                        z.broadcast(80, out -> { out.writeByte(4); out.writeByte(1); out.writeInt(primId); out.writeInt(stunMs); });
                    } else {
                        appliedStunMs = 0;
                    }
                    if (p.mobMeUntilMs > now && p.mobMeLevel > 0 && mobTarget.hp > 0) {
                        int mobMePct = NroSkillPvpHelper.getMobMeDamagePct(p.mobMeLevel);
                        long mobMeDmg = applyMobDamage(z, p, mobTarget, mobMePct, false, 240);
                        if (mobMeDmg > 0L) mobHits.add(new long[]{primId, mobMeDmg, 0L});
                    }
                }
                p.dcttNextHitCrit = true;

                final int wireStunMs = appliedStunMs;
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(41);
                    out.writeByte(clampedLv);
                    out.writeFloat(oldX);
                    out.writeFloat(oldY);
                    out.writeByte(primType);
                    out.writeInt(primId);
                    out.writeInt(wireStunMs);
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
                // #42 Thôi miên (5s->11s, không bonus sát thương đánh tỉnh giấc, hỗ trợ PvP!)
                final int sleepMs = DataMain.getSkillExtraDurationMs(42, clampedLv, (clampedLv + 4) * 1000);
                if (targetType == 1 && targetId < 0) {
                    NroSkillPvpHelper.tryApplySingleTargetPvpCcToPet(z, p, 42, clampedLv, targetType, targetId, sleepMs, 0, now);
                    break;
                }
                BossAiManager.BossRuntime bossTarget = resolveTargetBossInRange(z, p, 42, clampedLv, targetType, targetId);
                PlayerAccount pvpTarget = (bossTarget == null && targetType == 1)
                    ? resolveTargetPvpPlayerInRange(z, p, 42, clampedLv, targetType, targetId, now) : null;
                LiveMob mobTarget = resolveTargetMobInRange(z, p, 42, clampedLv, targetType, targetId, false);
                boolean hitBoss = (bossTarget != null && (targetType == 1 || mobTarget == null));
                boolean hitPvp = (!hitBoss && pvpTarget != null && (targetType == 1 || mobTarget == null));
                if (!hitBoss && !hitPvp && mobTarget == null) break;

                if (hitPvp) {
                    NroSkillPvpHelper.applySingleTargetPvpCc(z, p, pvpTarget, 42, sleepMs, 0, now);
                    break;
                }
                final byte primType = (byte) (hitBoss ? 1 : 0);
                final int primId = hitBoss ? bossTarget.actor.playerId : mobTarget.mobId;

                if (hitBoss) {
                    if (BossAiManager.isBossImmuneCc(bossTarget)) {
                        BossAiManager.notifyCcImmuneBoss(z, bossTarget);
                        break;
                    }
                    boolean shieldBlocked;
                    synchronized (BossAiManager.BOSS_LOCK) {
                        shieldBlocked = BossRuntime.isBossShieldActive(bossTarget, now);
                        if (!shieldBlocked) {
                            bossTarget.actor.sleepUntilMs = now + sleepMs;
                            bossTarget.actor.sleepWakeBonusPct = 0;
                        }
                    }
                    if (shieldBlocked) break;
                    z.broadcast(80, out -> { out.writeByte(5); out.writeByte(0); out.writeInt(primId); out.writeInt(sleepMs); });
                } else {
                    mobTarget.sleepUntilMs = now + sleepMs;
                    mobTarget.sleepWakeBonusPct = 0;
                    z.broadcast(80, out -> { out.writeByte(5); out.writeByte(1); out.writeInt(primId); out.writeInt(sleepMs); });
                }
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId); out.writeByte(42); out.writeByte(0);
                    out.writeByte(primType); out.writeInt(primId); out.writeInt(sleepMs);
                });
                break;
            }

            default:
                return false;
        }
        return true;
    }
}
