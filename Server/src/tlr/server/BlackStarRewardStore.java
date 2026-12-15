package tlr.server;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Lưu/nạp JSON blackstar_rewards.json dưới IO_LOCK riêng & tính buff/hạn 24h Sao Đen (<= 160 dòng).
 */
final class BlackStarRewardStore {
    static final Object IO_LOCK = new Object();
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final String[] BUFF_NAMES = {"", "+10% Sức đánh", "+15% HP tối đa", "+15% KI tối đa", "+20% TNSM & Vàng", "+10% Chí mạng", "+20% Phản sát thương", "+100 Ngọc xanh"};
    private static volatile Path overrideStorePath = null;
    private static long lastWrittenSeq = 0L;
    private static final AtomicReference<Snapshot> LATEST_SNAP = new AtomicReference<>();

    static final class Snapshot { final Path path; final long seq; final String json; Snapshot(Path p, long s, String j) { path = p; seq = s; json = j; } }

    static final class LoadedState {
        String lastScheduledDate = "", star7ClaimedDate = "";
        final Set<Integer> star7ClaimedIds = ConcurrentHashMap.newKeySet();
        final Map<Integer, Map<Integer, Long>> rewards = new ConcurrentHashMap<>();
        final List<String> history = new ArrayList<>();
    }

    private BlackStarRewardStore() {}

    static void setOverridePath(Path path) { AsyncStoreIoExecutor.flushAllSync(3000L); overrideStorePath = path; LATEST_SNAP.set(null); }
    static boolean hasOverride() { return overrideStorePath != null; }
    static String describeStarBuff(int star) { return (star >= 1 && star <= 7) ? BUFF_NAMES[star] : ""; }
    static String vnDateString(long now) { return Instant.ofEpochMilli(now).atZone(VN_ZONE).toLocalDate().toString(); }

    static long computeRewardExpiryMs(long now) {
        ZonedDateTime vn = Instant.ofEpochMilli(now).atZone(VN_ZONE);
        return (vn.getHour() >= 20) ? vn.plusDays(1).withHour(20).withMinute(0).withSecond(0).withNano(0).toInstant().toEpochMilli() : (now + 24L * 3_600_000L);
    }

    static void applyBuffMap(Map<Integer, Long> rw, PlayerAccount.EquipBonus eb, long now) {
        if (rw == null || rw.isEmpty()) return;
        for (Map.Entry<Integer, Long> e : rw.entrySet()) {
            if (e.getValue() <= now) continue;
            switch (e.getKey()) {
                case 1: eb.pctAtk += 10; break; case 2: eb.pctHp += 15; break; case 3: eb.pctMp += 15; break;
                case 4: eb.expPct += 20; eb.goldPct += 20; break; case 5: eb.critTenths += 100; break; case 6: eb.reflectPct += 20; break;
            }
        }
    }

    static Path resolveStorePath() {
        return overrideStorePath != null ? overrideStorePath
            : (PlayerAccount.hasSaveDir() ? TlrServerMain.resolveDataFile("blackstar_rewards.json") : null);
    }

