package tlr.server;

import java.util.*;

/**
 * GDD Tinh Linh Rồng — Map Topology & Regions (Lv.1 -> Lv.80 MAX):
 *  - A. Hành Tinh Trái Đất (Lv.1-60):
 *       * Trục chính tân thủ: #6 -> #7 -> #8 -> #9 -> #10 -> #28
 *       * Nhánh Thành phố (Lv.31-42): #9 -> #20 -> #22 -> #21
 *       * Nhánh Sa mạc Manta (Lv.36-51): #8 -> #33 -> #29 -> #30 -> #31 -> #32
 *       * Nhánh Núi đá & Karin (Lv.12-42): #9 -> #40 -> #41 -> #42 -> #43 -> #16 (-> #17 -> #18) -> #19
 *       * Nhánh Vực U Linh (Lv.48-60): #43 -> #44 -> #45 -> #46 -> #47 -> #48
 *  - B. Hành Tinh Namếc & Chiến Trường Fide (Lv.1-30):
 *       * Khởi đầu (Lv.1-15): #1 -> #2 -> #3 -> #4 -> #5
 *       * Chiến trường Fide (Lv.16-30): #2 -> #23 -> #24 -> #25 -> #26 -> #27 -> #71
 *  - C. Hành Tinh Xayda (Lv.1-15): #11 -> #12 -> #13 -> #14 -> #15
 *  - D. Các Vùng Ngoài Hành Tinh & Phó Bản (Lv.50-80):
 *       * Phó bản Doanh Trại Độc Nhãn (Lv.50-60, 7 phòng): #38 -> #39 -> #68 -> #67 -> #66 -> #69 -> #70 (từ Lính canh #35 ở #19)
 *       * Vùng Tuyết / Hành tinh Cold (Lv.55-65, 5 map): #54 -> #52 -> #53 -> #55 -> #56 (Debuff lạnh -50% HP/SD)
 *       * Endgame Kanassa (Lv.66-72, 3 map): #49 -> #50 -> #51 (qua Bardock #13)
 *       * Endgame Vampa (Lv.73-80, 6 map): #60 -> #61 -> #62 -> #63 -> #64 -> #65 (qua Vua Vegeta #13)
 */
public final class WorldRegions {

    public static final class Planet {
        public final int id;
        public final String name;
        public final boolean starterPlanet;
        public final boolean isDungeon;
        public final boolean coldDebuff;
        public final int entryMapId;
        public final float entryX;
        public final String accessHint;

        public Planet(int id, String name, boolean starterPlanet, boolean isDungeon, boolean coldDebuff, int entryMapId, float entryX, String accessHint) {
            this.id = id;
            this.name = name;
            this.starterPlanet = starterPlanet;
            this.isDungeon = isDungeon;
            this.coldDebuff = coldDebuff;
            this.entryMapId = entryMapId;
            this.entryX = entryX;
            this.accessHint = accessHint;
        }
    }

    public static final class Region {
        public final int id;
        public final int planetId;
        public final String name;
        public final int[] maps;
        public final int gatewayMap;
        public final float gatewayX;

        public Region(int id, int planetId, String name, int gatewayMap, float gatewayX, int... maps) {
            this.id = id;
            this.planetId = planetId;
            this.name = name;
            this.maps = maps;
            this.gatewayMap = gatewayMap;
            this.gatewayX = gatewayX;
        }
    }

    public static final int TRAI_DAT          = 0;
    public static final int NAMEC             = 1;
    public static final int XAYDA             = 2;
    public static final int CHIEN_TRUONG_FIDE = 3;
    public static final int TUONG_LAI         = 4; // Kept constant for Studio compatibility
    public static final int COLD              = 5;
    public static final int KANASSA           = 6;
    public static final int VAMPA             = 7;
    public static final int DOANH_TRAI        = 8;
    public static final int MA_GIOI           = 9;

    /** Ordered 7 rooms of Phó bản Doanh Trại Độc Nhãn. */
    public static final int[] DOANH_TRAI_ROOMS = new int[]{38, 39, 68, 67, 66, 69, 70};

