import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Preferences;
import com.badlogic.gdx.files.FileHandle;
import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Cross-platform Resource Resolver (auy) — Chuẩn gốc Client PC & Android APK:
 *  - Dev PC (có Assets_Game/ cạnh bên): đọc trực tiếp từ Assets_Game/ (0ms, không nhân bản).
 *  - Bản cài PC người chơi (ChienBinhRong.exe độc lập): lưu gói tải về tại AppData/LocalLow/ChienBinhRongOnline/ (giống hệt RMS gốc TLR103) + đọc UI khởi động từ trong game.jar.
 *  - Bản cài Android APK (~17 MB): lưu gói tải về tại LocalStorage ứng dụng + đọc UI khởi động từ assets/.
 */
public class auy {
    public static final String a = "base_info";

    private static volatile boolean assetsGameChecked = false;
    private static volatile File assetsGameRoot = null;
    private static volatile File standaloneDesktopDir = null;
    private static volatile Map<String, File> assetsGameIndex = new HashMap<String, File>();
    private static volatile long lastIndexScanMs = 0L;

    public interface UnzipProgressListener {
        void onEntry(int count, String entryName);
    }

    public static boolean isDesktop() {
        return Gdx.app == null || Gdx.app.getType() == Application.ApplicationType.Desktop;
    }

    public static boolean hasLocalAssetsGame() {
        if (!isDesktop()) {
            return false;
        }
        ensureAssetsGameIndexed(false);
        return assetsGameRoot != null;
    }

    private static File getStandaloneDesktopDataDir() {
        if (standaloneDesktopDir != null) {
            return standaloneDesktopDir;
        }
        String customDir = System.getProperty("tlr.dataDir");
        File dir;
        if (customDir != null && !customDir.trim().isEmpty()) {
            dir = new File(customDir.trim());
        } else {
            String home = System.getProperty("user.home", ".");
            String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
            dir = os.contains("win")
                ? new File(home, "AppData/LocalLow/ChienBinhRongOnline")
                : new File(home, ".chienbinhrong");
        }
        if (!dir.exists()) {
            dir.mkdirs();
        }
        standaloneDesktopDir = dir;
        return dir;
    }

    private static synchronized void ensureAssetsGameIndexed(boolean forceRescan) {
        long now = System.currentTimeMillis();
        if (assetsGameChecked && !forceRescan) {
            return;
        }
        if (forceRescan && (now - lastIndexScanMs) < 2000L) {
            return;
        }
        assetsGameChecked = true;
        lastIndexScanMs = now;

        if (assetsGameRoot == null) {
            String prop = System.getProperty("tlr.assetsGame");
            File[] candidates = prop != null && !prop.trim().isEmpty()
                ? new File[]{new File(prop.trim()), new File("../Assets_Game"), new File("Assets_Game")}
                : new File[]{new File("../Assets_Game"), new File("Assets_Game")};
            for (File cand : candidates) {
                if (cand.isDirectory() && new File(cand, "01_NhanVat_CaiTrang_Boss").isDirectory()) {
                    try {
                        assetsGameRoot = cand.getCanonicalFile();
                    } catch (Exception e) {
                        assetsGameRoot = cand.getAbsoluteFile();
                    }
                    break;
                }
            }
        }
        if (assetsGameRoot == null || !assetsGameRoot.isDirectory()) {
            return;
        }

        Map<String, File> next = new HashMap<String, File>(40960);
        File particlesDir = new File(assetsGameRoot, "08_Am_Thanh_Va_Hat/01_Hieu_Ung_Hat_Particles");
        if (particlesDir.isDirectory()) {
            putIndexed(next, "resources/particles", particlesDir);
        }
        File verDir = new File(assetsGameRoot.getParentFile(), "Server/data/versions");
        if (verDir.isDirectory()) {
            String[][] verPairs = new String[][]{
                {"version_resources", "resources-version"},
                {"version_item", "version-item"},
                {"version_map", "version-map"},
                {"version_skill", "version-skill"},
                {"version_character", "version-character-data"},
                {"version_mob", "version-mob-data"}
            };
            for (String[] vp : verPairs) {
                File vf = new File(verDir, vp[0]);
                if (vf.isFile()) {
                    putIndexed(next, vp[1], vf);
                }
            }
        }
        walkAssetsGameDir(assetsGameRoot, "", next);
        assetsGameIndex = next;
    }

