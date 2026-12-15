package tlr.server;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Hệ thống Hòm Thư & Gửi Thư kèm vật phẩm (cmd=60, <= 390 dòng):
 *  - Khớp ady.ap / aox / aoy: sub=0 Inbox (gồm read & claimed), sub=1 Sent (KHÔNG ghi read/claimed).
 *  - Khóa MAIL_LOCK -> PlayerAccount; chặn đồ khóa GD, Giáp LT đang kích hoạt & lúc đang giao dịch.
 */
public final class MailboxManager {
    public static final int ITEM_GOLD = 170;
    public static final int ITEM_GEM = 174;
    public static final long SEND_FEE_GOLD = 0L;
    public static final long MAIL_ATTACH_FEE_GOLD = 50_000L;
    public static final long SEND_COOLDOWN_MS = 5_000L;
    public static final int MAX_ATTACH_ITEMS = 5;
    public static final int MAX_TITLE_LEN = 60;
    public static final int MAX_CONTENT_LEN = 400;
    public static final int MAX_MAIL_PACKET_BYTES = 48_000;

    private static final ConcurrentHashMap<Integer, Long> LAST_SEND_AT = new ConcurrentHashMap<>();

    private MailboxManager() {}

    private static final class AttachRef {
        final int bagSlot, templateId, quantity;
        AttachRef(int bagSlot, int templateId, int quantity) { this.bagSlot = bagSlot; this.templateId = templateId; this.quantity = quantity; }
    }

    public static void sendInboxAndSent(PlayerAccount p) { if (!FeatureFlags.ENABLE_MAILBOX || p == null || !p.hasCharacter) return; sendInbox(p); sendSent(p); }
    public static void sendInbox(PlayerAccount p) { sendBoxList(p, true, MailboxDataStore.getInbox(p != null ? p.playerId : 0)); }
    public static void sendSent(PlayerAccount p) { sendBoxList(p, false, MailboxDataStore.getSent(p != null ? p.playerId : 0)); }

    static List<MailboxDataStore.MailRecord> selectSafeMailPacketList(List<MailboxDataStore.MailRecord> list, boolean isInbox) {
        if (list == null || list.isEmpty()) return Collections.emptyList();
        List<MailboxDataStore.MailRecord> selected = new ArrayList<>(Math.min(127, list.size()));
        try {
            int totalBytes = 2;
            ByteArrayOutputStream entryBaos = new ByteArrayOutputStream(512);
            DataOutputStream entryOut = new DataOutputStream(entryBaos);
            for (MailboxDataStore.MailRecord m : list) {
                if (m == null) continue;
                if (selected.size() >= 127) break;
                entryBaos.reset();
                writeMailEntry(entryOut, m, isInbox);
                entryOut.flush();
                int entryBytes = entryBaos.size();
                if (!selected.isEmpty() && totalBytes + entryBytes > MAX_MAIL_PACKET_BYTES) break;
                totalBytes += entryBytes;
                selected.add(m);
            }
        } catch (IOException ignored) {}
        return selected;
    }

    private static void sendBoxList(PlayerAccount p, boolean isInbox, List<MailboxDataStore.MailRecord> list) {
        if (!FeatureFlags.ENABLE_MAILBOX || p == null || p.conn == null || !p.conn.isConnected()) return;
        List<MailboxDataStore.MailRecord> safe = selectSafeMailPacketList(list, isInbox);
        PacketWriter.send(p.conn, 60, out -> {
            out.writeByte(isInbox ? 0 : 1);
            out.writeByte(safe.size());
            for (MailboxDataStore.MailRecord m : safe) writeMailEntry(out, m, isInbox);
        });
    }

    static void writeMailEntry(DataOutputStream out, MailboxDataStore.MailRecord m, boolean isInbox) throws IOException {
        out.writeInt(m.id);
        out.writeUTF(m.senderName != null ? m.senderName : ""); out.writeUTF(m.receiverName != null ? m.receiverName : "");
        out.writeUTF(m.title != null ? m.title : ""); out.writeUTF(m.content != null ? m.content : "");
        out.writeLong(m.createdAtMs);
        if (isInbox) { out.writeBoolean(m.read); out.writeBoolean(m.claimed); }
        int cnt = Math.min(127, m.items.size());
        out.writeByte(cnt);
        for (int i = 0; i < cnt; i++) PacketWriter.writeItem(out, m.items.get(i));
    }

