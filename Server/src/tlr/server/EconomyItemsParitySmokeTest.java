package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.io.*;
import java.lang.reflect.Method;
import java.nio.file.*;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

/**
 * Smoke test Đợt B — Cân bằng Kinh tế, Buff 10p, Bay tốn KI, Chợ Ký Gửi <= 48KB, Rồng Thần JSON & Hòm Thư (<= 400 dòng).
 */
public final class EconomyItemsParitySmokeTest {
    private static int checks = 0;
    private EconomyItemsParitySmokeTest() {}
    private static void check(boolean cond, String msg) { if (!cond) throw new IllegalStateException("ECONOMY_PARITY_FAIL: " + msg); checks++; }

    private static final class SentPkt { final int cmd; final byte[] data; SentPkt(int c, byte[] d) { cmd = c; data = d; } }
    private static final class MockConn extends Connection {
        final List<SentPkt> sent = new ArrayList<>();
        private Method mGetCmd, mGetData;
        @Override public boolean isConnected() { return true; }
        @Override public int sendTCP(Object obj) {
            try {
                if (mGetCmd == null) { Class<?> b = Class.forName("NetBridge"); mGetCmd = b.getMethod("getCmd", Object.class); mGetData = b.getMethod("getData", Object.class); }
                byte[] d = (byte[]) mGetData.invoke(null, obj);
                sent.add(new SentPkt(((Byte) mGetCmd.invoke(null, obj)) & 0xFF, d != null ? d : new byte[0]));
            } catch (Exception e) { throw new RuntimeException(e); }
            return 1;
        }
        SentPkt last(int cmd) { for (int i = sent.size() - 1; i >= 0; i--) if (sent.get(i).cmd == cmd) return sent.get(i); return null; }
        SentPkt lastSub(int cmd, int sub) { for (int i = sent.size() - 1; i >= 0; i--) { SentPkt sp = sent.get(i); if (sp.cmd == cmd && sp.data.length > 0 && (sp.data[0] & 0xFF) == sub) return sp; } return null; }
        String lastToast() throws IOException { SentPkt t = last(9); return t == null ? "" : new DataInputStream(new ByteArrayInputStream(t.data)).readUTF(); }
    }

    private static PlayerAccount mkPlayer(int pid, String name, int cls, int lv, long gold) {
        PlayerAccount p = new PlayerAccount();
        p.username = "__econ_smoke_" + pid + "__"; p.initCharacter(name, cls);
        p.playerId = pid; p.level = lv; p.gold = gold; p.recalcStats(true); p.conn = new MockConn();
        return p;
    }

    public static int runAll() {
        checks = 0;
        Path root = Paths.get("").toAbsolutePath();
        if (root.getFileName() != null && "Server".equalsIgnoreCase(root.getFileName().toString())) root = root.getParent();
        Map<String, PlayerAccount> snapAccounts = new HashMap<>(PlayerAccount.ACCOUNTS);
        Path tmpDir = null;
        try {
            if (DataMain.ITEMS.isEmpty()) { DataMain.loadAll(root.resolve("Server/data/versions"), root.resolve("Server/data/studio-overrides.json")); WorldConfig.buildWorld(); }
            if (GameWorld.ZONES == null) GameWorld.init();
            tmpDir = Files.createTempDirectory("tlr_econ_parity_");
            verifyBuffItems10m(); verifyGoldBarAndShopSellPrices(); verifyFlightKiDrainAndDeadItems(root);
            verifyConsignmentPacketCap(tmpDir.resolve("listings.json")); verifyShenronPersistence(tmpDir);
            verifyMailboxFeeAndUnclaimedPriority(tmpDir.resolve("mail.json")); verifyDailyQuestVnTimezone();
        } catch (RuntimeException re) { throw re;
        } catch (Exception e) { throw new IllegalStateException("ECONOMY_PARITY_FAIL: " + e.getMessage(), e);
        } finally {
            PlayerAccount.ACCOUNTS.clear(); PlayerAccount.ACCOUNTS.putAll(snapAccounts);
            ConsignmentDataStore.setStorageFileForTest(null); MailboxDataStore.setStorageFileForTest(null);
            MailboxManager.resetCooldownsForTest(); DragonShenronManager.resetAllForTest(); deleteDir(tmpDir);
        }
        return checks;
    }

