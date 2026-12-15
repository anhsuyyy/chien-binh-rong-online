package tlr.server;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import static tlr.server.PlayerTradeExecutor.*;

/**
 * Hệ thống Giao dịch trực tiếp 0% thuế (cmd=91, <= 400 dòng):
 *  - Quản lý lời mời (CD 5s, TTL 15s), phiên giao dịch (timeout 120s), khóa trạng thái & độ trễ an toàn 3000ms.
 *  - Kiểm tra, mô phỏng chỗ trống 40 ô & hoán đổi nguyên tử nằm trong PlayerTradeExecutor.
 */
public final class PlayerTradeManager {
    public static final double MAX_TRADE_DISTANCE_PX = 450.0;
    public static final long INVITE_COOLDOWN_MS = 5_000L;
    public static final long INVITE_TTL_MS = 15_000L;
    public static final long CONFIRM_DELAY_MS = 3_000L;
    public static final long SESSION_TIMEOUT_MS = 120_000L;
    public static final long MAX_TRADE_GOLD = 2_000_000_000L;
    public static final int MAX_TRADE_SLOTS = 12;

    private static final Object TRADE_LOCK = new Object();
    private static final AtomicInteger SESSION_SEQ = new AtomicInteger(1);
    private static final Map<Integer, TradeInvite> PENDING_INVITES = new ConcurrentHashMap<>();
    private static final Map<Integer, TradeSession> ACTIVE_SESSIONS = new ConcurrentHashMap<>();
    private static final Map<Integer, TradeSession> PLAYER_SESSION = new ConcurrentHashMap<>();
    private static final Map<Integer, Long> INVITE_COOLDOWN_AT = new ConcurrentHashMap<>();
    private static volatile long lastTickAtMs = 0L;

    private PlayerTradeManager() {}

    static final class TradeInvite {
        final int inviterId, targetId;
        final long expiresAtMs;
        TradeInvite(int inviterId, int targetId, long expiresAtMs) {
            this.inviterId = inviterId; this.targetId = targetId; this.expiresAtMs = expiresAtMs;
        }
    }

    static final class OfferItem {
        final int bagSlot, templateId, quantity;
        PlayerAccount.ItemInst expectedRef;
        String fingerprint;
        OfferItem(int bagSlot, int templateId, int quantity) {
            this.bagSlot = bagSlot; this.templateId = templateId; this.quantity = quantity;
        }
    }

    static final class TradeSide {
        final int playerId;
        boolean locked, confirmed;
        long gold;
        final List<OfferItem> items = new ArrayList<>();
        TradeSide(int playerId) { this.playerId = playerId; }
    }

    static final class TradeSession {
        final int id;
        final TradeSide side1, side2;
        final long createdAtMs;
        long bothLockedAtMs;
        boolean closed;
        TradeSession(int id, int p1Id, int p2Id, long createdAtMs) {
            this.id = id; this.side1 = new TradeSide(p1Id); this.side2 = new TradeSide(p2Id); this.createdAtMs = createdAtMs;
        }
        TradeSide sideOf(int pid) { return side1.playerId == pid ? side1 : (side2.playerId == pid ? side2 : null); }
        TradeSide peerOf(int pid) { return side1.playerId == pid ? side2 : (side2.playerId == pid ? side1 : null); }
    }

    public static void handleCmd91(PlayerAccount p, DataInputStream in) throws IOException {
        handleCmd91At(p, in, System.currentTimeMillis());
    }

    static void handleCmd91At(PlayerAccount p, DataInputStream in, long nowMs) throws IOException {
        if (!FeatureFlags.ENABLE_PLAYER_TRADE || p == null || !p.hasCharacter || in == null) return;
        byte sub = in.readByte();
        switch (sub) {
            case 0: handleInvite(p, in.readInt(), nowMs); break;
            case 1: handleAccept(p, in.readInt(), nowMs); break;
            case 2: handleCancel(p, in.available() >= 4 ? in.readInt() : -1, nowMs); break;
            case 3: handleLock(p, in, nowMs); break;
            case 4: handleConfirm(p, in.available() >= 4 ? in.readInt() : -1, nowMs); break;
            default: break;
        }
    }

