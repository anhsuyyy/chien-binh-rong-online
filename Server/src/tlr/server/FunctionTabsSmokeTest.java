package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.io.*;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Smoke test 3 Tab Chức năng mới (<= 390 dòng):
 *  - InGameRankingManager (cmd=40), MailboxManager + MailboxDataStore (cmd=60), WelfareManager + WelfareDataStore (cmd=75/39/59/44).
 */
public final class FunctionTabsSmokeTest {
    private static int checks = 0;

    private FunctionTabsSmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("FUNCTION_TABS_SMOKE_FAIL: " + msg);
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
        SentPkt last(int cmd, int sub) {
            for (int i = sent.size() - 1; i >= 0; i--) {
                SentPkt p = sent.get(i);
                if (p.cmd == cmd && p.data.length > 0 && (p.data[0] & 0xFF) == sub) return p;
            }
            return null;
        }
        String lastToast() throws IOException {
            for (int i = sent.size() - 1; i >= 0; i--) {
                if (sent.get(i).cmd == 9) return new DataInputStream(new ByteArrayInputStream(sent.get(i).data)).readUTF();
            }
            return "";
        }
    }

    public static int verifyAll(Path root) throws Exception {
        checks = 0;
        check(FeatureFlags.ENABLE_IN_GAME_RANKINGS && FeatureFlags.ENABLE_MAILBOX && FeatureFlags.ENABLE_WELFARE,
            "3 cờ ENABLE_IN_GAME_RANKINGS, ENABLE_MAILBOX, ENABLE_WELFARE phải bật true");
        for (String f : List.of("InGameRankingManager.java", "MailboxDataStore.java", "MailboxManager.java",
                "WelfareDataStore.java", "WelfareManager.java", "FunctionTabsSmokeTest.java")) {
            long lines = Files.readAllLines(root.resolve("Server/src/tlr/server/" + f)).size();
            check(lines <= 400, f + " vượt trần 400 dòng: " + lines);
        }

        Path tmpMail = Files.createTempDirectory("tlr_mail_smoke_"), tmpWelfare = Files.createTempDirectory("tlr_welfare_smoke_"), tmpClan = Files.createTempDirectory("tlr_clan_rk_");
        Map<String, PlayerAccount> snapshotAccounts = new HashMap<>(PlayerAccount.ACCOUNTS);
        try {
            ClanDataStore.setStoreDirForTest(tmpClan, true);
            MailboxDataStore.setStorageFileForTest(tmpMail.resolve("mail_store.json")); MailboxManager.resetCooldownsForTest();
            WelfareDataStore.setStorageDirForTest(tmpWelfare); WelfareDataStore.setGiftcodeFileForTest(tmpWelfare.resolve("welfare_giftcodes.json")); WelfareDataStore.loadGiftcodes();
            verifyRankings(tmpClan); verifyMailbox(tmpMail.resolve("mail_store.json")); verifyWelfare(); verifyRateLimiter();
        } finally {
            PlayerAccount.ACCOUNTS.clear(); PlayerAccount.ACCOUNTS.putAll(snapshotAccounts);
            MailboxDataStore.setStorageFileForTest(null); MailboxManager.resetCooldownsForTest();
            WelfareDataStore.setStorageDirForTest(null); WelfareDataStore.setGiftcodeFileForTest(null);
            ClanDataStore.setStoreDirForTest(null, false); InGameRankingManager.invalidateCacheForTest();
            deleteDirRecursive(tmpMail); deleteDirRecursive(tmpWelfare); deleteDirRecursive(tmpClan);
            ClanDataStore.loadAll();
        }
        return checks;
    }

    private static PlayerAccount mkPlayer(int pid, String name, byte cls, int level, long exp, long gold) {
        PlayerAccount p = new PlayerAccount();
        p.username = "__ft_smoke_" + pid;
        p.initCharacter(name, cls);
        p.playerId = pid; p.classId = cls; p.level = level; p.exp = exp; p.gold = gold;
        p.recalcStats(true); p.conn = new MockConn();
        PlayerAccount.ACCOUNTS.put(p.username, p);
        return p;
    }

    private static void verifyRankings(Path tmpClan) throws Exception {
        InGameRankingManager.invalidateCacheForTest();
        PlayerAccount.ACCOUNTS.clear();
        PlayerAccount p1 = mkPlayer(9801, "TopHpKi", (byte) 9, 10, 50_000L, 100L); p1.maxHp = 888_888L; p1.maxMp = 777_777L; p1.bossKills = 12;
        PlayerAccount p2 = mkPlayer(9802, "TopLevel", (byte) 2, 50, 1_000L, 500L); p2.pet.exists = true; p2.pet.level = 30; p2.pet.attack = 5_000L; p2.pet.maxHp = 20_000L; p2.pet.classId = 3;
        PlayerAccount p3 = mkPlayer(9803, "TopAtk", (byte) 3, 20, 2_000L, 10_000L); p3.attack = 99_999L; p3.pet.exists = true; p3.pet.level = 30; p3.pet.attack = 12_000L; p3.pet.maxHp = 10_000L; p3.pet.classId = 4;
        PlayerAccount p4 = mkPlayer(9804, "TopGold", (byte) 5, 15, 3_000L, 125_400_000L); p4.bossKills = 3;
        PlayerAccount noChar = new PlayerAccount(); noChar.username = "__ft_nochar"; noChar.playerId = 9805; noChar.hasCharacter = false; noChar.gold = Long.MAX_VALUE; noChar.bossKills = 999;
        PlayerAccount.ACCOUNTS.put(noChar.username, noChar);

        synchronized (ClanDataStore.CLAN_LOCK) {
            ClanDataStore.ClanRecord c1 = new ClanDataStore.ClanRecord(); c1.id = 101; c1.name = "AlphaClan"; c1.level = 3; c1.contributionPoints = 500L;
            ClanDataStore.ClanRecord c2 = new ClanDataStore.ClanRecord(); c2.id = 102; c2.name = "OmegaClan"; c2.level = 5; c2.contributionPoints = 12_000L;
            ClanDataStore.CLANS_BY_ID.put(c1.id, c1); ClanDataStore.CLANS_BY_ID.put(c2.id, c2);
        }

        InGameRankingManager.sendCategories(p1);
        SentPkt cat = ((MockConn) p1.conn).last(40, 0);
        check(cat != null, "Phải gửi danh mục BXH cmd=40 sub=0");
        String[] expCats = {"", "Cấp độ", "Sức đánh", "HP", "KI", "Phú hộ", "Đệ tử", "Bang hội", "Săn Boss"};
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(cat.data))) {
            check(in.readByte() == 0 && in.readByte() == 8, "BXH phải có 8 danh mục");
            for (int c = 1; c <= 8; c++) check(in.readInt() == c && expCats[c].equals(in.readUTF()), "Danh mục " + c + " sai");
            check(in.available() == 0, "cmd=40 sub=0 còn dư byte");
        }

        for (int rankId = 1; rankId <= 8; rankId++) {
            InGameRankingManager.handlePacket(p1, pktInt(0, rankId));
            SentPkt resp = ((MockConn) p1.conn).last(40, 1); check(resp != null, "Thiếu cmd=40 sub=1 rankId=" + rankId);
            try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(resp.data))) {
                check(in.readByte() == 1 && in.readInt() == rankId, "Header rankId sai");
                int cnt = in.readInt();
                int expCnt = (rankId == InGameRankingManager.RANK_PET || rankId == InGameRankingManager.RANK_CLAN) ? 2 : 4;
                check(cnt == expCnt, "rankId=" + rankId + " sai số dòng=" + cnt);
                int firstPid = -1; String firstScore = "";
                for (int i = 0; i < cnt; i++) {
                    int r = in.readInt(), pid = in.readInt(); in.readUTF(); String score = in.readUTF(); byte cls = in.readByte();
                    check(r == i + 1 && cls >= 1 && cls <= 5, "rank/classId sai ở rankId=" + rankId);
                    if (i == 0) { firstPid = pid; firstScore = score; }
                }
                check(in.available() == 0, "cmd=40 sub=1 còn dư byte");
                if (rankId == 1) check(firstPid == 9802 && "Lv.50".equals(firstScore), "Top 1 Cấp độ sai");
                if (rankId == 2) check(firstPid == 9803 && "99.999".equals(firstScore), "Top 1 Sức đánh sai");
                if (rankId == 3) check(firstPid == 9801 && "888.888".equals(firstScore), "Top 1 HP sai");
                if (rankId == 4) check(firstPid == 9801 && "777.777".equals(firstScore), "Top 1 KI sai");
                if (rankId == 5) check(firstPid == 9804 && "125.400.000 Vàng".equals(firstScore), "Top 1 Phú hộ sai");
                if (rankId == 6) check(firstPid == 9803 && "Lv.30 · SĐ 12.000".equals(firstScore), "Top 1 Đệ tử sai");
                if (rankId == 7) check(firstPid == 102 && "Lv.5 · 12.000 EXP".equals(firstScore), "Top 1 Bang hội sai");
                if (rankId == 8) check(firstPid == 9801 && "12 Boss".equals(firstScore), "Top 1 Săn Boss sai");
            }
        }
        Path prevSaveDir = PlayerAccount.saveDir;
        try {
            PlayerAccount.saveDir = tmpClan; p1.saveImmediate();
            PlayerAccount loaded = PlayerAccount.loadFromJson(tmpClan.resolve(p1.username + ".json"));
            check(loaded != null && loaded.bossKills == 12, "bossKills phải lưu/nạp JSON đúng");
        } finally { PlayerAccount.saveDir = prevSaveDir; }
        if (GameWorld.ZONES == null) GameWorld.init();
        BossAiManager.BossRuntime fide = null;
        for (BossAiManager.BossRuntime r : BossSpawnSyncService.RUNTIMES_BY_PLAYER_ID.values()) if (r.phases.size() >= 2) { fide = r; break; }
        if (fide != null) {
            GameWorld.ZoneInstance zf = GameWorld.getZone(fide.actor.mapId, fide.actor.zoneId); int bk0 = p1.bossKills;
            Runnable mid, fin;
            synchronized (BossAiManager.BOSS_LOCK) {
                fide.currentPhaseIdx = 0; fide.state = BossRuntime.STATE_ACTIVE; mid = BossPhaseDeathManager.triggerNextPhaseEvolutionLocked(zf, fide, p1, 0, System.currentTimeMillis());
                fide.currentPhaseIdx = fide.phases.size() - 1; fide.state = BossRuntime.STATE_ACTIVE; fin = BossPhaseDeathManager.startBossDyingSequenceLocked(zf, fide, p1, 0, System.currentTimeMillis());
            }
            mid.run(); check(p1.bossKills == bk0, "Mid-phase không được cộng bossKills");
            fin.run(); check(p1.bossKills == bk0 + 1, "Final boss death phải cộng +1 bossKills");
            BossAiManager.spawnBossIntoWorld(fide, System.currentTimeMillis(), false);
        }
    }

    private static void verifyMailbox(Path storePath) throws Exception {
        PlayerAccount sender = mkPlayer(9811, "MailSender", (byte) 1, 20, 0L, 1_000_000L);
        PlayerAccount recv = mkPlayer(9812, "MailReceiver", (byte) 3, 20, 0L, 0L);

        PlayerAccount.ItemInst armor = PlayerAccount.createStandardEquipItem(1); armor.expireMs = 999_999L;
        ForgeSystem.setOptParam(armor, ForgeConfig.OPT_UPGRADE_LEVEL, 5);
        armor.socketStones.add(new PlayerAccount.ItemInst(145, 1)); armor.socketSouls.add(new PlayerAccount.ItemInst(184, 1));
        sender.bagItems[0] = armor; sender.bagItems[1] = new PlayerAccount.ItemInst(175, 5);
        PlayerAccount.ItemInst lockedItem = new PlayerAccount.ItemInst(175, 2); lockedItem.locked = true;
        sender.bagItems[2] = lockedItem; sender.bagItems[3] = new PlayerAccount.ItemInst(374, 1); // Potara khóa GD

        // Chặn đồ khóa & tự gửi & trùng slot
        MailboxManager.handlePacketAt(sender, pktSendMail("MailSender", "Tự gửi", "hi", new int[][]{{0, 1, 1}}), 10_000L);
        check(sender.bagItems[0] != null, "Tự gửi phải bị chặn");
        MailboxManager.handlePacketAt(sender, pktSendMail("MailReceiver", "Khóa", "hi", new int[][]{{2, 175, 1}}), 10_000L);
        check(sender.bagItems[2] != null && ((MockConn) sender.conn).lastToast().contains("khóa"), "Phải chặn đồ locked");
        MailboxManager.handlePacketAt(sender, pktSendMail("MailReceiver", "Potara", "hi", new int[][]{{3, 374, 1}}), 10_000L);
        check(sender.bagItems[3] != null, "Phải chặn ItemTradePolicy non-tradable");
        MailboxManager.handlePacketAt(sender, pktSendMail("MailReceiver", "Trùng slot", "hi", new int[][]{{1, 175, 1}, {1, 175, 1}}), 10_000L);
        check(sender.bagItems[1].quantity == 5, "Phải chặn trùng bagSlot");

        // Gửi hợp lệ cho người nhận offline (kèm tag [red] bị sanitize)
        recv.conn = null;
        MailboxManager.handlePacketAt(sender, pktSendMail("MailReceiver", "[red]Quà gửi bạn", "Nội dung [gold]test",
            new int[][]{{0, 1, 1}, {1, 175, 3}}), 10_000L);
        check(sender.bagItems[0] == null && sender.bagItems[1].quantity == 2 && sender.gold == 950_000L,
            "Gửi thư phải trừ đúng vật phẩm khỏi túi và 50.000 Vàng phí đính kèm");

        // Kiểm tra wire sub=1 Sent KHÔNG chứa 2 boolean read/claimed
        SentPkt sentPkt = ((MockConn) sender.conn).last(60, 1);
        check(sentPkt != null, "Phải gửi cmd=60 sub=1 Sent");
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(sentPkt.data))) {
            check(in.readByte() == 1 && in.readByte() == 1, "Sent phải có 1 thư");
            in.readInt(); in.readUTF(); in.readUTF();
            String t = in.readUTF(); String c = in.readUTF(); in.readLong();
            check(!t.contains("[") && !c.contains("["), "Phải sanitize tag màu TextraLabel");
            int ic = in.readByte() & 0xFF; check(ic == 2, "Thư phải có 2 vật phẩm");
            for (int i = 0; i < ic; i++) skipWireItem(in);
            check(in.available() == 0, "cmd=60 sub=1 Sent lệch wire byte");
        }

        // Reload từ JSON -> kiểm tra giữ đủ options/stones/souls/expireMs
        MailboxDataStore.load();
        recv.conn = new MockConn();
        MailboxManager.sendInbox(recv);
        SentPkt inboxPkt = ((MockConn) recv.conn).last(60, 0);
        int mailId1;
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(inboxPkt.data))) {
            check(in.readByte() == 0 && in.readByte() == 1, "Inbox phải còn nguyên 1 thư sau reload");
            mailId1 = in.readInt(); in.readUTF(); in.readUTF(); in.readUTF(); in.readUTF(); in.readLong();
            check(!in.readBoolean() && !in.readBoolean(), "Inbox ban đầu read=false, claimed=false");
            int ic = in.readByte() & 0xFF; check(ic == 2, "Inbox thư phải giữ đủ 2 vật phẩm");
            for (int i = 0; i < ic; i++) skipWireItem(in);
            check(in.available() == 0, "cmd=60 sub=0 Inbox lệch wire byte");
        }

        // Chặn xóa thư còn quà
        MailboxManager.handlePacketAt(recv, pktDeleteMail(0, new int[]{mailId1}), 16_000L);
        check(MailboxDataStore.getInbox(recv.playerId).size() == 1, "Phải chặn xóa thư còn vật phẩm chưa nhận");

        // Đánh dấu đã đọc + nhận đơn
        MailboxManager.handlePacketAt(recv, pktInt(0, mailId1), 16_000L);
        check(MailboxDataStore.getInbox(recv.playerId).get(0).read, "sub=0 phải đánh dấu đã đọc");
        MailboxManager.handlePacketAt(recv, pktInt(3, mailId1), 16_000L);
        check(recv.bagItems[0] != null && recv.bagItems[0].templateId == 1 && recv.bagItems[0].expireMs == 999_999L
            && recv.bagItems[0].socketStones.size() == 1 && recv.bagItems[0].socketSouls.size() == 1
            && ForgeSystem.getUpgradeLevel(recv.bagItems[0]) == 5,
            "Nhận thư phải giữ nguyên option, cường hóa, đá, linh hồn và expireMs");
        check(recv.bagItems[1] != null && recv.bagItems[1].templateId == 175 && recv.bagItems[1].quantity == 3, "Nhận #175 sai");

        // Xóa sạch sau khi đã nhận
        MailboxManager.handlePacketAt(recv, pktDeleteMail(0, new int[]{mailId1}), 16_500L);
        check(MailboxDataStore.getInbox(recv.playerId).isEmpty(), "Phải xóa được thư sau khi đã nhận quà");

        // Test Nhận tất cả (sub=5) dừng sạch khi đầy 40/40 túi
        for (int i = 0; i < 39; i++) recv.bagItems[i] = new PlayerAccount.ItemInst(1, 1);
        recv.bagItems[39] = null; // Còn đúng 1 ô trống
        MailboxManager.sendSystemMail(recv.playerId, "Quà 1", "A", List.of(new PlayerAccount.ItemInst(2, 1)));
        MailboxManager.sendSystemMail(recv.playerId, "Quà 2", "B", List.of(new PlayerAccount.ItemInst(3, 1)));
        MailboxManager.handlePacketAt(recv, pktByteOnly(5), 17_000L);
        int claimedCnt = 0;
        for (MailboxDataStore.MailRecord r : MailboxDataStore.getInbox(recv.playerId)) if (r.claimed) claimedCnt++;
        check(claimedCnt == 1 && MailboxDataStore.getInbox(recv.playerId).size() == 2,
            "Nhận tất cả phải nhận đúng 1 thư vừa chỗ trống và dừng sạch ở thư đầy túi");
        AsyncStoreIoExecutor.flushAllSync(3000L); check(Files.exists(storePath), "Phải ghi mail_store.json");

        // Test trần signed byte 127 đính kèm trong sendSystemMail & writeMailEntry
        PlayerAccount bulk = mkPlayer(9813, "MailBulk127", (byte) 1, 20, 0L, 0L);
        List<PlayerAccount.ItemInst> overItems = new ArrayList<>();
        for (int i = 0; i < 130; i++) overItems.add(new PlayerAccount.ItemInst(2, 1));
        check(MailboxManager.sendSystemMail(bulk.playerId, "Bulk127", "Cap", overItems), "Gửi thư 130 món phải thành công ở mức trần 127");
        check(MailboxDataStore.getInbox(bulk.playerId).get(0).items.size() == 127, "Thư hệ thống phải giới hạn tối đa 127 vật phẩm");
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(((MockConn) bulk.conn).last(60, 0).data))) {
            in.readByte(); in.readByte(); in.readInt(); in.readUTF(); in.readUTF(); in.readUTF(); in.readUTF(); in.readLong();
            in.readBoolean(); in.readBoolean();
            check(in.readByte() == 127, "Wire itemCount phải <= 127 (không tràn signed byte)");
        }
    }

    private static void verifyWelfare() throws Exception {
        for (WelfareManager.TierDef t : WelfareManager.ONLINE_TIERS) checkTierItemsExist(t.rawRewards);
        for (WelfareManager.TierDef t : WelfareManager.RECHARGE_TIERS) checkTierItemsExist(t.rawRewards);
        for (WelfareManager.TierDef t : WelfareManager.ATTENDANCE_TIERS) checkTierItemsExist(t.rawRewards);
        for (WelfareDataStore.GiftcodeDef d : WelfareDataStore.GIFTCODES.values()) {
            for (WelfareDataStore.GiftRewardSpec rw : d.rewards) check(DataMain.ITEMS.containsKey(rw.templateId), "Giftcode thiếu item #" + rw.templateId);
        }

        PlayerAccount p = mkPlayer(9821, "WelfareHero", (byte) 4, 30, 0L, 0L);
        long day1 = 1_767_225_600_000L; // 2026-01-01 VN
        long oneDay = 86_400_000L;

        WelfareManager.onPlayerOnlineAt(p, day1);
        checkWelfareTierWire(((MockConn) p.conn).last(75, 0), 6, "cmd=75");
        checkWelfareTierWire(((MockConn) p.conn).last(39, 0), 5, "cmd=39");
        checkWelfareTierWire(((MockConn) p.conn).last(59, 0), 7, "cmd=59");
        SentPkt gcPkt = ((MockConn) p.conn).last(44, 0);
        check(gcPkt != null, "Phải gửi cmd=44 sub=0 khi online");
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(gcPkt.data))) {
            check(in.readByte() == 0 && in.readInt() == 3, "Phải có 3 giftcode công khai");
            for (int i = 0; i < 3; i++) { in.readUTF(); check(!in.readBoolean(), "Giftcode mới chưa đổi"); }
            check(in.available() == 0, "cmd=44 sub=0 lệch byte");
        }
        // Online ngày: chưa đủ 15p bị chặn; đủ 15p nhận được; qua ngày mới reset
        WelfareManager.handleOnlinePacketAt(p, pktInt(1, 1), day1 + 10_000L);
        check(WelfareDataStore.getOrLoadState(p.playerId, day1 + 10_000L).claimedOnlineIds.isEmpty(), "Chưa đủ 15p không được nhận");
        WelfareManager.handleOnlinePacketAt(p, pktInt(1, 1), day1 + 910_000L);
        check(WelfareDataStore.getOrLoadState(p.playerId, day1 + 910_000L).claimedOnlineIds.contains(1), "Đủ 15p phải nhận được mốc 1");
        WelfareDataStore.ensureDayReset(WelfareDataStore.getOrLoadState(p.playerId, day1 + oneDay), day1 + oneDay);
        check(WelfareDataStore.getOrLoadState(p.playerId, day1 + oneDay).onlineSecondsToday == 0L, "Qua ngày mới phải reset giây online");

        // Mốc nạp: <50k chặn, nạp 50k nhận được mốc 1
        WelfareManager.handleRechargePacketAt(p, pktInt(1, 1), day1);
        check(!WelfareDataStore.getOrLoadState(p.playerId, day1).claimedRechargeIds.contains(1), "Chưa nạp 50k không được nhận");
        WelfareManager.addRechargeVndAt(p, 50_000L, day1);
        WelfareManager.handleRechargePacketAt(p, pktInt(1, 1), day1);
        check(WelfareDataStore.getOrLoadState(p.playerId, day1).claimedRechargeIds.contains(1), "Đủ 50k phải nhận được mốc nạp 1");

        // Điểm danh 7 ngày: 1 ngày/lần + chặn nhảy cóc + xoay vòng sau ngày 7
        for (int d = 1; d <= 7; d++) {
            long t = day1 + (d - 1) * oneDay + 60_000L;
            if (d == 1) WelfareManager.handleAttendancePacketAt(p, pktInt(0, 2), t); // nhảy cóc -> chặn
            WelfareManager.handleAttendancePacketAt(p, pktInt(0, d), t);
            WelfareManager.handleAttendancePacketAt(p, pktInt(0, d + 1), t + 1000L); // cùng ngày -> chặn
            check(WelfareDataStore.getOrLoadState(p.playerId, t).attendanceCycleDay == d, "Điểm danh ngày " + d + " sai");
        }
        long day8 = day1 + 7 * oneDay + 60_000L;
        check(WelfareManager.buildAttendanceViews(p.playerId, day8).get(0).status == 1, "Qua ngày 8 phải xoay vòng về Ngày 1 nhận được");

        // Giftcode: đổi 1 lần OK, chặn lần 2, đầy túi fallback Hòm Thư
        long goldBefore = p.gold;
        WelfareManager.handleGiftcodePacketAt(p, pktGiftcode("tanthu"), day8);
        check(p.gold == goldBefore + 500_000L, "Đổi TANTHU phải cộng 500k Vàng");
        WelfareManager.handleGiftcodePacketAt(p, pktGiftcode("TANTHU"), day8);
        check(p.gold == goldBefore + 500_000L, "Phải chặn đổi lại Giftcode lần 2");

        for (int i = 0; i < p.bagItems.length; i++) p.bagItems[i] = new PlayerAccount.ItemInst(1, 1);
        int mailBefore = MailboxDataStore.getInbox(p.playerId).size();
        WelfareManager.handleGiftcodePacketAt(p, pktGiftcode("CHIENBINHRONG"), day8);
        check(MailboxDataStore.getInbox(p.playerId).size() == mailBefore + 1, "Đầy hành trang đổi Giftcode phải fallback gửi Hòm Thư");

        // Test giao ngày 00:00 VN: không cộng tràn thời gian ngày cũ sang ngày mới
        PlayerAccount pCross = mkPlayer(9822, "WelfareCross", (byte) 2, 30, 0L, 0L);
        long tBeforeMid = java.time.Instant.parse("2026-01-10T16:55:00Z").toEpochMilli();
        long tAfterMid = tBeforeMid + 600_000L;
        WelfareManager.onPlayerOnlineAt(pCross, tBeforeMid);
        WelfareManager.handleOnlinePacketAt(pCross, pktByteOnly(0), tAfterMid);
        WelfareDataStore.PlayerWelfareState stCross = WelfareDataStore.getOrLoadState(pCross.playerId, tAfterMid);
        check(stCross.onlineSecondsToday == 0L && stCross.lastOnlineTickMs == tAfterMid, "Qua 00:00 VN không được cộng tràn giây ngày cũ");
        WelfareManager.handleOnlinePacketAt(pCross, pktByteOnly(0), tAfterMid + 45_000L);
        check(stCross.onlineSecondsToday == 45L, "Sau khi qua ngày mới 45s phải tích lũy đúng 45s");

        // Test đồng nhất locked=true cho vật phẩm khác #170/#174 trên cả túi lẫn fallback Hòm thư
        WelfareDataStore.GiftcodeDef trap = new WelfareDataStore.GiftcodeDef("LOCKTRAP");
        trap.rewards.add(new WelfareDataStore.GiftRewardSpec(317, 1, false));
        synchronized (WelfareDataStore.WELFARE_LOCK) { WelfareDataStore.GIFTCODES.put(trap.code, trap); }
        WelfareManager.handleGiftcodePacketAt(pCross, pktGiftcode("LOCKTRAP"), tAfterMid);
        check(pCross.bagItems[0] != null && pCross.bagItems[0].templateId == 317 && pCross.bagItems[0].locked, "Giftcode vào túi phải khóa GD");
        WelfareManager.handleGiftcodePacketAt(p, pktGiftcode("LOCKTRAP"), day8);
        List<MailboxDataStore.MailRecord> pInbox = MailboxDataStore.getInbox(p.playerId);
        check(pInbox.get(0).items.get(0).templateId == 317 && pInbox.get(0).items.get(0).locked, "Giftcode fallback Hòm thư phải khóa GD");
    }

    private static void verifyRateLimiter() {
        check(ServerRateLimiter.cooldownMsFor((byte) 40, (byte) 0) == 0L && ServerRateLimiter.cooldownMsFor((byte) 60, (byte) 0) == 0L
            && ServerRateLimiter.cooldownMsFor((byte) 75, (byte) 0) == 0L && ServerRateLimiter.cooldownMsFor((byte) 39, (byte) 0) == 0L
            && ServerRateLimiter.cooldownMsFor((byte) 44, (byte) 0) == 0L, "Gói đọc sub=0 phải miễn cooldown");
        check(ServerRateLimiter.cooldownMsFor((byte) 60, (byte) 1) == 300L && ServerRateLimiter.cooldownMsFor((byte) 75, (byte) 1) == 300L
            && ServerRateLimiter.cooldownMsFor((byte) 39, (byte) 1) == 300L && ServerRateLimiter.cooldownMsFor((byte) 59, (byte) 0) == 300L
            && ServerRateLimiter.cooldownMsFor((byte) 44, (byte) 1) == 500L, "Cooldown thao tác phúc lợi/thư sai");
    }

    private static void checkTierItemsExist(int[][] raw) { for (int[] r : raw) check(DataMain.ITEMS.containsKey(r[0]), "Reward item thiếu #" + r[0]); }
    private static void checkWelfareTierWire(SentPkt pkt, int expectedTiers, String tag) throws IOException {
        check(pkt != null, "Thiếu gói " + tag);
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(pkt.data))) {
            check(in.readByte() == 0 && in.readByte() == expectedTiers, tag + " sai số mốc");
            for (int i = 0; i < expectedTiers; i++) {
                in.readInt(); in.readUTF(); int ic = in.readByte() & 0xFF;
                for (int j = 0; j < ic; j++) skipWireItem(in);
                int stt = in.readByte(); check(stt >= 0 && stt <= 2, tag + " status sai");
            }
            check(in.available() == 0, tag + " còn dư byte");
        }
    }
    private static DataInputStream pktInt(int sub, int val) throws IOException { ByteArrayOutputStream b = new ByteArrayOutputStream(8); DataOutputStream o = new DataOutputStream(b); o.writeByte(sub); o.writeInt(val); o.flush(); return new DataInputStream(new ByteArrayInputStream(b.toByteArray())); }
    private static DataInputStream pktByteOnly(int sub) { return new DataInputStream(new ByteArrayInputStream(new byte[]{(byte) sub})); }
    private static DataInputStream pktGiftcode(String code) throws IOException { ByteArrayOutputStream b = new ByteArrayOutputStream(32); DataOutputStream o = new DataOutputStream(b); o.writeByte(1); o.writeUTF(code); o.flush(); return new DataInputStream(new ByteArrayInputStream(b.toByteArray())); }
    private static DataInputStream pktSendMail(String to, String title, String content, int[][] items) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream(128); DataOutputStream o = new DataOutputStream(b);
        o.writeByte(1); o.writeUTF(to); o.writeUTF(title); o.writeUTF(content); o.writeByte(items.length);
        for (int[] it : items) { o.writeInt(it[0]); o.writeInt(it[1]); o.writeInt(it[2]); }
        o.flush(); return new DataInputStream(new ByteArrayInputStream(b.toByteArray()));
    }
    private static DataInputStream pktDeleteMail(int boxType, int[] ids) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream(32); DataOutputStream o = new DataOutputStream(b);
        o.writeByte(4); o.writeByte(boxType); o.writeByte(ids.length); for (int id : ids) o.writeInt(id);
        o.flush(); return new DataInputStream(new ByteArrayInputStream(b.toByteArray()));
    }
    private static void skipWireItem(DataInputStream in) throws IOException {
        if (in.readInt() == -1) return; in.readInt(); in.readLong(); in.readBoolean();
        int opts = in.readByte() & 0xFF; for (int i = 0; i < opts; i++) { in.readInt(); in.readInt(); in.readBoolean(); }
        int stones = in.readByte() & 0xFF; for (int i = 0; i < stones; i++) skipWireItem(in);
        int souls = in.readByte() & 0xFF; for (int i = 0; i < souls; i++) skipWireItem(in);
        in.readByte(); in.readByte(); in.readByte();
    }
    private static void deleteDirRecursive(Path dir) throws IOException { if (dir != null && Files.exists(dir)) try (var s = Files.walk(dir)) { s.sorted(Comparator.reverseOrder()).forEach(p -> { try { Files.deleteIfExists(p); } catch (IOException ignored) {} }); } }
}