    private static void verifyBuffItems10m() {
        check(DataMain.itemVersion >= 179, "version_item phải >= v179 (hiện v" + DataMain.itemVersion + ")");
        check(DataMain.ITEMS.get(320).desc.contains("100%") && DataMain.ITEMS.get(317).desc.contains("100%")
            && DataMain.ITEMS.get(318).desc.contains("100%") && DataMain.ITEMS.get(308).desc.contains("50%"),
            "Mô tả 4 buff 10p #320/#317/#318/#308 chưa cập nhật");

        PlayerAccount p = mkPlayer(9401, "BuffHero", 1, 50, 0L);
        long baseHp = p.maxHp, baseMp = p.maxMp, baseAtk = p.attack, baseDef = p.defense;
        p.bagItems[0] = new PlayerAccount.ItemInst(320, 1);
        ItemUseManager.useConsumable(p, 0, 1);
        check(p.bagItems[0] == null && p.attack == Math.round(baseAtk * 2.0) && p.maxHp == baseHp,
            "#320 Cuồng nộ phải +100% SĐ gốc & không trừ HP");

        p.bagItems[0] = new PlayerAccount.ItemInst(317, 1); ItemUseManager.useConsumable(p, 0, 1);
        check(p.maxHp == Math.round(baseHp * 2.0), "#317 Bổ huyết phải +100% HP gốc");
        p.bagItems[0] = new PlayerAccount.ItemInst(306, 1); ItemUseManager.useConsumable(p, 0, 1);
        check(!p.hasActiveItemBuff(317, System.currentTimeMillis()) && p.maxHp == Math.round((baseHp + 25_000L) * 2.20),
            "#306 phải ghi đè #317 lên +120% + 25k HP");
        p.bagItems[0] = new PlayerAccount.ItemInst(318, 1); ItemUseManager.useConsumable(p, 0, 1);
        check(p.maxMp == Math.round(baseMp * 2.0), "#318 Bổ khí phải +100% KI gốc");
        p.bagItems[0] = new PlayerAccount.ItemInst(307, 1); ItemUseManager.useConsumable(p, 0, 1);
        check(!p.hasActiveItemBuff(318, System.currentTimeMillis()) && p.maxMp == Math.round((baseMp + 25_000L) * 2.20),
            "#307 phải ghi đè #318 lên +120% + 25k KI");
        p.bagItems[0] = new PlayerAccount.ItemInst(308, 1); ItemUseManager.useConsumable(p, 0, 1);
        long now = System.currentTimeMillis(); check(p.getItemDamageReductionPct(now) == 50, "#308 phải giảm 50% sát thương");
        p.bagItems[0] = new PlayerAccount.ItemInst(319, 1); ItemUseManager.useConsumable(p, 0, 1); now = System.currentTimeMillis();
        check(!p.hasActiveItemBuff(308, now) && p.getItemDamageReductionPct(now) == 60 && p.defense == baseDef + 800L,
            "#319 phải ghi đè #308 lên 60% DR + 800 Giáp");
    }

