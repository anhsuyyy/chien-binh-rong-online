package tlr.server;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Lưu trữ dữ liệu Phúc Lợi theo người chơi (Server/data/welfare/welfare_<playerId>.json)
 * và cấu hình Giftcode toàn cục (Server/data/welfare_giftcodes.json, <= 390 dòng).
 */
public final class WelfareDataStore {
    public static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    public static final long FLUSH_INTERVAL_MS = 30_000L;

    static final Object WELFARE_LOCK = new Object();
    private static final Object IO_LOCK = new Object();
    static final ConcurrentHashMap<Integer, PlayerWelfareState> PLAYER_STATES = new ConcurrentHashMap<>();
    static final LinkedHashMap<String, GiftcodeDef> GIFTCODES = new LinkedHashMap<>();

    private static Path overrideStorageDir = null;
    private static Path overrideGiftcodeFile = null;
    private static volatile boolean ramOnlyTestMode = false;
    private static volatile long lastFlushAtMs = 0L;
    private static final ConcurrentHashMap<Integer, String> LATEST_PLAYER_JSON = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Integer, String> LAST_WRITTEN_PLAYER_JSON = new ConcurrentHashMap<>();
    private static long giftSeq = 0L, lastGiftWrittenSeq = 0L;
    private static final AtomicReference<GiftSnap> LATEST_GIFT_SNAP = new AtomicReference<>();

    private static final class GiftSnap {
        final Path path; final long seq; final String json;
        GiftSnap(Path path, long seq, String json) { this.path = path; this.seq = seq; this.json = json; }
    }

    private WelfareDataStore() {}

    public static final class PlayerWelfareState {
        public final int playerId;
        public String onlineDate = "";
        public long onlineSecondsToday = 0L;
        public final Set<Integer> claimedOnlineIds = new LinkedHashSet<>();
        public long totalRechargedVnd = 0L;
        public final Set<Integer> claimedRechargeIds = new LinkedHashSet<>();
        public String lastAttendanceDate = "";
        public int attendanceCycleDay = 0; // 0..7
        public final Set<String> redeemedGiftcodes = new LinkedHashSet<>();
        public transient long lastOnlineTickMs = 0L;
        public transient boolean dirty = false;

        PlayerWelfareState(int playerId) { this.playerId = playerId; }
    }

    public static final class GiftRewardSpec {
        public final int templateId;
        public final int quantity;
        public final boolean locked;

        GiftRewardSpec(int templateId, int quantity, boolean locked) {
            this.templateId = templateId; this.quantity = quantity; this.locked = locked;
        }
    }

    public static final class GiftcodeDef {
        public final String code;
        public boolean isPublic = true;
        public long expireAtMs = -1L;
        public int maxUses = -1;
        public int usedCount = 0;
        public final List<GiftRewardSpec> rewards = new ArrayList<>();

        GiftcodeDef(String code) { this.code = code; }
    }

    public static void setStorageDirForTest(Path dir) {
        AsyncStoreIoExecutor.flushAllSync(3000L);
        synchronized (WELFARE_LOCK) {
            overrideStorageDir = dir;
            ramOnlyTestMode = (dir == null && overrideGiftcodeFile == null);
            PLAYER_STATES.clear();
            LATEST_PLAYER_JSON.clear();
            LAST_WRITTEN_PLAYER_JSON.clear();
            lastFlushAtMs = 0L;
        }
    }

    public static void setGiftcodeFileForTest(Path file) {
        AsyncStoreIoExecutor.flushAllSync(3000L);
        synchronized (WELFARE_LOCK) {
            overrideGiftcodeFile = file;
            ramOnlyTestMode = (overrideStorageDir == null && file == null);
            GIFTCODES.clear();
            giftSeq = 0L;
            lastGiftWrittenSeq = 0L;
            LATEST_GIFT_SNAP.set(null);
        }
    }

    private static Path resolveStorageDir() {
        if (overrideStorageDir != null) return overrideStorageDir;
        if (ramOnlyTestMode || !PlayerAccount.hasSaveDir()) return null;
        return TlrServerMain.resolveDataFile("welfare");
    }

