import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;

/**
 * Hộp Chat gọn chuẩn tỷ lệ UI game (anq / ChatTextField):
 *  - Khung cam bo góc viền tối đồng bộ HUD nhân vật (640x146), tiêu đề trắng "Chat",
 *    ô nhập kem ấm bo góc (596x48) và 2 nút cam [OK] + [Đóng / Xóa] vắt mép đáy.
 *  - Xử lý gửi/đóng trên keyUp để không lọt Enter sang đánh thường.
 */
public class anq extends auh {
    private static final float POPUP_W = 832.0f;
    private static final float BOX_H = 190.0f;
    private static final float BTN_STRADDLE = 30.0f;
    private static final float TOTAL_H = BOX_H + BTN_STRADDLE;
    private static final float INPUT_W = 776.0f;
    private static final float INPUT_H = 62.0f;
    private static final float BTN_W = 176.0f;
    private static final float BTN_H = 58.0f;

    private static final Color BOX_OUTLINE = new Color(0.24f, 0.11f, 0.03f, 1.0f);
    private static final Color BOX_HILITE = new Color(1.0f, 0.74f, 0.35f, 1.0f);
    private static final Color BOX_FILL = new Color(0.95f, 0.53f, 0.13f, 1.0f);
    private static final Color BOX_SHADOW = new Color(0.86f, 0.42f, 0.08f, 1.0f);

    private static final Color INPUT_BORDER = new Color(0.36f, 0.17f, 0.05f, 1.0f);
    private static final Color INPUT_FILL = new Color(1.0f, 0.975f, 0.93f, 1.0f);
    private static final Color INPUT_FONT_COLOR = new Color(0.20f, 0.09f, 0.02f, 1.0f);
    private static final Color INPUT_HINT_COLOR = new Color(0.58f, 0.44f, 0.30f, 0.88f);

    private static TextureRegion orangeBoxTex;
    private static TextureRegionDrawable inputDrawable;

    private final c input;
    private final b okBtn;
    private final b rightBtn;

