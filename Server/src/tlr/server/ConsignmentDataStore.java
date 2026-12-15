package tlr.server;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Kho lưu trữ tin Chợ Ký Gửi Offline (Server/data/consignment/listings.json, <= 390 dòng):
 *  - Tách tuyệt đối MARKET_LOCK (RAM) khỏi IO_LOCK (đĩa atomic + saveSeq/lastWrittenSeq đơn điệu).
 *  - Tái sử dụng MailboxDataStore.appendItemJson / readItemJson để bảo toàn options, baseOpts, socketStones, socketSouls, expireMs, locked.
 */
public final class ConsignmentDataStore {
    public static final int MAX_LISTINGS_PER_PACKET = 60;
    public static final int MAX_PACKET_BYTES = 48_000;
    static final Object MARKET_LOCK = new Object();
    private static final Object IO_LOCK = new Object();

    private static final LinkedHashMap<Integer, Listing> LISTINGS = new LinkedHashMap<>();
    private static final AtomicInteger NEXT_LISTING_ID = new AtomicInteger(1);

    private static volatile boolean loaded = false;
    private static volatile boolean ramOnlyTestMode = false;
    private static volatile Path overrideStorageFile = null;
    private static long saveSeq = 0L;
    private static long lastWrittenSeq = 0L;
    private static final AtomicReference<Snapshot> LATEST_SNAP = new AtomicReference<>();

    public static final class Listing {
        public int id;
        public int marketType;   // 33 = Trang bị/Vật phẩm (Vàng), 111 = Cải trang/Phụ kiện/Thú cưỡi (Ngọc)
        public PlayerAccount.ItemInst item;
        public long price;
        public int currencyType; // 170 = Vàng, 174 = Ngọc
        public long createdAtMs;
        public long expireMs;
        public int sellerId;
        public String sellerName = "";
    }

    static final class Snapshot {
        final Path path; final long seq; final String json;
        Snapshot(Path path, long seq, String json) { this.path = path; this.seq = seq; this.json = json; }
    }

    private ConsignmentDataStore() {}

    public static void setStorageFileForTest(Path file) {
        AsyncStoreIoExecutor.flushAllSync(3000L);
        synchronized (MARKET_LOCK) {
            overrideStorageFile = file;
            ramOnlyTestMode = (file == null);
            LISTINGS.clear();
            NEXT_LISTING_ID.set(1);
            saveSeq = 0L;
            lastWrittenSeq = 0L;
            LATEST_SNAP.set(null);
            loaded = true;
        }
    }

    private static Path resolveStorageFile() {
        if (ramOnlyTestMode) return null;
        if (overrideStorageFile != null) return overrideStorageFile;
        if (!PlayerAccount.hasSaveDir()) return null;
        return TlrServerMain.resolveDataFile("consignment/listings.json");
    }

    static Path resolveAuditLogPath() {
        if (overrideStorageFile != null && overrideStorageFile.getParent() != null) {
            return overrideStorageFile.getParent().resolve("consignment_audit.log");
        }
        if (ramOnlyTestMode || !PlayerAccount.hasSaveDir()) return null;
        return TlrServerMain.resolveDataFile("logs/consignment_audit.log");
    }

    public static void load() {
        AsyncStoreIoExecutor.flushAllSync(3000L);
        Path file = resolveStorageFile();
        LinkedHashMap<Integer, Listing> readMap = new LinkedHashMap<>();
        int maxId = 0;
        if (file != null) {
            synchronized (IO_LOCK) {
                if (Files.exists(file)) {
                    try {
                        String raw = Files.readString(file, StandardCharsets.UTF_8);
                        if (raw != null && !raw.trim().isEmpty()) {
                            JsonValue root = new JsonReader().parse(raw);
                            if (root != null) {
                                maxId = root.getInt("nextId", 1) - 1;
                                JsonValue arr = root.get("listings");
                                if (arr != null) {
                                    for (JsonValue v = arr.child; v != null; v = v.next) {
                                        Listing l = readListingJson(v);
                                        if (l != null && l.id > 0 && l.item != null && l.sellerId > 0
                                                && l.price > 0L && (l.marketType == 33 || l.marketType == 111)) {
                                            readMap.put(l.id, l);
                                            if (l.id > maxId) maxId = l.id;
                                        }
                                    }
                                }
                            }
                        }
                    } catch (Exception e) {
                        System.err.println("[ConsignmentDataStore] Failed to load listings.json: " + e.getMessage());
                    }
                }
            }
        }
        synchronized (MARKET_LOCK) {
            LISTINGS.clear();
            LISTINGS.putAll(readMap);
            NEXT_LISTING_ID.set(Math.max(1, maxId + 1));
            loaded = true;
        }
    }

