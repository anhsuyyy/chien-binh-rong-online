package tlr.server;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Read-only public ranking using the same cumulative total EXP shown as Sức mạnh on the character sheet. */
public final class PlayerPowerRankingManager {
    private static final int DEFAULT_LIMIT = 10;
    private static final int MAX_LIMIT = 100;
    public static final long CACHE_TTL_MS = 15_000L;

    private static volatile String cachedJson = null;
    private static volatile long cachedAtMs = 0L;
    private static volatile int cachedLimit = -1;
    private static volatile List<RankedPlayer> cachedTop = null;

    private PlayerPowerRankingManager() {}

    public static synchronized void invalidateCache() {
        cachedJson = null;
        cachedAtMs = 0L;
        cachedLimit = -1;
        cachedTop = null;
    }

    public static void registerHttpRoutes(HttpServer http) {
        http.createContext("/api/player-power-ranking", PlayerPowerRankingManager::handleRequest);
    }

    static List<RankedPlayer> rankAccounts(Collection<PlayerAccount> accounts, int requestedLimit) {
        List<RankedPlayer> ranked = new ArrayList<>();
        if (accounts == null) return ranked;
        for (PlayerAccount account : accounts) {
            if (account == null || !account.hasCharacter || account.name == null || account.name.trim().isEmpty()) continue;
            ranked.add(new RankedPlayer(account.name.trim(), characterName(account.classId), planetName(account.classId),
                Math.max(1, account.level), computePlayerTotalPower(account)));
        }
        ranked.sort(Comparator.comparingLong((RankedPlayer player) -> player.power).reversed()
            .thenComparing(Comparator.comparingInt((RankedPlayer player) -> player.level).reversed())
            .thenComparing(player -> player.name.toLowerCase(Locale.ROOT)));
        int limit = Math.max(1, Math.min(MAX_LIMIT, requestedLimit));
        if (ranked.size() > limit) ranked = new ArrayList<>(ranked.subList(0, limit));
        for (int i = 0; i < ranked.size(); i++) ranked.get(i).rank = i + 1;
        return ranked;
    }

    static long computeTotalPower(PlayerAccount player) { return computePlayerTotalPower(player); }

    static long computePlayerTotalPower(PlayerAccount player) {
        if (player == null) return 0L;
        long total = Math.max(0L, player.exp);
        int level = Math.max(1, Math.min(80, player.level));
        for (int priorLevel = 1; priorLevel < level; priorLevel++) {
            long required = DataMain.expForLevel(priorLevel);
            if (Long.MAX_VALUE - total < required) return Long.MAX_VALUE / 2L;
            total += required;
        }
        return total;
    }