    private static void handleInvite(PlayerAccount sender, int targetId, long nowMs) {
        if (Password2Manager.rejectIfLocked(sender, "mời giao dịch")) return;
        if (targetId <= 0 || sender.playerId == targetId) { toast(sender, "Không thể tự giao dịch với chính mình!"); return; }
        if (sender.hp <= 0L) { toast(sender, "Không thể giao dịch khi đang kiệt sức!"); return; }
        if (isInPrivateDuel(sender.playerId)) { toast(sender, "Không thể giao dịch khi đang khiêu chiến Boss 1v1!"); return; }
        if (FeatureFlags.ENABLE_PVP_DUEL && PlayerPvpDuelManager.isInActiveDuel(sender.playerId)) { toast(sender, "Không thể giao dịch khi đang PvP 1v1!"); return; }

        PlayerAccount target = findOnlinePlayer(targetId);
        if (!isOnline(target)) { toast(sender, "Người chơi hiện không trực tuyến!"); return; }
        if (target.hp <= 0L) { toast(sender, "Đối phương đang kiệt sức, không thể giao dịch!"); return; }
        if (isInPrivateDuel(target.playerId)) { toast(sender, "Đối phương đang khiêu chiến Boss 1v1!"); return; }
        if (FeatureFlags.ENABLE_PVP_DUEL && PlayerPvpDuelManager.isInActiveDuel(target.playerId)) { toast(sender, "Đối phương đang thách đấu PvP 1v1!"); return; }
        if (!sameZoneInRange(sender, target)) { toast(sender, "Phải đứng cùng khu và lại gần hơn (<= 450px) để giao dịch!"); return; }

        synchronized (TRADE_LOCK) {
            cleanupExpiredLocked(nowMs);
            if (PLAYER_SESSION.containsKey(sender.playerId)) { toast(sender, "Bạn đang trong một giao dịch khác!"); return; }
            if (PLAYER_SESSION.containsKey(target.playerId)) { toast(sender, "Đối phương đang giao dịch với người khác!"); return; }
            long lastSent = INVITE_COOLDOWN_AT.getOrDefault(sender.playerId, 0L);
            if (lastSent > 0L && (nowMs - lastSent) < INVITE_COOLDOWN_MS) {
                long remSec = Math.max(1L, (INVITE_COOLDOWN_MS - (nowMs - lastSent) + 999L) / 1000L);
                toast(sender, "Vui lòng chờ " + remSec + "s trước khi gửi lời mời tiếp!");
                return;
            }
            TradeInvite curTargetInv = PENDING_INVITES.get(target.playerId);
            if (curTargetInv != null && curTargetInv.inviterId != sender.playerId) {
                toast(sender, "Đối phương đang có lời mời giao dịch khác!");
                return;
            }
            PENDING_INVITES.values().removeIf(inv -> inv.inviterId == sender.playerId);
            INVITE_COOLDOWN_AT.put(sender.playerId, nowMs);
            PENDING_INVITES.put(target.playerId, new TradeInvite(sender.playerId, target.playerId, nowMs + INVITE_TTL_MS));
        }
        PacketWriter.send(target.conn, 91, out -> {
            out.writeByte(0);
            out.writeInt(sender.playerId);
            out.writeUTF(sender.name + " muốn giao dịch với bạn!");
            out.writeInt((int) INVITE_TTL_MS);
        });
        toast(sender, "Đã gửi lời mời giao dịch tới " + target.name + "!");
    }

