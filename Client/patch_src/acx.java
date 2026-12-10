import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.ObjectMap;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Cross-platform Image & Live Server Delta Resource Sync (acx):
 *  - Works identically on Desktop and Android (uses LibGDX FileHandle via auy.f, zero java.nio.file dependency).
 *  - Syncs all custom HD icons, V2 skills, 3 NRO melee icons (35114..35116), NPC avatars (35201..35240),
 *    and NRO mob sprites (50000..50297) from the active server HTTP port (:7551) on both PC and Android!
 */
public class acx {
    private static final byte[] d = new byte[0x800000];
    private static final ObjectMap<Integer, acx> e = new ObjectMap<Integer, acx>();
    private static final ObjectMap<String, acx> f = new ObjectMap<String, acx>();
    private static boolean serverSyncInitialized = false;
    private static volatile String currentServerHash = "";
    private static volatile boolean pollerStarted = false;
    private static final long MISSING_COOLDOWN_MS = 60_000L;

    public int a;
    public String b;
    protected TextureRegion c;
    private byte[] g;
    private long h = System.currentTimeMillis();
    private long i = 0L;
    private long missingCooldownUntilMs = 0L;

    private static FileHandle getCacheFile(String relPath) {
        String clean = relPath.replace('\\', '/');
        while (clean.startsWith("/")) {
            clean = clean.substring(1);
        }
        if (clean.contains("..")) {
            return null;
        }
        return auy.f("resources/server_cache/" + clean);
    }

    private static String getServerHttpBase() {
        String forcedHost = System.getProperty("tlr.host");
        String port = System.getProperty("tlr.httpPort", "7551").trim();
        if (forcedHost != null && !forcedHost.trim().isEmpty()) {
            if (ClientWsTunnel.isWebSocketEndpoint(forcedHost)) {
                return ClientWsTunnel.getHttpsResourceBase(forcedHost);
            }
            return "http://" + forcedHost.trim() + ":" + port;
        }
        return aek.getActiveHttpBase();
    }

    public static synchronized void ensureServerSyncLoaded() {
        if (serverSyncInitialized || Gdx.files == null || Gdx.gl == null) {
            return;
        }
        serverSyncInitialized = true;
        if (auy.isDesktop()) {
            try {
                syncDeltaFromServer();
            } catch (Throwable t) {
                System.err.println("[TLR ResourceSync] Initial sync warning: " + t);
            }
        }
        startBackgroundHotReloadPoller();
    }