    public static void handlePacket(PlayerAccount p, DataInputStream in) throws IOException { handlePacketAt(p, in, System.currentTimeMillis()); }

    static void handlePacketAt(PlayerAccount p, DataInputStream in, long nowMs) throws IOException {
        if (!FeatureFlags.ENABLE_MAILBOX || p == null || !p.hasCharacter || in == null) return;
        switch (in.readByte()) {
            case 0: handleMarkRead(p, in.readInt()); break; case 1: handleSendMail(p, in, nowMs); break;
            case 3: handleClaimSingle(p, in.readInt(), nowMs); break; case 4: handleDelete(p, in); break;
            case 5: handleClaimAll(p, nowMs); break; default: break;
        }
    }

    private static void handleMarkRead(PlayerAccount p, int mailId) {
        boolean updated = false;
        synchronized (MailboxDataStore.MAIL_LOCK) {
            MailboxDataStore.MailRecord m = MailboxDataStore.findByIdLocked(mailId);
            if (m != null && m.receiverId == p.playerId && !m.deletedByReceiver && !m.read) { m.read = true; updated = true; }
        }
        if (updated) MailboxDataStore.markDirty();
        sendInbox(p);
    }

    private static void handleSendMail(PlayerAccount p, DataInputStream in, long nowMs) throws IOException {
        String rawTo = in.readUTF();
        String rawTitle = in.readUTF();
        String rawContent = in.readUTF();
        int itemCount = in.readByte() & 0xFF;
        List<AttachRef> refs = new ArrayList<>(Math.min(itemCount, MAX_ATTACH_ITEMS));
        for (int i = 0, cap = Math.min(itemCount, 32); i < cap; i++) {
            int slot = in.readInt(), tplId = in.readInt(), qty = in.readInt();
            if (i < MAX_ATTACH_ITEMS) refs.add(new AttachRef(slot, tplId, qty));
        }
        if (itemCount > MAX_ATTACH_ITEMS) { toast(p, "Chỉ được đính kèm tối đa " + MAX_ATTACH_ITEMS + " vật phẩm!"); return; }
        if (!refs.isEmpty() && Password2Manager.rejectIfLocked(p, "gửi thư đính kèm vật phẩm")) return;
        if (FeatureFlags.ENABLE_PLAYER_TRADE && PlayerTradeManager.rejectIfTrading(p)) return;

        long prevSent = LAST_SEND_AT.getOrDefault(p.playerId, 0L);
        if (prevSent > 0L && (nowMs - prevSent) < SEND_COOLDOWN_MS) {
            toast(p, "Vui lòng chờ " + Math.max(1L, (SEND_COOLDOWN_MS - (nowMs - prevSent) + 999L) / 1000L) + "s trước khi gửi thư tiếp!"); return;
        }
        String toName = rawTo == null ? "" : rawTo.trim(), title = sanitizeMailText(rawTitle, MAX_TITLE_LEN, false), content = sanitizeMailText(rawContent, MAX_CONTENT_LEN, true);
        if (toName.isEmpty() || title.isEmpty()) { toast(p, "Vui lòng nhập tên người nhận và chủ đề (1–60 ký tự)!"); return; }
        PlayerAccount target = findAccountByName(toName);
        if (target == null) { toast(p, "Không tìm thấy người nhận \"" + toName + "\"!"); return; }
        if (target.playerId == p.playerId) { toast(p, "Không thể tự gửi thư cho chính mình!"); return; }

        MailboxDataStore.MailRecord created;
        long fee;
        synchronized (MailboxDataStore.MAIL_LOCK) {
            if (!MailboxDataStore.canAcceptInboxMailLocked(target.playerId)) { toast(p, "Hộp thư của đối phương đã đầy!"); return; }
            List<PlayerAccount.ItemInst> attached = new ArrayList<>(refs.size());
            synchronized (p) {
                String err = validateAndCloneAttachmentsLocked(p, refs, attached);
                if (err != null) { toast(p, err); return; }
                if (!MailboxDataStore.prepareInboxSlotLocked(target.playerId)) { toast(p, "Hộp thư của đối phương đã đầy!"); return; }
                fee = attached.isEmpty() ? SEND_FEE_GOLD : MAIL_ATTACH_FEE_GOLD;
                p.gold -= fee;
                for (AttachRef r : refs) {
                    PlayerAccount.ItemInst cur = p.bagItems[r.bagSlot];
                    if (r.quantity >= cur.quantity) p.bagItems[r.bagSlot] = null;
                    else cur.quantity -= r.quantity;
                }
            }
            MailboxDataStore.trimSentOverflowLocked(p.playerId);
            created = buildRecord(MailboxDataStore.nextMailIdLocked(), p.playerId, p.name, target.playerId, target.name, title, content, nowMs, false, attached);
            MailboxDataStore.addMailLocked(created);
        }
        LAST_SEND_AT.put(p.playerId, nowMs);
        PlayerSaveScheduler.requestUrgentSave(p); MailboxDataStore.saveNow(); writeMailAuditLog(created);
        PacketWriter.sendBagItems(p.conn, p); PacketWriter.sendItemShortcuts(p.conn, p);
        if (fee > 0L) PacketWriter.sendCurrencies(p.conn, p);
        sendSent(p);
        toast(p, fee > 0L ? "Đã gửi thư tới " + created.receiverName + " (phí " + (fee / 1_000L) + ".000 Vàng)!" : "Đã gửi thư tới " + created.receiverName + "!");
        if (target.conn != null && target.conn.isConnected()) { sendInbox(target); toast(target, "Bạn có thư mới từ " + created.senderName + "!"); }
    }

