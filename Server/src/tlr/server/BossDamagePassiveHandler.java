package tlr.server;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Authoritative Boss incoming-damage handler + all 10 Boss passives + Broly power growth.
 * Synchronizes Boss state mutations on BossAiManager.BOSS_LOCK and runs external EXP/Quest/Drop/Leech callbacks outside lock.
 */
final class BossDamagePassiveHandler {
    static final long BROLY_EVOLVE_MIN_HP = 1_500_000L;
    static final long BROLY_MAX_HP = 15_000_000L;
    private BossDamagePassiveHandler() {}

    static void growBrolyPowerLocked(GameWorld.ZoneInstance z, BossRuntime rt, int pctBoost, long now) {
        if (rt == null || !rt.isBaseBroly || rt.currentPhaseIdx != 0) return;
        long oldMax = rt.actor.maxHp;
        if (oldMax >= BROLY_MAX_HP) return;
        long addHp = Math.max(180L, (oldMax * pctBoost) / 100L);
        long newMax = Math.min(BROLY_MAX_HP, oldMax + addHp);
        rt.actor.maxHp = newMax;
        rt.actor.hp = Math.min(newMax, rt.actor.hp + addHp);
        rt.currentDame = Math.max(50L, Math.min(14_000L, newMax / 125L));
        rt.actor.attack = rt.currentDame;
        BossRuntime.syncMetadataMirror(rt);
        BossPacketBroadcaster.broadcastBossHpUpdate(z, rt);
        if (ThreadLocalRandom.current().nextInt(100) < 20) {
            BossPacketBroadcaster.broadcastBossChat(z, rt.actor.playerId, "Càng đánh ta càng mạnh lên!! Hahaha!!");
        }
    }

    static void touchBossPlayerDamageTimerLocked(BossRuntime rt, long now) {
        if (rt == null) return;
        rt.lastPlayerDamageAtMs = now;
        if (rt.isCellJrMinion && rt.parentCellBossPlayerId > 0) {
            BossRuntime parent = BossSpawnSyncService.RUNTIMES_BY_PLAYER_ID.get(rt.parentCellBossPlayerId);
            if (parent != null) parent.lastPlayerDamageAtMs = now;
        }
        if (rt.spec.squadKey != null) {
            for (BossRuntime mem : BossSpawnSyncService.getSquadMembers(rt.spec.squadKey)) {
                mem.lastPlayerDamageAtMs = now;
            }
        }
    }

    private static long computeEffectiveBossDmg(
        PlayerAccount attacker, int attackerActorId, BossRuntime rt, long rawDmg, boolean isPiercing, int skillId
    ) {
        long dmg = (!isPiercing && attackerActorId > 0)
            ? ItemOptionDiversityHelper.applyLowHpAtkBoost(attacker, rawDmg) : rawDmg;
        int piercePct = !isPiercing
            ? ((attackerActorId < 0 && attacker != null && attacker.pet != null)
                ? PetNroParityHelper.getPetSkillPiercePct(attacker.pet, skillId)
                : CombatDamageEngine.getSkillPiercePct(attacker, skillId))
            : 0;
        if (!isPiercing) {
            int flatPierce = (attackerActorId > 0) ? ItemOptionDiversityHelper.getFlatPierce(attacker) : 0;
            long bossDef = Math.max(0L, rt.spec.level * 30L - flatPierce);
            long effBossDef = piercePct > 0 ? Math.round(bossDef * (100 - piercePct) / 100.0) : bossDef;
            dmg = Math.max(1L, dmg - effBossDef);
            if (rt.actor.defense > 0L) {
                long effDef = rt.actor.defense * (100L - Math.min(60, piercePct)) / 100L;
                dmg = Math.max(1L, dmg - effDef);
            }
        }
        return dmg;
    }

