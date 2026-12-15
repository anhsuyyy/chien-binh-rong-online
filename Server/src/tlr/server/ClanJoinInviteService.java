package tlr.server;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import static tlr.server.ClanDataStore.*;

/**
 * Xin gia nhập, hủy đơn, duyệt đơn (Đồng ý/Từ chối) & Mời trực tiếp vào bang hội (cmd=96 type=2, <= 400 dòng).
 */
public final class ClanJoinInviteService {
    public static final long INVITE_TTL_MS = 60_000L;

    static final Map<Integer, ClanInvite> PENDING_INVITES_BY_ACTION = new ConcurrentHashMap<>();
    private static final AtomicInteger NEXT_INVITE_ACTION = new AtomicInteger(100_000);

    static final class ClanInvite {
        final int actionId, clanId, targetPlayerId, inviterId;
        final long expiresAtMs;
        ClanInvite(int actionId, int clanId, int targetPlayerId, int inviterId, long expiresAtMs) {
            this.actionId = actionId; this.clanId = clanId;
            this.targetPlayerId = targetPlayerId; this.inviterId = inviterId; this.expiresAtMs = expiresAtMs;
        }
    }

    private ClanJoinInviteService() {}

    public static void requestJoinClan(PlayerAccount p, int targetId) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || p == null || !p.hasCharacter) return;
        ClanRecord targetClan;
        String clanJson;
        synchronized (CLAN_LOCK) {
            if (ClanManager.getPlayerClanLocked(p) != null) {
                PacketWriter.sendToast(p.conn, "Bạn đã có bang hội rồi!");
                return;
            }
            targetClan = CLANS_BY_ID.get(targetId);
            if (targetClan == null) {
                PlayerAccount targetPl = ClanManager.findAccountById(targetId);
                if (targetPl != null && targetPl.clanId > 0) targetClan = CLANS_BY_ID.get(targetPl.clanId);
            }
            if (targetClan == null) { PacketWriter.sendToast(p.conn, "Bang hội không tồn tại!"); return; }
            if (targetClan.members.size() >= ClanManager.getMaxMembers(targetClan.level)) {
                PacketWriter.sendToast(p.conn, "Bang hội đã đủ thành viên tối đa!");
                return;
            }
            for (ClanJoinRequest r : targetClan.joinRequests) {
                if (r.playerId == p.playerId) {
                    PacketWriter.sendToast(p.conn, "Bạn đã gửi đơn xin gia nhập bang này rồi!");
                    return;
                }
            }
            if (targetClan.joinRequests.size() >= 40) {
                PacketWriter.sendToast(p.conn, "Danh sách đơn xin vào bang đang đầy!");
                return;
            }
            ClanJoinRequest jr = new ClanJoinRequest();
            jr.playerId = p.playerId; jr.name = p.name; jr.classId = p.classId;
            jr.level = p.level; jr.power = PrivateChatInspectManager.computeWireTotalPower(p);
            jr.requestedAtMs = System.currentTimeMillis();
            targetClan.joinRequests.add(jr);
            clanJson = ClanDataStore.snapshotClanJsonLocked(targetClan);
        }
        ClanDataStore.writeClanJsonAsyncOrDirect(targetClan.id, clanJson);
        PacketWriter.sendToast(p.conn, "Đã gửi đơn xin gia nhập bang [" + targetClan.name + "]!");
        ClanPacketWriter.broadcastJoinRequests(targetClan);
    }

    public static void cancelJoinRequest(PlayerAccount p, int clanId) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || p == null) return;
        ClanRecord c = CLANS_BY_ID.get(clanId);
        if (c == null) return;
        boolean removed;
        String clanJson = null;
        synchronized (CLAN_LOCK) {
            removed = c.joinRequests.removeIf(r -> r.playerId == p.playerId);
            if (removed) clanJson = ClanDataStore.snapshotClanJsonLocked(c);
        }
        if (removed) {
            ClanDataStore.writeClanJsonAsyncOrDirect(c.id, clanJson);
            PacketWriter.sendToast(p.conn, "Đã hủy đơn xin gia nhập bang!");
            ClanPacketWriter.broadcastJoinRequests(c);
        }
    }

    public static void reviewJoinRequest(PlayerAccount actor, int targetPlayerId, boolean accept) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || actor == null || targetPlayerId <= 0) return;
        ClanRecord c;
        PlayerAccount targetAcc = ClanManager.findAccountById(targetPlayerId);
        boolean rejected = false, removedReq = false, accepted = false;
        String clanJson = null;
        synchronized (CLAN_LOCK) {
            c = ClanManager.getPlayerClanLocked(actor);
            if (c == null) return;
            ClanMember actMem = c.findMember(actor.playerId);
            if (actMem == null || (actMem.role != ROLE_LEADER && actMem.role != ROLE_DEPUTY)) {
                PacketWriter.sendToast(actor.conn, "Chỉ Bang chủ hoặc Bang phó mới được duyệt đơn!");
                return;
            }
            ClanJoinRequest req = null;
            for (ClanJoinRequest r : c.joinRequests) {
                if (r.playerId == targetPlayerId) { req = r; break; }
            }
            if (req == null) { PacketWriter.sendToast(actor.conn, "Đơn xin vào bang không còn tồn tại!"); return; }
            c.joinRequests.remove(req);
            removedReq = true;
            if (!accept) {
                clanJson = ClanDataStore.snapshotClanJsonLocked(c);
                rejected = true;
            } else if (c.members.size() >= ClanManager.getMaxMembers(c.level)) {
                clanJson = ClanDataStore.snapshotClanJsonLocked(c);
                PacketWriter.sendToast(actor.conn, "Bang hội đã đạt số thành viên tối đa!");
            } else if (targetAcc == null) {
                clanJson = ClanDataStore.snapshotClanJsonLocked(c);
            } else {
                synchronized (targetAcc) {
                    if (ClanManager.getPlayerClanLocked(targetAcc) != null) {
                        clanJson = ClanDataStore.snapshotClanJsonLocked(c);
                        PacketWriter.sendToast(actor.conn, "Người chơi này đã gia nhập bang khác!");
                    } else {
                        c.members.add(ClanManager.buildMemberFromAccount(targetAcc, ROLE_MEMBER));
                        targetAcc.clanId = c.id;
                        targetAcc.recalcStats(false);
                        ClanChatBeanService.appendNoticeLocked(c, targetAcc.name + " đã gia nhập bang hội!");
                        clanJson = ClanDataStore.snapshotClanJsonLocked(c);
                        accepted = true;
                    }
                }
            }
        }
        ClanDataStore.writeClanJsonAsyncOrDirect(c.id, clanJson);
        if (removedReq) ClanPacketWriter.broadcastJoinRequests(c);
        if (rejected) {
            if (ClanPacketWriter.isOnline(targetAcc)) {
                PacketWriter.sendToast(targetAcc.conn, "Đơn xin vào bang [" + c.name + "] đã bị từ chối.");
            }
            return;
        }
        if (!accepted) return;
        PlayerSaveScheduler.requestUrgentSave(targetAcc);
        ClanPacketWriter.broadcastMyClan(c);
        ClanPacketWriter.broadcastNotices(c);
        if (ClanPacketWriter.isOnline(targetAcc)) {
            ClanPacketWriter.sendFullClanSync(targetAcc, c);
            PacketWriter.sendFullMyPlayerRefresh(targetAcc.conn, targetAcc);
            ClanPacketWriter.broadcastBadgeInZone(targetAcc, c);
            PacketWriter.sendToast(targetAcc.conn, "Chào mừng bạn gia nhập bang [" + c.name + "]!");
        }
    }

    public static void sendClanInvite(PlayerAccount actor, int targetPlayerId) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || actor == null || targetPlayerId <= 0 || actor.playerId == targetPlayerId) return;
        PlayerAccount target = PlayerTradeExecutor.findOnlinePlayer(targetPlayerId);
        if (!ClanPacketWriter.isOnline(target)) {
            PacketWriter.sendToast(actor.conn, "Người chơi hiện không trực tuyến!");
            return;
        }
        ClanRecord c;
        int actionId;
        synchronized (CLAN_LOCK) {
            c = ClanManager.getPlayerClanLocked(actor);
            if (c == null) { PacketWriter.sendToast(actor.conn, "Bạn chưa có bang hội!"); return; }
            ClanMember am = c.findMember(actor.playerId);
            if (am == null || (am.role != ROLE_LEADER && am.role != ROLE_DEPUTY)) {
                PacketWriter.sendToast(actor.conn, "Chỉ Bang chủ hoặc Bang phó mới có quyền mời vào bang!");
                return;
            }
            if (c.members.size() >= ClanManager.getMaxMembers(c.level)) {
                PacketWriter.sendToast(actor.conn, "Bang hội đã đủ thành viên tối đa!");
                return;
            }
            if (ClanManager.getPlayerClanLocked(target) != null) {
                PacketWriter.sendToast(actor.conn, "Người chơi này đã có bang hội!");
                return;
            }
            long now = System.currentTimeMillis();
            PENDING_INVITES_BY_ACTION.values().removeIf(inv -> now >= inv.expiresAtMs || (inv.targetPlayerId == target.playerId && inv.clanId == c.id));
            actionId = NEXT_INVITE_ACTION.getAndIncrement();
            PENDING_INVITES_BY_ACTION.put(actionId, new ClanInvite(actionId, c.id, target.playerId, actor.playerId, now + INVITE_TTL_MS));
        }
        final int aid = actionId;
        final String cname = c.name;
        PacketWriter.send(target.conn, 96, out -> {
            out.writeInt(aid);
            out.writeUTF(actor.name + " mời bạn vào bang [" + cname + "]. Đồng ý?");
            out.writeByte(2);
        });
        PacketWriter.sendToast(actor.conn, "Đã gửi lời mời vào bang tới " + target.name + "!");
    }

    static boolean acceptPendingInvite(PlayerAccount target, int actionId) {
        long now = System.currentTimeMillis();
        ClanInvite inv = PENDING_INVITES_BY_ACTION.get(actionId);
        if (inv == null) {
            PENDING_INVITES_BY_ACTION.values().removeIf(e -> now >= e.expiresAtMs);
            return false;
        }
        if (target == null || target.playerId != inv.targetPlayerId) {
            if (now >= inv.expiresAtMs) PENDING_INVITES_BY_ACTION.remove(actionId, inv);
            return true;
        }
        if (!PENDING_INVITES_BY_ACTION.remove(actionId, inv)) return true;
        if (now >= inv.expiresAtMs) {
            PacketWriter.sendToast(target.conn, "Lời mời vào bang đã hết hạn!");
            return true;
        }
        ClanRecord c;
        String clanJson;
        synchronized (CLAN_LOCK) {
            c = CLANS_BY_ID.get(inv.clanId);
            if (c == null) { PacketWriter.sendToast(target.conn, "Bang hội không còn tồn tại!"); return true; }
            if (c.members.size() >= ClanManager.getMaxMembers(c.level)) {
                PacketWriter.sendToast(target.conn, "Bang hội đã đủ thành viên!");
                return true;
            }
            synchronized (target) {
                if (ClanManager.getPlayerClanLocked(target) != null) {
                    PacketWriter.sendToast(target.conn, "Bạn đã có bang hội rồi!");
                    return true;
                }
                c.joinRequests.removeIf(r -> r.playerId == target.playerId);
                c.members.add(ClanManager.buildMemberFromAccount(target, ROLE_MEMBER));
                target.clanId = c.id;
                target.recalcStats(false);
            }
            ClanChatBeanService.appendNoticeLocked(c, target.name + " đã nhận lời mời gia nhập bang!");
            clanJson = ClanDataStore.snapshotClanJsonLocked(c);
        }
        PlayerSaveScheduler.requestUrgentSave(target);
        ClanDataStore.writeClanJsonAsyncOrDirect(c.id, clanJson);
        ClanPacketWriter.broadcastMyClan(c);
        ClanPacketWriter.sendFullClanSync(target, c);
        ClanPacketWriter.broadcastNotices(c);
        PacketWriter.sendFullMyPlayerRefresh(target.conn, target);
        ClanPacketWriter.broadcastBadgeInZone(target, c);
        PacketWriter.sendToast(target.conn, "Đã gia nhập bang [" + c.name + "]!");
        return true;
    }

    static void clearInvitesForPlayer(int playerId) {
        PENDING_INVITES_BY_ACTION.values().removeIf(inv -> inv.targetPlayerId == playerId || inv.inviterId == playerId);
    }
}
