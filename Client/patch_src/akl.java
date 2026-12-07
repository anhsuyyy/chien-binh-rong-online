import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.ui.Button;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Array;
import com.github.tommyettinger.textra.TextraLabel;
import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

public class akl extends aki {
    private ake b;
    private a c;
    private Button d;
    private Button e;
    private Array<b> f = new Array<b>();
    private long g;
    private volatile boolean checkingManifest = false;
    private volatile boolean downloading = false;

    public akl(ake mainScreen) {
        super(mainScreen.x(), ake.d.b);
        this.b = mainScreen;
        this.a();
    }

    private static String fetchQuickText(String urlStr, int connectMs, int readMs) {
        if (urlStr == null || urlStr.trim().isEmpty()) {
            return null;
        }
        HttpURLConnection conn = null;
        try {
            URL u = new URL(urlStr.trim());
            conn = (HttpURLConnection) u.openConnection();
            conn.setConnectTimeout(connectMs);
            conn.setReadTimeout(readMs);
            conn.setUseCaches(false);
            if (conn.getResponseCode() == 200) {
                StringBuilder sb = new StringBuilder(256);
                try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                    char[] buf = new char[1024];
                    int n;
                    while ((n = br.read(buf)) != -1) {
                        sb.append(buf, 0, n);
                    }
                }
                return sb.toString().trim();
            }
        } catch (Throwable ignored) {
        } finally {
            if (conn != null) {
                try { conn.disconnect(); } catch (Throwable ignored) {}
            }
        }
        return null;
    }

    private static byte[] fetchQuickBytes(String urlStr, int connectMs, int readMs) {
        if (urlStr == null || urlStr.trim().isEmpty()) {
            return null;
        }
        HttpURLConnection conn = null;
        try {
            URL u = new URL(urlStr.trim());
            conn = (HttpURLConnection) u.openConnection();
            conn.setConnectTimeout(connectMs);
            conn.setReadTimeout(readMs);
            conn.setUseCaches(false);
            if (conn.getResponseCode() == 200) {
                ByteArrayOutputStream bos = new ByteArrayOutputStream(65536);
                try (InputStream in = conn.getInputStream()) {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        bos.write(buf, 0, n);
                    }
                }
                return bos.toByteArray();
            }
        } catch (Throwable ignored) {
        } finally {
            if (conn != null) {
                try { conn.disconnect(); } catch (Throwable ignored) {}
            }
        }
        return null;
    }

    private void a() {
        auh panel = new auh(this.h) {
            private acx b = acx.a("mainimg/158");
            private acx c = acx.a("mainimg/159");

            @Override
            public void draw(Batch batch, float f2) {
                this.h.b(this.b, this.getX(), this.getY(), this.getWidth(), this.getHeight(), 0.0f, acv.g);
                this.h.b(this.c, this.getX() + this.getWidth() / 2.0f, this.getY() + 139.0f, 0.0f, acv.h);
                super.draw(batch, f2);
            }
        };
        panel.top();
        this.add(panel).size(643.0f, 626.0f).fill().padTop(220.0f);
        this.c = new a(this.h);
        panel.add(this.c).expandX().height(480.0f).fill().colspan(2).padBottom(20.0f).row();
        this.d = new alh(this.h, aeh.g, 28, "H\u1ee7y b\u1ecf");
        this.e = new ale(this.h, aeh.g, 28, "X\u00e1c nh\u1eadn");
        panel.add(this.d).size(210.0f, 74.0f).padLeft(100.0f);
        panel.add(this.e).size(210.0f, 74.0f).padRight(100.0f);
        this.d.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent inputEvent, float f2, float f3) {
                akl.this.b.c();
            }
        });
        this.e.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent inputEvent, float f2, float f3) {
                akl.this.startDownloadNow();
            }
        });
    }

    private void startDownloadNow() {
        if (this.downloading) {
            return;
        }
        if (this.f.size == 0) {
            this.g = 0L;
            return;
        }
        this.downloading = true;
        aei.j = 0L;
        aei.k = Math.max(1L, aei.i);
        aei.l = 0L;
        this.b.f();
        adz.a().bq();
        xj.a(new Runnable() {
            @Override
            public void run() {
                byte[] sharedBuf = new byte[131072];
                try {
                    while (akl.this.f.size > 0) {
                        b next = akl.this.f.removeIndex(0);
                        akl.this.streamDownloadAndExtractSingle(next, sharedBuf);
                    }
                    if (auy.hasCoreResources()) {
                        final byte[] verBytes = fetchQuickBytes(aei.o, 5000, 15000);
                        Gdx.app.postRunnable(new Runnable() {
                            @Override
                            public void run() {
                                try {
                                    if (verBytes != null && verBytes.length > 0) {
                                        aei.a(verBytes, true);
                                    }
                                    acx.reloadAfterUnzip();
                                    aef.a().b();
                                    aei.j = aei.i;
                                    aei.l = aei.k;
                                    aem.a().b(xm.a, true);
                                } catch (Throwable inner) {
                                    inner.printStackTrace();
                                } finally {
                                    akl.this.downloading = false;
                                    akl.this.b.c();
                                }
                            }
                        });
                    } else {
                        Gdx.app.postRunnable(new Runnable() {
                            @Override
                            public void run() {
                                akl.this.downloading = false;
                                akl.this.g = 0L;
                                akl.this.b.d();
                                akl.this.c.a("T\u1ea3i d\u1eef li\u1ec7u ch\u01b0a ho\u00e0n t\u1ea5t!\nNh\u1ea5n X\u00e1c nh\u1eadn \u0111\u1ec3 t\u1ea3i l\u1ea1i.");
                            }
                        });
                    }
                } catch (Throwable t) {
                    t.printStackTrace();
                    Gdx.app.postRunnable(new Runnable() {
                        @Override
                        public void run() {
                            akl.this.downloading = false;
                            akl.this.g = 0L;
                            akl.this.b.d();
                            akl.this.c.a("L\u1ed7i khi t\u1ea3i d\u1eef li\u1ec7u!\nNh\u1ea5n X\u00e1c nh\u1eadn \u0111\u1ec3 th\u1eed l\u1ea1i.");
                        }
                    });
                }
            }
        }, 0L, TimeUnit.MILLISECONDS);
    }

    @Override
    public void b(float f2) {
        if (this.downloading || this.checkingManifest) {
            return;
        }
        if ((aei.i == 0L || this.f.isEmpty()) && (this.g == 0L || avc.b(this.g, 4000))) {
            this.checkingManifest = true;
            this.g = System.currentTimeMillis();
            xj.a(new Runnable() {
                @Override
                public void run() {
                    try {
                        akl.this.c();
                    } finally {
                        akl.this.checkingManifest = false;
                    }
                }
            }, 0L, TimeUnit.MILLISECONDS);
        }
    }

    private void c() {
        if (aei.m == null || aei.m.isEmpty()) {
            xk.syncResourceUrls();
        }
        final Array<b> discovered = new Array<b>();
        Array<String> haveTags = new Array<String>();
        if (auy.hasCoreResources() && aei.a != null && !aei.a.isEmpty()) {
            String[] localParts = aei.a.split(";");
            for (String s : localParts) {
                if (!s.isEmpty()) {
                    haveTags.add(s);
                }
            }
        }
        setSafeLabel("\u0110ang ki\u1ec3m tra g\u00f3i d\u1eef li\u1ec7u t\u1eeb m\u00e1y ch\u1ee7...");
        String infoTxt = fetchQuickText(aei.m, 2000, 4000);
        if (infoTxt == null || infoTxt.isEmpty()) {
            String[] fallbacks = auy.isDesktop()
                ? new String[]{"127.0.0.1"}
                : new String[]{"192.168.1.24", "10.0.2.2"};
            for (String host : fallbacks) {
                String probe = fetchQuickText("http://" + host + ":7551/android-res/info.txt", 1500, 3000);
                if (probe != null && !probe.isEmpty()) {
                    aek.selectDirectLocalHost(host);
                    xk.syncResourceUrls();
                    infoTxt = probe;
                    break;
                }
            }
        }
        if (infoTxt == null || infoTxt.trim().isEmpty()) {
            aei.j = 0L;
            aei.i = 0L;
            setSafeLabel("Kh\u00f4ng k\u1ebft n\u1ed1i \u0111\u01b0\u1ee3c m\u00e1y ch\u1ee7 t\u1ea3i d\u1eef li\u1ec7u!\nNh\u1ea5n H\u1ee7y b\u1ecf -> Ch\u1ecdn m\u00e1y ch\u1ee7 \u0111\u1ec3 nh\u1eadp IP VPS ho\u1eb7c b\u1eadt Server.");
            return;
        }
        Array<String> neededTags = new Array<String>();
        String[] remoteTags = infoTxt.split(";");
        outer:
        for (String rTag : remoteTags) {
            String cleanTag = rTag.trim();
            if (cleanTag.isEmpty()) continue;
            for (String hTag : haveTags) {
                if (cleanTag.startsWith(hTag)) {
                    continue outer;
                }
            }
            neededTags.add(cleanTag);
        }
        long totalBytes = 0L;
        for (String tag : neededTags) {
            String packManifest = fetchQuickText(aei.n + tag, 2000, 5000);
            if (packManifest == null || packManifest.trim().isEmpty()) continue;
            String[] entries = packManifest.split(";");
            for (String entry : entries) {
                String cleanEntry = entry.trim();
                if (cleanEntry.isEmpty()) continue;
                String[] kv = cleanEntry.split(",");
                if (kv.length < 2) continue;
                try {
                    b item = new b(kv[0].trim(), Long.parseLong(kv[1].trim()));
                    discovered.add(item);
                    totalBytes += item.b;
                } catch (NumberFormatException ignored) {}
            }
        }
        final long finalTotal = totalBytes;
        Gdx.app.postRunnable(new Runnable() {
            @Override
            public void run() {
                akl.this.f.clear();
                akl.this.f.addAll(discovered);
                aei.j = 0L;
                aei.i = finalTotal > 0L ? (finalTotal + 4096L) : 0L;
                aei.k = aei.i;
                aei.l = 0L;
                if (finalTotal > 0L) {
                    akl.this.c.a("T\u1ea3i d\u1eef li\u1ec7u (" + avc.a(finalTotal) + ")\nNh\u1ea5n X\u00e1c nh\u1eadn \u0111\u1ec3 t\u1ea3i tr\u1ecdn b\u1ed9 h\u00ecnh \u1ea3nh v\u00e0 \u00e2m thanh!");
                } else if (auy.hasCoreResources()) {
                    akl.this.b.c();
                } else {
                    akl.this.c.a("Ch\u01b0a t\u00ecm th\u1ea5y g\u00f3i d\u1eef li\u1ec7u tr\u00ean m\u00e1y ch\u1ee7!");
                }
            }
        });
    }

    private void setSafeLabel(final String msg) {
        if (Gdx.app != null) {
            Gdx.app.postRunnable(new Runnable() {
                @Override
                public void run() {
                    akl.this.c.a(msg);
                }
            });
        }
    }

    private void streamDownloadAndExtractSingle(final b item, final byte[] sharedBuf) throws Exception {
        String urlStr = aei.n + item.a;
        Exception lastErr = null;
        for (int attempt = 1; attempt <= 3; attempt++) {
            long startDownloaded = aei.j;
            HttpURLConnection conn = null;
            try {
                URL u = new URL(urlStr);
                conn = (HttpURLConnection) u.openConnection();
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(60000);
                conn.setUseCaches(false);
                if (conn.getResponseCode() != 200) {
                    throw new IOException("HTTP " + conn.getResponseCode() + " for " + urlStr);
                }
                InputStream countingIn = new FilterInputStream(new BufferedInputStream(conn.getInputStream(), 262144)) {
                    @Override
                    public int read() throws IOException {
                        int v = super.read();
                        if (v >= 0) {
                            aei.j += 1L;
                            aei.l = Math.min(aei.k - 1L, aei.j);
                        }
                        return v;
                    }

                    @Override
                    public int read(byte[] bArr, int off, int len) throws IOException {
                        int n = super.read(bArr, off, len);
                        if (n > 0) {
                            aei.j += (long) n;
                            aei.l = Math.min(aei.k - 1L, aei.j);
                        }
                        return n;
                    }
                };
                if (item.a.endsWith(".zip")) {
                    auy.extractZipStreamToDir(countingIn, "resources", sharedBuf, null);
                } else {
                    FileHandle dest = auy.localWrite("resources/" + item.a);
                    try (java.io.OutputStream os = dest.write(false)) {
                        int n;
                        while ((n = countingIn.read(sharedBuf)) != -1) {
                            os.write(sharedBuf, 0, n);
                        }
                    }
                }
                return;
            } catch (Exception ex) {
                lastErr = ex;
                aei.j = startDownloaded;
                aei.l = Math.min(aei.k - 1L, aei.j);
                try { Thread.sleep(600L); } catch (InterruptedException ignored) {}
            } finally {
                if (conn != null) {
                    try { conn.disconnect(); } catch (Throwable ignored) {}
                }
            }
        }
        throw lastErr != null ? lastErr : new RuntimeException("Download failed for " + item.a);
    }

    static class b {
        public String a;
        public long b;

        public b(String string, long l2) {
            this.a = string;
            this.b = l2;
        }
    }

    static class a extends auh {
        private acy a = acy.a("mainimg/43", 12);
        private TextraLabel b;

        public a(acw acw2) {
            super(acw2);
            this.a();
        }

        private void a() {
            this.top().pad(20.0f);
            this.b = new TextraLabel("", aeh.a(aeh.e, 33, 2.0f));
            this.b.setAlignment(1);
            this.b.setWrap(true);
            this.add(this.b).expand().fill();
        }

        @Override
        public void draw(Batch batch, float f2) {
            super.draw(batch, f2);
        }

        public void a(String string) {
            this.b.setText("[#562705]" + string);
        }
    }
}