    static long applyPlayerHitToBoss(
        GameWorld.ZoneInstance z, PlayerAccount attacker, int attackerActorId, BossRuntime rt,
        long rawPlayerDmg, boolean isPiercing, int impactDropDelayMs, long now,
        int skillId, boolean ignoreTargetDebuffs
    ) {
        long returnDmg;
        long tnGain = 0L;
        boolean grantTn = false;
        long leechDealt = 0L;
        long reflectToAttacker = 0L;
        long reflectToPet = 0L;
        Runnable deferredReward = null;
        int hpSyncDelayMs = -1;
        long hpSyncSeq = 0L;

        synchronized (BossAiManager.BOSS_LOCK) {
            if (rt == null || !BossSpawnSyncService.isBossAttackableInZone(rt, z)) return 0L;
            if (rt.isPrivateDuel() && (attackerActorId <= 0 || !PrivateDuelBossManager.canPlayerDamageBoss(rt, attacker, true, true))) return 0L;
            if (rawPlayerDmg > 0L) touchBossPlayerDamageTimerLocked(rt, now);
            if (attackerActorId != 0 && rt.targetPlayerId == 0) {
                rt.targetPlayerId = attackerActorId;
                rt.roamActive = false;
                rt.lastCombatActivityMs = now;
            }

            if (now < rt.actor.sleepUntilMs) {
                rt.actor.sleepUntilMs = 0L;
                z.broadcast(80, out -> { out.writeByte(5); out.writeByte(0); out.writeInt(rt.actor.playerId); out.writeInt(0); });
                z.broadcast(18, out -> {
                    out.writeInt(rt.actor.playerId); out.writeByte(42); out.writeByte(2);
                    out.writeByte(1); out.writeInt(rt.actor.playerId);
                });
            }
            if (!ignoreTargetDebuffs && now < rt.actor.socolaUntilMs && rt.actor.socolaBonusPct > 0) {
                rawPlayerDmg = Math.round(rawPlayerDmg * (1.0 + rt.actor.socolaBonusPct / 100.0));
            }
            if (rt.regenUntilMs > now && isPiercing) {
                rt.regenUntilMs = 0L;
                z.broadcast(18, out -> { out.writeInt(rt.actor.playerId); out.writeByte(21); out.writeByte(1); });
            }

            // Trait #1 & #2: Absorb Beam (post-armor effectiveDmg) / Broly P1 Immune Beam
            if (BossRuntime.isBeamPlayerSkill(skillId)) {
                if (rt.spec.absorbBeamPct > 0) {
                    long effectiveDmg = computeEffectiveBossDmg(attacker, attackerActorId, rt, rawPlayerDmg, isPiercing, skillId);
                    long healAmt = Math.max(1L, (effectiveDmg * rt.spec.absorbBeamPct) / 100L);
                    rt.actor.hp = Math.min(rt.actor.maxHp, rt.actor.hp + healAmt);
                    BossRuntime.syncMetadataMirror(rt);
                    if (now - rt.lastDodgeChatMs >= 1400L) {
                        rt.lastDodgeChatMs = now;
                        BossPacketBroadcaster.broadcastBossChat(z, rt.actor.playerId, "Hahaha!! Năng lượng chưởng ngon quá (+" + healAmt + " HP)!!");
                    }
                    long seq = ++rt.hpSyncSeq;
                    scheduleSafeHpSync(z, rt, Math.max(25, impactDropDelayMs + 25), seq);
                    return 0L;
                }
                if (!isPiercing && (!rt.isBaseBroly || rt.currentPhaseIdx == 0) && rt.spec.immuneBeam) {
                    if (now - rt.lastDodgeChatMs >= 1400L) {
                        rt.lastDodgeChatMs = now;
                        BossPacketBroadcaster.broadcastBossChat(z, rt.actor.playerId, "Vô ích thôi! Chưởng năng lượng không gây được sát thương lên ta đâu!!");
                    }
                    return 0L;
                }
            }

            // Energy Shield: reduces hits to -1; > 1.0x MaxHP shatters shield while hit still deals -1
            if (now < rt.shieldUntilMs) {
                if (rawPlayerDmg > rt.actor.maxHp) {
                    rt.shieldUntilMs = 0L;
                    z.broadcast(18, out -> { out.writeInt(rt.actor.playerId); out.writeByte(16); out.writeByte(1); });
                    BossPacketBroadcaster.broadcastBossChat(z, rt.actor.playerId, "Cái gì?! Khiên năng lượng bị phá vỡ rồi sao?!");
                } else if (now - rt.lastDodgeChatMs >= 1800L) {
                    rt.lastDodgeChatMs = now;
                    BossPacketBroadcaster.broadcastBossChat(z, rt.actor.playerId, "Vô ích thôi! Khiên năng lượng chắn hết rồi!");
                }
                if (rt.actor.hp > 1L) {
                    rt.actor.hp -= 1L;
                    BossRuntime.syncMetadataMirror(rt);
                    long seq = ++rt.hpSyncSeq;
                    scheduleSafeHpSync(z, rt, Math.max(25, impactDropDelayMs + 30), seq);
                }
                return 1L;
            }

            // 8% Dodge on non-piercing hits when not incapacitated
            if (!isPiercing && !BossRuntime.isBossIncapacitated(rt, now) && ThreadLocalRandom.current().nextInt(100) < 8) {
                if (now - rt.lastDodgeChatMs >= 1300L) {
                    rt.lastDodgeChatMs = now;
                    BossPacketBroadcaster.broadcastBossChat(
                        z, rt.actor.playerId, BossRuntime.DODGE_CHATS[ThreadLocalRandom.current().nextInt(BossRuntime.DODGE_CHATS.length)]
                    );
                }
                return 0L;
            }

            long dmg = computeEffectiveBossDmg(attacker, attackerActorId, rt, rawPlayerDmg, isPiercing, skillId);

            boolean brolySurgeAfterHit = false;
            int brolySurgePct = 0;
            if (rt.isBaseBroly && rt.currentPhaseIdx == 0 && !isPiercing && !BossRuntime.isBossIncapacitated(rt, now)) {
                if (rt.actor.maxHp < BROLY_EVOLVE_MIN_HP) {
                    brolySurgeAfterHit = true;
                    brolySurgePct = 12;
                } else if (rt.actor.maxHp < BROLY_MAX_HP) {
                    rt.brolyHitCount++;
                    if (rt.brolyHitCount >= 4) {
                        rt.brolyHitCount = 0;
                        brolySurgeAfterHit = true;
                        brolySurgePct = 8;
                    }
                }
            }

            // Trait #3 & #4: Fixed damage / Max %HP damage cap (isPiercing #9/#12/#22 pierces 10% cap!)
            if (rt.spec.fixedDmgTaken > 0L) {
                dmg = rt.spec.fixedDmgTaken;
            } else if (!isPiercing && rt.spec.maxDmgPctHp > 0.0) {
                long maxCap = Math.max(1L, Math.round(rt.actor.maxHp * (rt.spec.maxDmgPctHp / 100.0)));
                if (dmg > maxCap) dmg = maxCap;
            }

            if (attackerActorId != 0 && (rt.targetPlayerId == 0 || ThreadLocalRandom.current().nextInt(100) < 35)) {
                rt.targetPlayerId = attackerActorId;
            }
            if (attackerActorId > 0 && attacker != null) {
                attacker.lastHitBossId = rt.actor.playerId;
                attacker.lastHitBossUntilMs = now + 12_000L;
                if (!rt.isPrivateDuel() && dmg > 0L) {
                    rt.damageContributorIds.add(attacker.playerId);
                }
            }
            rt.lastCombatActivityMs = now;

            boolean hasNextPhase = (rt.isBaseBroly && rt.currentPhaseIdx == 0)
                ? (rt.actor.maxHp >= BROLY_EVOLVE_MIN_HP)
                : (rt.currentPhaseIdx + 1 < rt.phases.size());
            if (rt.actor.hp - dmg <= 0L && hasNextPhase) {
                if (rt.isBaseBroly && rt.currentPhaseIdx == 0) rt.brolyKilledMaxHp = rt.actor.maxHp;
                returnDmg = Math.max(0L, rt.actor.hp - 1L);
                rt.actor.hp = 1L;
                BossRuntime.syncMetadataMirror(rt);
                deferredReward = BossPhaseDeathManager.triggerNextPhaseEvolutionLocked(z, rt, attacker, impactDropDelayMs, now);
                hpSyncDelayMs = Math.max(25, impactDropDelayMs + 25);
                hpSyncSeq = ++rt.hpSyncSeq;
            } else {
                long actualDealt = Math.min(rt.actor.hp, Math.max(1L, dmg));
                rt.actor.hp = Math.max(0L, rt.actor.hp - actualDealt);
                returnDmg = actualDealt;
                leechDealt = actualDealt;

                if (brolySurgeAfterHit && rt.actor.hp > 0L) {
                    growBrolyPowerLocked(z, rt, brolySurgePct, now);
                }
                if (rt.spec.reflectDmgPct > 0 && actualDealt > 0L && attacker != null && !attacker.isBoss) {
                    long refl = Math.max(1L, (actualDealt * rt.spec.reflectDmgPct) / 100L);
                    if (attackerActorId > 0) reflectToAttacker = refl;
                    else if (attackerActorId < 0) reflectToPet = refl;
                }
                if (rt.actor.hp > 0L && rt.spec.berserkHpPct > 0 && !rt.berserkActive
                    && (!rt.isBaseBroly || rt.currentPhaseIdx > 0)
                    && rt.actor.hp * 100L <= rt.actor.maxHp * rt.spec.berserkHpPct) {
                    rt.berserkActive = true;
                    BossPacketBroadcaster.broadcastBossChat(
                        z, rt.actor.playerId, "GRAAAA!! Cuồng nộ bùng phát (+" + rt.spec.berserkBonusDmgPct + "% Sức đánh, -40% Hồi chiêu)!!"
                    );
                }
                BossRuntime.syncMetadataMirror(rt);

                if (rt.actor.hp > 0L && rt.spec.summonCellJrAtHalfHp && !rt.checkedCellJr50Pct && rt.actor.hp <= rt.actor.maxHp / 2L) {
                    rt.checkedCellJr50Pct = true;
                    if (ThreadLocalRandom.current().nextBoolean()) {
                        BossPhaseDeathManager.summonSevenCellJuniorsLocked(z, rt, attacker, now);
                    }
                }
                if (rt.actor.hp <= 0L) {
                    if (rt.isBaseBroly && rt.currentPhaseIdx == 0) rt.brolyKilledMaxHp = 0L;
                    deferredReward = BossPhaseDeathManager.startBossDyingSequenceLocked(z, rt, attacker, impactDropDelayMs, now);
                } else {
                    hpSyncDelayMs = Math.max(25, impactDropDelayMs + 30);
                    hpSyncSeq = ++rt.hpSyncSeq;
                }
            }
            if (attackerActorId > 0 && attacker != null && returnDmg > 0L) {
                tnGain = GameWorld.computeNroHitTiemNangPublic(attacker, rt.mob, returnDmg);
                grantTn = true;
            }
        }

        // Run player EXP, leech, reflect, quest/drop rewards, and scheduled HP sync strictly OUTSIDE BOSS_LOCK
        if (grantTn) {
            final long finalTn = tnGain;
            final long finalDealt = Math.max(1L, returnDmg);
            if (impactDropDelayMs > 0) {
                GameWorld.schedule(() -> {
                    if (z != null && z.players.contains(attacker) && attacker.conn != null && attacker.conn.isConnected()) {
                        ClanPartyFarmService.grantHitExpOnImpact(z, attacker, rt.mob, finalDealt, finalTn);
                    }
                }, impactDropDelayMs);
            } else {
                ClanPartyFarmService.grantHitExpOnImpact(z, attacker, rt.mob, finalDealt, finalTn);
            }
        }
        if (attacker != null && leechDealt > 0L) {
            if (attackerActorId < 0) PetNroParityHelper.applyPetLeechOnHit(z, attacker, leechDealt);
            else GameWorld.applyPlayerLeechOnHit(attacker, leechDealt);
        }
        if (reflectToAttacker > 0L && attacker != null && attacker.hp > 1L && !SurvivalPkGuardHelper.isReviveImmune(attacker, now)) {
            attacker.hp = Math.max(1L, attacker.hp - reflectToAttacker);
            if (attacker.conn != null) PacketWriter.sendHpMpUpdate(attacker.conn, attacker);
        }
        if (reflectToPet > 0L && attacker != null) {
            synchronized (attacker) {
                if (attacker.pet != null && attacker.pet.hp > 1L) {
                    attacker.pet.hp = Math.max(1L, attacker.pet.hp - reflectToPet);
                    PetZoneSyncService.syncPetHpMpToZone(z, attacker);
                    PetZoneSyncService.sendPetStatsOnly(attacker.conn, attacker);
                }
            }
        }
        if (deferredReward != null) {
            if (impactDropDelayMs > 0) GameWorld.schedule(deferredReward, impactDropDelayMs);
            else deferredReward.run();
        }
        if (hpSyncDelayMs >= 0) {
            scheduleSafeHpSync(z, rt, hpSyncDelayMs, hpSyncSeq);
        }
        return returnDmg;
    }

