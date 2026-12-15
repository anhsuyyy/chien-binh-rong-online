package tlr.server;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Bộ gom ghi đĩa bất đồng bộ cho PlayerAccount:
 *  - Giảm nghẽn KryoNet thread khi nhiều người chơi nhặt đồ / cộng điểm / đổi cài đặt cùng lúc.
 *  - Cung cấp ghi Atomic Write (.tmp -> move) tránh hỏng file .json khi mất điện.
 */
public final class PlayerSaveScheduler {
    public static final long FLUSH_INTERVAL_MS = 2500L;

    private static final Set<PlayerAccount> DIRTY_ACCOUNTS = ConcurrentHashMap.newKeySet();
    private static volatile ScheduledExecutorService executor;
    private static boolean shutdownHookAdded = false;

    private PlayerSaveScheduler() {}

    public static synchronized void start() {
        if (executor != null && !executor.isShutdown()) {
            return;
        }
        executor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "TLR-SaveFlush");
            t.setDaemon(true);
            return t;
        });
        executor.scheduleWithFixedDelay(PlayerSaveScheduler::flushDirty, FLUSH_INTERVAL_MS, FLUSH_INTERVAL_MS, TimeUnit.MILLISECONDS);
        if (!shutdownHookAdded) {
            shutdownHookAdded = true;
            Runtime.getRuntime().addShutdownHook(new Thread(PlayerSaveScheduler::flushAllNow, "TLR-SaveShutdown"));
        }
    }

    public static boolean isRunning() {
        ScheduledExecutorService ex = executor;
        return ex != null && !ex.isShutdown();
    }

    public static void markDirty(PlayerAccount p) {
        if (p != null && !p.isBoss && PlayerAccount.hasSaveDir()) {
            DIRTY_ACCOUNTS.add(p);
        }
    }

    public static void requestUrgentSave(PlayerAccount p) {
        if (p == null || p.isBoss || !PlayerAccount.hasSaveDir() || p.username == null) return;
        DIRTY_ACCOUNTS.add(p);
        AsyncStoreIoExecutor.enqueueCoalesced("player:" + p.username.toLowerCase(Locale.ROOT), () -> saveNow(p));
    }

    public static void saveNow(PlayerAccount p) {
        if (p == null) return;
        DIRTY_ACCOUNTS.remove(p);
        if (!p.saveImmediate() && !p.isBoss && PlayerAccount.hasSaveDir()) {
            DIRTY_ACCOUNTS.add(p);
        }
    }

    public static int flushDirty() {
        int saved = 0;
        for (PlayerAccount p : DIRTY_ACCOUNTS) {
            if (p != null && DIRTY_ACCOUNTS.remove(p)) {
                boolean ok = false;
                try {
                    ok = p.saveImmediate();
                    if (ok) saved++;
                } catch (Throwable t) {
                    System.err.println("[PlayerSaveScheduler] Flush error: " + t);
                }
                if (!ok && !p.isBoss && PlayerAccount.hasSaveDir()) {
                    DIRTY_ACCOUNTS.add(p);
                }
            }
        }
        return saved;
    }

    public static void flushAllNow() {
        flushDirty();
        if (FeatureFlags.ENABLE_CLAN_SYSTEM) ClanDataStore.flushDirtyClansNow(true);
        if (FeatureFlags.ENABLE_MAILBOX) MailboxDataStore.saveNow();
        if (FeatureFlags.ENABLE_WELFARE) WelfareDataStore.flushDirtyStatesIfDue(System.currentTimeMillis(), true);
        AsyncStoreIoExecutor.flushAllSync(3000L);
        for (PlayerAccount online : TlrServerMain.getOnlinePlayers()) {
            if (online != null && !online.isBoss && PlayerAccount.hasSaveDir()) {
                try {
                    online.saveImmediate();
                } catch (Throwable t) {
                    System.err.println("[PlayerSaveScheduler] Shutdown save error: " + t);
                }
            }
        }
    }

    public static int getPendingCount() {
        return DIRTY_ACCOUNTS.size();
    }

    public static synchronized void shutdownForTest() {
        ScheduledExecutorService ex = executor;
        executor = null;
        if (ex != null) {
            ex.shutdownNow();
            try {
                ex.awaitTermination(2L, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
        AsyncStoreIoExecutor.flushAllSync(3000L);
        DIRTY_ACCOUNTS.clear();
    }

    static void writeAtomicUtf8(Path out, String content) throws IOException {
        Path parent = out.getParent();
        if (parent != null) Files.createDirectories(parent);
        Path tmp = out.resolveSibling(out.getFileName().toString() + ".tmp");
        boolean moved = false;
        try {
            Files.writeString(tmp, content, StandardCharsets.UTF_8);
            IOException lastEx = null;
            for (int attempt = 0; attempt < 3; attempt++) {
                try {
                    Files.move(tmp, out, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                    moved = true;
                    return;
                } catch (AtomicMoveNotSupportedException e) {
                    lastEx = e;
                    break;
                } catch (FileSystemException e) {
                    lastEx = e;
                    if (attempt < 2) {
                        try { Thread.sleep(20L); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); throw e; }
                    }
                }
            }
            try {
                Files.move(tmp, out, StandardCopyOption.REPLACE_EXISTING);
                moved = true;
            } catch (IOException fallbackEx) {
                if (lastEx != null) fallbackEx.addSuppressed(lastEx);
                throw fallbackEx;
            }
        } finally {
            if (!moved) {
                try { Files.deleteIfExists(tmp); } catch (IOException ignored) {}
            }
        }
    }
}
