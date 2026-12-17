package tlr.server;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * Điều phối 7 map ảo Ngọc Rồng Sao Đen (#111..#117, mỗi map 5 khu 0..4), quái canh & NPC #32 (<= 400 dòng).
 */
public final class BlackStarMapNpcHelper {
    public static final int NPC_DARK_STAR_SHENRON = 32;
    public static final int BLACK_STAR_ZONES = 5;
    public static final int MAP_BASE = 110;
    public static final int RETURN_MAP_ID = FeatureFlags.ENABLE_HUB_MAPS ? HubWorldManager.MAP_SPACEPORT_EARTH : 28;
    public static final float RETURN_X = FeatureFlags.ENABLE_HUB_MAPS ? 1460f : 1880f;
    public static final float RETURN_Y = FeatureFlags.ENABLE_HUB_MAPS ? (HubWorldManager.SPACEPORT_FLOOR_Y + 68f) : 360f;
    static final float KAME_NPC_X = FeatureFlags.ENABLE_HUB_MAPS ? HubWorldManager.SPACEPORT_OMEGA_X : 2040f;
    static final int[] ENTRY_HUB_MAPS = FeatureFlags.ENABLE_HUB_MAPS
        ? new int[]{HubWorldManager.MAP_SPACEPORT_EARTH, HubWorldManager.MAP_SPACEPORT_NAMEK, HubWorldManager.MAP_SPACEPORT_XAYDA}
        : new int[]{28};

    public static boolean isEntryHubMap(int mapId) {
        for (int m : ENTRY_HUB_MAPS) if (m == mapId) return true;
        return false;
    }

    public static int returnMapFor(PlayerAccount p) {
        if (!FeatureFlags.ENABLE_HUB_MAPS || p == null) return RETURN_MAP_ID;
        return HubWorldManager.spaceportMapForClass(p.classId);
    }
    static final float IN_MAP_NPC_X = 420f;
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

    private BlackStarMapNpcHelper() {}

    public static void registerVirtualMapsAndSpawns() {
        if (!FeatureFlags.ENABLE_BLACK_STAR_EVENT) return;
        float npcY = FeatureFlags.ENABLE_HUB_MAPS ? HubWorldManager.SPACEPORT_FLOOR_Y : 360f;
        for (int hubMap : ENTRY_HUB_MAPS) {
            List<WorldConfig.NpcSpawnSpec> hubNpcs = WorldConfig.MAP_NPCS.get(hubMap);
            boolean hasNpc = false;
            if (hubNpcs != null) {
                for (WorldConfig.NpcSpawnSpec s : hubNpcs) {
                    if (s != null && s.npcTemplateId == NPC_DARK_STAR_SHENRON) { hasNpc = true; break; }
                }
            }
            if (!hasNpc) {
                WorldConfig.addNpcOnSurface(hubMap, NPC_DARK_STAR_SHENRON, KAME_NPC_X, npcY);
            }
        }
        for (int star = 1; star <= 7; star++) {
            int mapId = MAP_BASE + star;
            DataMain.MapDef md = DataMain.MAPS.get(mapId);
            if (md == null) {
                int baseVisId = VISUAL_MAP_BY_STAR[star];
                DataMain.MapDef baseMd = DataMain.MAPS.get(baseVisId);
                if (baseMd == null) continue;
                md = new DataMain.MapDef();
                md.id = mapId;
                md.visualMapId = baseVisId;
                md.name = "Hành tinh Sao Đen " + star + " sao";
                md.tileW = baseMd.tileW;
                md.tileH = baseMd.tileH;
                md.cols = baseMd.cols;
                md.rows = baseMd.rows;
                md.pixelW = baseMd.pixelW;
                md.pixelH = baseMd.pixelH;
                md.bounds.addAll(baseMd.bounds);
                DataMain.MAPS.put(mapId, md);
            }

            WorldConfig.MAP_NPCS.remove(mapId);
            WorldConfig.MAP_MOBS.remove(mapId);
            WorldConfig.addNpcOnGround(mapId, NPC_DARK_STAR_SHENRON, IN_MAP_NPC_X);
            int[] ms = MOB_SPEC_BY_STAR[star];
            float mobMaxX = Math.max(5800f, md.pixelW - 260f);
            WorldConfig.placeRelayMapMobs(mapId, ms[0], ms[1], ms[2], ms[3], 0, 0, 1200f, mobMaxX, true);
        }
    }

    public static boolean tryHandleNpcTalk(PlayerAccount p, int npcTemplateId) {
        if (!FeatureFlags.ENABLE_BLACK_STAR_EVENT || p == null || npcTemplateId != NPC_DARK_STAR_SHENRON) return false;
        if (WorldRegions.isBlackStarMap(p.mapId)) {
            openInMapMenu(p);
        } else if (isEntryHubMap(p.mapId)) {
            openKameMenu(p);
        } else {
            PacketWriter.sendToast(p.conn, FeatureFlags.ENABLE_HUB_MAPS
                ? "Hãy gặp Omega Shenron tại Trạm tàu vũ trụ!" : "Hãy gặp Omega Shenron tại Đảo Kame!");
        }
        return true;
    }

    public static boolean tryHandleNpcMenuSelect(PlayerAccount p, int npcId, String chosen) {
        if (!FeatureFlags.ENABLE_BLACK_STAR_EVENT || p == null || npcId != NPC_DARK_STAR_SHENRON || chosen == null) {
            return false;
        }
        if ("Đóng".equals(chosen)) return true;
        if ("Thông tin".equals(chosen)) {
            String[] port = new String[1];
            String name = npcTitleAndPortrait(port);
            NpcDialogueManager.openNpcMenu(p, NPC_DARK_STAR_SHENRON, port[0], name,
                BlackStarEventManager.formatPlayerBuffSummary(p.playerId), new String[]{"Đóng"});
            return true;
        }
        if (!WorldRegions.isBlackStarMap(p.mapId)) {
            if (!isEntryHubMap(p.mapId)) {
                PacketWriter.sendToast(p.conn, FeatureFlags.ENABLE_HUB_MAPS
                    ? "Hãy gặp Omega Shenron tại Trạm tàu vũ trụ!" : "Hãy gặp Omega Shenron tại Đảo Kame!");
                return true;
            }
            if ("Tham gia".equals(chosen)) {
                if (!BlackStarEventManager.isEventActive()) {
                    PacketWriter.sendToast(p.conn, "Sự kiện Ngọc Rồng Sao Đen hiện đã đóng!");
                    openKameMenu(p);
                    return true;
                }
                openStarShipMenu(p);
            }
            return true;
        }
        if ("Về Trạm tàu".equals(chosen) || "Về Đảo Kame".equals(chosen)) {
            if (p.hp <= 0L) {
                TlrServerMain.handleDeathReviveAction(p, GameWorld.ZONES != null ? GameWorld.getZone(p.mapId, p.zoneId) : null, (byte) 2);
                return true;
            }
            synchronized (p) {
                if (!WorldRegions.isBlackStarMap(p.mapId)) return true;
                if (p.isCrowdControlled(System.currentTimeMillis())) {
                    PacketWriter.sendToast(p.conn, "Đang bị khống chế, không thể rời bản đồ!");
                    return true;
                }
                if (p.energyRecovUntilMs > 0L) GameWorld.cancelEnergyRecovery(p);
                int destMap = returnMapFor(p);
                MapTransferManager.joinZoneAndSendMap(
                    p, destMap, MapTransferManager.pickZoneForMapChange(destMap), RETURN_X, RETURN_Y, false);
            }
            return true;
        }
        if ("Phù hộ".equals(chosen)) {
            if (!BlackStarEventManager.isPlayerHoldingBall(p.playerId)) {
                PacketWriter.sendToast(p.conn, "Chỉ người đang ôm Ngọc Rồng Sao Đen mới có thể mua Phù hộ!");
                return true;
            }
            String[] port = new String[1];
            String name = npcTitleAndPortrait(port);
            NpcDialogueManager.openNpcMenu(p, NPC_DARK_STAR_SHENRON, port[0], name,
                "Chọn Phù hộ tăng HP, KI, SĐ khi ôm Ngọc Rồng Sao Đen (rơi ngọc hoặc chết sẽ mất buff).",
                new String[]{"Phù hộ x3 (50 Ngọc)", "Phù hộ x7 (100 Ngọc)", "Đóng"});
            return true;
        }
        if ("Phù hộ x3 (50 Ngọc)".equals(chosen)) {
            BlackStarEventManager.tryPurchaseHoldProtection(p, 3);
            return true;
        }
        if ("Phù hộ x7 (100 Ngọc)".equals(chosen)) {
            BlackStarEventManager.tryPurchaseHoldProtection(p, 7);
            return true;
        }
        return true;
    }

    private static String npcTitleAndPortrait(String[] outPortrait) {
        DataMain.NpcTemplateDef npc = DataMain.NPCS.get(NPC_DARK_STAR_SHENRON);
        outPortrait[0] = (npc != null && npc.portraitFrame > 0) ? String.valueOf(npc.portraitFrame) : "303203";
        return npc != null ? npc.name : "Omega Shenron";
    }

    private static void openKameMenu(PlayerAccount p) {
        String[] port = new String[1];
        String name = npcTitleAndPortrait(port);
        if (!BlackStarEventManager.isEventActive()) {
            NpcDialogueManager.openNpcMenu(p, NPC_DARK_STAR_SHENRON, port[0], name,
                "Ngọc rồng sao đen mở cửa từ 20:00 - 21:00 hằng ngày.", new String[]{"Thông tin", "Đóng"});
            return;
        }
        NpcDialogueManager.openNpcMenu(p, NPC_DARK_STAR_SHENRON, port[0], name,
            "Ngọc rồng sao đen đã mở cửa", new String[]{"Tham gia", "Thông tin", "Đóng"});
    }

    static void openStarShipMenu(PlayerAccount p) {
        List<int[]> rows = new ArrayList<>(7);
        List<String> labels = new ArrayList<>(7);
        for (int star = 1; star <= 7; star++) {
            rows.add(new int[]{3, star, 0, 0});
            labels.add("Hành tinh " + star + " sao");
        }
        SpaceportCapsuleManager.sendShipMenu(p, rows, labels);
    }

    private static void openInMapMenu(PlayerAccount p) {
        String[] port = new String[1];
        String name = npcTitleAndPortrait(port);
        int star = WorldRegions.blackStarStarOfMap(p.mapId);
        BlackStarEventManager.BallState bs = BlackStarEventManager.isEventActive()
            ? BlackStarEventManager.getBallState(star, p.zoneId) : null;
        String zoneStatus;
        if (bs == null) {
            zoneStatus = "Khu " + p.zoneId + ": Đang đóng.";
        } else if (bs.won) {
            zoneStatus = "Khu " + p.zoneId + ": Đã xong.";
        } else if (bs.holderPlayerId == p.playerId) {
            int mult = BlackStarEventManager.getHoldProtectionMultiplier(p.playerId);
            zoneStatus = "Khu " + p.zoneId + ": Bạn đang ôm ngọc" + (mult > 1 ? (" (Phù hộ x" + mult + ").") : " (Chưa Phù hộ).");
        } else if (bs.holderPlayerId > 0) {
            zoneStatus = "Khu " + p.zoneId + ": " + bs.holderName + " đang ôm ngọc.";
        } else {
            zoneStatus = "Khu " + p.zoneId + ": Còn ngọc.";
        }
        DataMain.MapDef curMd = DataMain.MAPS.get(p.mapId);
        String mapTitle = (curMd != null && curMd.name != null && !curMd.name.isEmpty())
            ? curMd.name : ("Hành tinh Sao Đen " + star + " sao");
        NpcDialogueManager.openNpcMenu(p, NPC_DARK_STAR_SHENRON, port[0], name,
            mapTitle + "\n" + zoneStatus,
            new String[]{"Phù hộ", "Thông tin", FeatureFlags.ENABLE_HUB_MAPS ? "Về Trạm tàu" : "Về Đảo Kame", "Đóng"});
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

    static void enterStarFromShipMenu(PlayerAccount p, int star) {
        if (!FeatureFlags.ENABLE_BLACK_STAR_EVENT || p == null || star < 1 || star > 7) return;
        String toastMsg = null;
        synchronized (p) {
            long now = System.currentTimeMillis();
            if (!BlackStarEventManager.isEventActive()) {
                toastMsg = "Sự kiện Ngọc Rồng Sao Đen hiện đã đóng!";
            } else if (!isEntryHubMap(p.mapId) || WorldRegions.isDoanhTraiMap(p.mapId)) {
                toastMsg = FeatureFlags.ENABLE_HUB_MAPS ? "Hãy gặp Omega Shenron tại Trạm tàu vũ trụ!" : "Hãy gặp Omega Shenron tại Đảo Kame!";
            } else if (Math.abs(p.x - KAME_NPC_X) > 550f) {
                toastMsg = FeatureFlags.ENABLE_HUB_MAPS ? "Hãy lại gần Omega Shenron tại Trạm tàu vũ trụ!" : "Hãy lại gần Omega Shenron tại Đảo Kame!";
            } else if (p.hp <= 0L) {
                toastMsg = "Không thể vào Hành tinh Sao Đen khi đang kiệt sức!";
            } else if (p.isCrowdControlled(now)) {
                toastMsg = "Đang bị khống chế, không thể di chuyển!";
            } else if (now - p.lastMapChangeMs < 1200L || now < p.skillLockUntilMs) {
                return;
            } else if (FeatureFlags.ENABLE_PLAYER_TRADE && PlayerTradeManager.isInActiveTrade(p.playerId)) {
                toastMsg = "Đang giao dịch, không thể vào Hành tinh Sao Đen!";
            } else if (FeatureFlags.ENABLE_PVP_DUEL && PlayerPvpDuelManager.isInActiveDuel(p.playerId)) {
                toastMsg = "Đang thách đấu PvP 1v1, không thể vào Hành tinh Sao Đen!";
            } else if (FeatureFlags.ENABLE_MARTIAL_ARTS_ARENA && MartialArtsArenaManager.isPlayerInArena(p.playerId)) {
                toastMsg = "Đang thi đấu Đại Hội Võ Thuật!";
            } else if (FeatureFlags.ENABLE_PRIVATE_DUEL_BOSS && PlayerTradeExecutor.isInPrivateDuel(p.playerId)) {
                toastMsg = "Đang khiêu chiến Boss 1v1!";
            } else {
                if (p.energyRecovUntilMs > 0L) GameWorld.cancelEnergyRecovery(p);
                int targetMap = MAP_BASE + star;
                DataMain.MapDef md = DataMain.MAPS.get(targetMap);
                if (md == null) return;
                byte chosenZone = (byte) pickPreferredZoneForStar(star);
                float sy = md.findGroundY(IN_MAP_SPAWN_X) + 68f;
                MapTransferManager.joinZoneAndSendMap(p, targetMap, chosenZone, IN_MAP_SPAWN_X, sy, false);
                String mapLabel = (md.name != null && !md.name.isEmpty()) ? md.name : ("Hành tinh Sao Đen " + star + " sao");
                toastMsg = "Đã tiến vào " + mapLabel + " Khu " + chosenZone + " (tự động bật Cờ PK)!";
            }
        }
        if (toastMsg != null) PacketWriter.sendToast(p.conn, toastMsg);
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
                int destMap = returnMapFor(pl);
                byte destZone = MapTransferManager.pickZoneForMapChange(destMap);
                MapTransferManager.joinZoneAndSendMap(pl, destMap, destZone, RETURN_X, RETURN_Y, false);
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

    static void sendEventActiveState(com.esotericsoftware.kryonet.Connection conn, boolean active) {
        if (!FeatureFlags.ENABLE_BLACK_STAR_EVENT || conn == null || !conn.isConnected()) return;
        PacketWriter.send(conn, 92, out -> { out.writeByte(62); out.writeByte(2); out.writeBoolean(active); });
    }

    static void broadcastEventActiveState(boolean active) {
        if (!FeatureFlags.ENABLE_BLACK_STAR_EVENT) return;
        Set<PlayerAccount> targets = Collections.newSetFromMap(new IdentityHashMap<>());
        targets.addAll(TlrServerMain.getOnlinePlayers());
        if (GameWorld.ZONES != null) for (GameWorld.ZoneInstance z : GameWorld.ZONES.values()) if (z != null) targets.addAll(z.players);
        for (PlayerAccount pl : targets) if (pl != null) sendEventActiveState(pl.conn, active);
    }

    static void dispatchTickToasts(int zi, int announceMapId, String zoneAnnounce, int holderToastPid, String holderToast) {
        if (zoneAnnounce != null && GameWorld.ZONES != null) {
            GameWorld.ZoneInstance z = GameWorld.getZone(announceMapId, (byte) zi);
            if (z != null) {
                for (PlayerAccount pl : z.players) if (pl != null && pl.conn != null && pl.conn.isConnected()) PacketWriter.sendToast(pl.conn, zoneAnnounce);
                z.broadcast(5, out -> { out.writeByte(2); out.writeInt(0); out.writeUTF("THÔNG BÁO"); out.writeUTF(zoneAnnounce); });
            }
        }
        if (holderToast != null && holderToastPid > 0) {
            PlayerAccount hp = PlayerTradeExecutor.findOnlinePlayer(holderToastPid);
            if (hp != null && hp.conn != null && hp.conn.isConnected()) PacketWriter.sendToast(hp.conn, holderToast);
        }
    }
}
