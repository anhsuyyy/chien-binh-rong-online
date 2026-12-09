package tlr.server;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Vòng lặp AI 10Hz chuẩn NRO cho Đệ tử:
 * Tấn công (1000px) / Bảo vệ (300px) / đánh cả quái bay / ưu tiên Chưởng Slot 2 (1.0s CD, 500px) / Trả thù / Đi theo.
 */
final class PetAiLoopService {
    private static final float NRO_SKILL1_RANGE_X  = 60.0f;
    private static final float NRO_SKILL1_RANGE_Y  = 58.0f;
    private static final float NRO_SKILL2_RANGE    = 500.0f;
    private static final float BEAM_STANDOFF_GAP_X = 260.0f;
    private static final float PROTECT_SCAN_RADIUS = 300.0f;
    private static final float PROTECT_LEASH       = 335.0f;
    private static final float ATTACK_SCAN_RADIUS  = 1000.0f;
    private static final float ATTACK_LEASH        = 1080.0f;
    private static final long  PET_TELEPORT_CD_MS  = 850L;

    private static long petTickSeq = 0L;

    private PetAiLoopService() {}

    static void tickAllPets(long now) {
        long seq = ++petTickSeq;
        for (GameWorld.ZoneInstance z : GameWorld.ZONES.values()) {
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
            PetItemGearFusionService.performUnfuse(master, (byte) 0, "Đã hết thời gian Lưỡng Long Nhất Thể (10 phút)!");
            return;
        }
        if (!PetZoneSyncService.isPetVisibleInWorld(master)) return;
        if (tickStatusAndBuffs(z, master, pet, now, tickCounter)) return;

        DataMain.MapDef md = DataMain.MAPS.get(z.mapId);
        if (pet.x == 0f && pet.y == 0f) {
            pet.x = master.x - 46f;
            pet.y = master.y;
        }
        double masterDist = Math.hypot(master.x - pet.x, master.y - pet.y);

        if ((pet.status == 1 || pet.status == 2) && master.hp > 0L && pet.stamina > 0) {
            if (tickCombatAi(z, master, pet, md, masterDist, now)) return;
        }

        pet.meleeContactTargetKey = 0;
        pet.lastTargetMobId = 0;
        if (now - pet.lastAttackMs < pet.lastCastAnimLockMs) return;
        if (masterDist > 72.0) {
            float followX = master.x + (pet.x <= master.x ? -48f : 48f);
            if (masterDist > 380.0 && now - pet.lastTeleportMs >= PET_TELEPORT_CD_MS) {
                float masterSurfY = md != null ? (md.findSurfaceBelow(followX, master.y + 60f) + 68f) : master.y;
                boolean masterHigh = master.isFlying && (master.y - masterSurfY) > 75f;
                PetMovementHelper.teleportPetToExactPos(z, master, md, followX, masterHigh ? master.y : masterSurfY, masterHigh, 0, now);
            } else {
                PetMovementHelper.movePetSmoothly(z, master, md, followX, master.y, true, now);
            }
        } else if (now >= pet.lastIdleMoveMs) {
            pet.lastIdleMoveMs = now + ThreadLocalRandom.current().nextLong(5000L, 8000L);
            float side = (pet.x <= master.x) ? 44f : -44f;
            PetMovementHelper.movePetSmoothly(z, master, md, master.x + side, master.y, master.isFlying, now);
        }
    }

