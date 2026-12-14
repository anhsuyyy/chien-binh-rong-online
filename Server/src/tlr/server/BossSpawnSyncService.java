package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Boss lifecycle initialization, spawn/squad/zone sync, spatial queries, and wire broadcasts.
 * Hard invariants: cmd=82 5th boolean (isSensor) is ALWAYS false; ssjLevel is ALWAYS 0.
 */
final class BossSpawnSyncService {
    static final Map<Integer, BossAiManager.BossRuntime> RUNTIMES_BY_PLAYER_ID = new ConcurrentHashMap<>();

    private BossSpawnSyncService() {}

    static void initBosses() {
        synchronized (BossAiManager.BOSS_LOCK) {
            for (BossAiManager.BossRuntime old : RUNTIMES_BY_PLAYER_ID.values()) {
                if (old.actor.hp > 0) {
                    GameWorld.ZoneInstance oz = GameWorld.getZone(old.actor.mapId, old.actor.zoneId);
                    BossPacketBroadcaster.broadcastBossExitMap(oz, old.actor.playerId, (byte) 0);
                }
            }
            RUNTIMES_BY_PLAYER_ID.clear();
            GameWorld.ACTIVE_WORLD_BOSSES.clear();
            if (!FeatureFlags.ENABLE_WORLD_BOSSES) return;

            long now = System.currentTimeMillis();
            List<BossAiManager.BossRuntime> ordered = new ArrayList<>();
            for (WorldConfig.WorldBossSpec bs : WorldConfig.WORLD_BOSSES) {
                if (!BossRuntime.isWorldBossSpecEnabled(bs)) continue;
                DataMain.MapDef md = DataMain.MAPS.get(bs.mapId);
                if (md == null) continue;

                PlayerAccount actor = BossRuntime.createBossPlayerAccount(bs);
                GameWorld.LiveMob meta = new GameWorld.LiveMob();
                meta.mobId = actor.playerId;
                meta.templateId = bs.mobTemplateId;
                meta.variantId = 0;
                meta.level = bs.level;
                meta.baseMaxHp = bs.maxHp;
                meta.maxHp = bs.maxHp;
                meta.hp = 0L;
                meta.isWorldBoss = true;
                meta.worldBossId = bs.id;
                meta.bossDisplayName = bs.displayName;
                meta.bossMapId = bs.mapId;
                meta.bossRespawnMinutes = bs.respawnMinutes;
                meta.bossSpecialDrops = bs.specialDropItems;
                meta.bossSpecialDropRates = bs.specialDropRates;

                BossAiManager.BossRuntime rt = new BossAiManager.BossRuntime(bs, actor, meta);
                RUNTIMES_BY_PLAYER_ID.put(actor.playerId, rt);
                GameWorld.ACTIVE_WORLD_BOSSES.add(meta);
                ordered.add(rt);
            }

            Set<String> spawnedSquads = new HashSet<>();
            for (BossAiManager.BossRuntime rt : ordered) {
                if (rt.spec.squadKey != null) {
                    if (spawnedSquads.add(rt.spec.squadKey)) {
                        spawnSquadIntoWorldLocked(rt.spec.squadKey, now, false);
                    }
                } else {
                    spawnBossIntoWorldLocked(rt, now, false);
                }
            }
        }
    }

    static BossAiManager.BossRuntime getBossByPlayerId(int bossPlayerId) {
        return RUNTIMES_BY_PLAYER_ID.get(bossPlayerId);
    }

    static BossAiManager.BossRuntime getRuntimeByWorldBossId(int worldBossId) {
        return RUNTIMES_BY_PLAYER_ID.get(BossRuntime.BOSS_PLAYER_ID_BASE + worldBossId);
    }

    static void forceSpawnNow(BossRuntime rt) {
        if (rt == null) return;
        if (!rt.isDungeonBoss && !BossRuntime.isWorldBossSpecEnabled(rt.spec)) return;
        synchronized (BossAiManager.BOSS_LOCK) {
            long now = System.currentTimeMillis();
            if (rt.spec.squadKey != null) {
                spawnSquadIntoWorldLocked(rt.spec.squadKey, now, true);
            } else {
                spawnBossIntoWorldLocked(rt, now, true);
            }
        }
    }

    static boolean isBossPresentInZone(BossRuntime rt, GameWorld.ZoneInstance z) {
        if (rt == null || z == null) return false;
        if (rt.actor.mapId != z.mapId || rt.actor.zoneId != z.zoneId) return false;
        return rt.state == BossRuntime.STATE_SQUAD_STANDBY
            || rt.state == BossRuntime.STATE_JOIN_ARRIVE
            || rt.state == BossRuntime.STATE_TALK_BEFORE
            || rt.state == BossRuntime.STATE_ACTIVE
            || rt.state == BossRuntime.STATE_TRANSFORMING
            || rt.state == BossRuntime.STATE_DYING
            || rt.state == BossRuntime.STATE_CELL_WAIT_JR
            || rt.state == BossRuntime.STATE_PHASE_TALK;
    }

