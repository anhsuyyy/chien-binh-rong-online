package tlr.server;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Lưu trữ dữ liệu Hòm Thư & Vật phẩm đính kèm (Server/data/mailbox/mail_store.json, <= 390 dòng):
 *  - Quy ước khóa: luôn khóa MAIL_LOCK trước synchronized (PlayerAccount).
 *  - Serialize đầy đủ ItemInst (templateId, quantity, expireMs, locked, options, baseOpts, socketStones, socketSouls).
 */
public final class MailboxDataStore {
    public static final int MAX_MAIL_PER_BOX = 50;
    public static final long FLUSH_INTERVAL_MS = 2500L;

    static final Object MAIL_LOCK = new Object();
    private static final Object IO_LOCK = new Object();
    private static final LinkedHashMap<Integer, MailRecord> MAILS_BY_ID = new LinkedHashMap<>();
    private static final AtomicInteger NEXT_MAIL_ID = new AtomicInteger(1);

    private static Path overrideStorageFile = null;
    private static volatile boolean ramOnlyTestMode = false;
    private static volatile boolean dirty = false;
    private static volatile long lastFlushAtMs = 0L;
    private static long saveSeq = 0L, lastWrittenSeq = 0L;
    private static final AtomicReference<Snapshot> LATEST_SNAP = new AtomicReference<>();
    private static final class Snapshot {
        final Path path; final long seq; final String json;
        Snapshot(Path path, long seq, String json) { this.path = path; this.seq = seq; this.json = json; }
    }

    private MailboxDataStore() {}

    public static final class MailRecord {
        public int id;
        public int senderId;
        public String senderName = "";
        public int receiverId;
        public String receiverName = "";
        public String title = "";
        public String content = "";
        public long createdAtMs;
        public boolean read;
        public boolean claimed;
        public boolean deletedBySender;
        public boolean deletedByReceiver;
        public final List<PlayerAccount.ItemInst> items = new ArrayList<>();
    }

    public static void setStorageFileForTest(Path file) {
        AsyncStoreIoExecutor.flushAllSync(3000L);
        synchronized (MAIL_LOCK) {
            overrideStorageFile = file; ramOnlyTestMode = (file == null);
            MAILS_BY_ID.clear(); NEXT_MAIL_ID.set(1);
            dirty = false; lastFlushAtMs = 0L; saveSeq = 0L; lastWrittenSeq = 0L; LATEST_SNAP.set(null);
        }
    }

    static boolean isTestEnvironment() {
        return ramOnlyTestMode || overrideStorageFile != null || !PlayerAccount.hasSaveDir();
    }

    static Path resolveAuditLogPath() {
        if (overrideStorageFile != null && overrideStorageFile.getParent() != null) {
            return overrideStorageFile.getParent().resolve("mail_audit.log");
        }
        if (ramOnlyTestMode || !PlayerAccount.hasSaveDir()) return null;
        return TlrServerMain.resolveDataFile("logs/mail_audit.log");
    }

    private static Path resolveStorageFile() {
        if (ramOnlyTestMode) return null;
        if (overrideStorageFile != null) return overrideStorageFile;
        if (!PlayerAccount.hasSaveDir()) return null;
        return TlrServerMain.resolveDataFile("mailbox/mail_store.json");
    }

    static int nextMailIdLocked() { return NEXT_MAIL_ID.getAndIncrement(); }

    public static void load() {
        AsyncStoreIoExecutor.flushAllSync(3000L);
        synchronized (MAIL_LOCK) {
            MAILS_BY_ID.clear();
            dirty = false;
            Path file = resolveStorageFile();
            if (file == null || !Files.exists(file)) return;
            try {
                String raw = Files.readString(file, StandardCharsets.UTF_8);
                if (raw == null || raw.trim().isEmpty()) return;
                JsonValue root = new JsonReader().parse(raw);
                if (root == null) return;
                int maxId = root.getInt("nextId", 1) - 1;
                JsonValue arr = root.get("mails");
                if (arr != null) {
                    for (JsonValue v = arr.child; v != null; v = v.next) {
                        MailRecord m = readMailJson(v);
                        if (m == null || m.id <= 0 || m.receiverId <= 0) continue;
                        if (m.deletedByReceiver && (m.senderId <= 0 || m.deletedBySender)) continue;
                        MAILS_BY_ID.put(m.id, m);
                        if (m.id > maxId) maxId = m.id;
                    }
                }
                NEXT_MAIL_ID.set(Math.max(1, maxId + 1));
                System.out.println("[MailboxDataStore] Loaded " + MAILS_BY_ID.size() + " mails from " + file);
            } catch (Exception e) {
                System.err.println("[MailboxDataStore] Failed to load mail_store.json: " + e.getMessage());
            }
        }
    }

