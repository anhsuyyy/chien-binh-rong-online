package tlr.server;

import java.util.ArrayList;
import java.util.List;

/**
 * Điều phối 7 map ảo Ngọc Rồng Sao Đen (#111..#117, mỗi map 5 khu 0..4), quái canh & NPC #32 (<= 350 dòng).
 */
public final class BlackStarMapNpcHelper {
    public static final int NPC_DARK_STAR_SHENRON = 32;
    public static final int BLACK_STAR_ZONES = 5;
    public static final int MAP_BASE = 110;
    public static final int RETURN_MAP_ID = 28;
    public static final float RETURN_X = 1880f;
    public static final float RETURN_Y = 360f;
    private static final float IN_MAP_NPC_X = 420f;
    private static final float IN_MAP_SPAWN_X = 580f;
    private static final int[] VISUAL_MAP_BY_STAR = {0, 49, 50, 51, 60, 61, 63, 65};
    private static final int[][] MOB_SPEC_BY_STAR = {
        {},
        {50, 55, 55, 57},
        {55, 58, 51, 60},
        {50, 61, 53, 63},
        {130, 64, 131, 66},
        {131, 67, 132, 69},
        {118, 70, 119, 72},
        {119, 73, 120, 75}
    };
    private static final String[] SHORT_BUFF = {
        "", "+20% SĐ", "+30% HP", "+30% KI", "+20% TN", "+25% Vàng", "+8% CM", "+10% Hồi"
    };

    private BlackStarMapNpcHelper() {}

    public static void registerVirtualMapsAndSpawns() {
        if (!FeatureFlags.ENABLE_BLACK_STAR_EVENT) return;
        List<WorldConfig.NpcSpawnSpec> kameNpcs = WorldConfig.MAP_NPCS.get(RETURN_MAP_ID);
        boolean hasKameNpc = false;
        if (kameNpcs != null) {
            for (WorldConfig.NpcSpawnSpec s : kameNpcs) {
                if (s != null && s.npcTemplateId == NPC_DARK_STAR_SHENRON) {
                    hasKameNpc = true;
                    break;
                }
            }
        }
        if (!hasKameNpc) {
            WorldConfig.addNpcOnSurface(RETURN_MAP_ID, NPC_DARK_STAR_SHENRON, 2040f, 360f);
        }
        for (int star = 1; star <= 7; star++) {
            int baseVisId = VISUAL_MAP_BY_STAR[star];
            DataMain.MapDef baseMd = DataMain.MAPS.get(baseVisId);
            if (baseMd == null) continue;
            int mapId = MAP_BASE + star;
            DataMain.MapDef clone = new DataMain.MapDef();
            clone.id = mapId;
            clone.visualMapId = baseVisId;
            clone.name = "Hành tinh Sao Đen " + star + " sao";
            clone.tileW = baseMd.tileW;
            clone.tileH = baseMd.tileH;
            clone.cols = baseMd.cols;
            clone.rows = baseMd.rows;
            clone.pixelW = baseMd.pixelW;
            clone.pixelH = baseMd.pixelH;
            clone.bounds.addAll(baseMd.bounds);
            DataMain.MAPS.put(mapId, clone);

            WorldConfig.MAP_NPCS.remove(mapId);
            WorldConfig.MAP_MOBS.remove(mapId);
            WorldConfig.addNpcOnGround(mapId, NPC_DARK_STAR_SHENRON, IN_MAP_NPC_X);
            int[] ms = MOB_SPEC_BY_STAR[star];
            WorldConfig.placeRelayMapMobs(mapId, ms[0], ms[1], ms[2], ms[3], 0, 0, 1200f, 5800f, true);
        }
    }

    public static boolean tryHandleNpcTalk(PlayerAccount p, int npcTemplateId) {
        if (!FeatureFlags.ENABLE_BLACK_STAR_EVENT || p == null || npcTemplateId != NPC_DARK_STAR_SHENRON) return false;
        if (WorldRegions.isBlackStarMap(p.mapId)) {
            openInMapMenu(p);
        } else {
            openKameMenu(p);
        }
        return true;
    }