    private static String validateAndCloneAttachmentsLocked(PlayerAccount p, List<AttachRef> refs, List<PlayerAccount.ItemInst> out) {
        if (!refs.isEmpty() && p.gold < MAIL_ATTACH_FEE_GOLD) return "Cần 50.000 Vàng phí gửi thư kèm vật phẩm!";
        if (refs.isEmpty() && p.gold < SEND_FEE_GOLD) return "Không đủ Vàng để trả phí gửi thư!";
        boolean[] usedSlots = new boolean[p.bagItems.length];
        for (AttachRef r : refs) {
            if (r.bagSlot < 0 || r.bagSlot >= p.bagItems.length || usedSlots[r.bagSlot] || r.quantity <= 0) return "Danh sách vật phẩm đính kèm không hợp lệ!";
            usedSlots[r.bagSlot] = true;
            PlayerAccount.ItemInst cur = p.bagItems[r.bagSlot];
            if (cur == null || cur.templateId != r.templateId || r.quantity > cur.quantity) return "Vật phẩm trong hành trang đã thay đổi!";
            if (cur.activeTrainingArmor) return "Không thể gửi Giáp Luyện Tập đang kích hoạt!";
            if (ItemTradePolicy.isNonTradable(cur)) return "Vật phẩm bị khóa giao dịch, không thể gửi thư!";
            if (!PlayerTradeExecutor.isStackableItem(cur.templateId) && r.quantity != cur.quantity) return "Số lượng trang bị đính kèm không hợp lệ!";
            out.add(PlayerTradeExecutor.cloneItem(cur, r.quantity));
        }
        return null;
    }

    private static void handleClaimSingle(PlayerAccount p, int mailId, long nowMs) {
        boolean claimed = false;
        boolean[] hasExp = new boolean[1];
        String failToast = null;
        synchronized (MailboxDataStore.MAIL_LOCK) {
            MailboxDataStore.MailRecord m = MailboxDataStore.findByIdLocked(mailId);
            if (m == null || m.receiverId != p.playerId || m.deletedByReceiver) return;
            if (m.claimed) { toast(p, "Thư này đã được nhận trước đó!"); return; }
            synchronized (p) {
                failToast = tryGrantMailItemsLocked(p, m, nowMs, hasExp);
                if (failToast == null) { m.read = true; m.claimed = true; claimed = true; }
            }
        }
        if (failToast != null) { toast(p, failToast); return; }
        if (claimed) {
            syncAfterClaim(p);
            toast(p, hasExp[0] ? "Một số vật phẩm trong thư đã hết hạn sử dụng!" : "Đã nhận vật phẩm từ thư!");
        }
    }

