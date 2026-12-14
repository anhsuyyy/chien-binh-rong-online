package tlr.server;

import com.badlogic.gdx.utils.JsonReader;
import com.esotericsoftware.kryonet.Connection;

import java.io.*;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Smoke test hệ thống Danh hiệu leo Top BXH (HSD 30 ngày, chống spam thư, thu hồi hết hạn, <= 300 dòng).
 */
public final class RankingTitleRewardSmokeTest {
    private static int checks = 0;

    private RankingTitleRewardSmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("RANKING_TITLE_SMOKE_FAIL: " + msg);
        checks++;
    }

    private static final class SentPkt {
        final int cmd; final byte[] data;
        SentPkt(int cmd, byte[] data) { this.cmd = cmd; this.data = data; }
    }

    private static final class MockConn extends Connection {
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
        boolean hasToastContaining(String sub) throws IOException {
            for (int i = sent.size() - 1; i >= 0; i--) {
                if (sent.get(i).cmd == 9) {
                    String s = new DataInputStream(new ByteArrayInputStream(sent.get(i).data)).readUTF();
                    if (s.contains(sub)) return true;
                }
            }
            return false;
        }
        boolean hasCmd(int cmd) {
            for (SentPkt p : sent) if (p.cmd == cmd) return true;
            return false;
        }
    }

    private static PlayerAccount mkPlayer(int pid, String name, int level, long gold) {
        PlayerAccount p = new PlayerAccount();
        p.username = "__rk_title_" + pid;
        p.initCharacter(name, 1);
        p.playerId = pid; p.level = level; p.gold = gold;
        p.recalcStats(true); p.conn = new MockConn();
        PlayerAccount.ACCOUNTS.put(p.username, p);
        return p;
    }

    private static DataInputStream packetIn(byte[] bytes) {
        return new DataInputStream(new ByteArrayInputStream(bytes));
    }

    private static byte[] buildClaimPacket(int mailId) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream dos = new DataOutputStream(baos);
        dos.writeByte(3); dos.writeInt(mailId);
        return baos.toByteArray();
    }

    private static void deleteDir(Path dir) throws IOException {
        if (dir == null || !Files.exists(dir)) return;
        try (var s = Files.walk(dir)) {
            for (Path p : s.sorted(Comparator.reverseOrder()).toArray(Path[]::new)) Files.deleteIfExists(p);
        }
    }

    public static int verifyAll(Path root) throws Exception {
        checks = 0;
        Path srv = root.resolve("Server/src/tlr/server");
        check(Files.readAllLines(srv.resolve("RankingTitleRewardManager.java")).size() <= 350, "RankingTitleRewardManager <= 350");
        check(Files.readAllLines(srv.resolve("RankingTitleRewardSmokeTest.java")).size() <= 300, "RankingTitleRewardSmokeTest <= 300");

        Path tmp = Files.createTempDirectory("tlr_rk_title_smoke_");
        Path payoutFile = tmp.resolve("ranking_title_payout.json");
        Map<String, PlayerAccount> snapAcc = new HashMap<>(PlayerAccount.ACCOUNTS);
        try {
            RankingTitleRewardManager.setStorageFileForTest(payoutFile);
            MailboxDataStore.setStorageFileForTest(tmp.resolve("mail_store.json"));
            MailboxManager.resetCooldownsForTest();
            verifyMinScoreZeroGoldAndTop3(payoutFile);
            verifyAntiSpamExtendAndJsonAndExpiry(tmp, payoutFile);
        } finally {
            PlayerAccount.ACCOUNTS.clear(); PlayerAccount.ACCOUNTS.putAll(snapAcc);
            RankingTitleRewardManager.setStorageFileForTest(null);
            MailboxDataStore.setStorageFileForTest(null);
            MailboxManager.resetCooldownsForTest();
            InGameRankingManager.invalidateCacheForTest();
            deleteDir(tmp);
        }
        return checks;
    }

    private static void verifyMinScoreZeroGoldAndTop3(Path payoutFile) {
        PlayerAccount.ACCOUNTS.clear();
        PlayerAccount zeroGold = mkPlayer(9901, "ZeroGoldLv80", 80, 0L);
        PlayerAccount richLow = mkPlayer(9902, "RichLv5", 5, 50_000L);
        long now = System.currentTimeMillis() - 3L * 86_400_000L;

        RankingTitleRewardManager.PayoutResult res = RankingTitleRewardManager.runDailyPayout(now, true);
        check(res.executed && res.newGrants == 3, "2 acc (1 acc 0 Vàng) phải nhận 2 #383 + 1 #385 = 3 thư");
        List<MailboxDataStore.MailRecord> zgBox = MailboxDataStore.getInbox(zeroGold.playerId);
        check(zgBox.size() == 1 && zgBox.get(0).items.get(0).templateId == 383, "Acc 0 Vàng chỉ nhận #383, không nhận #385");
        List<MailboxDataStore.MailRecord> rBox = MailboxDataStore.getInbox(richLow.playerId);
        check(rBox.size() == 2 && rBox.stream().anyMatch(m -> m.items.get(0).templateId == 385), "Acc có Vàng phải nhận #385");
        check(Files.exists(payoutFile), "Phải ghi ranking_title_payout.json ra temp file");
    }

    private static void verifyAntiSpamExtendAndJsonAndExpiry(Path tmp, Path payoutFile) throws Exception {
        RankingTitleRewardManager.setStorageFileForTest(payoutFile);
        MailboxDataStore.setStorageFileForTest(tmp.resolve("mail_store_2.json"));
        PlayerAccount.ACCOUNTS.clear();

        PlayerAccount lv1 = mkPlayer(9911, "TopLv1", 80, 0L);
        PlayerAccount lv2 = mkPlayer(9912, "TopLv2", 75, 0L);
        PlayerAccount lv3 = mkPlayer(9913, "TopLv3", 70, 0L);
        PlayerAccount lv4 = mkPlayer(9914, "TopLv4", 65, 0L);
        PlayerAccount g1 = mkPlayer(9921, "TopGold1", 10, 900_000_000L);
        PlayerAccount g2 = mkPlayer(9922, "TopGold2", 10, 500_000_000L);
        PlayerAccount g3 = mkPlayer(9923, "TopGold3", 10, 100_000_000L);
        PlayerAccount g4 = mkPlayer(9924, "TopGold4", 10, 50_000_000L);

        long t0 = System.currentTimeMillis() - 2L * 86_400_000L;
        RankingTitleRewardManager.tick(t0);
        String d0 = RankingTitleRewardManager.getLastAutoPayoutDateForTest();
        check(!d0.isEmpty() && RankingTitleRewardManager.getLastPayoutMsForTest() == t0, "Auto payout ngày đầu phải lưu lastAutoPayoutDate");

        // Reload lại từ JSON để xác nhận persistence
        RankingTitleRewardManager.setStorageFileForTest(payoutFile);
        RankingTitleRewardManager.load();
        check(d0.equals(RankingTitleRewardManager.getLastAutoPayoutDateForTest()), "load() phải khôi phục lastAutoPayoutDate");

        // Top 1-3 Level nhận #383; hạng 4 không nhận
        for (PlayerAccount topLv : new PlayerAccount[]{lv1, lv2, lv3}) {
            List<MailboxDataStore.MailRecord> box = MailboxDataStore.getInbox(topLv.playerId);
            check(box.size() == 1 && box.get(0).items.size() == 1, "Top Lv thiếu thư #383");
            PlayerAccount.ItemInst it = box.get(0).items.get(0);
            check(it.templateId == 383 && it.locked && it.expireMs == t0 + RankingTitleRewardManager.TITLE_DURATION_MS && !it.options.isEmpty(),
                "Thư #383 sai locked/expireMs/options");
        }
        check(MailboxDataStore.getInbox(lv4.playerId).isEmpty(), "Hạng 4 Level không được nhận #383");

        // Top 1-3 Gold nhận #385; hạng 4 không nhận
        for (PlayerAccount topG : new PlayerAccount[]{g1, g2, g3}) {
            List<MailboxDataStore.MailRecord> box = MailboxDataStore.getInbox(topG.playerId);
            check(box.size() == 1 && box.get(0).items.size() == 1, "Top Gold thiếu thư #385");
            PlayerAccount.ItemInst it = box.get(0).items.get(0);
            check(it.templateId == 385 && it.locked && it.expireMs == t0 + RankingTitleRewardManager.TITLE_DURATION_MS && !it.options.isEmpty(),
                "Thư #385 sai locked/expireMs/options");
        }
        check(MailboxDataStore.getInbox(g4.playerId).isEmpty(), "Hạng 4 Gold không được nhận #385");

        // Cùng ngày VN không tự chốt lại lần 2
        RankingTitleRewardManager.tick(t0 + 60_000L);
        check(MailboxDataStore.getInbox(lv1.playerId).size() == 1 && RankingTitleRewardManager.getLastPayoutMsForTest() == t0,
            "Cùng ngày VN không được auto payout lại");

        // lv1 nhận thư và mặc #383 lên Ô 12; lv2 nhận để túi; lv3 giữ trong thư; g1 nhận cất vào rương
        long baseHp = lv1.maxHp, baseAtk = lv1.attack;
        MailboxManager.handlePacket(lv1, packetIn(buildClaimPacket(MailboxDataStore.getInbox(lv1.playerId).get(0).id)));
        int slotLv1 = -1;
        for (int i = 0; i < lv1.bagItems.length; i++) if (lv1.bagItems[i] != null && lv1.bagItems[i].templateId == 383) slotLv1 = i;
        check(slotLv1 >= 0, "lv1 claim thư phải nhận được #383 vào túi");
        BagEquipManager.handleInventoryAction(lv1, (byte) 0, slotLv1, 0);
        check(lv1.bodyItems[12] != null && lv1.bodyItems[12].templateId == 383 && TitleWingEquipManager.getTitleRenderId(lv1) == 1
            && lv1.maxHp > baseHp && lv1.attack > baseAtk, "lv1 mặc #383 phải tăng chỉ số & renderId=1");

        MailboxManager.handlePacket(lv2, packetIn(buildClaimPacket(MailboxDataStore.getInbox(lv2.playerId).get(0).id)));
        MailboxManager.handlePacket(g1, packetIn(buildClaimPacket(MailboxDataStore.getInbox(g1.playerId).get(0).id)));
        for (int i = 0; i < g1.bagItems.length; i++) {
            if (g1.bagItems[i] != null && g1.bagItems[i].templateId == 385) {
                g1.boxItems[0] = g1.bagItems[i]; g1.bagItems[i] = null; break;
            }
        }

        // Sang ngày kế tiếp t1: autoPayout gia hạn trực tiếp, KHÔNG gửi thêm thư thứ 2!
        long t1 = t0 + 86_400_000L;
        RankingTitleRewardManager.tick(t1);
        long exp1 = t1 + RankingTitleRewardManager.TITLE_DURATION_MS;
        check(!d0.equals(RankingTitleRewardManager.getLastAutoPayoutDateForTest()), "Sang ngày mới phải tự động chốt lại");
        check(MailboxDataStore.getInbox(lv1.playerId).size() == 1 && lv1.bodyItems[12].expireMs == exp1
            && ((MockConn) lv1.conn).hasToastContaining("gia hạn thêm 30 ngày"), "lv1 đang mặc phải được gia hạn trực tiếp & không thêm thư");
        int lv2BagSlot = -1;
        for (int i = 0; i < lv2.bagItems.length; i++) if (lv2.bagItems[i] != null && lv2.bagItems[i].templateId == 383) lv2BagSlot = i;
        check(MailboxDataStore.getInbox(lv2.playerId).size() == 1 && lv2BagSlot >= 0 && lv2.bagItems[lv2BagSlot].expireMs == exp1,
            "lv2 trong túi phải được gia hạn trực tiếp");
        check(MailboxDataStore.getInbox(lv3.playerId).size() == 1 && !MailboxDataStore.getInbox(lv3.playerId).get(0).claimed
            && MailboxDataStore.getInbox(lv3.playerId).get(0).items.get(0).expireMs == exp1,
            "lv3 trong thư chưa nhận phải gia hạn trực tiếp, không tạo thư mới");
        check(MailboxDataStore.getInbox(g1.playerId).size() == 1 && g1.boxItems[0] != null && g1.boxItems[0].expireMs == exp1,
            "g1 trong rương phải được gia hạn trực tiếp");

        // PlayerAccount JSON round-trip giữ nguyên expireMs
        PlayerAccount.ItemInst[] loadedBody = new PlayerAccount.ItemInst[14];
        PlayerAccount.readItemsJson(new JsonReader().parse(PlayerAccount.itemsToJson(lv1.bodyItems)), loadedBody);
        check(loadedBody[12] != null && loadedBody[12].expireMs == exp1 && loadedBody[12].locked, "JSON round-trip mất expireMs");

        // Hết hạn tExp = t1 + 31 ngày: tự tháo & thu hồi body/bag/box, trả stats về gốc
        long tExp = t1 + 31L * 86_400_000L;
        ((MockConn) lv1.conn).sent.clear();
        check(RankingTitleRewardManager.purgeExpiredItems(lv1, tExp, true), "lv1 phải bị thu hồi #383 hết hạn");
        check(lv1.bodyItems[12] == null && TitleWingEquipManager.getTitleRenderId(lv1) == -1
            && lv1.maxHp == baseHp && lv1.attack == baseAtk, "Thu hồi hết hạn phải trả stats về gốc & renderId=-1");
        check(((MockConn) lv1.conn).hasCmd(49) && ((MockConn) lv1.conn).hasCmd(92)
            && ((MockConn) lv1.conn).hasToastContaining("hết hạn sử dụng"), "Phải gửi cmd=49, cmd=92 & toast hết hạn");
        check(RankingTitleRewardManager.purgeExpiredItems(lv2, tExp, true) && lv2.countItemInBag(383) == 0, "lv2 túi phải xóa hết hạn");
        check(RankingTitleRewardManager.purgeExpiredItems(g1, tExp, true) && g1.boxItems[0] == null, "g1 rương phải xóa hết hạn");

        // Chặn mặc item hết hạn (BagEquipManager), bỏ qua stats/renderId khi chưa purge & chặn nhận từ thư (MailboxManager)
        long past = System.currentTimeMillis() - 5_000L;
        PlayerAccount.ItemInst deadBody = PlayerAccount.createStandardEquipItem(383);
        deadBody.expireMs = past;
        lv1.bodyItems[12] = deadBody;
        lv1.recalcStats(false);
        check(TitleWingEquipManager.getTitleRenderId(lv1) == -1 && lv1.maxHp == baseHp && lv1.attack == baseAtk,
            "TitleWingEquipManager phải bỏ qua item hết hạn dù chưa purge");
        lv1.bodyItems[12] = null;
        lv1.recalcStats(false);
        PlayerAccount.ItemInst deadBag = PlayerAccount.createStandardEquipItem(383);
        deadBag.expireMs = past;
        lv1.bagItems[0] = deadBag;
        ((MockConn) lv1.conn).sent.clear();
        BagEquipManager.handleInventoryAction(lv1, (byte) 0, 0, 0);
        check(lv1.bodyItems[12] == null && lv1.bagItems[0] == null
            && ((MockConn) lv1.conn).hasToastContaining("hết hạn sử dụng"), "BagEquipManager phải chặn mặc & xóa item hết hạn");

        PlayerAccount.ItemInst deadMailItem = PlayerAccount.createStandardEquipItem(385);
        deadMailItem.expireMs = past; deadMailItem.locked = true;
        MailboxManager.sendSystemMail(lv4.playerId, "Thư hết hạn", "Test", Collections.singletonList(deadMailItem));
        int deadMailId = MailboxDataStore.getInbox(lv4.playerId).get(0).id;
        MailboxManager.handlePacket(lv4, packetIn(buildClaimPacket(deadMailId)));
        check(MailboxDataStore.getInbox(lv4.playerId).get(0).claimed && lv4.countItemInBag(385) == 0
            && ((MockConn) lv4.conn).hasToastContaining("hết hạn sử dụng"), "MailboxManager phải bỏ qua item hết hạn và vẫn đánh dấu claimed");

        // Lệnh Admin /chotbxh
        ((MockConn) lv1.conn).sent.clear();
        check(AdminChatCommandManager.handleChatCommand(lv1, "/chotbxh")
            && ((MockConn) lv1.conn).hasToastContaining("Đã chốt Danh hiệu Top BXH"), "Lệnh /chotbxh phải hoạt động");
    }
}
