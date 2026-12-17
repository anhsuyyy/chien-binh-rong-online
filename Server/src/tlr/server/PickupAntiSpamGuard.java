package tlr.server;

import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bảo vệ chống spam nhặt đồ đa tầng (<= 240 dòng):
 *  - Giới hạn nhặt thủ công 5/1s & 15/5s (sliding window)
 *  - Chặn lặp cùng dropId >2 lần trong 1.2s
 *  - Khóa nguội 3s khi >=10 lỗi nhặt trong 5s & cooldown toast lỗi 1.5s
 *  - Điều tiết nhịp auto-pick server 400ms & trần 120 drop/khu.
 */
public final class PickupAntiSpamGuard {
    public static final int MAX_TRACKED_PLAYERS = 4096;
    public static final int MAX_PICKS_PER_SEC = 5;
    public static final int MAX_PICKS_PER_5SEC = 15;
    public static final long DUPLICATE_DROP_WINDOW_MS = 1_200L;
    public static final int MAX_SAME_DROP_ATTEMPTS = 2;
    public static final long FAIL_WINDOW_MS = 5_000L;
    public static final int MAX_FAILS_BEFORE_PENALTY = 10;
    public static final long FAIL_PENALTY_DURATION_MS = 3_000L;
    public static final long ERROR_TOAST_COOLDOWN_MS = 1_500L;
    public static final long AUTO_PICK_INTERVAL_MS = 400L;
    public static final int MAX_DROPS_PER_ZONE = 120;
    private static final long CLEANUP_INTERVAL_MS = 60_000L;
    private static final long IDLE_EVICT_MS = 600_000L;

    private static final ConcurrentHashMap<Integer, PlayerPickState> PLAYER_STATES = new ConcurrentHashMap<>();
    private static volatile long lastCleanupAtMs = Long.MIN_VALUE;

    private static final class PlayerPickState {
        volatile long lastSeenMs;
        final long[] pickTimes = new long[MAX_PICKS_PER_5SEC];
        int pickHead = 0;
        int lastDropId = Integer.MIN_VALUE;
        long lastDropFirstAtMs = Long.MIN_VALUE;
        int sameDropCount = 0;
        final long[] failTimes = new long[MAX_FAILS_BEFORE_PENALTY];
        int failHead = 0;
        long penaltyUntilMs = Long.MIN_VALUE;
        long lastErrorToastAtMs = Long.MIN_VALUE;
        long lastAutoPickAtMs = Long.MIN_VALUE;

        PlayerPickState(long nowMs) {
            this.lastSeenMs = nowMs;
            Arrays.fill(pickTimes, Long.MIN_VALUE);
            Arrays.fill(failTimes, Long.MIN_VALUE);
        }
    }

    private PickupAntiSpamGuard() {}

    public static boolean allowManualPickup(int playerId, int dropId, long nowMs) {
        if (!FeatureFlags.ENABLE_SERVER_ANTI_SPAM) return true;
        PlayerPickState st = getOrCreateState(playerId, nowMs);
        synchronized (st) {
            st.lastSeenMs = nowMs;
            if (st.penaltyUntilMs != Long.MIN_VALUE && nowMs < st.penaltyUntilMs) return false;

            int count1s = 0;
            int count5s = 0;
            for (long ts : st.pickTimes) {
                if (ts == Long.MIN_VALUE || nowMs < ts) continue;
                long age = nowMs - ts;
                if (age < 1_000L) count1s++;
                if (age < 5_000L) count5s++;
            }
            if (count1s >= MAX_PICKS_PER_SEC || count5s >= MAX_PICKS_PER_5SEC) return false;

            boolean dupBlocked = false;
            if (dropId == st.lastDropId && st.lastDropFirstAtMs != Long.MIN_VALUE
                    && nowMs >= st.lastDropFirstAtMs && (nowMs - st.lastDropFirstAtMs) < DUPLICATE_DROP_WINDOW_MS) {
                st.sameDropCount++;
                if (st.sameDropCount > MAX_SAME_DROP_ATTEMPTS) dupBlocked = true;
            } else {
                st.lastDropId = dropId;
                st.lastDropFirstAtMs = nowMs;
                st.sameDropCount = 1;
            }
            st.pickTimes[st.pickHead] = nowMs;
            st.pickHead = (st.pickHead + 1) % st.pickTimes.length;
            return !dupBlocked;
        }
    }

    public static void recordPickupFailure(int playerId, long nowMs) {
        if (!FeatureFlags.ENABLE_SERVER_ANTI_SPAM) return;
        PlayerPickState st = getOrCreateState(playerId, nowMs);
        synchronized (st) {
            st.lastSeenMs = nowMs;
            if (st.penaltyUntilMs != Long.MIN_VALUE && nowMs < st.penaltyUntilMs) return;
            st.failTimes[st.failHead] = nowMs;
            st.failHead = (st.failHead + 1) % st.failTimes.length;
            int failsInWin = 0;
            for (long ts : st.failTimes) {
                if (ts != Long.MIN_VALUE && nowMs >= ts && (nowMs - ts) < FAIL_WINDOW_MS) failsInWin++;
            }
            if (failsInWin >= MAX_FAILS_BEFORE_PENALTY) {
                st.penaltyUntilMs = nowMs + FAIL_PENALTY_DURATION_MS;
                Arrays.fill(st.failTimes, Long.MIN_VALUE);
                st.failHead = 0;
            }
        }
    }

