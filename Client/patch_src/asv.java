import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.github.tommyettinger.textra.TextraLabel;

/**
 * KhamLinhHonRongThiengTab (asv in tlr103, cmd=1):
 *  - Unlocks 1..5 Linh Hồn sockets 1:1 with the equipment's 1..5 stars (1 sao = Lỗ 1, ..., 5 sao = Lỗ 5)!
 *  - Clearly explains permanent 100% Dragon Soul socketing (#103..#109).
 */
public class asv extends aly {
    private amg a;
    private amc b;

    public asv(acw acw2) {
        super(acw2);
        this.a();
    }

    private void a() {
        this.a = new amg(this.h);
        this.a.a.add(new a(this.h)).expand().fill();
        this.add(this.a).expand().fill().uniform();
        this.b = new amc(this.h, amc.b.k);
        this.add(this.b).expand().fill().uniform().padLeft(26.0f);
    }

    @Override
    public void a(float f2) {
        this.a.a(f2);
        this.b.a(f2);
    }

    static class a extends aly {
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
                    atq.a().a(atq.bc, (Actor) a.this.c, a.this.c.a(), amc.ATQ_MODE_C, atq.bc);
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
                this.d[idx].a("[#FFFFFF]Mở ở\n" + (idx + 1) + " sao");
                this.addActor(this.d[idx]);
                this.d[idx].addListener(new ClickListener(){
                    @Override
                    public void clicked(InputEvent inputEvent, float f2, float f3) {
                        agh soul = a.this.d[slotIdx].a();
                        if (!a.this.d[slotIdx].b() && soul != null && !soul.b()) {
                            // Linh Hồn Rồng là cố định vĩnh viễn -> chỉ mở xem thông tin
                            atq.a().a((Actor) a.this.d[slotIdx], soul, amc.ATQ_MODE_C, atq.m);
                        } else if (a.this.d[slotIdx].b()) {
                            atx.a().a("Ô Linh Hồn thứ " + (slotIdx + 1) + " mở khóa khi trang bị đạt " + (slotIdx + 1) + " sao (Linh Hồn Hóa tại Quốc Vương Namek)!", null);
                        } else {
                            atx.a().a("Ô Linh Hồn thứ " + (slotIdx + 1) + " đã mở! Hãy bấm vào viên Linh Hồn Rồng (#103..#109) bên phải để ép (được ép trùng dòng).", null);
                        }
                    }
                });
            }

            this.guideLabel = new TextraLabel(
                "[#FFF600]1 sao = 1 lỗ[#FFFFFF] · Tỉ lệ [#85FF4D]100%[#FFFFFF] · [#85FF4D]Được ép trùng loại[#FFFFFF] (Giáp LT chỉ tính Linh Hồn khi đang mặc)",
                aeh.a(aeh.g, 19));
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
            afu data = afz.ap;
            if (data == null) return;
            this.c.a(data.a);
            if (data.a == null || data.a.b()) {
                for (int idx = 0; idx < this.d.length; ++idx) {
                    this.d[idx].a(agh.a);
                    this.d[idx].c(true);
                    this.d[idx].a("[#FFFFFF]Mở ở\n" + (idx + 1) + " sao");
                }
                return;
            }

            int stars = data.a.c(); // 0..5 stars (1 star = 1 slot!)
            for (int idx = 0; idx < this.d.length; ++idx) {
                agh socketed = (data.b != null && idx < data.b.length) ? data.b[idx] : agh.a;
                if (idx < stars) {
                    this.d[idx].c(false);
                    this.d[idx].a("[#85FF4D]Lỗ Linh\nHồn " + (idx + 1));
                    this.d[idx].a(socketed);
                } else {
                    this.d[idx].a(agh.a);
                    this.d[idx].c(true);
                    this.d[idx].a("[#FFFFFF]Mở ở\n" + (idx + 1) + " sao");
                }
            }

            if (data.c) {
                data.c = false;
                this.c.a(alr.b.obtain());
            }
        }
    }
}
