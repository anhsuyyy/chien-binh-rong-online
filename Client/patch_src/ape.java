/**
 * MessagePanel (ape in tlr103):
 *  - Giữ khung cửa sổ Tin nhắn với 4 kênh: Thế giới (0) | Bang hội (1) | Chat riêng (2) | Hệ thống (3).
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public class ape extends alv {
    private apf f;

    public ape(ye canvas) {
        super(canvas, alz.a, aod.resolveObfEnum("alv$d", "m"), true);
        this.a(this.getWidth() - 45.0f, this.getHeight() - 45.0f, 60.0f, 60.0f);
    }

    @Override
    protected void i() {
        this.f = new apf(this.a.m);
        this.a("Tin nhắn", this.f);
    }

    public void a(String playerName) {
        if (this.f == null || this.f.j() == null) {
            return;
        }
        this.f.b(2);
        ahm match = null;
        if (afz.q != null && playerName != null) {
            for (int i = 0; i < afz.q.size; i++) {
                ahm c = afz.q.get(i);
                if (c != null && c.b != null && c.b.trim().equalsIgnoreCase(playerName.trim())) {
                    match = c;
                    break;
                }
            }
        }
        if (match != null) {
            this.f.j().selectConversation(match.a, match.b);
            return;
        }
        String prefix = "/" + (playerName != null ? playerName.trim() : "") + ": ";
        this.f.j().b.setText(prefix);
        this.f.j().b.setCursorPosition(prefix.length());
        if (this.getStage() != null) {
            this.getStage().setKeyboardFocus(this.f.j().b);
        }
    }

    public void selectPrivatePeer(int peerId, String peerName) {
        if (this.f == null || this.f.j() == null) {
            return;
        }
        this.f.b(2);
        this.f.j().selectConversation(peerId, peerName);
    }

    public void c(int tabIdx) {
        if (this.f != null) {
            this.f.b(tabIdx);
        }
    }
}
