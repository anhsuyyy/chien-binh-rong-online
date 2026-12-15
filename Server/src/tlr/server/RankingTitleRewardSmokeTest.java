package tlr.server;

import com.badlogic.gdx.utils.JsonReader;
import com.esotericsoftware.kryonet.Connection;

import java.io.*;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Smoke test hệ thống Danh hiệu leo Top BXH (HSD 30 ngày, chống spam thư, thu hồi hết hạn, <= 400 dòng).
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
        int countToasts() {
            int c = 0; for (SentPkt p : sent) if (p.cmd == 9) c++;
            return c;
        }
        byte[] lastCmdPayload(int cmd) {
            for (int i = sent.size() - 1; i >= 0; i--) if (sent.get(i).cmd == cmd) return sent.get(i).data;
            return null;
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

    private static boolean hasCmd(MockConn mc, int cmd) { return mc.lastCmdPayload(cmd) != null; }

    public static int verifyAll(Path root) throws Exception {
        checks = 0;
        Path srv = root.resolve("Server/src/tlr/server");
        check(Files.readAllLines(srv.resolve("RankingTitleRewardManager.java")).size() <= 400, "RankingTitleRewardManager <= 400");
        check(Files.readAllLines(srv.resolve("RankingTitleRewardSmokeTest.java")).size() <= 400, "RankingTitleRewardSmokeTest <= 400");

        Path tmp = Files.createTempDirectory("tlr_rk_title_smoke_");
        Path payoutFile = tmp.resolve("ranking_title_payout.json");
        Map<String, PlayerAccount> snapAcc = new HashMap<>(PlayerAccount.ACCOUNTS);
        try {
            RankingTitleRewardManager.setStorageFileForTest(payoutFile);
            MailboxDataStore.setStorageFileForTest(tmp.resolve("mail_store.json"));
            MailboxManager.resetCooldownsForTest();
            verifyMinScoreZeroGoldAndTop3(payoutFile);
            verifyAntiSpamExtendAndJsonAndExpiry(tmp, payoutFile);
            verifyPermanentInspectClaimAllManualAndOffline(tmp);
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
        AsyncStoreIoExecutor.flushAllSync(3000L);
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
        check(hasCmd(mockLv1(lv1), 49) && hasCmd(mockLv1(lv1), 92)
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
        check(lv1.bodyItems[12] == null && lv1.bagItems[0] == null && ((MockConn) lv1.conn).countToasts() == 1
            && ((MockConn) lv1.conn).hasToastContaining("hết hạn sử dụng"), "BagEquipManager phải chặn mặc, xóa item hết hạn & chỉ bắn 1 toast");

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

    private static MockConn mockLv1(PlayerAccount p) { return (MockConn) p.conn; }

    private static void verifyPermanentInspectClaimAllManualAndOffline(Path tmp) throws Exception {
        long now = System.currentTimeMillis();
        long past = now - 5_000L, future = now + RankingTitleRewardManager.TITLE_DURATION_MS;

        // 1. Bảo vệ Danh hiệu vĩnh viễn (expireMs == -1L) trên người & trong thư chưa nhận
        RankingTitleRewardManager.setStorageFileForTest(tmp.resolve("payout_perm.json"));
        MailboxDataStore.setStorageFileForTest(tmp.resolve("mail_perm.json"));
        PlayerAccount.ACCOUNTS.clear();
        PlayerAccount permWearer = mkPlayer(9951, "PermWearer", 80, 0L);
        permWearer.bodyItems[12] = PlayerAccount.createStandardEquipItem(383);
        permWearer.bodyItems[12].expireMs = -1L;
        PlayerAccount permMailer = mkPlayer(9952, "PermMailer", 75, 500_000_000L);
        PlayerAccount.ItemInst pmMail = PlayerAccount.createStandardEquipItem(383);
        pmMail.expireMs = -1L; pmMail.locked = true;
        MailboxManager.sendSystemMail(permMailer.playerId, "Thư VV", "Vĩnh viễn", Collections.singletonList(pmMail));
        ((MockConn) permWearer.conn).sent.clear();
        ((MockConn) permMailer.conn).sent.clear();

        RankingTitleRewardManager.PayoutResult permRes = RankingTitleRewardManager.runDailyPayout(now, true);
        check(permRes.executed && permWearer.bodyItems[12].expireMs == -1L
            && MailboxDataStore.getInbox(permWearer.playerId).isEmpty()
            && !((MockConn) permWearer.conn).hasToastContaining("gia hạn thêm 30 ngày"),
            "Vĩnh viễn trên người không được hạ cấp, không gửi thư trùng, không toast gia hạn");
        check(MailboxDataStore.getInbox(permMailer.playerId).size() == 2 // 1 thư #383 VV + 1 thư #385 mới
            && MailboxDataStore.getInbox(permMailer.playerId).stream()
                .anyMatch(m -> m.items.get(0).templateId == 383 && m.items.get(0).expireMs == -1L)
            && !((MockConn) permMailer.conn).hasToastContaining("BXH Cấp độ của bạn đã được gia hạn"),
            "Vĩnh viễn trong thư chưa nhận phải giữ nguyên expireMs=-1L và không gửi trùng #383");

        // 2. Inspect (cmd=53) acc offline có #383 hết hạn & sendBodyItems phòng thủ (cmd=49)
        PlayerAccount viewer = permWearer;
        PlayerAccount offGhost = mkPlayer(9953, "OfflineGhost", 20, 0L);
        offGhost.conn = null;
        offGhost.bodyItems[12] = PlayerAccount.createStandardEquipItem(383);
        offGhost.bodyItems[12].expireMs = past;
        ((MockConn) viewer.conn).sent.clear();
        PacketWriter.sendBodyItems(viewer.conn, offGhost);
        byte[] bodyBytes = ((MockConn) viewer.conn).lastCmdPayload(49);
        check(bodyBytes != null, "Thiếu cmd=49 từ sendBodyItems");
        try (DataInputStream dis = packetIn(bodyBytes)) {
            int len = dis.readInt();
            check(len == 14, "cmd=49 sai length");
            for (int i = 0; i < len; i++) check(dis.readInt() == -1, "sendBodyItems lộ bóng ma hết hạn ở slot " + i);
        }
        ((MockConn) viewer.conn).sent.clear();
        PrivateChatInspectManager.handleInspectPlayer(viewer.conn, viewer, null, offGhost.playerId);
        byte[] inspectBytes = ((MockConn) viewer.conn).lastCmdPayload(53);
        check(offGhost.bodyItems[12] == null && inspectBytes != null && inspectBytes.length >= 60, "Inspect offline phải xóa #383 hết hạn");
        int tailOff = inspectBytes.length - 14 * 4;
        for (int i = 0; i < 14; i++) {
            int val = ((inspectBytes[tailOff + i * 4] & 0xFF) << 24) | ((inspectBytes[tailOff + i * 4 + 1] & 0xFF) << 16)
                | ((inspectBytes[tailOff + i * 4 + 2] & 0xFF) << 8) | (inspectBytes[tailOff + i * 4 + 3] & 0xFF);
            check(val == -1, "Inspect cmd=53 không được gửi đồ hết hạn slot " + i);
        }

        // 3. Claim thư hỗn hợp, thư 100% hết hạn khi túi 40/40, và sub=5 Claim All
        PlayerAccount mailTester = offGhost;
        mailTester.conn = new MockConn();
        long goldBefore = mailTester.gold;
        PlayerAccount.ItemInst exp383 = PlayerAccount.createStandardEquipItem(383); exp383.expireMs = past;
        PlayerAccount.ItemInst valid385 = PlayerAccount.createStandardEquipItem(385); valid385.expireMs = future;
        MailboxManager.sendSystemMail(mailTester.playerId, "Hỗn hợp", "Mix",
            Arrays.asList(exp383, new PlayerAccount.ItemInst(170, 5000), valid385));
        int mixId = MailboxDataStore.getInbox(mailTester.playerId).get(0).id;
        MailboxManager.handlePacket(mailTester, packetIn(buildClaimPacket(mixId)));
        check(MailboxDataStore.getInbox(mailTester.playerId).get(0).claimed && mailTester.gold == goldBefore + 5000L
            && mailTester.countItemInBag(385) == 1 && mailTester.countItemInBag(383) == 0
            && ((MockConn) mailTester.conn).hasToastContaining("hết hạn sử dụng"), "Claim thư hỗn hợp sai");

        Arrays.fill(mailTester.bagItems, PlayerAccount.createStandardEquipItem(1));
        MailboxManager.sendSystemMail(mailTester.playerId, "FullBagExp", "Exp", Collections.singletonList(exp383));
        int fullExpId = MailboxDataStore.getInbox(mailTester.playerId).get(0).id;
        MailboxManager.handlePacket(mailTester, packetIn(buildClaimPacket(fullExpId)));
        check(MailboxDataStore.getInbox(mailTester.playerId).get(0).claimed, "Thư 100% hết hạn khi túi 40/40 không được kẹt");

        Arrays.fill(mailTester.bagItems, null);
        PlayerAccount.ItemInst valid265 = PlayerAccount.createStandardEquipItem(265); valid265.expireMs = future;
        MailboxManager.sendSystemMail(mailTester.playerId, "All1", "V1", Arrays.asList(new PlayerAccount.ItemInst(170, 2500), valid265));
        MailboxManager.sendSystemMail(mailTester.playerId, "All2", "E2", Collections.singletonList(exp383));
        goldBefore = mailTester.gold;
        MailboxManager.handlePacket(mailTester, packetIn(new byte[]{5}));
        check(MailboxDataStore.getInbox(mailTester.playerId).stream().allMatch(m -> m.claimed)
            && mailTester.gold == goldBefore + 2500L && mailTester.countItemInBag(265) == 1 && mailTester.countItemInBag(383) == 0,
            "sub=5 Claim All phải nhận sạch thư hợp lệ và đánh dấu claimed thư hết hạn");

        // 4. /chotbxh (manual) không ghi đè lastAutoPayoutDate -> auto-payout cùng ngày vẫn chạy & không trùng thư
        RankingTitleRewardManager.setStorageFileForTest(tmp.resolve("payout_manual.json"));
        MailboxDataStore.setStorageFileForTest(tmp.resolve("mail_manual.json"));
        PlayerAccount.ACCOUNTS.clear();
        PlayerAccount offTop = mkPlayer(9961, "OfflineTop", 80, 100_000L);
        offTop.conn = null; // 5. Trao & gia hạn cho acc offline (conn == null)
        RankingTitleRewardManager.runDailyPayout(now, true);
        check(RankingTitleRewardManager.getLastAutoPayoutDateForTest().isEmpty(), "/chotbxh manual không được ghi đè lastAutoPayoutDate");
        check(MailboxDataStore.getInbox(offTop.playerId).size() == 2, "Trao thư cho acc offline phải thành công");
        RankingTitleRewardManager.tick(now + 60_000L);
        check(!RankingTitleRewardManager.getLastAutoPayoutDateForTest().isEmpty()
            && MailboxDataStore.getInbox(offTop.playerId).size() == 2, "Auto payout cùng ngày vẫn phải chạy và không trùng thư");
        offTop.bodyItems[12] = PlayerAccount.createStandardEquipItem(383);
        offTop.bodyItems[12].expireMs = now + RankingTitleRewardManager.TITLE_DURATION_MS;
        long nextDay = now + 86_400_000L;
        RankingTitleRewardManager.tick(nextDay);
        check(offTop.bodyItems[12].expireMs == nextDay + RankingTitleRewardManager.TITLE_DURATION_MS, "Gia hạn cho acc offline (conn==null) thất bại");

        // 6. Studio shopCatalog cho #383/#385 phải sạch (currency=gem, price=0, inNpcShop=false)
        com.badlogic.gdx.utils.JsonValue cat = new JsonReader().parse(StudioDataExportService.buildStudioMetaJson()).get("shopCatalog");
        int cleanTitles = 0;
        for (com.badlogic.gdx.utils.JsonValue c = cat != null ? cat.child : null; c != null; c = c.next) {
            int cid = c.getInt("id", 0);
            if (cid == 383 || cid == 385) {
                check("gem".equals(c.getString("currency", "")) && c.getInt("price", -1) == 0
                    && !c.getBoolean("inNpcShop", true), "Studio #383/#385 phải xuất currency=gem, price=0, inNpcShop=false");
                cleanTitles++;
            }
        }
        check(cleanTitles == 2, "Thiếu #383/#385 trong Studio shopCatalog");
    }
}