    public static boolean tryHandleNpcMenuSelect(PlayerAccount p, int npcId, String chosen) {
        if (!FeatureFlags.ENABLE_BLACK_STAR_EVENT || p == null || npcId != NPC_DARK_STAR_SHENRON || chosen == null) {
            return false;
        }
        if ("Về Đảo Kame".equals(chosen)) {
            synchronized (p) {
                if (!WorldRegions.isBlackStarMap(p.mapId)) return true;
                if (p.hp <= 0L) {
                    ejectDeadPlayerToKame(p);
                    return true;
                }
                if (p.energyRecovUntilMs > 0L) GameWorld.cancelEnergyRecovery(p);
                MapTransferManager.joinZoneAndSendMap(
                    p, RETURN_MAP_ID, MapTransferManager.pickZoneForMapChange(RETURN_MAP_ID), RETURN_X, RETURN_Y, false);
            }
            return true;
        }
        if (WorldRegions.isBlackStarMap(p.mapId)) return true;
        if ("Quay lại".equals(chosen)) {
            openKameMenu(p);
            return true;
        }
        if ("Sao Đen 1-3 Sao".equals(chosen)) {
            openStarGroupMenu(p, 1, 3);
            return true;
        }
        if ("Sao Đen 4-6 Sao".equals(chosen)) {
            openStarGroupMenu(p, 4, 6);
            return true;
        }
        int star = parseChosenStar(chosen);
        if (star >= 1 && star <= 7) {
            tryEnterStarMap(p, star);
        }
        return true;
    }

    private static String npcTitleAndPortrait(String[] outPortrait) {
        DataMain.NpcTemplateDef npc = DataMain.NPCS.get(NPC_DARK_STAR_SHENRON);
        outPortrait[0] = (npc != null && npc.portraitFrame > 0) ? String.valueOf(npc.portraitFrame) : "303200";
        return npc != null ? npc.name : "Rồng Thần Sao Đen";
    }

    private static void openKameMenu(PlayerAccount p) {
        String[] port = new String[1];
        String name = npcTitleAndPortrait(port);
        if (!BlackStarEventManager.isEventActive()) {
            String buffs = BlackStarEventManager.formatPlayerBuffSummary(p.playerId);
            String text = "Sự kiện Ngọc Rồng Sao Đen mở hằng ngày từ 20:00 - 21:00.\n" + buffs;
            NpcDialogueManager.openNpcMenu(p, NPC_DARK_STAR_SHENRON, port[0], name, text, new String[]{"Đóng"});
            return;
        }
        StringBuilder sb = new StringBuilder("Ngọc Rồng Sao Đen đang mở trên 7 hành tinh (5 khu/map, giữ 5 phút):\n");
        for (int s = 1; s <= 7; s++) {
            if (s > 1) sb.append(s == 5 ? "\n" : " | ");
            sb.append(s).append(" sao (").append(SHORT_BUFF[s]).append("): còn ")
              .append(countRemainingZonesForStar(s)).append("/5");
        }
        String[] opts = new String[]{
            "Sao Đen 1-3 Sao",
            "Sao Đen 4-6 Sao",
            starOptionLabel(7),
            "Đóng"
        };
        NpcDialogueManager.openNpcMenu(p, NPC_DARK_STAR_SHENRON, port[0], name, sb.toString(), opts);
    }

    private static void openStarGroupMenu(PlayerAccount p, int fromStar, int toStar) {
        String[] port = new String[1];
        String name = npcTitleAndPortrait(port);
        if (!BlackStarEventManager.isEventActive()) {
            openKameMenu(p);
            return;
        }
        String[] opts = new String[]{
            starOptionLabel(fromStar),
            starOptionLabel(fromStar + 1),
            starOptionLabel(toStar),
            "Quay lại"
        };
        NpcDialogueManager.openNpcMenu(p, NPC_DARK_STAR_SHENRON, port[0], name,
            "Chọn Hành tinh Sao Đen (" + fromStar + " - " + toStar + " sao) để tham gia tranh đoạt:", opts);
    }

    private static void openInMapMenu(PlayerAccount p) {
        String[] port = new String[1];
        String name = npcTitleAndPortrait(port);
        int star = WorldRegions.blackStarStarOfMap(p.mapId);
        String text = "Hành tinh Sao Đen " + star + " sao (" + SHORT_BUFF[star] + ") — Trạng thái 5 khu:\n"
            + formatMapZonesStatus(star);
        NpcDialogueManager.openNpcMenu(p, NPC_DARK_STAR_SHENRON, port[0], name, text, new String[]{"Về Đảo Kame", "Đóng"});
    }

