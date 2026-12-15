package tlr.server;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Kiểm thử quy chuẩn phân bổ vị trí Quái toàn Server trên cả 79 bản đồ có quái (<= 300 dòng):
 *  - Quái bay ngoài trời >= +320px (chuẩn +400px), thẳng 1 tầng khi địa hình đều; trong nhà (#67/#68/#73) >= +220px dưới gác mái.
 *  - Giãn cách thoáng >= 340px cùng tầng trên map >= 5000px (>= 320px trên >= 3900px), 0 cặp 2D < 200px kể cả #70 (4 con).
 *  - NPC Safe Zone >= 500px, NRSD #111..#117 >= 1200px, giữ đủ 100% loài quái ở 7 map có quái phụ, khóa trần <= 400 dòng.
 */
public final class MobSpawnLayoutSmokeTest {
    private static int checks = 0;

    private MobSpawnLayoutSmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("MOB_LAYOUT_SMOKE_FAIL: " + msg);
        checks++;
    }

    public static int verifyAll(Path root) throws Exception {
        checks = 0;
        Map<Integer, List<WorldConfig.MobSpawnSpec>> savedStudio = new HashMap<>(DataMain.studioMapMobs);
        try {
            DataMain.studioMapMobs.clear();
            WorldConfig.buildWorld();
            verifySkyAndGroundLayout();
            verifyExtraMobMapsAndInvariants(root);
        } finally {
            DataMain.studioMapMobs.clear();
            DataMain.studioMapMobs.putAll(savedStudio);
            WorldConfig.buildWorld();
        }
        return checks;
    }

    private static void verifySkyAndGroundLayout() {
        int mapsWithMobs = 0, totalSky = 0;
        Set<Integer> extraMaps = Set.of(10, 15, 27, 32, 71, 74, 75);

        for (int mapId : WorldConfig.MAP_MOBS.keySet()) {
            List<WorldConfig.MobSpawnSpec> list = WorldConfig.MAP_MOBS.get(mapId);
            DataMain.MapDef md = DataMain.MAPS.get(mapId);
            if (list == null || list.isEmpty() || md == null) continue;
            mapsWithMobs++;

            if (md.pixelW == 5120 && !extraMaps.contains(mapId)) {
                check(list.size() <= 12, "Map 5120px #" + mapId + " phải thoáng <= 12 quái (actual=" + list.size() + ")");
            }
            if (mapId == 70) {
                check(list.size() == 4, "Map #70 Hầm quái vật phải có đúng 4 quái (actual=" + list.size() + ")");
            }

            List<WorldConfig.MobSpawnSpec> sky = new ArrayList<>();
            for (WorldConfig.MobSpawnSpec m : list) {
                DataMain.MobTemplateDef tpl = DataMain.MOBS.get(m.mobTemplateId);
                check(tpl != null, "Thiếu template quái #" + m.mobTemplateId);
                if (tpl.moveType == 2) sky.add(m);
            }
            totalSky += sky.size();

            if (!sky.isEmpty()) verifyMapSkyMobs(mapId, md, sky);
            verifyMapSpacingAndSafeZone(mapId, md, list);
        }

        check(mapsWithMobs == 79, "Phải có đúng 79 bản đồ có quái (actual=" + mapsWithMobs + ")");
        check(totalSky > 100, "Tổng số quái bay toàn server phải > 100 (actual=" + totalSky + ")");
    }

    private static void verifyMapSkyMobs(int mapId, DataMain.MapDef md, List<WorldConfig.MobSpawnSpec> sky) {
        boolean outdoor = md.pixelH >= 1500;
        float minBase = Float.MAX_VALUE, maxBase = -Float.MAX_VALUE;
        float minFlyY = Float.MAX_VALUE, maxFlyY = -Float.MAX_VALUE;

        for (WorldConfig.MobSpawnSpec s : sky) {
            check(!MobSpawnLayoutHelper.isInsideSolidBound(md, s.x, s.y),
                "Quái bay đè khối rắn tại Map #" + mapId + " x=" + s.x + " y=" + s.y);
            if (outdoor) {
                float base = MobSpawnLayoutHelper.findPlayableFloorForSky(md, s.x);
                float alt = s.y - base;
                check(alt >= MobSpawnLayoutHelper.SKY_MIN_CLEARANCE_OUTDOOR_PX - 0.5f && s.y <= md.pixelH - 120f,
                    "Quái bay ngoài trời Map #" + mapId + " cao=" + alt + " y=" + s.y + " (H=" + md.pixelH + ")");
                minBase = Math.min(minBase, base);
                maxBase = Math.max(maxBase, base);
            } else {
                float solid = MobSpawnLayoutHelper.findSolidSurfaceInSpan(md, s.x, 60f);
                float alt = s.y - solid;
                check(alt >= 220f && s.y <= md.pixelH - 110f,
                    "Quái bay trong nhà Map #" + mapId + " cao=" + alt + " y=" + s.y + " (H=" + md.pixelH + ")");
                if (mapId == 67 || mapId == 68) {
                    check(s.y <= 780f, "Doanh Trại #" + mapId + " không được kẹt trên gác mái (y=" + s.y + ")");
                }
            }
            minFlyY = Math.min(minFlyY, s.y);
            maxFlyY = Math.max(maxFlyY, s.y);
        }

        if (outdoor && (maxBase - minBase <= 350f)) {
            check(maxFlyY - minFlyY <= 25f,
                "Map ngoài trời địa hình đều #" + mapId + " phải bay thẳng 1 hàng (deltaY=" + (maxFlyY - minFlyY) + ")");
        }
        if (mapId == 67 || mapId == 68) {
            check(maxFlyY - minFlyY <= 5f, "Doanh Trại #" + mapId + " quái bay phải thẳng 1 hàng (deltaY=" + (maxFlyY - minFlyY) + ")");
        }
    }

    private static void verifyMapSpacingAndSafeZone(int mapId, DataMain.MapDef md, List<WorldConfig.MobSpawnSpec> list) {
        List<WorldConfig.NpcSpawnSpec> npcs = WorldConfig.MAP_NPCS.get(mapId);
        for (int i = 0; i < list.size(); i++) {
            WorldConfig.MobSpawnSpec a = list.get(i);
            boolean aDummy = (a.mobTemplateId == 20 || a.mobTemplateId == 95);
            if (!aDummy && npcs != null) {
                for (WorldConfig.NpcSpawnSpec n : npcs) {
                    check(Math.abs(a.x - n.x) >= HubWorldManager.NPC_SAFE_ZONE_RADIUS,
                        "Quái vi phạm Safe Zone NPC >= 500px tại Map #" + mapId + " mob=" + a.mobTemplateId + " x=" + a.x);
                }
            }
            if (WorldRegions.isBlackStarMap(mapId)) {
                check(a.x >= 1200f && a.x <= md.pixelW - 220f,
                    "Quái NRSD #" + mapId + " ngoài vùng [1200..W-220]: x=" + a.x);
            }
            if (a.mobTemplateId == 20) continue;
            boolean aSky = DataMain.MOBS.get(a.mobTemplateId).moveType == 2;
            for (int j = i + 1; j < list.size(); j++) {
                WorldConfig.MobSpawnSpec b = list.get(j);
                if (b.mobTemplateId == 20 || (aDummy && b.mobTemplateId == 95)) continue;
                float dx = Math.abs(a.x - b.x), dy = Math.abs(a.y - b.y);
                float dist2D = (float) Math.hypot(dx, dy);
                check(dist2D >= 200f, "Chồng cục < 200px tại Map #" + mapId + " dist=" + dist2D);
                boolean bSky = DataMain.MOBS.get(b.mobTemplateId).moveType == 2;
                if (aSky == bSky && dy < 140f) {
                    if (md.pixelW >= 5000) {
                        check(dx >= 340f, "Map rộng >= 5000px #" + mapId + " cặp cùng tầng dx=" + dx + " < 340px");
                    } else if (md.pixelW >= 3900) {
                        check(dx >= 320f, "Map >= 3900px #" + mapId + " cặp cùng tầng dx=" + dx + " < 320px");
                    }
                }
            }
        }
    }

    private static void verifyExtraMobMapsAndInvariants(Path root) throws Exception {
        int[][] required = {
            {10, 11, 23, 90, 91},
            {15, 40, 41, 51, 42, 4},
            {27, 164, 165, 168, 166},
            {32, 28, 29, 30},
            {71, 111, 113, 168, 166, 112, 114},
            {74, 150, 151, 155, 152},
            {75, 151, 153, 155, 152}
        };
        for (int[] row : required) {
            int mapId = row[0];
            List<WorldConfig.MobSpawnSpec> list = WorldConfig.MAP_MOBS.get(mapId);
            for (int k = 1; k < row.length; k++) {
                int tid = row[k];
                long cnt = list.stream().filter(m -> m.mobTemplateId == tid).count();
                int minNeed = (mapId == 10 && tid == 91) ? 4 : 2;
                check(cnt >= minNeed, "Map #" + mapId + " thiếu số lượng quái #" + tid + " (cnt=" + cnt + ", need>=" + minNeed + ")");
            }
        }

        int helperLines = Files.readAllLines(root.resolve("Server/src/tlr/server/MobSpawnLayoutHelper.java"), StandardCharsets.UTF_8).size();
        int testLines = Files.readAllLines(root.resolve("Server/src/tlr/server/MobSpawnLayoutSmokeTest.java"), StandardCharsets.UTF_8).size();
        check(helperLines <= 400 && testLines <= 400,
            "Vượt trần 400 dòng: helper=" + helperLines + ", test=" + testLines);
    }
}
