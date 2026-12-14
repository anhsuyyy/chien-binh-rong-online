package tlr.server;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Boss locomotion (ground chase, aerial cliff-clear navigation, 5s teleport, map-wide roam)
 * and combatant targeting (Players >0 and Disciples <0 equally).
 */
final class BossMovementAi {
    private BossMovementAi() {}

    static float clampX(DataMain.MapDef md, float x) {
        return Math.max(95f, Math.min(md.pixelW - 95f, x));
    }

    static void teleportBossNearPlayerLocked(
        GameWorld.ZoneInstance z, BossRuntime rt, DataMain.MapDef md, PlayerAccount pl, float gapX, long now
    ) {
        PlayerAccount a = rt.actor;
        float plFloorY = md.findSurfaceBelow(pl.x, pl.y + 42f) + 68f;
        boolean plInAir = pl.isFlying || pl.y > (plFloorY + 75f);

        float absGap = Math.max(BossRuntime.BOSS_TELE_MIN_GAP, Math.abs(gapX));
        float dir = (a.x <= pl.x) ? -1f : 1f;
        float[] gaps = new float[]{absGap, Math.max(BossRuntime.BOSS_TELE_MIN_GAP, absGap * 0.75f), 90f, BossRuntime.BOSS_TELE_MIN_GAP};

        float destX = -1f, destY = pl.y;
        boolean found = false;
        for (float g : gaps) {
            for (int s = 0; s < 2 && !found; s++) {
                float cand = clampX(md, pl.x + (s == 0 ? dir : -dir) * g);
                if (Math.abs(cand - pl.x) < BossRuntime.BOSS_TELE_MIN_GAP - 1f) continue;
                if (plInAir) {
                    float cy = Math.max(plFloorY, Math.min(md.pixelH - 95f, pl.y));
                    if (!md.hasSolidObstacleBetween(cand, cy, pl.x, pl.y)) { destX = cand; destY = cy; found = true; }
                } else {
                    float surf = md.findSurfaceBelow(cand, pl.y + 45f) + 68f;
                    if (BossSkillTierConfig.hasGroundBoundAt(md, cand) && Math.abs(surf - pl.y) <= 56f
                            && !md.hasSolidObstacleBetween(cand, surf, pl.x, pl.y)) {
                        destX = cand; destY = surf; found = true;
                    }
                }
            }
            if (found) break;
        }
        boolean destFlying = plInAir;
        if (!found) {
            float fbGap = Math.max(BossRuntime.BOSS_TELE_MIN_GAP, absGap * 0.5f);
            float c1 = clampX(md, pl.x + dir * fbGap), c2 = clampX(md, pl.x - dir * fbGap);
            destX = (Math.abs(c1 - pl.x) >= Math.abs(c2 - pl.x)) ? c1 : c2;
            destFlying = plInAir || !BossSkillTierConfig.hasGroundBoundAt(md, destX);
            destY = destFlying
                ? Math.max(plFloorY, Math.min(md.pixelH - 95f, pl.y))
                : (md.findSurfaceBelow(destX, pl.y + 45f) + 68f);
        }
        rt.lastTeleportMs = now;
        BossPacketBroadcaster.broadcastBossTeleport(z, rt, destX, destY, destFlying, now);
    }

    static void groundWhitePkBossLocked(GameWorld.ZoneInstance z, BossRuntime rt, long now) {
        DataMain.MapDef md = DataMain.MAPS.get(rt.actor.mapId);
        float gY = md != null ? (md.findSurfaceBelow(rt.actor.x, rt.actor.y + 85f) + 68f) : rt.actor.y;
        if (rt.roamActive || rt.actor.isFlying || Math.abs(rt.actor.y - gY) > 6f) {
            rt.roamActive = false;
            BossPacketBroadcaster.broadcastBossMove(z, rt, rt.actor.x, gY, false, false, now);
        }
    }

