package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.io.*;
import java.lang.reflect.Method;
import java.nio.file.*;
import java.util.*;

/**
 * Smoke test toàn diện Hệ thống Bang hội & Tổ đội Bang (<= 400 dòng).
 */
public final class ClanSmokeTest {
    private static int checks = 0;

    private ClanSmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("CLAN_SMOKE_FAIL: " + msg);
        checks++;
    }

    private static final class SentPkt {
        final int cmd;
        final byte[] data;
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
        SentPkt lastCmd(int cmd) { for (int i = sent.size() - 1; i >= 0; i--) if (sent.get(i).cmd == cmd) return sent.get(i); return null; }
        SentPkt lastCmdSub(int cmd, int sub) {
            for (int i = sent.size() - 1; i >= 0; i--) {
                SentPkt p = sent.get(i);
                if (p.cmd == cmd && p.data.length > 0 && (p.data[0] & 0xFF) == sub) return p;
            }
            return null;
        }
    }

    private static PlayerAccount mkPlayer(GameWorld.ZoneInstance z, int pid, String name, int cls, int lv, float x) {
        PlayerAccount p = new PlayerAccount();
        p.username = "__clan_smoke_" + pid + "__"; p.initCharacter(name, cls); p.playerId = pid;
        p.mapId = z.mapId; p.zoneId = z.zoneId; p.x = x; p.y = 300f; p.level = lv;
        p.recalcStats(true); p.conn = new MockConn(); z.players.add(p); return p;
    }

    public static int verifyAll(Path root) throws Exception {
        checks = 0;
        check(FeatureFlags.ENABLE_CLAN_SYSTEM, "ENABLE_CLAN_SYSTEM phải bật true");
        for (String f : new String[]{
            "ClanManager.java", "ClanDataStore.java", "ClanPacketHandler.java", "ClanPacketWriter.java",
            "ClanMembershipService.java", "ClanJoinInviteService.java", "ClanSkillChestService.java",
            "ClanChestService.java", "ClanChatBeanService.java", "ClanPartyFarmService.java", "ClanSmokeTest.java"
        }) {
            check(Files.readAllLines(root.resolve("Server/src/tlr/server").resolve(f)).size() <= 400, f + " <= 400 dòng");
        }
        check(Files.readAllLines(root.resolve("Client/patch_src/ClanUiHelper.java")).size() <= 400, "ClanUiHelper.java <= 400 dòng");

        Path tmpDir = Files.createTempDirectory("tlr_clan_smoke_");
        GameWorld.ZoneInstance z = GameWorld.getZone(5, (byte) 0);
        try {
            ClanDataStore.setStoreDirForTest(tmpDir, false);
            verifyShopCreateJoinRoles(z);
            verifyDonateSkillsChestChatBeans(z, tmpDir);
            verifySecurityPacketWireAndActionIds(z);
            verifyPartyFarmExpQuestsDropsSkills(z);
        } finally {
            z.players.removeIf(pl -> pl != null && pl.username != null && pl.username.startsWith("__clan_smoke_"));
            z.drops.clear();
            ClanDataStore.setStoreDirForTest(null, false);
            deleteTree(tmpDir);
            ClanDataStore.loadAll();
        }
        return checks;
    }

    private static void verifyShopCreateJoinRoles(GameWorld.ZoneInstance z) throws Exception {
        PlayerAccount p1 = mkPlayer(z, 9501, "BangChu", 1, 20, 400f);
        PlayerAccount p2 = mkPlayer(z, 9502, "ThanhVien2", 2, 20, 460f);
        PlayerAccount p3 = mkPlayer(z, 9503, "ThanhVien3", 3, 20, 520f);

        // 1. Shop Satan #247 (200 Ngọc) & Tạo bang, chặn trùng tên, sức chứa 10..28
        p1.mapId = 28;
        p1.gem = 300L;
        check(ShopManager.isPurchasableInShop(p1, 247) && ShopManager.isGemShopItem(247), "#247 phải bán ở Shop Satan bằng Ngọc");
        check(!ItemTradePolicy.isNonTradable(247), "#247 Cờ lệnh bang phải giao dịch được");
        ShopManager.handleShopBuy(p1, 3, 247, 1);
        check(p1.gem == 100L && p1.countItemInBag(247) == 1, "Mua #247 phải trừ đúng 200 Ngọc và nhận 1 cờ lệnh");
        p1.mapId = 5;

        ClanManager.createClan(p1, "RongViet", 1);
        ClanDataStore.ClanRecord c = ClanManager.getPlayerClan(p1);
        check(c != null && "RongViet".equals(c.name) && p1.countItemInBag(247) == 0, "Tạo bang phải tiêu hao #247");
        check(ClanManager.getMaxMembers(1) == 10 && ClanManager.getMaxMembers(10) == 28, "Sức chứa bang phải là 10..28");

        p2.addItemToBag(new PlayerAccount.ItemInst(247, 1));
        ClanManager.createClan(p2, "rongviet", 1);
        check(p2.clanId == 0 && p2.countItemInBag(247) == 1, "Phải chặn trùng tên bang không phân biệt hoa/thường");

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

        // 3. 6 chức vụ, nhường chức, đuổi, rời & giải tán + xóa JSON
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
    }

    private static void verifyDonateSkillsChestChatBeans(GameWorld.ZoneInstance z, Path tmpDir) throws Exception {
        PlayerAccount ld = mkPlayer(z, 9511, "ChuBangSkill", 1, 30, 400f);
        PlayerAccount mem = mkPlayer(z, 9512, "MemBangSkill", 2, 30, 450f);
        ld.addItemToBag(new PlayerAccount.ItemInst(247, 1));
        ClanManager.createClan(ld, "SieuCap", 1);
        ClanDataStore.ClanRecord c = ClanManager.getPlayerClan(ld);
        ClanJoinInviteService.requestJoinClan(mem, c.id);
        ClanJoinInviteService.reviewJoinRequest(ld, mem.playerId, true);

        // 4. Hiến Vàng/Ngọc lên Lv.10 + Mở & Nâng 5 kỹ năng + recalcStats 1-ngoặc %
        ld.gold = 5_000_000L;
        ld.gem = 10_000L;
        ClanManager.donateGold(ld, 500_000L);
        check(c.contributionPoints == 5L && ld.gold == 4_500_000L, "Hiến 500k Vàng phải +5 CH");
        ClanManager.donateGem(ld, 8_000L);
        check(c.level == 10 && c.contributionPoints >= 30_000L, "Hiến Ngọc đủ ngưỡng phải lên Bang Lv.10");

        mem.recalcStats(true); long baseMaxHp = mem.maxHp;
        for (int s = 1; s <= 5; s++) { ClanSkillChestService.unlockNextSkill(ld); for (int lv = 2; lv <= 4; lv++) ClanSkillChestService.upgradeOrSwapSkill(ld, s); }
        mem.recalcStats(true);
        check(mem.bonusExpPct >= 20 && mem.bonusGoldPct >= 20 && mem.maxHp >= (baseMaxHp * 111L) / 100L, "5 skill bang max phải cộng +20% TNSM/Vàng & +12% MaxHP");

        // 5. Rương bang: chặn đồ khóa, cất/phát không dupe, Shop bang & Biểu tượng type=40
        mem.bagItems[0] = new PlayerAccount.ItemInst(374, 1); ClanChestService.depositBagSlotToChest(mem, 0);
        check(mem.bagItems[0] != null && c.chestItems[0] == null, "Phải chặn cất đồ khóa #374 vào rương bang");
        mem.bagItems[1] = new PlayerAccount.ItemInst(145, 5); ClanChestService.depositBagSlotToChest(mem, 1);
        check(mem.bagItems[1] == null && c.chestItems[0] != null && c.chestItems[0].quantity == 5, "Cất #145 x5 phải vào rương bang");
        ClanChestService.withdrawOrDistributeChestItem(ld, 0, mem, 3);
        check(c.chestItems[0].quantity == 2 && mem.countItemInBag(145) == 3, "Phát 3/5 từ rương bang không được dupe");

        ClanSkillChestService.openClanShop(ld);
        SentPkt shopPkt = ((MockConn) ld.conn).lastCmd(61);
        check(shopPkt != null && new DataInputStream(new ByteArrayInputStream(shopPkt.data)).readInt() == 6, "Shop bang phải trả shopId=6");
        ClanSkillChestService.handleClanShopBuy(ld, 0, 298, 1);
        int logoSlot = -1;
        for (int i = 0; i < c.chestItems.length; i++) if (c.chestItems[i] != null && c.chestItems[i].templateId == 298) logoSlot = i;
        check(logoSlot >= 0, "Mua biểu tượng #298 ở Shop bang phải vào Rương bang");
        ClanChestService.useOrWithdrawChestItem(ld, logoSlot);
        check(c.iconId == 2 && c.chestItems[logoSlot] == null, "Kích hoạt type=40 từ Rương bang phải đổi iconId=2");

        // 6. Chat bang miễn phí + Thông báo <= 30 dòng (đồng bộ vào luồng Chat bang) + Xin/Cho đậu (5p, max 5, +2 CH)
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
        ld.addItemToBag(new PlayerAccount.ItemInst(193, 1)); long contribBefore = c.findMember(ld.playerId).contribution;
        ClanChatBeanService.donateBeanAt(ld, mem.playerId, t0 + 10_000L);
        check(c.findMember(ld.playerId).contribution == contribBefore + 2 && mem.countItemInBag(193) >= 1, "Cho đậu phải +2 CH & chuyển 1 đậu");

        // 8. Atomic save/reload
        Path savedFile = tmpDir.resolve("clan_" + c.id + ".json");
        check(Files.isRegularFile(savedFile) && !Files.exists(tmpDir.resolve("clan_" + c.id + ".json.tmp")), "Phải ghi atomic clan_<id>.json");
        int cidCheck = c.id; ClanDataStore.loadAll();
        ClanDataStore.ClanRecord reloaded = ClanDataStore.CLANS_BY_ID.get(cidCheck);
        check(reloaded != null && reloaded.iconId == 2 && reloaded.level == 10 && reloaded.members.size() == 2
            && reloaded.chatHistory.size() == reloaded.notices.size(), "loadAll() phải khôi phục đủ dữ liệu & lịch sử thông báo chat bang");
        ClanMembershipService.disbandClan(ld); z.players.remove(ld); z.players.remove(mem);
    }

    private static DataInputStream pktSub(int sub, int i1, String s1, boolean hasInt, boolean hasStr) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream(32); DataOutputStream o = new DataOutputStream(b);
        o.writeByte(sub); if (hasInt) o.writeInt(i1); if (hasStr) o.writeUTF(s1); o.flush();
        return new DataInputStream(new ByteArrayInputStream(b.toByteArray()));
    }

    private static void verifySecurityPacketWireAndActionIds(GameWorld.ZoneInstance z) throws Exception {
        PlayerAccount ld = mkPlayer(z, 9541, "SecLeader", 1, 30, 400f), reg = mkPlayer(z, 9542, "SecMember", 2, 30, 440f);
        PlayerAccount out = mkPlayer(z, 9543, "SecOut", 3, 30, 480f), ld2 = mkPlayer(z, 9544, "SecLeader2", 1, 30, 520f);
        ld.addItemToBag(new PlayerAccount.ItemInst(247, 1)); ClanManager.createClan(ld, "SecClanA", 1);
        ld2.addItemToBag(new PlayerAccount.ItemInst(247, 1)); ClanManager.createClan(ld2, "SecClanB", 1);
        ClanDataStore.ClanRecord c1 = ClanManager.getPlayerClan(ld), c2 = ClanManager.getPlayerClan(ld2);
        c1.level = 10; c1.contributionPoints = 20_000L; c1.namekBallPoints = 77; c2.namekBallPoints = 19;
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

        // (c) Thành viên thường bị chặn leo thang đặc quyền & mua shopId=6
        String prevSlogan = c1.slogan; int prevIcon = c1.iconId; long prevContrib = c1.contributionPoints;
        c1.chestItems[0] = new PlayerAccount.ItemInst(145, 2);
        for (int sub : new int[]{4, 15}) ClanPacketHandler.handlePacket(reg, (byte) 95, pktSub(sub, 0, "", false, false));
        for (int sub : new int[]{6, 7, 8, 9, 10, 11, 17, 18, 19, 28}) ClanPacketHandler.handlePacket(reg, (byte) 95, pktSub(sub, 0, "", true, false));
        ClanPacketHandler.handlePacket(reg, (byte) 95, pktSub(16, 0, "HackSlogan", false, true));
        ByteArrayOutputStream spB = new ByteArrayOutputStream(8); DataOutputStream spO = new DataOutputStream(spB);
        spO.writeByte(25); spO.writeInt(ld.playerId); spO.writeByte(0); spO.flush();
        ClanPacketHandler.handlePacket(reg, (byte) 95, new DataInputStream(new ByteArrayInputStream(spB.toByteArray())));
        ClanSkillChestService.handleClanShopBuy(reg, 0, 298, 1);
        check(ClanDataStore.CLANS_BY_ID.containsKey(c1.id) && c1.slogan.equals(prevSlogan) && c1.iconId == prevIcon
            && c1.contributionPoints == prevContrib && c1.chestItems[0].quantity == 2, "Thành viên thường không được leo thang đặc quyền");

        // (d) Chống trộm actionId cmd=96 & cmd=98 bởi người chơi khác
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

        // (e1) Đầy túi 40/40 cả 2 bên không làm mất đậu trên Cây đậu + (LOW #15) cooldown 5p giữ nguyên qua thoát/vào lại
        long tBean = 9_000_000L; ClanChatBeanService.requestBeanAt(reg, 2, tBean);
        for (int i = 0; i < 40; i++) { reg.bagItems[i] = PlayerAccount.createStandardEquipItem(1); ld.bagItems[i] = PlayerAccount.createStandardEquipItem(1); }
        long treeBefore = tBean - 300_000L; ld.magicTreeLastHarvestMs = treeBefore;
        ClanChatBeanService.donateBeanAt(ld, reg.playerId, tBean + 1000L);
        check(ld.magicTreeLastHarvestMs == treeBefore && c1.beanRequests.get(0).receivedCount == 0, "Đầy túi 40/40 không được mất đậu trên Cây đậu");
        ClanMembershipService.leaveClan(reg); ClanJoinInviteService.requestJoinClan(reg, c1.id); ClanJoinInviteService.reviewJoinRequest(ld, reg.playerId, true);
        int reqSzBefore = c1.beanRequests.size(); ClanChatBeanService.requestBeanAt(reg, 2, tBean + 60_000L);
        check(c1.beanRequests.size() == reqSzBefore, "Thoát bang vào lại không được reset cooldown xin đậu 5 phút");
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

    private static void verifyPartyFarmExpQuestsDropsSkills(GameWorld.ZoneInstance z) {
        PlayerAccount killer = mkPlayer(z, 9521, "Killer", 1, 20, 500f);
        killer.addItemToBag(new PlayerAccount.ItemInst(247, 1)); ClanManager.createClan(killer, "ToDoiBang", 1);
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
        long bonus15 = ClanPartyFarmService.computeLeaderPartyBonusExp(z, killer, 1000L);
        check(bonus15 == 1150L, "3 đồng đội cùng khu (gần+xa+capped) phải +15% TNSM (actual=" + bonus15 + ")");
        List<PlayerAccount> extraAllies = new ArrayList<>();
        for (int i = 0; i < 4; i++) { PlayerAccount ex = mkPlayer(z, 9530 + i, "Ex" + i, 1, 20, 520f + i * 20f); ex.clanId = c.id; extraAllies.add(ex); }
        check(ClanPartyFarmService.computeLeaderPartyBonusExp(z, killer, 1000L) == 1250L, ">= 5 đồng đội cùng khu phải chạm trần +25% TNSM");
        z.players.removeAll(extraAllies);

        nearAlly.exp = 0L; farAlly.exp = 0L; deadAlly.exp = 0L; cappedAlly.exp = 0L; otherClan.exp = 0L;
        ClanPartyFarmService.shareHitExpToClanAllies(z, killer, mob, 100L, baseExp);
        long expectedNear = Math.min(DataMain.expForLevel(nearAlly.level) / 4L, Math.max(1L, Math.round(PlayerExpLevelManager.computeNroHitTiemNang(nearAlly, mob, 100L) * 0.35)));
        long expectedFar = Math.min(DataMain.expForLevel(farAlly.level) / 4L, Math.max(1L, Math.round(PlayerExpLevelManager.computeNroHitTiemNang(farAlly, mob, 100L) * 0.35)));
        check(nearAlly.exp == expectedNear && farAlly.exp == expectedFar && deadAlly.exp == 0L && cappedAlly.exp == 0L && otherClan.exp == 0L,
            "Chia 35% TNSM toàn khu (kể cả đứng xa) cho đồng đội cùng bang còn sống & chưa chạm trần");
        nearAlly.exp = 0L; farAlly.exp = 0L;
        ClanPartyFarmService.sharePetHitExpToClanAllies(z, killer, mob, 100L, baseExp);
        check(nearAlly.exp == expectedNear && farAlly.exp == expectedFar && otherClan.exp == 0L, "Đệ tử đánh cũng phải chia 35% TNSM cho đồng đội cùng bang trong khu");

        killer.mainQuestId = 4; killer.mainQuestStep = 1; killer.mainQuestProgress = 0;
        nearAlly.mainQuestId = 4; nearAlly.mainQuestStep = 1; nearAlly.mainQuestProgress = 0;
        farAlly.mainQuestId = 4; farAlly.mainQuestStep = 1; farAlly.mainQuestProgress = 0;
        DailyQuestManager.ensureDailyReset(nearAlly);
        int nearDailyBefore = nearAlly.dailyProgress[0]; long kContrib0 = c.findMember(killer.playerId).contribution;
        mob.hp = 0L; MobDropPickupManager.onMobKilled(z, killer, mob, null);
        check(nearAlly.mainQuestProgress == 1 && farAlly.mainQuestProgress == 1 && nearAlly.dailyProgress[0] == nearDailyBefore + 1, "Quái thường phải chia Story & Daily Quest toàn khu");
        check(c.findMember(killer.playerId).contribution == kContrib0 + 2 && ClanPartyFarmService.getPartyGoldDropBonusPct(z, killer) == 10, "Hạ quái có đồng đội phải x2 CH & +10% Vàng");

        GameWorld.LiveMob worldBoss = new GameWorld.LiveMob();
        worldBoss.mobId = 88002; worldBoss.templateId = 1; worldBoss.level = 40; worldBoss.isWorldBoss = true; worldBoss.worldBossId = 1;
        nearAlly.dailyProgress[4] = 0; farAlly.dailyProgress[4] = 0; long kc1 = c.findMember(killer.playerId).contribution;
        MobDropPickupManager.onMobKilled(z, killer, worldBoss, Collections.singleton(farAlly.playerId));
        check(farAlly.dailyProgress[4] == 1 && nearAlly.dailyProgress[4] == 0 && c.findMember(killer.playerId).contribution == kc1 + 20, "Boss TG chỉ chia cho bossDamagers & +20 CH");

        GameWorld.LiveMob duelBoss = new GameWorld.LiveMob();
        duelBoss.mobId = 88003; duelBoss.templateId = 1; duelBoss.isWorldBoss = true; duelBoss.worldBossId = -100_001;
        nearAlly.dailyProgress[4] = 0; long kc2 = c.findMember(killer.playerId).contribution;
        MobDropPickupManager.onMobKilled(z, killer, duelBoss, Collections.singleton(nearAlly.playerId));
        check(nearAlly.dailyProgress[4] == 0 && c.findMember(killer.playerId).contribution == kc2, "Boss 1v1 tuyệt đối không chia NV hay CH");
        GameWorld.LiveMob dummy95 = new GameWorld.LiveMob(); dummy95.mobId = 88004; dummy95.templateId = 95;
        killer.exp = 0L; nearAlly.exp = 0L;
        ClanPartyFarmService.grantHitExpOnImpact(z, killer, duelBoss, 100L, 1000L);
        ClanPartyFarmService.grantHitExpOnImpact(z, killer, dummy95, 100L, 1000L);
        check(killer.exp == 2000L && nearAlly.exp == 0L, "Boss 1v1 & Cọc gỗ #95 không thưởng bonus hay chia 35% TNSM");

        nearAlly.x = 700f; killer.pkType = 3; nearAlly.pkType = 3; otherClan.pkType = 3;
        check(!NroSkillPvpHelper.isHostilePk(killer, nearAlly, 1000L) && !CombatDamageEngine.canPlayerAttackPlayer(killer, nearAlly, 1000L), "Phải chặn đánh nhầm đồng đội cùng bang khi pkType=3");
        check(CombatDamageEngine.canPlayerAttackPlayer(killer, otherClan, 1000L), "Vẫn PK bình thường với người khác bang");
        nearAlly.hp = 1L; otherClan.hp = 1L;
        PetManager.grantOrReplaceDisciple(otherClan, false, false); otherClan.pet.x = 680f; otherClan.pet.y = 260f; otherClan.pet.hp = 0L;
        NamekSkillExecutor.tryExecute(z, killer, 18, 5, 5, DataMain.SKILLS.get(18).getLevel(5), 0, 0L, 0, 0, 2000L);
        check(nearAlly.hp > 1L && otherClan.hp > 1L && otherClan.pet.hp > 0L, "#18 Trị thương phải hồi/hồi sinh mọi nhân vật & Đệ tử trong tầm");
        long otherPetBaseMax = otherClan.pet.maxHp;
        XaydaSkillExecutor.tryExecute(z, killer, 46, 5, 5, DataMain.SKILLS.get(46).getLevel(5), 0, 0L, 0, 0, System.currentTimeMillis());
        check(nearAlly.huytSaoUntilMs > 0L && otherClan.huytSaoUntilMs > 0L && otherClan.pet.huytSaoUntilMs > 0L && otherClan.pet.maxHp > otherPetBaseMax,
            "#46 Huýt sáo phải buff mọi nhân vật & Đệ tử trong tầm");
    }

    private static void deleteTree(Path dir) {
        if (dir == null || !Files.exists(dir)) return;
        try (java.util.stream.Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> { try { Files.deleteIfExists(p); } catch (IOException ignored) {} });
        } catch (IOException ignored) {}
    }
}
