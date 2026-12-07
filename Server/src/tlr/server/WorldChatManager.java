package tlr.server;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Collection;

/**
 * Quản lý kênh Chat Thế Giới (cmd=5, sub=2):
 *  - Thu phí 5 Ngọc / lần gửi chat thế giới (chặn & thông báo nếu < 5 Ngọc).
 *  - Phát kèm charDataId để Client vẽ đúng nhân vật của người gửi lên Thẻ Trắng 15s góc phải trên.
 *  - Tách biệt hoàn toàn với TlrServerMain.broadcastWorldNotice (senderId = 0 -> dải đen đáy & tab Hệ thống).
 */
public final class WorldChatManager {
    public static final int WORLD_CHAT_GEM_COST = 5;
    public static final int MAX_WORLD_CHAT_LEN = 240;
    public static final String INSUFFICIENT_GEM_MSG = "Cần 5 Ngọc để chat kênh Thế Giới!";

    public static final class ChatResult {
        public final boolean handled;
        public final boolean broadcastSent;
        public final long remainingGem;
        public final String notice;

        public ChatResult(boolean handled, boolean broadcastSent, long remainingGem, String notice) {
            this.handled = handled;
            this.broadcastSent = broadcastSent;
            this.remainingGem = remainingGem;
            this.notice = notice;
        }
    }

    private WorldChatManager() {}

    public static ChatResult tryHandleWorldChat(
            PlayerAccount p,
            String rawText,
            Collection<PlayerAccount> onlinePlayers) {
        if (p == null || rawText == null) {
            return new ChatResult(false, false, p != null ? p.gem : 0L, null);
        }
        String cleanText = rawText.trim();
        if (cleanText.isEmpty()) {
            return new ChatResult(true, false, p.gem, null);
        }
        if (cleanText.startsWith("/")) {
            return new ChatResult(false, false, p.gem, null);
        }
        if (cleanText.length() > MAX_WORLD_CHAT_LEN) {
            cleanText = cleanText.substring(0, MAX_WORLD_CHAT_LEN);
        }

        if (p.gem < WORLD_CHAT_GEM_COST) {
            if (p.conn != null && p.conn.isConnected()) {
                PacketWriter.sendToast(p.conn, INSUFFICIENT_GEM_MSG);
            }
            return new ChatResult(true, false, p.gem, INSUFFICIENT_GEM_MSG);
        }

        p.gem -= WORLD_CHAT_GEM_COST;
        p.save();
        if (p.conn != null && p.conn.isConnected()) {
            PacketWriter.sendCurrencies(p.conn, p);
        }

        final String finalMsg = cleanText;
        final String senderName = p.name != null ? p.name : "";
        final int charDataId = p.getCharDataId();
        if (onlinePlayers != null) {
            for (PlayerAccount online : onlinePlayers) {
                if (online != null && online.hasCharacter && online.conn != null && online.conn.isConnected()) {
                    PacketWriter.send(online.conn, 5, out -> writeWorldChatPayload(
                        out, p.playerId, senderName, finalMsg, charDataId));
                }
            }
        }
        return new ChatResult(true, true, p.gem, null);
    }

    public static void writeWorldChatPayload(
            DataOutputStream out,
            int senderPlayerId,
            String senderName,
            String message,
            int charDataId) throws IOException {
        out.writeByte(2);
        out.writeInt(senderPlayerId);
        out.writeUTF(senderName != null ? senderName : "");
        out.writeUTF(message != null ? message : "");
        out.writeInt(charDataId);
    }

    public static byte[] buildWorldChatPacketBytes(
            int senderPlayerId,
            String senderName,
            String message,
            int charDataId) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(baos)) {
            writeWorldChatPayload(out, senderPlayerId, senderName, message, charDataId);
        }
        return baos.toByteArray();
    }

    public static byte[] buildSystemNoticePacketBytes(String message) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(baos)) {
            out.writeByte(2);
            out.writeInt(0);
            out.writeUTF("THÔNG BÁO");
            out.writeUTF(message != null ? message : "");
        }
        return baos.toByteArray();
    }
}
