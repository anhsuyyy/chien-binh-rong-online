package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.io.*;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Smoke test Hệ thống Giao dịch trực tiếp 0% thuế (<= 400 dòng):
 *  - Giao dịch thành công 0% thuế (equip +10/đá/sao + stack + Vàng), kiểm tra format cmd=91 sub=3 & trade_audit.log
 *  - Chặn item khóa (ItemTradePolicy #374, cải trang, NV, item.locked), chặn sửa sau Khóa, chặn Xác nhận < 3s
 *  - Chặn đầy túi 40/40 (rollback 100%) vs đổi 1 lấy 1 khi 40/40
 *  - Chặn trùng slot, sai qty, >12 món, Vàng âm / >2 tỷ; tự hủy khi đổi map/khu, chết, disconnect, timeout & Duel 1v1.
 */
public final class PlayerTradeSmokeTest {
    private static int checks = 0;

    private PlayerTradeSmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("PLAYER_TRADE_SMOKE_FAIL: " + msg);
        checks++;
    }

    private static final class SentPkt {
        final int cmd;
        final byte[] data;
        SentPkt(int cmd, byte[] data) { this.cmd = cmd; this.data = data; }
    }

    private static final class RecordingConn extends Connection {
        final List<SentPkt> sent = new ArrayList<>();
        private Method mGetCmd, mGetData;
        @Override public boolean isConnected() { return true; }
        @Override public int sendTCP(Object obj) {
            try {
                if (mGetCmd == null) {
                    Class<?> b = Class.forName("NetBridge");
                    mGetCmd = b.getMethod("getCmd", Object.class); mGetData = b.getMethod("getData", Object.class);
                }
                int cmd = ((Byte) mGetCmd.invoke(null, obj)) & 0xFF;
                byte[] d = (byte[]) mGetData.invoke(null, obj);
                sent.add(new SentPkt(cmd, d != null ? d : new byte[0]));
            } catch (Exception e) { throw new RuntimeException(e); }
            return 1;
        }
        String lastToast() throws IOException {
            for (int i = sent.size() - 1; i >= 0; i--) if (sent.get(i).cmd == 9) return new DataInputStream(new ByteArrayInputStream(sent.get(i).data)).readUTF();
            return "";
        }
        boolean hasCmd91Sub(int sub) { return lastCmd91Sub(sub) != null; }
        SentPkt lastCmd91Sub(int sub) {
            for (int i = sent.size() - 1; i >= 0; i--) {
                SentPkt p = sent.get(i);
                if (p.cmd == 91 && p.data.length > 0 && (p.data[0] & 0xFF) == sub) return p;
            }
            return null;
        }
    }

    private static PlayerAccount mkTrader(GameWorld.ZoneInstance z, int pid, String name, float x, long gold) {
        PlayerAccount p = new PlayerAccount();
        p.username = "__trade_smoke_" + pid + "__";
        p.initCharacter(name, 1); p.playerId = pid; p.mapId = z.mapId; p.zoneId = z.zoneId;
        p.x = x; p.y = 300f; p.level = (pid % 2 == 0) ? 2 : 1; p.gold = gold;
        p.recalcStats(true); p.conn = new RecordingConn(); z.players.add(p);
        return p;
    }

    private static DataInputStream pktInt(int sub, int val) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream(8);
        DataOutputStream o = new DataOutputStream(b);
        o.writeByte(sub); o.writeInt(val); o.flush();
        return new DataInputStream(new ByteArrayInputStream(b.toByteArray()));
    }

    private static DataInputStream pktLock(long gold, int[]... entries) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream(64);
        DataOutputStream o = new DataOutputStream(b);
        o.writeByte(3); o.writeLong(gold); o.writeByte(entries.length);
        for (int[] e : entries) { o.writeInt(e[0]); o.writeInt(e[1]); o.writeInt(e[2]); }
        o.flush();
        return new DataInputStream(new ByteArrayInputStream(b.toByteArray()));
    }

    public static int verifyAll(Path root) throws Exception {
        checks = 0;
        check(FeatureFlags.ENABLE_PLAYER_TRADE, "ENABLE_PLAYER_TRADE phải bật true");
        check(Files.readAllLines(root.resolve("Server/src/tlr/server/PlayerTradeManager.java")).size() <= 400, "PlayerTradeManager.java <= 400 dòng");
        check(Files.readAllLines(root.resolve("Server/src/tlr/server/PlayerTradeExecutor.java")).size() <= 400, "PlayerTradeExecutor.java <= 400 dòng");
        check(Files.readAllLines(root.resolve("Server/src/tlr/server/PlayerTradeSmokeTest.java")).size() <= 400, "PlayerTradeSmokeTest.java <= 400 dòng");
        check(Files.readAllLines(root.resolve("Client/patch_src/TradeUiHelper.java")).size() <= 400, "TradeUiHelper.java <= 400 dòng");

        GameWorld.ZoneInstance z = GameWorld.getZone(5, (byte) 0);
        try {
            PlayerTradeManager.resetForTest();
            verifySuccessZeroTaxAndAudit(root, z);
            PlayerTradeManager.resetForTest();
            verifyLockedItemsAndInvalidInputs(z);
            PlayerTradeManager.resetForTest();
            verifyFullBagRollbackAndExactSwap(z);
            PlayerTradeManager.resetForTest();
            verifyAutoCancelsAndPreconditions(z);
            PlayerTradeManager.resetForTest();
            verifyBaitAndSwitchAndBagGuards(z);
            verifyStackOverflowAndLockedSeparation();
            verifyRateLimiterRules();
        } finally {
            PlayerTradeManager.resetForTest();
            z.players.removeIf(pl -> pl != null && pl.username != null && pl.username.startsWith("__trade_smoke_"));
        }
        return checks;
    }

    private static void verifySuccessZeroTaxAndAudit(Path root, GameWorld.ZoneInstance z) throws Exception {
        PlayerAccount p1 = mkTrader(z, 9101, "GokuTrade", 500f, 1_000_000L);
        PlayerAccount p2 = mkTrader(z, 9102, "VegetaTrade", 650f, 500_000L);
        try {
            PlayerAccount.ItemInst armor = PlayerAccount.createStandardEquipItem(1);
            ForgeSystem.setOptParam(armor, ForgeConfig.OPT_UPGRADE_LEVEL, 10);
            ForgeSystem.setOptParam(armor, ForgeConfig.OPT_STAR_SLOTS, 5);
            armor.socketStones.add(new PlayerAccount.ItemInst(145, 1));
            armor.socketSouls.add(new PlayerAccount.ItemInst(184, 1));
            armor.socketSouls.add(new PlayerAccount.ItemInst(104, 1));
            ForgeSystem.repairLegacyForgedOptions(armor);
            p1.bagItems[0] = armor;
            p1.bagItems[1] = new PlayerAccount.ItemInst(175, 10);

            p2.bagItems[0] = new PlayerAccount.ItemInst(182, 3);
            p2.bagItems[1] = PlayerAccount.createStandardEquipItem(2);

            long t = 100_000L;
            PlayerTradeManager.handleCmd91At(p1, pktInt(0, p2.playerId), t);
            check(((RecordingConn) p2.conn).hasCmd91Sub(0), "p2 phải nhận lời mời cmd=91 sub=0");

            // Cooldown 5s
            PlayerTradeManager.handleCmd91At(p1, pktInt(0, p2.playerId), t + 2_000L);
            check(((RecordingConn) p1.conn).lastToast().contains("chờ"), "Phải chặn spam mời < 5s");

            PlayerTradeManager.handleCmd91At(p2, pktInt(1, p1.playerId), t + 2_500L);
            check(PlayerTradeManager.hasActiveSession(p1.playerId) && PlayerTradeManager.hasActiveSession(p2.playerId), "Phải mở session giao dịch");

            PlayerTradeManager.handleCmd91At(p1, pktLock(250_000L, new int[]{0, 1, 1}, new int[]{1, 175, 4}), t + 3_000L);
            SentPkt lockPkt = ((RecordingConn) p2.conn).lastCmd91Sub(3);
            check(lockPkt != null, "p2 phải nhận gói sub=3 của p1");
            DataInputStream dis = new DataInputStream(new ByteArrayInputStream(lockPkt.data));
            check(dis.readByte() == 3 && dis.readLong() == 250_000L && dis.readByte() == 2, "Sai header gói cmd=91 sub=3");
            check(dis.readInt() == 1 && dis.readInt() == 1, "Sai item #1 đầu trong sub=3");

            // Chặn sửa sau khi đã Khóa
            ((RecordingConn) p1.conn).sent.clear();
            PlayerTradeManager.handleCmd91At(p1, pktLock(0L), t + 3_200L);
            check(((RecordingConn) p1.conn).lastToast().contains("không thể sửa"), "Đã Khóa phải cấm sửa lại");

            // Chặn xác nhận trước khi bên kia Khóa
            ((RecordingConn) p1.conn).sent.clear();
            PlayerTradeManager.handleCmd91At(p1, pktInt(4, p2.playerId), t + 3_500L);
            check(((RecordingConn) p1.conn).hasCmd91Sub(4), "Xác nhận sớm phải trả sub=4 mở khóa nút");

            // Bên 2 Khóa lúc t + 4_000
            PlayerTradeManager.handleCmd91At(p2, pktLock(100_000L, new int[]{0, 182, 2}, new int[]{1, 2, 1}), t + 4_000L);

            // Chặn xác nhận trước 3s
            ((RecordingConn) p1.conn).sent.clear();
            PlayerTradeManager.handleCmd91At(p1, pktInt(4, p2.playerId), t + 5_500L);
            check(((RecordingConn) p1.conn).lastToast().contains("chờ") && ((RecordingConn) p1.conn).hasCmd91Sub(4), "Phải chặn xác nhận < 3s");

            // Xác nhận sau >= 3s
            PlayerTradeManager.handleCmd91At(p1, pktInt(4, p2.playerId), t + 7_100L);
            PlayerTradeManager.handleCmd91At(p2, pktInt(4, p1.playerId), t + 7_200L);

            check(!PlayerTradeManager.hasActiveSession(p1.playerId), "Session phải đóng sau khi thành công");
            check(p1.gold == 850_000L && p2.gold == 650_000L && (p1.gold + p2.gold) == 1_500_000L, "Thuế 0%: tổng Vàng phải bảo toàn 100%");
            check(p1.bagItems[1] != null && p1.bagItems[1].templateId == 175 && p1.bagItems[1].quantity == 6, "Tách stack #175 sai số lượng còn lại");
            check(p1.countItemInBag(182) == 2 && p1.countItemInBag(2) == 1, "p1 phải nhận đủ #182x2 và #2x1");
            check(p2.countItemInBag(175) == 4 && p2.bagItems[0] != null && p2.bagItems[0].quantity == 1, "p2 phải nhận #175x4 và còn #182x1");
            PlayerAccount.ItemInst receivedArmor = null;
            for (PlayerAccount.ItemInst it : p2.bagItems) if (it != null && it.templateId == 1) receivedArmor = it;
            check(receivedArmor != null && ForgeSystem.getUpgradeLevel(receivedArmor) == 10 && receivedArmor.socketStones.size() == 1 && receivedArmor.socketSouls.size() == 2, "Trang bị +10/đá/sao phải giữ nguyên 100%");

            AsyncStoreIoExecutor.flushAllSync(3000L);
            Path auditLog = TlrServerMain.resolveDataFile("logs/trade_audit.log");
            check(Files.isRegularFile(auditLog) && Files.readString(auditLog, StandardCharsets.UTF_8).contains("GokuTrade"), "Phải ghi trade_audit.log");
        } finally {
            z.players.remove(p1); z.players.remove(p2);
        }
    }

    private static void verifyLockedItemsAndInvalidInputs(GameWorld.ZoneInstance z) throws Exception {
        PlayerAccount p1 = mkTrader(z, 9103, "LockTestA", 500f, 100_000L);
        PlayerAccount p2 = mkTrader(z, 9104, "LockTestB", 550f, 100_000L);
        try {
            p1.bagItems[0] = new PlayerAccount.ItemInst(374, 1); // Potara khóa GD
            p1.bagItems[1] = PlayerAccount.createStandardEquipItem(152); // Cải trang khóa GD
            p1.bagItems[2] = new PlayerAccount.ItemInst(162, 1); // Vật phẩm NV khóa GD
            PlayerAccount.ItemInst manualLock = PlayerAccount.createStandardEquipItem(1);
            manualLock.locked = true;
            p1.bagItems[3] = manualLock;
            p1.bagItems[4] = new PlayerAccount.ItemInst(175, 5);

            long t = 200_000L;
            PlayerTradeManager.handleCmd91At(p1, pktInt(0, p2.playerId), t);
            PlayerTradeManager.handleCmd91At(p2, pktInt(1, p1.playerId), t + 100);

            for (int slot = 0; slot <= 3; slot++) {
                ((RecordingConn) p1.conn).sent.clear();
                int tpl = p1.bagItems[slot].templateId;
                PlayerTradeManager.handleCmd91At(p1, pktLock(0L, new int[]{slot, tpl, 1}), t + 200 + slot);
                check(((RecordingConn) p1.conn).hasCmd91Sub(5), "Phải chặn item khóa ở slot " + slot);
            }
            // Trùng slot
            PlayerTradeManager.handleCmd91At(p1, pktLock(0L, new int[]{4, 175, 1}, new int[]{4, 175, 2}), t + 300);
            check(((RecordingConn) p1.conn).hasCmd91Sub(5), "Phải chặn trùng ô túi");
            // Vượt số lượng & qty <= 0
            PlayerTradeManager.handleCmd91At(p1, pktLock(0L, new int[]{4, 175, 6}), t + 310);
            check(((RecordingConn) p1.conn).hasCmd91Sub(5), "Phải chặn vượt số lượng thực tế");
            PlayerTradeManager.handleCmd91At(p1, pktLock(0L, new int[]{4, 175, 0}), t + 320);
            check(((RecordingConn) p1.conn).hasCmd91Sub(5), "Phải chặn qty <= 0");
            // > 12 món
            int[][] tooMany = new int[13][3];
            for (int i = 0; i < 13; i++) tooMany[i] = new int[]{4, 175, 1};
            PlayerTradeManager.handleCmd91At(p1, pktLock(0L, tooMany), t + 330);
            check(((RecordingConn) p1.conn).hasCmd91Sub(5), "Phải chặn > 12 ô giao dịch");
            // Vàng âm, > 2 tỷ, > p.gold
            p1.gold = 3_000_000_000L;
            PlayerTradeManager.handleCmd91At(p1, pktLock(-1L), t + 340);
            check(((RecordingConn) p1.conn).hasCmd91Sub(5), "Phải chặn Vàng âm");
            PlayerTradeManager.handleCmd91At(p1, pktLock(2_000_000_001L), t + 350);
            check(((RecordingConn) p1.conn).hasCmd91Sub(5), "Phải chặn Vàng > 2 tỷ");
            p1.gold = 50_000L;
            PlayerTradeManager.handleCmd91At(p1, pktLock(60_000L), t + 360);
            check(((RecordingConn) p1.conn).hasCmd91Sub(5), "Phải chặn Vàng > số dư");
        } finally {
            z.players.remove(p1); z.players.remove(p2);
        }
    }

    private static void verifyFullBagRollbackAndExactSwap(GameWorld.ZoneInstance z) throws Exception {
        PlayerAccount p1 = mkTrader(z, 9105, "FullA", 500f, 100_000L);
        PlayerAccount p2 = mkTrader(z, 9106, "FullB", 550f, 100_000L);
        try {
            p1.bagItems[0] = PlayerAccount.createStandardEquipItem(1);
            for (int i = 0; i < 40; i++) p2.bagItems[i] = PlayerAccount.createStandardEquipItem(2);
            long t = 300_000L;
            PlayerTradeManager.handleCmd91At(p1, pktInt(0, p2.playerId), t);
            PlayerTradeManager.handleCmd91At(p2, pktInt(1, p1.playerId), t + 100);
            PlayerTradeManager.handleCmd91At(p1, pktLock(50_000L, new int[]{0, 1, 1}), t + 200);
            PlayerTradeManager.handleCmd91At(p2, pktLock(0L), t + 300);
            PlayerTradeManager.handleCmd91At(p1, pktInt(4, p2.playerId), t + 3_500);
            PlayerTradeManager.handleCmd91At(p2, pktInt(4, p1.playerId), t + 3_600);
            check(!PlayerTradeManager.hasActiveSession(p1.playerId), "Đầy túi phải hủy giao dịch sạch");
            check(p1.gold == 100_000L && p2.gold == 100_000L && p1.bagItems[0] != null, "Đầy túi phải rollback 100% Vàng & đồ");

            // Ngược lại: p2 đầy 40/40 nhưng đưa ra 1 món đổi lấy 1 món -> đủ chỗ -> thành công!
            PlayerTradeManager.resetForTest();
            PlayerTradeManager.handleCmd91At(p1, pktInt(0, p2.playerId), t + 10_000);
            PlayerTradeManager.handleCmd91At(p2, pktInt(1, p1.playerId), t + 10_100);
            PlayerTradeManager.handleCmd91At(p1, pktLock(0L, new int[]{0, 1, 1}), t + 10_200);
            PlayerTradeManager.handleCmd91At(p2, pktLock(0L, new int[]{0, 2, 1}), t + 10_300);
            PlayerTradeManager.handleCmd91At(p1, pktInt(4, p2.playerId), t + 13_500);
            PlayerTradeManager.handleCmd91At(p2, pktInt(4, p1.playerId), t + 13_600);
            check(p2.bagItems[0] != null && p2.bagItems[0].templateId == 1 && p1.countItemInBag(2) == 1, "40/40 đổi 1-1 phải thành công");
        } finally {
            z.players.remove(p1); z.players.remove(p2);
        }
    }

    private static void verifyAutoCancelsAndPreconditions(GameWorld.ZoneInstance z) throws Exception {
        PlayerAccount p1 = mkTrader(z, 9107, "PreA", 500f, 10_000L);
        PlayerAccount p2 = mkTrader(z, 9108, "PreB", 1100f, 10_000L); // > 450px
        try {
            long t = 400_000L;
            PlayerTradeManager.handleCmd91At(p1, pktInt(0, p2.playerId), t);
            check(!PlayerTradeManager.hasPendingInvite(p2.playerId), "Khoảng cách >450px phải chặn mời");

            p2.x = 650f; p2.zoneId = 1;
            PlayerTradeManager.handleCmd91At(p1, pktInt(0, p2.playerId), t + 6_000);
            check(!PlayerTradeManager.hasPendingInvite(p2.playerId), "Khác khu phải chặn mời");

            p2.zoneId = 0; p2.hp = 0L;
            PlayerTradeManager.handleCmd91At(p1, pktInt(0, p2.playerId), t + 12_000);
            check(!PlayerTradeManager.hasPendingInvite(p2.playerId), "Người chết phải chặn mời");
            p2.hp = p2.maxHp;

            // Đang Duel 1v1
            PlayerAccount dueler = mkTrader(z, 9109, "DuelC", 600f, 10_000L);
            dueler.mapId = 16; dueler.x = 1260f;
            BossAiManager.BossRuntime rt = PrivateDuelBossManager.trySpawnPrivateDuel(dueler, PrivateDuelBossManager.BOSS_TAU_PAY_PAY);
            check(rt != null, "Phải spawn được Duel Boss 1v1 để test");
            p1.mapId = 16; p1.x = 1260f;
            PlayerTradeManager.handleCmd91At(p1, pktInt(0, dueler.playerId), t + 18_000);
            check(!PlayerTradeManager.hasPendingInvite(dueler.playerId), "Đang Duel 1v1 phải chặn giao dịch");
            PrivateDuelBossManager.despawnByOwner(dueler.playerId);
            z.players.remove(dueler);
            p1.mapId = 5; p1.x = 500f;

            // Tự hủy khi đổi khu, chết, disconnect, hết 15s / 120s
            PlayerTradeManager.handleCmd91At(p1, pktInt(0, p2.playerId), t + 24_000);
            check(PlayerTradeManager.hasPendingInvite(p2.playerId), "Phải có lời mời");
            PlayerTradeManager.tick(t + 40_000);
            check(!PlayerTradeManager.hasPendingInvite(p2.playerId), "Lời mời phải tự hết hạn sau 15s");

            PlayerTradeManager.handleCmd91At(p1, pktInt(0, p2.playerId), t + 46_000);
            PlayerTradeManager.handleCmd91At(p2, pktInt(1, p1.playerId), t + 46_500);
            check(PlayerTradeManager.hasActiveSession(p1.playerId), "Phải đang giao dịch");
            PlayerTradeManager.onPlayerChangeZoneOrMap(p1);
            check(!PlayerTradeManager.hasActiveSession(p1.playerId), "Đổi map/khu phải tự hủy giao dịch");

            PlayerTradeManager.handleCmd91At(p1, pktInt(0, p2.playerId), t + 52_000);
            PlayerTradeManager.handleCmd91At(p2, pktInt(1, p1.playerId), t + 52_500);
            PlayerTradeManager.onPlayerDied(p2);
            check(!PlayerTradeManager.hasActiveSession(p1.playerId), "Chết phải tự hủy giao dịch");

            PlayerTradeManager.handleCmd91At(p1, pktInt(0, p2.playerId), t + 58_000);
            PlayerTradeManager.handleCmd91At(p2, pktInt(1, p1.playerId), t + 58_500);
            PlayerTradeManager.onPlayerDisconnect(p1);
            check(!PlayerTradeManager.hasActiveSession(p2.playerId), "Disconnect phải tự hủy giao dịch");

            PlayerTradeManager.handleCmd91At(p1, pktInt(0, p2.playerId), t + 64_000);
            PlayerTradeManager.handleCmd91At(p2, pktInt(1, p1.playerId), t + 64_500);
            PlayerTradeManager.tick(t + 190_000);
            check(!PlayerTradeManager.hasActiveSession(p1.playerId), "Quá 120s phải tự hủy giao dịch");
        } finally {
            z.players.remove(p1); z.players.remove(p2);
        }
    }

    private static void verifyBaitAndSwitchAndBagGuards(GameWorld.ZoneInstance z) throws Exception {
        PlayerAccount p1 = mkTrader(z, 9111, "GuardA", 500f, 100_000L);
        PlayerAccount p2 = mkTrader(z, 9112, "GuardB", 550f, 100_000L);
        try {
            PlayerAccount.ItemInst forged = PlayerAccount.createStandardEquipItem(1);
            ForgeSystem.setOptParam(forged, ForgeConfig.OPT_UPGRADE_LEVEL, 10);
            forged.socketStones.add(new PlayerAccount.ItemInst(145, 1));
            ForgeSystem.repairLegacyForgedOptions(forged);
            p1.bagItems[0] = forged;
            long t = 600_000L;
            PlayerTradeManager.handleCmd91At(p1, pktInt(0, p2.playerId), t);
            PlayerTradeManager.handleCmd91At(p2, pktInt(1, p1.playerId), t + 100);
            check(PlayerTradeManager.isInActiveTrade(p1.playerId), "isInActiveTrade phải true khi đang GD");
            PlayerTradeManager.handleCmd91At(p1, pktLock(0L, new int[]{0, 1, 1}), t + 200);
            PlayerTradeManager.handleCmd91At(p2, pktLock(0L), t + 300);

            BagEquipManager.handleInventoryAction(p1, (byte) 0, 0, 0);
            check(p1.bodyItems[0] == null && ((RecordingConn) p1.conn).lastToast().contains("Đang giao dịch"), "Phải chặn mặc đồ khi đang GD");
            ShopManager.handleShopSell(p1, 0, (byte) 1);
            check(p1.bagItems[0] != null && ((RecordingConn) p1.conn).lastToast().contains("Đang giao dịch"), "Phải chặn bán đồ khi đang GD");
            ForgeUpgradeManager.handleCmd46(p1, new DataInputStream(new ByteArrayInputStream(new byte[]{2})));
            check(((RecordingConn) p1.conn).lastToast().contains("Đang giao dịch"), "Phải chặn đập đồ khi đang GD");
            ClanChestService.depositBagSlotToChest(p1, 0);
            check(((RecordingConn) p1.conn).lastToast().contains("Đang giao dịch"), "Phải chặn cất rương bang khi đang GD");

            // Tráo sang món khác cùng templateId=1 (sạch +0) -> phải chặn commit
            p1.bagItems[0] = PlayerAccount.createStandardEquipItem(1);
            PlayerTradeManager.handleCmd91At(p1, pktInt(4, p2.playerId), t + 3_500);
            PlayerTradeManager.handleCmd91At(p2, pktInt(4, p1.playerId), t + 3_600);
            check(!PlayerTradeManager.isInActiveTrade(p1.playerId) && p2.countItemInBag(1) == 0, "Phải chặn tráo đồ cùng templateId");

            // Đột biến in-place trên cùng ItemInst ref -> phải chặn commit
            PlayerTradeManager.resetForTest();
            p1.bagItems[0] = forged;
            PlayerTradeManager.handleCmd91At(p1, pktInt(0, p2.playerId), t + 10_000);
            PlayerTradeManager.handleCmd91At(p2, pktInt(1, p1.playerId), t + 10_100);
            PlayerTradeManager.handleCmd91At(p1, pktLock(0L, new int[]{0, 1, 1}), t + 10_200);
            PlayerTradeManager.handleCmd91At(p2, pktLock(0L), t + 10_300);
            ForgeSystem.setOptParam(forged, ForgeConfig.OPT_UPGRADE_LEVEL, 1);
            PlayerTradeManager.handleCmd91At(p1, pktInt(4, p2.playerId), t + 13_500);
            PlayerTradeManager.handleCmd91At(p2, pktInt(4, p1.playerId), t + 13_600);
            check(!PlayerTradeManager.isInActiveTrade(p1.playerId) && p2.countItemInBag(1) == 0, "Phải chặn sửa thuộc tính item sau khi Khóa");
        } finally { z.players.remove(p1); z.players.remove(p2); }
    }

    private static void verifyStackOverflowAndLockedSeparation() {
        PlayerAccount p = new PlayerAccount(); p.initCharacter("StackGuard", 1);
        p.bagItems[0] = new PlayerAccount.ItemInst(175, Integer.MAX_VALUE - 2);
        PlayerAccount.ItemInst lk = new PlayerAccount.ItemInst(175, 1); lk.locked = true; p.bagItems[1] = lk;
        int slot = p.addItemToBag(new PlayerAccount.ItemInst(175, 5));
        check(slot == 2 && p.bagItems[0].quantity == Integer.MAX_VALUE - 2 && p.bagItems[1].quantity == 1 && p.bagItems[1].locked
            && p.bagItems[2] != null && p.bagItems[2].quantity == 5, "addItemToBag không được tràn int hoặc trộn stack locked");
    }

    private static void verifyRateLimiterRules() {
        long t = 5_000_000L; int c = 9910; ServerRateLimiter.onConnectionClosed(c);
        check(ServerRateLimiter.checkPacket(c, (byte) 91, (byte) 0, 8, t) == ServerRateLimiter.PacketDecision.ALLOW
            && ServerRateLimiter.checkPacket(c, (byte) 91, (byte) 2, 8, t + 20) == ServerRateLimiter.PacketDecision.ALLOW
            && ServerRateLimiter.checkPacket(c, (byte) 91, (byte) 3, 20, t + 120) == ServerRateLimiter.PacketDecision.ALLOW
            && ServerRateLimiter.checkPacket(c, (byte) 91, (byte) 4, 8, t + 140) == ServerRateLimiter.PacketDecision.DROP, "Sai rule ServerRateLimiter cmd=91");
        ServerRateLimiter.onConnectionClosed(c);
    }
}
