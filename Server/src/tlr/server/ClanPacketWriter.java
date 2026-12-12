package tlr.server;

import java.io.DataOutputStream;
import java.io.IOException;
import java.util.*;
import java.util.function.Consumer;

import static tlr.server.ClanDataStore.*;

/**
 * Đóng gói các gói tin Bang hội chuẩn byte-for-byte Client tlr103 (<= 400 dòng):
 *  - cmd=95 (ady.cz): sub=0 (MyClan), sub=1 (ClanList), sub=2 (Requests), sub=3 (Notices), sub=4 (Chest), sub=5 (Chat), sub=29 (BeanReqs).
 *  - cmd=79 sub=9 (ady.aw -> abi.ClanInfo): huy hiệu & tên bang trên đầu nhân vật trong khu.
 */
public final class ClanPacketWriter {
    private ClanPacketWriter() {}

    public static void sendMyClan(PlayerAccount p, ClanRecord c) {
        if (!isOnline(p)) return;
        if (c == null) {
            PacketWriter.send(p.conn, 95, out -> { out.writeByte(0); out.writeInt(-1); });
            return;
        }
        ClanSnapshot snap;
        synchronized (CLAN_LOCK) { snap = snapshotClanLocked(c); }
        sendMyClanSnap(p, snap);
    }

    private static void sendMyClanSnap(PlayerAccount p, ClanSnapshot snap) {
        PacketWriter.send(p.conn, 95, out -> {
            out.writeByte(0);
            out.writeInt(snap.id);
            writeSnapshot(out, snap, false);
        });
    }

    public static void sendFullClanSync(PlayerAccount p, ClanRecord c) {
        sendMyClan(p, c);
        if (c != null && isOnline(p)) {
            sendJoinRequests(p, c);
            sendNotices(p, c);
            sendChest(p, c);
            sendChatHistory(p, c);
            sendBeanRequests(p, c);
        }
    }

    public static void broadcastMyClan(ClanRecord c) {
        if (c == null) return;
        ClanSnapshot snap;
        List<Integer> pids;
        synchronized (CLAN_LOCK) {
            snap = snapshotClanLocked(c);
            pids = collectMemberIdsLocked(c);
        }
        sendToOnline(pids, m -> sendMyClanSnap(m, snap));
    }

    public static void sendClanList(PlayerAccount p, List<ClanSnapshot> list) {
        if (!isOnline(p)) return;
        int n = Math.min(40, list.size());
        PacketWriter.send(p.conn, 95, out -> {
            out.writeByte(1);
            out.writeByte(n);
            for (int i = 0; i < n; i++) writeSnapshot(out, list.get(i), true);
        });
    }

    public static void sendJoinRequests(PlayerAccount p, ClanRecord c) {
        if (!isOnline(p) || c == null) return;
        List<ClanJoinRequest> copy;
        synchronized (CLAN_LOCK) { copy = new ArrayList<>(c.joinRequests); }
        sendJoinRequestsPayload(p, copy);
    }

    public static void broadcastJoinRequests(ClanRecord c) {
        if (c == null) return;
        List<ClanJoinRequest> copy;
        List<Integer> leaderIds = new ArrayList<>();
        synchronized (CLAN_LOCK) {
            copy = new ArrayList<>(c.joinRequests);
            for (ClanMember m : c.members) {
                if (m.role == ROLE_LEADER || m.role == ROLE_DEPUTY) leaderIds.add(m.playerId);
            }
        }
        sendToOnline(leaderIds, pl -> sendJoinRequestsPayload(pl, copy));
    }

    private static void sendJoinRequestsPayload(PlayerAccount p, List<ClanJoinRequest> copy) {
        int n = Math.min(50, copy.size());
        PacketWriter.send(p.conn, 95, out -> {
            out.writeByte(2);
            out.writeByte(n);
            for (int i = 0; i < n; i++) {
                ClanJoinRequest r = copy.get(i);
                out.writeInt(r.playerId);
                out.writeUTF(r.name);
                out.writeByte(r.classId);
                out.writeInt(r.level);
                out.writeLong(r.power);
            }
        });
    }