    private static void verifyGoldBarAndShopSellPrices() {
        PlayerAccount p = mkPlayer(9402, "GoldBarUse", 1, 20, 0L);
        p.bagItems[0] = new PlayerAccount.ItemInst(175, 25);
        for (int i = 0; i < 20; i++) ItemUseManager.useConsumable(p, 0, 1);
        check(p.gold == 20_000_000L && p.bagItems[0].quantity == 5 && EconomyFlightHelper.getRemainingGoldBarQuota(p) == 0,
            "Dùng 20 thỏi #175 phải cộng đúng 20M Vàng & hết hạn mức");
        ItemUseManager.useConsumable(p, 0, 1);
        check(p.gold == 20_000_000L && p.bagItems[0].quantity == 5, "Phải chặn dùng thỏi #175 thứ 21/ngày");
        ShopManager.handleShopSell(p, 0, (byte) 1);
        check(p.gold == 20_000_000L && p.bagItems[0].quantity == 5, "Phải chặn bán #175 vào Shop khi đã hết quota 20/ngày");

        PlayerAccount p2 = mkPlayer(9403, "GoldBarMix", 1, 20, 0L);
        p2.bagItems[0] = new PlayerAccount.ItemInst(175, 19);
        p2.bagItems[1] = new PlayerAccount.ItemInst(175, 2);
        for (int i = 0; i < 18; i++) ItemUseManager.useConsumable(p2, 0, 1);
        ShopManager.handleShopSell(p2, 1, (byte) 1);
        check(p2.gold == 20_000_000L && p2.bagItems[1] == null && p2.bagItems[0].quantity == 1,
            "Dùng 18 + bán 2 #175 vào Shop phải dùng chung quota 20/ngày và cộng đủ 20M");
        ShopManager.handleShopSell(p2, 0, (byte) 1);
        check(p2.gold == 20_000_000L && p2.bagItems[0] != null, "Bán thỏi #175 thứ 21 vào Shop phải bị chặn");

        int[][] goldSell25 = {{1, 750}, {17, 250_000}, {432, 125_000}, {219, 250_000}, {339, 5_000}, {189, 500}, {316, 12_500}};
        for (int[] row : goldSell25) {
            long sell = EconomyFlightHelper.computeUnitSellPrice(new PlayerAccount.ItemInst(row[0], 1), DataMain.ITEMS.get(row[0]));
            int buy = ShopManager.getItemShopPrice(row[0], 170);
            check(sell == row[1] && sell <= buy, "Sai giá bán 25% #" + row[0] + ": " + sell + " (buy=" + buy + ")");
        }
        PlayerAccount.ItemInst w17 = PlayerAccount.createDroppedEquipItem(17, 0);
        PlayerAccount.ItemInst y17 = PlayerAccount.createDroppedEquipItem(17, 1);
        PlayerAccount.ItemInst r17 = PlayerAccount.createDroppedEquipItem(17, 2);
        ForgeSystem.setOptParam(r17, ForgeConfig.OPT_UPGRADE_LEVEL, 10);
        check(EconomyFlightHelper.computeUnitSellPrice(w17, DataMain.ITEMS.get(17)) == 250_000L
            && EconomyFlightHelper.computeUnitSellPrice(y17, DataMain.ITEMS.get(17)) == 375_000L
            && EconomyFlightHelper.computeUnitSellPrice(r17, DataMain.ITEMS.get(17)) == 875_000L,
            "Giá bán đồ rơi #17 theo phẩm chất opt 124 + +10 sai");

        int[][] gemSell500 = {{248, 30_000}, {479, 250_000}, {374, 500_000}, {448, 7_500}, {239, 12_500}};
        for (int[] row : gemSell500) {
            long sell = EconomyFlightHelper.computeUnitSellPrice(new PlayerAccount.ItemInst(row[0], 1), DataMain.ITEMS.get(row[0]));
            check(sell == row[1], "Sai giá bán đồ Ngọc 500V/Ngọc (cap 500k) #" + row[0] + ": " + sell);
        }
        check(EconomyFlightHelper.computeUnitSellPrice(new PlayerAccount.ItemInst(337, 1), DataMain.ITEMS.get(337)) == 5_000_000L
            && EconomyFlightHelper.computeUnitSellPrice(new PlayerAccount.ItemInst(338, 1), DataMain.ITEMS.get(338)) == 1_000_000L, "Phải giữ giá bán #337 = 5M và #338 = 1M");
        p.bagItems[2] = new PlayerAccount.ItemInst(17, 0); long goldBeforeEmpty = p.gold;
        ShopManager.handleShopSell(p, 2, (byte) 1);
        check(p.bagItems[2] == null && p.gold == goldBeforeEmpty, "handleShopSell slot quantity<=0 phải bị dọn và không cộng Vàng");
        Map<Integer, long[]> snapOv = new HashMap<>(DataMain.studioShopPriceOverrides);
        try {
            DataMain.studioShopPriceOverrides.put(219, new long[]{100_000L, -1L});
            long ovSell = EconomyFlightHelper.computeUnitSellPrice(new PlayerAccount.ItemInst(219, 1), DataMain.ITEMS.get(219));
            check(ovSell == 25_000L && ovSell <= ShopManager.getItemShopPrice(219, 170), "Hạ giá Shop #219 xuống 100k phải hạ giá bán về 25k");
        } finally { DataMain.studioShopPriceOverrides.clear(); DataMain.studioShopPriceOverrides.putAll(snapOv); }
    }

