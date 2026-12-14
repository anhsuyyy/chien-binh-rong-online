package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.io.*;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Smoke test 4 phân hệ Đợt B (<= 390 dòng):
 *  1) Thách đấu PvP 1v1 (cmd=7) & chặn người ngoài / đổi cờ PK (cmd=79 sub=3).
 *  2) Đại Hội Võ Thuật 7 Vòng (#26 tại #35), thưởng ngày 1 lần/vòng, #239 fallback Hòm thư & arena_daily.json.
 *  3) Tổ Đội (cmd=10 & cmd=5 sub=3 -> sub=6) khớp byte ady.av, leader index 0 & classId 1..5.
 */
public final class PvpArenaPartySmokeTest {
    private static int checks = 0;

    private PvpArenaPartySmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("PVP_ARENA_PARTY_FAIL: " + msg);
        checks++;
    }

    private static final class SentPkt { final int cmd; final byte[] data; SentPkt(int cmd, byte[] data) { this.cmd = cmd; this.data = data; } }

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

    private static PlayerAccount mkPlayer(GameWorld.ZoneInstance z, int pid, String name, int cls, float x) {
        PlayerAccount p = new PlayerAccount();
        p.username = "__pvp_arena_party_" + pid + "__";
        p.initCharacter(name, cls);
        p.playerId = pid; p.mapId = z.mapId; p.zoneId = z.zoneId; p.x = x; p.y = 300f;
        p.level = 50; p.recalcStats(true);
        p.conn = new MockConn();
        z.players.add(p);
        return p;
    }

    private static DataInputStream pktSub(int sub) { return new DataInputStream(new ByteArrayInputStream(new byte[]{(byte) sub})); }

    private static DataInputStream pktSubInt(int sub, int val) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream(8); DataOutputStream o = new DataOutputStream(b);
        o.writeByte(sub); o.writeInt(val); o.flush(); return new DataInputStream(new ByteArrayInputStream(b.toByteArray()));
    }

    private static DataInputStream pktSubByte(int sub, byte val) { return new DataInputStream(new ByteArrayInputStream(new byte[]{(byte) sub, val})); }

    private static DataInputStream pktUtf(String text) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream(64); DataOutputStream o = new DataOutputStream(b);
        o.writeUTF(text); o.flush(); return new DataInputStream(new ByteArrayInputStream(b.toByteArray()));
    }

    public static int verifyAll(Path root) throws Exception {
        checks = 0;
        Path tmpDir = Files.createTempDirectory("tlr_waveb_smoke_");
        Path arenaFile = tmpDir.resolve("arena_daily.json");
        Path mailFile = tmpDir.resolve("mail_store.json");
        Path blackStarFile = tmpDir.resolve("bs_rewards.json");
        GameWorld.ZoneInstance z8 = GameWorld.getZone(8, (byte) 0);
        GameWorld.ZoneInstance z35 = GameWorld.getZone(35, (byte) 0);
        try {
            PlayerPvpDuelManager.resetForTest();
            MartialArtsArenaManager.resetAllForTest(); MartialArtsArenaManager.setStorageFileForTest(arenaFile);
            PartyTeamManager.resetAllForTest(); MailboxDataStore.setStorageFileForTest(mailFile);
            check(FeatureFlags.ENABLE_PVP_DUEL && FeatureFlags.ENABLE_MARTIAL_ARTS_ARENA && FeatureFlags.ENABLE_PARTY_TEAM, "3 công tắc Đợt B phải được bật");
            check(ServerRateLimiter.cooldownMsFor((byte) 7, (byte) 0) == 300L && ServerRateLimiter.cooldownMsFor((byte) 10, (byte) 1) == 0L
                && ServerRateLimiter.cooldownMsFor((byte) 10, (byte) 2) == 0L && ServerRateLimiter.cooldownMsFor((byte) 10, (byte) 0) == 200L,
                "RateLimiter cmd=7 (300ms) & cmd=10 (0ms đọc / 200ms ghi) phải khớp");
            verifyPvpDuelAndPk(z8, blackStarFile);
            verifyArena7Rounds(z35, arenaFile);
            verifyPartyTeamAndWire(z8);
        } finally {
            z8.players.removeIf(p -> p.username != null && p.username.startsWith("__pvp_arena_party_"));
            z35.players.removeIf(p -> p.username != null && p.username.startsWith("__pvp_arena_party_"));
            PlayerPvpDuelManager.resetForTest(); MartialArtsArenaManager.resetAllForTest(); MartialArtsArenaManager.setStorageFileForTest(null);
            BlackStarEventManager.setStorageFileForTest(null); PartyTeamManager.resetAllForTest(); MailboxDataStore.setStorageFileForTest(null);
            try (var s = Files.walk(tmpDir)) { s.sorted(Comparator.reverseOrder()).forEach(f -> { try { Files.deleteIfExists(f); } catch (Exception ignored) {} }); }
        }
        return checks;
    }

    private static void verifyPvpDuelAndPk(GameWorld.ZoneInstance z, Path blackStarFile) throws Exception {
        PlayerAccount a = mkPlayer(z, 7101, "DauSiA", 1, 200f);
        PlayerAccount b = mkPlayer(z, 7102, "DauSiB", 2, 1000f);
        PlayerAccount out3 = mkPlayer(z, 7103, "PhaDam", 3, 250f);
        out3.pkType = 3;
        a.clanId = 999; b.clanId = 999; // Cố tình đặt cùng Bang để chứng minh PvP 1v1 vượt cùng Bang

        long t0 = 5_000_000L;
        PlayerPvpDuelManager.handleCmd7At(a, pktSubInt(0, b.playerId), t0);
        check(((MockConn) b.conn).last(7, 0) == null, "Khoảng cách > 600px phải bị chặn mời PvP 1v1");

        b.x = 450f;
        PlayerPvpDuelManager.handleCmd7At(a, pktSubInt(0, b.playerId), t0 + 1000L);
        SentPkt invPkt = ((MockConn) b.conn).last(7, 0);
        check(invPkt != null, "Trong 600px phải gửi cmd=7 sub=0 cho đối phương");
        try (DataInputStream dis = new DataInputStream(new ByteArrayInputStream(invPkt.data))) {
            check(dis.readByte() == 0 && dis.readInt() == a.playerId && dis.readUTF().contains("thách đấu"),
                "Wire cmd=7 sub=0 phải khớp ady.cm");
        }

        // Cooldown 5s + hết hạn 15s
        ((MockConn) b.conn).clear();
        PlayerPvpDuelManager.handleCmd7At(a, pktSubInt(0, b.playerId), t0 + 2000L);
        check(((MockConn) b.conn).last(7, 0) == null, "Mời liên tục < 5s phải bị chặn cooldown");
        PlayerPvpDuelManager.handleCmd7At(b, pktSubInt(1, a.playerId), t0 + 20_000L);
        check(!PlayerPvpDuelManager.areDuelOpponents(a.playerId, b.playerId), "Lời mời > 15s phải hết hạn");

        // Mời lại & chấp nhận
        PlayerPvpDuelManager.handleCmd7At(a, pktSubInt(0, b.playerId), t0 + 25_000L);
        PlayerPvpDuelManager.handleCmd7At(b, pktSubInt(1, a.playerId), t0 + 26_000L);
        check(PlayerPvpDuelManager.areDuelOpponents(a.playerId, b.playerId) && a.pkType == 1 && b.pkType == 1,
            "Chấp nhận PvP 1v1 phải lập DuelMatch và bật pkType=1 cho cả 2");
        check(CombatDamageEngine.canPvp(a, b, t0 + 26_100L), "PvP 1v1 phải đánh được nhau bất kể cùng Bang/cờ 0");
        check(!CombatDamageEngine.canPvp(out3, a, t0 + 26_100L) && !CombatDamageEngine.canPvp(a, out3, t0 + 26_100L),
            "Phải chặn người ngoài (dù Cờ Đen) đánh trộm người đang PvP 1v1");

        // Chặn đổi cờ PK trong lúc PvP 1v1
        TlrServerMain.handlePkTypeChange(a, z, (byte) 0);
        check(a.pkType == 1, "Đang PvP 1v1 phải chặn đổi cờ PK (cmd=79 sub=3)");

        try (DataInputStream dis = new DataInputStream(new ByteArrayInputStream(((MockConn) a.conn).last(7, 1).data))) {
            check(dis.readByte() == 1 && dis.readInt() == b.playerId, "Bắt đầu PvP phải gửi cmd=7 sub=1 (opponentId)");
        }

        // Gây sát thương rồi kết thúc khi B gục
        b.hp = 0L;
        GameWorld.clearMonkeyAndMobMeOnDeath(z, b);
        check(!PlayerPvpDuelManager.isInActiveDuel(a.playerId) && a.pkType == 0 && b.pkType == 0,
            "1 bên gục phải kết thúc trận & trả pkType=0");
        try (DataInputStream dis = new DataInputStream(new ByteArrayInputStream(((MockConn) a.conn).last(7, 1).data))) {
            check(dis.readByte() == 1 && dis.readInt() == 0, "Kết thúc PvP phải gửi cmd=7 sub=1 (0)");
        }
        b.hp = b.maxHp;
        check(!CombatDamageEngine.canPvp(a, b, t0 + 27_000L), "Sau khi kết thúc PvP cùng Bang không thể đánh tiếp");

        // Kiểm tra PK flag hợp lệ vs spoof pkType=1 & ngoài phạm vi
        TlrServerMain.handlePkTypeChange(a, z, (byte) 2); check(a.pkType == 2, "Khi rảnh phải đổi được cờ PK=2");
        ((MockConn) a.conn).clear();
        TlrServerMain.handlePkTypeChange(a, z, (byte) 1);
        SentPkt pkEcho = ((MockConn) a.conn).last(79, 3);
        check(a.pkType == 2 && pkEcho != null, "Spoof pkType=1 phải bị từ chối và giữ nguyên pkType=2");
        try (DataInputStream dis = new DataInputStream(new ByteArrayInputStream(pkEcho.data))) {
            check(dis.readByte() == 3 && dis.readInt() == a.playerId && dis.readByte() == 2, "Spoof pkType=1 phải phản hồi lại trạng thái cũ");
        }
        TlrServerMain.handlePkTypeChange(a, z, (byte) 5); check(a.pkType == 2, "Cờ PK ngoài [0..3] phải bị từ chối");
        TlrServerMain.handlePkTypeChange(a, z, (byte) 0);

        // Kiểm tra chặn nhặt Ngọc Rồng Sao Đen khi đang PvP 1v1 + timeout 5 phút
        PlayerPvpDuelManager.handleCmd7At(a, pktSubInt(0, b.playerId), t0 + 40_000L);
        PlayerPvpDuelManager.handleCmd7At(b, pktSubInt(1, a.playerId), t0 + 41_000L);
        check(PlayerPvpDuelManager.areDuelOpponents(a.playerId, b.playerId), "Phải vào lại được trận PvP mới");
        BlackStarEventManager.setStorageFileForTest(blackStarFile);
        BlackStarEventManager.startEventForTest(t0 + 41_500L);
        GameWorld.ZoneInstance z111 = GameWorld.getZone(111, (byte) 0);
        int bsDrop1 = BlackStarEventManager.getGroundDropIdForStarTest(1);
        GameWorld.GroundDrop bsD1 = z111.drops.get(bsDrop1);
        ((MockConn) a.conn).clear();
        check(BlackStarEventManager.tryPickupEventBall(a, z111, bsD1, t0 + 41_600L)
            && z111.drops.containsKey(bsDrop1) && !BlackStarEventManager.isPlayerHoldingBall(a.playerId)
            && ((MockConn) a.conn).lastToast().contains("PvP 1v1"),
            "Đang PvP 1v1 phải bị chặn nhặt Ngọc Rồng Sao Đen & giữ drop trên đất");
        BlackStarEventManager.setStorageFileForTest(null);
        PlayerPvpDuelManager.tick(t0 + 41_000L + PlayerPvpDuelManager.MATCH_DURATION_MS + 1L);
        check(!PlayerPvpDuelManager.isInActiveDuel(a.playerId) && a.pkType == 0, "Quá 5 phút phải tự xử hòa & reset pkType");

        a.clanId = 0; b.clanId = 0;
        z.players.remove(a); z.players.remove(b); z.players.remove(out3);
    }

    private static void verifyArena7Rounds(GameWorld.ZoneInstance z35, Path arenaFile) throws Exception {
        PlayerAccount hero = mkPlayer(z35, 7104, "VoSiHero", 1, 1270f);
        PlayerAccount guest = mkPlayer(z35, 7105, "KhachXem", 3, 1290f);
        hero.gold = 0L; hero.gem = 0L;

        // 1. Giữ nguyên lời thoại/chức năng Trọng tài #26 & thêm nút Đại hội võ thuật
        hero.mainQuestId = 43;
        NpcDialogueManager.handleNpcTalk(hero, 26);
        List<String> opts = Arrays.asList(hero.lastNpcMenuOpts);
        check(opts.contains("Vào Võ đài Xên Bọ Hung") && opts.contains("Đại hội võ thuật"),
            "Trọng tài #26 phải giữ nút Vào Võ đài Xên Bọ Hung & thêm Đại hội võ thuật");
        NpcDialogueManager.handleNpcMenuSelect(hero, opts.indexOf("Đại hội võ thuật"));
        check(Arrays.asList(hero.lastNpcMenuOpts).contains("Thi đấu Vòng 1"), "Menu Đại hội phải mở Thi đấu Vòng 1");

        // 2. Vòng 1: Boss 19 skills, safeSensor=false, ssj=0, khóa chủ & timeout 3p + rời khu hủy sạch
        BossAiManager.BossRuntime rt1 = MartialArtsArenaManager.startArenaMatch(hero, 1);
        check(rt1 != null && rt1.isArenaBoss && rt1.isPrivateDuel() && rt1.actor.ssjLevel == 0
            && !rt1.actor.isFlying && !rt1.roamFlyMode && rt1.skillsAttack.size() == BossSkillTierConfig.TIER1_BASIC.length,
            "Boss Võ đài Vòng 1 phải là 1v1 khóa chủ, ssj=0, mặt đất & dùng bộ chiêu Bậc 1");
        check(!PrivateDuelBossManager.canPlayerDamageBoss(rt1, guest, true)
            && MartialArtsArenaManager.startArenaMatch(guest, 1) == null,
            "Phải chặn người thứ 2 vào phá hoặc mở trùng trận trong cùng khu");
        TlrServerMain.handlePkTypeChange(hero, z35, (byte) 3);
        check(hero.pkType == 0, "Đang đấu Võ đài phải chặn đổi cờ PK");

        // Timeout 3 phút xử thua, được đấu lại
        synchronized (BossAiManager.BOSS_LOCK) {
            check(MartialArtsArenaManager.pickArenaTargetLocked(z35, rt1, rt1.duelExpireAtMs + 1L) == null,
                "Quá 3 phút phải xử thua & despawn Boss Võ đài");
        }
        check(!MartialArtsArenaManager.isPlayerInArena(hero.playerId) && MartialArtsArenaManager.getTodayClearedRound(hero.playerId) == 0,
            "Thua không được tính qua vòng và không giữ trạng thái kẹt");

        // Rời khu hủy sạch Boss + Chết trong clearMonkeyAndMobMeOnDeath (chặn hồi sinh 1 Ngọc <100ms)
        BossAiManager.BossRuntime rtLeave = MartialArtsArenaManager.startArenaMatch(hero, 1);
        check(rtLeave != null, "Thua xong phải đăng ký đấu lại Vòng 1 được ngay");
        MapTransferManager.removeFromCurrentZone(hero, (byte) 0);
        check(!MartialArtsArenaManager.isPlayerInArena(hero.playerId) && !BossSpawnSyncService.RUNTIMES_BY_PLAYER_ID.containsKey(rtLeave.actor.playerId),
            "Rời khu phải hủy sạch Boss Võ đài");
        hero.mapId = 35; hero.zoneId = 0; z35.players.add(hero);
        BossAiManager.BossRuntime rtDeath = MartialArtsArenaManager.startArenaMatch(hero, 1);
        check(rtDeath != null, "Phải mở lại Vòng 1 để kiểm tra chết & hồi sinh <100ms");
        hero.hp = 0L; GameWorld.clearMonkeyAndMobMeOnDeath(z35, hero); hero.hp = hero.maxHp;
        check(!MartialArtsArenaManager.isPlayerInArena(hero.playerId) && !BossSpawnSyncService.RUNTIMES_BY_PLAYER_ID.containsKey(rtDeath.actor.playerId)
            && !z35.mobs.contains(rtDeath.mob), "Chết khi đang đấu Võ đài phải kết thúc trận ngay trong clearMonkeyAndMobMeOnDeath");

        // 3. Thắng Vòng 1..6 + kiểm tra Vòng 7 đầy túi fallback Hòm thư & thưởng 1 lần/ngày
        for (int r = 1; r <= 6; r++) {
            MartialArtsArenaManager.onArenaBossKilled(z35, hero, hero.playerId, r);
        }
        check(hero.gold == 31_000_000L && hero.gem == 120L && MartialArtsArenaManager.getTodayClearedRound(hero.playerId) == 6,
            "Tổng thưởng Vòng 1..6 phải là 31M Vàng + 120 Ngọc");

        for (int i = 0; i < hero.bagItems.length; i++) hero.bagItems[i] = new PlayerAccount.ItemInst(193, 1); // Làm đầy 40/40 ô
        BossAiManager.BossRuntime rt7 = MartialArtsArenaManager.startArenaMatch(hero, 7);
        check(rt7 != null && rt7.arenaRound == 7 && rt7.skillsAttack.size() == 19, "Phải mở được Vòng 7 Jacky Chun với đủ 19 Boss skills");
        Runnable post7;
        synchronized (BossAiManager.BOSS_LOCK) {
            rt7.finalKiller = hero;
            rt7.state = BossRuntime.STATE_DYING;
            post7 = BossPhaseDeathManager.finalizeBossDeathAndDespawnLocked(z35, rt7, System.currentTimeMillis());
        }
        check(post7 != null, "finalizeBossDeathAndDespawnLocked cho Arena Boss phải trả về callback thưởng");
        post7.run();
        check(hero.gold == 51_000_000L && hero.gem == 180L, "Vòng 7 phải cộng thêm 20M Vàng & 60 Ngọc (tổng 51M / 180N)");
        List<MailboxDataStore.MailRecord> inbox = MailboxDataStore.getInbox(hero.playerId);
        check(inbox.size() == 1 && inbox.get(0).items.size() == 1 && inbox.get(0).items.get(0).templateId == 239
            && inbox.get(0).items.get(0).locked,
            "Vòng 7 đầy túi phải gửi #239 Đá bảo vệ (locked=true) vào Hòm thư");

        // Đánh lại Vòng 7 trong cùng ngày không thưởng lần 2
        MartialArtsArenaManager.onArenaBossKilled(z35, hero, hero.playerId, 7);
        check(hero.gold == 51_000_000L && hero.gem == 180L && MailboxDataStore.getInbox(hero.playerId).size() == 1,
            "Mỗi vòng chỉ được nhận thưởng 1 lần/ngày");

        // Nạp lại từ đĩa atomic & kiểm tra /arenareset
        MartialArtsArenaManager.resetAllForTest();
        MartialArtsArenaManager.setStorageFileForTest(arenaFile);
        MartialArtsArenaManager.load();
        check(MartialArtsArenaManager.getTodayClearedRound(hero.playerId) == 7, "Phải lưu & đọc lại arena_daily.json chính xác");
        check(AdminChatCommandManager.handleChatCommand(hero, "/arenareset")
            && MartialArtsArenaManager.getTodayClearedRound(hero.playerId) == 0,
            "Lệnh /arenareset phải đặt lại tiến độ Võ đài ngày hôm nay");

        z35.players.remove(hero); z35.players.remove(guest);
    }

    private static void verifyPartyTeamAndWire(GameWorld.ZoneInstance z) throws Exception {
        PlayerAccount[] ps = new PlayerAccount[6];
        for (int i = 0; i < 6; i++) ps[i] = mkPlayer(z, 7110 + i, "TV" + i, (i % 5) + 1, 300f + i * 20f);
        long t0 = 8_000_000L;

        // Tạo đội & kiểm tra wire sub=0 + sub=5
        PartyTeamManager.handleCmd10At(ps[0], pktSub(0), t0);
        int tid = PartyTeamManager.getTeamId(ps[0].playerId);
        check(tid > 0, "cmd=10 sub=0 phải tạo tổ đội");
        SentPkt s0 = ((MockConn) ps[0].conn).last(10, 0);
        check(s0 != null, "Phải gửi cmd=10 sub=0 cho đội trưởng");
        try (DataInputStream dis = new DataInputStream(new ByteArrayInputStream(s0.data))) {
            check(dis.readByte() == 0 && dis.readInt() == tid, "Sai teamId sub=0");
            dis.readUTF(); dis.readUTF(); dis.readLong();
            check(dis.readByte() == 0 && dis.readByte() == 1, "myRole=0, count=1");
            check(dis.readByte() == 0 && dis.readInt() == ps[0].playerId, "Đội trưởng phải ở index 0 với role=0");
            dis.readUTF(); dis.readInt(); dis.readLong();
            int cls = dis.readInt();
            check(cls >= 1 && cls <= 5, "classId wire phải trong [1..5] để tránh NPE aey.a");
        }

        // Mời, chặn cooldown 5s sau từ chối & chặn spam popup trùng -> xin vào -> duyệt
        PartyTeamManager.handleCmd10At(ps[0], pktSubInt(4, ps[1].playerId), t0);
        check(((MockConn) ps[1].conn).last(10, 3) != null, "Mời vào đội phải gửi sub=3 popup cho mục tiêu");
        PartyTeamManager.handleCmd10At(ps[1], pktSubInt(8, tid), t0 + 1000L);
        ((MockConn) ps[1].conn).clear();
        PartyTeamManager.handleCmd10At(ps[0], pktSubInt(4, ps[1].playerId), t0 + 2000L);
        check(((MockConn) ps[1].conn).last(10, 3) == null && ((MockConn) ps[0].conn).lastToast().contains("chờ"), "Mời lại < 5s phải bị chặn cooldown");
        PartyTeamManager.handleCmd10At(ps[0], pktSubInt(4, ps[1].playerId), t0 + 7000L);
        ((MockConn) ps[1].conn).clear();
        PartyTeamManager.handleCmd10At(ps[0], pktSubInt(4, ps[1].playerId), t0 + 13_000L);
        check(((MockConn) ps[1].conn).last(10, 3) == null, "Đã có lời mời chưa hết hạn không được gửi popup trùng");
        PartyTeamManager.handleCmd10At(ps[1], pktSubInt(8, tid), t0 + 13_000L);
        PartyTeamManager.handleCmd10At(ps[1], pktSubInt(7, tid), t0 + 13_000L);
        check(((MockConn) ps[0].conn).last(10, 4) != null, "Xin vào đội phải gửi danh sách sub=4 cho đội trưởng");
        PartyTeamManager.handleCmd10At(ps[0], pktSubInt(9, ps[1].playerId), t0 + 13_000L);
        check(PartyTeamManager.areSameParty(ps[0].playerId, ps[1].playerId), "Duyệt xin vào phải ghép cùng Tổ đội");

        // Bảo vệ PvP đồng đội (trừ Cờ Đen pkType=3)
        ps[0].pkType = 2; ps[1].pkType = 2;
        check(!CombatDamageEngine.canPvp(ps[0], ps[1], t0), "Phải chặn PvP cùng Tổ đội (dù cùng bật Cờ PK)");
        ps[0].pkType = 3;
        check(CombatDamageEngine.canPvp(ps[0], ps[1], t0), "Cờ Đen (pkType=3) phải đánh được trong Tổ đội");
        ps[0].pkType = 0; ps[1].pkType = 0;

        // Bật tự duyệt (sub=10 -> sub=5) & kiểm tra trần 5 thành viên
        PartyTeamManager.handleCmd10At(ps[0], pktSubByte(10, (byte) 1), t0);
        SentPkt s5 = ((MockConn) ps[0].conn).last(10, 5);
        check(s5 != null && s5.data[1] == 1, "sub=10(1) phải broadcast sub=5(1)");
        for (int i = 2; i <= 4; i++) PartyTeamManager.handleCmd10At(ps[i], pktSubInt(7, tid), t0);
        PartyTeamManager.handleCmd10At(ps[5], pktSubInt(7, tid), t0);
        check(PartyTeamManager.areSameParty(ps[0].playerId, ps[4].playerId) && PartyTeamManager.getTeamId(ps[5].playerId) == -1, "Tối đa 5 thành viên");

        // Chat tổ đội (cmd=5 sub=3 -> cmd=10 sub=6)
        PartyTeamManager.handleCmd5TeamChat(ps[1], pktUtf("Chao ca doi!"));
        SentPkt chatPkt = ((MockConn) ps[4].conn).last(10, 6);
        check(chatPkt != null, "Chat đội cmd=5 sub=3 phải đồng bộ cmd=10 sub=6 cho toàn đội");
        try (DataInputStream dis = new DataInputStream(new ByteArrayInputStream(chatPkt.data))) {
            check(dis.readByte() == 6 && dis.readByte() == 1 && dis.readInt() == ps[1].playerId, "Sai senderId sub=6");
            dis.readUTF();
            check("Chao ca doi!".equals(dis.readUTF()), "Sai nội dung chat sub=6");
        }

        // Kiểm tra wire cmd=10 sub=2 -> sub=1 Nhóm lân cận khớp chính xác ady.av (KHÔNG có byte myRole!)
        ((MockConn) ps[5].conn).clear();
        PartyTeamManager.handleCmd10At(ps[5], pktSub(2), t0 + 8000L);
        SentPkt s1 = ((MockConn) ps[5].conn).last(10, 1);
        check(s1 != null, "cmd=10 sub=2 phải trả về sub=1 Nhóm lân cận");
        try (DataInputStream dis = new DataInputStream(new ByteArrayInputStream(s1.data))) {
            check(dis.readByte() == 1 && dis.readByte() == 1 && dis.readInt() == tid, "Sai header sub=1");
            dis.readUTF(); dis.readUTF(); dis.readLong();
            int mc = dis.readByte();
            check(mc == 5, "sub=1 không được có byte myRole thừa trước memberCount (mc=" + mc + ")");
            for (int i = 0; i < mc; i++) { dis.readByte(); dis.readInt(); dis.readUTF(); dis.readInt(); dis.readLong(); dis.readInt(); }
            check(dis.available() == 0, "Wire cmd=10 sub=1 phải khớp chính xác 100% ady.av");
        }

        // Nhường đội trưởng, đá thành viên, duyệt đơn offline tự sync sub=4, disconnect & giải tán
        PartyTeamManager.handleCmd10At(ps[0], pktSubInt(12, ps[2].playerId), t0);
        SentPkt sLeader = ((MockConn) ps[2].conn).last(10, 0);
        try (DataInputStream dis = new DataInputStream(new ByteArrayInputStream(sLeader.data))) {
            dis.readByte(); dis.readInt(); dis.readUTF(); dis.readUTF(); dis.readLong();
            check(dis.readByte() == 0, "Sau khi nhường quyền, người mới phải có myRole=0");
            dis.readByte(); check(dis.readByte() == 0 && dis.readInt() == ps[2].playerId, "Đội trưởng mới phải đứng đầu danh sách index 0");
        }
        PartyTeamManager.handleCmd10At(ps[2], pktSubInt(11, ps[4].playerId), t0);
        check(PartyTeamManager.getTeamId(ps[4].playerId) == -1, "Đá thành viên phải rời khỏi đội");
        PartyTeamManager.handleCmd10At(ps[2], pktSubByte(10, (byte) 0), t0 + 9000L);
        PartyTeamManager.handleCmd10At(ps[5], pktSubInt(7, tid), t0 + 9000L);
        com.esotericsoftware.kryonet.Connection savedConn5 = ps[5].conn; ps[5].conn = null;
        ((MockConn) ps[2].conn).clear();
        PartyTeamManager.handleCmd10At(ps[2], pktSubInt(9, ps[5].playerId), t0 + 9500L);
        SentPkt syncReq = ((MockConn) ps[2].conn).last(10, 4);
        check(syncReq != null && syncReq.data.length == 2 && syncReq.data[1] == 0, "Duyệt đơn lỗi phải xóa đơn & sync lại sub=4 cho đội trưởng");
        ps[5].conn = savedConn5;
        PartyTeamManager.onPlayerDisconnect(ps[2]);
        check(PartyTeamManager.getTeamId(ps[2].playerId) == -1 && PartyTeamManager.getTeamId(ps[0].playerId) == tid, "Đội trưởng disconnect phải nhường quyền");
        PartyTeamManager.handleCmd10At(ps[0], pktSub(3), t0);
        check(PartyTeamManager.getTeamId(ps[0].playerId) == -1 && PartyTeamManager.getTeamId(ps[1].playerId) == -1, "Giải tán phải xóa toàn bộ thành viên");

        for (PlayerAccount pl : ps) z.players.remove(pl);
    }
}