    public anq(acw graphics) {
        super(graphics);
        this.setSize(POPUP_W, TOTAL_H);

        this.input = new c(this.h);
        this.input.setSize(INPUT_W, INPUT_H);
        this.input.setPosition((POPUP_W - INPUT_W) * 0.5f, 92.0f);
        this.addActor(this.input);

        this.okBtn = new b(this.h, "OK");
        this.okBtn.setSize(BTN_W, BTN_H);
        this.okBtn.setPosition(POPUP_W * 0.5f - 14.0f - BTN_W, 0.0f);
        this.addActor(this.okBtn);

        this.rightBtn = new b(this.h, "Đóng");
        this.rightBtn.setSize(BTN_W, BTN_H);
        this.rightBtn.setPosition(POPUP_W * 0.5f + 14.0f, 0.0f);
        this.addActor(this.rightBtn);

        this.okBtn.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                sendAndClose();
            }
        });

        this.rightBtn.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                onRightCommand();
            }
        });

        this.input.addListener(new InputListener() {
            @Override
            public boolean keyDown(InputEvent event, int keycode) {
                if (keycode == Input.Keys.ESCAPE
                    || keycode == Input.Keys.ENTER
                    || keycode == Input.Keys.NUMPAD_ENTER) {
                    return true;
                }
                return false;
            }

            @Override
            public boolean keyUp(InputEvent event, int keycode) {
                if (keycode == Input.Keys.ESCAPE) {
                    closeBar();
                    return true;
                }
                if (keycode == Input.Keys.ENTER || keycode == Input.Keys.NUMPAD_ENTER) {
                    sendAndClose();
                    return true;
                }
                return false;
            }
        });
    }

    public void a() {
    }

    private static TextureRegion getOrangeBoxTex() {
        if (orangeBoxTex != null) {
            return orangeBoxTex;
        }
        orangeBoxTex = UiCrispUtil.buildSdfRoundedRegion(
            (int) POPUP_W,
            (int) BOX_H,
            22.0f,
            3.0f,
            BOX_OUTLINE,
            BOX_HILITE,
            3.0f,
            BOX_FILL,
            BOX_SHADOW,
            16
        );
        return orangeBoxTex;
    }

    private static TextureRegionDrawable getInputDrawable() {
        if (inputDrawable != null) {
            return inputDrawable;
        }
        TextureRegion reg = UiCrispUtil.buildSdfRoundedRegion(
            (int) INPUT_W,
            (int) INPUT_H,
            15.0f,
            2.5f,
            INPUT_BORDER,
            null,
            0.0f,
            INPUT_FILL,
            null,
            0
        );
        TextureRegionDrawable dr = new TextureRegionDrawable(reg);
        dr.setLeftWidth(18.0f);
        dr.setRightWidth(18.0f);
        inputDrawable = dr;
        return inputDrawable;
    }

    private void onRightCommand() {
        String txt = this.input.getText();
        if (txt == null || txt.isEmpty()) {
            closeBar();
        } else {
            this.input.setText("");
            if (this.getStage() != null) {
                this.getStage().setKeyboardFocus(this.input);
            }
        }
    }

    private void sendAndClose() {
        String text = this.input.getText();
        if (text != null && !text.trim().isEmpty()) {
            adz.a().c(text.trim());
        }
        this.input.setText("");
        closeBar();
    }

    private void closeBar() {
        if (xk.a != null && xk.a.a() != null && xk.a.a().k() != null && xk.a.a().k().bd() != null) {
            xk.a.a().k().bd().e();
        } else {
            this.setVisible(false);
        }
    }

    @Override
    public void setVisible(boolean visible) {
        if (visible) {
            this.input.setText("");
            if (this.getStage() != null) {
                this.getStage().setKeyboardFocus(this.input);
            }
            if (aeu.a()) {
                Gdx.app.postRunnable(new Runnable() {
                    @Override
                    public void run() {
                        if (anq.this.isVisible()) {
                            anq.this.input.getOnscreenKeyboard().show(true);
                        }
                    }
                });
            }
        } else {
            this.input.setText("");
            try {
                aeu.b();
                if (this.getStage() != null && this.getStage().getKeyboardFocus() == this.input) {
                    this.getStage().setKeyboardFocus(null);
                }
            } catch (Exception ignored) {
            }
        }
        super.setVisible(visible);
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        String txt = this.input.getText();
        this.rightBtn.caption = (txt == null || txt.isEmpty()) ? "Đóng" : "Xóa";

        float ps = UiCrispUtil.physScale(this);
        float dx = UiCrispUtil.snap(this.getX(), ps);
        float dy = UiCrispUtil.snap(this.getY(), ps);
        this.h.d();
        batch.setColor(1.0f, 1.0f, 1.0f, parentAlpha);
        batch.draw(getOrangeBoxTex(), dx, UiCrispUtil.snap(dy + BTN_STRADDLE, ps), POPUP_W, BOX_H);
        this.h.a(aeh.g, "Chat", UiCrispUtil.snap(dx + 32.0f, ps), UiCrispUtil.snap(dy + 186.0f, ps), acv.d, 27.0f, Color.WHITE);
        this.h.d();
        super.draw(batch, parentAlpha);
    }

    static class c extends TextField {
        private final aeu.a nativeWrapper = new aeu.a();

        public c(acw graphics) {
            super("", createStyle());
            this.setMessageText("Nhập nội dung chat...");
            this.setMaxLength(120);
            aeu.a(this, false, this.nativeWrapper);
        }

        private static TextFieldStyle createStyle() {
            TextFieldStyle st = new TextFieldStyle(
                aeh.a(aeh.h, 28.0f, Color.WHITE),
                INPUT_FONT_COLOR,
                new TextureRegionDrawable(acx.a("ui/textfield-cursor-background").d()),
                new TextureRegionDrawable(acx.a("ui/textfield-cursor-background").d()),
                getInputDrawable()
            );
            st.messageFont = st.font;
            st.messageFontColor = INPUT_HINT_COLOR;
            return st;
        }

        @Override
        public void setTextFieldListener(TextFieldListener listener) {
            this.nativeWrapper.a = listener;
            super.setTextFieldListener(listener);
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            aeh.a(aeh.h, 28.0f, Color.WHITE);
            super.draw(batch, parentAlpha);
        }
    }

    static class b extends akz {
        private final ada bg = new ada("mainimg/19", "mainimg/20", "mainimg/21", false);
        String caption;

        public b(acw graphics, String caption) {
            super(graphics);
            this.caption = caption;
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            this.a.d();
            if (this.isPressed()) {
                this.a.a(akx.a.b);
            }
            this.a.a(this.bg, this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
            this.a.a(
                aeh.g,
                this.caption,
                this.getX() + this.getWidth() * 0.5f,
                this.getY() + this.getHeight() * 0.52f,
                acv.e,
                26.0f,
                Color.WHITE
            );
            this.a.d();
        }
    }
}