    public static final Planet[] PLANETS = new Planet[]{
        new Planet(TRAI_DAT,          "Trái Đất",              true,  false, false, 76, 520f,  "Trạm tàu Trái Đất (#76)"),
        new Planet(NAMEC,             "Namếc",                 true,  false, false, 77, 520f,  "Trạm tàu Namếc (#77)"),
        new Planet(XAYDA,             "Xayda",                 true,  false, false, 78, 520f,  "Trạm tàu Xayda (#78)"),
        new Planet(CHIEN_TRUONG_FIDE, "Chiến trường Fide",     false, false, false, 84, 480f,  "Hang Trú Ẩn Namek (#84, từ Thị trấn Neiru #2)"),
        new Planet(TUONG_LAI,         "Tương Lai",             false, false, false, 80, 480f,  "Trunks Tương Lai tại Làng Aru (#8)"),
        new Planet(COLD,              "Hành tinh Cold",        false, false, true,  82, 480f,  "Trạm tàu vũ trụ (#76 / #77 / #78)"),
        new Planet(KANASSA,           "Hành tinh Kanassa",     false, false, false, 85, 480f,  "Bardock tại Làng Kakarot (#13)"),
        new Planet(VAMPA,             "Hành tinh Vampa",       false, false, false, 83, 480f,  "Vua Vegeta tại Làng Kakarot (#13)"),
        new Planet(DOANH_TRAI,        "Phó bản Trại Độc Nhãn", false, true,  false, 38, 420f,  "Lính canh tháp tại Rừng Karin (#19)"),
        new Planet(MA_GIOI,           "Vùng Ma Giới",          false, false, false, 81, 480f,  "Thần Vũ Trụ Shin tại Thần Điện (#18)")
    };

    public static final Region[] REGIONS = new Region[]{
        // ---- A. HÀNH TINH TRÁI ĐẤT (Lv.1 -> Lv.51) ----
        new Region(0,  TRAI_DAT,          "Trục chính Paozu và Naoki", 76, 520f,  6, 7, 8, 9, 10, 28, 76, 79, 88),
        new Region(1,  TUONG_LAI,         "Nhánh Thành phố",          80, 480f,  80, 20, 22, 21),
        new Region(2,  TRAI_DAT,          "Nhánh Sa mạc Manta",       33, 320f,  33, 29, 30, 31, 32),
        new Region(3,  TRAI_DAT,          "Nhánh Núi đá và Karin",     40, 320f,  40, 41, 42, 43, 16, 17, 18, 19, 86, 87),
        new Region(4,  TUONG_LAI,         "Nhánh Vực U Linh",         44, 320f,  44, 45, 46, 47, 48),
        new Region(5,  TRAI_DAT,          "Đại hội võ thuật",         35, 700f,  35, 36, 37),

        // ---- B. HÀNH TINH NAMẾC & CHIẾN TRƯỜNG FIDE (Lv.1 -> Lv.30) ----
        new Region(6,  NAMEC,             "Khởi đầu Namếc",           77, 520f,  1, 2, 3, 4, 5, 77),
        new Region(7,  CHIEN_TRUONG_FIDE, "Chiến trường Fide",        84, 480f,  84, 23, 24, 25, 26, 27, 71),

        // ---- C. HÀNH TINH XAYDA (Lv.1 -> Lv.15) ----
        new Region(8,  XAYDA,             "Khởi đầu Xayda",           78, 520f,  11, 12, 13, 14, 15, 78),

        // ---- D. NGOÀI HÀNH TINH & PHÓ BẢN (Lv.50 -> Lv.80) ----
        new Region(9,  DOANH_TRAI,        "Phó bản Doanh Trại Độc Nhãn", 38, 420f, 38, 39, 68, 67, 66, 69, 70),
        new Region(10, COLD,              "Vùng Tuyết / Hành tinh Cold", 82, 480f, 82, 54, 52, 53, 55, 56),
        new Region(11, KANASSA,           "Endgame Kanassa",          85, 480f,  85, 49, 50, 51),
        new Region(12, VAMPA,             "Endgame Vampa",            83, 480f,  83, 60, 61, 62, 63, 64, 65),

        // ---- Vùng Kugan dự trữ & Võ đài Xên Bọ Hung (#34) + Vùng Ma Giới (#81, #72..#75) ----
        new Region(13, KANASSA,           "Vùng Kugan",               57, 420f,  57, 58, 59),
        new Region(14, TUONG_LAI,         "Võ đài Xên Bọ Hung",       34, 1270f, 34),
        new Region(15, MA_GIOI,           "Vùng Ma Giới (Đại Chiến Ma Bư)", 81, 480f, 81, 72, 73, 74, 75)
    };

