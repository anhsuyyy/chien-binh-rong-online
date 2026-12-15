package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.io.*;
import java.lang.reflect.Method;
import java.nio.file.*;
import java.util.*;

/**
 * Smoke test toàn diện Hệ thống Bang hội V2 & Tổ đội Bang (<= 400 dòng).
 */
public final class ClanSmokeTest {
    private static int checks = 0;

    private ClanSmokeTest() {}

    static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("CLAN_SMOKE_FAIL: " + msg);
        checks++;
    }

    static final class SentPkt {
        final int cmd;
        final byte[] data;
        SentPkt(int cmd, byte[] data) { this.cmd = cmd; this.data = data; }
    }

    static final class MockConn extends Connection {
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
        SentPkt lastCmd(int cmd) { for (int i = sent.size() - 1; i >= 0; i--) if (sent.get(i).cmd == cmd) return sent.get(i); return null; }
        SentPkt lastCmdSub(int cmd, int sub) {
            for (int i = sent.size() - 1; i >= 0; i--) {
                SentPkt p = sent.get(i);
                if (p.cmd == cmd && p.data.length > 0 && (p.data[0] & 0xFF) == sub) return p;
            }
            return null;
        }
        String lastToast() throws IOException {
            SentPkt t = lastCmd(9);
            return t == null ? "" : new DataInputStream(new ByteArrayInputStream(t.data)).readUTF();
        }
    }

    static PlayerAccount mkPlayer(GameWorld.ZoneInstance z, int pid, String name, int cls, int lv, float x) {
        PlayerAccount p = new PlayerAccount();
        p.username = "__clan_smoke_" + pid + "__"; p.initCharacter(name, cls); p.playerId = pid;
        p.mapId = z.mapId; p.zoneId = z.zoneId; p.x = x; p.y = 300f; p.level = lv;
        p.recalcStats(true); p.conn = new MockConn(); z.players.add(p); return p;
    }

    public static int verifyAll(Path root) throws Exception {
        checks = 0;
        check(FeatureFlags.ENABLE_CLAN_SYSTEM, "ENABLE_CLAN_SYSTEM phải bật true");
        for (String f : new String[]{
            "ClanIconSkillConfig.java", "ClanManager.java", "ClanDataStore.java", "ClanPacketHandler.java",
            "ClanPacketWriter.java", "ClanMembershipService.java", "ClanJoinInviteService.java",
            "ClanSkillChestService.java", "ClanChestService.java", "ClanChatBeanService.java",
            "ClanPartyFarmService.java", "ClanSmokeTest.java", "ClanV2SmokeTest.java"
        }) {
            check(Files.readAllLines(root.resolve("Server/src/tlr/server").resolve(f)).size() <= 400, f + " <= 400 dòng");
        }
        for (String cf : new String[]{
            "ClanUiHelper.java", "ClanCreateUiHelper.java", "ClanInfoUiHelper.java",
            "ClanChatNoticeHelper.java", "ClanChatCardWidgets.java", "alw.java"
        }) {
            check(Files.readAllLines(root.resolve("Client/patch_src").resolve(cf)).size() <= 400, cf + " <= 400 dòng");
        }

        Path tmpDir = Files.createTempDirectory("tlr_clan_smoke_");
        GameWorld.ZoneInstance z = GameWorld.getZone(5, (byte) 0);
        try {
            ClanDataStore.setStoreDirForTest(tmpDir, false);
            verifyCreateJoinRoles(z);
            verifyDonateChestChatBeansAndSave(z, tmpDir);
            verifySecurityPacketWireAndActionIds(z);
            verifyPartyFarmExpQuestsAndPk(z);
            checks += ClanV2SmokeTest.verifyV2(z);
        } finally {
            z.players.removeIf(pl -> pl != null && pl.username != null && pl.username.startsWith("__clan_smoke_"));
            z.drops.clear();
            ClanDataStore.setStoreDirForTest(null, false);
            deleteTree(tmpDir);
            ClanDataStore.loadAll();
        }
        return checks;
    }

    private static void verifyCreateJoinRoles(GameWorld.ZoneInstance z) throws Exception {
        PlayerAccount p1 = mkPlayer(z, 9501, "BangChu", 1, 20, 400f);
        PlayerAccount p2 = mkPlayer(z, 9502, "ThanhVien2", 2, 20, 460f);
        PlayerAccount p3 = mkPlayer(z, 9503, "ThanhVien3", 3, 20, 520f);

        // 1. Tạo bang bằng Ngọc theo bậc biểu tượng (100/300/800), không cần #247
        p1.gem = 50L;
        ClanManager.createClan(p1, "RongViet", 1);
        check(p1.clanId == 0 && p1.gem == 50L, "Thiếu 100 Ngọc phải chặn tạo bang Bậc 1");
        p1.gem = 350L;
        ClanManager.createClan(p1, "RongViet", 1);
        ClanDataStore.ClanRecord c = ClanManager.getPlayerClan(p1);
        check(c != null && "RongViet".equals(c.name) && p1.gem == 250L && c.iconTier == 1,
            "Tạo bang Bậc 1 phải trừ 100 Ngọc & không tốn #247");
        check(ClanManager.getMaxMembers(1) == 10 && ClanManager.getMaxMembers(2) == 11
            && ClanManager.getMaxMembers(3) == 11 && ClanManager.getMaxMembers(10) == 15, "Sức chứa bang phải là 10..15");

        p2.gem = 1_000L;
        ClanManager.createClan(p2, "rongviet", 2);
        check(p2.clanId == 0 && p2.gem == 1_000L, "Phải chặn trùng tên bang không phân biệt hoa/thường & hoàn Ngọc");

        // 2. Tìm kiếm / Xin vào / Hủy đơn / Duyệt đơn / Mời trực tiếp (cmd=96)
        ClanManager.sendClanList(p2, "Rong");
        check(((MockConn) p2.conn).lastCmdSub(95, 1) != null, "Tìm kiếm bang phải trả cmd=95 sub=1");

        ClanJoinInviteService.requestJoinClan(p2, c.id);
        check(c.joinRequests.size() == 1, "Xin vào bang phải ghi đơn vào joinRequests");
        ClanJoinInviteService.cancelJoinRequest(p2, c.id);
        check(c.joinRequests.isEmpty(), "Hủy đơn xin vào phải xóa đơn");

        ClanJoinInviteService.requestJoinClan(p2, c.id);
        ClanJoinInviteService.reviewJoinRequest(p1, p2.playerId, false);
        check(c.joinRequests.isEmpty() && p2.clanId == 0, "Từ chối đơn phải xóa đơn và không cho vào bang");
        ClanJoinInviteService.requestJoinClan(p2, c.id);
        ClanJoinInviteService.reviewJoinRequest(p1, p2.playerId, true);
        check(p2.clanId == c.id && c.members.size() == 2, "Duyệt đơn phải nhận thành viên");

        ClanJoinInviteService.sendClanInvite(p1, p3.playerId);
        SentPkt inv = ((MockConn) p3.conn).lastCmd(96);
        check(inv != null, "Mời trực tiếp phải gửi cmd=96");
        int actionId = new DataInputStream(new ByteArrayInputStream(inv.data)).readInt();
        ByteArrayOutputStream baos = new ByteArrayOutputStream(16);
        DataOutputStream dos = new DataOutputStream(baos);
        dos.writeInt(actionId); dos.writeUTF(""); dos.flush();
        ClanPacketHandler.handlePacket(p3, (byte) 96, new DataInputStream(new ByteArrayInputStream(baos.toByteArray())));
        check(p3.clanId == c.id && c.members.size() == 3, "Nhận lời mời cmd=96 phải gia nhập bang");

        // 3. 6 chức vụ, nhường chức, đuổi, rời & giải tán
        ClanMembershipService.setDeputyRole(p1, p2.playerId, true);
        ClanMembershipService.setSpecialRole(p1, p3.playerId, ClanDataStore.TITLE_TAI_CHU);
        check(c.findMember(p2.playerId).role == ClanDataStore.ROLE_DEPUTY
            && c.findMember(p3.playerId).specialRole == ClanDataStore.TITLE_TAI_CHU, "Phải phong được Bang phó & Tài chủ");
        ClanMembershipService.setSpecialRole(p1, p3.playerId, ClanDataStore.TITLE_KIM_CHU);
        check(c.findMember(p3.playerId).specialRole == ClanDataStore.TITLE_KIM_CHU, "Phải phong được Kim chủ");
        ClanMembershipService.setSpecialRole(p1, p3.playerId, ClanDataStore.TITLE_CONG_THAN);
        check(c.findMember(p3.playerId).specialRole == ClanDataStore.TITLE_CONG_THAN, "Phải phong được Công thần");

        ClanMembershipService.setDeputyRole(p1, p2.playerId, false);
        ClanMembershipService.transferLeadership(p1, p2.playerId);
        check(c.findMember(p2.playerId).role == ClanDataStore.ROLE_LEADER && c.findMember(p1.playerId).role == ClanDataStore.ROLE_MEMBER, "Nhường chức phải đổi Bang chủ");
        ClanMembershipService.kickMember(p2, p3.playerId);
        check(p3.clanId == 0 && c.findMember(p3.playerId) == null, "Đuổi phải xóa khỏi bang và reset clanId=0");
        ClanMembershipService.leaveClan(p1);
        check(p1.clanId == 0 && c.members.size() == 1, "Rời bang phải rời thành công");
        int oldId = c.id;
        ClanMembershipService.disbandClan(p2);
        check(p2.clanId == 0 && ClanManager.getPlayerClan(p2) == null && !ClanDataStore.CLANS_BY_ID.containsKey(oldId), "Giải tán phải xóa bang khỏi RAM & đĩa");
        z.players.removeAll(Arrays.asList(p1, p2, p3));
    }

    private static void verifyDonateChestChatBeansAndSave(GameWorld.ZoneInstance z, Path tmpDir) throws Exception {
        PlayerAccount ld = mkPlayer(z, 9511, "ChuBangSkill", 1, 30, 400f);
        PlayerAccount mem = mkPlayer(z, 9512, "MemBangSkill", 2, 30, 450f);
        ld.gem = 10_000L; ld.gold = 5_000_000L;
        ClanManager.createClan(ld, "SieuCap", 2); // #298 Porunga -> B3 (800 Ngọc)
        ClanDataStore.ClanRecord c = ClanManager.getPlayerClan(ld);
        check(c != null && ld.gem == 9_200L && c.iconId == 2 && c.iconTier == 3, "Tạo bang Bậc 3 phải trừ 800 Ngọc & set iconTier=3");
        ClanJoinInviteService.requestJoinClan(mem, c.id);
        ClanJoinInviteService.reviewJoinRequest(ld, mem.playerId, true);

        // Hiến Vàng/Ngọc chỉ cộng Quỹ, KHÔNG cộng contributionPoints / lên cấp
        ClanManager.donateGold(ld, 500_000L);
        ClanManager.donateGem(ld, 1_000L);
        check(c.goldFund == 500_000L && c.gemFund == 1_000L && c.contributionPoints == 0L && c.level == 1,
            "Hiến Vàng/Ngọc chỉ vào Quỹ bang, không được cộng EXP Bang hay lên cấp");

        // Rương bang: chặn #374, cất/phát không dupe
        mem.bagItems[0] = new PlayerAccount.ItemInst(374, 1); ClanChestService.depositBagSlotToChest(mem, 0);
        check(mem.bagItems[0] != null && c.chestItems[0] == null, "Phải chặn cất đồ khóa #374 vào rương bang");
        mem.bagItems[1] = new PlayerAccount.ItemInst(145, 5); ClanChestService.depositBagSlotToChest(mem, 1);
        check(mem.bagItems[1] == null && c.chestItems[0] != null && c.chestItems[0].quantity == 5, "Cất #145 x5 phải vào rương bang");
        ClanChestService.withdrawOrDistributeChestItem(ld, 0, mem, 3);
        check(c.chestItems[0].quantity == 2 && mem.countItemInBag(145) == 3, "Phát 3/5 từ rương bang không được dupe");

        // Chat bang miễn phí + Thông báo <= 30 dòng + Xin/Cho đậu (không cộng CH, không spam notice, toast kiểu nhặt đồ)
        long gBefore = ld.gold, gemBefore = ld.gem; int chatBefore = c.chatHistory.size();
        ClanChatBeanService.handleClanChat(ld, "Anh em chuẩn bị săn Boss!");
        check(ld.gold == gBefore && ld.gem == gemBefore && c.chatHistory.size() == chatBefore + 1
            && "Anh em chuẩn bị săn Boss!".equals(c.chatHistory.getLast().message), "Chat bang phải miễn phí & ghi vào chatHistory");
        for (int i = 0; i < 40; i++) synchronized (ClanDataStore.CLAN_LOCK) { ClanChatBeanService.appendNoticeLocked(c, "Log " + i); }
        check(c.notices.size() == 30 && c.chatHistory.getLast().senderId == 0 && "Log 39".equals(c.chatHistory.getLast().message), "Thông báo bang tối đa 30 dòng & đẩy vào luồng Chat bang");

        long t0 = 5_000_000L; ClanChatBeanService.requestBeanAt(mem, 9, t0);
        check(c.beanRequests.size() == 1 && c.beanRequests.get(0).requestedCount == 5, "Xin đậu phải cap tối đa 5");
        ClanChatBeanService.requestBeanAt(mem, 2, t0 + 60_000L);
        check(c.beanRequests.size() == 1, "Phải chặn xin đậu < 5 phút");
        ld.boxItems[0] = new PlayerAccount.ItemInst(193, 1);
        long contribBefore = c.contributionPoints, memContribBefore = c.findMember(ld.playerId).contribution;
        int noticesBefore = c.notices.size(), chatCountBefore = c.chatHistory.size();
        ClanChatBeanService.donateBeanAt(ld, mem.playerId, t0 + 10_000L);
        check(c.contributionPoints == contribBefore && c.findMember(ld.playerId).contribution == memContribBefore,
            "Cho đậu không được cộng contributionPoints");
        check(c.notices.size() == noticesBefore && c.chatHistory.size() == chatCountBefore,
            "Cho đậu không được spam notices/chatHistory");
        check(mem.countItemInBag(193) >= 1 && ld.boxItems[0] == null
            && ((MockConn) mem.conn).lastToast().equals("+1 Đậu thần từ " + ld.name)
            && ((MockConn) ld.conn).lastToast().equals("Đã tặng " + mem.name + " 1 Đậu thần!"),
            "Cho đậu phải rút từ Rương & gửi toast gọn cho 2 bên");

        // Atomic save/reload giữ iconTier
        AsyncStoreIoExecutor.flushAllSync(3000L); Path savedFile = tmpDir.resolve("clan_" + c.id + ".json");
        check(Files.isRegularFile(savedFile) && !Files.exists(tmpDir.resolve("clan_" + c.id + ".json.tmp")), "Phải ghi atomic clan_<id>.json");
        int cidCheck = c.id; ClanDataStore.loadAll();
        ClanDataStore.ClanRecord reloaded = ClanDataStore.CLANS_BY_ID.get(cidCheck);
        check(reloaded != null && reloaded.iconId == 2 && reloaded.iconTier == 3 && reloaded.members.size() == 2
            && reloaded.chatHistory.size() == reloaded.notices.size(), "loadAll() phải khôi phục đủ iconTier & lịch sử bang");
        ClanMembershipService.disbandClan(ld); z.players.remove(ld); z.players.remove(mem);
    }

    static DataInputStream pktSub(int sub, int i1, String s1, boolean hasInt, boolean hasStr) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream(32); DataOutputStream o = new DataOutputStream(b);
        o.writeByte(sub); if (hasInt) o.writeInt(i1); if (hasStr) o.writeUTF(s1); o.flush();
        return new DataInputStream(new ByteArrayInputStream(b.toByteArray()));
    }

    private static void verifySecurityPacketWireAndActionIds(GameWorld.ZoneInstance z) throws Exception {
        PlayerAccount ld = mkPlayer(z, 9541, "SecLeader", 1, 30, 400f), reg = mkPlayer(z, 9542, "SecMember", 2, 30, 440f);
        PlayerAccount out = mkPlayer(z, 9543, "SecOut", 3, 30, 480f), ld2 = mkPlayer(z, 9544, "SecLeader2", 1, 30, 520f);
        ld.gem = 1_000L; ld2.gem = 1_000L;
        ClanManager.createClan(ld, "SecClanA", 1);
        ClanManager.createClan(ld2, "SecClanB", 1);
        ClanDataStore.ClanRecord c1 = ClanManager.getPlayerClan(ld), c2 = ClanManager.getPlayerClan(ld2);
        c1.level = 10; c1.gemFund = 5_000L; c1.namekBallPoints = 77; c2.namekBallPoints = 19;
        ld.addItemToBag(new PlayerAccount.ItemInst(247, 61));
        for (int s = 1; s <= 5; s++) ClanSkillChestService.unlockNextSkill(ld);
        ClanJoinInviteService.requestJoinClan(reg, c1.id); ClanJoinInviteService.reviewJoinRequest(ld, reg.playerId, true);

        // (b) Giải mã cmd=95 sub=1 với >=2 bang mà bang #1 canOpenSkill=false: không lệch stream & đọc đúng namekBallPoints
        ((MockConn) out.conn).sent.clear(); ClanManager.sendClanList(out, "");
        SentPkt listPkt = ((MockConn) out.conn).lastCmdSub(95, 1); check(listPkt != null, "Phải trả về gói cmd=95 sub=1");
        DataInputStream dis = new DataInputStream(new ByteArrayInputStream(listPkt.data));
        check(dis.readByte() == 1 && dis.readByte() == 2, "Phải có đủ 2 bang trong cmd=95 sub=1");
        int[] balls = new int[2]; boolean[] canOpens = new boolean[2];
        for (int k = 0; k < 2; k++) {
            dis.readInt(); check(dis.readBoolean(), "hasClan=true"); dis.readUTF(); dis.readUTF();
            dis.readByte(); dis.readByte(); dis.readLong(); dis.readInt(); dis.readInt();
            int mc = dis.readByte() & 0xFF;
            for (int m = 0; m < mc; m++) { dis.readByte(); dis.readByte(); dis.readInt(); dis.readUTF(); dis.readInt(); dis.readInt(); dis.readLong(); dis.readLong(); dis.readLong(); dis.readLong(); }
            int sc = dis.readByte() & 0xFF; for (int s = 0; s < sc; s++) { dis.readInt(); dis.readInt(); }
            dis.readLong(); dis.readLong(); dis.readLong();
            int skc = dis.readByte() & 0xFF; for (int s = 0; s < skc; s++) dis.readInt();
            canOpens[k] = dis.readBoolean(); if (canOpens[k]) dis.readUTF();
            balls[k] = dis.readInt();
        }
        check(dis.available() == 0 && !canOpens[0] && canOpens[1] && balls[0] == 77 && balls[1] == 19, "cmd=95 sub=1 không được lệch byte khi canOpenSkill=false");

        // (c) Thành viên thường bị chặn leo thang đặc quyền & mua shopId=600
        String prevSlogan = c1.slogan; int prevIcon = c1.iconId; long prevGemFund = c1.gemFund;
        c1.chestItems[0] = new PlayerAccount.ItemInst(145, 2);
        for (int sub : new int[]{4, 15}) ClanPacketHandler.handlePacket(reg, (byte) 95, pktSub(sub, 0, "", false, false));
        for (int sub : new int[]{6, 7, 8, 9, 10, 11, 17, 18, 19, 28}) ClanPacketHandler.handlePacket(reg, (byte) 95, pktSub(sub, 0, "", true, false));
        ClanPacketHandler.handlePacket(reg, (byte) 95, pktSub(16, 0, "HackSlogan", false, true));
        ByteArrayOutputStream spB = new ByteArrayOutputStream(8); DataOutputStream spO = new DataOutputStream(spB);
        spO.writeByte(25); spO.writeInt(ld.playerId); spO.writeByte(0); spO.flush();
        ClanPacketHandler.handlePacket(reg, (byte) 95, new DataInputStream(new ByteArrayInputStream(spB.toByteArray())));
        ClanSkillChestService.handleClanShopBuy(reg, 0, 298, 1);
        check(ClanDataStore.CLANS_BY_ID.containsKey(c1.id) && c1.slogan.equals(prevSlogan) && c1.iconId == prevIcon
            && c1.gemFund == prevGemFund && c1.chestItems[0].quantity == 2, "Thành viên thường không được leo thang đặc quyền");

        // (d) Chống trộm actionId cmd=96 & cmd=98
        ClanJoinInviteService.sendClanInvite(ld, out.playerId);
        int invAid = new DataInputStream(new ByteArrayInputStream(((MockConn) out.conn).lastCmd(96).data)).readInt();
        ClanPacketHandler.handlePacket(reg, (byte) 96, new DataInputStream(new ByteArrayInputStream(pktIntUtf(invAid, ""))));
        check(out.clanId == 0 && ClanJoinInviteService.PENDING_INVITES_BY_ACTION.containsKey(invAid), "Người khác không được hủy lời mời cmd=96");
        ClanPacketHandler.handlePacket(out, (byte) 96, new DataInputStream(new ByteArrayInputStream(pktIntUtf(invAid, ""))));
        check(out.clanId == c1.id, "Chủ sở hữu vẫn nhận lời mời cmd=96 thành công");

        ClanChestService.promptDistributeChestItem(ld, 0);
        int distAid = new DataInputStream(new ByteArrayInputStream(((MockConn) ld.conn).lastCmd(96).data)).readInt();
        ClanPacketHandler.handlePacket(reg, (byte) 96, new DataInputStream(new ByteArrayInputStream(pktIntUtf(distAid, "SecMember"))));
        check(c1.chestItems[0].quantity == 2, "Người khác không được ăn cắp prompt phân phát cmd=96");
        ClanPacketHandler.handlePacket(ld, (byte) 96, new DataInputStream(new ByteArrayInputStream(pktIntUtf(distAid, "SecMember"))));
        check(c1.chestItems[0] == null && reg.countItemInBag(145) == 2, "Chủ prompt vẫn phân phát thành công");

        Arrays.fill(reg.bagItems, null); reg.bagItems[0] = new PlayerAccount.ItemInst(145, 1);
        ClanChestService.openDepositItemPicker(reg);
        int depAid = new DataInputStream(new ByteArrayInputStream(((MockConn) reg.conn).lastCmd(98).data)).readInt();
        ClanPacketHandler.handlePacket(ld, (byte) 98, new DataInputStream(new ByteArrayInputStream(pktTwoInt(depAid, 0))));
        check(reg.bagItems[0] != null, "Người khác không được trộm picker cmd=98");
        ClanPacketHandler.handlePacket(reg, (byte) 98, new DataInputStream(new ByteArrayInputStream(pktTwoInt(depAid, 0))));
        check(reg.bagItems[0] == null && c1.chestItems[0] != null, "Chủ picker vẫn cất đồ thành công");

        long tBean = 9_000_000L; ClanChatBeanService.requestBeanAt(reg, 2, tBean);
        for (int i = 0; i < 40; i++) { reg.bagItems[i] = PlayerAccount.createStandardEquipItem(1); ld.bagItems[i] = PlayerAccount.createStandardEquipItem(1); }
        ld.boxItems[0] = new PlayerAccount.ItemInst(193, 1);
        long treeBefore = tBean - 300_000L; ld.magicTreeLastHarvestMs = treeBefore;
        ClanChatBeanService.donateBeanAt(ld, reg.playerId, tBean + 1000L);
        check(ld.magicTreeLastHarvestMs == treeBefore && ld.boxItems[0] != null && ld.boxItems[0].quantity == 1
            && c1.beanRequests.get(0).receivedCount == 0, "Đầy túi 40/40 không được mất đậu trong Rương hay trên Cây đậu");
        ClanMembershipService.leaveClan(reg); ClanJoinInviteService.requestJoinClan(reg, c1.id); ClanJoinInviteService.reviewJoinRequest(ld, reg.playerId, true);
        int reqSzBefore = c1.beanRequests.size(); ClanChatBeanService.requestBeanAt(reg, 2, tBean + 60_000L);
        check(c1.beanRequests.size() == reqSzBefore, "Thoát bang vào lại không được reset cooldown xin đậu 5 phút");
        ClanMembershipService.disbandClan(ld); ClanMembershipService.disbandClan(ld2);
        z.players.removeAll(Arrays.asList(ld, reg, out, ld2));
    }

    private static byte[] pktIntUtf(int a, String s) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream(16); DataOutputStream o = new DataOutputStream(b);
        o.writeInt(a); o.writeUTF(s); o.flush(); return b.toByteArray();
    }
    private static byte[] pktTwoInt(int a, int b2) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream(8); DataOutputStream o = new DataOutputStream(b);
        o.writeInt(a); o.writeInt(b2); o.flush(); return b.toByteArray();
    }

    private static void verifyPartyFarmExpQuestsAndPk(GameWorld.ZoneInstance z) {
        PlayerAccount killer = mkPlayer(z, 9521, "Killer", 1, 20, 500f);
        killer.gem = 500L; ClanManager.createClan(killer, "ToDoiBang", 1);
        ClanDataStore.ClanRecord c = ClanManager.getPlayerClan(killer);
        PlayerAccount nearAlly = mkPlayer(z, 9522, "NearAlly", 3, 20, 1200f), farAlly = mkPlayer(z, 9523, "FarAlly", 1, 20, 1700f);
        PlayerAccount deadAlly = mkPlayer(z, 9524, "DeadAlly", 1, 20, 600f), cappedAlly = mkPlayer(z, 9525, "CappedAlly", 1, 50, 650f);
        PlayerAccount otherClan = mkPlayer(z, 9526, "OtherClan", 1, 20, 550f);
        for (PlayerAccount al : new PlayerAccount[]{nearAlly, farAlly, deadAlly, cappedAlly}) {
            ClanJoinInviteService.requestJoinClan(al, c.id); ClanJoinInviteService.reviewJoinRequest(killer, al.playerId, true);
        }
        deadAlly.hp = 0L; otherClan.clanId = c.id + 99;

        GameWorld.LiveMob mob = new GameWorld.LiveMob();
        mob.mobId = 88001; mob.templateId = 1; mob.level = 20; mob.variantId = 0; mob.baseMaxHp = 500L; mob.maxHp = 500L; mob.hp = 500L;
        long baseExp = PlayerExpLevelManager.computeNroHitTiemNang(killer, mob, 100L);
        check(ClanPartyFarmService.computeLeaderPartyBonusExp(z, killer, 1000L) == 1150L, "3 đồng đội cùng khu phải +15% TNSM");

        nearAlly.exp = 0L; farAlly.exp = 0L; deadAlly.exp = 0L; cappedAlly.exp = 0L; otherClan.exp = 0L;
        c.contributionPoints = 0L;
        ClanPartyFarmService.shareHitExpToClanAllies(z, killer, mob, 100L, baseExp);
        long expNear = Math.min(DataMain.expForLevel(nearAlly.level) / 4L, Math.max(1L, Math.round(PlayerExpLevelManager.computeNroHitTiemNang(nearAlly, mob, 100L) * 0.35)));
        long expFar = Math.min(DataMain.expForLevel(farAlly.level) / 4L, Math.max(1L, Math.round(PlayerExpLevelManager.computeNroHitTiemNang(farAlly, mob, 100L) * 0.35)));
        long expCap = Math.min(DataMain.expForLevel(cappedAlly.level) / 4L, Math.max(1L, Math.round(PlayerExpLevelManager.computeNroHitTiemNang(cappedAlly, mob, 100L) * 0.35)));
        check(nearAlly.exp == expNear && farAlly.exp == expFar && deadAlly.exp == 0L && cappedAlly.exp == 0L && otherClan.exp == 0L,
            "Chia 35% TNSM toàn khu cho đồng đội sống & chưa chạm trần");
        check(c.contributionPoints == expNear + expFar + expCap, "EXP Bang phải bằng tổng EXP chia (kể cả ally chạm trần Lv.50/80)");

        nearAlly.exp = 0L; farAlly.exp = 0L; long beforePetClanExp = c.contributionPoints;
        ClanPartyFarmService.sharePetHitExpToClanAllies(z, killer, mob, 100L, baseExp);
        check(nearAlly.exp == expNear && farAlly.exp == expFar && c.contributionPoints == beforePetClanExp + expNear + expFar + expCap,
            "Đệ tử đánh cũng phải chia 35% TNSM & cộng EXP Bang cho Sư phụ");

        killer.mainQuestId = 4; killer.mainQuestStep = 1; killer.mainQuestProgress = 0;
        nearAlly.mainQuestId = 4; nearAlly.mainQuestStep = 1; nearAlly.mainQuestProgress = 0;
        farAlly.mainQuestId = 4; farAlly.mainQuestStep = 1; farAlly.mainQuestProgress = 0;
        DailyQuestManager.ensureDailyReset(nearAlly);
        int nearDailyBefore = nearAlly.dailyProgress[0]; long contribAfterMob = c.contributionPoints;
        mob.hp = 0L; MobDropPickupManager.onMobKilled(z, killer, mob, null);
        check(nearAlly.mainQuestProgress == 1 && farAlly.mainQuestProgress == 1 && nearAlly.dailyProgress[0] == nearDailyBefore + 1, "Quái thường phải chia Story & Daily Quest");
        check(c.contributionPoints == contribAfterMob && ClanPartyFarmService.getPartyGoldDropBonusPct(z, killer) == 10, "Hạ quái không cộng CH 1/3/10 nữa, giữ +10% Vàng");

        GameWorld.LiveMob worldBoss = new GameWorld.LiveMob();
        worldBoss.mobId = 88002; worldBoss.templateId = 1; worldBoss.level = 40; worldBoss.isWorldBoss = true; worldBoss.worldBossId = 1;
        nearAlly.dailyProgress[4] = 0; farAlly.dailyProgress[4] = 0;
        MobDropPickupManager.onMobKilled(z, killer, worldBoss, Collections.singleton(farAlly.playerId));
        check(farAlly.dailyProgress[4] == 1 && nearAlly.dailyProgress[4] == 0 && c.contributionPoints == contribAfterMob, "Boss TG chỉ chia cho bossDamagers");

        GameWorld.LiveMob duelBoss = new GameWorld.LiveMob();
        duelBoss.mobId = 88003; duelBoss.templateId = 1; duelBoss.isWorldBoss = true; duelBoss.worldBossId = -100_001;
        killer.exp = 0L; nearAlly.exp = 0L;
        ClanPartyFarmService.grantHitExpOnImpact(z, killer, duelBoss, 100L, 1000L);
        check(killer.exp == 1000L && nearAlly.exp == 0L && c.contributionPoints == contribAfterMob, "Boss 1v1 không chia TNSM hay EXP Bang");

        nearAlly.x = 700f; killer.pkType = 3; nearAlly.pkType = 3; otherClan.pkType = 3;
        check(!NroSkillPvpHelper.isHostilePk(killer, nearAlly, 1000L) && !CombatDamageEngine.canPlayerAttackPlayer(killer, nearAlly, 1000L), "Phải chặn đánh nhầm đồng đội cùng bang");
        check(CombatDamageEngine.canPlayerAttackPlayer(killer, otherClan, 1000L), "Vẫn PK bình thường với người khác bang");
        nearAlly.hp = 1L; otherClan.hp = 1L;
        PetManager.grantOrReplaceDisciple(otherClan, false, false); otherClan.pet.x = 680f; otherClan.pet.y = 260f; otherClan.pet.hp = 0L;
        NamekSkillExecutor.tryExecute(z, killer, 18, 5, 5, DataMain.SKILLS.get(18).getLevel(5), 0, 0L, 0, 0, 2000L);
        check(nearAlly.hp > 1L && otherClan.hp > 1L && otherClan.pet.hp > 0L, "#18 Trị thương phải hồi/hồi sinh mọi nhân vật & Đệ tử trong tầm");
        ClanMembershipService.disbandClan(killer);
        z.players.removeAll(Arrays.asList(killer, nearAlly, farAlly, deadAlly, cappedAlly, otherClan));
    }

    private static void deleteTree(Path dir) {
        if (dir == null || !Files.exists(dir)) return;
        try (java.util.stream.Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> { try { Files.deleteIfExists(p); } catch (IOException ignored) {} });
        } catch (IOException ignored) {}
    }
}
