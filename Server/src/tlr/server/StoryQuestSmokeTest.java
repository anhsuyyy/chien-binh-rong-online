package tlr.server;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

/**
 * Kiểm thử hồi quy xuyên suốt Chuỗi Nhiệm Vụ 1..36, Khóa Cổng, Đồng Bộ Save Cũ, 5 NV Ngày & Client UI.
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
    }

    private static boolean hasPortal(int fromMap, int toMap) {
        List<WorldConfig.WaypointSpec> ws = WorldConfig.MAP_WAYPOINTS.get(fromMap);
        if (ws == null) return false;
        for (WorldConfig.WaypointSpec w : ws) if (w.toMapId == toMap) return true;
        return false;
    }

    private static GameWorld.LiveMob mob(int tpl, int variant) {
        GameWorld.LiveMob m = new GameWorld.LiveMob();
        m.templateId = tpl;
        m.variantId = (byte) variant;
        return m;
    }

    private static void killMany(PlayerAccount p, int mapId, int tpl, int variant, int count) {
        p.mapId = mapId;
        GameWorld.LiveMob m = mob(tpl, variant);
        for (int i = 0; i < count; i++) QuestManager.onMobKilled(p, m);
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

    private static void assertCollectTurnInBlocked(PlayerAccount p, int tplId, int dropQty, int expectLeft, int npcId) {
        p.consumeItemFromBag(tplId, dropQty);
        int qBefore = p.mainQuestId;
        long gBefore = p.gold, gmBefore = p.gem, expBefore = p.exp;
        String deny = QuestManager.handleQuestStepOrTurnIn(p, npcId);
        check(deny != null && p.mainQuestId == qBefore && p.mainQuestStep == 1 && p.mainQuestProgress == expectLeft
            && p.gold == gBefore && p.gem == gmBefore && p.exp == expBefore,
            "Exploit thiếu item #" + tplId + " (còn " + expectLeft + ") không được cho trả NV" + qBefore);
        p.addItemToBag(new PlayerAccount.ItemInst(tplId, dropQty));
        QuestManager.onQuestItemPicked(p, tplId);
        check(p.mainQuestStep == 2, "Nhặt bù item #" + tplId + " phải mở lại bước trả NV" + qBefore);
    }

    public static void verifyAll(Path root) throws Exception {
        check(FeatureFlags.ENABLE_STORY_QUESTS, "ENABLE_STORY_QUESTS phải bật true");
        check(!DataMain.studioUnlockAllMaps, "studioUnlockAllMaps phải tắt để khóa cổng theo Chương hoạt động");
        check(!FeatureFlags.ENABLE_WORLD_BOSSES && !FeatureFlags.ENABLE_DOANH_TRAI && !FeatureFlags.ENABLE_PETS,
            "Giữ nguyên tắt WorldBoss/DoanhTrại/Đệ tử");

        Path srv = root.resolve("Server").resolve("src").resolve("tlr").resolve("server");
        check(Files.readAllLines(srv.resolve("QuestManager.java")).size() <= 220, "QuestManager.java vượt 220 dòng");
        check(Files.readAllLines(srv.resolve("StoryQuestDefinitions.java")).size() <= 390, "StoryQuestDefinitions.java vượt 390 dòng");
        check(Files.readAllLines(srv.resolve("StoryQuestProgressHandler.java")).size() <= 395, "StoryQuestProgressHandler.java vượt 395 dòng");
        check(Files.readAllLines(srv.resolve("DailyQuestManager.java")).size() <= 190, "DailyQuestManager.java vượt 190 dòng");
        check(Files.readAllLines(srv.resolve("ItemUseManager.java")).size() <= 300, "ItemUseManager.java vượt 300 dòng");
        check(Files.readAllLines(srv.resolve("QuestItemsRamSmokeTest.java")).size() <= 250, "QuestItemsRamSmokeTest.java vượt 250 dòng");

        // 1. Quét toàn bộ NV 1..36 trên cả 5 hệ (Goku, Vegeta, Piccolo, Gohan, Trunks) & 5 NV ngày
        for (int cls = 1; cls <= 5; cls++) {
            PlayerAccount scan = new PlayerAccount();
            scan.initCharacter("Scan" + cls, cls);
            for (int q = 1; q <= 36; q++) {
                scan.mainQuestId = q;
                scan.mainQuestStep = 1;
                QuestManager.QuestView base = QuestManager.buildMainQuestView(scan);
                int maxSteps = (base.steps != null) ? base.steps.length : 1;
                for (int st = 1; st <= maxSteps; st++) {
                    scan.mainQuestStep = (q == 3 && st == 5) ? 6 : st;
                    QuestManager.QuestView qv = QuestManager.buildMainQuestView(scan);
                    assertCleanText(qv.title, "Q" + q + " title");
                    assertCleanText(qv.desc, "Q" + q + " desc");
                    for (String[] step : qv.steps) {
                        assertCleanText(step[0], "Q" + q + " stepTitle");
                        assertCleanText(step[1], "Q" + q + " stepHint");
                    }
                    if (qv.bonusItemId > 0) {
                        check(DataMain.ITEMS.containsKey(qv.bonusItemId), "Q" + q + " bonusItemId không tồn tại: " + qv.bonusItemId);
                    }
                    if (qv.targetNpcId > 0) {
                        check(DataMain.NPCS.containsKey(qv.targetNpcId), "Q" + q + " NPC không tồn tại: " + qv.targetNpcId);
                        boolean foundOnMap = WorldConfig.MAP_NPCS.getOrDefault(qv.targetMapId, List.of())
                            .stream().anyMatch(n -> n.npcTemplateId == qv.targetNpcId);
                        check(foundOnMap, "Q" + q + " step " + st + " NPC " + qv.targetNpcId + " không có ở map " + qv.targetMapId);
                    }
                }
            }
        }
        DailyQuestManager.DailyDef[] dailies = DailyQuestManager.getDailyDefs();
        check(dailies.length == 5, "Phải có đủ 5 NV Ngày");
        for (DailyQuestManager.DailyDef d : dailies) {
            assertCleanText(d.title, "Daily title " + d.id);
            assertCleanText(d.hint, "Daily hint " + d.id);
            check(DataMain.ITEMS.containsKey(d.rewardItemId) && !ForgeConfig.isDeprecatedJunkForgeItem(d.rewardItemId),
                "Daily #" + d.id + " vật phẩm thưởng không hợp lệ: " + d.rewardItemId);
        }

        // 2. Kiểm tra thông lộ trình cổng #9 -> #40..#43 -> #16 -> #17 -> #18 & #16 -> #19
        int[] karinRoute = {9, 40, 41, 42, 43, 16, 17, 18};
        for (int i = 0; i + 1 < karinRoute.length; i++) {
            check(hasPortal(karinRoute[i], karinRoute[i + 1]), "Thiếu cổng " + karinRoute[i] + " -> " + karinRoute[i + 1]);
        }
        check(hasPortal(16, 19), "Thiếu cổng #16 -> #19 Rừng Karin");

        // 3. Mô phỏng đi xuyên suốt NV 1 -> NV 36 (Trái Đất classId=4) + Lính canh tháp #35 + Khóa/mở cổng
        PlayerAccount p = new PlayerAccount();
        p.initCharacter("HeroQuest", 4);
        p.level = 1;
        p.recalcStats(true);

        // Kiểm tra cổng khóa lúc đầu
        check(QuestManager.checkMapGateReason(p, 7) != null && QuestManager.checkMapGateReason(p, 28) != null, "NV 1 phải khóa cổng rời sân nhà");
        // NV 1: Trưởng lão -> thu hoạch Cây đậu -> gán shortcut -> ăn Đậu -> báo cáo Trưởng lão
        talkAndSelect(p, 2, "Nói chuyện");
        check(p.mainQuestId == 1 && p.mainQuestStep == 2, "NV1 B1->2");
        talkAndSelect(p, 20, "Thu hoạch");
        int beanSlot = findSlot(p.bagItems, 193);
        check(p.mainQuestStep == 3 && beanSlot >= 0, "NV1 B2->3 thu hoạch Đậu thần #193");
        BagEquipManager.handleInventoryAction(p, (byte) 9, beanSlot, 0);
        check(p.mainQuestStep == 4 && p.itemShortcuts[0] == beanSlot, "NV1 B3->4 gán phím tắt");
        ItemUseManager.useConsumable(p, beanSlot, 1);
        check(p.mainQuestStep == 5 && p.mainQuestProgress == 1, "NV1 B4->5 ăn Đậu thần");
        talkAndSelect(p, 2, "Nói chuyện");
        check(p.mainQuestId == 2 && p.mainQuestStep == 1, "NV1->NV2");
        // NV 2: 5 Người rơm #20 -> báo cáo Trưởng lão
        killMany(p, 6, 20, 0, 5);
        check(p.mainQuestStep == 2, "NV2 B1->2");
        talkAndSelect(p, 2, "Nói chuyện");
        check(p.mainQuestId == 3 && p.mainQuestStep == 1, "NV2->NV3");
        // NV 3: Rương #23 -> lấy đúng boxItems[0] (giữ boxItems[1..4] gồm Bánh mì #224!) -> mặc Áo -> +1 điểm -> báo cáo
        NpcDialogueManager.handleNpcTalk(p, 23);
        int shirtId = PlayerAccount.starterEquipIdsForClass(4)[0];
        check(p.mainQuestStep == 2 && p.boxItems[0] != null && p.boxItems[0].templateId == shirtId
            && p.boxItems[4] != null && p.boxItems[4].templateId == 224, "NV3 B1->2 mở Rương #23");
        BagEquipManager.handleInventoryAction(p, (byte) 7, 0, 0);
        int shirtSlot = findSlot(p.bagItems, shirtId);
        check(p.mainQuestStep == 3 && shirtSlot >= 0 && p.boxItems[1] != null
            && p.boxItems[4] != null && p.boxItems[4].templateId == 224,
            "NV3 B2->3 chỉ lấy Áo tân thủ, giữ nguyên Bánh mì #224 trong rương");
        BagEquipManager.handleInventoryAction(p, (byte) 0, shirtSlot, 0);
        check(p.mainQuestStep == 4 && p.bodyItems[0] != null, "NV3 B3->4 mặc Áo tân thủ");
        StatPointManager.handleUpgradePotential(p, 1);
        check(p.mainQuestStep == 6 && p.mainQuestProgress == 1, "NV3 B4->6 cộng 1 điểm chỉ số");
        talkAndSelect(p, 2, "Nói chuyện");
        check(p.mainQuestId == 4 && p.mainQuestStep == 1, "NV3->NV4");
        verifyTutorialOutOfOrderFlows();
        check(QuestManager.checkMapGateReason(p, 7) == null && QuestManager.checkMapGateReason(p, 8) != null, "NV4 mở #7, khóa #8");

        // NV 4 -> NV 9
        killMany(p, 7, 1, 0, 15);
        check(QuestManager.handleQuestStepOrTurnIn(p, 2) != null && p.mainQuestId == 5, "NV4->5");
        killMany(p, 7, 17, 0, 20);
        check(QuestManager.handleQuestStepOrTurnIn(p, 2) != null && p.mainQuestId == 6, "NV5->6");
        check(QuestManager.checkMapGateReason(p, 8) == null && QuestManager.checkMapGateReason(p, 9) != null, "NV6 mở #8, khóa #9");
        check(QuestManager.handleQuestStepOrTurnIn(p, 4) != null && p.mainQuestStep == 2, "NV6 B1->2");
        check(QuestManager.handleQuestStepOrTurnIn(p, 11) != null && p.mainQuestId == 7, "NV6->7");

        // NV 7 (10 Thịt heo #180), NV 8 (10 Lông vũ #181) & khóa exploit bán/vứt/cất rương thiếu vật phẩm
        p.addItemToBag(new PlayerAccount.ItemInst(180, 10));
        QuestManager.onQuestItemPicked(p, 180);
        check(p.mainQuestStep == 2, "NV7 đủ 10 Thịt heo phải lên B2");
        ShopManager.handleShopSell(p, findSlot(p.bagItems, 180), (byte) 1);
        check(p.mainQuestStep == 1 && p.mainQuestProgress == 0, "Bán #180 khi ở B2 phải lùi về B1 (0/10)");
        p.addItemToBag(new PlayerAccount.ItemInst(180, 10));
        QuestManager.onQuestItemPicked(p, 180);
        assertCollectTurnInBlocked(p, 180, 3, 7, 4);
        check(QuestManager.handleQuestStepOrTurnIn(p, 4) != null && p.mainQuestId == 8 && p.countItemInBag(180) == 0, "NV7->8");

        p.addItemToBag(new PlayerAccount.ItemInst(181, 10));
        QuestManager.onQuestItemPicked(p, 181);
        BagEquipManager.handleInventoryAction(p, (byte) 3, findSlot(p.bagItems, 181), 0);
        check(p.mainQuestStep == 1 && p.mainQuestProgress == 0, "Vứt #181 ở B2 phải lùi về B1");
        p.addItemToBag(new PlayerAccount.ItemInst(181, 10));
        QuestManager.onQuestItemPicked(p, 181);
        assertCollectTurnInBlocked(p, 181, 1, 9, 11);
        check(QuestManager.handleQuestStepOrTurnIn(p, 11) != null && p.mainQuestId == 9 && p.countItemInBag(181) == 0, "NV8->9");
        killMany(p, 8, 15, 1, 1);
        check(QuestManager.handleQuestStepOrTurnIn(p, 11) != null && p.mainQuestId == 10, "NV9->10");
        check(QuestManager.checkMapGateReason(p, 9) == null && QuestManager.checkMapGateReason(p, 40) == null
            && QuestManager.checkMapGateReason(p, 28) == null && QuestManager.checkMapGateReason(p, 16) != null, "NV10 mở #9/#40/#28");

        // NV 10 (25), NV 11 (30), NV 12 (15 Vỏ ốc #177)
        killMany(p, 9, 15, 0, 25);
        check(QuestManager.handleQuestStepOrTurnIn(p, 4) != null && p.mainQuestId == 11, "NV10->11");
        killMany(p, 40, 9, 0, 30);
        check(QuestManager.handleQuestStepOrTurnIn(p, 7) != null && p.mainQuestId == 12, "NV11->12");
        p.addItemToBag(new PlayerAccount.ItemInst(177, 15));
        QuestManager.onQuestItemPicked(p, 177);
        BagEquipManager.handleInventoryAction(p, (byte) 6, findSlot(p.bagItems, 177), 0);
        check(p.mainQuestStep == 1 && p.mainQuestProgress == 0, "Cất #177 vào rương phải lùi về B1");
        BagEquipManager.handleInventoryAction(p, (byte) 7, findSlot(p.boxItems, 177), 0);
        check(p.mainQuestStep == 2, "Lấy #177 từ rương ra phải phục hồi B2");
        assertCollectTurnInBlocked(p, 177, 5, 10, 7);
        check(QuestManager.handleQuestStepOrTurnIn(p, 7) != null && p.mainQuestId == 13 && p.countItemInBag(177) == 0, "NV12->13");
        for (int mid : new int[]{40, 41, 42, 43, 16, 17, 18, 19}) {
            check(QuestManager.checkMapGateReason(p, mid) == null, "NV13 phải thông toàn tuyến Karin map #" + mid);
        }

        // NV 13 (Bora -> Karin -> Thượng đế) & NV 14 (40 Rừng Karin + 2 Tinh Anh + Lính canh tháp #35 khi !ENABLE_DOANH_TRAI)
        check(QuestManager.handleQuestStepOrTurnIn(p, 14) != null && p.mainQuestStep == 2, "NV13 B1->2");
        check(QuestManager.handleQuestStepOrTurnIn(p, 16) != null && p.mainQuestStep == 3, "NV13 B2->3");
        check(QuestManager.handleQuestStepOrTurnIn(p, 18) != null && p.mainQuestId == 14, "NV13->14");
        killMany(p, 19, 13, 0, 40);
        check(p.mainQuestStep == 2, "NV14 B1->2 sau 40 quái #19");
        killMany(p, 19, 13, 1, 2);
        check(p.mainQuestStep == 3 && QuestManager.isQuestTargetNpc(p, 35), "NV14 B3 target #35");
        p.mapId = 19;
        NpcDialogueManager.handleNpcTalk(p, 35);
        check(p.lastNpcMenuOpts != null && Arrays.asList(p.lastNpcMenuOpts).contains("Báo cáo nhiệm vụ"),
            "Lính canh tháp #35 tại #19 phải hiện 'Báo cáo nhiệm vụ' dù ENABLE_DOANH_TRAI == false");
        check(QuestManager.handleQuestStepOrTurnIn(p, 35) != null && p.mainQuestId == 15, "NV14->15");
        check(QuestManager.checkMapGateReason(p, 23) == null && QuestManager.checkMapGateReason(p, 71) == null, "NV15 mở Fide");

        // NV 15 -> NV 24 (Chiến trường Fide)
        killMany(p, 23, 46, 0, 80); killMany(p, 23, 47, 0, 80);
        check(QuestManager.handleQuestStepOrTurnIn(p, 12) != null && p.mainQuestId == 16, "NV15->16");
        killMany(p, 23, 46, 1, 3);
        check(QuestManager.handleQuestStepOrTurnIn(p, 12) != null && p.mainQuestId == 17, "NV16->17");
        killMany(p, 24, 47, 0, 100); killMany(p, 24, 48, 0, 100);
        check(QuestManager.handleQuestStepOrTurnIn(p, 12) != null && p.mainQuestId == 18, "NV17->18");
        killMany(p, 25, 48, 2, 3);
        check(QuestManager.handleQuestStepOrTurnIn(p, 12) != null && p.mainQuestId == 19, "NV18->19");
        killMany(p, 25, 48, 0, 130); killMany(p, 25, 49, 0, 130);
        check(QuestManager.handleQuestStepOrTurnIn(p, 12) != null && p.mainQuestId == 20, "NV19->20");
        killMany(p, 26, 49, 1, 4);
        check(QuestManager.handleQuestStepOrTurnIn(p, 12) != null && p.mainQuestId == 21, "NV20->21");
        killMany(p, 26, 82, 0, 160); killMany(p, 27, 83, 0, 160);
        check(QuestManager.handleQuestStepOrTurnIn(p, 12) != null && p.mainQuestId == 22, "NV21->22");
        killMany(p, 27, 84, 1, 5);
        check(QuestManager.handleQuestStepOrTurnIn(p, 12) != null && p.mainQuestId == 23, "NV22->23");
        killMany(p, 71, 111, 0, 200); killMany(p, 71, 114, 0, 200);
        check(QuestManager.handleQuestStepOrTurnIn(p, 12) != null && p.mainQuestId == 24, "NV23->24");
        killMany(p, 71, 111, 2, 6);
        check(QuestManager.handleQuestStepOrTurnIn(p, 4) != null && p.mainQuestId == 25, "NV24->25");
        check(QuestManager.checkMapGateReason(p, 20) == null && QuestManager.checkMapGateReason(p, 30) == null
            && QuestManager.checkMapGateReason(p, 47) == null && QuestManager.checkMapGateReason(p, 54) != null, "NV25 mở City/Manta/Vực U Linh");

        // NV 25 -> NV 32
        killMany(p, 20, 27, 0, 300); check(QuestManager.handleQuestStepOrTurnIn(p, 41) != null && p.mainQuestId == 26, "NV25->26");
        killMany(p, 20, 28, 1, 5); check(QuestManager.handleQuestStepOrTurnIn(p, 41) != null && p.mainQuestId == 27, "NV26->27");
        killMany(p, 22, 29, 0, 400); check(QuestManager.handleQuestStepOrTurnIn(p, 41) != null && p.mainQuestId == 28, "NV27->28");
        killMany(p, 21, 30, 2, 6); check(QuestManager.handleQuestStepOrTurnIn(p, 41) != null && p.mainQuestId == 29, "NV28->29");
        killMany(p, 33, 65, 0, 450); killMany(p, 30, 63, 0, 450); check(QuestManager.handleQuestStepOrTurnIn(p, 41) != null && p.mainQuestId == 30, "NV29->30");
        killMany(p, 44, 67, 0, 600); killMany(p, 47, 70, 0, 600); check(QuestManager.handleQuestStepOrTurnIn(p, 41) != null && p.mainQuestId == 31, "NV30->31");
        killMany(p, 47, 70, 1, 8); check(QuestManager.handleQuestStepOrTurnIn(p, 41) != null && p.mainQuestId == 32, "NV31->32");
        killMany(p, 48, 69, 2, 6); check(QuestManager.handleQuestStepOrTurnIn(p, 11) != null && p.mainQuestId == 33, "NV32->33");
        check(QuestManager.checkMapGateReason(p, 54) == null && QuestManager.checkMapGateReason(p, 49) != null, "NV33 mở Cold");

        // NV 33 -> NV 36 (Cold 1,000..1,500 & thưởng mới)
        long gBefore33 = p.gold;
        killMany(p, 54, 126, 0, 1_000); killMany(p, 52, 122, 0, 1_000);
        check(QuestManager.handleQuestStepOrTurnIn(p, 36) != null && p.mainQuestId == 34 && p.gold - gBefore33 == 75_000_000L, "NV33->34");
        long gBefore34 = p.gold;
        killMany(p, 53, 123, 0, 1_200); killMany(p, 56, 127, 0, 1_500);
        check(QuestManager.handleQuestStepOrTurnIn(p, 36) != null && p.mainQuestId == 35 && p.gold - gBefore34 == 95_000_000L, "NV34->35");
        long gBefore35 = p.gold;
        killMany(p, 55, 121, 1, 10);
        check(QuestManager.handleQuestStepOrTurnIn(p, 36) != null && p.mainQuestId == 36 && p.gold - gBefore35 == 120_000_000L, "NV35->36");
        check(QuestManager.checkMapGateReason(p, 49) == null && QuestManager.checkMapGateReason(p, 60) == null, "NV36 mở Kanassa/Vampa");

        // 4. Kiểm tra đồng bộ tài khoản cũ cấp cao (syncLegacyHighLevelQuestIfUntouched)
        int[][] lvlMap = {{1, 6, 1}, {5, 8, 6}, {10, 9, 10}, {16, 23, 15}, {31, 20, 25}, {55, 54, 33}, {66, 60, 36}};
        for (int[] row : lvlMap) {
            PlayerAccount leg = new PlayerAccount();
            leg.initCharacter("Leg" + row[0], 4);
            leg.level = row[0];
            leg.mapId = row[1];
            QuestManager.syncLegacyHighLevelQuestIfUntouched(leg);
            check(leg.mainQuestId == row[2] && QuestManager.checkMapGateReason(leg, leg.mapId) == null,
                "Sync legacy Lv." + row[0] + " mong đợi NV" + row[2] + " nhưng ra NV" + leg.mainQuestId);
        }
        PlayerAccount stuck = new PlayerAccount();
        stuck.initCharacter("Stuck12", 4);
        stuck.level = 12;
        stuck.mapId = 19;
        QuestManager.syncLegacyHighLevelQuestIfUntouched(stuck);
        check(stuck.mainQuestId >= 13 && QuestManager.checkMapGateReason(stuck, 19) == null, "Nhân vật Lv.12 đứng ở #19 phải tự mở khóa không bị kẹt");
        PlayerAccount prog = new PlayerAccount();
        prog.initCharacter("InProg55", 1);
        prog.level = 55; prog.mapId = 54; prog.mainQuestId = 1; prog.mainQuestStep = 2;
        QuestManager.syncLegacyHighLevelQuestIfUntouched(prog);
        check(prog.mainQuestId == 1 && prog.mainQuestStep == 2, "Không ghi đè nhân vật đang làm dở (step > 1)");
        prog.mainQuestStep = 1; prog.mainQuestProgress = 3;
        QuestManager.syncLegacyHighLevelQuestIfUntouched(prog);
        check(prog.mainQuestId == 1 && prog.mainQuestProgress == 3, "Không ghi đè nhân vật đang có progress > 0");

        // 5. Hoàn thành 5/5 Nhiệm vụ Hàng Ngày & chống tăng oan khi đập đồ bị từ chối
        PlayerAccount dp = new PlayerAccount();
        dp.initCharacter("DailyHero", 1);
        dp.level = 20;
        dp.recalcStats(true);
        QuestManager.incrementDaily(dp, 0, 100);
        QuestManager.incrementDaily(dp, 1, 3);
        QuestManager.incrementDaily(dp, 2, 3);
        QuestManager.incrementDaily(dp, 3, 15);
        QuestManager.incrementDaily(dp, 4, 2);
        for (int i = 0; i < 5; i++) check(dp.dailyClaimed[i], "NV Ngày #" + (i + 1) + " phải tự nhận thưởng khi đủ mốc");
        PlayerAccount dp2 = new PlayerAccount();
        dp2.initCharacter("DailyDeny", 1);
        QuestManager.incrementDaily(dp2, 4, 0);
        QuestManager.incrementDaily(dp2, 4, -1);
        dp2.bagItems[0] = PlayerAccount.createStandardEquipItem(1);
        dp2.gold = 0;
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (DataOutputStream dos = new DataOutputStream(bos)) {
            dos.writeByte(0); dos.writeInt(0); dos.writeInt(1);
            dos.writeByte(2);
        }
        try (DataInputStream dis = new DataInputStream(new ByteArrayInputStream(bos.toByteArray()))) {
            ForgeUpgradeManager.handleCmd46(dp2, dis);
            ForgeUpgradeManager.handleCmd46(dp2, dis);
        }
        check(dp2.dailyProgress[4] == 0, "Đập đồ bị từ chối (thiếu vàng/nguyên liệu) không được tăng NV Ngày #5");

        // 6. Kiểm tra UI Nhiệm vụ Client (arr, ars, aoa) đạt chuẩn Bất biến #7 (>= 24pt, chữ đúng & click mở ye.z())
        Path cli = root.resolve("Client").resolve("patch_src");
        List<String> arrLines = Files.readAllLines(cli.resolve("arr.java"));
        List<String> arsLines = Files.readAllLines(cli.resolve("ars.java"));
        String arrSrc = String.join("\n", arrLines);
        String arsSrc = String.join("\n", arsLines);
        String aoaSrc = Files.readString(cli.resolve("aoa.java"));
        check(arrLines.size() <= 80 && arrSrc.contains("Nhiệm vụ ngày") && !arrSrc.contains("Nhiệm hàng ngày"),
            "arr.java phải sửa 'Nhiệm vụ ngày' và <= 80 dòng");
        check(arsLines.size() <= 260 && arsSrc.contains("Phần thưởng") && !arsSrc.contains("Nhận ngẫu nhiên")
                && arsSrc.contains("afz.cf") && arsSrc.contains("new aee(48)") && arsSrc.contains("aeh.g"),
            "ars.java thiếu 'Phần thưởng', null-guard afz.cf, sync cmd=48 hoặc vượt 260 dòng");
        check(aoaSrc.contains("k().z()") && aoaSrc.contains("autoOpenedOnce") && aoaSrc.contains("hasActiveMainQuest"),
            "aoa.java thiếu click mở ye.z() hoặc tự mở hộp 1 lần khi nhận nhiệm vụ chính");
        QuestItemsRamSmokeTest.verifyAll(root);
    }

    private static void verifyTutorialOutOfOrderFlows() {
        // NV 1: ăn thẳng Đậu thần ở bước 3 (quên gán ô phím tắt) vẫn lên bước 5 sẵn sàng báo cáo
        PlayerAccount q1 = new PlayerAccount();
        q1.initCharacter("EatSkip", 1);
        q1.mainQuestId = 1; q1.mainQuestStep = 3;
        q1.addItemToBag(new PlayerAccount.ItemInst(193, 2));
        ItemUseManager.useConsumable(q1, 0, 1);
        check(q1.mainQuestStep == 5 && q1.mainQuestProgress == 1, "NV1 ăn thẳng Đậu ở B3 phải lên B5");

        // NV 3: mặc Áo ngay ở B2 (chưa qua B3), cả trường hợp chưa cộng điểm và đã cộng điểm trước
        PlayerAccount q3a = new PlayerAccount();
        q3a.initCharacter("EquipAt2", 1);
        q3a.mainQuestId = 3; q3a.mainQuestStep = 2;
        q3a.addItemToBag(PlayerAccount.createStandardEquipItem(1));
        BagEquipManager.handleInventoryAction(q3a, (byte) 0, 0, 0);
        check(q3a.mainQuestStep == 4 && q3a.mainQuestProgress == 0, "NV3 mặc Áo ở B2 chưa cộng điểm phải lên B4");

        PlayerAccount q3b = new PlayerAccount();
        q3b.initCharacter("AllocFirst", 1);
        StatPointManager.handleUpgradePotential(q3b, 1);
        q3b.mainQuestId = 3; q3b.mainQuestStep = 2;
        q3b.addItemToBag(PlayerAccount.createStandardEquipItem(1));
        BagEquipManager.handleInventoryAction(q3b, (byte) 0, 0, 0);
        check(q3b.mainQuestStep == 6 && q3b.mainQuestProgress == 1, "NV3 đã cộng điểm trước rồi mặc Áo ở B2 phải lên B6");

        // NV 3: lấy nhầm Bánh mì #224 khi còn Áo trong rương giữ nguyên B2; hết Áo trong rương mới cho qua B3
        PlayerAccount q3c = new PlayerAccount();
        q3c.initCharacter("BreadInBox", 1);
        q3c.mainQuestId = 3; q3c.mainQuestStep = 2;
        BagEquipManager.handleInventoryAction(q3c, (byte) 7, 4, 0);
        check(q3c.mainQuestStep == 2, "Lấy Bánh mì #224 khi còn Áo trong rương không được nhảy sang B3");
        Arrays.fill(q3c.boxItems, 0, 4, null);
        q3c.boxItems[4] = new PlayerAccount.ItemInst(224, 5);
        BagEquipManager.handleInventoryAction(q3c, (byte) 7, 4, 0);
        check(q3c.mainQuestStep == 3, "Lấy vật phẩm khi không còn Áo trong rương phải chuyển sang B3");
    }
}
