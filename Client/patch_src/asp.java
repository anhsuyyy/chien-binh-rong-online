import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.ui.Button;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.github.tommyettinger.textra.TextraLabel;

/**
 * GhepDaPhaLeTab -> Redesigned as GHÉP ĐÁ KHẢM (asp in tlr103, cmd=43):
 *  - Removes the unneeded "[Đá bảo vệ]" slot (since GDD §2B.5 stone merging is 100% guaranteed!).
 *  - Clean 2-slot layout: [Đá khảm (x3)] ---> [Đá cấp kế (x1)], 500.000 Vàng / lần, Tỉ lệ 100%.
 */
public class asp extends aly {
    private amg a;
    private amc b;

    public asp(acw acw2) {
        super(acw2);
        this.a();
    }

    private void a() {
        this.a = new amg(this.h);
        this.a.a.add(new a(this.h)).expand().fill();
        this.add(this.a).expand().fill().uniform();
        this.b = new amc(this.h, amc.b.m);
        this.add(this.b).expand().fill().uniform().padLeft(26.0f);
    }

    @Override
    public void a(float f2) {
        this.a.a(f2);
        this.b.a(f2);
    }

    static class a extends aly {
        private acy a = acy.a("mainimg/46", 12);
        private acx b = acx.a("mainimg/bgarrow");
        private all c; // Đá khảm cần ghép (3 viên)
        private all d; // Đá tạo thành (Cấp N+1)
        private TextraLabel f;
        private TextraLabel i;
        private Button j;
        private Button k;
        private acx l = acx.a("mainimg/13");
        private TextraLabel infoLabel;
        private TextraLabel m;
        private TextraLabel n;

        public a(acw acw2) {
            super(acw2);
            this.a();
        }

        private void a() {
            this.c = new all(this.h);
            this.c.e(true);
            this.c.a("[#FFFFFF]Đá khảm\n(Cấp 1–6)");
            this.c.setSize(115.0f, 115.0f);
            this.c.setPosition(83.0f, 369.0f);
            this.addActor(this.c);
            this.c.addListener(new ClickListener(){
                @Override
                public void clicked(InputEvent inputEvent, float f2, float f3) {
                    atq.a().a(atq.bg, (Actor) a.this.c, a.this.c.a(), amc.ATQ_MODE_C, atq.bg);
                }
            });

            this.d = new all(this.h);
            this.d.a("[#FFFFFF]Tạo thành\n(Cấp kế)");
            this.d.setSize(115.0f, 115.0f);
            this.d.setPosition(464.0f, 369.0f);
            this.addActor(this.d);
            this.d.addListener(new ClickListener(){
                @Override
                public void clicked(InputEvent inputEvent, float f2, float f3) {
                    atq.a().a((Actor) a.this.d, a.this.d.a(), amc.ATQ_MODE_C, new atq.a[0]);
                }
            });

            this.f = new TextraLabel("", aeh.a(aeh.g, 23));
            this.f.align = 2;
            this.f.setSize(135.0f, 26.0f);
            this.f.setPosition(73.0f, 332.0f);
            this.addActor(this.f);

            this.i = new TextraLabel("", aeh.a(aeh.g, 23));
            this.i.align = 2;
            this.i.setSize(135.0f, 26.0f);
            this.i.setPosition(454.0f, 332.0f);
            this.addActor(this.i);

            this.j = new ale(this.h, aeh.g, 23, "Ghép 2 đá (50%)");
            this.j.setSize(215.0f, 74.0f);
            this.j.setPosition(96.0f, 205.0f);
            this.addActor(this.j);
            this.j.addListener(new ClickListener(){
                @Override
                public void clicked(InputEvent inputEvent, float f2, float f3) {
                    if (a.this.j.isDisabled()) return;
                    ato.a().a("Xác nhận ghép 2 viên đá (tỉ lệ 50%, thất bại mất cả 2 viên)?", null, new ato.c(){
                        @Override
                        public void a(Object o) {
                            adz.a().ac();
                        }
                    });
                }
            });

            this.k = new ale(this.h, aeh.g, 23, "Ghép 3 đá (100%)");
            this.k.setSize(215.0f, 74.0f);
            this.k.setPosition(350.0f, 205.0f);
            this.addActor(this.k);
            this.k.addListener(new ClickListener(){
                @Override
                public void clicked(InputEvent inputEvent, float f2, float f3) {
                    if (a.this.k.isDisabled()) return;
                    ato.a().a("Xác nhận ghép 3 viên đá lên cấp kế (tỉ lệ 100%)?", null, new ato.c(){
                        @Override
                        public void a(Object o) {
                            adz.a().ad();
                        }
                    });
                }
            });

            this.infoLabel = new TextraLabel("", aeh.a(aeh.g, 21, 2.0f));
            this.infoLabel.setWrap(true);
            this.infoLabel.setAlignment(2);
            this.infoLabel.setSize(590.0f, 114.0f);
            this.infoLabel.setPosition(36.0f, 52.0f);
            this.addActor(this.infoLabel);

            this.n = new TextraLabel("", aeh.a(aeh.g, 24));
            this.n.align = 10;
            this.n.setSize(380.0f, 28.0f);
            this.n.setPosition(250.0f, 96.0f);
            this.addActor(this.n);

            this.m = new TextraLabel("", aeh.a(aeh.g, 26));
            this.m.align = 10;
            this.m.setSize(340.0f, 28.0f);
            this.m.setPosition(250.0f, 45.0f);
            this.addActor(this.m);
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
            afo data = afz.as;
            if (data == null) return;
            this.c.a(data.a);
            this.d.a(data.b);

            if (data.a == null || data.a.b()) {
                this.f.setText("");
                this.i.setText("");
                this.j.setDisabled(true);
                this.k.setDisabled(true);
                this.m.setText("");
                this.n.setText("");
                this.infoLabel.setText("[#FFF600]GHÉP ĐÁ NGŨ SẮC (CẤP 1 -> 7):[#FFFFFF]\n"
                        + "• [#FFD166]Ghép 2 đá (50%)[#FFFFFF]: Xịt mất cả 2 viên  |  [#85FF4D]Ghép 3 đá (100%)[#FFFFFF]: Lên cấp kế\n"
                        + "• Phí Vàng: [#FFF600]100k -> 250k -> 500k -> 1M -> 2.5M -> 5M[#FFFFFF].");
            } else {
                this.infoLabel.setText("");
                boolean enough2 = data.a.e >= 2;
                boolean enough3 = data.a.e >= 3;
                boolean enoughGold = afz.i >= (long) data.f;
                String col = enough3 ? "[#85FF4D]" : (enough2 ? "[#FFD166]" : "[#FF5555]");
                this.f.setText(col + "Có: " + data.a.e + " viên");
                this.i.setText("[#85FF4D]+1 Cấp kế");
                this.j.setDisabled(!(enough2 && enoughGold));
                this.k.setDisabled(!(enough3 && enoughGold));
                this.m.setText("[#FFFD16]" + HudTextUtil.formatDots(data.f) + " Vàng");
                this.n.setText("[#FFD166]50% (2 đá)[#FFFFFF] / [#85FF4D]100% (3 đá)");
            }

            if (data.h == 0) {
                data.h = -1;
                this.d.a(alr.c.obtain());
            }
            if (data.h == 1) {
                data.h = -1;
                this.d.a(alr.b.obtain());
            }
        }
    }
}
