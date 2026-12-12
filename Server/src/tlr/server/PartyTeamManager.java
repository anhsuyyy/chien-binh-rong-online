package tlr.server;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import static tlr.server.PartyTeamPacketWriter.*;

/**
 * Hệ thống Tổ Đội chuẩn NRO (cmd=10 & cmd=5 sub=3 -> sub=6, <= 360 dòng):
 *  - Hỗ trợ đầy đủ sub 0..12, tối đa 5 thành viên/đội, tự rời / nhường trưởng khi disconnect.
 *  - Đóng gói packet qua PartyTeamPacketWriter bên ngoài PARTY_LOCK.
 */
public final class PartyTeamManager {
    public static final int MAX_PARTY_MEMBERS = 5;
    public static final int MAX_CHAT_HISTORY = 30;
    public static final int MAX_JOIN_REQUESTS = 30;
    public static final long INVITE_TTL_MS = 30_000L;
    public static final long INVITE_COOLDOWN_MS = 5_000L;

    private static final Object PARTY_LOCK = new Object();
    private static final AtomicInteger TEAM_SEQ = new AtomicInteger(1);
    private static final ConcurrentHashMap<Integer, Integer> PLAYER_TO_TEAM = new ConcurrentHashMap<>();
    private static final Map<Integer, PartyTeam> TEAMS_BY_ID = new HashMap<>();
    private static final Map<String, PartyInvite> PENDING_INVITES = new HashMap<>();
    private static final Map<String, Long> INVITE_COOLDOWN_AT = new HashMap<>();

    private PartyTeamManager() {}

    public static boolean areSameParty(int aId, int bId) {
        if (!FeatureFlags.ENABLE_PARTY_TEAM || aId <= 0 || bId <= 0 || aId == bId) return false;
        Integer ta = PLAYER_TO_TEAM.get(aId);
        return ta != null && ta.equals(PLAYER_TO_TEAM.get(bId));
    }

    public static int getTeamId(int playerId) {
        return (!FeatureFlags.ENABLE_PARTY_TEAM || playerId <= 0) ? -1 : PLAYER_TO_TEAM.getOrDefault(playerId, -1);
    }

    public static void handleCmd10(PlayerAccount p, DataInputStream in) throws IOException {
        handleCmd10At(p, in, System.currentTimeMillis());
    }

    static void handleCmd10At(PlayerAccount p, DataInputStream in, long nowMs) throws IOException {
        if (!FeatureFlags.ENABLE_PARTY_TEAM || p == null || !p.hasCharacter || in == null) return;
        byte sub = in.readByte();
        switch (sub) {
            case 0: createParty(p, nowMs); break;
            case 1: syncMyParty(p); break;
            case 2: sendZoneTeams(p); break;
            case 3: disbandParty(p); break;
            case 4: invitePlayer(p, in.readInt(), nowMs); break;
            case 5:
            case 7: requestJoin(p, in.readInt(), nowMs); break;
            case 6: leaveParty(p, false); break;
            case 8: rejectApplicantOrInvite(p, in.readInt(), nowMs); break;
            case 9: acceptApplicantOrInvite(p, in.readInt(), nowMs); break;
            case 10: toggleAutoAccept(p, in.readByte() == 1); break;
            case 11: kickMember(p, in.readInt()); break;
            case 12: transferLeader(p, in.readInt()); break;
            default: break;
        }
    }