    private static void handleRequest(HttpExchange exchange) throws IOException {
        addCors(exchange);
        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
            return;
        }
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, "{\"ok\":false,\"error\":\"Chỉ hỗ trợ GET.\"}");
            return;
        }
        int limit = readLimit(exchange.getRequestURI().getRawQuery());
        sendJson(exchange, 200, getRankingJson(limit, System.currentTimeMillis()));
    }

    static String getRankingJson(int requestedLimit, long nowMs) {
        int limit = Math.max(1, Math.min(MAX_LIMIT, requestedLimit));
        synchronized (PlayerPowerRankingManager.class) {
            if (cachedJson != null && cachedLimit == limit && nowMs >= cachedAtMs && (nowMs - cachedAtMs) < CACHE_TTL_MS) {
                return cachedJson;
            }
            List<RankedPlayer> top = cachedTop;
            if (top == null || nowMs < cachedAtMs || (nowMs - cachedAtMs) >= CACHE_TTL_MS) {
                top = rankAccounts(PlayerAccount.ACCOUNTS.values(), MAX_LIMIT);
                cachedTop = top;
                cachedAtMs = nowMs;
            }
            List<RankedPlayer> sliced = top.size() > limit ? top.subList(0, limit) : top;
            String json = toJson(sliced);
            cachedLimit = limit;
            cachedJson = json;
            return json;
        }
    }

    private static int readLimit(String rawQuery) {
        if (rawQuery == null) return DEFAULT_LIMIT;
        for (String part : rawQuery.split("&")) {
            String[] pair = part.split("=", 2);
            if (pair.length == 2 && "limit".equals(pair[0])) {
                try { return Math.max(1, Math.min(MAX_LIMIT, Integer.parseInt(pair[1]))); }
                catch (NumberFormatException ignored) { return DEFAULT_LIMIT; }
            }
        }
        return DEFAULT_LIMIT;
    }

    private static String toJson(List<RankedPlayer> ranking) {
        StringBuilder json = new StringBuilder(128 + ranking.size() * 112);
        json.append("{\"ok\":true,\"metric\":\"totalPower\",\"players\":[");
        for (int i = 0; i < ranking.size(); i++) {
            if (i > 0) json.append(',');
            RankedPlayer player = ranking.get(i);
            json.append("{\"rank\":").append(player.rank)
                .append(",\"name\":\"").append(escapeJson(player.name))
                .append("\",\"character\":\"").append(escapeJson(player.character))
                .append("\",\"planet\":\"").append(escapeJson(player.planet))
                .append("\",\"level\":").append(player.level)
                .append(",\"power\":").append(player.power).append('}');
        }
        return json.append("]}").toString();
    }

    private static String escapeJson(String value) {
        StringBuilder escaped = new StringBuilder(value.length() + 8);
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch == '"' || ch == '\\') escaped.append('\\').append(ch);
            else if (ch < 0x20) escaped.append(String.format(Locale.ROOT, "\\u%04x", (int) ch));
            else escaped.append(ch);
        }
        return escaped.toString();
    }

    private static String characterName(byte classId) {
        switch (classId) {
            case 1: return "Goku";
            case 2: return "Vegeta";
            case 3: return "Piccolo";
            case 4: return "Gohan";
            case 5: return "Trunks";
            default: return "Chiến binh";
        }
    }

    private static String planetName(byte classId) {
        if (classId == 2) return "Xayda";
        if (classId == 3) return "Namek";
        return "Trái Đất";
    }

    private static void addCors(HttpExchange exchange) {
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, OPTIONS");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
    }

    private static void sendJson(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    static boolean verifySmokeCase() {
        PlayerAccount strongest = new PlayerAccount();
        strongest.username = "private-account-name";
        strongest.password = "private-password";
        strongest.hasCharacter = true;
        strongest.name = "Chiến binh \"Rồng\"";
        strongest.classId = 1;
        strongest.level = 2;
        strongest.exp = 5000L;
        PlayerAccount next = new PlayerAccount();
        next.hasCharacter = true;
        next.name = "Namek";
        next.classId = 3;
        next.level = 1;
        next.exp = 4000L;
        PlayerAccount noCharacter = new PlayerAccount();
        noCharacter.username = "must-not-appear";
        noCharacter.password = "also-private";
        noCharacter.name = "Account without character";
        noCharacter.exp = Long.MAX_VALUE;
        List<RankedPlayer> result = rankAccounts(List.of(next, noCharacter, strongest), 10);
        String json = toJson(result);
        return result.size() == 2 && result.get(0).rank == 1
            && result.get(0).power == DataMain.expForLevel(1) + strongest.exp
            && result.get(1).rank == 2 && result.get(1).power == next.exp && "Namek".equals(result.get(1).planet)
            && json.contains("Chiến binh \\\"Rồng\\\"") && !json.contains("private-account-name")
            && !json.contains("private-password") && !json.contains("must-not-appear");
    }

    static final class RankedPlayer {
        final String name;
        final String character;
        final String planet;
        final int level;
        final long power;
        int rank;

        RankedPlayer(String name, String character, String planet, int level, long power) {
            this.name = name;
            this.character = character;
            this.planet = planet;
            this.level = level;
            this.power = power;
        }
    }
}
