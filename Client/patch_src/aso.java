import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.ui.Button;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.github.tommyettinger.textra.TextraLabel;

/**
 * GhepDaCucQuangTab (aso in tlr103, cmd=68):
 *  - Clean GDD §2B.5 UI: 10 x #101 Mảnh đá cực quang xanh + 200.000 Vàng -> 1 x #102 Đá cực quang xanh (100%).
 *  - Removes the redundant Gem payment checkbox so only the clean Gold cost is shown!
 */
public class aso extends aly {
    private amg a;
    private amc b;
    private b c;

    public aso(acw acw2) {
        super(acw2);
        this.d();
    }

    private void d() {
        this.a = new amg(this.h);
        this.c = new b(this.h);
        this.a.a.add(this.c).expand().fill();
        this.add(this.a).expand().fill().uniform();
        this.b = new amc(this.h, amc.b.i);
        this.add(this.b).expand().fill().uniform().padLeft(26.0f);
    }

    public b a() {
        return this.c;
    }

    @Override
    public void a(float f2) {
        this.a.a(f2);
        this.b.a(f2);
    }

    public amc c() {
        return this.b;
    }

    public static class b extends aly {
        private acy a = acy.a("mainimg/46", 12);
        private acx b = acx.a("mainimg/bgarrow");
        private all c;
        private all d;
        private TextraLabel e;
        private TextraLabel f;
        private Button g;
        private Button i;
        private acx l = acx.a("mainimg/13");
        private TextraLabel infoLabel;
        private TextraLabel rateLabel;
        private TextraLabel n;

        public b(acw acw2) {
            super(acw2);
            this.c();
        }

        public Button a() {
            return this.g;
        }

        private void c() {
            this.c = new all(this.h);
            this.c.e(true);
            this.c.a("[#FFFFFF]Mảnh đá\n(#101)");
            this.c.setSize(115.0f, 115.0f);
            this.c.setPosition(83.0f, 369.0f);
            this.addActor(this.c);
            this.c.addListener(new ClickListener(){
                @Override
                public void clicked(InputEvent inputEvent, float f2, float f3) {
                    atq.a().a(atq.ao, (Actor) b.this.c, b.this.c.a(), amc.ATQ_MODE_C, atq.ao);
                }
            });

            this.d = new all(this.h);
            this.d.a("[#FFFFFF]Đá cực\nquang (#102)");
            this.d.setSize(115.0f, 115.0f);
            this.d.setPosition(464.0f, 369.0f);
            this.addActor(this.d);
            this.d.addListener(new ClickListener(){
                @Override
                public void clicked(InputEvent inputEvent, float f2, float f3) {
                    atq.a().a((Actor) b.this.d, b.this.d.a(), amc.ATQ_MODE_C, new atq.a[0]);
                }
            });

            this.e = new TextraLabel("", aeh.a(aeh.g, 23));
            this.e.align = 2;
            this.e.setSize(135.0f, 26.0f);
            this.e.setPosition(73.0f, 332.0f);
            this.addActor(this.e);

            this.f = new TextraLabel("", aeh.a(aeh.g, 23));
            this.f.align = 2;
            this.f.setSize(135.0f, 26.0f);
            this.f.setPosition(454.0f, 332.0f);
            this.addActor(this.f);

            this.g = new ale(this.h, aeh.g, 26, "Ghép 1 viên");
            this.g.setSize(195.0f, 74.0f);
            this.g.setPosition(112.0f, 205.0f);
            this.addActor(this.g);
            this.g.addListener(new ClickListener(){
                @Override
                public void clicked(InputEvent inputEvent, float f2, float f3) {
                    if (b.this.g.isDisabled()) return;
                    ato.a().a("Xác nhận ghép 10 Mảnh đá (#101) thành 1 Đá cực quang xanh (#102)?", null, new ato.c(){
                        @Override
                        public void a(Object o) {
                            adz.a().ay(0);
                        }
                    });
                }
            });

            this.i = new ale(this.h, aeh.g, 26, "Ghép toàn bộ");
            this.i.setSize(195.0f, 74.0f);
            this.i.setPosition(354.0f, 205.0f);
            this.addActor(this.i);
            this.i.addListener(new ClickListener(){
                @Override
                public void clicked(InputEvent inputEvent, float f2, float f3) {
                    if (b.this.i.isDisabled()) return;
                    ato.a().a("Xác nhận ghép toàn bộ Mảnh đá (#101) đang có thành Đá cực quang xanh (#102)?", null, new ato.c(){
                        @Override
                        public void a(Object o) {
                            adz.a().az(0);
                        }
                    });
                }
            });

            this.infoLabel = new TextraLabel("", aeh.a(aeh.g, 22, 2.0f));
            this.infoLabel.setWrap(true);
            this.infoLabel.setAlignment(2);
            this.infoLabel.setSize(590.0f, 110.0f);
            this.infoLabel.setPosition(36.0f, 52.0f);
            this.addActor(this.infoLabel);

            this.rateLabel = new TextraLabel("", aeh.a(aeh.g, 26));
            this.rateLabel.align = 10;
            this.rateLabel.setSize(280.0f, 28.0f);
            this.rateLabel.setPosition(250.0f, 96.0f);
            this.addActor(this.rateLabel);

            this.n = new TextraLabel("", aeh.a(aeh.g, 26));
            this.n.align = 10;
            this.n.setSize(320.0f, 28.0f);
            this.n.setPosition(250.0f, 45.0f);
            this.addActor(this.n);
        }