    private static void handleClaimAll(PlayerAccount p, long nowMs) {
        int claimedCount = 0;
        boolean stoppedFull = false;
        boolean[] hasExp = new boolean[1];
        synchronized (MailboxDataStore.MAIL_LOCK) {
            List<MailboxDataStore.MailRecord> inbox = MailboxDataStore.getInbox(p.playerId);
            synchronized (p) {
                for (MailboxDataStore.MailRecord m : inbox) {
                    if (m.claimed || m.items.isEmpty()) continue;
                    if (tryGrantMailItemsLocked(p, m, nowMs, hasExp) != null) { stoppedFull = true; break; }
                    m.read = true; m.claimed = true; claimedCount++;
                }
            }
        }
        if (claimedCount > 0) syncAfterClaim(p);
        if (claimedCount > 0 && stoppedFull) toast(p, "Đã nhận " + claimedCount + " thư, hành trang đã đầy!");
        else if (claimedCount > 0 && !hasExp[0]) toast(p, "Đã nhận toàn bộ vật phẩm từ " + claimedCount + " thư!");
        else if (stoppedFull) toast(p, "Hành trang không đủ chỗ trống để nhận thư!");
        else if (!hasExp[0]) toast(p, "Không có thư nào có vật phẩm để nhận!");
        if (hasExp[0]) toast(p, "Một số vật phẩm trong thư đã hết hạn sử dụng!");
    }

    private static void syncAfterClaim(PlayerAccount p) {
        MailboxDataStore.saveNow(); PlayerSaveScheduler.requestUrgentSave(p);
        PacketWriter.sendBagItems(p.conn, p); PacketWriter.sendCurrencies(p.conn, p);
        PacketWriter.sendItemShortcuts(p.conn, p); sendInbox(p);
    }

    private static void handleDelete(PlayerAccount p, DataInputStream in) throws IOException {
        byte boxType = in.readByte();
        int n = in.readByte() & 0xFF;
        List<Integer> ids = new ArrayList<>(Math.min(n, 64));
        for (int i = 0; i < n; i++) ids.add(in.readInt());
        int skippedUnclaimed = 0, deleted = 0;
        synchronized (MailboxDataStore.MAIL_LOCK) {
            for (int id : ids) {
                MailboxDataStore.MailRecord m = MailboxDataStore.findByIdLocked(id);
                if (m == null) continue;
                if (boxType == 0 && m.receiverId == p.playerId && !m.deletedByReceiver) {
                    if (!m.claimed && !m.items.isEmpty()) { skippedUnclaimed++; continue; }
                    m.deletedByReceiver = true; MailboxDataStore.purgeIfBothDeletedLocked(m); deleted++;
                } else if (boxType == 1 && m.senderId == p.playerId && !m.deletedBySender) {
                    m.deletedBySender = true; MailboxDataStore.purgeIfBothDeletedLocked(m); deleted++;
                }
            }
        }
        if (deleted > 0) MailboxDataStore.markDirty();
        if (boxType == 0) {
            sendInbox(p);
            if (skippedUnclaimed > 0) toast(p, "Không thể xóa thư còn vật phẩm chưa nhận!");
        } else if (boxType == 1) sendSent(p);
    }

    public static boolean sendSystemMail(int targetPlayerId, String title, String content, List<PlayerAccount.ItemInst> items) {
        if (!FeatureFlags.ENABLE_MAILBOX || targetPlayerId <= 0) return false;
        PlayerAccount target = findAccountByPlayerId(targetPlayerId);
        String receiverName = target != null && target.name != null ? target.name : "";
        MailboxDataStore.MailRecord m;
        synchronized (MailboxDataStore.MAIL_LOCK) {
            m = addSystemMailRecordLocked(targetPlayerId, receiverName, title, content, System.currentTimeMillis(), items);
        }
        finishSystemMailOutsideLock(target, m);
        return true;
    }

