import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Preferences;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public class aek {
    public interface FpsApplier {
        void apply(int fps);
    }

    public static final String PORTAL_HOME_URL = "https://anhsuyyy.github.io/tinh-linh-rong/";
    public static final String HUB_RAW_URL = "https://raw.githubusercontent.com/anhsuyyy/tinh-linh-rong/main/server.txt";
    public static final String HUB_PAGES_URL = "https://anhsuyyy.github.io/tinh-linh-rong/server.txt";
    public static volatile String DEFAULT_CLOUDFLARE_URL = "https://euros-compiled-makeup-memphis.trycloudflare.com";
    public static final String SERVER_NAME_TEST = "SV Test";
    public static final String SERVER_NAME_PROMAX = "SV Promax";

    public static boolean a = false;
    public static boolean b;
    public static boolean c;
    public static boolean d;
    private static Preferences ag;
    private static Preferences ah;
    private static Preferences ai;
    private static Preferences aj;
    private static int targetFps = 60;
    private static FpsApplier fpsApplier;

    public static float e = 0.0f;
    public static float f = 1.0f;
    public static boolean g;
    public static boolean h;
    public static boolean i;
    public static boolean j;
    public static a k;
    public static final a l = new a();
    public static final a m = new a();
    public static final a n = new a();
    public static final a o = new a();
    public static final a[] p = new a[]{new a(), new a(), new a(), new a(), new a(), new a(), new a()};
    public static final a q = new a();
    public static final a r = new a();
    public static final a s = new a();
    public static final a t = new a();
    public static final a u = new a();
    static {
        u.a = com.badlogic.gdx.Input.Keys.R;
    }
    public static boolean v;
    public static boolean w;
    public static boolean x;
    public static boolean y;
    public static byte z;
    public static byte aa;
    public static boolean ab;
    public static byte ac;
    public static byte ad;
    public static boolean[] ae = new boolean[7];
    public static boolean af;

    public static void a() {
        ag = auy.a("setting");
        ah = auy.a("music");
        ai = auy.a("server");
        aj = auy.a("account");
        e = ah.getFloat("vol_music", 0.0f);
        f = ah.getFloat("vol_sound", 1.0f);
        if (u.a <= 0) {
            u.a = com.badlogic.gdx.Input.Keys.R;
        }
        targetFps = 60;
        applyTargetFps();
        refreshFromHubAsync();
    }

    private static String fetchSingleUrlLine(String urlStr) {
        HttpURLConnection conn = null;
        try {
            URL u = new URL(urlStr + (urlStr.contains("?") ? "&t=" : "?t=") + System.currentTimeMillis());
            conn = (HttpURLConnection) u.openConnection();
            conn.setConnectTimeout(2200);
            conn.setReadTimeout(2200);
            conn.setUseCaches(false);
            conn.setRequestProperty("Cache-Control", "no-cache");
            if (conn.getResponseCode() == 200) {
                try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = br.readLine()) != null) {
                        String t = line.trim();
                        if (!t.isEmpty() && !t.startsWith("#")) {
                            return t;
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (conn != null) {
                try { conn.disconnect(); } catch (Throwable ignored) {}
            }
        }
        return null;
    }

    public static boolean isAutoManagedEndpoint(String ep) {
        if (ep == null) return true;
        String s = ep.trim().toLowerCase(Locale.ROOT);
        return s.isEmpty()
            || "auto".equals(s)
            || s.contains("trycloudflare.com")
            || s.contains("anhsuyyy.github.io")
            || s.contains("githubusercontent.com");
    }

    public static String fetchLatestHubEndpointBlocking() {
        String ep = fetchSingleUrlLine(HUB_RAW_URL);
        if (ep == null || ep.isEmpty()) {
            ep = fetchSingleUrlLine(HUB_PAGES_URL);
        }
        if (ep != null && !ep.isEmpty()) {
            DEFAULT_CLOUDFLARE_URL = ep;
            if (ai != null && isAutoManagedEndpoint(ai.getString("promax_endpoint", ""))) {
                ai.putString("promax_endpoint", ep);
                ai.putString("saved_custom_endpoint", ep);
                if (isPromaxSelected()) {
                    selectPromaxServer(ep);
                } else {
                    ai.flush();
                }
            }
            return ep;
        }
        return DEFAULT_CLOUDFLARE_URL;
    }

    public static void refreshFromHubAsync() {
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                String updated = fetchLatestHubEndpointBlocking();
                if (updated != null && Gdx.app != null) {
                    Gdx.app.postRunnable(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                xk.syncResourceUrls();
                            } catch (Throwable ignored) {}
                        }
                    });
                }
            }
        }, "TLR-HubResolver");
        t.setDaemon(true);
        t.start();
    }

    public static int getTargetFps() {
        return 60;
    }

    public static void setTargetFps(int fps) {
        targetFps = 60;
        if (ag != null) {
            ag.putInteger("target_fps", 60);
            ag.flush();
        }
        applyTargetFps();
    }

    public static void setFpsApplier(FpsApplier applier) {
        fpsApplier = applier;
        if (applier != null && ag != null) {
            try {
                applier.apply(60);
            } catch (Throwable ignored) {}
        }
    }

    public static void applyTargetFps() {
        if (Gdx.graphics != null) {
            try {
                Gdx.graphics.setVSync(true);
                Gdx.graphics.setForegroundFPS(60);
            } catch (Throwable ignored) {}
        }
        if (fpsApplier != null) {
            try {
                fpsApplier.apply(60);
            } catch (Throwable ignored) {}
        }
    }

    public static boolean b() {
        return false;
    }

    public static void c() {
        if (ag != null) {
            ag.putBoolean("small_windows", false);
            ag.flush();
        }
    }

    public static String getTestEndpoint() {
        if (auy.isDesktop()) {
            return "127.0.0.1:7550";
        }
        String savedTestHost = ai != null ? ai.getString("test_lan_host", "") : "";
        if (savedTestHost != null && !savedTestHost.trim().isEmpty()) {
            return savedTestHost.trim() + ":7550";
        }
        return "192.168.1.24:7550";
    }

    public static void selectDirectLocalHost(String host) {
        if (host == null || host.trim().isEmpty()) return;
        String cleanHost = host.trim();
        if (ai != null && !auy.isDesktop()) {
            ai.putString("test_lan_host", cleanHost);
        }
        ClientWsTunnel.closeActiveBridgeSockets();
        if (ai != null) {
            ai.putString("server_mode", "TEST");
            ai.putString("name", SERVER_NAME_TEST);
            ai.putString("raw_endpoint", cleanHost + ":7550");
            ai.putString("ip", cleanHost);
            ai.putInteger("port", 7550);
            ai.flush();
        }
    }

    public static String getPromaxEndpoint() {
        if (ai == null) {
            return DEFAULT_CLOUDFLARE_URL;
        }
        String saved = ai.getString("promax_endpoint", "");
        if (saved == null || saved.trim().isEmpty()) {
            String legacy = ai.getString("saved_custom_endpoint", "");
            if (legacy != null && !legacy.trim().isEmpty()
                && !legacy.contains("slam-slicer-wagon.ngrok-free.dev")
                && !"127.0.0.1:7550".equals(legacy.trim())) {
                saved = legacy.trim();
            } else {
                saved = DEFAULT_CLOUDFLARE_URL;
            }
            ai.putString("promax_endpoint", saved);
            ai.flush();
        }
        return saved.trim();
    }

    public static String getSavedCustomEndpoint() {
        return getPromaxEndpoint();
    }

    public static boolean isPromaxSelected() {
        if (ai == null) {
            return !auy.hasLocalAssetsGame();
        }
        String mode = ai.getString("server_mode", "");
        if (mode == null || mode.trim().isEmpty()) {
            mode = auy.hasLocalAssetsGame() ? "TEST" : "PROMAX";
            ai.putString("server_mode", mode);
            ai.putString("name", "PROMAX".equals(mode) ? SERVER_NAME_PROMAX : SERVER_NAME_TEST);
            ai.flush();
        }
        return "PROMAX".equalsIgnoreCase(mode.trim());
    }

    public static void selectTestServer() {
        ClientWsTunnel.closeActiveBridgeSockets();
        String testRaw = getTestEndpoint();
        String host = "127.0.0.1";
        int port = 7550;
        int colon = testRaw.lastIndexOf(':');
        if (colon > 0 && colon < testRaw.length() - 1) {
            host = testRaw.substring(0, colon).trim();
            try {
                port = Integer.parseInt(testRaw.substring(colon + 1).trim());
            } catch (NumberFormatException ignored) {}
        }
        if (ai != null) {
            ai.putString("server_mode", "TEST");
            ai.putString("name", SERVER_NAME_TEST);
            ai.putString("raw_endpoint", testRaw);
            ai.putString("ip", host);
            ai.putInteger("port", port);
            ai.flush();
        }
    }

    public static void selectPromaxServer(String rawInput) {
        String clean = (rawInput == null || rawInput.trim().isEmpty()) ? getPromaxEndpoint() : rawInput.trim();
        if (ClientWsTunnel.isWebSocketEndpoint(clean)) {
            int localPort = ClientWsTunnel.ensureLocalPortFor(clean);
            if (ai != null) {
                ai.putString("server_mode", "PROMAX");
                ai.putString("name", SERVER_NAME_PROMAX);
                ai.putString("promax_endpoint", clean);
                ai.putString("saved_custom_endpoint", clean);
                ai.putString("raw_endpoint", clean);
                ai.putString("ip", "127.0.0.1");
                ai.putInteger("port", localPort);
                ai.flush();
            }
        } else {
            ClientWsTunnel.closeActiveBridgeSockets();
            String host = clean;
            int port = 7550;
            int colon = clean.lastIndexOf(':');
            if (colon > 0 && colon < clean.length() - 1) {
                try {
                    port = Integer.parseInt(clean.substring(colon + 1).trim());
                    host = clean.substring(0, colon).trim();
                } catch (NumberFormatException ignored) {}
            }
            String normalizedRaw = host + ":" + port;
            if (ai != null) {
                ai.putString("server_mode", "PROMAX");
                ai.putString("name", SERVER_NAME_PROMAX);
                ai.putString("promax_endpoint", normalizedRaw);
                ai.putString("saved_custom_endpoint", normalizedRaw);
                ai.putString("raw_endpoint", normalizedRaw);
                ai.putString("ip", host);
                ai.putInteger("port", port);
                ai.flush();
            }
        }
    }

    public static String getRawEndpoint() {
        return isPromaxSelected() ? getPromaxEndpoint() : getTestEndpoint();
    }

    public static void setEndpoint(String displayName, String rawInput, boolean rememberAsCustom) {
        if (SERVER_NAME_TEST.equalsIgnoreCase(displayName)) {
            selectTestServer();
        } else {
            selectPromaxServer(rawInput);
        }
    }

    public static String getActiveHttpBase() {
        String raw = getRawEndpoint();
        if (ClientWsTunnel.isWebSocketEndpoint(raw)) {
            return ClientWsTunnel.getHttpsResourceBase(raw);
        }
        String httpPort = System.getProperty("tlr.httpPort", "7551").trim();
        String host = raw;
        int colon = raw.lastIndexOf(':');
        if (colon > 0) {
            host = raw.substring(0, colon).trim();
        }
        if (host.isEmpty() || host.contains("ngrok") || "147.185.221.217".equals(host)) {
            return ClientWsTunnel.getHttpsResourceBase(DEFAULT_CLOUDFLARE_URL);
        }
        return "http://" + host + ":" + httpPort;
    }

    public static void a(String string, String string2, int n2) {
        // Ignore cmd=37 server-list name overrides so outer Login screen always keeps "SV Test" or "SV Promax"
    }

    public static String d() {
        String label = isPromaxSelected() ? SERVER_NAME_PROMAX : SERVER_NAME_TEST;
        if (ai != null) {
            ai.putString("name", label);
            ai.flush();
        }
        return label;
    }

    public static String e() {
        String raw = getRawEndpoint();
        if (ClientWsTunnel.isWebSocketEndpoint(raw)) {
            ClientWsTunnel.ensureLocalPortFor(raw);
            return "127.0.0.1";
        }
        int colon = raw.lastIndexOf(':');
        return colon > 0 ? raw.substring(0, colon).trim() : raw;
    }

    public static int f() {
        String raw = getRawEndpoint();
        if (ClientWsTunnel.isWebSocketEndpoint(raw)) {
            return ClientWsTunnel.ensureLocalPortFor(raw);
        }
        int colon = raw.lastIndexOf(':');
        if (colon > 0 && colon < raw.length() - 1) {
            try {
                return Integer.parseInt(raw.substring(colon + 1).trim());
            } catch (NumberFormatException ignored) {}
        }
        return 7550;
    }

    public static String g() {
        return aj.getString("username", "");
    }

    public static String h() {
        return aj.getString("password", "");
    }

    public static void a(String string, String string2) {
        aj.putString("username", string);
        aj.putString("password", string2);
        aj.flush();
    }

    public static void i() {
        ah.putFloat("vol_music", e);
        ah.putFloat("vol_sound", f);
        ah.flush();
    }

    public static void j() {
        adz.a().ay();
    }

    public static void k() {
        if (ai != null) {
            ai.clear();
            ai.flush();
        }
        if (aj != null) {
            aj.flush();
        }
    }

    public static class a {
        public int a;
        public boolean b;
    }
}
