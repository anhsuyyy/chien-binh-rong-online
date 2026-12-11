import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.ui.Table;

/**
 * Widget thẻ kem sáng HD (mainimg/52) và khung Avatar nhân vật / Icon Bang hội (68x68, 0-GC) cho tab Chat Bang.
 */
public final class ClanChatCardWidgets {
    private static acy cardBgPatch;
    private static acy avatarBgPatch;
    private static acx clanSysIcon;

    private ClanChatCardWidgets() {}

    static acy getCardBg() {
        if (cardBgPatch == null) cardBgPatch = acy.a("mainimg/52", 14);
        return cardBgPatch;
    }

    static acy getAvatarBg() {
        if (avatarBgPatch == null) avatarBgPatch = acy.a("mainimg/46", 10);
        return avatarBgPatch;
    }

    static acx getClanSysIcon() {
        if (clanSysIcon == null) clanSysIcon = acx.a("mainimg/81");
        return clanSysIcon;
    }

    public static final class ChatCardTable extends Table {
        private final acw gfx;
        private final Color tint;

        public ChatCardTable(acw gfx, Color tint) {
            this.gfx = gfx;
            this.tint = tint;
            this.top().left().pad(10.0f, 12.0f, 10.0f, 14.0f);
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float ps = UiCrispUtil.physScale(this);
            this.gfx.d();
            this.gfx.a(this.tint.r, this.tint.g, this.tint.b, this.tint.a * parentAlpha);
            this.gfx.a(
                getCardBg().a(),
                UiCrispUtil.snap(this.getX(), ps),
                UiCrispUtil.snap(this.getY(), ps),
                this.getWidth(),
                this.getHeight(),
                acv.g
            );
            this.gfx.d();
            super.draw(batch, parentAlpha);
        }
    }

    public static final class AvatarActor extends Actor {
        private final acw gfx;
        private final int charDataId;
        private final boolean isSystem;

        public AvatarActor(acw gfx, int charDataId, boolean isSystem) {
            this.gfx = gfx;
            this.charDataId = charDataId;
            this.isSystem = isSystem;
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float ps = UiCrispUtil.physScale(this);
            float x = UiCrispUtil.snap(this.getX(), ps);
            float y = UiCrispUtil.snap(this.getY(), ps);
            float w = this.getWidth();
            float h = this.getHeight();

            this.gfx.d();
            batch.setColor(1.0f, 1.0f, 1.0f, parentAlpha);
            this.gfx.a(getAvatarBg().a(), x, y, w, h, acv.g);

            if (this.isSystem) {
                acx icon = getClanSysIcon();
                if (icon != null && icon.d() != null) {
                    this.gfx.b(icon, UiCrispUtil.snap(x + w * 0.5f, ps), UiCrispUtil.snap(y + h * 0.5f, ps), 46.0f, 46.0f, 0.0f, acv.e);
                }
                this.gfx.d();
                return;
            }

            acx frame = WorldChatTopHudHelper.resolveCharIdleFrame(this.charDataId, 0.0f);
            if (frame != null && frame.d() != null) {
                batch.flush();
                if (this.clipBegin(x + 4.0f, y + 4.0f, w - 8.0f, h - 8.0f)) {
                    this.gfx.b(
                        frame,
                        UiCrispUtil.snap(x + w * 0.5f, ps),
                        UiCrispUtil.snap(y + h * 0.40f, ps),
                        94.0f,
                        94.0f,
                        0.0f,
                        acv.e
                    );
                    batch.flush();
                    this.clipEnd();
                }
            }
            this.gfx.d();
        }
    }
}