    static void ensureLoaded() {
        if (!loaded) load();
    }

    static int nextIdLocked() { return NEXT_LISTING_ID.getAndIncrement(); }

    static int countActiveBySellerLocked(int sellerId) {
        int cnt = 0;
        for (Listing l : LISTINGS.values()) {
            if (l.sellerId == sellerId) cnt++;
        }
        return cnt;
    }

    static void addListingLocked(Listing l) { LISTINGS.put(l.id, l); }

    static Listing getListingLocked(int id) { return LISTINGS.get(id); }

    static Listing removeListingLocked(int id) { return LISTINGS.remove(id); }

    static List<Listing> getListingsForMarket(int marketType, long nowMs) {
        ensureLoaded();
        synchronized (MARKET_LOCK) {
            List<Listing> out = new ArrayList<>();
            for (Listing l : LISTINGS.values()) {
                if (l.marketType == marketType && l.expireMs > nowMs) out.add(l);
            }
            out.sort(Comparator.comparingLong((Listing l) -> l.createdAtMs).reversed()
                .thenComparing(Comparator.comparingInt((Listing l) -> l.id).reversed()));
            return out;
        }
    }

    public static List<Listing> selectSafePacketListings(List<Listing> active, int viewerId) {
        if (active == null || active.isEmpty()) return Collections.emptyList();
        List<Listing> candidates = new ArrayList<>(active.size());
        for (Listing l : active) {
            if (l != null && l.item != null) candidates.add(l);
        }
        if (candidates.isEmpty()) return Collections.emptyList();
        candidates.sort((a, b) -> {
            boolean aOwn = viewerId > 0 && a.sellerId == viewerId;
            boolean bOwn = viewerId > 0 && b.sellerId == viewerId;
            if (aOwn != bOwn) return aOwn ? -1 : 1;
            int cmp = Long.compare(b.createdAtMs, a.createdAtMs);
            return cmp != 0 ? cmp : Integer.compare(b.id, a.id);
        });
        List<Listing> selected = new ArrayList<>(Math.min(MAX_LISTINGS_PER_PACKET, candidates.size()));
        try {
            ByteArrayOutputStream totalBaos = new ByteArrayOutputStream(64);
            DataOutputStream totalOut = new DataOutputStream(totalBaos);
            totalOut.writeByte(0);
            totalOut.writeInt(0);
            totalOut.flush();
            int totalBytes = totalBaos.size();
            ByteArrayOutputStream entryBaos = new ByteArrayOutputStream(512);
            DataOutputStream entryOut = new DataOutputStream(entryBaos);
            for (Listing l : candidates) {
                if (selected.size() >= MAX_LISTINGS_PER_PACKET) break;
                entryBaos.reset();
                ConsignmentManager.writeListingEntry(entryOut, l);
                entryOut.flush();
                int entryBytes = entryBaos.size();
                if (totalBytes + entryBytes > MAX_PACKET_BYTES) break;
                totalBytes += entryBytes;
                selected.add(l);
            }
        } catch (IOException ignored) {}
        return selected;
    }

    static List<Listing> collectExpiredLocked(long nowMs) {
        List<Listing> expired = new ArrayList<>();
        Iterator<Map.Entry<Integer, Listing>> it = LISTINGS.entrySet().iterator();
        while (it.hasNext()) {
            Listing l = it.next().getValue();
            if (nowMs >= l.expireMs) {
                expired.add(l);
                it.remove();
            }
        }
        return expired;
    }

    static Snapshot captureSnapshotLocked() {
        Path file = resolveStorageFile();
        return (file == null) ? null : new Snapshot(file, ++saveSeq, buildJsonLocked());
    }

