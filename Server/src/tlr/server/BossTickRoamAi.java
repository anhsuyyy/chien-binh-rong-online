package tlr.server;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 100ms (10 Hz) Boss state machine loop: respawn, 15m idle reset, buff/DoT ticks,
 * pre-combat dialogue, active combat decisions, and skill selection.
 * Separates World Boss (ENABLE_WORLD_BOSSES) vs Dungeon Boss (ENABLE_DOANH_TRAI) cleanly.
 */
final class BossTickRoamAi {
    private static long bossLoopTicks = 0L;

    private static final class PendingAction {
        GameWorld.ZoneInstance zone;
        BossAiManager.BossRuntime rt;
        BossDamagePassiveHandler.DrainPlan drain;
        PlayerAccount skillVictim;
        BossRuntime.BossSkillSlot skillSlot;

        void reset() {
            zone = null; rt = null; drain = null; skillVictim = null; skillSlot = null;
        }
    }

    private BossTickRoamAi() {}

    static void tickAllBosses(long now) {
        bossLoopTicks++;
        Set<String> checkedRespawnSquads = null;
        Set<String> checkedIdleSquads = null;
        PendingAction action = new PendingAction();

        List<BossAiManager.BossRuntime> snapshot;
        synchronized (BossAiManager.BOSS_LOCK) {
            snapshot = new ArrayList<>(BossSpawnSyncService.RUNTIMES_BY_PLAYER_ID.values());
        }

        for (BossAiManager.BossRuntime rt : snapshot) {
            if (rt.isDungeonBoss) {
                if (!FeatureFlags.ENABLE_DOANH_TRAI) continue;
            } else if (rt.isArenaBoss) {
                if (!FeatureFlags.ENABLE_MARTIAL_ARTS_ARENA) continue;
            } else if (rt.isPrivateDuel()) {
                if (!FeatureFlags.ENABLE_PRIVATE_DUEL_BOSS) continue;
            } else {
                if (!FeatureFlags.ENABLE_WORLD_BOSSES) continue;
            }
            action.reset();
            Runnable postLockTask = null;
            try {
                synchronized (BossAiManager.BOSS_LOCK) {
                    if (BossSpawnSyncService.RUNTIMES_BY_PLAYER_ID.get(rt.actor.playerId) != rt) continue;
                    if (rt.state == BossRuntime.STATE_REST) {
                        if (!rt.isDungeonBoss && !rt.isPrivateDuel()) {
                            if (rt.spec.squadKey != null) {
                                if (checkedRespawnSquads == null) checkedRespawnSquads = new HashSet<>();
                                if (checkedRespawnSquads.add(rt.spec.squadKey)) {
                                    checkSquadRespawnLocked(rt.spec.squadKey, now);
                                }
                            } else if (rt.mob.respawnAtMs > 0L && now >= rt.mob.respawnAtMs) {
                                BossSpawnSyncService.spawnBossIntoWorldLocked(rt, now, true);
                            }
                        }
                        continue;
                    }

                    GameWorld.ZoneInstance z = GameWorld.getZone(rt.actor.mapId, rt.actor.zoneId);
                    if (rt.state == BossRuntime.STATE_DYING) {
                        if (now >= rt.stateUntilMs) postLockTask = BossPhaseDeathManager.finalizeBossDeathAndDespawnLocked(z, rt, now);
                    } else {
                        if (rt.isArenaBoss) {
                            if (MartialArtsArenaManager.pickArenaTargetLocked(z, rt, now) == null) continue;
                        } else if (rt.isPrivateDuel() && PrivateDuelBossManager.pickDuelTargetLocked(z, rt, now) == null) continue;
                        if (!rt.isDungeonBoss && !rt.isCellJrMinion && !rt.isPrivateDuel()) {
                            if (rt.spec.squadKey != null) {
                                if (checkedIdleSquads == null) checkedIdleSquads = new HashSet<>();
                                if (checkedIdleSquads.add(rt.spec.squadKey) && checkSquadIdleResetLocked(rt.spec.squadKey, now)) {
                                    continue;
                                }
                            } else if (rt.lastPlayerDamageAtMs > 0L && now - rt.lastPlayerDamageAtMs >= BossRuntime.BOSS_IDLE_RESET_MS) {
                                BossSpawnSyncService.spawnBossIntoWorldLocked(rt, now, true);
                                continue;
                            }
                        }
                        if (rt.state == BossRuntime.STATE_SQUAD_STANDBY) {
                            rt.roamActive = false;
                            rt.actor.isFlying = false;
                            continue;
                        }
                        if (tickBuffsAndChannelsLocked(z, rt, now)) continue;
                        tickStateMachineLocked(z, rt, now, action);
                    }
                }

                // Execute external Pet/Player/Dungeon callbacks strictly OUTSIDE BOSS_LOCK (prevents deadlock)
                if (postLockTask != null) {
                    postLockTask.run();
                }
                if (action.drain != null) {
                    BossDamagePassiveHandler.applyDrainOutsideLock(action.zone, action.rt, action.drain);
                }
                if (action.skillVictim != null && action.skillSlot != null) {
                    BossSkillExecutor.executeBossCharacterSkill(action.zone, action.rt, action.skillVictim, action.skillSlot, now);
                }
            } catch (Exception e) {
                System.err.println("[BossAiManager] tick error on " + rt.actor.name + ": " + e);
            }
        }
    }