    static int countRemainingZonesForStar(int star) {
        if (star < 1 || star > 7) return 0;
        int rem = 0;
        for (int zi = 0; zi < BLACK_STAR_ZONES; zi++) {
            BlackStarEventManager.BallState bs = BlackStarEventManager.getBallState(star, zi);
            if (bs != null && !bs.won) rem++;
        }
        return rem;
    }

    static int pickPreferredZoneForStar(int star) {
        int mapId = MAP_BASE + Math.max(1, Math.min(7, star));
        int bestOpen = -1, bestOpenPop = Integer.MAX_VALUE, bestAny = 0, bestAnyPop = Integer.MAX_VALUE;
        for (int zi = 0; zi < BLACK_STAR_ZONES; zi++) {
            BlackStarEventManager.BallState bs = BlackStarEventManager.getBallState(star, zi);
            int pop = GameWorld.ZONES != null ? GameWorld.getZone(mapId, zi).players.size() : 0;
            if (bs != null && !bs.won) {
                if (bs.holderPlayerId == 0 && pop < MapTransferManager.MAP_CHANGE_ZONE_CAPACITY) return zi;
                if (pop < bestOpenPop) { bestOpenPop = pop; bestOpen = zi; }
            }
            if (pop < bestAnyPop) { bestAnyPop = pop; bestAny = zi; }
        }
        return bestOpen >= 0 ? bestOpen : bestAny;
    }

    static String formatMapZonesStatus(int star) {
        StringBuilder sb = new StringBuilder();
        boolean active = BlackStarEventManager.isEventActive();
        for (int zi = 0; zi < BLACK_STAR_ZONES; zi++) {
            if (zi > 0) sb.append(zi == 3 ? "\n" : " | ");
            BlackStarEventManager.BallState bs = (active && star >= 1 && star <= 7) ? BlackStarEventManager.getBallState(star, zi) : null;
            sb.append("Khu ").append(zi).append(": ");
            if (bs == null) sb.append("Đang đóng");
            else if (bs.won) sb.append("Đã xong");
            else if (bs.holderPlayerId > 0) sb.append(bs.holderName).append(" đang ôm");
            else sb.append("Còn ngọc");
        }
        return sb.toString();
    }

    private static String starOptionLabel(int star) {
        return star + " Sao (" + SHORT_BUFF[star] + ")\n(còn " + countRemainingZonesForStar(star) + "/5)";
    }

    private static int parseChosenStar(String chosen) {
        if (chosen == null || chosen.isEmpty()) return -1;
        char c = chosen.charAt(0);
        if (c >= '1' && c <= '7' && (chosen.startsWith(c + " Sao") || chosen.startsWith(c + "★"))) {
            return c - '0';
        }
        return -1;
    }

    private static void tryEnterStarMap(PlayerAccount p, int star) {
        if (!BlackStarEventManager.isEventActive()) {
            PacketWriter.sendToast(p.conn, "Sự kiện Ngọc Rồng Sao Đen hiện đã đóng!");
            return;
        }
        if (p.hp <= 0L) {
            PacketWriter.sendToast(p.conn, "Không thể vào Hành tinh Sao Đen khi đang kiệt sức!");
            return;
        }
        if (FeatureFlags.ENABLE_PLAYER_TRADE && PlayerTradeManager.isInActiveTrade(p.playerId)) {
            PacketWriter.sendToast(p.conn, "Đang giao dịch, không thể vào Hành tinh Sao Đen!");
            return;
        }
        if (FeatureFlags.ENABLE_PVP_DUEL && PlayerPvpDuelManager.isInActiveDuel(p.playerId)) {
            PacketWriter.sendToast(p.conn, "Đang thách đấu PvP 1v1, không thể vào Hành tinh Sao Đen!");
            return;
        }
        if (FeatureFlags.ENABLE_MARTIAL_ARTS_ARENA && MartialArtsArenaManager.isPlayerInArena(p.playerId)) {
            PacketWriter.sendToast(p.conn, "Đang thi đấu Đại Hội Võ Thuật!");
            return;
        }
        if (FeatureFlags.ENABLE_PRIVATE_DUEL_BOSS && PlayerTradeExecutor.isInPrivateDuel(p.playerId)) {
            PacketWriter.sendToast(p.conn, "Đang khiêu chiến Boss 1v1!");
            return;
        }
        if (p.energyRecovUntilMs > 0L) GameWorld.cancelEnergyRecovery(p);
        int targetMap = MAP_BASE + star;
        DataMain.MapDef md = DataMain.MAPS.get(targetMap);
        if (md == null) return;
        byte chosenZone = (byte) pickPreferredZoneForStar(star);
        float sy = md.findGroundY(IN_MAP_SPAWN_X) + 68f;
        MapTransferManager.joinZoneAndSendMap(p, targetMap, chosenZone, IN_MAP_SPAWN_X, sy, false);
        PacketWriter.sendToast(p.conn, "Đã tiến vào Hành tinh Sao Đen " + star + " sao Khu " + chosenZone + " (tự động bật Cờ PK)!");
    }

