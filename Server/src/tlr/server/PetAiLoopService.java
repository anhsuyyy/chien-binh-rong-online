package tlr.server;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Vòng lặp AI 10Hz chuẩn NRO cho Đệ tử:
 * Đi theo 130px (ngưỡng 175px) / Tấn công (1300px, #513 2200px) / Bảo vệ (560px) / đứng đất chưởng 800px (dy<=460px) / Trả thù.
 */
final class PetAiLoopService {
    static final float FOLLOW_STAND_GAP_X            = 130.0f;
    private static final float FOLLOW_TRIGGER_DIST   = 175.0f;
    private static final float IDLE_MIN_GAP_X        = 115.0f;
    private static final float IDLE_MAX_GAP_X        = 155.0f;
    private static final float NRO_CLOSE_RANGE_X     = 110.0f;
    private static final float NRO_CLOSE_RANGE_Y     = 85.0f;
    private static final float NRO_SKILL2_RANGE      = 800.0f;
    private static final float NRO_SKILL2_MAX_DY     = 460.0f;
    private static final float BEAM_STANDOFF_GAP_X   = 520.0f;
    private static final float TELEPORT_DIST_THRESH  = 700.0f;
    private static final float PROTECT_SCAN_RADIUS   = 560.0f;
    private static final float PROTECT_LEASH         = 620.0f;
    private static final float ATTACK_SCAN_RADIUS    = 1300.0f;
    private static final float ATTACK_LEASH          = 1420.0f;
    private static final float CHARM_ATTACK_SCAN_RADIUS = 2200.0f;
    private static final float CHARM_ATTACK_LEASH    = 2400.0f;
    private static final long  PET_TELEPORT_CD_MS    = 1200L;
    private static final long  PET_STUCK_MS          = 1200L;

    private static long petTickSeq = 0L;

    private PetAiLoopService() {}

    static void tickAllPets(long now) {
        long seq = ++petTickSeq;
        for (GameWorld.ZoneInstance z : GameWorld.ACTIVE_ZONES) {
            if (z == null || z.players.isEmpty()) continue;
            for (PlayerAccount p : z.players) {
                if (p == null || p.conn == null || !p.conn.isConnected()) continue;
                try {
                    synchronized (p) {
                        tickPlayerPet(z, p, now, seq);
                    }
                } catch (Throwable t) {
                    t.printStackTrace();
                }
            }
        }
    }

    static void tickPlayerPet(GameWorld.ZoneInstance z, PlayerAccount master, long now, long tickCounter) {
        if (master == null || master.pet == null || !master.pet.exists) return;
        PlayerAccount.PetData pet = master.pet;

        if (pet.status == 4 && pet.fusionType == 1 && pet.fusionUntilMs > 0L && now >= pet.fusionUntilMs) {
            byte nextStatus = (master.hp <= 0L) ? (byte) 3 : (byte) 0;
            PetItemGearFusionService.performUnfuse(master, nextStatus, "Đã hết thời gian Lưỡng Long Nhất Thể (10 phút)!");
            return;
        }
        if (pet.status == 3) {
            tickHomeRecovery(master, pet, now, tickCounter);
            return;
        }
        if (!PetZoneSyncService.isPetVisibleInWorld(master)) return;
        if (tickStatusAndBuffs(z, master, pet, now, tickCounter)) return;
        if (pet.pendingFusion) return;

        DataMain.MapDef md = DataMain.MAPS.get(z.mapId);
        if (pet.x == 0f && pet.y == 0f) {
            pet.x = PetMovementHelper.resolveSafeFollowX(md, master, -1, FOLLOW_STAND_GAP_X);
            pet.y = master.isFlying ? master.y : PetMovementHelper.findFootSurfaceY(md, pet.x, master.y);
        }
        if (master.hp <= 0L || PetNroParityHelper.isMasterInSoloMode(z, master, now)) {
            pet.meleeContactTargetKey = 0; pet.lastTargetMobId = 0;
            pet.revengeTargetActorId = 0; pet.revengeUntilMs = 0L; pet.followingMaster = false;
            resetStuckTracker(pet);
            return;
        }
        double masterDist = Math.hypot(master.x - pet.x, master.y - pet.y);

        if ((pet.status == 1 || pet.status == 2) && master.hp > 0L && pet.stamina > 0) {
            if (tickCombatAi(z, master, pet, md, masterDist, now)) {
                pet.followingMaster = false;
                return;
            }
        }

        pet.meleeContactTargetKey = 0;
        pet.lastTargetMobId = 0;
        resetStuckTracker(pet);
        if (now - pet.lastAttackMs < pet.lastCastAnimLockMs) return;
        float masterSurfY = PetMovementHelper.findFootSurfaceY(md, master.x, master.y);
        boolean masterHigh = master.isFlying && (master.y - masterSurfY) > 90f;
        float petSurfY = PetMovementHelper.findFootSurfaceY(md, pet.x, pet.y);
        boolean tierDiff = !masterHigh && !master.isFlying && Math.abs(master.y - masterSurfY) <= 52f && Math.abs(masterSurfY - petSurfY) > 65f;
        if (masterDist > FOLLOW_TRIGGER_DIST || tierDiff || (!masterHigh && (pet.isFlying || Math.abs(pet.y - masterSurfY) > 48f))) pet.followingMaster = true;
        if (pet.followingMaster) {
            moveOrTeleportToMaster(z, master, pet, md, masterDist, masterHigh, now);
            double postDist = Math.hypot(master.x - pet.x, master.y - pet.y);
            boolean heightOk = masterHigh ? (Math.abs(master.y - pet.y) <= 65f) : (!pet.isFlying && Math.abs(pet.y - masterSurfY) <= 45f);
            if (postDist <= FOLLOW_STAND_GAP_X + 12f && heightOk) pet.followingMaster = false;
        } else if (now >= pet.lastIdleMoveMs && !masterHigh && !master.isFlying && !pet.isFlying) {
            pet.lastIdleMoveMs = now + ThreadLocalRandom.current().nextLong(5000L, 8000L);
            float gap = IDLE_MIN_GAP_X + ThreadLocalRandom.current().nextFloat() * 30f;
            float candX = master.x + ((pet.x <= master.x) ? -1 : 1) * gap;
            if (md != null) {
                candX = Math.max(80f, Math.min(Math.max(80f, md.pixelW - 80f), candX));
                float candSurfY = PetMovementHelper.findFootSurfaceY(md, candX, pet.y);
                if (Math.abs(candSurfY - petSurfY) > 30f || md.hasSolidObstacleBetween(pet.x, petSurfY - 6f, candX, candSurfY - 6f)) return;
            }
            PetMovementHelper.movePetSmoothly(z, master, md, candX, petSurfY, false, now);
        }
    }

    private static void moveOrTeleportToMaster(GameWorld.ZoneInstance z, PlayerAccount master, PlayerAccount.PetData pet,
                                               DataMain.MapDef md, double masterDist, boolean masterHigh, long now) {
        float followX = PetMovementHelper.resolveSafeFollowX(md, master, pet.x <= master.x ? -1 : 1, FOLLOW_STAND_GAP_X);
        float followSurfY = PetMovementHelper.findFootSurfaceY(md, followX, master.y);
        float petSurfY = PetMovementHelper.findFootSurfaceY(md, pet.x, pet.y);
        boolean wallBetween = md != null && !masterHigh && md.hasSolidObstacleBetween(pet.x, pet.y - 6f, followX, followSurfY - 6f);
        boolean needTierTele = !masterHigh && !master.isFlying && Math.abs(master.y - followSurfY) <= 68f && (Math.abs(followSurfY - petSurfY) > 65f || wallBetween);
        if ((masterDist > TELEPORT_DIST_THRESH || needTierTele) && now - pet.lastTeleportMs >= (needTierTele ? 600L : PET_TELEPORT_CD_MS)) {
            PetMovementHelper.teleportPetToExactPos(z, master, md, followX, masterHigh ? master.y : followSurfY, masterHigh, 0, now);
        } else {
            PetMovementHelper.movePetSmoothly(z, master, md, followX, masterHigh ? master.y : followSurfY, masterHigh, now);
        }
    }

    private static void tickHomeRecovery(PlayerAccount master, PlayerAccount.PetData pet, long now, long tickCounter) {
        if (pet.hp <= 0L) {
            if (pet.reviveAtMs <= 0L) {
                pet.reviveAtMs = now + PetManager.PET_REVIVE_DELAY_MS;
            } else if (now >= pet.reviveAtMs) {
                pet.hp = pet.maxHp;
                pet.mp = pet.maxMp;
                pet.reviveAtMs = 0L;
                PetZoneSyncService.sendPetStatsOnly(master.conn, master);
            }
            return;
        }
        if (tickCounter % 50L == 0L && (pet.hp < pet.maxHp || pet.mp < pet.maxMp || pet.stamina < pet.maxStamina)) {
            pet.hp = Math.min(pet.maxHp, pet.hp + Math.max(50L, pet.maxHp * 5L / 100L));
            pet.mp = Math.min(pet.maxMp, pet.mp + Math.max(50L, pet.maxMp * 5L / 100L));
            pet.stamina = Math.min(pet.maxStamina, pet.stamina + 25);
            PetZoneSyncService.sendPetStatsOnly(master.conn, master);
        }
    }

    /** Returns true if Pet is dead, stunned, or actively channeling TTNL (halting further AI this tick). */
    private static boolean tickStatusAndBuffs(GameWorld.ZoneInstance z, PlayerAccount master, PlayerAccount.PetData pet,
                                              long now, long tickCounter) {
        final int petId = -Math.abs(master.playerId);
        if (pet.hp <= 0L) {
            pet.ttnlUntilMs = 0L;
            if (pet.reviveAtMs <= 0L) {
                pet.reviveAtMs = now + PetManager.PET_REVIVE_DELAY_MS;
            } else if (now >= pet.reviveAtMs && master.hp > 0L) {
                pet.reviveAtMs = 0L;
                pet.hp = pet.maxHp;
                pet.mp = pet.maxMp;
                PetZoneSyncService.despawnPetFromZone(z, master, (byte) 0);
                PetZoneSyncService.spawnPetInZone(z, master);
                PetZoneSyncService.broadcastPetChat(z, master, "Sư phụ ơi con đây nè");
                PetZoneSyncService.sendPetFullInfo(master.conn, master);
            }
            return true;
        }

        PetCombatDamageHandler.clearExpiredPetCc(pet, now);
        if (pet.clientStunLocked && now >= pet.blindUntilMs && now >= pet.sleepUntilMs && now >= pet.bindUntilMs) {
            pet.clientStunLocked = false;
            z.broadcast(79, out -> { out.writeByte(12); out.writeInt(petId); out.writeBoolean(false); });
            z.broadcast(92, out -> { out.writeByte(94); out.writeInt(petId); });
        }
        if (PetCombatDamageHandler.isPetCrowdControlled(pet, now)) {
            if (pet.ttnlUntilMs > 0L) {
                pet.ttnlUntilMs = 0L;
                z.broadcast(18, out -> { out.writeInt(petId); out.writeByte(21); out.writeByte(1); });
            }
            return true;
        }

        if (pet.isMonkey && pet.monkeyUntilMs > 0L && now >= pet.monkeyUntilMs) {
            pet.isMonkey = false;
            pet.monkeyUntilMs = 0L;
            PlayerAccount.recalcInlinePetStats(pet);
            z.broadcast(18, out -> { out.writeInt(petId); out.writeByte(7); out.writeByte(2); });
            PetZoneSyncService.broadcastPetAppearanceInZone(z, master);
        }
        if (pet.mobMeUntilMs > 0L && now >= pet.mobMeUntilMs) {
            pet.mobMeUntilMs = 0L;
            pet.mobMeLevel = 0;
            z.broadcast(18, out -> { out.writeInt(petId); out.writeByte(43); out.writeByte(2); });
        }
        PetCombatDamageHandler.tickPetHuytSaoExpiry(z, master, now);

        if (pet.ttnlUntilMs > 0L) {
            if (now >= pet.ttnlUntilMs || (pet.hp >= pet.maxHp && pet.mp >= pet.maxMp)) {
                pet.ttnlUntilMs = 0L;
                z.broadcast(18, out -> { out.writeInt(petId); out.writeByte(21); out.writeByte(1); });
                PetZoneSyncService.syncPetHpMpToZone(z, master);
                PetZoneSyncService.sendPetStatsOnly(master.conn, master);
            } else {
                if (now - pet.lastTtnlTickMs >= 1000L) {
                    pet.lastTtnlTickMs = now;
                    int slv = (pet.skillSlots[2][0] == 37) ? Math.max(1, pet.skillSlots[2][1]) : 1;
                    long pct = 8L + slv * 2L;
                    pet.hp = Math.min(pet.maxHp, pet.hp + Math.max(25L, pet.maxHp * pct / 100L));
                    pet.mp = Math.min(pet.maxMp, pet.mp + Math.max(25L, pet.maxMp * pct / 100L));
                    PetZoneSyncService.syncPetHpMpToZone(z, master);
                    PetZoneSyncService.sendPetStatsOnly(master.conn, master);
                }
                return true;
            }
        }

        if (pet.stamina <= 0 || pet.hp * 100L < pet.maxHp * 20L || pet.mp * 100L < pet.maxMp * 18L) {
            PetZoneSyncService.askPeaFromMaster(z, master, now);
        }
        PetNroParityHelper.tickPetMapRegen(z, master, pet, now, tickCounter);
        return false;
    }

    /** Returns true if combat AI handled this tick (leash, self-buff, or active target engagement). */
    private static boolean tickCombatAi(GameWorld.ZoneInstance z, PlayerAccount master, PlayerAccount.PetData pet,
                                        DataMain.MapDef md, double masterDist, long now) {
        boolean hasCharm = FeatureFlags.ENABLE_CHARM_SHOP && CharmShopManager.hasCharm(master, CharmShopManager.CHARM_DISCIPLE, now);
        final float scanRadius = (pet.status == 1) ? (hasCharm ? CHARM_ATTACK_SCAN_RADIUS : ATTACK_SCAN_RADIUS) : PROTECT_SCAN_RADIUS;
        final float maxLeash = (pet.status == 1) ? (hasCharm ? CHARM_ATTACK_LEASH : ATTACK_LEASH) : PROTECT_LEASH;

        if (masterDist > maxLeash) {
            pet.meleeContactTargetKey = 0;
            resetStuckTracker(pet);
            if (now - pet.lastAttackMs >= pet.lastCastAnimLockMs) {
                boolean masterHigh = master.isFlying && (master.y - PetMovementHelper.findFootSurfaceY(md, master.x, master.y)) > 90f;
                moveOrTeleportToMaster(z, master, pet, md, masterDist, masterHigh, now);
            }
            return true;
        }

        if ((pet.hp * 100L <= pet.maxHp * 25L || pet.mp * 100L <= pet.maxMp * 25L)
                && pet.skillSlots[2][0] == 37 && PetSkillCastExecutor.isPetSkillCooldownReady(pet, 37, now)) {
            PetMovementHelper.ensurePetGroundedBeforeCast(z, master, md);
            PetSkillCastExecutor.executePetSkillCast(z, master, 37, null, null, null, now);
            return true;
        }

        int ultSid = pet.skillSlots[3][0];
        if (ultSid > 0 && PetSkillCastExecutor.isPetSkillCooldownReady(pet, ultSid, now) && now - pet.lastAttackMs >= 260L) {
            boolean shouldCastUlt = (ultSid == 7 && !pet.isMonkey)
                || (ultSid == 16 && now >= pet.shieldUntilMs)
                || (ultSid == 43 && now >= pet.mobMeUntilMs);
            if (shouldCastUlt) {
                if (PetSkillCastExecutor.hasPetManaForSkill(pet, ultSid)) {
                    PetMovementHelper.ensurePetGroundedBeforeCast(z, master, md);
                    PetSkillCastExecutor.executePetSkillCast(z, master, ultSid, null, null, null, now);
                    return true;
                }
                PetZoneSyncService.askPeaFromMaster(z, master, now);
            }
        }

        PetMovementHelper.TargetInfo t = PetMovementHelper.acquireTarget(z, master, pet, md, scanRadius, now);
        if (t == null) {
            resetStuckTracker(pet);
            return false;
        }
        try {
            engageTarget(z, master, pet, md, scanRadius, t, now);
            return true;
        } finally {
            t.clear();
        }
    }

    private static void engageTarget(GameWorld.ZoneInstance z, PlayerAccount master, PlayerAccount.PetData pet,
                                     DataMain.MapDef md, float scanRadius, PetMovementHelper.TargetInfo t, long now) {
        if (now - pet.lastAttackMs < pet.lastCastAnimLockMs) return;
        double dx = Math.abs(t.tx - pet.x), dy = Math.abs(t.ty - pet.y), dist = Math.hypot(dx, dy);
        boolean wallBlocked = md != null && md.hasSolidObstacleBetween(pet.x, pet.y - 25f, t.tx, t.ty - 25f);
        int specSid = pet.skillSlots[2][0], beamSid = pet.skillSlots[1][0];
        int meleeSid = pet.skillSlots[0][0] > 0 ? pet.skillSlots[0][0] : PetProfileGrowthService.defaultMeleeForPlanet(pet.classId);
        boolean hasBeamSkill = (beamSid > 0), canPayBeamKi = hasBeamSkill && PetSkillCastExecutor.hasPetManaForSkill(pet, beamSid);
        if (hasBeamSkill && !canPayBeamKi) PetZoneSyncService.askPeaFromMaster(z, master, now);

        if (hasBeamSkill && canPayBeamKi && (dist > NRO_SKILL2_RANGE || dy > NRO_SKILL2_MAX_DY || wallBlocked)) {
            pet.meleeContactTargetKey = 0;
            if (!approachTarget(z, master, pet, md, scanRadius, t, dx, dy, dist, wallBlocked, true, now)) return;
            dx = Math.abs(t.tx - pet.x); dy = Math.abs(t.ty - pet.y); dist = Math.hypot(dx, dy);
            wallBlocked = md != null && md.hasSolidObstacleBetween(pet.x, pet.y - 25f, t.tx, t.ty - 25f);
            if (dist > NRO_SKILL2_RANGE || dy > NRO_SKILL2_MAX_DY || wallBlocked) return;
        }
        if (tryCastTdhs(z, master, pet, md, t, specSid, dist, now)) { resetStuckTracker(pet); return; }
        if (!wallBlocked && dx <= NRO_CLOSE_RANGE_X && dy <= NRO_CLOSE_RANGE_Y) {
            resetStuckTracker(pet);
            if (!tryCastCloseCombo(z, master, pet, md, t, specSid, meleeSid, now)) PetZoneSyncService.askPeaFromMaster(z, master, now);
            return;
        }
        if (hasBeamSkill && canPayBeamKi) {
            pet.meleeContactTargetKey = 0; resetStuckTracker(pet);
            if (PetSkillCastExecutor.isPetSkillCooldownReady(pet, beamSid, now)) {
                float petSurfY = PetMovementHelper.findFootSurfaceY(md, pet.x, pet.y);
                if (Math.abs(t.ty - petSurfY) <= NRO_SKILL2_MAX_DY) {
                    PetMovementHelper.ensurePetGroundedBeforeCast(z, master, md);
                } else {
                    PetMovementHelper.preparePetStanceBeforeCast(z, master, md, true);
                }
                PetSkillCastExecutor.executePetSkillCast(z, master, beamSid, t.boss, t.player, t.mob, now);
            }
            return;
        }
        if (!PetSkillCastExecutor.hasPetManaForSkill(pet, meleeSid)) {
            resetStuckTracker(pet); PetZoneSyncService.askPeaFromMaster(z, master, now); return;
        }
        pet.meleeContactTargetKey = 0;
        if (approachTarget(z, master, pet, md, scanRadius, t, dx, dy, dist, wallBlocked, false, now)) {
            dx = Math.abs(t.tx - pet.x); dy = Math.abs(t.ty - pet.y);
            if (dx <= NRO_CLOSE_RANGE_X && dy <= NRO_CLOSE_RANGE_Y) tryCastCloseCombo(z, master, pet, md, t, specSid, meleeSid, now);
        }
    }

    private static boolean tryCastCloseCombo(GameWorld.ZoneInstance z, PlayerAccount master, PlayerAccount.PetData pet,
                                             DataMain.MapDef md, PetMovementHelper.TargetInfo t, int specSid, int meleeSid, long now) {
        if (specSid == 44 && PetSkillCastExecutor.isPetSkillCooldownReady(pet, 44, now)
                && PetSkillCastExecutor.hasPetManaForSkill(pet, 44)) {
            castCloseSkill(z, master, pet, md, t, 44, meleeSid, now);
            return true;
        }
        if (!PetSkillCastExecutor.hasPetManaForSkill(pet, meleeSid)) return false;
        if (PetSkillCastExecutor.isPetSkillCooldownReady(pet, meleeSid, now)) {
            castCloseSkill(z, master, pet, md, t, meleeSid, meleeSid, now);
        }
        return true;
    }

    private static boolean approachTarget(GameWorld.ZoneInstance z, PlayerAccount master, PlayerAccount.PetData pet,
                                          DataMain.MapDef md, float scanRadius, PetMovementHelper.TargetInfo t,
                                          double dx, double dy, double dist, boolean wallBlocked, boolean wantBeamStandoff, long now) {
        boolean stuck = trackApproachAndCheckStuck(pet, t.contactKey, dist, now);
        boolean flyToTarget = wantBeamStandoff ? (dy > NRO_SKILL2_MAX_DY) : t.airborne;
        if ((wallBlocked || dist > TELEPORT_DIST_THRESH || stuck)
                && now - pet.lastTeleportMs >= PET_TELEPORT_CD_MS
                && now - pet.lastAttackMs >= Math.min(260L, pet.lastCastAnimLockMs)) {
            float gap = wantBeamStandoff ? BEAM_STANDOFF_GAP_X : 36f;
            int contactKey = wantBeamStandoff ? 0 : t.contactKey;
            PetMovementHelper.teleportPetNearTarget(z, master, md, t.tx, t.rawTy, t.groundAtTargetY,
                flyToTarget, scanRadius, contactKey, gap, now);
            resetStuckTracker(pet);
            return true;
        }
        boolean heightMismatch = dy > NRO_SKILL2_MAX_DY;
        float goalX = wantBeamStandoff
            ? (wallBlocked ? t.tx : (dx > 620.0 ? t.tx + (pet.x <= t.tx ? -560f : 560f) : (heightMismatch ? t.tx : pet.x)))
            : (t.tx + (pet.x <= t.tx ? -32f : 32f));
        boolean allowAir = wantBeamStandoff ? (heightMismatch || wallBlocked) : (t.airborne || heightMismatch);
        PetMovementHelper.movePetSmoothly(z, master, md, goalX, t.ty, allowAir, now);
        return false;
    }

    private static void castCloseSkill(GameWorld.ZoneInstance z, PlayerAccount master, PlayerAccount.PetData pet,
                                       DataMain.MapDef md, PetMovementHelper.TargetInfo t, int castSid, int meleeSid, long now) {
        pet.meleeContactTargetKey = t.contactKey;
        PetMovementHelper.preparePetStanceBeforeCast(z, master, md, t.airborne);
        PetZoneSyncService.broadcastExactPetPos(z, master);
        PetSkillCastExecutor.executePetSkillCast(z, master, castSid, t.boss, t.player, t.mob, now);
        if (castSid == 44) pet.lastSkillUseMs.put(meleeSid, now);
    }

    private static boolean trackApproachAndCheckStuck(PlayerAccount.PetData pet, int targetKey, double dist, long now) {
        if (pet.stuckTargetKey != targetKey || pet.stuckSinceMs <= 0L) {
            pet.stuckTargetKey = targetKey;
            pet.stuckSinceMs = now;
            pet.stuckBestDist = dist;
            return false;
        }
        if (dist < pet.stuckBestDist - 8.0) {
            pet.stuckBestDist = dist;
            pet.stuckSinceMs = now;
            return false;
        }
        return now - pet.stuckSinceMs >= PET_STUCK_MS;
    }

    private static void resetStuckTracker(PlayerAccount.PetData pet) {
        pet.stuckTargetKey = 0;
        pet.stuckSinceMs = 0L;
        pet.stuckBestDist = Double.MAX_VALUE;
    }

    private static boolean tryCastTdhs(GameWorld.ZoneInstance z, PlayerAccount master, PlayerAccount.PetData pet,
                                       DataMain.MapDef md, PetMovementHelper.TargetInfo t, int specSid, double dist, long now) {
        if (specSid != 3 || !PetSkillCastExecutor.isPetSkillCooldownReady(pet, 3, now) || dist > 220.0) return false;
        boolean alreadyBlinded = t.boss != null ? (now < t.boss.actor.blindUntilMs)
            : (t.player != null ? (now < t.player.blindUntilMs) : (now < t.mob.blindUntilMs));
        if (alreadyBlinded || !PetSkillCastExecutor.hasPetManaForSkill(pet, 3)) return false;
        PetMovementHelper.preparePetStanceBeforeCast(z, master, md, t.airborne);
        PetSkillCastExecutor.executePetSkillCast(z, master, 3, t.boss, t.player, t.mob, now);
        return true;
    }
}