        private boolean hasSelection() {
            return this.c.a() != null && !this.c.a().b() && this.d.a() != null && !this.d.a().b();
        }

        @Override
        public void draw(Batch batch, float f2) {
            this.h.a(this.a.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
            this.h.b(this.b, this.getX() + 266.0f, this.getY() + 409.07f, 0.0f, acv.g);
            if (hasSelection()) {
                this.h.a(aeh.g, "Tỉ lệ thành công:", this.getX() + 39.0f, this.getY() + 89.0f, acv.g, 26.0f, Color.WHITE);
                this.h.a(aeh.g, "Chi phí ghép:", this.getX() + 39.0f, this.getY() + 39.0f, acv.g, 26.0f, Color.WHITE);
                this.h.b(this.l, this.getX() + 210.0f, this.getY() + 30.5f, (float) this.l.b() * 0.7f, (float) this.l.c() * 0.7f, 0.0f, acv.g);
            }
            super.draw(batch, f2);
        }

        @Override
        public void a(float f2) {
            afn data = afz.an;
            if (data == null) return;
            this.c.a(data.a);
            this.d.a(data.b);

            if (data.a == null || data.a.b()) {
                this.e.setText("");
                this.f.setText("");
                this.g.setDisabled(true);
                this.i.setDisabled(true);
                this.n.setText("");
                this.rateLabel.setText("");
                this.infoLabel.setText("[#FFF600]CÔNG THỨC GHÉP ĐÁ CỰC QUANG:[#FFFFFF]\n"
                        + "10 x Mảnh đá cực quang xanh (#101) + [#FFF600]200.000 Vàng[#FFFFFF]\n"
                        + "-> 1 x Đá cực quang xanh (#102) dùng để Cường hóa trang bị (+1 -> +10).");
            } else {
                this.infoLabel.setText("");
                boolean enoughQty = data.a.e >= data.c;
                boolean enoughGold = afz.i >= (long) data.e;
                String col = enoughQty ? "[#85FF4D]" : "[#FF5555]";
                this.e.setText(col + data.a.e + "/" + data.c);
                this.f.setText("[#85FF4D]+" + data.d);
                this.g.setDisabled(!(enoughQty && enoughGold));
                this.i.setDisabled(!(enoughQty && enoughGold));
                this.n.setText("[#FFFD16]" + HudTextUtil.formatDots(data.e) + " Vàng");
                this.rateLabel.setText("[#85FF4D]100%");
            }

            if (data.g == 0) {
                data.g = -1;
                this.d.a(alr.c.obtain());
            }
            if (data.g == 1) {
                data.g = -1;
                this.d.a(alr.b.obtain());
            }
        }
    }
}