    public static void ejectDeadPlayerToKame(PlayerAccount p) {
        if (p == null) return;
        synchronized (p) {
            if (!WorldRegions.isBlackStarMap(p.mapId) || p.hp > 0L) return;
            GameWorld.ZoneInstance z = GameWorld.getZone(p.mapId, p.zoneId);
            GameWorld.ensureHumanFormOnRevive(z, p);
            p.isFlying = false;
            p.hp = 1L;
            p.mp = 1L;
            p.pkType = 0;
            byte destZone = MapTransferManager.pickZoneForMapChange(RETURN_MAP_ID);
            MapTransferManager.joinZoneAndSendMap(p, RETURN_MAP_ID, destZone, RETURN_X, RETURN_Y, false);
            if (p.conn != null && p.conn.isConnected()) {
                PacketWriter.sendHpMpUpdate(p.conn, p);
                PacketWriter.send(p.conn, 30, out -> out.writeByte(0));
                PacketWriter.sendToast(p.conn, "Bạn đã kiệt sức tại Hành tinh Sao Đen và được đưa về Đảo Kame!");
            }
            GameWorld.getZone(p.mapId, p.zoneId).broadcast(17, out -> {
                out.writeByte(1);
                out.writeInt(p.playerId);
            });
            p.save();
        }
    }

    public static void ejectAllPlayersToKame(String reason) {
        if (GameWorld.ZONES == null) return;
        List<PlayerAccount> toEject = new ArrayList<>();
        for (int star = 1; star <= 7; star++) {
            int mapId = MAP_BASE + star;
            for (byte zi = 0; zi < BLACK_STAR_ZONES; zi++) {
                GameWorld.ZoneInstance z = GameWorld.getZone(mapId, zi);
                if (z != null && !z.players.isEmpty()) {
                    toEject.addAll(z.players);
                }
            }
        }
        for (PlayerAccount pl : toEject) {
            if (pl == null) continue;
            synchronized (pl) {
                if (!WorldRegions.isBlackStarMap(pl.mapId)) continue;
                boolean wasDead = (pl.hp <= 0L);
                if (wasDead) {
                    GameWorld.ensureHumanFormOnRevive(GameWorld.getZone(pl.mapId, pl.zoneId), pl);
                    pl.hp = 1L;
                    pl.mp = 1L;
                }
                pl.isFlying = false;
                pl.pkType = 0;
                byte destZone = MapTransferManager.pickZoneForMapChange(RETURN_MAP_ID);
                MapTransferManager.joinZoneAndSendMap(pl, RETURN_MAP_ID, destZone, RETURN_X, RETURN_Y, false);
                if (wasDead) {
                    if (pl.conn != null && pl.conn.isConnected()) {
                        PacketWriter.sendHpMpUpdate(pl.conn, pl);
                        PacketWriter.send(pl.conn, 30, out -> out.writeByte(0));
                    }
                    GameWorld.getZone(pl.mapId, pl.zoneId).broadcast(17, out -> {
                        out.writeByte(1);
                        out.writeInt(pl.playerId);
                    });
                    pl.save();
                }
                if (reason != null && !reason.isEmpty() && pl.conn != null && pl.conn.isConnected()) {
                    PacketWriter.sendToast(pl.conn, reason);
                }
            }
        }
    }
}
