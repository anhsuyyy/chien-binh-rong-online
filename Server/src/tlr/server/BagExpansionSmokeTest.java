package tlr.server;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/**
 * Smoke test Mở rộng Hành trang / Rương đồ (40 -> 80 ô) & Túi đậu thần #244 (20 -> 99 viên) (<= 400 dòng).
 */
public final class BagExpansionSmokeTest {
    private static int checks = 0;

    private BagExpansionSmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("BAG_EXPANSION_FAIL: " + msg);
        checks++;
    }

    private static PlayerAccount mkHero(int pid, String name, int mapId) {
        PlayerAccount p = new PlayerAccount();
        p.username = "__bag_exp_" + pid + "__";
        p.initCharacter(name, 1);
        p.playerId = pid;
        p.mapId = mapId;
        p.recalcStats(true);
        p.conn = new ClanSmokeTest.MockConn();
        return p;
    }

    public static int verifyAll(Path root) throws Exception {
        checks = 0;
        verifyFlagsLineLimitsAndPricing(root);
        verifySatanMenuAndTieredExpansion();
        verifyItems243And244AndTradeGuard();
        verifyBeanPouch99LimitsAndShop();
        verifyJsonRoundTripClanChestStudioAndClient(root);
        return checks;
    }

    private static void verifyFlagsLineLimitsAndPricing(Path root) throws Exception {
        check(FeatureFlags.ENABLE_BAG_EXPANSION, "ENABLE_BAG_EXPANSION phải được bật");
        Path srv = root.resolve("Server/src/tlr/server");
        check(Files.readAllLines(srv.resolve("BagExpansionManager.java"), StandardCharsets.UTF_8).size() <= 400,
            "BagExpansionManager.java vượt trần 400 dòng");
        check(Files.readAllLines(srv.resolve("BagExpansionSmokeTest.java"), StandardCharsets.UTF_8).size() <= 400,
            "BagExpansionSmokeTest.java vượt trần 400 dòng");
        check(Files.readAllLines(srv.resolve("PlayerAccount.java"), StandardCharsets.UTF_8).size() <= 1796,
            "PlayerAccount.java vượt trần 1796 dòng");

        PlayerAccount fresh = new PlayerAccount();
        check(fresh.bagItems.length == 40 && fresh.boxItems.length == 40 && !fresh.hasBeanPouch99
            && BagExpansionManager.getMaxBeansInBag(fresh) == 20, "Mặc định phải là 40/40/20");

        check(BagExpansionManager.getNextBagGemCost(40) == 10 && BagExpansionManager.getNextBagGemCost(49) == 10
            && BagExpansionManager.getNextBagGemCost(50) == 20 && BagExpansionManager.getNextBagGemCost(59) == 20
            && BagExpansionManager.getNextBagGemCost(60) == 35 && BagExpansionManager.getNextBagGemCost(69) == 35
            && BagExpansionManager.getNextBagGemCost(70) == 50 && BagExpansionManager.getNextBagGemCost(79) == 50
            && BagExpansionManager.getNextBagGemCost(80) == -1, "Sai giá Ngọc mở Hành trang 4 bậc");
        check(BagExpansionManager.getNextBoxGoldCost(40) == 5_000_000L && BagExpansionManager.getNextBoxGoldCost(49) == 5_000_000L
            && BagExpansionManager.getNextBoxGoldCost(50) == 10_000_000L && BagExpansionManager.getNextBoxGoldCost(59) == 10_000_000L
            && BagExpansionManager.getNextBoxGoldCost(60) == 20_000_000L && BagExpansionManager.getNextBoxGoldCost(69) == 20_000_000L
            && BagExpansionManager.getNextBoxGoldCost(70) == 35_000_000L && BagExpansionManager.getNextBoxGoldCost(79) == 35_000_000L
            && BagExpansionManager.getNextBoxGoldCost(80) == -1L, "Sai giá Vàng mở Rương 4 bậc");

        PlayerAccount.ItemInst[] small = BagExpansionManager.resizeItemArray(null, 10);
        PlayerAccount.ItemInst[] big = BagExpansionManager.resizeItemArray(new PlayerAccount.ItemInst[]{new PlayerAccount.ItemInst(1, 1)}, 999);
        check(small.length == 40 && big.length == 80 && big[0] != null && big[0].templateId == 1,
            "resizeItemArray phải kẹp [40, 80] và bảo toàn item");
    }

    private static void verifySatanMenuAndTieredExpansion() throws Exception {
        PlayerAccount p = mkHero(98301, "ExpandHero", 28);
        ClanSmokeTest.MockConn mc = (ClanSmokeTest.MockConn) p.conn;
        p.bagItems[0] = new PlayerAccount.ItemInst(1, 1);
        p.boxItems[0] = new PlayerAccount.ItemInst(2, 1);
        p.gem = 5L; p.gold = 1_000_000L;

        NpcDialogueManager.handleNpcTalk(p, 25);
        check(Arrays.asList(p.lastNpcMenuOpts).contains(BagExpansionManager.MENU_OPEN_OPT), "Mr. Satan #25 thiếu nút mở rộng");
        int openIdx = Arrays.asList(p.lastNpcMenuOpts).indexOf(BagExpansionManager.MENU_OPEN_OPT);
        NpcDialogueManager.handleNpcMenuSelect(p, openIdx);
        check(p.pendingBagExpandMenu && p.lastNpcId == 25 && p.lastNpcMenuOpts.length == 4
            && "Mua Túi đậu 99 (100 Ngọc)".equals(p.lastNpcMenuOpts[2]), "Menu mở rộng phải set cờ & 4 lựa chọn");

        ClanSmokeTest.SentPkt dlg = mc.lastCmdSub(54, 1);
        check(dlg != null, "openExpansionMenu phải gửi cmd=54 sub=1");
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(dlg.data))) {
            in.readByte(); in.readInt(); in.readUTF(); in.readUTF();
            String msg = in.readUTF();
            check(msg.contains("Hành trang: 40/80 ô") && msg.contains("Rương đồ: 40/80 ô") && msg.contains("Túi đậu: 20/99 viên"),
                "Sai nội dung menu mở rộng: " + msg);
        }

        // Thiếu Ngọc / Thiếu Vàng phải chặn & giữ nguyên số dư
        NpcDialogueManager.handleNpcMenuSelect(p, 0);
        check(p.bagItems.length == 40 && p.gem == 5L && !p.pendingBagExpandMenu, "Thiếu Ngọc phải chặn mở ô Hành trang");
        BagExpansionManager.openExpansionMenu(p.conn, p, 25);
        NpcDialogueManager.handleNpcMenuSelect(p, 1);
        check(p.boxItems.length == 40 && p.gold == 1_000_000L && !p.pendingBagExpandMenu, "Thiếu Vàng phải chặn mở ô Rương");

        // Mở Hành trang 40 -> 80 qua 4 bậc (tổng 1,150 Ngọc)
        p.gem = 1_200L; p.gold = 750_000_000L;
        BagExpansionManager.openExpansionMenu(p.conn, p, 25);
        for (int s = 40; s < 80; s++) {
            mc.sent.clear();
            NpcDialogueManager.handleNpcMenuSelect(p, 0);
            check(p.bagItems.length == s + 1 && mc.lastCmd(57) != null && mc.lastCmd(69) != null,
                "Mở ô Hành trang thứ " + (s + 1) + " phải gửi cmd=57 & cmd=69");
        }
        check(p.gem == 50L && p.bagItems[0] != null && p.bagItems[0].templateId == 1, "Mở 40->80 phải tốn đúng 1,150 Ngọc (còn 50)");
        check("Hành trang tối đa (80/80)".equals(p.lastNpcMenuOpts[0]), "Đạt 80 ô phải hiển thị Hành trang tối đa");
        NpcDialogueManager.handleNpcMenuSelect(p, 0);
        check(p.bagItems.length == 80 && p.gem == 50L, "Đạt 80 ô Hành trang phải chặn mở thêm");

        // Mở Rương 40 -> 80 qua 4 bậc (tổng 700M Vàng)
        BagExpansionManager.openExpansionMenu(p.conn, p, 25);
        for (int s = 40; s < 80; s++) {
            mc.sent.clear();
            NpcDialogueManager.handleNpcMenuSelect(p, 1);
            check(p.boxItems.length == s + 1 && mc.lastCmd(74) != null && mc.lastCmd(69) != null,
                "Mở ô Rương thứ " + (s + 1) + " phải gửi cmd=74 & cmd=69");
        }
        check(p.gold == 50_000_000L && p.boxItems[0] != null && p.boxItems[0].templateId == 2, "Mở Rương 40->80 phải tốn đúng 700M Vàng");
        check("Rương đồ tối đa (80/80)".equals(p.lastNpcMenuOpts[1]), "Đạt 80 ô phải hiển thị Rương đồ tối đa");
        NpcDialogueManager.handleNpcMenuSelect(p, 1);
        check(p.boxItems.length == 80 && p.gold == 50_000_000L, "Đạt 80 ô Rương phải chặn mở thêm");

        // Mua Túi đậu 99 trực tiếp khi túi đầy 100% (không cần ô trống)
        for (int i = 0; i < p.bagItems.length; i++) if (p.bagItems[i] == null) p.bagItems[i] = new PlayerAccount.ItemInst(193, 1);
        p.gem = 100L;
        BagExpansionManager.openExpansionMenu(p.conn, p, 25);
        NpcDialogueManager.handleNpcMenuSelect(p, 2);
        check(p.hasBeanPouch99 && p.gem == 0L && BagExpansionManager.getMaxBeansInBag(p) == 99
            && p.lastNpcMenuOpts.length == 3 && "Đóng".equals(p.lastNpcMenuOpts[2]),
            "Mua Túi đậu 99 trực tiếp phải kích hoạt ngay dù túi đầy và ẩn lựa chọn mua");

        // Kiểm tra ESC / mở NPC khác / sai lastNpcId / Đóng xóa sạch pendingBagExpandMenu
        NpcDialogueManager.handleNpcMenuSelect(p, 2);
        check(!p.pendingBagExpandMenu, "Chọn Đóng phải xóa pendingBagExpandMenu");
        BagExpansionManager.openExpansionMenu(p.conn, p, 25);
        NpcDialogueManager.openNpcMenu(p, 10, "301000", "Bà Hạt Mít", "Test", new String[]{"Cửa hàng", "Đóng"});
        check(!p.pendingBagExpandMenu, "openNpcMenu khác phải xóa pendingBagExpandMenu (chống kẹt ESC)");
        p.pendingBagExpandMenu = true; p.lastNpcId = 10;
        BagExpansionManager.handleMenuChoice(p.conn, p, 0);
        check(!p.pendingBagExpandMenu && p.gem == 0L, "Sai lastNpcId != 25 phải từ chối & xóa cờ");

        // Chặn mở rộng từ xa tại map ngoài Đảo Kame (#28) và Siêu Thị (#79)
        for (int badMap : new int[]{1, 6}) {
            p.mapId = badMap; p.gem = 500L; p.pendingBagExpandMenu = false; mc.sent.clear();
            BagExpansionManager.openExpansionMenu(p.conn, p, 25);
            check(!p.pendingBagExpandMenu && mc.lastCmdSub(54, 1) == null && mc.lastCmd(9) != null,
                "Map #" + badMap + " phải chặn openExpansionMenu");
            p.pendingBagExpandMenu = true; p.lastNpcId = 25; mc.sent.clear();
            BagExpansionManager.handleMenuChoice(p.conn, p, 0);
            check(!p.pendingBagExpandMenu && p.gem == 500L && mc.lastCmd(9) != null,
                "Map #" + badMap + " phải chặn handleMenuChoice (0 Ngọc bị trừ)");
        }
        check(TitleWingEquipManager.isSatanShopMap(79), "Siêu Thị #79 phải hợp lệ với Satan");
    }

    private static void verifyItems243And244AndTradeGuard() throws Exception {
        PlayerAccount p = mkHero(98302, "ItemUser", 28);
        ClanSmokeTest.MockConn mc = (ClanSmokeTest.MockConn) p.conn;
        p.bagItems[0] = new PlayerAccount.ItemInst(243, 3);
        p.bagItems[1] = new PlayerAccount.ItemInst(244, 2);
        check(ItemTradePolicy.isNonTradable(243) && ItemTradePolicy.isNonTradable(244), "#243 & #244 phải khóa giao dịch");

        mc.sent.clear();
        ItemUseManager.useConsumable(p, 0, 1);
        check(p.bagItems.length == 41 && p.bagItems[0] != null && p.bagItems[0].quantity == 2 && mc.lastCmd(57) != null,
            "Dùng #243 phải mở +1 ô (41) và trừ 1 món");

        p.bagItems = BagExpansionManager.resizeItemArray(p.bagItems, 80);
        ItemUseManager.useConsumable(p, 0, 1);
        check(p.bagItems.length == 80 && p.bagItems[0].quantity == 2, "Đạt 80 ô dùng #243 phải từ chối KHÔNG tiêu hao vật phẩm");

        mc.sent.clear();
        ItemUseManager.useConsumable(p, 1, 1);
        check(p.hasBeanPouch99 && p.bagItems[1] != null && p.bagItems[1].quantity == 1 && mc.lastCmd(57) != null,
            "Dùng #244 phải bật Túi đậu 99 và trừ 1 món");
        ItemUseManager.useConsumable(p, 1, 1);
        check(p.bagItems[1].quantity == 1, "Đã có Túi đậu 99 dùng #244 lần 2 phải từ chối KHÔNG tiêu hao");

        // Trade guard chặn cả menu lẫn dùng #243/#244
        GameWorld.ZoneInstance z = GameWorld.getZone(28, (byte) 4);
        PlayerAccount peer = mkHero(98303, "PeerTrade", 28);
        p.x = 1080f; p.y = 360f; peer.x = 1100f; peer.y = 360f; p.gem = 500L;
        try {
            z.players.add(p); z.players.add(peer);
            PlayerTradeManager.handleCmd91(p, pktTrade((byte) 0, peer.playerId));
            PlayerTradeManager.handleCmd91(peer, pktTrade((byte) 1, p.playerId));
            p.bagItems = BagExpansionManager.resizeItemArray(p.bagItems, 40);
            p.hasBeanPouch99 = false;
            BagExpansionManager.useBagExpandItem(p.conn, p, 0, DataMain.ITEMS.get(243));
            BagExpansionManager.useBeanPouchItem(p.conn, p, 1, DataMain.ITEMS.get(244));
            BagExpansionManager.openExpansionMenu(p.conn, p, 25);
            BagExpansionManager.handleMenuChoice(p.conn, p, 0);
            check(p.bagItems.length == 40 && !p.hasBeanPouch99 && p.gem == 500L && p.bagItems[0].quantity == 2 && p.bagItems[1].quantity == 1,
                "Đang giao dịch phải chặn #243, #244 và mở rộng tại Satan");
        } finally {
            PlayerTradeManager.handleCmd91(p, pktTrade((byte) 2, peer.playerId));
            z.players.remove(p); z.players.remove(peer);
        }
    }

    private static void verifyBeanPouch99LimitsAndShop() {
        PlayerAccount p = mkHero(98304, "Bean99Hero", 6);
        p.magicTreeLevel = 8;
        p.magicTreeLastHarvestMs = System.currentTimeMillis() - 10_000_000L;
        p.bagItems[0] = new PlayerAccount.ItemInst(200, 18);
        p.boxItems[0] = new PlayerAccount.ItemInst(200, 18);
        MagicTreeManager.handleTreeMenuChoice(p, 20, "Thu hoạch");
        check(MagicTreeManager.countBeans(p.bagItems) == 20 && MagicTreeManager.countBeans(p.boxItems) == 20,
            "Chưa có #244 thu hoạch phải khóa túi 20 & rương 20");

        p.hasBeanPouch99 = true;
        p.magicTreeLastHarvestMs = System.currentTimeMillis() - 10_000_000L;
        MagicTreeManager.handleTreeMenuChoice(p, 20, "Thu hoạch");
        check(MagicTreeManager.countBeans(p.bagItems) == 32 && MagicTreeManager.countBeans(p.boxItems) == 20,
            "Có #244 thu hoạch phải vượt 20 lên 32 viên trong Hành trang");

        // Box -> Bag (sub=7) cho phép lấy tới 99 viên; Bag -> Box (sub=6) vẫn khóa Rương 20 viên
        p.bagItems[0].quantity = 90;
        p.boxItems[0].quantity = 15;
        BagEquipManager.handleInventoryAction(p, (byte) 7, 0, 0);
        check(MagicTreeManager.countBeans(p.bagItems) == 99 && MagicTreeManager.countBeans(p.boxItems) == 6,
            "Lấy đậu từ Rương khi có #244 phải lên đúng 99 Túi (còn 6 trong Rương)");
        BagEquipManager.handleInventoryAction(p, (byte) 6, 0, 0);
        check(MagicTreeManager.countBeans(p.boxItems) == 20 && MagicTreeManager.countBeans(p.bagItems) == 85,
            "Cất đậu vào Rương phải giữ trần 20 viên trong Rương");

        // Shop Satan Tab Đặc quyền bán #244 giá 100 Ngọc (cấm #243 trong shop)
        PlayerAccount buyer = mkHero(98305, "ShopBean", 6);
        buyer.gem = 500L;
        check(!ShopManager.isPurchasableInShop(buyer, 244) && !ShopManager.isPurchasableInShop(buyer, 243),
            "Ngoài #28/#79 phải chặn mua #244 và luôn chặn #243 trong shop");
        buyer.mapId = 28;
        check(ShopManager.isBaseGemShopItem(244) && ShopManager.isGemShopItem(244)
            && ShopManager.getItemShopPrice(244, 174) == 100
            && ShopManager.isPurchasableInShop(buyer, 244)
            && ShopManager.buildSatanPrivilegeTab().stream().anyMatch(i -> i.templateId == 244),
            "Shop Satan Tab Đặc quyền phải bán #244 giá 100 Ngọc");
        ShopManager.handleShopBuy(buyer, 0, 244, 5);
        check(buyer.gem == 400L && buyer.countItemInBag(244) == 1, "Mua #244 trong Shop chỉ cho mua 1 cái (-100 Ngọc)");

        // Chặn mua trùng #244 khi đang giữ #244 trong Hành trang hoặc Rương (cả Shop lẫn menu Satan)
        ShopManager.handleShopBuy(buyer, 0, 244, 1);
        check(buyer.gem == 400L && buyer.countItemInBag(244) == 1, "Đã có #244 trong túi phải chặn mua thêm ở Shop");
        BagExpansionManager.openExpansionMenu(buyer.conn, buyer, 25);
        BagExpansionManager.handleMenuChoice(buyer.conn, buyer, 2);
        check(buyer.gem == 400L && !buyer.hasBeanPouch99, "Đã có #244 trong túi phải chặn mua thêm ở menu Satan");

        buyer.boxItems[0] = buyer.bagItems[0]; buyer.bagItems[0] = null;
        ShopManager.handleShopBuy(buyer, 0, 244, 1);
        check(buyer.gem == 400L && buyer.countItemInBag(244) == 0, "Đã có #244 trong Rương phải chặn mua thêm ở Shop");
        BagExpansionManager.openExpansionMenu(buyer.conn, buyer, 25);
        BagExpansionManager.handleMenuChoice(buyer.conn, buyer, 2);
        check(buyer.gem == 400L && !buyer.hasBeanPouch99, "Đã có #244 trong Rương phải chặn mua thêm ở menu Satan");
    }

    private static void verifyJsonRoundTripClanChestStudioAndClient(Path root) throws Exception {
        Path prevDir = PlayerAccount.saveDir;
        Path tmp = Files.createTempDirectory("tlr_bag_exp_");
        GameWorld.ZoneInstance market = GameWorld.getZone(79, 0);
        try {
            PlayerAccount.saveDir = tmp;
            PlayerAccount p = mkHero(98306, "JsonSaveBag", 28);
            p.bagItems = BagExpansionManager.resizeItemArray(p.bagItems, 72);
            p.boxItems = BagExpansionManager.resizeItemArray(p.boxItems, 80);
            p.hasBeanPouch99 = true;
            p.bagItems[45] = new PlayerAccount.ItemInst(193, 35);
            p.bagItems[71] = new PlayerAccount.ItemInst(1, 1);
            p.boxItems[79] = new PlayerAccount.ItemInst(2, 1);
            check(p.saveImmediate(), "Lưu JSON mở rộng thất bại");

            PlayerAccount loaded = PlayerAccount.loadFromJson(tmp.resolve(p.username + ".json"));
            check(loaded != null && loaded.bagItems.length == 72 && loaded.boxItems.length == 80 && loaded.hasBeanPouch99
                && loaded.bagItems[45] != null && loaded.bagItems[45].quantity == 35
                && loaded.bagItems[71] != null && loaded.bagItems[71].templateId == 1
                && loaded.boxItems[79] != null && loaded.boxItems[79].templateId == 2,
                "Đọc lại JSON phải khôi phục đủ 72/80 ô, slot 45/71/79 & hasBeanPouch99");

            PlayerAccount legacy = new PlayerAccount();
            BagExpansionManager.prepareCapacitiesBeforeLoad(legacy, "{\"username\":\"old\"}");
            check(legacy.bagItems.length == 40 && legacy.boxItems.length == 40 && !legacy.hasBeanPouch99, "Save cũ phải mặc định 40/40/false");
            BagExpansionManager.prepareCapacitiesBeforeLoad(legacy, "{\"bagCapacity\":10,\"boxCapacity\":999}");
            check(legacy.bagItems.length == 40 && legacy.boxItems.length == 80, "prepareCapacitiesBeforeLoad phải kẹp [40, 80]");
            BagExpansionManager.prepareCapacitiesBeforeLoad(legacy, "{\"bagCapacity\":\"abc\",\"hasBeanPouch99\":\"yes\"}");
            check(legacy.bagItems.length == 40 && !legacy.hasBeanPouch99, "Sai kiểu JSON phải fallback 40/false");
            BagExpansionManager.prepareCapacitiesBeforeLoad(legacy, "{{{malformed");
            check(legacy.bagItems.length == 40 && legacy.boxItems.length == 40, "JSON lỗi cú pháp không được crash");

            Path badJsonPath = tmp.resolve("bad_types.json");
            Files.writeString(badJsonPath, "{\"username\":\"badt\",\"bagCapacity\":\"abc\",\"boxCapacity\":\"xyz\",\"hasBeanPouch99\":\"yes\"}", StandardCharsets.UTF_8);
            PlayerAccount badLoaded = PlayerAccount.loadFromJson(badJsonPath);
            check(badLoaded != null && badLoaded.bagItems.length == 40 && badLoaded.boxItems.length == 40 && !badLoaded.hasBeanPouch99,
                "loadFromJson với bagCapacity/hasBeanPouch99 sai kiểu không được trả null");

            StringBuilder bag45 = new StringBuilder("[");
            for (int k = 0; k < 45; k++) bag45.append(k > 0 ? "," : "").append(k == 44 ? "{\"id\":193,\"q\":3}" : "null");
            bag45.append("]");
            Path arr45Path = tmp.resolve("arr_45.json");
            Files.writeString(arr45Path, "{\"username\":\"arr45\",\"bagItems\":" + bag45 + "}", StandardCharsets.UTF_8);
            PlayerAccount arrLoaded = PlayerAccount.loadFromJson(arr45Path);
            check(arrLoaded != null && arrLoaded.bagItems.length == 45 && arrLoaded.bagItems[44] != null && arrLoaded.bagItems[44].templateId == 193,
                "Thiếu bagCapacity nhưng bagItems dài 45 phải giữ nguyên slot 44");

            // ClanChestService picker hỗ trợ > 40 ô & slot >= 40
            ClanDataStore.setStoreDirForTest(tmp.resolve("clans"), false);
            PlayerAccount cl = mkHero(98307, "ClanBag80", 79);
            cl.gem = 1000L; cl.bagItems = BagExpansionManager.resizeItemArray(cl.bagItems, 80);
            for (int i = 0; i < 45; i++) cl.bagItems[i + 30] = new PlayerAccount.ItemInst(193, 1); // slots 30..74
            market.players.add(cl);
            ClanManager.createClan(cl, "Bag80Clan", 1);
            ClanSmokeTest.MockConn mc = (ClanSmokeTest.MockConn) cl.conn;
            mc.sent.clear();
            ClanChestService.openDepositItemPicker(cl);
            ClanSmokeTest.SentPkt p98 = mc.lastCmd(98);
            check(p98 != null, "openDepositItemPicker phải gửi cmd=98");
            int actionId;
            try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(p98.data))) {
                actionId = in.readInt(); in.readUTF();
                check((in.readByte() & 0xFF) == 45, "Picker rương bang phải hiển thị đủ 45 món (>40), thực tế=" + p98.data.length);
            }
            check(ClanChestService.handleDepositPickerResponse(cl, actionId, 44) && cl.bagItems[74] == null,
                "Phải cất được món ở slot 74 (>=40) vào Rương bang");

            // StudioAccountApiHandler thông báo động N/N & Client amc.java cho phép type 24/25
            for (int i = 0; i < loaded.bagItems.length; i++) if (loaded.bagItems[i] == null) loaded.bagItems[i] = new PlayerAccount.ItemInst(1, 1);
            PlayerAccount.ACCOUNTS.put(loaded.username, loaded);
            try {
                JsonValue fullErr = new JsonReader().parse(StudioAccountApiHandler.applyHotReloadBody(
                    "{\"username\":\"" + loaded.username + "\",\"addItems\":[{\"id\":1}]}"));
                check(fullErr != null && !fullErr.getBoolean("ok", true) && fullErr.getString("error", "").contains("72/72"),
                    "StudioAccountApiHandler phải báo động 72/72 ô: " + fullErr);
            } finally {
                PlayerAccount.ACCOUNTS.remove(loaded.username);
            }

            String amcSrc = Files.readString(root.resolve("Client/patch_src/amc.java"), StandardCharsets.UTF_8);
            check(amcSrc.contains("iType == 24") && amcSrc.contains("iType == 25"),
                "Client/patch_src/amc.java phải mở nút Sử dụng cho iType 24 & 25");
        } finally {
            market.players.removeIf(pl -> pl != null && pl.username != null && pl.username.startsWith("__bag_exp_"));
            ClanDataStore.setStoreDirForTest(null, false);
            ClanDataStore.loadAll();
            PlayerAccount.saveDir = prevDir;
            try (var st = Files.walk(tmp)) {
                st.sorted(Comparator.reverseOrder()).forEach(f -> { try { Files.deleteIfExists(f); } catch (Exception ignored) {} });
            } catch (Exception ignored) {}
        }
    }

    private static DataInputStream pktTrade(byte sub, int id) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream(8);
        try (DataOutputStream dos = new DataOutputStream(baos)) { dos.writeByte(sub); dos.writeInt(id); }
        return new DataInputStream(new ByteArrayInputStream(baos.toByteArray()));
    }
}