    private static void putIndexed(Map<String, File> out, String key, File f) {
        if (key == null || f == null) {
            return;
        }
        out.put(key, f);
        String lower = key.toLowerCase(Locale.ROOT);
        if (!lower.equals(key) && !out.containsKey(lower)) {
            out.put(lower, f);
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

    private static String normalizeResourcePath(String rawPath) {
        if (rawPath == null) return "";
        String norm = rawPath.replace('\\', '/');
        while (norm.startsWith("/")) {
            norm = norm.substring(1);
        }
        if (norm.startsWith("resources/icon/") && norm.endsWith(".png")) {
            String stem = norm.substring("resources/icon/".length(), norm.length() - 4);
            if (stem.length() <= 5 && isAllDigits(stem)) {
                norm = "resources/icon/" + (700000 + Integer.parseInt(stem)) + ".png";
            }
        }
        return norm;
    }

    private static void walkAssetsGameDir(File dir, String relPrefix, Map<String, File> out) {
        File[] list = dir.listFiles();
        if (list == null) return;
        for (File f : list) {
            String fn = f.getName();
            if (fn.startsWith(".")) continue;
            String rel = relPrefix.isEmpty() ? fn : (relPrefix + "/" + fn);
            if (f.isDirectory()) {
                walkAssetsGameDir(f, rel, out);
                continue;
            }
            String low = fn.toLowerCase(Locale.ROOT);
            if (low.endsWith(".json") || low.endsWith(".txt") || low.endsWith(".md") || low.endsWith(".bak") || low.endsWith(".tmp")) {
                continue;
            }
            if (rel.startsWith("07_Giao_Dien_He_Thong/01_Khung_Giao_Dien_MainImg/")) {
                String sub = rel.substring("07_Giao_Dien_He_Thong/01_Khung_Giao_Dien_MainImg/".length());
                putIndexed(out, "resources/images/" + sub, f);
                putIndexed(out, "images/" + sub, f);
            } else if (rel.startsWith("08_Am_Thanh_Va_Hat/01_Hieu_Ung_Hat_Particles/")) {
                String sub = rel.substring("08_Am_Thanh_Va_Hat/01_Hieu_Ung_Hat_Particles/".length());
                putIndexed(out, "resources/particles/" + sub, f);
            } else if (rel.startsWith("08_Am_Thanh_Va_Hat/02_Am_Thanh_Hieu_Ung_SFX/")) {
                String sub = rel.substring("08_Am_Thanh_Va_Hat/02_Am_Thanh_Hieu_Ung_SFX/".length());
                putIndexed(out, "resources/sounds/" + sub, f);
            } else if (rel.startsWith("08_Am_Thanh_Va_Hat/03_Nhac_Nen_BGM/")) {
                String sub = rel.substring("08_Am_Thanh_Va_Hat/03_Nhac_Nen_BGM/".length());
                putIndexed(out, "resources/musics/" + sub, f);
            } else if (rel.startsWith("06_Ban_Do_Map/") && low.endsWith(".png")) {
                putIndexed(out, "resources/map/backgrounds/" + fn, f);
            } else if (low.endsWith(".png")) {
                String stem = fn.substring(0, fn.length() - 4);
                if (isAllDigits(stem)) {
                    putIndexed(out, "resources/icon/" + fn, f);
                }
            }
        }
    }

    public static File resolveAssetsGameFile(String rawPath) {
        if (!isDesktop() || rawPath == null || rawPath.isEmpty()) {
            return null;
        }
        ensureAssetsGameIndexed(false);
        if (assetsGameRoot == null) {
            return null;
        }
        String norm = normalizeResourcePath(rawPath);
        Map<String, File> idx = assetsGameIndex;
        File hit = idx.get(norm);
        if (hit == null) {
            hit = idx.get(norm.toLowerCase(Locale.ROOT));
        }
        if (hit == null || !hit.exists()) {
            return null;
        }
        return hit;
    }

    private static FileHandle resolveLocalHandle(String rawPath) {
        if (Gdx.files == null) {
            return null;
        }
        String norm = normalizeResourcePath(rawPath);
        if (isDesktop()) {
            ensureAssetsGameIndexed(false);
            if (assetsGameRoot != null) {
                String mapped = norm;
                if (norm.startsWith("resources/server_cache/")) {
                    mapped = ".tlr_cache/server_cache/" + norm.substring("resources/server_cache/".length());
                } else if (norm.startsWith("resources/temp/")) {
                    mapped = ".tlr_cache/temp/" + norm.substring("resources/temp/".length());
                } else if (norm.startsWith("resources/")) {
                    mapped = ".tlr_cache/" + norm.substring("resources/".length());
                }
                return Gdx.files.local(mapped);
            }
            File target = norm.isEmpty() ? getStandaloneDesktopDataDir() : new File(getStandaloneDesktopDataDir(), norm);
            return Gdx.files.absolute(target.getAbsolutePath());
        }
        return Gdx.files.local(norm);
    }

    public static boolean hasCoreResources() {
        if (Gdx.files == null) {
            return true;
        }
        return c("resources/icon/100200.png") && c("resources/icon/700000.png");
    }

    public static final Preferences a(String string) {
        if (isDesktop()) {
            return Gdx.app.getPreferences("tlr103_" + string);
        }
        return Gdx.app.getPreferences(string);
    }

    public static String a() {
        if (isDesktop()) {
            if (hasLocalAssetsGame()) {
                return ".";
            }
            return getStandaloneDesktopDataDir().getAbsolutePath();
        }
        if (Gdx.files == null) {
            return ".";
        }
        return Gdx.files.getLocalStoragePath();
    }

    private static FileHandle resolveServerCacheHandle(String norm) {
        if (norm == null || !norm.startsWith("resources/")
                || norm.startsWith("resources/server_cache/")
                || norm.startsWith("resources/temp/")) {
            return null;
        }
        FileHandle cached = resolveLocalHandle("resources/server_cache/" + norm.substring("resources/".length()));
        return (cached != null && cached.exists()) ? cached : null;
    }

    public static boolean b(String string) {
        return c(string);
    }

    public static boolean c(String string) {
        String norm = normalizeResourcePath(string);
        if (resolveAssetsGameFile(norm) != null) {
            return true;
        }
        if (resolveServerCacheHandle(norm) != null) {
            return true;
        }
        FileHandle localFh = resolveLocalHandle(norm);
        if (localFh != null && localFh.exists()) {
            return true;
        }
        return Gdx.files != null && Gdx.files.internal(norm).exists();
    }

    public static boolean d(String string) {
        return c(string);
    }

    public static String e(String string) {
        return string;
    }

    public static FileHandle localWrite(String string) {
        FileHandle fileHandle = resolveLocalHandle(string);
        if (fileHandle.parent() != null && !fileHandle.parent().exists()) {
            fileHandle.parent().mkdirs();
        }
        return fileHandle;
    }

    public static FileHandle f(String string) {
        String norm = normalizeResourcePath(string);
        if (norm.startsWith("resources/temp/") || norm.startsWith("resources/server_cache/")) {
            return localWrite(norm);
        }
        File agFile = resolveAssetsGameFile(norm);
        if (agFile != null) {
            return Gdx.files.absolute(agFile.getAbsolutePath());
        }
        FileHandle cachedFh = resolveServerCacheHandle(norm);
        if (cachedFh != null) {
            return cachedFh;
        }
        FileHandle localFh = resolveLocalHandle(norm);
        if (localFh != null && localFh.exists()) {
            return localFh;
        }
        if (Gdx.files != null) {
            FileHandle internalFh = Gdx.files.internal(norm);
            if (internalFh.exists()) {
                return internalFh;
            }
        }
        return localWrite(norm);
    }

    public static void a(String string, byte[] byArray) {
        if (byArray == null) {
            return;
        }
        FileHandle fileHandle = localWrite(string);
        fileHandle.writeBytes(byArray, false);
    }

    private static int readBigEndianIntHeader(byte[] data) {
        if (data == null || data.length < 4) return -1;
        return ((data[0] & 0xFF) << 24) | ((data[1] & 0xFF) << 16) | ((data[2] & 0xFF) << 8) | (data[3] & 0xFF);
    }

    public static byte[] g(String string) {
        String norm = normalizeResourcePath(string);
        File agFile = resolveAssetsGameFile(norm);
        if (agFile != null) {
            return Gdx.files.absolute(agFile.getAbsolutePath()).readBytes();
        }
        FileHandle cachedFh = resolveServerCacheHandle(norm);
        if (cachedFh != null) {
            return cachedFh.readBytes();
        }
        FileHandle localFh = resolveLocalHandle(norm);
        FileHandle internalFh = Gdx.files != null ? Gdx.files.internal(norm) : null;
        if (norm.startsWith("version-") && internalFh != null && internalFh.exists()) {
            byte[] intBytes = internalFh.readBytes();
            if (localFh == null || !localFh.exists()) {
                return intBytes;
            }
            byte[] locBytes = localFh.readBytes();
            if (readBigEndianIntHeader(intBytes) >= readBigEndianIntHeader(locBytes)) {
                return intBytes;
            }
            return locBytes;
        }
        if (localFh != null && localFh.exists()) {
            return localFh.readBytes();
        }
        if (internalFh.exists()) {
            return internalFh.readBytes();
        }
        return new byte[0];
    }

    public static byte[] a(FileHandle fileHandle) {
        if (fileHandle != null && fileHandle.exists()) {
            return fileHandle.readBytes();
        }
        return new byte[0];
    }

    public static FileHandle h(String string) {
        FileHandle fileHandle = localWrite(string);
        byte[] byArray = avc.a(auy.g(string));
        fileHandle.writeBytes(byArray, false);
        return fileHandle;
    }

    public static FileHandle a(byte[] byArray) {
        return new a(byArray);
    }

    public static void a(FileHandle fileHandle, String string) {
        extractZipWithProgress(fileHandle, string, null);
    }

    public static void extractZipStreamToDir(InputStream rawStream, String targetSubDir, byte[] sharedBuf, UnzipProgressListener listener) throws Exception {
        FileHandle dirHandle = localWrite(targetSubDir);
        if (!dirHandle.exists()) {
            dirHandle.mkdirs();
        }
        File baseDir = dirHandle.file();
        byte[] buf = (sharedBuf != null && sharedBuf.length >= 16384) ? sharedBuf : new byte[131072];
        java.util.HashSet<String> ensuredParents = new java.util.HashSet<String>(64);
        int extractedCount = 0;
        try (ZipInputStream zipInputStream = new ZipInputStream(rawStream)) {
            ZipEntry zipEntry = zipInputStream.getNextEntry();
            while (zipEntry != null) {
                String entryName = zipEntry.getName();
                if (entryName != null && !entryName.contains("..")) {
                    File outFile = new File(baseDir, entryName);
                    if (zipEntry.isDirectory()) {
                        String dp = outFile.getAbsolutePath();
                        if (ensuredParents.add(dp) && !outFile.exists()) {
                            outFile.mkdirs();
                        }
                    } else {
                        File parent = outFile.getParentFile();
                        if (parent != null) {
                            String pp = parent.getAbsolutePath();
                            if (ensuredParents.add(pp) && !parent.exists()) {
                                parent.mkdirs();
                            }
                        }
                        try (FileOutputStream fos = new FileOutputStream(outFile)) {
                            int n;
                            while ((n = zipInputStream.read(buf)) != -1) {
                                fos.write(buf, 0, n);
                            }
                        }
                        extractedCount++;
                        if (listener != null && (extractedCount == 1 || extractedCount % 250 == 0)) {
                            listener.onEntry(extractedCount, entryName);
                        }
                    }
                }
                zipInputStream.closeEntry();
                zipEntry = zipInputStream.getNextEntry();
            }
            if (listener != null) {
                listener.onEntry(extractedCount, "done");
            }
        }
    }

    public static void extractZipWithProgress(FileHandle fileHandle, String string, UnzipProgressListener listener) {
        try (InputStream inputStream = fileHandle.read(131072)) {
            extractZipStreamToDir(inputStream, string, new byte[131072], listener);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void b() {
        String[] cacheFiles = new String[]{
            "server-list", "resources-version", "version-item",
            "version-map", "version-skill", "version-character-data", "version-mob-data"
        };
        for (String cf : cacheFiles) {
            FileHandle fh = resolveLocalHandle(cf);
            if (fh != null && fh.exists()) {
                fh.delete();
            }
        }
        if (!hasLocalAssetsGame()) {
            FileHandle resDir = resolveLocalHandle("resources");
            if (resDir != null && resDir.exists()) {
                resDir.deleteDirectory();
            }
        }
    }

    public static class a extends FileHandle {
        byte[] a;

        public a(byte[] byArray) {
            super((File) null);
            this.a = byArray;
        }

        @Override
        public InputStream read() {
            return new ByteArrayInputStream(this.a);
        }
    }
}
