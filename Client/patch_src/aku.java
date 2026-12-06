import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.ui.Button;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Pool;
import com.github.tommyettinger.textra.TextraLabel;

public class aku extends aki {
    private ake b;
    private a c;

    public aku(ake mainScreen) {
        super(mainScreen.x(), ake.d.f);
        this.b = mainScreen;
        this.a();
    }

    private void a() {
        this.c = new a(this.b);
        this.add(this.c).size(891.0f, 611.0f).fill().padTop(200.0f);
    }

    @Override
    public void a(float f2) {
        this.c.a(f2);
    }

    static class a extends aly {
        private Pool<akd> a = new Pool<akd>() {
            @Override
            protected akd newObject() {
                final akd btn = new akd(a.this.h, "");
                btn.addListener(new ClickListener() {
                    @Override
                    public void clicked(InputEvent inputEvent, float f2, float f3) {
                        adx srv = (adx) btn.a();
                        a.this.handleServerButtonClick(srv);
                    }
                });
                return btn;
            }
        };
        private ake b;
        private akc c;
        private TextraLabel e;
        private Table f;
        private akh customInput;

        public a(ake mainScreen) {
            super(mainScreen.x());
            this.b = mainScreen;
            this.a();
        }

        private void triggerImmediateReconnect() {
            aux.a = 0;
            if (adz.a().c()) {
                adz.a().bq();
            } else {
                adz.a().b(50);
            }
        }

        private void navigateAfterServerSelect() {
            if (!auy.hasCoreResources()) {
                this.b.d();
            } else {
                this.b.c();
            }
        }

        private void handleServerButtonClick(adx srv) {
            if (srv != null && aek.SERVER_NAME_TEST.equals(srv.a)) {
                aek.selectTestServer();
            } else {
                String typed = this.customInput != null ? this.customInput.getText() : "";
                String target;
                if (typed == null || aek.isAutoManagedEndpoint(typed)) {
                    target = aek.fetchLatestHubEndpointBlocking();
                } else {
                    target = typed.trim();
                }
                aek.selectPromaxServer(target);
            }
            xk.syncResourceUrls();
            triggerImmediateReconnect();
            navigateAfterServerSelect();
        }

        private void applyPromaxInputAndConnect() {
            String typed = this.customInput != null ? this.customInput.getText() : "";
            String target = (typed != null && !typed.trim().isEmpty() && !aek.isAutoManagedEndpoint(typed))
                ? typed.trim()
                : aek.fetchLatestHubEndpointBlocking();
            aek.selectPromaxServer(target);
            xk.syncResourceUrls();
            triggerImmediateReconnect();
            navigateAfterServerSelect();
        }