    private static void handleAccept(PlayerAccount target, int inviterId, long nowMs) {
        if (Password2Manager.rejectIfLocked(target, "chấp nhận giao dịch")) return;
        PlayerAccount inviter;
        synchronized (TRADE_LOCK) {
            cleanupExpiredLocked(nowMs);
            TradeInvite inv = PENDING_INVITES.get(target.playerId);
            if (inv == null || inv.inviterId != inviterId || nowMs >= inv.expiresAtMs) {
                if (inv != null && inv.inviterId == inviterId) PENDING_INVITES.remove(target.playerId);
                toast(target, "Lời mời giao dịch đã hết hạn hoặc bị huỷ!");
                return;
            }
            PENDING_INVITES.remove(target.playerId);
            removeInvitesOfPlayerLocked(target.playerId);
            removeInvitesOfPlayerLocked(inviterId);

            inviter = findOnlinePlayer(inviterId);
            if (!isOnline(inviter) || !isOnline(target)) { toast(target, "Đối phương đã rời khỏi trò chơi!"); return; }
            if (target.hp <= 0L || inviter.hp <= 0L) {
                toast(target, "Không thể giao dịch khi một bên đang kiệt sức!"); toast(inviter, "Không thể giao dịch khi một bên đang kiệt sức!"); return;
            }
            if (isInPrivateDuel(target.playerId) || isInPrivateDuel(inviter.playerId)) {
                toast(target, "Không thể giao dịch khi đang khiêu chiến Boss 1v1!"); return;
            }
            if (FeatureFlags.ENABLE_PVP_DUEL && (PlayerPvpDuelManager.isInActiveDuel(target.playerId) || PlayerPvpDuelManager.isInActiveDuel(inviter.playerId))) {
                toast(target, "Không thể giao dịch khi đang thách đấu PvP 1v1!"); return;
            }
            if (PLAYER_SESSION.containsKey(target.playerId) || PLAYER_SESSION.containsKey(inviter.playerId)) {
                toast(target, "Một trong hai bên đang trong giao dịch khác!"); return;
            }
            if (!sameZoneInRange(inviter, target)) {
                toast(target, "Cần đứng cùng khu và trong phạm vi 450px để giao dịch!"); toast(inviter, "Giao dịch huỷ vì khoảng cách quá xa!"); return;
            }
            TradeSession s = new TradeSession(SESSION_SEQ.getAndIncrement(), inviter.playerId, target.playerId, nowMs);
            ACTIVE_SESSIONS.put(s.id, s);
            PLAYER_SESSION.put(inviter.playerId, s);
            PLAYER_SESSION.put(target.playerId, s);
        }
        sendOpenTrade(inviter, target);
        sendOpenTrade(target, inviter);
    }

    private static void handleCancel(PlayerAccount p, int peerId, long nowMs) {
        synchronized (TRADE_LOCK) {
            cleanupExpiredLocked(nowMs);
            TradeSession s = PLAYER_SESSION.get(p.playerId);
            if (s != null && !s.closed) {
                PlayerAccount peer = findOnlinePlayer(s.peerOf(p.playerId).playerId);
                removeSessionLocked(s);
                sendCloseUi(p); sendCloseUi(peer);
                toast(p, "Đã huỷ giao dịch!");
                if (peer != null) toast(peer, p.name + " đã huỷ giao dịch!");
                return;
            }
            TradeInvite incoming = PENDING_INVITES.get(p.playerId);
            if (incoming != null && (peerId <= 0 || incoming.inviterId == peerId)) {
                PENDING_INVITES.remove(p.playerId);
                PlayerAccount inviter = findOnlinePlayer(incoming.inviterId);
                toast(p, "Đã từ chối lời mời giao dịch!");
                if (inviter != null) toast(inviter, p.name + " đã từ chối lời mời giao dịch!");
                return;
            }
            for (Iterator<Map.Entry<Integer, TradeInvite>> it = PENDING_INVITES.entrySet().iterator(); it.hasNext(); ) {
                TradeInvite inv = it.next().getValue();
                if (inv.inviterId == p.playerId && (peerId <= 0 || inv.targetId == peerId)) {
                    it.remove();
                    PlayerAccount target = findOnlinePlayer(inv.targetId);
                    toast(p, "Đã huỷ lời mời giao dịch!");
                    if (target != null) toast(target, p.name + " đã huỷ lời mời giao dịch!");
                    return;
                }
            }
        }
    }