    private static final Map<Integer, Region> REGION_BY_MAP = new HashMap<>();
    static {
        for (Region r : REGIONS) {
            for (int m : r.maps) REGION_BY_MAP.put(m, r);
        }
    }

    private WorldRegions() {}

    public static Region regionOfMap(int mapId) { return REGION_BY_MAP.get(mapId); }

    public static Planet planetOfMap(int mapId) {
        Region r = REGION_BY_MAP.get(mapId);
        return r == null ? null : PLANETS[r.planetId];
    }

    public static boolean isColdMap(int mapId) {
        if (mapId == HubExpansionManager.MAP_COLD_HUB) return false;
        Planet pl = planetOfMap(mapId);
        return pl != null && pl.coldDebuff;
    }

    public static boolean isStarterPlanetMap(int mapId) {
        Planet pl = planetOfMap(mapId);
        if (pl == null) return false;
        return pl.starterPlanet || pl.id == CHIEN_TRUONG_FIDE;
    }

    public static boolean isDoanhTraiMap(int mapId) { return doanhTraiRoomIndex(mapId) >= 0; }

    public static boolean isClanHallMap(int mapId) { return mapId == HubExpansionManager.MAP_CLAN_HALL; }

    /** Các bản đồ phó bản / doanh trại riêng theo Bang: không có danh sách khu, mỗi Bang 1 phòng độc lập. */
    public static boolean isNoZonePrivateMap(int mapId) { return isDoanhTraiMap(mapId) || isClanHallMap(mapId); }

    public static boolean isEndgameExpansionMap(int mapId) {
        return mapId == HubExpansionManager.MAP_VAMPA_HUB || mapId == HubExpansionManager.MAP_KANASSA_HUB
            || (mapId >= 49 && mapId <= 51) || (mapId >= 57 && mapId <= 65);
    }

    public static boolean isFutureMap(int mapId) {
        return mapId == 80 || (mapId >= 20 && mapId <= 22) || (mapId >= 44 && mapId <= 48) || mapId == 34;
    }

    public static boolean isFutureWastelandMap(int mapId) {
        return mapId >= 44 && mapId <= 48;
    }

    public static boolean isMaGioiMap(int mapId) {
        return mapId == 81 || (mapId >= 72 && mapId <= 75);
    }

    public static boolean isBlackStarMap(int mapId) {
        return mapId >= 111 && mapId <= 117;
    }

    public static int blackStarStarOfMap(int mapId) {
        return isBlackStarMap(mapId) ? (mapId - 110) : 0;
    }

    public static int doanhTraiRoomIndex(int mapId) {
        for (int i = 0; i < DOANH_TRAI_ROOMS.length; i++) {
            if (DOANH_TRAI_ROOMS[i] == mapId) return i;
        }
        return -1;
    }

    public static List<Region> regionsOfPlanet(int planetId) {
        List<Region> out = new ArrayList<>();
        for (Region r : REGIONS) if (r.planetId == planetId) out.add(r);
        return out;
    }

    private static boolean isDummy(int mobTemplateId) { return mobTemplateId == 20 || mobTemplateId == 95; }

    public static int[] levelRange(Region r) {
        int lo = Integer.MAX_VALUE, hi = 0;
        for (int mapId : r.maps) {
            List<WorldConfig.MobSpawnSpec> list = WorldConfig.MAP_MOBS.get(mapId);
            if (list == null) continue;
            for (WorldConfig.MobSpawnSpec s : list) {
                if (isDummy(s.mobTemplateId)) continue;
                lo = Math.min(lo, s.level);
                hi = Math.max(hi, s.level);
            }
        }
        return hi == 0 ? new int[]{0, 0} : new int[]{lo, hi};
    }

    public static String levelLabel(int[] lr) {
        if (lr[1] == 0) return "";
        return lr[0] == lr[1] ? (" · Lv" + lr[0]) : (" · Lv" + lr[0] + "-" + lr[1]);
    }

    public static String arrivalBanner(int mapId) {
        Region r = REGION_BY_MAP.get(mapId);
        if (r == null) return null;
        Planet pl = PLANETS[r.planetId];
        String base = r.name.equals(pl.name) ? pl.name : (r.name + " · " + pl.name);
        return base + levelLabel(levelRange(r));
    }
}