    private static void verifyFlightKiDrainAndDeadItems(Path root) throws Exception {
        PlayerAccount p = mkPlayer(9404, "FlyTester", 1, 1, 0L);
        p.maxMp = 400L; p.mp = 40L;
        check(EconomyFlightHelper.computeFlightKiDrainPerSec(p) == 15L, "MaxKI 400 phải trừ 15 KI/s");
        check(EconomyFlightHelper.handleFlightToggle(p, null, true) && p.isFlying && p.mp == 35L, "Bật bay phải trừ 5 KI mở đầu");
        long t0 = 10_000L;
        EconomyFlightHelper.onFlightToggled(p, false, true, t0);
        EconomyFlightHelper.tickFlightKiDrain(p, t0 + 1_000L);
        check(p.mp == 20L && p.isFlying, "Sau 1s phải còn 20 KI");
        EconomyFlightHelper.tickFlightKiDrain(p, t0 + 2_000L);
        check(p.mp == 5L && p.isFlying, "Sau 2s phải còn 5 KI");
        EconomyFlightHelper.tickFlightKiDrain(p, t0 + 3_000L);
        check(p.mp == 0L && !p.isFlying, "Cạn KI phải tự hạ cánh isFlying=false");
        check(!EconomyFlightHelper.handleFlightToggle(p, null, true) && !p.isFlying
            && !EconomyFlightHelper.filterCmd82Flying(p, true, t0 + 3_500L), "Cạn KI không thú cưỡi phải chặn bay");
        p.mp = 40L; p.isFlying = false;
        check(EconomyFlightHelper.filterCmd82Flying(p, true, t0 + 3_600L) && p.mp == 35L, "filterCmd82Flying bật bay phải trừ 5 KI mở đầu");
        p.isFlying = false;

        p.maxMp = 100_000L; p.mp = 5_000L;
        check(EconomyFlightHelper.computeFlightKiDrainPerSec(p) == 2_000L, "MaxKI 100k phải tính 2% = 2,000 KI/s");
        p.isFlying = true;
        EconomyFlightHelper.onFlightToggled(p, false, true, t0 + 4_000L);
        EconomyFlightHelper.tickFlightKiDrain(p, t0 + 5_000L);
        check(p.mp == 3_000L, "Bay 1s ở 100k MaxKI phải trừ 2,000 KI");

        p.mp = 0L; p.isFlying = false;
        p.bodyItems[6] = PlayerAccount.createStandardEquipItem(213);
        check(EconomyFlightHelper.handleFlightToggle(p, null, true) && p.isFlying, "Có Thú cưỡi KI=0 vẫn bay được");
        EconomyFlightHelper.tickFlightKiDrain(p, t0 + 7_000L);
        check(p.isFlying && p.mp == 0L, "Thú cưỡi bay không tốn KI và không bị hạ cánh");

        MockConn mc = (MockConn) p.conn;
        int[] deadIds = FeatureFlags.ENABLE_BAG_EXPANSION ? new int[]{250, 242, 252, 260} : new int[]{250, 243, 244, 242, 252, 260};
        for (int deadId : deadIds) {
            p.bagItems[0] = new PlayerAccount.ItemInst(deadId, 2);
            mc.sent.clear();
            ItemUseManager.useConsumable(p, 0, 1);
            String toast = mc.lastToast();
            check(p.bagItems[0] != null && p.bagItems[0].quantity == 2 && !toast.startsWith("Đã sử dụng"),
                "Item rỗng #" + deadId + " không được mất vật phẩm hay rơi nhánh Đã sử dụng (toast=" + toast + ")");
        }
        String abxSrc = Files.readString(root.resolve("Client/patch_src/abx.java"));
        int flyIdx = abxSrc.indexOf("canLocalPlayerFly(abh pl)");
        String flyBody = flyIdx >= 0 ? abxSrc.substring(flyIdx, Math.min(abxSrc.length(), flyIdx + 450)) : "";
        check(flyBody.contains("pl.t.p") && flyBody.contains("0.02") && flyBody.contains("minNeed")
            && abxSrc.contains("dy < 0.1 || !canLocalPlayerFly(pl)"), "abx.java phải đồng bộ minNeed & chặn lơ lửng khi !canLocalPlayerFly");
    }

