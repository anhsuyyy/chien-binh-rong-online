package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.io.*;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Smoke test 3 phân hệ Đợt C (<= 390 dòng):
 *  1) Chợ Ký Gửi Offline (cmd=33 & cmd=111): treo bán, chặn đồ khóa/Giáp LT active/tự mua/quá 10 tin, mua (95% qua Hòm thư), hủy treo, hết hạn 7 ngày, wire ady.be/bf, JSON atomic.
 *  2) Vòng Quay May Mắn (cmd=19): 16 ô chuẩn ady.bw/agr, quay x1/x20 trừ Ngọc, fallback Hòm thư khi đầy túi.
 *  3) Mật Khẩu Cấp 2 (cmd=29): SHA-256 không lưu plaintext, khóa/mở khóa, chặn Trade/Mail đính kèm/Ký gửi/Đập đồ, brute-force 5 lần khóa 60s, reload mặc định khóa.
 */
public final class ConsignmentWheelPass2SmokeTest {
    private static int checks = 0;

    private ConsignmentWheelPass2SmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("CONSIGNMENT_WHEEL_PASS2_FAIL: " + msg);
        checks++;
    }

    private static final class SentPkt { final int cmd; final byte[] data; SentPkt(int c, byte[] d) { cmd = c; data = d; } }

    private static final class MockConn extends Connection {
        final List<SentPkt> sent = new ArrayList<>();
        private Method mCmd, mData;
        @Override public boolean isConnected() { return true; }
        @Override public int sendTCP(Object obj) {
            try {
                if (mCmd == null) {
                    Class<?> b = Class.forName("NetBridge");
                    mCmd = b.getMethod("getCmd", Object.class);
                    mData = b.getMethod("getData", Object.class);
                }
                int cmd = ((Byte) mCmd.invoke(null, obj)) & 0xFF;
                byte[] d = (byte[]) mData.invoke(null, obj);
                sent.add(new SentPkt(cmd, d != null ? d : new byte[0]));
            } catch (Exception e) { throw new RuntimeException(e); }
            return 1;
        }
        SentPkt last(int cmd, int sub) {
            for (int i = sent.size() - 1; i >= 0; i--) {
                SentPkt p = sent.get(i);
                if (p.cmd == cmd && p.data.length > 0 && (p.data[0] & 0xFF) == sub) return p;
            }
            return null;
        }
        String lastToast() throws IOException {
            for (int i = sent.size() - 1; i >= 0; i--) if (sent.get(i).cmd == 9) return new DataInputStream(new ByteArrayInputStream(sent.get(i).data)).readUTF();
            return "";
        }
        void clear() { sent.clear(); }
    }

    private static PlayerAccount mkPlayer(int pid, String name, long gold, long gem) {
        PlayerAccount p = new PlayerAccount();
        p.username = "__cwp2_" + pid + "__"; p.password = "Secret123";
        p.initCharacter(name, 1); p.playerId = pid; p.mapId = 28; p.zoneId = 0;
        p.gold = gold; p.gem = gem; p.recalcStats(true);
        p.conn = new MockConn();
        PlayerAccount.ACCOUNTS.put(p.username.toLowerCase(Locale.ROOT), p);
        return p;
    }

    private static DataInputStream pkt(Object... args) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream(64);
        DataOutputStream dos = new DataOutputStream(baos);
        for (Object a : args) {
            if (a instanceof Byte) dos.writeByte((Byte) a);
            else if (a instanceof Integer) dos.writeInt((Integer) a);
            else if (a instanceof Long) dos.writeLong((Long) a);
            else if (a instanceof String) dos.writeUTF((String) a);
        }
        dos.flush();
        return new DataInputStream(new ByteArrayInputStream(baos.toByteArray()));
    }

    private static void skipWireItem(DataInputStream in) throws IOException {
        int tid = in.readInt();
        if (tid == -1) return;
        in.readInt(); in.readLong(); in.readBoolean();
        int nOpt = in.readByte() & 0xFF;
        for (int i = 0; i < nOpt; i++) { in.readInt(); in.readInt(); in.readBoolean(); }
        int nSt = in.readByte() & 0xFF; for (int i = 0; i < nSt; i++) skipWireItem(in);
        int nSo = in.readByte() & 0xFF; for (int i = 0; i < nSo; i++) skipWireItem(in);
        in.readByte(); in.readByte(); in.readByte();
    }

    public static int verifyAll(Path root) throws Exception {
        checks = 0;
        check(FeatureFlags.ENABLE_CONSIGNMENT && FeatureFlags.ENABLE_LUCKY_WHEEL && FeatureFlags.ENABLE_PASSWORD2,
            "3 cờ Đợt C phải bật true");
        Path tmpDir = Files.createTempDirectory("tlr_cwp2_test_");
        Path conFile = tmpDir.resolve("listings.json");
        Path mailFile = tmpDir.resolve("mail_store.json");
        Path pass2File = tmpDir.resolve("pass2_store.json");
        PlayerAccount seller = null, buyer = null, offlineSeller = null;
        try {
            ConsignmentDataStore.setStorageFileForTest(conFile);
            ConsignmentManager.resetTickForTest();
            MailboxDataStore.setStorageFileForTest(mailFile);
            Password2Manager.setStorageFileForTest(pass2File);
            MailboxManager.resetCooldownsForTest();
            PlayerTradeManager.resetForTest();

            seller = mkPlayer(9801, "SellerC", 1_000_000L, 500L);
            buyer = mkPlayer(9802, "BuyerC", 5_000_000L, 500L);
            offlineSeller = mkPlayer(9803, "OfflineS", 1_000_000L, 100L);

            verifyConsignment(seller, buyer, offlineSeller, conFile);
            verifyLuckyWheel(buyer);
            verifyPassword2AndLocks(seller, buyer, pass2File);
            verifyRateLimiterAndClientPatch(root);
        } finally {
            for (PlayerAccount p : Arrays.asList(seller, buyer, offlineSeller)) {
                if (p != null) {
                    Password2Manager.onPlayerDisconnect(p);
                    PlayerAccount.ACCOUNTS.remove(p.username.toLowerCase(Locale.ROOT));
                }
            }
            ConsignmentDataStore.setStorageFileForTest(null);
            ConsignmentManager.resetTickForTest();
            MailboxDataStore.setStorageFileForTest(null);
            Password2Manager.setStorageFileForTest(null);
            MailboxManager.resetCooldownsForTest();
            PlayerTradeManager.resetForTest();
            GameWorld.getZone(28, (byte) 0).players.removeIf(pl -> pl != null && pl.username != null && pl.username.startsWith("__cwp2_"));
            try (var s = Files.walk(tmpDir)) {
                s.sorted(Comparator.reverseOrder()).forEach(f -> { try { Files.deleteIfExists(f); } catch (Exception ignored) {} });
            } catch (Exception ignored) {}
        }
        return checks;
    }

    private static void verifyConsignment(PlayerAccount seller, PlayerAccount buyer, PlayerAccount offSeller, Path conFile) throws Exception {
        long t0 = 1_700_000_000_000L;
        // 1. Chặn đồ khóa GD, Giáp LT active & nhầm chợ
        PlayerAccount.ItemInst lockedArm = PlayerAccount.createStandardEquipItem(1);
        lockedArm.locked = true; seller.bagItems[0] = lockedArm;
        PlayerAccount.ItemInst taActive = TrainingArmorManager.createNewTrainingArmor(219, 60);
        taActive.activeTrainingArmor = true; seller.bagItems[1] = taActive;
        PlayerAccount.ItemInst skin = PlayerAccount.createStandardEquipItem(152);
        seller.bagItems[2] = skin;
        PlayerAccount.ItemInst lockedSkin = PlayerAccount.createStandardEquipItem(153);
        lockedSkin.locked = true; seller.bagItems[3] = lockedSkin;

        ConsignmentManager.handlePacketAt(seller, 33, pkt((byte) 1, 0, 1, 50_000, 0), t0);
        ConsignmentManager.handlePacketAt(seller, 33, pkt((byte) 1, 1, 1, 50_000, 0), t0);
        ConsignmentManager.handlePacketAt(seller, 33, pkt((byte) 1, 2, 1, 50_000, 0), t0);
        ConsignmentManager.handlePacketAt(seller, 111, pkt((byte) 1, 3, 1, 50, 0), t0);
        PlayerAccount.ItemInst timedItem = PlayerAccount.createStandardEquipItem(1);
        timedItem.expireMs = t0 + 60_000L; seller.bagItems[5] = timedItem;
        ConsignmentManager.handlePacketAt(seller, 33, pkt((byte) 1, 5, 1, 50_000, 0), t0);
        seller.bagItems[5] = null;
        check(ConsignmentDataStore.getListingsForMarket(33, t0).isEmpty() && ConsignmentDataStore.getListingsForMarket(111, t0).isEmpty(),
            "Phải chặn đồ khóa GD, Giáp LT active, đồ có HSD, nhầm chợ & cải trang instance-locked");

        // 2. Treo đồ tự do đã cường hóa/khảm đá/ép sao trên cmd=33 -> trừ đồ & phí 15k Vàng
        PlayerAccount.ItemInst forged = PlayerAccount.createStandardEquipItem(17);
        ForgeSystem.setOptParam(forged, ForgeConfig.OPT_UPGRADE_LEVEL, 5);
        ForgeSystem.setOptParam(forged, ForgeConfig.OPT_STAR_SLOTS, 2);
        forged.socketStones.add(new PlayerAccount.ItemInst(145, 1));
        forged.socketSouls.add(new PlayerAccount.ItemInst(104, 1));
        ForgeSystem.repairLegacyForgedOptions(forged);
        seller.bagItems[4] = forged;
        long goldBefore = seller.gold;
        ConsignmentManager.handlePacketAt(seller, 33, pkt((byte) 1, 4, 1, 100_000, 0), t0);
        List<ConsignmentDataStore.Listing> eqList = ConsignmentDataStore.getListingsForMarket(33, t0);
        check(eqList.size() == 1 && seller.bagItems[4] == null && seller.gold == goldBefore - 15_000L,
            "Treo đồ cmd=33 phải trừ đồ khỏi túi và trừ đúng 15,000 Vàng phí 8h");

        // Kiểm tra wire ady.be (cmd=33 sub=0)
        MockConn bConn = (MockConn) buyer.conn; bConn.clear();
        ConsignmentManager.handlePacketAt(buyer, 33, pkt((byte) 0), t0);
        SentPkt bePkt = bConn.last(33, 0); check(bePkt != null, "Thiếu gói cmd=33 sub=0");
        try (DataInputStream dis = new DataInputStream(new ByteArrayInputStream(bePkt.data))) {
            check(dis.readByte() == 0 && dis.readInt() == 1, "cmd=33 sub=0 phải có 1 tin");
            int lid = dis.readInt(); skipWireItem(dis);
            long cPrice = dis.readLong(); int dPrice = dis.readInt();
            long exp = dis.readLong(); int sid = dis.readInt(); String sName = dis.readUTF();
            check(lid == eqList.get(0).id && cPrice == 100_000L && dPrice == 100_000 && exp == t0 + 8 * 3_600_000L
                && sid == seller.playerId && "SellerC".equals(sName), "Sai wire format ady.be cmd=33 sub=0");
        }

        // Chặn tự mua tin của mình & giữ nguyên tin khi đầy túi mua/hủy (2-phase P1-1)
        ConsignmentManager.handlePacketAt(seller, 33, pkt((byte) 3, eqList.get(0).id), t0);
        fillEmptyBagSlots(buyer, 193);
        ConsignmentManager.handlePacketAt(buyer, 33, pkt((byte) 3, eqList.get(0).id), t0);
        clearBagTemplate(buyer, 193);
        fillEmptyBagSlots(seller, 193);
        ConsignmentManager.handlePacketAt(seller, 33, pkt((byte) 2, eqList.get(0).id), t0);
        clearBagTemplate(seller, 193);
        check(ConsignmentDataStore.getListingsForMarket(33, t0).size() == 1,
            "Phải chặn tự mua & giữ nguyên tin khi đầy túi mua/hủy");

        // Nhồi sẵn 50 thư chưa nhận vào inbox seller -> mua vẫn nhận đủ 95% (95,000 Vàng) (P0-1)
        seedUnclaimedMails(seller.playerId, 50);
        long buyerGold0 = buyer.gold;
        ConsignmentManager.handlePacketAt(buyer, 33, pkt((byte) 3, eqList.get(0).id), t0);
        check(ConsignmentDataStore.getListingsForMarket(33, t0).isEmpty() && buyer.gold == buyerGold0 - 100_000L,
            "Mua ký gửi phải gỡ tin và trừ 100,000 Vàng");
        int boughtSlot = -1;
        for (int i = 0; i < buyer.bagItems.length; i++) if (buyer.bagItems[i] != null && buyer.bagItems[i].templateId == 17) boughtSlot = i;
        check(boughtSlot >= 0 && ForgeSystem.getUpgradeLevel(buyer.bagItems[boughtSlot]) == 5
            && buyer.bagItems[boughtSlot].socketStones.size() == 1 && buyer.bagItems[boughtSlot].socketSouls.size() == 1,
            "Đồ mua ký gửi phải giữ nguyên cấp cường hóa, đá khảm và linh hồn");
        List<MailboxDataStore.MailRecord> sMails = MailboxDataStore.getInbox(seller.playerId);
        check(sMails.size() == 50 && "Tiền bán ký gửi".equals(sMails.get(0).title)
            && sMails.get(0).items.get(0).templateId == 170 && sMails.get(0).items.get(0).quantity == 95_000,
            "Người bán đầy 50 thư chưa nhận vẫn phải nhận 95% tiền bán qua Hòm thư");

        // 3. Treo cải trang cmd=111, hủy treo trả đồ nguyên vẹn, mua cmd=111 trả 95% Ngọc qua Hòm thư, & hết hạn 7 ngày
        ConsignmentManager.handlePacketAt(seller, 111, pkt((byte) 1, 2, 1, 50, 0), t0);
        List<ConsignmentDataStore.Listing> skinList = ConsignmentDataStore.getListingsForMarket(111, t0);
        check(skinList.size() == 1 && seller.bagItems[2] == null, "Treo cải trang cmd=111 phải thành công");
        ConsignmentManager.handlePacketAt(seller, 111, pkt((byte) 2, skinList.get(0).id), t0);
        check(ConsignmentDataStore.getListingsForMarket(111, t0).isEmpty() && seller.bagItems[2] != null && seller.bagItems[2].templateId == 152,
            "Hủy bán cmd=111 sub=2 phải trả lại cải trang nguyên vẹn");
        ConsignmentManager.handlePacketAt(seller, 111, pkt((byte) 1, 2, 1, 100, 0), t0);
        skinList = ConsignmentDataStore.getListingsForMarket(111, t0);
        check(skinList.size() == 1, "Treo lại cải trang cmd=111 phải thành công");
        long bGem0 = buyer.gem;
        ConsignmentManager.handlePacketAt(buyer, 111, pkt((byte) 3, skinList.get(0).id), t0);
        List<MailboxDataStore.MailRecord> gemMails = MailboxDataStore.getInbox(seller.playerId);
        check(ConsignmentDataStore.getListingsForMarket(111, t0).isEmpty() && buyer.gem == bGem0 - 100L
            && gemMails.size() == 50 && gemMails.get(0).items.get(0).templateId == 174
            && gemMails.get(0).items.get(0).quantity == 95,
            "Mua cải trang cmd=111 sub=3 phải trừ 100 Ngọc và trả 95 Ngọc (95%) qua Hòm thư");

        // Quá 10 tin bị chặn + lọc tin lỗi biên khi load + hết hạn 7 ngày vẫn gửi đủ khi inbox đã có 50 thư chưa nhận
        for (int k = 0; k < 10; k++) {
            offSeller.bagItems[k] = PlayerAccount.createStandardEquipItem(1);
            ConsignmentManager.handlePacketAt(offSeller, 33, pkt((byte) 1, k, 1, 20_000, 0), t0);
        }
        offSeller.bagItems[10] = PlayerAccount.createStandardEquipItem(1);
        ConsignmentManager.handlePacketAt(offSeller, 33, pkt((byte) 1, 10, 1, 20_000, 0), t0);
        check(ConsignmentDataStore.getListingsForMarket(33, t0).size() == 10 && offSeller.bagItems[10] != null,
            "Phải giới hạn tối đa 10 tin ký gửi/người chơi");
        AsyncStoreIoExecutor.flushAllSync(3000L);
        String curJson = Files.readString(conFile);
        Files.writeString(conFile, curJson.replace("]}\n", "")
            .replace("  ]\n}", ",{\"id\":998,\"mkt\":33,\"price\":0,\"cur\":170,\"at\":1,\"exp\":9999999999999,\"sid\":9803,\"sn\":\"X\",\"item\":{\"id\":1,\"q\":1}},{\"id\":999,\"mkt\":99,\"price\":100,\"cur\":170,\"at\":1,\"exp\":9999999999999,\"sid\":9803,\"sn\":\"X\",\"item\":{\"id\":1,\"q\":1}}\n  ]\n}"));
        ConsignmentDataStore.load();
        check(ConsignmentDataStore.getListingsForMarket(33, t0).size() == 10 && ConsignmentDataStore.getListingsForMarket(99, t0).isEmpty(),
            "Nạp listings.json phải bỏ qua bản ghi price<=0 hoặc marketType sai");
        seedUnclaimedMails(offSeller.playerId, 50);
        ConsignmentManager.tick(t0 + ConsignmentManager.MAX_RETENTION_MS + 120_000L);
        List<MailboxDataStore.MailRecord> offTop50 = MailboxDataStore.getInbox(offSeller.playerId);
        check(ConsignmentDataStore.getListingsForMarket(33, t0).isEmpty() && offTop50.size() == 50
            && "Hoàn trả vật phẩm ký gửi hết hạn".equals(offTop50.get(0).title),
            "Hết hạn ký gửi khi inbox đầy 50 thư vẫn phải gửi đủ đồ hoàn trả");
        ByteArrayOutputStream delBuf = new ByteArrayOutputStream();
        DataOutputStream delOut = new DataOutputStream(delBuf);
        delOut.writeByte(4); delOut.writeByte(0); delOut.writeByte(10);
        for (int i = 0; i < 10; i++) {
            MailboxManager.handlePacketAt(offSeller, pkt((byte) 3, offTop50.get(i).id), t0);
            delOut.writeInt(offTop50.get(i).id);
        }
        delOut.flush();
        MailboxManager.handlePacketAt(offSeller, new DataInputStream(new ByteArrayInputStream(delBuf.toByteArray())), t0);
        check(MailboxDataStore.getInbox(offSeller.playerId).size() == 50,
            "Nhận & xóa 10 thư hết hạn phải hiện lại đủ 50 thư chưa nhận trước đó");
    }

    private static void verifyLuckyWheel(PlayerAccount p) throws Exception {
        MockConn mc = (MockConn) p.conn; mc.clear();
        LuckyWheelManager.handleCmd19(p, pkt((byte) 0));
        SentPkt p0 = mc.last(19, 0); SentPkt p1 = mc.last(19, 1);
        check(p0 != null && p1 != null, "cmd=19 sub=0 phải gửi cả danh sách 16 ô và lệnh mở ye.t()");
        try (DataInputStream dis = new DataInputStream(new ByteArrayInputStream(p0.data))) {
            check(dis.readByte() == 0 && dis.readByte() == 16, "Bảng vòng quay phải có đủ 16 ô");
            for (int i = 0; i < 16; i++) skipWireItem(dis);
        }
        long gem0 = p.gem;
        LuckyWheelManager.handleCmd19(p, pkt((byte) 1));
        check(p.gem >= gem0 - LuckyWheelManager.SPIN_1_GEM_COST && mc.last(19, 2) != null && mc.last(19, 3) != null,
            "Quay 1 lần phải trừ Ngọc và gửi cmd=19 sub=2 (winIndex) + sub=3 (history)");
        try (DataInputStream dis = new DataInputStream(new ByteArrayInputStream(mc.last(19, 2).data))) {
            check(dis.readByte() == 2, "Sub winIndex phải là 2");
            int idx = dis.readByte() & 0xFF;
            check(idx >= 0 && idx < 16, "winIndex phải nằm trong [0..15]");
        }
        // Đầy túi & sẵn 50 thư chưa nhận khi quay x20 vẫn phải fallback Hòm thư an toàn
        seedUnclaimedMails(p.playerId, 50);
        fillEmptyBagSlots(p, 193);
        p.gem = 300L;
        LuckyWheelManager.handleCmd19(p, pkt((byte) 2));
        List<MailboxDataStore.MailRecord> wMails = MailboxDataStore.getInbox(p.playerId);
        check(p.gem >= 120L && wMails.size() == 50 && "Quà Vòng Quay May Mắn".equals(wMails.get(0).title),
            "Quay 20 lần khi đầy túi & sẵn 50 thư chưa nhận phải gửi quà Hòm thư không bị hủy");
        clearBagTemplate(p, 193);
    }

    private static void verifyPassword2AndLocks(PlayerAccount p1, PlayerAccount p2, Path pass2File) throws Exception {
        long t0 = 1_700_000_000_000L;
        // 1. Tạo MK2 -> không lưu plaintext trong pass2_store.json
        Password2Manager.handleCmd29At(p1, pkt((byte) 0, "Secret123", "123456", "123456"), t0);
        check(Password2Manager.hasPass2(p1.playerId) && !Password2Manager.isLocked(p1.playerId),
            "Tạo MK2 xong phải đánh dấu có MK2 và đang mở khóa trong phiên tạo");
        AsyncStoreIoExecutor.flushAllSync(3000L);
        String json = Files.readString(pass2File);
        check(!json.contains("123456") && json.contains("\"salt\"") && json.contains("\"hash\""),
            "pass2_store.json TUYỆT ĐỐI không được lưu plaintext MK2");

        // 2. Khóa lại -> chặn Trade, Mail kèm đồ, Ký gửi & Đập đồ
        Password2Manager.handleCmd29At(p1, pkt((byte) 2, "123456"), t0);
        check(Password2Manager.isLocked(p1.playerId), "sub=2 lần đầu phải chuyển sang Đang khóa");
        p1.bagItems[0] = PlayerAccount.createStandardEquipItem(1);
        PlayerTradeManager.handleCmd91At(p1, pkt((byte) 0, p2.playerId), t0);
        check(((MockConn) p1.conn).lastToast().contains("Mật khẩu cấp 2"), "Đang khóa MK2 phải chặn mời Trade");
        MailboxManager.handlePacketAt(p1, pktSendMail("BuyerC", 0, 1, 1), t0);
        check(((MockConn) p1.conn).lastToast().contains("Mật khẩu cấp 2"), "Đang khóa MK2 phải chặn gửi thư đính kèm đồ");
        ConsignmentManager.handlePacketAt(p1, 33, pkt((byte) 1, 0, 1, 20_000, 0), t0);
        check(p1.bagItems[0] != null, "Đang khóa MK2 phải chặn treo bán ký gửi");
        ForgeUpgradeManager.handleCmd46(p1, pkt((byte) 0, 0, 1));
        check(((MockConn) p1.conn).lastToast().contains("Mật khẩu cấp 2"), "Đang khóa MK2 phải chặn Đập đồ");
        long gemBeforeSpin = p1.gem;
        LuckyWheelManager.handleCmd19(p1, pkt((byte) 1));
        check(p1.gem == gemBeforeSpin && ((MockConn) p1.conn).lastToast().contains("Mật khẩu cấp 2"),
            "Đang khóa MK2 phải chặn quay Vòng Quay May Mắn");

        // 3. Brute-force 5 lần sai -> khóa thử 60s
        for (int i = 0; i < 5; i++) Password2Manager.handleCmd29At(p1, pkt((byte) 2, "000000"), t0 + i);
        check(Password2Manager.isLocked(p1.playerId), "Sai MK2 không được mở khóa");
        Password2Manager.handleCmd29At(p1, pkt((byte) 2, "123456"), t0 + 10_000L);
        check(Password2Manager.isLocked(p1.playerId), "Trong thời gian phạt 60s phải chặn cả mã đúng");
        Password2Manager.handleCmd29At(p1, pkt((byte) 2, "123456"), t0 + 61_000L);
        check(!Password2Manager.isLocked(p1.playerId), "Hết 60s nhập đúng MK2 phải mở khóa");

        // 4. Đổi MK2 & reload phiên mới mặc định Đang khóa
        Password2Manager.handleCmd29At(p1, pkt((byte) 1, "123456", "654321", "654321"), t0 + 62_000L);
        Password2Manager.load();
        Password2Manager.onPlayerOnline(p1);
        check(Password2Manager.isLocked(p1.playerId), "Phiên đăng nhập mới sau khi reload phải mặc định Đang khóa");
        Password2Manager.handleCmd29At(p1, pkt((byte) 2, "654321"), t0 + 63_000L);
        check(!Password2Manager.isLocked(p1.playerId), "Mật khẩu mới 654321 phải mở khóa thành công");

        // 5. Chặn Trade Lock/Confirm khi khóa MK2 sau khi đã mở cửa sổ Trade
        GameWorld.ZoneInstance z = GameWorld.getZone(28, (byte) 0);
        p1.x = 500f; p1.y = 300f; p2.x = 550f; p2.y = 300f;
        z.players.add(p1); z.players.add(p2);
        PlayerTradeManager.handleCmd91At(p1, pkt((byte) 0, p2.playerId), t0 + 64_000L);
        PlayerTradeManager.handleCmd91At(p2, pkt((byte) 1, p1.playerId), t0 + 64_100L);
        Password2Manager.handleCmd29At(p1, pkt((byte) 2, "654321"), t0 + 64_200L);
        PlayerTradeManager.handleCmd91At(p1, pkt((byte) 3, 0L, (byte) 0), t0 + 64_300L);
        check(((MockConn) p1.conn).lastToast().contains("Mật khẩu cấp 2"), "Khóa MK2 sau khi mở Trade phải chặn Lock");
        Password2Manager.handleCmd29At(p1, pkt((byte) 2, "654321"), t0 + 64_400L);
        PlayerTradeManager.handleCmd91At(p1, pkt((byte) 3, 1_000L, (byte) 0), t0 + 64_500L);
        PlayerTradeManager.handleCmd91At(p2, pkt((byte) 3, 0L, (byte) 0), t0 + 64_600L);
        PlayerTradeManager.handleCmd91At(p1, pkt((byte) 4, p2.playerId), t0 + 68_000L);
        Password2Manager.handleCmd29At(p1, pkt((byte) 2, "654321"), t0 + 68_100L);
        long p1Gold0 = p1.gold;
        PlayerTradeManager.handleCmd91At(p2, pkt((byte) 4, p1.playerId), t0 + 68_200L);
        check(!PlayerTradeManager.hasActiveSession(p1.playerId) && p1.gold == p1Gold0,
            "Khóa MK2 trước khi đối phương Confirm phải hủy phiên Trade an toàn");
    }

    private static void seedUnclaimedMails(int pid, int count) {
        for (int i = 0; i < count; i++) {
            check(MailboxManager.sendSystemMail(pid, "Thu cu #" + i, "Noi dung",
                List.of(new PlayerAccount.ItemInst(170, 1))), "Seed mail " + i);
        }
    }

    private static void fillEmptyBagSlots(PlayerAccount p, int tplId) {
        for (int i = 0; i < p.bagItems.length; i++) if (p.bagItems[i] == null) p.bagItems[i] = new PlayerAccount.ItemInst(tplId, 1);
    }

    private static void clearBagTemplate(PlayerAccount p, int tplId) {
        for (int i = 0; i < p.bagItems.length; i++) if (p.bagItems[i] != null && p.bagItems[i].templateId == tplId) p.bagItems[i] = null;
    }

    private static DataInputStream pktSendMail(String to, int slot, int tpl, int qty) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream(64);
        DataOutputStream dos = new DataOutputStream(baos);
        dos.writeByte(1); dos.writeUTF(to); dos.writeUTF("Tieu de"); dos.writeUTF("Noi dung");
        dos.writeByte(1); dos.writeInt(slot); dos.writeInt(tpl); dos.writeInt(qty); dos.flush();
        return new DataInputStream(new ByteArrayInputStream(baos.toByteArray()));
    }

    private static void verifyRateLimiterAndClientPatch(Path root) throws Exception {
        check(ServerRateLimiter.cooldownMsFor((byte) 33, (byte) 0) == 0L && ServerRateLimiter.cooldownMsFor((byte) 33, (byte) 1) == 300L
            && ServerRateLimiter.cooldownMsFor((byte) 111, (byte) 3) == 300L && ServerRateLimiter.cooldownMsFor((byte) 19, (byte) 0) == 0L
            && ServerRateLimiter.cooldownMsFor((byte) 19, (byte) 1) == 400L && ServerRateLimiter.cooldownMsFor((byte) 29, (byte) 2) == 500L,
            "Sai cooldown ServerRateLimiter cho cmd=33/111/19/29");
        Path srv = root.resolve("Server/src/tlr/server");
        check(Files.readAllLines(srv.resolve("TlrServerMain.java")).size() <= 1400, "TlrServerMain.java phải <= 1400 dòng");
        for (String fn : List.of("ConsignmentDataStore.java", "ConsignmentManager.java", "LuckyWheelManager.java", "Password2Manager.java", "ConsignmentWheelPass2SmokeTest.java")) {
            check(Files.readAllLines(srv.resolve(fn)).size() <= 400, fn + " vượt trần 400 dòng");
        }
        check(Files.size(root.resolve("AGENTS.md")) < 23_800L, "AGENTS.md phải < 23.8 KB");
    }
}
