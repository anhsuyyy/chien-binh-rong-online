package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

import static tlr.server.GameWorld.*;
import static tlr.server.CombatDamageEngine.*;

/**
 * Các nhánh kỹ năng phụ trợ cũ tách riêng để không làm rối 28 kỹ năng chuẩn của 3 hành tinh.
 */
public final class LegacyAuxSkillExecutor {
    private LegacyAuxSkillExecutor() {}

    static boolean tryExecute(ZoneInstance z, PlayerAccount p, int skillId, int learnedLv, int clampedLv,
                               DataMain.SkillLevelDef lvDef, int dmgPct, long mpCost, int targetType, int targetId, long now) {
        switch (skillId) {
            case 13: {
                // Atomic Blast — ys component fires 2 consecutive Atomic Blasts!
                int blastPct = Math.max(400, dmgPct * 3);
                BasicAttackBeamSkills.executeStandardAttack(z, p, 13, targetType, targetId, blastPct, 280f, 320);
                schedule(() -> BasicAttackBeamSkills.executeStandardAttack(z, p, 13, targetType, targetId, blastPct, 280f, 320), 350);
                break;
            }
            case 15: {
                // Namếc Skill 9 (#15 Ma phong ba): TLR demon_wave seal pose + NRO Bình Ma Phong Ba (variantId=10) + True HP% DoT!
                BossAiManager.BossRuntime bossTarget = resolveTargetBoss(z, p, targetType, targetId);
                if (bossTarget != null && (targetType == 1 || resolveTargetMob(z, p, targetType, targetId) == null)) {
                    if (BossAiManager.isBossImmuneCc(bossTarget)) {
                        BossAiManager.notifyCcImmuneBoss(z, bossTarget);
                        break;
                    }
                    if (BossRuntime.isBossShieldActive(bossTarget, now)) break;
                    final int sealMs = 4500;
                    final long trueDot = Math.max(500L, (p.maxHp * (8L + learnedLv * 2L)) / 100L);
                    z.broadcast(18, out -> { out.writeInt(p.playerId); out.writeByte(19); out.writeByte(0); });
                    schedule(() -> {
                        long tNow = System.currentTimeMillis();
                        synchronized (BossAiManager.BOSS_LOCK) {
                            if (!BossAiManager.isBossAttackableInZone(bossTarget, z)
                                || BossAiManager.isBossImmuneCc(bossTarget)
                                || BossRuntime.isBossShieldActive(bossTarget, tNow)) return;
                            bossTarget.mafubaUntilMs = tNow + sealMs;
                            bossTarget.mafubaCasterId = p.playerId;
                            bossTarget.mafubaTrueDmgPerSec = trueDot;
                            bossTarget.nextMafubaTickMs = tNow + 1000L;
                        }
                        z.broadcast(18, out -> {
                            out.writeInt(p.playerId);
                            out.writeByte(19);
                            out.writeByte(1);
                            out.writeByte(0);
                            out.writeByte(0);
                        });
                        z.broadcast(80, out -> {
                            out.writeByte(6);
                            out.writeByte(0);
                            out.writeInt(bossTarget.actor.playerId);
                            out.writeInt(sealMs);
                        });
                    }, 420);
                    break;
                }
                LiveMob m = resolveTargetMob(z, p, targetType, targetId);
                if (m == null) break;
                final int sealMs = 5000;
                final long trueDot = Math.max(50L, (p.maxHp * (12L + learnedLv * 2L)) / 100L);
                z.broadcast(18, out -> { out.writeInt(p.playerId); out.writeByte(19); out.writeByte(0); });
                schedule(() -> {
                    if (m.hp <= 0) return;
                    m.mafubaUntilMs = System.currentTimeMillis() + sealMs;
                    m.mafubaCasterId = p.playerId;
                    m.mafubaTrueDmgPerSec = trueDot;
                    m.aggroPlayerId = p.playerId;
                    m.aggroUntilMs = System.currentTimeMillis() + 20_000L;
                    z.broadcast(18, out -> {
                        out.writeInt(p.playerId);
                        out.writeByte(19);
                        out.writeByte(1);
                        out.writeByte(0);
                        out.writeByte(0);
                    });
                    z.broadcast(92, out -> {
                        out.writeByte(2);
                        out.writeInt(m.mobId);
                        out.writeByte(m.variantId >= 0 && m.variantId <= 2 ? m.variantId : 0);
                        out.writeByte(m.level);
                        out.writeLong(m.hp);
                        out.writeLong(m.maxHp);
                    });
                    z.broadcast(80, out -> {
                        out.writeByte(6);
                        out.writeByte(1);
                        out.writeInt(m.mobId);
                        out.writeInt(sealMs);
                    });
                }, 420);
                break;
            }
            case 5: {
                int prepMs = 600;
                BossAiManager.BossRuntime bossTarget = resolveTargetBoss(z, p, targetType, targetId);
                if (bossTarget != null && (targetType == 1 || resolveTargetMob(z, p, targetType, targetId) == null)) {
                    final int bId = bossTarget.actor.playerId;
                    z.broadcast(18, out -> {
                        out.writeInt(p.playerId);
                        out.writeByte(5);
                        out.writeByte(0);
                        out.writeByte(1);
                        out.writeInt(bId);
                        out.writeInt(prepMs);
                    });
                    schedule(() -> {
                        long tNow = System.currentTimeMillis();
                        long raw = computeRawPlayerSkillDamage(p, Math.max(300, dmgPct), true);
                        long dealt = BossAiManager.applyPlayerHitToBoss(z, p, bossTarget, raw, true, 180, tNow);
                        z.broadcast(18, out -> {
                            out.writeInt(p.playerId);
                            out.writeByte(5);
                            out.writeByte(1);
                            out.writeByte(1);
                            out.writeInt(bId);
                            out.writeLong(dealt);
                        });
                        schedule(() -> z.broadcast(18, out -> {
                            out.writeInt(p.playerId);
                            out.writeByte(5);
                            out.writeByte(2);
                        }), 450);
                    }, prepMs);
                    break;
                }
                LiveMob m = resolveTargetMob(z, p, targetType, targetId);
                if (m == null) break;
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(5);
                    out.writeByte(0);
                    out.writeByte(0);
                    out.writeInt(m.mobId);
                    out.writeInt(prepMs);
                });
                schedule(() -> {
                    long dmg = applyMobDamage(z, p, m, Math.max(300, dmgPct), true);
                    z.broadcast(18, out -> {
                        out.writeInt(p.playerId);
                        out.writeByte(5);
                        out.writeByte(1);
                        out.writeByte(0);
                        out.writeInt(m.mobId);
                        out.writeLong(dmg);
                    });
                    schedule(() -> z.broadcast(18, out -> {
                        out.writeInt(p.playerId);
                        out.writeByte(5);
                        out.writeByte(2);
                    }), 450);
                }, prepMs);
                break;
            }
            case 19: {
                z.broadcast(18, out -> { out.writeInt(p.playerId); out.writeByte(19); out.writeByte(0); });
                schedule(() -> {
                    long tNow = System.currentTimeMillis();
                    int expPct = Math.max(400, dmgPct * 4);
                    List<LiveMob> hits = findMobsNear(z, p.x, p.y, 550f);
                    Map<Integer, Long> dmgs = new LinkedHashMap<>();
                    for (LiveMob hm : hits) dmgs.put(hm.mobId, applyMobDamage(z, p, hm, expPct, true));

                    List<BossAiManager.BossRuntime> bHits = BossAiManager.findAttackableBossesNear(z, p.x, p.y, 550f, p.playerId);
                    Map<Integer, Long> bossDmgs = new LinkedHashMap<>();
                    for (BossAiManager.BossRuntime br : bHits) {
                        long raw = computeRawPlayerSkillDamage(p, expPct, true);
                        bossDmgs.put(br.actor.playerId, BossAiManager.applyPlayerHitToBoss(z, p, br, raw, false, 0, tNow));
                    }

                    z.broadcast(18, out -> {
                        out.writeInt(p.playerId);
                        out.writeByte(19);
                        out.writeByte(1);
                        out.writeByte(dmgs.size());
                        for (Map.Entry<Integer, Long> e : dmgs.entrySet()) {
                            out.writeInt(e.getKey());
                            out.writeLong(e.getValue());
                            out.writeByte(1);
                        }
                        out.writeByte(bossDmgs.size());
                        for (Map.Entry<Integer, Long> e : bossDmgs.entrySet()) {
                            out.writeInt(e.getKey());
                            out.writeLong(e.getValue());
                            out.writeByte(1);
                        }
                    });
                }, 600);
                break;
            }
            case 20: {
                // Gohan Ultimate (#20 Giải Phóng Năng Lượng) — abm.java drains multi_ki_blast waves every 500ms!
                final int totalMs = 1800;
                z.broadcast(18, out -> { out.writeInt(p.playerId); out.writeByte(20); out.writeByte(0); out.writeInt(totalMs); });
                int wavePct = Math.max(250, dmgPct * 2);
                for (int w = 0; w < 3; w++) {
                    schedule(() -> {
                        long tNow = System.currentTimeMillis();
                        List<LiveMob> hits = findMobsNear(z, p.x, p.y, 650f);
                        List<BossAiManager.BossRuntime> bHits = BossAiManager.findAttackableBossesNear(z, p.x, p.y, 650f, p.playerId);
                        if (hits.isEmpty() && bHits.isEmpty()) return;
                        Map<Integer, Long> dmgs = new LinkedHashMap<>();
                        for (LiveMob hm : hits) {
                            boolean crit = ThreadLocalRandom.current().nextInt(1000) < p.crit;
                            dmgs.put(hm.mobId, applyMobDamage(z, p, hm, wavePct, crit));
                        }
                        List<long[]> bossRes = new ArrayList<>();
                        for (BossAiManager.BossRuntime br : bHits) {
                            boolean crit = ThreadLocalRandom.current().nextInt(1000) < p.crit;
                            long raw = computeRawPlayerSkillDamage(p, wavePct, crit);
                            long dealt = BossAiManager.applyPlayerHitToBoss(z, p, br, raw, false, 150, tNow);
                            bossRes.add(new long[]{br.actor.playerId, dealt, crit ? 1L : 0L});
                        }
                        z.broadcast(18, out -> {
                            out.writeInt(p.playerId);
                            out.writeByte(20);
                            out.writeByte(1);
                            out.writeByte(dmgs.size());
                            for (Map.Entry<Integer, Long> e : dmgs.entrySet()) {
                                out.writeInt(e.getKey());
                                out.writeLong(e.getValue());
                                out.writeByte(1);
                            }
                            out.writeByte(bossRes.size());
                            for (long[] r : bossRes) {
                                out.writeInt((int) r[0]);
                                out.writeLong(r[1]);
                                out.writeByte((byte) r[2]);
                            }
                        });
                    }, 250L + w * 500L);
                }
                schedule(() -> z.broadcast(18, out -> { out.writeInt(p.playerId); out.writeByte(20); out.writeByte(2); }), totalMs);
                break;
            }
            case 23: {
                BossAiManager.BossRuntime bossTarget = resolveTargetBoss(z, p, targetType, targetId);
                if (bossTarget != null && (targetType == 1 || resolveTargetMob(z, p, targetType, targetId) == null)) {
                    final int bId = bossTarget.actor.playerId;
                    for (int hit = 0; hit < 5; hit++) {
                        final byte hitIdx = (byte) hit;
                        schedule(() -> {
                            long tNow = System.currentTimeMillis();
                            if (!BossAiManager.isBossAttackableInZone(bossTarget, z)) return;
                            boolean crit = ThreadLocalRandom.current().nextInt(1000) < p.crit;
                            long raw = computeRawPlayerSkillDamage(p, Math.max(110, dmgPct), crit);
                            long dmg = BossAiManager.applyPlayerHitToBoss(z, p, bossTarget, raw, false, 80, tNow);
                            z.broadcast(18, out -> {
                                out.writeInt(p.playerId);
                                out.writeByte(23);
                                out.writeByte(1);
                                out.writeInt(bId);
                                out.writeLong(dmg);
                                out.writeByte(crit ? 1 : 0);
                                out.writeByte(hitIdx);
                            });
                        }, hit * 130L);
                    }
                    break;
                }
                LiveMob m = resolveTargetMob(z, p, targetType, targetId);
                if (m == null) break;
                for (int hit = 0; hit < 5; hit++) {
                    final byte hitIdx = (byte) hit;
                    schedule(() -> {
                        if (m.hp <= 0) return;
                        boolean crit = ThreadLocalRandom.current().nextInt(1000) < p.crit;
                        long dmg = applyMobDamage(z, p, m, Math.max(110, dmgPct), crit);
                        z.broadcast(18, out -> {
                            out.writeInt(p.playerId);
                            out.writeByte(23);
                            out.writeByte(0);
                            out.writeInt(m.mobId);
                            out.writeLong(dmg);
                            out.writeByte(crit ? 1 : 0);
                            out.writeByte(hitIdx);
                        });
                    }, hit * 130L);
                }
                break;
            }
            case 24: {
                // NRO Đẻ trứng / Hoá Khổng Lồ (Studio-editable duration & % bonus attack)!
                final int eggLv = clampedLv;
                final long mobMeDurMs = DataMain.getSkillExtraDurationMs(24, eggLv, (150 + eggLv * 30) * 1000);
                final int mobMePct = DataMain.getSkillExtraEffectPct(24, eggLv, 45 + eggLv * 5);
                p.isHuge = false;
                p.hugeUntilMs = 0L;
                p.mobMeLevel = (byte) eggLv;
                p.mobMeUntilMs = now + mobMeDurMs;
                z.broadcast(18, out -> { out.writeInt(p.playerId); out.writeByte(24); out.writeByte(0); });
                PacketWriter.sendHudBuffTimers(p);
                break;
            }
            case 25: {
                // Namếc (#25 Biến Sôcôla): TLR eyes_laser beam pose + weakens target!
                final int socolaMs = (5 + learnedLv / 2) * 1000;
                final int bonusPct = 30 + learnedLv * 5;
                BossAiManager.BossRuntime bossTarget = resolveTargetBoss(z, p, targetType, targetId);
                if (bossTarget != null && (targetType == 1 || resolveTargetMob(z, p, targetType, targetId) == null)) {
                    if (BossAiManager.isBossImmuneCc(bossTarget)) {
                        BossAiManager.notifyCcImmuneBoss(z, bossTarget);
                        break;
                    }
                    if (BossRuntime.isBossShieldActive(bossTarget, now)) break;
                    final int bId = bossTarget.actor.playerId;
                    z.broadcast(18, out -> {
                        out.writeInt(p.playerId);
                        out.writeByte(25);
                        out.writeByte(0);
                        out.writeByte(1);
                        out.writeInt(bId);
                        out.writeInt(420);
                    });
                    schedule(() -> {
                        z.broadcast(18, out -> { out.writeInt(p.playerId); out.writeByte(25); out.writeByte(1); });
                        long tNow = System.currentTimeMillis();
                        synchronized (BossAiManager.BOSS_LOCK) {
                            if (!BossAiManager.isBossAttackableInZone(bossTarget, z)
                                || BossAiManager.isBossImmuneCc(bossTarget)
                                || BossRuntime.isBossShieldActive(bossTarget, tNow)) return;
                            bossTarget.actor.socolaUntilMs = tNow + socolaMs;
                            bossTarget.actor.socolaBonusPct = bonusPct;
                        }
                    }, 420);
                    break;
                }
                LiveMob m = resolveTargetMob(z, p, targetType, targetId);
                if (m == null) break;
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(25);
                    out.writeByte(0);
                    out.writeByte(0);
                    out.writeInt(m.mobId);
                    out.writeInt(420);
                });
                schedule(() -> {
                    z.broadcast(18, out -> { out.writeInt(p.playerId); out.writeByte(25); out.writeByte(1); });
                    if (m.hp <= 0) return;
                    m.socolaUntilMs = System.currentTimeMillis() + socolaMs;
                    m.socolaBonusPct = bonusPct;
                    z.broadcast(92, out -> {
                        out.writeByte(2);
                        out.writeInt(m.mobId);
                        out.writeByte((byte) 9); // Sôcôla variant (4133.png)!
                        out.writeByte(m.level);
                        out.writeLong(m.hp);
                        out.writeLong(m.maxHp);
                    });
                }, 420);
                break;
            }
            case 26: {
                // Trái Đất (#26 Thôi miên): TLR burning_attack_prepare hand-sign pose + NRO eff_41 red Zzz VFX!
                final int sleepMs = (5 + learnedLv / 2) * 1000;
                BossAiManager.BossRuntime bossTarget = resolveTargetBoss(z, p, targetType, targetId);
                if (bossTarget != null && (targetType == 1 || resolveTargetMob(z, p, targetType, targetId) == null)) {
                    if (BossAiManager.isBossImmuneCc(bossTarget)) {
                        BossAiManager.notifyCcImmuneBoss(z, bossTarget);
                        break;
                    }
                    final int bId = bossTarget.actor.playerId;
                    boolean shieldBlocked;
                    synchronized (BossAiManager.BOSS_LOCK) {
                        shieldBlocked = BossRuntime.isBossShieldActive(bossTarget, now);
                        if (!shieldBlocked) bossTarget.actor.sleepUntilMs = now + sleepMs;
                    }
                    if (shieldBlocked) break;
                    z.broadcast(18, out -> {
                        out.writeInt(p.playerId);
                        out.writeByte(26);
                        out.writeByte(1);
                        out.writeInt(bId);
                        out.writeByte(0);
                        out.writeByte(0);
                    });
                    z.broadcast(80, out -> {
                        out.writeByte(5);
                        out.writeByte(0);
                        out.writeInt(bId);
                        out.writeInt(sleepMs);
                    });
                    break;
                }
                LiveMob m = resolveTargetMob(z, p, targetType, targetId);
                if (m == null) break;
                m.sleepUntilMs = now + sleepMs;
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(26);
                    out.writeByte(0);
                    out.writeInt(m.mobId);
                    out.writeByte(0);
                    out.writeByte(0);
                });
                z.broadcast(80, out -> {
                    out.writeByte(5);
                    out.writeByte(1);
                    out.writeInt(m.mobId);
                    out.writeInt(sleepMs);
                });
                break;
            }
            case 27: {
                // Trái Đất (#27 Dịch chuyển tức thời): Instant teleport + Stun target (cmd=80 sub=4) + Next hit deals 2x damage!
                BossAiManager.BossRuntime bossTarget = resolveTargetBoss(z, p, targetType, targetId);
                LiveMob m = resolveTargetMob(z, p, targetType, targetId);
                boolean toBoss = (bossTarget != null && (targetType == 1 || m == null));
                DataMain.MapDef md = DataMain.MAPS.get(p.mapId);
                float destX;
                float destY;
                if (toBoss) {
                    destX = bossTarget.actor.x + (p.x < bossTarget.actor.x ? -58f : 58f);
                    destX = Math.max(80f, Math.min((md != null ? md.pixelW : 1600) - 80f, destX));
                    destY = bossTarget.actor.y;
                } else {
                    destX = m != null ? (m.x + (p.x < m.x ? -55f : 55f)) : (p.x + 220f);
                    destX = Math.max(80f, Math.min((md != null ? md.pixelW : 1600) - 80f, destX));
                    destY = m != null ? m.y : ((md != null ? md.findGroundY(destX) : 220f) + 68f);
                }
                p.x = destX;
                p.y = destY;
                p.dcttNextHitCrit = true;
                z.broadcast(16, out -> {
                    out.writeInt(p.playerId);
                    out.writeFloat(p.x);
                    out.writeFloat(p.y);
                });
                final int stunMs = DataMain.getSkillExtraDurationMs(27, clampedLv, 2000 + learnedLv * 200);
                if (toBoss) {
                    if (BossAiManager.isBossImmuneCc(bossTarget)) {
                        BossAiManager.notifyCcImmuneBoss(z, bossTarget);
                    } else {
                        final int bId = bossTarget.actor.playerId;
                        boolean shieldBlocked;
                        synchronized (BossAiManager.BOSS_LOCK) {
                            shieldBlocked = BossRuntime.isBossShieldActive(bossTarget, now);
                            if (!shieldBlocked) bossTarget.actor.blindUntilMs = Math.max(bossTarget.actor.blindUntilMs, now + stunMs);
                        }
                        if (!shieldBlocked) {
                            z.broadcast(80, out -> {
                                out.writeByte(4);
                                out.writeByte(0);
                                out.writeInt(bId);
                                out.writeInt(stunMs);
                            });
                        }
                    }
                } else if (m != null) {
                    m.blindUntilMs = Math.max(m.blindUntilMs, now + stunMs);
                    z.broadcast(80, out -> {
                        out.writeByte(4);
                        out.writeByte(1);
                        out.writeInt(m.mobId);
                        out.writeInt(stunMs);
                    });
                }
                break;
            }

            default:
                return false;
        }
        return true;
    }
}
