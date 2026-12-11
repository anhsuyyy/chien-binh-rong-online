package tlr.server;

import java.util.Iterator;
import java.util.concurrent.ConcurrentHashMap;

import static tlr.server.ClanDataStore.*;

/**
 * Chat Bang hội, Nhật ký Thông báo Bang (<= 30 dòng) & Xin/Cho Đậu thần (<= 400 dòng):
 *  - Xin đậu: cooldown 5 phút/lượt theo playerId (chống thoát/vào lại reset), xin tối đa 5 đậu/lượt.
 *  - Cho đậu: lấy 1 Đậu thần từ hành trang (hoặc thu hoạch 1 hạt từ Cây đậu thần nếu có), +2 cống hiến cho người cho.
 */
public final class ClanChatBeanService {
    public static final long BEAN_REQUEST_COOLDOWN_MS = 5L * 60_000L;
    public static final long BEAN_REQUEST_TTL_MS = 30L * 60_000L;
    public static final int MAX_BEANS_PER_REQUEST = 5;
    public static final int DONATE_BEAN_CONTRIBUTION = 2;
    private static final long MAGIC_TREE_UNIT_MS = 60_000L;
    private static final int MAGIC_TREE_MAX_PEAS = 5;
    private static final ConcurrentHashMap<Integer, Long> LAST_BEAN_REQUEST_AT_MS = new ConcurrentHashMap<>();

    private ClanChatBeanService() {}

    static void resetCooldownsForTest() { LAST_BEAN_REQUEST_AT_MS.clear(); }

    static void appendNoticeLocked(ClanRecord c, String text) {
        if (c == null || text == null || text.trim().isEmpty()) return;
        c.notices.addFirst(text.trim());
        while (c.notices.size() > MAX_NOTICES) {
            c.notices.removeLast();
        }
    }

    static void appendChatLocked(ClanRecord c, int senderId, String senderName, String msg, long nowMs) {
        if (c == null || msg == null || msg.trim().isEmpty()) return;
        c.chatHistory.addLast(new ChatEntry(senderId, senderName != null ? senderName : "", msg.trim(), nowMs));
        while (c.chatHistory.size() > MAX_CHAT_HISTORY) {
            c.chatHistory.removeFirst();
        }
    }

