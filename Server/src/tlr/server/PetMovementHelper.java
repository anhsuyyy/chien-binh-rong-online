package tlr.server;

/**
 * Quét mục tiêu ưu tiên (Trả thù / Quái / Boss), dịch chuyển tức thời & di chuyển mượt cho Đệ tử,
 * luôn kẹp tọa độ mặt đất qua TerrainAntiUndergroundGuard để Đệ tử không bao giờ tụt xuyên sàn bản đồ.
 */
final class PetMovementHelper {
    private static final ThreadLocal<float[]> SAFE_XY = ThreadLocal.withInitial(() -> new float[2]);
    private static final ThreadLocal<TargetInfo> TARGET_SLOT = ThreadLocal.withInitial(TargetInfo::new);

    static final class TargetInfo {
        BossAiManager.BossRuntime boss;
        PlayerAccount player;
        GameWorld.LiveMob mob;
        float tx, rawTy, groundAtTargetY, ty;
        boolean airborne;
        int contactKey;

        void clear() {
            boss = null;
            player = null;
            mob = null;
        }
    }

    private PetMovementHelper() {}

    static float[] clampPetPos(DataMain.MapDef md, float x, float y) {
        float[] xy = SAFE_XY.get();
        if (md != null) {
            TerrainAntiUndergroundGuard.sanitizeTeleportPosition(md, x, y, xy);
        } else {
            xy[0] = x;
            xy[1] = y;
        }
        return xy;
    }

    private static float clampMapX(DataMain.MapDef md, float x) {
        float maxX = Math.max(80f, md.pixelW - 80f);
        return Math.max(80f, Math.min(maxX, x));
    }

    /** Probes from foot level (+16px + 35px = +51px ceil) so curbs <= 50px step cleanly without snapping onto overhead OneWay platforms. */
    static float findFootSurfaceY(DataMain.MapDef md, float x, float actorCenterY) {
        if (md == null) return actorCenterY;
        float fromY = Math.max(0f, actorCenterY - 68f + 16f);
        return md.findSurfaceBelow(x, fromY) + 68f;
    }

    static float resolveSafeFollowX(DataMain.MapDef md, PlayerAccount master, int preferDir, float desiredGap) {
        int dir = (preferDir >= 0) ? 1 : -1;
        if (md == null) return master.x + dir * desiredGap;
        float masterSurfY = findFootSurfaceY(md, master.x, master.y);
        if (master.isFlying && (master.y - masterSurfY) > 90f) {
            float c1 = clampMapX(md, master.x + dir * desiredGap);
            if (Math.abs(c1 - master.x) < desiredGap * 0.5f) {
                float c2 = clampMapX(md, master.x - dir * desiredGap);
                if (Math.abs(c2 - master.x) > Math.abs(c1 - master.x)) return c2;
            }
            return c1;
        }
        float[] offsets = {dir * desiredGap, -dir * desiredGap, dir * desiredGap * 0.65f, -dir * desiredGap * 0.65f, dir * desiredGap * 0.35f, -dir * desiredGap * 0.35f, 0f};
        for (float off : offsets) {
            float candX = clampMapX(md, master.x + off);
            if (off != 0f && Math.abs(candX - master.x) < Math.abs(off) * 0.5f) continue;
            float candSurfY = PetNroParityHelper.findStrictFootSurfaceY(md, candX, master.y);
            if (candSurfY > 0f && Math.abs(candSurfY - masterSurfY) <= 38f
                    && !md.hasSolidObstacleBetween(master.x, masterSurfY - 6f, candX, candSurfY - 6f)) {
                return candX;
            }
        }
        return clampMapX(md, master.x);
    }

