import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.Touchable;

/**
 * Hides the standalone floating Pet button on HUD since [Đệ tử] is integrated directly
 * inside the Character dialog [Nhân vật | Hành trang | Kỹ năng | Đệ tử] (aod.java).
 */
public class anm extends akz {
    private acx b;

    public anm(acw graphics) {
        super(graphics);
        this.b = acx.a("mainimg/88");
        this.setSize(0.0f, 0.0f);
        this.setTouchable(Touchable.disabled);
        this.setVisible(false);
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        // Hidden: Pet tab lives inside GenericPanel (aod) next to Kỹ năng!
    }
}
