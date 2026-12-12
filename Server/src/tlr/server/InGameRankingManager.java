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
 *  - 8 danh mục: 1=Cấp độ, 2=Sức đánh, 3=HP, 4=KI, 5=Phú hộ, 6=Đệ tử, 7=Bang hội, 8=Săn Boss.
 *  - Cache Top 50 trong 15s/danh mục; ép classId trong 1..5 tránh NPE ở aey.a(e).b phía Client.
 */
public final class InGameRankingManager {
    public static final int RANK_LEVEL = 1;
    public static final int RANK_ATTACK = 2;
    public static final int RANK_HP = 3;
    public static final int RANK_KI = 4;
    public static final int RANK_GOLD = 5;
    public static final int RANK_PET = 6;
    public static final int RANK_CLAN = 7;
    public static final int RANK_BOSS = 8;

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
        final long sortTertiary;

        RankEntry(int rank, int playerId, String name, String scoreText, byte classId, long p1, long p2, long p3) {
            this.rank = rank;
            this.playerId = playerId;
            this.name = name;
            this.scoreText = scoreText;
            this.classId = classId;
            this.sortPrimary = p1;
            this.sortSecondary = p2;
            this.sortTertiary = p3;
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
            out.writeByte(8);
            out.writeInt(RANK_LEVEL);  out.writeUTF("Cấp độ");
            out.writeInt(RANK_ATTACK); out.writeUTF("Sức đánh");
            out.writeInt(RANK_HP);     out.writeUTF("HP");
            out.writeInt(RANK_KI);     out.writeUTF("KI");
            out.writeInt(RANK_GOLD);   out.writeUTF("Phú hộ");
            out.writeInt(RANK_PET);    out.writeUTF("Đệ tử");
            out.writeInt(RANK_CLAN);   out.writeUTF("Bang hội");
            out.writeInt(RANK_BOSS);   out.writeUTF("Săn Boss");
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
        if (rankId < RANK_LEVEL || rankId > RANK_BOSS) return List.of();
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
        if (rankId == RANK_CLAN) {
            synchronized (ClanDataStore.CLAN_LOCK) {
                for (ClanDataStore.ClanRecord c : ClanDataStore.CLANS_BY_ID.values()) {
                    if (c == null || c.id <= 0 || c.name == null || c.name.trim().isEmpty()) continue;
                    int lv = Math.max(1, c.level);
                    long exp = Math.max(0L, c.contributionPoints);
                    raw.add(new RankEntry(0, c.id, c.name.trim(), "Lv." + lv + " · " + formatVnNumber(exp) + " EXP", (byte) 1, lv, exp, c.members.size()));
                }
            }
        } else {
            for (PlayerAccount acc : PlayerAccount.ACCOUNTS.values()) {
                if (acc == null || !acc.hasCharacter || acc.isBoss || acc.name == null || acc.name.trim().isEmpty()) continue;
                String cleanName = acc.name.trim();
                long totalPower = PlayerPowerRankingManager.computeTotalPower(acc);
                long primary, secondary = totalPower, tertiary = 0L;
                byte cls = clampClassId(acc.classId);
                String scoreText;
                switch (rankId) {
                    case RANK_LEVEL:
                        primary = Math.max(1, acc.level); scoreText = "Lv." + primary; break;
                    case RANK_ATTACK:
                        primary = acc.attack > 0L ? acc.attack : Math.max(0L, acc.nroDameg); scoreText = formatVnNumber(primary); break;
                    case RANK_HP:
                        primary = Math.max(0L, acc.maxHp); scoreText = formatVnNumber(primary); break;
                    case RANK_KI:
                        primary = Math.max(0L, acc.maxMp); scoreText = formatVnNumber(primary); break;
                    case RANK_GOLD:
                        primary = Math.max(0L, acc.gold); scoreText = formatVnNumber(primary) + " Vàng"; break;
                    case RANK_PET:
                        if (acc.pet == null || !acc.pet.exists) continue;
                        primary = Math.max(1, acc.pet.level); secondary = Math.max(0L, acc.pet.attack); tertiary = Math.max(0L, acc.pet.maxHp);
                        cls = clampClassId(acc.pet.classId); scoreText = "Lv." + primary + " · SĐ " + formatVnNumber(secondary); break;
                    case RANK_BOSS:
                        primary = Math.max(0, acc.bossKills); scoreText = formatVnNumber(primary) + " Boss"; break;
                    default:
                        return List.of();
                }
                raw.add(new RankEntry(0, acc.playerId, cleanName, scoreText, cls, primary, secondary, tertiary));
            }
        }

        raw.sort(Comparator.comparingLong((RankEntry e) -> e.sortPrimary).reversed()
            .thenComparing(Comparator.comparingLong((RankEntry e) -> e.sortSecondary).reversed())
            .thenComparing(Comparator.comparingLong((RankEntry e) -> e.sortTertiary).reversed())
            .thenComparing(e -> e.name.toLowerCase(Locale.ROOT))
            .thenComparingInt(e -> e.playerId));

        int count = Math.min(TOP_LIMIT, raw.size());
        List<RankEntry> top = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            RankEntry src = raw.get(i);
            top.add(new RankEntry(i + 1, src.playerId, src.name, src.scoreText, src.classId, src.sortPrimary, src.sortSecondary, src.sortTertiary));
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