    static void stopInPlaceAndScheduleMapRoamLocked(
        GameWorld.ZoneInstance z, BossRuntime rt, DataMain.MapDef md, long now
    ) {
        rt.targetPlayerId = 0;
        rt.roamActive = false;
        rt.roamDestX = -1f;
        rt.nextRoamAtMs = now + ThreadLocalRandom.current().nextLong(
            BossRuntime.BOSS_ROAM_MIN_WAIT_MS, BossRuntime.BOSS_ROAM_MAX_WAIT_MS + 1L
        );
        float surfaceY = md.findSurfaceBelow(rt.actor.x, rt.actor.y + 85f) + 68f;
        if (rt.actor.isFlying || Math.abs(rt.actor.y - surfaceY) > 6f) {
            BossPacketBroadcaster.broadcastBossMove(z, rt, rt.actor.x, surfaceY, false, false, now);
        }
    }

    static void tickMapRoamLocked(GameWorld.ZoneInstance z, BossRuntime rt, DataMain.MapDef md, long now) {
        PlayerAccount a = rt.actor;
        if (a.pkType == 0) { rt.roamActive = false; return; }
        if (!rt.roamActive) {
            if (rt.nextRoamAtMs <= 0L) {
                rt.nextRoamAtMs = now + ThreadLocalRandom.current().nextLong(
                    BossRuntime.BOSS_ROAM_MIN_WAIT_MS, BossRuntime.BOSS_ROAM_MAX_WAIT_MS + 1L
                );
            }
            if (now < rt.nextRoamAtMs) return;
            float minX = 180f;
            float maxX = Math.max(minX + 100f, md.pixelW - 180f);
            float minTravel = Math.min(340f, (maxX - minX) * 0.30f);
            float chosenX = a.x;
            for (int attempt = 0; attempt < 8; attempt++) {
                float cand = minX + ThreadLocalRandom.current().nextFloat() * (maxX - minX);
                chosenX = cand;
                if (Math.abs(cand - a.x) >= minTravel) break;
            }
            rt.roamDestX = clampX(md, chosenX);
            rt.homeX = rt.roamDestX;
            rt.roamFlyMode = !rt.isDungeonBoss && ThreadLocalRandom.current().nextBoolean();
            rt.roamFlyAltitude = ThreadLocalRandom.current().nextInt(95, 175);
            rt.roamActive = true;
            rt.roamDeadlineMs = now + 9_500L;
        }

        if (now - rt.lastMovePacketMs < 95L) return;

        float dx = rt.roamDestX - a.x;
        if (Math.abs(dx) <= 38f || now >= rt.roamDeadlineMs) {
            float finalX = clampX(md, Math.abs(dx) <= 38f ? rt.roamDestX : a.x);
            float groundY = md.findSurfaceBelow(finalX, a.y + 95f) + 68f;
            rt.homeX = finalX;
            rt.homeY = groundY;
            rt.roamActive = false;
            rt.nextRoamAtMs = now + ThreadLocalRandom.current().nextLong(
                BossRuntime.BOSS_ROAM_MIN_WAIT_MS, BossRuntime.BOSS_ROAM_MAX_WAIT_MS + 1L
            );
            BossPacketBroadcaster.broadcastBossMove(z, rt, finalX, groundY, false, false, now);
            return;
        }

        float step = rt.roamFlyMode ? 38f : 34f;
        float stepX = clampX(md, a.x + Math.signum(dx) * Math.min(Math.abs(dx), step));
        if (rt.roamFlyMode) {
            float baseGround = BossRuntime.charGroundY(md, stepX);
            float cruiseY = Math.min(md.pixelH - 110f, baseGround + rt.roamFlyAltitude);
            float dy = cruiseY - a.y;
            float stepY = Math.abs(dy) <= 36f ? cruiseY : (a.y + Math.signum(dy) * 34f);
            BossPacketBroadcaster.broadcastBossMove(z, rt, stepX, stepY, true, false, now);
        } else {
            float surfaceY = md.findSurfaceBelow(stepX, a.y + 110f) + 68f;
            boolean hop = (surfaceY > a.y + 24f) || (ThreadLocalRandom.current().nextInt(100) < 12);
            if (hop && !a.isFlying) {
                z.broadcast(47, out -> { out.writeInt(a.playerId); out.writeByte(0); });
            }
            BossPacketBroadcaster.broadcastBossMove(z, rt, stepX, surfaceY, false, false, now);
        }
    }

