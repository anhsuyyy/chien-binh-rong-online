package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.util.ArrayList;
import java.util.List;

/**
 * Cô lập #88 Doanh Trại Bang Hội thành bản đồ riêng biệt 24/7 cho từng Bang (zoneId = clanId, không giới hạn số Bang, không có Khu).
 * Đồng thời xử lý chặn mở danh sách Khu (cmd=76) cho mọi bản đồ riêng theo Bang (#88 & Phó bản Doanh Trại Độc Nhãn #38..#70).
 */
public final class ClanHallInstanceManager {
    public static final float EXIT_SUPERMARKET_X = 2580f;
    public static final float EXIT_SUPERMARKET_Y = 250f + 68f;

    private ClanHallInstanceManager() {}

    /** Đưa thành viên vào phòng Doanh Trại Bang Hội riêng của Bang mình (tự do 24/7). */
    public static boolean enterClanHall(PlayerAccount p) {
        if (!FeatureFlags.ENABLE_HUB_MAPS || p == null) return false;
        if (FeatureFlags.ENABLE_PLAYER_TRADE && PlayerTradeManager.rejectIfTrading(p)) return false;
        if (p.hp <= 0L) {
            PacketWriter.sendToast(p.conn, "Không thể vào Doanh Trại Bang Hội khi đang kiệt sức!");
            return false;
        }
        if (p.isCrowdControlled(System.currentTimeMillis())) {
            PacketWriter.sendToast(p.conn, "Đang bị khống chế, không thể vào Doanh Trại Bang!");
            return false;
        }
        String gateReason = QuestManager.checkMapGateReason(p, HubExpansionManager.MAP_CLAN_HALL);
        if (gateReason != null) {
            PacketWriter.sendToast(p.conn, gateReason);
            return false;
        }
        ClanDataStore.ClanRecord clan = (FeatureFlags.ENABLE_CLAN_SYSTEM && p.clanId > 0)
            ? ClanManager.getPlayerClan(p) : null;
        if (clan == null) {
            PacketWriter.sendToast(p.conn, "Bạn cần gia nhập hoặc thành lập Bang hội để vào Doanh Trại Bang Hội riêng!");
            return false;
        }
        GameWorld.joinZoneAndSendMap(
            p,
            HubExpansionManager.MAP_CLAN_HALL,
            clan.id,
            460f,
            HubExpansionManager.EXPANSION_FLOOR_Y + 68f,
            false
        );
        PacketWriter.sendToast(p.conn, "Chào mừng về Doanh Trại riêng của Bang [" + clan.name + "]!");
        return true;
    }

    /** Kiểm tra lại quyền Bang khi nhân vật đăng nhập trong #88 Doanh Trại Bang Hội. */
    public static void resolveReconnect(PlayerAccount p) {
        if (p == null || !WorldRegions.isClanHallMap(p.mapId)) return;
        ClanDataStore.ClanRecord clan = (FeatureFlags.ENABLE_CLAN_SYSTEM && p.clanId > 0)
            ? ClanManager.getPlayerClan(p) : null;
        if (clan != null) {
            p.zoneId = clan.id;
            return;
        }
        p.mapId = HubWorldManager.MAP_SUPERMARKET;
        p.zoneId = MapTransferManager.pickZoneForMapChange(HubWorldManager.MAP_SUPERMARKET);
        p.x = EXIT_SUPERMARKET_X;
        p.y = EXIT_SUPERMARKET_Y;
    }

    /** Đưa ngay về #79 Siêu Thị nếu người chơi đang ở #88 khi rời Bang / bị đuổi / giải tán Bang. */
    public static void evictIfInClanHall(PlayerAccount p, String reason) {
        if (p == null || !WorldRegions.isClanHallMap(p.mapId)) return;
        GameWorld.joinZoneAndSendMap(
            p,
            HubWorldManager.MAP_SUPERMARKET,
            MapTransferManager.pickZoneForMapChange(HubWorldManager.MAP_SUPERMARKET),
            EXIT_SUPERMARKET_X,
            EXIT_SUPERMARKET_Y,
            false
        );
        if (reason != null) {
            PacketWriter.sendToast(p.conn, reason);
        }
    }

    /** Kiểm tra định kỳ: đuổi người không còn thuộc Bang chủ phòng #88 và dọn RAM phòng trống. */
    public static void tick() {
        if (!FeatureFlags.ENABLE_HUB_MAPS || GameWorld.ZONES == null) return;
        List<PlayerAccount> intruders = null;
        List<Integer> emptyZoneIds = null;
        for (GameWorld.ZoneInstance z : GameWorld.ZONES.values()) {
            if (z == null || !WorldRegions.isClanHallMap(z.mapId)) continue;
            if (z.players.isEmpty()) {
                if (z.drops.isEmpty()) {
                    if (emptyZoneIds == null) emptyZoneIds = new ArrayList<>();
                    emptyZoneIds.add(z.zoneId);
                }
                continue;
            }
            ClanDataStore.ClanRecord ownerClan = (FeatureFlags.ENABLE_CLAN_SYSTEM && z.zoneId > 0)
                ? ClanManager.getClanById(z.zoneId) : null;
            for (PlayerAccount pl : z.players) {
                if (pl == null || pl.isBoss) continue;
                if (ownerClan == null || pl.clanId != z.zoneId) {
                    if (intruders == null) intruders = new ArrayList<>();
                    intruders.add(pl);
                }
            }
        }
        if (intruders != null) {
            for (PlayerAccount pl : intruders) {
                evictIfInClanHall(pl, "Bạn không còn thuộc Bang chủ của Doanh Trại này! Đã đưa về Siêu Thị.");
            }
        }
        if (emptyZoneIds != null) {
            for (int zid : emptyZoneIds) {
                GameWorld.removePrivateZone(HubExpansionManager.MAP_CLAN_HALL, zid);
            }
        }
    }

    /** Xử lý cmd=76 (Mở danh sách khu): chặn tuyệt đối ở map riêng theo Bang (#88 & #38..#70). */
    public static void handleZoneListRequest(PlayerAccount p) {
        if (p == null || p.conn == null) return;
        Connection conn = p.conn;
        if (WorldRegions.isNoZonePrivateMap(p.mapId)) {
            PacketWriter.sendToast(conn, WorldRegions.isClanHallMap(p.mapId)
                ? "Doanh Trại Bang Hội là bản đồ riêng của Bang, không có khu!"
                : "Phó bản Doanh Trại Độc Nhãn là phòng riêng của Bang, không có khu!");
            return;
        }
        int maxZ = GameWorld.getMaxZones(p.mapId);
        PacketWriter.send(conn, 76, out -> {
            out.writeByte(maxZ);
            for (byte zi = 0; zi < maxZ; zi++) {
                int cnt = GameWorld.getZone(p.mapId, zi).players.size();
                out.writeByte(zi);
                out.writeByte(cnt);
                out.writeByte(15);
            }
        });
    }
}
