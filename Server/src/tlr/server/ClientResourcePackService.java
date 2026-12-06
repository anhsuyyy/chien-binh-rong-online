package tlr.server;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.BufferedOutputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Đóng gói tự động & phục vụ gói tài nguyên chuẩn gốc (/android-res/*) trực tiếp từ Assets_Game/
 * cho cả Android APK gọn (~17 MB) và Client PC độc lập (~70 MB) khi mở game lần đầu.
 */
public final class ClientResourcePackService {
    private static final long MAX_PART_BYTES = 75L * 1024L * 1024L;
    private static final Object PACK_LOCK = new Object();

    private static Path cacheDir;
    private static volatile String builtSignature = "";
    private static volatile String cachedVer1Manifest = "";

    private ClientResourcePackService() {}

    public static void registerHttpRoutes(HttpServer http, Path serverBaseDir) {
        cacheDir = serverBaseDir.resolve("data/.res_pack_cache").toAbsolutePath().normalize();
        Thread warm = new Thread(() -> {
            try {
                ensurePackBuilt();
            } catch (Throwable t) {
                System.err.println("[ClientResourcePack] Pre-warm warning: " + t);
            }
        }, "TLR-ResPackPrewarm");
        warm.setDaemon(true);
        warm.start();
        http.createContext("/android-res/", ex -> {
            addCors(ex);
            if ("OPTIONS".equalsIgnoreCase(ex.getRequestMethod())) {
                ex.sendResponseHeaders(204, -1);
                ex.close();
                return;
            }
            String name = ex.getRequestURI().getPath().substring("/android-res/".length());
            if (name.contains("..") || name.contains("/") || name.contains("\\")) {
                ex.sendResponseHeaders(400, -1);
                ex.close();
                return;
            }
            try {
                if ("info.txt".equals(name)) {
                    String ver1 = ensurePackBuilt();
                    sendText(ex, ver1.isEmpty() ? "" : "ver_1;ver_2;");
                    return;
                }
                if ("ver_1".equals(name)) {
                    sendText(ex, ensurePackBuilt());
                    return;
                }
                if ("ver_2".equals(name)) {
                    sendText(ex, "");
                    return;
                }
                if (name.startsWith("res_part") && name.endsWith(".zip")) {
                    ensurePackBuilt();
                    Path partFile = cacheDir.resolve(name).normalize();
                    if (partFile.startsWith(cacheDir) && Files.isRegularFile(partFile)) {
                        streamZipFile(ex, partFile);
                        return;
                    }
                }
                Path legacyZip = serverBaseDir.resolve("data/android_resources.zip").normalize();
                if ("android_resources.zip".equals(name) && Files.isRegularFile(legacyZip)) {
                    streamZipFile(ex, legacyZip);
                    return;
                }
                ex.sendResponseHeaders(404, -1);
                ex.close();
            } catch (Exception e) {
                System.err.println("[ClientResourcePack] HTTP error on " + name + ": " + e);
                try { ex.sendResponseHeaders(500, -1); } catch (Exception ignored) {}
                ex.close();
            }
        });
    }

    public static String ensurePackBuilt() throws IOException {
        Map<String, Path> vmap = ResourceSyncService.getVirtualToDiskMap();
        if (vmap == null || vmap.isEmpty()) {
            return "";
        }
        String sig = vmap.size() + "_" + ResourceSyncService.getGlobalHash();
        if (sig.equals(builtSignature) && !cachedVer1Manifest.isEmpty()) {
            return cachedVer1Manifest;
        }
        synchronized (PACK_LOCK) {
            if (sig.equals(builtSignature) && !cachedVer1Manifest.isEmpty()) {
                return cachedVer1Manifest;
            }
            Files.createDirectories(cacheDir);
            Path metaFile = cacheDir.resolve("pack_meta.txt");
            if (Files.isRegularFile(metaFile)) {
                List<String> lines = Files.readAllLines(metaFile, StandardCharsets.UTF_8);
                if (lines.size() >= 2 && sig.equals(lines.get(0).trim())) {
                    String mf = lines.get(1).trim();
                    if (allPartsExist(mf)) {
                        builtSignature = sig;
                        cachedVer1Manifest = mf;
                        return mf;
                    }
                }
            }

            long t0 = System.currentTimeMillis();
            List<String> keys = new ArrayList<String>(vmap.keySet());
            Collections.sort(keys);

            int partIdx = 1;
            long curBytes = 0L;
            ZipOutputStream zos = null;
            Path curPartPath = null;
            List<Path> builtParts = new ArrayList<Path>();
            CRC32 crc = new CRC32();

            try {
                for (String rel : keys) {
                    Path p = vmap.get(rel);
                    if (p == null || !Files.isRegularFile(p)) continue;
                    byte[] clean = ResourceSyncService.normalizeAssetBytes(rel, Files.readAllBytes(p));
                    if (zos == null || (curBytes > 0L && curBytes + clean.length > MAX_PART_BYTES)) {
                        if (zos != null) {
                            zos.close();
                        }
                        curPartPath = cacheDir.resolve("res_part" + partIdx + ".zip");
                        builtParts.add(curPartPath);
                        zos = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(curPartPath.toFile()), 131072));
                        partIdx++;
                        curBytes = 0L;
                    }
                    crc.reset();
                    crc.update(clean);
                    ZipEntry ze = new ZipEntry(rel);
                    ze.setMethod(ZipEntry.STORED);
                    ze.setSize(clean.length);
                    ze.setCompressedSize(clean.length);
                    ze.setCrc(crc.getValue());
                    zos.putNextEntry(ze);
                    zos.write(clean);
                    zos.closeEntry();
                    curBytes += clean.length;
                }
            } finally {
                if (zos != null) {
                    zos.close();
                }
            }

            StringBuilder mf = new StringBuilder();
            for (Path pf : builtParts) {
                mf.append(pf.getFileName().toString()).append(',').append(Files.size(pf)).append(';');
            }
            String manifestStr = mf.toString();
            Files.write(metaFile, (sig + "\n" + manifestStr + "\n").getBytes(StandardCharsets.UTF_8));
            builtSignature = sig;
            cachedVer1Manifest = manifestStr;
            System.out.printf("[ClientResourcePack] Built %d resource pack chunks (%d files) in %d ms%n",
                builtParts.size(), keys.size(), (System.currentTimeMillis() - t0));
            return manifestStr;
        }
    }

    private static boolean allPartsExist(String mf) throws IOException {
        if (mf == null || mf.isEmpty()) return false;
        for (String token : mf.split(";")) {
            String t = token.trim();
            if (t.isEmpty()) continue;
            int comma = t.indexOf(',');
            if (comma <= 0) return false;
            Path pf = cacheDir.resolve(t.substring(0, comma)).normalize();
            long expected = Long.parseLong(t.substring(comma + 1));
            if (!Files.isRegularFile(pf) || Files.size(pf) != expected) {
                return false;
            }
        }
        return true;
    }

    private static void sendText(HttpExchange ex, String text) throws IOException {
        byte[] out = text.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "text/plain; charset=UTF-8");
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.sendResponseHeaders(200, out.length);
        ex.getResponseBody().write(out);
        ex.close();
    }

    private static void streamZipFile(HttpExchange ex, Path zipFile) throws IOException {
        long sz = Files.size(zipFile);
        ex.getResponseHeaders().set("Content-Type", "application/zip");
        ex.sendResponseHeaders(200, sz);
        try (InputStream fis = Files.newInputStream(zipFile);
             OutputStream os = ex.getResponseBody()) {
            byte[] buf = new byte[65536];
            int r;
            while ((r = fis.read(buf)) != -1) {
                os.write(buf, 0, r);
            }
        }
        ex.close();
    }

    private static void addCors(HttpExchange ex) {
        ex.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        ex.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, OPTIONS");
        ex.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type");
    }
}
