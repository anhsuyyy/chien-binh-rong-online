package tlr.server;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Kiểm thử hồi quy hệ thống Boss Thế Giới (1A / 2B / 3B / 4B):
 *  - Cờ FeatureFlags (29/36 Boss mở, bật 2 Broly, khóa 7 Boss Sao Đen)
 *  - Luật 1A Last Hit khóa nhặt đồ 30s đầu & Quest N-Phase chống nhảy cóc
 *  - Tiểu đội tuần tự (STANDBY 0 dame -> TALK_BEFORE)
 *  - Passives/Skills (APK hấp thụ chưởng, Khiên vỡ >1.0x chỉ -1 HP, immuneCc, 7 Xên Con, ssjLevel==0)
 *  - Guard forceSpawn/chat & kiểm tra tĩnh kích thước file/HUD >= 24pt.
 */
public final class WorldBossSmokeTest {
    private WorldBossSmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("WORLD_BOSS_SMOKE_FAIL: " + msg);
    }

    private static PlayerAccount mkPlayer(String name, int classId, int pid, int mapId, int zoneId, float x, float y) {
        PlayerAccount p = new PlayerAccount();
        p.username = "__wb_smoke_" + pid + "__";
        p.initCharacter(name, classId);
        p.playerId = pid;
        p.mapId = mapId;
        p.zoneId = zoneId;
        p.x = x;
        p.y = y;
        p.level = 70;
        for (int sid : WorldConfig.defaultSkillsForClass(classId)) {
            DataMain.SkillTemplateDef st = DataMain.SKILLS.get(sid);
            if (st != null) p.skills.put(sid, st.maxLevel());
        }
        p.recalcStats(true);
        return p;
    }

    public static int verifyAll(Path root) throws Exception {
        int checks = 0;
        checks += verifyFlagsAndRoster();
        checks += verifyLoot1AAndQuestNPhase();
        checks += verifySquadRelayAndPassives();
        checks += verifyDelayedDropSpawnGenGuard();
        checks += verifyCommandGuardsAndStaticSources(root);
        checks += BossAiNroParitySmokeTest.runAll();
        return checks;
    }

    private static int verifyFlagsAndRoster() {
        check(FeatureFlags.ENABLE_WORLD_BOSSES && FeatureFlags.ENABLE_BROLY_BOSSES && FeatureFlags.ENABLE_PETS
            && !FeatureFlags.ENABLE_BLACK_STAR_BOSSES && !FeatureFlags.ENABLE_EVENT_BOSSES
            && !FeatureFlags.ENABLE_ENDGAME_EXPANSION_REGIONS && FeatureFlags.ENABLE_DOANH_TRAI,
            "FeatureFlags Boss Thế Giới không khớp cấu hình chuẩn");
        BossAiManager.initBosses();
        check(WorldConfig.WORLD_BOSSES.size() == 38, "WorldConfig phải giữ đủ 38 spec Boss (hiện tại=" + WorldConfig.WORLD_BOSSES.size() + ")");
        check(GameWorld.ACTIVE_WORLD_BOSSES.size() == 26, "Phải nạp đúng 26/38 Boss theo cờ hiện hành (hiện tại=" + GameWorld.ACTIVE_WORLD_BOSSES.size() + ")");
        int ginyu = 0, apk = 0, pic = 0, bardock = 0;
        boolean hasFide3 = false, hasXen3 = false, hasXenHt = false, hasCooler2 = false, hasEarly = false, hasAndroid21 = false, hasBojack = false, hasMaGioi = false;
        for (WorldConfig.WorldBossSpec bs : WorldConfig.WORLD_BOSSES) {
            if ("BARDOCK".equals(bs.squadKey)) bardock++;
            BossAiManager.BossRuntime rt = BossAiManager.getRuntimeByWorldBossId(bs.id);
            if (BossRuntime.isBlackStarBossSpec(bs) || BossRuntime.isEventBossSpec(bs) || BossRuntime.isEndgameExpansionBossSpec(bs)) {
                check(rt == null && !BossRuntime.isWorldBossSpecEnabled(bs), "Boss khóa cờ không được phép nạp: " + bs.displayName);
                continue;
            }
            check(rt != null && BossRuntime.isWorldBossSpecEnabled(bs), "Boss mở cờ thiếu runtime: " + bs.displayName);
            check(rt.actor.ssjLevel == 0, "Bất biến ssjLevel == 0 bị vi phạm trên " + bs.displayName);
            if ("GINYU".equals(bs.squadKey)) ginyu++;
            else if ("APK_19_20".equals(bs.squadKey)) apk++;
            else if ("PIC_POC_KK".equals(bs.squadKey)) pic++;
            if (bs.displayName.contains("Fide") && rt.phases.size() == 3) hasFide3 = true;
            if (bs.mapId == 47 && bs.displayName.contains("Xên") && rt.phases.size() == 3) hasXen3 = true;
            if (bs.mapId == 34 && bs.summonCellJrAtHalfHp) hasXenHt = true;
            if (bs.mapId == 56 && bs.displayName.contains("Cooler") && rt.phases.size() == 2) hasCooler2 = true;
            if (bs.id == 1 && bs.displayName.contains("Nappa")) hasEarly = true;
            if (bs.mapId == 53 && bs.displayName.contains("Android 21")) hasAndroid21 = true;
            if (bs.mapId == 30 && bs.displayName.contains("Bojack")) hasBojack = true;
            if (bs.mapId == 75 && bs.displayName.contains("Super Bư")) hasMaGioi = true;
        }
        check(ginyu == 5 && apk == 2 && pic == 3 && bardock == 4, "Thiếu thành viên 4 Tiểu đội Boss");
        check(hasFide3 && hasXen3 && hasXenHt && hasCooler2 && hasEarly && hasAndroid21 && hasBojack && hasMaGioi,
            "Thiếu nhóm Boss Cốt truyện / Early / Cold / Bojack / Ma Giới");
        return 8;
    }

    private static int verifyLoot1AAndQuestNPhase() {
        long now = System.currentTimeMillis();
        BossAiManager.BossRuntime fide = findRuntimeByMapAndName(71, "Fide");
        check(fide != null && fide.phases.size() == 3, "Thiếu Fide 3 Phase tại #71");
        GameWorld.ZoneInstance z71 = GameWorld.getZone(71, fide.actor.zoneId);
        List<GameWorld.GroundDrop> beforeDrops = new ArrayList<>(z71.drops.values());
        PlayerAccount killer = mkPlayer("LastHitter", 4, 9201, 71, fide.actor.zoneId, fide.actor.x, fide.actor.y);
        PlayerAccount other = mkPlayer("LootThief", 1, 9202, 71, fide.actor.zoneId, fide.actor.x, fide.actor.y);
        killer.mainQuestId = 18;
        killer.mainQuestStep = 1;
        z71.players.addAll(Arrays.asList(killer, other));
        try {
            synchronized (BossAiManager.BOSS_LOCK) {
                fide.state = BossRuntime.STATE_ACTIVE;
                fide.actor.pkType = 3;
                fide.actor.hp = 50_000L;
                fide.currentPhaseIdx = 0;
                fide.shieldUntilMs = 0L;
            }
            long dmg1 = BossAiManager.applyPlayerHitToBoss(z71, killer, fide, 200_000L, true, 0, now);
            check(dmg1 == 49_999L && fide.actor.hp == 1L && fide.state == BossRuntime.STATE_TRANSFORMING, "Phase 1 chết phải vào TRANSFORMING ở 1 HP");
            check(killer.mainQuestId == 18 && killer.mainQuestStep == 2, "Hạ Fide Phase 1 phải lên đúng bước 2 (cấm nhảy cóc sang 3), actual=" + killer.mainQuestStep);

            // Kiểm tra 1A: đồ rơi thuộc killer 30s đầu, người khác bị chặn, hết 30s nhặt tự do (lọc đúng drop qty=3)
            GameWorld.GroundDrop auroraDrop = null;
            for (GameWorld.GroundDrop d : z71.drops.values()) {
                if (!beforeDrops.contains(d) && d.templateId == ForgeConfig.ITEM_AURORA_STONE && d.quantity == 3) {
                    auroraDrop = d;
                    break;
                }
            }
            check(auroraDrop != null && auroraDrop.ownerPlayerId == killer.playerId, "Đồ rơi Boss phải khóa ownerPlayerId == killer");
            MobDropPickupManager.handlePickItem(other, auroraDrop.dropId);
            check(z71.drops.containsKey(auroraDrop.dropId) && other.countItemInBag(ForgeConfig.ITEM_AURORA_STONE) == 0,
                "Luật 1A: Người khác không được nhặt đồ Boss trong 30s đầu");
            auroraDrop.createdAtMs = now - 31_000L;
            MobDropPickupManager.handlePickItem(other, auroraDrop.dropId);
            check(!z71.drops.containsKey(auroraDrop.dropId) && other.countItemInBag(ForgeConfig.ITEM_AURORA_STONE) == auroraDrop.quantity,
                "Luật 1A: Sau 30s người khác phải nhặt được tự do");

            // Hoàn tất tiến hóa Phase 2 -> Phase 3 qua tick loop (chống nhảy cóc lặp)
            BossAiManager.tickAllBosses(now + 1_200L);
            check(fide.currentPhaseIdx == 1 && fide.state == BossRuntime.STATE_PHASE_TALK && killer.mainQuestStep == 2,
                "Sau tiến hóa Phase 2 không được cộng trùng Quest step");
            BossAiManager.tickAllBosses(now + 5_000L);
            check(fide.state == BossRuntime.STATE_ACTIVE && fide.actor.pkType == 3, "Hết Phase talk phải mở combat Phase 2");
            synchronized (BossAiManager.BOSS_LOCK) { fide.actor.hp = 10_000L; }
            BossAiManager.applyPlayerHitToBoss(z71, killer, fide, 50_000L, true, 0, now + 5_100L);
            check(killer.mainQuestStep == 3, "Hạ Fide Phase 2 phải lên đúng bước 3");
            BossAiManager.tickAllBosses(now + 6_500L);
            BossAiManager.tickAllBosses(now + 10_000L);
            synchronized (BossAiManager.BOSS_LOCK) { fide.actor.hp = 10_000L; }
            BossAiManager.applyPlayerHitToBoss(z71, killer, fide, 50_000L, true, 0, now + 10_200L);
            check(killer.mainQuestStep == 4 && killer.mainQuestProgress == 1, "Hạ Fide Phase 3 phải lên bước 4 sẵn sàng trả NV18");

            // Xên #47 (NV 29) vs Xên Hoàn Thiện #34 (NV 32) & Cooler #56 (NV 36)
            killer.mainQuestId = 29; killer.mainQuestStep = 1; killer.mainQuestProgress = 0; killer.mapId = 34;
            QuestManager.onBossPhaseDefeated(killer, "Xên Hoàn Thiện", 1);
            check(killer.mainQuestStep == 1, "Hạ Xên Hoàn Thiện tại #34 không được làm nhảy bước NV29 tại #47");
            killer.mapId = 47;
            QuestManager.onBossPhaseDefeated(killer, "Xên Bọ Hung Cấp 1", 1);
            QuestManager.onBossPhaseDefeated(killer, "Xên Bọ Hung Cấp 2", 2);
            QuestManager.onBossPhaseDefeated(killer, "Xên Hoàn Thiện", 3);
            check(killer.mainQuestStep == 4 && killer.mainQuestProgress == 1, "NV29 Xên 3 Phase phải lên 1->2->3->4");

            killer.mainQuestId = 36; killer.mainQuestStep = 1; killer.mainQuestProgress = 0; killer.mapId = 56;
            QuestManager.onBossPhaseDefeated(killer, "Cooler", 1);
            check(killer.mainQuestStep == 2, "NV36 Cooler Phase 1 phải lên bước 2");
            QuestManager.onBossPhaseDefeated(killer, "Cooler Hoàn Thiện", 2);
            check(killer.mainQuestStep == 3 && killer.mainQuestProgress == 1, "NV36 Cooler Phase 2 phải lên bước 3");

            // Kiểm tra Boss rớt #102 qty == 3 (100%), Bojack rớt Ngọc + Thỏi vàng
            GameWorld.ZoneInstance zDrop = new GameWorld.ZoneInstance(71, (byte) 4);
            GameWorld.LiveMob fakeBoss = new GameWorld.LiveMob();
            fakeBoss.mobId = 99999; fakeBoss.templateId = 155; fakeBoss.level = 50; fakeBoss.isWorldBoss = true;
            fakeBoss.bossDisplayName = "Fide"; fakeBoss.bossSpecialDrops = new int[]{205};
            int aurora3Cnt = 0, specialCnt = 0;
            for (int r = 0; r < 50; r++) {
                zDrop.drops.clear(); MobDropPickupManager.onMobKilled(zDrop, killer, fakeBoss);
                for (GameWorld.GroundDrop d : zDrop.drops.values()) {
                    if (d.templateId == ForgeConfig.ITEM_AURORA_STONE && d.quantity == 3) aurora3Cnt++;
                    if (d.templateId == 205) specialCnt++;
                }
            }
            check(aurora3Cnt == 50 && specialCnt < 50, "Boss phải rớt #102 qty=3 100% và special < 100%");
            zDrop.drops.clear();
            GameWorld.LiveMob bojack = new GameWorld.LiveMob();
            bojack.mobId = 99997; bojack.templateId = 103; bojack.level = 55; bojack.isWorldBoss = true;
            bojack.bossDisplayName = "Bojack Hủy Diệt"; bojack.bossSpecialDrops = new int[]{489, 175, 205};
            MobDropPickupManager.onMobKilled(zDrop, killer, bojack);
            int bjGem = 0, bjBar = 0;
            for (GameWorld.GroundDrop d : zDrop.drops.values()) { if (d.templateId == 174) bjGem += d.quantity; if (d.templateId == 175) bjBar += d.quantity; }
            check(bjGem >= 22 && bjGem <= 30 && bjBar >= 2 && bjBar <= 3, "Bojack P2 sai Ngọc/Thỏi vàng: " + bjGem + "/" + bjBar);
        } finally {
            z71.players.removeAll(Arrays.asList(killer, other));
            z71.drops.clear();
            BossAiManager.spawnBossIntoWorld(fide, now, false);
        }
        return 9;
    }

    private static int verifySquadRelayAndPassives() {
        long now = System.currentTimeMillis();
        List<BossAiManager.BossRuntime> ginyu = BossSpawnSyncService.getSquadMembers("GINYU");
        check(ginyu.size() == 5, "Tiểu đội GINYU phải đủ 5 người");
        BossAiManager.BossRuntime m4 = ginyu.get(0);
        BossAiManager.BossRuntime m3 = ginyu.get(1);
        check(m3.state == BossRuntime.STATE_SQUAD_STANDBY && m3.actor.pkType == 0, "Số 3 phải chờ ở STATE_SQUAD_STANDBY");

        GameWorld.ZoneInstance zg = GameWorld.getZone(m4.actor.mapId, m4.actor.zoneId);
        PlayerAccount hero = mkPlayer("SquadHero", 4, 9203, zg.mapId, zg.zoneId, m4.actor.x, m4.actor.y);
        PlayerAccount helper = mkPlayer("CcTester", 3, 9204, zg.mapId, zg.zoneId, m4.actor.x, m4.actor.y);
        PlayerAccount xayda = mkPlayer("TroiTester", 1, 9205, zg.mapId, zg.zoneId, m4.actor.x, m4.actor.y);
        zg.players.addAll(Arrays.asList(hero, helper, xayda));
        try {
            long hp3Before = m3.actor.hp;
            long dmgStandby = BossAiManager.applyPlayerHitToBoss(zg, hero, m3, 500_000L, true, 0, now);
            check(dmgStandby == 0L && m3.actor.hp == hp3Before, "Đánh Boss đang STATE_SQUAD_STANDBY phải trả 0 dame");

            synchronized (BossAiManager.BOSS_LOCK) { m4.state = BossRuntime.STATE_ACTIVE; m4.actor.pkType = 3; m4.actor.hp = 5_000L; }
            BossAiManager.applyPlayerHitToBoss(zg, hero, m4, 50_000L, true, 0, now);
            check(m4.state == BossRuntime.STATE_DYING, "Số 4 hết máu phải vào STATE_DYING");
            BossAiManager.tickAllBosses(m4.stateUntilMs + 100L);
            check(m4.state == BossRuntime.STATE_REST && m3.state == BossRuntime.STATE_TALK_BEFORE,
                "Số 4 chết phải chuyển giao Số 3 sang STATE_TALK_BEFORE (actual=" + m3.state + ")");

            // Passive APK 19 hấp thụ chưởng hồi HP
            BossAiManager.BossRuntime apk19 = findRuntimeByMapAndName(20, "APK 19");
            check(apk19 != null && apk19.spec.absorbBeamPct == 100, "Thiếu APK 19 hấp thụ 100% chưởng");
            GameWorld.ZoneInstance z20 = GameWorld.getZone(20, apk19.actor.zoneId);
            synchronized (BossAiManager.BOSS_LOCK) {
                apk19.state = BossRuntime.STATE_ACTIVE; apk19.actor.pkType = 3;
                apk19.actor.hp = apk19.actor.maxHp - 500_000L;
            }
            long apkBefore = apk19.actor.hp;
            long beamRet = BossAiManager.applyPlayerHitToBoss(z20, hero, apk19, 120_000L, false, 0, now, 33, false);
            check(beamRet == 0L && apk19.actor.hp == apkBefore + 118_950L, "APK 19 phải hấp thụ chưởng trả 0 dame và hồi đúng 100% ST thực");

            // Khiên Boss về 1 HP & vỡ khi > MaxHP + immuneCc trên 4 chiêu khống chế
            boolean oldImmune = m3.spec.immuneCc;
            synchronized (BossAiManager.BOSS_LOCK) {
                m3.state = BossRuntime.STATE_ACTIVE; m3.actor.pkType = 3;
                m3.actor.hp = 10_000_000L; m3.actor.maxHp = 10_000_000L;
                m3.shieldUntilMs = now + 10_000L;
                m3.spec.immuneCc = true;
                m3.actor.blindUntilMs = 0L; m3.actor.sleepUntilMs = 0L; m3.actor.socolaUntilMs = 0L; m3.actor.bindUntilMs = 0L;
            }
            try {
                check(BossAiManager.isBossImmuneCc(m3), "isBossImmuneCc phải trả true");
                EarthSkillExecutor.tryExecute(zg, hero, 3, 7, 7, DataMain.SKILLS.get(3).getLevel(7), 0, 0L, 1, m3.actor.playerId, now);
                EarthSkillExecutor.tryExecute(zg, hero, 42, 7, 7, DataMain.SKILLS.get(42).getLevel(7), 0, 0L, 1, m3.actor.playerId, now);
                NamekSkillExecutor.tryExecute(zg, helper, 45, 7, 7, DataMain.SKILLS.get(45).getLevel(7), 0, 0L, 1, m3.actor.playerId, now);
                XaydaSkillExecutor.tryExecute(zg, xayda, 47, 7, 7, DataMain.SKILLS.get(47).getLevel(7), 0, 0L, 1, m3.actor.playerId, now);
                check(m3.actor.blindUntilMs == 0L && m3.actor.sleepUntilMs == 0L && m3.actor.socolaUntilMs == 0L && m3.actor.bindUntilMs == 0L,
                    "immuneCc phải chặn toàn bộ khống chế (TDHS/Thôi miên/Sôcôla/Trói)");

                long s1 = BossAiManager.applyPlayerHitToBoss(zg, hero, m3, 50_000L, true, 0, now);
                check(s1 == 1L && m3.actor.hp == 9_999_999L && m3.shieldUntilMs > now, "Khiên Boss giữ đòn <= MaxHP còn 1 HP");
                long s2 = BossAiManager.applyPlayerHitToBoss(zg, hero, m3, m3.actor.maxHp + 1_000L, true, 0, now);
                check(s2 == 1L && m3.actor.hp == 9_999_998L && m3.shieldUntilMs == 0L, "Đòn > MaxHP làm vỡ khiên nhưng vẫn chỉ trừ 1 HP");
            } finally {
                m3.spec.immuneCc = oldImmune;
            }

            // Xác nhận chuyển Phase xóa sạch 100% debuff/khống chế (TDHS/Trói/Thôi miên/Sôcôla/Mafuba/Berserk) từ Phase trước
            BossAiManager.BossRuntime fideRt = findRuntimeByMapAndName(71, "Fide");
            check(fideRt != null && fideRt.phases.size() >= 2, "Thiếu Fide đa phase tại #71");
            GameWorld.ZoneInstance z71 = GameWorld.getZone(71, fideRt.actor.zoneId);
            synchronized (BossAiManager.BOSS_LOCK) {
                fideRt.currentPhaseIdx = 0;
                fideRt.state = BossRuntime.STATE_ACTIVE; fideRt.actor.pkType = 3;
                fideRt.actor.blindUntilMs = now + 15_000L;
                fideRt.actor.bindUntilMs = now + 15_000L;
                fideRt.actor.sleepUntilMs = now + 15_000L;
                fideRt.actor.socolaUntilMs = now + 30_000L;
                fideRt.actor.socolaBonusPct = 20;
                fideRt.mafubaUntilMs = now + 15_000L;
                fideRt.berserkActive = true;
                fideRt.shieldUntilMs = now + 15_000L;
                BossPhaseDeathManager.triggerNextPhaseEvolutionLocked(z71, fideRt, hero, 0, now);
                check(fideRt.actor.blindUntilMs == 0L && fideRt.actor.bindUntilMs == 0L
                    && fideRt.actor.sleepUntilMs == 0L && fideRt.actor.socolaUntilMs == 0L
                    && fideRt.actor.socolaBonusPct == 0 && fideRt.mafubaUntilMs == 0L
                    && !fideRt.berserkActive && fideRt.shieldUntilMs == 0L,
                    "triggerNextPhaseEvolutionLocked phải xóa sạch toàn bộ debuff/CC phase trước");
                BossPhaseDeathManager.completeNextPhaseEvolutionLocked(z71, fideRt, now + 1000L);
                check(fideRt.currentPhaseIdx == 1 && fideRt.actor.socolaUntilMs == 0L
                    && fideRt.actor.socolaBonusPct == 0 && fideRt.actor.blindUntilMs == 0L,
                    "Boss Phase 2 không được còn dính bất kỳ debuff nào từ Phase 1");
            }

            // Xên Hoàn Thiện 50% HP gọi 7 Xên Con tại #34
            BossAiManager.BossRuntime cellHt = findRuntimeByMapAndName(34, "Xên Hoàn Thiện");
            check(cellHt != null && cellHt.spec.summonCellJrAtHalfHp, "Thiếu Xên Hoàn Thiện tại #34");
            GameWorld.ZoneInstance z34 = GameWorld.getZone(34, cellHt.actor.zoneId);
            synchronized (BossAiManager.BOSS_LOCK) {
                cellHt.state = BossRuntime.STATE_ACTIVE; cellHt.actor.pkType = 3;
                cellHt.actor.hp = cellHt.actor.maxHp / 2L;
                BossPhaseDeathManager.summonSevenCellJuniorsLocked(z34, cellHt, hero, now);
                check(cellHt.state == BossRuntime.STATE_CELL_WAIT_JR
                    && BossPhaseDeathManager.countAliveCellJrMinionsLocked(cellHt.actor.playerId) == 7,
                    "Xên Hoàn Thiện 50% HP phải triệu hồi đủ 7 Xên Con và chờ");
                BossPhaseDeathManager.clearCellJrMinionsForParentLocked(cellHt.actor.playerId);
            }
        } finally {
            zg.players.removeAll(Arrays.asList(hero, helper, xayda));
            zg.drops.clear();
            BossAiManager.initBosses();
        }
        return 8;
    }

    private static int verifyDelayedDropSpawnGenGuard() throws Exception {
        long now = System.currentTimeMillis();
        BossAiManager.BossRuntime nappa = findRuntimeByMapAndName(15, "Nappa");
        check(nappa != null, "Thiếu Nappa tại #15");
        GameWorld.ZoneInstance z15 = GameWorld.getZone(15, nappa.actor.zoneId);
        PlayerAccount killer = mkPlayer("DelayGuard", 1, 9207, 15, nappa.actor.zoneId, nappa.actor.x, nappa.actor.y);
        z15.players.add(killer);
        try {
            int genBefore;
            synchronized (BossAiManager.BOSS_LOCK) {
                nappa.state = BossRuntime.STATE_ACTIVE; nappa.actor.pkType = 3;
                nappa.actor.hp = 1_000L; nappa.shieldUntilMs = 0L; genBefore = nappa.spawnGen;
            }
            BossAiManager.applyPlayerHitToBoss(z15, killer, nappa, 10_000L, true, 80, now);
            check(nappa.state == BossRuntime.STATE_DYING, "Nappa hết HP phải vào STATE_DYING");
            BossAiManager.forceSpawnNow(nappa);
            check(nappa.spawnGen == genBefore + 1 && nappa.actor.hp == nappa.actor.maxHp && nappa.actor.hp > 0L,
                "forceSpawnNow phải tăng spawnGen và hồi đầy HP Boss mới");
            Thread.sleep(160L);
            check(nappa.actor.hp == nappa.actor.maxHp && nappa.actor.hp > 0L && nappa.state != BossRuntime.STATE_DYING,
                "spawnGen guard phải chặn lambda cũ đặt hp = 0 lên Boss mới force-spawn");
        } finally { z15.players.remove(killer); z15.drops.clear(); BossAiManager.spawnBossIntoWorld(nappa, System.currentTimeMillis(), false); }
        return 2;
    }

    private static int verifyCommandGuardsAndStaticSources(Path root) throws Exception {
        WorldConfig.WorldBossSpec brolySpec = null, omegaSpec = null;
        for (WorldConfig.WorldBossSpec bs : WorldConfig.WORLD_BOSSES) {
            if (BossRuntime.isBrolyBossSpec(bs) && brolySpec == null) brolySpec = bs;
            if (BossRuntime.isBlackStarBossSpec(bs) && omegaSpec == null) omegaSpec = bs;
        }
        check(brolySpec != null && omegaSpec != null, "WorldConfig phải giữ spec Broly và Sao Đen");
        check(BossRuntime.isWorldBossSpecEnabled(brolySpec) && !BossRuntime.isWorldBossSpecEnabled(omegaSpec),
            "Guard isWorldBossSpecEnabled phải mở Broly & từ chối Sao Đen");
        BossAiManager.BossRuntime blockedRt = new BossAiManager.BossRuntime(omegaSpec, BossRuntime.createBossPlayerAccount(omegaSpec), new GameWorld.LiveMob());
        BossAiManager.forceSpawnNow(blockedRt);
        check(blockedRt.state == BossRuntime.STATE_REST, "forceSpawnNow phải từ chối Boss Sao Đen bị khóa cờ");
        PlayerAccount admin = mkPlayer("AdminCmd", 1, 9206, 3, (byte) 0, 500f, 300f);
        check(AdminChatCommandManager.handleChatCommand(admin, "/boss broly")
            && AdminChatCommandManager.handleChatCommand(admin, "/boss jiren")
            && AdminChatCommandManager.handleChatCommand(admin, "/boss boss"),
            "Lệnh /boss broly (mở), /boss jiren (khóa) hoặc /boss boss phải xử lý an toàn");
        GameWorld.removeFromCurrentZone(admin, (byte) 0);
        check(BossAiManager.getRuntimeByWorldBossId(brolySpec.id) != null
            && BossAiManager.getRuntimeByWorldBossId(omegaSpec.id) == null, "Lệnh /boss broly phải spawn Broly và /boss Sao Đen giữ null");

        Path srvDir = root.resolve("Server").resolve("src").resolve("tlr").resolve("server");
        try (var stream = Files.list(srvDir)) {
            for (Path p : stream.filter(f -> {
                String n = f.getFileName().toString();
                return (n.startsWith("Boss") && n.endsWith(".java"))
                    || "DoanhTraiBossSpawner.java".equals(n) || "WorldBossSmokeTest.java".equals(n);
            }).toArray(Path[]::new)) {
                long lines = Files.readAllLines(p).size();
                check(lines <= 400, p.getFileName() + " vượt trần 400 dòng: " + lines);
            }
        }
        String pktSrc = Files.readString(srvDir.resolve("BossPacketBroadcaster.java"));
        check(pktSrc.contains("final boolean safeSensor = false;") && pktSrc.contains("out.writeBoolean(safeSensor);"),
            "BossPacketBroadcaster phải khóa cứng safeSensor = false ở cmd=82");

        Path anrPath = root.resolve("Client").resolve("patch_src").resolve("anr.java");
        List<String> anrLines = Files.readAllLines(anrPath);
        String anrSrc = String.join("\n", anrLines);
        check(anrLines.size() <= 280, "anr.java vượt trần 280 dòng: " + anrLines.size());
        check(!anrSrc.contains("fillCircle"), "CẤM dùng Pixmap.fillCircle trong anr.java");
        int bossIdx = anrSrc.indexOf("private void drawBossBar(");
        check(bossIdx > 0, "anr.java thiếu drawBossBar");
        String bossSection = anrSrc.substring(bossIdx);
        check(!bossSection.contains("aeh.e") && bossSection.contains("BOSS_PILL_CRIMSON") && bossSection.contains("UiCrispUtil"),
            "Nhánh Boss anr.java cấm dùng aeh.e và phải dùng BOSS_PILL_CRIMSON + UiCrispUtil");
        Matcher m = Pattern.compile("(?:aeh\\.a|drawCached|setLayout)\\([^;]*?,\\s*(\\d+(?:\\.\\d+)?)f").matcher(bossSection);
        int fontMatches = 0;
        while (m.find()) {
            fontMatches++;
            float sz = Float.parseFloat(m.group(1));
            check(sz >= 24.0f, "Nhánh Boss anr.java có fontSize < 24.0f: " + sz);
        }
        check(fontMatches >= 6, "Thiếu kiểm tra fontSize ở nhánh Boss anr.java");
        String crispSrc = Files.readString(root.resolve("Client").resolve("patch_src").resolve("UiCrispUtil.java"));
        check(crispSrc.contains("implements TextureData")
            && !crispSrc.contains("new Texture(pm)")
            && Pattern.compile("boolean\\s+isManaged\\(\\)\\s*\\{\\s*return\\s+true;").matcher(crispSrc).find()
            && Pattern.compile("boolean\\s+disposePixmap\\(\\)\\s*\\{\\s*return\\s+true;").matcher(crispSrc).find(),
            "UiCrispUtil phải dùng TextureData với isManaged() == true và disposePixmap() == true");
        return 8;
    }

    private static BossAiManager.BossRuntime findRuntimeByMapAndName(int mapId, String namePart) {
        String needle = namePart.toLowerCase(Locale.ROOT);
        for (GameWorld.LiveMob m : GameWorld.ACTIVE_WORLD_BOSSES) {
            if (m.bossMapId == mapId && m.bossDisplayName != null && m.bossDisplayName.toLowerCase(Locale.ROOT).contains(needle)) {
                return BossAiManager.getRuntimeByWorldBossId(m.worldBossId);
            }
        }
        return null;
    }
}
