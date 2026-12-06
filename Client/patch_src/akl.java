import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.ui.Button;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Array;
import com.github.tommyettinger.textra.TextraLabel;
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
    private boolean autoTriggeredOnce = false;

    public akl(ake mainScreen) {
        super(mainScreen.x(), ake.d.b);
        this.b = mainScreen;
        this.a();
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
                akl.this.autoTriggeredOnce = true;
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
        this.b.f();
        adz.a().bq();
        xj.a(new Runnable() {
            @Override
            public void run() {
                try {
                    while (akl.this.f.size > 0) {
                        b next = akl.this.f.removeIndex(0);
                        akl.this.downloadAndExtractSingle(next);
                    }
                    if (auy.hasCoreResources()) {
                        byte[] verBytes = aur.a(aei.o, 3, new aur.a() {
                            @Override
                            public void a(int n2) {
                                aei.j += (long) n2;
                            }
                        }, null);
                        if (verBytes != null && verBytes.length > 0) {
                            aei.a(verBytes, true);
                        }
                        Gdx.app.postRunnable(new Runnable() {
                            @Override
                            public void run() {
                                akl.this.downloading = false;
                                acx.reloadAfterUnzip();
                                aef.a().b();
                                aem.a().b(xm.a, true);
                                akl.this.b.c();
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
        } else if (!this.autoTriggeredOnce && !auy.hasCoreResources() && this.f.size > 0 && aei.i > 0L) {
            this.autoTriggeredOnce = true;
            this.startDownloadNow();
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
        String infoTxt = aur.a(aei.m, null);
        if ((infoTxt == null || infoTxt.trim().isEmpty()) && auy.isDesktop() && aek.isPromaxSelected()) {
            String localProbe = aur.a("http://127.0.0.1:7551/android-res/info.txt", null);
            if (localProbe != null && !localProbe.trim().isEmpty()) {
                aek.selectTestServer();
                xk.syncResourceUrls();
                infoTxt = localProbe;
            }
        }
        if (infoTxt == null || infoTxt.trim().isEmpty()) {
            aei.j = 0L;
            aei.i = 0L;
            setSafeLabel("Kh\u00f4ng k\u1ebft n\u1ed1i \u0111\u01b0\u1ee3c m\u00e1y ch\u1ee7 t\u1ea3i d\u1eef li\u1ec7u!\n(" + aei.m + ")\nH\u00e3y b\u1eadt Wi-Fi c\u00f9ng m\u1ea1ng v\u1edbi Server.");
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
            String packManifest = aur.a(aei.n + tag, null);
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
                aei.i = finalTotal;
                if (finalTotal > 0L) {
                    akl.this.c.a("T\u1ea3i d\u1eef li\u1ec7u (" + avc.a(finalTotal) + ")\nNh\u1ea5n X\u00e1c nh\u1eadn \u0111\u1ec3 t\u1ea3i tr\u1ecdn b\u1ed9 h\u00ecnh \u1ea3nh & \u00e2m thanh HD!");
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

    private void downloadAndExtractSingle(final b item) {
        aei.k = item.b;
        aei.l = 0L;
        final FileHandle tempHandle = auy.f("resources/temp/" + item.a);
        if (tempHandle.exists()) {
            tempHandle.delete();
        }
        aur.a(aei.n + item.a, 3, tempHandle, new aur.a() {
            @Override
            public void a(int n2) {
                aei.l += (long) n2;
                aei.j += (long) n2;
                adz.a().g("\u0110ang t\u1ea3i d\u1eef li\u1ec7u: " + avc.a(aei.j) + " / " + avc.a(aei.i));
            }
        }, null);
        if (!tempHandle.exists() || tempHandle.length() <= 0L) {
            throw new RuntimeException("Download failed for " + item.a);
        }
        if (item.a.endsWith(".zip")) {
            adz.a().g("\u0110ang gi\u1ea3i n\u00e9n d\u1eef li\u1ec7u h\u00ecnh \u1ea3nh...");
            auy.extractZipWithProgress(tempHandle, "resources", new auy.UnzipProgressListener() {
                @Override
                public void onEntry(int count, String entryName) {
                    aei.k = 3500L;
                    aei.l = Math.min(3500L, (long) count);
                    adz.a().g("\u0110ang gi\u1ea3i n\u00e9n d\u1eef li\u1ec7u (" + item.a + "): " + count + " t\u1ec7p...");
                }
            });
            tempHandle.delete();
        } else {
            FileHandle dest = auy.f("resources/" + item.a);
            tempHandle.moveTo(dest);
        }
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