    public static void handleCmd5TeamChat(PlayerAccount p, DataInputStream in) throws IOException {
        if (!FeatureFlags.ENABLE_PARTY_TEAM || p == null || !p.hasCharacter || in == null) return;
        String clean = ServerRateLimiter.sanitizeChatText(in.readUTF(), 160);
        if (clean.isEmpty()) return;
        List<Integer> memberIds = null;
        List<ChatMsg> msgsSnap = null;
        synchronized (PARTY_LOCK) {
            PartyTeam t = teamOfLocked(p.playerId);
            if (t != null) {
                refreshMetaLocked(t, p);
                t.chats.add(new ChatMsg(p.playerId, safeName(p), clean));
                while (t.chats.size() > MAX_CHAT_HISTORY) t.chats.remove(0);
                memberIds = new ArrayList<>(t.memberIds);
                msgsSnap = new ArrayList<>(t.chats);
            }
        }
        if (memberIds == null) { toast(p, "Bạn chưa ở trong tổ đội!"); return; }
        for (int pid : memberIds) sendTeamChats(PlayerTradeExecutor.findOnlinePlayer(pid), msgsSnap);
    }

    public static void createParty(PlayerAccount p, long nowMs) {
        TeamView view = null;
        List<Runnable> postSyncs = new ArrayList<>(2);
        synchronized (PARTY_LOCK) {
            if (!PLAYER_TO_TEAM.containsKey(p.playerId)) {
                PartyTeam t = createTeamLocked(p, nowMs, postSyncs);
                view = snapshotTeamLocked(t);
            }
        }
        runSyncs(postSyncs);
        if (view == null) { toast(p, "Bạn đã ở trong một tổ đội rồi!"); return; }
        sendFullPartyState(view);
        toast(p, "Đã tạo tổ đội mới!");
    }

    private static void syncMyParty(PlayerAccount p) {
        TeamView view = null;
        synchronized (PARTY_LOCK) {
            PartyTeam t = teamOfLocked(p.playerId);
            if (t != null) { refreshMetaLocked(t, p); view = snapshotTeamLocked(t); }
        }
        if (view == null) sendNoParty(p);
        else sendPartyStateToPlayer(p, view);
    }

    private static void sendZoneTeams(PlayerAccount p) {
        List<TeamView> list = new ArrayList<>();
        synchronized (PARTY_LOCK) {
            for (PartyTeam t : TEAMS_BY_ID.values()) {
                if (t.memberIds.isEmpty()) continue;
                PlayerAccount leader = PlayerTradeExecutor.findOnlinePlayer(t.leaderId);
                if (leader != null && leader.mapId == p.mapId && leader.zoneId == p.zoneId) {
                    refreshMetaLocked(t, leader);
                    list.add(snapshotTeamLocked(t));
                }
            }
        }
        PartyTeamPacketWriter.sendZoneTeams(p, list);
    }

    public static void disbandParty(PlayerAccount p) {
        List<Integer> former = null;
        String fail = null;
        synchronized (PARTY_LOCK) {
            PartyTeam t = teamOfLocked(p.playerId);
            if (t == null) fail = "Bạn chưa ở trong tổ đội!";
            else if (t.leaderId != p.playerId) fail = "Chỉ đội trưởng mới có thể giải tán tổ đội!";
            else { former = new ArrayList<>(t.memberIds); removeTeamLocked(t); }
        }
        if (fail != null) { toast(p, fail); return; }
        for (int pid : former) { PlayerAccount m = PlayerTradeExecutor.findOnlinePlayer(pid); sendNoParty(m); toast(m, "Tổ đội đã được giải tán!"); }
    }

