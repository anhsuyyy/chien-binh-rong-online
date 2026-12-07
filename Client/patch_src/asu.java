import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.ui.Button;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.github.tommyettinger.textra.TextraLabel;

/**
 * Linh Hồn Hóa Tab (asu in tlr103, cmd=103):
 *  - COMPLETELY REMOVES the unused "[Đá bảo thạch]" slot!
 *  - Centers the single "[Trang bị]" slot cleanly above "[Linh Hồn Hóa]" button.
 *  - Max 5 stars (+1 star = +1 Linh Hồn Rồng socket per upgrade), Gold only, never breaks or drops stars!
 */
public class asu extends aly {
    private amg a;
    private amc b;

    public asu(acw acw2) {
        super(acw2);
        this.a();
    }

    private void a() {
        this.a = new amg(this.h);
        this.a.a.add(new a(this.h)).expand().fill();
        this.add(this.a).expand().fill().uniform();
        this.b = new amc(this.h, amc.b.t);
        this.add(this.b).expand().fill().uniform().padLeft(26.0f);
    }

    @Override
    public void a(float f2) {
        this.a.a(f2);
        this.b.a(f2);
    }

    static class a extends aly {
        private acy a = acy.a("mainimg/46", 20);
        private all b;
        private TextraLabel d;
        private Button f;
        private asj g;

        public a(acw acw2) {
            super(acw2);
            this.a();
        }

        private void a() {
            this.top().padTop(28.0f);
            Table slotRow = new Table();
            this.add(slotRow).expandX().height(125.0f).fill().row();

            this.b = new all(this.h);
            this.b.a("[#FFFFFF]Trang bị");
            slotRow.add(this.b).size(115.0f).center();
            this.b.addListener(new ClickListener(){
                @Override
                public void clicked(InputEvent inputEvent, float f2, float f3) {
                    atq.a().a(atq.bl, (Actor) a.this.b, a.this.b.a(), amc.ATQ_MODE_C, atq.bl);
                }
            });

            this.d = new TextraLabel("", aeh.a(aeh.g, 24));
            this.d.setAlignment(2);
            this.add(this.d).height(30.0f).expandX().fill().padTop(8.0f).row();

            this.f = new ale(this.h, aeh.g, 26, "Linh Hồn Hóa");
            this.add(this.f).size(225.0f, 72.0f).padTop(14.0f).row();
            this.f.addListener(new ClickListener(){
                @Override
                public void clicked(InputEvent inputEvent, float f2, float f3) {
                    if (a.this.f.isDisabled()) return;
                    aft data = afz.az;
                    int nextStars = (data != null && data.a != null && !data.a.b()) ? (data.a.c() + 1) : 1;
                    ato.a().a("Xác nhận Linh Hồn Hóa trang bị lên " + nextStars + " sao?", null, new ato.c(){
                        @Override
                        public void a(Object o) {
                            adz.a().bn();
                        }
                    });
                }
            });

            this.g = new asj(this.h);
            this.g.a("");
            this.add(this.g).grow().pad(12.0f);
        }

        @Override
        public void draw(Batch batch, float f2) {
            this.h.a(this.a.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
            super.draw(batch, f2);
        }

        @Override
        public void a(float f2) {
            aft data = afz.az;
            if (data == null) return;
            this.b.a(data.a);
            this.d.setText(data.c != null ? data.c : "");
            this.g.a(data.e != null ? data.e : "");

            boolean canAwaken = data.a != null && !data.a.b() && data.a.c() < 5;
            this.f.setDisabled(!canAwaken);

            if (data.f) {
                data.f = false;
                this.b.a(alr.b.obtain());
            }
        }
    }
}
