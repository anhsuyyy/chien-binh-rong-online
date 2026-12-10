import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.scenes.scene2d.ui.Button;
import com.badlogic.gdx.utils.Align;
import com.github.tommyettinger.textra.TextraLabel;

/**
 * ColorButton (alj in tlr103):
 *  - Base class for orange/purple/green NRO 3-part buttons (alg, ali, ald, ale, alf, alh).
 *  - Fixes Align.top (2) hugging the upper edge: centers labels vertically in the bright face (padBottom 4px).
 *  - Clamps font size >= 24pt (defaults <= 0 to 26pt) while keeping narrow buttons ("Mua nhiều") single-line.
 */
public class alj extends Button {
    protected acw a;
    protected acy b;
    protected ada c;
    protected ada d;
    private TextraLabel e;

    public alj(acw graphics, BitmapFont font, int size, String text, String bgImg, int ninePatch) {
        super(new Button.ButtonStyle(null, null, null));
        this.a = graphics;
        this.b = acy.a(bgImg, ninePatch);
        BitmapFont safeFont = (font != null) ? font : aeh.g;
        int safeSize = resolveButtonSize(size);
        this.e = new TextraLabel(text != null ? text : "", aeh.a(safeFont, safeSize, 1.08f));
        this.e.setWrap(true);
        this.e.setAlignment(Align.center);
        this.add(this.e).center().padLeft(4.0f).padRight(4.0f).padBottom(computeBottomComp(bgImg)).grow();
    }

    public alj(
            acw graphics,
            BitmapFont font,
            int size,
            String text,
            int padTop,
            String upLeft,
            String upMid,
            String upRight,
            String disLeft,
            String disMid,
            String disRight) {
        super(new Button.ButtonStyle(null, null, null));
        this.a = graphics;
        this.c = new ada(upLeft, upMid, upRight, false);
        this.d = new ada(disLeft, disMid, disRight, false);
        BitmapFont safeFont = (font != null) ? font : aeh.g;
        int safeSize = resolveButtonSize(size);
        this.e = new TextraLabel(text != null ? text : "", aeh.a(safeFont, safeSize, 1.08f));
        this.e.setWrap(true);
        this.e.setAlignment(Align.center);
        this.add(this.e).center().padLeft(4.0f).padRight(4.0f).padBottom(computeBottomComp(upMid)).grow();
    }

    private static float computeBottomComp(String imgName) {
        if (imgName == null) return 0.0f;
        if (imgName.endsWith("/170") || imgName.endsWith("/167")) return 8.0f;
        if (imgName.endsWith("/26") || imgName.endsWith("/38")) return 4.0f;
        return 0.0f;
    }

    private static int resolveButtonSize(int size) {
        if (size <= 0) {
            return (int) UiPalette.SIZE_BTN;
        }
        return size < 24 ? 24 : size;
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        this.a.d();
        if (this.isDisabled()) {
            if (this.d == null) {
                this.a.a(akx.a.a);
            }
        } else if (this.isPressed()) {
            this.a.a(akx.a.b);
        }
        if (this.b != null) {
            this.a.a(this.b.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
        } else {
            this.a.a(
                (this.isDisabled() && this.d != null) ? this.d : this.c,
                this.getX(),
                this.getY(),
                this.getWidth(),
                this.getHeight(),
                acv.g
            );
        }
        this.a.d();
        super.draw(batch, parentAlpha);
    }

    public Button a(String text) {
        this.e.setText(text != null ? text : "");
        return this;
    }
}
