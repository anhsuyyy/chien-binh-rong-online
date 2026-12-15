package tlr.server;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Trao & gia hạn Danh hiệu leo Top BXH (HSD 30 ngày) và thu hồi vật phẩm hết hạn (<= 350 dòng):
 *  - Chốt tự động 1 lần/ngày theo múi giờ Asia/Ho_Chi_Minh (và thủ công qua /chotbxh).
 *  - Chống spam thư: gia hạn trực tiếp trên người/túi/rương hoặc thư chưa claim; không nhân bản.
 *  - Quy ước khóa: PAYOUT_LOCK -> MailboxDataStore.MAIL_LOCK -> PlayerAccount (khớp MailboxManager, không deadlock).
 */
public final class RankingTitleRewardManager {
    public static final long TITLE_DURATION_MS = 30L * 86_400_000L;
    public static final long TICK_INTERVAL_MS = 60_000L;
    public static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    static final class RewardRule {
        final int rankId, topLimit, titleTemplateId;
        final long minScore;
        final String boardName, titleName;

        RewardRule(int rankId, String boardName, int topLimit, long minScore, int titleTemplateId, String titleName) {
            this.rankId = rankId; this.boardName = boardName; this.topLimit = topLimit;
            this.minScore = minScore; this.titleTemplateId = titleTemplateId; this.titleName = titleName;
        }
    }

    static final class PayoutResult {
        final int newGrants, extended;
        final boolean executed;
        PayoutResult(int newGrants, int extended, boolean executed) {
            this.newGrants = newGrants; this.extended = extended; this.executed = executed;
        }
    }

    private static final RewardRule[] RULES = {
        new RewardRule(InGameRankingManager.RANK_LEVEL, "Cấp độ", 3, 1L, 383, "Danh hiệu Thống lĩnh"),
        new RewardRule(InGameRankingManager.RANK_GOLD, "Phú hộ", 3, 1L, 385, "Danh hiệu Đại gia")
    };

    private static final Object STATE_LOCK = new Object();
    private static final Object IO_LOCK = new Object();
    private static final Object PAYOUT_LOCK = new Object();

    private static String lastAutoPayoutDate = "";
    private static long lastPayoutMs = 0L;
    private static volatile boolean autoPayoutEnabled = true;
    private static volatile long lastTickAtMs = 0L;
    private static volatile Path overrideStorePath = null;
    private static volatile boolean ramOnlyTestMode = false;
    private static long saveSeq = 0L, lastWrittenSeq = 0L;
    private static final AtomicReference<StateSnap> LATEST_SNAP = new AtomicReference<>();

    private static final class StateSnap {
        final Path path; final long seq; final String json;
        StateSnap(Path path, long seq, String json) { this.path = path; this.seq = seq; this.json = json; }
    }

    private RankingTitleRewardManager() {}

    public static boolean isExpired(PlayerAccount.ItemInst it, long nowMs) {
        return it != null && it.expireMs > 0L && nowMs >= it.expireMs;
    }

    private static String vnDateStr(long epochMs) {
        return Instant.ofEpochMilli(epochMs).atZone(VN_ZONE).toLocalDate().toString();
    }

    private static Path resolveStorePath() {
        if (overrideStorePath != null) return overrideStorePath;
        if (ramOnlyTestMode || !PlayerAccount.hasSaveDir()) return null;
        return TlrServerMain.resolveDataFile("ranking_title_payout.json");
    }

    static void setStorageFileForTest(Path path) {
        AsyncStoreIoExecutor.flushAllSync(3000L);
        synchronized (STATE_LOCK) {
            overrideStorePath = path;
            ramOnlyTestMode = (path == null);
            lastAutoPayoutDate = ""; lastPayoutMs = 0L; lastTickAtMs = 0L; autoPayoutEnabled = true;
            saveSeq = 0L; lastWrittenSeq = 0L; LATEST_SNAP.set(null);
        }
    }

    static String getLastAutoPayoutDateForTest() { synchronized (STATE_LOCK) { return lastAutoPayoutDate; } }
    static long getLastPayoutMsForTest() { synchronized (STATE_LOCK) { return lastPayoutMs; } }

