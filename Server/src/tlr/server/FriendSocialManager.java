package tlr.server;

import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Quản lý Bạn bè & Lời mời Kết bạn (cmd=67):
 *  - Hỗ trợ sub=0..7 chuẩn tlr103 + sub=8 kết bạn theo tên nhân vật.
 *  - Tự động kết bạn đôi khi hai bên gửi lời mời cho nhau & đồng bộ trạng thái online/offline tức thì.
 */
public final class FriendSocialManager {
    public static final int MAX_FRIENDS = 100;
    public static final int MAX_REQUESTS = 100;

    private FriendSocialManager() {}

    public static PlayerAccount findOnlineById(int playerId) {
        if (playerId <= 0) return null;
        for (PlayerAccount acc : TlrServerMain.getOnlinePlayers()) {
            if (acc != null && acc.hasCharacter && acc.playerId == playerId
                    && acc.conn != null && acc.conn.isConnected()) {
                return acc;
            }
        }
        return null;
    }

    public static PlayerAccount findAccountById(int playerId) {
        if (playerId <= 0) return null;
        PlayerAccount online = findOnlineById(playerId);
        if (online != null) return online;
        for (PlayerAccount acc : PlayerAccount.ACCOUNTS.values()) {
            if (acc != null && acc.hasCharacter && acc.playerId == playerId) return acc;
        }
        return null;
    }

    public static PlayerAccount findAccountByName(String rawName) {
        return findAccountByName(rawName, 0);
    }

    public static PlayerAccount findAccountByName(String rawName, int excludePlayerId) {
        if (rawName == null) return null;
        String needle = rawName.trim();
        if (needle.isEmpty()) return null;
        PlayerAccount best = null;
        for (PlayerAccount acc : PlayerAccount.ACCOUNTS.values()) {
            if (acc == null || !acc.hasCharacter || acc.name == null) continue;
            String trimmed = acc.name.trim();
            if (!trimmed.equalsIgnoreCase(needle)) continue;
            if (best == null || isBetterNameMatch(acc, best, needle, excludePlayerId)) {
                best = acc;
            }
        }
        return best;
    }

    private static boolean isBetterNameMatch(PlayerAccount cand, PlayerAccount cur, String needle, int excludePlayerId) {
        boolean candSelf = excludePlayerId > 0 && cand.playerId == excludePlayerId;
        boolean curSelf = excludePlayerId > 0 && cur.playerId == excludePlayerId;
        if (candSelf != curSelf) return !candSelf;
        boolean candOnline = findOnlineById(cand.playerId) != null;
        boolean curOnline = findOnlineById(cur.playerId) != null;
        if (candOnline != curOnline) return candOnline;
        boolean candExact = cand.name.trim().equals(needle);
        boolean curExact = cur.name.trim().equals(needle);
        if (candExact != curExact) return candExact;
        if (cand.level != cur.level) return cand.level > cur.level;
        return cand.exp > cur.exp;
    }

    public static boolean isCharacterNameTaken(String rawName, int excludePlayerId) {
        if (rawName == null) return false;
        String needle = rawName.trim();
        if (needle.isEmpty()) return false;
        for (PlayerAccount acc : PlayerAccount.ACCOUNTS.values()) {
            if (acc == null || !acc.hasCharacter || acc.name == null) continue;
            if (excludePlayerId > 0 && acc.playerId == excludePlayerId) continue;
            if (acc.name.trim().equalsIgnoreCase(needle)) {
                return true;
            }
        }
        return false;
    }

    public static void handleCmd67(PlayerAccount p, DataInputStream in) throws IOException {
        if (p == null || in == null) return;
        byte sub = in.readByte();
        switch (sub) {
            case 0:
                sendFriendRequest(p, findAccountById(in.readInt()));
                break;
            case 1:
                sendFriendsList(p);
                break;
            case 2:
                sendReceivedList(p);
                break;
            case 3:
                sendSentList(p);
                break;
            case 4:
                cancelSentRequest(p, in.readInt());
                break;
            case 5:
                acceptRequest(p, in.readInt());
                break;
            case 6:
                declineRequest(p, in.readInt());
                break;
            case 7:
                removeFriend(p, in.readInt());
                break;
            case 8: {
                String targetName = in.readUTF();
                PlayerAccount target = findAccountByName(targetName, p.playerId);
                if (target == null) {
                    PacketWriter.sendToast(p.conn, "Không tìm thấy nhân vật [" + targetName.trim() + "]!");
                    break;
                }
                sendFriendRequest(p, target);
                break;
            }
            default:
                break;
        }
    }

