import com.badlogic.gdx.utils.Array;

/**
 * MessageTab (apf in tlr103):
 *  - Chỉ giữ đúng 3 kênh chuẩn: [Thế giới] | [Chat riêng] | [Hệ thống]
 *  - Đã loại bỏ hoàn toàn: Lân cận, Tổ đội, Bang hội.
 */
public class apf extends alx {
    private apj a;

    public apf(acw graphics) {
        super(graphics);
        this.k();
    }

    public apj j() {
        return this.a;
    }

    private void k() {
        apn worldTab = new apn(this.h);
        if (worldTab.d != null) {
            worldTab.d.setMessageText("Nhập tin nhắn (5 Ngọc/lần)...");
        }
        this.a("Thế giới", worldTab);

        this.a = new apj(this.h, afz.q);
        this.a("Chat riêng", this.a, new afc() {
            @Override
            public boolean a() {
                if (afz.q == null) {
                    return false;
                }
                for (ahm conv : afz.q) {
                    if (conv == null) continue;
                    Array<ahk> msgs = conv.a();
                    if (msgs == null) continue;
                    for (ahk msg : msgs) {
                        if (msg != null && !msg.d) {
                            return true;
                        }
                    }
                }
                return false;
            }
        });

        this.a("Hệ thống", new apk(this.h));
    }
}
