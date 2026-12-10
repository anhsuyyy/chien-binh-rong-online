import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.scenes.scene2d.utils.NinePatchDrawable;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;

/**
 * Custom TextField (akg in tlr103):
 *  - Fixes off-center 5/9 vertical offset on custom centered placeholder message text -> 0.50f.
 */
public class akg extends TextField {
    public acw a;
    private int b;
    private boolean c;
    private final aeu.a d = new aeu.a();

    public akg(acw graphics, BitmapFont font, String text, Color color, int size) {
        super(text, new TextField.TextFieldStyle(
            font,
            color,
            new TextureRegionDrawable(acx.a("ui/textfield-cursor-background").d()),
            new TextureRegionDrawable(acx.a("ui/textfield-cursor-background").d()),
            new NinePatchDrawable(acy.a("mainimg/51", 17).a())
        ));
        initField(graphics, font, color, size, acy.a("mainimg/52", 17), null, null, null);
    }

    public akg(acw graphics, BitmapFont font, String text, Color color, int size, boolean customSplit) {
        super(text, new TextField.TextFieldStyle(
            font,
            color,
            new TextureRegionDrawable(acx.a("ui/textfield-cursor-background").d()),
            new TextureRegionDrawable(acx.a("ui/textfield-cursor-background").d()),
            new NinePatchDrawable((!customSplit ? acy.a("mainimg/51", 17) : acy.a("mainimg/51", 17, 60, 17, 17)).a())
        ));
        acy focus = !customSplit ? acy.a("mainimg/52", 17) : acy.a("mainimg/52", 17, 60, 17, 17);
        initField(graphics, font, color, size, focus, null, null, null);
    }

    public akg(acw graphics, BitmapFont font, String text, Color color, int size, BitmapFont msgFont, String msgText, Color msgColor) {
        super(text, new TextField.TextFieldStyle(
            font,
            color,
            new TextureRegionDrawable(acx.a("ui/textfield-cursor-background").d()),
            new TextureRegionDrawable(acx.a("ui/textfield-cursor-background").d()),
            new NinePatchDrawable(acy.a("mainimg/51", 17).a())
        ));
        initField(graphics, font, msgColor, size, acy.a("mainimg/52", 17), msgFont, msgText, msgColor);
    }

    public akg(acw graphics, BitmapFont font, String text, Color color, int size, acy bg, acy focusBg) {
        super(text, new TextField.TextFieldStyle(
            font,
            color,
            new TextureRegionDrawable(acx.a("ui/textfield-cursor-background").d()),
            new TextureRegionDrawable(acx.a("ui/textfield-cursor-background").d()),
            new NinePatchDrawable(bg.a())
        ));
        initField(graphics, font, color, size, focusBg, null, null, null);
    }

    private void initField(acw graphics, BitmapFont font, Color msgCol, int size, acy focusBg, BitmapFont msgFont, String msgText, Color overrideMsgCol) {
        TextField.TextFieldStyle style = this.getStyle();
        style.focusedBackground = new NinePatchDrawable(focusBg.a());
        style.font = aeh.a(font, (float) size, Color.WHITE);
        if (msgFont != null) {
            style.messageFont = msgFont;
            style.messageFontColor = overrideMsgCol;
        } else {
            style.messageFontColor = msgCol;
        }
        this.b = size;
        this.a = graphics;
        if (msgText != null) {
            this.setMessageText(msgText);
        }
        this.setStyle(style);
        aeu.a(this, false, this.d);
    }

    public void a(Drawable drawable) {
        this.getStyle().focusedBackground = drawable;
    }

    public void b(Drawable drawable) {
        this.getStyle().background = drawable;
    }

    @Override
    public void setTextFieldListener(TextField.TextFieldListener listener) {
        this.d.a = listener;
        super.setTextFieldListener(listener);
    }

    @Override
    public void drawMessageText(Batch batch, BitmapFont font, float x, float y, float maxWidth) {
        if (this.c) {
            this.a.a(
                font,
                this.getMessageText(),
                this.getX() + this.getWidth() / 2.0f,
                this.getY() + this.getHeight() * 0.5f,
                acv.e,
                (float) this.b,
                this.getStyle().messageFontColor
            );
        } else {
            super.drawMessageText(batch, font, x, y, maxWidth);
        }
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        this.clearSelection();
        super.draw(batch, parentAlpha);
    }

    @Override
    public void drawText(Batch batch, BitmapFont font, float x, float y) {
        aeh.a(font, (float) this.b, this.getStyle().fontColor);
        super.drawText(batch, font, x, y);
    }

    public void a(boolean customCenteredMessage) {
        this.c = customCenteredMessage;
    }
}
