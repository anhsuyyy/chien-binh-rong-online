package tlr.server;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Hệ thống Thách đấu PvP 1v1 (cmd=7, <= 360 dòng):
 *  - Wire khớp 100% ady.cm / adz.bc (sub=0 mời) / adz.bd (sub=1 đồng ý & kết thúc: opponentId / 0).
 *  - Đồng bộ pkType=1 khi vào trận & pkType=0 khi kết thúc qua cmd=79 sub=3 (trừ khi đang ôm Sao Đen).
 *  - Toàn bộ PacketWriter & z.broadcast nằm ngoài DUEL_LOCK.
 */
public final class PlayerPvpDuelManager {
    public static final double INVITE_RANGE_PX = 600.0;
    public static final long INVITE_COOLDOWN_MS = 5_000L;
    public static final long INVITE_TTL_MS = 15_000L;
    public static final long MATCH_DURATION_MS = 5L * 60_000L;

    private static final Object DUEL_LOCK = new Object();
    private static final Map<Integer, DuelInvite> INVITES_BY_CHALLENGER = new HashMap<>();
    private static final Map<Integer, Long> INVITE_COOLDOWN_AT = new HashMap<>();
    private static final ConcurrentHashMap<Integer, DuelMatch> ACTIVE_BY_PLAYER = new ConcurrentHashMap<>();
    private static final List<DuelMatch> ACTIVE_MATCHES = new ArrayList<>();

    private PlayerPvpDuelManager() {}

    static final class DuelInvite {
        final int challengerId, targetId;
        final long expiresAtMs;
        DuelInvite(int c, int t, long exp) { challengerId = c; targetId = t; expiresAtMs = exp; }
    }

    static final class DuelMatch {
        final int p1Id, p2Id, mapId;
        final byte zoneId;
        final long expiresAtMs;
        boolean ended;
        DuelMatch(int p1, int p2, int m, byte z, long exp) {
            p1Id = p1; p2Id = p2; mapId = m; zoneId = z; expiresAtMs = exp;
        }
        int otherId(int pid) { return pid == p1Id ? p2Id : (pid == p2Id ? p1Id : 0); }
    }

    private static final class EndOutcome {
        final DuelMatch match;
        final int winnerId, loserId;
        final boolean timeoutDraw;
        final String zoneMsg;
        EndOutcome(DuelMatch m, int w, int l, boolean draw, String msg) {
            match = m; winnerId = w; loserId = l; timeoutDraw = draw; zoneMsg = msg;
        }
    }

    public static void handleCmd7(PlayerAccount p, DataInputStream in) throws IOException {
        handleCmd7At(p, in, System.currentTimeMillis());
    }

    static void handleCmd7At(PlayerAccount p, DataInputStream in, long nowMs) throws IOException {
        if (!FeatureFlags.ENABLE_PVP_DUEL || p == null || !p.hasCharacter || in == null) return;
        byte sub = in.readByte();
        if (sub == 0) handleInvite(p, in.readInt(), nowMs);
        else if (sub == 1) handleAccept(p, in.readInt(), nowMs);
    }

    public static boolean areDuelOpponents(int aId, int bId) {
        if (!FeatureFlags.ENABLE_PVP_DUEL || aId <= 0 || bId <= 0 || aId == bId) return false;
        DuelMatch m = ACTIVE_BY_PLAYER.get(aId);
        return m != null && !m.ended && m.otherId(aId) == bId;
    }

    public static boolean isInActiveDuel(int playerId) {
        if (!FeatureFlags.ENABLE_PVP_DUEL || playerId <= 0) return false;
        DuelMatch m = ACTIVE_BY_PLAYER.get(playerId);
        return m != null && !m.ended;
    }

