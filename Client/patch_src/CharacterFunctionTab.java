import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Align;

/**
 * Tab [Chức năng] bên trong Cửa sổ Nhân vật (aod):
 *  - Hiển thị 7 thẻ kem sáng dùng NinePatch HD mainimg/52 đồng bộ chất liệu với bảng Thông tin nhân vật.
 *  - Cỡ chữ sắc nét chuẩn 1280x720 & 1920x1080: tiêu đề 28.5f, mô tả 24.0f, nút [Đổi tài khoản] 26.0f.
 */
public class CharacterFunctionTab extends aly {
    private static final float CARD_W = 312.0f;
    private static final float CARD_H = 154.0f;
    private static final float LOGOUT_W = 320.0f;
    private static final float LOGOUT_H = 64.0f;

    private static final Color CARD_NORMAL_TINT = new Color(1.0f, 0.965f, 0.895f, 1.0f);
    private static final Color CARD_PRESSED_TINT = new Color(0.99f, 0.88f, 0.70f, 1.0f);
    private static final Color TITLE_BROWN = new Color(0.30f, 0.12f, 0.02f, 1.0f);
    private static final Color SUB_COCOA = new Color(0.42f, 0.24f, 0.10f, 1.0f);
    private static final Color BADGE_RED = new Color(0.84f, 0.12f, 0.08f, 1.0f);

    private final ye canvas;
    private FunctionCard friendsCard;
    private FunctionCard mailCard;
    private FunctionCard welfareCard;
    private int lastFriendInvites = -1;
    private int lastUnreadMail = -1;
    private int lastWelfareReady = -1;

    public CharacterFunctionTab(ye canvas) {
        super(canvas.m);
        this.canvas = canvas;
        buildUi();
    }

    private void buildUi() {
        this.top();
        Table rows = new Table();
        rows.center();

        Table row1 = new Table();
        row1.center();
        addCard(row1, "Thông báo", "Thế giới, Bang hội,\nChat riêng, Hệ thống", new Runnable() {
            @Override
            public void run() {
                canvas.aj();
                alv mp = canvas.bf();
                if (mp instanceof ape) {
                    ((ape) mp).c(0);
                }
            }
        });
        this.friendsCard = addCard(row1, "Bạn bè", "Danh sách bạn và lời mời", new Runnable() {
            @Override public void run() { canvas.v(); }
        });
        addCard(row1, "Nhiệm vụ", "Theo dõi nhiệm vụ hiện tại", new Runnable() {
            @Override public void run() { canvas.z(); }
        });
        addCard(row1, "Bảng xếp hạng", "Top cao thủ sức mạnh", new Runnable() {
            @Override public void run() { canvas.aa(); }
        });

        Table row2 = new Table();
        row2.center();
        this.mailCard = addCard(row2, "Hòm thư", "Nhận thư hệ thống và quà", new Runnable() {
            @Override public void run() { canvas.w(); }
        });
        this.welfareCard = addCard(row2, "Phúc lợi", "Quà điểm danh và ưu đãi", new Runnable() {
            @Override public void run() { canvas.y(); }
        });
        addCard(row2, "Cài đặt", "Âm thanh, cấu hình và phím", new Runnable() {
            @Override public void run() { canvas.ac(); }
        });

        rows.add(row1).center().row();
        rows.add(row2).center().padTop(6.0f);
        this.add(rows).expand().center().padTop(12.0f).row();

        CenteredLogoutButton logoutBtn = new CenteredLogoutButton(this.h, new Runnable() {
            @Override
            public void run() {
                WorldChatTopHudHelper.resetAll();
                BlackStarClientState.clear();
                ake.suppressNextDisconnectToMenu = true;
                if (xk.a != null && xk.a.a() != null && xk.a.a().h() != null) {
                    xk.a.a().h().m();
                }
                aej.a().a(ake.d.a);
                adz.a().br();
            }
        });
        this.add(logoutBtn).size(LOGOUT_W, LOGOUT_H).center().bottom().padBottom(4.0f);
    }

    @Override
    public void a(float dt) {
        super.a(dt);
        if (this.friendsCard != null) {
            int invites = afz.bl != null ? afz.bl.size : 0;
            if (invites != this.lastFriendInvites) {
                this.lastFriendInvites = invites;
                this.friendsCard.badgeCount = invites;
                this.friendsCard.subtitle = invites > 0
                    ? ("Có " + invites + " lời mời kết bạn!")
                    : "Danh sách bạn và lời mời";
            }
        }
        if (this.mailCard != null) {
            int unread = Math.max(0, afz.by);
            if (unread != this.lastUnreadMail) {
                this.lastUnreadMail = unread;
                this.mailCard.badgeCount = unread;
                this.mailCard.subtitle = unread > 0
                    ? ("Có " + unread + " thư chưa đọc!")
                    : "Nhận thư hệ thống và quà";
            }
        }
        if (this.welfareCard != null) {
            int ready = countReadyWelfare();
            if (ready != this.lastWelfareReady) {
                this.lastWelfareReady = ready;
                this.welfareCard.badgeCount = ready;
                this.welfareCard.subtitle = ready > 0
                    ? ("Có " + ready + " quà có thể nhận!")
                    : "Quà điểm danh và ưu đãi";
            }
        }
    }

