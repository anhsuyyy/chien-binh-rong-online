import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Array;

/**
 * Giao diện Quản lý Bạn bè (<= 260 dòng):
 *  - 4 sub-tab: [Danh sách] | [Lời mời (N)] | [Đã gửi] | [Trong khu].
 *  - Thanh tìm & gửi lời mời kết bạn nhanh theo tên nhân vật ở góc phải trên.
 */
public class SocialFriendsTab extends aly {
    private static final int MODE_LIST = 0;
    private static final int MODE_RECEIVED = 1;
    private static final int MODE_SENT = 2;
    private static final int MODE_ZONE = 3;

    private int activeMode = MODE_LIST;
    private final SubTabBtn[] tabBtns = new SubTabBtn[4];
    private apr addNameField;
    private Table listTable;
    private int lastSignature = Integer.MIN_VALUE;
    private long lastZoneRefreshMs = 0L;

    public SocialFriendsTab(acw graphics) {
        super(graphics);
        buildUi();
    }

    private void buildUi() {
        this.top().left();

        Table topBar = new Table().left();
        String[] labels = { "Danh sách", "Lời mời (0)", "Đã gửi", "Trong khu" };
        for (int i = 0; i < 4; i++) {
            final int mode = i;
            this.tabBtns[i] = new SubTabBtn(this.h, labels[i], i == MODE_LIST);
            this.tabBtns[i].addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    switchMode(mode);
                }
            });
            topBar.add(this.tabBtns[i]).size(182.0f, 54.0f).padRight(8.0f);
        }

        this.addNameField = new apr(this.h, aeh.h, "", akx.a.d, 25);
        this.addNameField.setMessageText("Nhập tên nhân vật...");
        this.addNameField.setTextFieldListener(new TextField.TextFieldListener() {
            @Override
            public void keyTyped(TextField tf, char ch) {
                if (ch == '\n' || ch == '\r') {
                    submitAddByName();
                }
            }
        });
        topBar.add(this.addNameField).height(54.0f).expandX().fill().padLeft(10.0f).padRight(8.0f);

        alg addBtn = new alg(this.h, aeh.g, 24, "Kết bạn");
        addBtn.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                submitAddByName();
            }
        });
        topBar.add(addBtn).size(144.0f, 52.0f);

        this.add(topBar).expandX().fill().height(64.0f).padBottom(8.0f).row();

        Table listHost = new BoxPanel(this.h);
        this.listTable = new Table().top().left();
        ScrollPane sp = avb.c(this.listTable, true);
        listHost.add(sp).expand().fill().pad(10.0f);
        this.add(listHost).expand().fill();
    }

    private void submitAddByName() {
        if (this.addNameField == null) {
            return;
        }
        String target = this.addNameField.getText();
        this.addNameField.setText("");
        SocialActionPopupHelper.sendAddFriendByName(target);
    }

    private void switchMode(int mode) {
        this.activeMode = mode;
        for (int i = 0; i < this.tabBtns.length; i++) {
            this.tabBtns[i].selected = (i == mode);
        }
        this.lastSignature = Integer.MIN_VALUE;
        if (mode == MODE_LIST) adz.a().aj();
        else if (mode == MODE_RECEIVED) adz.a().ak();
        else if (mode == MODE_SENT) adz.a().al();
        rebuildList();
    }

    @Override
    public void b() {
        adz.a().aj();
        adz.a().ak();
        adz.a().al();
        this.lastSignature = Integer.MIN_VALUE;
        rebuildList();
    }

    @Override
    public void a(float dt) {
        super.a(dt);
        int invites = afz.bl != null ? afz.bl.size : 0;
        if (this.tabBtns[MODE_RECEIVED] != null) {
            this.tabBtns[MODE_RECEIVED].label = "Lời mời (" + invites + ")";
        }
        long now = System.currentTimeMillis();
        if (this.activeMode == MODE_ZONE && now - this.lastZoneRefreshMs >= 700L) {
            this.lastZoneRefreshMs = now;
            this.lastSignature = Integer.MIN_VALUE;
        }
        int sig = computeDataSignature();
        if (sig != this.lastSignature) {
            this.lastSignature = sig;
            rebuildList();
        }
    }

    private int computeDataSignature() {
        int h = this.activeMode * 31;
        if (this.activeMode == MODE_LIST && afz.bk != null) {
            h = h * 31 + afz.bk.size;
            for (int i = 0; i < afz.bk.size; i++) {
                agd f = afz.bk.get(i);
                h = h * 31 + (f != null ? f.a * 17 + (f.e ? 1 : 0) : 0);
            }
        } else if (this.activeMode == MODE_RECEIVED && afz.bl != null) {
            h = h * 31 + afz.bl.size;
            for (int i = 0; i < afz.bl.size; i++) {
                age r = afz.bl.get(i);
                h = h * 31 + (r != null ? r.a : 0);
            }
        } else if (this.activeMode == MODE_SENT && afz.bm != null) {
            h = h * 31 + afz.bm.size;
            for (int i = 0; i < afz.bm.size; i++) {
                agf r = afz.bm.get(i);
                h = h * 31 + (r != null ? r.a : 0);
            }
        }
        return h;
    }

    private void rebuildList() {
        this.listTable.clear();
        if (this.activeMode == MODE_LIST) {
            if (afz.bk == null || afz.bk.isEmpty()) {
                addEmptyHint("Chưa có bạn bè. Nhập tên bên trên hoặc chọn tab [Trong khu] để kết bạn!");
                return;
            }
            for (int i = 0; i < afz.bk.size; i++) {
                agd f = afz.bk.get(i);
                if (f != null) addRowCard(new SocialFriendRowCards.FriendEntryRow(this.h, f));
            }
        } else if (this.activeMode == MODE_RECEIVED) {
            if (afz.bl == null || afz.bl.isEmpty()) {
                addEmptyHint("Không có lời mời kết bạn nào.");
                return;
            }
            for (int i = 0; i < afz.bl.size; i++) {
                age r = afz.bl.get(i);
                if (r != null) addRowCard(new SocialFriendRowCards.ReceivedEntryRow(this.h, r));
            }
        } else if (this.activeMode == MODE_SENT) {
            if (afz.bm == null || afz.bm.isEmpty()) {
                addEmptyHint("Chưa gửi lời mời kết bạn nào.");
                return;
            }
            for (int i = 0; i < afz.bm.size; i++) {
                agf s = afz.bm.get(i);
                if (s != null) addRowCard(new SocialFriendRowCards.SentEntryRow(this.h, s));
            }
        } else {
            Array<abh> zonePlayers = collectZonePlayers();
            if (zonePlayers.isEmpty()) {
                addEmptyHint("Không có người chơi khác nào trong khu vực hiện tại.");
                return;
            }
            for (int i = 0; i < zonePlayers.size; i++) {
                addRowCard(new SocialFriendRowCards.ZonePlayerRow(this.h, zonePlayers.get(i)));
            }
        }
    }

    private void addRowCard(akz row) {
        this.listTable.add(row).height(94.0f).expandX().fill().padBottom(8.0f).row();
    }

    private void addEmptyHint(String text) {
        this.listTable.add(new SocialFriendRowCards.EmptyHintRow(this.h, text)).height(110.0f).expandX().fill().row();
    }

    private static Array<abh> collectZonePlayers() {
        Array<abh> out = new Array<abh>();
        if (xk.a == null || xk.a.a() == null || xk.a.a().n() == null) {
            return out;
        }
        int myId = abh.aa() != null ? abh.aa().a : -1;
        Array<abh> all = xk.a.a().n();
        for (int i = 0; i < all.size; i++) {
            abh pl = all.get(i);
            if (pl != null && pl.a > 0 && pl.a < 100_000 && pl.a != myId && pl.t != null) {
                out.add(pl);
            }
        }
        return out;
    }

    private static final class BoxPanel extends auh {
        private final acy bg = acy.a("mainimg/46", 12);

        BoxPanel(acw graphics) {
            super(graphics);
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            this.h.a(this.bg.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
            super.draw(batch, parentAlpha);
            this.h.d();
        }
    }

    private static final class SubTabBtn extends akz {
        private static final Color INACTIVE_TEXT = new Color(0.95f, 0.93f, 0.90f, 1.0f);
        private final acy activeBg = acy.a("mainimg/50", 20);
        private final acy idleBg = acy.a("mainimg/46", 12);
        String label;
        boolean selected;

        SubTabBtn(acw graphics, String label, boolean selected) {
            super(graphics);
            this.label = label;
            this.selected = selected;
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float ps = UiCrispUtil.physScale(this);
            float dx = UiCrispUtil.snap(this.getX(), ps);
            float dy = UiCrispUtil.snap(this.getY(), ps);
            acy bg = this.selected ? this.activeBg : this.idleBg;
            this.a.d();
            this.a.a(bg.a(), dx, dy, this.getWidth(), this.getHeight(), acv.g);
            Color textColor = this.selected ? Color.WHITE : INACTIVE_TEXT;
            this.a.a(
                aeh.g,
                this.label,
                UiCrispUtil.snap(dx + this.getWidth() * 0.5f, ps),
                UiCrispUtil.snap(dy + this.getHeight() * 0.50f, ps),
                acv.e,
                25.0f,
                textColor
            );
            this.a.d();
        }
    }
}
