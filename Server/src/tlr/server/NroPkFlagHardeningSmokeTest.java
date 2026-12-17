package tlr.server;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Smoke test khóa Bộ Cờ Ngọc Rồng, CC Bypass, #428 bonusStatPoints, Menu Ghép NR #10 & Copy sạch (<= 400 dòng).
 */
public final class NroPkFlagHardeningSmokeTest {
    private static int checks = 0;

    private NroPkFlagHardeningSmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("NRO_HARDENING_FAIL: " + msg);
        checks++;
    }

    private static PlayerAccount mkPlayer(GameWorld.ZoneInstance z, int pid, String name, int cls, float x) {
        PlayerAccount p = new PlayerAccount();
        p.username = "__nro_hard_" + pid + "__";
        p.initCharacter(name, cls);
        p.playerId = pid;
        p.level = 50;
        p.mainQuestId = 43;
        p.recalcStats(true);
        if (z != null) {
            p.mapId = z.mapId;
            p.zoneId = z.zoneId;
            z.players.add(p);
        }
        p.x = x;
        p.y = 300f;
        p.conn = new ClanSmokeTest.MockConn();
        return p;
    }

    public static int verifyAll(Path root) throws Exception {
        checks = 0;
        verifyFlagMatrixAndAssets(root);
        verifyCcBypassHardening();
        verifyExtraCcBypassAndSafeMapPk();
        verifyBook428AndBonusStatPoints(root);
        verifyStudio428AndClientHardening(root);
        verifyBabaDragonBallMenu();
        verifyCleanCopy(root);
        return checks;
    }

    private static void verifyFlagMatrixAndAssets(Path root) throws Exception {
        int[] valid = {0, 3, 4, 5, 6, 7, 8, 9, 10};
        for (int f : valid) check(NroPkFlagHelper.isSelectableFlag(f), "Phải cho phép chọn cờ " + f);
        for (int bad : new int[]{1, 2, -1, 11}) check(!NroPkFlagHelper.isSelectableFlag(bad), "Phải chặn spoof cờ " + bad);

        GameWorld.ZoneInstance z2 = GameWorld.getZone(2, (byte) 0);
        PlayerAccount a = mkPlayer(z2, 97101, "FlagTesterA", 1, 400f);
        PlayerAccount b = mkPlayer(z2, 97102, "FlagTesterB", 2, 430f);
        try {
            for (int f : valid) {
                a.lastPkFlagChangeMs = 0L;
                SurvivalPkGuardHelper.handlePkTypeChange(a, f);
                check(a.pkType == (byte) f, "Đổi sang cờ hợp lệ " + f + " thất bại");
            }
            for (int bad : new int[]{1, 2, -1, 11}) {
                a.pkType = NroPkFlagHelper.FLAG_BLUE;
                SurvivalPkGuardHelper.handlePkTypeChange(a, bad);
                check(a.pkType == NroPkFlagHelper.FLAG_BLUE, "Spoof cờ " + bad + " phải bị chặn");
            }

            long now = System.currentTimeMillis();
            a.clanId = 0; b.clanId = 0;
            a.pkType = 0; b.pkType = 3;
            check(!NroPkFlagHelper.canFlagsAttack(2, (byte) 0, (byte) 3) && !CombatDamageEngine.canPlayerAttackPlayer(a, b, now), "0 vs 3 phải = false");
            a.pkType = 0; b.pkType = 4;
            check(!NroPkFlagHelper.canFlagsAttack(2, (byte) 0, (byte) 4) && !CombatDamageEngine.canPlayerAttackPlayer(a, b, now), "0 vs 4 phải = false");
            a.pkType = 3; b.pkType = 3;
            check(NroPkFlagHelper.canFlagsAttack(2, (byte) 3, (byte) 3) && CombatDamageEngine.canPlayerAttackPlayer(a, b, now), "3 vs 3 phải = true");
            a.pkType = 3; b.pkType = 4;
            check(NroPkFlagHelper.canFlagsAttack(2, (byte) 3, (byte) 4) && CombatDamageEngine.canPlayerAttackPlayer(a, b, now), "3 vs 4 phải = true");
            a.pkType = 4; b.pkType = 4;
            check(!NroPkFlagHelper.canFlagsAttack(2, (byte) 4, (byte) 4) && !CombatDamageEngine.canPlayerAttackPlayer(a, b, now), "4 vs 4 phải = false");
            a.pkType = 4; b.pkType = 5;
            check(NroPkFlagHelper.canFlagsAttack(2, (byte) 4, (byte) 5) && CombatDamageEngine.canPlayerAttackPlayer(a, b, now), "4 vs 5 phải = true");

            // Cùng Bang miễn đánh trên map thường (kể cả 3 vs 3 và 4 vs 5); NRSD #111 khác Bang vẫn đánh, cùng Bang miễn
            Path tmpClan = Files.createTempDirectory("tlr_flag_clan_");
            try {
                ClanDataStore.setStoreDirForTest(tmpClan, false);
                a.gem = 500L;
                ClanManager.createClan(a, "FlagAlly", 1);
                ClanDataStore.ClanRecord c = ClanManager.getPlayerClan(a);
                ClanJoinInviteService.requestJoinClan(b, c.id);
                ClanJoinInviteService.reviewJoinRequest(a, b.playerId, true);
                a.pkType = 3; b.pkType = 3;
                check(!CombatDamageEngine.canPlayerAttackPlayer(a, b, now), "Cùng Bang cờ 3 vs 3 phải = false");
                a.pkType = 4; b.pkType = 5;
                check(!CombatDamageEngine.canPlayerAttackPlayer(a, b, now), "Cùng Bang cờ 4 vs 5 phải = false");
                a.mapId = 111; b.mapId = 111; a.pkType = 2; b.pkType = 2;
                check(!CombatDamageEngine.canPlayerAttackPlayer(a, b, now), "NRSD cùng Bang phải = false");
                ClanMembershipService.leaveClan(b);
                check(CombatDamageEngine.canPlayerAttackPlayer(a, b, now), "NRSD khác Bang phải = true");
                ClanMembershipService.disbandClan(a);
            } finally {
                ClanDataStore.setStoreDirForTest(null, false);
                try (var st = Files.walk(tmpClan)) { st.sorted(Comparator.reverseOrder()).forEach(f -> { try { Files.deleteIfExists(f); } catch (Exception ignored) {} }); }
                ClanDataStore.loadAll();
            }

            PlayerAccount boss = new PlayerAccount();
            boss.isBoss = true; boss.playerId = BossRuntime.BOSS_PLAYER_ID_BASE + 1; boss.pkType = 3;
            a.mapId = 2; a.pkType = 0;
            check(NroSkillPvpHelper.isHostilePk(a, boss, now), "Người tắt cờ 0 vẫn phải đánh được Boss pkType=3");
        } finally {
            z2.players.removeAll(Arrays.asList(a, b));
        }

        Path nroUiDir = root.resolve("Assets_Game/07_Giao_Dien_He_Thong/04_Giao_Dien_NRO");
        for (int ic = 750060; ic <= 750068; ic++) {
            check(Files.isRegularFile(nroUiDir.resolve(ic + ".png")), "Thiếu icon cờ NRO " + ic + ".png");
        }
        Path cli = root.resolve("Client/patch_src");
        String anvSrc = Files.readString(cli.resolve("anv.java"), StandardCharsets.UTF_8);
        String anwSrc = Files.readString(cli.resolve("anw.java"), StandardCharsets.UTF_8);
        String abnSrc = Files.readString(cli.resolve("abn.java"), StandardCharsets.UTF_8);
        String abjSrc = Files.readString(cli.resolve("abj.java"), StandardCharsets.UTF_8);
        String anfSrc = Files.readString(cli.resolve("anf.java"), StandardCharsets.UTF_8);
        String cFlagSrc = Files.readString(cli.resolve("NroPkFlagHelper.java"), StandardCharsets.UTF_8);
        String tipSrc = Files.readString(cli.resolve("ExtendedEquipTooltipHelper.java"), StandardCharsets.UTF_8);
        check(anvSrc.contains("NroPkFlagHelper.iconIdForPkType") && anwSrc.contains("SELECTABLE_FLAGS")
            && anwSrc.contains("pad(6.0f)") && anfSrc.contains("setSize(192.0f, 192.0f)"), "anv/anw/anf bảng cờ 3x3 192x192 chưa đúng");
        check(abnSrc.contains("NroPkFlagHelper.overheadIconId") && abjSrc.contains("NroPkFlagHelper.canAttackPlayer(me, other)")
            && cFlagSrc.contains("SELECTABLE_FLAGS"), "abn/abj/NroPkFlagHelper thiếu nối cờ NRO");
        check(tipSrc.contains("CONSIGNMENT_SKIN_ONLY_LINE") && tipSrc.contains("isSkinConsignmentOnly")
            && tipSrc.contains("Ký gửi Ngọc tại Siêu Thị"), "Tooltip thiếu dòng Ký gửi Ngọc cho skin khóa");
    }

    private static void verifyCcBypassHardening() throws Exception {
        GameWorld.ZoneInstance z2 = GameWorld.getZone(2, (byte) 0);
        WorldConfig.WaypointSpec wp = WorldConfig.MAP_WAYPOINTS.getOrDefault(2, List.of()).stream()
            .filter(w -> w.toMapId == 3).findFirst().orElse(WorldConfig.MAP_WAYPOINTS.get(2).get(0));
        PlayerAccount p = mkPlayer(z2, 97103, "CcTester", 3, wp.x);
        ClanSmokeTest.MockConn mc = (ClanSmokeTest.MockConn) p.conn;
        BossAiManager.BossRuntime rt = BossAiManager.getRuntimeByWorldBossId(WorldConfig.WORLD_BOSSES.get(0).id);
        byte oSt = rt.state, oPk = rt.actor.pkType; int oMap = rt.actor.mapId, oZone = rt.actor.zoneId;
        long oHp = rt.actor.hp;
        try {
            rt.state = BossRuntime.STATE_ACTIVE; rt.actor.pkType = 3; rt.actor.mapId = 2; rt.actor.zoneId = 0; rt.actor.hp = 1000L;
            long[] ccTypes = {0L, 1L, 2L}; // 0: blind, 1: sleep, 2: bind
            for (long mode : ccTypes) {
                long until = System.currentTimeMillis() + 5000L;
                p.blindUntilMs = (mode == 0L) ? until : 0L;
                p.sleepUntilMs = (mode == 1L) ? until : 0L;
                p.bindUntilMs = (mode == 2L) ? until : 0L;
                p.mapId = 2; p.zoneId = 0; p.x = wp.x; p.y = wp.y; p.lastMapChangeMs = 0L;

                TlrServerMain.handleZoneChange(p, (byte) 1);
                check(p.zoneId == 0 && mc.lastToast().contains("khống chế"), "CC mode=" + mode + " phải chặn đổi khu");
                check(!SpaceportCapsuleManager.canUseShip(p) && mc.lastToast().contains("khống chế"), "CC mode=" + mode + " phải chặn canUseShip");
                p.shipMenu = Collections.singletonList(new int[]{0, 3, 0, 0});
                SpaceportCapsuleManager.handleSpaceshipTravel(p, 0);
                check(p.mapId == 2, "CC mode=" + mode + " phải chặn handleSpaceshipTravel");
                check(!MapTransferManager.tryUseWaypoint(p, wp, false) && p.mapId == 2, "CC mode=" + mode + " phải chặn tryUseWaypoint");
                MapTransferManager.handleAvoidBossEscape(p);
                check(p.zoneId == 0, "CC mode=" + mode + " phải chặn handleAvoidBossEscape");
            }
            p.blindUntilMs = 0L; p.sleepUntilMs = 0L; p.bindUntilMs = 0L; p.lastMapChangeMs = 0L;
            check(SpaceportCapsuleManager.canUseShip(p), "Hết CC phải dùng được Tàu/Capsule");
            MapTransferManager.handleAvoidBossEscape(p);
            check(p.zoneId != 0, "Hết CC phải Né Boss sang khu khác được");
            p.lastMapChangeMs = 0L; p.x = wp.x; p.y = wp.y;
            check(MapTransferManager.tryUseWaypoint(p, wp, false) && p.mapId == wp.toMapId, "Hết CC phải qua waypoint bình thường");
        } finally {
            rt.state = oSt; rt.actor.pkType = oPk; rt.actor.mapId = oMap; rt.actor.zoneId = oZone; rt.actor.hp = oHp;
            MapTransferManager.removeFromCurrentZone(p, (byte) 0);
            z2.players.remove(p);
        }
    }

    private static void verifyBook428AndBonusStatPoints(Path root) throws Exception {
        PlayerAccount p = mkPlayer(null, 97104, "Book428Tester", 1, 300f);
        p.level = 1; p.recalcStats(true);
        ClanSmokeTest.MockConn mc = (ClanSmokeTest.MockConn) p.conn;
        check(p.getFreeStatPoints() == 10 && p.getFreeSkillPoints() == 1 && p.bonusStatPoints == 0, "Lv.1 mặc định phải có 10 tiềm năng & 1 điểm kỹ năng");
        p.bagItems[0] = new PlayerAccount.ItemInst(207, 1);
        ItemUseManager.useConsumable(p, 0, 1);
        check(p.bagItems[0] == null && p.bonusStatPoints == 10 && p.masterPotBooksUsed == 1
            && p.getFreeStatPoints() == 20 && p.skillPoints == 1 && p.tiemNang == 20
            && mc.lastToast().contains("vĩnh viễn"), "Dùng #207 phải tăng +10 bonusStatPoints (free=20, skillPts=1)");

        GameWorld.handleUpgradePotential(p, 1 * 1000 + 10);
        GameWorld.handleUpgradePotential(p, 3 * 1000 + 2);
        check(p.getFreeStatPoints() == 8, "Sau cộng 12 điểm (10 gốc + 2 sách) phải còn 8 điểm");

        p.bagItems[0] = new PlayerAccount.ItemInst(235, 1);
        ItemUseManager.useConsumable(p, 0, 1);
        check(p.bonusStatPoints == 10 && p.masterPotBooksUsed == 1 && p.allocHpPts == 0 && p.allocSdPts == 0 && p.getFreeStatPoints() == 20,
            "Tẩy điểm #235 phải hoàn đủ 20 điểm & giữ nguyên bonusStatPoints=10");

        PetManager.grantOrReplaceDisciple(p, false, false);
        p.bagItems[0] = new PlayerAccount.ItemInst(428, 1);
        ItemUseManager.useConsumable(p, 0, 1);
        check(p.bagItems[0] == null && p.pet.bonusStatPoints == 10 && p.pet.potBooksUsed == 1
            && PlayerAccount.getPetFreeStatPoints(p.pet) == 20, "Dùng #428 phải tăng +10 bonusStatPoints cho Đệ tử");

        Path prevSaveDir = PlayerAccount.saveDir;
        Path tmpSave = Files.createTempDirectory("tlr_book428_save_");
        try {
            PlayerAccount.saveDir = tmpSave;
            check(p.saveImmediate(), "Lưu JSON tạm phải thành công");
            PlayerAccount loaded = PlayerAccount.loadFromJson(tmpSave.resolve(p.username + ".json"));
            check(loaded != null && loaded.bonusStatPoints == 10 && loaded.masterPotBooksUsed == 1 && loaded.getFreeStatPoints() == 20
                && loaded.pet != null && loaded.pet.bonusStatPoints == 10 && loaded.pet.potBooksUsed == 1,
                "Đọc lại JSON phải bảo toàn bonusStatPoints=10 cho Sư phụ & Đệ tử");
        } finally {
            PlayerAccount.saveDir = prevSaveDir;
            try (var st = Files.walk(tmpSave)) { st.sorted(Comparator.reverseOrder()).forEach(f -> { try { Files.deleteIfExists(f); } catch (Exception ignored) {} }); }
        }
        String questSrc = Files.readString(root.resolve("Server/src/tlr/server/StoryQuestProgressHandler.java"), StandardCharsets.UTF_8);
        check(!questSrc.contains("p.skillPoints +="), "StoryQuestProgressHandler phải xóa dead-code p.skillPoints +=");
    }

    private static void verifyBabaDragonBallMenu() throws Exception {
        PlayerAccount p = mkPlayer(null, 97105, "BabaMenuTester", 1, 500f);
        p.mapId = 28;
        ClanSmokeTest.MockConn mc = (ClanSmokeTest.MockConn) p.conn;
        String[] subLabels = {"Ghép Ngọc Rồng Thường", "Ghép Ngọc Rồng Sao Đen", "Ghép Ngọc Rồng Namếc"};
        int[] expectedCmds = {66, 97, 106};
        for (int i = 0; i < subLabels.length; i++) {
            NpcDialogueManager.handleNpcTalk(p, ForgeSystem.NPC_BABA);
            List<String> mainOpts = Arrays.asList(p.lastNpcMenuOpts);
            check(mainOpts.contains("Ghép Ngọc Rồng"), "Menu chính Bà Hạt Mít thiếu Ghép Ngọc Rồng");
            NpcDialogueManager.handleNpcMenuSelect(p, mainOpts.indexOf("Ghép Ngọc Rồng"));
            check(Arrays.equals(p.lastNpcMenuOpts, new String[]{"Ghép Ngọc Rồng Thường", "Ghép Ngọc Rồng Sao Đen", "Ghép Ngọc Rồng Namếc", "Đóng"}),
                "Menu con Ghép Ngọc Rồng sai danh sách nút");
            mc.sent.clear();
            NpcDialogueManager.handleNpcMenuSelect(p, i);
            int cmd = expectedCmds[i];
            check(mc.sent.stream().anyMatch(s -> s.cmd == cmd), "Chọn '" + subLabels[i] + "' phải gửi gói cmd=" + cmd);
        }
    }

    private static void verifyCleanCopy(Path root) throws Exception {
        String bsSrc = Files.readString(root.resolve("Server/src/tlr/server/BlackStarEventManager.java"), StandardCharsets.UTF_8);
        String hubSrc = Files.readString(root.resolve("Server/src/tlr/server/HubWorldManager.java"), StandardCharsets.UTF_8);
        String mainSrc = Files.readString(root.resolve("Server/src/tlr/server/TlrServerMain.java"), StandardCharsets.UTF_8);
        String webJs = Files.readString(root.resolve("WebPortal/app.js"), StandardCharsets.UTF_8);
        String gitignore = Files.readString(root.resolve(".gitignore"), StandardCharsets.UTF_8);
        check(!bsSrc.contains("về Đảo Kame") && !bsSrc.contains("tại Đảo Kame") && bsSrc.contains("Trạm tàu vũ trụ"), "BlackStarEventManager còn hardcode Đảo Kame");
        check(!hubSrc.contains("Thẻ Tạo Bang") && hubSrc.contains("100/300/800 Ngọc"), "HubWorldManager còn nhắc Thẻ Tạo Bang");
        check(!mainSrc.contains("SV Promax") && mainSrc.contains("máy chủ Chiến Binh Rồng"), "TlrServerMain còn text SV Promax");
        check(!webJs.contains("maps ?? 71"), "WebPortal/app.js còn fallback maps 71 cũ");
        check(gitignore.contains("Server/data/ranking_title_payout.json"), ".gitignore thiếu Server/data/ranking_title_payout.json");
    }

    private static boolean hasPkSyncZero(ClanSmokeTest.MockConn mc, int playerId) throws IOException {
        ClanSmokeTest.SentPkt p79 = mc.lastCmdSub(79, 3);
        if (p79 == null || p79.data.length < 6) return false;
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(p79.data))) {
            return in.readByte() == 3 && in.readInt() == playerId && in.readByte() == 0;
        }
    }

    private static void verifyExtraCcBypassAndSafeMapPk() throws Exception {
        Path tmpBs = Files.createTempDirectory("tlr_nro_hard_bs_");
        PlayerAccount p = mkPlayer(null, 97106, "CcSafeTester", 1, 500f);
        ClanSmokeTest.MockConn mc = (ClanSmokeTest.MockConn) p.conn;
        try {
            BlackStarEventManager.setStorageFileForTest(tmpBs.resolve("bs.json"));
            BlackStarEventManager.startEventForTest(System.currentTimeMillis());

            p.mapId = 111; p.zoneId = 0; p.hp = p.maxHp; p.blindUntilMs = System.currentTimeMillis() + 5000L;
            p.lastNpcId = 32; p.lastNpcMenuOpts = new String[]{"Về Trạm tàu", "Đóng"};
            check(BlackStarMapNpcHelper.tryHandleNpcMenuSelect(p, 32, "Về Trạm tàu") && p.mapId == 111 && mc.lastToast().contains("khống chế"),
                "CC phải chặn Về Trạm tàu");

            p.mapId = BlackStarMapNpcHelper.RETURN_MAP_ID; p.x = BlackStarMapNpcHelper.KAME_NPC_X; p.lastMapChangeMs = 0L;
            p.blindUntilMs = 0L; p.sleepUntilMs = System.currentTimeMillis() + 5000L; mc.sent.clear();
            BlackStarMapNpcHelper.enterStarFromShipMenu(p, 1);
            check(p.mapId == BlackStarMapNpcHelper.RETURN_MAP_ID && mc.lastToast().contains("khống chế"),
                "CC phải chặn enterStarFromShipMenu");

            p.mapId = 19; p.zoneId = 0; p.sleepUntilMs = 0L; p.bindUntilMs = System.currentTimeMillis() + 5000L; mc.sent.clear();
            check(!DoanhTraiDungeon.openOrEnter(p) && mc.lastToast().contains("khống chế"), "CC phải chặn DoanhTraiDungeon.openOrEnter");

            p.mapId = 38; p.zoneId = 1; p.lastNpcId = 35; p.lastNpcMenuOpts = new String[]{"Rời Phó bản", "Đóng"}; mc.sent.clear();
            NpcDialogueManager.handleNpcMenuSelect(p, 0);
            check(p.mapId == 38 && mc.lastToast().contains("khống chế"), "CC phải chặn nút Rời Phó bản");
            DoanhTraiDungeon.leaveDungeon(p, "system_evict");
            check(p.mapId == DoanhTraiDungeon.ENTRY_NPC_MAP_ID, "Hệ thống leaveDungeon không được bị CC chặn");

            p.mapId = 79; p.zoneId = 0; p.bindUntilMs = 0L; p.blindUntilMs = System.currentTimeMillis() + 5000L; mc.sent.clear();
            check(!ClanHallInstanceManager.enterClanHall(p) && mc.lastToast().contains("khống chế"), "CC phải chặn ClanHallInstanceManager.enterClanHall");

            p.blindUntilMs = 0L;
            MapTransferManager.joinZoneAndSendMap(p, 2, (byte) 0, 500f, 300f, false);
            p.pkType = 3; mc.sent.clear();
            MapTransferManager.joinZoneAndSendMap(p, 8, (byte) 0, 500f, 300f, false);
            check(p.mapId == 8 && p.pkType == 0 && hasPkSyncZero(mc, p.playerId), "Safe Map #8 phải hạ pkType=0 và gửi cmd=79 sub=3");
            MapTransferManager.joinZoneAndSendMap(p, 2, (byte) 0, 500f, 300f, false);
            p.pkType = 4; mc.sent.clear();
            MapTransferManager.joinZoneAndSendMap(p, 79, (byte) 0, 500f, 300f, false);
            check(p.mapId == 79 && p.pkType == 0 && hasPkSyncZero(mc, p.playerId), "Safe Map #79 phải hạ pkType=0 và gửi cmd=79 sub=3");
        } finally {
            MapTransferManager.removeFromCurrentZone(p, (byte) 0);
            for (int m : BlackStarEventManager.EVENT_MAP_BY_STAR) if (m > 0) for (byte zi = 0; zi < BlackStarMapNpcHelper.BLACK_STAR_ZONES; zi++) {
                GameWorld.ZoneInstance zm = GameWorld.getZone(m, zi);
                if (zm != null) { zm.players.remove(p); zm.drops.clear(); }
            }
            BlackStarEventManager.setStorageFileForTest(null);
            try (var st = Files.walk(tmpBs)) { st.sorted(Comparator.reverseOrder()).forEach(f -> { try { Files.deleteIfExists(f); } catch (Exception ignored) {} }); }
        }
    }

    private static void verifyStudio428AndClientHardening(Path root) throws Exception {
        PlayerAccount ov = mkPlayer(null, 97107, "Book428Clamp", 1, 300f);
        ov.level = 1; ov.bonusStatPoints = 200_000; ov.ensureNroStatsMigrated();
        check(ov.bonusStatPoints == PlayerAccount.MAX_BONUS_STAT_POINTS && ov.getFreeStatPoints() == 10 + PlayerAccount.MAX_BONUS_STAT_POINTS,
            "bonusStatPoints phải kẹp trần 100,000");

        String uname = "__nro_studio_428__";
        PlayerAccount sp = mkPlayer(null, 97108, "Studio428", 1, 300f);
        sp.username = uname; sp.level = 10; sp.bonusStatPoints = 5; sp.allocHpPts = 105; sp.recalcStats(true);
        PlayerAccount.ACCOUNTS.put(uname, sp);
        try {
            String okRaw = StudioAccountApiHandler.applyHotReloadBody("{\"username\":\"" + uname + "\",\"level\":10,\"allocHpPts\":105}");
            JsonValue okRes = new JsonReader().parse(okRaw);
            check(okRes != null && okRes.getBoolean("ok", false) && okRes.get("account") != null
                && okRes.get("account").getInt("bonusStatPoints", -1) == 5,
                "Studio hot-reload phải chấp nhận alloc==lv*10+5 và trả bonusStatPoints=5");
            JsonValue errRes = new JsonReader().parse(
                StudioAccountApiHandler.applyHotReloadBody("{\"username\":\"" + uname + "\",\"level\":10,\"allocHpPts\":106}"));
            check(errRes != null && !errRes.getBoolean("ok", true), "Vượt quá lv*10+bonusStatPoints phải trả lỗi");
        } finally {
            PlayerAccount.ACCOUNTS.remove(uname);
        }

        Path cli = root.resolve("Client/patch_src");
        String bfSrc = Files.readString(cli.resolve("BagForgeFilterHelper.java"), StandardCharsets.UTF_8);
        int bfStart = bfSrc.indexOf("buildFilter");
        int rIdx = bfSrc.indexOf("case r:", bfStart), vIdx = bfSrc.indexOf("case v:", bfStart), sIdx = bfSrc.indexOf("case s:", bfStart);
        check(bfStart > 0 && rIdx > bfStart && vIdx > rIdx && sIdx > vIdx, "BagForgeFilterHelper thiếu case r/v/s");
        String rBlock = bfSrc.substring(rIdx, vIdx), vBlock = bfSrc.substring(vIdx, sIdx);
        check(rBlock.contains("289") && rBlock.contains("295") && vBlock.contains("389") && vBlock.contains("394"),
            "BagForgeFilterHelper thiếu dải 289..295 ở case r hoặc 389..394 ở case v");

        String stageSrc = Files.readString(cli.resolve("UiStageLayerPipeline.java"), StandardCharsets.UTF_8);
        int rankStart = stageSrc.indexOf("private static int rankAnf");
        int rankEnd = stageSrc.indexOf("private static int rankStage", rankStart);
        String rankBody = stageSrc.substring(rankStart, rankEnd);
        check(rankBody.contains("actor instanceof anw") && rankBody.contains("Z12_FLOATING_HUD_MARQUEE * 10 + 1")
            && rankBody.indexOf("actor instanceof anw") < rankBody.indexOf("actor instanceof anr"),
            "UiStageLayerPipeline phải xếp anw trên anr trong rankAnf");

        String flagSrc = Files.readString(cli.resolve("NroPkFlagHelper.java"), StandardCharsets.UTF_8);
        check(flagSrc.contains("public static boolean isPkSafeMap(int mapId)") && flagSrc.contains("isPkSafeMap(map.j)"),
            "Client NroPkFlagHelper thiếu isPkSafeMap");

        String itemUseSrc = Files.readString(root.resolve("Server/src/tlr/server/ItemUseManager.java"), StandardCharsets.UTF_8);
        int idx275 = itemUseSrc.indexOf("tpl.id == 275");
        check(idx275 > 0 && itemUseSrc.substring(idx275, idx275 + 600).contains("isCrowdControlled("),
            "ItemUseManager nhánh #275 thiếu check isCrowdControlled");
    }
}