    public static boolean shouldSendErrorToast(int playerId, long nowMs) {
        if (!FeatureFlags.ENABLE_SERVER_ANTI_SPAM) return true;
        PlayerPickState st = getOrCreateState(playerId, nowMs);
        synchronized (st) {
            st.lastSeenMs = nowMs;
            if (st.lastErrorToastAtMs == Long.MIN_VALUE || nowMs < st.lastErrorToastAtMs
                    || (nowMs - st.lastErrorToastAtMs) >= ERROR_TOAST_COOLDOWN_MS) {
                st.lastErrorToastAtMs = nowMs;
                return true;
            }
            return false;
        }
    }

    public static boolean allowAutoPickTick(int playerId, long nowMs) {
        if (!FeatureFlags.ENABLE_SERVER_ANTI_SPAM) return true;
        PlayerPickState st = getOrCreateState(playerId, nowMs);
        synchronized (st) {
            st.lastSeenMs = nowMs;
            if (st.lastAutoPickAtMs == Long.MIN_VALUE || nowMs < st.lastAutoPickAtMs
                    || (nowMs - st.lastAutoPickAtMs) >= AUTO_PICK_INTERVAL_MS) {
                st.lastAutoPickAtMs = nowMs;
                return true;
            }
            return false;
        }
    }

    public static int enforceZoneDropCap(GameWorld.ZoneInstance z, long nowMs) {
        if (!FeatureFlags.ENABLE_SERVER_ANTI_SPAM || z == null || z.drops.size() < MAX_DROPS_PER_ZONE) return 0;
        int removed = 0;
        int guard = 0;
        while (z.drops.size() >= MAX_DROPS_PER_ZONE && guard++ < MAX_DROPS_PER_ZONE * 2) {
            GameWorld.GroundDrop victim = selectEvictionVictim(z, nowMs);
            if (victim == null) break;
            if (z.drops.remove(victim.dropId, victim)) {
                removed++;
                final int did = victim.dropId;
                z.broadcast(20, out -> {
                    out.writeByte(1);
                    out.writeInt(did);
                });
            }
        }
        return removed;
    }

    private static GameWorld.GroundDrop selectEvictionVictim(GameWorld.ZoneInstance z, long nowMs) {
        GameWorld.GroundDrop best = null;
        boolean bestExpired = false;
        int bestPrio = Integer.MAX_VALUE;
        long bestCreatedAt = Long.MAX_VALUE;
        for (GameWorld.GroundDrop d : z.drops.values()) {
            if (d == null) continue;
            if (FeatureFlags.ENABLE_BLACK_STAR_EVENT && BlackStarEventManager.isEventBallDrop(z.mapId, z.zoneId, d.dropId)) continue;
            boolean expired = nowMs >= d.expireAtMs;
            int prio = expired ? -1 : dropPriority(d);
            if (best == null
                    || (expired && !bestExpired)
                    || (expired == bestExpired && (prio < bestPrio
                        || (prio == bestPrio && (d.createdAtMs < bestCreatedAt
                            || (d.createdAtMs == bestCreatedAt && d.dropId < best.dropId)))))) {
                best = d;
                bestExpired = expired;
                bestPrio = prio;
                bestCreatedAt = d.createdAtMs;
            }
        }
        return best;
    }

    static int dropPriority(GameWorld.GroundDrop d) {
        int id = d.templateId;
        if (id == 174 || id == 102 || (id >= 103 && id <= 109)
                || (id >= 182 && id <= 188) || (id >= 289 && id <= 295) || (id >= 388 && id <= 394)
                || id == 162 || id == 177 || id == 180 || id == 181
                || id == 204 || id == 205 || id == 337 || id == 338 || id == 374
                || id == PetCardService.ITEM_MASTER_POT_BOOK || id == PetCardService.ITEM_PET_POT_BOOK
                || id == ForgeConfig.ITEM_PROTECT_STONE) {
            return 2;
        }
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(id);
        if (tpl != null && tpl.type == 75) return 2;
        if ((id >= 117 && id <= 151) || d.equipQuality >= 1
                || (tpl != null && (tpl.type == 5 || tpl.type == 6 || tpl.type == 17 || tpl.type == 27))) {
            return 1;
        }
        return 0;
    }

    public static void onPlayerRemoved(int playerId) {
        PLAYER_STATES.remove(playerId);
    }

    public static void cleanupIfNeeded(long nowMs) {
        if (lastCleanupAtMs != Long.MIN_VALUE && nowMs >= lastCleanupAtMs && (nowMs - lastCleanupAtMs) < CLEANUP_INTERVAL_MS) return;
        lastCleanupAtMs = nowMs;
        PLAYER_STATES.values().removeIf(s -> s.lastSeenMs != Long.MIN_VALUE && nowMs > s.lastSeenMs && (nowMs - s.lastSeenMs) > IDLE_EVICT_MS);
    }

    private static PlayerPickState getOrCreateState(int playerId, long nowMs) {
        cleanupIfNeeded(nowMs);
        PlayerPickState st = PLAYER_STATES.get(playerId);
        if (st != null) return st;
        if (PLAYER_STATES.size() >= MAX_TRACKED_PLAYERS) {
            PLAYER_STATES.values().removeIf(s -> s.lastSeenMs != Long.MIN_VALUE && nowMs > s.lastSeenMs && (nowMs - s.lastSeenMs) > IDLE_EVICT_MS);
            if (PLAYER_STATES.size() >= MAX_TRACKED_PLAYERS) {
                Integer oldestKey = null;
                long oldestTs = Long.MAX_VALUE;
                for (Map.Entry<Integer, PlayerPickState> e : PLAYER_STATES.entrySet()) {
                    long ts = e.getValue().lastSeenMs;
                    if (ts < oldestTs) {
                        oldestTs = ts;
                        oldestKey = e.getKey();
                    }
                }
                if (oldestKey != null) PLAYER_STATES.remove(oldestKey);
            }
        }
        return PLAYER_STATES.computeIfAbsent(playerId, k -> new PlayerPickState(nowMs));
    }
}
