package tlr.server;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/**
 * Kiểm thử hồi quy xuyên suốt Chuỗi 42 Nhiệm Vụ (6 Chương, không khóa Level, không Tinh Anh/Thủ Lĩnh), Khóa Cổng & UI.
 */
public final class StoryQuestSmokeTest {
    private StoryQuestSmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("STORY_QUEST_SMOKE_FAIL: " + msg);
    }

    private static void assertCleanText(String s, String ctx) {
        if (s == null) return;
        check(!s.contains("(#") && !s.contains("\u2192") && !s.contains("&") && !s.contains("\u2013"),
            "Cấm ký tự (#, →, &, –) trong [" + ctx + "]: " + s);
        String lo = s.toLowerCase(Locale.ROOT);
        check(!lo.contains("tinh anh") && !lo.contains("thủ lĩnh"),
            "CẤM xuất hiện Tinh Anh hoặc Thủ Lĩnh trong NV chính tuyến [" + ctx + "]: " + s);
        check(!lo.contains("mở giới hạn") && !lo.contains("level tối thiểu"),
            "CẤM ràng buộc Level trong NV chính tuyến [" + ctx + "]: " + s);
    }

    private static boolean hasPortal(int fromMap, int toMap) {
        List<WorldConfig.WaypointSpec> ws = WorldConfig.MAP_WAYPOINTS.get(fromMap);
        if (ws == null) return false;
        for (WorldConfig.WaypointSpec w : ws) if (w.toMapId == toMap) return true;
        return false;
    }

    private static GameWorld.LiveMob mob(int tpl, int variant) {
        GameWorld.LiveMob m = new GameWorld.LiveMob();
        m.templateId = tpl; m.variantId = (byte) variant;
        return m;
    }

    private static void killMany(PlayerAccount p, int mapId, int tpl, int variant, int count) {
        p.mapId = mapId;
        GameWorld.LiveMob m = mob(tpl, variant);
        for (int i = 0; i < count; i++) QuestManager.onMobKilled(p, m);
    }

    private static void killBossPhases(PlayerAccount p, int mapId, String... names) {
        p.mapId = mapId;
        for (int i = 0; i < names.length; i++) QuestManager.onBossPhaseDefeated(p, names[i], i + 1);
    }

    private static void turnIn(PlayerAccount p, int npcId, int nextQ, String msg) {
        check(QuestManager.handleQuestStepOrTurnIn(p, npcId) != null && p.mainQuestId == nextQ, msg);
    }

    private static int findSlot(PlayerAccount.ItemInst[] arr, int tplId) {
        for (int i = 0; i < arr.length; i++) if (arr[i] != null && arr[i].templateId == tplId) return i;
        return -1;
    }

    private static void talkAndSelect(PlayerAccount p, int npcId, String option) {
        NpcDialogueManager.handleNpcTalk(p, npcId);
        int idx = p.lastNpcMenuOpts == null ? -1 : Arrays.asList(p.lastNpcMenuOpts).indexOf(option);
        check(idx >= 0, "NPC #" + npcId + " thiếu tùy chọn '" + option + "'");
        NpcDialogueManager.handleNpcMenuSelect(p, idx);
    }

    private static void assertCollectTurnInBlocked(PlayerAccount p, int tplId, int dropQty, int expStep, int expLeft, int npcId) {
        p.consumeItemFromBag(tplId, dropQty);
        int qBefore = p.mainQuestId;
        long gBefore = p.gold, gmBefore = p.gem, expBefore = p.exp;
        String deny = QuestManager.handleQuestStepOrTurnIn(p, npcId);
        check(deny != null && p.mainQuestId == qBefore && p.mainQuestStep == expStep && p.mainQuestProgress == expLeft
            && p.gold == gBefore && p.gem == gmBefore && p.exp == expBefore,
            "Exploit thiếu #" + tplId + " (step=" + p.mainQuestStep + ", prog=" + p.mainQuestProgress + ") không được trả NV" + qBefore);
        p.addItemToBag(new PlayerAccount.ItemInst(tplId, dropQty));
        QuestManager.onQuestItemPicked(p, tplId);
    }

    public static void verifyAll(Path root) throws Exception {
        check(FeatureFlags.ENABLE_STORY_QUESTS && FeatureFlags.ENABLE_WORLD_BOSSES
            && FeatureFlags.ENABLE_PRIVATE_DUEL_BOSS && FeatureFlags.ENABLE_MYSTERY_CAPSULE
            && FeatureFlags.ENABLE_PETS && FeatureFlags.ENABLE_DOANH_TRAI,
            "FeatureFlags cốt truyện 6 Chương chưa đồng bộ");

        Path srv = root.resolve("Server/src/tlr/server");
        check(Files.readAllLines(srv.resolve("QuestManager.java")).size() <= 240, "QuestManager.java vượt 240 dòng");
        check(Files.readAllLines(srv.resolve("StoryQuestDefinitions.java")).size() <= 380, "StoryQuestDefinitions.java vượt 380 dòng");
        check(Files.readAllLines(srv.resolve("StoryQuestLateDefinitions.java")).size() <= 380, "StoryQuestLateDefinitions.java vượt 380 dòng");
        check(Files.readAllLines(srv.resolve("StoryQuestProgressHandler.java")).size() <= 395, "StoryQuestProgressHandler.java vượt 395 dòng");
        check(Files.readAllLines(srv.resolve("DailyQuestManager.java")).size() <= 190, "DailyQuestManager.java vượt 190 dòng");
        check(Files.readAllLines(srv.resolve("ItemUseManager.java")).size() <= 300, "ItemUseManager.java vượt 300 dòng");
        check(Files.readAllLines(srv.resolve("QuestItemsRamSmokeTest.java")).size() <= 250, "QuestItemsRamSmokeTest.java vượt 250 dòng");
        check(Files.readAllLines(srv.resolve("StoryQuestSmokeTest.java")).size() <= 400, "StoryQuestSmokeTest.java vượt 400 dòng");

        // 1. Quét toàn bộ NV 1..43 trên cả 5 hệ & 5 NV ngày
        for (int cls = 1; cls <= 5; cls++) {
            PlayerAccount scan = new PlayerAccount();
            scan.initCharacter("Scan" + cls, cls);
            for (int q = 1; q <= 43; q++) {
                scan.mainQuestId = q;
                scan.mainQuestStep = 1;
                QuestManager.QuestView base = QuestManager.buildMainQuestView(scan);
                int maxSteps = (base.steps != null) ? base.steps.length : 1;
                for (int st = 1; st <= maxSteps; st++) {
                    scan.mainQuestStep = (q == 3 && st == 5) ? 6 : st;
                    QuestManager.QuestView qv = QuestManager.buildMainQuestView(scan);
                    if (q <= 42) {
                        assertCleanText(qv.title, "Q" + q + " title");
                        assertCleanText(qv.desc, "Q" + q + " desc");
                        for (String[] step : qv.steps) {
                            assertCleanText(step[0], "Q" + q + " stepTitle");
                            assertCleanText(step[1], "Q" + q + " stepHint");
                        }
                    }
                    if (qv.bonusItemId > 0) check(DataMain.ITEMS.containsKey(qv.bonusItemId), "Q" + q + " bonus không tồn tại: " + qv.bonusItemId);
                    if (qv.targetNpcId > 0) {
                        check(DataMain.NPCS.containsKey(qv.targetNpcId), "Q" + q + " NPC không tồn tại: " + qv.targetNpcId);
                        boolean found = WorldConfig.MAP_NPCS.getOrDefault(qv.targetMapId, List.of())
                            .stream().anyMatch(n -> n.npcTemplateId == qv.targetNpcId);
                        check(found, "Q" + q + " step " + st + " thiếu NPC " + qv.targetNpcId + " tại map " + qv.targetMapId);
                    }
                }
            }
        }
        DailyQuestManager.DailyDef[] dailies = DailyQuestManager.getDailyDefs();
        check(dailies.length == 5, "Phải có 5 NV Ngày");

        // 2. Kiểm tra thông lộ trình cổng Karin, Tương Lai (#34) & Ma Giới (#72..#75)
        for (int[] chain : new int[][]{{9,40,41,42,43,16,17,18}, {20,22,21,44,45,46,47,48,34}, {72,73,74,75}}) {
            for (int i = 0; i + 1 < chain.length; i++) check(hasPortal(chain[i], chain[i + 1]), "Thiếu cổng " + chain[i] + " -> " + chain[i + 1]);
        }
        check(hasPortal(16, 19), "Thiếu cổng #16 -> #19 Rừng Karin");
        int[][] mabuDims = {{72, 5120, 1600, 14}, {73, 5120, 1280, 14}, {74, 5120, 1600, 14}, {75, 6580, 1800, 18}};
        String[] mabuDirs = {"072_Cua_Tau_Babidi", "073_Tang_Ham_Ma_Gioi", "074_Phong_Ken_Ma_Bu", "075_Thanh_Dia_Kaio"};
        for (int i = 0; i < mabuDims.length; i++) {
            DataMain.MapDef md = DataMain.MAPS.get(mabuDims[i][0]);
            check(md != null && md.pixelW == mabuDims[i][1] && md.pixelH == mabuDims[i][2], "Sai kích thước map Ma Giới #" + mabuDims[i][0]);
            Path dir = root.resolve("Assets_Game/06_Ban_Do_Map").resolve(mabuDirs[i]);
            for (int k = 1; k <= mabuDims[i][3]; k++) {
                Path png = dir.resolve(String.format("60%02d%02d.png", mabuDims[i][0], k));
                check(Files.isRegularFile(png) && Files.size(png) < 2L * 1024L * 1024L, "Thiếu hoặc quá 2MB: " + png.getFileName());
            }
        }
        check(Math.abs(DataMain.MAPS.get(74).findGroundY(175f) - 517f) < 1f && Math.abs(DataMain.MAPS.get(75).findGroundY(175f) - 438f) < 1f,
            "Điểm đáp cổng #74/#75 phải khớp nền Solid bậc trên");

        // 3. Mô phỏng nhân vật Lv.10 đi xuyên suốt NV 1 -> NV 43 (chứng minh KHÔNG khóa Level!)
        PlayerAccount p = new PlayerAccount();
        p.initCharacter("HeroLv10", 4);
        p.level = 10; p.recalcStats(true);

        check(QuestManager.checkMapGateReason(p, 7) != null && QuestManager.checkMapGateReason(p, 28) != null, "NV 1 phải khóa #7/#28");
        talkAndSelect(p, 2, "Nói chuyện");
        talkAndSelect(p, 20, "Thu hoạch");
        int beanSlot = findSlot(p.bagItems, 193);
        BagEquipManager.handleInventoryAction(p, (byte) 9, beanSlot, 0);
        ItemUseManager.useConsumable(p, beanSlot, 1);
        talkAndSelect(p, 2, "Nói chuyện"); check(p.mainQuestId == 2, "NV1->2");
        killMany(p, 6, 20, 0, 5);
        talkAndSelect(p, 2, "Nói chuyện"); check(p.mainQuestId == 3, "NV2->3");
        NpcDialogueManager.handleNpcTalk(p, 23);
        BagEquipManager.handleInventoryAction(p, (byte) 7, 0, 0);
        BagEquipManager.handleInventoryAction(p, (byte) 0, findSlot(p.bagItems, PlayerAccount.starterEquipIdsForClass(4)[0]), 0);
        StatPointManager.handleUpgradePotential(p, 1);
        talkAndSelect(p, 2, "Nói chuyện"); check(p.mainQuestId == 4, "NV3->4");
        verifyTutorialOutOfOrderFlows();

        // NV 4 -> 8 (Chương 1 mở rộng & thu thập 2 bước NV 7, diệt ngoại ô + Vỏ ốc NV 8)
        killMany(p, 7, 1, 0, 15); turnIn(p, 2, 5, "NV4->5");
        killMany(p, 7, 17, 0, 20); turnIn(p, 2, 6, "NV5->6");
        check(QuestManager.checkMapGateReason(p, 8) == null && QuestManager.checkMapGateReason(p, 9) != null, "NV6 mở #8, khóa #9");
        check(QuestManager.handleQuestStepOrTurnIn(p, 4) != null && p.mainQuestStep == 2, "NV6 B1->2");
        turnIn(p, 11, 7, "NV6->7");

        p.addItemToBag(new PlayerAccount.ItemInst(180, 10)); QuestManager.onQuestItemPicked(p, 180);
        check(p.mainQuestStep == 2, "NV7 đủ #180 phải lên B2");
        ShopManager.handleShopSell(p, findSlot(p.bagItems, 180), (byte) 1);
        check(p.mainQuestStep == 1 && p.mainQuestProgress == 0, "Bán #180 ở B2 phải lùi B1");
        p.addItemToBag(new PlayerAccount.ItemInst(180, 10)); QuestManager.onQuestItemPicked(p, 180);
        p.addItemToBag(new PlayerAccount.ItemInst(181, 10)); QuestManager.onQuestItemPicked(p, 181);
        check(p.mainQuestStep == 3, "NV7 đủ #180 + #181 phải lên B3");
        assertCollectTurnInBlocked(p, 181, 2, 2, 8, 11);
        check(p.mainQuestStep == 3 && QuestManager.handleQuestStepOrTurnIn(p, 11) != null
            && p.mainQuestId == 8 && p.countItemInBag(180) == 0 && p.countItemInBag(181) == 0, "NV7->8");
        check(QuestManager.checkMapGateReason(p, 9) == null && QuestManager.checkMapGateReason(p, 28) == null
            && QuestManager.checkMapGateReason(p, 40) != null, "NV8 mở #9/#28, khóa #40");

        killMany(p, 9, 15, 0, 25);
        check(p.mainQuestStep == 2, "NV8 diệt 25 ngoại ô phải lên B2");
        p.addItemToBag(new PlayerAccount.ItemInst(177, 15)); QuestManager.onQuestItemPicked(p, 177);
        check(p.mainQuestStep == 3, "NV8 đủ 15 #177 phải lên B3");
        BagEquipManager.handleInventoryAction(p, (byte) 6, findSlot(p.bagItems, 177), 0);
        check(p.mainQuestStep == 2 && p.mainQuestProgress == 0, "Cất #177 vào rương phải lùi B2");
        BagEquipManager.handleInventoryAction(p, (byte) 7, findSlot(p.boxItems, 177), 0);
        assertCollectTurnInBlocked(p, 177, 5, 2, 10, 7);
        int expReward8 = FeatureFlags.STRICT_4_EQUIP_SLOTS ? 204 : 248;
        check(QuestManager.handleQuestStepOrTurnIn(p, 7) != null && p.mainQuestId == 9
            && p.countItemInBag(177) == 0 && p.countItemInBag(expReward8) >= 1, "NV8->9");
        for (int mid : new int[]{40, 41, 42, 43, 16, 17, 18, 19}) check(QuestManager.checkMapGateReason(p, mid) == null, "NV9 mở #" + mid);

        // NV 9..11 (Tàu Pảy Pảy 1v1, Raditz 1v1, Rừng Karin)
        check(QuestManager.handleQuestStepOrTurnIn(p, 14) != null && p.mainQuestStep == 2, "NV9 B1->2");
        check(QuestManager.handleQuestStepOrTurnIn(p, 16) != null && p.mainQuestStep == 3, "NV9 B2->3");
        check(QuestManager.handleQuestStepOrTurnIn(p, 14) == null && p.mainQuestStep == 3, "NV9 B3 cấm trả trước khi hạ Tàu Pảy Pảy");
        killBossPhases(p, 16, "Tàu Pảy Pảy");
        check(p.mainQuestStep == 4, "NV9 hạ Tàu Pảy Pảy lên B4");
        turnIn(p, 14, 10, "NV9->10");
        check(QuestManager.handleQuestStepOrTurnIn(p, 18) != null && p.mainQuestStep == 2, "NV10 B1->2");
        killBossPhases(p, 18, "Raditz");
        turnIn(p, 18, 11, "NV10->11");
        killMany(p, 19, 13, 0, 30); turnIn(p, 12, 12, "NV11->12");
        check(QuestManager.checkMapGateReason(p, 23) == null && QuestManager.checkMapGateReason(p, 71) == null, "NV12 mở Fide");

        // Chương 2 (NV 12..18)
        killMany(p, 23, 46, 0, 80); killMany(p, 24, 47, 0, 100); turnIn(p, 12, 13, "NV12->13");
        p.mapId = 24;
        QuestManager.onBossPhaseDefeated(p, "Kuku", 1); check(p.mainQuestStep == 2, "NV13 B1->2 Kuku");
        QuestManager.onBossPhaseDefeated(p, "Mập Đầu Đinh", 1); check(p.mainQuestStep == 3, "NV13 B2->3 ĐĐĐ");
        QuestManager.onBossPhaseDefeated(p, "Rambo", 1); check(p.mainQuestStep == 4, "NV13 B3->4 Rambo");
        turnIn(p, 12, 14, "NV13->14");
        killMany(p, 25, 48, 0, 130); killMany(p, 26, 164, 0, 160); turnIn(p, 12, 15, "NV14->15");
        p.mapId = 26;
        for (String mem : new String[]{"Số 4 (Guldo)", "Số 3 (Recoome)", "Số 2 (Burter)", "Số 1 (Jeice)", "Đội Trưởng Ginyu"}) {
            QuestManager.onBossPhaseDefeated(p, mem, 1);
        }
        check(p.mainQuestStep == 6, "NV15 hạ 5 Ginyu lên B6"); turnIn(p, 12, 16, "NV15->16");
        killMany(p, 27, 165, 0, 180); turnIn(p, 12, 17, "NV16->17");
        killMany(p, 71, 111, 0, 200); killMany(p, 71, 113, 0, 200); turnIn(p, 12, 18, "NV17->18");
        killBossPhases(p, 71, "Fide Cấp 1", "Fide Cấp 2", "Fide Cấp 3"); turnIn(p, 4, 19, "NV18->19");
        check(QuestManager.checkMapGateReason(p, 20) == null && QuestManager.checkMapGateReason(p, 30) == null
            && QuestManager.checkMapGateReason(p, 44) != null, "NV19 mở City/Manta, khóa #44");

        // Chương 3 (NV 19..25)
        killMany(p, 20, 129, 0, 250); turnIn(p, 41, 20, "NV19->20");
        p.mapId = 20; QuestManager.onBossPhaseDefeated(p, "APK 19", 1); QuestManager.onBossPhaseDefeated(p, "APK 20", 1);
        turnIn(p, 41, 21, "NV20->21");
        killMany(p, 22, 131, 0, 300); turnIn(p, 41, 22, "NV21->22");
        killMany(p, 21, 132, 0, 350); turnIn(p, 41, 23, "NV22->23");
        p.mapId = 21; QuestManager.onBossPhaseDefeated(p, "Pic", 1); QuestManager.onBossPhaseDefeated(p, "Poc", 1); QuestManager.onBossPhaseDefeated(p, "King Kong", 1);
        turnIn(p, 41, 24, "NV23->24");
        killMany(p, 33, 65, 0, 400); killMany(p, 29, 170, 0, 400); turnIn(p, 41, 25, "NV24->25");
        killMany(p, 30, 171, 0, 450); killMany(p, 32, 29, 0, 450); turnIn(p, 41, 26, "NV25->26");
        check(p.countItemInBag(316) >= 3 && QuestManager.checkMapGateReason(p, 44) == null && QuestManager.checkMapGateReason(p, 34) != null,
            "NV26 thưởng 3 #316 & mở #44..#48, khóa #34");

        // Chương 4 (NV 26..32, gồm NV 27/30 CSKB & NV 32 #34 Võ đài Xên)
        killMany(p, 44, 82, 0, 450); killMany(p, 45, 83, 0, 450); turnIn(p, 41, 27, "NV26->27");
        for (int i = 0; i < 30; i++) { p.addItemToBag(new PlayerAccount.ItemInst(505, 1)); QuestManager.onQuestItemPicked(p, 505); }
        turnIn(p, 41, 28, "NV27->28"); check(p.countItemInBag(505) == 30, "NV27 không được xóa #505");
        killMany(p, 46, 84, 0, 550); killMany(p, 47, 118, 0, 550); turnIn(p, 41, 29, "NV28->29");
        killBossPhases(p, 47, "Xên Bọ Hung Cấp 1", "Xên Bọ Hung Cấp 2", "Xên Hoàn Thiện"); turnIn(p, 41, 30, "NV29->30");
        for (int i = 0; i < 50; i++) { p.addItemToBag(new PlayerAccount.ItemInst(505, 1)); QuestManager.onQuestItemPicked(p, 505); }
        turnIn(p, 41, 31, "NV30->31"); check(p.countItemInBag(505) == 80, "NV30 không được xóa #505");
        killMany(p, 48, 175, 0, 750); turnIn(p, 41, 32, "NV31->32");
        check(QuestManager.checkMapGateReason(p, 34) == null && QuestManager.checkMapGateReason(p, 54) != null, "NV32 mở #34, khóa #54");
        p.mapId = 47; QuestManager.onBossPhaseDefeated(p, "Xên Hoàn Thiện", 1);
        check(p.mainQuestStep == 1, "Hạ Xên tại #47 không được tính cho NV32 tại #34");
        p.mapId = 34; QuestManager.onBossPhaseDefeated(p, "Xên Hoàn Thiện", 1);
        turnIn(p, 11, 33, "NV32->33"); check(QuestManager.checkMapGateReason(p, 54) == null, "NV33 mở Cold");

        // Chương 5 (NV 33..36 Hành tinh Cold) & Chương 6 (NV 37..42 Ma Giới)
        killMany(p, 54, 156, 0, 600); killMany(p, 52, 163, 0, 700); turnIn(p, 36, 34, "NV33->34");
        killMany(p, 53, 158, 0, 850); killMany(p, 55, 159, 0, 900); turnIn(p, 36, 35, "NV34->35");
        killMany(p, 56, 160, 0, 1_000); turnIn(p, 36, 36, "NV35->36");
        killBossPhases(p, 56, "Cooler", "Cooler Hoàn Thiện"); turnIn(p, 36, 37, "NV36->37");
        check(p.countItemInBag(338) >= 1 && QuestManager.checkMapGateReason(p, 72) == null, "NV37 thưởng #338 & mở Ma Giới #72");

        killMany(p, 72, 148, 0, 900); turnIn(p, 42, 38, "NV37->38");
        killMany(p, 73, 150, 0, 1_000); turnIn(p, 42, 39, "NV38->39");
        p.mapId = 73; QuestManager.onBossPhaseDefeated(p, "Vua Ma Giới Dabura", 1); turnIn(p, 42, 40, "NV39->40");
        killMany(p, 74, 151, 0, 1_200); check(p.mainQuestStep == 2 && p.mainQuestProgress == 0, "NV40 B1->2 reset prog=0");
        killBossPhases(p, 74, "Ma Bư Mập", "Ma Bư Gầy"); check(p.mainQuestStep == 4, "NV40 hạ Ma Bư Mập+Gầy -> B4");
        turnIn(p, 42, 41, "NV40->41");
        killMany(p, 75, 153, 0, 1_400); turnIn(p, 42, 42, "NV41->42");
        killBossPhases(p, 75, "Super Bư", "Kid Bư");
        long gBefore42 = p.gold;
        int barsBefore = p.countItemInBag(175), purpBefore = p.countItemInBag(205);
        turnIn(p, 42, 43, "NV42->43");
        check(p.gold - gBefore42 == 200_000_000L && p.countItemInBag(175) - barsBefore == 3 && p.countItemInBag(205) - purpBefore == 2,
            "NV42 phải thưởng 200M Vàng, 3 Thỏi vàng #175 và 2 Rương tím #205");
        PlayerAccount lv10 = new PlayerAccount(); lv10.initCharacter("LowLv10", 4); lv10.level = 10; lv10.mainQuestId = 43;
        check(QuestManager.checkMapGateReason(lv10, 75) == null && QuestManager.checkMapGateReason(p, 75) == null
            && QuestManager.checkMapGateReason(lv10, 49) != null && QuestManager.checkMapGateReason(lv10, 57) != null
            && QuestManager.checkMapGateReason(lv10, 60) != null,
            "Nhân vật Lv.10 phải đi xuyên suốt tới #75 và vẫn khóa 3 vùng Endgame");

        verifyLegacySyncDailyAndClientUi(root);
        QuestItemsRamSmokeTest.verifyAll(root);
    }

    private static void verifyLegacySyncDailyAndClientUi(Path root) throws Exception {
        int[][] lvlMap = {{1, 6, 1}, {5, 8, 6}, {10, 9, 8}, {16, 23, 12}, {31, 20, 19}, {48, 44, 26}, {61, 54, 33}, {71, 72, 37}};
        for (int[] row : lvlMap) {
            PlayerAccount leg = new PlayerAccount();
            leg.initCharacter("Leg" + row[0], 4);
            leg.level = row[0]; leg.mapId = row[1];
            QuestManager.syncLegacyHighLevelQuestIfUntouched(leg);
            check(leg.mainQuestId == row[2] && QuestManager.checkMapGateReason(leg, leg.mapId) == null,
                "Sync legacy Lv." + row[0] + " mong đợi NV" + row[2] + " nhưng ra NV" + leg.mainQuestId);
        }
        PlayerAccount over = new PlayerAccount();
        over.initCharacter("Clamp99", 1); over.mainQuestId = 99;
        QuestManager.syncLegacyHighLevelQuestIfUntouched(over);
        check(over.mainQuestId == 43, "mainQuestId > 43 phải clamp an toàn về 43");

        PlayerAccount stuck = new PlayerAccount();
        stuck.initCharacter("Stuck12", 4); stuck.level = 12; stuck.mapId = 19;
        QuestManager.syncLegacyHighLevelQuestIfUntouched(stuck);
        check(stuck.mainQuestId >= 9 && QuestManager.checkMapGateReason(stuck, 19) == null, "Acc cũ ở #19 phải tự mở khóa");

        PlayerAccount dp = new PlayerAccount();
        dp.initCharacter("DailyHero", 1); dp.level = 20; dp.recalcStats(true);
        QuestManager.incrementDaily(dp, 0, 100); QuestManager.incrementDaily(dp, 1, 3);
        QuestManager.incrementDaily(dp, 2, 3); QuestManager.incrementDaily(dp, 3, 15); QuestManager.incrementDaily(dp, 4, 2);
        for (int i = 0; i < 5; i++) check(dp.dailyClaimed[i], "NV Ngày #" + (i + 1) + " phải hoàn thành");

        Path cli = root.resolve("Client/patch_src");
        String arrSrc = Files.readString(cli.resolve("arr.java")), arsSrc = Files.readString(cli.resolve("ars.java")), aoaSrc = Files.readString(cli.resolve("aoa.java"));
        check(arrSrc.contains("Nhiệm vụ ngày") && arsSrc.contains("Phần thưởng") && arsSrc.contains("new aee(48)")
            && aoaSrc.contains("k().z()") && aoaSrc.contains("autoOpenedOnce"), "Client UI arr/ars/aoa thiếu chuẩn");
    }

    private static void verifyTutorialOutOfOrderFlows() {
        PlayerAccount q1 = new PlayerAccount();
        q1.initCharacter("EatSkip", 1); q1.mainQuestId = 1; q1.mainQuestStep = 3;
        q1.addItemToBag(new PlayerAccount.ItemInst(193, 2));
        ItemUseManager.useConsumable(q1, 0, 1);
        check(q1.mainQuestStep == 5 && q1.mainQuestProgress == 1, "NV1 ăn thẳng Đậu ở B3 phải lên B5");

        PlayerAccount q3a = new PlayerAccount();
        q3a.initCharacter("EquipAt2", 1); q3a.mainQuestId = 3; q3a.mainQuestStep = 2;
        q3a.addItemToBag(PlayerAccount.createStandardEquipItem(1));
        BagEquipManager.handleInventoryAction(q3a, (byte) 0, 0, 0);
        check(q3a.mainQuestStep == 4 && q3a.mainQuestProgress == 0, "NV3 mặc Áo ở B2 chưa cộng điểm phải lên B4");

        PlayerAccount q3b = new PlayerAccount();
        q3b.initCharacter("AllocFirst", 1);
        StatPointManager.handleUpgradePotential(q3b, 1);
        q3b.mainQuestId = 3; q3b.mainQuestStep = 2;
        q3b.addItemToBag(PlayerAccount.createStandardEquipItem(1));
        BagEquipManager.handleInventoryAction(q3b, (byte) 0, 0, 0);
        check(q3b.mainQuestStep == 6 && q3b.mainQuestProgress == 1, "NV3 đã cộng điểm rồi mặc Áo ở B2 phải lên B6");
    }
}