    static void saveSnapshot() {
        Snapshot snap;
        synchronized (MARKET_LOCK) { snap = captureSnapshotLocked(); }
        saveSnapshotOutsideLock(snap);
    }

    static void saveSnapshotOutsideLock(Snapshot snap) {
        if (snap == null || snap.path == null || snap.json == null) return;
        LATEST_SNAP.accumulateAndGet(snap, (cur, next) -> (cur == null || next.seq > cur.seq) ? next : cur);
        AsyncStoreIoExecutor.enqueueCoalesced("consignment", ConsignmentDataStore::flushLatestSnap);
    }

    private static void flushLatestSnap() {
        Snapshot snap = LATEST_SNAP.get();
        if (snap == null || snap.path == null || snap.json == null) return;
        synchronized (IO_LOCK) {
            if (snap.seq <= lastWrittenSeq) return;
            lastWrittenSeq = snap.seq;
            try {
                if (snap.path.getParent() != null) Files.createDirectories(snap.path.getParent());
                PlayerSaveScheduler.writeAtomicUtf8(snap.path, snap.json);
            } catch (Exception e) {
                System.err.println("[ConsignmentDataStore] Failed to save listings.json: " + e.getMessage());
            }
        }
    }

    static void writeAuditLog(String action, Listing l, int actorId, String actorName, long netPayout) {
        Path logFile = resolveAuditLogPath();
        if (logFile == null || l == null || l.item == null) return;
        String sName = l.sellerName != null ? l.sellerName.replace('\n', ' ') : "";
        String aName = actorName != null ? actorName.replace('\n', ' ') : "";
        String line = "[" + Instant.now() + "] " + action + " id=" + l.id + " mkt=" + l.marketType
            + " item=" + l.item.templateId + "x" + l.item.quantity + " price=" + l.price
            + " cur=" + l.currencyType + " net=" + netPayout
            + " seller=" + l.sellerId + "(" + sName + ") actor=" + actorId + "(" + aName + ")"
            + System.lineSeparator();
        AsyncStoreIoExecutor.enqueueOrdered(() -> {
            try {
                if (logFile.getParent() != null) Files.createDirectories(logFile.getParent());
                Files.write(logFile, line.getBytes(StandardCharsets.UTF_8),
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.APPEND);
            } catch (Throwable t) {
                System.err.println("[ConsignmentDataStore] Audit log error: " + t.getMessage());
            }
        });
    }

    private static String buildJsonLocked() {
        StringBuilder sb = new StringBuilder(2048);
        sb.append("{\n  \"nextId\": ").append(NEXT_LISTING_ID.get()).append(",\n  \"listings\": [\n");
        boolean first = true;
        for (Listing l : LISTINGS.values()) {
            if (!first) sb.append(",\n");
            first = false;
            sb.append("    {\"id\":").append(l.id)
              .append(",\"mkt\":").append(l.marketType)
              .append(",\"price\":").append(l.price)
              .append(",\"cur\":").append(l.currencyType)
              .append(",\"at\":").append(l.createdAtMs)
              .append(",\"exp\":").append(l.expireMs)
              .append(",\"sid\":").append(l.sellerId)
              .append(",\"sn\":").append(PlayerAccount.q(l.sellerName))
              .append(",\"item\":");
            MailboxDataStore.appendItemJson(sb, l.item);
            sb.append('}');
        }
        return sb.append("\n  ]\n}\n").toString();
    }

    private static Listing readListingJson(JsonValue v) {
        if (v == null || v.isNull()) return null;
        Listing l = new Listing();
        l.id = v.getInt("id", 0);
        l.marketType = v.getInt("mkt", 33);
        l.price = v.getLong("price", 0L);
        l.currencyType = v.getInt("cur", l.marketType == 111 ? 174 : 170);
        l.createdAtMs = v.getLong("at", 0L);
        l.expireMs = v.getLong("exp", 0L);
        l.sellerId = v.getInt("sid", 0);
        l.sellerName = v.getString("sn", "");
        l.item = MailboxDataStore.readItemJson(v.get("item"));
        return l;
    }
}
