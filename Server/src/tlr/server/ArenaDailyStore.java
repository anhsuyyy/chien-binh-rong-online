package tlr.server;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Lưu trữ tiến độ thưởng hằng ngày của Đại Hội Võ Thuật (Server/data/arena_daily.json, <= 160 dòng):
 *  - Reset theo ngày giờ VN (Asia/Ho_Chi_Minh 00:00).
 *  - Tách tuyệt đối STATE_LOCK (RAM) khỏi IO_LOCK (đĩa atomic).
 */
final class ArenaDailyStore {
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Object STATE_LOCK = new Object();
    private static final Object IO_LOCK = new Object();

    private static final Map<Integer, Integer> DAILY_CLEARED_ROUND = new HashMap<>();
    private static final Map<Integer, Integer> DAILY_REWARD_MASK = new HashMap<>();

    private static String activeDateStr = "";
    private static volatile boolean loaded = false;
    private static volatile boolean ramOnlyTestMode = false;
    private static volatile Path overrideStorePath = null;
    private static long saveSeq = 0L;
    private static long lastWrittenSeq = 0L;
    private static final AtomicReference<Snapshot> LATEST_SNAP = new AtomicReference<>();

    private static final class Snapshot {
        final Path path; final long seq; final String json;
        Snapshot(Path path, long seq, String json) { this.path = path; this.seq = seq; this.json = json; }
    }

    private ArenaDailyStore() {}

    private static String todayStr() { return LocalDate.now(VN_ZONE).toString(); }

    private static Path resolveStorePath() {
        if (overrideStorePath != null) return overrideStorePath;
        if (ramOnlyTestMode || !PlayerAccount.hasSaveDir()) return null;
        return TlrServerMain.resolveDataFile("arena_daily.json");
    }

    static void setStorageFileForTest(Path path) {
        AsyncStoreIoExecutor.flushAllSync(3000L);
        synchronized (STATE_LOCK) {
            overrideStorePath = path;
            ramOnlyTestMode = (path == null);
            DAILY_CLEARED_ROUND.clear();
            DAILY_REWARD_MASK.clear();
            activeDateStr = todayStr();
            saveSeq = 0L; lastWrittenSeq = 0L; LATEST_SNAP.set(null);
            loaded = true;
        }
    }

    static void resetMemoryForTest() {
        AsyncStoreIoExecutor.flushAllSync(3000L);
        synchronized (STATE_LOCK) {
            DAILY_CLEARED_ROUND.clear();
            DAILY_REWARD_MASK.clear();
            activeDateStr = todayStr();
            loaded = false;
        }
    }

    static void load() {
        AsyncStoreIoExecutor.flushAllSync(3000L);
        Path store = resolveStorePath();
        String today = todayStr();
        Map<Integer, Integer> maxMap = new HashMap<>();
        Map<Integer, Integer> maskMap = new HashMap<>();
        if (store != null) {
            synchronized (IO_LOCK) {
                if (Files.exists(store)) {
                    try {
                        String raw = Files.readString(store, StandardCharsets.UTF_8);
                        if (raw != null && !raw.trim().isEmpty()) {
                            JsonValue root = new JsonReader().parse(raw);
                            if (root != null && today.equals(root.getString("date", ""))) {
                                readIntMap(root.get("cleared"), maxMap);
                                readIntMap(root.get("rewardMask"), maskMap);
                            }
                        }
                    } catch (Exception e) {
                        System.err.println("[ArenaDailyStore] Failed to load: " + e.getMessage());
                    }
                }
            }
        }
        synchronized (STATE_LOCK) {
            activeDateStr = today;
            DAILY_CLEARED_ROUND.clear();
            DAILY_REWARD_MASK.clear();
            DAILY_CLEARED_ROUND.putAll(maxMap);
            DAILY_REWARD_MASK.putAll(maskMap);
            loaded = true;
        }
    }