    public static void sendNotices(PlayerAccount p, ClanRecord c) {
        if (!isOnline(p) || c == null) return;
        List<String> copy;
        synchronized (CLAN_LOCK) { copy = new ArrayList<>(c.notices); }
        sendNoticesPayload(p, copy);
    }

    public static void broadcastNotices(ClanRecord c) {
        if (c == null) return;
        List<String> copy;
        List<ChatEntry> chatCopy;
        List<Integer> pids;
        synchronized (CLAN_LOCK) {
            copy = new ArrayList<>(c.notices);
            chatCopy = new ArrayList<>(c.chatHistory);
            pids = collectMemberIdsLocked(c);
        }
        sendToOnline(pids, m -> {
            sendNoticesPayload(m, copy);
            sendChatPayload(m, chatCopy);
        });
    }

    private static void sendNoticesPayload(PlayerAccount p, List<String> list) {
        int n = Math.min(MAX_NOTICES, list.size());
        PacketWriter.send(p.conn, 95, out -> {
            out.writeByte(3);
            out.writeByte(n);
            for (int i = 0; i < n; i++) out.writeUTF(list.get(i));
        });
    }

    public static void sendChest(PlayerAccount p, ClanRecord c) {
        if (!isOnline(p) || c == null) return;
        PlayerAccount.ItemInst[] snap;
        synchronized (CLAN_LOCK) { snap = Arrays.copyOf(c.chestItems, MAX_CHEST_SLOTS); }
        PacketWriter.send(p.conn, 95, out -> writeChestPayload(out, snap));
    }

    public static void broadcastChest(ClanRecord c) {
        if (c == null) return;
        PlayerAccount.ItemInst[] snap;
        List<Integer> pids;
        synchronized (CLAN_LOCK) {
            snap = Arrays.copyOf(c.chestItems, MAX_CHEST_SLOTS);
            pids = collectMemberIdsLocked(c);
        }
        sendToOnline(pids, m -> PacketWriter.send(m.conn, 95, out -> writeChestPayload(out, snap)));
    }

    private static void writeChestPayload(DataOutputStream out, PlayerAccount.ItemInst[] snap) throws IOException {
        out.writeByte(4);
        out.writeInt(snap.length);
        for (PlayerAccount.ItemInst it : snap) PacketWriter.writeItem(out, it);
    }

    public static void sendChatHistory(PlayerAccount p, ClanRecord c) {
        if (!isOnline(p) || c == null) return;
        List<ChatEntry> copy;
        synchronized (CLAN_LOCK) { copy = new ArrayList<>(c.chatHistory); }
        sendChatPayload(p, copy);
    }

    public static void broadcastChatHistory(ClanRecord c) {
        if (c == null) return;
        List<ChatEntry> copy;
        List<Integer> pids;
        synchronized (CLAN_LOCK) {
            copy = new ArrayList<>(c.chatHistory);
            pids = collectMemberIdsLocked(c);
        }
        sendToOnline(pids, m -> sendChatPayload(m, copy));
    }

    private static void sendChatPayload(PlayerAccount p, List<ChatEntry> list) {
        int n = Math.min(MAX_CHAT_HISTORY, list.size());
        PacketWriter.send(p.conn, 95, out -> {
            out.writeByte(5);
            out.writeByte(n);
            for (int i = 0; i < n; i++) {
                ChatEntry ce = list.get(i);
                out.writeInt(ce.senderId);
                out.writeUTF(ce.senderName);
                out.writeUTF(ce.message);
            }
        });
    }

    public static void sendBeanRequests(PlayerAccount p, ClanRecord c) {
        if (!isOnline(p) || c == null) return;
        List<ClanBeanRequest> copy;
        List<int[]> memberPairs;
        synchronized (CLAN_LOCK) {
            copy = new ArrayList<>(c.beanRequests);
            memberPairs = collectMemberClassPairsLocked(c);
        }
        sendBeanRequestsPayload(p, copy, resolveMemberAvatarIcons(memberPairs));
    }

    public static void broadcastBeanRequests(ClanRecord c) {
        if (c == null) return;
        List<ClanBeanRequest> copy;
        List<int[]> memberPairs;
        List<Integer> pids;
        synchronized (CLAN_LOCK) {
            copy = new ArrayList<>(c.beanRequests);
            memberPairs = collectMemberClassPairsLocked(c);
            pids = collectMemberIdsLocked(c);
        }
        List<int[]> avatars = resolveMemberAvatarIcons(memberPairs);
        sendToOnline(pids, m -> sendBeanRequestsPayload(m, copy, avatars));
    }