    static void goToPlayerNroLocked(
        GameWorld.ZoneInstance z, BossRuntime rt, DataMain.MapDef md, PlayerAccount pl, boolean keepBeamSpacing, long now
    ) {
        PlayerAccount a = rt.actor;
        float desiredGap = keepBeamSpacing ? 340f : 85f;
        float targetX = clampX(md, (a.x <= pl.x) ? (pl.x - desiredGap) : (pl.x + desiredGap));

        float plFloorY = md.findSurfaceBelow(pl.x, pl.y + 42f) + 68f;
        boolean plInAir = pl.isFlying || pl.y > (plFloorY + 75f);
        boolean solidWallBetween = md.hasSolidObstacleBetween(a.x, a.y, targetX, pl.y);
        boolean navigateByAir = plInAir || solidWallBetween || Math.abs(pl.y - a.y) > 58f;

        float maxStepX = navigateByAir ? 38f : 34f;
        float dx = targetX - a.x;
        float stepX = clampX(md, Math.abs(dx) <= maxStepX ? targetX : (a.x + Math.signum(dx) * maxStepX));

        float destY;
        boolean outFlying;
        if (navigateByAir) {
            float maxFlightY = Math.min(md.pixelH - 120f, Math.max(a.y, pl.y) + 140f);
            float goalY = pl.y;
            if (solidWallBetween && Math.abs(dx) > 48f) {
                float lookX = clampX(md, a.x + Math.signum(dx) * Math.min(Math.abs(dx), 150f));
                float clearTop = BossSkillTierConfig.findSolidObstacleClearTop(md, a.x, lookX, a.y, pl.y);
                if (clearTop > 0f) {
                    goalY = Math.min(maxFlightY, Math.max(goalY, clearTop));
                    if (a.y < clearTop - 52f && md.hasSolidObstacleBetween(a.x, a.y, stepX, a.y)) stepX = a.x;
                }
            }
            float dy = goalY - a.y;
            destY = Math.abs(dy) <= 40f ? goalY : (a.y + Math.signum(dy) * 40f);
            float supportSurf = md.findSurfaceBelow(stepX, Math.max(destY, pl.y) + 42f) + 68f;
            boolean hasSupport = BossSkillTierConfig.hasGroundBoundAt(md, stepX)
                && (Math.abs(supportSurf - destY) <= 40f || Math.abs(BossRuntime.charGroundY(md, stepX) - destY) <= 40f);
            if (!plInAir && Math.abs(dx) <= 48f && Math.abs(destY - pl.y) <= 22f && hasSupport) {
                destY = supportSurf;
                outFlying = false;
            } else {
                if (destY < supportSurf && supportSurf <= pl.y + 20f) destY = supportSurf;
                destY = Math.max(70f, Math.min(maxFlightY, destY));
                outFlying = true;
            }
        } else {
            float nextSurf = md.findSurfaceBelow(stepX, Math.max(a.y, pl.y) + 55f) + 68f;
            if (nextSurf < Math.min(a.y, pl.y) - 45f) {
                destY = Math.max(a.y, pl.y);
                outFlying = true;
            } else {
                destY = nextSurf;
                if (destY > a.y + 28f && !a.isFlying) {
                    z.broadcast(47, out -> { out.writeInt(a.playerId); out.writeByte(0); });
                }
                outFlying = false;
            }
        }
        BossPacketBroadcaster.broadcastBossMove(z, rt, stepX, destY, outFlying, false, now);
    }

