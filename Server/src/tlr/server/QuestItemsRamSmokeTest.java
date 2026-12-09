package tlr.server;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Kiểm thử thực chiến trong RAM: rơi/nhặt thật #180/#181/#177 trên 3 hành tinh, chống mất đồ khi đầy túi, #162 & #275.
 */
public final class QuestItemsRamSmokeTest {
    private QuestItemsRamSmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("QUEST_ITEMS_RAM_FAIL: " + msg);
    }

    private static void fillBagJunk(PlayerAccount p, int leaveFree) {
        Arrays.fill(p.bagItems, null);
        int fillCount = Math.max(0, p.bagItems.length - leaveFree);
        for (int i = 0; i < fillCount; i++) {
            p.bagItems[i] = PlayerAccount.createStandardEquipItem(1);
        }
    }

    private static int findSlot(PlayerAccount.ItemInst[] arr, int tplId) {
        for (int i = 0; i < arr.length; i++) if (arr[i] != null && arr[i].templateId == tplId) return i;
        return -1;
    }

    private static List<GameWorld.GroundDrop> findDrops(GameWorld.ZoneInstance z, int tplId) {
        List<GameWorld.GroundDrop> out = new ArrayList<>();
        for (GameWorld.GroundDrop d : z.drops.values()) if (d.templateId == tplId) out.add(d);
        return out;
    }

    public static void verifyAll(Path root) throws Exception {
        verifyFlagAdaptiveRewards();
        verifyRealGroundDropsAcross3Planets();
        verifyFullBagProtection();
        verifyQuestSupportAndBattlefieldTicket(root);
        verifyAll5ClassesPlaythroughAndGemParity();
    }

    private static void verifyFlagAdaptiveRewards() {
        PlayerAccount p = new PlayerAccount();
        p.initCharacter("FlagReward", 4);
        int[][] expected = {
            {12, FeatureFlags.STRICT_4_EQUIP_SLOTS ? 204 : 248, 1},
            {14, FeatureFlags.ENABLE_DOANH_TRAI ? 250 : 204, FeatureFlags.ENABLE_DOANH_TRAI ? 2 : 1},
            {22, 275, 2},
            {35, FeatureFlags.ENABLE_PETS ? 338 : 205, FeatureFlags.ENABLE_PETS ? 1 : 3}
        };
        for (int[] row : expected) {
            p.mainQuestId = row[0];
            p.mainQuestStep = 1;
            QuestManager.QuestView qv = QuestManager.buildMainQuestView(p);
            check(qv.bonusItemId == row[1] && qv.bonusItemQty == row[2],
                "NV" + row[0] + " sai thưởng theo FeatureFlags: " + qv.bonusItemId + " x" + qv.bonusItemQty);
        }
    }

    private static void verifyRealGroundDropsAcross3Planets() {
        int[][] cases = {
            {4, 7, 8, 15, 180, 10}, {3, 7, 3, 58, 180, 10}, {1, 7, 13, 26, 180, 10},
            {4, 8, 8, 18, 181, 10}, {3, 8, 3, 21, 181, 10}, {1, 8, 13, 24, 181, 10},
            {4, 12, 28, 91, 177, 15}, {3, 12, 28, 90, 177, 15}, {1, 12, 28, 91, 177, 15}
        };
        for (int[] c : cases) {
            int cls = c[0], qId = c[1], mapId = c[2], mobTpl = c[3], dropTpl = c[4], reqQty = c[5];
            PlayerAccount p = new PlayerAccount();
            p.initCharacter("DropP" + cls + "Q" + qId, cls);
            p.mainQuestId = qId; p.mainQuestStep = 1; p.mainQuestProgress = 0; p.mapId = mapId; p.zoneId = 0;
            GameWorld.ZoneInstance z = GameWorld.getZone(mapId, 0);
            z.drops.clear();
            GameWorld.LiveMob m = new GameWorld.LiveMob();
            m.mobId = 900_000 + cls * 100 + qId; m.templateId = mobTpl; m.level = 12; m.x = 1200f; m.y = 400f;

            for (int tries = 0; tries < 120 && p.countItemInBag(dropTpl) < reqQty; tries++) {
                MobDropPickupManager.onMobKilled(z, p, m);
                for (GameWorld.GroundDrop gd : findDrops(z, dropTpl)) {
                    p.x = gd.x; p.y = gd.y;
                    PickupAntiSpamGuard.onPlayerRemoved(p.playerId);
                    MobDropPickupManager.handlePickItem(p, gd.dropId);
                    check(!z.drops.containsKey(gd.dropId), "Nhặt #" + dropTpl + " phải xóa khỏi mặt đất");
                }
            }
            check(p.countItemInBag(dropTpl) >= reqQty && p.mainQuestStep == 2,
                "Hành tinh class=" + cls + " NV" + qId + " map=" + mapId + " mob=" + mobTpl + " không rơi/nhặt đủ #" + dropTpl);
            z.drops.clear();
            PickupAntiSpamGuard.onPlayerRemoved(p.playerId);
        }
    }

    private static void verifyFullBagProtection() {
        // 1. NV 4 đầy túi hoàn toàn -> chặn trả quest, dọn 1 ô -> nhận #193 x10
        PlayerAccount p = new PlayerAccount();
        p.initCharacter("BagFullStory", 4);
        p.mainQuestId = 4; p.mainQuestStep = 2; p.mainQuestProgress = 1;
        fillBagJunk(p, 0);
        long gBefore = p.gold, gmBefore = p.gem;
        String deny = QuestManager.handleQuestStepOrTurnIn(p, 2);
        check(deny != null && deny.contains("đầy") && p.mainQuestId == 4 && p.gold == gBefore && p.gem == gmBefore,
            "NV4 đầy túi phải bị chặn không mất thưởng và không nhảy quest");
        p.bagItems[0] = null;
        check(QuestManager.handleQuestStepOrTurnIn(p, 2) != null && p.mainQuestId == 5 && p.countItemInBag(193) == 10,
            "Sau khi dọn 1 ô phải trả NV4 và nhận đủ #193 x10");

        // 2. NV 12 đầy túi với 20 #177 -> trừ 15 còn 5 không trống ô -> chặn! Còn đúng 15 -> giải phóng 1 ô -> cho trả & nhận #204
        PlayerAccount p12 = new PlayerAccount();
        p12.initCharacter("BagFullQ12", 4);
        p12.mainQuestId = 12; p12.mainQuestStep = 2; p12.mainQuestProgress = 1;
        fillBagJunk(p12, 1);
        p12.bagItems[39] = new PlayerAccount.ItemInst(177, 20);
        check(QuestManager.handleQuestStepOrTurnIn(p12, 7).contains("đầy") && p12.mainQuestId == 12 && p12.countItemInBag(177) == 20,
            "NV12 dư stack #177 (20>15) khi đầy túi phải chặn không trừ đồ");
        p12.bagItems[39].quantity = 15;
        int q12Reward = FeatureFlags.STRICT_4_EQUIP_SLOTS ? 204 : 248;
        check(QuestManager.handleQuestStepOrTurnIn(p12, 7) != null && p12.mainQuestId == 13
            && p12.countItemInBag(177) == 0 && p12.countItemInBag(q12Reward) == 1,
            "NV12 có đúng 15 #177 phải trừ sạch giải phóng 1 ô và nhận #" + q12Reward);

        // 3. NV 7 đầy túi với 2 ô rời (12+3 -> không trống ô -> chặn; 6+6 -> ô đầu về null trống 1 ô -> nhận #224 x5)
        PlayerAccount p7 = new PlayerAccount();
        p7.initCharacter("BagFullQ7", 4);
        p7.mainQuestId = 7; p7.mainQuestStep = 2; p7.mainQuestProgress = 1;
        fillBagJunk(p7, 2);
        p7.bagItems[38] = new PlayerAccount.ItemInst(180, 12);
        p7.bagItems[39] = new PlayerAccount.ItemInst(180, 3);
        check(QuestManager.handleQuestStepOrTurnIn(p7, 4).contains("đầy") && p7.mainQuestId == 7 && p7.countItemInBag(180) == 15,
            "NV7 đầy túi 2 ô (12+3) không giải phóng ô phải chặn");
        p7.bagItems[38].quantity = 6; p7.bagItems[39].quantity = 6;
        check(QuestManager.handleQuestStepOrTurnIn(p7, 4) != null && p7.mainQuestId == 8
            && p7.countItemInBag(180) == 2 && p7.countItemInBag(224) == 5,
            "NV7 đầy túi 2 ô (6+6) phải xóa ô đầu giải phóng 1 ô và nhận #224 x5");

        // 3b. NV 13 bước 3 (Thượng đế #18) đầy túi -> chặn không mất #237 x2; dọn 1 ô -> nhận #237 x2 & +15 Ngọc
        PlayerAccount p13 = new PlayerAccount();
        p13.initCharacter("BagFullQ13", 4);
        p13.mainQuestId = 13; p13.mainQuestStep = 3; fillBagJunk(p13, 0);
        check(QuestManager.handleQuestStepOrTurnIn(p13, 18).contains("đầy") && p13.mainQuestId == 13, "NV13 B3 đầy túi phải chặn");
        p13.bagItems[0] = null; long gm13 = p13.gem;
        check(QuestManager.handleQuestStepOrTurnIn(p13, 18) != null && p13.mainQuestId == 14
            && p13.countItemInBag(237) == 2 && p13.gem - gm13 == 15L, "NV13 B3 dọn 1 ô phải nhận #237 x2 & +15 Ngọc");

        // 4. NV Hàng Ngày khi đầy túi -> thưởng tự chuyển & cộng dồn vào p.boxItems
        PlayerAccount dp = new PlayerAccount();
        dp.initCharacter("BagFullDaily", 1);
        fillBagJunk(dp, 0);
        Arrays.fill(dp.boxItems, null);
        QuestManager.incrementDaily(dp, 0, 100);
        check(dp.dailyClaimed[0] && findSlot(dp.boxItems, 195) >= 0 && dp.boxItems[findSlot(dp.boxItems, 195)].quantity == 5,
            "NV Ngày #1 đầy túi phải chuyển #195 x5 vào Rương đồ");
        dp.boxItems[10] = new PlayerAccount.ItemInst(102, 2);
        QuestManager.incrementDaily(dp, 3, 15);
        check(dp.dailyClaimed[3] && dp.boxItems[10].quantity == 4,
            "NV Ngày #4 đầy túi phải cộng dồn #102 vào stack sẵn có trong Rương đồ");
    }

    private static void verifyQuestSupportAndBattlefieldTicket(Path root) throws Exception {
        // 1. #162 stack 2 khi túi đầy tại NV 4 -> bị chặn an toàn; stack 1 -> giải phóng ô -> qua NV 5
        PlayerAccount p = new PlayerAccount();
        p.initCharacter("Support162", 4);
        p.mainQuestId = 4; p.mainQuestStep = 1;
        fillBagJunk(p, 1);
        p.bagItems[39] = new PlayerAccount.ItemInst(162, 2);
        ItemUseManager.useConsumable(p, 39, 1);
        check(p.mainQuestId == 4 && p.bagItems[39] != null && p.bagItems[39].quantity == 2,
            "Dùng #162 (stack 2) khi đầy túi phải bị chặn an toàn");
        p.bagItems[39].quantity = 1;
        long gm4 = p.gem;
        ItemUseManager.useConsumable(p, 39, 1);
        check(p.mainQuestId == 5 && p.gem - gm4 == 15L && p.countItemInBag(193) == 10 && p.countItemInBag(162) == 0,
            "Dùng #162 (stack 1) phải giải phóng 1 ô, qua NV5, +15 Ngọc & +10 Đậu");

        // 2. #162 dọn vật phẩm thu thập dở ở NV 7, cộng 25 Ngọc ở NV 3, và không trừ tại NV 36
        PlayerAccount p7 = new PlayerAccount(); p7.initCharacter("SupportQ7", 4);
        p7.mainQuestId = 7; p7.mainQuestStep = 1; p7.addItemToBag(new PlayerAccount.ItemInst(180, 6));
        ItemUseManager.useConsumable(p7, p7.addItemToBag(new PlayerAccount.ItemInst(162, 1)), 1);
        check(p7.mainQuestId == 8 && p7.countItemInBag(180) == 0 && p7.countItemInBag(224) == 5,
            "Dùng #162 tại NV7 phải dọn #180 và nhận thưởng #224");
        p7.mainQuestId = 3; p7.mainQuestStep = 1; long gm3 = p7.gem;
        ItemUseManager.useConsumable(p7, p7.addItemToBag(new PlayerAccount.ItemInst(162, 1)), 1);
        check(p7.mainQuestId == 4 && p7.gem - gm3 == 25L, "Dùng #162 tại NV3 phải cộng 25 Ngọc");
        p7.mainQuestId = 36;
        ItemUseManager.useConsumable(p7, p7.addItemToBag(new PlayerAccount.ItemInst(162, 1)), 1);
        check(p7.mainQuestId == 36 && p7.countItemInBag(162) == 1, "Tại NV36 không được tiêu tốn #162");

        // 3. #275 Vé chiến trường, #250 & vật phẩm thu thập #180 trong ItemUseManager
        p7.mainQuestId = 35; p7.mapId = 28; p7.hp = p7.maxHp;
        int s275 = p7.addItemToBag(new PlayerAccount.ItemInst(275, 2));
        ItemUseManager.useConsumable(p7, s275, 1);
        check(p7.mapId == 28 && p7.bagItems[s275].quantity == 2, "Dùng #275 trước NV36 phải bị chặn không mất vé");
        p7.mainQuestId = 36; p7.hp = 0; ItemUseManager.useConsumable(p7, s275, 1);
        check(p7.mapId == 28 && p7.bagItems[s275].quantity == 2, "Dùng #275 khi HP=0 phải bị chặn");
        p7.hp = p7.maxHp; ItemUseManager.useConsumable(p7, s275, 1);
        check(p7.mapId == 49 && p7.bagItems[s275].quantity == 1, "Dùng #275 ở NV36 phải trừ 1 vé và bay sang Map #49");
        GameWorld.getZone(49, p7.zoneId).players.remove(p7);
        int s250 = p7.addItemToBag(new PlayerAccount.ItemInst(250, 1)), s180 = p7.addItemToBag(new PlayerAccount.ItemInst(180, 1));
        ItemUseManager.useConsumable(p7, s250, 1); ItemUseManager.useConsumable(p7, s180, 1);
        check(p7.bagItems[s250] != null && p7.bagItems[s180] != null, "Dùng #250 (chưa mở cờ) hoặc #180 không được trừ item");

        // 4. Client amc.java dùng thẳng 1 cái/lần (không bật popup Số lượng / atq.be) cho #162 & #275 (iType == 38)
        String amcSrc = Files.readString(root.resolve("Client").resolve("patch_src").resolve("amc.java"));
        check(amcSrc.contains("canUseConsumable") && amcSrc.contains("tplId == 162")
                && amcSrc.contains("tplId == 275") && amcSrc.contains("iType == 38")
                && amcSrc.contains("adz.a().c(chosen.b, 1)"),
            "Client/patch_src/amc.java chưa khóa dùng 1 cái/lần cho #162 và #275 (iType==38)");
        ItemUseManager.useConsumable(p7, -1, 5);
        ItemUseManager.useConsumable(p7, 99, 5);
    }

    private static void kill(PlayerAccount p, int mapId, int tpl, int var, int cnt) {
        p.mapId = mapId; GameWorld.LiveMob m = new GameWorld.LiveMob(); m.templateId = tpl; m.variantId = (byte) var;
        for (int i = 0; i < cnt; i++) QuestManager.onMobKilled(p, m);
    }

    private static void verifyAll5ClassesPlaythroughAndGemParity() {
        for (int cls = 1; cls <= 5; cls++) {
            PlayerAccount pn = new PlayerAccount(); pn.initCharacter("PlayN" + cls, cls);
            boolean xd = WorldConfig.isXaydaClass(cls), nm = WorldConfig.isNamekClass(cls);
            int hm = WorldConfig.homeMapForClass(cls), t1 = QuestManager.tier1MapFor(cls), vm = QuestManager.villageMapFor(cls);
            int el = QuestManager.elderNpcFor(cls), sh = QuestManager.villageShopNpcFor(cls), sp = QuestManager.villageShipNpcFor(cls), ld = QuestManager.villageLeaderNpcFor(cls);
            QuestManager.handleQuestStepOrTurnIn(pn, el); pn.mainQuestStep = 5; QuestManager.handleQuestStepOrTurnIn(pn, el);
            kill(pn, hm, 20, 0, 5); QuestManager.handleQuestStepOrTurnIn(pn, el);
            pn.mainQuestStep = 6; QuestManager.handleQuestStepOrTurnIn(pn, el);
            kill(pn, t1, xd ? 14 : nm ? 2 : 1, 0, 15); QuestManager.handleQuestStepOrTurnIn(pn, el);
            kill(pn, t1, xd ? 25 : nm ? 19 : 17, 0, 20); QuestManager.handleQuestStepOrTurnIn(pn, el);
            QuestManager.handleQuestStepOrTurnIn(pn, sh); QuestManager.handleQuestStepOrTurnIn(pn, sp);
            pn.addItemToBag(new PlayerAccount.ItemInst(180, 10)); QuestManager.onQuestItemPicked(pn, 180); QuestManager.handleQuestStepOrTurnIn(pn, sh);
            pn.addItemToBag(new PlayerAccount.ItemInst(181, 10)); QuestManager.onQuestItemPicked(pn, 181); QuestManager.handleQuestStepOrTurnIn(pn, sp);
            kill(pn, vm, xd ? 24 : nm ? 21 : 18, 1, 1); QuestManager.handleQuestStepOrTurnIn(pn, ld);
            kill(pn, xd ? 14 : nm ? 4 : 9, 15, 0, 25); QuestManager.handleQuestStepOrTurnIn(pn, sh);
            kill(pn, xd ? 15 : nm ? 5 : 10, 15, 0, 30); QuestManager.handleQuestStepOrTurnIn(pn, 7);
            pn.addItemToBag(new PlayerAccount.ItemInst(177, 15)); QuestManager.onQuestItemPicked(pn, 177); QuestManager.handleQuestStepOrTurnIn(pn, 7);
            QuestManager.handleQuestStepOrTurnIn(pn, 14); QuestManager.handleQuestStepOrTurnIn(pn, 16); QuestManager.handleQuestStepOrTurnIn(pn, 18);
            kill(pn, 19, 13, 0, 40); kill(pn, 19, 13, 1, 2); QuestManager.handleQuestStepOrTurnIn(pn, 35);
            PlayerAccount ps = new PlayerAccount(); ps.initCharacter("PlayS" + cls, cls);
            int s = ps.addItemToBag(new PlayerAccount.ItemInst(162, 36));
            for (int q = 1; q <= 14; q++) BagEquipManager.handleInventoryAction(ps, (byte) 2, s, 5);
            check(pn.mainQuestId == 15 && ps.mainQuestId == 15 && pn.gem == ps.gem, "Lệch Ngọc cls=" + cls + " NV1..14: " + pn.gem + " vs " + ps.gem);
            for (int q = 15; q <= 35; q++) BagEquipManager.handleInventoryAction(ps, (byte) 2, s, 3);
            check(ps.mainQuestId == 36 && ps.gem == 1255L && ps.bagItems[s].quantity == 1, "Sai mốc #162 NV1..36 cls=" + cls);
        }
    }
}