    public static boolean rejectPkChangeIfDueling(PlayerAccount p) {
        if (!FeatureFlags.ENABLE_PVP_DUEL || p == null || !isInActiveDuel(p.playerId)) return false;
        p.pkType = 1;
        PacketWriter.send(p.conn, 79, out -> { out.writeByte(3); out.writeInt(p.playerId); out.writeByte((byte) 1); });
        toast(p, "Đang thách đấu PvP 1v1, không thể đổi cờ PK!");
        return true;
    }

    private static void handleInvite(PlayerAccount p, int targetId, long nowMs) {
        if (targetId <= 0 || targetId == p.playerId) { toast(p, "Không thể tự thách đấu với chính mình!"); return; }
        String err = checkContestantBusy(p, true);
        if (err != null) { toast(p, err); return; }
        PlayerAccount target = PlayerTradeExecutor.findOnlinePlayer(targetId);
        err = checkContestantBusy(target, false);
        if (err != null) { toast(p, err); return; }
        if (!sameZoneInRange(p, target)) { toast(p, "Cần đứng cùng khu và trong phạm vi 600px để thách đấu PvP 1v1!"); return; }

        String failMsg = null;
        synchronized (DUEL_LOCK) {
            INVITES_BY_CHALLENGER.values().removeIf(i -> nowMs >= i.expiresAtMs);
            if (isInActiveDuelLocked(p.playerId)) failMsg = "Bạn đang trong một trận thách đấu PvP 1v1 khác!";
            else if (isInActiveDuelLocked(target.playerId)) failMsg = "Đối phương đang trong trận thách đấu PvP 1v1 khác!";
            else {
                long lastSent = INVITE_COOLDOWN_AT.getOrDefault(p.playerId, 0L);
                if (lastSent > 0L && (nowMs - lastSent) < INVITE_COOLDOWN_MS) {
                    long waitSec = Math.max(1L, (INVITE_COOLDOWN_MS - (nowMs - lastSent) + 999L) / 1000L);
                    failMsg = "Vui lòng chờ " + waitSec + "s trước khi gửi lời mời thách đấu tiếp!";
                } else {
                    INVITE_COOLDOWN_AT.put(p.playerId, nowMs);
                    INVITES_BY_CHALLENGER.put(p.playerId, new DuelInvite(p.playerId, target.playerId, nowMs + INVITE_TTL_MS));
                }
            }
        }
        if (failMsg != null) { toast(p, failMsg); return; }

        PacketWriter.send(target.conn, 7, out -> {
            out.writeByte(0);
            out.writeInt(p.playerId);
            out.writeUTF(p.name + " muốn thách đấu PvP 1v1 với bạn!");
        });
        toast(p, "Đã gửi lời mời thách đấu PvP 1v1 tới " + target.name + " (15s)!");
    }