    /** Priority 1: Revenge Player/Boss -> Priority 2: Living Mobs (ground & flying) -> Priority 3: Active Boss / Dummy. */
    static TargetInfo acquireTarget(GameWorld.ZoneInstance z, PlayerAccount master, PlayerAccount.PetData pet,
                                    DataMain.MapDef md, float scanRadius, long now) {
        BossAiManager.BossRuntime targetBoss = null;
        PlayerAccount targetPlayer = null;
        GameWorld.LiveMob targetMob = null;
        final float actorScanRadius = Math.min(scanRadius, 900f);

        if (pet.revengeTargetActorId > 0) {
            if (now >= pet.revengeUntilMs) {
                pet.revengeTargetActorId = 0;
                pet.revengeUntilMs = 0L;
            } else if (pet.revengeTargetActorId >= 100_000) {
                BossAiManager.BossRuntime revBoss = BossAiManager.findAttackableBossInZone(z, pet.revengeTargetActorId);
                if (revBoss != null && PrivateDuelBossManager.canPlayerDamageBoss(revBoss, master, false, false)
                        && Math.hypot(revBoss.actor.x - master.x, revBoss.actor.y - master.y) <= actorScanRadius) {
                    targetBoss = revBoss;
                    pet.revengeUntilMs = Math.max(pet.revengeUntilMs, now + 15_000L);
                }
            } else {
                PlayerAccount revPl = GameWorld.findPlayerInZone(z, pet.revengeTargetActorId);
                if (revPl == null || revPl.hp <= 0L) {
                    pet.revengeTargetActorId = 0;
                    pet.revengeUntilMs = 0L;
                } else if (GameWorld.canPlayerAttackPlayer(master, revPl, now)
                        && Math.hypot(revPl.x - master.x, revPl.y - master.y) <= actorScanRadius) {
                    targetPlayer = revPl;
                    pet.revengeUntilMs = Math.max(pet.revengeUntilMs, now + 15_000L);
                }
            }
        }

        if (targetBoss == null && targetPlayer == null) {
            double bestMobScore = Double.MAX_VALUE;
            GameWorld.LiveMob dummyFallback = null;
            double bestDummyDist = Double.MAX_VALUE;
            int petNegId = -Math.abs(master.playerId);

            for (int i = 0, n = z.mobs.size(); i < n; i++) {
                GameWorld.LiveMob m = z.mobs.get(i);
                if (m == null || m.hp <= 0L || m.isWorldBoss) continue;
                if (Math.hypot(m.x - master.x, m.y - master.y) > scanRadius) continue;

                double dPet = Math.hypot(m.x - pet.x, m.y - pet.y);
                if (m.templateId == 95) {
                    if (dPet < bestDummyDist) { bestDummyDist = dPet; dummyFallback = m; }
                    continue;
                }
                double score = dPet;
                if (m.mobId == pet.lastTargetMobId) score -= 55.0;
                if (pet.status == 2 && m.aggroPlayerId == master.playerId) score -= 120.0;
                else if (m.aggroPlayerId == petNegId) score -= 35.0;
                if (score < bestMobScore) {
                    bestMobScore = score;
                    targetMob = m;
                }
            }

            if (targetMob == null || (master.lastHitBossId > 0 && now < master.lastHitBossUntilMs)) {
                if (master.lastHitBossId > 0 && now < master.lastHitBossUntilMs) {
                    BossAiManager.BossRuntime hitBr = BossAiManager.findAttackableBossInZone(z, master.lastHitBossId);
                    if (hitBr != null && PrivateDuelBossManager.canPlayerDamageBoss(hitBr, master, false, false)
                            && Math.hypot(hitBr.actor.x - master.x, hitBr.actor.y - master.y) <= actorScanRadius) {
                        targetBoss = hitBr;
                        targetMob = null;
                    }
                }
                if (targetBoss == null && targetMob == null) {
                    double bestBossDist = Double.MAX_VALUE;
                    for (BossAiManager.BossRuntime br : BossAiManager.findAttackableBossesNear(z, master.x, master.y, actorScanRadius, -Math.abs(master.playerId))) {
                        double dPet = Math.hypot(br.actor.x - pet.x, br.actor.y - pet.y);
                        if (dPet < bestBossDist) { bestBossDist = dPet; targetBoss = br; }
                    }
                }
            }
            if (targetBoss == null && targetMob == null && dummyFallback != null) {
                targetMob = dummyFallback;
            }
        }

        if (targetBoss == null && targetPlayer == null && targetMob == null) return null;

        TargetInfo info = TARGET_SLOT.get();
        info.boss = targetBoss;
        info.player = targetPlayer;
        info.mob = targetMob;
        info.tx = targetBoss != null ? targetBoss.actor.x : (targetPlayer != null ? targetPlayer.x : targetMob.x);
        info.rawTy = targetBoss != null ? targetBoss.actor.y : (targetPlayer != null ? targetPlayer.y : targetMob.y);
        info.groundAtTargetY = md != null ? findFootSurfaceY(md, info.tx, info.rawTy) : info.rawTy;
        boolean airborne = false;
        if (targetMob != null) {
            DataMain.MobTemplateDef mtpl = DataMain.MOBS.get(targetMob.templateId);
            airborne = (mtpl != null && mtpl.moveType == 2) || (info.rawTy - info.groundAtTargetY) > 52f;
        } else if (targetBoss != null) {
            airborne = targetBoss.actor.isFlying || (info.rawTy - info.groundAtTargetY) > 52f;
        } else {
            airborne = targetPlayer.isFlying || (info.rawTy - info.groundAtTargetY) > 52f;
        }
        info.airborne = airborne;
        info.ty = airborne ? Math.max(info.groundAtTargetY, info.rawTy) : info.groundAtTargetY;
        info.contactKey = targetBoss != null ? (1_000_000 + targetBoss.actor.playerId)
            : (targetPlayer != null ? (2_000_000 + targetPlayer.playerId) : targetMob.mobId);
        pet.lastTargetMobId = (targetMob != null) ? targetMob.mobId : 0;
        return info;
    }

