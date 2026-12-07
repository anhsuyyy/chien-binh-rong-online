import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;

/**
 * Thẻ Trắng Chat Thế Giới bo góc viền đen SDF sắc nét (hiển thị 15 giây ở góc phải trên):
 *  - Bên trái: hình nhân vật idle thu nhỏ
 *  - Dòng trên: tên người gửi đỏ đậm (25.5f) + đếm ngược 15..0 xám đậm rõ (24.0f)
 *  - Dòng dưới: chữ xanh dương (24.5f) tự cuộn ngang; căn tọa độ theo bước pixel vật lý chống nhòe.
 */
public final class WorldChatCardActor extends Actor {
    private static final Color COLOR_SENDER_RED = new Color(0.86f, 0.08f, 0.08f, 1.0f);
    private static final Color COLOR_COUNTDOWN_GRAY = new Color(0.28f, 0.28f, 0.30f, 1.0f);
    private static final Color COLOR_MSG_BLUE = new Color(0.08f, 0.38f, 0.84f, 1.0f);

    private final ye canvas;
    private final GlyphLayout layout = new GlyphLayout();

    public WorldChatCardActor(final ye canvas) {
        this.canvas = canvas;
        this.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                WorldChatTopHudHelper.WorldChatEntry entry = WorldChatTopHudHelper.getActiveEntry();
                if (entry == null || canvas == null) {
                    return;
                }
                abh me = abh.aa();
                boolean isOther = entry.playerId > 0 && (me == null || entry.playerId != me.a);
                if (isOther && (x < 84.0f || y >= getHeight() * 0.48f)) {
                    SocialActionPopupHelper.openPlayerPopup(
                        WorldChatCardActor.this,
                        Math.min(x, getWidth() * 0.45f),
                        0.0f,
                        entry.playerId,
                        entry.senderName,
                        false,
                        true
                    );
                    return;
                }
                canvas.aj();
                alv panel = canvas.bf();
                if (panel instanceof ape) {
                    ((ape) panel).c(0);
                }
            }
        });
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        WorldChatTopHudHelper.WorldChatEntry entry = WorldChatTopHudHelper.getActiveEntry();
        if (entry == null || this.canvas == null || this.canvas.m == null) {
            return;
        }
        float ps = UiCrispUtil.physScale(this);
        float x = UiCrispUtil.snap(this.getX(), ps);
        float y = UiCrispUtil.snap(this.getY(), ps);
        float w = this.getWidth();
        float h = this.getHeight();
        acw g = this.canvas.m;

        g.d();
        batch.setColor(1.0f, 1.0f, 1.0f, parentAlpha);
        batch.draw(WorldChatTopHudHelper.getCardBg(), x, y, w, h);

        acx charFrame = WorldChatTopHudHelper.resolveCharIdleFrame(
            entry.charDataId, WorldChatTopHudHelper.getAnimElapsed()
        );
        if (charFrame != null && charFrame.d() != null) {
            batch.flush();
            if (this.clipBegin(x + 4.0f, y + 4.0f, 78.0f, h - 8.0f)) {
                g.b(charFrame, UiCrispUtil.snap(x + 43.0f, ps), UiCrispUtil.snap(y + 40.0f, ps), 114.0f, 114.0f, 0.0f, acv.e);
                batch.flush();
                this.clipEnd();
            }
        }

        int secInt = Math.max(0, (int) Math.ceil(WorldChatTopHudHelper.getRemainingSec()));
        String secText = String.valueOf(secInt);
        float textX = UiCrispUtil.snap(x + 86.0f, ps);
        float rightPad = 14.0f;
        float topCenterY = UiCrispUtil.snap(y + h * 0.70f, ps);

        GlyphLayout secGl = g.a(
            aeh.e, secText, UiCrispUtil.snap(x + w - rightPad, ps), topCenterY, acv.f, 24.0f, COLOR_COUNTDOWN_GRAY
        );
        float secW = secGl != null ? secGl.width : 28.0f;
        float nameAreaW = Math.max(40.0f, (x + w - rightPad - secW - 10.0f) - textX);

        aeh.a(aeh.e, 25.5f, COLOR_SENDER_RED);
        this.layout.setText(aeh.e, entry.senderName);
        float nameX = this.layout.width <= nameAreaW
            ? textX + (nameAreaW - this.layout.width) * 0.5f
            : textX;
        batch.flush();
        if (this.clipBegin(textX, y + h * 0.46f, nameAreaW, h * 0.48f)) {
            g.a(aeh.e, entry.senderName, UiCrispUtil.snap(nameX, ps), topCenterY, acv.d, 25.5f, COLOR_SENDER_RED);
            batch.flush();
            this.clipEnd();
        }

        float msgAreaW = (x + w - rightPad) - textX;
        aeh.a(aeh.e, 24.5f, COLOR_MSG_BLUE);
        this.layout.setText(aeh.e, entry.message);
        float msgW = this.layout.width;
        float drawMsgX = textX;
        if (msgW > msgAreaW) {
            float dt = Math.min(0.05f, Gdx.graphics.getDeltaTime());
            drawMsgX = textX - WorldChatTopHudHelper.advanceScroll(dt, msgW + 56.0f);
        }
        float msgCenterY = UiCrispUtil.snap(y + h * 0.28f, ps);
        float sx1 = UiCrispUtil.snap(drawMsgX, ps);
        batch.flush();
        if (this.clipBegin(textX, y + 6.0f, msgAreaW, 42.0f)) {
            g.a(aeh.e, entry.message, sx1, msgCenterY, acv.d, 24.5f, COLOR_MSG_BLUE);
            if (msgW > msgAreaW && sx1 + msgW + 56.0f < textX + msgAreaW) {
                g.a(aeh.e, entry.message, UiCrispUtil.snap(sx1 + msgW + 56.0f, ps), msgCenterY, acv.d, 24.5f, COLOR_MSG_BLUE);
            }
            batch.flush();
            this.clipEnd();
        }
        g.d();
    }
}