    private static void checkSquadRespawnLocked(String squadKey, long now) {
        List<BossAiManager.BossRuntime> members = BossSpawnSyncService.getSquadMembers(squadKey);
        if (members.isEmpty()) return;
        for (BossRuntime mem : members) {
            if (mem.state != BossRuntime.STATE_REST || mem.mob.respawnAtMs <= 0L || now < mem.mob.respawnAtMs) return;
        }
        BossSpawnSyncService.spawnSquadIntoWorldLocked(squadKey, now, true);
    }

    private static boolean checkSquadIdleResetLocked(String squadKey, long now) {
        long latestSquadDmg = 0L;
        for (BossRuntime mem : BossSpawnSyncService.getSquadMembers(squadKey)) {
            if (mem.lastPlayerDamageAtMs > latestSquadDmg) latestSquadDmg = mem.lastPlayerDamageAtMs;
        }
        if (latestSquadDmg > 0L && now - latestSquadDmg >= BossRuntime.BOSS_IDLE_RESET_MS) {
            BossSpawnSyncService.spawnSquadIntoWorldLocked(squadKey, now, true);
            return true;
        }
        return false;
    }

    private static boolean tickBuffsAndChannelsLocked(GameWorld.ZoneInstance z, BossRuntime rt, long now) {
        if (rt.mafubaUntilMs > 0L && rt.actor.hp > 0L) {
            if (now >= rt.mafubaUntilMs) {
                rt.mafubaUntilMs = 0L;
            } else if (now >= rt.nextMafubaTickMs) {
                rt.nextMafubaTickMs = now + 1000L;
                long dot = Math.min(rt.actor.hp - 1L, Math.max(1L, rt.mafubaTrueDmgPerSec));
                if (dot > 0L) {
                    rt.actor.hp -= dot;
                    BossPacketBroadcaster.broadcastBossHpUpdate(z, rt);
                }
            }
        }
        if (rt.kaiokenUntilMs > 0L && now >= rt.kaiokenUntilMs) {
            rt.kaiokenUntilMs = 0L;
            if (!z.players.isEmpty()) z.broadcast(18, out -> { out.writeInt(rt.actor.playerId); out.writeByte(6); out.writeByte(1); });
        }
        if (rt.shieldUntilMs > 0L && now >= rt.shieldUntilMs) {
            rt.shieldUntilMs = 0L;
            if (!z.players.isEmpty()) z.broadcast(18, out -> { out.writeInt(rt.actor.playerId); out.writeByte(16); out.writeByte(1); });
        }
        if (rt.regenUntilMs > 0L) {
            if (now >= rt.regenUntilMs || rt.actor.hp >= rt.actor.maxHp) {
                rt.regenUntilMs = 0L;
                if (!z.players.isEmpty()) z.broadcast(18, out -> { out.writeInt(rt.actor.playerId); out.writeByte(21); out.writeByte(1); });
            } else if (now >= rt.nextRegenTickMs) {
                rt.nextRegenTickMs = now + 800L;
                long heal = Math.max(500L, (rt.actor.maxHp * 6L) / 100L);
                rt.actor.hp = Math.min(rt.actor.maxHp, rt.actor.hp + heal);
                BossPacketBroadcaster.broadcastBossHpUpdate(z, rt);
            }
            return true;
        }
        return false;
    }

