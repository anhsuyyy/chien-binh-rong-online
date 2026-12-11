/**
 * MessagesClanTab (aph in tlr103):
 *  - Kênh chat nội bộ Bang hội miễn phí (cmd=95 sub=20 qua adz.a().m(message)).
 */
public class aph extends apl {
    public aph(acw graphics) {
        super(graphics, afz.s, aod.resolveObfEnum("app$b", "e"));
        if (this.d != null) {
            this.d.setMessageText("Nhập tin nhắn bang hội...");
        }
    }

    @Override
    public void a(String message) {
        if (afz.cm == null) {
            SocialActionPopupHelper.toast("Bạn chưa gia nhập bang hội!");
            return;
        }
        if (message == null || message.trim().isEmpty()) {
            return;
        }
        adz.a().m(message);
    }
}
