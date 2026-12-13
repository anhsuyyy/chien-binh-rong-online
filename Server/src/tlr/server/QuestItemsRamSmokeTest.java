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
        for (int i = 0; i < fillCount; i++) p.bagItems[i] = PlayerAccount.createStandardEquipItem(1);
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
            {8, FeatureFlags.STRICT_4_EQUIP_SLOTS ? 204 : 248, 1},
            {25, 316, 3},
            {36, FeatureFlags.ENABLE_PETS ? 338 : 205, FeatureFlags.ENABLE_PETS ? 1 : 3},
            {42, 175, 3}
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
            {4, 7, 1, 8, 15, 180, 10}, {3, 7, 1, 3, 58, 180, 10}, {1, 7, 1, 13, 26, 180, 10},
            {4, 7, 2, 8, 18, 181, 10}, {3, 7, 2, 3, 21, 181, 10}, {1, 7, 2, 13, 24, 181, 10},
            {4, 8, 2, 10, 91, 177, 15}, {3, 8, 2, 10, 11, 177, 15}, {1, 8, 2, 10, 91, 177, 15}
        };
        for (int[] c : cases) {
            int cls = c[0], qId = c[1], step = c[2], mapId = c[3], mobTpl = c[4], dropTpl = c[5], reqQty = c[6];
            PlayerAccount p = new PlayerAccount();
            p.initCharacter("DropP" + cls + "Q" + qId, cls);
            p.mainQuestId = qId; p.mainQuestStep = step; p.mainQuestProgress = 0; p.mapId = mapId; p.zoneId = 0;
            if (qId == 7 && step == 2) p.addItemToBag(new PlayerAccount.ItemInst(180, 10));
            GameWorld.ZoneInstance z = GameWorld.getZone(mapId, 0);
            z.drops.clear();
            GameWorld.LiveMob m = new GameWorld.LiveMob();
            m.mobId = 900_000 + cls * 100 + qId * 10 + step; m.templateId = mobTpl; m.level = 12; m.x = 1200f; m.y = 400f;

            for (int tries = 0; tries < 120 && p.countItemInBag(dropTpl) < reqQty; tries++) {
                MobDropPickupManager.onMobKilled(z, p, m);
                for (GameWorld.GroundDrop gd : findDrops(z, dropTpl)) {
                    p.x = gd.x; p.y = gd.y;
                    PickupAntiSpamGuard.onPlayerRemoved(p.playerId);
                    MobDropPickupManager.handlePickItem(p, gd.dropId);
                    check(!z.drops.containsKey(gd.dropId), "Nhặt #" + dropTpl + " phải xóa khỏi mặt đất");
                }
            }
            check(p.countItemInBag(dropTpl) >= reqQty && p.mainQuestStep == step + 1,
                "Hành tinh class=" + cls + " NV" + qId + "B" + step + " map=" + mapId + " mob=" + mobTpl + " không rơi/nhặt đủ #" + dropTpl);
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

        // 2. NV 8 đầy túi với 20 #177 -> trừ 15 còn 5 không trống ô -> chặn! Còn đúng 15 -> giải phóng 1 ô -> cho trả & nhận #248/#204
        PlayerAccount p8 = new PlayerAccount();
        p8.initCharacter("BagFullQ8", 4);
        p8.mainQuestId = 8; p8.mainQuestStep = 3; p8.mainQuestProgress = 1;
        fillBagJunk(p8, 1);
        p8.bagItems[39] = new PlayerAccount.ItemInst(177, 20);
        check(QuestManager.handleQuestStepOrTurnIn(p8, 7).contains("đầy") && p8.mainQuestId == 8 && p8.countItemInBag(177) == 20,
            "NV8 dư stack #177 (20>15) khi đầy túi phải chặn không trừ đồ");
        p8.bagItems[39].quantity = 15;
        int q8Reward = FeatureFlags.STRICT_4_EQUIP_SLOTS ? 204 : 248;
        check(QuestManager.handleQuestStepOrTurnIn(p8, 7) != null && p8.mainQuestId == 9
            && p8.countItemInBag(177) == 0 && p8.countItemInBag(q8Reward) == 1,
            "NV8 có đúng 15 #177 phải trừ sạch giải phóng 1 ô và nhận #" + q8Reward);

        // 3. NV 7 đầy túi với #180 (10) & #181 (10)
        PlayerAccount p7 = new PlayerAccount();
        p7.initCharacter("BagFullQ7", 4);
        p7.mainQuestId = 7; p7.mainQuestStep = 3; p7.mainQuestProgress = 1;
        fillBagJunk(p7, 3);
        p7.bagItems[37] = new PlayerAccount.ItemInst(180, 12);
        p7.bagItems[38] = new PlayerAccount.ItemInst(181, 12);
        p7.bagItems[39] = PlayerAccount.createStandardEquipItem(1);
        check(QuestManager.handleQuestStepOrTurnIn(p7, 11).contains("đầy") && p7.mainQuestId == 7,
            "NV7 đầy túi khi #180/#181 không giải phóng ô phải chặn");
        p7.bagItems[37].quantity = 10;
        check(QuestManager.handleQuestStepOrTurnIn(p7, 11) != null && p7.mainQuestId == 8
            && p7.countItemInBag(180) == 0 && p7.countItemInBag(181) == 2 && p7.countItemInBag(224) == 5,
            "NV7 giải phóng ô từ #180 phải cho trả và nhận #224 x5");

        // 4. NV 42 thưởng kép (#175 x3 + #205 x2): chỉ 1 ô trống phải chặn; 2 ô trống mới cho trả
        PlayerAccount p42 = new PlayerAccount();
        p42.initCharacter("BagFullQ42", 4);
        p42.mainQuestId = 42; p42.mainQuestStep = 3; p42.mainQuestProgress = 1;
        fillBagJunk(p42, 1);
        check(QuestManager.handleQuestStepOrTurnIn(p42, 42).contains("đầy") && p42.mainQuestId == 42,
            "NV42 chỉ trống 1 ô phải chặn để không mất #205 x2");
        p42.bagItems[0] = null;
        check(QuestManager.handleQuestStepOrTurnIn(p42, 42) != null && p42.mainQuestId == 43
            && p42.countItemInBag(175) == 3 && p42.countItemInBag(205) == 2,
            "NV42 đủ 2 ô trống phải nhận đủ #175 x3 và #205 x2");

        // 5. NV Hàng Ngày khi đầy túi -> thưởng tự chuyển & cộng dồn vào p.boxItems
        PlayerAccount dp = new PlayerAccount();
        dp.initCharacter("BagFullDaily", 1);
        fillBagJunk(dp, 0);
        Arrays.fill(dp.boxItems, null);
        QuestManager.incrementDaily(dp, 0, 100);
        check(dp.dailyClaimed[0] && findSlot(dp.boxItems, 195) >= 0 && dp.boxItems[findSlot(dp.boxItems, 195)].quantity == 5,
            "NV Ngày #1 đầy túi phải chuyển #195 x5 vào Rương đồ");
    }

    private static void verifyQuestSupportAndBattlefieldTicket(Path root) throws Exception {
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

        PlayerAccount p7 = new PlayerAccount(); p7.initCharacter("SupportQ7", 4);
        p7.mainQuestId = 7; p7.mainQuestStep = 1;
        p7.addItemToBag(new PlayerAccount.ItemInst(180, 6)); p7.addItemToBag(new PlayerAccount.ItemInst(181, 4));
        ItemUseManager.useConsumable(p7, p7.addItemToBag(new PlayerAccount.ItemInst(162, 1)), 1);
        check(p7.mainQuestId == 8 && p7.countItemInBag(180) == 0 && p7.countItemInBag(181) == 0 && p7.countItemInBag(224) == 5,
            "Dùng #162 tại NV7 phải dọn #180/#181 và nhận thưởng #224");
        p7.mainQuestId = 43;
        ItemUseManager.useConsumable(p7, p7.addItemToBag(new PlayerAccount.ItemInst(162, 1)), 1);
        check(p7.mainQuestId == 43 && p7.countItemInBag(162) == 1, "Tại NV43 không được tiêu tốn #162");

        // #275 khóa khi !ENABLE_ENDGAME_EXPANSION_REGIONS
        int s275 = p7.addItemToBag(new PlayerAccount.ItemInst(275, 2));
        p7.mapId = 28; p7.hp = p7.maxHp;
        ItemUseManager.useConsumable(p7, s275, 1);
        check(p7.mapId == 28 && p7.bagItems[s275].quantity == 2, "Khi khóa Endgame phải chặn #275 không trừ vé");

        String amcSrc = Files.readString(root.resolve("Client/patch_src/amc.java"));
        check(amcSrc.contains("canUseConsumable") && amcSrc.contains("tplId == 162")
                && amcSrc.contains("tplId == 275") && amcSrc.contains("iType == 38")
                && amcSrc.contains("adz.a().c(chosen.b, 1)"),
            "Client/patch_src/amc.java chưa khóa dùng 1 cái/lần cho #162 và #275 (iType==38)");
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
            int el = QuestManager.elderNpcFor(cls), sh = QuestManager.villageShopNpcFor(cls), sp = QuestManager.villageShipNpcFor(cls);
            QuestManager.handleQuestStepOrTurnIn(pn, el); pn.mainQuestStep = 5; QuestManager.handleQuestStepOrTurnIn(pn, el);
            kill(pn, hm, 20, 0, 5); QuestManager.handleQuestStepOrTurnIn(pn, el);
            pn.mainQuestStep = 6; QuestManager.handleQuestStepOrTurnIn(pn, el);
            kill(pn, t1, xd ? 14 : nm ? 2 : 1, 0, 15); QuestManager.handleQuestStepOrTurnIn(pn, el);
            kill(pn, t1, xd ? 25 : nm ? 19 : 17, 0, 20); QuestManager.handleQuestStepOrTurnIn(pn, el);
            QuestManager.handleQuestStepOrTurnIn(pn, sh); QuestManager.handleQuestStepOrTurnIn(pn, sp);
            pn.addItemToBag(new PlayerAccount.ItemInst(180, 10)); QuestManager.onQuestItemPicked(pn, 180);
            pn.addItemToBag(new PlayerAccount.ItemInst(181, 10)); QuestManager.onQuestItemPicked(pn, 181);
            QuestManager.handleQuestStepOrTurnIn(pn, sp);
            kill(pn, xd ? 14 : nm ? 4 : 9, 15, 0, 25);
            pn.addItemToBag(new PlayerAccount.ItemInst(177, 15)); QuestManager.onQuestItemPicked(pn, 177);
            QuestManager.handleQuestStepOrTurnIn(pn, 7);
            QuestManager.handleQuestStepOrTurnIn(pn, 14); QuestManager.handleQuestStepOrTurnIn(pn, 16);
            pn.mapId = 16; QuestManager.onBossPhaseDefeated(pn, "Tàu Pảy Pảy", 1); QuestManager.handleQuestStepOrTurnIn(pn, 14);
            QuestManager.handleQuestStepOrTurnIn(pn, 18); pn.mapId = 18; QuestManager.onBossPhaseDefeated(pn, "Raditz", 1); QuestManager.handleQuestStepOrTurnIn(pn, 18);
            kill(pn, 19, 13, 0, 30); QuestManager.handleQuestStepOrTurnIn(pn, 12);

            PlayerAccount ps = new PlayerAccount(); ps.initCharacter("PlayS" + cls, cls);
            int s = ps.addItemToBag(new PlayerAccount.ItemInst(162, 43));
            for (int q = 1; q <= 11; q++) BagEquipManager.handleInventoryAction(ps, (byte) 2, s, 5);
            check(pn.mainQuestId == 12 && ps.mainQuestId == 12 && pn.gem == ps.gem, "Lệch Ngọc cls=" + cls + " NV1..11: " + pn.gem + " vs " + ps.gem);
            for (int q = 12; q <= 42; q++) BagEquipManager.handleInventoryAction(ps, (byte) 2, s, 3);
            check(ps.mainQuestId == 43 && ps.gem == 1980L && ps.bagItems[s].quantity == 1, "Sai mốc #162 NV1..43 cls=" + cls + ": gem=" + ps.gem);
        }
    }
}
