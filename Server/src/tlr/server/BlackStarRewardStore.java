package tlr.server;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lưu/nạp JSON blackstar_rewards.json dưới IO_LOCK riêng & tính buff/hạn 24h Sao Đen (<= 160 dòng).
 */
final class BlackStarRewardStore {
    static final Object IO_LOCK = new Object();
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final String[] BUFF_NAMES = {
        "", "+20% Sức đánh", "+30% HP tối đa", "+30% KI tối đa", "+20% TNSM", "+25% Vàng rơi", "+8% Chí mạng", "+10% Hồi HP/KI 30s"
    };
    private static volatile Path overrideStorePath = null;
    private static long lastWrittenSeq = 0L;

    static final class Snapshot {
        final Path path; final long seq; final String json;
        Snapshot(Path path, long seq, String json) { this.path = path; this.seq = seq; this.json = json; }
    }

    static final class LoadedState {
        String lastScheduledDate = "";
        final Map<Integer, Map<Integer, Long>> rewards = new ConcurrentHashMap<>();
        final List<String> history = new ArrayList<>();
    }

    private BlackStarRewardStore() {}

    static void setOverridePath(Path path) { overrideStorePath = path; }
    static boolean hasOverride() { return overrideStorePath != null; }
    static String describeStarBuff(int star) { return (star >= 1 && star <= 7) ? BUFF_NAMES[star] : ""; }

    static long computeRewardExpiryMs(long now) {
        ZonedDateTime vn = Instant.ofEpochMilli(now).atZone(VN_ZONE);
        return (vn.getHour() >= 20) ? vn.plusDays(1).withHour(20).withMinute(0).withSecond(0).withNano(0).toInstant().toEpochMilli() : (now + 24L * 3_600_000L);
    }

    static void applyBuffMap(Map<Integer, Long> rw, PlayerAccount.EquipBonus eb, long now) {
        if (rw == null || rw.isEmpty()) return;
        for (Map.Entry<Integer, Long> e : rw.entrySet()) {
            if (e.getValue() <= now) continue;
            switch (e.getKey()) {
                case 1: eb.pctAtk += 20; break; case 2: eb.pctHp += 30; break; case 3: eb.pctMp += 30; break;
                case 4: eb.expPct += 20; break; case 5: eb.goldPct += 25; break; case 6: eb.critTenths += 80; break;
                case 7: eb.regen30sHpPct += 10; eb.regen30sKiPct += 10; break;
            }
        }
    }

    static Path resolveStorePath() {
        return overrideStorePath != null ? overrideStorePath
            : (PlayerAccount.hasSaveDir() ? TlrServerMain.resolveDataFile("blackstar_rewards.json") : null);
    }

    static String buildSnapshotJson(String lastScheduledDate, Map<Integer, Map<Integer, Long>> playerRewards, List<String> history, long now) {
        StringBuilder sb = new StringBuilder("{\n  \"lastScheduledDate\": ").append(PlayerAccount.q(lastScheduledDate)).append(",\n  \"rewards\": {");
        boolean fp = true;
        for (Map.Entry<Integer, Map<Integer, Long>> pe : playerRewards.entrySet()) {
            pe.getValue().entrySet().removeIf(se -> se.getValue() <= now);
            if (pe.getValue().isEmpty()) continue;
            if (!fp) sb.append(","); fp = false;
            sb.append("\n    ").append(PlayerAccount.q(String.valueOf(pe.getKey()))).append(": {");
            boolean fs = true;
            for (Map.Entry<Integer, Long> se : pe.getValue().entrySet()) {
                if (!fs) sb.append(", "); fs = false;
                sb.append(PlayerAccount.q(String.valueOf(se.getKey()))).append(": ").append(se.getValue());
            }
            sb.append("}");
        }
        sb.append("\n  },\n  \"history\": [");
        for (int i = 0; i < history.size(); i++) { if (i > 0) sb.append(", "); sb.append(PlayerAccount.q(history.get(i))); }
        return sb.append("]\n}\n").toString();
    }

    static void writeSnapshot(Snapshot snap) {
        if (snap == null || snap.path == null) return;
        synchronized (IO_LOCK) {
            if (snap.seq <= lastWrittenSeq) return;
            lastWrittenSeq = snap.seq;
            try {
                if (snap.path.getParent() != null) Files.createDirectories(snap.path.getParent());
                PlayerSaveScheduler.writeAtomicUtf8(snap.path, snap.json);
            } catch (Exception e) { System.err.println("[BlackStarEvent] Failed to save: " + e.getMessage()); }
        }
    }

    static LoadedState readFromDisk(Path path, long now) {
        LoadedState st = new LoadedState();
        if (path != null && !hasOverride() && !PlayerAccount.hasSaveDir()) path = null;
        if (path == null) return st;
        synchronized (IO_LOCK) {
            if (!Files.exists(path)) return st;
            try {
                String raw = Files.readString(path, StandardCharsets.UTF_8);
                JsonValue root = (raw != null && !raw.trim().isEmpty()) ? new JsonReader().parse(raw) : null;
                if (root == null) return st;
                st.lastScheduledDate = root.getString("lastScheduledDate", "");
                JsonValue rw = root.get("rewards");
                if (rw != null) for (JsonValue pn = rw.child; pn != null; pn = pn.next) {
                    int pid = parseIntSafe(pn.name); if (pid <= 0) continue;
                    Map<Integer, Long> map = new ConcurrentHashMap<>();
                    for (JsonValue sn = pn.child; sn != null; sn = sn.next) {
                        int s = parseIntSafe(sn.name); long exp = sn.asLong();
                        if (s >= 1 && s <= 7 && exp > now) map.put(s, exp);
                    }
                    if (!map.isEmpty()) st.rewards.put(pid, map);
                }
                JsonValue hist = root.get("history");
                if (hist != null) for (JsonValue h = hist.child; h != null && st.history.size() < 100; h = h.next) {
                    if (h.asString() != null && !h.asString().isEmpty()) st.history.add(h.asString());
                }
            } catch (Exception e) { System.err.println("[BlackStarEvent] Failed to load: " + e.getMessage()); }
        }
        return st;
    }

    static String formatPlayerBuffSummary(Map<Integer, Long> rw, long now) {
        if (rw == null || rw.isEmpty()) return "Hiện chưa có buff Ngọc Rồng Sao Đen nào.";
        StringBuilder sb = new StringBuilder();
        int count = 0;
        for (int s = 1; s <= 7; s++) {
            long exp = rw.getOrDefault(s, 0L);
            if (exp > now) {
                if (count == 0) sb.append("Buff Ngọc Rồng Sao Đen đang hưởng:");
                sb.append("\n- ").append(s).append(" sao (").append(describeStarBuff(s))
                  .append(") · còn ").append(formatRemain(exp - now));
                count++;
            }
        }
        return count > 0 ? sb.toString() : "Hiện chưa có buff Ngọc Rồng Sao Đen nào.";
    }

    private static String formatRemain(long remMs) {
        long sec = Math.max(1L, remMs / 1000L);
        if (sec < 60L) return sec + " giây";
        long min = sec / 60L;
        if (min < 60L) return min + " phút " + (sec % 60L) + " giây";
        return (min / 60L) + " giờ " + (min % 60L) + " phút";
    }

    private static int parseIntSafe(String s) { try { return Integer.parseInt(s.trim()); } catch (Exception e) { return -1; } }
}