    private static Path resolveGiftcodeFile() {
        if (overrideGiftcodeFile != null) return overrideGiftcodeFile;
        if (ramOnlyTestMode || !PlayerAccount.hasSaveDir()) return null;
        return TlrServerMain.resolveDataFile("welfare_giftcodes.json");
    }

    public static String todayVnDate(long nowMs) {
        return Instant.ofEpochMilli(nowMs).atZone(VN_ZONE).toLocalDate().toString();
    }

    static void ensureDayReset(PlayerWelfareState st, long nowMs) {
        if (st == null) return;
        String today = todayVnDate(nowMs);
        synchronized (st) {
            if (!today.equals(st.onlineDate)) {
                st.onlineDate = today;
                st.onlineSecondsToday = 0L;
                st.claimedOnlineIds.clear();
                if (st.lastOnlineTickMs > 0L) st.lastOnlineTickMs = nowMs;
                st.dirty = true;
            }
            if (!today.equals(st.lastAttendanceDate) && st.attendanceCycleDay >= 7) {
                st.attendanceCycleDay = 0;
                st.dirty = true;
            }
        }
    }

    static PlayerWelfareState getOrLoadState(int playerId, long nowMs) {
        synchronized (WELFARE_LOCK) {
            PlayerWelfareState st = PLAYER_STATES.get(playerId);
            if (st == null) {
                st = loadPlayerStateLocked(playerId);
                PLAYER_STATES.put(playerId, st);
            }
            ensureDayReset(st, nowMs);
            return st;
        }
    }

    private static PlayerWelfareState loadPlayerStateLocked(int playerId) {
        PlayerWelfareState st = new PlayerWelfareState(playerId);
        Path dir = resolveStorageDir();
        if (dir == null || playerId <= 0) return st;
        Path file = dir.resolve("welfare_" + playerId + ".json");
        if (!Files.exists(file)) return st;
        try {
            JsonValue r = new JsonReader().parse(Files.readString(file, StandardCharsets.UTF_8));
            if (r == null) return st;
            st.onlineDate = r.getString("onlineDate", "");
            st.onlineSecondsToday = Math.max(0L, r.getLong("onlineSecondsToday", 0L));
            readIntSet(r.get("claimedOnlineIds"), st.claimedOnlineIds);
            st.totalRechargedVnd = Math.max(0L, r.getLong("totalRechargedVnd", 0L));
            readIntSet(r.get("claimedRechargeIds"), st.claimedRechargeIds);
            st.lastAttendanceDate = r.getString("lastAttendanceDate", "");
            st.attendanceCycleDay = Math.max(0, Math.min(7, r.getInt("attendanceCycleDay", 0)));
            JsonValue gc = r.get("redeemedGiftcodes");
            if (gc != null) {
                for (JsonValue v = gc.child; v != null; v = v.next) {
                    String s = v.asString();
                    if (s != null && !s.trim().isEmpty()) st.redeemedGiftcodes.add(s.trim().toUpperCase(Locale.ROOT));
                }
            }
        } catch (Exception e) {
            System.err.println("[WelfareDataStore] Failed to load state #" + playerId + ": " + e.getMessage());
        }
        return st;
    }

    static void savePlayerStateNow(PlayerWelfareState st) {
        if (st == null || st.playerId <= 0) return;
        Path dir;
        synchronized (WELFARE_LOCK) { dir = resolveStorageDir(); }
        if (dir == null) { synchronized (st) { st.dirty = false; } return; }
        synchronized (st) {
            st.dirty = false;
            LATEST_PLAYER_JSON.put(st.playerId, playerStateToJson(st));
        }
        Path outFile = dir.resolve("welfare_" + st.playerId + ".json");
        AsyncStoreIoExecutor.enqueueCoalesced("welfare:" + st.playerId, () -> {
            synchronized (IO_LOCK) {
                String latest = LATEST_PLAYER_JSON.get(st.playerId);
                if (latest == null || latest == LAST_WRITTEN_PLAYER_JSON.get(st.playerId)) return;
                try {
                    PlayerSaveScheduler.writeAtomicUtf8(outFile, latest);
                    LAST_WRITTEN_PLAYER_JSON.put(st.playerId, latest);
                } catch (Exception e) {
                    synchronized (st) { st.dirty = true; }
                    System.err.println("[WelfareDataStore] Failed to save state #" + st.playerId + ": " + e.getMessage());
                }
            }
        });
    }

