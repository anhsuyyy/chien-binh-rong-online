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
    private static void check(boolean cond, String msg) { if (!cond) throw new IllegalStateException("SHENRON_BS_FAIL: " + msg); checks++; }
    private static byte[] pktSub(int sub, int val) throws IOException { ByteArrayOutputStream b = new ByteArrayOutputStream(); try (DataOutputStream o = new DataOutputStream(b)) { o.writeByte(sub); o.writeInt(val); } return b.toByteArray(); }
    private static int findBagSlot(PlayerAccount p, int tplId) { for (int i = 0; i < p.bagItems.length; i++) if (p.bagItems[i] != null && p.bagItems[i].templateId == tplId) return i; return -1; }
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
        check(Files.readAllLines(root.resolve("Server/src/tlr/server/BlackStarMapNpcHelper.java")).size() <= 400, "BlackStarMapNpcHelper <= 400 dòng");
        check(Files.readAllLines(root.resolve("Server/src/tlr/server/BlackStarRewardStore.java")).size() <= 220, "BlackStarRewardStore <= 220 dòng");
        check(Files.readAllLines(root.resolve("Server/src/tlr/server/ShenronBlackStarSmokeTest.java")).size() <= 400, "ShenronBlackStarSmokeTest <= 400 dòng");
        if (Files.isDirectory(root.resolve("Client/patch_src"))) {
            check(Files.readAllLines(root.resolve("Client/patch_src/BlackStarClientState.java")).size() <= 120, "BlackStarClientState <= 120 dòng");
            check(Files.readAllLines(root.resolve("Client/patch_src/BossEngine.java")).size() <= 400, "BossEngine <= 400 dòng");
        }
        check(Files.isRegularFile(root.resolve("Assets_Game/03_NPC/032_Dark_Star_Shenron/303200.png")) && Files.isRegularFile(root.resolve("Assets_Game/03_NPC/032_Dark_Star_Shenron/303201.png"))
            && Files.isRegularFile(root.resolve("Assets_Game/03_NPC/032_Dark_Star_Shenron/303202.png")) && Files.isRegularFile(root.resolve("Assets_Game/03_NPC/032_Dark_Star_Shenron/303203.png"))
            && DataMain.mapVersion >= 127 && DataMain.NPCS.get(32) != null && "Omega Shenron".equals(DataMain.NPCS.get(32).name) && DataMain.NPCS.get(32).portraitFrame == 303203,
            "NPC #32 phải là Omega Shenron, mapVersion >= 127, đủ 303200..303203 và portraitFrame == 303203");
        String[] nrsdDirs = {"", "111_Hanh_Tinh_Imecka", "112_Hanh_Tinh_Namek_Sao_Den", "113_Hanh_Tinh_Lua_Gelbo", "114_Hanh_Tinh_Bang_Cuc_Quang", "115_Hanh_Tinh_Co_Khi_M2", "116_Hanh_Tinh_Dem_Yardrat", "117_Tan_Hanh_Tinh_Tuffle"};
        for (int s = 1; s <= 7; s++) {
            int mid = 110 + s, expW = (s == 7) ? 6580 : 5120, expH = (s == 7) ? 1800 : 1600, expP = (s == 7) ? 18 : 14;
            DataMain.MapDef bm = DataMain.MAPS.get(mid); float gN = bm.findGroundY(420f), gS = bm.findGroundY(580f), gB = bm.findSurfaceBelow(4200f, expH * 0.5f);
            check(bm.visualMapId == mid && bm.pixelW == expW && bm.pixelH == expH && gN >= 180f && gN <= 800f && gS >= 180f && gS <= 800f && gB >= 180f && gB <= 800f, "Map NRSD #" + mid);
            for (int pi = 1; pi <= expP; pi++) { Path pf = root.resolve("Assets_Game/06_Ban_Do_Map").resolve(nrsdDirs[s]).resolve(String.format("6%03d%02d.png", mid, pi)); check(Files.isRegularFile(pf) && Files.size(pf) < 2L * 1024L * 1024L, "Ảnh NRSD " + pf.getFileName()); }
        }

        Path tmpDir = Files.createTempDirectory("tlr_shenron_bs_");
        Path rewardFile = tmpDir.resolve("blackstar_rewards.json");
        GameWorld.ZoneInstance z5 = GameWorld.getZone(5, (byte) 0);
        try {
            if (GameWorld.ZONES == null) GameWorld.init();
            DragonShenronManager.resetAllForTest();
            ClanDataStore.setStoreDirForTest(tmpDir.resolve("clans"), true);
            MailboxDataStore.setStorageFileForTest(tmpDir.resolve("mail_bs.json"));
            BlackStarEventManager.setStorageFileForTest(rewardFile);

            verifyShenronSummonAndWishes(z5);
            verifyDragonBallFusion(z5);
            verifyBlackStarEvent(rewardFile);
        } finally {
            z5.players.removeIf(pl -> pl != null && pl.username != null && pl.username.startsWith("__shenron_smoke_"));
            for (int m : BlackStarEventManager.EVENT_MAP_BY_STAR) if (m > 0) for (byte zi = 0; zi < BlackStarMapNpcHelper.BLACK_STAR_ZONES; zi++) {
                GameWorld.ZoneInstance zm = GameWorld.getZone(m, zi);
                zm.players.removeIf(pl -> pl != null && pl.username != null && pl.username.startsWith("__shenron_smoke_")); zm.drops.clear();
            }
            for (int m : new int[]{28, 38, 76, 77, 78}) GameWorld.getZone(m, (byte) 0).players.removeIf(pl -> pl != null && pl.username != null && pl.username.startsWith("__shenron_smoke_"));
            DragonShenronManager.resetAllForTest(); BlackStarEventManager.setStorageFileForTest(null);
            MailboxDataStore.setStorageFileForTest(null); ClanDataStore.setStoreDirForTest(null, false); deleteTree(tmpDir); ClanDataStore.loadAll();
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

        // Ước Vàng, Ngọc & buff bền trên PlayerAccount (3/4/5) + hết hạn gọi recalcStats ngay
        long goldBefore = p.gold, gemBefore = p.gem;
        p.recalcStats(true);
        long baseAtk = p.attack, baseHp = p.maxHp, baseMp = p.maxMp, baseCrit = p.crit;
        String[] instantWishes = {DragonShenronManager.WISH_OPTIONS[0], DragonShenronManager.WISH_OPTIONS[1], DragonShenronManager.WISH_OPTIONS[5]};
        for (int i = 0; i < instantWishes.length; i++) {
            DragonShenronManager.resetCooldown(p);
            check(DragonShenronManager.trySummonFromBag(p, 0, t0 + 80_000L + i * 100L), "Gọi điều ước #" + i);
            check(DragonShenronManager.handleWishMenuSelect(p, instantWishes[i], t0 + 80_050L + i * 100L), "Thực hiện ước #" + i);
        }
        check(p.gold == goldBefore + DragonShenronManager.WISH_GOLD_AMOUNT && p.gem == gemBefore + DragonShenronManager.WISH_GEM_AMOUNT && p.shenronBuffType == 5 && p.crit == baseCrit + 100L, "Ước Vàng/Ngọc/CM sai");
        DragonShenronManager.tick(t0 + 80_250L + DragonShenronManager.WISH_BUFF_DURATION_MS + 100L);
        check(p.shenronBuffType == 0 && p.crit == baseCrit, "Hết hạn buff CM phải trả về gốc");
        long tAtk = t0 + 90_000L, tHp = tAtk + 100_000L;
        DragonShenronManager.resetCooldown(p);
        check(DragonShenronManager.trySummonFromBag(p, 0, tAtk) && DragonShenronManager.handleWishMenuSelect(p, DragonShenronManager.WISH_OPTIONS[3], tAtk + 50L)
            && p.shenronBuffType == 3 && p.attack == Math.round(baseAtk * 1.20), "Buff +20% SĐ Rồng sai");
        DragonShenronManager.tick(tAtk + DragonShenronManager.WISH_BUFF_DURATION_MS + 100L);
        check(p.shenronBuffType == 0 && p.attack == baseAtk, "Hết hạn buff SĐ phải recalcStats trả SĐ về gốc ngay");
        DragonShenronManager.resetCooldown(p);
        check(DragonShenronManager.trySummonFromBag(p, 0, tHp) && DragonShenronManager.handleWishMenuSelect(p, DragonShenronManager.WISH_OPTIONS[4], tHp + 50L)
            && p.shenronBuffType == 4 && p.maxHp == Math.round(baseHp * 1.30) && p.maxMp == Math.round(baseMp * 1.30), "Buff +30% HP/KI Rồng sai");
        DragonShenronManager.tick(tHp + DragonShenronManager.WISH_BUFF_DURATION_MS + 100L);
        check(p.shenronBuffType == 0 && p.maxHp == baseHp && p.maxMp == baseMp && p.crit == baseCrit, "Hết hạn buff HP/KI phải trả về gốc");
    }

    private static void verifyDragonBallFusion(GameWorld.ZoneInstance z) throws Exception {
        PlayerAccount p = mkPlayer(z, 9102, "FusionTester", 2, 40);
        ClanSmokeTest.MockConn mc = (ClanSmokeTest.MockConn) p.conn;

        check(ServerRateLimiter.cooldownMsFor((byte) 66, (byte) 0) == 250L && ServerRateLimiter.cooldownMsFor((byte) 97, (byte) 0) == 250L && ServerRateLimiter.cooldownMsFor((byte) 106, (byte) 0) == 250L, "Cooldown 66/97/106 phải là 250L");
        DragonBallFusionManager.handleCmd66(p, dis(pktSub(0, -1))); DragonBallFusionManager.handleCmd97(p, dis(pktSub(0, 999))); DragonBallFusionManager.handleCmd106(p, dis(pktSub(0, -5)));

        // cmd=66: thiếu ngọc / thiếu Vàng / đầy túi 40/40 bị chặn; đủ 7 #188 + 500k -> #187; bảo toàn locked
        int slot188 = p.addItemToBag(new PlayerAccount.ItemInst(188, 10));
        for (int i = 1; i < p.bagItems.length; i++) p.bagItems[i] = new PlayerAccount.ItemInst(1, 1);
        p.gold = 1_000_000L; DragonBallFusionManager.handleCmd66(p, dis(pktSub(0, slot188))); DragonBallFusionManager.handleCmd66(p, dis(pktSub(1, 0)));
        check(p.countItemInBag(188) == 10 && p.countItemInBag(187) == 0 && p.gold == 1_000_000L, "Đầy túi 40/40 không được ghép hoặc trừ vàng");
        Arrays.fill(p.bagItems, null);

        slot188 = p.addItemToBag(new PlayerAccount.ItemInst(188, 6));
        DragonBallFusionManager.handleCmd66(p, dis(pktSub(0, slot188))); DragonBallFusionManager.handleCmd66(p, dis(pktSub(1, 0)));
        check(p.countItemInBag(188) == 6 && p.countItemInBag(187) == 0, "Thiếu 7 viên không được ghép");
        p.addItemToBag(new PlayerAccount.ItemInst(188, 1)); p.gold = 400_000L; DragonBallFusionManager.handleCmd66(p, dis(pktSub(1, 0)));
        check(p.countItemInBag(188) == 7 && p.gold == 400_000L, "Thiếu 500k Vàng không được ghép");

        p.bagItems[slot188].locked = true; p.gold = 500_000L; DragonBallFusionManager.handleCmd66(p, dis(pktSub(1, 0)));
        int s187Lock = findBagSlot(p, 187);
        check(s187Lock >= 0 && p.bagItems[s187Lock].locked && p.gold == 0L, "7 viên có locked=true ghép ra phải giữ locked=true");
        p.bagItems[s187Lock] = null;

        int s187 = p.addItemToBag(new PlayerAccount.ItemInst(187, 14)); p.gold = 1_000_000L;
        DragonBallFusionManager.handleCmd66(p, dis(pktSub(0, s187))); DragonBallFusionManager.handleCmd66(p, dis(pktSub(3, 0)));
        check(p.countItemInBag(187) == 0 && p.countItemInBag(186) == 2 && p.gold == 0L, "Ghép toàn bộ 14 #187 phải ra 2 #186");

        // cmd=97 & cmd=106 xoay sao qua sub=1 slot=2, text "Miễn phí" cho #289 & ghép bảo toàn locked + chống tràn Long.MAX_VALUE
        DragonBallFusionManager.openBlackStarFusionUi(p); DragonBallFusionManager.handleCmd97(p, dis(pktSub(1, 2)));
        try (DataInputStream in = dis(mc.lastCmdSub(97, 0).data)) { in.readByte(); readItemTpl(in); readItemTpl(in); check(readItemTpl(in) == 290, "cmd=97 xoay 1->2 (#290)"); }
        DragonBallFusionManager.openNamekFusionUi(p); DragonBallFusionManager.handleCmd106(p, dis(pktSub(1, 2)));
        try (DataInputStream in = dis(mc.lastCmdSub(106, 0).data)) { in.readByte(); readItemTpl(in); readItemTpl(in); check(readItemTpl(in) == 389, "cmd=106 xoay 1->2 (#389)"); }
        for (int k = 0; k < 6; k++) DragonBallFusionManager.handleCmd97(p, dis(pktSub(1, 2)));

        int s295 = p.addItemToBag(new PlayerAccount.ItemInst(295, 7)); p.gold = 500_000L;
        DragonBallFusionManager.handleCmd97(p, dis(pktSub(0, s295))); DragonBallFusionManager.handleCmd97(p, dis(pktSub(3, 0)));
        check(p.countItemInBag(295) == 0 && p.countItemInBag(294) == 1 && mc.lastCmdSub(97, 1) != null, "cmd=97 ghép 7 #295 phải ra 1 #294");

        int s296 = p.addItemToBag(new PlayerAccount.ItemInst(296, 99)), s297 = p.addItemToBag(new PlayerAccount.ItemInst(297, 1));
        p.bagItems[s296].locked = true; p.gold = 1_000_000L;
        DragonBallFusionManager.handleCmd97(p, dis(pktSub(0, s296))); DragonBallFusionManager.handleCmd97(p, dis(pktSub(0, s297))); DragonBallFusionManager.handleCmd97(p, dis(pktSub(3, 0)));
        int s289 = findBagSlot(p, 289); check(s289 >= 0 && p.bagItems[s289].locked, "cmd=97 ghép #296 locked + #297 giữ locked=true cho #289");
        DragonBallFusionManager.handleCmd97(p, dis(pktSub(0, s289)));
        try (DataInputStream in = dis(mc.lastCmdSub(97, 0).data)) { in.readByte(); readItemTpl(in); readItemTpl(in); readItemTpl(in); in.readUTF(); check("Miễn phí".equals(in.readUTF()), "Preview #289 ghi 'Miễn phí'"); }
        p.gold = Long.MAX_VALUE - 100L; long gemPre = p.gem; DragonBallFusionManager.handleCmd97(p, dis(pktSub(3, 0)));
        check(p.countItemInBag(289) == 0 && p.gold == Long.MAX_VALUE && p.gem == gemPre + 20L, "Đổi #289 chống tràn Long.MAX_VALUE");

        int s394 = p.addItemToBag(new PlayerAccount.ItemInst(394, 7)); p.gold = 500_000L;
        DragonBallFusionManager.handleCmd106(p, dis(pktSub(0, s394))); DragonBallFusionManager.handleCmd106(p, dis(pktSub(3, 0)));
        check(p.countItemInBag(394) == 0 && p.countItemInBag(393) == 1 && mc.lastCmdSub(106, 1) != null, "cmd=106 ghép 7 #394 phải ra 1 #393");
        check(AdminChatCommandManager.handleChatCommand(p, "/rsdragon give") && p.countItemInBag(182) >= 1 && p.countItemInBag(188) >= 1, "/rsdragon give phải tặng đủ 7 viên");
        check(AdminChatCommandManager.handleChatCommand(p, "/nrsd start") && BlackStarEventManager.isEventActive(), "/nrsd start phải bật sự kiện");
        check(AdminChatCommandManager.handleChatCommand(p, "/nrsd stop") && !BlackStarEventManager.isEventActive(), "/nrsd stop phải tắt sự kiện");
    }

    private static String readNpcDialogueText(ClanSmokeTest.MockConn mc) throws IOException {
        ClanSmokeTest.SentPkt p54 = mc.lastCmd(54);
        if (p54 == null) return "";
        try (DataInputStream in = dis(p54.data)) { in.readByte(); in.readInt(); in.readUTF(); in.readUTF(); return in.readUTF(); }
    }

    private static boolean lastEventActiveSync(ClanSmokeTest.MockConn mc) throws IOException {
        for (int i = mc.sent.size() - 1; i >= 0; i--) {
            ClanSmokeTest.SentPkt sp = mc.sent.get(i);
            if (sp.cmd == 92 && sp.data.length >= 3 && sp.data[0] == 62 && sp.data[1] == 2) return sp.data[2] != 0;
        }
        throw new IllegalStateException("SHENRON_BS_FAIL: Thiếu gói cmd=92 sub=62 action=2");
    }

    private static void verifyBlackStarEvent(Path rewardFile) throws Exception {
        long t0 = System.currentTimeMillis();
        int hubMap = BlackStarMapNpcHelper.RETURN_MAP_ID;
        float npcX = BlackStarMapNpcHelper.KAME_NPC_X;
        GameWorld.ZoneInstance zHub = GameWorld.getZone(hubMap, (byte) 0);
        PlayerAccount p1 = mkPlayer(zHub, 9103, "StarHolder1", 4, 50), p2 = mkPlayer(zHub, 9104, "ClanMate2", 5, 50), p3 = mkPlayer(zHub, 9105, "SoloHolder3", 3, 50);
        ClanSmokeTest.MockConn mc1 = (ClanSmokeTest.MockConn) p1.conn, mc2 = (ClanSmokeTest.MockConn) p2.conn;

        // 1. Đóng: menu 2 nút + Thông tin; sync hubMap=false; login kẹt Sao Đen về đúng Trạm Tàu; chặn đổi khu khi đóng
        BlackStarEventManager.syncZoneHolderOnJoin(mc1, hubMap, (byte) 0); check(!lastEventActiveSync(mc1), "Vào Trạm Tàu lúc đóng phải sync active=false");
        NpcDialogueManager.handleNpcTalk(p1, 32);
        check(p1.lastNpcMenuOpts.length == 2 && "Thông tin".equals(p1.lastNpcMenuOpts[0]) && "Đóng".equals(p1.lastNpcMenuOpts[1]), "Khi đóng NPC #32 phải có [Thông tin, Đóng]");
        NpcDialogueManager.handleNpcMenuSelect(p1, 0); check("Hiện chưa có buff Ngọc Rồng Sao Đen nào.".equals(readNpcDialogueText(mc1)), "Thông tin khi chưa có buff");
        p1.mapId = 111; p1.zoneId = 0; p1.pkType = 2; TlrServerMain.handleZoneChange(p1, (byte) 1); check(p1.zoneId == 0, "Đóng sự kiện chặn đổi khu #111");
        MapTransferManager.enterGame(p1, false); check(p1.mapId == BlackStarMapNpcHelper.returnMapFor(p1) && p1.pkType == 0, "Login kẹt #111 đưa về đúng Trạm Tàu pkType=0");

        // 2. Mở sự kiện: sync active=true; chặn NPC/shipMenu ngoài 3 Trạm Tàu/Doanh Trại/xa NPC/cooldown; menu 7 hành tinh ẩn %/còn; vào #111 pkType=2
        BlackStarEventManager.startEventForTest(t0); check(BlackStarEventManager.isEventActive() && lastEventActiveSync(mc1), "Mở NRSD phải sync active=true");
        for (int star = 1; star <= 7; star++) {
            int mapId = BlackStarEventManager.EVENT_MAP_BY_STAR[star];
            check(GameWorld.getMaxZones(mapId) == 5 && !WorldRegions.isColdMap(mapId) && DataMain.MAPS.get(mapId).visualMapId == mapId && WorldConfig.MAP_MOBS.get(mapId).stream().allMatch(m -> m.x >= 1200f && m.x <= DataMain.MAPS.get(mapId).pixelW - 180f), "Map #" + mapId);
            for (byte zi = 0; zi < 5; zi++) { int did = BlackStarEventManager.getGroundDropIdForStarZoneTest(star, zi); check(did > 0 && GameWorld.getZone(mapId, zi).drops.get(did).templateId == 288 + star, "Thiếu drop " + star + "s Khu " + zi); }
        }
        p1.gem = 500L; ByteArrayOutputStream cb = new ByteArrayOutputStream();
        try (DataOutputStream o = new DataOutputStream(cb)) { o.writeByte(0); o.writeUTF("BlackStarClan"); o.writeInt(1); }
        ClanPacketHandler.handlePacket(p1, (byte) 95, dis(cb.toByteArray()));
        ClanDataStore.ClanRecord clan = ClanManager.getPlayerClan(p1); check(clan != null, "Tạo Bang cho p1");
        synchronized (ClanDataStore.CLAN_LOCK) { ClanDataStore.ClanMember cm = new ClanDataStore.ClanMember(); cm.playerId = p2.playerId; cm.name = p2.name; cm.level = p2.level; cm.classId = p2.classId; clan.members.add(cm); p2.clanId = clan.id; }
        p2.mapId = 5; NpcDialogueManager.handleNpcTalk(p2, 32); check(mc2.lastToast().contains("Omega Shenron"), "Talk NPC #32 ngoài Trạm Tàu bị chặn");
        p2.lastNpcId = 32; p2.lastNpcMenuOpts = new String[]{"Tham gia"}; NpcDialogueManager.handleNpcMenuSelect(p2, 0); check(mc2.lastToast().contains("Omega Shenron"), "Select Tham gia ngoài Trạm Tàu bị chặn");
        p2.mapId = hubMap; NpcDialogueManager.handleNpcTalk(p1, 32);
        check(readNpcDialogueText(mc1).equals("Ngọc rồng sao đen đã mở cửa") && p1.lastNpcMenuOpts.length == 3 && "Tham gia".equals(p1.lastNpcMenuOpts[0]), "Trạm Tàu mở 3 nút");
        NpcDialogueManager.handleNpcMenuSelect(p1, 0); check(p1.shipMenu != null && p1.shipMenu.size() == 7 && mc1.lastCmd(89) != null, "Tham gia mở cmd=89 7 hành tinh");
        try (DataInputStream in = dis(mc1.lastCmd(89).data)) {
            in.readByte(); in.readInt(); check(in.readByte() == 7, "cmd=89 đủ 7 hành tinh");
            for (int s = 1; s <= 7; s++) check(("Hành tinh " + s + " sao").equals(in.readUTF()), "Menu hành tinh phải ẩn +% và còn X/5");
        }
        MapTransferManager.joinZoneAndSendMap(p1, 38, (byte) 0, 400f, 360f, false); check(p1.shipMenu == null, "Đổi sang Doanh Trại #38 phải xóa shipMenu");
        SpaceportCapsuleManager.handleSpaceshipTravel(p1, 0); check(p1.mapId == 38, "Từ Doanh Trại #38 không được vào #111");
        p1.shipMenu = Collections.singletonList(new int[]{3, 1, 0, 0}); SpaceportCapsuleManager.handleSpaceshipTravel(p1, 0); check(p1.mapId == 38, "Bypass shipMenu từ Doanh Trại #38 bị chặn");
        MapTransferManager.joinZoneAndSendMap(p1, hubMap, (byte) 0, 100f, 240f, false); p1.lastMapChangeMs = 0L;
        NpcDialogueManager.handleNpcTalk(p1, 32); NpcDialogueManager.handleNpcMenuSelect(p1, 0); SpaceportCapsuleManager.handleSpaceshipTravel(p1, 0);
        check(p1.mapId == hubMap && mc1.lastToast().contains("lại gần"), "Đứng xa NPC #32 tại Trạm Tàu chặn vào #111");
        p1.x = npcX; p1.lastMapChangeMs = System.currentTimeMillis();
        NpcDialogueManager.handleNpcTalk(p1, 32); NpcDialogueManager.handleNpcMenuSelect(p1, 0); SpaceportCapsuleManager.handleSpaceshipTravel(p1, 0); check(p1.mapId == hubMap, "Cooldown chuyển map chặn vào #111");
        p1.lastMapChangeMs = 0L; NpcDialogueManager.handleNpcTalk(p1, 32); NpcDialogueManager.handleNpcMenuSelect(p1, 0); SpaceportCapsuleManager.handleSpaceshipTravel(p1, 0);
        check(p1.mapId == 111 && p1.zoneId == 0 && Math.abs(p1.x - 580f) < 1f && p1.pkType == 2 && DataMain.MAPS.get(111).visualMapId == 111 && "Hành Tinh Imecka (1 Sao Đen)".equals(DataMain.MAPS.get(111).name) && !DragonShenronManager.trySummonFromBag(p1, 0, t0), "Vào #111 & chặn Rồng Thần");
        p2.x = npcX; p3.x = npcX;
        p3.mapId = HubWorldManager.MAP_SPACEPORT_NAMEK; // Verify Namek (#3) can enter from #77 Trạm tàu Namếc too!
        NpcDialogueManager.handleNpcTalk(p2, 32); NpcDialogueManager.handleNpcMenuSelect(p2, 0); SpaceportCapsuleManager.handleSpaceshipTravel(p2, 0);
        NpcDialogueManager.handleNpcTalk(p3, 32); NpcDialogueManager.handleNpcMenuSelect(p3, 0); SpaceportCapsuleManager.handleSpaceshipTravel(p3, 0);
        GameWorld.ZoneInstance z111 = GameWorld.getZone(111, (byte) 0);
        check(CombatDamageEngine.canPlayerAttackPlayer(p1, p3, t0) && !CombatDamageEngine.canPlayerAttackPlayer(p1, p2, t0), "Khác Bang đánh được, cùng Bang miễn");

        // 3. Chặn Auto-Pick/Evict/Expire; menu trong map ẩn %; Phù hộ x3/x7 khi đứng gần NPC #32
        int drop1 = BlackStarEventManager.getGroundDropIdForStarZoneTest(1, 0); GameWorld.GroundDrop d1 = z111.drops.get(drop1);
        p1.x = d1.x; p1.y = d1.y; p1.autoPickItem = true; MobZoneAiLoop.tryAutoPickInZone(z111, p1, t0 + 1000L);
        check(!BlackStarEventManager.isPlayerHoldingBall(p1.playerId) && z111.drops.containsKey(drop1), "Auto-Pick bỏ qua Sao Đen");
        p1.autoPickItem = false; PickupAntiSpamGuard.enforceZoneDropCap(z111, t0 + 2000L); MobZoneAiLoop.expireZoneDrops(z111, d1.expireAtMs + 1000L); check(z111.drops.containsKey(drop1), "Không evict/expire Sao Đen");
        NpcDialogueManager.handleNpcTalk(p2, 32); check(p2.lastNpcMenuOpts.length == 4 && "Phù hộ".equals(p2.lastNpcMenuOpts[0]) && !readNpcDialogueText(mc2).contains("%"), "NPC trong map ẩn +%");
        NpcDialogueManager.handleNpcMenuSelect(p2, 0); check(mc2.lastToast().contains("đang ôm"), "Chưa ôm ngọc chặn Phù hộ");
        p1.recalcStats(true); long baseHp = p1.maxHp, baseMp = p1.maxMp, baseAtk = p1.attack;
        MobDropPickupManager.handlePickItem(p1, drop1); check(BlackStarEventManager.isPlayerHoldingBall(p1.playerId) && p1.pkType == 3 && mc1.lastCmdSub(92, 62) != null, "Nhặt ngọc pkType=3 & cmd=92 sub=62");
        PacketWriter.sendHudBuffTimers(p1); try (DataInputStream in = dis(mc1.lastCmdSub(92, 99).data)) { in.readByte(); check(in.readByte() == 0, "HUD bỏ icon Sao Đen"); }
        p1.gem = 200L; p1.hp = 100L; p1.mp = 50L;
        NpcDialogueManager.handleNpcTalk(p1, 32); NpcDialogueManager.handleNpcMenuSelect(p1, 0); check(p1.lastNpcMenuOpts.length == 3 && p1.lastNpcMenuOpts[0].contains("x3") && p1.lastNpcMenuOpts[1].contains("x7"), "Menu Phù hộ 3 nút");
        NpcDialogueManager.handleNpcMenuSelect(p1, 0); check(p1.gem == 200L && BlackStarEventManager.getHoldProtectionMultiplier(p1.playerId) == 1 && p1.hp == 100L, "Đứng xa chặn Phù hộ");
        p1.x = 420f; NpcDialogueManager.handleNpcTalk(p1, 32); NpcDialogueManager.handleNpcMenuSelect(p1, 0); NpcDialogueManager.handleNpcMenuSelect(p1, 0);
        check(p1.gem == 150L && BlackStarEventManager.getHoldProtectionMultiplier(p1.playerId) == 3 && p1.maxHp == baseHp * 3L && p1.maxMp == baseMp * 3L && p1.attack == baseAtk * 3L && p1.hp == p1.maxHp, "Phù hộ x3");
        NpcDialogueManager.handleNpcTalk(p1, 32); NpcDialogueManager.handleNpcMenuSelect(p1, 0); NpcDialogueManager.handleNpcMenuSelect(p1, 0); check(p1.gem == 150L, "Mua lặp x3 bị chặn");
        NpcDialogueManager.handleNpcTalk(p1, 32); NpcDialogueManager.handleNpcMenuSelect(p1, 0); NpcDialogueManager.handleNpcMenuSelect(p1, 1);
        check(p1.gem == 50L && BlackStarEventManager.getHoldProtectionMultiplier(p1.playerId) == 7 && p1.maxHp == baseHp * 7L && p1.attack == baseAtk * 7L, "Nâng x7");
        NpcDialogueManager.handleNpcTalk(p1, 32); NpcDialogueManager.handleNpcMenuSelect(p1, 0); NpcDialogueManager.handleNpcMenuSelect(p1, 0); check(p1.gem == 50L && BlackStarEventManager.getHoldProtectionMultiplier(p1.playerId) == 7, "Đang x7 chặn x3");

        // 4. Chết mất Phù hộ (1 refresh), Namek #18, sub=2 về #28; Đổi khu rớt ngọc; Thắng 1★ (+10% SĐ) & buff 2..6★ + PvP PST
        int preDeathSent = mc1.sent.size(); p1.hp = 0L; GameWorld.clearMonkeyAndMobMeOnDeath(z111, p1);
        long deathRefreshCnt = mc1.sent.subList(preDeathSent, mc1.sent.size()).stream().filter(s -> s.cmd == 52 && s.data.length > 0 && s.data[0] == 0).count();
        int redrop1 = BlackStarEventManager.getGroundDropIdForStarZoneTest(1, 0);
        check(deathRefreshCnt == 1 && !BlackStarEventManager.isPlayerHoldingBall(p1.playerId) && BlackStarEventManager.getHoldProtectionMultiplier(p1.playerId) == 1 && p1.maxHp == baseHp && p1.pkType == 2 && redrop1 > 0, "Chết rớt ngọc & 1 refresh");
        BlackStarEventManager.tick(System.currentTimeMillis() + 1_300L); check(p1.mapId == 111 && p1.hp == 0L, "Chết #111 không tự văng 1.2s");
        p2.x = p1.x; p2.y = p1.y; p3.x = p1.x; p3.y = p1.y; p3.hp = 0L;
        NamekSkillExecutor.tryExecute(z111, p2, 18, 5, 5, DataMain.SKILLS.get(18).getLevel(5), 0, 0L, 1, p1.playerId, t0 + 2600L); check(p1.hp > 0L && p3.hp == 0L, "Namek #18 hồi sinh đồng đội");
        p1.hp = 0L; GameWorld.clearMonkeyAndMobMeOnDeath(z111, p1); TlrServerMain.handleDeathReviveAction(p1, z111, (byte) 1); check(p1.mapId == 111 && p1.pkType == 2 && p1.hp == p1.maxHp && p1.gem == 49L, "HS 1 Ngọc giữ pkType=2");
        p1.hp = 0L; GameWorld.clearMonkeyAndMobMeOnDeath(z111, p1); TlrServerMain.handleDeathReviveAction(p1, z111, (byte) 2); check(p1.mapId == BlackStarMapNpcHelper.returnMapFor(p1) && p1.pkType == 0 && p1.hp == 1L, "sub=2 về đúng Trạm Tàu");

        GameWorld.GroundDrop d1b = z111.drops.get(redrop1); p2.x = d1b.x; p2.y = d1b.y; p2.gem = 100L; MobDropPickupManager.handlePickItem(p2, redrop1);
        p2.x = 420f; NpcDialogueManager.handleNpcTalk(p2, 32); NpcDialogueManager.handleNpcMenuSelect(p2, 0); NpcDialogueManager.handleNpcMenuSelect(p2, 0);
        check(BlackStarEventManager.getHoldProtectionMultiplier(p2.playerId) == 3, "p2 Phù hộ x3");
        MapTransferManager.joinZoneAndSendMap(p2, 111, (byte) 1, p2.x, p2.y, false); int redrop1b = BlackStarEventManager.getGroundDropIdForStarZoneTest(1, 0);
        check(!BlackStarEventManager.isPlayerHoldingBall(p2.playerId) && BlackStarEventManager.getHoldProtectionMultiplier(p2.playerId) == 1 && redrop1b > 0, "Đổi khu rớt ngọc");
        p1.recalcStats(true); long p1BaseAtk = p1.attack, p2BaseAtk = p2.attack; MapTransferManager.joinZoneAndSendMap(p1, 111, (byte) 0, d1b.x, d1b.y, false);
        GameWorld.GroundDrop d1c = z111.drops.get(redrop1b); p1.x = d1c.x; p1.y = d1c.y; p1.gem = 100L; MobDropPickupManager.handlePickItem(p1, redrop1b);
        p1.x = 420f; NpcDialogueManager.handleNpcTalk(p1, 32); NpcDialogueManager.handleNpcMenuSelect(p1, 0); NpcDialogueManager.handleNpcMenuSelect(p1, 0);
        BlackStarEventManager.tick(System.currentTimeMillis() + 300_500L);
        check(!BlackStarEventManager.isPlayerHoldingBall(p1.playerId) && BlackStarEventManager.getHoldProtectionMultiplier(p1.playerId) == 1, "Thắng ngọc xóa Phù hộ");
        AsyncStoreIoExecutor.flushAllSync(3000L);
        check(p1.attack == Math.round(p1BaseAtk * 1.10) && p2.attack == Math.round(p2BaseAtk * 1.10) && Files.isRegularFile(rewardFile), "Thắng 1★ +10% SĐ cho cả Bang");
        PlayerAccount.EquipBonus eb = new PlayerAccount.EquipBonus(); long fut = System.currentTimeMillis() + 60_000L;
        BlackStarRewardStore.applyBuffMap(Map.of(1, fut, 2, fut, 3, fut, 4, fut, 5, fut, 6, fut), eb, System.currentTimeMillis());
        check(eb.pctAtk == 10 && eb.pctHp == 15 && eb.pctMp == 15 && eb.expPct == 20 && eb.goldPct == 20 && eb.critTenths == 100 && eb.reflectPct == 20, "Bộ 6 buff 1..6★ sai");

        // Test PvP PST (reflectPct=20): attacker mất HP theo sát thương thực, không tự sát <= 0
        p3.hp = p3.maxHp; p3.defense = 0L; p3.reflectPct = 20; p1.hp = 1000L;
        long dealtPvp = CombatDamageEngine.applyActorHitToPlayer(z111, p1.playerId, p1.name, p3, 500L, false, 0, System.currentTimeMillis(), false, true);
        check(dealtPvp == 500L && p1.hp == 900L, "PvP PST 20% của 500 phải phản 100 HP (hp=" + p1.hp + ")");
        p1.hp = 50L; CombatDamageEngine.applyActorHitToPlayer(z111, p1.playerId, p1.name, p3, 500L, false, 0, System.currentTimeMillis(), false, true);
        check(p1.hp == 1L, "PvP PST không được làm attacker tự sát về 0");
        p3.hp = p3.maxHp; p3.reflectPct = 90; p1.hp = 1000L; CombatDamageEngine.applyActorHitToPlayer(z111, p1.playerId, p1.name, p3, 500L, false, 0, System.currentTimeMillis(), false, true);
        check(p1.hp == 700L, "PvP PST phải khóa trần 60% (hp=" + p1.hp + ")");

        // 5. Countdown toast 30s/1s, 4p 1 toast + 7★ Phù hộ x3/x7 sạch sau thắng + 100 Ngọc (online + mail offline, tối đa 1 lần/ngày VN)
        p2.conn = null; GameWorld.getZone(111, (byte) 1).players.remove(p2);
        GameWorld.ZoneInstance z117 = GameWorld.getZone(117, (byte) 0), z117b = GameWorld.getZone(117, (byte) 1);
        MapTransferManager.joinZoneAndSendMap(p1, 117, (byte) 0, 1200f, 350f, false); p1.recalcStats(true);
        long b7Hp = p1.maxHp, b7Atk = p1.attack;
        int d7a = BlackStarEventManager.getGroundDropIdForStarZoneTest(7, 0); GameWorld.GroundDrop gd7a = z117.drops.get(d7a);
        p1.x = gd7a.x; p1.y = gd7a.y; p1.gem = 200L; MobDropPickupManager.handlePickItem(p1, d7a);
        p1.x = 420f; NpcDialogueManager.handleNpcTalk(p1, 32); NpcDialogueManager.handleNpcMenuSelect(p1, 0); NpcDialogueManager.handleNpcMenuSelect(p1, 0);
        check(p1.maxHp == b7Hp * 3L && p1.attack == b7Atk * 3L && p1.gem == 150L, "7★ Phù hộ x3 phải tăng x3 và còn 150 Ngọc");
        long t7Pick = BlackStarEventManager.getBallState(7, 0).holdStartMs;
        BlackStarEventManager.tick(t7Pick + 30_000L); check(mc1.lastToast().contains("4 phút 30 giây"), "Toast đếm ngược 30s sai: " + mc1.lastToast());
        int pre60 = mc1.sent.size(); BlackStarEventManager.tick(t7Pick + 60_000L); BlackStarEventManager.tick(t7Pick + 60_500L);
        check(mc1.sent.subList(pre60, mc1.sent.size()).stream().filter(s -> s.cmd == 9).count() == 1, "Mốc 4 phút chỉ bắn 1 toast");
        BlackStarEventManager.tick(t7Pick + 291_000L); check(mc1.lastToast().contains("còn 9 giây"), "Toast đếm ngược 1s sai: " + mc1.lastToast());
        BlackStarEventManager.tick(t7Pick + 300_500L);
        check(p1.gem == 250L && p1.maxHp == b7Hp && p1.attack == b7Atk && p1.hp == b7Hp && MailboxDataStore.getInbox(p2.playerId).size() == 1 && MailboxDataStore.getInbox(p2.playerId).get(0).items.get(0).quantity == 100, "7★ thưởng +100 Ngọc online/mail & xóa Phù hộ x3");
        MapTransferManager.joinZoneAndSendMap(p1, 117, (byte) 1, 1200f, 350f, false);
        int d7b = BlackStarEventManager.getGroundDropIdForStarZoneTest(7, 1); GameWorld.GroundDrop gd7b = z117b.drops.get(d7b);
        p1.x = gd7b.x; p1.y = gd7b.y; MobDropPickupManager.handlePickItem(p1, d7b);
        p1.x = 420f; NpcDialogueManager.handleNpcTalk(p1, 32); NpcDialogueManager.handleNpcMenuSelect(p1, 0); NpcDialogueManager.handleNpcMenuSelect(p1, 1);
        check(p1.maxHp == b7Hp * 7L && p1.attack == b7Atk * 7L && p1.gem == 150L, "7★ Phù hộ x7 phải tăng x7 và còn 150 Ngọc");
        int preDup = mc1.sent.size();
        BlackStarEventManager.tick(BlackStarEventManager.getBallState(7, 1).holdStartMs + 301_500L);
        check(p1.gem == 150L && p1.maxHp == b7Hp && p1.attack == b7Atk && p1.hp == b7Hp && mc1.sent.subList(preDup, mc1.sent.size()).stream().anyMatch(s -> s.cmd == 52 && s.data.length > 0 && s.data[0] == 0) && MailboxDataStore.getInbox(p2.playerId).size() == 1 && mc1.lastToast().contains("hôm nay rồi"), "7★ lần 2 giữ nguyên Ngọc, xóa Phù hộ x7 & gửi refresh");
        NpcDialogueManager.handleNpcTalk(p1, 32); NpcDialogueManager.handleNpcMenuSelect(p1, 1);
        check(readNpcDialogueText(mc1).contains("1 sao (+10% Sức đánh)") && readNpcDialogueText(mc1).contains("7 sao: Đã nhận 100 Ngọc xanh hôm nay"), "Thông tin hiện buff 1★ & dòng 7★");
        AdminChatCommandManager.handleChatCommand(p1, "/nrsd stop"); check(p1.mapId == BlackStarMapNpcHelper.returnMapFor(p1) && p1.pkType == 0 && !lastEventActiveSync(mc1), "/nrsd stop về Trạm Tàu & sync active=false");
    }

    private static void deleteTree(Path dir) {
        if (dir == null || !Files.exists(dir)) return;
        try (var s = Files.walk(dir)) { s.sorted(Comparator.reverseOrder()).forEach(p -> { try { Files.deleteIfExists(p); } catch (Exception ignored) {} }); } catch (Exception ignored) {}
    }
}
