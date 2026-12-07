package tlr.server;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Lưu trữ đồ thị Bạn bè & Lời mời kết bạn tại Server/data/friends-social.json:
 *  - Tách riêng hoàn toàn khỏi Server/data/players/*.json.
 */
final class FriendSocialStore {
    static final class SocialRecord {
        final LinkedHashSet<Integer> friends = new LinkedHashSet<>();
        final LinkedHashSet<Integer> received = new LinkedHashSet<>();
        final LinkedHashSet<Integer> sent = new LinkedHashSet<>();
    }

    private static final Map<Integer, SocialRecord> RECORDS = new HashMap<>();
    private static boolean loaded = false;
    private static Path overrideStorePath = null;

    private FriendSocialStore() {}

    static synchronized void setStorePathForTest(Path path) {
        overrideStorePath = path;
        RECORDS.clear();
        loaded = false;
    }

    static synchronized void clearCacheForTest() {
        RECORDS.clear();
        loaded = false;
    }

    private static Path resolveStorePath() {
        return overrideStorePath != null
            ? overrideStorePath
            : TlrServerMain.resolveDataFile("friends-social.json");
    }

    static synchronized void loadIfNeeded() {
        if (loaded) {
            return;
        }
        loaded = true;
        RECORDS.clear();
        Path store = resolveStorePath();
        if (store == null || !Files.exists(store)) {
            return;
        }
        try {
            String raw = Files.readString(store, StandardCharsets.UTF_8);
            if (raw == null || raw.trim().isEmpty()) {
                return;
            }
            JsonValue root = new JsonReader().parse(raw);
            JsonValue players = root != null ? root.get("players") : null;
            if (players == null) {
                return;
            }
            for (JsonValue node = players.child; node != null; node = node.next) {
                int pid;
                try {
                    pid = Integer.parseInt(node.name);
                } catch (Exception e) {
                    continue;
                }
                if (pid <= 0) {
                    continue;
                }
                SocialRecord rec = recordOf(pid);
                readIntArray(node.get("f"), rec.friends);
                readIntArray(node.get("r"), rec.received);
                readIntArray(node.get("s"), rec.sent);
            }
        } catch (Exception e) {
            System.err.println("[FriendSocialStore] Failed to load friends-social.json: " + e.getMessage());
        }
    }

    private static void readIntArray(JsonValue arr, Set<Integer> out) {
        if (arr == null) {
            return;
        }
        for (JsonValue v = arr.child; v != null; v = v.next) {
            int id = v.asInt();
            if (id > 0) {
                out.add(id);
            }
        }
    }

    static synchronized void saveStore() {
        Path store = resolveStorePath();
        if (store == null) {
            return;
        }
        try {
            if (store.getParent() != null) {
                Files.createDirectories(store.getParent());
            }
            StringBuilder sb = new StringBuilder(1024);
            sb.append("{\n  \"players\": {\n");
            boolean firstPlayer = true;
            for (Map.Entry<Integer, SocialRecord> e : RECORDS.entrySet()) {
                SocialRecord r = e.getValue();
                if (r.friends.isEmpty() && r.received.isEmpty() && r.sent.isEmpty()) {
                    continue;
                }
                if (!firstPlayer) {
                    sb.append(",\n");
                }
                firstPlayer = false;
                sb.append("    \"").append(e.getKey()).append("\": {\"f\":[");
                appendIntSet(sb, r.friends);
                sb.append("],\"r\":[");
                appendIntSet(sb, r.received);
                sb.append("],\"s\":[");
                appendIntSet(sb, r.sent);
                sb.append("]}");
            }
            sb.append("\n  }\n}\n");
            Path tmp = store.resolveSibling(store.getFileName().toString() + ".tmp");
            Files.writeString(tmp, sb.toString(), StandardCharsets.UTF_8);
            Files.move(tmp, store, StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            System.err.println("[FriendSocialStore] Failed to save friends-social.json: " + e.getMessage());
        }
    }

    private static void appendIntSet(StringBuilder sb, Set<Integer> set) {
        boolean first = true;
        for (Integer id : set) {
            if (!first) {
                sb.append(',');
            }
            first = false;
            sb.append(id);
        }
    }

    static synchronized SocialRecord recordOf(int playerId) {
        loadIfNeeded();
        return RECORDS.computeIfAbsent(playerId, k -> new SocialRecord());
    }
}
