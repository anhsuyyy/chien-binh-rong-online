package tlr.server;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/**
 * Smoke test RAM-only cho Gọi Rồng Thần (cmd=24), Ghép Ngọc Rồng (cmd=66/97/106) & Sự kiện NR Sao Đen (<= 400 dòng).
 */
public final class ShenronBlackStarSmokeTest {
    private static int checks = 0;

    private ShenronBlackStarSmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("SHENRON_BS_FAIL: " + msg);
        checks++;
    }

    private static byte[] pktSub(int sub, int val) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try (DataOutputStream o = new DataOutputStream(b)) { o.writeByte(sub); o.writeInt(val); }
        return b.toByteArray();
    }

    private static int findBagSlot(PlayerAccount p, int tplId) {
        for (int i = 0; i < p.bagItems.length; i++) if (p.bagItems[i] != null && p.bagItems[i].templateId == tplId) return i;
        return -1;
    }

    private static DataInputStream dis(byte[] b) { return new DataInputStream(new ByteArrayInputStream(b)); }

    private static int readItemTpl(DataInputStream in) throws IOException {
        int id = in.readInt();
        if (id < 0) return -1;
        in.readInt(); in.readLong(); in.readBoolean();
        int nOpt = in.readByte() & 0xFF;
        for (int i = 0; i < nOpt; i++) { in.readInt(); in.readInt(); in.readBoolean(); }
        int nSt = in.readByte() & 0xFF; for (int i = 0; i < nSt; i++) readItemTpl(in);
        int nSo = in.readByte() & 0xFF; for (int i = 0; i < nSo; i++) readItemTpl(in);
        in.readByte(); in.readByte(); in.readByte();
        return id;
    }

    private static PlayerAccount mkPlayer(GameWorld.ZoneInstance z, int pid, String name, int cls, int lv) {
        PlayerAccount p = new PlayerAccount();
        p.username = "__shenron_smoke_" + pid + "__";
        p.initCharacter(name, cls); p.playerId = pid;
        p.mapId = z.mapId; p.zoneId = z.zoneId; p.x = 1200f; p.y = 350f; p.level = lv;
        p.recalcStats(true); p.conn = new ClanSmokeTest.MockConn();
        z.players.add(p);
        return p;
    }

    public static int verifyAll(Path root) throws Exception {
        checks = 0;
        check(FeatureFlags.ENABLE_SHENRON && FeatureFlags.ENABLE_BLACK_STAR_EVENT, "Phải bật ENABLE_SHENRON & ENABLE_BLACK_STAR_EVENT");
        check(!FeatureFlags.ENABLE_ENDGAME_EXPANSION_REGIONS && !FeatureFlags.ENABLE_BLACK_STAR_BOSSES,
            "Phải giữ tắt ENABLE_ENDGAME_EXPANSION_REGIONS & ENABLE_BLACK_STAR_BOSSES");
        check(Files.readAllLines(root.resolve("Server/src/tlr/server/DragonShenronManager.java")).size() <= 390, "DragonShenronManager <= 390 dòng");
        check(Files.readAllLines(root.resolve("Server/src/tlr/server/DragonBallFusionManager.java")).size() <= 350, "DragonBallFusionManager <= 350 dòng");
        check(Files.readAllLines(root.resolve("Server/src/tlr/server/BlackStarEventManager.java")).size() <= 390, "BlackStarEventManager <= 390 dòng");
        check(Files.readAllLines(root.resolve("Server/src/tlr/server/BlackStarRewardStore.java")).size() <= 160, "BlackStarRewardStore <= 160 dòng");
        check(Files.readAllLines(root.resolve("Server/src/tlr/server/ShenronBlackStarSmokeTest.java")).size() <= 400, "ShenronBlackStarSmokeTest <= 400 dòng");

        Path tmpDir = Files.createTempDirectory("tlr_shenron_bs_");
        Path rewardFile = tmpDir.resolve("blackstar_rewards.json");
        GameWorld.ZoneInstance z5 = GameWorld.getZone(5, (byte) 0);
        try {
            if (GameWorld.ZONES == null) GameWorld.init();
            DragonShenronManager.resetAllForTest();
            ClanDataStore.setStoreDirForTest(tmpDir.resolve("clans"), true);
            BlackStarEventManager.setStorageFileForTest(rewardFile);

            verifyShenronSummonAndWishes(z5);
            verifyDragonBallFusion(z5);
            verifyBlackStarEvent(rewardFile);
        } finally {
            z5.players.removeIf(pl -> pl != null && pl.username != null && pl.username.startsWith("__shenron_smoke_"));
            for (int m : BlackStarEventManager.EVENT_MAP_BY_STAR) if (m > 0) {
                GameWorld.ZoneInstance zm = GameWorld.getZone(m, (byte) 0);
                zm.players.removeIf(pl -> pl != null && pl.username != null && pl.username.startsWith("__shenron_smoke_"));
                zm.drops.clear();
            }
            DragonShenronManager.resetAllForTest();
            BlackStarEventManager.setStorageFileForTest(null);
            ClanDataStore.setStoreDirForTest(null, false);
            deleteTree(tmpDir);
            ClanDataStore.loadAll();
        }
        return checks;
    }

    private static void verifyShenronSummonAndWishes(GameWorld.ZoneInstance z) throws Exception {
        PlayerAccount p = mkPlayer(z, 9101, "GokuWish", 1, 50);
        ClanSmokeTest.MockConn mc = (ClanSmokeTest.MockConn) p.conn;

        for (int id = 182; id <= 187; id++) p.addItemToBag(new PlayerAccount.ItemInst(id, 1));
        ItemUseManager.useConsumable(p, 0, 1);
        check(!DragonShenronManager.hasActiveSession(p.playerId), "Thiếu 1 viên phải không mở phiên Rồng Thần");

        p.addItemToBag(new PlayerAccount.ItemInst(188, 1));
        long t0 = System.currentTimeMillis();
        check(DragonShenronManager.trySummonFromBag(p, 0, t0) && DragonShenronManager.hasActiveSession(p.playerId), "Đủ 7 viên phải gọi được Rồng Thần");
        ClanSmokeTest.SentPkt p24 = mc.lastCmdSub(24, 0);
        check(p24 != null, "Phải gửi cmd=24 sub=0");
        try (DataInputStream in = dis(p24.data)) {
            check(in.readByte() == 0 && in.readByte() == 0 && in.readByte() == 7, "Header cmd=24 sub=0 sai");
            for (int i = 0; i < 7; i++) check(in.readInt() > 0, "Icon ngọc rồng thứ " + i + " phải > 0");
            check(in.readInt() == p.playerId && in.readInt() == p.mapId && in.readInt() == (p.zoneId & 0xFF), "Sai playerId/map/zone cmd=24");
        }
        check(!DragonShenronManager.handleWishMenuSelect(p, "Hủy ước", t0 + 1000L), "Hủy ước phải kết thúc phiên");
        check(mc.lastCmdSub(24, 1) != null && p.countItemInBag(182) == 1 && p.countItemInBag(188) == 1, "Hủy ước phải gửi cmd=24 sub=1 và giữ nguyên 7 viên");

        // Chết hoặc hết 60s hoặc rời map thu hồi không mất ngọc; Upa (#15) không chiếm quyền menu Rồng
        check(DragonShenronManager.trySummonFromBag(p, 0, t0 + 2000L), "Gọi lại sau khi hủy phải được phép");
        p.hp = 0L;
        check(!DragonShenronManager.handleWishMenuSelect(p, DragonShenronManager.WISH_OPTIONS[0], t0 + 2500L), "Kiệt sức không được thực hiện điều ước");
        p.hp = p.maxHp;
        check(DragonShenronManager.trySummonFromBag(p, 0, t0 + 3000L), "Gọi lại sau kiệt sức");
        p.hp = 0L; GameWorld.clearMonkeyAndMobMeOnDeath(z, p); p.hp = p.maxHp;
        check(!DragonShenronManager.hasActiveSession(p.playerId) && p.countItemInBag(188) == 1, "Chết phải thu hồi Rồng Thần không mất ngọc");
        check(DragonShenronManager.trySummonFromBag(p, 0, t0 + 4000L), "Gọi lại test timeout 60s");
        p.lastNpcId = 15; p.lastNpcMenuOpts = new String[]{DragonShenronManager.WISH_OPTIONS[0]};
        NpcDialogueManager.handleNpcMenuSelect(p, 0);
        check(DragonShenronManager.hasActiveSession(p.playerId) && p.countItemInBag(182) == 1, "NPC #15 Upa không được kích hoạt điều ước Rồng Thần");
        DragonShenronManager.tick(t0 + 65_000L);
        check(!DragonShenronManager.hasActiveSession(p.playerId) && p.countItemInBag(188) == 1, "Hết 60s phải thu hồi không trừ ngọc");
        check(DragonShenronManager.trySummonFromBag(p, 0, t0 + 66_000L), "Gọi lại test rời map");
        DragonShenronManager.onPlayerLeaveMapOrDisconnect(p);
        check(!DragonShenronManager.hasActiveSession(p.playerId) && p.countItemInBag(182) == 1, "Rời map phải thu hồi không trừ ngọc");

        // Thiếu viên lúc menu đang mở -> từ chối sạch
        check(DragonShenronManager.trySummonFromBag(p, 0, t0 + 68_000L), "Gọi lại test thiếu viên giữa chừng");
        p.consumeItemFromBag(188, 1);
        long goldPreMiss = p.gold;
        check(!DragonShenronManager.handleWishMenuSelect(p, DragonShenronManager.WISH_OPTIONS[0], t0 + 69_000L)
            && !DragonShenronManager.hasActiveSession(p.playerId) && p.gold == goldPreMiss && p.countItemInBag(182) == 1,
            "Thiếu viên lúc menu mở phải từ chối và không mất bộ ngọc");

        // Đổi kỹ năng Đệ tử: từ chối chưa có Pet & Pet Lv.1 chưa mở Ô 2; thành công với Pet Lv.25
        for (int id = 182; id <= 188; id++) p.addItemToBag(new PlayerAccount.ItemInst(id, id == 188 ? 10 : 9));
        check(DragonShenronManager.trySummonFromBag(p, 0, t0 + 70_000L), "Gọi Rồng test Pet");
        check(!DragonShenronManager.handleWishMenuSelect(p, DragonShenronManager.WISH_OPTIONS[2], t0 + 71_000L), "Chưa có Đệ tử phải từ chối giữ ngọc");
        PetManager.grantOrReplaceDisciple(p, false, false); // Lv.1 chưa mở Ô 2
        check(!DragonShenronManager.handleWishMenuSelect(p, DragonShenronManager.WISH_OPTIONS[2], t0 + 71_500L)
            && p.countItemInBag(182) == 10 && DragonShenronManager.hasActiveSession(p.playerId), "Pet Lv.1 chưa mở Ô 2 phải từ chối giữ ngọc");
        p.pet.level = 25; PetProfileGrowthService.checkAutoUnlockSkillMilestones(p.pet);
        int oldS1 = p.pet.skillSlots[1][0], oldS2 = p.pet.skillSlots[2][0];
        check(DragonShenronManager.handleWishMenuSelect(p, DragonShenronManager.WISH_OPTIONS[2], t0 + 72_000L), "Đổi skill Đệ tử phải thành công");
        check(p.countItemInBag(182) == 9 && p.pet.skillSlots[1][0] != oldS1 && p.pet.skillSlots[2][0] != oldS2, "Phải trừ 1 bộ ngọc và đổi cả ô 2 & 3");
        check(!DragonShenronManager.trySummonFromBag(p, 0, t0 + 73_000L), "Cooldown 5p phải chặn gọi ngay lập tức");

        // Ước Vàng, Ngọc & hết hạn lệch giờ 2 buff gọi recalcStats ngay
        long goldBefore = p.gold, gemBefore = p.gem;
        p.recalcStats(true);
        long baseAtk = p.attack, baseHp = p.maxHp, baseMp = p.maxMp, baseCrit = p.crit;
        String[] instantWishes = {DragonShenronManager.WISH_OPTIONS[0], DragonShenronManager.WISH_OPTIONS[1], DragonShenronManager.WISH_OPTIONS[5]};
        for (int i = 0; i < instantWishes.length; i++) {
            DragonShenronManager.resetCooldown(p.playerId);
            check(DragonShenronManager.trySummonFromBag(p, 0, t0 + 80_000L + i * 100L), "Gọi điều ước #" + i);
            check(DragonShenronManager.handleWishMenuSelect(p, instantWishes[i], t0 + 80_050L + i * 100L), "Thực hiện ước #" + i);
        }
        check(p.gold == goldBefore + DragonShenronManager.WISH_GOLD_AMOUNT, "Ước Vàng phải cộng +100M");
        check(p.gem == gemBefore + DragonShenronManager.WISH_GEM_AMOUNT, "Ước Ngọc phải cộng +300");
        long tAtk = t0 + 90_000L, tHp = tAtk + 1_800_000L;
        DragonShenronManager.resetCooldown(p.playerId);
        check(DragonShenronManager.trySummonFromBag(p, 0, tAtk) && DragonShenronManager.handleWishMenuSelect(p, DragonShenronManager.WISH_OPTIONS[3], tAtk + 50L), "Buff SĐ");
        DragonShenronManager.resetCooldown(p.playerId);
        check(DragonShenronManager.trySummonFromBag(p, 0, tHp) && DragonShenronManager.handleWishMenuSelect(p, DragonShenronManager.WISH_OPTIONS[4], tHp + 50L), "Buff HP/KI lệch 30p");
        check(p.attack == Math.round(baseAtk * 1.20) && p.maxHp == Math.round(baseHp * 1.30) && p.maxMp == Math.round(baseMp * 1.30) && p.crit == baseCrit + 100L, "Chỉ số 3 buff Rồng sai");
        DragonShenronManager.tick(tAtk + DragonShenronManager.WISH_BUFF_DURATION_MS + 100L);
        check(p.attack == baseAtk && p.maxHp == Math.round(baseHp * 1.30), "Hết hạn buff SĐ trước phải recalcStats trả SĐ về gốc ngay");
        DragonShenronManager.tick(tHp + DragonShenronManager.WISH_BUFF_DURATION_MS + 100L);
        check(p.maxHp == baseHp && p.maxMp == baseMp && p.crit == baseCrit, "Hết hạn toàn bộ buff phải trả HP/KI/CM về gốc");
    }

    private static void verifyDragonBallFusion(GameWorld.ZoneInstance z) throws Exception {
        PlayerAccount p = mkPlayer(z, 9102, "FusionTester", 2, 40);
        ClanSmokeTest.MockConn mc = (ClanSmokeTest.MockConn) p.conn;

        check(ServerRateLimiter.cooldownMsFor((byte) 66, (byte) 0) == 250L
            && ServerRateLimiter.cooldownMsFor((byte) 97, (byte) 0) == 250L
            && ServerRateLimiter.cooldownMsFor((byte) 106, (byte) 0) == 250L, "Cooldown 66/97/106 phải là 250L");
        DragonBallFusionManager.handleCmd66(p, dis(pktSub(0, -1)));
        DragonBallFusionManager.handleCmd97(p, dis(pktSub(0, 999)));
        DragonBallFusionManager.handleCmd106(p, dis(pktSub(0, -5)));

        // cmd=66: thiếu ngọc / thiếu Vàng / đầy túi 40/40 bị chặn; đủ 7 #188 + 500k -> #187; bảo toàn locked
        int slot188 = p.addItemToBag(new PlayerAccount.ItemInst(188, 10));
        for (int i = 1; i < p.bagItems.length; i++) p.bagItems[i] = new PlayerAccount.ItemInst(1, 1);
        p.gold = 1_000_000L;
        DragonBallFusionManager.handleCmd66(p, dis(pktSub(0, slot188)));
        DragonBallFusionManager.handleCmd66(p, dis(pktSub(1, 0)));
        check(p.countItemInBag(188) == 10 && p.countItemInBag(187) == 0 && p.gold == 1_000_000L, "Đầy túi 40/40 không được ghép hoặc trừ vàng");
        Arrays.fill(p.bagItems, null);

        slot188 = p.addItemToBag(new PlayerAccount.ItemInst(188, 6));
        DragonBallFusionManager.handleCmd66(p, dis(pktSub(0, slot188)));
        DragonBallFusionManager.handleCmd66(p, dis(pktSub(1, 0)));
        check(p.countItemInBag(188) == 6 && p.countItemInBag(187) == 0, "Thiếu 7 viên không được ghép");
        p.addItemToBag(new PlayerAccount.ItemInst(188, 1));
        p.gold = 400_000L;
        DragonBallFusionManager.handleCmd66(p, dis(pktSub(1, 0)));
        check(p.countItemInBag(188) == 7 && p.gold == 400_000L, "Thiếu 500k Vàng không được ghép");

        p.bagItems[slot188].locked = true; // Không tẩy cờ locked
        p.gold = 500_000L;
        DragonBallFusionManager.handleCmd66(p, dis(pktSub(1, 0)));
        int s187Lock = findBagSlot(p, 187);
        check(s187Lock >= 0 && p.bagItems[s187Lock].locked && p.gold == 0L, "7 viên có locked=true ghép ra phải giữ locked=true");
        p.bagItems[s187Lock] = null;

        int s187 = p.addItemToBag(new PlayerAccount.ItemInst(187, 14));
        p.gold = 1_000_000L;
        DragonBallFusionManager.handleCmd66(p, dis(pktSub(0, s187)));
        DragonBallFusionManager.handleCmd66(p, dis(pktSub(3, 0)));
        check(p.countItemInBag(187) == 0 && p.countItemInBag(186) == 2 && p.gold == 0L, "Ghép toàn bộ 14 #187 phải ra 2 #186");

        // cmd=97 & cmd=106 xoay sao qua sub=1 slot=2, text "Miễn phí" cho #289 & ghép bảo toàn locked + chống tràn Long.MAX_VALUE
        DragonBallFusionManager.openBlackStarFusionUi(p);
        DragonBallFusionManager.handleCmd97(p, dis(pktSub(1, 2)));
        try (DataInputStream in = dis(mc.lastCmdSub(97, 0).data)) {
            in.readByte(); readItemTpl(in); readItemTpl(in);
            check(readItemTpl(in) == 290, "cmd=97 sub=1 slot=2 phải xoay targetStar 1->2 (#290)");
        }
        DragonBallFusionManager.openNamekFusionUi(p);
        DragonBallFusionManager.handleCmd106(p, dis(pktSub(1, 2)));
        try (DataInputStream in = dis(mc.lastCmdSub(106, 0).data)) {
            in.readByte(); readItemTpl(in); readItemTpl(in);
            check(readItemTpl(in) == 389, "cmd=106 sub=1 slot=2 phải xoay targetStar 1->2 (#389)");
        }
        for (int k = 0; k < 6; k++) DragonBallFusionManager.handleCmd97(p, dis(pktSub(1, 2))); // xoay lại về 1★ (#289)

        int s295 = p.addItemToBag(new PlayerAccount.ItemInst(295, 7));
        p.gold = 500_000L;
        DragonBallFusionManager.handleCmd97(p, dis(pktSub(0, s295)));
        DragonBallFusionManager.handleCmd97(p, dis(pktSub(3, 0)));
        check(p.countItemInBag(295) == 0 && p.countItemInBag(294) == 1 && mc.lastCmdSub(97, 1) != null, "cmd=97 ghép 7 #295 phải ra 1 #294");

        int s296 = p.addItemToBag(new PlayerAccount.ItemInst(296, 99)), s297 = p.addItemToBag(new PlayerAccount.ItemInst(297, 1));
        p.bagItems[s296].locked = true;
        p.gold = 1_000_000L;
        DragonBallFusionManager.handleCmd97(p, dis(pktSub(0, s296)));
        DragonBallFusionManager.handleCmd97(p, dis(pktSub(0, s297)));
        DragonBallFusionManager.handleCmd97(p, dis(pktSub(3, 0)));
        int s289 = findBagSlot(p, 289);
        check(s289 >= 0 && p.bagItems[s289].locked, "cmd=97 ghép 99 #296 locked + #297 phải giữ locked=true cho #289");
        DragonBallFusionManager.handleCmd97(p, dis(pktSub(0, s289)));
        try (DataInputStream in = dis(mc.lastCmdSub(97, 0).data)) {
            in.readByte(); readItemTpl(in); readItemTpl(in); readItemTpl(in); in.readUTF();
            check("Miễn phí".equals(in.readUTF()), "Preview #289 phải ghi phí 'Miễn phí'");
        }
        p.gold = Long.MAX_VALUE - 100L;
        long gemPre = p.gem;
        DragonBallFusionManager.handleCmd97(p, dis(pktSub(3, 0)));
        check(p.countItemInBag(289) == 0 && p.gold == Long.MAX_VALUE && p.gem == gemPre + 20L, "Đổi #289 phải chống tràn Long.MAX_VALUE");

        int s394 = p.addItemToBag(new PlayerAccount.ItemInst(394, 7));
        p.gold = 500_000L;
        DragonBallFusionManager.handleCmd106(p, dis(pktSub(0, s394)));
        DragonBallFusionManager.handleCmd106(p, dis(pktSub(3, 0)));
        check(p.countItemInBag(394) == 0 && p.countItemInBag(393) == 1 && mc.lastCmdSub(106, 1) != null, "cmd=106 ghép 7 #394 phải ra 1 #393");
        check(AdminChatCommandManager.handleChatCommand(p, "/rsdragon give") && p.countItemInBag(182) >= 1 && p.countItemInBag(188) >= 1, "/rsdragon give phải tặng đủ 7 viên");
        check(AdminChatCommandManager.handleChatCommand(p, "/nrsd start") && BlackStarEventManager.isEventActive(), "/nrsd start phải bật sự kiện");
        check(AdminChatCommandManager.handleChatCommand(p, "/nrsd stop") && !BlackStarEventManager.isEventActive(), "/nrsd stop phải tắt sự kiện");
    }

    private static void verifyBlackStarEvent(Path rewardFile) throws Exception {
        long t0 = System.currentTimeMillis();
        BlackStarEventManager.startEventForTest(t0);
        check(BlackStarEventManager.isEventActive(), "Sự kiện NR Sao Đen phải đang mở");
        for (int star = 1; star <= 7; star++) {
            int mapId = BlackStarEventManager.EVENT_MAP_BY_STAR[star];
            check(!WorldRegions.isEndgameExpansionMap(mapId), "Map #" + mapId + " của NR Sao Đen phải đang mở");
            GameWorld.ZoneInstance zm = GameWorld.getZone(mapId, (byte) 0);
            int did = BlackStarEventManager.getGroundDropIdForStarTest(star);
            check(did > 0 && zm.drops.containsKey(did) && zm.drops.get(did).templateId == 288 + star, "Thiếu drop " + star + "★ ở map #" + mapId);
        }

        GameWorld.ZoneInstance z54 = GameWorld.getZone(54, (byte) 0);
        GameWorld.ZoneInstance z52 = GameWorld.getZone(52, (byte) 0);
        PlayerAccount p1 = mkPlayer(z54, 9103, "StarHolder1", 1, 50);
        PlayerAccount p2 = mkPlayer(z54, 9104, "ClanMate2", 2, 50);
        PlayerAccount p3 = mkPlayer(z52, 9105, "SoloHolder3", 3, 50);
        ClanSmokeTest.MockConn mc1 = (ClanSmokeTest.MockConn) p1.conn;

        p1.gem = 500L;
        ByteArrayOutputStream cb = new ByteArrayOutputStream();
        try (DataOutputStream o = new DataOutputStream(cb)) { o.writeByte(0); o.writeUTF("BlackStarClan"); o.writeInt(1); }
        ClanPacketHandler.handlePacket(p1, (byte) 95, dis(cb.toByteArray()));
        ClanDataStore.ClanRecord clan = ClanManager.getPlayerClan(p1);
        check(clan != null, "Phải tạo được Bang cho p1");
        synchronized (ClanDataStore.CLAN_LOCK) {
            ClanDataStore.ClanMember cm = new ClanDataStore.ClanMember();
            cm.playerId = p2.playerId; cm.name = p2.name; cm.level = p2.level; cm.classId = p2.classId;
            clan.members.add(cm); p2.clanId = clan.id;
        }

        // Chặn Auto-Pick & Expire & Eviction >=120 prio=2 trên viên Sao Đen
        int drop1 = BlackStarEventManager.getGroundDropIdForStarTest(1);
        GameWorld.GroundDrop d1 = z54.drops.get(drop1);
        p1.x = d1.x; p1.y = d1.y; p1.autoPickItem = true;
        MobZoneAiLoop.tryAutoPickInZone(z54, p1, t0 + 1000L);
        check(!BlackStarEventManager.isPlayerHoldingBall(p1.playerId) && z54.drops.containsKey(drop1) && p1.pkType == 0, "Auto-Pick phải bỏ qua viên Sao Đen");
        p1.autoPickItem = false;
        for (int k = 0; k < 125; k++) {
            GameWorld.GroundDrop fd = new GameWorld.GroundDrop();
            fd.dropId = 990_000 + k; fd.templateId = 174; fd.quantity = 1; fd.createdAtMs = t0; fd.expireAtMs = t0 + 60_000L;
            z54.drops.put(fd.dropId, fd);
        }
        PickupAntiSpamGuard.enforceZoneDropCap(z54, t0 + 2000L);
        MobZoneAiLoop.expireZoneDrops(z54, d1.expireAtMs + 1000L);
        check(z54.drops.containsKey(drop1), "Viên Sao Đen không được bị evict khi >120 drop prio=2 hoặc bị expire");
        z54.drops.keySet().removeIf(id -> id >= 990_000);

        // Nhặt 1★ -> chặn cmd=79 sub=3 tắt cờ PK & từ chối ôm viên thứ 2; chết rớt lại
        MobDropPickupManager.handlePickItem(p1, drop1);
        check(BlackStarEventManager.isPlayerHoldingBall(p1.playerId) && p1.pkType == 3 && p1.countItemInBag(289) == 0, "Nhặt 1★ phải bật pkType=3");
        TlrServerMain.handlePkTypeChange(p1, z54, (byte) 0);
        check(p1.pkType == 3 && mc1.lastCmdSub(79, 3) != null && mc1.lastToast().contains("không thể tắt cờ PK"), "Đang ôm Sao Đen phải chặn tắt cờ PK");
        int drop2 = BlackStarEventManager.getGroundDropIdForStarTest(2);
        GameWorld.GroundDrop d2Pre = z52.drops.get(drop2);
        p1.mapId = 52; p1.x = d2Pre.x; p1.y = d2Pre.y;
        check(BlackStarEventManager.tryPickupEventBall(p1, z52, d2Pre, t0 + 3000L) && z52.drops.containsKey(drop2), "Phải từ chối ôm viên thứ 2");
        p1.mapId = 54;

        p1.hp = 0L; GameWorld.clearMonkeyAndMobMeOnDeath(z54, p1); p1.hp = p1.maxHp;
        int redrop1 = BlackStarEventManager.getGroundDropIdForStarTest(1);
        check(!BlackStarEventManager.isPlayerHoldingBall(p1.playerId) && p1.pkType == 0 && redrop1 > 0 && z54.drops.containsKey(redrop1), "Chết khi ôm ngọc phải rớt lại");

        GameWorld.GroundDrop d1b = z54.drops.get(redrop1);
        p2.x = d1b.x; p2.y = d1b.y;
        MobDropPickupManager.handlePickItem(p2, redrop1);
        MapTransferManager.removeFromCurrentZone(p2, (byte) 0);
        int redrop1b = BlackStarEventManager.getGroundDropIdForStarTest(1);
        check(!BlackStarEventManager.isPlayerHoldingBall(p2.playerId) && p2.pkType == 0 && redrop1b > 0, "Rời map khi ôm ngọc phải rớt lại");
        z54.players.add(p2);

        p1.recalcStats(true); p2.recalcStats(true); p3.recalcStats(true);
        long p1BaseAtk = p1.attack, p2BaseAtk = p2.attack, p3BaseHp = p3.maxHp;
        GameWorld.GroundDrop d1c = z54.drops.get(redrop1b);
        p1.x = d1c.x; p1.y = d1c.y; MobDropPickupManager.handlePickItem(p1, redrop1b);
        GameWorld.GroundDrop d2 = z52.drops.get(drop2);
        p3.x = d2.x; p3.y = d2.y; MobDropPickupManager.handlePickItem(p3, drop2);

        long tHold = System.currentTimeMillis();
        BlackStarEventManager.tick(tHold + 60_000L);
        BlackStarEventManager.tick(tHold + 300_500L);
        check(!BlackStarEventManager.isPlayerHoldingBall(p1.playerId) && p1.pkType == 0 && p3.pkType == 0, "Đủ 300s phải kết thúc giữ & trả pkType=0");
        check(p1.attack == Math.round(p1BaseAtk * 1.20) && p2.attack == Math.round(p2BaseAtk * 1.20) && p3.maxHp == Math.round(p3BaseHp * 1.30), "Sai buff 1★/2★ cho người thắng & Bang");
        check(Files.isRegularFile(rewardFile), "Phải lưu blackstar_rewards.json");

        BlackStarEventManager.load(rewardFile);
        p2.recalcStats(false);
        check(p2.attack == Math.round(p2BaseAtk * 1.20), "Reload blackstar_rewards.json phải khôi phục đúng buff Bang");

        // Khi !eventActive, tick hết hạn buff Sao Đen tự dọn & recalcStats
        AdminChatCommandManager.handleChatCommand(p1, "/nrsd stop");
        long expAt = BlackStarEventManager.computeRewardExpiryMs(tHold + 300_500L);
        BlackStarEventManager.tick(expAt + 6_000L);
        check(p1.attack == p1BaseAtk && p2.attack == p2BaseAtk, "Khi !eventActive tick quá hạn phải tự dọn PLAYER_REWARDS và recalcStats");
    }

    private static void deleteTree(Path dir) {
        if (dir == null || !Files.exists(dir)) return;
        try (var s = Files.walk(dir)) {
            s.sorted(Comparator.reverseOrder()).forEach(p -> { try { Files.deleteIfExists(p); } catch (Exception ignored) {} });
        } catch (Exception ignored) {}
    }
}
