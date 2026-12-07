/**
 * MessagesWorldTab (apn in tlr103):
 *  - Giữ chat kênh Thế giới (5 Ngọc/lần).
 *  - Gắn ClickListener thống nhất vào mọi dòng chat để mở menu [Xem thông tin | Chat riêng | Kết bạn].
 */
public class apn extends apl {
    public apn(acw graphics) {
        super(graphics, afz.o, aod.resolveObfEnum("app$b", "b"));
    }

    @Override
    public void a(float dt) {
        super.a(dt);
        SocialActionPopupHelper.bindWorldChatRows(this.a, this.f);
    }

    @Override
    public void a(String message) {
        adz.a().d(message);
    }
}