    private static void handleLock(PlayerAccount p, DataInputStream in, long nowMs) throws IOException {
        if (Password2Manager.rejectIfLocked(p, "giao dịch")) { sendUnlockLock(p); return; }
        long gold = in.readLong();
        int count = in.readByte();
        if (count < 0 || count > MAX_TRADE_SLOTS) {
            toast(p, "Số lượng vật phẩm giao dịch không hợp lệ!");
            sendUnlockLock(p);
            return;
        }
        List<OfferItem> offers = new ArrayList<>(count);
        for (int i = 0; i < count; i++) offers.add(new OfferItem(in.readInt(), in.readInt(), in.readInt()));

        PlayerAccount peer;
        List<PlayerAccount.ItemInst> peerViewItems;
        boolean bothLockedNow;
        synchronized (TRADE_LOCK) {
            cleanupExpiredLocked(nowMs);
            TradeSession s = PLAYER_SESSION.get(p.playerId);
            if (s == null || s.closed) return;
            TradeSide mySide = s.sideOf(p.playerId);
            TradeSide peerSide = s.peerOf(p.playerId);
            if (mySide.locked) { toast(p, "Bạn đã khoá giao dịch rồi, không thể sửa đổi!"); return; }

            peer = findOnlinePlayer(peerSide.playerId);
            String err = participantError(p, peer);
            if (err != null) { closeSessionLocked(s, err); return; }

            synchronized (p) {
                peerViewItems = validateLockOffers(p, gold, offers);
                if (peerViewItems == null) { sendUnlockLock(p); return; }
            }
            mySide.gold = gold;
            mySide.items.clear();
            mySide.items.addAll(offers);
            mySide.locked = true;
            if (peerSide.locked && s.bothLockedAtMs == 0L) s.bothLockedAtMs = nowMs;
            bothLockedNow = (s.bothLockedAtMs > 0L);
        }
        PacketWriter.send(peer.conn, 91, out -> {
            out.writeByte(3);
            out.writeLong(gold);
            out.writeByte(peerViewItems.size());
            for (PlayerAccount.ItemInst it : peerViewItems) PacketWriter.writeItem(out, it);
        });
        if (bothLockedNow) {
            toast(p, "Cả hai đã khoá! Kiểm tra kỹ đồ và bấm Xác nhận sau 3 giây.");
            toast(peer, "Cả hai đã khoá! Kiểm tra kỹ đồ và bấm Xác nhận sau 3 giây.");
        }
    }

    private static void handleConfirm(PlayerAccount p, int peerId, long nowMs) {
        if (Password2Manager.rejectIfLocked(p, "giao dịch")) { sendUnlockConfirm(p); return; }
        PlayerAccount p1 = null, p2 = null;
        TradeSide s1Snap = null, s2Snap = null;
        Set<Integer> changedTpls = null;
        boolean committed = false;

        synchronized (TRADE_LOCK) {
            cleanupExpiredLocked(nowMs);
            TradeSession s = PLAYER_SESSION.get(p.playerId);
            if (s == null || s.closed) return;
            TradeSide mySide = s.sideOf(p.playerId);
            TradeSide peerSide = s.peerOf(p.playerId);
            if (peerId > 0 && peerId != peerSide.playerId) { sendUnlockConfirm(p); return; }
            if (!mySide.locked || !peerSide.locked) {
                toast(p, "Cả hai bên phải Khoá giao dịch trước khi Xác nhận!");
                sendUnlockConfirm(p);
                return;
            }
            long elapsed = (s.bothLockedAtMs > 0L) ? (nowMs - s.bothLockedAtMs) : -1L;
            if (elapsed < CONFIRM_DELAY_MS) {
                long remSec = Math.max(1L, (CONFIRM_DELAY_MS - Math.max(0L, elapsed) + 999L) / 1000L);
                toast(p, "Vui lòng kiểm tra kỹ đồ, chờ " + remSec + "s rồi xác nhận!");
                sendUnlockConfirm(p);
                return;
            }
            mySide.confirmed = true;
            PlayerAccount peer = findOnlinePlayer(peerSide.playerId);
            String err = participantError(p, peer);
            if (err != null) { closeSessionLocked(s, err); return; }
            if (!peerSide.confirmed) {
                toast(p, "Đã xác nhận! Đang chờ đối phương xác nhận...");
                toast(peer, p.name + " đã bấm Xác nhận giao dịch!");
                return;
            }
            p1 = findOnlinePlayer(s.side1.playerId);
            p2 = findOnlinePlayer(s.side2.playerId);
            String err2 = participantError(p1, p2);
            if (err2 != null) { closeSessionLocked(s, err2); return; }
            if (Password2Manager.isLocked(p1.playerId) || Password2Manager.isLocked(p2.playerId)) {
                closeSessionLocked(s, "Giao dịch bị huỷ do có người chơi đang khóa Mật khẩu cấp 2!");
                return;
            }

            PlayerAccount first = (p1.playerId <= p2.playerId) ? p1 : p2;
            PlayerAccount second = (first == p1) ? p2 : p1;
            synchronized (first) {
                synchronized (second) {
                    changedTpls = new HashSet<>();
                    String fail = tryCommitLocked(s, p1, p2, changedTpls);
                    if (fail != null) { closeSessionLocked(s, fail); return; }
                    removeSessionLocked(s);
                    s1Snap = s.side1;
                    s2Snap = s.side2;
                    committed = true;
                }
            }
        }
        if (committed) {
            PlayerSaveScheduler.requestUrgentSave(p1);
            PlayerSaveScheduler.requestUrgentSave(p2);
            syncAfterCommit(p1, p2, changedTpls);
            writeTradeAuditLog(p1, p2, s1Snap, s2Snap);
        }
    }