    private static void tickStateMachineLocked(
        GameWorld.ZoneInstance z, BossAiManager.BossRuntime rt, long now, PendingAction action
    ) {
        if (rt.actor.pkType == 0 || rt.state != BossRuntime.STATE_ACTIVE) {
            rt.roamActive = false;
        }
        if (rt.state == BossRuntime.STATE_TRANSFORMING) {
            rt.actor.isFlying = false;
            if (now >= rt.stateUntilMs) BossPhaseDeathManager.completeNextPhaseEvolutionLocked(z, rt, now);
            return;
        }
        if (rt.state == BossRuntime.STATE_PHASE_TALK) {
            rt.actor.isFlying = false;
            if (now >= rt.stateUntilMs) {
                int nextPid = (rt.transformTriggerAttacker != null && rt.transformTriggerAttacker.hp > 0L)
                    ? rt.transformTriggerAttacker.playerId : 0;
                if (nextPid == 0) {
                    PlayerAccount chal = BossMovementAi.pickNearestLivingPlayer(z, rt.actor.x, rt.actor.y, 1200f);
                    if (chal != null) nextPid = chal.playerId;
                }
                BossMovementAi.engageActiveCombatLocked(z, rt, nextPid, now);
            }
            return;
        }
        if (rt.state == BossRuntime.STATE_CELL_WAIT_JR) {
            rt.actor.isFlying = false;
            if (BossPhaseDeathManager.countAliveCellJrMinionsLocked(rt.actor.playerId) <= 0) {
                BossPacketBroadcaster.broadcastBossChat(z, rt.actor.playerId, "Cái gì?! 7 đứa Xên Con đều bị hạ hết rồi sao?! Đích thân ta sẽ kết liễu ngươi!!");
                PlayerAccount chal = BossMovementAi.pickNearestLivingPlayer(z, rt.actor.x, rt.actor.y, 1200f);
                BossMovementAi.engageActiveCombatLocked(z, rt, chal != null ? chal.playerId : 0, now);
            }
            return;
        }
        if (z.players.isEmpty()) return;
        if (rt.state == BossRuntime.STATE_JOIN_ARRIVE) {
            rt.actor.isFlying = false;
            if (now >= rt.stateUntilMs) {
                rt.state = BossRuntime.STATE_TALK_BEFORE;
                rt.talkStep = 0;
                rt.stateUntilMs = now;
            }
            return;
        }
        if (rt.state == BossRuntime.STATE_TALK_BEFORE) {
            tickTalkBeforeLocked(z, rt, now);
            return;
        }
        if (rt.state == BossRuntime.STATE_ACTIVE) {
            tickActiveCombatLocked(z, rt, now, action);
        }
    }

    private static void tickTalkBeforeLocked(GameWorld.ZoneInstance z, BossRuntime rt, long now) {
        if (rt.roamActive || rt.actor.isFlying) {
            rt.roamActive = false;
            DataMain.MapDef md = DataMain.MAPS.get(rt.actor.mapId);
            float gY = md != null ? (md.findSurfaceBelow(rt.actor.x, rt.actor.y + 85f) + 68f) : rt.actor.y;
            BossPacketBroadcaster.broadcastBossMove(z, rt, rt.actor.x, gY, false, false, now);
        }
        PlayerAccount challenger = rt.isArenaBoss
            ? MartialArtsArenaManager.pickArenaTargetLocked(z, rt, now)
            : (rt.isPrivateDuel()
                ? PrivateDuelBossManager.pickDuelTargetLocked(z, rt, now)
                : BossMovementAi.pickNearestLivingPlayer(z, rt.actor.x, rt.actor.y, (float) BossRuntime.BOSS_DETECT_RANGE));
        if (challenger == null) {
            if (rt.talkStep > 0) {
                rt.talkStep = 0;
                rt.stateUntilMs = 0L;
            }
            return;
        }
        if (now < rt.stateUntilMs) return;

        int totalLines = Math.max(1, rt.talkBefore.length);
        long stepDurationMs = Math.max(1_500L, BossRuntime.BOSS_TALK_BEFORE_TOTAL_MS / totalLines);
        if (rt.talkStep < rt.talkBefore.length) {
            BossPacketBroadcaster.broadcastBossChat(z, rt.actor.playerId, rt.talkBefore[rt.talkStep]);
            rt.talkStep++;
            rt.stateUntilMs = now + stepDurationMs;
            return;
        }
        BossMovementAi.engageActiveCombatLocked(z, rt, challenger.playerId, now);
    }

