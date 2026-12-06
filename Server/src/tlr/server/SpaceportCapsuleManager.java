package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

import static tlr.server.GameWorld.*;
import static tlr.server.CombatDamageEngine.*;

/**
 * Quản lý 3 Trạm Tàu Vũ Trụ Liên Hành Tinh & Bảng Bay Nhanh Capsule Kỳ Bí.
 */
public final class SpaceportCapsuleManager {
    private SpaceportCapsuleManager() {}

    /** Convenience alias used by /tau & /tram commands: opens authentic Capsule menu (3 starter planets only). */
    public static void openSpaceshipMenu(PlayerAccount p) {
        openCapsuleMenu(p);
    }

    /**
     * 3 Starter Spaceports (Brief #8/#20, Neiru #3, Ginger #13):
     * Travels between Trái Đất, Namếc, Xayda, and Vùng Tuyết / Hành tinh Cold (#54 Làng Jingle).
     */
    public static void openStarterSpaceportMenu(PlayerAccount p) {
        int homeMap = WorldConfig.homeMapForClass(p.classId);
        DataMain.MapDef homeMd = DataMain.MAPS.get(homeMap);
        WorldRegions.Planet here = WorldRegions.planetOfMap(p.mapId);

        List<int[]> rows = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        rows.add(new int[]{0, homeMap, 0, 0});
        labels.add("Về nhà (" + (homeMd != null ? homeMd.name : ("Map " + homeMap)) + ")");

        for (WorldRegions.Planet pl : WorldRegions.PLANETS) {
            if (!pl.starterPlanet && pl.id != WorldRegions.COLD) continue;
            DataMain.MapDef entryMd = DataMain.MAPS.get(pl.entryMapId);
            String destName = entryMd != null ? entryMd.name : ("Map " + pl.entryMapId);
            String label = "Hành tinh " + pl.name + " (" + destName + ")";
            if (here != null && here.id == pl.id) label += " (đang ở đây)";
            if (QuestManager.checkMapGateReason(p, pl.entryMapId) != null) label = "[Khóa] " + label;
            rows.add(new int[]{1, pl.entryMapId, Math.round(pl.entryX), 0});
            labels.add(label);
        }
        sendShipMenu(p, rows, labels);
    }

    private static final int[][] CAPSULE_HUBS = new int[][]{
        {8,  2790}, // Làng Aru (Trái Đất)
        {28, 1050}, // Đảo Kame (Trái Đất)
        {20, 1750}, // Thành phố phía tây (Trái Đất)
        {30, 1850}, // Thị trấn Manta (Sa mạc Manta)
        {16, 800},  // Thánh địa Karin
        {19, 1300}, // Rừng Karin (Phó bản Trại Độc Nhãn)
        {18, 800},  // Thần điện Thượng đế
        {35, 700},  // Đại hội võ thuật
        {3,  3100}, // Làng Neiru (Namếc -> Chiến trường Fide)
        {4,  320},  // Đảo Guru (Namếc)
        {13, 2500}  // Làng Kakarot (Xayda — Bardock/Vua Vegeta)
    };
    private static final String[] CAPSULE_HUB_LABELS = new String[]{
        "Làng Aru · Trái Đất",
        "Đảo Kame · Trái Đất",
        "Thành phố phía tây · Trái Đất",
        "Thị trấn Manta · Sa mạc Manta",
        "Thánh địa Karin · Trái Đất",
        "Rừng Karin · Trái Đất (Phó bản Trại Độc Nhãn)",
        "Thần điện Thượng đế · Trái Đất",
        "Đại hội võ thuật · Trái Đất",
        "Làng Neiru · Namếc (Đi Chiến trường Fide)",
        "Đảo Guru · Namếc",
        "Làng Kakarot · Xayda (Bardock / Vua Vegeta)"
    };