    private static void verifyConsignmentPacketCap(Path conFile) throws Exception {
        ConsignmentDataStore.setStorageFileForTest(conFile);
        int viewerId = 777;
        List<ConsignmentDataStore.Listing> active = new ArrayList<>(120);
        for (int i = 0; i < 118; i++) {
            ConsignmentDataStore.Listing l = new ConsignmentDataStore.Listing();
            l.id = i + 1; l.marketType = 33; l.item = PlayerAccount.createStandardEquipItem(1);
            l.price = 50_000L; l.currencyType = 170; l.createdAtMs = 1_000_000L + i; l.expireMs = 9_999_999_999L;
            l.sellerId = 2_000 + i; l.sellerName = "Other" + i;
            active.add(l);
        }
        for (int k = 0; k < 2; k++) {
            ConsignmentDataStore.Listing own = new ConsignmentDataStore.Listing();
            own.id = 200 + k; own.marketType = 33; own.item = PlayerAccount.createStandardEquipItem(17);
            own.price = 100_000L; own.currencyType = 170; own.createdAtMs = 100L + k * 50L; own.expireMs = 9_999_999_999L;
            own.sellerId = viewerId; own.sellerName = "Viewer";
            active.add(own);
        }
        List<ConsignmentDataStore.Listing> safe = ConsignmentDataStore.selectSafePacketListings(active, viewerId);
        check(safe.size() == ConsignmentDataStore.MAX_LISTINGS_PER_PACKET,
            "selectSafePacketListings phải cắt đúng 60 tin: " + safe.size());
        check(safe.get(0).sellerId == viewerId && safe.get(1).sellerId == viewerId
            && safe.get(0).createdAtMs > safe.get(1).createdAtMs,
            "2 tin cũ của viewerId phải được ưu tiên lên đầu (mới nhất trước)");
        int wireBytes = measureWireBytes(safe);
        check(wireBytes <= ConsignmentDataStore.MAX_PACKET_BYTES, "Packet bytes vượt 48,000: " + wireBytes);

        // Kiểm tra dừng theo byte limit (< 60 tin) khi mỗi tin rất nặng
        List<ConsignmentDataStore.Listing> heavy = new ArrayList<>(50);
        String longSeller = "S".repeat(900);
        for (int i = 0; i < 50; i++) {
            ConsignmentDataStore.Listing l = new ConsignmentDataStore.Listing();
            l.id = 500 + i; l.marketType = 33;
            PlayerAccount.ItemInst big = PlayerAccount.createStandardEquipItem(17);
            for (int st = 0; st < 5; st++) big.socketStones.add(new PlayerAccount.ItemInst(145, 1));
            for (int sl = 0; sl < 5; sl++) big.socketSouls.add(new PlayerAccount.ItemInst(104, 1));
            l.item = big; l.price = 500_000L; l.currencyType = 170; l.createdAtMs = 500_000L + i;
            l.expireMs = 9_999_999_999L; l.sellerId = 3_000 + i; l.sellerName = longSeller;
            heavy.add(l);
        }
        List<ConsignmentDataStore.Listing> heavySafe = ConsignmentDataStore.selectSafePacketListings(heavy, viewerId);
        int heavyBytes = measureWireBytes(heavySafe);
        check(!heavySafe.isEmpty() && heavySafe.size() < 50 && heavyBytes <= ConsignmentDataStore.MAX_PACKET_BYTES,
            "Tin nặng phải dừng trước 50 tin khi chạm trần 48KB (cnt=" + heavySafe.size() + ", bytes=" + heavyBytes + ")");

        // Kiểm tra sendListings cmd=33 & cmd=111 qua ConsignmentManager
        synchronized (ConsignmentDataStore.MARKET_LOCK) { for (ConsignmentDataStore.Listing l : active) ConsignmentDataStore.addListingLocked(l); }
        PlayerAccount viewer = mkPlayer(viewerId, "Viewer", 1, 20, 0L); MockConn mc = (MockConn) viewer.conn;
        ConsignmentManager.sendListings(viewer, ConsignmentManager.CMD_EQUIP, 5_000_000L);
        ConsignmentManager.sendListings(viewer, ConsignmentManager.CMD_SKIN, 5_000_000L);
        SentPkt pkt33 = mc.lastSub(33, 0), pkt111 = mc.lastSub(111, 0);
        check(pkt33 != null && pkt33.data.length <= ConsignmentDataStore.MAX_PACKET_BYTES && pkt111 != null, "cmd=33/111 phải gửi an toàn <= 48KB");
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(pkt33.data))) { in.readByte(); check(in.readInt() == 60, "cmd=33 phải gửi 60 tin"); }
    }

    private static int measureWireBytes(List<ConsignmentDataStore.Listing> list) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream(4096); DataOutputStream dos = new DataOutputStream(baos);
        dos.writeByte(0); dos.writeInt(list.size());
        for (ConsignmentDataStore.Listing l : list) ConsignmentManager.writeListingEntry(dos, l);
        dos.flush(); return baos.size();
    }

    private static void verifyShenronPersistence(Path tmpDir) throws Exception {
        Path prevSaveDir = PlayerAccount.saveDir;
        GameWorld.ZoneInstance z5 = GameWorld.getZone(5, (byte) 0);
        PlayerAccount p = mkPlayer(9405, "ShenronSave", 1, 30, 0L);
        PlayerAccount loaded = null;
        try {
            PlayerAccount.saveDir = tmpDir;
            DragonShenronManager.resetAllForTest();
            p.mapId = 5; p.zoneId = 0; p.recalcStats(true);
            long baseAtk = p.attack;
            for (int id = DragonShenronManager.BALL_MIN_ID; id <= DragonShenronManager.BALL_MAX_ID; id++) {
                p.addItemToBag(new PlayerAccount.ItemInst(id, 1));
            }
            long now = System.currentTimeMillis();
            check(DragonShenronManager.trySummonFromBag(p, 0, now)
                && DragonShenronManager.handleWishMenuSelect(p, DragonShenronManager.WISH_OPTIONS[3], now + 50L),
                "Ước Rồng Thần +20% SĐ phải thành công");
            check(p.shenronBuffType == 3 && p.shenronBuffUntilMs > now && p.shenronCooldownUntilMs > now
                && p.attack == Math.round(baseAtk * 1.20), "Phải lưu buff & cooldown trực tiếp lên PlayerAccount");

            // Giả lập restart server: xóa toàn bộ RAM Rồng Thần & load lại từ JSON
            AsyncStoreIoExecutor.flushAllSync(3000L);
            DragonShenronManager.resetAllForTest();
            Path jsonFile = tmpDir.resolve(p.username + ".json");
            loaded = PlayerAccount.loadFromJson(jsonFile);
            check(loaded != null && loaded.shenronBuffType == 3 && loaded.shenronBuffUntilMs == p.shenronBuffUntilMs
                && loaded.shenronCooldownUntilMs == p.shenronCooldownUntilMs
                && loaded.attack == Math.round(baseAtk * 1.20),
                "Reload JSON sau restart phải giữ nguyên buff 60p, cooldown 5p và chỉ số +20% SĐ");
            check(DragonShenronManager.getCooldownRemainingMs(loaded, now + 1_000L) > 0L,
                "Sau reload JSON phải vẫn còn cooldown 5p");
            for (int id = DragonShenronManager.BALL_MIN_ID; id <= DragonShenronManager.BALL_MAX_ID; id++) {
                loaded.addItemToBag(new PlayerAccount.ItemInst(id, 1));
            }
            check(!DragonShenronManager.trySummonFromBag(loaded, 0, now + 1_000L), "Cooldown sau reload phải chặn gọi lại");

            loaded.conn = new MockConn();
            z5.players.add(loaded);
            check(AdminChatCommandManager.handleChatCommand(loaded, "/rsdragon") && loaded.shenronCooldownUntilMs == 0L,
                "/rsdragon phải reset shenronCooldownUntilMs về 0 và save");
            PlayerAccount reloadedAfterCmd = PlayerAccount.loadFromJson(jsonFile);
            check(reloadedAfterCmd != null && reloadedAfterCmd.shenronCooldownUntilMs == 0L,
                "Cooldown reset qua /rsdragon phải lưu bền vào JSON");

            DragonShenronManager.tick(loaded.shenronBuffUntilMs + 100L);
            check(loaded.shenronBuffType == 0 && loaded.shenronBuffUntilMs == 0L && loaded.attack == baseAtk,
                "Hết hạn buff 60p qua tick phải xóa buff bền và trả SĐ về gốc");
        } finally {
            if (loaded != null) z5.players.remove(loaded);
            PlayerAccount.saveDir = prevSaveDir;
        }
    }

    private static void verifyMailboxFeeAndUnclaimedPriority(Path mailFile) throws Exception {
        MailboxDataStore.setStorageFileForTest(mailFile);
        MailboxManager.resetCooldownsForTest();
        check(MailboxManager.MAIL_ATTACH_FEE_GOLD == 50_000L, "MAIL_ATTACH_FEE_GOLD phải là 50,000");

        PlayerAccount sender = mkPlayer(9406, "MailFeeSender", 1, 20, 0L);
        PlayerAccount recv = mkPlayer(9407, "MailFeeRecv", 2, 20, 0L);
        PlayerAccount.ACCOUNTS.put(sender.username, sender);
        PlayerAccount.ACCOUNTS.put(recv.username, recv);
        sender.bagItems[0] = PlayerAccount.createStandardEquipItem(1);

        // 1. Thư chữ (không đồ) với 0 Vàng -> 0 phí
        MailboxManager.handlePacketAt(sender, pktSendMail("MailFeeRecv", "Text only", "Hello", null), 10_000L);
        check(sender.gold == 0L && MailboxDataStore.getInbox(recv.playerId).size() == 1, "Thư chữ không đồ phải miễn phí 0 Vàng");

        // 2. Thư kèm đồ khi thiếu 50,000 Vàng -> chặn sạch, giữ nguyên túi đồ
        sender.gold = 49_999L;
        MailboxManager.handlePacketAt(sender, pktSendMail("MailFeeRecv", "With item", "Hi", new int[]{0, 1, 1}), 20_000L);
        check(sender.gold == 49_999L && sender.bagItems[0] != null
            && "Cần 50.000 Vàng phí gửi thư kèm vật phẩm!".equals(((MockConn) sender.conn).lastToast()),
            "Thiếu 50k Vàng phải chặn gửi thư kèm đồ và giữ nguyên túi đồ");

        // 3. Đủ 60,000 Vàng -> trừ 50,000, còn 10,000, gửi cmd=69 & toast phí
        sender.gold = 60_000L;
        ((MockConn) sender.conn).sent.clear();
        MailboxManager.handlePacketAt(sender, pktSendMail("MailFeeRecv", "With item ok", "Gift", new int[]{0, 1, 1}), 30_000L);
        check(sender.gold == 10_000L && sender.bagItems[0] == null && ((MockConn) sender.conn).last(69) != null
            && ((MockConn) sender.conn).lastToast().contains("50.000"),
            "Gửi thư kèm đồ hợp lệ phải trừ 50,000 Vàng, gửi cmd=69 và toast rõ phí");

        // 4. 60 thư trong inbox (2 thư có quà cũ nhất + 58 thư chữ/đã nhận mới hơn) -> Top 50 luôn giữ cả 2 thư có quà!
        PlayerAccount richBox = mkPlayer(9408, "Inbox60", 1, 20, 0L);
        synchronized (MailboxDataStore.MAIL_LOCK) {
            for (int g = 0; g < 2; g++) MailboxDataStore.addMailLocked(mkMail(8000 + g, richBox, "OldGift" + g, 1_000L + g * 100L, false, true));
            for (int t = 0; t < 58; t++) MailboxDataStore.addMailLocked(mkMail(8100 + t, richBox, "Text" + t, 100_000L + t * 100L, true, false));
        }
        List<MailboxDataStore.MailRecord> top50 = MailboxDataStore.getInbox(richBox.playerId);
        check(top50.size() == 50 && "OldGift1".equals(top50.get(0).title) && "OldGift0".equals(top50.get(1).title),
            "getInbox phải ưu tiên 2 thư còn quà cũ lên đầu Top 50");
        MailboxManager.sendSystemMail(richBox.playerId, "NewGift", "New", List.of(new PlayerAccount.ItemInst(170, 50)));
        List<MailboxDataStore.MailRecord> afterAdd = MailboxDataStore.getInbox(richBox.playerId);
        check(afterAdd.stream().anyMatch(m -> "OldGift0".equals(m.title)) && afterAdd.stream().anyMatch(m -> "OldGift1".equals(m.title)),
            "Dọn thư quá trần chỉ được xóa thư chữ đã đọc, tuyệt đối không xóa thư còn quà");
    }

    private static MailboxDataStore.MailRecord mkMail(int id, PlayerAccount r, String title, long at, boolean claimed, boolean withGift) {
        MailboxDataStore.MailRecord m = new MailboxDataStore.MailRecord();
        m.id = id; m.senderName = "System"; m.receiverId = r.playerId; m.receiverName = r.name;
        m.title = title; m.content = "Body"; m.createdAtMs = at; m.read = true; m.claimed = claimed; m.deletedBySender = true;
        if (withGift) m.items.add(new PlayerAccount.ItemInst(170, 100));
        return m;
    }

    private static void verifyDailyQuestVnTimezone() {
        ZoneId vn = ZoneId.of("Asia/Ho_Chi_Minh");
        check(vn.equals(DailyQuestManager.VN_ZONE), "DailyQuestManager.VN_ZONE phải là Asia/Ho_Chi_Minh");
        PlayerAccount p = mkPlayer(9409, "DailyVn", 1, 10, 0L);
        long vnToday = LocalDate.now(vn).toEpochDay();
        p.dailyQuestEpochDay = vnToday - 1L;
        p.dailyProgress[0] = 42;
        DailyQuestManager.ensureDailyReset(p);
        check(p.dailyQuestEpochDay == vnToday && p.dailyProgress[0] == 0, "ensureDailyReset phải reset theo giờ VN");
    }

    private static DataInputStream pktSendMail(String to, String title, String content, int[] attach) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream(128); DataOutputStream dos = new DataOutputStream(baos);
        dos.writeByte(1); dos.writeUTF(to); dos.writeUTF(title); dos.writeUTF(content);
        if (attach == null) dos.writeByte(0); else { dos.writeByte(1); dos.writeInt(attach[0]); dos.writeInt(attach[1]); dos.writeInt(attach[2]); }
        dos.flush(); return new DataInputStream(new ByteArrayInputStream(baos.toByteArray()));
    }

    private static void deleteDir(Path dir) {
        if (dir == null || !Files.exists(dir)) return;
        try (var s = Files.walk(dir)) { s.sorted(Comparator.reverseOrder()).forEach(f -> { try { Files.deleteIfExists(f); } catch (IOException ignored) {} }); } catch (IOException ignored) {}
    }
}
