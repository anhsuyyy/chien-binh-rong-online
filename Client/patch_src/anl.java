import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;

/**
 * ButtonNameZone (anl in tlr103):
 *  - Centers "Khu vực X" vertically at getY() + getHeight() * 0.5f + 1.0f with 26pt outlined font
 *    and Zero-GC string caching.
 */
public class anl extends akz {
    private ada b;
    private BitmapFont c;
    private int lastZoneId = Integer.MIN_VALUE;
    private String cachedZoneText = "";

    public anl(acw graphics) {
        super(graphics);
        this.b = new ada("mainimg/19", "mainimg/20", "mainimg/21", false);
        this.c = aeh.g;
        this.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                aar map = (xk.a != null && xk.a.a() != null) ? xk.a.a().h() : null;
                if (map == null || map.l < 0) {
                    return;
                }
                adz.a().h();
            }
        });
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        aar map = xk.a.a().h();
        if (map == null || map.l < 0) {
            return;
        }
        if (map.l != this.lastZoneId) {
            this.lastZoneId = map.l;
            this.cachedZoneText = "Khu vực " + map.l;
        }
        if (this.isPressed()) {
            this.a.a(akx.a.b);
        }
        this.a.a(this.b, this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
        float ps = UiCrispUtil.physScale(this);
        HudTextUtil.drawFittedCentered(
            this.a,
            this.c,
            this.cachedZoneText,
            UiCrispUtil.snap(this.getX() + this.getWidth() * 0.5f, ps),
            UiCrispUtil.snap(this.getY() + this.getHeight() * 0.5f + 1.0f, ps),
            26.0f,
            24.0f,
            Math.max(40.0f, this.getWidth() - 22.0f),
            Color.WHITE
        );
        this.a.d();
    }
}
