package tlr.server;

import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Hàng đợi ghi đĩa nền 1 luồng (TLR-AsyncStoreIO) giúp tách toàn bộ Disk I/O khỏi KryoNet & GameWorld tick:
 *  - enqueueCoalesced(key, task): gộp các lần ghi trùng key, luôn giữ bản ghi mới nhất.
 *  - enqueueOrdered(task): giữ thứ tự FIFO cho audit log nối đuôi.
 *  - flushAllSync(timeoutMs): rút cạn toàn bộ hàng đợi khi shutdown hoặc load/reload.
 */
public final class AsyncStoreIoExecutor {
    public static final AtomicLong totalEnqueued = new AtomicLong();
    public static final AtomicLong totalWritten = new AtomicLong();
    public static final AtomicLong coalescedSkipped = new AtomicLong();

    private static final Object QUEUE_LOCK = new Object();
    private static final Map<String, Runnable> COALESCED_TASKS = new LinkedHashMap<>();
    private static final ArrayDeque<Object> QUEUE = new ArrayDeque<>();

    private static Thread workerThread = null;
    private static boolean inFlight = false;
    private static boolean shutdownHookAdded = false;

    private AsyncStoreIoExecutor() {}

    public static void enqueueCoalesced(String key, Runnable writeTask) {
        if (key == null || key.isEmpty() || writeTask == null) return;
        synchronized (QUEUE_LOCK) {
            ensureStartedLocked();
            totalEnqueued.incrementAndGet();
            Runnable prev = COALESCED_TASKS.put(key, writeTask);
            if (prev != null) {
                coalescedSkipped.incrementAndGet();
            } else {
                QUEUE.addLast(key);
            }
            QUEUE_LOCK.notifyAll();
        }
    }

    public static void enqueueOrdered(Runnable task) {
        if (task == null) return;
        synchronized (QUEUE_LOCK) {
            ensureStartedLocked();
            totalEnqueued.incrementAndGet();
            QUEUE.addLast(task);
            QUEUE_LOCK.notifyAll();
        }
    }

    public static boolean flushAllSync(long timeoutMs) {
        long deadline = System.currentTimeMillis() + Math.max(1L, timeoutMs);
        synchronized (QUEUE_LOCK) {
            if (Thread.currentThread() == workerThread) return true;
            while (!QUEUE.isEmpty() || !COALESCED_TASKS.isEmpty() || inFlight) {
                long rem = deadline - System.currentTimeMillis();
                if (rem <= 0L) return false;
                try {
                    QUEUE_LOCK.wait(rem);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return false;
                }
            }
            return true;
        }
    }

    public static int getPendingCount() {
        synchronized (QUEUE_LOCK) {
            return QUEUE.size() + (inFlight ? 1 : 0);
        }
    }

    public static long getTotalEnqueued() { return totalEnqueued.get(); }
    public static long getTotalWritten() { return totalWritten.get(); }
    public static long getCoalescedSkipped() { return coalescedSkipped.get(); }

    static void resetMetricsForTest() {
        totalEnqueued.set(0L);
        totalWritten.set(0L);
        coalescedSkipped.set(0L);
    }

    private static void ensureStartedLocked() {
        if (!shutdownHookAdded) {
            shutdownHookAdded = true;
            try {
                Runtime.getRuntime().addShutdownHook(new Thread(() -> flushAllSync(5000L), "TLR-AsyncStoreIO-Shutdown"));
            } catch (IllegalStateException ignored) {}
        }
        if (workerThread == null || !workerThread.isAlive()) {
            workerThread = new Thread(AsyncStoreIoExecutor::runLoop, "TLR-AsyncStoreIO");
            workerThread.setDaemon(true);
            workerThread.start();
        }
    }

    private static void runLoop() {
        while (true) {
            Runnable task = null;
            synchronized (QUEUE_LOCK) {
                while (QUEUE.isEmpty()) {
                    inFlight = false;
                    QUEUE_LOCK.notifyAll();
                    try {
                        QUEUE_LOCK.wait();
                    } catch (InterruptedException e) {
                        if (QUEUE.isEmpty()) return;
                    }
                }
                Object item = QUEUE.pollFirst();
                if (item instanceof String) {
                    task = COALESCED_TASKS.remove((String) item);
                } else if (item instanceof Runnable) {
                    task = (Runnable) item;
                }
                if (task != null) inFlight = true;
            }
            if (task != null) {
                try {
                    task.run();
                    totalWritten.incrementAndGet();
                } catch (Throwable t) {
                    System.err.println("[AsyncStoreIoExecutor] IO task error: " + t.getMessage());
                } finally {
                    synchronized (QUEUE_LOCK) {
                        inFlight = false;
                        if (QUEUE.isEmpty() && COALESCED_TASKS.isEmpty()) {
                            QUEUE_LOCK.notifyAll();
                        }
                    }
                }
            }
        }
    }
}
