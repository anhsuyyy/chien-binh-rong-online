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

        // 1. Đủ 6 Map Hub (#76..#81) với kích thước, mặt đất, 0 quái tấn công & bộ ảnh 28 PNG < 2 MB
        int[][] hubDims = {
            {76, 2560, 1360, 240}, {77, 2560, 1360, 240}, {78, 2560, 1360, 240},
            {79, 3000, 1520, 250}, {80, 2560, 1360, 250}, {81, 2560, 1360, 270}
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
            {"076_Tram_Tau_Vu_Tru", "6076"}, {"079_Sieu_Thi", "6079"},
            {"080_Can_Cu_Tuong_Lai", "6080"}, {"081_Doanh_Trai_Ma_Gioi", "6081"}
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

        // 4. #79 Siêu Thị đủ 9 NPC + đổi tên chuẩn trong version_map + menu hoạt động
        check("Uron".equals(DataMain.NPCS.get(37).name) && "Ký Gửi".equals(DataMain.NPCS.get(38).name)
            && "Vòng Quay".equals(DataMain.NPCS.get(28).name) && "Quản Lý Bang".equals(DataMain.NPCS.get(29).name),
            "Sai tên NPC Siêu Thị trong version_map");
        for (int nid : new int[]{11, 4, 5, 6, 25, 37, 38, 28, 29}) {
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

        // 5. #80 Căn Cứ Tương Lai -> #20 & #81 Doanh Trại Ma Giới -> #72 + #54 Làng Jingle giữ debuff lạnh
        check(hasPortal(80, 20) && hasPortal(20, 80) && hasNpc(80, 41) && hasNpc(80, 19) && !hasNpc(20, 41) && !hasNpc(20, 19),
            "#80 Căn Cứ Tương Lai phải chứa Trunks/Launch và nối #20");
        long dummy80 = WorldConfig.MAP_MOBS.getOrDefault(80, List.of()).stream().filter(m -> m.mobTemplateId == 95).count();
        check(dummy80 == 2, "#80 Căn Cứ Tương Lai phải có 2 Máy đo lực đấm (#95)");
        check(hasPortal(81, 72) && hasPortal(72, 81) && hasNpc(81, 42) && !hasNpc(72, 42),
            "#81 Doanh Trại Ma Giới phải chứa Shin #42 và nối #72");
        check(WorldRegions.isColdMap(54), "#54 Làng Jingle vẫn phải giữ debuff lạnh chuẩn Hành tinh Cold");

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

    private static boolean hasNpc(int mapId, int npcId) {
        return WorldConfig.MAP_NPCS.getOrDefault(mapId, List.of()).stream().anyMatch(n -> n.npcTemplateId == npcId);
    }

    private static boolean hasPortal(int fromMap, int toMap) {
        return WorldConfig.MAP_WAYPOINTS.getOrDefault(fromMap, List.of()).stream().anyMatch(w -> w.toMapId == toMap);
    }
}
