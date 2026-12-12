import java.util.Arrays;

/**
 * Zero-GC client tracker for active Black Star Dragon Ball holders in current zone (cmd=92 sub=62, <= 120 lines).
 */
public final class BlackStarClientState {
    private static final int MAX_HOLDERS = 16;
    private static final int[] PIDS = new int[MAX_HOLDERS];
    private static final int[] STARS = new int[MAX_HOLDERS];
    private static final int[] MULTS = new int[MAX_HOLDERS];
    private static final long[] EXPIRE_MS = new long[MAX_HOLDERS];
    private static final int[] CACHED_HEAD_SEC = new int[MAX_HOLDERS];
    private static final int[] CACHED_HEAD_MULT = new int[MAX_HOLDERS];
    private static final String[] CACHED_HEAD_STR = new String[MAX_HOLDERS];
    private static final int[] CACHED_EDGE_SEC = new int[MAX_HOLDERS];
    private static final String[] CACHED_EDGE_NAME = new String[MAX_HOLDERS];
    private static final String[] CACHED_EDGE_LEFT = new String[MAX_HOLDERS];
    private static final String[] CACHED_EDGE_RIGHT = new String[MAX_HOLDERS];
    private static final acx[] STAR_ICONS = new acx[8];

    private BlackStarClientState() {}

    public static synchronized void clear() {
        Arrays.fill(PIDS, 0); Arrays.fill(STARS, 0); Arrays.fill(MULTS, 1); Arrays.fill(EXPIRE_MS, 0L);
        Arrays.fill(CACHED_HEAD_SEC, -1); Arrays.fill(CACHED_HEAD_MULT, 1); Arrays.fill(CACHED_HEAD_STR, null);
        Arrays.fill(CACHED_EDGE_SEC, -1); Arrays.fill(CACHED_EDGE_NAME, null);
        Arrays.fill(CACHED_EDGE_LEFT, null); Arrays.fill(CACHED_EDGE_RIGHT, null);
    }

    public static synchronized void handlePacket(aee in) {
        if (in == null) return;
        try {
            int action = in.c() & 0xFF;
            if (action == 0) { clear(); return; }
            if (action != 1) return;
            int pid = in.e(), star = in.c() & 0xFF, mult = in.c() & 0xFF, remainSec = in.e();
            if (pid <= 0) return;
            if (star <= 0) {
                for (int i = 0; i < MAX_HOLDERS; i++) if (PIDS[i] == pid) clearSlot(i);
                return;
            }
            int slot = findOrAllocSlot(pid);
            PIDS[slot] = pid;
            STARS[slot] = Math.min(7, star);
            MULTS[slot] = (mult == 3 || mult == 7) ? mult : 1;
            EXPIRE_MS[slot] = System.currentTimeMillis() + Math.max(0, remainSec) * 1000L;
            CACHED_HEAD_SEC[slot] = -1;
            CACHED_EDGE_SEC[slot] = -1;
            CACHED_EDGE_NAME[slot] = null;
        } catch (Throwable ignored) {}
    }

    private static void clearSlot(int idx) {
        PIDS[idx] = 0; STARS[idx] = 0; MULTS[idx] = 1; EXPIRE_MS[idx] = 0L;
        CACHED_HEAD_SEC[idx] = -1; CACHED_HEAD_STR[idx] = null;
        CACHED_EDGE_SEC[idx] = -1; CACHED_EDGE_NAME[idx] = null;
        CACHED_EDGE_LEFT[idx] = null; CACHED_EDGE_RIGHT[idx] = null;
    }

    private static int findOrAllocSlot(int pid) {
        int freeIdx = -1, oldestIdx = 0;
        long oldestExp = Long.MAX_VALUE;
        for (int i = 0; i < MAX_HOLDERS; i++) {
            if (PIDS[i] == pid) return i;
            if (PIDS[i] == 0 && freeIdx < 0) freeIdx = i;
            if (EXPIRE_MS[i] < oldestExp) { oldestExp = EXPIRE_MS[i]; oldestIdx = i; }
        }
        return freeIdx >= 0 ? freeIdx : oldestIdx;
    }

    private static int indexOf(int pid, long nowMs) {
        if (pid <= 0) return -1;
        for (int i = 0; i < MAX_HOLDERS; i++) if (PIDS[i] == pid && STARS[i] > 0) {
            if (EXPIRE_MS[i] > 0L && nowMs > EXPIRE_MS[i] + 10_000L) { clearSlot(i); return -1; }
            return i;
        }
        return -1;
    }

    public static acx getStarIcon(int star) {
        if (star < 1 || star > 7) return null;
        return STAR_ICONS[star] != null ? STAR_ICONS[star] : (STAR_ICONS[star] = acx.a(439288 + star));
    }

    public static synchronized int getStar(int pid) { int idx = indexOf(pid, System.currentTimeMillis()); return idx >= 0 ? STARS[idx] : 0; }
    public static synchronized int getProtMult(int pid) { int idx = indexOf(pid, System.currentTimeMillis()); return idx >= 0 ? MULTS[idx] : 1; }
    public static synchronized int getRemainSec(int pid, long nowMs) { int idx = indexOf(pid, nowMs); return idx >= 0 ? calcRemainSec(idx, nowMs) : 0; }

    private static int calcRemainSec(int idx, long nowMs) { long rem = EXPIRE_MS[idx] - nowMs; return rem <= 0L ? 0 : (int) ((rem + 999L) / 1000L); }
    private static String formatClock(int sec) { int m = sec / 60, s = sec % 60; return s < 10 ? (m + ":0" + s) : (m + ":" + s); }

    public static synchronized String getOverheadTimer(int pid, long nowMs) {
        int idx = indexOf(pid, nowMs);
        if (idx < 0) return "";
        int sec = calcRemainSec(idx, nowMs), mult = MULTS[idx];
        if (CACHED_HEAD_STR[idx] == null || CACHED_HEAD_SEC[idx] != sec || CACHED_HEAD_MULT[idx] != mult) {
            CACHED_HEAD_SEC[idx] = sec; CACHED_HEAD_MULT[idx] = mult;
            String clk = formatClock(sec);
            CACHED_HEAD_STR[idx] = (mult > 1) ? ("x" + mult + " - " + clk) : clk;
        }
        return CACHED_HEAD_STR[idx];
    }

    public static synchronized String getEdgeLabel(int pid, String name, boolean left, long nowMs) {
        int idx = indexOf(pid, nowMs);
        if (idx < 0 || name == null) return "";
        int sec = calcRemainSec(idx, nowMs);
        if (CACHED_EDGE_LEFT[idx] == null || CACHED_EDGE_SEC[idx] != sec || !name.equals(CACHED_EDGE_NAME[idx])) {
            CACHED_EDGE_SEC[idx] = sec; CACHED_EDGE_NAME[idx] = name;
            String clk = formatClock(sec);
            CACHED_EDGE_LEFT[idx] = "< " + name + " (" + clk + ")";
            CACHED_EDGE_RIGHT[idx] = name + " (" + clk + ") >";
        }
        return left ? CACHED_EDGE_LEFT[idx] : CACHED_EDGE_RIGHT[idx];
    }
}