    /** Returns true if Pet is dead, stunned, or actively channeling TTNL (halting further AI this tick). */
    private static boolean tickStatusAndBuffs(GameWorld.ZoneInstance z, PlayerAccount master, PlayerAccount.PetData pet,
                                              long now, long tickCounter) {
        final int petId = -Math.abs(master.playerId);
        if (pet.hp <= 0L) {
            pet.ttnlUntilMs = 0L;
            if (pet.reviveAtMs <= 0L) {
                pet.reviveAtMs = now + 30_000L;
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

        if (now < pet.blindUntilMs) {
            if (pet.ttnlUntilMs > 0L) {
                pet.ttnlUntilMs = 0L;
                z.broadcast(18, out -> { out.writeInt(petId); out.writeByte(21); out.writeByte(1); });
            }
            return true;
        } else if (pet.clientStunLocked) {
            pet.clientStunLocked = false;
            z.broadcast(79, out -> { out.writeByte(12); out.writeInt(petId); out.writeBoolean(false); });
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
            z.broadcast(18, out -> { out.writeInt(petId); out.writeByte(43); out.writeByte(2); });
        }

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
        if (tickCounter % 50 == 0 && (pet.hp < pet.maxHp || pet.mp < pet.maxMp)) {
            pet.hp = Math.min(pet.maxHp, pet.hp + Math.max(20L, pet.maxHp / 40L));
            pet.mp = Math.min(pet.maxMp, pet.mp + Math.max(20L, pet.maxMp / 30L));
            PetZoneSyncService.syncPetHpMpToZone(z, master);
            PetZoneSyncService.sendPetStatsOnly(master.conn, master);
        }
        return false;
    }

    /** Returns true if combat AI handled this tick (leash, self-buff, or active target engagement). */
    private static boolean tickCombatAi(GameWorld.ZoneInstance z, PlayerAccount master, PlayerAccount.PetData pet,
                                        DataMain.MapDef md, double masterDist, long now) {
        final float scanRadius = (pet.status == 1) ? ATTACK_SCAN_RADIUS : PROTECT_SCAN_RADIUS;
        final float maxLeash = (pet.status == 1) ? ATTACK_LEASH : PROTECT_LEASH;

        if (masterDist > maxLeash) {
            pet.meleeContactTargetKey = 0;
            if (now - pet.lastAttackMs >= pet.lastCastAnimLockMs) {
                float followX = master.x + (pet.x <= master.x ? -48f : 48f);
                if (masterDist > 360.0 && now - pet.lastTeleportMs >= PET_TELEPORT_CD_MS) {
                    float masterSurfY = md != null ? (md.findSurfaceBelow(followX, master.y + 60f) + 68f) : master.y;
                    boolean masterHigh = master.isFlying && (master.y - masterSurfY) > 75f;
                    PetMovementHelper.teleportPetToExactPos(z, master, md, followX, masterHigh ? master.y : masterSurfY, masterHigh, 0, now);
                } else {
                    PetMovementHelper.movePetSmoothly(z, master, md, followX, master.y, true, now);
                }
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
        if (t == null) return false;
        try {
            engageTarget(z, master, pet, md, scanRadius, t, now);
            return true;
        } finally {
            t.clear();
        }
    }

    private static void engageTarget(GameWorld.ZoneInstance z, PlayerAccount master, PlayerAccount.PetData pet,
                                     DataMain.MapDef md, float scanRadius, PetMovementHelper.TargetInfo t, long now) {
        double dx = Math.abs(t.tx - pet.x);
        double dy = Math.abs(t.ty - pet.y);
        double dist = Math.hypot(dx, dy);
        boolean wallBlocked = md != null && md.hasSolidObstacleBetween(pet.x, pet.y - 25f, t.tx, t.ty - 25f);

        int specSid = pet.skillSlots[2][0];
        int beamSid = pet.skillSlots[1][0];
        int meleeSid = pet.skillSlots[0][0] > 0 ? pet.skillSlots[0][0] : PetProfileGrowthService.defaultMeleeForPlanet(pet.classId);
        boolean hasBeamSkill = (beamSid > 0);
        boolean canPayBeamKi = hasBeamSkill && PetSkillCastExecutor.hasPetManaForSkill(pet, beamSid);

        // MODE A: Slot 2 Beam unlocked & enough KI -> stand at range (500px) and fire Beam every 1.0s
        if (hasBeamSkill && canPayBeamKi) {
            pet.meleeContactTargetKey = 0;
            boolean inBeamEnvelope = (dist <= NRO_SKILL2_RANGE) && (dy <= 195.0) && !wallBlocked;
            if (!inBeamEnvelope) {
                if (now - pet.lastTeleportMs >= PET_TELEPORT_CD_MS
                        && now - pet.lastAttackMs >= Math.min(260L, pet.lastCastAnimLockMs)) {
                    PetMovementHelper.teleportPetNearTarget(z, master, md, t.tx, t.rawTy, t.groundAtTargetY, t.airborne, scanRadius, 0, BEAM_STANDOFF_GAP_X, now);
                    dx = Math.abs(t.tx - pet.x);
                    dy = Math.abs(t.ty - pet.y);
                    dist = Math.hypot(dx, dy);
                    wallBlocked = md != null && md.hasSolidObstacleBetween(pet.x, pet.y - 25f, t.tx, t.ty - 25f);
                    inBeamEnvelope = (dist <= NRO_SKILL2_RANGE) && (dy <= 195.0) && !wallBlocked;
                }
                if (!inBeamEnvelope) {
                    if (now - pet.lastAttackMs >= pet.lastCastAnimLockMs) {
                        PetMovementHelper.movePetSmoothly(z, master, md, t.tx + (pet.x <= t.tx ? -280f : 280f), t.ty, t.airborne, now);
                    }
                    return;
                }
            }
            if (now - pet.lastAttackMs < pet.lastCastAnimLockMs) return;
            if (tryCastTdhs(z, master, pet, md, t, specSid, dist, now)) return;
            if (PetSkillCastExecutor.isPetSkillCooldownReady(pet, beamSid, now)) {
                PetMovementHelper.preparePetStanceBeforeCast(z, master, md, t.airborne);
                PetSkillCastExecutor.executePetSkillCast(z, master, beamSid, t.boss, t.player, t.mob, now);
            }
            return;
        }

        // MODE B: Beam locked or insufficient KI -> close-quarters Melee / Liên hoàn
        if (hasBeamSkill) PetZoneSyncService.askPeaFromMaster(z, master, now);
        if (!PetSkillCastExecutor.hasPetManaForSkill(pet, meleeSid)) {
            PetZoneSyncService.askPeaFromMaster(z, master, now);
            return;
        }

        boolean shouldTeleportMelee = (dist > 125.0) || (t.switchedMob && dist > 62.0) || (dy > 56.0) || wallBlocked;
        if (shouldTeleportMelee && now - pet.lastTeleportMs >= PET_TELEPORT_CD_MS
                && now - pet.lastAttackMs >= Math.min(260L, pet.lastCastAnimLockMs)) {
            PetMovementHelper.teleportPetNearTarget(z, master, md, t.tx, t.rawTy, t.groundAtTargetY, t.airborne, scanRadius, t.contactKey, 36f, now);
            dx = Math.abs(t.tx - pet.x);
            dy = Math.abs(t.ty - pet.y);
            dist = Math.hypot(dx, dy);
        }
        if (now - pet.lastAttackMs < pet.lastCastAnimLockMs) return;
        if (tryCastTdhs(z, master, pet, md, t, specSid, dist, now)) return;

        if (specSid == 44 && PetSkillCastExecutor.isPetSkillCooldownReady(pet, 44, now) && PetSkillCastExecutor.hasPetManaForSkill(pet, 44)) {
            if (dx <= NRO_SKILL1_RANGE_X && dy <= NRO_SKILL1_RANGE_Y) {
                PetMovementHelper.preparePetStanceBeforeCast(z, master, md, t.airborne);
                PetZoneSyncService.broadcastExactPetPos(z, master);
                PetSkillCastExecutor.executePetSkillCast(z, master, 44, t.boss, t.player, t.mob, now);
                pet.lastSkillUseMs.put(meleeSid, now);
                return;
            }
            pet.meleeContactTargetKey = 0;
            PetMovementHelper.movePetSmoothly(z, master, md, t.tx + (pet.x <= t.tx ? -32f : 32f), t.ty, t.airborne, now);
            return;
        }

        if (dx > NRO_SKILL1_RANGE_X || dy > NRO_SKILL1_RANGE_Y) {
            pet.meleeContactTargetKey = 0;
            PetMovementHelper.movePetSmoothly(z, master, md, t.tx + (pet.x <= t.tx ? -32f : 32f), t.ty, t.airborne, now);
            return;
        }
        if (pet.meleeContactTargetKey != t.contactKey) {
            pet.meleeContactTargetKey = t.contactKey;
            PetMovementHelper.preparePetStanceBeforeCast(z, master, md, t.airborne);
            PetZoneSyncService.broadcastExactPetPos(z, master);
            return;
        }
        if (PetSkillCastExecutor.isPetSkillCooldownReady(pet, meleeSid, now)) {
            PetMovementHelper.preparePetStanceBeforeCast(z, master, md, t.airborne);
            PetZoneSyncService.broadcastExactPetPos(z, master);
            PetSkillCastExecutor.executePetSkillCast(z, master, meleeSid, t.boss, t.player, t.mob, now);
        }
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