    static boolean isBossAttackableInZone(BossRuntime rt, GameWorld.ZoneInstance z) {
        return isBossPresentInZone(rt, z) && rt.actor.hp > 0L && rt.actor.pkType == 3 && rt.state == BossRuntime.STATE_ACTIVE;
    }

    static BossAiManager.BossRuntime findAttackableBossInZone(GameWorld.ZoneInstance z, int targetPlayerId) {
        BossAiManager.BossRuntime rt = RUNTIMES_BY_PLAYER_ID.get(targetPlayerId);
        return isBossAttackableInZone(rt, z) ? rt : null;
    }

    static boolean hasAnyBossInZone(int mapId, int zoneId) {
        for (BossAiManager.BossRuntime rt : RUNTIMES_BY_PLAYER_ID.values()) {
            if (rt.actor.mapId == mapId && rt.actor.zoneId == zoneId
                && rt.actor.hp > 0L && rt.state != BossRuntime.STATE_REST && rt.state != BossRuntime.STATE_DYING) {
                return true;
            }
        }
        return false;
    }

    static BossAiManager.BossRuntime findNearestAttackableBossInZone(
        GameWorld.ZoneInstance z, float px, float py, float maxRx, float maxRy
    ) {
        return findNearestAttackableBossInZone(z, px, py, maxRx, maxRy, 0);
    }

    static BossAiManager.BossRuntime findNearestAttackableBossInZone(
        GameWorld.ZoneInstance z, float px, float py, float maxRx, float maxRy, int attackerPlayerId
    ) {
        BossAiManager.BossRuntime best = null;
        double bestDist = Double.MAX_VALUE;
        for (BossAiManager.BossRuntime rt : RUNTIMES_BY_PLAYER_ID.values()) {
            if (!isBossAttackableInZone(rt, z)) continue;
            if (attackerPlayerId != 0 && rt.isPrivateDuel() && (attackerPlayerId < 0 || rt.duelOwnerPlayerId != attackerPlayerId)) continue;
            if (Math.abs(rt.actor.x - px) > maxRx || Math.abs(rt.actor.y - py) > maxRy) continue;
            double d = Math.hypot(rt.actor.x - px, rt.actor.y - py);
            if (d < bestDist) {
                bestDist = d;
                best = rt;
            }
        }
        return best;
    }

    static List<BossAiManager.BossRuntime> findAttackableBossesNear(
        GameWorld.ZoneInstance z, float cx, float cy, float radius
    ) {
        return findAttackableBossesNear(z, cx, cy, radius, 0);
    }

    static List<BossAiManager.BossRuntime> findAttackableBossesNear(
        GameWorld.ZoneInstance z, float cx, float cy, float radius, int attackerPlayerId
    ) {
        List<BossAiManager.BossRuntime> list = new ArrayList<>();
        for (BossAiManager.BossRuntime rt : RUNTIMES_BY_PLAYER_ID.values()) {
            if (attackerPlayerId != 0 && rt.isPrivateDuel() && (attackerPlayerId < 0 || rt.duelOwnerPlayerId != attackerPlayerId)) continue;
            if (isBossAttackableInZone(rt, z) && Math.hypot(rt.actor.x - cx, rt.actor.y - cy) <= radius) {
                list.add(rt);
            }
        }
        return list;
    }

    static List<BossAiManager.BossRuntime> getSquadMembers(String squadKey) {
        List<BossAiManager.BossRuntime> list = new ArrayList<>();
        if (squadKey == null) return list;
        for (BossAiManager.BossRuntime rt : RUNTIMES_BY_PLAYER_ID.values()) {
            if (squadKey.equals(rt.spec.squadKey)) list.add(rt);
        }
        list.sort(Comparator.comparingInt(a -> a.spec.squadOrder));
        return list;
    }

    static void spawnSquadIntoWorld(String squadKey, long now, boolean announceWorld) {
        synchronized (BossAiManager.BOSS_LOCK) {
            spawnSquadIntoWorldLocked(squadKey, now, announceWorld);
        }
    }