    public static void markDirty() {
        if (resolveStorageFile() != null) dirty = true;
    }

    public static void flushIfDirty(long nowMs) {
        if (!dirty || (nowMs - lastFlushAtMs) < FLUSH_INTERVAL_MS) return;
        lastFlushAtMs = nowMs;
        saveNow();
    }

    public static void saveNow() {
        Snapshot snap;
        synchronized (MAIL_LOCK) {
            Path file = resolveStorageFile();
            if (file == null) { dirty = false; return; }
            dirty = false;
            snap = new Snapshot(file, ++saveSeq, buildStoreJsonLocked());
        }
        LATEST_SNAP.accumulateAndGet(snap, (c, n) -> (c == null || n.seq > c.seq) ? n : c);
        AsyncStoreIoExecutor.enqueueCoalesced("mailbox", MailboxDataStore::flushLatestSnap);
    }

    private static void flushLatestSnap() {
        Snapshot snap = LATEST_SNAP.get();
        if (snap == null || snap.path == null || snap.json == null) return;
        synchronized (IO_LOCK) {
            if (snap.seq <= lastWrittenSeq) return;
            lastWrittenSeq = snap.seq;
            try { PlayerSaveScheduler.writeAtomicUtf8(snap.path, snap.json); }
            catch (Exception e) { dirty = true; System.err.println("[MailboxDataStore] Failed to save mail_store.json: " + e.getMessage()); }
        }
    }

    static boolean hasUnclaimedGift(MailRecord m) { return m != null && !m.claimed && m.items != null && !m.items.isEmpty(); }

    static List<MailRecord> getInbox(int playerId) {
        synchronized (MAIL_LOCK) {
            List<MailRecord> list = new ArrayList<>();
            for (MailRecord m : MAILS_BY_ID.values()) if (m.receiverId == playerId && !m.deletedByReceiver) list.add(m);
            list.sort((a, b) -> {
                boolean aGift = hasUnclaimedGift(a), bGift = hasUnclaimedGift(b);
                if (aGift != bGift) return aGift ? -1 : 1;
                int cmp = Long.compare(b.createdAtMs, a.createdAtMs);
                return cmp != 0 ? cmp : Integer.compare(b.id, a.id);
            });
            return list.size() > MAX_MAIL_PER_BOX ? new ArrayList<>(list.subList(0, MAX_MAIL_PER_BOX)) : list;
        }
    }

    static List<MailRecord> getSent(int playerId) {
        synchronized (MAIL_LOCK) {
            List<MailRecord> list = new ArrayList<>();
            for (MailRecord m : MAILS_BY_ID.values()) {
                if (m.senderId == playerId && !m.deletedBySender) list.add(m);
            }
            list.sort(Comparator.comparingLong((MailRecord m) -> m.createdAtMs).reversed()
                .thenComparing(Comparator.comparingInt((MailRecord m) -> m.id).reversed()));
            if (list.size() > MAX_MAIL_PER_BOX) return new ArrayList<>(list.subList(0, MAX_MAIL_PER_BOX));
            return list;
        }
    }

    static MailRecord findByIdLocked(int mailId) { return MAILS_BY_ID.get(mailId); }

    static boolean canAcceptInboxMailLocked(int receiverId) {
        int active = 0;
        boolean hasPrunable = false;
        for (MailRecord m : MAILS_BY_ID.values()) {
            if (m.receiverId == receiverId && !m.deletedByReceiver) {
                active++;
                if (m.read && !hasUnclaimedGift(m)) hasPrunable = true;
            }
        }
        return active < MAX_MAIL_PER_BOX || hasPrunable;
    }

    static boolean prepareInboxSlotLocked(int receiverId) {
        List<MailRecord> inbox = new ArrayList<>();
        for (MailRecord m : MAILS_BY_ID.values()) {
            if (m.receiverId == receiverId && !m.deletedByReceiver) inbox.add(m);
        }
        if (inbox.size() < MAX_MAIL_PER_BOX) return true;
        inbox.sort(Comparator.comparingLong((MailRecord m) -> m.createdAtMs).thenComparingInt(m -> m.id));
        int currentCount = inbox.size();
        for (MailRecord old : inbox) {
            if (currentCount < MAX_MAIL_PER_BOX) break;
            if (old.read && !hasUnclaimedGift(old)) {
                old.deletedByReceiver = true; purgeIfBothDeletedLocked(old); currentCount--;
            }
        }
        return currentCount < MAX_MAIL_PER_BOX;
    }

