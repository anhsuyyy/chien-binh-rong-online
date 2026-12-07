/**
 * SocialPanel (ara in tlr103):
 *  - Mở từ nút [Bạn bè] trong Tab [Chức năng].
 *  - Bỏ hoàn toàn Tổ đội; hiển thị 1 tab gọn "BẠN BÈ" trỏ sang SocialFriendsTab.
 */
public class ara extends alv {
    public ara(ye canvas) {
        super(canvas, alz.a, aod.resolveObfEnum("alv$d", "u"), true);
        this.a(this.getWidth() - 45.0f, this.getHeight() - 45.0f, 60.0f, 60.0f);
    }

    @Override
    protected void i() {
        this.b("BẠN BÈ", new SocialFriendsTab(this.a.m));
    }
}