    static MailboxDataStore.MailRecord addSystemMailRecordLocked(int targetPlayerId, String receiverName,
            String title, String content, long nowMs, List<PlayerAccount.ItemInst> items) {
        List<PlayerAccount.ItemInst> cleanItems = new ArrayList<>();
        if (items != null) {
            for (PlayerAccount.ItemInst it : items) {
                if (cleanItems.size() >= 127) break;
                if (it != null && it.templateId > 0 && DataMain.ITEMS.containsKey(it.templateId)) {
                    cleanItems.add(PlayerTradeExecutor.cloneItem(it, Math.max(1, it.quantity)));
                }
            }
        }
        String cleanTitle = sanitizeMailText(title, MAX_TITLE_LEN, false);
        MailboxDataStore.prepareInboxSlotLocked(targetPlayerId);
        MailboxDataStore.MailRecord m = buildRecord(MailboxDataStore.nextMailIdLocked(), 0, "Hệ thống", targetPlayerId,
            receiverName != null ? receiverName : "", cleanTitle.isEmpty() ? "Thư Hệ Thống" : cleanTitle,
            sanitizeMailText(content, MAX_CONTENT_LEN, true), nowMs, true, cleanItems);
        MailboxDataStore.addMailLocked(m);
        return m;
    }

    static void finishSystemMailOutsideLock(PlayerAccount target, MailboxDataStore.MailRecord m) {
        MailboxDataStore.saveNow(); writeMailAuditLog(m);
        if (target != null && target.conn != null && target.conn.isConnected()) {
            sendInbox(target); toast(target, "Bạn nhận được thư mới từ Hệ thống!");
        }
    }

    private static MailboxDataStore.MailRecord buildRecord(int id, int sid, String sName, int rid, String rName,
            String title, String content, long nowMs, boolean delSender, List<PlayerAccount.ItemInst> items) {
        MailboxDataStore.MailRecord m = new MailboxDataStore.MailRecord();
        m.id = id; m.senderId = sid; m.senderName = sName != null ? sName : "";
        m.receiverId = rid; m.receiverName = rName != null ? rName : "";
        m.title = title; m.content = content; m.createdAtMs = nowMs;
        m.read = false; m.claimed = items.isEmpty(); m.deletedBySender = delSender;
        m.items.addAll(items);
        return m;
    }

    private static String tryGrantMailItemsLocked(PlayerAccount p, MailboxDataStore.MailRecord m, long nowMs, boolean[] hasExpired) {
        long goldAdd = 0L, gemAdd = 0L;
        List<PlayerAccount.ItemInst> bagItems = new ArrayList<>();
        for (PlayerAccount.ItemInst it : m.items) {
            if (it == null || it.templateId <= 0) continue;
            if (RankingTitleRewardManager.isExpired(it, nowMs)) { if (hasExpired != null) hasExpired[0] = true; continue; }
            int qty = Math.max(1, it.quantity);
            if (it.templateId == ITEM_GOLD) goldAdd = safeAdd(goldAdd, qty);
            else if (it.templateId == ITEM_GEM) gemAdd = safeAdd(gemAdd, qty);
            else bagItems.add(it);
        }
        if (!canFitAllInBag(p, bagItems)) return "Hành trang không đủ chỗ trống để nhận thư!";
        p.gold = safeAdd(p.gold, goldAdd); p.gem = safeAdd(p.gem, gemAdd);
        for (PlayerAccount.ItemInst it : bagItems) p.addItemToBag(PlayerTradeExecutor.cloneItem(it, Math.max(1, it.quantity)));
        return null;
    }