    static void trimSentOverflowLocked(int senderId) {
        if (senderId <= 0) return;
        List<MailRecord> sent = new ArrayList<>();
        for (MailRecord m : MAILS_BY_ID.values()) {
            if (m.senderId == senderId && !m.deletedBySender) sent.add(m);
        }
        if (sent.size() < MAX_MAIL_PER_BOX) return;
        sent.sort(Comparator.comparingLong((MailRecord m) -> m.createdAtMs).thenComparingInt(m -> m.id));
        int removeCount = sent.size() - MAX_MAIL_PER_BOX + 1;
        for (int i = 0; i < removeCount && i < sent.size(); i++) {
            MailRecord old = sent.get(i);
            old.deletedBySender = true;
            purgeIfBothDeletedLocked(old);
        }
    }

    static void addMailLocked(MailRecord m) { MAILS_BY_ID.put(m.id, m); }

    static void purgeIfBothDeletedLocked(MailRecord m) {
        if (m != null && m.deletedByReceiver && (m.senderId <= 0 || m.deletedBySender)) {
            MAILS_BY_ID.remove(m.id);
        }
    }

    static boolean hasPermanentUnclaimedMailItemLocked(int receiverId, int templateId) {
        for (MailRecord m : MAILS_BY_ID.values()) {
            if (m.receiverId != receiverId || m.deletedByReceiver || m.claimed) continue;
            for (PlayerAccount.ItemInst it : m.items) {
                if (it != null && it.templateId == templateId && it.expireMs <= 0L) return true;
            }
        }
        return false;
    }

    /** Trả: 0=không có, 1=đã gia hạn (expireMs tăng), 2=đã vĩnh viễn hoặc đủ hạn. Phải gọi dưới MAIL_LOCK. */
    static int extendUnclaimedMailItemExpiryLocked(int receiverId, int templateId, long newExpireMs, long nowMs) {
        PlayerAccount.ItemInst extendable = null;
        boolean hasValidTemp = false;
        for (MailRecord m : MAILS_BY_ID.values()) {
            if (m.receiverId != receiverId || m.deletedByReceiver || m.claimed) continue;
            for (PlayerAccount.ItemInst it : m.items) {
                if (it == null || it.templateId != templateId) continue;
                if (it.expireMs <= 0L) return 2;
                if (nowMs < it.expireMs) {
                    hasValidTemp = true;
                    if (newExpireMs > it.expireMs && extendable == null) extendable = it;
                }
            }
        }
        if (extendable != null) { extendable.expireMs = newExpireMs; return 1; }
        return hasValidTemp ? 2 : 0;
    }

    private static String buildStoreJsonLocked() {
        StringBuilder sb = new StringBuilder(2048);
        sb.append("{\n  \"nextId\": ").append(NEXT_MAIL_ID.get()).append(",\n  \"mails\": [\n");
        boolean first = true;
        for (MailRecord m : MAILS_BY_ID.values()) {
            if (m.deletedByReceiver && (m.senderId <= 0 || m.deletedBySender)) continue;
            if (!first) sb.append(",\n");
            first = false;
            sb.append("    {\"id\":").append(m.id)
              .append(",\"sid\":").append(m.senderId)
              .append(",\"sn\":").append(PlayerAccount.q(m.senderName))
              .append(",\"rid\":").append(m.receiverId)
              .append(",\"rn\":").append(PlayerAccount.q(m.receiverName))
              .append(",\"t\":").append(PlayerAccount.q(m.title))
              .append(",\"c\":").append(PlayerAccount.q(m.content))
              .append(",\"at\":").append(m.createdAtMs)
              .append(",\"rd\":").append(m.read)
              .append(",\"cl\":").append(m.claimed)
              .append(",\"ds\":").append(m.deletedBySender)
              .append(",\"dr\":").append(m.deletedByReceiver)
              .append(",\"items\":[");
            for (int i = 0; i < m.items.size(); i++) {
                if (i > 0) sb.append(',');
                appendItemJson(sb, m.items.get(i));
            }
            sb.append("]}");
        }
        return sb.append("\n  ]\n}\n").toString();
    }

