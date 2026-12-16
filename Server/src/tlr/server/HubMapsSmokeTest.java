package tlr.server;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Kiểm thử hồi quy 6 Map Hub An Toàn (#76..#81), Đảo Kame 0 quái + Ốc #10,
 * NPC Siêu Thị (#37 Uron, #38 Ký Gửi, #28 Vòng Quay, #29 Quản Lý Bang),
 * Omega Shenron (#32) ở 3 Trạm Tàu & luật Safe Zone >= 500px quanh NPC (<= 175 dòng).
 */
public final class HubMapsSmokeTest {
    private static int checks = 0;

    private HubMapsSmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("HUB_MAPS_SMOKE_FAIL: " + msg);
        checks++;
    }

    public static int verifyAll(Path rootDir) throws Exception {
        checks = 0;
        check(FeatureFlags.ENABLE_HUB_MAPS, "FeatureFlags.ENABLE_HUB_MAPS phải được bật");

        // 1. Đủ 13 Map Hub (#76..#88) với kích thước, mặt đất, 0 quái tấn công & bộ ảnh 13 gói (91 PNG < 2 MB)
        int[][] hubDims = {
            {76, 2560, 1360, 240}, {77, 2560, 1360, 240}, {78, 2560, 1360, 240},
            {79, 3000, 1520, 250}, {80, 2560, 1360, 250}, {81, 2560, 1360, 270},
            {82, 2560, 1360, 250}, {83, 2560, 1360, 250}, {84, 2560, 1360, 250},
            {85, 2560, 1360, 250}, {86, 2560, 1360, 250}, {87, 2560, 1360, 250},
            {88, 2560, 1360, 207}
        };
        for (int[] h : hubDims) {
            DataMain.MapDef md = DataMain.MAPS.get(h[0]);
            check(md != null && md.pixelW == h[1] && md.pixelH == h[2],
                "Sai kích thước Map Hub #" + h[0]);
            check(Math.abs(md.findGroundY(h[1] * 0.5f) - h[3]) <= 2f,
                "Sai cao độ sàn Map Hub #" + h[0] + " (thực tế=" + md.findGroundY(h[1] * 0.5f) + ")");
            List<WorldConfig.MobSpawnSpec> mobs = WorldConfig.MAP_MOBS.getOrDefault(h[0], List.of());
            boolean hasHostile = mobs.stream().anyMatch(m -> m.mobTemplateId != 20 && m.mobTemplateId != 95);
            check(!hasHostile, "Map Hub #" + h[0] + " không được có quái tấn công!");
        }
        String[][] assetDirs = {
            {"076_Tram_Tau_Vu_Tru", "6076"}, {"077_Tram_Tau_Namek", "6077"}, {"078_Tram_Tau_Xayda", "6078"},
            {"079_Sieu_Thi", "6079"}, {"080_Can_Cu_Tuong_Lai", "6080"}, {"081_Doanh_Trai_Ma_Gioi", "6081"},
            {"082_Tram_Dap_Cold", "6082"}, {"083_Tram_Dap_Vampa", "6083"}, {"084_Hang_Tru_An_Namek", "6084"},
            {"085_Tien_Don_Kanassa", "6085"}, {"086_Phong_Tap_Thoi_Gian", "6086"},
            {"087_Hanh_Tinh_Than_Huy_Diet", "6087"}, {"088_Doanh_Trai_Bang_Hoi", "6088"}
        };
        Path mapAssets = rootDir.resolve("Assets_Game").resolve("06_Ban_Do_Map");
        for (String[] ad : assetDirs) {
            Path dir = mapAssets.resolve(ad[0]);
            for (int i = 1; i <= 7; i++) {
                Path png = dir.resolve(String.format("%s%02d.png", ad[1], i));
                check(Files.isRegularFile(png) && Files.size(png) < 2_097_152L,
                    "Thiếu hoặc vượt 2MB: " + png.getFileName());
            }
        }

        // 2. #28 Đảo Kame sạch 0 quái (có #10, #7, #30 Turtle, #25 Satan; KHÔNG còn #32 Omega) & #10 Sông Naoki có Ốc mượn hồn #91
        check(WorldConfig.MAP_MOBS.getOrDefault(28, List.of()).isEmpty(), "#28 Đảo Kame phải sạch 0 quái");
        check(hasNpc(28, 10) && hasNpc(28, 7) && hasNpc(28, 30) && hasNpc(28, 25) && !hasNpc(28, 32),
            "#28 Đảo Kame phải có #10/#7/#30/#25 và chuyển #32 sang 3 Trạm Tàu");
        long snailCount = WorldConfig.MAP_MOBS.getOrDefault(10, List.of()).stream()
            .filter(m -> m.mobTemplateId == 91).count();
        check(snailCount >= 4, "#10 Sông Naoki phải có >= 4 Ốc mượn hồn (#91) cho NV 8");

        // 3. 3 Trạm Tàu (#76/#77/#78) đều có Kỹ sư (#11/#12/#13) + Omega Shenron (#32) + cổng nối 3 Làng + chuyến bay sang Siêu Thị
        int[][] ports = {{76, 8, 11}, {77, 3, 12}, {78, 13, 13}};
        for (int[] pt : ports) {
            check(hasNpc(pt[0], pt[2]) && hasNpc(pt[0], 32), "Trạm tàu #" + pt[0] + " thiếu kỹ sư hoặc Omega #32");
            check(hasPortal(pt[1], pt[0]) && hasPortal(pt[0], pt[1]), "Thiếu cổng 2 chiều giữa Làng #" + pt[1] + " và Trạm #" + pt[0]);
            check(!hasNpc(pt[1], pt[2]), "Kỹ sư #" + pt[2] + " phải chuyển khỏi Làng #" + pt[1] + " vào Trạm #" + pt[0]);
        }
        PlayerAccount p = new PlayerAccount();
        p.initCharacter("HubSmoke", 4);
        p.mainQuestId = 8; p.mapId = 76; p.zoneId = 0; p.x = 760f; p.y = 308f;
        List<int[]> shipRows = new ArrayList<>();
        List<String> shipLabels = new ArrayList<>();
        SpaceportCapsuleManager.buildStarterSpaceportMenu(p, shipRows, shipLabels);
        check(shipRows.stream().anyMatch(r -> r[1] == 79), "Menu bay Trạm Tàu phải có tuyến sang #79 Siêu Thị");

        // 4. #79 Siêu Thị đủ 10 NPC + đổi tên chuẩn trong version_map + menu hoạt động
        check("Uron".equals(DataMain.NPCS.get(37).name) && "Ký Gửi".equals(DataMain.NPCS.get(38).name)
            && "Vòng Quay".equals(DataMain.NPCS.get(28).name) && "Quản Lý Bang".equals(DataMain.NPCS.get(29).name),
            "Sai tên NPC Siêu Thị trong version_map");
        for (int nid : new int[]{11, 4, 5, 6, 10, 25, 37, 38, 28, 29}) {
            check(hasNpc(79, nid), "#79 Siêu Thị thiếu NPC #" + nid);
        }
        p.mapId = 79;
        NpcDialogueManager.handleNpcTalk(p, 37);
        check(p.lastNpcMenuOpts != null && p.lastNpcMenuOpts.length >= 2 && "Cửa hàng Uron".equals(p.lastNpcMenuOpts[0]), "Uron mở menu Cửa hàng Uron");
        NpcDialogueManager.handleNpcTalk(p, 38);
        check(p.lastNpcMenuOpts != null && "Ký gửi đồ".equals(p.lastNpcMenuOpts[0]), "Ký Gửi mở menu Chợ Ký Gửi");
        NpcDialogueManager.handleNpcTalk(p, 28);
        check(p.lastNpcMenuOpts != null && "Vòng quay may mắn".equals(p.lastNpcMenuOpts[0]), "Vòng Quay mở menu Vòng quay may mắn");
        NpcDialogueManager.handleNpcTalk(p, 29);
        check(p.lastNpcMenuOpts != null && p.lastNpcMenuOpts.length >= 4, "Quản Lý Bang mở menu dịch vụ Bang Hội");

        // 5. #80 Căn Cứ Tương Lai -> #20 & #81 Doanh Trại Ma Giới -> #72
        check(hasPortal(80, 20) && hasPortal(20, 80) && hasNpc(80, 41) && hasNpc(80, 19) && !hasNpc(20, 41) && !hasNpc(20, 19),
            "#80 Căn Cứ Tương Lai phải chứa Trunks/Launch và nối #20");
        long dummy80 = WorldConfig.MAP_MOBS.getOrDefault(80, List.of()).stream().filter(m -> m.mobTemplateId == 95).count();
        check(dummy80 == 2, "#80 Căn Cứ Tương Lai phải có 2 Máy đo lực đấm (#95)");
        check(hasPortal(81, 72) && hasPortal(72, 81) && hasNpc(81, 42) && !hasNpc(72, 42),
            "#81 Doanh Trại Ma Giới phải chứa Shin #42 và nối #72");

        // 5b. 7 Hub Mở Rộng (#82..#88): Cold, Vampa, Hang Namek, Kanassa, Phòng Tập Thời Gian, Beerus & Doanh Trại Bang
        check(hasPortal(82, 54) && hasPortal(54, 82) && hasNpc(82, 13) && hasNpc(82, 36) && !hasNpc(54, 13) && !hasNpc(54, 36),
            "#82 Trạm Đáp Hành Tinh Cold phải chứa Tàu #13 + Suno #36 và nối #54");
        check(!WorldRegions.isColdMap(82) && WorldRegions.isColdMap(54),
            "#82 Trạm Đáp Cold phải ấm áp (không debuff lạnh) còn #54 Làng Jingle giữ debuff lạnh -50%");
        check(hasPortal(83, 60) && hasPortal(60, 83) && hasNpc(83, 34) && hasNpc(83, 33) && !hasNpc(60, 34) && !hasNpc(63, 33),
            "#83 Trạm Đáp Vampa phải chứa Cheelai #34 + Lemo #33 và nối #60");
        check(WorldRegions.isEndgameExpansionMap(83) && WorldRegions.isEndgameExpansionMap(85),
            "#83 Vampa và #85 Kanassa phải nằm trong khóa Endgame Expansion");
        check(hasPortal(2, 84) && hasPortal(84, 2) && hasPortal(84, 23) && hasPortal(23, 84) && !hasPortal(2, 23),
            "#84 Hang Trú Ẩn Namek phải nối 2 chiều #2 <-> #84 <-> #23");
        check(hasNpc(84, 4) && hasNpc(84, 5), "#84 Hang Trú Ẩn Namek phải có Bulma #4 và Dende #5");
        check(hasPortal(85, 49) && hasPortal(49, 85) && hasNpc(85, 34) && hasNpc(85, 31) && !hasNpc(49, 34),
            "#85 Tiền Đồn Kanassa phải chứa Cheelai #34 + Bardock #31 và nối #49");
        check(hasPortal(86, 18) && hasNpc(86, 17) && countDummies(86) == 3,
            "#86 Phòng Tập Thời Gian phải có Mr. Popo #17, 3 Máy đo lực đấm và cổng về #18");
        check(hasNpc(87, 43) && countDummies(87) == 2,
            "#87 Hành Tinh Thần Hủy Diệt phải có Whis #43 và 2 Máy đo lực đấm");
        check(hasPortal(88, 79) && hasNpc(88, 29) && !hasNpc(88, 23) && countDummies(88) == 3,
            "#88 Doanh Trại Bang Hội phải có Quản Lý Bang #29, 3 Máy đo lực đấm, cổng về #79 và không đặt #23");

        // Kiểm thử luồng di chuyển thực tế qua NPC cho #86, #87, #88 & cổng khóa Q12/Q33
        p.mainQuestId = 11;
        check(QuestManager.checkMapGateReason(p, 84) != null && QuestManager.checkMapGateReason(p, 82) != null,
            "#84 phải khóa trước Q12 và #82 phải khóa trước Q33");
        p.mainQuestId = 12;
        check(QuestManager.checkMapGateReason(p, 84) == null && QuestManager.checkMapGateReason(p, 86) == null
            && QuestManager.checkMapGateReason(p, 87) == null && QuestManager.checkMapGateReason(p, 88) == null,
            "Q12 phải mở #84, #86, #87, #88");
        p.mapId = 18; p.lastMapChangeMs = 0L;
        NpcDialogueManager.handleNpcTalk(p, 17);
        check(p.lastNpcMenuOpts != null && "Vào Phòng Tập Thời Gian".equals(p.lastNpcMenuOpts[0]), "Popo #17 ở #18 mở Phòng Tập");
        NpcDialogueManager.handleNpcMenuSelect(p, 0);
        check(p.mapId == 86, "Chọn vào Phòng Tập phải sang #86 (thực tế: " + p.mapId + ")");
        p.mapId = 18; p.lastMapChangeMs = 0L;
        NpcDialogueManager.handleNpcTalk(p, 43);
        check(p.lastNpcMenuOpts != null && "Đến Hành Tinh Thần Hủy Diệt".equals(p.lastNpcMenuOpts[0]), "Whis #43 ở #18 mở Beerus");
        NpcDialogueManager.handleNpcMenuSelect(p, 0);
        check(p.mapId == 87, "Chọn tới Beerus phải sang #87 (thực tế: " + p.mapId + ")");
        p.mapId = 79; p.lastMapChangeMs = 0L;
        NpcDialogueManager.handleNpcTalk(p, 29);
        check(p.lastNpcMenuOpts != null && "Về Doanh Trại Bang Hội".equals(p.lastNpcMenuOpts[0]), "Quản Lý Bang ở #79 mở #88");
        NpcDialogueManager.handleNpcMenuSelect(p, 0);
        check(p.mapId == 79, "Chưa có Bang phải bị chặn vào #88 Doanh Trại Bang Hội (thực tế: " + p.mapId + ")");
        verifyPrivateClanHallInstances(rootDir);
        p.mapId = 84; p.hp = 1; p.lastMapChangeMs = 0L;
        NpcDialogueManager.handleNpcTalk(p, 5);
        NpcDialogueManager.handleNpcMenuSelect(p, 0);
        check(p.hp == p.maxHp, "Dende (#5) tại #84 Hang Trú Ẩn Namek phải hồi đầy HP");

        // 6. BẤT BIẾN SAFE ZONE >= 500px trên TOÀN BỘ bản đồ quái
        for (Integer mapId : WorldConfig.MAP_MOBS.keySet()) {
            List<WorldConfig.MobSpawnSpec> mobs = WorldConfig.MAP_MOBS.get(mapId);
            List<WorldConfig.NpcSpawnSpec> npcs = WorldConfig.MAP_NPCS.get(mapId);
            if (mobs == null || npcs == null || mobs.isEmpty() || npcs.isEmpty()) continue;
            for (WorldConfig.MobSpawnSpec m : mobs) {
                if (m.mobTemplateId == 20 || m.mobTemplateId == 95) continue;
                for (WorldConfig.NpcSpawnSpec n : npcs) {
                    float dist = Math.abs(m.x - n.x);
                    check(dist >= HubWorldManager.NPC_SAFE_ZONE_RADIUS,
                        "Vi phạm Safe Zone < 500px tại Map #" + mapId + ": mob=" + m.mobTemplateId
                            + " (x=" + m.x + ") cách NPC #" + n.npcTemplateId + " (x=" + n.x + ") chỉ " + dist + "px");
                }
            }
        }
        return checks;
    }

    /** Kiểm thử #88 Doanh Trại Bang Hội: tách riêng 100% theo từng Bang, 0 khu, reconnect chuẩn & đẩy về #79 khi rời Bang. */
    private static void verifyPrivateClanHallInstances(Path rootDir) throws Exception {
        check(GameWorld.getMaxZones(88) == 0 && WorldRegions.isNoZonePrivateMap(88),
            "#88 Doanh Trại Bang Hội phải ở chế độ 0 khu (phòng riêng theo Bang)");
        String anlSrc = Files.readString(rootDir.resolve("Client/patch_src/anl.java"));
        String anfSrc = Files.readString(rootDir.resolve("Client/patch_src/anf.java"));
        check(anlSrc.contains("map.l < 0") && anfSrc.contains("curMap.l < 0"),
            "Client anl.java & anf.java phải ẩn nút Khu khi server gửi zoneId = -1");

        Path tmpDir = Files.createTempDirectory("tlr_ch_smoke_");
        GameWorld.ZoneInstance market = GameWorld.getZone(79, 0);
        try {
            ClanDataStore.setStoreDirForTest(tmpDir.resolve("clans"), false);
            PlayerAccount a1 = mkClanHubHero(market, 9851, "HubClanA1");
            PlayerAccount a2 = mkClanHubHero(market, 9852, "HubClanA2");
            PlayerAccount b1 = mkClanHubHero(market, 9853, "HubClanB1");
            ClanManager.createClan(a1, "HubClanA", 1);
            ClanDataStore.ClanRecord cA = ClanManager.getPlayerClan(a1);
            check(cA != null, "Tạo HubClanA thất bại");
            ClanJoinInviteService.requestJoinClan(a2, cA.id);
            ClanJoinInviteService.reviewJoinRequest(a1, a2.playerId, true);
            ClanManager.createClan(b1, "HubClanB", 1);
            ClanDataStore.ClanRecord cB = ClanManager.getPlayerClan(b1);
            check(cB != null && cB.id != cA.id, "Tạo HubClanB thất bại");

            // Bang A (a1, a2) cùng vào 1 phòng riêng; Bang B (b1) vào phòng riêng khác biệt hoàn toàn
            check(ClanHallInstanceManager.enterClanHall(a1) && a1.mapId == 88 && a1.zoneId == cA.id, "a1 phải vào phòng riêng Bang A");
            check(ClanHallInstanceManager.enterClanHall(a2) && a2.mapId == 88 && a2.zoneId == cA.id, "a2 cùng Bang phải vào chung phòng a1");
            check(ClanHallInstanceManager.enterClanHall(b1) && b1.mapId == 88 && b1.zoneId == cB.id, "b1 phải vào phòng riêng Bang B");
            GameWorld.ZoneInstance zA = GameWorld.getZoneIfPresent(88, cA.id);
            GameWorld.ZoneInstance zB = GameWorld.getZoneIfPresent(88, cB.id);
            check(zA != null && zB != null && zA != zB && zA.players.contains(a1) && zA.players.contains(a2)
                && !zA.players.contains(b1) && zB.players.contains(b1),
                "2 Bang khác nhau phải ở 2 ZoneInstance tách biệt tuyệt đối trong #88");

            // Chặn đổi khu & chặn mở danh sách khu trong #88
            TlrServerMain.handleZoneChange(a1, (byte) 0);
            ClanHallInstanceManager.handleZoneListRequest(a1);
            check(a1.mapId == 88 && a1.zoneId == cA.id, "Đổi khu trong #88 phải bị chặn");

            // Reconnect: còn Bang ép chuẩn zoneId = clanId; rời Bang tự đẩy về #79 và dọn phòng trống khỏi RAM
            a1.zoneId = 0;
            MapTransferManager.enterGame(a1, false);
            check(a1.mapId == 88 && a1.zoneId == cA.id, "Reconnect trong #88 phải giữ phòng riêng của Bang A");
            ClanMembershipService.leaveClan(a2);
            check(a2.mapId == 79, "Rời Bang khi đang ở #88 phải lập tức đưa về #79 Siêu Thị");
            GameWorld.joinZoneAndSendMap(b1, 79, 0, 2580f, 318f, false);
            check(GameWorld.getZoneIfPresent(88, cB.id) == null, "Người cuối rời phòng #88 phải tự dọn RAM phòng riêng");
            GameWorld.joinZoneAndSendMap(a1, 79, 0, 2580f, 318f, false);
            check(GameWorld.getZoneIfPresent(88, cA.id) == null, "Phòng Bang A trống phải tự dọn RAM");
        } finally {
            market.players.removeIf(pl -> pl != null && pl.username != null && pl.username.startsWith("__hubch_"));
            if (GameWorld.ZONES != null) GameWorld.ZONES.entrySet().removeIf(e -> e.getValue() != null && e.getValue().mapId == 88);
            ClanDataStore.setStoreDirForTest(null, false);
            try (java.util.stream.Stream<Path> walk = Files.walk(tmpDir)) {
                walk.sorted(java.util.Comparator.reverseOrder()).forEach(path -> { try { Files.deleteIfExists(path); } catch (Exception ignored) {} });
            } catch (Exception ignored) {}
            ClanDataStore.loadAll();
        }
    }

    private static PlayerAccount mkClanHubHero(GameWorld.ZoneInstance z, int pid, String name) {
        PlayerAccount p = new PlayerAccount();
        p.username = "__hubch_" + pid + "__";
        p.initCharacter(name, 1);
        p.playerId = pid; p.level = 30; p.mainQuestId = 12; p.gem = 1000L;
        p.mapId = z.mapId; p.zoneId = z.zoneId;
        p.conn = new ClanSmokeTest.MockConn();
        z.players.add(p);
        return p;
    }

    private static boolean hasNpc(int mapId, int npcId) {
        return WorldConfig.MAP_NPCS.getOrDefault(mapId, List.of()).stream().anyMatch(n -> n.npcTemplateId == npcId);
    }

    private static long countDummies(int mapId) {
        return WorldConfig.MAP_MOBS.getOrDefault(mapId, List.of()).stream().filter(m -> m.mobTemplateId == 95).count();
    }

    private static boolean hasPortal(int fromMap, int toMap) {
        return WorldConfig.MAP_WAYPOINTS.getOrDefault(fromMap, List.of()).stream().anyMatch(w -> w.toMapId == toMap);
    }
}