    public static void load() {
        AsyncStoreIoExecutor.flushAllSync(3000L);
        Path path = resolveStorePath();
        String loadedDate = ""; long loadedMs = 0L; boolean loadedAuto = true;
        if (path != null) {
            synchronized (IO_LOCK) {
                if (Files.exists(path)) {
                    try {
                        String raw = Files.readString(path, StandardCharsets.UTF_8);
                        JsonValue r = (raw != null && !raw.trim().isEmpty()) ? new JsonReader().parse(raw) : null;
                        if (r != null) {
                            loadedDate = r.getString("lastAutoPayoutDate", "");
                            loadedMs = r.getLong("lastPayoutMs", 0L);
                            loadedAuto = r.getBoolean("autoPayoutEnabled", true);
                        }
                    } catch (Exception e) {
                        System.err.println("[RankingTitleRewardManager] Failed to load state: " + e.getMessage());
                    }
                }
            }
        }
        synchronized (STATE_LOCK) {
            lastAutoPayoutDate = loadedDate != null ? loadedDate : "";
            lastPayoutMs = loadedMs;
            autoPayoutEnabled = loadedAuto;
        }
    }

    private static void saveStateSnapshot(String dateStr, long payoutMs, boolean enabled, long seq) {
        Path path = resolveStorePath();
        if (path == null) return;
        String json = "{\n  \"lastAutoPayoutDate\": " + PlayerAccount.q(dateStr != null ? dateStr : "")
            + ",\n  \"lastPayoutMs\": " + payoutMs + ",\n  \"autoPayoutEnabled\": " + enabled + "\n}\n";
        LATEST_SNAP.accumulateAndGet(new StateSnap(path, seq, json), (c, n) -> (c == null || n.seq > c.seq) ? n : c);
        AsyncStoreIoExecutor.enqueueCoalesced("ranking_title", RankingTitleRewardManager::flushLatestSnap);
    }

    private static void flushLatestSnap() {
        StateSnap snap = LATEST_SNAP.get();
        if (snap == null || snap.path == null) return;
        synchronized (IO_LOCK) {
            if (snap.seq <= lastWrittenSeq) return;
            lastWrittenSeq = snap.seq;
            try { PlayerSaveScheduler.writeAtomicUtf8(snap.path, snap.json); }
            catch (Exception e) { System.err.println("[RankingTitleRewardManager] Failed to save state: " + e.getMessage()); }
        }
    }

    public static void tick(long nowMs) {
        try {
            if (lastTickAtMs > 0L && nowMs >= lastTickAtMs && (nowMs - lastTickAtMs) < TICK_INTERVAL_MS) return;
            lastTickAtMs = nowMs;

            if (FeatureFlags.ENABLE_TITLES_WINGS && FeatureFlags.ENABLE_IN_GAME_RANKINGS && FeatureFlags.ENABLE_MAILBOX) {
                String today = vnDateStr(nowMs);
                boolean shouldPayout;
                synchronized (STATE_LOCK) { shouldPayout = autoPayoutEnabled && !today.equals(lastAutoPayoutDate); }
                if (shouldPayout && hasAnyValidCharacter()) runDailyPayout(nowMs, false);
            }
            for (PlayerAccount p : PlayerAccount.ACCOUNTS.values()) {
                if (p != null && p.hasCharacter && !p.isBoss && p.conn != null && p.conn.isConnected()) {
                    purgeExpiredItems(p, nowMs, true);
                }
            }
        } catch (Throwable t) {
            System.err.println("[RankingTitle] tick error: " + t.getMessage());
        }
    }

