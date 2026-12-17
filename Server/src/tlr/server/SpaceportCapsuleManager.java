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
        List<int[]> rows = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        buildStarterSpaceportMenu(p, rows, labels);
        sendShipMenu(p, rows, labels);
    }

    static void buildStarterSpaceportMenu(PlayerAccount p, List<int[]> rows, List<String> labels) {
        int homeMap = WorldConfig.homeMapForClass(p.classId);
        DataMain.MapDef homeMd = DataMain.MAPS.get(homeMap);
        WorldRegions.Planet here = WorldRegions.planetOfMap(p.mapId);

        rows.add(new int[]{0, homeMap, 0, 0});
        labels.add("Về nhà (" + (homeMd != null ? homeMd.name : ("Map " + homeMap)) + ")");

        if (FeatureFlags.ENABLE_HUB_MAPS) {
            String marketLabel = "Siêu Thị (Mua bán, Ký gửi, Vòng quay)"
                + (p.mapId == HubWorldManager.MAP_SUPERMARKET ? " (đang ở đây)" : "");
            rows.add(new int[]{1, HubWorldManager.MAP_SUPERMARKET, 420, 0});
            labels.add(marketLabel);
        }

        for (WorldRegions.Planet pl : WorldRegions.PLANETS) {
            if ((pl.id == WorldRegions.KANASSA || pl.id == WorldRegions.VAMPA)
                    && !FeatureFlags.ENABLE_ENDGAME_EXPANSION_REGIONS) {
                continue;
            }
            if (pl.id == WorldRegions.MA_GIOI) {
                if (QuestManager.checkMapGateReason(p, pl.entryMapId) != null) continue;
                String label = pl.name + (here != null && here.id == pl.id ? " (đang ở đây)" : "");
                rows.add(new int[]{1, pl.entryMapId, Math.round(pl.entryX), 0});
                labels.add(label);
                continue;
            }
            if (!pl.starterPlanet && pl.id != WorldRegions.COLD) continue;
            String label = pl.name.startsWith("Hành tinh") ? pl.name : ("Trạm tàu " + pl.name);
            if (p.mapId == pl.entryMapId) label += " (đang ở đây)";
            if (QuestManager.checkMapGateReason(p, pl.entryMapId) != null) label = "[Khóa] " + label;
            rows.add(new int[]{1, pl.entryMapId, Math.round(pl.entryX), 0});
            labels.add(label);
        }
    }

    private static final int[][] CAPSULE_HUBS = new int[][]{
        {79, 420},  // Siêu Thị (Trung tâm mua bán, ký gửi, vòng quay)
        {76, 520},  // Trạm tàu Trái Đất
        {8,  660},  // Làng Aru (Trái Đất)
        {28, 1240}, // Đảo Kame (Hub Biển An Toàn)
        {30, 1850}, // Thị trấn Manta (Sa mạc Manta)
        {16, 800},  // Thánh địa Karin
        {19, 460},  // Rừng Karin (Phó bản Trại Độc Nhãn)
        {18, 800},  // Thần điện Thượng đế
        {35, 700},  // Đại hội võ thuật
        {77, 520},  // Trạm tàu Namếc
        {3,  460},  // Làng Neiru (Namếc -> Chiến trường Fide)
        {84, 480},  // Hang Trú Ẩn Namek (Chiến trường Fide)
        {4,  2320}, // Đảo Guru (Namếc)
        {78, 520},  // Trạm tàu Xayda
        {13, 420}   // Làng Kakarot (Xayda)
    };
    private static final String[] CAPSULE_HUB_LABELS = new String[]{
        "Siêu Thị - Trung tâm giao thương",
        "Trạm tàu Trái Đất",
        "Làng Aru - Trái Đất",
        "Đảo Kame - Trái Đất",
        "Thị trấn Manta",
        "Thánh địa Karin",
        "Rừng Karin",
        "Thần điện Thượng đế",
        "Đại hội võ thuật",
        "Trạm tàu Namếc",
        "Làng Neiru - Namếc",
        "Hang Trú Ẩn Namek - Chiến trường Fide",
        "Đảo Guru - Namếc",
        "Trạm tàu Xayda",
        "Làng Kakarot - Xayda"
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
        int mgEntry = FeatureFlags.ENABLE_HUB_MAPS ? HubWorldManager.MAP_MAGIOI_HUB : 72;
        if (QuestManager.checkMapGateReason(p, mgEntry) == null) {
            String mgLabel = (FeatureFlags.ENABLE_HUB_MAPS ? "Vùng Ma Giới - Doanh Trại Ma Giới" : "Vùng Ma Giới - Cửa Tàu Babidi")
                + (p.mapId == mgEntry ? " (đang ở đây)" : "");
            rows.add(new int[]{2, mgEntry, 480, 1});
            labels.add(mgLabel);
        }
        sendShipMenu(p, rows, labels);
    }

    static void sendShipMenu(PlayerAccount p, List<int[]> rows, List<String> labels) {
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
        if (type == 3) {
            p.shipMenu = null;
            BlackStarMapNpcHelper.enterStarFromShipMenu(p, targetMapId);
            return;
        }

        // Spaceport (type=1) allows starter planets + Siêu Thị (#79) + Hành tinh Cold (#54) + Vùng Ma Giới (#81/#72 when unlocked);
        // Capsule (type=2) allows starter planets + Vùng Ma Giới (#81/#72 when unlocked), NEVER Tương Lai or Endgame expansion!
        boolean allowDest = WorldRegions.isStarterPlanetMap(targetMapId)
            || (type == 1 && (targetMapId == 54 || targetMapId == HubExpansionManager.MAP_COLD_HUB || targetMapId == HubWorldManager.MAP_SUPERMARKET))
            || ((targetMapId == 72 || targetMapId == HubWorldManager.MAP_MAGIOI_HUB) && QuestManager.checkMapGateReason(p, targetMapId) == null);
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
        if (p.isCrowdControlled(now)) { PacketWriter.sendToast(p.conn, "Đang bị khống chế, không thể dùng Tàu / Capsule!"); return false; }
        if (now - p.lastMapChangeMs < 1200L || now < p.skillLockUntilMs) return false;
        if (p.energyRecovUntilMs > 0L) cancelEnergyRecovery(p);
        return true;
    }

    static boolean tryHandleRegionNpcTalk(
        PlayerAccount p, int npcTemplateId, String portraitStr, String npcName, boolean isQuestTarget
    ) {
        if (npcTemplateId == 41 && (p.mapId == 8 || p.mapId == 20 || p.mapId == HubWorldManager.MAP_FUTURE_HUB)) {
            boolean canDarkAbyss = QuestManager.checkMapGateReason(p, 44) == null;
            if (p.mapId == 8) {
                if (QuestManager.checkMapGateReason(p, 20) != null) {
                    NpcDialogueManager.openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                        "Cỗ máy thời gian cần vượt qua thử thách Chương 2! Hãy đánh bại Fide Đại Đế trước khi đến Tương Lai.",
                        NpcDialogueManager.withOptionalQuest(isQuestTarget, "Đóng"));
                    return true;
                }
                String[] opts = canDarkAbyss
                    ? NpcDialogueManager.withOptionalQuest(isQuestTarget, "Đến Căn Cứ Tương Lai", "Đến Vực U Linh (Tương Lai)", "Đóng")
                    : NpcDialogueManager.withOptionalQuest(isQuestTarget, "Đến Căn Cứ Tương Lai", "Đóng");
                NpcDialogueManager.openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                    "Ta là Trunks Tương Lai! Cỗ máy thời gian đã sẵn sàng đưa bạn tới Căn Cứ Tương Lai an toàn.", opts);
                return true;
            }
            String[] opts = canDarkAbyss
                ? NpcDialogueManager.withOptionalQuest(isQuestTarget, "Quay về Hiện Tại (Làng Aru)", "Đến Vực U Linh (Tương Lai)", "Đóng")
                : NpcDialogueManager.withOptionalQuest(isQuestTarget, "Quay về Hiện Tại (Làng Aru)", "Đóng");
            NpcDialogueManager.openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                "Đây là Căn Cứ Tương Lai an toàn, bước qua cổng phải là Thành phố phía tây. Bạn muốn đi đâu?", opts);
            return true;
        }
        if (npcTemplateId == 42 && (p.mapId == 18 || p.mapId == 72 || p.mapId == HubWorldManager.MAP_MAGIOI_HUB)) {
            if (p.mapId == 18) {
                if (QuestManager.checkMapGateReason(p, 72) == null) {
                    NpcDialogueManager.openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                        "Ta là Thần Vũ Trụ Shin! Phong ấn Ma Giới đã mở, hãy cùng ta tiến tới Doanh Trại Ma Giới để chuẩn bị đối đầu Ma Bư!",
                        NpcDialogueManager.withOptionalQuest(isQuestTarget, "Đến Doanh Trại Ma Giới", "Đóng"));
                } else {
                    NpcDialogueManager.openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                        "Cánh cổng tới Vùng Ma Giới đang phong ấn! Hãy đánh bại Hoàng Đế Băng Giá Cooler (Chương 5) trước.",
                        NpcDialogueManager.withOptionalQuest(isQuestTarget, "Đóng"));
                }
                return true;
            }
            NpcDialogueManager.openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                "Đây là Doanh Trại Ma Giới an toàn, đi sang phải sẽ tới Cửa Tàu Babidi. Bạn muốn quay về Thần Điện không?",
                NpcDialogueManager.withOptionalQuest(isQuestTarget, "Quay về Thần Điện (#18)", "Đóng"));
            return true;
        }
        if (npcTemplateId == 26 && p.mapId == 35) {
            boolean hasGate = (QuestManager.checkMapGateReason(p, 34) == null);
            String msg = hasGate
                ? "Võ đài Xên Bọ Hung đang mở! Chiến binh muốn bước thẳng lên sàn đấu chứ?"
                : "Hãy hoàn thành nhiệm vụ dẫn tới Võ đài Xên Bọ Hung trước khi bước vào sàn đấu!";
            String[] opts = FeatureFlags.ENABLE_MARTIAL_ARTS_ARENA
                ? (hasGate
                    ? NpcDialogueManager.withOptionalQuest(isQuestTarget, "Vào Võ đài Xên Bọ Hung", "Đại hội võ thuật", "Đóng")
                    : NpcDialogueManager.withOptionalQuest(isQuestTarget, "Đại hội võ thuật", "Đóng"))
                : (hasGate
                    ? NpcDialogueManager.withOptionalQuest(isQuestTarget, "Vào Võ đài Xên Bọ Hung", "Đóng")
                    : NpcDialogueManager.withOptionalQuest(isQuestTarget, "Đóng"));
            NpcDialogueManager.openNpcMenu(p, npcTemplateId, portraitStr, npcName, msg, opts);
            return true;
        }
        if ((npcTemplateId == 31 || npcTemplateId == 9) && p.mapId == 13) {
            if (!FeatureFlags.ENABLE_ENDGAME_EXPANSION_REGIONS) {
                NpcDialogueManager.openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                    "Cánh cổng tới Hành tinh Kanassa / Vampa đang phong ấn — sẽ mở khi ra bản mở rộng Lv.80 → Lv.150!",
                    NpcDialogueManager.withOptionalQuest(isQuestTarget, "Đóng"));
                return true;
            }
            if (npcTemplateId == 31) {
                NpcDialogueManager.openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                    "Ta là Bardock! Chiến binh muốn hành quân tới Hành tinh Kanassa chứ?",
                    NpcDialogueManager.withOptionalQuest(isQuestTarget, "Tới Kanassa", "Đóng"));
            } else {
                NpcDialogueManager.openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                    "Hành tinh Vampa đầy hiểm nguy, ngươi có dám tới thử sức không?",
                    NpcDialogueManager.withOptionalQuest(isQuestTarget, "Tới Vampa", "Đóng"));
            }
            return true;
        }
        return false;
    }

    static boolean tryHandleRegionNpcSelect(PlayerAccount p, int npcId, String chosen) {
        if (p == null || chosen == null) return false;
        switch (chosen) {
            case "Đến Căn Cứ Tương Lai":
            case "Đến Tương Lai (TP.Phía Tây)":
                NpcDialogueManager.travelViaNpc(p, FeatureFlags.ENABLE_HUB_MAPS ? HubWorldManager.MAP_FUTURE_HUB : 20, 480f);
                return true;
            case "Đến Vực U Linh (Tương Lai)":
                NpcDialogueManager.travelViaNpc(p, 44, 420f);
                return true;
            case "Quay về Hiện Tại (Làng Aru)":
                NpcDialogueManager.travelViaNpc(p, 8, 880f);
                return true;
            case "Đến Doanh Trại Ma Giới":
            case "Đến Vùng Ma Giới (Cửa Tàu Babidi)":
                NpcDialogueManager.travelViaNpc(p, FeatureFlags.ENABLE_HUB_MAPS ? HubWorldManager.MAP_MAGIOI_HUB : 72, 480f);
                return true;
            case "Quay về Thần Điện (#18)":
                NpcDialogueManager.travelViaNpc(p, 18, 1460f);
                return true;
            case "Vào Võ đài Xên Bọ Hung":
                NpcDialogueManager.travelViaNpc(p, 34, 360f);
                return true;
            case "Tới Kanassa":
                if (!FeatureFlags.ENABLE_ENDGAME_EXPANSION_REGIONS) {
                    PacketWriter.sendToast(p.conn, "Cánh cổng tới Hành tinh Kanassa / Vampa đang phong ấn — sẽ mở khi ra bản mở rộng Lv.80 → Lv.150!");
                    return true;
                }
                NpcDialogueManager.travelViaNpc(p, FeatureFlags.ENABLE_HUB_MAPS ? HubExpansionManager.MAP_KANASSA_HUB : 49, 480f);
                return true;
            case "Tới Vampa":
                if (!FeatureFlags.ENABLE_ENDGAME_EXPANSION_REGIONS) {
                    PacketWriter.sendToast(p.conn, "Cánh cổng tới Hành tinh Kanassa / Vampa đang phong ấn — sẽ mở khi ra bản mở rộng Lv.80 → Lv.150!");
                    return true;
                }
                NpcDialogueManager.travelViaNpc(p, FeatureFlags.ENABLE_HUB_MAPS ? HubExpansionManager.MAP_VAMPA_HUB : 60, 480f);
                return true;
            default:
                return false;
        }
    }
}
