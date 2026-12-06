import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.github.tommyettinger.textra.TextraLabel;
import java.text.DecimalFormat;

/**
 * NangCapTrangBiTab (asz in tlr103, cmd=46):
 *  - Clean GDD §2B.1 UI for Cường Hóa Trang Bị (+1 -> +7):
 *    * Shows current [+N] -> [+N+1], +8%/cấp bonus preview, formatted Gold cost, required #102 Đá cực quang xanh,
 *      and #239 Đá bảo vệ status (+5..+7).
 */
public class asz extends aly {
    private amg a;
    private amc b;
    private b c;

    public asz(acw acw2) {
        super(acw2);
        this.d();
    }

    public amc a() {
        return this.b;
    }

    private void d() {
        this.a = new amg(this.h);
        this.c = new b(this.h);
        this.a.a.add(this.c).expand().fill();
        this.add(this.a).expand().fill().uniform();
        this.b = new amc(this.h, amc.b.j);
        this.add(this.b).expand().fill().uniform().padLeft(26.0f);
    }

    public b c() {
        return this.c;
    }

    @Override
    public void a(float f2) {
        this.a.a(f2);
        this.b.a(f2);
    }

    public static class b extends aly {
        private acy a = acy.a("mainimg/46", 20);
        private all b; // Đá cực quang #102
        private all c; // Trang bị
        private all d; // Đá bảo vệ #239
        private acx e = acx.a("mainimg/13");
        private TextraLabel titleStep;
        private TextraLabel f;
        private TextraLabel g;
        private TextraLabel i;
        private a j;
        private DecimalFormat k = new DecimalFormat("#.##");

        public b(acw acw2) {
            super(acw2);
            this.c();
        }

        public a a() {
            return this.j;
        }

        private void c() {
            this.b = new all(this.h);
            this.b.e(true);
            this.b.a("[#FFFFFF]Đá cực\nquang");
            this.b.setSize(115.0f, 115.0f);
            this.b.setPosition(48.0f, 382.0f);
            this.addActor(this.b);
            this.b.addListener(new ClickListener(){
                @Override
                public void clicked(InputEvent inputEvent, float f2, float f3) {
                    atq.a().a(atq.ay, (Actor) b.this.b, b.this.b.a(), amc.ATQ_MODE_C, atq.ay);
                }
            });

            this.c = new all(this.h);
            this.c.a("[#FFFFFF]Trang bị\ncần đập");
            this.c.setSize(115.0f, 115.0f);
            this.c.setPosition(273.0f, 382.0f);
            this.addActor(this.c);
            this.c.addListener(new ClickListener(){
                @Override
                public void clicked(InputEvent inputEvent, float f2, float f3) {
                    atq.a().a(atq.ay, (Actor) b.this.c, b.this.c.a(), amc.ATQ_MODE_C, atq.ay);
                }
            });

            this.d = new all(this.h);
            this.d.a("[#FFFFFF]Đá bảo vệ\n(#239)");
            this.d.setSize(115.0f, 115.0f);
            this.d.setPosition(498.0f, 382.0f);
            this.addActor(this.d);
            this.d.addListener(new ClickListener(){
                @Override
                public void clicked(InputEvent inputEvent, float f2, float f3) {
                    atq.a().a(atq.ay, (Actor) b.this.d, b.this.d.a(), amc.ATQ_MODE_C, atq.ay);
                }
            });

            this.titleStep = new TextraLabel("", aeh.a(aeh.g, 24));
            this.titleStep.setAlignment(10);
            this.titleStep.setSize(600.0f, 28.0f);
            this.titleStep.setPosition(31.0f, 326.0f);
            this.addActor(this.titleStep);

            this.f = new TextraLabel("", aeh.a(aeh.g, 24));
            this.f.setAlignment(10);
            this.f.setSize(600.0f, 26.0f);
            this.f.setPosition(31.0f, 282.0f);
            this.addActor(this.f);

            this.g = new TextraLabel("", aeh.a(aeh.g, 24));
            this.g.setAlignment(10);
            this.g.setSize(600.0f, 26.0f);
            this.g.setPosition(31.0f, 238.0f);
            this.addActor(this.g);

            this.i = new TextraLabel("", aeh.a(aeh.g, 22, 2.0f));
            this.i.setWrap(true);
            this.i.setAlignment(10);
            this.i.setSize(600.0f, 92.0f);
            this.i.setPosition(31.0f, 132.0f);
            this.addActor(this.i);

            this.j = new a(this.h);
            this.j.setSize(210.0f, 74.0f);
            this.j.setPosition(226.0f, 32.0f);
            this.addActor(this.j);
            this.j.addListener(new ClickListener(){
                @Override
                public void clicked(InputEvent inputEvent, float f2, float f3) {
                    if (b.this.j.isDisabled()) {
                        return;
                    }
                    afy data = afz.ao;
                    int curLv = (data != null && data.a != null && !data.a.b()) ? data.a.upgradeLevel() : 0;
                    int nextLv = curLv + 1;
                    String warn = "";
                    if (curLv >= 4 && (data == null || data.c == null || data.c.b())) {
                        int dropLv = curLv >= 7 ? 7 : 4;
                        warn = "\n[#FF6B6B](Chưa đặt Đá bảo vệ #239: thất bại sẽ về +" + dropLv + " và giảm 10% chỉ số gốc!)[#FFFFFF]";
                    }
                    ato.a().a("Xác nhận cường hóa trang bị lên cấp +" + nextLv + "?" + warn, null, new ato.c(){
                        @Override
                        public void a(Object o) {
                            adz.a().ai();
                        }
                    });
                }
            });
            this.j.setDisabled(true);
        }

