package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/**
 * Quản lý Chat Riêng (cmd=5, sub=1 & sub=9) và Xem Thông Tin Nhân Vật liên khu/ngoại tuyến (cmd=53):
 *  - Đảm bảo định dạng gói tin khớp 100% ady.r(sub=1, sub=9) và ady.bu(cmd=53) trong Client tlr103.
 */
public final class PrivateChatInspectManager {
    public static final int MAX_PM_LEN = 180;

    private PrivateChatInspectManager() {}

    public static void handleOpenPrivateChat(PlayerAccount sender, DataInputStream in) throws IOException {
        if (sender == null || in == null) {
            return;
        }
        int targetId = in.readInt();
        if (targetId <= 0 || targetId == sender.playerId) {
            PacketWriter.sendToast(sender.conn, "Không thể chat riêng với chính mình!");
            return;
        }
        PlayerAccount target = FriendSocialManager.findAccountById(targetId);
        if (target == null || target.name == null || target.name.trim().isEmpty()) {
            PacketWriter.sendToast(sender.conn, "Không tìm thấy người chơi này!");
            return;
        }
        PacketWriter.send(sender.conn, 5, out -> {
            out.writeByte(9);
            out.writeUTF(target.name);
        });
    }

    public static void handleSendPrivateChat(PlayerAccount sender, DataInputStream in) throws IOException {
        if (sender == null || in == null) {
            return;
        }
        byte mode = in.readByte();
        PlayerAccount target = null;
        String rawText;
        String missingLabel = "người chơi này";
        if (mode == 0) {
            int targetId = in.readInt();
            rawText = in.readUTF();
            target = FriendSocialManager.findAccountById(targetId);
        } else if (mode == 1) {
            String targetName = in.readUTF();
            rawText = in.readUTF();
            missingLabel = targetName != null ? targetName.trim() : missingLabel;
            target = FriendSocialManager.findAccountByName(targetName, sender.playerId);
        } else {
            return;
        }

        if (rawText == null) {
            return;
        }
        String cleanText = FeatureFlags.ENABLE_SERVER_ANTI_SPAM
            ? ServerRateLimiter.sanitizeChatText(rawText, ServerRateLimiter.MAX_CHAT_LEN)
            : rawText.trim();
        if (cleanText.isEmpty()) {
            return;
        }
        if (cleanText.length() > MAX_PM_LEN) {
            cleanText = cleanText.substring(0, MAX_PM_LEN);
        }
        if (target == null || !target.hasCharacter) {
            PacketWriter.sendToast(sender.conn, "Không tìm thấy nhân vật [" + missingLabel + "]!");
            return;
        }
        if (target.playerId == sender.playerId) {
            PacketWriter.sendToast(sender.conn, "Không thể chat riêng với chính mình!");
            return;
        }
        PlayerAccount onlineTarget = FriendSocialManager.findOnlineById(target.playerId);
        if (onlineTarget == null) {
            PacketWriter.sendToast(sender.conn, "Người chơi [" + target.name + "] hiện đang ngoại tuyến!");
            return;
        }

        final String msgFinal = cleanText;
        PacketWriter.send(sender.conn, 5, out -> writePrivateChatPayload(
            out, onlineTarget.playerId, onlineTarget.name, sender.playerId, sender.name, msgFinal
        ));
        PacketWriter.send(onlineTarget.conn, 5, out -> writePrivateChatPayload(
            out, sender.playerId, sender.name, sender.playerId, sender.name, msgFinal
        ));
        PacketWriter.sendToast(onlineTarget.conn, "Tin nhắn riêng mới từ [" + sender.name + "]");
    }

    public static void writePrivateChatPayload(
            DataOutputStream out,
            int peerTabId,
            String peerTabName,
            int senderId,
            String senderName,
            String text) throws IOException {
        out.writeByte(1);
        out.writeInt(peerTabId);
        out.writeUTF(peerTabName != null ? peerTabName : "");
        out.writeInt(senderId);
        out.writeUTF(senderName != null ? senderName : "");
        out.writeUTF(text != null ? text : "");
    }

