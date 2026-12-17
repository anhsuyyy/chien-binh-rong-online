package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

import static tlr.server.GameWorld.*;
import static tlr.server.CombatDamageEngine.*;

/**
 * Thực thi Kỹ Năng Hệ Xayda & Dùng Chung (#4 Thần Lực, #7 Hóa Khỉ, #12 Tự Phát Nổ, #16 Khiên NL, #37 TTNL, #46 Huýt Sáo, #47 Trói, #28..#32 Biến Hình).
 */
public final class XaydaSkillExecutor {
    private XaydaSkillExecutor() {}

    static boolean tryExecute(ZoneInstance z, PlayerAccount p, int skillId, int learnedLv, int clampedLv,
                               DataMain.SkillLevelDef lvDef, int dmgPct, long mpCost, int targetType, int targetId, long now) {
        switch (skillId) {
            case 17: {
                // Xayda (#17 Huýt sáo): TLR power-up pose + NRO eff_39 musical notes (cmd=80 sub=1) + AoE +MaxHP% & Crit buff!
                final int durMs = 30_000;
                final int vfxMs = 5_500;
                final int hpBonusPct = 25 + learnedLv * 4;
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(6);
                    out.writeByte(0);
                    out.writeInt(650);
                });
                for (PlayerAccount ally : z.players) {
                    if (ally.hp <= 0 || Math.hypot(ally.x - p.x, ally.y - p.y) > 550.0) continue;
                    long oldMax = ally.maxHp;
                    ally.huytSaoUntilMs = now + durMs;
                    ally.huytSaoHpBonusPct = Math.max(ally.huytSaoHpBonusPct, hpBonusPct);
                    ally.recalcStats(false);
                    long gainedHp = Math.max(0L, ally.maxHp - oldMax);
                    ally.hp = Math.min(ally.maxHp, ally.hp + gainedHp);
                    final int allyId = ally.playerId;
                    z.broadcast(80, out -> {
                        out.writeByte(1);
                        out.writeInt(allyId);
                        out.writeInt(vfxMs);
                    });
                    PacketWriter.sendHpMpUpdate(ally.conn, ally);
                    PacketWriter.sendHudBuffTimers(ally);
                }
                break;
            }
            case 4: {
                // Xayda (#4 Trói): TLR god_bind pose + NRO eff_32 glowing Spider-Web VFX (Studio-editable bind duration!)
                int bindMs = DataMain.getSkillExtraDurationMs(4, clampedLv, 5000 + learnedLv * 500);
                BossAiManager.BossRuntime bossTarget = resolveTargetBoss(z, p, targetType, targetId);
                if (bossTarget != null && (targetType == 1 || resolveTargetMob(z, p, targetType, targetId) == null)) {
                    if (BossAiManager.isBossImmuneCc(bossTarget)) {
                        BossAiManager.notifyCcImmuneBoss(z, bossTarget);
                        break;
                    }
                    boolean shieldBlocked;
                    synchronized (BossAiManager.BOSS_LOCK) {
                        shieldBlocked = BossRuntime.isBossShieldActive(bossTarget, now);
                        if (!shieldBlocked) bossTarget.actor.bindUntilMs = now + bindMs;
                    }
                    if (shieldBlocked) break;
                    z.broadcast(18, out -> {
                        out.writeInt(p.playerId);
                        out.writeByte(4);
                        out.writeByte(0);
                        out.writeInt(bossTarget.actor.playerId);
                        out.writeInt(bindMs);
                    });
                    z.broadcast(80, out -> {
                        out.writeByte(6);
                        out.writeByte(0);
                        out.writeInt(bossTarget.actor.playerId);
                        out.writeInt(bindMs);
                    });
                    break;
                }
                LiveMob m = resolveTargetMob(z, p, targetType, targetId);
                if (m == null) break;
                m.bindUntilMs = now + bindMs;
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(4);
                    out.writeByte(1);
                    out.writeInt(m.mobId);
                    out.writeInt(bindMs);
                });
                z.broadcast(80, out -> {
                    out.writeByte(6);
                    out.writeByte(1);
                    out.writeInt(m.mobId);
                    out.writeInt(bindMs);
                });
                break;
            }
            case 7: {
                final int mkLv = Math.max(1, Math.min(7, learnedLv));
                final long monkeyDurMs = DataMain.getSkillExtraDurationMs(7, mkLv, (mkLv + 5) * 10_000);
                final int monkeyHpPct = DataMain.getSkillExtraEffectPct(7, mkLv, (mkLv + 3) * 10);
                // Authentic NRO stacking: DO NOT reset p.ssjLevel! Hóa Khỉ (#7) stacks with Biến Hình (#28..32)!
                p.skillLockUntilMs = now + 2000L; // NRO EffectSkillService.setIsMonkey: exact 2000ms (2.0s) transform!
                z.broadcast(18, out -> { out.writeInt(p.playerId); out.writeByte(7); out.writeByte(0); });
                schedule(() -> {
                    synchronized (p) {
                        p.skillLockUntilMs = 0L;
                        if (p.hp <= 0) return;
                        long oldMaxHp = p.maxHp;
                        p.isMonkey = true;
                        p.monkeySkillLevel = (byte) mkLv;
                        p.monkeyUntilMs = System.currentTimeMillis() + monkeyDurMs;
                        p.recalcStats(false);
                        long gainedHp = Math.max(0L, p.maxHp - oldMaxHp);
                        p.hp = Math.min(p.maxHp, p.hp + gainedHp);
                        // Send cmd=18 byte 7 byte 1 FIRST so Client sets pl.aa = true & clears xp.dk/xp.dl BEFORE model rebuild!
                        z.broadcast(18, out -> { out.writeInt(p.playerId); out.writeByte(7); out.writeByte(1); });
                        broadcastAppearance(z, p);
                        PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
                        PacketWriter.sendHpMpUpdate(p.conn, p);
                        PacketWriter.sendHudBuffTimers(p);
                    }
                }, 2000);
                break;
            }
            case 12: {
                // NRO Tự phát nổ (Bom Hi Sinh): 50% HP hành trang (khi Hóa Khỉ: HP Khỉ hành trang / 2.5), bán kính 430..610px, hỗ trợ PvP!
                final int boomLv = Math.max(1, Math.min(7, learnedLv));
                final int chargeMs = 2000 + boomLv;
                float defBoomRad = (lvDef != null && lvDef.rangeX > 0f) ? lvDef.rangeX : (400f + boomLv * 30f);
                final float boomRadius = DataMain.getSkillExtraRadiusPx(12, boomLv, defBoomRad);
                final long rawBoomDmg;
                if (p.isMonkey) {
                    int mkLv = Math.max(1, Math.min(7, p.monkeySkillLevel));
                    int mkHpPct = DataMain.getSkillExtraEffectPct(7, mkLv, (mkLv + 3) * 10);
                    double monkeyEquipHp = p.equipMaxHp * (1.0 + mkHpPct / 100.0);
                    rawBoomDmg = Math.max(100L, Math.round(monkeyEquipHp / 2.5));
                } else {
                    int boomPct = (lvDef != null && lvDef.damagePercent > 0) ? lvDef.damagePercent : DataMain.getSkillExtraEffectPct(12, boomLv, 50);
                    rawBoomDmg = Math.max(100L, Math.round(p.equipMaxHp * (boomPct / 100.0)));
                }
                final long bomMpCost = mpCost;
                final long expectedChargeUntil = now + 2000L;
                p.skillLockUntilMs = expectedChargeUntil;
                p.chargingBigSkillUntilMs = expectedChargeUntil;
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(12);
                    out.writeByte(0);
                    out.writeInt(chargeMs);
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
                    long nowBoom = System.currentTimeMillis();
                    p.mp = Math.max(0L, p.mp - bomMpCost);
                    p.lastSkillUseMs.put(12, nowBoom);
                    final int cdOff12 = SkillCastDispatcher.computeCooldownOffsetMs(p, 12, boomLv);
                    PacketWriter.send(p.conn, 28, out -> {
                        out.writeByte(0);
                        out.writeByte(12);
                        out.writeInt(cdOff12);
                    });
                    List<LiveMob> hits = findMobsNear(z, p.x, p.y, boomRadius);
                    Map<Integer, Long> dmgs = new LinkedHashMap<>();
                    for (LiveMob hm : hits) {
                        if (hm.hp <= 0) continue;
                        dmgs.put(hm.mobId, applyFixedEquipMobDamage(z, p, hm, rawBoomDmg, 0));
                    }
                    // Also blast all attackable Character-Bosses in boomRadius (piercing NRO Boom, pure equipMaxHp, NO debuff mults)!
                    List<BossAiManager.BossRuntime> hitBosses = BossAiManager.findAttackableBossesNear(z, p.x, p.y, boomRadius, p.playerId);
                    for (BossAiManager.BossRuntime br : hitBosses) {
                        long bDealt = BossAiManager.applyPlayerHitToBoss(z, p, br, rawBoomDmg, true, 0, nowBoom, 12, true);
                        final int bId = br.actor.playerId;
                        final long newHp = br.actor.hp;
                        final long newMax = br.actor.maxHp;
                        if (bDealt > 0L) {
                            if (newHp <= 0L) {
                                // Trigger native xp.h death pose on Boss abh via 0-delay hit!
                                z.broadcast(18, out -> {
                                    out.writeInt(p.playerId);
                                    out.writeByte(19);
                                    out.writeByte(1);
                                    out.writeByte(0);
                                    out.writeByte(1);
                                    out.writeInt(bId);
                                    out.writeLong(bDealt);
                                    out.writeByte(0);
                                });
                            } else {
                                z.broadcast(52, out -> {
                                    out.writeByte(5);
                                    out.writeInt(bId);
                                    out.writeLong(newHp);
                                    out.writeLong(newMax);
                                });
                            }
                        }
                    }
                    List<long[]> pvpHits = new ArrayList<>();
                    NroSkillPvpHelper.applyBomPvpBlast(z, p, boomRadius, rawBoomDmg, nowBoom, pvpHits);
                    final long selfSacrifice = Math.max(1L, p.hp + p.maxHp);
                    p.hp = 0L;
                    clearMonkeyOnDeathIfActive(p);
                    clearMonkeyAndMobMeOnDeath(z, p);
                    p.hp = 0L;
                    z.broadcast(18, out -> {
                        out.writeInt(p.playerId);
                        out.writeByte(12);
                        out.writeByte(1);
                        out.writeByte(dmgs.size());
                        for (Map.Entry<Integer, Long> e : dmgs.entrySet()) {
                            out.writeInt(e.getKey());
                            out.writeLong(e.getValue());
                            out.writeByte(0);
                        }
                        out.writeByte(pvpHits.size() + 1);
                        for (long[] r : pvpHits) {
                            out.writeInt((int) r[0]);
                            out.writeLong(r[1]);
                            out.writeByte(0);
                        }
                        out.writeInt(p.playerId);
                        out.writeLong(selfSacrifice);
                        out.writeByte(0);
                    });
                    PacketWriter.sendHpMpUpdate(p.conn, p);
                    schedule(() -> {
                        if (p.hp <= 0 && p.conn != null && p.conn.isConnected()) {
                            PacketWriter.send(p.conn, 30, out -> {
                                out.writeByte(1);
                                out.writeUTF("Bạn đã kiệt sức! Chọn hồi sinh hoặc quay về!");
                            });
                        }
                    }, 350);
                }, chargeMs);
                break;
            }
            case 16: {
                int durMs = DataMain.getSkillExtraDurationMs(16, clampedLv, (clampedLv + 2) * 5_000);
                p.shieldUntilMs = now + durMs;
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(16);
                    out.writeByte(0);
                    out.writeInt(durMs);
                });
                PacketWriter.sendHudBuffTimers(p);
                break;
            }
            case 21:
            case 37: {
                // Authentic NRO Tái tạo năng lượng (#37): 10 ticks (10s), +(lv+3)% MaxHP & MaxKI per sec, cancelled on move!
                int recLv = Math.max(1, Math.min(7, learnedLv));
                int baseDurMs = DataMain.getSkillExtraDurationMs(37, recLv, 10_000);
                int durMs = ((baseDurMs + 400) / 10) * 10 + recLv; // Remainder encodes Lv.1..7 for Client HD VFX via cmd=18 byte 21!
                p.energyRecovSkillLevel = (byte) recLv;
                p.energyRecovTicks = 0;
                p.energyRecovStartX = p.x;
                p.energyRecovStartY = p.y;
                p.energyRecovStartedAtMs = now;
                p.energyRecovUntilMs = now + baseDurMs;
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(21);
                    out.writeByte(0);
                    out.writeInt(durMs);
                });
                break;
            }
            case 28: case 29: case 30: case 31: case 32: {
                // Authentic NRO × TLR stacking: DO NOT cancel p.isMonkey! Biến Hình (#28..32) stacks with Hóa Khỉ (#7)!
                int maxStage = Math.max(1, Math.min(6, learnedLv));
                long oldMaxHp = p.maxHp;
                long oldMaxMp = p.maxMp;
                p.ssjLevel = (byte) ((p.ssjLevel + 1) > maxStage ? 0 : (p.ssjLevel + 1));
                p.recalcStats(false);
                if (p.ssjLevel > 0) {
                    long gainedHp = Math.max(0L, p.maxHp - oldMaxHp);
                    long gainedMp = Math.max(0L, p.maxMp - oldMaxMp);
                    p.hp = Math.min(p.maxHp, p.hp + gainedHp);
                    p.mp = Math.min(p.maxMp, p.mp + gainedMp);
                }
                z.broadcast(79, out -> {
                    out.writeByte(2);
                    out.writeInt(p.playerId);
                    out.writeByte(p.ssjLevel);
                });
                broadcastAppearance(z, p);
                byte vfxSkillId = (byte) (skillId == 32 ? 28 : skillId);
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(vfxSkillId);
                    out.writeByte(0);
                });
                PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
                PacketWriter.sendHpMpUpdate(p.conn, p);
                break;
            }
            case 46: {
                // #46 Huýt sáo (Xayda, NRO tid=21): +40% -> +100% MaxHP 30s cho MỌI nhân vật & Đệ tử trong phạm vi (450px) và giải Trói (không +Crit)!
                final int durMs = DataMain.getSkillExtraDurationMs(46, clampedLv, 30_000);
                final int hpBonusPct = DataMain.getSkillExtraEffectPct(46, clampedLv, (clampedLv + 3) * 10);
                final float radPx = DataMain.getSkillExtraRadiusPx(46, clampedLv, 450f);

                List<Integer> buffedIds = applyHuytSaoAoE(z, p.x, p.y, radPx, hpBonusPct, durMs, now);
                final int vfxMs = 3000; // 3s overhead musical notes right on cast (HUD icon counts down full 30s)
                final int count = Math.min(127, buffedIds.size());
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(46);
                    out.writeByte((byte) clampedLv);
                    out.writeInt(vfxMs);
                    out.writeByte(count);
                    for (int i = 0; i < count; i++) {
                        out.writeInt(buffedIds.get(i));
                    }
                });
                break;
            }
            case 47: {
                // #47 Trói (Xayda, NRO tid=23): 5s -> 35s + 100% Crit mọi đòn đánh vào mục tiêu đang bị trói (hỗ trợ PvP)!
                final int bindMs = DataMain.getSkillExtraDurationMs(47, clampedLv, clampedLv * 5000);
                if (targetType == 1 && targetId < 0) {
                    NroSkillPvpHelper.tryApplySingleTargetPvpCcToPet(z, p, 47, clampedLv, targetType, targetId, bindMs, 0, now);
                    break;
                }
                BossAiManager.BossRuntime bossTarget = resolveTargetBossInRange(z, p, 47, clampedLv, targetType, targetId);
                PlayerAccount pvpTarget = (bossTarget == null && targetType == 1)
                    ? resolveTargetPvpPlayerInRange(z, p, 47, clampedLv, targetType, targetId, now) : null;
                LiveMob mobTarget = resolveTargetMobInRange(z, p, 47, clampedLv, targetType, targetId, false);
                boolean hitBoss = (bossTarget != null && (targetType == 1 || mobTarget == null));
                boolean hitPvp = (!hitBoss && pvpTarget != null && (targetType == 1 || mobTarget == null));
                if (!hitBoss && !hitPvp && mobTarget == null) break;

                if (hitPvp) {
                    NroSkillPvpHelper.applySingleTargetPvpCc(z, p, pvpTarget, 47, bindMs, 0, now);
                    break;
                }
                final byte primType = (byte) (hitBoss ? 1 : 0);
                final int primId = hitBoss ? bossTarget.actor.playerId : mobTarget.mobId;

                if (hitBoss && BossAiManager.isBossImmuneCc(bossTarget)) {
                    BossAiManager.notifyCcImmuneBoss(z, bossTarget);
                    break;
                }
                // Release any other player's previous Trói on the same target cleanly
                releaseTroiOnTarget(z, primType, primId);

                if (hitBoss) {
                    boolean immune;
                    boolean attackable;
                    synchronized (BossAiManager.BOSS_LOCK) {
                        immune = BossAiManager.isBossImmuneCc(bossTarget);
                        attackable = !immune && !BossRuntime.isBossShieldActive(bossTarget, now)
                            && BossAiManager.isBossAttackableInZone(bossTarget, z);
                        if (attackable) {
                            bossTarget.actor.bindUntilMs = now + bindMs;
                        }
                    }
                    if (immune) {
                        BossAiManager.notifyCcImmuneBoss(z, bossTarget);
                        break;
                    }
                    if (!attackable) break;
                    z.broadcast(80, out -> {
                        out.writeByte(6);
                        out.writeByte(0);
                        out.writeInt(primId);
                        out.writeInt(bindMs);
                    });
                } else {
                    mobTarget.bindUntilMs = now + bindMs;
                    z.broadcast(80, out -> {
                        out.writeByte(6);
                        out.writeByte(1);
                        out.writeInt(primId);
                        out.writeInt(bindMs);
                    });
                }
                p.holdingTroiUntilMs = now + bindMs;
                p.holdingTroiStartedAtMs = now;
                p.holdingTroiTargetType = primType;
                p.holdingTroiTargetId = primId;
                p.holdingTroiStartX = p.x;
                p.holdingTroiStartY = p.y;
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(47);
                    out.writeByte(0);
                    out.writeByte(primType);
                    out.writeInt(primId);
                    out.writeInt(bindMs);
                });
                PacketWriter.sendHudBuffTimers(p);
                break;
            }

            default:
                return false;
        }
        return true;
    }

    /** Áp dụng #46 Huýt sáo cho MỌI nhân vật và Đệ tử còn sống trong bán kính radPx tính từ (originX, originY). */
    static List<Integer> applyHuytSaoAoE(ZoneInstance z, float originX, float originY, float radPx, int hpBonusPct, int durMs, long now) {
        List<Integer> buffedIds = new ArrayList<>();
        if (z == null) return buffedIds;
        for (PlayerAccount target : z.players) {
            if (target == null || target.isBoss) continue;
            if (target.hp > 0L && Math.hypot(target.x - originX, target.y - originY) <= radPx) {
                if (target.holdingTroiUntilMs > 0L) {
                    releaseCasterTroi(target);
                }
                if (target.bindUntilMs > 0L) {
                    target.bindUntilMs = 0L;
                    releaseTroiOnTarget(z, (byte) 1, target.playerId);
                    final int freedId = target.playerId;
                    z.broadcast(80, out -> { out.writeByte(6); out.writeByte(0); out.writeInt(freedId); out.writeInt(0); });
                }
                long oldMax = target.maxHp;
                target.huytSaoUntilMs = now + durMs;
                target.huytSaoHpBonusPct = Math.max(target.huytSaoHpBonusPct, hpBonusPct);
                target.recalcStats(false);
                target.hp = Math.min(target.maxHp, target.hp + Math.max(0L, target.maxHp - oldMax));
                buffedIds.add(target.playerId);
                PacketWriter.sendFullMyPlayerRefresh(target.conn, target);
                PacketWriter.syncPlayerHpMpToZone(target);
            }
            if (FeatureFlags.ENABLE_PETS) {
                synchronized (target) {
                    if (target.pet != null && target.pet.exists
                            && PetZoneSyncService.isPetVisibleInWorld(target) && target.pet.hp > 0L
                            && Math.hypot(target.pet.x - originX, target.pet.y - originY) <= radPx) {
                        PlayerAccount.PetData pet = target.pet;
                        if (pet.bindUntilMs > now) {
                            pet.bindUntilMs = 0L;
                            final int petActorId = -Math.abs(target.playerId);
                            releaseTroiOnTarget(z, (byte) 1, petActorId);
                            z.broadcast(80, out -> { out.writeByte(6); out.writeByte(0); out.writeInt(petActorId); out.writeInt(0); });
                        }
                        long oldPetMax = pet.maxHp;
                        pet.huytSaoUntilMs = now + durMs;
                        pet.huytSaoHpBonusPct = Math.max(pet.huytSaoHpBonusPct, hpBonusPct);
                        PlayerAccount.recalcInlinePetStats(pet);
                        pet.hp = Math.min(pet.maxHp, pet.hp + Math.max(0L, pet.maxHp - oldPetMax));
                        buffedIds.add(-Math.abs(target.playerId));
                        PetZoneSyncService.syncPetHpMpToZone(z, target);
                        PetZoneSyncService.sendPetStatsOnly(target.conn, target);
                    }
                }
            }
        }
        return buffedIds;
    }

    /** Hủy ngay trạng thái Biến khỉ khi nhân vật bị hạ gục (hp <= 0) và đồng bộ về dáng gốc. */
    public static boolean clearMonkeyOnDeathIfActive(PlayerAccount p) {
        if (p == null || (!p.isMonkey && p.monkeyUntilMs <= 0L)) return false;
        final long savedHp = p.hp;
        p.isMonkey = false;
        p.monkeyUntilMs = 0L;
        p.recalcStats(false);
        p.hp = (savedHp <= 0L) ? 0L : Math.min(savedHp, p.maxHp);
        ZoneInstance z = (GameWorld.ZONES != null && p.mapId > 0) ? GameWorld.getZone(p.mapId, p.zoneId) : null;
        if (z != null) {
            z.broadcast(18, out -> { out.writeInt(p.playerId); out.writeByte(7); out.writeByte(2); });
            GameWorld.broadcastAppearance(z, p);
        }
        if (p.conn != null) {
            PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
            PacketWriter.sendHudBuffTimers(p);
        }
        return true;
    }
}
