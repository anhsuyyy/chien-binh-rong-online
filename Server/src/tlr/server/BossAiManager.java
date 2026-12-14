package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.util.List;

/**
 * Public facade for TLR Character-Boss AI & Dungeon Bosses.
 * Delegates to focused <=400-line single-responsibility modules under a shared BOSS_LOCK monitor
 * while preserving 100% compatibility with all existing callers and smoke tests.
 */
public final class BossAiManager {

    static final Object BOSS_LOCK = new Object();

    public static final int BOSS_PLAYER_ID_BASE = BossRuntime.BOSS_PLAYER_ID_BASE;
    public static final int BOSS_DUNGEON_ID_BASE = BossRuntime.BOSS_DUNGEON_ID_BASE;
    public static final int BOSS_CELL_JR_ID_BASE = BossRuntime.BOSS_CELL_JR_ID_BASE;
    public static final String DEATH_POPUP_TEXT = BossRuntime.DEATH_POPUP_TEXT;

    public static final double BOSS_DETECT_RANGE = BossRuntime.BOSS_DETECT_RANGE;
    public static final double BOSS_AGGRO_LEASH_DIST = BossRuntime.BOSS_AGGRO_LEASH_DIST;
    public static final double BOSS_MELEE_RANGE_X = BossRuntime.BOSS_MELEE_RANGE_X;
    public static final double BOSS_MELEE_RANGE_Y = BossRuntime.BOSS_MELEE_RANGE_Y;
    public static final double BOSS_MELEE_RANGE = BossRuntime.BOSS_MELEE_RANGE;
    public static final int BOSS_MELEE_CADENCE_MS = BossRuntime.BOSS_MELEE_CADENCE_MS;
    public static final long BOSS_TELEPORT_CD_MS = BossRuntime.BOSS_TELEPORT_CD_MS;
    public static final long BOSS_SKILL_MIN_CD_MS = BossRuntime.BOSS_SKILL_MIN_CD_MS;
    public static final long BOSS_SKILL_MAX_CD_MS = BossRuntime.BOSS_SKILL_MAX_CD_MS;
    public static final long BOSS_ROAM_MIN_WAIT_MS = BossRuntime.BOSS_ROAM_MIN_WAIT_MS;
    public static final long BOSS_ROAM_MAX_WAIT_MS = BossRuntime.BOSS_ROAM_MAX_WAIT_MS;
    public static final long BOSS_TALK_BEFORE_TOTAL_MS = BossRuntime.BOSS_TALK_BEFORE_TOTAL_MS;
    public static final long BOSS_IDLE_RESET_MS = BossRuntime.BOSS_IDLE_RESET_MS;
    public static final int DEFAULT_BOSS_RESPAWN_MINUTES = BossRuntime.DEFAULT_BOSS_RESPAWN_MINUTES;

    public static final byte STATE_REST          = BossRuntime.STATE_REST;
    public static final byte STATE_SQUAD_STANDBY = BossRuntime.STATE_SQUAD_STANDBY;
    public static final byte STATE_JOIN_ARRIVE   = BossRuntime.STATE_JOIN_ARRIVE;
    public static final byte STATE_TALK_BEFORE   = BossRuntime.STATE_TALK_BEFORE;
    public static final byte STATE_ACTIVE        = BossRuntime.STATE_ACTIVE;
    public static final byte STATE_TRANSFORMING  = BossRuntime.STATE_TRANSFORMING;
    public static final byte STATE_DYING         = BossRuntime.STATE_DYING;
    public static final byte STATE_CELL_WAIT_JR  = BossRuntime.STATE_CELL_WAIT_JR;
    public static final byte STATE_PHASE_TALK    = BossRuntime.STATE_PHASE_TALK;

    public static final int BOSS_MELEE_SKILL_ID = BossRuntime.BOSS_MELEE_SKILL_ID;
    public static final int[] ALL_19_TLR_BOSS_SKILLS = BossRuntime.ALL_19_TLR_BOSS_SKILLS;