    static void teleportPetNearTarget(GameWorld.ZoneInstance z, PlayerAccount master, DataMain.MapDef md,
                                      float tx, float rawTy, float groundSurfY, boolean flyToTarget,
                                      float maxMasterRadius, int contactKey, float desiredGapX, long now) {
        float gapX = Math.max(28f, desiredGapX);
        float sideSign = (master.x <= tx) ? -1f : 1f;
        float minX = 70f;
        float maxX = md != null ? Math.max(140f, md.pixelW - 70f) : 4000f;

        float destX = Math.max(minX, Math.min(maxX, tx + sideSign * gapX));
        float destY;
        if (flyToTarget) {
            destY = Math.max(groundSurfY, md != null ? Math.min(md.pixelH - 85f, rawTy) : rawTy);
        } else if (md != null) {
            float foundX = Float.NaN, foundY = groundSurfY;
            float[] gaps = {gapX, Math.min(gapX, 260f), Math.min(gapX, 120f), 36f};
            for (int i = 0; i < gaps.length; i++) {
                float g = gaps[i];
                if (i > 0 && Math.abs(g - gaps[i - 1]) < 0.5f) continue;
                float c1 = Math.max(minX, Math.min(maxX, tx + sideSign * g));
                float s1 = findFootSurfaceY(md, c1, rawTy);
                if (Math.abs(s1 - groundSurfY) <= 58f && !md.hasSolidObstacleBetween(c1, s1 - 25f, tx, groundSurfY - 25f)) {
                    foundX = c1; foundY = s1; break;
                }
                float c2 = Math.max(minX, Math.min(maxX, tx - sideSign * g));
                float s2 = findFootSurfaceY(md, c2, rawTy);
                if (Math.abs(s2 - groundSurfY) <= 58f && !md.hasSolidObstacleBetween(c2, s2 - 25f, tx, groundSurfY - 25f)) {
                    foundX = c2; foundY = s2; break;
                }
            }
            if (!Float.isNaN(foundX)) {
                destX = foundX;
                destY = foundY;
            } else {
                destX = Math.max(minX, Math.min(maxX, tx));
                destY = groundSurfY;
            }
        } else {
            destY = groundSurfY;
        }

        double dMaster = Math.hypot(destX - master.x, destY - master.y);
        if (dMaster > maxMasterRadius + 20.0 && dMaster > 1.0) {
            double ratio = (maxMasterRadius + 10.0) / dMaster;
            destX = Math.max(minX, Math.min(maxX, (float) (master.x + (destX - master.x) * ratio)));
            if (!flyToTarget && md != null) {
                destY = findFootSurfaceY(md, destX, rawTy);
            }
        }
        teleportPetToExactPos(z, master, md, destX, destY, flyToTarget, contactKey, now);
    }