    static void flushDirtyStatesIfDue(long nowMs, boolean force) {
        if (!force && (nowMs - lastFlushAtMs) < FLUSH_INTERVAL_MS) return;
        lastFlushAtMs = nowMs;
        List<PlayerWelfareState> dirtyList = new ArrayList<>();
        synchronized (WELFARE_LOCK) {
            if (resolveStorageDir() == null) return;
            for (PlayerWelfareState st : PLAYER_STATES.values()) {
                synchronized (st) { if (st.dirty) dirtyList.add(st); }
            }
        }
        for (PlayerWelfareState st : dirtyList) savePlayerStateNow(st);
    }

    static void ensureGiftcodesLoaded() {
        synchronized (WELFARE_LOCK) {
            if (!GIFTCODES.isEmpty()) return;
        }
        loadGiftcodes();
    }

    public static void loadGiftcodes() {
        AsyncStoreIoExecutor.flushAllSync(3000L);
        GiftSnap writeSnap = null;
        synchronized (IO_LOCK) {
            synchronized (WELFARE_LOCK) {
                GIFTCODES.clear();
                Path file = resolveGiftcodeFile();
                if (file != null && Files.exists(file)) {
                    try {
                        JsonValue r = new JsonReader().parse(Files.readString(file, StandardCharsets.UTF_8));
                        JsonValue arr = r != null ? r.get("codes") : null;
                        if (arr != null) {
                            for (JsonValue v = arr.child; v != null; v = v.next) {
                                String code = v.getString("code", "").trim().toUpperCase(Locale.ROOT);
                                if (code.isEmpty()) continue;
                                GiftcodeDef def = new GiftcodeDef(code);
                                def.isPublic = v.getBoolean("public", true);
                                def.expireAtMs = v.getLong("expireAtMs", -1L);
                                def.maxUses = v.getInt("maxUses", -1);
                                def.usedCount = Math.max(0, v.getInt("usedCount", 0));
                                JsonValue rws = v.get("rewards");
                                if (rws != null) {
                                    for (JsonValue rw = rws.child; rw != null; rw = rw.next) {
                                        int id = rw.getInt("id", 0), qty = Math.max(1, rw.getInt("q", 1));
                                        boolean lk = rw.getBoolean("locked", true);
                                        if (id > 0 && isValidItemId(id)) def.rewards.add(new GiftRewardSpec(id, qty, lk));
                                    }
                                }
                                GIFTCODES.put(code, def);
                            }
                        }
                        if (!GIFTCODES.isEmpty()) return;
                    } catch (Exception e) {
                        System.err.println("[WelfareDataStore] Failed to load giftcodes: " + e.getMessage());
                    }
                }
                seedDefaultGiftcodesLocked();
                if (file != null) writeSnap = new GiftSnap(file, ++giftSeq, giftcodesToJsonLocked());
            }
        }
        enqueueGiftSnap(writeSnap);
    }

    private static void seedDefaultGiftcodesLocked() {
        GIFTCODES.clear();
        addSeedCode("TANTHU", reward(170, 500_000, false), reward(174, 50, false), reward(317, 2, true), reward(318, 2, true));
        addSeedCode("CHIENBINHRONG", reward(170, 1_000_000, false), reward(174, 100, false), reward(239, 1, true));
        addSeedCode("DOANHTRAI", reward(170, 1_000_000, false), reward(174, 50, false), reward(320, 2, true), reward(308, 2, true));
    }

    private static GiftRewardSpec reward(int id, int qty, boolean locked) {
        return new GiftRewardSpec(id, qty, locked);
    }

    private static void addSeedCode(String code, GiftRewardSpec... specs) {
        GiftcodeDef d = new GiftcodeDef(code);
        for (GiftRewardSpec s : specs) {
            if (s.templateId > 0 && isValidItemId(s.templateId)) d.rewards.add(s);
        }
        GIFTCODES.put(code, d);
    }

