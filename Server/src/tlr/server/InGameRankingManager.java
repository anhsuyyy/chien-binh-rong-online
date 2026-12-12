package tlr.server;

import java.io.DataInputStream;
import java.io.IOException;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bảng Xếp Hạng trong game (cmd=40, <= 280 dòng):
 *  - 4 danh mục chuẩn: 1=Sức mạnh (tổng sức mạnh EXP giống Web BXH), 2=Cấp độ, 3=Sức đánh, 4=Phú hộ.
 *  - Cache Top 50 trong 15s/danh mục; ép classId trong 1..5 tránh NPE ở aey.a(e).b phía Client.
 */
public final class InGameRankingManager {
    public static final int RANK_POWER = 1;
    public static final int RANK_LEVEL = 2;
    public static final int RANK_ATTACK = 3;
    public static final int RANK_GOLD = 4;

    public static final int TOP_LIMIT = 50;
    public static final long CACHE_TTL_MS = 15_000L;

    static final class RankEntry {
        final int rank;
        final int playerId;
        final String name;
        final String scoreText;
        final byte classId;
        final long sortPrimary;
        final long sortSecondary;

        RankEntry(int rank, int playerId, String name, String scoreText, byte classId, long p1, long p2) {
            this.rank = rank;
            this.playerId = playerId;
            this.name = name;
            this.scoreText = scoreText;
            this.classId = classId;
            this.sortPrimary = p1;
            this.sortSecondary = p2;
        }
    }

    private static final class CachedBoard {
        final long expiresAtMs;
        final List<RankEntry> entries;

        CachedBoard(long expiresAtMs, List<RankEntry> entries) {
            this.expiresAtMs = expiresAtMs;
            this.entries = entries;
        }
    }

    private static final ConcurrentHashMap<Integer, CachedBoard> CACHE = new ConcurrentHashMap<>();

    private InGameRankingManager() {}

    public static void sendCategories(PlayerAccount p) {
        if (!FeatureFlags.ENABLE_IN_GAME_RANKINGS || p == null || p.conn == null || !p.conn.isConnected()) return;
        PacketWriter.send(p.conn, 40, out -> {
            out.writeByte(0);
            out.writeByte(4);
            out.writeInt(RANK_POWER);  out.writeUTF("Sức mạnh");
            out.writeInt(RANK_LEVEL);  out.writeUTF("Cấp độ");
            out.writeInt(RANK_ATTACK); out.writeUTF("Sức đánh");
            out.writeInt(RANK_GOLD);   out.writeUTF("Phú hộ");
        });
    }

    public static void handlePacket(PlayerAccount p, DataInputStream in) throws IOException {
        if (!FeatureFlags.ENABLE_IN_GAME_RANKINGS || p == null || !p.hasCharacter || in == null) return;
        byte sub = in.readByte();
        if (sub == 0) {
            int rankId = in.readInt();
            List<RankEntry> list = getTopList(rankId, System.currentTimeMillis());
            if (p.conn != null && p.conn.isConnected()) {
                PacketWriter.send(p.conn, 40, out -> writeRankingResponse(out, rankId, list));
            }
        }
    }

    static void writeRankingResponse(java.io.DataOutputStream out, int rankId, List<RankEntry> list) throws IOException {
        out.writeByte(1);
        out.writeInt(rankId);
        out.writeInt(list.size());
        for (RankEntry e : list) {
            out.writeInt(e.rank);
            out.writeInt(e.playerId);
            out.writeUTF(e.name);
            out.writeUTF(e.scoreText);
            out.writeByte(clampClassId(e.classId));
        }
    }

    static List<RankEntry> getTopList(int rankId, long nowMs) {
        if (rankId < RANK_POWER || rankId > RANK_GOLD) return List.of();
        CachedBoard cached = CACHE.get(rankId);
        if (cached != null && nowMs < cached.expiresAtMs) {
            return cached.entries;
        }
        List<RankEntry> built = buildTopList(rankId);
        CACHE.put(rankId, new CachedBoard(nowMs + CACHE_TTL_MS, built));
        return built;
    }

    private static List<RankEntry> buildTopList(int rankId) {
        List<RankEntry> raw = new ArrayList<>();
        for (PlayerAccount acc : PlayerAccount.ACCOUNTS.values()) {
            if (acc == null || !acc.hasCharacter || acc.isBoss) continue;
            if (acc.name == null || acc.name.trim().isEmpty()) continue;

            String cleanName = acc.name.trim();
            long totalPower = PlayerPowerRankingManager.computeTotalPower(acc);
            long primary;
            long secondary = totalPower;
            String scoreText;

            switch (rankId) {
                case RANK_POWER:
                    primary = totalPower;
                    secondary = Math.max(1, acc.level);
                    scoreText = formatVnNumber(totalPower);
                    break;
                case RANK_LEVEL:
                    primary = Math.max(1, acc.level);
                    scoreText = "Lv." + primary;
                    break;
                case RANK_ATTACK: {
                    long atk = acc.attack > 0L ? acc.attack : Math.max(0L, acc.nroDameg);
                    primary = atk;
                    scoreText = formatVnNumber(atk);
                    break;
                }
                case RANK_GOLD:
                    primary = Math.max(0L, acc.gold);
                    scoreText = formatVnNumber(primary) + " Vàng";
                    break;
                default:
                    return List.of();
            }
            raw.add(new RankEntry(0, acc.playerId, cleanName, scoreText, clampClassId(acc.classId), primary, secondary));
        }

        raw.sort(Comparator.comparingLong((RankEntry e) -> e.sortPrimary).reversed()
            .thenComparing(Comparator.comparingLong((RankEntry e) -> e.sortSecondary).reversed())
            .thenComparing(e -> e.name.toLowerCase(Locale.ROOT))
            .thenComparingInt(e -> e.playerId));

        int count = Math.min(TOP_LIMIT, raw.size());
        List<RankEntry> top = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            RankEntry src = raw.get(i);
            top.add(new RankEntry(i + 1, src.playerId, src.name, src.scoreText, src.classId, src.sortPrimary, src.sortSecondary));
        }
        return java.util.Collections.unmodifiableList(top);
    }

    public static byte clampClassId(byte classId) {
        return (classId >= 1 && classId <= 5) ? classId : (byte) 1;
    }

    public static String formatVnNumber(long val) {
        DecimalFormatSymbols sym = new DecimalFormatSymbols(Locale.ROOT);
        sym.setGroupingSeparator('.');
        DecimalFormat df = new DecimalFormat("#,###", sym);
        return df.format(val);
    }

    static void invalidateCacheForTest() {
        CACHE.clear();
    }
}