    static PayoutResult runDailyPayout(long nowMs, boolean manual) {
        if (!FeatureFlags.ENABLE_TITLES_WINGS || !FeatureFlags.ENABLE_IN_GAME_RANKINGS || !FeatureFlags.ENABLE_MAILBOX) {
            return new PayoutResult(0, 0, false);
        }
        synchronized (PAYOUT_LOCK) {
            String today = vnDateStr(nowMs), snapDate; long snapMs, snapSeq; boolean snapAuto;
            synchronized (STATE_LOCK) {
                if (!manual && (!autoPayoutEnabled || today.equals(lastAutoPayoutDate))) return new PayoutResult(0, 0, false);
                if (!manual) lastAutoPayoutDate = today;
                lastPayoutMs = nowMs;
                snapDate = lastAutoPayoutDate; snapMs = lastPayoutMs; snapAuto = autoPayoutEnabled; snapSeq = ++saveSeq;
            }
            saveStateSnapshot(snapDate, snapMs, snapAuto, snapSeq);

            InGameRankingManager.invalidateCacheForTest();
            long newExpireMs = nowMs + TITLE_DURATION_MS;
            int newGrants = 0, extended = 0;

            for (RewardRule rule : RULES) {
                List<InGameRankingManager.RankEntry> top = InGameRankingManager.getTopList(rule.rankId, nowMs);
                int limit = Math.min(rule.topLimit, top.size());
                for (int i = 0; i < limit; i++) {
                    InGameRankingManager.RankEntry entry = top.get(i);
                    if (entry.sortPrimary < rule.minScore) continue;
                    PlayerAccount acc = findAccountByPlayerId(entry.playerId);
                    if (acc == null || !acc.hasCharacter || acc.isBoss) continue;

                    purgeExpiredItems(acc, nowMs, true);

                    int action; // 0=newMail, 1=body, 2=bag, 3=box, 4=mailExt, 5=permanent/noChange
                    MailboxDataStore.MailRecord createdMail = null;
                    synchronized (MailboxDataStore.MAIL_LOCK) {
                        synchronized (acc) {
                            action = extendAccountOrMailLocked(acc, rule.titleTemplateId, newExpireMs, nowMs);
                            if (action == 0) {
                                PlayerAccount.ItemInst rewardItem = new PlayerAccount.ItemInst(rule.titleTemplateId, 1);
                                TitleWingEquipManager.populateOptions(rewardItem);
                                rewardItem.locked = true;
                                rewardItem.expireMs = newExpireMs;
                                String title = "Thưởng Top " + entry.rank + " BXH " + rule.boardName;
                                String content = "Chúc mừng bạn đạt Top " + entry.rank + " BXH " + rule.boardName
                                    + "! Nhận " + rule.titleName + " (HSD 30 ngày).";
                                createdMail = MailboxManager.addSystemMailRecordLocked(
                                    acc.playerId, acc.name, title, content, nowMs, Collections.singletonList(rewardItem));
                            }
                        }
                    }
                    if (action >= 1 && action <= 3) {
                        acc.save();
                        if (acc.conn != null && acc.conn.isConnected()) {
                            if (action == 1) PacketWriter.sendBodyItems(acc.conn, acc);
                            else if (action == 2) PacketWriter.sendBagItems(acc.conn, acc);
                            else PacketWriter.sendBoxItems(acc.conn, acc);
                            sendExtendToast(acc, entry.rank, rule.boardName);
                        }
                        extended++;
                    } else if (action == 4) {
                        MailboxDataStore.saveNow();
                        if (acc.conn != null && acc.conn.isConnected()) {
                            MailboxManager.sendInbox(acc);
                            sendExtendToast(acc, entry.rank, rule.boardName);
                        }
                        extended++;
                    } else if (action == 0 && createdMail != null) {
                        MailboxManager.finishSystemMailOutsideLock(acc, createdMail);
                        newGrants++;
                    }
                }
            }
            return new PayoutResult(newGrants, extended, true);
        }
    }

    private static void sendExtendToast(PlayerAccount acc, int rank, String boardName) {
        PacketWriter.sendToast(acc.conn, "Danh hiệu Top " + rank + " BXH " + boardName + " của bạn đã được gia hạn thêm 30 ngày!");
    }

    public static void handleAdminForcePayout(PlayerAccount p) {
        if (p == null) return;
        if (!FeatureFlags.ENABLE_TITLES_WINGS || !FeatureFlags.ENABLE_IN_GAME_RANKINGS || !FeatureFlags.ENABLE_MAILBOX) {
            if (p.conn != null && p.conn.isConnected()) PacketWriter.sendToast(p.conn, "Tính năng Danh hiệu / BXH / Hòm thư hiện đang tắt!");
            return;
        }
        PayoutResult res = runDailyPayout(System.currentTimeMillis(), true);
        if (p.conn != null && p.conn.isConnected()) {
            PacketWriter.sendToast(p.conn, "Đã chốt Danh hiệu Top BXH: trao mới " + res.newGrants + ", gia hạn " + res.extended + "!");
        }
    }

    public static boolean purgeExpiredItems(PlayerAccount p, long nowMs, boolean notifyClient) {
        if (p == null || p.isBoss) return false;
        boolean bodyChanged, bagChanged, boxChanged, petBodyChanged;
        List<Integer> changedExtraSlots = new ArrayList<>(3);
        String[] firstName = new String[1];
        int[] expiredCount = new int[1];

        synchronized (p) {
            bodyChanged = purgeArray(p.bodyItems, nowMs, changedExtraSlots, firstName, expiredCount);
            bagChanged = purgeArray(p.bagItems, nowMs, null, firstName, expiredCount);
            boxChanged = purgeArray(p.boxItems, nowMs, null, firstName, expiredCount);
            petBodyChanged = (p.pet != null) && purgeArray(p.pet.bodyItems, nowMs, null, firstName, expiredCount);
            if (bodyChanged || petBodyChanged) p.recalcStats(false);
        }
        if (!bodyChanged && !bagChanged && !boxChanged && !petBodyChanged) return false;
        p.save();

        if (notifyClient && p.conn != null && p.conn.isConnected()) {
            if (bodyChanged) {
                PacketWriter.sendBodyItems(p.conn, p);
                PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
                GameWorld.ZoneInstance z = (GameWorld.ZONES != null) ? GameWorld.getZoneIfPresent(p.mapId, p.zoneId) : null;
                if (z != null) GameWorld.broadcastAppearance(z, p);
                for (int slot : changedExtraSlots) TitleWingEquipManager.broadcastLiveSlotChange(p, slot);
            }
            if (bagChanged) { PacketWriter.sendBagItems(p.conn, p); PacketWriter.sendItemShortcuts(p.conn, p); }
            if (boxChanged) PacketWriter.sendBoxItems(p.conn, p);
            if (petBodyChanged && FeatureFlags.ENABLE_PETS && p.pet != null && p.pet.exists) PetManager.sendPetFullInfo(p.conn, p);
            String toast = (expiredCount[0] == 1 && firstName[0] != null)
                ? (firstName[0] + " đã hết hạn sử dụng!") : "Một số vật phẩm đã hết hạn sử dụng!";
            PacketWriter.sendToast(p.conn, toast);
        }
        return true;
    }

