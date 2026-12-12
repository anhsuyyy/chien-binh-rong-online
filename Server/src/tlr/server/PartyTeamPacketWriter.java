package tlr.server;

import java.io.DataOutputStream;
import java.io.IOException;
import java.util.*;

/**
 * Bộ đóng gói & DTO cho hệ thống Tổ Đội (cmd=10, khớp 100% ady.av, <= 170 dòng):
 *  - Bảo đảm đội trưởng luôn đứng index 0 & classId luôn thuộc 1..5 (tránh NPE aey.a trên Client).
 *  - Toàn bộ PacketWriter gửi ngoài lock.
 */
final class PartyTeamPacketWriter {
    private PartyTeamPacketWriter() {}

    static final class MemberSnap {
        int playerId, level, classId;
        String name;
        long power;
        boolean leader;
    }

    static final class ReqSnap {
        final int playerId, teamId, level, classId;
        final String name;
        final long power;
        ReqSnap(int pid, int tid, String name, int lv, long pw, int cls) {
            playerId = pid; teamId = tid; this.name = name; level = lv; power = pw; classId = clampClassId(cls);
        }
    }

    static final class ChatMsg {
        final int senderId;
        final String senderName, content;
        ChatMsg(int sid, String name, String content) { senderId = sid; senderName = name; this.content = content; }
    }

    static final class PartyTeam {
        final int id;
        final long createdAtMs;
        int leaderId;
        boolean autoAccept;
        final List<Integer> memberIds = new ArrayList<>(PartyTeamManager.MAX_PARTY_MEMBERS);
        final Map<Integer, MemberSnap> metaByPlayerId = new HashMap<>();
        final List<ReqSnap> requests = new ArrayList<>();
        final List<ChatMsg> chats = new ArrayList<>();
        PartyTeam(int id, int leaderId, long createdAtMs) { this.id = id; this.leaderId = leaderId; this.createdAtMs = createdAtMs; }
    }

    static final class PartyInvite {
        final int targetId, teamId, inviterId;
        final long expiresAtMs;
        PartyInvite(int t, int tid, int inv, long exp) { targetId = t; teamId = tid; inviterId = inv; expiresAtMs = exp; }
    }

    static final class TeamView {
        final int id, leaderId;
        final long createdAtMs;
        final String leaderName, zoneLabel;
        final boolean autoAccept;
        final List<MemberSnap> members;
        final List<ReqSnap> requests;
        final List<ChatMsg> chats;
        TeamView(int id, int lid, long cat, String ln, String zl, boolean auto,
                 List<MemberSnap> m, List<ReqSnap> r, List<ChatMsg> c) {
            this.id = id; leaderId = lid; createdAtMs = cat; leaderName = ln; zoneLabel = zl;
            autoAccept = auto; members = m; requests = r; chats = c;
        }
    }

    static int clampClassId(int cid) { return (cid >= 1 && cid <= 5) ? cid : 1; }
    static String safeName(PlayerAccount p) { return (p != null && p.name != null) ? p.name : "Chiến binh"; }

    static void toast(PlayerAccount p, String msg) {
        if (PlayerTradeExecutor.isOnline(p) && msg != null && !msg.isEmpty()) PacketWriter.sendToast(p.conn, msg);
    }

    static void sendFullPartyState(TeamView view) {
        if (view == null) return;
        for (MemberSnap ms : view.members) sendPartyStateToPlayer(PlayerTradeExecutor.findOnlinePlayer(ms.playerId), view);
    }

    static void sendPartyStateToPlayer(PlayerAccount p, TeamView view) {
        if (!PlayerTradeExecutor.isOnline(p) || view == null) return;
        final boolean isLeader = (p.playerId == view.leaderId);
        PacketWriter.send(p.conn, 10, out -> { out.writeByte(0); writeTeamHeaderAndMembers(out, view, isLeader, true); });
        sendAutoAccept(p, view.autoAccept);
        if (isLeader) sendJoinRequests(p, view.requests);
        sendTeamChats(p, view.chats);
    }

    static void sendZoneTeams(PlayerAccount p, List<TeamView> list) {
        PacketWriter.send(p.conn, 10, out -> {
            out.writeByte(1);
            int cnt = Math.min(127, list.size());
            out.writeByte(cnt);
            for (int i = 0; i < cnt; i++) writeTeamHeaderAndMembers(out, list.get(i), false, false);
        });
    }

    static void writeTeamHeaderAndMembers(DataOutputStream out, TeamView view, boolean myLeader, boolean includeMyRole) throws IOException {
        out.writeInt(view.id);
        out.writeUTF(view.leaderName);
        out.writeUTF(view.zoneLabel);
        out.writeLong(view.createdAtMs);
        if (includeMyRole) out.writeByte(myLeader ? 0 : 1);
        int cnt = Math.min(127, view.members.size());
        out.writeByte(cnt);
        for (int i = 0; i < cnt; i++) {
            MemberSnap m = view.members.get(i);
            out.writeByte(m.leader ? 0 : 1);
            out.writeInt(m.playerId);
            out.writeUTF(m.name);
            out.writeInt(m.level);
            out.writeLong(m.power);
            out.writeInt(clampClassId(m.classId));
        }
    }

    static void sendNoParty(PlayerAccount p) {
        if (PlayerTradeExecutor.isOnline(p)) PacketWriter.send(p.conn, 10, out -> { out.writeByte(0); out.writeInt(-1); });
    }

    static void sendInvitePopup(PlayerAccount target, int teamId, String inviterName) {
        if (PlayerTradeExecutor.isOnline(target)) {
            PacketWriter.send(target.conn, 10, out -> { out.writeByte(3); out.writeInt(teamId); out.writeUTF(inviterName + " mời bạn vào tổ đội!"); });
        }
    }

    static void sendAutoAccept(PlayerAccount p, boolean auto) {
        if (PlayerTradeExecutor.isOnline(p)) PacketWriter.send(p.conn, 10, out -> { out.writeByte(5); out.writeByte(auto ? 1 : 0); });
    }

    static void sendJoinRequests(PlayerAccount p, List<ReqSnap> reqs) {
        if (!PlayerTradeExecutor.isOnline(p)) return;
        PacketWriter.send(p.conn, 10, out -> {
            out.writeByte(4);
            int cnt = Math.min(127, reqs.size());
            out.writeByte(cnt);
            for (int i = 0; i < cnt; i++) {
                ReqSnap r = reqs.get(i);
                out.writeInt(r.playerId); out.writeInt(r.teamId); out.writeUTF(r.name);
                out.writeInt(r.level); out.writeLong(r.power); out.writeInt(clampClassId(r.classId));
            }
        });
    }

    static void sendTeamChats(PlayerAccount p, List<ChatMsg> msgs) {
        if (!PlayerTradeExecutor.isOnline(p)) return;
        PacketWriter.send(p.conn, 10, out -> {
            out.writeByte(6);
            int cnt = Math.min(127, msgs.size());
            out.writeByte(cnt);
            for (int i = 0; i < cnt; i++) {
                ChatMsg m = msgs.get(i);
                out.writeInt(m.senderId); out.writeUTF(m.senderName); out.writeUTF(m.content);
            }
        });
    }
}