    static String buildSnapshotJson(String lastScheduledDate, String star7ClaimedDate, Set<Integer> star7ClaimedIds,
            Map<Integer, Map<Integer, Long>> playerRewards, List<String> history, long now) {
        String today = vnDateString(now);
        boolean sameDay = today.equals(star7ClaimedDate);
        StringBuilder sb = new StringBuilder("{\n  \"lastScheduledDate\": ").append(PlayerAccount.q(lastScheduledDate))
            .append(",\n  \"star7ClaimedDate\": ").append(PlayerAccount.q(sameDay ? star7ClaimedDate : today))
            .append(",\n  \"star7ClaimedIds\": [");
        if (sameDay && star7ClaimedIds != null && !star7ClaimedIds.isEmpty()) {
            List<Integer> sorted = new ArrayList<>(star7ClaimedIds);
            Collections.sort(sorted);
            for (int i = 0; i < sorted.size(); i++) { if (i > 0) sb.append(", "); sb.append(sorted.get(i)); }
        }
        sb.append("],\n  \"rewards\": {");
        boolean fp = true;
        for (Map.Entry<Integer, Map<Integer, Long>> pe : playerRewards.entrySet()) {
            pe.getValue().entrySet().removeIf(se -> se.getKey() < 1 || se.getKey() > 6 || se.getValue() <= now);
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
        LATEST_SNAP.accumulateAndGet(snap, (c, n) -> (c == null || n.seq > c.seq) ? n : c);
        AsyncStoreIoExecutor.enqueueCoalesced("blackstar", BlackStarRewardStore::flushLatest);
    }

    private static void flushLatest() {
        Snapshot snap = LATEST_SNAP.get();
        if (snap == null || snap.path == null) return;
        synchronized (IO_LOCK) {
            if (snap.seq <= lastWrittenSeq) return;
            lastWrittenSeq = snap.seq;
            try { PlayerSaveScheduler.writeAtomicUtf8(snap.path, snap.json); }
            catch (Exception e) { System.err.println("[BlackStarEvent] Failed to save: " + e.getMessage()); }
        }
    }

    static LoadedState readFromDisk(Path path, long now) {
        AsyncStoreIoExecutor.flushAllSync(3000L);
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
                String today = vnDateString(now);
                String s7Date = root.getString("star7ClaimedDate", "");
                st.star7ClaimedDate = today;
                if (today.equals(s7Date)) {
                    JsonValue s7 = root.get("star7ClaimedIds");
                    if (s7 != null) for (JsonValue v = s7.child; v != null; v = v.next) if (v.asInt() > 0) st.star7ClaimedIds.add(v.asInt());
                }
                JsonValue rw = root.get("rewards");
                if (rw != null) for (JsonValue pn = rw.child; pn != null; pn = pn.next) {
                    int pid = parseIntSafe(pn.name); if (pid <= 0) continue;
                    Map<Integer, Long> map = new ConcurrentHashMap<>();
                    for (JsonValue sn = pn.child; sn != null; sn = sn.next) {
                        int s = parseIntSafe(sn.name); long exp = sn.asLong();
                        if (s >= 1 && s <= 6 && exp > now) map.put(s, exp);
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

    static String formatPlayerBuffSummary(Map<Integer, Long> rw, boolean star7ClaimedToday, long now) {
        StringBuilder sb = new StringBuilder();
        int count = 0;
        if (rw != null) {
            for (int s = 1; s <= 6; s++) {
                long exp = rw.getOrDefault(s, 0L);
                if (exp > now) {
                    if (count == 0) sb.append("Buff Ngọc Rồng Sao Đen đang hưởng:");
                    sb.append("\n- ").append(s).append(" sao (").append(describeStarBuff(s)).append(") · còn ").append(formatRemain(exp - now));
                    count++;
                }
            }
        }
        if (star7ClaimedToday) {
            if (count == 0) sb.append("Buff Ngọc Rồng Sao Đen đang hưởng:");
            sb.append("\n- 7 sao: Đã nhận 100 Ngọc xanh hôm nay");
            count++;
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

    static String formatHoldRemain(int s) { int m = s / 60, sec = s % 60; return m > 0 ? (sec > 0 ? (m + " phút " + sec + " giây") : (m + " phút")) : (sec + " giây"); }

    static void dispatchWinRewards(int star, Set<Integer> recipients, List<Integer> s7New, List<Integer> s7Dup, PlayerAccount winner, boolean hadProt) {
        if (star == 7) {
            if (hadProt && winner != null) {
                synchronized (winner) { winner.recalcStats(false); }
                if (winner.conn == null || !winner.conn.isConnected()) PacketWriter.syncPlayerHpMpToZone(winner);
            }
            for (int pid : s7New) {
                PlayerAccount online = (winner != null && pid == winner.playerId) ? winner : PlayerTradeExecutor.findOnlinePlayer(pid);
                if (online != null && online.conn != null && online.conn.isConnected()) {
                    synchronized (online) { online.gem = MailboxManager.safeAdd(online.gem, 100L); }
                    PacketWriter.sendCurrencies(online.conn, online); PacketWriter.sendFullMyPlayerRefresh(online.conn, online);
                    PlayerSaveScheduler.requestUrgentSave(online); PacketWriter.sendToast(online.conn, "Nhận +100 Ngọc xanh từ Ngọc Rồng Sao Đen 7 sao!");
                } else {
                    MailboxManager.sendSystemMail(pid, "Thưởng Ngọc Rồng Sao Đen 7 sao", "Chiến thắng Ngọc Rồng Sao Đen 7 sao! Nhận +100 Ngọc xanh.",
                        Collections.singletonList(new PlayerAccount.ItemInst(MailboxManager.ITEM_GEM, 100)));
                }
            }
            for (int pid : s7Dup) {
                PlayerAccount online = (winner != null && pid == winner.playerId) ? winner : PlayerTradeExecutor.findOnlinePlayer(pid);
                if (online != null && online.conn != null && online.conn.isConnected()) {
                    if (hadProt && online == winner) PacketWriter.sendFullMyPlayerRefresh(online.conn, online);
                    PacketWriter.sendToast(online.conn, "Bạn đã nhận 100 Ngọc xanh 7 sao hôm nay rồi.");
                }
            }
            return;
        }
        for (int pid : recipients) {
            PlayerAccount online = (winner != null && pid == winner.playerId) ? winner : PlayerTradeExecutor.findOnlinePlayer(pid);
            if (online != null) {
                synchronized (online) { online.recalcStats(false); }
                if (online.conn != null && online.conn.isConnected()) {
                    PacketWriter.sendFullMyPlayerRefresh(online.conn, online);
                    PacketWriter.sendToast(online.conn, "Chiến thắng Ngọc Rồng Sao Đen " + star + " sao (" + describeStarBuff(star) + " trong 24h)!");
                } else if (hadProt && online == winner) PacketWriter.syncPlayerHpMpToZone(online);
            }
        }
    }

    private static int parseIntSafe(String s) { try { return Integer.parseInt(s.trim()); } catch (Exception e) { return -1; } }
}