    /**
     * Authentic NRO Capsule Kỳ Bí (matches MapService.getMapCapsule):
     * lists "Về chỗ cũ" (only starter-planet maps), "Về nhà", and main hubs of the 3 starter planets.
     * NEVER bypasses NPC gateways into Nappa / Cold / Tương Lai / Ngục Tù / Champa.
     */
    public static void openCapsuleMenu(PlayerAccount p) {
        int homeMap = WorldConfig.homeMapForClass(p.classId);
        DataMain.MapDef homeMd = DataMain.MAPS.get(homeMap);

        List<int[]> rows = new ArrayList<>();
        List<String> labels = new ArrayList<>();

        if (p.mapBeforeCapsule > 0 && p.mapBeforeCapsule != p.mapId && WorldRegions.isStarterPlanetMap(p.mapBeforeCapsule)) {
            DataMain.MapDef prevMd = DataMain.MAPS.get(p.mapBeforeCapsule);
            if (prevMd != null) {
                rows.add(new int[]{2, p.mapBeforeCapsule, Math.round(p.beforeCapsuleX), 1});
                labels.add("Về chỗ cũ: " + prevMd.name);
            }
        }

        rows.add(new int[]{0, homeMap, 0, 1});
        labels.add("Về nhà (" + (homeMd != null ? homeMd.name : ("Map " + homeMap)) + ")");

        for (int i = 0; i < CAPSULE_HUBS.length; i++) {
            int mid = CAPSULE_HUBS[i][0];
            int sx = CAPSULE_HUBS[i][1];
            String label = CAPSULE_HUB_LABELS[i];
            if (p.mapId == mid) label += " (đang ở đây)";
            if (QuestManager.checkMapGateReason(p, mid) != null) label = "[Khóa] " + label;
            rows.add(new int[]{2, mid, sx, 1});
            labels.add(label);
        }
        sendShipMenu(p, rows, labels);
    }

    private static void sendShipMenu(PlayerAccount p, List<int[]> rows, List<String> labels) {
        p.shipMenu = rows;
        PacketWriter.send(p.conn, 89, out -> {
            out.writeByte(0);
            out.writeInt(0);
            out.writeByte(labels.size());
            for (String s : labels) out.writeUTF(s);
        });
    }

    public static void handleSpaceshipTravel(PlayerAccount p, int destIndex) {
        if (p == null || p.conn == null) return;
        List<int[]> rows = p.shipMenu;
        if (rows == null || destIndex < 0 || destIndex >= rows.size()) {
            openCapsuleMenu(p);
            return;
        }
        int[] row = rows.get(destIndex);
        int type = row[0];
        int targetMapId = row[1];
        float targetX = row[2];
        boolean fromCapsule = (row.length > 3 && row[3] == 1);

        if (type == 0) { // Về nhà
            if (!canUseShip(p)) return;
            if (fromCapsule && WorldRegions.isStarterPlanetMap(p.mapId)) {
                p.mapBeforeCapsule = p.mapId;
                p.beforeCapsuleX = p.x;
            }
            p.shipMenu = null;
            int homeMap = WorldConfig.homeMapForClass(p.classId);
            joinZoneAndSendMap(p, homeMap, pickZoneForMapChange(homeMap),
                WorldConfig.homeSpawnXForClass(p.classId), WorldConfig.homeSpawnYForClass(p.classId), true);
            return;
        }

        // Spaceport (type=1) allows starter planets + Hành tinh Cold (#54); Capsule (type=2) allows starter planets only.
        boolean allowDest = WorldRegions.isStarterPlanetMap(targetMapId) || (type == 1 && targetMapId == 54);
        if (!allowDest) {
            PacketWriter.sendToast(p.conn, "Khu vực này cần di chuyển qua NPC vận chuyển tương ứng!");
            p.shipMenu = null;
            return;
        }

        String gateMsg = QuestManager.checkMapGateReason(p, targetMapId);
        if (gateMsg != null) {
            PacketWriter.sendToast(p.conn, gateMsg);
            if (fromCapsule) openCapsuleMenu(p);
            else openStarterSpaceportMenu(p);
            return;
        }
        if (!canUseShip(p)) return;
        DataMain.MapDef md = DataMain.MAPS.get(targetMapId);
        if (md == null) return;

        if (fromCapsule && WorldRegions.isStarterPlanetMap(p.mapId)) {
            p.mapBeforeCapsule = p.mapId;
            p.beforeCapsuleX = p.x;
        }
        p.shipMenu = null;
        float sx = Math.max(160f, Math.min(md.pixelW - 160f, targetX > 0f ? targetX : md.pixelW * 0.35f));
        float sy = md.findGroundY(sx) + 68f;
        joinZoneAndSendMap(p, targetMapId, pickZoneForMapChange(targetMapId), sx, sy, true);
    }

    static boolean canUseShip(PlayerAccount p) {
        if (p.hp <= 0) {
            PacketWriter.sendToast(p.conn, "Không thể dùng Tàu vũ trụ khi đang kiệt sức!");
            return false;
        }
        long now = System.currentTimeMillis();
        if (now - p.lastMapChangeMs < 1200L || now < p.skillLockUntilMs) return false;
        if (p.energyRecovUntilMs > 0L) cancelEnergyRecovery(p);
        return true;
    }
}