    private static List<int[]> collectMemberClassPairsLocked(ClanRecord c) {
        List<int[]> pairs = new ArrayList<>(c.members.size());
        for (ClanMember m : c.members) pairs.add(new int[]{m.playerId, m.classId});
        return pairs;
    }

    private static List<int[]> resolveMemberAvatarIcons(List<int[]> memberClassPairs) {
        for (int[] pair : memberClassPairs) {
            int clsId = pair[1], avatarIconId = 0;
            PlayerAccount acc = ClanManager.findAccountById(pair[0]);
            PlayerAccount.ItemInst[] body = (acc != null) ? acc.bodyItems : null;
            if (acc != null) clsId = acc.classId;
            PlayerAccount.ItemInst costume = (FeatureFlags.ACTIVE_EQUIP_SLOTS > 4 && body != null && body.length > 4) ? body[4] : null;
            if (costume != null) {
                DataMain.ItemTemplateDef ct = DataMain.ITEMS.get(costume.templateId);
                if (ct != null && ct.iconId > 0) avatarIconId = ct.iconId;
            }
            if (avatarIconId <= 0) {
                DataMain.CharClassDef cls = DataMain.CLASSES.get(clsId);
                avatarIconId = (cls != null && cls.avatarIcon > 0) ? cls.avatarIcon : 100200;
            }
            pair[1] = avatarIconId;
        }
        return memberClassPairs;
    }

    private static void sendBeanRequestsPayload(PlayerAccount p, List<ClanBeanRequest> list, List<int[]> avatars) {
        int n = Math.min(30, list.size());
        int ac = avatars != null ? Math.min(40, avatars.size()) : 0;
        PacketWriter.send(p.conn, 95, out -> {
            out.writeByte(29);
            out.writeByte(n);
            for (int i = 0; i < n; i++) {
                ClanBeanRequest br = list.get(i);
                out.writeInt(br.requestId);
                out.writeInt(br.requesterId);
                out.writeUTF(br.requesterName);
                out.writeByte(br.requestedCount);
                out.writeByte(br.receivedCount);
                out.writeLong(br.expiresAtMs);
            }
            out.writeByte(ac);
            for (int i = 0; i < ac; i++) {
                out.writeInt(avatars.get(i)[0]);
                out.writeInt(avatars.get(i)[1]);
            }
        });
    }

    public static void sendZonePlayerBadge(com.esotericsoftware.kryonet.Connection toConn, PlayerAccount subject, ClanRecord c) {
        if (toConn == null || !toConn.isConnected() || subject == null) return;
        int cid = -1;
        String cname = "";
        byte role = -1;
        byte title = -1;
        if (c != null) {
            synchronized (CLAN_LOCK) {
                ClanMember m = c.findMember(subject.playerId);
                if (m != null) {
                    cid = c.id;
                    cname = "[" + c.name + "]";
                    role = m.role;
                    title = m.specialRole;
                }
            }
        }
        final int fCid = cid;
        final String fName = cname;
        final byte fRole = role, fTitle = title;
        PacketWriter.send(toConn, 79, out -> {
            out.writeByte(9);
            out.writeInt(subject.playerId);
            out.writeInt(fCid);
            out.writeUTF(fName);
            out.writeByte(fRole);
            out.writeByte(fTitle);
        });
    }

    public static void broadcastBadgeInZone(PlayerAccount p, ClanRecord c) {
        if (p == null) return;
        GameWorld.ZoneInstance z = GameWorld.getZone(p.mapId, p.zoneId);
        if (z == null) return;
        for (PlayerAccount other : z.players) {
            if (other != null && other.conn != null && other.conn.isConnected()) sendZonePlayerBadge(other.conn, p, c);
        }
    }

    private static void sendToOnline(List<Integer> pids, Consumer<PlayerAccount> fn) {
        for (int pid : pids) {
            PlayerAccount m = PlayerTradeExecutor.findOnlinePlayer(pid);
            if (isOnline(m)) fn.accept(m);
        }
    }

