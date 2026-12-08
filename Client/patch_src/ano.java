import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;

/**
 * Patched ButtonSwitchTarget (ano in tlr103):
 * Routes HUD switch-target button clicks through NroTargetingHelper.switchTarget(screen).
 */
public class ano extends akz {
    private acx b;

    public ano(acw graphics) {
        super(graphics);
        this.b = acx.a("mainimg/93");
        this.setSize(83.0f, 83.0f);
        this.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                ajx screen = (xk.a != null) ? xk.a.a() : null;
                if (screen != null) {
                    NroTargetingHelper.switchTarget(screen);
                }
            }
        });
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        if (this.isPressed()) {
            this.a.a(akx.a.b);
        }
        this.a.b(this.b, this.getX(), this.getY(), this.getWidth(), this.getHeight(), 0.0f, acv.g);
        this.a.d();
    }
}