    static void spawnSquadIntoWorldLocked(String squadKey, long now, boolean announceWorld) {
        List<BossAiManager.BossRuntime> members = getSquadMembers(squadKey);
        if (members.isEmpty()) return;
        BossRuntime leader = members.get(0);
        byte sharedZone = (byte) ThreadLocalRandom.current().nextInt(GameWorld.ZONES_PER_MAP);

        int chosenMapId = leader.spec.mapId;
        float baseSquadX = leader.spec.x;
        if (!leader.spec.spawnLocations.isEmpty()) {
            WorldConfig.SpawnLocation loc = leader.spec.spawnLocations.get(
                ThreadLocalRandom.current().nextInt(leader.spec.spawnLocations.size())
            );
            chosenMapId = loc.mapId;
            baseSquadX = loc.x;
        }
        DataMain.MapDef md = DataMain.MAPS.get(chosenMapId);
        baseSquadX = BossSkillTierConfig.pickRandomGroundSpawnX(md, chosenMapId, baseSquadX);
        float stepDir = (md != null && baseSquadX + Math.max(0, members.size() - 1) * 110f > md.pixelW - 220f) ? -110f : 110f;

        for (BossRuntime member : members) {
            float rawMemberX = baseSquadX + member.spec.squadOrder * stepDir;
            float memberX = BossSkillTierConfig.resolveSafeGroundXNear(md, chosenMapId, rawMemberX, baseSquadX);
            spawnBossIntoWorldAtLocked(member, chosenMapId, memberX, sharedZone, now, false, member.spec.squadOrder > 0);
        }
        if (announceWorld && md != null) {
            TlrServerMain.broadcastWorldNotice("Tiểu đội Boss (" + leader.actor.name + " và đồng đội) vừa xuất hiện tại " + md.name + "!");
        }
    }

    static void spawnBossIntoWorld(BossRuntime rt, long now, boolean announceWorld) {
        if (rt == null) return;
        synchronized (BossAiManager.BOSS_LOCK) {
            spawnBossIntoWorldLocked(rt, now, announceWorld);
        }
    }

    static void spawnBossIntoWorldLocked(BossRuntime rt, long now, boolean announceWorld) {
        byte chosenZone = (byte) ThreadLocalRandom.current().nextInt(GameWorld.ZONES_PER_MAP);
        int chosenMapId = rt.spec.mapId;
        float chosenX = rt.spec.x;
        if (!rt.spec.spawnLocations.isEmpty()) {
            WorldConfig.SpawnLocation loc = rt.spec.spawnLocations.get(
                ThreadLocalRandom.current().nextInt(rt.spec.spawnLocations.size())
            );
            chosenMapId = loc.mapId;
            chosenX = loc.x;
        }
        DataMain.MapDef md = DataMain.MAPS.get(chosenMapId);
        chosenX = BossSkillTierConfig.pickRandomGroundSpawnX(md, chosenMapId, chosenX);
        spawnBossIntoWorldAtLocked(rt, chosenMapId, chosenX, chosenZone, now, announceWorld, false);
    }