    private static void scheduleSafeHpSync(GameWorld.ZoneInstance z, BossRuntime rt, int delayMs, long expectedSeq) {
        int waitMs = Math.max(120, delayMs + 90);
        GameWorld.schedule(() -> {
            synchronized (BossAiManager.BOSS_LOCK) {
                long tNow = System.currentTimeMillis();
                if (rt.actor.hp > 0L && rt.state != BossRuntime.STATE_DYING && rt.state != BossRuntime.STATE_REST
                    && (rt.hpSyncSeq == expectedSeq || tNow - rt.lastHpSyncSentMs >= 650L)) {
                    BossPacketBroadcaster.broadcastBossHpUpdate(z, rt);
                }
            }
        }, waitMs);
    }

    static final class DrainPlan {
        PlayerAccount victim;
        long amount;
        int pct;
    }

    static DrainPlan tryPlanDrainLocked(GameWorld.ZoneInstance z, BossRuntime rt, long now) {
        long minD = Math.max(2L, rt.spec.drainMinSec) * 1000L;
        long maxD = Math.max(minD, rt.spec.drainMaxSec * 1000L);
        if (rt.nextDrainAtMs <= 0L) {
            rt.nextDrainAtMs = now + (minD == maxD ? minD : ThreadLocalRandom.current().nextLong(minD, maxD + 1L));
            return null;
        }
        if (now < rt.nextDrainAtMs) return null;
        rt.nextDrainAtMs = now + (minD == maxD ? minD : ThreadLocalRandom.current().nextLong(minD, maxD + 1L));

        List<PlayerAccount> drainPool = new ArrayList<>();
        for (PlayerAccount cand : BossMovementAi.collectCombatantsForBoss(z, rt)) {
            if (cand.hp > 1L && (cand.petOwnerMaster != null || !SurvivalPkGuardHelper.isReviveImmune(cand, now))
                    && Math.hypot(cand.x - rt.actor.x, cand.y - rt.actor.y) <= 850.0) drainPool.add(cand);
        }
        if (drainPool.isEmpty()) return null;
        PlayerAccount picked = drainPool.get(ThreadLocalRandom.current().nextInt(drainPool.size()));
        long drainAmt = Math.min(picked.hp - 1L, Math.max(1L, (picked.maxHp * rt.spec.drainHpPct) / 100L));
        if (drainAmt <= 0L) return null;
        DrainPlan plan = new DrainPlan();
        plan.victim = picked;
        plan.amount = drainAmt;
        plan.pct = rt.spec.drainHpPct;
        return plan;
    }

