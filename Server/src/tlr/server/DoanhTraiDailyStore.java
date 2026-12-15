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
 * Lưu trữ lượt đi Phó bản Doanh Trại Độc Nhãn theo ngày giờ VN (Server/data/doanh-trai-daily.json):
 *  - Mỗi Bang tối đa 1 lượt/ngày; mỗi nhân vật tối đa 1 phiên/ngày (chống đổi Bang đi ké lượt 2).
 */
public final class DoanhTraiDailyStore {
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private static final Map<Integer, String> CLAN_LAST_RUN_DATE = new HashMap<>();
    private static final Map<Integer, String> PLAYER_LAST_RUN_DATE = new HashMap<>();
    private static boolean loaded = false;
    private static Path overrideStorePath = null;
    private static long saveSeq = 0L, lastWrittenSeq = 0L;
    private static final Object IO_LOCK = new Object();
    private static final AtomicReference<Snapshot> LATEST_SNAP = new AtomicReference<>();
    private static final class Snapshot { final Path path; final long seq; final String json; Snapshot(Path p, long s, String j) { path = p; seq = s; json = j; } }

    private DoanhTraiDailyStore() {}

    public static void setStorageFileForTest(Path path) {
        AsyncStoreIoExecutor.flushAllSync(3000L);
        synchronized (DoanhTraiDailyStore.class) {
            overrideStorePath = path; CLAN_LAST_RUN_DATE.clear(); PLAYER_LAST_RUN_DATE.clear();
            saveSeq = 0L; lastWrittenSeq = 0L; LATEST_SNAP.set(null); loaded = false;
        }
    }

    private static String todayStr() { return LocalDate.now(VN_ZONE).toString(); }

    private static Path resolveStorePath() { return overrideStorePath != null ? overrideStorePath : (PlayerAccount.hasSaveDir() ? TlrServerMain.resolveDataFile("doanh-trai-daily.json") : null); }

    public static synchronized void load() {
        AsyncStoreIoExecutor.flushAllSync(3000L);
        loaded = true;
        CLAN_LAST_RUN_DATE.clear();
        PLAYER_LAST_RUN_DATE.clear();
        Path store = resolveStorePath();
        if (store == null || !Files.exists(store)) return;
        try {
            String raw = Files.readString(store, StandardCharsets.UTF_8);
            if (raw == null || raw.trim().isEmpty()) return;
            JsonValue root = new JsonReader().parse(raw);
            if (root == null) return;
            String today = todayStr();
            readDateMap(root.get("clanLastRunDate"), CLAN_LAST_RUN_DATE, today);
            readDateMap(root.get("playerLastRunDate"), PLAYER_LAST_RUN_DATE, today);
        } catch (Exception e) {
            System.err.println("[DoanhTraiDailyStore] Failed to load: " + e.getMessage());
        }
    }

    private static void readDateMap(JsonValue obj, Map<Integer, String> out, String today) {
        if (obj == null) return;
        for (JsonValue v = obj.child; v != null; v = v.next) {
            try {
                int id = Integer.parseInt(v.name);
                String dt = v.asString();
                if (id > 0 && today.equals(dt)) out.put(id, dt);
            } catch (Exception ignored) {}
        }
    }

    private static void loadIfNeeded() { if (!loaded) load(); }

    private static void saveLocked() {
        Path store = resolveStorePath();
        if (store == null) return;
        String today = todayStr();
        CLAN_LAST_RUN_DATE.values().removeIf(d -> !today.equals(d));
        PLAYER_LAST_RUN_DATE.values().removeIf(d -> !today.equals(d));
        StringBuilder sb = new StringBuilder(512);
        sb.append("{\n  \"clanLastRunDate\": ");
        appendDateMap(sb, CLAN_LAST_RUN_DATE);
        sb.append(",\n  \"playerLastRunDate\": ");
        appendDateMap(sb, PLAYER_LAST_RUN_DATE);
        sb.append("\n}\n");
        Snapshot snap = new Snapshot(store, ++saveSeq, sb.toString());
        LATEST_SNAP.accumulateAndGet(snap, (c, n) -> (c == null || n.seq > c.seq) ? n : c);
        AsyncStoreIoExecutor.enqueueCoalesced("doanh_trai_daily", DoanhTraiDailyStore::flushLatest);
    }

    private static void flushLatest() {
        Snapshot snap = LATEST_SNAP.get();
        if (snap == null || snap.path == null) return;
        synchronized (IO_LOCK) {
            if (snap.seq <= lastWrittenSeq) return;
            lastWrittenSeq = snap.seq;
            try { PlayerSaveScheduler.writeAtomicUtf8(snap.path, snap.json); }
            catch (Exception e) { System.err.println("[DoanhTraiDailyStore] Failed to save: " + e.getMessage()); }
        }
    }

    private static void appendDateMap(StringBuilder sb, Map<Integer, String> map) {
        sb.append('{');
        boolean first = true;
        for (Map.Entry<Integer, String> e : map.entrySet()) { if (!first) sb.append(','); first = false; sb.append('"').append(e.getKey()).append("\":").append(PlayerAccount.q(e.getValue())); }
        sb.append('}');
    }

    public static synchronized boolean hasClanRunToday(int clanId) { if (clanId <= 0) return false; loadIfNeeded(); return todayStr().equals(CLAN_LAST_RUN_DATE.get(clanId)); }
    public static synchronized boolean hasPlayerRunToday(int playerId) { if (playerId <= 0) return false; loadIfNeeded(); return todayStr().equals(PLAYER_LAST_RUN_DATE.get(playerId)); }

    public static synchronized void markClanAndPlayerRunToday(int clanId, int playerId) {
        loadIfNeeded();
        String today = todayStr();
        if (clanId > 0) CLAN_LAST_RUN_DATE.put(clanId, today);
        if (playerId > 0) PLAYER_LAST_RUN_DATE.put(playerId, today);
        saveLocked();
    }

    public static synchronized void markPlayerRunToday(int playerId) { if (playerId > 0) markClanAndPlayerRunToday(0, playerId); }

    public static synchronized void resetForClanAndPlayer(int clanId, int playerId) {
        loadIfNeeded();
        boolean changed = false;
        if (clanId > 0 && CLAN_LAST_RUN_DATE.remove(clanId) != null) changed = true;
        if (playerId > 0 && PLAYER_LAST_RUN_DATE.remove(playerId) != null) changed = true;
        if (changed) saveLocked();
    }
}