    static void teleportPetToExactPos(GameWorld.ZoneInstance z, PlayerAccount master, DataMain.MapDef md,
                                      float destX, float destY, boolean flying, int contactKey, long now) {
        if (z == null || master == null || master.pet == null) return;
        DataMain.MapDef mapDef = (md != null) ? md : DataMain.MAPS.get(z.mapId);
        PlayerAccount.PetData pet = master.pet;
        final int petId = -Math.abs(master.playerId);
        float rawX = mapDef != null ? Math.max(70f, Math.min(mapDef.pixelW - 70f, destX)) : destX;
        float rawY = mapDef != null ? Math.max(68f, Math.min(mapDef.pixelH - 80f, destY)) : destY;
        float[] safeXY = clampPetPos(mapDef, rawX, rawY);
        final float fx = safeXY[0];
        final float fy = safeXY[1];
        pet.x = fx;
        pet.y = fy;
        pet.isFlying = flying;
        pet.lastTeleportMs = now;
        pet.lastMoveMs = now;
        pet.meleeContactTargetKey = contactKey;

        z.broadcast(79, out -> { out.writeByte(0); out.writeInt(petId); out.writeByte(flying ? 1 : 0); });
        z.broadcast(16, out -> { out.writeInt(petId); out.writeFloat(fx); out.writeFloat(fy); });
        z.broadcast(82, out -> {
            out.writeInt(petId);
            out.writeFloat(fx);
            out.writeFloat(fy);
            out.writeBoolean(flying);
            out.writeBoolean(false);
        });
    }

    static void preparePetStanceBeforeCast(GameWorld.ZoneInstance z, PlayerAccount master, DataMain.MapDef md, boolean targetAirborne) {
        if (z == null || master == null || master.pet == null) return;
        if (targetAirborne) {
            if (!master.pet.isFlying) {
                master.pet.isFlying = true;
                PetZoneSyncService.broadcastExactPetPos(z, master);
            }
        } else {
            ensurePetGroundedBeforeCast(z, master, md);
        }
    }

    static void ensurePetGroundedBeforeCast(GameWorld.ZoneInstance z, PlayerAccount master, DataMain.MapDef md) {
        if (z == null || master == null || master.pet == null) return;
        DataMain.MapDef mapDef = (md != null) ? md : DataMain.MAPS.get(z.mapId);
        if (mapDef == null) return;
        PlayerAccount.PetData pet = master.pet;
        float masterSurfY = findFootSurfaceY(mapDef, master.x, master.y);
        if (master.isFlying && (master.y - masterSurfY) > 95f) return;
        float surfY = findFootSurfaceY(mapDef, pet.x, pet.y);
        float[] safeXY = clampPetPos(mapDef, pet.x, surfY);
        if (pet.isFlying || Math.abs(pet.x - safeXY[0]) > 4f || Math.abs(pet.y - safeXY[1]) > 12f) {
            pet.x = safeXY[0];
            pet.y = safeXY[1];
            pet.isFlying = false;
            PetZoneSyncService.broadcastExactPetPos(z, master);
        }
    }