    private static void invitePlayer(PlayerAccount inviter, int targetId, long nowMs) {
        if (targetId <= 0 || targetId == inviter.playerId) { toast(inviter, "Không thể mời chính mình!"); return; }
        PlayerAccount target = PlayerTradeExecutor.findOnlinePlayer(targetId);
        if (!PlayerTradeExecutor.isOnline(target)) { toast(inviter, "Người chơi không trực tuyến!"); return; }
        int inviteTeamId = -1; TeamView createdView = null; String fail = null;
        List<Runnable> postSyncs = new ArrayList<>(2);
        String cdKey = inviter.playerId + ":" + targetId;
        synchronized (PARTY_LOCK) {
            PENDING_INVITES.values().removeIf(i -> nowMs >= i.expiresAtMs);
            INVITE_COOLDOWN_AT.values().removeIf(ts -> (nowMs - ts) >= INVITE_COOLDOWN_MS);
            Long lastSent = INVITE_COOLDOWN_AT.get(cdKey);
            if (PLAYER_TO_TEAM.containsKey(targetId)) fail = "Người chơi này đã có tổ đội!";
            else if (lastSent != null && (nowMs - lastSent) < INVITE_COOLDOWN_MS)
                fail = "Vui lòng chờ " + Math.max(1L, (INVITE_COOLDOWN_MS - (nowMs - lastSent) + 999L) / 1000L) + "s trước khi mời lại người chơi này!";
            else {
                PartyTeam t = teamOfLocked(inviter.playerId);
                if (t == null) { t = createTeamLocked(inviter, nowMs, postSyncs); createdView = snapshotTeamLocked(t); }
                else if (t.leaderId != inviter.playerId) fail = "Chỉ đội trưởng mới có thể mời thành viên!";
                else if (t.memberIds.size() >= MAX_PARTY_MEMBERS) fail = "Tổ đội đã đủ tối đa 5 thành viên!";
                else if (PENDING_INVITES.containsKey(targetId + ":" + t.id)) fail = "Đã gửi lời mời vào tổ đội cho người chơi này rồi!";
                if (fail == null) {
                    inviteTeamId = t.id; INVITE_COOLDOWN_AT.put(cdKey, nowMs);
                    PENDING_INVITES.put(targetId + ":" + t.id, new PartyInvite(targetId, t.id, inviter.playerId, nowMs + INVITE_TTL_MS));
                }
            }
        }
        runSyncs(postSyncs);
        if (createdView != null) sendFullPartyState(createdView);
        if (fail != null) { toast(inviter, fail); return; }
        sendInvitePopup(target, inviteTeamId, safeName(inviter));
        toast(inviter, "Đã gửi lời mời tổ đội tới " + safeName(target) + "!");
    }

    private static void requestJoin(PlayerAccount applicant, int teamId, long nowMs) {
        TeamView updated = null; PlayerAccount leaderNotify = null; List<ReqSnap> leaderReqs = null;
        List<Runnable> postSyncs = new ArrayList<>(2); String feedback = null; boolean joined = false;
        synchronized (PARTY_LOCK) {
            if (PLAYER_TO_TEAM.containsKey(applicant.playerId)) feedback = "Bạn đang ở trong một tổ đội rồi!";
            else {
                PartyTeam t = TEAMS_BY_ID.get(teamId);
                if (t == null) feedback = "Tổ đội không còn tồn tại!";
                else if (t.memberIds.size() >= MAX_PARTY_MEMBERS) feedback = "Tổ đội đã đầy (5/5)!";
                else if (t.autoAccept) { addMemberLocked(t, applicant, postSyncs); joined = true; updated = snapshotTeamLocked(t); }
                else if (hasReqLocked(t, applicant.playerId)) feedback = "Bạn đã gửi yêu cầu xin vào tổ đội này rồi!";
                else if (t.requests.size() >= MAX_JOIN_REQUESTS) feedback = "Danh sách chờ duyệt của tổ đội này đã đầy!";
                else {
                    t.requests.add(new ReqSnap(applicant.playerId, t.id, safeName(applicant), applicant.level,
                        PlayerPowerRankingManager.computeTotalPower(applicant), applicant.classId));
                    leaderNotify = PlayerTradeExecutor.findOnlinePlayer(t.leaderId);
                    leaderReqs = new ArrayList<>(t.requests);
                    feedback = "Đã gửi yêu cầu xin vào tổ đội!";
                }
            }
        }
        runSyncs(postSyncs);
        if (joined && updated != null) { sendFullPartyState(updated); toast(applicant, "Đã gia nhập tổ đội!"); }
        else { if (leaderNotify != null && leaderReqs != null) sendJoinRequests(leaderNotify, leaderReqs); if (feedback != null) toast(applicant, feedback); }
    }