    public static byte[] buildPrivateChatPacketBytes(
            int peerTabId,
            String peerTabName,
            int senderId,
            String senderName,
            String text) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream(128);
        try (DataOutputStream out = new DataOutputStream(baos)) {
            writePrivateChatPayload(out, peerTabId, peerTabName, senderId, senderName, text);
            out.flush();
        }
        return baos.toByteArray();
    }

    public static PlayerAccount resolveInspectTarget(GameWorld.ZoneInstance z, int targetId) {
        if (targetId <= 0) {
            return null;
        }
        if (z != null) {
            for (PlayerAccount pl : z.players) {
                if (pl != null && pl.playerId == targetId) {
                    return pl;
                }
            }
        }
        return FriendSocialManager.findAccountById(targetId);
    }

    public static long computeWireTotalPower(PlayerAccount p) {
        return p != null ? PlayerPowerRankingManager.computePlayerTotalPower(p) : 0L;
    }

    public static void writeExtendedIntSlots(DataOutputStream out, PlayerAccount p) throws IOException {
        if (p == null) {
            out.writeInt(50);
            out.writeInt(0);
            out.writeInt(0);
            return;
        }
        int bc3 = (Math.max(50, p.getEffectiveLevelCap()) & 0xFFFF)
                | ((Math.max(0, Math.min(0xFFFF, p.bonusExpGoldPct)) & 0xFFFF) << 16);
        int leechPacked = (Math.max(0, Math.min(255, p.leechHpPct)) & 0xFF)
                | ((Math.max(0, Math.min(255, p.leechKiPct)) & 0xFF) << 8);
        int bc4 = leechPacked
                | ((Math.max(0, Math.min(0xFFFF, p.reflectPct)) & 0xFFFF) << 16);
        int bc5 = (Math.max(0, Math.min(0xFFFF, p.dodgePct)) & 0xFFFF)
                | ((Math.max(0, Math.min(0xFFFF, p.bonusGoldPct)) & 0xFFFF) << 16);
        out.writeInt(bc3);
        out.writeInt(bc4);
        out.writeInt(bc5);
    }

    public static void handleInspectPlayer(
            Connection conn,
            PlayerAccount viewer,
            GameWorld.ZoneInstance z,
            int targetId) {
        if (conn == null || viewer == null) {
            return;
        }
        PlayerAccount targetPl = resolveInspectTarget(z, targetId);
        if (targetPl == null || !targetPl.hasCharacter) {
            PacketWriter.sendToast(conn, "Không tìm thấy người chơi này!");
            return;
        }
        boolean isOnline = (FriendSocialManager.findOnlineById(targetPl.playerId) != null);
        long nowMs = System.currentTimeMillis();
        RankingTitleRewardManager.purgeExpiredItems(targetPl, nowMs, isOnline);
        targetPl.recalcStats(!isOnline);
        final PlayerAccount viewPl = targetPl;
        PacketWriter.send(conn, 53, out -> {
            PacketWriter.writePlayerDataDivery(out, viewPl, true, (byte) 0);
            out.writeInt(0);
            out.writeByte(viewPl.bodyItems.length);
            for (int i = 0; i < viewPl.bodyItems.length; i++) {
                PlayerAccount.ItemInst it = TitleWingEquipManager.isBodySlotExposed(i) ? viewPl.bodyItems[i] : null;
                if (RankingTitleRewardManager.isExpired(it, nowMs)) it = null;
                PacketWriter.writeItem(out, it);
            }
        });
    }

    public static boolean verifySmokeCase() {
        try {
            byte[] pkt = buildPrivateChatPacketBytes(2002, "Cadic", 1001, "Goku", "Xin chao!");
            if (pkt == null || pkt.length < 15 || pkt[0] != 1) {
                return false;
            }
            PlayerAccount offlineTarget = new PlayerAccount();
            offlineTarget.playerId = 88881;
            offlineTarget.username = "smoke_offline_view";
            offlineTarget.name = "OfflineInspect";
            offlineTarget.classId = 2;
            offlineTarget.level = 50;
            offlineTarget.exp = 123456L;
            offlineTarget.hasCharacter = true;
            offlineTarget.bodyItems[0] = PlayerAccount.createStandardEquipItem(29);
            offlineTarget.bodyItems[1] = PlayerAccount.createStandardEquipItem(30);
            offlineTarget.recalcStats(true);
            PlayerAccount.ACCOUNTS.put(offlineTarget.username, offlineTarget);
            try {
                PlayerAccount found = resolveInspectTarget(null, 88881);
                if (found != offlineTarget) {
                    return false;
                }
                if (found.maxHp <= 400L || computeWireTotalPower(found) <= 0L || found.bodyItems.length < FeatureFlags.ACTIVE_EQUIP_SLOTS) {
                    return false;
                }
                ByteArrayOutputStream baos = new ByteArrayOutputStream(256);
                try (DataOutputStream out = new DataOutputStream(baos)) {
                    PacketWriter.writePlayerDataDivery(out, found, true, (byte) 0);
                    out.writeInt(0);
                    out.writeByte(found.bodyItems.length);
                    for (int i = 0; i < found.bodyItems.length; i++) {
                        PlayerAccount.ItemInst it = TitleWingEquipManager.isBodySlotExposed(i) ? found.bodyItems[i] : null;
                        PacketWriter.writeItem(out, it);
                    }
                    out.flush();
                }
                byte[] inspectBytes = baos.toByteArray();
                if (inspectBytes.length < 100) {
                    return false;
                }
                PlayerAccount byName = FriendSocialManager.findAccountByName("offlineinspect", 0);
                return byName == offlineTarget;
            } finally {
                PlayerAccount.ACCOUNTS.remove(offlineTarget.username);
            }
        } catch (Exception e) {
            return false;
        }
    }
}