    private static void handleAccept(PlayerAccount acceptor, int challengerId, long nowMs) {
        if (challengerId <= 0 || challengerId == acceptor.playerId) return;
        String failMsg = null;
        PlayerAccount challenger = null;
        DuelMatch started = null;

        synchronized (DUEL_LOCK) {
            INVITES_BY_CHALLENGER.values().removeIf(i -> nowMs >= i.expiresAtMs);
            DuelInvite inv = INVITES_BY_CHALLENGER.get(challengerId);
            if (inv == null || inv.targetId != acceptor.playerId || nowMs >= inv.expiresAtMs) {
                if (inv != null && inv.targetId == acceptor.playerId) INVITES_BY_CHALLENGER.remove(challengerId);
                failMsg = "Lời mời thách đấu PvP 1v1 đã hết hạn hoặc không còn hợp lệ!";
            } else {
                INVITES_BY_CHALLENGER.remove(challengerId);
                challenger = PlayerTradeExecutor.findOnlinePlayer(challengerId);
                String errA = checkContestantBusy(acceptor, true), errC = checkContestantBusy(challenger, false);
                if (errA != null) failMsg = errA;
                else if (errC != null) failMsg = errC;
                else if (!sameZoneInRange(challenger, acceptor)) failMsg = "Không thể bắt đầu PvP 1v1 do không đứng cùng khu hoặc quá 600px!";
                else if (isInActiveDuelLocked(acceptor.playerId) || isInActiveDuelLocked(challenger.playerId)) {
                    failMsg = "Một trong hai người chơi đang trong trận PvP 1v1 khác!";
                } else {
                    clearPlayerInvitesLocked(acceptor.playerId);
                    clearPlayerInvitesLocked(challenger.playerId);
                    started = new DuelMatch(challenger.playerId, acceptor.playerId, acceptor.mapId, acceptor.zoneId, nowMs + MATCH_DURATION_MS);
                    ACTIVE_BY_PLAYER.put(challenger.playerId, started);
                    ACTIVE_BY_PLAYER.put(acceptor.playerId, started);
                    ACTIVE_MATCHES.add(started);
                }
            }
        }
        if (failMsg != null || started == null) { toast(acceptor, failMsg != null ? failMsg : "Không thể bắt đầu thách đấu!"); return; }

        GameWorld.ZoneInstance z = GameWorld.getZone(started.mapId, started.zoneId);
        setPkAndSync(z, challenger, (byte) 1);
        setPkAndSync(z, acceptor, (byte) 1);
        sendDuelState(challenger, acceptor.playerId);
        sendDuelState(acceptor, challenger.playerId);
        toast(challenger, "Trận đấu PvP 1v1 với " + acceptor.name + " đã bắt đầu!");
        toast(acceptor, "Trận đấu PvP 1v1 với " + challenger.name + " đã bắt đầu!");
        sendZoneSystemNotice(z, challenger.name + " và " + acceptor.name + " bắt đầu thách đấu PvP 1v1 (5 phút)!");
    }

    public static void onPlayerDied(PlayerAccount loser) {
        if (FeatureFlags.ENABLE_PVP_DUEL && loser != null) endByParticipantLoss(loser, "gục ngã");
    }

    public static void onPlayerLeaveOrDisconnect(PlayerAccount leaver) {
        if (!FeatureFlags.ENABLE_PVP_DUEL || leaver == null) return;
        synchronized (DUEL_LOCK) { clearPlayerInvitesLocked(leaver.playerId); }
        endByParticipantLoss(leaver, "rời khỏi khu vực");
    }

    private static void endByParticipantLoss(PlayerAccount loser, String reasonLabel) {
        EndOutcome outcome = null;
        synchronized (DUEL_LOCK) {
            DuelMatch m = ACTIVE_BY_PLAYER.get(loser.playerId);
            if (m != null && !m.ended) {
                int winnerId = m.otherId(loser.playerId);
                PlayerAccount w = PlayerTradeExecutor.findOnlinePlayer(winnerId);
                String wName = (w != null && w.name != null) ? w.name : ("#" + winnerId);
                String lName = (loser.name != null) ? loser.name : ("#" + loser.playerId);
                removeMatchLocked(m);
                outcome = new EndOutcome(m, winnerId, loser.playerId, false,
                    wName + " đã chiến thắng PvP 1v1 trước " + lName + " (" + reasonLabel + ")!");
            }
        }
        if (outcome != null) dispatchEndOutcome(outcome);
    }