    private static void acceptApplicantOrInvite(PlayerAccount actor, int idParam, long nowMs) {
        TeamView updated = null; List<ReqSnap> reqsToSync = null; List<Runnable> postSyncs = new ArrayList<>(2); String fail = null;
        synchronized (PARTY_LOCK) {
            PENDING_INVITES.values().removeIf(i -> nowMs >= i.expiresAtMs);
            PartyTeam myTeam = teamOfLocked(actor.playerId);
            if (myTeam != null && myTeam.leaderId == actor.playerId && hasReqLocked(myTeam, idParam)) {
                removeReqLocked(myTeam, idParam);
                PlayerAccount acceptedTarget = PlayerTradeExecutor.findOnlinePlayer(idParam);
                if (acceptedTarget == null) fail = "Người chơi không còn trực tuyến!";
                else if (PLAYER_TO_TEAM.containsKey(idParam)) fail = "Người chơi đã gia nhập tổ đội khác!";
                else if (myTeam.memberIds.size() >= MAX_PARTY_MEMBERS) fail = "Tổ đội đã đủ 5/5 thành viên!";
                else { addMemberLocked(myTeam, acceptedTarget, postSyncs); updated = snapshotTeamLocked(myTeam); }
                if (fail != null) reqsToSync = new ArrayList<>(myTeam.requests);
            } else {
                PartyInvite inv = PENDING_INVITES.remove(actor.playerId + ":" + idParam);
                if (inv == null || nowMs >= inv.expiresAtMs) fail = "Lời mời vào tổ đội đã hết hạn!";
                else if (PLAYER_TO_TEAM.containsKey(actor.playerId)) fail = "Bạn đã ở trong tổ đội khác!";
                else {
                    PartyTeam targetTeam = TEAMS_BY_ID.get(idParam);
                    if (targetTeam == null) fail = "Tổ đội không còn tồn tại!";
                    else if (targetTeam.memberIds.size() >= MAX_PARTY_MEMBERS) fail = "Tổ đội đã đầy 5/5!";
                    else { addMemberLocked(targetTeam, actor, postSyncs); updated = snapshotTeamLocked(targetTeam); }
                }
            }
        }
        runSyncs(postSyncs);
        if (updated != null) sendFullPartyState(updated);
        if (reqsToSync != null) sendJoinRequests(actor, reqsToSync);
        if (fail != null) toast(actor, fail);
    }

    private static void rejectApplicantOrInvite(PlayerAccount actor, int idParam, long nowMs) {
        PlayerAccount leaderToSync = null; List<ReqSnap> reqsToSync = null;
        synchronized (PARTY_LOCK) {
            PENDING_INVITES.values().removeIf(i -> nowMs >= i.expiresAtMs);
            PartyTeam myTeam = teamOfLocked(actor.playerId);
            if (myTeam != null && myTeam.leaderId == actor.playerId && removeReqLocked(myTeam, idParam)) {
                leaderToSync = actor; reqsToSync = new ArrayList<>(myTeam.requests);
            } else PENDING_INVITES.remove(actor.playerId + ":" + idParam);
        }
        if (leaderToSync != null) sendJoinRequests(leaderToSync, reqsToSync);
    }

    private static void toggleAutoAccept(PlayerAccount leader, boolean auto) {
        TeamView view = null;
        synchronized (PARTY_LOCK) {
            PartyTeam t = teamOfLocked(leader.playerId);
            if (t != null && t.leaderId == leader.playerId) { t.autoAccept = auto; view = snapshotTeamLocked(t); }
        }
        if (view != null) for (MemberSnap ms : view.members) sendAutoAccept(PlayerTradeExecutor.findOnlinePlayer(ms.playerId), view.autoAccept);
    }