    static void spawnBossIntoWorldAtLocked(
        BossRuntime rt, int targetMapId, float targetX, byte chosenZone, long now, boolean announceWorld, boolean squadStandby
    ) {
        DataMain.MapDef md = DataMain.MAPS.get(targetMapId);
        if (md == null) return;

        rt.spawnGen++;
        BossPhaseDeathManager.clearCellJrMinionsForParentLocked(rt.actor.playerId);

        GameWorld.ZoneInstance prevZ = GameWorld.getZone(rt.actor.mapId, rt.actor.zoneId);
        BossPacketBroadcaster.broadcastBossExitMap(prevZ, rt.actor.playerId, (byte) 0);

        float sx = Math.max(180f, Math.min(md.pixelW - 180f, targetX));
        float groundY = BossRuntime.charGroundY(md, sx);

        rt.currentPhaseIdx = 0;
        rt.buildCharacterSkills(rt.spec.allowedSkills);
        rt.evolvedPhase2 = false;
        rt.checkedCellJr50Pct = false;
        rt.berserkActive = false;
        rt.nextDrainAtMs = 0L;
        rt.nextIdleRegenAtMs = 0L;
        rt.damageContributorIds.clear();
        WorldConfig.BossPhaseSpec p0 = rt.phases.isEmpty()
            ? new WorldConfig.BossPhaseSpec(rt.spec.displayName, rt.spec.charDataId, rt.spec.avatarIconId, rt.spec.mobTemplateId, rt.spec.dame, rt.spec.maxHp, rt.spec.specialDropItems)
            : rt.phases.get(0);

        rt.currentDame = Math.max(100L, p0.dame);
        rt.brolyHitCount = 0;
        rt.brolyNextResetHits = ThreadLocalRandom.current().nextInt(10, 16);

        PlayerAccount a = rt.actor;
        a.name = p0.displayName;
        a.bossCharDataId = p0.charDataId;
        a.bossAvatarIconId = p0.avatarIconId;
        a.mapId = targetMapId;
        a.zoneId = chosenZone;
        a.x = sx;
        a.y = groundY;
        a.maxHp = p0.maxHp;
        a.hp = p0.maxHp;
        a.maxMp = 1_000_000L;
        a.mp = 1_000_000L;
        a.attack = rt.currentDame;
        a.defense = Math.max(0L, p0.armor);
        a.isFlying = false;
        a.ssjLevel = 0;
        a.pkType = 0;
        a.blindUntilMs = 0L;
        a.bindUntilMs = 0L;
        a.sleepUntilMs = 0L;
        a.socolaUntilMs = 0L;
        a.socolaBonusPct = 0;
        a.skillLockUntilMs = 0L;

        rt.homeX = sx;
        rt.homeY = groundY;
        rt.mob.templateId = p0.mobTemplateId;
        rt.mob.bossSpecialDrops = p0.dropItems;
        rt.mob.bossSpecialDropRates = p0.dropRates;
        rt.mob.respawnAtMs = 0L;
        BossRuntime.syncMetadataMirror(rt);

        rt.targetPlayerId = 0;
        rt.countChangePlayerAttack = 0;
        rt.targetCountChangePlayerAttack = ThreadLocalRandom.current().nextInt(12, 22);
        rt.lastCombatActivityMs = now;
        rt.lastTimeAttackMs = now;
        rt.nextSpecialSkillAtMs = 0L;
        rt.castLockUntilMs = 0L;
        rt.roamActive = false;
        rt.roamFlyMode = false;
        rt.roamDestX = -1f;
        rt.nextRoamAtMs = now + ThreadLocalRandom.current().nextLong(BossRuntime.BOSS_ROAM_MIN_WAIT_MS, BossRuntime.BOSS_ROAM_MAX_WAIT_MS + 1L);
        rt.talkStep = 0;
        rt.kaiokenUntilMs = 0L;
        rt.shieldUntilMs = 0L;
        rt.regenUntilMs = 0L;
        rt.mafubaUntilMs = 0L;
        rt.mafubaCasterId = -1;
        rt.mafubaTrueDmgPerSec = 0L;
        rt.nextMafubaTickMs = 0L;
        rt.berserkActive = false;
        rt.transformTriggerAttacker = null;
        rt.finalKiller = null;
        rt.lastPlayerDamageAtMs = now;
        for (BossRuntime.BossSkillSlot s : rt.skillsAttack) {
            s.lastUseMs = 0L;
            s.nextReadyAtMs = 0L;
            s.useCount = 0;
        }

        GameWorld.ZoneInstance z = GameWorld.getZone(a.mapId, chosenZone);
        if (squadStandby) {
            rt.state = BossRuntime.STATE_SQUAD_STANDBY;
            rt.stateUntilMs = 0L;
            BossPacketBroadcaster.broadcastBossSpawn(z, rt, true);
        } else if (!z.players.isEmpty()) {
            rt.state = BossRuntime.STATE_JOIN_ARRIVE;
            rt.stateUntilMs = now + 950L;
            BossPacketBroadcaster.broadcastBossSpawn(z, rt, true);
        } else {
            rt.state = BossRuntime.STATE_TALK_BEFORE;
            rt.talkStep = 0;
            rt.stateUntilMs = 0L;
        }

        if (announceWorld && !rt.isDungeonBoss && !rt.isCellJrMinion && rt.spec.squadKey == null) {
            TlrServerMain.broadcastWorldNotice("BOSS " + a.name + " vừa xuất hiện tại " + md.name + "!");
        }
    }

    static void syncBossesOnJoinZone(Connection conn, GameWorld.ZoneInstance z) {
        if (conn == null || z == null) return;
        synchronized (BossAiManager.BOSS_LOCK) {
            long now = System.currentTimeMillis();
            for (BossRuntime rt : RUNTIMES_BY_PLAYER_ID.values()) {
                if (!isBossPresentInZone(rt, z) || rt.state == BossRuntime.STATE_DYING) continue;
                PacketWriter.send(conn, 25, out -> PacketWriter.writePlayerDataDivery(out, rt.actor, false, (byte) 0));
                PacketWriter.send(conn, 52, out -> {
                    out.writeByte(16);
                    out.writeInt(rt.actor.playerId);
                    out.writeLong(rt.actor.mp);
                    out.writeLong(rt.actor.maxMp);
                });
                if (now < rt.kaiokenUntilMs) {
                    int rem = (int) Math.max(500L, rt.kaiokenUntilMs - now);
                    PacketWriter.send(conn, 18, out -> {
                        out.writeInt(rt.actor.playerId);
                        out.writeByte(6);
                        out.writeByte(0);
                        out.writeInt(rem);
                    });
                }
                if (now < rt.shieldUntilMs) {
                    int sRem = (int) Math.max(500L, rt.shieldUntilMs - now);
                    PacketWriter.send(conn, 18, out -> {
                        out.writeInt(rt.actor.playerId);
                        out.writeByte(16);
                        out.writeByte(0);
                        out.writeInt(sRem);
                    });
                }
            }
        }
    }
}