    private static int countReadyWelfare() {
        ajv w = afz.cd;
        if (w == null) {
            return 0;
        }
        int ready = 0;
        if (w.a != null) {
            for (int i = 0; i < w.a.size; i++) {
                aju item = w.a.get(i);
                if (item != null && item.d == 1) {
                    ready++;
                }
            }
        }
        if (w.b != null) {
            for (int i = 0; i < w.b.size; i++) {
                ajt item = w.b.get(i);
                if (item != null && item.d == 1) {
                    ready++;
                }
            }
        }
        if (w.c != null) {
            for (int i = 0; i < w.c.size; i++) {
                ajr item = w.c.get(i);
                if (item != null && item.d == 1) {
                    ready++;
                }
            }
        }
        return ready;
    }

    private FunctionCard addCard(Table row, String title, String subtitle, final Runnable openNext) {
        FunctionCard card = new FunctionCard(this.h, title, subtitle, new Runnable() {
            @Override
            public void run() {
                closeCharDialogThenRun(openNext);
            }
        });
        row.add(card).size(CARD_W, CARD_H).pad(9.0f);
        return card;
    }

    private void closeCharDialogThenRun(Runnable openNext) {
        if (this.canvas == null) {
            return;
        }
        this.canvas.ba();
        if (openNext != null) {
            openNext.run();
        }
    }

    private static final class FunctionCard extends akz {
        private final acy cardBg = acy.a("mainimg/52", 14);
        private final GlyphLayout subLayout = new GlyphLayout();
        private final String title;
        String subtitle;
        int badgeCount;
        private String cachedSub;
        private Color cachedSubColor;
        private float cachedWidth = -1.0f;

        public FunctionCard(acw graphics, String title, String subtitle, final Runnable action) {
            super(graphics);
            this.title = title;
            this.subtitle = subtitle;
            this.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    if (action != null) {
                        action.run();
                    }
                }
            });
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float ps = UiCrispUtil.physScale(this);
            float dx = UiCrispUtil.snap(this.getX(), ps);
            float dy = UiCrispUtil.snap(this.getY(), ps);
            float w = this.getWidth();
            float h = this.getHeight();

            this.a.d();
            Color tint = this.isPressed() ? CARD_PRESSED_TINT : CARD_NORMAL_TINT;
            this.a.a(tint.r, tint.g, tint.b, tint.a * parentAlpha);
            this.a.a(this.cardBg.a(), dx, dy, w, h, acv.g);
            this.a.d();

            Color subColor = this.badgeCount > 0 ? BADGE_RED : SUB_COCOA;
            float targetW = w - 26.0f;
            String subText = this.subtitle != null ? this.subtitle : "";
            if (!subText.equals(this.cachedSub)
                    || subColor != this.cachedSubColor
                    || Math.abs(targetW - this.cachedWidth) > 0.01f) {
                aeh.a(aeh.e, 24.0f, subColor);
                this.subLayout.setText(aeh.e, subText, subColor, targetW, Align.center, true);
                this.cachedSub = subText;
                this.cachedSubColor = subColor;
                this.cachedWidth = targetW;
            }
            boolean multiLine = this.subLayout.runs.size > 1;

            float cx = UiCrispUtil.snap(dx + w * 0.5f, ps);
            float titleY = UiCrispUtil.snap(dy + h * (multiLine ? 0.69f : 0.63f), ps);
            this.a.a(aeh.e, this.title, cx, titleY, acv.e, 28.5f, TITLE_BROWN);

            aeh.a(aeh.e, 24.0f, subColor);
            float subTopY = UiCrispUtil.snap(dy + h * (multiLine ? 0.32f : 0.34f) + this.subLayout.height * 0.5f, ps);
            aeh.e.draw(batch, this.subLayout, UiCrispUtil.snap(dx + 13.0f, ps), subTopY);
            this.a.d();
        }
    }

    private static final class CenteredLogoutButton extends akz {
        private final ada bg = new ada("mainimg/19", "mainimg/20", "mainimg/21", false);

        public CenteredLogoutButton(acw graphics, final Runnable action) {
            super(graphics);
            this.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    if (action != null) {
                        action.run();
                    }
                }
            });
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float ps = UiCrispUtil.physScale(this);
            float dx = UiCrispUtil.snap(this.getX(), ps);
            float dy = UiCrispUtil.snap(this.getY(), ps);
            this.a.d();
            if (this.isPressed()) {
                this.a.a(akx.a.b);
            }
            this.a.a(this.bg, dx, dy, this.getWidth(), this.getHeight(), acv.g);
            this.a.a(
                aeh.g,
                "Đổi tài khoản",
                UiCrispUtil.snap(dx + this.getWidth() * 0.5f, ps),
                UiCrispUtil.snap(dy + this.getHeight() * 0.52f, ps),
                acv.e,
                26.0f,
                Color.WHITE
            );
            this.a.d();
        }
    }
}