    private static void kickMember(PlayerAccount leader, int memberId) {
        TeamView updated = null; String fail = null;
        synchronized (PARTY_LOCK) {
            PartyTeam t = teamOfLocked(leader.playerId);
            if (t == null || t.leaderId != leader.playerId) fail = "Chỉ đội trưởng mới có thể đá thành viên!";
            else if (memberId == leader.playerId || !t.memberIds.remove((Integer) memberId)) fail = "Thành viên không hợp lệ!";
            else { PLAYER_TO_TEAM.remove(memberId, t.id); t.metaByPlayerId.remove(memberId); updated = snapshotTeamLocked(t); }
        }
        if (fail != null) { toast(leader, fail); return; }
        PlayerAccount kicked = PlayerTradeExecutor.findOnlinePlayer(memberId);
        sendNoParty(kicked); toast(kicked, "Bạn đã bị mời ra khỏi tổ đội!");
        if (updated != null) sendFullPartyState(updated);
    }

    public static void transferLeader(PlayerAccount leader, int newLeaderId) {
        if (!FeatureFlags.ENABLE_PARTY_TEAM || leader == null) return;
        TeamView updated = null; String fail = null;
        synchronized (PARTY_LOCK) {
            PartyTeam t = teamOfLocked(leader.playerId);
            if (t == null || t.leaderId != leader.playerId) fail = "Chỉ đội trưởng mới có thể nhường quyền!";
            else if (newLeaderId == leader.playerId || !t.memberIds.contains(newLeaderId)) fail = "Thành viên nhận quyền không hợp lệ!";
            else { t.leaderId = newLeaderId; t.memberIds.remove((Integer) newLeaderId); t.memberIds.add(0, newLeaderId); updated = snapshotTeamLocked(t); }
        }
        if (fail != null) { toast(leader, fail); return; }
        sendFullPartyState(updated);
    }

    public static void onPlayerDisconnect(PlayerAccount p) { if (FeatureFlags.ENABLE_PARTY_TEAM && p != null) leaveParty(p, true); }

    public static void leaveParty(PlayerAccount p, boolean silent) {
        if (p == null) return;
        TeamView updated = null; boolean disbanded = false; List<Runnable> postSyncs = new ArrayList<>(2);
        synchronized (PARTY_LOCK) {
            PENDING_INVITES.keySet().removeIf(k -> k.startsWith(p.playerId + ":"));
            INVITE_COOLDOWN_AT.keySet().removeIf(k -> k.startsWith(p.playerId + ":") || k.endsWith(":" + p.playerId));
            collectClearedRequestsLocked(p.playerId, -1, postSyncs);
            PartyTeam t = teamOfLocked(p.playerId);
            if (t != null) {
                PLAYER_TO_TEAM.remove(p.playerId, t.id); t.memberIds.remove((Integer) p.playerId); t.metaByPlayerId.remove(p.playerId);
                if (t.memberIds.isEmpty()) { removeTeamLocked(t); disbanded = true; }
                else { if (t.leaderId == p.playerId) t.leaderId = t.memberIds.get(0); updated = snapshotTeamLocked(t); }
            }
        }
        runSyncs(postSyncs);
        if (!silent) sendNoParty(p);
        if (!disbanded && updated != null) sendFullPartyState(updated);
    }

    private static PartyTeam createTeamLocked(PlayerAccount leader, long nowMs, List<Runnable> postSyncs) {
        int tid = TEAM_SEQ.getAndIncrement();
        PartyTeam t = new PartyTeam(tid, leader.playerId, nowMs);
        t.memberIds.add(leader.playerId);
        refreshMetaLocked(t, leader);
        TEAMS_BY_ID.put(tid, t);
        PLAYER_TO_TEAM.put(leader.playerId, tid);
        collectClearedRequestsLocked(leader.playerId, tid, postSyncs);
        return t;
    }

    private static PartyTeam teamOfLocked(int pid) {
        Integer tid = PLAYER_TO_TEAM.get(pid);
        return tid == null ? null : TEAMS_BY_ID.get(tid);
    }

