import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.EventListener;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Array;

/**
 * Trung tâm điều phối thao tác xã hội (Bạn bè, Chat riêng, Xem thông tin):
 *  - Dùng thống nhất tại Chat Thế giới (apn), Thẻ trắng 15s, Chat riêng (apj/apq),
 *    Bảng Bạn bè (SocialFriendsTab) và HUD mục tiêu người chơi (ant).
 */
public final class SocialActionPopupHelper {
    private SocialActionPopupHelper() {}

    public static String cleanDisplayName(String raw) {
        if (raw == null) {
            return "";
        }
        String s = raw.trim();
        if (s.startsWith("(Thế giới)")) {
            s = s.substring("(Thế giới)".length()).trim();
        } else if (s.startsWith("(Lân cận)")) {
            s = s.substring("(Lân cận)".length()).trim();
        }
        if (s.startsWith("#")) {
            s = s.substring(1).trim();
        }
        while (s.endsWith(":")) {
            s = s.substring(0, s.length() - 1).trim();
        }
        return s;
    }

    public static boolean isFriend(int playerId) {
        if (playerId <= 0 || afz.bk == null) {
            return false;
        }
        for (int i = 0; i < afz.bk.size; i++) {
            agd f = afz.bk.get(i);
            if (f != null && f.a == playerId) {
                return true;
            }
        }
        return false;
    }

    public static boolean isPlayerInCurrentZone(int targetId) {
        if (targetId <= 0 || targetId >= 100_000 || xk.a == null || xk.a.a() == null) {
            return false;
        }
        abh me = abh.aa();
        if (me != null && me.a == targetId) {
            return false;
        }
        Array<abh> all = xk.a.a().n();
        if (all == null) {
            return false;
        }
        for (int i = 0; i < all.size; i++) {
            abh pl = all.get(i);
            if (pl != null && pl.a == targetId && pl.t != null) {
                return true;
            }
        }
        return false;
    }

    public static boolean hasSentRequest(int playerId) {
        if (playerId <= 0 || afz.bm == null) {
            return false;
        }
        for (int i = 0; i < afz.bm.size; i++) {
            agf r = afz.bm.get(i);
            if (r != null && r.a == playerId) {
                return true;
            }
        }
        return false;
    }

    public static boolean hasReceivedRequest(int playerId) {
        if (playerId <= 0 || afz.bl == null) {
            return false;
        }
        for (int i = 0; i < afz.bl.size; i++) {
            age r = afz.bl.get(i);
            if (r != null && r.a == playerId) {
                return true;
            }
        }
        return false;
    }