    static void appendItemJson(StringBuilder sb, PlayerAccount.ItemInst it) {
        if (it == null || it.templateId <= 0) { sb.append("null"); return; }
        sb.append("{\"id\":").append(it.templateId).append(",\"q\":").append(Math.max(1, it.quantity));
        if (it.expireMs != -1L) sb.append(",\"exp\":").append(it.expireMs);
        if (it.locked) sb.append(",\"locked\":true");
        if (it.activeTrainingArmor) sb.append(",\"taActive\":true");
        appendOptPairList(sb, "opts", it.options);
        appendOptPairList(sb, "base", it.baseOpts);
        appendSubItemList(sb, "stones", it.socketStones);
        appendSubItemList(sb, "souls", it.socketSouls);
        CostumeSoulManager.appendEmbeddedJson(sb, it);
        sb.append('}');
    }

    private static void appendOptPairList(StringBuilder sb, String key, List<PlayerAccount.ItemOpt> list) {
        if (list == null || list.isEmpty()) return;
        sb.append(",\"").append(key).append("\":[");
        boolean first = true;
        for (PlayerAccount.ItemOpt op : list) {
            if (op == null) continue;
            if (!first) sb.append(',');
            first = false;
            sb.append('[').append(op.id).append(',').append(op.param).append(']');
        }
        sb.append(']');
    }

    private static void appendSubItemList(StringBuilder sb, String key, List<PlayerAccount.ItemInst> list) {
        if (list == null || list.isEmpty()) return;
        sb.append(",\"").append(key).append("\":[");
        boolean first = true;
        for (PlayerAccount.ItemInst sub : list) {
            if (sub == null || sub.templateId <= 0) continue;
            if (!first) sb.append(',');
            first = false;
            appendItemJson(sb, sub);
        }
        sb.append(']');
    }

    private static MailRecord readMailJson(JsonValue v) {
        if (v == null || v.isNull()) return null;
        MailRecord m = new MailRecord();
        m.id = v.getInt("id", 0);
        m.senderId = v.getInt("sid", 0);
        m.senderName = v.getString("sn", "");
        m.receiverId = v.getInt("rid", 0);
        m.receiverName = v.getString("rn", "");
        m.title = v.getString("t", "");
        m.content = v.getString("c", "");
        m.createdAtMs = v.getLong("at", 0L);
        m.read = v.getBoolean("rd", false);
        m.claimed = v.getBoolean("cl", false);
        m.deletedBySender = v.getBoolean("ds", false);
        m.deletedByReceiver = v.getBoolean("dr", false);
        JsonValue arr = v.get("items");
        if (arr != null) {
            for (JsonValue iv = arr.child; iv != null; iv = iv.next) {
                PlayerAccount.ItemInst it = readItemJson(iv);
                if (it != null) m.items.add(it);
            }
        }
        return m;
    }

    static PlayerAccount.ItemInst readItemJson(JsonValue v) {
        if (v == null || v.isNull()) return null;
        if (v.isNumber()) {
            int tid = v.asInt();
            return tid > 0 ? new PlayerAccount.ItemInst(tid, 1) : null;
        }
        int tid = v.getInt("id", 0);
        if (tid <= 0) return null;
        PlayerAccount.ItemInst it = new PlayerAccount.ItemInst(tid, Math.max(1, v.getInt("q", 1)));
        it.expireMs = v.getLong("exp", -1L);
        it.locked = v.getBoolean("locked", false);
        it.activeTrainingArmor = v.getBoolean("taActive", false) && TrainingArmorManager.isTrainingArmorId(tid);
        JsonValue opts = v.get("opts");
        if (opts != null) {
            for (JsonValue o = opts.child; o != null; o = o.next) {
                if (o.size >= 2) it.options.add(new PlayerAccount.ItemOpt(o.get(0).asInt(), o.get(1).asInt()));
            }
        }
        JsonValue base = v.get("base");
        if (base != null) {
            for (JsonValue b = base.child; b != null; b = b.next) {
                if (b.size >= 2) it.baseOpts.add(new PlayerAccount.ItemOpt(b.get(0).asInt(), b.get(1).asInt()));
            }
        }
        JsonValue stones = v.get("stones");
        if (stones != null) {
            for (JsonValue st = stones.child; st != null; st = st.next) {
                PlayerAccount.ItemInst sub = readItemJson(st);
                if (sub != null) it.socketStones.add(sub);
            }
        }
        JsonValue souls = v.get("souls");
        if (souls != null) {
            for (JsonValue sl = souls.child; sl != null; sl = sl.next) {
                PlayerAccount.ItemInst sub = readItemJson(sl);
                if (sub != null) it.socketSouls.add(sub);
            }
        }
        CostumeSoulManager.readEmbeddedJson(v, it);
        return it;
    }
}