    private static void removeTeamLocked(PartyTeam t) {
        for (int mid : t.memberIds) PLAYER_TO_TEAM.remove(mid, t.id);
        t.metaByPlayerId.clear(); t.requests.clear();
        TEAMS_BY_ID.remove(t.id);
        PENDING_INVITES.values().removeIf(inv -> inv.teamId == t.id);
    }

    private static void addMemberLocked(PartyTeam t, PlayerAccount p, List<Runnable> postSyncs) {
        t.memberIds.add(p.playerId);
        PLAYER_TO_TEAM.put(p.playerId, t.id);
        refreshMetaLocked(t, p);
        removeReqLocked(t, p.playerId);
        collectClearedRequestsLocked(p.playerId, t.id, postSyncs);
        PENDING_INVITES.remove(p.playerId + ":" + t.id);
    }

    private static void collectClearedRequestsLocked(int pid, int skipTeamId, List<Runnable> postSyncs) {
        for (PartyTeam other : TEAMS_BY_ID.values()) {
            if (other.id != skipTeamId && other.requests.removeIf(r -> r.playerId == pid)) {
                int lid = other.leaderId;
                List<ReqSnap> snap = new ArrayList<>(other.requests);
                postSyncs.add(() -> sendJoinRequests(PlayerTradeExecutor.findOnlinePlayer(lid), snap));
            }
        }
    }

    private static void runSyncs(List<Runnable> postSyncs) { for (Runnable r : postSyncs) r.run(); }

    private static void refreshMetaLocked(PartyTeam t, PlayerAccount p) {
        if (t == null || p == null) return;
        MemberSnap m = t.metaByPlayerId.computeIfAbsent(p.playerId, k -> new MemberSnap());
        m.playerId = p.playerId; m.name = safeName(p); m.level = p.level;
        m.power = PlayerPowerRankingManager.computeTotalPower(p); m.classId = clampClassId(p.classId);
    }

    private static TeamView snapshotTeamLocked(PartyTeam t) {
        t.memberIds.remove((Integer) t.leaderId);
        t.memberIds.add(0, t.leaderId);
        List<MemberSnap> members = new ArrayList<>(t.memberIds.size());
        PlayerAccount leaderAcc = PlayerTradeExecutor.findOnlinePlayer(t.leaderId);
        if (leaderAcc != null) refreshMetaLocked(t, leaderAcc);
        String zoneLbl = leaderAcc != null ? ("Khu " + (leaderAcc.zoneId + 1)) : "Khu 1";
        for (int pid : t.memberIds) {
            PlayerAccount online = PlayerTradeExecutor.findOnlinePlayer(pid);
            if (online != null) refreshMetaLocked(t, online);
            MemberSnap src = t.metaByPlayerId.get(pid);
            MemberSnap copy = new MemberSnap();
            copy.playerId = pid; copy.leader = (pid == t.leaderId);
            copy.name = src != null ? src.name : ("#" + pid); copy.level = src != null ? src.level : 1;
            copy.power = src != null ? src.power : 0L; copy.classId = src != null ? clampClassId(src.classId) : 1;
            members.add(copy);
        }
        String leaderName = members.isEmpty() ? "" : members.get(0).name;
        return new TeamView(t.id, t.leaderId, t.createdAtMs, leaderName, zoneLbl, t.autoAccept,
            members, new ArrayList<>(t.requests), new ArrayList<>(t.chats));
    }

    private static boolean hasReqLocked(PartyTeam t, int pid) {
        for (ReqSnap r : t.requests) if (r.playerId == pid) return true;
        return false;
    }

    private static boolean removeReqLocked(PartyTeam t, int pid) { return t.requests.removeIf(r -> r.playerId == pid); }

    static void resetAllForTest() {
        synchronized (PARTY_LOCK) {
            PLAYER_TO_TEAM.clear(); TEAMS_BY_ID.clear(); PENDING_INVITES.clear(); INVITE_COOLDOWN_AT.clear(); TEAM_SEQ.set(1);
        }
    }
}