        private void a() {
            auh tbl = new auh(this.h) {
                private acx b = acx.a("mainimg/149");
                private acx c = acx.a("mainimg/150");

                @Override
                public void draw(Batch batch, float f2) {
                    this.h.b(this.b, this.getX(), this.getY(), this.getWidth(), this.getHeight(), 0.0f, acv.g);
                    this.h.b(this.c, this.getX() + this.getWidth() / 2.0f, this.getY() + 480.0f, 0.0f, acv.h);
                    super.draw(batch, f2);
                }
            };
            tbl.top();
            this.add(tbl).grow();

            this.e = new TextraLabel("[#562705]Ch\u1ecdn m\u00e1y ch\u1ee7", aeh.a(aeh.e, 46));
            this.e.setAlignment(2);
            tbl.add(this.e).expandX().height(72.0f).fill().pad(8.0f, 20.0f, 42.0f, 20.0f).row();

            this.f = new Table();
            ScrollPane scrollPane = avb.c(this.f, false);
            this.f.top();
            tbl.add(scrollPane).expandX().height(135.0f).fill().pad(6.0f, 35.0f, 16.0f, 35.0f).row();

            Table editorBox = new Table();
            editorBox.top();
            TextraLabel hintLbl = new TextraLabel("[#562705]SV Promax tự động nhận link mới từ Trang chủ (hoặc dán IP riêng):", aeh.a(aeh.e, 24));
            hintLbl.setAlignment(1);
            editorBox.add(hintLbl).expandX().fillX().padBottom(10.0f).colspan(4).row();

            this.customInput = new akh(this.h, "", false, "mainimg/164", "mainimg/148");
            this.customInput.setMessageText("Để trống = Tự động lấy Server mới nhất từ Trang chủ");
            this.customInput.addListener(new InputListener() {
                @Override
                public boolean keyUp(InputEvent inputEvent, int keycode) {
                    if (keycode == 66) {
                        a.this.applyPromaxInputAndConnect();
                    }
                    return false;
                }
            });
            editorBox.add(this.customInput).width(760.0f).height(68.0f).colspan(4).padBottom(14.0f).row();

            Button webBtn = new alh(this.h, aeh.g, 22, "Trang chủ ĐK");
            Button autoBtn = new alh(this.h, aeh.g, 22, "Tự động");
            Button pasteBtn = new alh(this.h, aeh.g, 22, "Dán link");
            Button saveBtn = new ale(this.h, aeh.g, 23, "Kết nối ngay");

            webBtn.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent inputEvent, float f2, float f3) {
                    if (Gdx.net != null) {
                        Gdx.net.openURI(aek.PORTAL_HOME_URL);
                    }
                }
            });
            autoBtn.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent inputEvent, float f2, float f3) {
                    String latest = aek.fetchLatestHubEndpointBlocking();
                    a.this.customInput.setText(latest);
                    aek.selectPromaxServer(latest);
                    xk.syncResourceUrls();
                    triggerImmediateReconnect();
                    a.this.navigateAfterServerSelect();
                }
            });
            pasteBtn.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent inputEvent, float f2, float f3) {
                    if (Gdx.app != null && Gdx.app.getClipboard() != null) {
                        String clip = Gdx.app.getClipboard().getContents();
                        if (clip != null && !clip.trim().isEmpty()) {
                            String cleaned = clip.trim().replace("\n", "").replace("\r", "");
                            a.this.customInput.setText(cleaned);
                        }
                    }
                }
            });
            saveBtn.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent inputEvent, float f2, float f3) {
                    a.this.applyPromaxInputAndConnect();
                }
            });

            editorBox.add(webBtn).size(190.0f, 64.0f).padRight(10.0f);
            editorBox.add(autoBtn).size(155.0f, 64.0f).padRight(10.0f);
            editorBox.add(pasteBtn).size(155.0f, 64.0f).padRight(10.0f);
            editorBox.add(saveBtn).size(230.0f, 64.0f);

            tbl.add(editorBox).expandX().fillX().pad(6.0f, 45.0f, 24.0f, 45.0f).row();

            this.c = new akc(this.h, "");
            this.c.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent inputEvent, float f2, float f3) {
                    adx srv = (adx) a.this.c.a();
                    a.this.handleServerButtonClick(srv);
                }
            });
        }

        @Override
        public void draw(Batch batch, float f2) {
            super.draw(batch, f2);
        }

        @Override
        public void a(float f2) {
            for (Actor actor : this.f.getChildren()) {
                if (actor instanceof akd) {
                    this.a.free((akd) actor);
                }
            }
            this.f.clear();

            String testEp = aek.getTestEndpoint();
            int colon = testEp.lastIndexOf(':');
            String testHost = colon > 0 ? testEp.substring(0, colon) : testEp;
            adx srvTest = new adx(aek.SERVER_NAME_TEST, testHost, 7550);
            adx srvPromax = new adx(aek.SERVER_NAME_PROMAX, aek.getPromaxEndpoint(), 443);

            if (this.customInput != null) {
                this.customInput.setText(aek.getPromaxEndpoint());
            }

            boolean promaxActive = aek.isPromaxSelected();
            if (!promaxActive) {
                this.f.add(this.c.a(srvTest.a).a(srvTest)).size(350.0f, 88.0f).pad(8.0f);
                this.f.add(this.a.obtain().a(srvPromax.a).a(srvPromax)).size(350.0f, 88.0f).pad(8.0f);
            } else {
                this.f.add(this.a.obtain().a(srvTest.a).a(srvTest)).size(350.0f, 88.0f).pad(8.0f);
                this.f.add(this.c.a(srvPromax.a).a(srvPromax)).size(350.0f, 88.0f).pad(8.0f);
            }
        }
    }
}
