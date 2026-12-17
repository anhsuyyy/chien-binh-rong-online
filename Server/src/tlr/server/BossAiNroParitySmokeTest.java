package tlr.server;

import com.esotericsoftware.kryonet.Connection;
import java.nio.file.*;
import java.util.*;

/** Smoke test khóa chuẩn hóa Boss AI NRO (<= 400 dòng). */
public final class BossAiNroParitySmokeTest {
    private static int checks = 0;
    private BossAiNroParitySmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("BOSS_AI_NRO_PARITY_FAIL: " + msg);
        checks++;
    }

    private static Connection onlineConn() {
        return new Connection() {
            @Override public boolean isConnected() { return true; }
            @Override public int sendTCP(Object obj) { return 1; }
        };
    }

    private static PlayerAccount mkPlayer(String name, int cls, int pid, int mapId, int zoneId, float x, float y, int lv) {
        PlayerAccount p = new PlayerAccount();
        p.username = "__boss_nro_" + pid + "__"; p.initCharacter(name, cls);
        p.playerId = pid; p.mapId = mapId; p.zoneId = zoneId; p.x = x; p.y = y; p.level = lv; p.conn = onlineConn();
        for (int sid : new int[]{1, 3, 9, 12, 15, 22, 33, 38, 39, 41, 42, 45, 47}) {
            DataMain.SkillTemplateDef st = DataMain.SKILLS.get(sid);
            if (st != null) p.skills.put(sid, st.maxLevel());
        }
        p.recalcStats(true);
        return p;
    }

    private static BossAiManager.BossRuntime findRt(int mapId, String namePart) {
        String needle = namePart.toLowerCase(Locale.ROOT);
        for (BossAiManager.BossRuntime rt : BossSpawnSyncService.RUNTIMES_BY_PLAYER_ID.values()) {
            if (!rt.isDungeonBoss && !rt.isCellJrMinion && !rt.isPrivateDuel() && rt.actor.mapId == mapId
                && rt.actor.name != null && rt.actor.name.toLowerCase(Locale.ROOT).contains(needle)) return rt;
        }
        return null;
    }

    private static BossAiManager.BossRuntime findBySpecName(String exactName, int minLv) {
        for (BossAiManager.BossRuntime rt : BossSpawnSyncService.RUNTIMES_BY_PLAYER_ID.values()) {
            if (rt.spec != null && exactName.equals(rt.spec.displayName) && rt.spec.level >= minLv) return rt;
        }
        return null;
    }

    private static int[] tier(BossAiManager.BossRuntime rt, int ph) {
        return BossSkillTierConfig.resolveAllowedSkills(rt != null ? rt.spec : null, ph, false, false, 0, false, null);
    }

    private static long hit(GameWorld.ZoneInstance z, PlayerAccount p, int aid, BossAiManager.BossRuntime rt, long dmg, boolean prc, long now, int sid) {
        return BossAiManager.applyPlayerHitToBoss(z, p, aid, rt, dmg, prc, 0, now, sid, false);
    }

    private static boolean has(int[] skills, int sid) {
        if (skills == null) return false;
        for (int s : skills) if (s == sid) return true;
        return false;
    }

    private static DataMain.BoundRect mkRect(float cx, float cy, float w, float h, boolean oneWay) {
        DataMain.BoundRect r = new DataMain.BoundRect();
        r.type = 0; r.oneWay = oneWay; r.cx = cx; r.cy = cy; r.w = w; r.h = h;
        return r;
    }

    private static Path resolveRepoRoot() {
        Path p = Paths.get(".").toAbsolutePath().normalize();
        if (Files.isDirectory(p.resolve("Server/src/tlr/server"))) return p;
        return (p.getParent() != null && Files.isDirectory(p.getParent().resolve("Server/src/tlr/server"))) ? p.getParent() : p;
    }

    public static int runAll() throws Exception { return runAll(resolveRepoRoot()); }

    public static int runAll(Path root) throws Exception {
        checks = 0;
        try {
            verifyZonesAndRandomGroundSpawn();
            verifySkillTiersAndGlobalSkillCd();
            verifyWhitePkNoRoamDungeonNoFlyAndNo15sEmptyReset();
            verifyTlrScaleTeleportGapAndMovementGuards();
            verifyNroBossPassivesAndCellJr();
            verifyShieldCcBlockAndSocolaIncap();
            verifyOverkillTnsmPhaseClearPetAndSquadRespawn();
            Path p = root.resolve("Server/src/tlr/server/BossAiNroParitySmokeTest.java");
            if (Files.exists(p)) check(Files.readAllLines(p).size() <= 400, "Vượt trần 400 dòng");
        } finally {
            BossAiManager.clearDoanhTraiInstanceBosses(4);
            for (GameWorld.ZoneInstance z : GameWorld.ZONES.values()) z.drops.clear();
            BossAiManager.initBosses();
        }
        return checks;
    }

    private static void verifyZonesAndRandomGroundSpawn() {
        check(GameWorld.ZONES_PER_MAP == 5, "ZONES_PER_MAP phải == 5");
        BossAiManager.initBosses();
        BossAiManager.BossRuntime nappa = findRt(15, "Nappa"); check(nappa != null, "Thiếu Nappa #15");
        long now = System.currentTimeMillis(); Set<Integer> zones = new HashSet<>();
        for (int i = 0; i < 30; i++) {
            BossAiManager.spawnBossIntoWorld(nappa, now, false);
            check(nappa.actor.zoneId >= 0 && nappa.actor.zoneId < 5, "Zone Boss phải trong 0..4");
            zones.add(nappa.actor.zoneId);
        }
        check(zones.size() >= 2, "Boss spawn ngẫu nhiên nhiều khu 0..4");
        DataMain.MapDef md4 = DataMain.MAPS.get(4), md34 = DataMain.MAPS.get(34); check(md4 != null && md34 != null, "Thiếu MapDef #4/#34");
        for (int i = 0; i < 10; i++) {
            float rx = BossSkillTierConfig.pickRandomGroundSpawnX(md4, 4, 2320f);
            check(BossSkillTierConfig.hasGroundBoundAt(md4, rx) && !BossSkillTierConfig.isNearAnyNpc(4, rx, 500f), "Spawn #4 né NPC >= 500px");
        }
        float x34 = BossSkillTierConfig.pickRandomGroundSpawnX(md34, 34, 1270f);
        check(Float.isFinite(x34) && x34 >= 180f && x34 <= Math.max(200f, md34.pixelW - 180f) && md34.findGroundY(x34) > 20f, "Fallback #34 sạch");
        DataMain.MapDef narrow = new DataMain.MapDef(); narrow.pixelW = 900; narrow.pixelH = 600; narrow.bounds.add(mkRect(450f, 80f, 15f, 40f, false));
        check(Math.abs(BossSkillTierConfig.pickRandomGroundSpawnX(narrow, 99999, 450f) - 450f) < 0.1f, "Fallback map hẹp sạch");
    }

    private static void verifySkillTiersAndGlobalSkillCd() {
        check(BossRuntime.ALL_19_TLR_BOSS_SKILLS.length == 19, "Đủ 19 chiêu Boss");
        BossAiManager.BossRuntime nappa = findRt(15, "Nappa"), kuku = findBySpecName("Kuku", 10), so4 = findBySpecName("Số 4 (Guldo)", 10),
            ginyu = findBySpecName("Đội Trưởng Ginyu", 10), pic = findRt(43, "Piccolo"), fide = findRt(71, "Fide"),
            apk19 = findRt(20, "APK 19"), apk20 = findRt(20, "APK 20"), pic21 = findRt(21, "Pic"), poc21 = findRt(21, "Poc"),
            kk21 = findRt(21, "King Kong"), cell47 = findRt(47, "Xên"), cell34 = findRt(34, "Xên Hoàn Thiện"),
            broly = findBySpecName("Broly Type A", 40), cooler = findRt(56, "Cooler"), superBu = findRt(75, "Super Bư");
        check(nappa != null && kuku != null && so4 != null && ginyu != null && pic != null && fide != null && apk19 != null && apk20 != null
            && pic21 != null && poc21 != null && kk21 != null && cell47 != null && cell34 != null && broly != null && cooler != null && superBu != null, "Đủ spec Boss");

        for (int[] t1 : new int[][]{ tier(nappa, 0), tier(kuku, 0), tier(so4, 0),
            BossSkillTierConfig.resolveAllowedSkills(null, 0, true, false, 0, false, null),
            BossSkillTierConfig.resolveAllowedSkills(null, 0, false, true, 1, false, null),
            BossSkillTierConfig.resolveAllowedSkills(null, 0, false, true, 2, false, null)
        }) check(Arrays.equals(t1, BossSkillTierConfig.TIER1_BASIC) && !has(t1, 48) && !has(t1, 49) && !has(t1, 21), "Tier1 không #48/#49/#21");

        for (int[] t2 : new int[][]{ tier(ginyu, 0), tier(pic, 0), tier(fide, 0), tier(fide, 1), tier(fide, 2),
            tier(apk19, 0), tier(apk20, 0), tier(pic21, 0), tier(poc21, 0), tier(kk21, 0)
        }) check(!has(t2, 48) && !has(t2, 49) && !has(t2, 21), "Tier2 không #48/#49/#21");
        check(has(tier(fide, 2), 19), "Fide P3 có #19");

        for (int[] tc : new int[][]{ tier(cell47, 0), tier(cell34, 0), BossSkillTierConfig.resolveAllowedSkills(cell34.spec, 0, false, false, 0, true, null)
        }) check(has(tc, 21) && !has(tc, 48) && !has(tc, 49), "Xên/Xên Con có #21, 0 #48/#49");
        for (int ph = 0; ph <= 1; ph++) { int[] tb = tier(broly, ph); check(has(tb, 6) && has(tb, 21) && !has(tb, 48) && !has(tb, 49), "Broly P" + (ph + 1) + " có #6/#21, 0 #48/#49"); }
        check(tier(cooler, 0).length == 19 && tier(superBu, 0).length == 19 && tier(null, 0).length == 19
            && BossSkillTierConfig.resolveAllowedSkills(null, 0, false, true, 7, false, null).length == 19, "Endgame/DT/V7 đủ 19 chiêu");

        long now = System.currentTimeMillis();
        PlayerAccount dummy = mkPlayer("CdTest", 1, 9301, 56, cooler.actor.zoneId, cooler.actor.x, cooler.actor.y, 65);
        synchronized (BossAiManager.BOSS_LOCK) {
            cooler.actor.hp = cooler.actor.maxHp / 2L;
            for (BossRuntime.BossSkillSlot s : cooler.skillsAttack) s.nextReadyAtMs = 0L;
            cooler.nextSpecialSkillAtMs = now + 2_000L;
            check(BossMovementAi.pickReadyAttackSkill(cooler, dummy, 0.5, now).skillId == BossRuntime.BOSS_MELEE_SKILL_ID, "Global CD khóa #36");
            check(BossMovementAi.pickReadyAttackSkill(cooler, dummy, 0.5, now + 2_500L).skillId != BossRuntime.BOSS_MELEE_SKILL_ID, "Hết Global CD ra special");
        }
    }

    private static void verifyWhitePkNoRoamDungeonNoFlyAndNo15sEmptyReset() {
        long now = System.currentTimeMillis();
        BossAiManager.BossRuntime nappa = findRt(15, "Nappa"), cell34 = findRt(34, "Xên Hoàn Thiện");
        List<BossAiManager.BossRuntime> ginyu = BossSpawnSyncService.getSquadMembers("GINYU");
        check(nappa != null && cell34 != null && ginyu.size() >= 2, "Thiếu Boss kiểm roam/empty");
        GameWorld.ZoneInstance z15 = GameWorld.getZone(15, nappa.actor.zoneId), z34 = GameWorld.getZone(34, cell34.actor.zoneId);
        BossAiManager.BossRuntime standby = ginyu.get(1);
        z15.players.clear(); z34.players.clear(); GameWorld.getZone(standby.actor.mapId, standby.actor.zoneId).players.clear();

        PlayerAccount obs = mkPlayer("Obs15", 1, 9313, 15, nappa.actor.zoneId, 100f, 300f, 20);
        z15.players.add(obs);
        synchronized (BossAiManager.BOSS_LOCK) {
            float sx = nappa.actor.x; DataMain.MapDef md15 = DataMain.MAPS.get(15), md34 = DataMain.MAPS.get(34);
            for (byte st : new byte[]{BossRuntime.STATE_TALK_BEFORE, BossRuntime.STATE_PHASE_TALK, BossRuntime.STATE_TRANSFORMING}) {
                nappa.state = st; nappa.actor.pkType = 0; nappa.roamActive = true; nappa.actor.isFlying = true;
                nappa.actor.y = BossRuntime.charGroundY(md15, sx) + 260f; float g15 = md15.findSurfaceBelow(sx, nappa.actor.y + 85f) + 68f;
                nappa.nextRoamAtMs = 0L; nappa.stateUntilMs = now + 10_000L; BossAiManager.tickAllBosses(now);
                check(!nappa.roamActive && !nappa.actor.isFlying && nappa.actor.x == sx && Math.abs(nappa.actor.y - g15) <= 6f, "Máu trắng state " + st + " hạ đất");
            }
            z15.players.remove(obs); nappa.nextRoamAtMs = 0L; BossMovementAi.tickMapRoamLocked(z15, nappa, md15, now);
            check(!nappa.roamActive && nappa.actor.x == sx, "tickMapRoamLocked pkType=0 đứng im");
            standby.state = BossRuntime.STATE_SQUAD_STANDBY; standby.actor.pkType = 0; standby.roamActive = true; standby.actor.isFlying = true;
            BossAiManager.tickAllBosses(now); check(!standby.roamActive && !standby.actor.isFlying, "STATE_SQUAD_STANDBY đứng im");
            float cx = cell34.actor.x; cell34.roamActive = true; cell34.actor.isFlying = true;
            cell34.actor.y = BossRuntime.charGroundY(md34, cx) + 260f; float g34 = md34.findSurfaceBelow(cx, cell34.actor.y + 85f) + 68f;
            BossPhaseDeathManager.summonSevenCellJuniorsLocked(z34, cell34, null, now);
            check(cell34.state == BossRuntime.STATE_CELL_WAIT_JR && !cell34.roamActive && !cell34.actor.isFlying && cell34.actor.x == cx && Math.abs(cell34.actor.y - g34) <= 6f, "STATE_CELL_WAIT_JR hạ đất");
            BossPhaseDeathManager.clearCellJrMinionsForParentLocked(cell34.actor.playerId);
            nappa.state = BossRuntime.STATE_ACTIVE; nappa.actor.pkType = 3; nappa.actor.hp = nappa.actor.maxHp / 2L;
            nappa.lastCombatActivityMs = now - 30_000L; nappa.lastPlayerDamageAtMs = now - 25_000L;
        }
        BossAiManager.tickAllBosses(now);
        check(nappa.actor.hp == nappa.actor.maxHp / 2L && nappa.state == BossRuntime.STATE_ACTIVE, "World Boss trống khu >20s không reset HP");

        DoanhTraiBossSpawner.spawnDoanhTraiInstanceBosses(4, now);
        BossAiManager.BossRuntime silver = BossAiManager.getBossByPlayerId(BossRuntime.BOSS_DUNGEON_ID_BASE + 40);
        check(silver != null && silver.isDungeonBoss, "Thiếu Boss Doanh Trại");
        GameWorld.ZoneInstance z68 = GameWorld.getZone(68, 4); z68.players.clear(); DataMain.MapDef md68 = DataMain.MAPS.get(68);
        synchronized (BossAiManager.BOSS_LOCK) {
            silver.state = BossRuntime.STATE_ACTIVE; silver.actor.pkType = 3; silver.actor.hp = silver.actor.maxHp / 2L;
            silver.lastCombatActivityMs = now - 30_000L; silver.lastPlayerDamageAtMs = now - 25_000L;
            for (int i = 0; i < 20; i++) { silver.nextRoamAtMs = 0L; silver.roamActive = false; BossMovementAi.tickMapRoamLocked(z68, silver, md68, now + i * 200L); check(!silver.roamFlyMode && !silver.actor.isFlying, "Doanh Trại không bay roam"); }
        }
        BossAiManager.tickAllBosses(now + 5_000L);
        check(silver.actor.hp == silver.actor.maxHp / 2L && silver.state == BossRuntime.STATE_ACTIVE, "Doanh Trại trống khu >20s không reset HP");
        BossAiManager.clearDoanhTraiInstanceBosses(4);
    }

    private static void verifyTlrScaleTeleportGapAndMovementGuards() {
        check(BossRuntime.BOSS_DETECT_RANGE == 1100.0 && BossRuntime.BOSS_AGGRO_LEASH_DIST == 1500.0
            && BossRuntime.BOSS_MELEE_RANGE_X == 115.0 && BossRuntime.BOSS_MELEE_RANGE_Y == 110.0 && BossRuntime.BOSS_RANGED_MAX_DY == 320.0, "Sai tỷ lệ TLR");
        BossAiManager.BossRuntime nappa = findRt(15, "Nappa"), superBu = findRt(75, "Super Bư");
        check(nappa != null && superBu != null && nappa.actor.moveSpeed == 38L && nappa.actor.flySpeed == 42L, "Sai tốc độ 38L/42L");
        long now = System.currentTimeMillis();
        DataMain.MapDef md15 = DataMain.MAPS.get(15), md75 = DataMain.MAPS.get(75);
        GameWorld.ZoneInstance z15 = GameWorld.getZone(15, nappa.actor.zoneId), z75 = GameWorld.getZone(75, superBu.actor.zoneId);
        PlayerAccount pl15 = mkPlayer("TeleTest", 1, 9302, 15, nappa.actor.zoneId, 110f, BossRuntime.charGroundY(md15, 110f), 50);
        synchronized (BossAiManager.BOSS_LOCK) {
            for (float px : new float[]{110f, md15.pixelW * 0.5f, md15.pixelW - 110f}) {
                pl15.x = px; pl15.y = BossRuntime.charGroundY(md15, px); nappa.actor.x = px + 10f; nappa.actor.y = pl15.y;
                BossMovementAi.teleportBossNearPlayerLocked(z15, nappa, md15, pl15, 42f, now);
                check(Math.abs(nappa.actor.x - pl15.x) >= BossRuntime.BOSS_TELE_MIN_GAP - 1f, "Teleport >= 65f");
            }
        }
        PlayerAccount pl75 = mkPlayer("Floor75", 1, 9303, 75, superBu.actor.zoneId, 2800f, BossRuntime.charGroundY(md75, 2800f), 75);
        synchronized (BossAiManager.BOSS_LOCK) {
            superBu.actor.x = 1000f; superBu.actor.y = BossRuntime.charGroundY(md75, 1000f);
            for (int i = 0; i < 12; i++) { BossMovementAi.goToPlayerNroLocked(z75, superBu, md75, pl75, false, now + i * 100L); check(superBu.actor.y < 900f, "Boss #75 không phóng lên bục 1040px"); }
        }
        DataMain.MapDef gapMap = new DataMain.MapDef(); gapMap.pixelW = 2400; gapMap.pixelH = 1400;
        gapMap.bounds.add(mkRect(400f, 100f, 800f, 40f, false)); gapMap.bounds.add(mkRect(2000f, 100f, 800f, 40f, false)); gapMap.bounds.add(mkRect(1200f, 1040f, 400f, 20f, true));
        check(BossSkillTierConfig.findSolidObstacleClearTop(gapMap, 300f, 2100f, 168f, 168f) < 0f, "Bỏ qua bục oneWay 1040px");
        DataMain.MapDef voidMap = new DataMain.MapDef(); voidMap.pixelW = 2400; voidMap.pixelH = 1400;
        voidMap.bounds.add(mkRect(400f, 100f, 800f, 40f, false)); voidMap.bounds.add(mkRect(2000f, 100f, 800f, 40f, false));
        pl75.x = 1350f; pl75.y = 168f; pl75.isFlying = false;
        synchronized (BossAiManager.BOSS_LOCK) {
            superBu.actor.x = 1300f; superBu.actor.y = 320f; superBu.actor.isFlying = true;
            BossMovementAi.goToPlayerNroLocked(z75, superBu, voidMap, pl75, false, now);
            check(!BossSkillTierConfig.hasGroundBoundAt(voidMap, superBu.actor.x) && superBu.actor.isFlying, "Không nền giữ outFlying=true");
            voidMap.bounds.add(mkRect(1685f, 250f, 70f, 340f, false)); pl75.x = 1610f; pl75.y = 188f; superBu.actor.x = 1500f;
            BossMovementAi.teleportBossNearPlayerLocked(z75, superBu, voidMap, pl75, 240f, now);
            check(!BossSkillTierConfig.hasGroundBoundAt(voidMap, superBu.actor.x) && superBu.actor.isFlying, "Tele fallback vực giữ isFlying=true");
            DataMain.MapDef wallMap = new DataMain.MapDef(); wallMap.pixelW = 2400; wallMap.pixelH = 1400;
            wallMap.bounds.add(mkRect(1200f, 100f, 2400f, 40f, false)); wallMap.bounds.add(mkRect(610f, 200f, 50f, 220f, false));
            pl75.x = 900f; pl75.y = 188f; superBu.actor.x = 500f; superBu.actor.y = 188f; superBu.actor.isFlying = false;
            BossMovementAi.goToPlayerNroLocked(z75, superBu, wallMap, pl75, false, now); check(superBu.actor.y > 188f && superBu.actor.isFlying, "Lookahead 150px vượt tường");
        }
    }

    private static void verifyNroBossPassivesAndCellJr() {
        long now = System.currentTimeMillis();
        BossAiManager.BossRuntime broly = findBySpecName("Broly Type A", 40), cell34 = findRt(34, "Xên Hoàn Thiện"), apk19 = findRt(20, "APK 19");
        check(broly != null && cell34 != null && apk19 != null, "Thiếu Broly / Siêu Xên / APK 19");

        GameWorld.ZoneInstance zb = GameWorld.getZone(broly.actor.mapId, broly.actor.zoneId);
        PlayerAccount hero = mkPlayer("BrolyHit", 1, 9304, zb.mapId, zb.zoneId, broly.actor.x, broly.actor.y, 70); zb.players.add(hero);
        try {
            synchronized (BossAiManager.BOSS_LOCK) { broly.state = BossRuntime.STATE_ACTIVE; broly.actor.pkType = 3; broly.currentPhaseIdx = 0; broly.actor.maxHp = 5_000_000L; broly.actor.hp = 5_000_000L; broly.shieldUntilMs = 0L; broly.brolyHitCount = 0; broly.actor.blindUntilMs = now + 5_000L; }
            check(broly.spec.immuneBeam && broly.spec.maxDmgPctHp == 10.0, "Broly immuneBeam & trần 10%");
            check(hit(zb, hero, hero.playerId, broly, 2_000_000L, false, now, 33) == 0L, "Broly P1 miễn #33");
            check(hit(zb, hero, hero.playerId, broly, 3_000_000L, true, now, 9) == 3_000_000L, "Broly P1 #9/#12/#22 xuyên immuneBeam & 10%");
            long p1Cap = Math.round(broly.actor.maxHp * 0.10), p1M = hit(zb, hero, hero.playerId, broly, 20_000_000L, false, now, 1);
            check(p1M > 0L && p1M <= p1Cap, "Broly P1 trần 10% MaxHP");

            synchronized (BossAiManager.BOSS_LOCK) { broly.brolyKilledMaxHp = 15_000_000L; BossPhaseDeathManager.completeNextPhaseEvolutionLocked(zb, broly, now); broly.state = BossRuntime.STATE_ACTIVE; broly.actor.pkType = 3; broly.shieldUntilMs = 0L; broly.berserkActive = false; broly.actor.blindUntilMs = now + 5_000L; }
            check(hit(zb, hero, hero.playerId, broly, 20_000_000L, false, now, 33) > 0L, "Super Broly P2 không immuneBeam #33");
            long p2Cap = Math.round(broly.actor.maxHp * 0.10), p2N = hit(zb, hero, hero.playerId, broly, 300_000_000L, false, now, 1);
            check(p2N > 0L && p2N <= p2Cap, "Super Broly P2 trần 10% MaxHP");
            check(hit(zb, hero, hero.playerId, broly, 5_000_000L, true, now, 22) == 5_000_000L, "Super Broly P2 #22 xuyên trần 10%");
            synchronized (BossAiManager.BOSS_LOCK) { broly.actor.hp = (broly.actor.maxHp * 25L) / 100L; }
            hit(zb, hero, hero.playerId, broly, 100_000L, true, now, 1); check(broly.berserkActive, "Super Broly P2 <30% kích Cuồng nộ");
        } finally { zb.players.remove(hero); }

        GameWorld.ZoneInstance z34 = GameWorld.getZone(34, cell34.actor.zoneId);
        PlayerAccount h34 = mkPlayer("Cell34Hit", 1, 9305, 34, cell34.actor.zoneId, cell34.actor.x, cell34.actor.y, 70); z34.players.add(h34);
        try {
            check(cell34.spec.maxDmgPctHp == 0.0, "Siêu Xên #34 không trần 10%");
            synchronized (BossAiManager.BOSS_LOCK) { cell34.state = BossRuntime.STATE_ACTIVE; cell34.actor.pkType = 3; cell34.actor.hp = cell34.actor.maxHp; cell34.actor.blindUntilMs = now + 5_000L; }
            check(hit(z34, h34, h34.playerId, cell34, cell34.actor.maxHp, false, now, 1) > Math.round(cell34.actor.maxHp * 0.10), "Siêu Xên >10% MaxHP");
            synchronized (BossAiManager.BOSS_LOCK) {
                cell34.actor.hp = cell34.actor.maxHp / 2L; BossPhaseDeathManager.summonSevenCellJuniorsLocked(z34, cell34, h34, now);
                int jrCnt = 0; BossAiManager.BossRuntime firstJr = null;
                for (BossAiManager.BossRuntime m : BossSpawnSyncService.RUNTIMES_BY_PLAYER_ID.values()) {
                    if (m.isCellJrMinion && m.parentCellBossPlayerId == cell34.actor.playerId) {
                        jrCnt++; if (firstJr == null) firstJr = m;
                        check(m.state == BossRuntime.STATE_TALK_BEFORE && m.targetPlayerId >= 0 && !m.mob.isWorldBoss, "Xên Con TALK_BEFORE & !isWorldBoss");
                    }
                }
                check(jrCnt == 7 && firstJr != null, "Đủ 7 Xên Con"); z34.drops.clear();
                for (int i = 0; i < 60 && z34.drops.isEmpty(); i++) BossSkillTierConfig.dropCellJrSpecialLoot(z34, h34, firstJr.mob);
                check(!z34.drops.isEmpty(), "Xên Con chết rơi bossSpecialDrops");
                BossPhaseDeathManager.clearCellJrMinionsForParentLocked(cell34.actor.playerId);
            }
        } finally { z34.players.remove(h34); z34.drops.clear(); }

        GameWorld.ZoneInstance z20 = GameWorld.getZone(20, apk19.actor.zoneId);
        PlayerAccount h20 = mkPlayer("ApkHit", 3, 9306, 20, apk19.actor.zoneId, apk19.actor.x, apk19.actor.y, 70); z20.players.add(h20);
        try {
            check(!BossRuntime.isBeamPlayerSkill(22), "#22 không bị APK 19 hút");
            synchronized (BossAiManager.BOSS_LOCK) { apk19.state = BossRuntime.STATE_ACTIVE; apk19.actor.pkType = 3; apk19.actor.hp = apk19.actor.maxHp - 500_000L; apk19.shieldUntilMs = 0L; }
            long hp0 = apk19.actor.hp; check(hit(z20, h20, h20.playerId, apk19, 120_000L, false, now, 33) == 0L && apk19.actor.hp == hp0 + 118_950L, "APK 19 hút #33 hồi đúng 100%");
            long hp1 = apk19.actor.hp; check(hit(z20, h20, h20.playerId, apk19, 200_000L, true, now, 22) == 200_000L && apk19.actor.hp == hp1 - 200_000L, "APK 19 ăn trọn #22");
        } finally { z20.players.remove(h20); }
    }

    private static void verifyShieldCcBlockAndSocolaIncap() throws Exception {
        long now = System.currentTimeMillis();
        BossAiManager.BossRuntime rt = findRt(15, "Nappa"); check(rt != null, "Thiếu Nappa test CC");
        GameWorld.ZoneInstance z = GameWorld.getZone(15, rt.actor.zoneId);
        PlayerAccount tester = mkPlayer("CcShield", 1, 9307, 15, rt.actor.zoneId, rt.actor.x, rt.actor.y, 70);
        PetManager.grantOrReplaceDisciple(tester, false, false); tester.pet.x = rt.actor.x; tester.pet.y = rt.actor.y; z.players.add(tester);
        boolean oldImm = rt.spec.immuneCc;
        try {
            synchronized (BossAiManager.BOSS_LOCK) {
                rt.spec.immuneCc = false; rt.state = BossRuntime.STATE_ACTIVE; rt.actor.pkType = 3; rt.actor.hp = rt.actor.maxHp;
                rt.shieldUntilMs = now + 10_000L; rt.actor.blindUntilMs = 0L; rt.actor.sleepUntilMs = 0L; rt.actor.bindUntilMs = 0L; rt.actor.socolaUntilMs = 0L; rt.mafubaUntilMs = 0L;
            }
            check(BossRuntime.isBossShieldActive(rt, now), "isBossShieldActive == true");
            for (int sid : new int[]{3, 41, 42}) EarthSkillExecutor.tryExecute(z, tester, sid, 7, 7, DataMain.SKILLS.get(sid).getLevel(7), 0, 0L, 1, rt.actor.playerId, now);
            NamekSkillExecutor.tryExecute(z, tester, 45, 7, 7, DataMain.SKILLS.get(45).getLevel(7), 0, 0L, 1, rt.actor.playerId, now);
            XaydaSkillExecutor.tryExecute(z, tester, 47, 7, 7, DataMain.SKILLS.get(47).getLevel(7), 0, 0L, 1, rt.actor.playerId, now);
            LegacyAuxSkillExecutor.tryExecute(z, tester, 15, 7, 7, DataMain.SKILLS.get(15).getLevel(7), 0, 0L, 1, rt.actor.playerId, now);
            PetSkillCastExecutor.executePetSkillCast(z, tester, 3, rt, null, null, now);
            Thread.sleep(460L);
            check(rt.actor.blindUntilMs == 0L && rt.actor.sleepUntilMs == 0L && rt.actor.bindUntilMs == 0L
                && rt.actor.socolaUntilMs == 0L && rt.mafubaUntilMs == 0L && !BossRuntime.isBossIncapacitated(rt, System.currentTimeMillis()), "Khiên #48 chặn toàn bộ CC");

            long tSh = System.currentTimeMillis(); synchronized (BossAiManager.BOSS_LOCK) { rt.shieldUntilMs = tSh + 10_000L; rt.actor.blindUntilMs = 0L; }
            tester.attack = rt.actor.maxHp * 2L;
            EarthSkillExecutor.tryExecute(z, tester, 41, 7, 7, DataMain.SKILLS.get(41).getLevel(7), 0, 0L, 1, rt.actor.playerId, tSh);
            check(rt.shieldUntilMs == 0L && rt.actor.blindUntilMs == 0L, "#41 DCTT vỡ khiên không choáng xuyên khiên");
            synchronized (BossAiManager.BOSS_LOCK) { rt.actor.pkType = 0; rt.actor.blindUntilMs = 0L; }
            PetSkillCastExecutor.executePetSkillCast(z, tester, 3, rt, null, null, tSh); check(rt.actor.blindUntilMs == 0L, "Pet #3 bỏ qua máu trắng");

            long t2 = System.currentTimeMillis(); synchronized (BossAiManager.BOSS_LOCK) { rt.shieldUntilMs = 0L; rt.actor.pkType = 3; }
            NamekSkillExecutor.tryExecute(z, tester, 45, 7, 7, DataMain.SKILLS.get(45).getLevel(7), 0, 0L, 1, rt.actor.playerId, t2);
            Thread.sleep(380L);
            check(rt.actor.socolaUntilMs > System.currentTimeMillis() && BossRuntime.isBossIncapacitated(rt, System.currentTimeMillis()), "#45 Sôcôla -> isBossIncapacitated");
        } finally { rt.spec.immuneCc = oldImm; z.players.remove(tester); }
    }

    private static void verifyOverkillTnsmPhaseClearPetAndSquadRespawn() {
        long now = System.currentTimeMillis();
        BossAiManager.BossRuntime nappa = findRt(15, "Nappa"), fide = findRt(71, "Fide");
        List<BossAiManager.BossRuntime> ginyu = BossSpawnSyncService.getSquadMembers("GINYU");
        check(nappa != null && fide != null && ginyu.size() == 5, "Thiếu Boss test overkill/phase/squad");

        GameWorld.ZoneInstance z15 = GameWorld.getZone(15, nappa.actor.zoneId);
        PlayerAccount lv45 = mkPlayer("Overkill45", 1, 9308, 15, nappa.actor.zoneId, nappa.actor.x, nappa.actor.y, 45);
        PetManager.grantOrReplaceDisciple(lv45, false, false); z15.players.add(lv45);
        int oldRefl = nappa.spec.reflectDmgPct;
        try {
            synchronized (BossAiManager.BOSS_LOCK) { nappa.spec.reflectDmgPct = 50; nappa.state = BossRuntime.STATE_ACTIVE; nappa.actor.pkType = 3; nappa.actor.hp = 5_000_000L; nappa.shieldUntilMs = 0L; }
            long mHp0 = lv45.hp, pHp0 = lv45.pet.hp; hit(z15, lv45, -lv45.playerId, nappa, 20_000L, true, now, 1);
            check(lv45.hp == mHp0 && lv45.pet.hp < pHp0, "reflectDmgPct khi Đệ đánh không trừ HP Sư phụ");

            synchronized (BossAiManager.BOSS_LOCK) { nappa.spec.reflectDmgPct = 0; nappa.actor.hp = 1_000L; }
            lv45.dailyQuestEpochDay = java.time.LocalDate.now().toEpochDay(); lv45.dailyClaimed[4] = true;
            long exp0 = lv45.exp, dealt = hit(z15, lv45, lv45.playerId, nappa, 5_000_000L, true, now, -1);
            long expTn = GameWorld.computeNroHitTiemNangPublic(lv45, nappa.mob, 1_000L), bloat = GameWorld.computeNroHitTiemNangPublic(lv45, nappa.mob, 5_000_000L);
            check(dealt == 1_000L && (lv45.exp - exp0) == expTn && (lv45.exp - exp0) < bloat,
                "Overkill TNSM không phình: dealt=" + dealt + " got=" + (lv45.exp - exp0) + " expTn=" + expTn + " bloat=" + bloat + " lv=" + lv45.level + " mult=" + DataMain.studioExpMultiplier);
        } finally { nappa.spec.reflectDmgPct = oldRefl; z15.players.remove(lv45); }

        GameWorld.ZoneInstance z71 = GameWorld.getZone(71, fide.actor.zoneId);
        PlayerAccount fHit = mkPlayer("PhaseHit", 1, 9309, 71, fide.actor.zoneId, fide.actor.x, fide.actor.y, 60); z71.players.add(fHit);
        try {
            DataMain.MapDef md71 = DataMain.MAPS.get(71); float g71 = BossRuntime.charGroundY(md71, fide.actor.x);
            synchronized (BossAiManager.BOSS_LOCK) { fide.state = BossRuntime.STATE_ACTIVE; fide.actor.pkType = 3; fide.currentPhaseIdx = 0; fide.actor.hp = 50_000L; fide.damageContributorIds.clear(); fide.actor.isFlying = true; fide.actor.y = g71 + 260f; g71 = md71.findSurfaceBelow(fide.actor.x, fide.actor.y + 85f) + 68f; }
            hit(z71, fHit, fHit.playerId, fide, 200_000L, true, now, -1); check(fide.damageContributorIds.isEmpty() && !fide.actor.isFlying && Math.abs(fide.actor.y - g71) <= 6f, "Chuyển phase hạ đất");
        } finally { z71.players.remove(fHit); }

        PlayerAccount duelP = mkPlayer("DuelOwner", 1, 9310, 16, 0, 1650f, 300f, 30), arenaP = mkPlayer("ArenaOwner", 1, 9311, 35, 0, 1460f, 300f, 30);
        GameWorld.ZoneInstance z16 = GameWorld.getZone(16, 0), z35 = GameWorld.getZone(35, 0); z16.players.add(duelP); z35.players.add(arenaP);
        try {
            BossAiManager.BossRuntime duelRt = PrivateDuelBossManager.trySpawnPrivateDuel(duelP, PrivateDuelBossManager.BOSS_TAU_PAY_PAY),
                arenaRt = MartialArtsArenaManager.startArenaMatch(arenaP, 1);
            check(duelRt != null && arenaRt != null, "Spawn được Boss 1v1 & ĐHVT");
            synchronized (BossAiManager.BOSS_LOCK) { duelRt.state = BossRuntime.STATE_ACTIVE; duelRt.actor.pkType = 3; arenaRt.state = BossRuntime.STATE_ACTIVE; arenaRt.actor.pkType = 3; }
            check(hit(z16, duelP, -duelP.playerId, duelRt, 50_000L, true, now, 1) == 0L
                && hit(z35, arenaP, -arenaP.playerId, arenaRt, 50_000L, true, now, 1) == 0L, "Đệ không đánh Boss 1v1/ĐHVT");
        } finally { PrivateDuelBossManager.despawnByOwner(duelP.playerId); MartialArtsArenaManager.onPlayerLeaveOrDisconnect(arenaP); z16.players.remove(duelP); z35.players.remove(arenaP); }

        BossAiManager.BossRuntime lastMem = ginyu.get(4);
        GameWorld.ZoneInstance zg = GameWorld.getZone(lastMem.actor.mapId, lastMem.actor.zoneId);
        PlayerAccount sqKiller = mkPlayer("SquadKill", 1, 9312, zg.mapId, zg.zoneId, lastMem.actor.x, lastMem.actor.y, 70); zg.players.add(sqKiller);
        try {
            for (int i = 0; i < ginyu.size(); i++) {
                BossAiManager.BossRuntime mem = ginyu.get(i);
                synchronized (BossAiManager.BOSS_LOCK) { mem.state = BossRuntime.STATE_ACTIVE; mem.actor.pkType = 3; mem.actor.hp = 1_000L; mem.shieldUntilMs = 0L; }
                hit(zg, sqKiller, sqKiller.playerId, mem, 50_000L, true, now, -1);
                BossAiManager.tickAllBosses(mem.stateUntilMs + 100L);
                if (i < ginyu.size() - 1) check(mem.mob.respawnAtMs == 0L && "Đã hạ (chờ đội)".equals(GameWorld.formatBossListStatus(mem.mob, now)), "Tiểu đội chết sớm chờ đội");
            }
            for (BossAiManager.BossRuntime mem : ginyu) check(mem.mob.respawnAtMs > now, "Con cuối chết set respawn cả đội");
        } finally { zg.players.remove(sqKiller); }
    }
}
