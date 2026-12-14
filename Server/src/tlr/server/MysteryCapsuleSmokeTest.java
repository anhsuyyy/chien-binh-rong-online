package tlr.server;

import com.esotericsoftware.kryonet.Connection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Smoke test Máy dò Capsule (#316) & Capsule Kỳ Bí (#505) bên Vùng Tương Lai (#44..#48):
 *  - #316 bán 50k Vàng, tự do GD, buff 30p (lưu/hồi phục khi thoát/đăng nhập)
 *  - #505 chỉ rơi tại #44..#48 khi bật #316 với tỷ lệ 18/45/80% (cấm #54/#72/#8/#20)
 *  - Mở #505 + chặn khi đầy túi; NV 27 (30 CSKB) & NV 30 (50 CSKB) KHÔNG xóa #505 khi trả NV
 *  - Khóa #275 & #315 khi !ENABLE_ENDGAME_EXPANSION_REGIONS.
 */
public final class MysteryCapsuleSmokeTest {
    private static int checks = 0;

    private MysteryCapsuleSmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("MYSTERY_CAPSULE_SMOKE_FAIL: " + msg);
        checks++;
    }

    private static PlayerAccount mkTester(int pid, int mapId) {
        PlayerAccount p = new PlayerAccount();
        p.username = "__cskb_smoke_" + pid + "__";
        p.initCharacter("CskbHero", 4);
        p.playerId = pid;
        p.mapId = mapId;
        p.zoneId = 0;
        p.level = 55;
        p.recalcStats(true);
        return p;
    }

    public static int verifyAll(Path root) throws Exception {
        checks = 0;
        check(FeatureFlags.ENABLE_MYSTERY_CAPSULE, "ENABLE_MYSTERY_CAPSULE phải bật true");
        check(!FeatureFlags.ENABLE_ENDGAME_EXPANSION_REGIONS, "ENABLE_ENDGAME_EXPANSION_REGIONS phải tắt false");
        Path self = root.resolve("Server/src/tlr/server/MysteryCapsuleSmokeTest.java");
        check(Files.readAllLines(self).size() <= 250, "MysteryCapsuleSmokeTest.java vượt 250 dòng");

        verifyDetectorShopBuffAndTradePolicy();
        verifyDropRatesAndMapRestrictions();
        verifyOpenBagGuardAndQuests27And30();
        verifyEndgameTicketsLocked();
        return checks;
    }

    private static void verifyDetectorShopBuffAndTradePolicy() {
        check(DataMain.ITEMS.containsKey(316) && DataMain.ITEMS.containsKey(505), "Thiếu template #316 hoặc #505");
        check(!ItemTradePolicy.isNonTradable(316) && !ItemTradePolicy.isNonTradable(505),
            "#316 và #505 phải giao dịch tự do");

        PlayerAccount p = mkTester(9601, 8);
        p.gold = 120_000L;
        check(ShopManager.isPurchasableInShop(p, 316) && !ShopManager.isGemShopItem(316)
            && ShopManager.getItemShopPrice(316, 170) == 50_000, "#316 phải bán 50,000 Vàng ở Shop Vàng");
        ShopManager.handleShopBuy(p, 1, 316, 2);
        check(p.gold == 20_000L && p.countItemInBag(316) == 2, "Mua 2 Máy dò #316 phải trừ 100,000 Vàng");

        int slot = findSlot(p.bagItems, 316);
        long t0 = System.currentTimeMillis();
        ItemUseManager.useConsumable(p, slot, 1);
        check(p.hasActiveItemBuff(316, t0) && p.countItemInBag(316) == 1, "Dùng #316 phải bật buff và trừ 1 cái");
        long rem = p.itemBuffUntilMs.getOrDefault(316, 0L) - t0;
        check(rem >= 29L * 60_000L && rem <= 30L * 60_000L + 2_000L, "Buff #316 phải kéo dài 30 phút (rem=" + rem + ")");

        p.freezeItemBuffTimersOnLogout(t0 + 60_000L);
        check(p.savedItemBuffRemMs.getOrDefault(316, 0L) >= 28L * 60_000L, "Freeze logout phải giữ thời gian #316");
        p.resumeItemBuffTimersOnLogin(t0 + 120_000L);
        check(p.hasActiveItemBuff(316, t0 + 120_000L), "Resume login phải khôi phục buff #316");
    }

    private static void verifyDropRatesAndMapRestrictions() {
        check(MysteryCapsuleManager.rollDropMysteryCapsule(0, 0) && MysteryCapsuleManager.rollDropMysteryCapsule(0, 17)
            && !MysteryCapsuleManager.rollDropMysteryCapsule(0, 18), "Quái thường phải rớt #505 đúng 18%");
        check(MysteryCapsuleManager.rollDropMysteryCapsule(1, 0) && MysteryCapsuleManager.rollDropMysteryCapsule(1, 44)
            && !MysteryCapsuleManager.rollDropMysteryCapsule(1, 45), "Tinh Anh phải rớt #505 đúng 45%");
        check(MysteryCapsuleManager.rollDropMysteryCapsule(2, 0) && MysteryCapsuleManager.rollDropMysteryCapsule(2, 79)
            && !MysteryCapsuleManager.rollDropMysteryCapsule(2, 80), "Thủ Lĩnh phải rớt #505 đúng 80%");

        PlayerAccount p = mkTester(9602, 44);
        long now = System.currentTimeMillis();
        GameWorld.LiveMob mob = new GameWorld.LiveMob();
        mob.mobId = 77701; mob.templateId = 67; mob.variantId = 2; mob.level = 50; mob.x = 500f; mob.y = 300f;

        // Tắt #316 -> 0 rơi tại #44..#48
        p.itemBuffUntilMs.clear();
        GameWorld.ZoneInstance z44 = new GameWorld.ZoneInstance(44, (byte) 4);
        List<GameWorld.GroundDrop> spawned = new ArrayList<>();
        for (int i = 0; i < 150; i++) MysteryCapsuleManager.tryDropMysteryCapsule(z44, spawned, p, mob, 500f, 300f, now);
        check(spawned.isEmpty(), "Không bật #316 tại #44 cấm rơi #505");

        // Bật #316 nhưng ở #54 Cold, #72 Ma Giới, #8 Làng Aru, #20 TP Phía Tây -> 0 rơi
        p.itemBuffUntilMs.put(316, now + 1_800_000L);
        for (int badMap : new int[]{54, 72, 8, 20, 34}) {
            GameWorld.ZoneInstance zBad = new GameWorld.ZoneInstance(badMap, (byte) 4);
            for (int i = 0; i < 80; i++) MysteryCapsuleManager.tryDropMysteryCapsule(zBad, spawned, p, mob, 500f, 300f, now);
            check(spawned.isEmpty(), "Bản đồ #" + badMap + " ngoài #44..#48 cấm rơi #505");
        }

        // Bật #316 tại cả 5 map #44..#48 -> có rơi #505
        for (int goodMap = 44; goodMap <= 48; goodMap++) {
            GameWorld.ZoneInstance zGood = new GameWorld.ZoneInstance(goodMap, (byte) 4);
            List<GameWorld.GroundDrop> goodDrops = new ArrayList<>();
            for (int i = 0; i < 40; i++) MysteryCapsuleManager.tryDropMysteryCapsule(zGood, goodDrops, p, mob, 500f, 300f, now);
            check(!goodDrops.isEmpty() && goodDrops.stream().allMatch(d -> d.templateId == 505 && d.ownerPlayerId == p.playerId),
                "Map #" + goodMap + " bật #316 phải rơi #505 khóa chủ");
        }
    }

    private static void verifyOpenBagGuardAndQuests27And30() {
        PlayerAccount p = mkTester(9603, 47);
        Arrays.fill(p.bagItems, null);
        for (int i = 0; i < 39; i++) p.bagItems[i] = PlayerAccount.createStandardEquipItem(1);
        p.bagItems[39] = new PlayerAccount.ItemInst(505, 5);
        MysteryCapsuleManager.openMysteryCapsule(p, 39);
        check(p.bagItems[39] != null && p.bagItems[39].quantity == 5,
            "Túi đầy 40/40 với stack #505 > 1 phải chặn mở không mất đồ");

        for (int i = 0; i < 5; i++) p.bagItems[i] = null;
        for (int i = 0; i < 5; i++) MysteryCapsuleManager.openMysteryCapsule(p, 39);
        check(p.countItemInBag(505) == 0, "Khi đủ ô trống phải mở hết 5 #505 an toàn");

        Set<Integer> buckets = new HashSet<>();
        for (int r = 0; r < 100; r++) buckets.add(MysteryCapsuleManager.rollRewardBucket(r));
        check(buckets.size() == 7, "rollRewardBucket phải phủ đủ 7 nhóm phần thưởng (0..6)");

        // NV 27 (30 CSKB) & NV 30 (50 CSKB): mở giữa chừng KHÔNG tụt tiến độ và trả NV KHÔNG xóa #505
        Arrays.fill(p.bagItems, null);
        p.mainQuestId = 27; p.mainQuestStep = 1; p.mainQuestProgress = 0;
        for (int i = 0; i < 30; i++) {
            p.addItemToBag(new PlayerAccount.ItemInst(505, 1));
            QuestManager.onQuestItemPicked(p, 505);
        }
        check(p.mainQuestStep == 2 && p.mainQuestProgress == 1 && p.countItemInBag(505) == 30,
            "Nhặt đủ 30 #505 phải lên B2 NV 27");
        int s505 = findSlot(p.bagItems, 505);
        for (int i = 0; i < 10; i++) MysteryCapsuleManager.openMysteryCapsule(p, s505);
        check(p.countItemInBag(505) == 20 && p.mainQuestStep == 2,
            "Mở #505 khi đang ở B2 NV 27 KHÔNG được tụt tiến độ về B1");
        check(QuestManager.handleQuestStepOrTurnIn(p, 41) != null && p.mainQuestId == 28 && p.countItemInBag(505) == 20,
            "Trả NV 27 KHÔNG được xóa #505 khỏi hành trang");

        p.mainQuestId = 30; p.mainQuestStep = 1; p.mainQuestProgress = 0;
        for (int i = 0; i < 50; i++) {
            p.addItemToBag(new PlayerAccount.ItemInst(505, 1));
            QuestManager.onQuestItemPicked(p, 505);
            if (i == 10) {
                int slotMid = findSlot(p.bagItems, 505);
                if (slotMid >= 0) MysteryCapsuleManager.openMysteryCapsule(p, slotMid);
            }
        }
        check(p.mainQuestStep == 2 && p.countItemInBag(505) == 69,
            "Nhặt đủ 50 #505 ở NV 30 (có mở giải trí giữa chừng) phải lên B2 và giữ 69 #505");
        check(QuestManager.handleQuestStepOrTurnIn(p, 41) != null && p.mainQuestId == 31 && p.countItemInBag(505) == 69,
            "Trả NV 30 KHÔNG được xóa #505 khỏi hành trang");
    }

    private static void verifyEndgameTicketsLocked() {
        PlayerAccount p = mkTester(9604, 8);
        p.mainQuestId = 43;
        int s275 = p.addItemToBag(new PlayerAccount.ItemInst(275, 2));
        int s315 = p.addItemToBag(new PlayerAccount.ItemInst(315, 2));
        ItemUseManager.useConsumable(p, s275, 1);
        ItemUseManager.useConsumable(p, s315, 1);
        check(p.mapId == 8 && p.bagItems[s275].quantity == 2 && p.bagItems[s315].quantity == 2,
            "Khi !ENABLE_ENDGAME_EXPANSION_REGIONS phải khóa #275 & #315 không trừ vé");
        check(QuestManager.checkMapGateReason(p, 49) != null && QuestManager.checkMapGateReason(p, 60) != null,
            "Khi !ENABLE_ENDGAME_EXPANSION_REGIONS phải khóa cổng Kanassa #49 & Vampa #60");

        p.mapId = 60; p.zoneId = 2;
        p.conn = new Connection() {
            @Override public boolean isConnected() { return true; }
            @Override public int sendTCP(Object obj) { return 1; }
        };
        try {
            MapTransferManager.enterGame(p, false);
            check(p.mapId == 13 && p.zoneId == 0,
                "Nhân vật cũ ở Vampa #60 khi enterGame phải bị đưa về Làng Kakarot #13 khu 0");
        } finally {
            GameWorld.getZone(p.mapId, p.zoneId).players.remove(p);
            p.conn = null;
        }
    }

    private static int findSlot(PlayerAccount.ItemInst[] arr, int tplId) {
        for (int i = 0; i < arr.length; i++) if (arr[i] != null && arr[i].templateId == tplId) return i;
        return -1;
    }
}
