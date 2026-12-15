package tlr.server;

import java.util.List;
import java.util.Locale;

import static tlr.server.ClanDataStore.*;

/**
 * Quản trị chức vụ (6 chức vụ chuẩn tlr103), nhường chức, đuổi thành viên, rời bang & giải tán bang (<= 400 dòng).
 */
public final class ClanMembershipService {
    private ClanMembershipService() {}

    public static void setDeputyRole(PlayerAccount actor, int targetPid, boolean promote) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || actor == null || targetPid <= 0 || actor.playerId == targetPid) return;
        ClanRecord c;
        PlayerAccount targetAcc = ClanManager.findAccountById(targetPid);
        String clanJson;
        synchronized (CLAN_LOCK) {
            c = ClanManager.getPlayerClanLocked(actor);
            if (c == null) return;
            ClanMember am = c.findMember(actor.playerId);
            ClanMember tm = c.findMember(targetPid);
            if (am == null || am.role != ROLE_LEADER) {
                PacketWriter.sendToast(actor.conn, "Chỉ Bang chủ mới có quyền phong/cắt chức Bang phó!");
                return;
            }
            if (tm == null) return;
            tm.role = promote ? ROLE_DEPUTY : ROLE_MEMBER;
            if (promote) tm.specialRole = TITLE_NONE;
            ClanChatBeanService.appendNoticeLocked(c, tm.name + (promote ? " được phong làm Bang phó." : " bị cắt chức Bang phó."));
            clanJson = ClanDataStore.snapshotClanJsonLocked(c);
        }
        ClanDataStore.writeClanJsonAsyncOrDirect(c.id, clanJson);
        ClanPacketWriter.broadcastMyClan(c);
        ClanPacketWriter.broadcastNotices(c);
        if (ClanPacketWriter.isOnline(targetAcc)) ClanPacketWriter.broadcastBadgeInZone(targetAcc, c);
    }

    public static void setSpecialRole(PlayerAccount actor, int targetPid, byte specialRole) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || actor == null || targetPid <= 0) return;
        if (specialRole < TITLE_NONE || specialRole > TITLE_CONG_THAN) return;
        ClanRecord c;
        PlayerAccount targetAcc = ClanManager.findAccountById(targetPid);
        String clanJson;
        synchronized (CLAN_LOCK) {
            c = ClanManager.getPlayerClanLocked(actor);
            if (c == null) return;
            ClanMember am = c.findMember(actor.playerId);
            ClanMember tm = c.findMember(targetPid);
            if (am == null || am.role != ROLE_LEADER || tm == null) {
                PacketWriter.sendToast(actor.conn, "Chỉ Bang chủ mới được phong chức danh đặc biệt!");
                return;
            }
            if (tm.role == ROLE_LEADER && specialRole != TITLE_NONE) {
                PacketWriter.sendToast(actor.conn, "Bang chủ giữ nguyên danh hiệu Bang chủ!");
                return;
            }
            tm.specialRole = specialRole;
            clanJson = ClanDataStore.snapshotClanJsonLocked(c);
        }
        ClanDataStore.writeClanJsonAsyncOrDirect(c.id, clanJson);
        ClanPacketWriter.broadcastMyClan(c);
        if (ClanPacketWriter.isOnline(targetAcc)) ClanPacketWriter.broadcastBadgeInZone(targetAcc, c);
    }

    public static void transferLeadership(PlayerAccount actor, int targetPid) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || actor == null || targetPid <= 0 || actor.playerId == targetPid) return;
        ClanRecord c;
        PlayerAccount targetAcc = ClanManager.findAccountById(targetPid);
        String clanJson;
        synchronized (CLAN_LOCK) {
            c = ClanManager.getPlayerClanLocked(actor);
            if (c == null) return;
            ClanMember am = c.findMember(actor.playerId);
            ClanMember tm = c.findMember(targetPid);
            if (am == null || am.role != ROLE_LEADER || tm == null) {
                PacketWriter.sendToast(actor.conn, "Chỉ Bang chủ mới có quyền nhường chức cho thành viên trong bang!");
                return;
            }
            am.role = ROLE_MEMBER;
            am.specialRole = TITLE_NONE;
            tm.role = ROLE_LEADER;
            tm.specialRole = TITLE_NONE;
            ClanChatBeanService.appendNoticeLocked(c, actor.name + " đã nhường chức Bang chủ cho " + tm.name + "!");
            clanJson = ClanDataStore.snapshotClanJsonLocked(c);
        }
        ClanDataStore.writeClanJsonAsyncOrDirect(c.id, clanJson);
        ClanPacketWriter.broadcastMyClan(c);
        ClanPacketWriter.broadcastNotices(c);
        ClanPacketWriter.broadcastBadgeInZone(actor, c);
        if (ClanPacketWriter.isOnline(targetAcc)) ClanPacketWriter.broadcastBadgeInZone(targetAcc, c);
    }

    public static void kickMember(PlayerAccount actor, int targetPid) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || actor == null || targetPid <= 0 || actor.playerId == targetPid) return;
        ClanRecord c;
        PlayerAccount targetAcc = ClanManager.findAccountById(targetPid);
        String kickedName, clanJson;
        synchronized (CLAN_LOCK) {
            c = ClanManager.getPlayerClanLocked(actor);
            if (c == null) return;
            ClanMember am = c.findMember(actor.playerId);
            ClanMember tm = c.findMember(targetPid);
            if (am == null || tm == null) return;
            boolean canKick = (am.role == ROLE_LEADER) || (am.role == ROLE_DEPUTY && tm.role == ROLE_MEMBER);
            if (!canKick) {
                PacketWriter.sendToast(actor.conn, "Bạn không đủ quyền hạn để đuổi thành viên này!");
                return;
            }
            kickedName = tm.name;
            c.members.remove(tm);
            c.beanRequests.removeIf(br -> br.requesterId == targetPid);
            if (targetAcc != null) {
                synchronized (targetAcc) {
                    if (targetAcc.clanId == c.id) targetAcc.clanId = 0;
                    targetAcc.recalcStats(false);
                }
            }
            ClanChatBeanService.appendNoticeLocked(c, kickedName + " đã bị trục xuất khỏi bang hội.");
            clanJson = ClanDataStore.snapshotClanJsonLocked(c);
        }
        if (targetAcc != null) PlayerSaveScheduler.requestUrgentSave(targetAcc);
        ClanDataStore.writeClanJsonAsyncOrDirect(c.id, clanJson);
        ClanPacketWriter.broadcastMyClan(c);
        ClanPacketWriter.broadcastNotices(c);
        if (ClanPacketWriter.isOnline(targetAcc)) {
            ClanPacketWriter.sendMyClan(targetAcc, null);
            PacketWriter.sendFullMyPlayerRefresh(targetAcc.conn, targetAcc);
            ClanPacketWriter.broadcastBadgeInZone(targetAcc, null);
            ClanHallInstanceManager.evictIfInClanHall(targetAcc, "Bạn đã bị mời rời khỏi bang [" + c.name + "]! Đã đưa về Siêu Thị.");
            PacketWriter.sendToast(targetAcc.conn, "Bạn đã bị mời rời khỏi bang [" + c.name + "]!");
        }
    }

    public static void leaveClan(PlayerAccount actor) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || actor == null) return;
        ClanRecord c;
        boolean shouldDisband = false;
        String clanJson = null;
        synchronized (CLAN_LOCK) {
            c = ClanManager.getPlayerClanLocked(actor);
            if (c == null) return;
            ClanMember am = c.findMember(actor.playerId);
            if (am == null) return;
            if (am.role == ROLE_LEADER) {
                if (c.members.size() > 1) {
                    PacketWriter.sendToast(actor.conn, "Bang chủ phải nhường chức hoặc giải tán bang trước khi rời!");
                    return;
                }
                shouldDisband = true;
            } else {
                c.members.remove(am);
                c.beanRequests.removeIf(br -> br.requesterId == actor.playerId);
                synchronized (actor) {
                    actor.clanId = 0;
                    actor.recalcStats(false);
                }
                ClanChatBeanService.appendNoticeLocked(c, actor.name + " đã rời khỏi bang hội.");
                clanJson = ClanDataStore.snapshotClanJsonLocked(c);
            }
        }
        if (shouldDisband) {
            disbandClan(actor);
            return;
        }
        PlayerSaveScheduler.requestUrgentSave(actor);
        ClanDataStore.writeClanJsonAsyncOrDirect(c.id, clanJson);
        ClanPacketWriter.broadcastMyClan(c);
        ClanPacketWriter.broadcastNotices(c);
        ClanPacketWriter.sendMyClan(actor, null);
        PacketWriter.sendFullMyPlayerRefresh(actor.conn, actor);
        ClanPacketWriter.broadcastBadgeInZone(actor, null);
        ClanHallInstanceManager.evictIfInClanHall(actor, "Bạn đã rời khỏi bang [" + c.name + "]! Đã đưa về Siêu Thị.");
        PacketWriter.sendToast(actor.conn, "Bạn đã rời khỏi bang [" + c.name + "]!");
    }

    public static void disbandClan(PlayerAccount actor) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || actor == null) return;
        List<Integer> memberIds;
        String clanName;
        int clanId;
        List<PlayerAccount> updatedAccs = new java.util.ArrayList<>();
        synchronized (CLAN_LOCK) {
            ClanRecord c = ClanManager.getPlayerClanLocked(actor);
            if (c == null) return;
            ClanMember am = c.findMember(actor.playerId);
            if (am == null || am.role != ROLE_LEADER) {
                PacketWriter.sendToast(actor.conn, "Chỉ Bang chủ mới có quyền giải tán bang!");
                return;
            }
            clanId = c.id;
            clanName = c.name;
            memberIds = ClanPacketWriter.collectMemberIdsLocked(c);
            c.members.clear();
            c.joinRequests.clear();
            c.beanRequests.clear();
            CLANS_BY_ID.remove(clanId);
            CLAN_NAME_INDEX.remove(clanName.toLowerCase(Locale.ROOT));
            ClanDataStore.markDeletedLocked(clanId);
            for (int pid : memberIds) {
                PlayerAccount acc = ClanManager.findAccountById(pid);
                if (acc != null) {
                    synchronized (acc) {
                        if (acc.clanId == clanId) acc.clanId = 0;
                        acc.recalcStats(false);
                    }
                    updatedAccs.add(acc);
                }
            }
        }
        for (PlayerAccount acc : updatedAccs) PlayerSaveScheduler.requestUrgentSave(acc);
        ClanDataStore.deleteClanFile(clanId);
        for (int pid : memberIds) {
            PlayerAccount acc = PlayerTradeExecutor.findOnlinePlayer(pid);
            if (ClanPacketWriter.isOnline(acc)) {
                ClanPacketWriter.sendMyClan(acc, null);
                PacketWriter.sendFullMyPlayerRefresh(acc.conn, acc);
                ClanPacketWriter.broadcastBadgeInZone(acc, null);
                ClanHallInstanceManager.evictIfInClanHall(acc, "Bang hội [" + clanName + "] đã giải tán! Đã đưa về Siêu Thị.");
                PacketWriter.sendToast(acc.conn, "Bang hội [" + clanName + "] đã giải tán!");
            }
        }
    }
}
