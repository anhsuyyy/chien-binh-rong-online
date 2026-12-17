package tlr.server;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.esotericsoftware.kryonet.Connection;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Bảo vệ PK an toàn, cooldown đổi/hạ cờ PK (60s), hồi sinh 1 Ngọc kèm miễn thương 3s
 * và phân quyền Admin từ Server/data/admins.json.
 */
public final class SurvivalPkGuardHelper {
    public static final long PK_FLAG_COOLDOWN_MS = 60_000L;
    public static final long REVIVE_IMMUNE_MS = 3_000L;

    private static volatile Path cachedAdminsFile;
    private static volatile long cachedAdminsMtime = Long.MIN_VALUE;
    private static volatile Set<String> cachedAdmins = Collections.emptySet();

    private SurvivalPkGuardHelper() {}

    /** Khu vực an toàn cấm bật cờ PK / PK ngoài trận Duel 1v1: 3 nhà (#1/#6/#11), 3 làng (#3/#8/#13) & Siêu thị (#79). */
    public static boolean isPkSafeMap(int mapId) {
        return mapId == 1 || mapId == 3 || mapId == 6 || mapId == 8 || mapId == 11 || mapId == 13 || mapId == 79;
    }

    public static boolean isReviveImmune(PlayerAccount p, long now) {
        return p != null && p.reviveImmuneUntilMs > now;
    }

    public static void clearReviveImmunity(PlayerAccount p) {
        if (p != null && p.reviveImmuneUntilMs > 0L) {
            p.reviveImmuneUntilMs = 0L;
        }
    }

    public static void handlePkTypeChange(PlayerAccount p, int reqPk) {
        if (p == null) return;
        if (!NroPkFlagHelper.isSelectableFlag(reqPk)) {
            syncPkState(null, p);
            return;
        }
        if (BlackStarEventManager.rejectPkChangeIfHolding(p)
                || PlayerPvpDuelManager.rejectPkChangeIfDueling(p)
                || MartialArtsArenaManager.rejectPkChangeIfInArena(p)) {
            return;
        }
        GameWorld.ZoneInstance z = (GameWorld.ZONES != null) ? GameWorld.getZone(p.mapId, p.zoneId) : null;
        if (reqPk > 0 && isPkSafeMap(p.mapId)) {
            syncPkState(null, p);
            PacketWriter.sendToast(p.conn, "Không thể bật cờ PK tại Khu vực an toàn (Làng khởi đầu / Nhà / Siêu Thị)!");
            return;
        }
        if (reqPk != p.pkType) {
            long now = System.currentTimeMillis();
            if (p.lastPkFlagChangeMs > 0L && now - p.lastPkFlagChangeMs < PK_FLAG_COOLDOWN_MS) {
                long remSec = (PK_FLAG_COOLDOWN_MS - (now - p.lastPkFlagChangeMs) + 999L) / 1000L;
                syncPkState(null, p);
                PacketWriter.sendToast(p.conn, "Chờ " + remSec + " giây nữa mới có thể đổi/hạ cờ PK!");
                return;
            }
            p.pkType = (byte) reqPk;
            p.lastPkFlagChangeMs = now;
            syncPkState(z, p);
            PacketWriter.sendToast(p.conn, p.pkType == NroPkFlagHelper.FLAG_OFF
                ? "Đã tắt cờ!"
                : "Đã bật " + NroPkFlagHelper.flagName(p.pkType) + "!");
            return;
        }
        syncPkState(z, p);
    }

    private static void syncPkState(GameWorld.ZoneInstance z, PlayerAccount p) {
        if (z != null) {
            z.broadcast(79, out -> { out.writeByte(3); out.writeInt(p.playerId); out.writeByte(p.pkType); });
        }
        if (z == null || !z.players.contains(p)) {
            PacketWriter.send(p.conn, 79, out -> { out.writeByte(3); out.writeInt(p.playerId); out.writeByte(p.pkType); });
        }
    }