    static void applyDrainOutsideLock(GameWorld.ZoneInstance z, BossRuntime rt, DrainPlan plan) {
        PlayerAccount picked = plan.victim;
        if (picked.petOwnerMaster != null) {
            PlayerAccount m = picked.petOwnerMaster;
            synchronized (m) {
                if (m.pet == null || m.pet.hp <= 1L) return;
                m.pet.hp = Math.max(1L, m.pet.hp - plan.amount);
                PetManager.syncPetHpMpToZone(z, m);
                PetManager.sendPetStatsOnly(m.conn, m);
            }
        } else {
            if (SurvivalPkGuardHelper.isReviveImmune(picked, System.currentTimeMillis())) return;
            picked.hp = Math.max(1L, picked.hp - plan.amount);
            PacketWriter.sendHpMpUpdate(picked.conn, picked);
            PacketWriter.sendToast(picked.conn, rt.actor.name + " vừa hấp thụ " + plan.pct + "% máu của bạn (-" + plan.amount + " HP)!");
        }
        synchronized (BossAiManager.BOSS_LOCK) {
            if (rt.actor.hp > 0L) {
                rt.actor.hp = Math.min(rt.actor.maxHp, rt.actor.hp + plan.amount);
                BossPacketBroadcaster.broadcastBossHpUpdate(z, rt);
                BossPacketBroadcaster.broadcastBossChat(z, rt.actor.playerId, "Hahaha!! Hấp thụ " + plan.pct + "% sinh lực của " + picked.name + "!!");
            }
        }
    }
}