    static List<Integer> collectMemberIdsLocked(ClanRecord c) {
        List<Integer> ids = new ArrayList<>(c.members.size());
        for (ClanMember m : c.members) ids.add(m.playerId);
        return ids;
    }

    static boolean isOnline(PlayerAccount p) {
        return p != null && p.hasCharacter && !p.isBoss && p.conn != null && p.conn.isConnected();
    }

    static final class ClanSnapshot {
        int id, level, maxMembers, iconId, iconRemMs, namekBallPoints;
        String name, slogan, nextSkillDesc;
        long createdAtMs, goldFund, gemFund, contributionPoints;
        boolean canOpenSkill;
        final List<ClanMember> members = new ArrayList<>();
        final List<int[]> stats = new ArrayList<>();
        final List<Integer> unlockedSkillIds = new ArrayList<>();
    }

    static ClanSnapshot snapshotClanLocked(ClanRecord c) {
        ClanSnapshot s = new ClanSnapshot();
        s.id = c.id;
        s.name = c.name;
        s.slogan = c.slogan;
        s.level = c.level;
        s.maxMembers = ClanManager.getMaxMembers(c.level);
        s.createdAtMs = c.createdAtMs;
        s.iconId = c.iconId;
        s.iconRemMs = (c.iconExpireMs <= 0L) ? -1
            : (int) Math.min(Integer.MAX_VALUE, Math.max(0L, c.iconExpireMs - System.currentTimeMillis()));
        for (ClanMember m : c.members) {
            ClanMember cm = new ClanMember();
            cm.playerId = m.playerId; cm.name = m.name; cm.classId = m.classId; cm.level = m.level;
            cm.role = m.role; cm.specialRole = m.specialRole; cm.goldDonated = m.goldDonated;
            cm.gemDonated = m.gemDonated; cm.contribution = m.contribution; cm.joinedAtMs = m.joinedAtMs;
            s.members.add(cm);
        }
        s.stats.addAll(ClanSkillChestService.buildClanStatPairsLocked(c));
        s.goldFund = c.goldFund;
        s.gemFund = c.gemFund;
        s.contributionPoints = c.contributionPoints;
        s.unlockedSkillIds.addAll(ClanSkillChestService.getUnlockedSkillIdsLocked(c));
        s.canOpenSkill = ClanSkillChestService.hasNextUnlockableSkillLocked(c);
        s.nextSkillDesc = ClanSkillChestService.describeNextSkillLocked(c);
        s.namekBallPoints = c.namekBallPoints;
        return s;
    }

    private static void writeSnapshot(DataOutputStream out, ClanSnapshot s, boolean writeIdInline) throws IOException {
        if (writeIdInline) out.writeInt(s.id);
        out.writeBoolean(true);
        out.writeUTF(s.name);
        out.writeUTF(s.slogan);
        out.writeByte(s.level);
        out.writeByte(s.maxMembers);
        out.writeLong(s.createdAtMs);
        out.writeInt(s.iconId);
        out.writeInt(s.iconRemMs);
        int memCount = Math.min(50, s.members.size());
        out.writeByte(memCount);
        for (int i = 0; i < memCount; i++) {
            ClanMember m = s.members.get(i);
            out.writeByte(m.role); out.writeByte(m.specialRole);
            out.writeInt(m.playerId); out.writeUTF(m.name);
            out.writeInt(m.classId); out.writeInt(m.level);
            out.writeLong(m.goldDonated); out.writeLong(m.gemDonated);
            out.writeLong(m.contribution); out.writeLong(m.joinedAtMs);
        }
        out.writeByte(s.stats.size());
        for (int[] st : s.stats) { out.writeInt(st[0]); out.writeInt(st[1]); }
        out.writeLong(s.goldFund);
        out.writeLong(s.gemFund);
        out.writeLong(s.contributionPoints);
        out.writeByte(s.unlockedSkillIds.size());
        for (int sid : s.unlockedSkillIds) out.writeInt(sid);
        out.writeBoolean(s.canOpenSkill);
        if (s.canOpenSkill) out.writeUTF(s.nextSkillDesc);
        out.writeInt(s.namekBallPoints);
    }
}