    static PlayerAccount getPlayerAttackLocked(GameWorld.ZoneInstance z, BossRuntime rt, long now) {
        if (rt.isArenaBoss) return MartialArtsArenaManager.pickArenaTargetLocked(z, rt, now);
        if (rt.isPrivateDuel()) return PrivateDuelBossManager.pickDuelTargetLocked(z, rt, now);
        if (rt.targetPlayerId != 0 && rt.countChangePlayerAttack < rt.targetCountChangePlayerAttack) {
            PlayerAccount cur = findCombatantInZone(z, rt.targetPlayerId);
            if (cur != null && cur.hp > 0L && Math.hypot(cur.x - rt.actor.x, cur.y - rt.actor.y) <= BossRuntime.BOSS_AGGRO_LEASH_DIST) {
                return cur;
            }
            rt.targetPlayerId = 0;
        }
        List<PlayerAccount> candidates = new ArrayList<>();
        for (PlayerAccount c : collectLivingCombatantsInZone(z)) {
            if (Math.hypot(c.x - rt.actor.x, c.y - rt.actor.y) <= BossRuntime.BOSS_DETECT_RANGE) {
                candidates.add(c);
            }
        }
        if (candidates.isEmpty()) {
            if (rt.targetPlayerId != 0) {
                DataMain.MapDef md = DataMain.MAPS.get(rt.actor.mapId);
                if (md != null) stopInPlaceAndScheduleMapRoamLocked(z, rt, md, now);
                else rt.targetPlayerId = 0;
            }
            return null;
        }
        PlayerAccount picked = candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));
        rt.targetPlayerId = picked.playerId;
        rt.countChangePlayerAttack = 0;
        rt.targetCountChangePlayerAttack = ThreadLocalRandom.current().nextInt(12, 22);
        return picked;
    }

    static List<PlayerAccount> collectCombatantsForBoss(GameWorld.ZoneInstance z, BossRuntime rt) {
        if (rt == null || !rt.isPrivateDuel()) return collectLivingCombatantsInZone(z);
        List<PlayerAccount> list = new ArrayList<>(1);
        if (z != null) {
            for (PlayerAccount p : z.players) {
                if (p != null && p.playerId == rt.duelOwnerPlayerId && p.conn != null && p.conn.isConnected() && p.hp > 0L) {
                    list.add(p);
                    break;
                }
            }
        }
        return list;
    }

    static List<PlayerAccount> collectLivingCombatantsInZone(GameWorld.ZoneInstance z) {
        List<PlayerAccount> list = new ArrayList<>();
        if (z == null) return list;
        for (PlayerAccount p : z.players) {
            if (p == null || p.conn == null || !p.conn.isConnected()) continue;
            if (p.hp > 0L) list.add(p);
            if (FeatureFlags.ENABLE_PETS) {
                PlayerAccount petComb = PetManager.buildLivePetCombatant(p);
                if (petComb != null && petComb.hp > 0L) list.add(petComb);
            }
        }
        return list;
    }

    static PlayerAccount findCombatantInZone(GameWorld.ZoneInstance z, int actorId) {
        if (z == null || actorId == 0) return null;
        if (actorId > 0) {
            for (PlayerAccount p : z.players) {
                if (p.playerId == actorId && p.conn != null && p.conn.isConnected() && p.hp > 0L) return p;
            }
            return null;
        }
        if (!FeatureFlags.ENABLE_PETS) return null;
        int masterId = Math.abs(actorId);
        for (PlayerAccount p : z.players) {
            if (p.playerId == masterId && p.conn != null && p.conn.isConnected()) return PetManager.buildLivePetCombatant(p);
        }
        return null;
    }

    static PlayerAccount pickNearestLivingPlayer(GameWorld.ZoneInstance z, float x, float y, float maxRadius) {
        PlayerAccount best = null;
        double bestDist = maxRadius;
        for (PlayerAccount c : collectLivingCombatantsInZone(z)) {
            double d = Math.hypot(c.x - x, c.y - y);
            if (d <= bestDist) {
                bestDist = d;
                best = c;
            }
        }
        return best;
    }

    static void engageActiveCombatLocked(GameWorld.ZoneInstance z, BossRuntime rt, int targetPid, long now) {
        rt.state = BossRuntime.STATE_ACTIVE;
        rt.targetPlayerId = targetPid;
        rt.lastCombatActivityMs = now;
        rt.lastTimeAttackMs = 0L;
        rt.nextSpecialSkillAtMs = 0L;
        rt.lastTeleportMs = now - BossRuntime.BOSS_TELEPORT_CD_MS;
        rt.nextMidTalkMs = now + ThreadLocalRandom.current().nextLong(9_000L, 16_000L);
        if (rt.spec.drainHpPct > 0) {
            long minD = Math.max(2L, rt.spec.drainMinSec) * 1000L;
            long maxD = Math.max(minD, rt.spec.drainMaxSec * 1000L);
            rt.nextDrainAtMs = now + (minD == maxD ? minD : ThreadLocalRandom.current().nextLong(minD, maxD + 1L));
        }

        List<BossRuntime.BossSkillSlot> nonBasics = new ArrayList<>();
        for (BossRuntime.BossSkillSlot s : rt.skillsAttack) {
            s.useCount = 0;
            if (s.skillId == BossRuntime.BOSS_MELEE_SKILL_ID || s.skillId == 1) {
                s.lastUseMs = 0L;
                s.nextReadyAtMs = 0L;
            } else {
                nonBasics.add(s);
            }
        }
        Collections.shuffle(nonBasics, ThreadLocalRandom.current());
        for (int i = 0; i < nonBasics.size(); i++) {
            BossRuntime.BossSkillSlot s = nonBasics.get(i);
            if (s.skillId == 21 || s.skillId == 48 || s.skillId == 49) {
                DataMain.BossSkillConfig cfg = DataMain.getBossSkillConfig(s.skillId);
                long baseCap = (cfg != null) ? Math.round((cfg.useRandomCd ? cfg.minCdSec : cfg.cdSec) * 1000.0) : 30_000L;
                long minInit = Math.min(Math.max(1500L, baseCap), 10_000L);
                long maxInit = Math.min(Math.max(minInit, baseCap), 24_000L);
                s.nextReadyAtMs = now + (minInit >= maxInit ? minInit : ThreadLocalRandom.current().nextLong(minInit, maxInit + 1L));
            } else {
                s.nextReadyAtMs = now + 800L + i * 1_100L;
            }
        }
        BossPacketBroadcaster.setBossPkType(z, rt, (byte) 3);
    }

    static BossRuntime.BossSkillSlot findReadyMeleeSkill(BossRuntime rt, long now) {
        for (BossRuntime.BossSkillSlot s : rt.skillsAttack) {
            if ((s.skillId == BossRuntime.BOSS_MELEE_SKILL_ID || s.skillId == 1) && s.isReady(now)) return s;
        }
        return null;
    }

    static BossRuntime.BossSkillSlot pickReadyAttackSkill(
        BossRuntime rt, PlayerAccount victim, double hpRatio, long now
    ) {
        if (rt.skillsAttack.isEmpty()) return null;
        boolean allowSpecial = (now >= rt.nextSpecialSkillAtMs);
        BossRuntime.BossSkillSlot bestSpecial = null;
        BossRuntime.BossSkillSlot basicMelee = null;
        for (BossRuntime.BossSkillSlot s : rt.skillsAttack) {
            if (!s.isReady(now)) continue;
            if (s.skillId == BossRuntime.BOSS_MELEE_SKILL_ID || s.skillId == 1) { basicMelee = s; continue; }
            if (!allowSpecial) continue;
            if (s.skillId == 21 && hpRatio >= 0.92) continue;
            if (s.skillId == 6 && now < rt.kaiokenUntilMs) continue;
            if (s.skillId == 48 && now < rt.shieldUntilMs) continue;
            if (s.skillId == 49 && victim != null && (now < victim.blindUntilMs || now < victim.shieldUntilMs)) continue;
            if (bestSpecial == null || s.useCount < bestSpecial.useCount
                || (s.useCount == bestSpecial.useCount && s.cooldownMs > bestSpecial.cooldownMs)) {
                bestSpecial = s;
            }
        }
        return bestSpecial != null ? bestSpecial : basicMelee;
    }
}