    public static void sendAddFriendByName(String targetName) {
        String clean = cleanDisplayName(targetName);
        if (clean.isEmpty()) {
            toast("Hãy nhập tên nhân vật muốn kết bạn!");
            return;
        }
        try {
            aee pkt = new aee(67);
            pkt.b(8);
            pkt.c(clean);
            adz.a().b().a(pkt);
            pkt.r();
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    public static void toast(String msg) {
        if (msg == null || msg.isEmpty()) {
            return;
        }
        if (xk.a != null && xk.a.a() != null) {
            xk.a.a().a(msg);
        }
    }

    public static ye getCanvas() {
        if (xk.a != null && xk.a.a() != null) {
            return xk.a.a().k();
        }
        return null;
    }

    public static void openWorldChatTab() {
        ye ui = getCanvas();
        if (ui == null) {
            return;
        }
        ui.ba();
        ui.aj();
        alv mp = ui.bf();
        if (mp instanceof ape) {
            ((ape) mp).c(0);
        }
    }

    public static void openPrivateChatWith(int targetId, String targetName) {
        if (targetId <= 0) {
            return;
        }
        abh me = abh.aa();
        if (me != null && me.a == targetId) {
            toast("Không thể chat riêng với chính mình!");
            return;
        }
        String cleanName = cleanDisplayName(targetName);
        ye ui = getCanvas();
        if (!cleanName.isEmpty() && ui != null) {
            ensureConversation(targetId, cleanName);
            ui.ba();
            ui.aj();
            alv mp = ui.bf();
            if (mp instanceof ape) {
                ((ape) mp).selectPrivatePeer(targetId, cleanName);
            }
            return;
        }
        adz.a().e(targetId);
    }

    public static ahm ensureConversation(int peerId, String peerName) {
        if (afz.q == null) {
            return null;
        }
        for (int i = 0; i < afz.q.size; i++) {
            ahm conv = afz.q.get(i);
            if (conv != null && conv.a == peerId) {
                if (peerName != null && !peerName.isEmpty()) {
                    conv.b = peerName;
                }
                return conv;
            }
        }
        ahm created = new ahm(peerId, peerName != null ? peerName : ("#" + peerId));
        afz.q.add(created);
        return created;
    }

    public static void requestInspectPlayer(int targetId) {
        if (targetId <= 0) {
            return;
        }
        ye canvas = getCanvas();
        if (canvas != null) {
            canvas.b((alv) null);
        }
        adz.a().be(targetId);
    }

    public static void openPlayerPopup(
            Actor anchor,
            float localX,
            float localY,
            final int targetId,
            String targetName,
            boolean hidePrivateChatOption,
            boolean includeOpenWorldTab) {
        if (anchor == null || targetId <= 0) {
            return;
        }
        ye ui = getCanvas();
        if (ui == null || ui.m == null) {
            return;
        }
        final String cleanName = cleanDisplayName(targetName);
        abh me = abh.aa();
        boolean isSelf = (me != null && me.a == targetId);

        Array<atu.a> menu = new Array<atu.a>();
        if (isSelf) {
            menu.add(new atu.a(ui.m, "Xem thông tin", new atu.b() {
                @Override
                public void a(Object arg) {
                    requestInspectPlayer(targetId);
                }
            }));
        } else {
            menu.add(new atu.a(ui.m, "Xem thông tin", new atu.b() {
                @Override
                public void a(Object arg) {
                    requestInspectPlayer(targetId);
                }
            }));
            if (!hidePrivateChatOption) {
                menu.add(new atu.a(ui.m, "Chat riêng", new atu.b() {
                    @Override
                    public void a(Object arg) {
                        openPrivateChatWith(targetId, cleanName);
                    }
                }));
            }
            if (isPlayerInCurrentZone(targetId)) {
                menu.add(new atu.a(ui.m, "Giao dịch", new atu.b() {
                    @Override
                    public void a(Object arg) {
                        adz.a().ab(targetId);
                    }
                }));
                menu.add(new atu.a(ui.m, "Thách đấu", new atu.b() {
                    @Override
                    public void a(Object arg) {
                        adz.a().bc(targetId);
                    }
                }));
                if (afz.k == null || (afz.k.d == 0 && afz.k.a(targetId) == null)) {
                    menu.add(new atu.a(ui.m, "Mời vào tổ đội", new atu.b() {
                        @Override
                        public void a(Object arg) {
                            adz.a().j(targetId);
                        }
                    }));
                }
            }
            if (ClanUiHelper.canInviteToMyClan(targetId)) {
                menu.add(new atu.a(ui.m, "Mời vào bang", new atu.b() {
                    @Override
                    public void a(Object arg) {
                        adz.a().cj(targetId);
                    }
                }));
            }
            if (isFriend(targetId)) {
                menu.add(new atu.a(ui.m, "Huỷ kết bạn", new atu.b() {
                    @Override
                    public void a(Object arg) {
                        adz.a().bg(targetId);
                    }
                }));
            } else if (hasReceivedRequest(targetId)) {
                menu.add(new atu.a(ui.m, "Đồng ý kết bạn", new atu.b() {
                    @Override
                    public void a(Object arg) {
                        adz.a().bi(targetId);
                    }
                }));
            } else if (hasSentRequest(targetId)) {
                menu.add(new atu.a(ui.m, "Huỷ lời mời", new atu.b() {
                    @Override
                    public void a(Object arg) {
                        adz.a().bh(targetId);
                    }
                }));
            } else {
                menu.add(new atu.a(ui.m, "Kết bạn", new atu.b() {
                    @Override
                    public void a(Object arg) {
                        adz.a().bf(targetId);
                    }
                }));
            }
        }
        if (includeOpenWorldTab) {
            menu.add(new atu.a(ui.m, "Mở kênh Thế giới", new atu.b() {
                @Override
                public void a(Object arg) {
                    openWorldChatTab();
                }
            }));
        }
        atu popup = atu.a();
        popup.a(anchor, localX, localY, menu);
        float px = Math.max(16.0f, Math.min((float) ye.i - popup.getWidth() - 16.0f, popup.getX()));
        float py = Math.max(16.0f, Math.min((float) ye.j - popup.getHeight() - 16.0f, popup.getY()));
        popup.setPosition(px, py);
    }

    public static void bindWorldChatRows(Table msgTable, Array<ahk> msgs) {
        if (msgTable == null || msgs == null) {
            return;
        }
        int n = Math.min(msgTable.getChildren().size, msgs.size);
        for (int i = 0; i < n; i++) {
            Actor row = msgTable.getChildren().get(i);
            ahk msg = msgs.get(i);
            if (row == null || msg == null) {
                continue;
            }
            if (msg.a <= 0) {
                row.setTouchable(Touchable.disabled);
                continue;
            }
            row.setTouchable(Touchable.enabled);
            if (row instanceof Group) {
                Array<Actor> kids = ((Group) row).getChildren();
                for (int k = 0; k < kids.size; k++) {
                    Actor kid = kids.get(k);
                    if (kid != null) {
                        kid.setTouchable(Touchable.disabled);
                    }
                }
            }
            SocialRowClickListener existing = findRowListener(row);
            if (existing == null) {
                existing = new SocialRowClickListener(row);
                row.addListener(existing);
            }
            existing.msg = msg;
        }
    }

    private static SocialRowClickListener findRowListener(Actor actor) {
        Array<EventListener> list = actor.getListeners();
        for (int i = 0; i < list.size; i++) {
            if (list.get(i) instanceof SocialRowClickListener) {
                return (SocialRowClickListener) list.get(i);
            }
        }
        return null;
    }

    private static final class SocialRowClickListener extends ClickListener {
        private final Actor row;
        ahk msg;

        SocialRowClickListener(Actor row) {
            this.row = row;
        }

        @Override
        public void clicked(InputEvent event, float x, float y) {
            if (this.msg == null || this.msg.a <= 0) {
                return;
            }
            openPlayerPopup(this.row, Math.max(20.0f, x), 0.0f, this.msg.a, this.msg.b, false, false);
        }
    }
}