    private static boolean isValidItemId(int id) {
        return DataMain.ITEMS.isEmpty() || DataMain.ITEMS.containsKey(id);
    }

    static void saveGiftcodesNow() {
        GiftSnap snap;
        synchronized (WELFARE_LOCK) {
            Path file = resolveGiftcodeFile();
            if (file == null) return;
            snap = new GiftSnap(file, ++giftSeq, giftcodesToJsonLocked());
        }
        enqueueGiftSnap(snap);
    }

    private static void enqueueGiftSnap(GiftSnap snap) {
        if (snap == null || snap.path == null) return;
        LATEST_GIFT_SNAP.accumulateAndGet(snap, (c, n) -> (c == null || n.seq > c.seq) ? n : c);
        AsyncStoreIoExecutor.enqueueCoalesced("welfare:giftcodes", () -> {
            GiftSnap s = LATEST_GIFT_SNAP.get();
            if (s == null || s.path == null) return;
            synchronized (IO_LOCK) {
                if (s.seq <= lastGiftWrittenSeq) return;
                lastGiftWrittenSeq = s.seq;
                try { PlayerSaveScheduler.writeAtomicUtf8(s.path, s.json); }
                catch (Exception e) { System.err.println("[WelfareDataStore] Failed to save giftcodes: " + e.getMessage()); }
            }
        });
    }

    private static String playerStateToJson(PlayerWelfareState st) {
        StringBuilder sb = new StringBuilder(512);
        sb.append("{\n  \"onlineDate\": ").append(PlayerAccount.q(st.onlineDate))
          .append(",\n  \"onlineSecondsToday\": ").append(st.onlineSecondsToday)
          .append(",\n  \"claimedOnlineIds\": [");
        appendIntSet(sb, st.claimedOnlineIds);
        sb.append("],\n  \"totalRechargedVnd\": ").append(st.totalRechargedVnd)
          .append(",\n  \"claimedRechargeIds\": [");
        appendIntSet(sb, st.claimedRechargeIds);
        sb.append("],\n  \"lastAttendanceDate\": ").append(PlayerAccount.q(st.lastAttendanceDate))
          .append(",\n  \"attendanceCycleDay\": ").append(st.attendanceCycleDay)
          .append(",\n  \"redeemedGiftcodes\": [");
        boolean first = true;
        for (String c : st.redeemedGiftcodes) {
            if (!first) sb.append(',');
            first = false;
            sb.append(PlayerAccount.q(c));
        }
        return sb.append("]\n}\n").toString();
    }

    private static String giftcodesToJsonLocked() {
        StringBuilder sb = new StringBuilder(1024);
        sb.append("{\n  \"codes\": [\n");
        boolean first = true;
        for (GiftcodeDef d : GIFTCODES.values()) {
            if (!first) sb.append(",\n");
            first = false;
            sb.append("    {\"code\":").append(PlayerAccount.q(d.code))
              .append(",\"public\":").append(d.isPublic)
              .append(",\"expireAtMs\":").append(d.expireAtMs)
              .append(",\"maxUses\":").append(d.maxUses)
              .append(",\"usedCount\":").append(d.usedCount)
              .append(",\"rewards\":[");
            for (int i = 0; i < d.rewards.size(); i++) {
                if (i > 0) sb.append(',');
                GiftRewardSpec rw = d.rewards.get(i);
                sb.append("{\"id\":").append(rw.templateId).append(",\"q\":").append(rw.quantity)
                  .append(",\"locked\":").append(rw.locked).append('}');
            }
            sb.append("]}");
        }
        return sb.append("\n  ]\n}\n").toString();
    }

    private static void readIntSet(JsonValue arr, Set<Integer> out) {
        if (arr == null) return;
        for (JsonValue v = arr.child; v != null; v = v.next) out.add(v.asInt());
    }

    private static void appendIntSet(StringBuilder sb, Set<Integer> set) {
        boolean first = true;
        for (Integer id : set) { if (!first) sb.append(','); first = false; sb.append(id); }
    }
}