    public static void tick(long nowMs) {
        if (!FeatureFlags.ENABLE_PVP_DUEL || ACTIVE_BY_PLAYER.isEmpty()) return;
        List<EndOutcome> expired = null;
        synchronized (DUEL_LOCK) {
            INVITES_BY_CHALLENGER.values().removeIf(i -> nowMs >= i.expiresAtMs);
            for (int i = ACTIVE_MATCHES.size() - 1; i >= 0; i--) {
                DuelMatch m = ACTIVE_MATCHES.get(i);
                if (m.ended || nowMs >= m.expiresAtMs) {
                    removeMatchLocked(m);
                    PlayerAccount p1 = PlayerTradeExecutor.findOnlinePlayer(m.p1Id), p2 = PlayerTradeExecutor.findOnlinePlayer(m.p2Id);
                    String n1 = (p1 != null && p1.name != null) ? p1.name : ("#" + m.p1Id);
                    String n2 = (p2 != null && p2.name != null) ? p2.name : ("#" + m.p2Id);
                    if (expired == null) expired = new ArrayList<>(2);
                    expired.add(new EndOutcome(m, m.p1Id, m.p2Id, true,
                        "Hết thời gian PvP 1v1 (5 phút) giữa " + n1 + " và " + n2 + " — Hòa!"));
                }
            }
        }
        if (expired != null) for (EndOutcome o : expired) dispatchEndOutcome(o);
    }

    private static void dispatchEndOutcome(EndOutcome o) {
        PlayerAccount p1 = PlayerTradeExecutor.findOnlinePlayer(o.match.p1Id);
        PlayerAccount p2 = PlayerTradeExecutor.findOnlinePlayer(o.match.p2Id);
        GameWorld.ZoneInstance z = GameWorld.getZone(o.match.mapId, o.match.zoneId);

        resetPkAfterDuel(z, p1, o.match.mapId, o.match.zoneId);
        resetPkAfterDuel(z, p2, o.match.mapId, o.match.zoneId);
        if (p1 != null && p1.lastPvpAttackerId == o.match.p2Id) { p1.lastPvpAttackerId = 0; p1.lastPvpAttackedUntilMs = 0L; }
        if (p2 != null && p2.lastPvpAttackerId == o.match.p1Id) { p2.lastPvpAttackerId = 0; p2.lastPvpAttackedUntilMs = 0L; }
        sendDuelState(p1, 0);
        sendDuelState(p2, 0);

        if (o.timeoutDraw) { toast(p1, o.zoneMsg); toast(p2, o.zoneMsg); }
        else {
            PlayerAccount winner = (o.winnerId == o.match.p1Id) ? p1 : p2;
            PlayerAccount loser = (o.loserId == o.match.p1Id) ? p1 : p2;
            String lName = (loser != null && loser.name != null) ? loser.name : ("#" + o.loserId);
            String wName = (winner != null && winner.name != null) ? winner.name : ("#" + o.winnerId);
            toast(winner, "Bạn đã chiến thắng PvP 1v1 trước " + lName + "!");
            toast(loser, "Bạn đã thua trận PvP 1v1 trước " + wName + "!");
        }
        sendZoneSystemNotice(z, o.zoneMsg);
    }

    private static void resetPkAfterDuel(GameWorld.ZoneInstance z, PlayerAccount p, int mapId, byte zoneId) {
        if (p == null || p.pkType != 1) return;
        if (FeatureFlags.ENABLE_BLACK_STAR_EVENT && BlackStarEventManager.isPlayerHoldingBall(p.playerId)) return;
        GameWorld.ZoneInstance targetZ = (p.mapId == mapId && p.zoneId == zoneId) ? z : GameWorld.getZone(p.mapId, p.zoneId);
        setPkAndSync(targetZ, p, (byte) 0);
    }

    private static void setPkAndSync(GameWorld.ZoneInstance z, PlayerAccount p, byte pkType) {
        if (p == null) return;
        p.pkType = pkType;
        if (z != null && !z.players.isEmpty()) z.broadcast(79, out -> { out.writeByte(3); out.writeInt(p.playerId); out.writeByte(pkType); });
        if (p.conn != null && p.conn.isConnected() && (z == null || !z.players.contains(p))) {
            PacketWriter.send(p.conn, 79, out -> { out.writeByte(3); out.writeInt(p.playerId); out.writeByte(pkType); });
        }
    }

    private static void sendDuelState(PlayerAccount p, int opponentId) {
        if (p != null && p.conn != null && p.conn.isConnected()) PacketWriter.send(p.conn, 7, out -> { out.writeByte(1); out.writeInt(opponentId); });
    }

