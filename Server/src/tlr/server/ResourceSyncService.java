package tlr.server;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.stream.Stream;
import java.util.zip.CRC32;

/**
 * Server-Authoritative Resource Manager & Delta Sync Service.
 *
 * Reads DIRECTLY from D:/VibeCode/TLR/Assets_Game/ when present (zero duplicate Server/resources/ folder!),
 * or falls back to ./resources/ on standalone Cloud containers (CloudDeploy).
 */
public final class ResourceSyncService {

    public static final class AssetEntry {
        public final String relPath;
        public final long lastModified;
        public final long diskLength;
        public final String crcHex;
        public final byte[] cleanBytes;

        public AssetEntry(String relPath, long lastModified, long diskLength, String crcHex, byte[] cleanBytes) {
            this.relPath = relPath;
            this.lastModified = lastModified;
            this.diskLength = diskLength;
            this.crcHex = crcHex;
            this.cleanBytes = cleanBytes;
        }
    }

    private static final class BaselineMeta {
        final long mtimeMs;
        final long length;
        final String crcHex;

        BaselineMeta(long mtimeMs, long length, String crcHex) {
            this.mtimeMs = mtimeMs;
            this.length = length;
            this.crcHex = crcHex;
        }
    }

    private static Path resourcesRoot;
    private static boolean directAssetsGameMode = false;
    private static Path versionsDir;
    private static final Map<String, BaselineMeta> vanillaBaseline = new HashMap<String, BaselineMeta>(20000);
    private static volatile Map<String, Path> virtualToDiskMap = Collections.emptyMap();
    private static volatile Map<String, AssetEntry> activeDeltaEntries = Collections.emptyMap();
    private static volatile int totalDiskFileCount = 0;
    private static volatile String globalHash = "0000000000000000";
    private static volatile String cachedManifestText = "HASH=0000000000000000\n";
    private static final Map<String, Long> versionFileSig = new ConcurrentHashMap<String, Long>();
    private static final long WATCH_DEBOUNCE_MS = 380L;
    private static final WatchEvent.Kind<?>[] WATCH_KINDS = new WatchEvent.Kind<?>[]{
        StandardWatchEventKinds.ENTRY_CREATE, StandardWatchEventKinds.ENTRY_MODIFY, StandardWatchEventKinds.ENTRY_DELETE
    };
    private static final Object WATCH_LOCK = new Object();
    private static final AtomicBoolean shutdownHookRegistered = new AtomicBoolean(false);
    private static volatile WatchService watchService;
    private static volatile Thread watcherThread;
    private static volatile boolean watcherRunning = false;
    private static Consumer<String> onResourceChangedCallback;
    private static Runnable onVersionDataChangedCallback;

    private ResourceSyncService() {}

    public static void init(Path serverBaseDir, Path verDir, Consumer<String> onResourceChanged, Runnable onVersionDataChanged) throws IOException {
        synchronized (WATCH_LOCK) {
            shutdown();
            Path agCandidate = serverBaseDir.resolve("../Assets_Game").toAbsolutePath().normalize();
            if (Files.isDirectory(agCandidate)) {
                resourcesRoot = agCandidate;
                directAssetsGameMode = true;
            } else {
                resourcesRoot = serverBaseDir.resolve("resources").toAbsolutePath().normalize();
                directAssetsGameMode = false;
                Files.createDirectories(resourcesRoot.resolve("icon"));
                Files.createDirectories(resourcesRoot.resolve("images"));
            }
            versionsDir = verDir.toAbsolutePath().normalize();
            onResourceChangedCallback = onResourceChanged;
            onVersionDataChangedCallback = onVersionDataChanged;
            loadVanillaBaseline(serverBaseDir.resolve("data/vanilla_baseline.idx"));
            snapshotVersionSigs();
            scanNow(false);
            startWatcher();
        }
    }