    public static List<String> syncDeltaFromServer() throws Exception {
        FileHandle manifestFile = getCacheFile("manifest.idx");
        Map<String, String> localCrc = new HashMap<String, String>(256);
        String localHash = "";
        if (manifestFile != null && manifestFile.exists()) {
            String content = new String(manifestFile.readBytes(), StandardCharsets.UTF_8);
            for (String raw : content.split("\n")) {
                String line = raw.trim();
                if (line.startsWith("HASH=")) {
                    localHash = line.substring(5).trim();
                } else if (!line.isEmpty()) {
                    int c1 = line.indexOf(',');
                    int c2 = line.indexOf(',', c1 + 1);
                    if (c1 > 0 && c2 > c1) {
                        localCrc.put(line.substring(0, c1), line.substring(c1 + 1, c2));
                    }
                }
            }
        }
        String base = getServerHttpBase();
        String remoteManifest = httpGetText(base + "/res/manifest", 1200, 3500);
        String[] lines = remoteManifest.split("\n");
        String remoteHash = "";
        List<String> needed = new ArrayList<String>();
        Set<String> remoteSet = new HashSet<String>(256);
        for (String raw : lines) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            if (line.startsWith("HASH=")) {
                remoteHash = line.substring(5).trim();
                continue;
            }
            int c1 = line.indexOf(',');
            int c2 = line.indexOf(',', c1 + 1);
            if (c1 <= 0 || c2 <= c1) continue;
            String rel = line.substring(0, c1);
            String crc = line.substring(c1 + 1, c2);
            remoteSet.add(rel);
            FileHandle target = getCacheFile(rel);
            if (target == null) continue;
            if (!crc.equals(localCrc.get(rel)) || !target.exists()) {
                needed.add(rel);
            }
        }
        List<String> removed = new ArrayList<String>();
        for (String oldRel : localCrc.keySet()) {
            if (!remoteSet.contains(oldRel)) {
                FileHandle stale = getCacheFile(oldRel);
                if (stale != null && stale.exists()) {
                    try { stale.delete(); } catch (Exception ignored) {}
                    removed.add(oldRel);
                }
            }
        }
        if (!needed.isEmpty()) {
            byte[] bundle = httpFetchBundle(base + "/res/bundle", needed.size() == lines.length - 1 ? null : needed);
            try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bundle))) {
                remoteHash = in.readUTF();
                int count = in.readInt();
                for (int k = 0; k < count; k++) {
                    String rel = in.readUTF();
                    in.readUTF();
                    int len = in.readInt();
                    byte[] payload = new byte[len];
                    in.readFully(payload);
                    FileHandle out = getCacheFile(rel);
                    if (out != null) {
                        if (out.parent() != null) out.parent().mkdirs();
                        out.writeBytes(payload, false);
                    }
                }
            }
        }
        if (manifestFile != null && !remoteHash.isEmpty() && (!remoteHash.equals(localHash) || !needed.isEmpty() || !removed.isEmpty())) {
            manifestFile.writeBytes(remoteManifest.getBytes(StandardCharsets.UTF_8), false);
        }
        if (!remoteHash.isEmpty()) {
            currentServerHash = remoteHash;
        } else if (!localHash.isEmpty()) {
            currentServerHash = localHash;
        }
        needed.addAll(removed);
        return needed;
    }

    private static byte[] readStreamFully(InputStream in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream(8192);
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) != -1) {
            bos.write(buf, 0, n);
        }
        return bos.toByteArray();
    }

    private static String httpGetText(String urlStr, int connTimeout, int readTimeout) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(connTimeout);
        conn.setReadTimeout(readTimeout);
        conn.setUseCaches(false);
        try (InputStream in = conn.getInputStream()) {
            return new String(readStreamFully(in), StandardCharsets.UTF_8);
        } finally {
            conn.disconnect();
        }
    }

    private static byte[] httpFetchBundle(String urlStr, List<String> paths) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(2000);
        conn.setReadTimeout(12000);
        conn.setUseCaches(false);
        try {
            if (paths != null && !paths.isEmpty()) {
                conn.setRequestMethod("POST");
                conn.setDoOutput(true);
                StringBuilder sb = new StringBuilder(paths.size() * 24);
                for (String p : paths) {
                    sb.append(p).append('\n');
                }
                byte[] body = sb.toString().getBytes(StandardCharsets.UTF_8);
                conn.setFixedLengthStreamingMode(body.length);
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(body);
                }
            }
            try (InputStream in = conn.getInputStream()) {
                return readStreamFully(in);
            }
        } finally {
            conn.disconnect();
        }
    }

    private static void startBackgroundHotReloadPoller() {
        if (pollerStarted) return;
        pollerStarted = true;
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                if (!auy.isDesktop()) {
                    try {
                        final List<String> initialUpdated = syncDeltaFromServer();
                        if (!initialUpdated.isEmpty() && Gdx.app != null) {
                            Gdx.app.postRunnable(new Runnable() {
                                @Override
                                public void run() {
                                    applyLiveHotReloadOnGlThread(initialUpdated);
                                }
                            });
                        }
                    } catch (Throwable ignored) {}
                }
                while (true) {
                    try {
                        Thread.sleep(3000L);
                        String remoteVer = httpGetText(getServerHttpBase() + "/res/version", 800, 800).trim();
                        if (!remoteVer.isEmpty() && !remoteVer.equals(currentServerHash)) {
                            final List<String> updated = syncDeltaFromServer();
                            if (!updated.isEmpty() && Gdx.app != null) {
                                Gdx.app.postRunnable(new Runnable() {
                                    @Override
                                    public void run() {
                                        applyLiveHotReloadOnGlThread(updated);
                                    }
                                });
                            }
                        }
                    } catch (Throwable ignored) {}
                }
            }
        }, "TLR-ClientResHotReload");
        t.setDaemon(true);
        t.start();
    }

    private static synchronized void applyLiveHotReloadOnGlThread(List<String> updated) {
        for (String rel : updated) {
            try {
                if (!(rel.startsWith("icon/") || rel.startsWith("images/")) || !rel.endsWith(".png")) continue;
                String key = rel.startsWith("icon/")
                    ? rel.substring(5, rel.length() - 4)
                    : rel.substring(7, rel.length() - 4);
                FileHandle file = getCacheFile(rel);
                if ((file == null || !file.exists()) && auy.hasLocalAssetsGame()) {
                    file = auy.f("resources/" + rel);
                }
                if (file == null || !file.exists()) {
                    acx strEntry = f.get(key);
                    if (strEntry != null) { strEntry.g(); strEntry.missingCooldownUntilMs = 0L; strEntry.d(); }
                    try {
                        int intId = Integer.parseInt(key);
                        acx intEntry = e.get(Integer.valueOf(intId));
                        if (intEntry != null) { intEntry.g(); intEntry.missingCooldownUntilMs = 0L; intEntry.d(); }
                    } catch (NumberFormatException ignored) {}
                    continue;
                }
                byte[] raw = file.readBytes();
                Texture tex = avc.a(raw, raw.length);
                tex.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
                acx strEntry = f.get(key);
                if (strEntry != null) {
                    strEntry.g();
                    strEntry.a(new TextureRegion(tex));
                }
                try {
                    int intId = Integer.parseInt(key);
                    acx intEntry = e.get(Integer.valueOf(intId));
                    if (intEntry != null) {
                        intEntry.g();
                        intEntry.a(new TextureRegion(tex));
                    }
                } catch (NumberFormatException ignored) {}
            } catch (Throwable t) {
                System.err.println("[TLR HotReload] Failed applying " + rel + ": " + t);
            }
        }
    }

    public static synchronized void reloadAfterUnzip() {
        for (ObjectMap.Entry<Integer, acx> entry : e.entries()) {
            if (entry.value != null && entry.value.c == null) {
                entry.value.i = 0L;
                entry.value.missingCooldownUntilMs = 0L;
            }
        }
        for (ObjectMap.Entry<String, acx> entry : f.entries()) {
            if (entry.value != null && entry.value.c == null) {
                entry.value.i = 0L;
                entry.value.missingCooldownUntilMs = 0L;
            }
        }
        serverSyncInitialized = false;
        HudTextUtil.clearSpriteBottomPadCache();
    }

    private static boolean isLegacyNumericKey(String s) {
        if (s == null || s.isEmpty() || s.length() > 5) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }

    public static final acx a(int n2) {
        if (n2 >= 0 && n2 < 100000) {
            n2 += 700000;
        }
        if (!serverSyncInitialized) {
            ensureServerSyncLoaded();
        }
        acx acx2 = e.get(Integer.valueOf(n2));
        if (acx2 == null) {
            acx2 = new acx(n2);
            e.put(Integer.valueOf(n2), acx2);
            acx2.d();
        }
        return acx2;
    }

    public static final acx a(String string) {
        if (isLegacyNumericKey(string)) {
            string = String.valueOf(700000 + Integer.parseInt(string));
        }
        if (!serverSyncInitialized) {
            ensureServerSyncLoaded();
        }
        acx acx2 = f.get(string);
        if (acx2 == null) {
            acx2 = "1px".equals(string) ? acx.h() : new acx(string);
            f.put(string, acx2);
            acx2.d();
        }
        return acx2;
    }

    private static acx h() {
        acx acx2 = new acx("1px");
        acx2.a(new TextureRegion(avc.a(Color.WHITE)));
        return acx2;
    }

    public static void a() {
        Array<Integer> array = new Array<Integer>();
        for (ObjectMap.Entry<Integer, acx> entry : e.entries()) {
            acx acx2 = entry.value;
            if (acx2.c == null || !avc.b(acx2.h, 120000)) continue;
            acx2.g();
            array.add(entry.key);
        }
        for (Integer k : array) {
            e.remove(k);
        }
    }

    protected acx() {
    }

    public acx(Texture texture) {
        this.c = new TextureRegion(texture);
    }

    public acx(String string) {
        this.b = string;
    }

    private acx(int n2) {
        this.a = n2;
    }

    public final int b() {
        if (this.c != null) {
            return this.c.getRegionWidth();
        }
        return 0;
    }

    public final int c() {
        if (this.c != null) {
            return this.c.getRegionHeight();
        }
        return 0;
    }

    private static final Set<String> inflightFetches = new HashSet<String>();

    private static void fetchMissingIconAsync(final String iconKey) {
        if (iconKey == null || iconKey.isEmpty() || iconKey.contains("..")) {
            return;
        }
        synchronized (inflightFetches) {
            if (inflightFetches.contains(iconKey)) {
                return;
            }
            inflightFetches.add(iconKey);
        }
        Thread fetcher = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String urlStr = getServerHttpBase() + "/resources/icon/" + iconKey + ".png";
                    HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
                    conn.setConnectTimeout(1500);
                    conn.setReadTimeout(5000);
                    conn.setUseCaches(false);
                    try (InputStream in = conn.getInputStream()) {
                        final byte[] data = readStreamFully(in);
                        if (data != null && data.length > 0) {
                            FileHandle dest = auy.localWrite("resources/icon/" + iconKey + ".png");
                            dest.writeBytes(data, false);
                            if (Gdx.app != null) {
                                Gdx.app.postRunnable(new Runnable() {
                                    @Override
                                    public void run() {
                                        acx sEntry = f.get(iconKey);
                                        if (sEntry != null) {
                                            sEntry.i = 0L;
                                            sEntry.missingCooldownUntilMs = 0L;
                                        }
                                        try {
                                            int intId = Integer.parseInt(iconKey);
                                            acx iEntry = e.get(Integer.valueOf(intId));
                                            if (iEntry != null) {
                                                iEntry.i = 0L;
                                                iEntry.missingCooldownUntilMs = 0L;
                                            }
                                        } catch (NumberFormatException ignored) {}
                                    }
                                });
                            }
                        }
                    } finally {
                        conn.disconnect();
                    }
                } catch (Throwable ignored) {
                } finally {
                    synchronized (inflightFetches) {
                        inflightFetches.remove(iconKey);
                    }
                }
            }
        }, "TLR-IconFetch");
        fetcher.setDaemon(true);
        fetcher.start();
    }

    private static FileHandle resolveServerOverride(String subDir, String name) {
        FileHandle fh = getCacheFile(subDir + "/" + name + ".png");
        return (fh != null && fh.exists()) ? fh : null;
    }

    public TextureRegion d() {
        long now = System.currentTimeMillis();
        this.h = now;
        try {
            if (this.c == null) {
                if (this.g != null) {
                    this.c = new TextureRegion(avc.a(this.g, this.g.length));
                    this.c.getTexture().setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
                    this.g = null;
                    this.missingCooldownUntilMs = 0L;
                    return this.c;
                }
                if (this.missingCooldownUntilMs > now) {
                    return null;
                }
                if (this.b != null) {
                    FileHandle ov = resolveServerOverride("images", this.b);
                    if (ov == null) ov = resolveServerOverride("icon", this.b);
                    if (ov != null) {
                        int n = (int) ov.length();
                        ov.readBytes(d, 0, n);
                        this.c = new TextureRegion(avc.a(d, n));
                    } else {
                        FileHandle agImg = auy.hasLocalAssetsGame() ? auy.f("resources/images/" + this.b + ".png") : null;
                        FileHandle fileHandle = (agImg != null && agImg.exists()) ? agImg : Gdx.files.internal("images/" + this.b + ".png");
                        if (fileHandle.exists()) {
                            int n2 = (int) fileHandle.length();
                            fileHandle.readBytes(d, 0, n2);
                            this.c = new TextureRegion(avc.a(d, n2));
                        } else {
                            fileHandle = auy.f("resources/icon/" + this.b + ".png");
                            if (fileHandle.exists()) {
                                int n3 = (int) fileHandle.length();
                                fileHandle.readBytes(d, 0, n3);
                                this.c = new TextureRegion(avc.a(d, n3));
                            } else if (avc.b(this.i, 8000)) {
                                this.i = now;
                                fetchMissingIconAsync(this.b);
                            }
                        }
                    }
                } else {
                    String idStr = String.valueOf(this.a);
                    FileHandle ov = resolveServerOverride("icon", idStr);
                    if (ov == null) ov = resolveServerOverride("images", idStr);
                    if (ov != null) {
                        int n = (int) ov.length();
                        ov.readBytes(d, 0, n);
                        this.c = new TextureRegion(avc.a(d, n));
                    } else {
                        FileHandle fileHandle = Gdx.files.internal("images/" + this.a + ".png");
                        if (fileHandle.exists()) {
                            int n4 = (int) fileHandle.length();
                            fileHandle.readBytes(d, 0, n4);
                            this.c = new TextureRegion(avc.a(d, n4));
                        } else {
                            fileHandle = auy.f("resources/icon/" + this.a + ".png");
                            if (fileHandle.exists()) {
                                int n5 = (int) fileHandle.length();
                                fileHandle.readBytes(d, 0, n5);
                                this.c = new TextureRegion(avc.a(d, n5));
                            } else if (avc.b(this.i, 8000)) {
                                this.i = now;
                                fetchMissingIconAsync(idStr);
                            }
                        }
                    }
                }
                if (this.c != null) {
                    this.c.getTexture().setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
                    this.g = null;
                    this.missingCooldownUntilMs = 0L;
                } else {
                    this.missingCooldownUntilMs = now + MISSING_COOLDOWN_MS;
                }
            }
        } catch (Exception ignored) {
            this.missingCooldownUntilMs = now + MISSING_COOLDOWN_MS;
        }
        return this.c;
    }

    public void a(byte[] byArray) {
    }

    public final void a(TextureRegion textureRegion) {
        this.c = textureRegion;
        if (textureRegion != null) {
            this.missingCooldownUntilMs = 0L;
        }
    }

    public final void b(byte[] byArray) {
        this.c = new TextureRegion(avc.a(byArray, byArray.length));
        this.missingCooldownUntilMs = 0L;
    }

    public final acx a(boolean bl2) {
        if (this.d() != null && this.d().isFlipX() != bl2) {
            this.d().flip(true, false);
        }
        return this;
    }

    public final acx b(boolean bl2) {
        if (this.d() != null && this.d().isFlipY() != bl2) {
            this.d().flip(false, true);
        }
        return this;
    }

    public final acx a(boolean bl2, boolean bl3) {
        this.a(bl2);
        this.b(bl3);
        return this;
    }

    public final void e() {
        if (this.d() == null) {
            return;
        }
        if (this.d().isFlipX()) {
            this.d().flip(true, false);
        }
        if (this.d().isFlipY()) {
            this.d().flip(false, true);
        }
    }

    public final void f() {
        this.c = null;
        this.missingCooldownUntilMs = 0L;
    }

    @Override
    public String toString() {
        return this.a + " - " + this.b;
    }

    public void g() {
        if (this.c != null) {
            Texture texture = this.c.getTexture();
            if (texture != null) {
                texture.dispose();
            }
            this.c = null;
        }
        this.g = null;
        this.missingCooldownUntilMs = 0L;
    }

    static {
        auu.h();
    }
}