    private static void sendZoneSystemNotice(GameWorld.ZoneInstance z, String msg) {
        if (z == null || msg == null || msg.isEmpty() || z.players.isEmpty()) return;
        z.broadcast(5, out -> { out.writeByte(2); out.writeInt(0); out.writeUTF("THÔNG BÁO"); out.writeUTF(msg); });
    }

    private static String checkContestantBusy(PlayerAccount p, boolean isSelf) {
        if (!PlayerTradeExecutor.isOnline(p)) return "Người chơi hiện không trực tuyến!";
        if (p.hp <= 0L) return isSelf ? "Không thể thách đấu khi đang kiệt sức!" : "Đối phương đang kiệt sức!";
        if (WorldRegions.isDoanhTraiMap(p.mapId)) return "Không thể thách đấu PvP 1v1 trong Phó bản Doanh Trại!";
        if (WorldRegions.isBlackStarMap(p.mapId)) return "Không thể thách đấu PvP 1v1 trong Hành tinh Sao Đen!";
        if (FeatureFlags.ENABLE_PLAYER_TRADE && PlayerTradeManager.isInActiveTrade(p.playerId)) {
            return isSelf ? "Đang giao dịch, không thể thách đấu!" : "Đối phương đang giao dịch!";
        }
        if (FeatureFlags.ENABLE_BLACK_STAR_EVENT && BlackStarEventManager.isPlayerHoldingBall(p.playerId)) {
            return isSelf ? "Đang ôm Ngọc Rồng Sao Đen, không thể thách đấu!" : "Đối phương đang ôm Ngọc Rồng Sao Đen!";
        }
        if (FeatureFlags.ENABLE_MARTIAL_ARTS_ARENA && MartialArtsArenaManager.isPlayerInArena(p.playerId)) {
            return isSelf ? "Đang thi đấu Đại Hội Võ Thuật, không thể thách đấu!" : "Đối phương đang thi đấu Đại Hội Võ Thuật!";
        }
        if (FeatureFlags.ENABLE_PRIVATE_DUEL_BOSS && PlayerTradeExecutor.isInPrivateDuel(p.playerId)) {
            return isSelf ? "Đang khiêu chiến Boss 1v1, không thể thách đấu!" : "Đối phương đang khiêu chiến Boss 1v1!";
        }
        return null;
    }

    private static boolean sameZoneInRange(PlayerAccount a, PlayerAccount b) {
        return a != null && b != null && a.mapId == b.mapId && a.zoneId == b.zoneId && Math.hypot(a.x - b.x, a.y - b.y) <= INVITE_RANGE_PX;
    }

    private static boolean isInActiveDuelLocked(int pid) { DuelMatch m = ACTIVE_BY_PLAYER.get(pid); return m != null && !m.ended; }

    private static void removeMatchLocked(DuelMatch m) {
        m.ended = true;
        ACTIVE_BY_PLAYER.remove(m.p1Id, m);
        ACTIVE_BY_PLAYER.remove(m.p2Id, m);
        ACTIVE_MATCHES.remove(m);
    }

    private static void clearPlayerInvitesLocked(int pid) {
        INVITES_BY_CHALLENGER.remove(pid);
        INVITES_BY_CHALLENGER.values().removeIf(i -> i.targetId == pid);
    }

    private static void toast(PlayerAccount p, String msg) {
        if (p != null && p.conn != null && p.conn.isConnected() && msg != null && !msg.isEmpty()) PacketWriter.sendToast(p.conn, msg);
    }

    static void resetForTest() {
        synchronized (DUEL_LOCK) {
            INVITES_BY_CHALLENGER.clear(); INVITE_COOLDOWN_AT.clear();
            ACTIVE_BY_PLAYER.clear(); ACTIVE_MATCHES.clear();
        }
    }
}