    public static synchronized void sendFriendRequest(PlayerAccount sender, PlayerAccount target) {
        if (sender == null) return;
        if (target == null || !target.hasCharacter || target.playerId <= 0) {
            PacketWriter.sendToast(sender.conn, "Không tìm thấy người chơi này!");
            return;
        }
        if (target.playerId == sender.playerId) {
            PacketWriter.sendToast(sender.conn, "Không thể kết bạn với chính mình!");
            return;
        }
        FriendSocialStore.SocialRecord myRec = FriendSocialStore.recordOf(sender.playerId);
        FriendSocialStore.SocialRecord targetRec = FriendSocialStore.recordOf(target.playerId);
        if (myRec.friends.contains(target.playerId)) {
            PacketWriter.sendToast(sender.conn, "[" + target.name + "] đã có trong danh sách bạn bè!");
            return;
        }
        if (myRec.friends.size() >= MAX_FRIENDS || targetRec.friends.size() >= MAX_FRIENDS) {
            PacketWriter.sendToast(sender.conn, "Danh sách bạn bè đã đầy (tối đa " + MAX_FRIENDS + ")!");
            return;
        }
        if (myRec.received.contains(target.playerId)) {
            acceptRequest(sender, target.playerId);
            return;
        }
        if (myRec.sent.contains(target.playerId)) {
            PacketWriter.sendToast(sender.conn, "Đã gửi lời mời kết bạn tới [" + target.name + "] rồi!");
            return;
        }
        if (myRec.sent.size() >= MAX_REQUESTS || targetRec.received.size() >= MAX_REQUESTS) {
            PacketWriter.sendToast(sender.conn, "Số lượng lời mời đã đạt giới hạn!");
            return;
        }
        myRec.sent.add(target.playerId);
        targetRec.received.add(sender.playerId);
        FriendSocialStore.saveStore();

        sendSentList(sender);
        PacketWriter.sendToast(sender.conn, "Đã gửi lời mời kết bạn tới [" + target.name + "]!");
        PlayerAccount onlineTarget = findOnlineById(target.playerId);
        if (onlineTarget != null) {
            sendReceivedList(onlineTarget);
            PacketWriter.sendToast(onlineTarget.conn, "[" + sender.name + "] muốn kết bạn với bạn!");
        }
    }

    public static synchronized void acceptRequest(PlayerAccount me, int requesterId) {
        if (me == null || requesterId <= 0) return;
        FriendSocialStore.SocialRecord myRec = FriendSocialStore.recordOf(me.playerId);
        FriendSocialStore.SocialRecord reqRec = FriendSocialStore.recordOf(requesterId);
        myRec.received.remove(requesterId);
        reqRec.sent.remove(me.playerId);
        if (myRec.friends.size() >= MAX_FRIENDS || reqRec.friends.size() >= MAX_FRIENDS) {
            FriendSocialStore.saveStore();
            sendReceivedList(me);
            PacketWriter.sendToast(me.conn, "Danh sách bạn bè đã đầy!");
            return;
        }
        myRec.friends.add(requesterId);
        reqRec.friends.add(me.playerId);
        myRec.sent.remove(requesterId);
        reqRec.received.remove(me.playerId);
        FriendSocialStore.saveStore();

        sendAllLists(me);
        PlayerAccount requester = findAccountById(requesterId);
        String reqName = requester != null ? requester.name : ("#" + requesterId);
        PacketWriter.sendToast(me.conn, "Đã trở thành bạn bè với [" + reqName + "]!");
        PlayerAccount onlineReq = findOnlineById(requesterId);
        if (onlineReq != null) {
            sendAllLists(onlineReq);
            PacketWriter.sendToast(onlineReq.conn, "[" + me.name + "] đã đồng ý kết bạn!");
        }
    }

    public static synchronized void declineRequest(PlayerAccount me, int requesterId) {
        if (me == null || requesterId <= 0) return;
        FriendSocialStore.recordOf(me.playerId).received.remove(requesterId);
        FriendSocialStore.recordOf(requesterId).sent.remove(me.playerId);
        FriendSocialStore.saveStore();
        sendReceivedList(me);
        PacketWriter.sendToast(me.conn, "Đã từ chối lời mời kết bạn.");
        PlayerAccount onlineReq = findOnlineById(requesterId);
        if (onlineReq != null) sendSentList(onlineReq);
    }

    public static synchronized void cancelSentRequest(PlayerAccount me, int targetId) {
        if (me == null || targetId <= 0) return;
        FriendSocialStore.recordOf(me.playerId).sent.remove(targetId);
        FriendSocialStore.recordOf(targetId).received.remove(me.playerId);
        FriendSocialStore.saveStore();
        sendSentList(me);
        PacketWriter.sendToast(me.conn, "Đã huỷ lời mời kết bạn.");
        PlayerAccount onlineTarget = findOnlineById(targetId);
        if (onlineTarget != null) sendReceivedList(onlineTarget);
    }

    public static synchronized void removeFriend(PlayerAccount me, int friendId) {
        if (me == null || friendId <= 0) return;
        boolean changed = FriendSocialStore.recordOf(me.playerId).friends.remove(friendId);
        changed |= FriendSocialStore.recordOf(friendId).friends.remove(me.playerId);
        if (changed) FriendSocialStore.saveStore();
        sendFriendsList(me);
        PacketWriter.sendToast(me.conn, "Đã xoá khỏi danh sách bạn bè.");
        PlayerAccount onlineFriend = findOnlineById(friendId);
        if (onlineFriend != null) sendFriendsList(onlineFriend);
    }

