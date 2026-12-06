import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.math.MathUtils;

public class akv extends aki {
    private ake b;
    private byte c;
    private float d = 0.0f;
    private float e = 2.0f;
    private float f;

    public akv(ake mainScreen) {
        super(mainScreen.x(), ake.d.h);
        this.b = mainScreen;
    }

    @Override
    public void b(float f2) {
        this.f += f2;
        float progress = MathUtils.clamp(this.f / this.e, 0.0f, 1.0f);
        switch (this.c) {
            case 0:
                this.d = Interpolation.fastSlow.apply(0.0f, 1.0f, progress);
                break;
            case 1:
                break;
            case 2:
                this.d = Interpolation.fastSlow.apply(1.0f, 0.0f, progress);
                break;
            default:
                break;
        }
        if (progress == 1.0f) {
            this.f = 0.0f;
            switch (this.c) {
                case 0:
                    this.e = 0.25f;
                    break;
                case 1:
                    this.e = 0.5f;
                    break;
                case 2:
                    this.e = 0.25f;
                    if (!auy.isDesktop() && !auy.hasCoreResources()) {
                        xk.syncResourceUrls();
                        this.b.d();
                    } else {
                        this.b.c();
                        aem.a().b(xm.a, true);
                    }
                    break;
                default:
                    break;
            }
            this.c = (byte) (this.c + 1);
        }
    }

    @Override
    public void draw(Batch batch, float f2) {
        this.h.a(acx.a("splash_dark_filter"));
        this.h.a(1.0f, 1.0f, 1.0f, this.d);
        this.h.a(acx.a("mainimg/165"));
        this.h.d();
    }
}