    private static void tickActiveCombatLocked(
        GameWorld.ZoneInstance z, BossAiManager.BossRuntime rt, long now, PendingAction action
    ) {
        PlayerAccount a = rt.actor;
        if (a.hp <= 0L) return;
        if (a.pkType != 3) BossPacketBroadcaster.setBossPkType(z, rt, (byte) 3);

        if (rt.spec.regenIdlePct > 0 && a.hp < a.maxHp && now - rt.lastPlayerDamageAtMs >= 5_000L && now >= rt.nextIdleRegenAtMs) {
            rt.nextIdleRegenAtMs = now + Math.max(1L, rt.spec.regenIdleEverySec) * 1000L;
            long idleHeal = Math.max(100L, (a.maxHp * rt.spec.regenIdlePct) / 100L);
            a.hp = Math.min(a.maxHp, a.hp + idleHeal);
            BossPacketBroadcaster.broadcastBossHpUpdate(z, rt);
            BossPacketBroadcaster.broadcastBossChat(z, a.playerId, "Tế bào đang tự động tái tạo +" + rt.spec.regenIdlePct + "% HP!!");
        }

        if (rt.spec.drainHpPct > 0) {
            BossDamagePassiveHandler.DrainPlan dp = BossDamagePassiveHandler.tryPlanDrainLocked(z, rt, now);
            if (dp != null) {
                action.zone = z;
                action.rt = rt;
                action.drain = dp;
            }
        }

        if (BossRuntime.isBossIncapacitated(rt, now) || now < rt.castLockUntilMs) return;

        DataMain.MapDef md = DataMain.MAPS.get(a.mapId);
        if (md == null) return;

        PlayerAccount victim = BossMovementAi.getPlayerAttackLocked(z, rt, now);
        if (victim == null) {
            BossMovementAi.tickMapRoamLocked(z, rt, md, now);
            return;
        }

        rt.roamActive = false;
        rt.lastCombatActivityMs = now;
        if (rt.isBaseBroly && bossLoopTicks % 25L == 0L && ThreadLocalRandom.current().nextInt(100) < 35) {
            BossDamagePassiveHandler.growBrolyPowerLocked(z, rt, 3, now);
        }
        if (now >= rt.nextMidTalkMs && rt.talkMiddle.length > 0) {
            rt.nextMidTalkMs = now + ThreadLocalRandom.current().nextLong(10_000L, 18_000L);
            BossPacketBroadcaster.broadcastBossChat(z, a.playerId, rt.talkMiddle[ThreadLocalRandom.current().nextInt(rt.talkMiddle.length)]);
        }

        double dist = Math.hypot(victim.x - a.x, victim.y - a.y);
        if (dist > BossRuntime.BOSS_AGGRO_LEASH_DIST && !rt.isPrivateDuel()) {
            BossMovementAi.stopInPlaceAndScheduleMapRoamLocked(z, rt, md, now);
            return;
        }

        double hpRatio = (double) a.hp / Math.max(1L, a.maxHp);
        BossRuntime.BossSkillSlot chosen = BossMovementAi.pickReadyAttackSkill(rt, victim, hpRatio, now);
        boolean inMeleeContact = Math.abs(victim.x - a.x) <= BossRuntime.BOSS_MELEE_RANGE_X
            && Math.abs(victim.y - a.y) <= BossRuntime.BOSS_MELEE_RANGE_Y;
        if (chosen == null) {
            if (!inMeleeContact && now - rt.lastMovePacketMs >= 95L) {
                BossMovementAi.goToPlayerNroLocked(z, rt, md, victim, false, now);
            }
            return;
        }

        boolean meleeBlocked = Math.abs(victim.y - a.y) > BossRuntime.BOSS_MELEE_MAX_DY
            || md.hasSolidObstacleBetween(a.x, a.y, victim.x, victim.y);
        boolean rangedBlocked = Math.abs(victim.y - a.y) > BossRuntime.BOSS_RANGED_MAX_DY
            || md.hasSolidObstacleBetween(a.x, a.y, victim.x, victim.y);
        if (chosen.isRanged) {
            DataMain.SkillTemplateDef stChosen = DataMain.SKILLS.get(chosen.skillId);
            DataMain.SkillLevelDef lvChosen = stChosen != null ? stChosen.getLevel(1) : null;
            double maxCastDist;
            if (chosen.skillId == 19) maxCastDist = 420.0;
            else if (chosen.skillId == 20) maxCastDist = 460.0;
            else maxCastDist = Math.max(720.0, (lvChosen != null && lvChosen.rangeX > 0f) ? lvChosen.rangeX : 0.0);
            boolean selfCastNoPos = (chosen.skillId == 6 || chosen.skillId == 21 || chosen.skillId == 48 || chosen.skillId == 49);
            if (!selfCastNoPos && (dist > maxCastDist || rangedBlocked)) {
                if (now - rt.lastTeleportMs >= BossRuntime.BOSS_TELEPORT_CD_MS) {
                    BossMovementAi.teleportBossNearPlayerLocked(z, rt, md, victim, BossRuntime.BOSS_TELE_RANGED_GAP, now);
                    double newDist = Math.hypot(victim.x - a.x, victim.y - a.y);
                    boolean stillBlocked = Math.abs(victim.y - a.y) > BossRuntime.BOSS_RANGED_MAX_DY
                        || md.hasSolidObstacleBetween(a.x, a.y, victim.x, victim.y);
                    if (newDist > maxCastDist || stillBlocked) return;
                } else if (inMeleeContact && !meleeBlocked) {
                    BossRuntime.BossSkillSlot meleeSlot = BossMovementAi.findReadyMeleeSkill(rt, now);
                    if (meleeSlot == null) return;
                    chosen = meleeSlot;
                } else {
                    if (now - rt.lastMovePacketMs >= 95L) BossMovementAi.goToPlayerNroLocked(z, rt, md, victim, true, now);
                    return;
                }
            }
        } else if (!inMeleeContact || meleeBlocked) {
            if (now - rt.lastTeleportMs >= BossRuntime.BOSS_TELEPORT_CD_MS && (dist >= BossRuntime.BOSS_MELEE_RANGE_X || meleeBlocked)) {
                BossMovementAi.teleportBossNearPlayerLocked(z, rt, md, victim, BossRuntime.BOSS_TELE_MELEE_GAP, now);
                if (Math.abs(victim.x - a.x) > BossRuntime.BOSS_MELEE_RANGE_X || Math.abs(victim.y - a.y) > BossRuntime.BOSS_MELEE_RANGE_Y) {
                    return;
                }
            } else {
                if (now - rt.lastMovePacketMs >= 95L) BossMovementAi.goToPlayerNroLocked(z, rt, md, victim, false, now);
                return;
            }
        }

        rt.lastTimeAttackMs = now;
        chosen.markCast(now, rt.berserkActive);
        if (chosen.skillId != BossRuntime.BOSS_MELEE_SKILL_ID && chosen.skillId != 1) {
            rt.nextSpecialSkillAtMs = now + ThreadLocalRandom.current().nextLong(
                BossRuntime.BOSS_GLOBAL_SKILL_CD_MIN_MS, BossRuntime.BOSS_GLOBAL_SKILL_CD_MAX_MS + 1L
            );
        }
        rt.countChangePlayerAttack++;
        rt.castLockUntilMs = now + chosen.castLockMs;
        action.zone = z;
        action.rt = rt;
        action.skillVictim = victim;
        action.skillSlot = chosen;
    }
}