    private static void readIntMap(JsonValue obj, Map<Integer, Integer> out) {
        if (obj == null) return;
        for (JsonValue v = obj.child; v != null; v = v.next) {
            try {
                int pid = Integer.parseInt(v.name);
                if (pid > 0) out.put(pid, v.asInt());
            } catch (Exception ignored) {}
        }
    }

    private static void ensureLoadedAndCurrentDay() {
        if (!loaded) load();
        String today = todayStr();
        synchronized (STATE_LOCK) {
            if (!today.equals(activeDateStr)) {
                activeDateStr = today;
                DAILY_CLEARED_ROUND.clear();
                DAILY_REWARD_MASK.clear();
            }
        }
    }

    static int getClearedRound(int playerId) {
        ensureLoadedAndCurrentDay();
        synchronized (STATE_LOCK) { return DAILY_CLEARED_ROUND.getOrDefault(playerId, 0); }
    }

    static boolean tryClaimRound(int playerId, int round) {
        ensureLoadedAndCurrentDay();
        int bit = 1 << (round - 1);
        Snapshot snap = null;
        boolean claimed = false;
        synchronized (STATE_LOCK) {
            int mask = DAILY_REWARD_MASK.getOrDefault(playerId, 0);
            int curMax = DAILY_CLEARED_ROUND.getOrDefault(playerId, 0);
            if ((mask & bit) == 0) {
                claimed = true;
                DAILY_REWARD_MASK.put(playerId, mask | bit);
                if (round > curMax) DAILY_CLEARED_ROUND.put(playerId, round);
                snap = captureSnapshotLocked();
            }
        }
        if (claimed) writeAtomicOutsideLock(snap);
        return claimed;
    }

    static void resetPlayer(int playerId) {
        if (playerId <= 0) return;
        ensureLoadedAndCurrentDay();
        Snapshot snap;
        synchronized (STATE_LOCK) {
            DAILY_CLEARED_ROUND.remove(playerId);
            DAILY_REWARD_MASK.remove(playerId);
            snap = captureSnapshotLocked();
        }
        writeAtomicOutsideLock(snap);
    }

    private static Snapshot captureSnapshotLocked() {
        Path store = resolveStorePath();
        return (store == null) ? null : new Snapshot(store, ++saveSeq, buildSnapshotJsonLocked());
    }

    private static String buildSnapshotJsonLocked() {
        StringBuilder sb = new StringBuilder(512);
        sb.append("{\n  \"date\": \"").append(activeDateStr).append("\",\n  \"cleared\": ");
        appendIntMap(sb, DAILY_CLEARED_ROUND);
        sb.append(",\n  \"rewardMask\": ");
        appendIntMap(sb, DAILY_REWARD_MASK);
        sb.append("\n}\n");
        return sb.toString();
    }

    private static void appendIntMap(StringBuilder sb, Map<Integer, Integer> map) {
        sb.append('{');
        boolean first = true;
        for (Map.Entry<Integer, Integer> e : map.entrySet()) {
            if (!first) sb.append(',');
            first = false;
            sb.append('"').append(e.getKey()).append("\":").append(e.getValue());
        }
        sb.append('}');
    }

    private static void writeAtomicOutsideLock(Snapshot snap) {
        if (snap == null || snap.path == null || snap.json == null) return;
        LATEST_SNAP.accumulateAndGet(snap, (c, n) -> (c == null || n.seq > c.seq) ? n : c);
        AsyncStoreIoExecutor.enqueueCoalesced("arena_daily", ArenaDailyStore::flushLatest);
    }

    private static void flushLatest() {
        Snapshot snap = LATEST_SNAP.get();
        if (snap == null || snap.path == null || snap.json == null) return;
        synchronized (IO_LOCK) {
            if (snap.seq <= lastWrittenSeq) return;
            lastWrittenSeq = snap.seq;
            try { PlayerSaveScheduler.writeAtomicUtf8(snap.path, snap.json); }
            catch (Exception e) { System.err.println("[ArenaDailyStore] Failed to save: " + e.getMessage()); }
        }
    }
}
