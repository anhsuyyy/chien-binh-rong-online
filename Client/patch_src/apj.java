import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.EventListener;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Button;
import com.badlogic.gdx.scenes.scene2d.ui.Cell;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Array;

/**
 * MessagesPrivateTab (apj in tlr103):
 *  - Hỗ trợ nhập tự do "/Tên: nội dung" (có dấu/khoảng trắng/ký tự thường) hoặc gửi trực tiếp tới người đang chọn.
 *  - Thêm nút [Gửi] cam + click bong bóng tin nhắn đối phương để mở menu [Xem thông tin | Kết bạn].
 */
public class apj extends aly implements apg {
    private Table e;
    private ScrollPane f;
    private Table g;
    private ScrollPane i;
    protected Button a;
    public apr b;
    private apq j;
    private final Array<ahm> k;
    protected app.b c;
    public ahm d;

    public apj(acw graphics, Array<ahm> conversations) {
        super(graphics);
        this.k = conversations != null ? conversations : new Array<ahm>();
        this.c = aod.resolveObfEnum("app$b", "c");
        this.initUi();
    }

    private void initUi() {
        this.top().left();

        BoxTable leftBox = new BoxTable(this.h);
        this.add(leftBox).width(393.0f).expandY().fill();

        BoxTable rightBox = new BoxTable(this.h);
        this.add(rightBox).grow().padLeft(5.0f);

        this.g = new Table().top().left();
        this.i = avb.c(this.g, false);
        rightBox.add(this.i).expand().fill().colspan(3).pad(15.0f).row();

        this.a = new ModeIconBtn(this.h, this);
        rightBox.add(this.a).size(58.0f).fill().pad(5.0f);

        this.b = new apr(this.h, aeh.h, "", akx.a.d, 26);
        this.b.setMessageText("/Tên người nhận: nội dung");
        this.b.setTextFieldListener(new TextField.TextFieldListener() {
            @Override
            public void keyTyped(TextField tf, char ch) {
                if (ch == '\n' || ch == '\r') {
                    apj.this.sendCurrentInput();
                }
            }
        });
        rightBox.add(this.b).height(58.0f).expandX().fill().pad(5.0f);

        alg sendBtn = new alg(this.h, aeh.g, 25, "Gửi");
        sendBtn.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                apj.this.sendCurrentInput();
            }
        });
        rightBox.add(sendBtn).size(124.0f, 56.0f).pad(5.0f);

        this.e = new Table().top().left();
        this.f = avb.d(this.e, false);
        leftBox.add(this.f).expand().pad(5.0f).fill();
    }

    public void selectConversation(int peerId, String peerName) {
        if (this.k == null) {
            return;
        }
        ahm target = null;
        for (int idx = 0; idx < this.k.size; idx++) {
            ahm item = this.k.get(idx);
            if (item == null) {
                continue;
            }
            if ((peerId > 0 && item.a == peerId)
                    || (peerName != null && item.b != null && item.b.trim().equalsIgnoreCase(peerName.trim()))) {
                target = item;
                break;
            }
        }
        if (target == null && peerId > 0) {
            target = new ahm(peerId, peerName != null ? peerName : ("#" + peerId));
            this.k.add(target);
        }
        this.d = target;
        this.a(Gdx.graphics.getDeltaTime());
        if (this.d != null) {
            for (int idx = 0; idx < this.e.getChildren().size; idx++) {
                Actor child = this.e.getChildren().get(idx);
                if (child instanceof apq) {
                    apq row = (apq) child;
                    if (row.a() == this.d) {
                        this.a(row);
                        break;
                    }
                }
            }
        }
        if (this.getStage() != null && this.b != null) {
            this.getStage().setKeyboardFocus(this.b);
        }
    }

    @Override
    public void a(float dt) {
        if (this.k == null || this.k.isEmpty()) {
            this.d = null;
        } else if (this.d != null && !this.k.contains(this.d, true)) {
            this.d = null;
        }

        if (this.e.getChildren().size != this.k.size) {
            for (Actor actor : this.e.getChildren()) {
                if (actor instanceof apq) {
                    apq.b.free((apq) actor);
                }
            }
            this.e.clear();
            for (int idx = 0; idx < this.k.size; idx++) {
                apq row = apq.b.obtain().a(this);
                this.e.add(row).height(71.5f).expandX().fill().padBottom(5.0f).row();
            }
        }
        for (int idx = 0; idx < this.k.size; idx++) {
            apq row = (apq) this.e.getChild(idx);
            ahm conv = this.k.get(idx);
            row.a(conv);
            boolean active = (this.d != null && conv == this.d);
            row.a(active);
            if (active) {
                this.j = row;
            }
        }

        if (this.d == null) {
            freeAndClearBubbles();
            return;
        }

        Array<ahk> msgs = this.d.a();
        if (this.g.getChildren().size != msgs.size) {
            freeAndClearBubbles();
            for (int idx = 0; idx < msgs.size; idx++) {
                apo bubble = apo.a.obtain();
                this.g.add(bubble).expandX().fill().padBottom(15.0f).row();
            }
        }

        int myId = abh.aa() != null ? abh.aa().a : -1;
        for (int idx = 0; idx < msgs.size; idx++) {
            final apo bubble = (apo) this.g.getChild(idx);
            final ahk msg = msgs.get(idx);
            msg.d = true;
            boolean mine = (myId > 0 && msg.a == myId);
            bubble.a(mine, msg.b, msg.c);
            attachBubblePopup(bubble, msg.a > 0 ? msg.a : this.d.a, mine ? msg.b : this.d.b);
            Cell<?> cell = this.g.getCells().get(idx);
            if (cell != null) {
                cell.height(bubble.a());
            }
        }
        if (!this.g.getCells().isEmpty()) {
            avb.a(this.i, this.g.getCells().get(this.g.getCells().size - 1));
        }
    }

    private void freeAndClearBubbles() {
        for (Actor actor : this.g.getChildren()) {
            if (actor instanceof apo) {
                apo.a.free((apo) actor);
            }
        }
        this.g.clear();
    }

    private void attachBubblePopup(apo bubble, int targetId, String targetName) {
        if (bubble == null || targetId <= 0) {
            return;
        }
        bubble.setTouchable(Touchable.enabled);
        BubbleClickListener existing = null;
        Array<EventListener> list = bubble.getListeners();
        for (int idx = 0; idx < list.size; idx++) {
            if (list.get(idx) instanceof BubbleClickListener) {
                existing = (BubbleClickListener) list.get(idx);
                break;
            }
        }
        if (existing == null) {
            existing = new BubbleClickListener(bubble);
            bubble.addListener(existing);
        }
        existing.targetId = targetId;
        existing.targetName = targetName;
    }

    public void a(apq row) {
        if (row == null) {
            return;
        }
        if (this.j != null && this.j != row) {
            this.j.a(false);
        }
        this.j = row;
        this.j.a(true);
        this.d = this.j.a();
        this.a(Gdx.graphics.getDeltaTime());
    }

    private void sendCurrentInput() {
        String text = this.b.getText() != null ? this.b.getText().trim() : "";
        this.b.setText("");
        if (this.getStage() != null) {
            this.getStage().setKeyboardFocus(this.b);
        }
        if (!text.isEmpty()) {
            this.a(text);
        }
    }

    @Override
    public void a(String text) {
        if (text == null || text.trim().isEmpty()) {
            return;
        }
        String clean = text.trim();
        if (clean.startsWith("/")) {
            int colon = clean.indexOf(':');
            if (colon > 1) {
                String recipient = clean.substring(1, colon).trim();
                String body = clean.substring(colon + 1).trim();
                if (!recipient.isEmpty() && !body.isEmpty()) {
                    adz.a().b(body, recipient);
                    return;
                }
                SocialActionPopupHelper.toast("Hãy nhập nội dung sau dấu ':'!");
                return;
            }
        }
        if (this.d != null) {
            adz.a().b(clean, this.d.a);
        } else {
            SocialActionPopupHelper.toast("Chọn người bên trái hoặc gõ /Tên nhân vật: nội dung");
        }
    }

    private static final class BoxTable extends auh {
        private final acy bg = acy.a("mainimg/46", 10);

        BoxTable(acw graphics) {
            super(graphics);
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            this.h.a(this.bg.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
            super.draw(batch, parentAlpha);
            this.h.d();
        }
    }

    private static final class ModeIconBtn extends akz {
        private final apj owner;

        ModeIconBtn(acw graphics, apj owner) {
            super(graphics);
            this.owner = owner;
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            if (this.isPressed()) {
                this.a.a(akx.a.b);
            }
            this.a.b(this.owner.c.g, this.getX(), this.getY(), this.getWidth(), this.getHeight(), 0.0f, acv.g);
            this.a.d();
        }
    }

    private static final class BubbleClickListener extends ClickListener {
        private final Actor anchor;
        int targetId;
        String targetName;

        BubbleClickListener(Actor anchor) {
            this.anchor = anchor;
        }

        @Override
        public void clicked(InputEvent event, float x, float y) {
            if (this.targetId <= 0) {
                return;
            }
            SocialActionPopupHelper.openPlayerPopup(
                this.anchor, Math.max(20.0f, x), 0.0f, this.targetId, this.targetName, true, false
            );
        }
    }
}