    public static void handleRevive(PlayerAccount p, int sub) {
        if (p == null) return;
        Connection conn = p.conn;
        if (sub == 1) {
            synchronized (p) {
                if (p.hp > 0L) return;
                if (p.gem < 1L) {
                    PacketWriter.sendToast(conn, "Không đủ 1 Ngọc để hồi sinh tại chỗ!");
                    return;
                }
                GameWorld.ZoneInstance curZ = (GameWorld.ZONES != null) ? GameWorld.getZone(p.mapId, p.zoneId) : null;
                p.gem -= 1L;
                GameWorld.ensureHumanFormOnRevive(curZ, p);
                clearActiveCcOnRevive(curZ, p);
                p.isFlying = false;
                p.hp = p.maxHp;
                p.mp = p.maxMp;
                // Hồi sinh tại chỗ KHÔNG hồi thể lực (stamina); bật miễn nhiễm sát thương & CC trong 3 giây.
                p.reviveImmuneUntilMs = System.currentTimeMillis() + REVIVE_IMMUNE_MS;
                PacketWriter.sendCurrencies(conn, p);
                PacketWriter.sendHpMpUpdate(conn, p);
                PacketWriter.syncPlayerHpMpToZone(p);
                PacketWriter.send(conn, 30, out -> out.writeByte(0));
                if (curZ != null) {
                    curZ.broadcast(79, out -> { out.writeByte(0); out.writeInt(p.playerId); out.writeByte(0); });
                    curZ.broadcast(17, out -> { out.writeByte(1); out.writeInt(p.playerId); });
                }
                PacketWriter.sendToast(conn, "Hồi sinh thành công! Miễn nhiễm sát thương trong 3 giây.");
                p.save();
            }
        } else if (sub == 2) {
            synchronized (p) {
                if (p.hp > 0L) return;
                p.reviveImmuneUntilMs = 0L;
                p.isFlying = false;
                boolean fromBs = WorldRegions.isBlackStarMap(p.mapId);
                if (fromBs) p.pkType = 0;
                GameWorld.ZoneInstance oldZ = (GameWorld.ZONES != null) ? GameWorld.getZone(p.mapId, p.zoneId) : null;
                GameWorld.ensureHumanFormOnRevive(oldZ, p);
                p.hp = 1L;
                p.mp = 1L;
                int dest = fromBs ? BlackStarMapNpcHelper.returnMapFor(p) : WorldConfig.homeMapForClass(p.classId);
                byte destZone = MapTransferManager.pickZoneForMapChange(dest);
                float sx = fromBs ? BlackStarMapNpcHelper.RETURN_X : WorldConfig.homeSpawnXForClass(p.classId);
                float sy = fromBs ? BlackStarMapNpcHelper.RETURN_Y : WorldConfig.homeSpawnYForClass(p.classId);
                GameWorld.joinZoneAndSendMap(p, dest, destZone, sx, sy, false);
                PacketWriter.sendHpMpUpdate(conn, p);
                PacketWriter.send(conn, 30, out -> out.writeByte(0));
                GameWorld.ZoneInstance destZ = (GameWorld.ZONES != null) ? GameWorld.getZone(p.mapId, p.zoneId) : null;
                if (destZ != null) {
                    destZ.broadcast(17, out -> { out.writeByte(1); out.writeInt(p.playerId); });
                }
                PacketWriter.sendToast(conn, fromBs
                    ? (FeatureFlags.ENABLE_HUB_MAPS ? "Đã quay về Trạm tàu vũ trụ!" : "Đã quay về Đảo Kame!")
                    : "Đã quay về nhà! Hãy ăn Đậu thần hoặc gặp Trưởng lão để hồi phục 100% HP và KI.");
                p.save();
            }
        }
    }

    private static void clearActiveCcOnRevive(GameWorld.ZoneInstance z, PlayerAccount p) {
        if (p.clientStunLocked) {
            p.clientStunLocked = false;
            if (z != null) {
                z.broadcast(79, out -> { out.writeByte(12); out.writeInt(p.playerId); out.writeBoolean(false); });
            }
        }
        p.blindUntilMs = 0L;
        p.sleepUntilMs = 0L;
        p.bindUntilMs = 0L;
        p.socolaUntilMs = 0L;
        p.socolaBonusPct = 0;
        if (z != null) {
            GameWorld.releaseTroiOnTarget(z, (byte) 1, p.playerId);
        }
    }

    public static boolean isAuthorizedAdmin(PlayerAccount p) {
        if (p == null) return false;
        if (FeatureFlags.ENABLE_ADMIN_COMMANDS_FOR_ALL) return true;
        return isAuthorizedAdmin(p, false, loadAdminAllowList());
    }

    public static boolean isAuthorizedAdmin(PlayerAccount p, boolean allowAllFlag, Set<String> allowList) {
        if (p == null) return false;
        if (allowAllFlag) return true;
        if (allowList == null || allowList.isEmpty() || p.username == null) return false;
        String uname = p.username.trim().toLowerCase(Locale.ROOT);
        if (uname.isEmpty()) return false;
        if (allowList.contains(uname)) return true;
        for (String entry : allowList) {
            if (entry != null && entry.trim().equalsIgnoreCase(uname)) return true;
        }
        return false;
    }

    private static Set<String> loadAdminAllowList() {
        Path path = TlrServerMain.resolveDataFile("admins.json");
        try {
            if (path == null || !Files.isRegularFile(path)) {
                cachedAdminsFile = path;
                cachedAdminsMtime = -1L;
                cachedAdmins = Collections.emptySet();
                return cachedAdmins;
            }
            long mtime = Files.getLastModifiedTime(path).toMillis();
            if (path.equals(cachedAdminsFile) && mtime == cachedAdminsMtime) {
                return cachedAdmins;
            }
            synchronized (SurvivalPkGuardHelper.class) {
                long mtime2 = Files.getLastModifiedTime(path).toMillis();
                if (path.equals(cachedAdminsFile) && mtime2 == cachedAdminsMtime) {
                    return cachedAdmins;
                }
                String raw = Files.readString(path, StandardCharsets.UTF_8);
                Set<String> parsed = parseAdminUsernames(raw);
                cachedAdminsFile = path;
                cachedAdminsMtime = mtime2;
                cachedAdmins = parsed;
                return parsed;
            }
        } catch (Exception ignored) {
            return Collections.emptySet();
        }
    }

    /** Parse admins.json bằng JsonReader: hỗ trợ mảng ["gm"] hoặc object {"admins":["gm"]} (bỏ qua metadata ngoài "admins"). */
    static Set<String> parseAdminUsernames(String raw) {
        if (raw == null || raw.trim().isEmpty()) return Collections.emptySet();
        try {
            JsonValue root = new JsonReader().parse(raw);
            if (root == null) return Collections.emptySet();
            JsonValue arr = root.isArray() ? root : (root.isObject() ? root.get("admins") : null);
            if (arr == null || !arr.isArray()) return Collections.emptySet();
            Set<String> out = new HashSet<>();
            for (JsonValue v = arr.child; v != null; v = v.next) {
                if (!v.isString()) continue;
                String token = v.asString();
                if (token != null) {
                    token = token.trim().toLowerCase(Locale.ROOT);
                    if (!token.isEmpty()) out.add(token);
                }
            }
            return out.isEmpty() ? Collections.emptySet() : Collections.unmodifiableSet(out);
        } catch (Exception ignored) {
            return Collections.emptySet();
        }
    }
}