    private static boolean purgeArray(PlayerAccount.ItemInst[] arr, long nowMs, List<Integer> extraSlots, String[] firstName, int[] count) {
        if (arr == null) return false;
        boolean changed = false;
        for (int i = 0; i < arr.length; i++) {
            PlayerAccount.ItemInst it = arr[i];
            if (!isExpired(it, nowMs)) continue;
            if (firstName[0] == null) firstName[0] = resolveItemName(it.templateId);
            count[0]++;
            arr[i] = null;
            changed = true;
            if (extraSlots != null && TitleWingEquipManager.isSupportedSlot(i)) extraSlots.add(i);
        }
        return changed;
    }

    private static int extendAccountOrMailLocked(PlayerAccount acc, int templateId, long newExpireMs, long nowMs) {
        if (hasPermanentInArray(acc.bodyItems, templateId) || hasPermanentInArray(acc.bagItems, templateId)
                || hasPermanentInArray(acc.boxItems, templateId)
                || MailboxDataStore.hasPermanentUnclaimedMailItemLocked(acc.playerId, templateId)) {
            return 5; // Vĩnh viễn: không ghi đè expireMs, không gia hạn/gửi thêm thư
        }
        int rBody = extendInArray(acc.bodyItems, templateId, newExpireMs, nowMs);
        if (rBody == 1) return 1;
        int rBag = extendInArray(acc.bagItems, templateId, newExpireMs, nowMs);
        if (rBag == 1) return 2;
        int rBox = extendInArray(acc.boxItems, templateId, newExpireMs, nowMs);
        if (rBox == 1) return 3;
        if (rBody == 2 || rBag == 2 || rBox == 2) return 5;
        int mailRes = MailboxDataStore.extendUnclaimedMailItemExpiryLocked(acc.playerId, templateId, newExpireMs, nowMs);
        return mailRes == 1 ? 4 : (mailRes == 2 ? 5 : 0);
    }

    private static boolean hasPermanentInArray(PlayerAccount.ItemInst[] arr, int templateId) {
        if (arr == null) return false;
        for (PlayerAccount.ItemInst it : arr) {
            if (it != null && it.templateId == templateId && it.expireMs <= 0L) return true;
        }
        return false;
    }

    /** Trả: 0=không có món còn hạn, 1=đã gia hạn (expireMs tăng), 2=đã đủ hạn (>= newExpireMs). */
    private static int extendInArray(PlayerAccount.ItemInst[] arr, int templateId, long newExpireMs, long nowMs) {
        if (arr == null) return 0;
        boolean hasValid = false;
        for (PlayerAccount.ItemInst it : arr) {
            if (it != null && it.templateId == templateId && it.expireMs > 0L && nowMs < it.expireMs) {
                hasValid = true;
                if (newExpireMs > it.expireMs) {
                    it.expireMs = newExpireMs;
                    return 1;
                }
            }
        }
        return hasValid ? 2 : 0;
    }

    private static boolean hasAnyValidCharacter() {
        for (PlayerAccount acc : PlayerAccount.ACCOUNTS.values()) {
            if (acc != null && acc.hasCharacter && !acc.isBoss && acc.playerId > 0
                    && acc.name != null && !acc.name.trim().isEmpty()) return true;
        }
        return false;
    }

    private static PlayerAccount findAccountByPlayerId(int pid) {
        for (PlayerAccount acc : PlayerAccount.ACCOUNTS.values()) {
            if (acc != null && acc.hasCharacter && !acc.isBoss && acc.playerId == pid) return acc;
        }
        return null;
    }

    private static String resolveItemName(int templateId) {
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(templateId);
        return (tpl != null && tpl.name != null && !tpl.name.isEmpty()) ? tpl.name : ("Vật phẩm #" + templateId);
    }
}