    public static synchronized void onPlayerOnline(PlayerAccount p) {
        if (p == null || !p.hasCharacter) return;
        sendAllLists(p);
        notifyOnlineFriends(p);
    }

    public static synchronized void onPlayerOffline(PlayerAccount p) {
        if (p == null || !p.hasCharacter) return;
        notifyOnlineFriends(p);
    }

    private static void notifyOnlineFriends(PlayerAccount p) {
        for (Integer fid : FriendSocialStore.recordOf(p.playerId).friends) {
            PlayerAccount onlineFriend = findOnlineById(fid);
            if (onlineFriend != null) sendFriendsList(onlineFriend);
        }
    }

    public static synchronized void sendAllLists(PlayerAccount p) {
        sendFriendsList(p);
        sendReceivedList(p);
        sendSentList(p);
    }

    public static synchronized void sendFriendsList(PlayerAccount p) {
        if (p == null || p.conn == null || !p.conn.isConnected()) return;
        List<PlayerAccount> rows = collectAccounts(FriendSocialStore.recordOf(p.playerId).friends);
        rows.sort((a, b) -> {
            boolean oa = findOnlineById(a.playerId) != null;
            boolean ob = findOnlineById(b.playerId) != null;
            if (oa != ob) return oa ? -1 : 1;
            return a.name.compareToIgnoreCase(b.name);
        });
        int count = Math.min(rows.size(), MAX_FRIENDS);
        PacketWriter.send(p.conn, 67, out -> {
            out.writeByte(0);
            out.writeByte(count);
            for (int i = 0; i < count; i++) {
                PlayerAccount f = rows.get(i);
                out.writeInt(f.playerId);
                out.writeUTF(f.name);
                out.writeByte(f.classId);
                out.writeInt(Math.max(1, f.level));
                out.writeBoolean(findOnlineById(f.playerId) != null);
            }
        });
    }

    public static synchronized void sendReceivedList(PlayerAccount p) {
        sendRequestArray(p, 1, FriendSocialStore.recordOf(p.playerId).received);
    }

    public static synchronized void sendSentList(PlayerAccount p) {
        sendRequestArray(p, 2, FriendSocialStore.recordOf(p.playerId).sent);
    }

    private static List<PlayerAccount> collectAccounts(Set<Integer> ids) {
        List<PlayerAccount> rows = new ArrayList<>();
        for (Integer id : ids) {
            PlayerAccount acc = findAccountById(id);
            if (acc != null) rows.add(acc);
        }
        return rows;
    }

    private static void sendRequestArray(PlayerAccount p, int sub, Set<Integer> ids) {
        if (p == null || p.conn == null || !p.conn.isConnected()) return;
        List<PlayerAccount> rows = collectAccounts(ids);
        int count = Math.min(rows.size(), MAX_REQUESTS);
        PacketWriter.send(p.conn, 67, out -> {
            out.writeByte(sub);
            out.writeByte(count);
            for (int i = 0; i < count; i++) {
                PlayerAccount f = rows.get(i);
                out.writeInt(f.playerId);
                out.writeUTF(f.name);
                out.writeByte(f.classId);
                out.writeInt(Math.max(1, f.level));
            }
        });
    }

    public static boolean verifySmokeCase() {
        Path tmp = null;
        try {
            tmp = Files.createTempFile("tlr_friends_smoke_", ".json");
            FriendSocialStore.setStorePathForTest(tmp);
            PlayerAccount a = new PlayerAccount();
            a.playerId = 90001;
            a.username = "smoke_a";
            a.name = "SmokeA";
            a.hasCharacter = true;
            PlayerAccount b = new PlayerAccount();
            b.playerId = 90002;
            b.username = "smoke_b";
            b.name = "SmokeB";
            b.hasCharacter = true;

            sendFriendRequest(a, a);
            if (!FriendSocialStore.recordOf(a.playerId).sent.isEmpty()) return false;
            sendFriendRequest(a, b);
            if (!FriendSocialStore.recordOf(a.playerId).sent.contains(b.playerId)) return false;
            if (!FriendSocialStore.recordOf(b.playerId).received.contains(a.playerId)) return false;
            acceptRequest(b, a.playerId);
            if (!FriendSocialStore.recordOf(a.playerId).friends.contains(b.playerId)) return false;

            FriendSocialStore.clearCacheForTest();
            if (!FriendSocialStore.recordOf(a.playerId).friends.contains(b.playerId)) return false;

            removeFriend(a, b.playerId);
            if (FriendSocialStore.recordOf(a.playerId).friends.contains(b.playerId)) return false;

            sendFriendRequest(a, b);
            sendFriendRequest(b, a);
            if (!FriendSocialStore.recordOf(a.playerId).friends.contains(b.playerId)) return false;
            removeFriend(a, b.playerId);
            return !FriendSocialStore.recordOf(a.playerId).friends.contains(b.playerId);
        } catch (Exception e) {
            return false;
        } finally {
            FriendSocialStore.setStorePathForTest(null);
            if (tmp != null) {
                try {
                    Files.deleteIfExists(tmp);
                } catch (IOException ignored) {}
            }
        }
    }
}