    public static void onPlayerDisconnect(PlayerAccount p) { cancelPlayerTradeAndInvites(p, "Giao dịch bị huỷ do đối phương mất kết nối!"); }
    public static void onPlayerChangeZoneOrMap(PlayerAccount p) { cancelPlayerTradeAndInvites(p, "Giao dịch bị huỷ do chuyển khu vực hoặc bản đồ!"); }
    public static void onPlayerDied(PlayerAccount p) { cancelPlayerTradeAndInvites(p, "Giao dịch bị huỷ do có người chơi kiệt sức!"); }

    private static void cancelPlayerTradeAndInvites(PlayerAccount p, String reason) {
        if (!FeatureFlags.ENABLE_PLAYER_TRADE || p == null) return;
        synchronized (TRADE_LOCK) {
            TradeSession s = PLAYER_SESSION.get(p.playerId);
            if (s != null && !s.closed) closeSessionLocked(s, reason);
            removeInvitesOfPlayerLocked(p.playerId);
        }
    }

    public static void tick(long nowMs) {
        if (!FeatureFlags.ENABLE_PLAYER_TRADE || nowMs - lastTickAtMs < 1000L) return;
        lastTickAtMs = nowMs;
        synchronized (TRADE_LOCK) { cleanupExpiredLocked(nowMs); }
    }

    private static void cleanupExpiredLocked(long nowMs) {
        PENDING_INVITES.values().removeIf(inv -> nowMs >= inv.expiresAtMs);
        List<TradeSession> expired = null;
        for (TradeSession s : ACTIVE_SESSIONS.values()) {
            if (!s.closed && (nowMs - s.createdAtMs) >= SESSION_TIMEOUT_MS) {
                if (expired == null) expired = new ArrayList<>(2);
                expired.add(s);
            }
        }
        if (expired != null) {
            for (TradeSession s : expired) closeSessionLocked(s, "Giao dịch đã tự huỷ do hết thời gian (120s)!");
        }
    }

    private static void closeSessionLocked(TradeSession s, String reason) {
        if (s == null || s.closed) return;
        PlayerAccount a = findOnlinePlayer(s.side1.playerId);
        PlayerAccount b = findOnlinePlayer(s.side2.playerId);
        removeSessionLocked(s);
        sendCloseUi(a); sendCloseUi(b);
        toast(a, reason); toast(b, reason);
    }

    private static void removeSessionLocked(TradeSession s) {
        s.closed = true;
        ACTIVE_SESSIONS.remove(s.id);
        PLAYER_SESSION.remove(s.side1.playerId, s);
        PLAYER_SESSION.remove(s.side2.playerId, s);
    }

    private static void removeInvitesOfPlayerLocked(int playerId) {
        PENDING_INVITES.remove(playerId);
        PENDING_INVITES.values().removeIf(inv -> inv.inviterId == playerId);
    }

    static void resetForTest() {
        synchronized (TRADE_LOCK) {
            PENDING_INVITES.clear(); ACTIVE_SESSIONS.clear(); PLAYER_SESSION.clear(); INVITE_COOLDOWN_AT.clear();
            lastTickAtMs = 0L;
        }
    }

    public static boolean isInActiveTrade(int playerId) {
        return playerId > 0 && PLAYER_SESSION.containsKey(playerId);
    }

    public static boolean rejectIfTrading(PlayerAccount p) {
        if (FeatureFlags.ENABLE_PLAYER_TRADE && p != null && isInActiveTrade(p.playerId)) {
            PacketWriter.sendToast(p.conn, "Đang giao dịch, không thể thực hiện thao tác này!");
            return true;
        }
        return false;
    }

    static boolean hasActiveSession(int playerId) { return PLAYER_SESSION.containsKey(playerId); }
    static boolean hasPendingInvite(int targetId) { return PENDING_INVITES.containsKey(targetId); }
}
