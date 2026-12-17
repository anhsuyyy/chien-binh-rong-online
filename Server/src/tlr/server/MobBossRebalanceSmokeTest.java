package tlr.server;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/**
 * Smoke test khóa hồi quy Cân bằng Quái / Boss / Broly / ĐHVT / Doanh Trại (<= 400 dòng):
 *  - Smooth Mob HP (Lv.5=1.5k..Lv.80=550k) & gentle Mob ATK (Lv.5=90..Lv.80=7.8k; TA 1.5x, TL 2.0x, #509 1.0x).
 *  - #5 Nam Guru sạch override Lv.20/24/25 trong studio-overrides.json & MAP_MOBS.
 *  - Công thức Boss: bỏ /2, bỏ phạt x0.8 Lv>=75, bossDef = Lv*30, xuyên giáp % & #5/#25 xuyên 50% Giáp (không 100%).
 *  - Spec chuẩn toàn bộ World Boss + 7 Xên Con (5M/10k) + Authentic NRO Broly + ĐHVT 7 vòng + Doanh Trại Dynamic Scaling.
 */
public final class MobBossRebalanceSmokeTest {
    private static int checks = 0;

    private MobBossRebalanceSmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("MOB_BOSS_REBALANCE_FAIL: " + msg);
        checks++;
    }

    private static PlayerAccount mkHero(int pid, String name, int mapId, int zoneId, int lv) {
        PlayerAccount p = new PlayerAccount();
        p.username = "__mbr_" + pid + "__"; p.initCharacter(name, 1);
        p.playerId = pid; p.mapId = mapId; p.zoneId = zoneId;
        p.level = lv; p.levelCap = 80; p.mainQuestId = 11;
        p.recalcStats(true); p.hp = p.maxHp; p.mp = p.maxMp;
        p.conn = new ClanSmokeTest.MockConn();
        return p;
    }

    private static long hit(GameWorld.ZoneInstance z, PlayerAccount p, BossAiManager.BossRuntime rt,
                            long rawDmg, boolean isPiercing, long now, int skillId) {
        return BossAiManager.applyPlayerHitToBoss(z, p, p.playerId, rt, rawDmg, isPiercing, 0, now, skillId, false);
    }

    private static WorldConfig.WorldBossSpec findSpecByName(String exactName) {
        for (WorldConfig.WorldBossSpec bs : WorldConfig.WORLD_BOSSES) if (exactName.equals(bs.displayName)) return bs;
        return null;
    }

    private static BossAiManager.BossRuntime findRtByName(String exactName) {
        for (BossAiManager.BossRuntime rt : BossSpawnSyncService.RUNTIMES_BY_PLAYER_ID.values()) {
            if (!rt.isDungeonBoss && !rt.isCellJrMinion && !rt.isPrivateDuel()
                && rt.spec != null && exactName.equals(rt.spec.displayName)) return rt;
        }
        return null;
    }

    public static int verifyAll(Path root) throws Exception {
        checks = 0;
        verifySmoothMobHpAtkAndNamGuru(root);
        verifyBossDamageFormulaAndSkill5_25Pierce();
        verifyWorldBossSpecsAndCellJr();
        verifyAuthenticNroBroly();
        verifyArena7Rounds();
        verifyDoanhTraiDynamicScaling();
        return checks;
    }

    private static void verifySmoothMobHpAtkAndNamGuru(Path root) throws Exception {
        check(WorldConfig.computeStandardMobHp(5) == 1_500L && WorldConfig.computeStandardMobHp(10) == 4_000L
            && WorldConfig.computeStandardMobHp(50) == 100_000L && WorldConfig.computeStandardMobHp(80) == 550_000L,
            "Sai đường cong Mob HP mượt (5=1500, 10=4000, 50=100000, 80=550000)");
        check(WorldConfig.computeStandardMobHp(20, 50) == 10L && WorldConfig.computeStandardMobHp(95, 50) == 99_999_999L,
            "Dummy #20 (10) & Cọc gỗ #95 (99.999.999) phải giữ nguyên");
        check(MobAiNroService.computeStandardMobAtk(5) == 90L && MobAiNroService.computeStandardMobAtk(10) == 200L
            && MobAiNroService.computeStandardMobAtk(50) == 2_800L && MobAiNroService.computeStandardMobAtk(80) == 7_800L,
            "Sai đường cong Mob ATK (5=90, 10=200, 50=2800, 80=7800)");
        for (int lv = 2; lv <= 80; lv++) {
            check(WorldConfig.computeStandardMobHp(lv) >= WorldConfig.computeStandardMobHp(lv - 1)
                && MobAiNroService.computeStandardMobAtk(lv) >= MobAiNroService.computeStandardMobAtk(lv - 1),
                "HP/ATK quái phải tăng đơn điệu mượt ở Lv." + lv);
        }

        long now = System.currentTimeMillis();
        PlayerAccount normal = mkHero(9901, "MobAtkTest", 8, 0, 50);
        PlayerAccount majestic = mkHero(9902, "MajesticTest", 8, 0, 50);
        majestic.charmExpireMs.put(CharmShopManager.CHARM_MAJESTIC, now + 600_000L);
        GameWorld.LiveMob m50 = new GameWorld.LiveMob(); m50.level = 50;
        m50.variantId = 0; check(MobAiNroService.computeBaseMobAtk(m50, normal, now) == 2_800L, "Thường Lv.50 1.0x");
        m50.variantId = 1; check(MobAiNroService.computeBaseMobAtk(m50, normal, now) == 4_200L, "Tinh anh Lv.50 1.5x");
        m50.variantId = 2; check(MobAiNroService.computeBaseMobAtk(m50, normal, now) == 5_600L, "Thủ lĩnh Lv.50 2.0x");
        m50.variantId = 1; check(MobAiNroService.computeBaseMobAtk(m50, majestic, now) == 2_800L, "#509 TA về 1.0x");
        m50.variantId = 2; check(MobAiNroService.computeBaseMobAtk(m50, majestic, now) == 2_800L, "#509 TL về 1.0x");

        GameWorld.ZoneInstance z8 = GameWorld.getZone(8, 0);
        PlayerAccount lowVic = mkHero(9906, "LowVic30", 8, 0, 30);
        PetManager.grantOrReplaceDisciple(lowVic, false, false);
        lowVic.defense = 0L; lowVic.dodgePct = 0; lowVic.shieldUntilMs = 0L; lowVic.reflectPct = 0; lowVic.maxHp = 100_000L; lowVic.hp = 100_000L;
        lowVic.pet.level = 30; lowVic.pet.status = 1; lowVic.pet.defense = 0L; lowVic.pet.dodgePct = 0; lowVic.pet.shieldUntilMs = 0L; lowVic.pet.reflectPct = 0; lowVic.pet.maxHp = 100_000L; lowVic.pet.hp = 100_000L;
        m50.variantId = 0; m50.customAttack = 0L;
        MobAiNroService.executeMobAttackOnPlayer(z8, m50, lowVic, now);
        PetCombatDamageHandler.applyMobHitToPet(z8, lowVic, m50, MobAiNroService.computeBaseMobAtk(m50, lowVic, now), now);
        check(lowVic.hp == 94_400L && lowVic.pet.hp == 94_400L, "Quái thường Lv.50 đánh Lv.30 (player & pet) phải nhân x2 (5600)");
        m50.customAttack = 2_800L; lowVic.hp = 100_000L; lowVic.pet.hp = 100_000L;
        MobAiNroService.executeMobAttackOnPlayer(z8, m50, lowVic, now);
        PetCombatDamageHandler.applyMobHitToPet(z8, lowVic, m50, MobAiNroService.computeBaseMobAtk(m50, lowVic, now), now);
        check(lowVic.hp == 97_200L && lowVic.pet.hp == 97_200L, "Quái Doanh Trại customAttack>0 không nhân x2 lên Lv.30 (2800)");

        String ovRaw = Files.readString(root.resolve("Server/data/studio-overrides.json"), StandardCharsets.UTF_8);
        JsonValue ovRoot = new JsonReader().parse(ovRaw);
        JsonValue mapMobs = ovRoot != null ? ovRoot.get("mapMobs") : null;
        JsonValue map5 = mapMobs != null ? mapMobs.get("5") : null;
        check(map5 == null || map5.size == 0, "#5 Nam Guru không được còn override Lv.20/24/25 trong studio-overrides.json");
        check(!DataMain.studioMapMobs.containsKey(5), "DataMain.studioMapMobs không được chứa map #5");
        List<WorldConfig.MobSpawnSpec> m5Spawns = WorldConfig.MAP_MOBS.get(5);
        check(m5Spawns != null && !m5Spawns.isEmpty() && m5Spawns.stream().allMatch(s -> s.level <= 15),
            "#5 Nam Guru chỉ được spawn quái Lv.12..15");
    }

    private static void verifyBossDamageFormulaAndSkill5_25Pierce() throws Exception {
        BossAiManager.initBosses();
        BossAiManager.BossRuntime bu = findRtByName("Super Bư");
        check(bu != null && bu.spec.level == 80, "Thiếu Super Bư Lv.80");
        GameWorld.ZoneInstance z = GameWorld.getZone(bu.actor.mapId, bu.actor.zoneId);
        PlayerAccount hero = mkHero(9903, "FormulaHero", bu.actor.mapId, bu.actor.zoneId, 80);
        z.players.add(hero);
        long now = System.currentTimeMillis();
        try {
            synchronized (BossAiManager.BOSS_LOCK) {
                bu.state = BossRuntime.STATE_ACTIVE; bu.actor.pkType = 3;
                bu.actor.maxHp = 50_000_000L; bu.actor.hp = 50_000_000L; bu.actor.defense = 0L;
                bu.shieldUntilMs = 0L; bu.actor.blindUntilMs = now + 15_000L; // Chặn 8% né để đo chính xác 100%
            }
            hero.pierceMeleePct = 0; hero.pierceKiPct = 0;
            long dNoPierce = hit(z, hero, bu, 100_000L, false, now, 1);
            check(dNoPierce == 97_600L, "Boss Lv.80: bỏ /2, bỏ x0.8, bossDef=Lv*30 (80*30=2400 -> 97600, actual=" + dNoPierce + ")");
            hero.pierceMeleePct = 50;
            check(hit(z, hero, bu, 100_000L, false, now, 1) == 98_800L, "Xuyên giáp cận chiến 50% giảm bossDef còn 1200 (-> 98800)");
            hero.pierceKiPct = 60;
            check(hit(z, hero, bu, 100_000L, false, now, 33) == 99_040L, "Xuyên giáp chưởng 60% giảm bossDef còn 960 (-> 99040)");

            PlayerAccount vic = mkHero(9904, "PierceVictim", bu.actor.mapId, bu.actor.zoneId, 80);
            vic.defense = 12_000L; vic.dodgePct = 0; vic.shieldUntilMs = 0L;
            vic.maxHp = 1_000_000L; vic.hp = 1_000_000L;
            z.players.add(vic);
            synchronized (BossAiManager.BOSS_LOCK) { bu.currentDame = 10_000L; bu.berserkActive = false; bu.kaiokenUntilMs = 0L; }
            for (int i = 0; i < 20; i++) {
                long[] r0 = BossSkillExecutor.computeBossHitDamage(bu, vic, 100, 0);
                long[] r50 = BossSkillExecutor.computeBossHitDamage(bu, vic, 100, 50);
                long[] r100 = BossSkillExecutor.computeBossHitDamage(bu, vic, 100, 100);
                check(r0[0] >= 1L && r0[0] <= 2_040L && (r0[1] == 1L || r0[0] == 1L), "0% pierce sai khoảng: " + r0[0]);
                check(r50[0] >= 3_600L && r50[0] <= 8_040L && (r50[1] == 1L || (r50[0] >= 3_600L && r50[0] <= 4_400L)), "50% pierce sai khoảng: " + r50[0]);
                check(r100[0] >= 9_600L && r100[0] <= 14_040L && (r100[1] == 1L || (r100[0] >= 9_600L && r100[0] <= 10_400L)), "100% pierce sai khoảng: " + r100[0]);
            }
            for (int skillId : new int[]{5, 25}) {
                vic.hp = 1_000_000L;
                BossSkillExecutor.executeBossCharacterSkill(z, bu, vic, new BossRuntime.BossSkillSlot(skillId, true, 100, 1000, 100), System.currentTimeMillis());
                long deadline = System.currentTimeMillis() + 1200L;
                while (vic.hp == 1_000_000L && System.currentTimeMillis() < deadline) Thread.sleep(15L);
                long dealt = 1_000_000L - vic.hp;
                check(dealt >= 3_600L && dealt <= 8_040L, "Boss skill #" + skillId + " phải xuyên đúng 50% Giáp ([3600..8040]), actual=" + dealt);
            }
            Thread.sleep(450L);
            z.players.remove(vic);
        } finally {
            z.players.remove(hero);
            BossAiManager.initBosses();
        }
    }

    private static void verifyBossSpecPhases(String exactName, long[][] hpAtkPairs) {
        WorldConfig.WorldBossSpec bs = findSpecByName(exactName);
        check(bs != null, "Thiếu WorldBossSpec: " + exactName);
        List<WorldConfig.BossPhaseSpec> ph = bs.effectivePhases();
        check(ph.size() == hpAtkPairs.length, exactName + " sai số phase: " + ph.size());
        for (int i = 0; i < hpAtkPairs.length; i++)
            check(ph.get(i).maxHp == hpAtkPairs[i][0] && ph.get(i).dame == hpAtkPairs[i][1], exactName + " P" + (i + 1) + " sai HP/ATK");
    }

    private static void verifyWorldBossSpecsAndCellJr() {
        verifyBossSpecPhases("Kuku", new long[][]{{1_000_000L, 1_500L}});
        verifyBossSpecPhases("Số 4 (Guldo)", new long[][]{{1_500_000L, 2_500L}});
        verifyBossSpecPhases("Số 3 (Recoome)", new long[][]{{2_000_000L, 3_200L}});
        verifyBossSpecPhases("Số 2 (Burter)", new long[][]{{2_500_000L, 4_000L}});
        verifyBossSpecPhases("Số 1 (Jeice)", new long[][]{{3_500_000L, 5_200L}});
        verifyBossSpecPhases("Đội Trưởng Ginyu", new long[][]{{5_000_000L, 7_000L}});
        verifyBossSpecPhases("Fide Cấp 1", new long[][]{{1_000_000L, 3_000L}, {3_000_000L, 5_500L}, {10_000_000L, 10_000L}});
        verifyBossSpecPhases("APK 19", new long[][]{{1_500_000L, 6_000L}});
        verifyBossSpecPhases("APK 20", new long[][]{{2_000_000L, 7_500L}});
        verifyBossSpecPhases("Pic", new long[][]{{2_000_000L, 8_000L}});
        verifyBossSpecPhases("Poc", new long[][]{{2_500_000L, 9_500L}});
        verifyBossSpecPhases("King Kong", new long[][]{{3_000_000L, 11_000L}});
        verifyBossSpecPhases("Xên Bọ Hung Cấp 1", new long[][]{{10_000_000L, 14_000L}, {20_000_000L, 18_000L}, {30_000_000L, 24_000L}});
        verifyBossSpecPhases("Xên Hoàn Thiện", new long[][]{{50_000_000L, 30_000L}});
        verifyBossSpecPhases("Cooler", new long[][]{{20_000_000L, 22_000L}, {30_000_000L, 28_000L}});
        verifyBossSpecPhases("Super Bư", new long[][]{{35_000_000L, 34_000L}, {50_000_000L, 42_000L}});
        verifyBossSpecPhases("Broly Vampa", new long[][]{{100_000_000L, 40_000L}, {150_000_000L, 50_000L}, {250_000_000L, 62_000L}});
        verifyBossSpecPhases("Garlic Jr.", new long[][]{{2_000_000L, 3_000L}});
        verifyBossSpecPhases("Võ Sĩ Dracula", new long[][]{{3_000_000L, 4_500L}});

        BossAiManager.BossRuntime cell34 = findRtByName("Xên Hoàn Thiện");
        check(cell34 != null, "Thiếu Siêu Xên Hoàn Thiện #34");
        GameWorld.ZoneInstance z34 = GameWorld.getZone(34, cell34.actor.zoneId);
        synchronized (BossAiManager.BOSS_LOCK) {
            BossPhaseDeathManager.summonSevenCellJuniorsLocked(z34, cell34, null, System.currentTimeMillis());
            int jrCount = 0;
            for (BossAiManager.BossRuntime rt : BossSpawnSyncService.RUNTIMES_BY_PLAYER_ID.values()) {
                if (rt.isCellJrMinion && rt.parentCellBossPlayerId == cell34.actor.playerId) {
                    jrCount++;
                    check(rt.actor.maxHp == 5_000_000L && rt.currentDame == 10_000L,
                        "Xên Con phải có 5M HP / 10k ATK (actual=" + rt.actor.maxHp + "/" + rt.currentDame + ")");
                }
            }
            check(jrCount == 7, "Phải triệu hồi đủ 7 Xên Con");
            BossPhaseDeathManager.clearCellJrMinionsForParentLocked(cell34.actor.playerId);
        }
        BossAiManager.initBosses();
    }

    private static void verifyAuthenticNroBroly() {
        long now = System.currentTimeMillis();
        BossAiManager.BossRuntime broly = findRtByName("Broly Type A");
        check(broly != null && broly.isBaseBroly, "Thiếu Broly Type A");
        BossAiManager.spawnBossIntoWorld(broly, now, false);
        check(broly.actor.maxHp == 1_500L && broly.actor.hp == 1_500L && broly.currentDame == 50L
            && broly.actor.attack == 50L && broly.brolyKilledMaxHp == 0L,
            "Broly P1 mới spawn phải đúng 1500 HP / 50 ATK (actual=" + broly.actor.maxHp + "/" + broly.currentDame + ")");

        GameWorld.ZoneInstance zb = GameWorld.getZone(broly.actor.mapId, broly.actor.zoneId);
        PlayerAccount hero = mkHero(9905, "BrolyTester", zb.mapId, zb.zoneId, 70);
        zb.players.add(hero);
        try {
            synchronized (BossAiManager.BOSS_LOCK) {
                broly.state = BossRuntime.STATE_ACTIVE; broly.actor.pkType = 3;
                broly.shieldUntilMs = 0L; broly.actor.blindUntilMs = 0L;
            }
            long d1 = 0L;
            for (int i = 0; i < 15 && d1 == 0L; i++) d1 = hit(zb, hero, broly, 50_000L, false, now, 1);
            check(d1 == 150L && broly.actor.maxHp == 1_680L,
                "Broly P1 đòn thường kẹp trần 10% (150) & tăng mượt lên 1680 (d1=" + d1 + ", max=" + broly.actor.maxHp + ")");

            synchronized (BossAiManager.BOSS_LOCK) {
                broly.actor.maxHp = 1_500_000L; broly.actor.hp = 1_500_000L;
                broly.brolyHitCount = 0; broly.actor.blindUntilMs = now + 10_000L;
            }
            long dSmall = hit(zb, hero, broly, 10_000L, false, now, 1);
            check(dSmall == 8_500L, "Broly P1 không được ép đòn < maxHp/80 xuống 1 dmg (actual=" + dSmall + ")");

            synchronized (BossAiManager.BOSS_LOCK) { broly.actor.maxHp = 500_000L; broly.actor.hp = 500_000L; }
            long dLowKill = hit(zb, hero, broly, 2_000_000L, true, now, 9);
            check(dLowKill == 500_000L && broly.state == BossRuntime.STATE_DYING
                && broly.currentPhaseIdx == 0 && broly.brolyKilledMaxHp == 0L,
                "Giết Broly < 1.5M HP phải chết luôn, không vào TRANSFORMING");
            BossAiManager.tickAllBosses(broly.stateUntilMs + 10L);
            check(broly.state == BossRuntime.STATE_REST && broly.currentPhaseIdx == 0,
                "Giết Broly < 1.5M HP không được spawn Super Broly");
            check(hero.pet == null || !hero.pet.exists, "Giết Broly P1 < 1.5M HP không được thưởng Đệ tử");

            zb = respawnBrolyAndMoveHero(broly, zb, hero, 1_700_000L, now);
            hit(zb, hero, broly, 5_000_000L, true, now, 9);
            check(broly.state == BossRuntime.STATE_TRANSFORMING && broly.brolyKilledMaxHp == 1_700_000L,
                "Giết Broly ở 1.7M HP phải lưu brolyKilledMaxHp=1.7M và biến hình");
            BossAiManager.tickAllBosses(broly.stateUntilMs + 10L);
            check(broly.currentPhaseIdx == 1 && broly.actor.maxHp == 1_700_000L && broly.actor.hp == 1_700_000L
                && broly.currentDame >= 12_000L && broly.currentDame <= 20_000L && broly.actor.attack == broly.currentDame,
                "Super Broly 1.7M phải có đúng 1.7M HP & ATK trong [12k..20k] (actual=" + broly.actor.maxHp + "/" + broly.currentDame + ")");

            zb = respawnBrolyAndMoveHero(broly, zb, hero, 15_000_000L, now);
            hit(zb, hero, broly, 25_000_000L, true, now, 9);
            BossAiManager.tickAllBosses(broly.stateUntilMs + 10L);
            check(broly.currentPhaseIdx == 1 && broly.actor.maxHp == 15_000_000L && broly.currentDame == 20_000L,
                "Super Broly 15M HP phải đúng trần 15,000,000 HP / 20,000 ATK (actual=" + broly.actor.maxHp + "/" + broly.currentDame + ")");

            long tActive = broly.stateUntilMs + 10L;
            BossAiManager.tickAllBosses(tActive);
            hit(zb, hero, broly, 25_000_000L, true, tActive + 10L, 9);
            long tRest = broly.stateUntilMs + 10L;
            BossAiManager.tickAllBosses(tRest);
            check(broly.state == BossRuntime.STATE_REST && broly.mob.respawnAtMs > 0L && broly.brolyKilledMaxHp == 0L,
                "Super Broly chết phải vào REST và reset brolyKilledMaxHp=0");
            synchronized (BossAiManager.BOSS_LOCK) { broly.mob.respawnAtMs = tRest + 20L; }
            BossAiManager.tickAllBosses(tRest + 30L);
            check(broly.currentPhaseIdx == 0 && broly.brolyKilledMaxHp == 0L && broly.actor.maxHp == 1_500L && broly.currentDame == 50L,
                "Super Broly respawn phải reset về Broly P1 (1500 HP / 50 ATK / brolyKilledMaxHp=0)");
        } finally {
            zb.players.remove(hero);
            zb.drops.clear();
            BossAiManager.initBosses();
        }
    }

    private static GameWorld.ZoneInstance respawnBrolyAndMoveHero(BossAiManager.BossRuntime broly, GameWorld.ZoneInstance prevZone, PlayerAccount hero, long hp, long now) {
        BossAiManager.spawnBossIntoWorld(broly, now, false); prevZone.players.remove(hero);
        GameWorld.ZoneInstance nextZone = GameWorld.getZone(broly.actor.mapId, broly.actor.zoneId);
        hero.mapId = nextZone.mapId; hero.zoneId = nextZone.zoneId; nextZone.players.add(hero);
        synchronized (BossAiManager.BOSS_LOCK) { broly.state = BossRuntime.STATE_ACTIVE; broly.actor.pkType = 3; broly.actor.maxHp = hp; broly.actor.hp = hp; }
        return nextZone;
    }

    private static void verifyArena7Rounds() {
        check(MartialArtsArenaManager.ROUNDS.length == 7, "ĐHVT phải có đủ 7 vòng");
        long[][] exp = {{600_000L, 1_500L}, {1_400_000L, 3_000L}, {2_800_000L, 5_000L}, {5_000_000L, 7_500L}, {8_000_000L, 10_500L}, {11_500_000L, 14_000L}, {15_000_000L, 18_000L}};
        for (int i = 0; i < 7; i++) {
            MartialArtsArenaManager.ArenaRound r = MartialArtsArenaManager.ROUNDS[i];
            check(r.round == i + 1 && r.maxHp == exp[i][0] && r.atk == exp[i][1], "ĐHVT Vòng " + (i + 1) + " sai HP/ATK");
        }
    }

    private static void verifyDoanhTraiDynamicScaling() throws Exception {
        Path tmpDir = Files.createTempDirectory("tlr_dt_scale_");
        GameWorld.ZoneInstance karin = GameWorld.getZone(19, (byte) 0);
        try {
            ClanDataStore.setStoreDirForTest(tmpDir.resolve("clans"), false);
            DoanhTraiDailyStore.setStorageFileForTest(tmpDir.resolve("dt-daily.json"));
            DoanhTraiDungeon.resetAll();

            PlayerAccount tank = mkHero(9910, "ScaleTank", 19, 0, 65);
            PlayerAccount dps = mkHero(9911, "ScaleDps", 19, 0, 65);
            PlayerAccount whale = mkHero(9912, "ScaleWhale", 19, 0, 65);
            tank.gem = 1_000L; dps.gem = 1_000L; whale.gem = 1_000L;
            karin.players.addAll(Arrays.asList(tank, dps, whale));

            ClanManager.createClan(tank, "ScaleClan", 1);
            ClanDataStore.ClanRecord clan = ClanManager.getPlayerClan(tank);
            ClanJoinInviteService.requestJoinClan(dps, clan.id);
            ClanJoinInviteService.reviewJoinRequest(tank, dps.playerId, true);
            ClanJoinInviteService.requestJoinClan(whale, clan.id);
            ClanJoinInviteService.reviewJoinRequest(tank, whale.playerId, true);

            tank.maxHp = 2_000_000L; tank.hp = 2_000_000L; tank.attack = 10_000L;
            dps.maxHp = 100_000L; dps.hp = 100_000L; dps.attack = 100_000L;
            whale.maxHp = 50_000L; whale.hp = 50_000L; whale.attack = 5_000L;

            DoanhTraiScalingHelper.ScaleSnapshot snap = DoanhTraiScalingHelper.computeInitialScale(clan, tank);
            check(snap.peakMaxHp == 2_000_000L && snap.peakMaxAtk == 100_000L,
                "computeInitialScale phải lấy H_max=2M (tank) & D_max=100k (dps), actual=" + snap.peakMaxHp + "/" + snap.peakMaxAtk);

            check(DoanhTraiDungeon.openOrEnter(tank), "Mở Doanh Trại scale thất bại");
            DoanhTraiDungeon.Instance inst = DoanhTraiDungeon.findActiveForClan(clan.id);
            check(inst != null && inst.peakMaxHp == 2_000_000L && inst.peakMaxAtk == 100_000L,
                "Instance Doanh Trại phải lưu peakMaxHp=2M & peakMaxAtk=100k");

            GameWorld.ZoneInstance z38 = GameWorld.getZone(38, inst.id);
            check(z38.mobs.size() >= 2, "Phòng #38 phải có >= 2 quái");
            long expMobHp0 = DoanhTraiScalingHelper.computeRoomMobHp(0, 100_000L);
            long expMobAtk0 = DoanhTraiScalingHelper.computeRoomMobAtk(0, 2_000_000L);
            GameWorld.LiveMob damagedMob = z38.mobs.get(0), untouchedMob = z38.mobs.get(1);
            check(damagedMob.maxHp == expMobHp0 && damagedMob.customAttack == expMobAtk0,
                "Quái #38 phải scale HP theo D_max & ATK theo H_max");
            damagedMob.hp = expMobHp0 / 2L;

            BossAiManager.BossRuntime silver = BossAiManager.getBossByPlayerId(BossRuntime.BOSS_DUNGEON_ID_BASE + inst.id * 10);
            BossAiManager.BossRuntime buyon = BossAiManager.getBossByPlayerId(BossRuntime.BOSS_DUNGEON_ID_BASE + inst.id * 10 + 4);
            long expSilverHp = DoanhTraiScalingHelper.computeBossHp(0, 100_000L);
            long expSilverAtk = DoanhTraiScalingHelper.computeBossAtk(0, 2_000_000L);
            check(silver != null && buyon != null && silver.actor.maxHp == expSilverHp && silver.currentDame == expSilverAtk
                && buyon.actor.maxHp == DoanhTraiScalingHelper.computeBossHp(4, 100_000L)
                && buyon.currentDame == DoanhTraiScalingHelper.computeBossAtk(4, 2_000_000L),
                "Boss Doanh Trại phải scale HP theo D_max & ATK theo H_max");
            silver.actor.hp = expSilverHp / 2L;

            check(DoanhTraiDungeon.openOrEnter(whale) && whale.mapId == 38 && whale.zoneId == inst.id && inst.peakMaxHp == 2_000_000L,
                "Tháo đồ vào #38 phải giữ nguyên scale cũ 2M/100k");
            check(!DoanhTraiScalingHelper.exceedsPeak(inst, whale), "Chưa mặc lại đồ thì exceedsPeak phải là false");
            whale.maxHp = 4_000_000L; whale.attack = 200_000L;
            check(DoanhTraiScalingHelper.exceedsPeak(inst, whale), "Mặc lại đồ mạnh hơn ở #38 thì exceedsPeak phải là true");
            DoanhTraiDungeon.tick(inst.openedAtMs + 1_000L);
            check(!DoanhTraiScalingHelper.exceedsPeak(inst, whale), "Sau tick đã nâng Peak thì exceedsPeak phải về false");
            check(inst.peakMaxHp == 4_000_000L && inst.peakMaxAtk == 200_000L, "DoanhTraiDungeon.tick phải tự nâng Peak lên 4M / 200k");
            check(untouchedMob.maxHp == DoanhTraiScalingHelper.computeRoomMobHp(0, 200_000L)
                && untouchedMob.hp == untouchedMob.maxHp
                && untouchedMob.customAttack == DoanhTraiScalingHelper.computeRoomMobAtk(0, 4_000_000L),
                "Quái chưa chạm phải tự nâng HP/ATK");
            check(damagedMob.maxHp == expMobHp0 && damagedMob.hp == expMobHp0 / 2L && damagedMob.customAttack == expMobAtk0,
                "Quái đã mất máu KHÔNG được tăng trần hay hồi đầy HP");
            check(buyon.actor.maxHp == DoanhTraiScalingHelper.computeBossHp(4, 200_000L)
                && buyon.actor.hp == buyon.actor.maxHp
                && buyon.currentDame == DoanhTraiScalingHelper.computeBossAtk(4, 4_000_000L),
                "Boss chưa chạm (Buyon) phải tự nâng HP/ATK");
            check(silver.actor.maxHp == expSilverHp && silver.actor.hp == expSilverHp / 2L && silver.currentDame == expSilverAtk,
                "Boss đã mất máu (Silver) KHÔNG được tăng trần hay hồi đầy HP");
        } finally {
            DoanhTraiDungeon.resetAll();
            karin.players.removeIf(pl -> pl != null && pl.username != null && pl.username.startsWith("__mbr_"));
            DoanhTraiDailyStore.setStorageFileForTest(null);
            ClanDataStore.setStoreDirForTest(null, false);
            deleteTree(tmpDir);
            ClanDataStore.loadAll();
        }
    }

    private static void deleteTree(Path dir) {
        if (dir == null || !Files.exists(dir)) return;
        try (var walk = Files.walk(dir)) { walk.sorted(Comparator.reverseOrder()).forEach(p -> { try { Files.deleteIfExists(p); } catch (Exception ignored) {} }); } catch (Exception ignored) {}
    }
}