    /** Compatibility alias preserving BossAiManager.BossRuntime across all callers and smoke tests. */
    public static final class BossRuntime extends tlr.server.BossRuntime {
        public BossRuntime(WorldConfig.WorldBossSpec spec, PlayerAccount actor, GameWorld.LiveMob mob) {
            super(spec, actor, mob);
        }
    }

    private BossAiManager() {}

    public static boolean isBossExclusiveSkill(int sid) {
        return tlr.server.BossRuntime.isBossExclusiveSkill(sid);
    }

    public static boolean isBossImmuneCc(tlr.server.BossRuntime rt) {
        return tlr.server.BossRuntime.isBossImmuneCc(rt);
    }

    public static boolean isBossShieldActiveLocked(tlr.server.BossRuntime rt, long now) {
        synchronized (BOSS_LOCK) {
            return tlr.server.BossRuntime.isBossShieldActive(rt, now);
        }
    }

    public static void notifyCcImmuneBoss(GameWorld.ZoneInstance z, tlr.server.BossRuntime rt) {
        BossPacketBroadcaster.notifyCcImmuneBoss(z, rt);
    }

    public static boolean isBeamPlayerSkill(int sid) {
        return tlr.server.BossRuntime.isBeamPlayerSkill(sid);
    }

    public static void initBosses() {
        BossSpawnSyncService.initBosses();
    }

    public static BossRuntime getBossByPlayerId(int bossPlayerId) {
        return BossSpawnSyncService.getBossByPlayerId(bossPlayerId);
    }

    public static BossRuntime getRuntimeByWorldBossId(int worldBossId) {
        return BossSpawnSyncService.getRuntimeByWorldBossId(worldBossId);
    }

    public static void forceSpawnNow(tlr.server.BossRuntime rt) {
        BossSpawnSyncService.forceSpawnNow(rt);
    }

    public static boolean isBossPresentInZone(tlr.server.BossRuntime rt, GameWorld.ZoneInstance z) {
        return BossSpawnSyncService.isBossPresentInZone(rt, z);
    }

    public static boolean isBossAttackableInZone(tlr.server.BossRuntime rt, GameWorld.ZoneInstance z) {
        return BossSpawnSyncService.isBossAttackableInZone(rt, z);
    }

    public static BossRuntime findAttackableBossInZone(GameWorld.ZoneInstance z, int targetPlayerId) {
        return BossSpawnSyncService.findAttackableBossInZone(z, targetPlayerId);
    }

    public static boolean hasAnyBossInZone(int mapId, int zoneId) {
        return BossSpawnSyncService.hasAnyBossInZone(mapId, zoneId);
    }

    public static BossRuntime findNearestAttackableBossInZone(
        GameWorld.ZoneInstance z, float px, float py, float maxRx, float maxRy
    ) {
        return BossSpawnSyncService.findNearestAttackableBossInZone(z, px, py, maxRx, maxRy);
    }

    public static BossRuntime findNearestAttackableBossInZone(
        GameWorld.ZoneInstance z, float px, float py, float maxRx, float maxRy, int attackerPlayerId
    ) {
        return BossSpawnSyncService.findNearestAttackableBossInZone(z, px, py, maxRx, maxRy, attackerPlayerId);
    }

    public static List<BossRuntime> findAttackableBossesNear(
        GameWorld.ZoneInstance z, float cx, float cy, float radius
    ) {
        return BossSpawnSyncService.findAttackableBossesNear(z, cx, cy, radius);
    }

    public static List<BossRuntime> findAttackableBossesNear(
        GameWorld.ZoneInstance z, float cx, float cy, float radius, int attackerPlayerId
    ) {
        return BossSpawnSyncService.findAttackableBossesNear(z, cx, cy, radius, attackerPlayerId);
    }

    public static void spawnSquadIntoWorld(String squadKey, long now, boolean announceWorld) {
        BossSpawnSyncService.spawnSquadIntoWorld(squadKey, now, announceWorld);
    }