        private boolean showGoldCoin() {
            afy data = afz.ao;
            return data != null && data.a != null && !data.a.b() && data.a.upgradeLevel() < 10;
        }

        @Override
        public void draw(Batch batch, float f2) {
            this.h.a(this.a.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
            if (showGoldCoin()) {
                this.h.b(this.e, this.getX() + 230.5f, this.getY() + 269.0f, (float) this.e.b() * 0.7f, (float) this.e.c() * 0.7f, 0.0f, acv.g);
            }
            super.draw(batch, f2);
        }

        @Override
        public void a(float f2) {
            afy data = afz.ao;
            if (data == null) return;
            this.b.a(data.b);
            this.c.a(data.a);
            this.d.a(data.c);
            this.j.setDisabled(true);

            if (data.a == null || data.a.b()) {
                this.titleStep.setText("[#FFF600]CƯỜNG HÓA TRANG BỊ (+1 -> +10):");
                this.f.setText("[#FFFFFF]• Mỗi cấp cộng [#85FF4D]+10% chỉ số cấp trước[#FFFFFF] (2 cấp đổi 1 màu viền).");
                this.g.setText("[#FFFFFF]• Nguyên liệu: [#FFF600]Đá cực quang xanh (#102)[#FFFFFF] + [#FFF600]Vàng[#FFFFFF].");
                this.i.setText("[#B8FFE0]• Từ cấp +4 thất bại về +4 (-10% gốc); từ cấp +7 thất bại về +7 (-10% gốc) nếu không đặt #239.");
            } else {
                int curLv = data.a.upgradeLevel();
                if (curLv >= 10) {
                    this.titleStep.setText("[#85FF4D]Trang bị đã đạt cấp tối đa +10!");
                    this.f.setText("[#FFFFFF]Chi phí cường hóa: [#85FF4D]Đã đạt tối đa");
                    this.g.setText("[#FFFFFF]Cấp độ hiện tại: [#FFF600]+10 (Tối đa)");
                    this.i.setText("");
                } else {
                    int nextLv = curLv + 1;
                    this.titleStep.setText("[#FFFFFF]Cấp cường hóa: [#FFF600]+" + curLv + "[#FFFFFF]  ->  [#85FF4D]+" + nextLv + "[#FFFFFF] (+10% chỉ số cấp trước)");
                    this.f.setText("[#FFFFFF]Chi phí nâng cấp:        [#FFF600]" + HudTextUtil.formatDots(data.d) + " Vàng");

                    boolean hasEnoughStones = data.b != null && !data.b.b() && data.e > 0.0f;
                    boolean hasEnoughGold = afz.i >= (long) data.d;
                    if (hasEnoughStones) {
                        this.g.setText("[#FFFFFF]Tỉ lệ thành công: [#85FF4D]" + this.k.format(data.f) + "%");
                    } else {
                        this.g.setText("[#FFFFFF]Tỉ lệ thành công: [#FF6B6B]Thiếu Đá cực quang xanh (#102) — " + this.k.format(data.f) + "%");
                    }

                    String extraLine = "";
                    if (curLv >= 4) {
                        int dropLv = curLv >= 7 ? 7 : 4;
                        if (data.c != null && !data.c.b()) {
                            extraLine = "\n[#85FF4D]Đang dùng Đá bảo vệ (#239) (bấm ô #239 nếu muốn tháo).";
                        } else {
                            extraLine = "\n[#FF6B6B]Chưa đặt #239: thất bại về +" + dropLv + " và giảm 10% chỉ số gốc.";
                        }
                    }
                    this.i.setText("[#FFFFFF]Yêu cầu: [#FFF600]" + data.g + "[#FFFFFF] viên [#85FF4D]Đá cực quang xanh (#102)[#FFFFFF]" + extraLine);

                    if (hasEnoughStones && hasEnoughGold) {
                        this.j.setDisabled(false);
                    }
                }
            }

            if (data.h == 0) {
                data.h = -1;
                this.c.a(alr.c.obtain());
            }
            if (data.h == 1) {
                data.h = -1;
                this.c.a(alr.b.obtain());
            }
        }
    }

    static class a extends akz {
        private ada b = new ada("mainimg/25", "mainimg/26", "mainimg/27", false);
        private ada c = new ada("mainimg/34", "mainimg/35", "mainimg/36", false);

        public a(acw acw2) {
            super(acw2);
        }

        @Override
        public void draw(Batch batch, float f2) {
            if (this.isDisabled()) {
                this.a.a(this.c, this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
            } else {
                if (this.isPressed()) {
                    this.a.a(akx.a.b);
                }
                this.a.a(this.b, this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
                this.a.d();
            }
            this.a.a(aeh.g, "Cường hóa", this.getX() + this.getWidth() / 2.0f, this.getY() + this.getHeight() * 5.0f / 9.0f, acv.e, 26.0f, Color.WHITE);
        }
    }
}