    public static void shutdown() {
        synchronized (WATCH_LOCK) {
            watcherRunning = false;
            WatchService ws = watchService;
            Thread t = watcherThread;
            watchService = null;
            watcherThread = null;
            if (ws != null) {
                try { ws.close(); } catch (IOException ignored) {}
            }
            if (t != null && t != Thread.currentThread()) {
                t.interrupt();
                try { t.join(1500L); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
            }
        }
    }

    private static void startWatcher() throws IOException {
        final WatchService ws = FileSystems.getDefault().newWatchService();
        final Set<WatchKey> keys = new HashSet<WatchKey>(256);
        try {
            registerAllWatches(ws, keys);
        } catch (IOException e) {
            try { ws.close(); } catch (IOException ignored) {}
            throw e;
        }
        watchService = ws;
        watcherRunning = true;
        if (shutdownHookRegistered.compareAndSet(false, true)) {
            Runtime.getRuntime().addShutdownHook(new Thread(ResourceSyncService::shutdown, "TLR-ResourceWatcher-Shutdown"));
        }
        Thread t = new Thread(() -> watchLoop(ws, keys), "TLR-ResourceWatcher");
        t.setDaemon(true);
        watcherThread = t;
        t.start();
    }

    private static void registerAllWatches(WatchService ws, Set<WatchKey> keys) throws IOException {
        registerWatchTree(ws, resourcesRoot, keys);
        if (versionsDir != null && Files.isDirectory(versionsDir)) {
            keys.add(versionsDir.register(ws, WATCH_KINDS));
        }
    }

    private static void registerWatchTree(final WatchService ws, final Path root, final Set<WatchKey> keys) throws IOException {
        if (root == null || !Files.isDirectory(root)) return;
        Files.walkFileTree(root, new SimpleFileVisitor<Path>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                Path fn = dir.getFileName();
                if (!dir.equals(root) && fn != null && fn.toString().startsWith(".")) return FileVisitResult.SKIP_SUBTREE;
                try { keys.add(dir.register(ws, WATCH_KINDS)); }
                catch (IOException ignored) { return FileVisitResult.SKIP_SUBTREE; }
                return FileVisitResult.CONTINUE;
            }
            @Override
            public FileVisitResult visitFileFailed(Path f, IOException e) { return FileVisitResult.CONTINUE; }
        });
    }

    private static void drainWatchKey(WatchKey key, WatchService ws, Set<WatchKey> keys, boolean[] flags) {
        Path dir = (Path) key.watchable();
        boolean isVerDir = versionsDir != null && dir.equals(versionsDir);
        boolean isResDir = resourcesRoot != null && dir.startsWith(resourcesRoot);
        for (WatchEvent<?> ev : key.pollEvents()) {
            WatchEvent.Kind<?> kind = ev.kind();
            if (kind == StandardWatchEventKinds.OVERFLOW) {
                flags[0] = flags[1] = flags[2] = true;
                continue;
            }
            @SuppressWarnings("unchecked")
            Path name = ((WatchEvent<Path>) ev).context();
            if (name == null || name.toString().startsWith(".")) continue;
            if (isVerDir && name.toString().startsWith("version_")) flags[1] = true;
            if (isResDir) {
                Path child = dir.resolve(name);
                if (kind == StandardWatchEventKinds.ENTRY_CREATE && Files.isDirectory(child)) {
                    try { registerWatchTree(ws, child, keys); } catch (IOException ignored) {}
                }
                flags[0] = true;
            }
        }
        if (!key.reset()) keys.remove(key);
    }

    private static void watchLoop(WatchService ws, Set<WatchKey> keys) {
        final boolean[] flags = new boolean[3]; // [0]=resourcesDirty, [1]=versionsDirty, [2]=overflow
        while (watcherRunning && watchService == ws) {
            WatchKey firstKey;
            try { firstKey = ws.take(); }
            catch (ClosedWatchServiceException | InterruptedException e) { break; }
            flags[0] = flags[1] = flags[2] = false;
            drainWatchKey(firstKey, ws, keys, flags);
            long firstAt = System.currentTimeMillis();
            long deadline = firstAt + WATCH_DEBOUNCE_MS, maxDeadline = firstAt + 1200L;
            while (watcherRunning && watchService == ws) {
                long rem = deadline - System.currentTimeMillis();
                if (rem <= 0L) break;
                WatchKey nextKey;
                try { nextKey = ws.poll(rem, TimeUnit.MILLISECONDS); }
                catch (ClosedWatchServiceException | InterruptedException e) { break; }
                if (nextKey == null) break;
                drainWatchKey(nextKey, ws, keys, flags);
                deadline = Math.min(maxDeadline, System.currentTimeMillis() + WATCH_DEBOUNCE_MS);
            }
            if (!watcherRunning || watchService != ws) break;
            try {
                if (flags[2]) {
                    for (WatchKey k : keys) k.cancel();
                    keys.clear();
                    registerAllWatches(ws, keys);
                }
                if (flags[0] || flags[2]) scanNow(true);
                if (flags[1] || flags[2]) checkVersionFilesChanged();
            } catch (Throwable t) {
                System.err.println("[ResourceSync] Watcher error: " + t);
            }
        }
    }

    private static boolean isAllDigits(String s) {
        if (s == null || s.isEmpty()) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') return false;
        }
        return true;
    }

    public static String toVirtualRelPath(Path file) {
        if (resourcesRoot == null) return null;
        String rel = resourcesRoot.relativize(file).toString().replace('\\', '/');
        String fn = file.getFileName().toString();
        String low = fn.toLowerCase(Locale.ROOT);
        if (low.startsWith(".") || low.endsWith(".json") || low.endsWith(".txt") || low.endsWith(".md") || low.endsWith(".tmp") || low.endsWith(".bak")) {
            return null;
        }
        if (!directAssetsGameMode) {
            return rel;
        }
        if (rel.startsWith("07_Giao_Dien_He_Thong/01_Khung_Giao_Dien_MainImg/")) {
            return "images/" + rel.substring("07_Giao_Dien_He_Thong/01_Khung_Giao_Dien_MainImg/".length());
        }
        if (rel.startsWith("08_Am_Thanh_Va_Hat/01_Hieu_Ung_Hat_Particles/")) {
            return "particles/" + rel.substring("08_Am_Thanh_Va_Hat/01_Hieu_Ung_Hat_Particles/".length());
        }
        if (rel.startsWith("08_Am_Thanh_Va_Hat/02_Am_Thanh_Hieu_Ung_SFX/")) {
            return "sounds/" + rel.substring("08_Am_Thanh_Va_Hat/02_Am_Thanh_Hieu_Ung_SFX/".length());
        }
        if (rel.startsWith("08_Am_Thanh_Va_Hat/03_Nhac_Nen_BGM/")) {
            return "musics/" + rel.substring("08_Am_Thanh_Va_Hat/03_Nhac_Nen_BGM/".length());
        }
        if (rel.startsWith("06_Ban_Do_Map/") && low.endsWith(".png")) {
            return "map/backgrounds/" + fn;
        }
        if (low.endsWith(".png")) {
            String stem = fn.substring(0, fn.length() - 4);
            if (isAllDigits(stem)) {
                return "icon/" + fn;
            }
        }
        return null;
    }

    public static Path resolveVirtualPath(String virtualRel) {
        if (virtualRel == null || virtualRel.isEmpty() || virtualRel.contains("..")) {
            return null;
        }
        String norm = virtualRel.replace('\\', '/');
        while (norm.startsWith("/")) {
            norm = norm.substring(1);
        }
        if (norm.startsWith("icon/") && norm.endsWith(".png")) {
            String stem = norm.substring(5, norm.length() - 4);
            if (stem.length() <= 5 && isAllDigits(stem)) {
                norm = "icon/" + (700000 + Integer.parseInt(stem)) + ".png";
            }
        }
        Path mapped = virtualToDiskMap.get(norm);
        if (mapped != null && Files.isRegularFile(mapped)) {
            return mapped;
        }
        if (!directAssetsGameMode && resourcesRoot != null) {
            Path disk = resourcesRoot.resolve(norm).normalize();
            if (disk.startsWith(resourcesRoot) && Files.isRegularFile(disk)) {
                return disk;
            }
        }
        return null;
    }

    private static void loadVanillaBaseline(Path idxFile) {
        vanillaBaseline.clear();
        if (!Files.exists(idxFile)) return;
        try {
            for (String raw : Files.readAllLines(idxFile, StandardCharsets.UTF_8)) {
                String line = raw.trim();
                if (line.isEmpty()) continue;
                int c1 = line.indexOf(',');
                int c2 = line.indexOf(',', c1 + 1);
                int c3 = line.indexOf(',', c2 + 1);
                if (c1 <= 0 || c2 <= c1 || c3 <= c2) continue;
                String rel = line.substring(0, c1);
                long mt = Long.parseLong(line.substring(c1 + 1, c2));
                long len = Long.parseLong(line.substring(c2 + 1, c3));
                String crc = line.substring(c3 + 1);
                vanillaBaseline.put(rel, new BaselineMeta(mt, len, crc));
            }
            System.out.println("[ResourceSync] Loaded baseline index (" + vanillaBaseline.size() + " files, source="
                + (directAssetsGameMode ? "Assets_Game" : "resources") + ")");
        } catch (Exception e) {
            System.err.println("[ResourceSync] Warning reading vanilla_baseline.idx: " + e);
        }
    }

    public static String getGlobalHash() {
        return globalHash;
    }

    public static int getAssetCount() {
        return totalDiskFileCount;
    }

    public static int getDeltaAssetCount() {
        return activeDeltaEntries.size();
    }

    public static Map<String, Path> getVirtualToDiskMap() {
        return virtualToDiskMap;
    }

    private static void snapshotVersionSigs() {
        versionFileSig.clear();
        if (versionsDir == null || !Files.isDirectory(versionsDir)) return;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(versionsDir, "version_*")) {
            for (Path p : ds) {
                if (Files.isRegularFile(p)) {
                    long sig = (Files.getLastModifiedTime(p).toMillis() << 16) ^ Files.size(p);
                    versionFileSig.put(p.getFileName().toString(), sig);
                }
            }
        } catch (IOException ignored) {}
    }

    private static void checkVersionFilesChanged() {
        if (versionsDir == null || !Files.isDirectory(versionsDir)) return;
        boolean changed = false;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(versionsDir, "version_*")) {
            for (Path p : ds) {
                if (!Files.isRegularFile(p)) continue;
                String fn = p.getFileName().toString();
                long sig = (Files.getLastModifiedTime(p).toMillis() << 16) ^ Files.size(p);
                Long prev = versionFileSig.put(fn, sig);
                if (prev == null || !prev.equals(sig)) {
                    changed = true;
                }
            }
        } catch (IOException ignored) {}
        if (changed && onVersionDataChangedCallback != null) {
            onVersionDataChangedCallback.run();
        }
    }

    public static byte[] normalizeAssetBytes(String relPath, byte[] raw) {
        if (!relPath.toLowerCase(Locale.ROOT).endsWith(".png") || raw.length < 46) {
            return raw;
        }
        if ((raw[0] & 0xFF) == 0x89 && raw[1] == 0x50 && raw[2] == 0x4E && raw[3] == 0x47) {
            return raw;
        }
        int keyLen = raw[0] & 0xFF;
        int origLen = ((raw[1] & 0xFF) << 24) | ((raw[2] & 0xFF) << 16) | ((raw[3] & 0xFF) << 8) | (raw[4] & 0xFF);
        if (keyLen > 0 && origLen > 8 && (1 + 4 + keyLen + origLen) == raw.length) {
            byte[] out = new byte[origLen];
            for (int i = 0; i < origLen; i++) {
                out[i] = (byte) (raw[5 + keyLen + i] ^ raw[5 + (i % keyLen)]);
            }
            if ((out[0] & 0xFF) == 0x89 && out[1] == 0x50 && out[2] == 0x4E && out[3] == 0x47) {
                return out;
            }
        }
        return raw;
    }

    public static synchronized boolean scanNow(boolean notifyListeners) {
        if (resourcesRoot == null || !Files.isDirectory(resourcesRoot)) {
            return false;
        }
        Map<String, AssetEntry> prev = activeDeltaEntries;
        final Map<String, Path> nextVirtualMap = new HashMap<String, Path>(24576);
        try (Stream<Path> walk = Files.walk(resourcesRoot)) {
            walk.filter(Files::isRegularFile).forEach(p -> {
                String vrel = toVirtualRelPath(p);
                if (vrel != null) {
                    nextVirtualMap.put(vrel, p);
                }
            });
        } catch (IOException e) {
            System.err.println("[ResourceSync] Walk failed: " + e);
            return false;
        }

        virtualToDiskMap = Collections.unmodifiableMap(nextVirtualMap);
        totalDiskFileCount = nextVirtualMap.size();
        Map<String, AssetEntry> next = new TreeMap<String, AssetEntry>();
        boolean anyDiff = false;

        for (Map.Entry<String, Path> entry : nextVirtualMap.entrySet()) {
            String rel = entry.getKey();
            Path p = entry.getValue();
            try {
                long mtime = Files.getLastModifiedTime(p).toMillis();
                long dlen = Files.size(p);

                BaselineMeta base = vanillaBaseline.get(rel);
                if (base != null && base.length == dlen && Math.abs(base.mtimeMs - mtime) < 2000L) {
                    continue;
                }

                AssetEntry old = prev.get(rel);
                if (old != null && old.lastModified == mtime && old.diskLength == dlen) {
                    next.put(rel, old);
                } else {
                    byte[] raw = Files.readAllBytes(p);
                    byte[] clean = normalizeAssetBytes(rel, raw);
                    CRC32 crc = new CRC32();
                    crc.update(clean);
                    String crcHex = String.format(Locale.ROOT, "%08x", crc.getValue());
                    if (base != null && base.crcHex.equals(crcHex)) {
                        vanillaBaseline.put(rel, new BaselineMeta(mtime, dlen, crcHex));
                        continue;
                    }
                    anyDiff = true;
                    next.put(rel, new AssetEntry(rel, mtime, dlen, crcHex, clean));
                }
            } catch (IOException ignored) {}
        }

        if (next.size() != prev.size()) {
            anyDiff = true;
        }
        if (!anyDiff && !prev.isEmpty()) {
            return false;
        }

        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            StringBuilder manifest = new StringBuilder(next.size() * 44 + 64);
            for (AssetEntry e : next.values()) {
                String line = e.relPath + "," + e.crcHex + "," + e.cleanBytes.length + "\n";
                md.update(line.getBytes(StandardCharsets.UTF_8));
            }
            byte[] dig = md.digest();
            StringBuilder hex = new StringBuilder(16);
            for (int i = 0; i < 8; i++) {
                hex.append(String.format(Locale.ROOT, "%02x", dig[i] & 0xFF));
            }
            String newHash = hex.toString();
            manifest.append("HASH=").append(newHash).append('\n');
            for (AssetEntry e : next.values()) {
                manifest.append(e.relPath).append(',').append(e.crcHex).append(',').append(e.cleanBytes.length).append('\n');
            }

            boolean hashChanged = !newHash.equals(globalHash);
            activeDeltaEntries = Collections.unmodifiableMap(next);
            globalHash = newHash;
            cachedManifestText = manifest.toString();

            if (hashChanged) {
                System.out.printf("[ResourceSync] %s total=%d files (active sync pack=%d files) -> HASH=%s%n",
                    directAssetsGameMode ? "Assets_Game" : "resources", totalDiskFileCount, next.size(), newHash);
                if (notifyListeners && onResourceChangedCallback != null) {
                    onResourceChangedCallback.accept(newHash);
                }
            }
            return hashChanged;
        } catch (Exception e) {
            System.err.println("[ResourceSync] Hash error: " + e);
            return false;
        }
    }

    public static void registerHttpRoutes(HttpServer http) {
        http.createContext("/res/version", ex -> { addCors(ex); sendBytes(ex, "text/plain; charset=utf-8", globalHash.getBytes(StandardCharsets.UTF_8)); });
        http.createContext("/res/manifest", ex -> { addCors(ex); sendBytes(ex, "text/plain; charset=utf-8", cachedManifestText.getBytes(StandardCharsets.UTF_8)); });
        http.createContext("/res/bundle", ex -> {
            addCors(ex);
            if ("OPTIONS".equalsIgnoreCase(ex.getRequestMethod())) { ex.sendResponseHeaders(204, -1); ex.close(); return; }
            Map<String, AssetEntry> snap = activeDeltaEntries;
            List<AssetEntry> toSend = new ArrayList<AssetEntry>();
            if ("POST".equalsIgnoreCase(ex.getRequestMethod())) {
                ByteArrayOutputStream reqBuf = new ByteArrayOutputStream(1024);
                byte[] tmp = new byte[4096];
                int rn;
                InputStream reqIn = ex.getRequestBody();
                while ((rn = reqIn.read(tmp)) != -1) reqBuf.write(tmp, 0, rn);
                for (String rawLine : new String(reqBuf.toByteArray(), StandardCharsets.UTF_8).split("\n")) {
                    AssetEntry ae = snap.get(rawLine.trim());
                    if (ae != null) toSend.add(ae);
                }
            } else {
                toSend.addAll(snap.values());
            }
            ByteArrayOutputStream baos = new ByteArrayOutputStream(Math.max(1024, toSend.size() * 4096));
            try (DataOutputStream dos = new DataOutputStream(baos)) {
                dos.writeUTF(globalHash);
                dos.writeInt(toSend.size());
                for (AssetEntry ae : toSend) {
                    dos.writeUTF(ae.relPath);
                    dos.writeUTF(ae.crcHex);
                    dos.writeInt(ae.cleanBytes.length);
                    dos.write(ae.cleanBytes);
                }
            }
            sendBytes(ex, "application/octet-stream", baos.toByteArray());
        });
        http.createContext("/res/raw/", ex -> {
            addCors(ex);
            String rel = ex.getRequestURI().getPath().substring("/res/raw/".length());
            AssetEntry ae = activeDeltaEntries.get(rel);
            byte[] data = (ae != null) ? ae.cleanBytes : null;
            if (data == null) {
                Path disk = resolveVirtualPath(rel);
                if (disk != null) data = normalizeAssetBytes(rel, Files.readAllBytes(disk));
            }
            if (data == null) { ex.sendResponseHeaders(404, -1); ex.close(); return; }
            sendBytes(ex, rel.toLowerCase(Locale.ROOT).endsWith(".png") ? "image/png" : "application/octet-stream", data);
        });
    }

    private static void sendBytes(HttpExchange ex, String contentType, byte[] data) throws IOException {
        ex.getResponseHeaders().set("Content-Type", contentType);
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.sendResponseHeaders(200, data.length);
        ex.getResponseBody().write(data);
        ex.close();
    }

    private static void addCors(HttpExchange ex) {
        ex.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        ex.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        ex.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type");
    }
}