    static boolean canFitAllInBag(PlayerAccount p, List<PlayerAccount.ItemInst> items) {
        if (items == null || items.isEmpty()) return true;
        int len = p.bagItems.length;
        int[] simTpl = new int[len]; long[] simQty = new long[len]; boolean[] simLocked = new boolean[len];
        for (int i = 0; i < len; i++) {
            PlayerAccount.ItemInst it = p.bagItems[i];
            if (it != null) { simTpl[i] = it.templateId; simQty[i] = Math.max(1, it.quantity); simLocked[i] = it.locked; }
        }
        for (PlayerAccount.ItemInst in : items) {
            if (in == null || in.templateId <= 0) continue;
            int qty = Math.max(1, in.quantity);
            boolean placed = false;
            if (PlayerTradeExecutor.isStackableItem(in.templateId)) {
                for (int i = 0; i < len; i++) {
                    if (simTpl[i] == in.templateId && simLocked[i] == in.locked && simQty[i] + qty <= Integer.MAX_VALUE) {
                        simQty[i] += qty; placed = true; break;
                    }
                }
            }
            if (!placed) {
                for (int i = 0; i < len; i++) {
                    if (simTpl[i] == 0) { simTpl[i] = in.templateId; simQty[i] = qty; simLocked[i] = in.locked; placed = true; break; }
                }
            }
            if (!placed) return false;
        }
        return true;
    }

    static long safeAdd(long cur, long delta) { return delta <= 0L ? cur : ((Long.MAX_VALUE - cur < delta) ? Long.MAX_VALUE : (cur + delta)); }

    static String sanitizeMailText(String raw, int maxLen, boolean allowNewline) {
        if (raw == null || maxLen <= 0) return "";
        StringBuilder sb = new StringBuilder(Math.min(raw.length(), maxLen));
        for (int i = 0; i < raw.length(); i++) {
            char ch = raw.charAt(i);
            if (ch == '[') ch = '(';
            else if (ch == ']') ch = ')';
            else if (ch == '\r') continue;
            else if (ch == '\n') { if (!allowNewline) ch = ' '; }
            else if (ch == '\t') ch = ' ';
            else if (ch < 0x20 || ch == 0x7F) continue;
            sb.append(ch);
        }
        String t = sb.toString().trim();
        return t.length() > maxLen ? t.substring(0, maxLen) : t;
    }

    private static PlayerAccount findAccountByName(String cleanName) {
        for (PlayerAccount a : PlayerAccount.ACCOUNTS.values()) if (a != null && a.hasCharacter && !a.isBoss && a.name != null && a.name.trim().equalsIgnoreCase(cleanName)) return a;
        return null;
    }

    private static PlayerAccount findAccountByPlayerId(int pid) {
        for (PlayerAccount a : PlayerAccount.ACCOUNTS.values()) if (a != null && a.hasCharacter && !a.isBoss && a.playerId == pid) return a;
        return null;
    }

    private static void writeMailAuditLog(MailboxDataStore.MailRecord m) {
        Path logFile = MailboxDataStore.resolveAuditLogPath();
        if (logFile == null || m == null) return;
        StringBuilder items = new StringBuilder("[");
        for (int i = 0; i < m.items.size(); i++) {
            if (i > 0) items.append(',');
            items.append(m.items.get(i).templateId).append('x').append(m.items.get(i).quantity);
        }
        String line = "[" + Instant.now() + "] mail#" + m.id + " from=" + m.senderId + "(" + m.senderName.replace('\n', ' ')
            + ") to=" + m.receiverId + "(" + m.receiverName.replace('\n', ' ') + ") title=" + m.title.replace('\n', ' ')
            + " items=" + items + "]" + System.lineSeparator();
        AsyncStoreIoExecutor.enqueueOrdered(() -> {
            try {
                if (logFile.getParent() != null) Files.createDirectories(logFile.getParent());
                Files.write(logFile, line.getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.APPEND);
            } catch (Throwable t) { System.err.println("[MailboxManager] Audit log error: " + t); }
        });
    }

    private static void toast(PlayerAccount p, String msg) {
        if (p != null && p.conn != null && p.conn.isConnected() && msg != null && !msg.isEmpty()) PacketWriter.sendToast(p.conn, msg);
    }

    static void resetCooldownsForTest() { LAST_SEND_AT.clear(); }
}
