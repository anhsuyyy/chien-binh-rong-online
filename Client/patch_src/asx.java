import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.github.tommyettinger.textra.TextraLabel;

/**
 * KhamPhaLeTab -> Redesigned as KHẢM & THÁO 5 LOẠI ĐÁ NGŨ SẮC (asx in tlr103, cmd=11):
 *  - All 5 stone slots are ALWAYS unlocked as soon as an equipment piece is placed in the center
 *    (NO star requirement & NO fake 10-star override!).
 *  - Max 1 stone per color (Đỏ HP, Xanh dương KI, Vàng SD, Cam STCM, Xanh lá CM).
 *  - Clicking an already-socketed stone lets the player remove it to bag using #448 Bùa gỡ đá khảm!
 */
public class asx extends aly {
    private amg a;
    private amc b;

    public asx(acw acw2) {
        super(acw2);
        this.a();
    }

    private void a() {
        this.a = new amg(this.h);
        this.a.a.add(new a(this.h)).expand().fill();
        this.add(this.a).expand().fill().uniform();
        this.b = new amc(this.h, amc.b.p);
        this.add(this.b).expand().fill().uniform().padLeft(26.0f);
    }

    @Override
    public void a(float f2) {
        this.a.a(f2);
        this.b.a(f2);
    }

    public static class a extends aly {
        private acy a = acy.a("mainimg/46", 20);
        private acx b = acx.a("mainimg/bgstar");
        private all c;
        private all[] d;
        private TextraLabel guideLabel;

        public a(acw acw2) {
            super(acw2);
            this.a();
        }

        private void a() {
            this.c = new all(this.h);
            this.c.setSize(115.0f, 115.0f);
            this.c.setPosition(274.0f, 224.0f);
            this.c.a("[#FFFFFF]Trang bị");
            this.addActor(this.c);
            this.c.addListener(new ClickListener(){
                @Override
                public void clicked(InputEvent inputEvent, float f2, float f3) {
                    atq.a().a(atq.at, (Actor) a.this.c, a.this.c.a(), amc.ATQ_MODE_C, atq.at);
                }
            });

            float[][] coords = new float[][]{
                {273.0f, 418.0f},
                {477.0f, 280.0f},
                {407.0f, 66.0f},
                {140.0f, 66.0f},
                {70.0f, 280.0f}
            };
            this.d = new all[5];
            for (int idx = 0; idx < this.d.length; ++idx) {
                final int slotIdx = idx;
                this.d[idx] = new all(this.h);
                this.d[idx].setSize(115.0f, 115.0f);
                this.d[idx].setPosition(coords[idx][0], coords[idx][1]);
                this.d[idx].b("mainimg/slotitem_disabled", 12);
                this.d[idx].c(true);
                this.d[idx].a("[#FFFFFF]Ô Đá " + (idx + 1));
                this.addActor(this.d[idx]);
                this.d[idx].addListener(new ClickListener(){
                    @Override
                    public void clicked(InputEvent inputEvent, float f2, float f3) {
                        agh stone = a.this.d[slotIdx].a();
                        if (!a.this.d[slotIdx].b() && stone != null && !stone.b()) {
                            atq.a removeStoneAct = new atq.a(amc.ATQ_BTN_ORANGE, "Tháo đá"){
                                @Override
                                public void a(agh chosen) {
                                    ato.a().a("Xác nhận dùng 1 Bùa gỡ đá khảm (#448) để tháo viên đá này về hành trang?", null, new ato.c(){
                                        @Override
                                        public void a(Object o) {
                                            adz.a().bs(slotIdx);
                                        }
                                    });
                                }
                            };
                            atq.a().a(removeStoneAct, (Actor) a.this.d[slotIdx], stone, amc.ATQ_MODE_C, removeStoneAct);
                        } else if (a.this.c.a() == null || a.this.c.a().b()) {
                            atx.a().a("Hãy chọn 1 trong 4 món chính (Áo, Quần, Găng, Giày) bên phải đặt vào giữa trước!", null);
                        } else {
                            atx.a().a("Ô Đá " + (slotIdx + 1) + " mở sẵn miễn phí! Hãy bấm vào viên Đá khảm bên phải để khảm (tối đa 1 viên mỗi màu).", null);
                        }
                    }
                });
            }

            this.guideLabel = new TextraLabel(
                "[#85FF4D]5 ô mở sẵn không cần đục lỗ[#FFFFFF] · Tối đa [#FFF600]1 viên/màu[#FFFFFF] · Bấm vào đá đã khảm để [#FFF600]Tháo (#448)",
                aeh.a(aeh.g, 20));
            this.guideLabel.setAlignment(2);
            this.guideLabel.setSize(620.0f, 28.0f);
            this.guideLabel.setPosition(21.0f, 14.0f);
            this.addActor(this.guideLabel);
        }

        @Override
        public void draw(Batch batch, float f2) {
            this.h.a(this.a.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
            this.h.b(this.b, this.getX() + this.getWidth() / 2.0f, this.getY() + this.getHeight() / 2.0f + 12.0f, 0.0f, acv.e);
            super.draw(batch, f2);
        }

        @Override
        public void a(float f2) {
            afw data = afz.aq;
            if (data == null) return;
            this.c.a(data.a);
            if (data.a == null || data.a.b()) {
                for (int idx = 0; idx < this.d.length; ++idx) {
                    this.d[idx].a(agh.a);
                    this.d[idx].c(true);
                    this.d[idx].a("[#FFFFFF]Ô Đá " + (idx + 1));
                }
                return;
            }

            for (int idx = 0; idx < this.d.length; ++idx) {
                agh socketed = (data.b != null && idx < data.b.length) ? data.b[idx] : agh.a;
                this.d[idx].c(false);
                this.d[idx].a("[#85FF4D]Ô Đá " + (idx + 1) + "\n(Trống)");
                this.d[idx].a(socketed);
            }

            if (data.c) {
                data.c = false;
                this.c.a(alr.b.obtain());
            }
        }
    }
}