    public static void spawnBossIntoWorld(tlr.server.BossRuntime rt, long now, boolean announceWorld) {
        BossSpawnSyncService.spawnBossIntoWorld(rt, now, announceWorld);
    }

    public static void syncBossesOnJoinZone(Connection conn, GameWorld.ZoneInstance z) {
        BossSpawnSyncService.syncBossesOnJoinZone(conn, z);
    }

    public static void broadcastBossChat(GameWorld.ZoneInstance z, int bossPlayerId, String text) {
        BossPacketBroadcaster.broadcastBossChat(z, bossPlayerId, text);
    }

    public static void tickAllBosses(long now) {
        BossTickRoamAi.tickAllBosses(now);
    }

    public static long applyPlayerHitToBoss(
        GameWorld.ZoneInstance z, PlayerAccount attacker, tlr.server.BossRuntime rt,
        long rawPlayerDmg, boolean isPiercing, int impactDropDelayMs, long now
    ) {
        return applyPlayerHitToBoss(z, attacker, rt, rawPlayerDmg, isPiercing, impactDropDelayMs, now, -1, false);
    }

    public static long applyPlayerHitToBoss(
        GameWorld.ZoneInstance z, PlayerAccount attacker, tlr.server.BossRuntime rt,
        long rawPlayerDmg, boolean isPiercing, int impactDropDelayMs, long now,
        int skillId, boolean ignoreTargetDebuffs
    ) {
        int actorId = attacker != null ? attacker.playerId : 0;
        return applyPlayerHitToBoss(z, attacker, actorId, rt, rawPlayerDmg, isPiercing, impactDropDelayMs, now, skillId, ignoreTargetDebuffs);
    }

    public static long applyPlayerHitToBoss(
        GameWorld.ZoneInstance z, PlayerAccount attacker, int attackerActorId, tlr.server.BossRuntime rt,
        long rawPlayerDmg, boolean isPiercing, int impactDropDelayMs, long now,
        int skillId, boolean ignoreTargetDebuffs
    ) {
        return BossDamagePassiveHandler.applyPlayerHitToBoss(
            z, attacker, attackerActorId, rt, rawPlayerDmg, isPiercing, impactDropDelayMs, now, skillId, ignoreTargetDebuffs
        );
    }

    public static void clearDoanhTraiInstanceBosses(int instanceSlotId) {
        DoanhTraiBossSpawner.clearDoanhTraiInstanceBosses(instanceSlotId);
    }

    public static int countAliveDungeonBossesInZone(GameWorld.ZoneInstance z) {
        return DoanhTraiBossSpawner.countAliveDungeonBossesInZone(z);
    }

    public static void spawnDoanhTraiInstanceBosses(int instanceSlotId, long now) {
        DoanhTraiBossSpawner.spawnDoanhTraiInstanceBosses(instanceSlotId, 1.0f, now);
    }

    public static void spawnDoanhTraiInstanceBosses(int instanceSlotId, float powerScale, long now) {
        DoanhTraiBossSpawner.spawnDoanhTraiInstanceBosses(instanceSlotId, powerScale, now);
    }

    // Preserved reflection hooks for NroEightSkillsSmokeTest
    private static long[] computeBossHitDamage(
        BossRuntime rt, PlayerAccount victim, int skillDmgPercent, boolean ignoreDefense
    ) {
        return BossSkillExecutor.computeBossHitDamage(rt, victim, skillDmgPercent, ignoreDefense);
    }

    private static void applyCommittedDamageToPlayer(
        GameWorld.ZoneInstance z, BossRuntime rt, PlayerAccount victim,
        long dealt, int syncDelayMs, boolean shieldAbsorbed
    ) {
        BossSkillExecutor.applyCommittedDamageToPlayer(z, rt, victim, dealt, syncDelayMs, shieldAbsorbed);
    }
}