    static void movePetSmoothly(GameWorld.ZoneInstance z, PlayerAccount master, DataMain.MapDef md,
                                float rawX, float targetY, boolean allowAirEngagement, long now) {
        DataMain.MapDef mapDef = (md != null) ? md : (z != null ? DataMain.MAPS.get(z.mapId) : null);
        PlayerAccount.PetData pet = master.pet;
        float goalX = mapDef != null ? Math.max(70f, Math.min(mapDef.pixelW - 70f, rawX)) : rawX;
        float goalGroundY = mapDef != null ? findFootSurfaceY(mapDef, goalX, targetY) : targetY;
        boolean engageInAir = allowAirEngagement && (targetY - goalGroundY) > 52f;
        float goalY = engageInAir ? Math.max(goalGroundY, targetY) : goalGroundY;

        float vecX = goalX - pet.x;
        float vecY = goalY - pet.y;
        float dist = (float) Math.hypot(vecX, vecY);
        if (dist < 1.5f) {
            if (!engageInAir && pet.isFlying) {
                float[] safeXY = clampPetPos(mapDef, pet.x, goalGroundY);
                pet.x = safeXY[0];
                pet.y = safeXY[1];
                pet.isFlying = false;
                PetZoneSyncService.broadcastExactPetPos(z, master);
            }
            return;
        }

        float dtSec = (pet.lastMoveMs > 0L) ? Math.max(0.075f, Math.min(0.15f, (now - pet.lastMoveMs) / 1000.0f)) : 0.10f;
        float speedPxPerSec = Math.max(420.0f, (engageInAir ? master.flySpeed : master.moveSpeed) * 10.0f);
        float maxStride = speedPxPerSec * dtSec;
        float stepX = dist > maxStride ? (pet.x + (vecX / dist) * maxStride) : goalX;

        float curSurfY = mapDef != null ? findFootSurfaceY(mapDef, stepX, pet.y) : goalY;
        float probeY1 = pet.y - 6f;
        float probeY2 = pet.y - 6f;
        boolean blockedWall = mapDef != null && mapDef.hasSolidObstacleBetween(pet.x, probeY1, stepX, probeY2);
        boolean needClimb = !engageInAir && (goalGroundY - curSurfY) > 95f;
        boolean stillAirborne = !engageInAir && (pet.y - curSurfY) > (pet.isFlying ? 42f : 56f);
        boolean flying = engageInAir || blockedWall || needClimb || stillAirborne;

        float stepY;
        if (engageInAir) {
            stepY = dist > maxStride ? (pet.y + (vecY / dist) * maxStride) : goalY;
            if (blockedWall) {
                float wallClear = BossSkillTierConfig.findSolidObstacleClearTop(mapDef, pet.x, stepX, probeY1, probeY2);
                if (wallClear > stepY) {
                    stepY = Math.min(wallClear, pet.y + maxStride);
                    if (pet.y < wallClear - 40f) stepX = pet.x;
                }
            }
        } else if (blockedWall || needClimb) {
            float wallClear = blockedWall && mapDef != null
                ? BossSkillTierConfig.findSolidObstacleClearTop(mapDef, pet.x, stepX, probeY1, probeY2) : -1f;
            float maxCeil = mapDef != null ? Math.max(120f, mapDef.pixelH - 90f) : Math.max(goalGroundY, curSurfY + 120f);
            float clearY = Math.min(maxCeil, Math.max(goalGroundY, Math.max(curSurfY + 90f, wallClear)));
            float climbDy = clearY - pet.y;
            stepY = Math.abs(climbDy) <= maxStride ? clearY : (pet.y + Math.signum(climbDy) * maxStride);
            if (blockedWall && pet.y < clearY - 40f) stepX = pet.x;
        } else if (stillAirborne) {
            stepY = dist > maxStride ? (pet.y + (vecY / dist) * maxStride) : goalY;
            if (stepY <= curSurfY + 38f) {
                stepY = curSurfY;
                flying = false;
            }
        } else {
            stepY = curSurfY;
        }

        float[] safeXY = clampPetPos(mapDef, stepX, flying ? Math.max(curSurfY, stepY) : curSurfY);
        final float destX = safeXY[0];
        final float destY = safeXY[1];
        final boolean outFlying = flying;

        pet.x = destX;
        pet.y = destY;
        pet.isFlying = outFlying;
        pet.lastMoveMs = now;
        final int petId = -Math.abs(master.playerId);
        // INVARIANT: 5th boolean of cmd=82 MUST be false so Box2D never drops actor through ground.
        z.broadcast(82, out -> {
            out.writeInt(petId);
            out.writeFloat(destX);
            out.writeFloat(destY);
            out.writeBoolean(outFlying);
            out.writeBoolean(false);
        });
    }

    static void moveOrTeleportToMaster(GameWorld.ZoneInstance z, PlayerAccount master, PlayerAccount.PetData pet,
                                       DataMain.MapDef md, double masterDist, boolean masterHigh, boolean masterLanded, long now) {
        float followX = resolveSafeFollowX(md, master, pet.x <= master.x ? -1 : 1, PetAiLoopService.FOLLOW_STAND_GAP_X);
        float strictY = PetNroParityHelper.findStrictFootSurfaceY(md, followX, master.y);
        float followSurfY = (strictY > 0f) ? strictY : findFootSurfaceY(md, followX, master.y);
        float petSurfY = findFootSurfaceY(md, pet.x, pet.y);
        boolean wallBetween = md != null && !masterHigh && md.hasSolidObstacleBetween(pet.x, pet.y - 6f, followX, followSurfY - 6f);
        boolean diffTier = !masterHigh && (Math.abs(followSurfY - petSurfY) > 65f || wallBetween);
        if (masterDist > 700.0 && (masterHigh || masterLanded) && now - pet.lastTeleportMs >= 1200L) {
            teleportPetToExactPos(z, master, md, followX, masterHigh ? master.y : followSurfY, masterHigh, 0, now);
        } else if (diffTier) {
            if (masterLanded && now - pet.lastTeleportMs >= 1200L) {
                teleportPetToExactPos(z, master, md, followX, followSurfY, false, 0, now);
            } else if (pet.isFlying) {
                movePetSmoothly(z, master, md, pet.x, petSurfY, false, now);
            }
        } else {
            movePetSmoothly(z, master, md, followX, masterHigh ? master.y : followSurfY, masterHigh, now);
        }
    }
}