    public static void handleClanChat(PlayerAccount p, String rawText) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || p == null || !p.hasCharacter) return;
        String clean = ServerRateLimiter.sanitizeChatText(rawText, 160);
        if (clean.isEmpty()) return;

        ClanRecord c;
        synchronized (CLAN_LOCK) {
            c = ClanManager.getPlayerClanLocked(p);
            if (c == null) {
                PacketWriter.sendToast(p.conn, "Bạn chưa gia nhập bang hội!");
                return;
            }
            appendChatLocked(c, p.playerId, p.name, clean, System.currentTimeMillis());
        }
        ClanPacketWriter.broadcastChatHistory(c);
    }

    public static void requestBean(PlayerAccount p, int requestedCount) {
        requestBeanAt(p, requestedCount, System.currentTimeMillis());
    }

    static void requestBeanAt(PlayerAccount p, int requestedCount, long nowMs) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || p == null || !p.hasCharacter) return;
        int count = Math.max(1, Math.min(MAX_BEANS_PER_REQUEST, requestedCount <= 0 ? MAX_BEANS_PER_REQUEST : requestedCount));
        ClanRecord c;
        String clanJson;
        synchronized (CLAN_LOCK) {
            c = ClanManager.getPlayerClanLocked(p);
            if (c == null) {
                PacketWriter.sendToast(p.conn, "Bạn chưa gia nhập bang hội!");
                return;
            }
            cleanupExpiredBeansLocked(c, nowMs);
            ClanMember m = c.findMember(p.playerId);
            if (m == null) return;
            long lastReq = Math.max(m.lastBeanRequestMs, LAST_BEAN_REQUEST_AT_MS.getOrDefault(p.playerId, 0L));
            if (lastReq > 0L && (nowMs - lastReq) < BEAN_REQUEST_COOLDOWN_MS) {
                long remSec = Math.max(1L, (BEAN_REQUEST_COOLDOWN_MS - (nowMs - lastReq) + 999L) / 1000L);
                PacketWriter.sendToast(p.conn, "Vui lòng chờ " + remSec + " giây nữa để xin đậu tiếp!");
                return;
            }
            c.beanRequests.removeIf(br -> br.requesterId == p.playerId);
            ClanBeanRequest req = new ClanBeanRequest();
            req.requestId = ClanDataStore.nextBeanRequestId();
            req.requesterId = p.playerId;
            req.requesterName = p.name;
            req.requestedCount = count;
            req.receivedCount = 0;
            req.createdAtMs = nowMs;
            req.expiresAtMs = nowMs + BEAN_REQUEST_TTL_MS;
            c.beanRequests.add(req);
            m.lastBeanRequestMs = nowMs;
            LAST_BEAN_REQUEST_AT_MS.put(p.playerId, nowMs);
            appendNoticeLocked(c, p.name + " đang xin " + count + " Đậu thần!");
            appendChatLocked(c, 0, "BANG HỘI", p.name + " đang xin " + count + " Đậu thần!", nowMs);
            clanJson = ClanDataStore.snapshotClanJsonLocked(c);
        }
        ClanDataStore.writeClanJsonAsyncOrDirect(c.id, clanJson);
        PacketWriter.sendToast(p.conn, "Đã gửi lời xin " + count + " Đậu thần tới bang hội!");
        ClanPacketWriter.broadcastNotices(c);
        ClanPacketWriter.broadcastChatHistory(c);
        ClanPacketWriter.broadcastBeanRequests(c);
    }

    public static void donateBean(PlayerAccount donor, int requesterId) {
        donateBeanAt(donor, requesterId, System.currentTimeMillis());
    }

    static void donateBeanAt(PlayerAccount donor, int requesterId, long nowMs) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || donor == null || !donor.hasCharacter || PlayerTradeManager.rejectIfTrading(donor)) return;
        if (requesterId <= 0 || donor.playerId == requesterId) {
            PacketWriter.sendToast(donor.conn, "Không thể tự cho đậu chính mình!");
            return;
        }
        PlayerAccount receiver = PlayerTradeExecutor.findOnlinePlayer(requesterId);
        if (!ClanPacketWriter.isOnline(receiver)) {
            PacketWriter.sendToast(donor.conn, "Thành viên xin đậu hiện không trực tuyến!");
            return;
        }
        if (FeatureFlags.ENABLE_PLAYER_TRADE && PlayerTradeManager.isInActiveTrade(receiver.playerId)) {
            PacketWriter.sendToast(donor.conn, "Người nhận đang giao dịch, không thể cho đậu lúc này!");
            return;
        }

        PlayerAccount firstLock = donor.playerId < receiver.playerId ? donor : receiver;
        PlayerAccount secondLock = donor.playerId < receiver.playerId ? receiver : donor;
        ClanRecord c;
        String clanJson;
        boolean leveledUp = false;
        synchronized (CLAN_LOCK) {
            c = ClanManager.getPlayerClanLocked(donor);
            if (c == null || receiver.clanId != c.id || c.findMember(receiver.playerId) == null) {
                PacketWriter.sendToast(donor.conn, "Cả hai phải cùng một bang hội!");
                return;
            }
            cleanupExpiredBeansLocked(c, nowMs);
            ClanBeanRequest targetReq = null;
            for (ClanBeanRequest br : c.beanRequests) {
                if (br.requesterId == requesterId) {
                    targetReq = br;
                    break;
                }
            }
            if (targetReq == null || targetReq.receivedCount >= targetReq.requestedCount) {
                PacketWriter.sendToast(donor.conn, "Yêu cầu xin đậu này đã hoàn tất hoặc hết hạn!");
                return;
            }

            synchronized (firstLock) {
                synchronized (secondLock) {
                    int nextBeanTpl = peekNextBeanTemplateLocked(donor, nowMs);
                    if (nextBeanTpl <= 0) {
                        PacketWriter.sendToast(donor.conn, "Bạn không có Đậu thần trong hành trang hoặc trên Cây đậu!");
                        return;
                    }
                    if (!receiver.canFitInBag(nextBeanTpl)) {
                        PacketWriter.sendToast(donor.conn, "Hành trang của " + receiver.name + " đã đầy!");
                        return;
                    }
                    long prevHarvestMs = donor.magicTreeLastHarvestMs;
                    int[] takeInfo = takeOneBeanFromBagOrTreeLocked(donor, nowMs);
                    int donatedBeanTplId = takeInfo[0];
                    if (donatedBeanTplId <= 0) {
                        PacketWriter.sendToast(donor.conn, "Bạn không có Đậu thần trong hành trang hoặc trên Cây đậu!");
                        return;
                    }
                    if (receiver.addItemToBag(new PlayerAccount.ItemInst(donatedBeanTplId, 1)) < 0) {
                        if (takeInfo[1] == 1) donor.magicTreeLastHarvestMs = prevHarvestMs;
                        else donor.addItemToBag(new PlayerAccount.ItemInst(donatedBeanTplId, 1));
                        PacketWriter.sendToast(donor.conn, "Hành trang của " + receiver.name + " đã đầy!");
                        return;
                    }
                    targetReq.receivedCount++;
                    if (targetReq.receivedCount >= targetReq.requestedCount) {
                        c.beanRequests.remove(targetReq);
                    }
                    ClanMember dm = c.findMember(donor.playerId);
                    if (dm != null) dm.contribution += DONATE_BEAN_CONTRIBUTION;
                    c.contributionPoints += DONATE_BEAN_CONTRIBUTION;
                    leveledUp = ClanManager.checkLevelUpLocked(c);
                    appendNoticeLocked(c, donor.name + " đã cho " + receiver.name + " 1 Đậu thần (+" + DONATE_BEAN_CONTRIBUTION + " CH).");
                    appendChatLocked(c, 0, "BANG HỘI", donor.name + " đã tặng " + receiver.name + " 1 Đậu thần!", nowMs);
                    clanJson = ClanDataStore.snapshotClanJsonLocked(c);
                }
            }
        }
        donor.saveNow();
        receiver.saveNow();
        ClanDataStore.writeClanJsonAsyncOrDirect(c.id, clanJson);
        PacketWriter.sendBagItems(donor.conn, donor);
        PacketWriter.sendItemShortcuts(donor.conn, donor);
        PacketWriter.sendBagItems(receiver.conn, receiver);
        PacketWriter.sendItemShortcuts(receiver.conn, receiver);
        PacketWriter.sendToast(donor.conn, "Đã cho " + receiver.name + " 1 Đậu thần (+" + DONATE_BEAN_CONTRIBUTION + " điểm cống hiến)!");
        PacketWriter.sendToast(receiver.conn, donor.name + " vừa tặng bạn 1 Đậu thần!");
        ClanPacketWriter.broadcastNotices(c);
        ClanPacketWriter.broadcastChatHistory(c);
        ClanPacketWriter.broadcastBeanRequests(c);
        if (leveledUp) ClanPacketWriter.broadcastMyClan(c);
        else ClanPacketWriter.sendMyClan(donor, c);
    }

    private static int peekNextBeanTemplateLocked(PlayerAccount donor, long nowMs) {
        if (donor.bagItems != null) {
            for (PlayerAccount.ItemInst it : donor.bagItems) {
                if (it == null || it.quantity <= 0) continue;
                DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(it.templateId);
                if (tpl != null && tpl.type == 14) return it.templateId;
            }
        }
        long elapsed = Math.max(0L, nowMs - donor.magicTreeLastHarvestMs);
        int ready = (int) Math.min(MAGIC_TREE_MAX_PEAS, elapsed / MAGIC_TREE_UNIT_MS);
        return ready >= 1 ? 193 : -1;
    }

    private static int[] takeOneBeanFromBagOrTreeLocked(PlayerAccount donor, long nowMs) {
        if (donor.bagItems != null) {
            for (int i = 0; i < donor.bagItems.length; i++) {
                PlayerAccount.ItemInst it = donor.bagItems[i];
                if (it == null || it.quantity <= 0) continue;
                DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(it.templateId);
                if (tpl != null && tpl.type == 14) {
                    int tid = it.templateId;
                    it.quantity--;
                    if (it.quantity <= 0) donor.bagItems[i] = null;
                    return new int[]{tid, 0};
                }
            }
        }
        long elapsed = Math.max(0L, nowMs - donor.magicTreeLastHarvestMs);
        int ready = (int) Math.min(MAGIC_TREE_MAX_PEAS, elapsed / MAGIC_TREE_UNIT_MS);
        if (ready >= 1) {
            long base = nowMs - (long) ready * MAGIC_TREE_UNIT_MS;
            donor.magicTreeLastHarvestMs = base + MAGIC_TREE_UNIT_MS;
            return new int[]{193, 1}; // Đậu thần cấp 1 từ Cây đậu
        }
        return new int[]{-1, 0};
    }

    private static void cleanupExpiredBeansLocked(ClanRecord c, long nowMs) {
        for (Iterator<ClanBeanRequest> it = c.beanRequests.iterator(); it.hasNext(); ) {
            ClanBeanRequest br = it.next();
            if (br.receivedCount >= br.requestedCount || (br.expiresAtMs > 0L && nowMs >= br.expiresAtMs)) {
                it.remove();
            }
        }
    }
}
