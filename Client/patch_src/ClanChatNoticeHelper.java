import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Array;
import com.github.tommyettinger.textra.Font;
import com.github.tommyettinger.textra.TextraLabel;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Tab Chat Bang chuẩn Ngọc Rồng Online ngay cạnh [Thông tin] (<= 400 dòng):
 *  - Mỗi tin nhắn là 1 thẻ kem sáng HD (mainimg/52) tách biệt, thoáng, chữ to rõ (27-28pt, giãn dòng 1.40f).
 *  - Khung Avatar bên trái (68x68): hiển thị hình nhân vật thật của người gửi hoặc icon Bang hội (mainimg/81).
 *  - Thẻ Xin đậu hiển thị avatar + Tên (X/Y) + "Xin đậu thần" + nút cam [Cho đậu] gắn liền ngay cạnh text để phân biệt rõ.
 *  - Thanh đáy cố định: ô nhập apr (27pt) + nút [Gửi] gửi cmd=95 sub=20 miễn phí, tự nhả focus khi ẩn tab.
 */
public final class ClanChatNoticeHelper {
    private static final Color CARD_CHAT_TINT = new Color(1.0f, 0.975f, 0.91f, 1.0f);
    private static final Color CARD_BEAN_TINT = new Color(1.0f, 0.94f, 0.76f, 1.0f);
    private static final Color CARD_SYS_TINT = new Color(0.955f, 0.915f, 0.815f, 1.0f);

    private static final String TAG_LEADER_RED = "[#B81414]";
    private static final String TAG_DEPUTY_GREEN = "[#0C7A2E]";
    private static final String TAG_SPECIAL_TEAL = "[#0A6B8A]";
    private static final String TAG_SELF_BLUE = "[#0D5F8A]";
    private static final String TAG_MEMBER_BROWN = "[#562705]";
    private static final String TAG_MSG_DARK = "[#241104]";
    private static final String TAG_SYS_DARK = "[#3E2009]";
    private static final String TAG_BEAN_BLUE = "[#0B58A8]";
    private static final String TAG_MUTED_BROWN = "[#6E4B22]";

    private static final float AVATAR_BOX_SIZE = 68.0f;

    private static final class Holder {
        final acw gfx;
        final Table feedList;
        final ScrollPane feedScroll;
        final Font nameFont;
        final Font bodyFont;
        final Font sysFont;
        final Font smallFont;
        String lastRenderSig = null;

        Holder(acw gfx, Table feedList, ScrollPane feedScroll, Font nameFont, Font bodyFont, Font sysFont, Font smallFont) {
            this.gfx = gfx;
            this.feedList = feedList;
            this.feedScroll = feedScroll;
            this.nameFont = nameFont;
            this.bodyFont = bodyFont;
            this.sysFont = sysFont;
            this.smallFont = smallFont;
        }
    }

    private static final Map<Object, Holder> HOLDERS = new WeakHashMap<Object, Holder>();

    private ClanChatNoticeHelper() {}

    public static void decorateNoticeTab(Object tabObj) {
        if (!(tabObj instanceof aly)) return;
        aly tab = (aly) tabObj;
        acw gfx = ClanUiHelper.getGraphics(tab);
        if (gfx == null) return;

        Actor firstChild = tab.getChildren().size > 0 ? tab.getChild(0) : null;
        Table outerBox = (firstChild instanceof Table) ? (Table) firstChild : tab;

        Font topHintFont = aeh.a(aeh.g, (int) UiPalette.SIZE_DESC, 1.35f);
        Font nameFont = aeh.a(aeh.e, 28, 1.38f);
        Font bodyFont = aeh.a(aeh.e, 27, 1.42f);
        Font sysFont = aeh.a(aeh.e, 26, 1.40f);
        Font smallFont = aeh.a(aeh.e, 24, 1.35f);

        Table topBar = new Table();
        topBar.left();
        topBar.add(ClanUiHelper.makeBtn(gfx, "Xin đậu", (int) UiPalette.SIZE_BTN, new Runnable() {
            @Override public void run() { ClanUiHelper.sendRequestBean(); }
        })).size(168.0f, 50.0f).padRight(10.0f);
        topBar.add(ClanUiHelper.makeBtn(gfx, "Làm mới", (int) UiPalette.SIZE_BTN, new Runnable() {
            @Override public void run() { ClanUiHelper.sendCmd95Sub(29); }
        })).size(168.0f, 50.0f).padRight(14.0f);
        TextraLabel hintLbl = new TextraLabel(UiPalette.TAG_WHITE + "Chat bang & Xin/Cho đậu miễn phí", topHintFont);
        hintLbl.setAlignment(Align.right);
        topBar.add(hintLbl).growX().right();

        Table feedList = new Table().top().left();
        feedList.pad(4.0f, 4.0f, 8.0f, 10.0f);
        ScrollPane feedScroll = avb.c(feedList, true);
        feedScroll.setScrollingDisabled(true, false);

        final apr input = new apr(gfx, aeh.h, "", UiPalette.CREAM_BROWN, 27);
        input.setMessageText("Nhập tin nhắn bang hội...");
        input.setMaxLength(160);
        input.setTextFieldListener(new TextField.TextFieldListener() {
            @Override
            public void keyTyped(TextField tf, char ch) {
                if (ch == '\n' || ch == '\r') {
                    sendClanChat(input);
                }
            }
        });

        Table inputBar = new Table() {
            @Override
            public void act(float delta) {
                super.act(delta);
                Stage st = this.getStage();
                if (st != null && st.getKeyboardFocus() == input && !isHierarchyVisible(this)) {
                    st.setKeyboardFocus(null);
                    try { aeu.b(); } catch (Throwable ignored) {}
                }
            }
        };
        inputBar.add(input).growX().height(58.0f).padRight(10.0f);
        inputBar.add(ClanUiHelper.makeBtn(gfx, "Gửi", (int) UiPalette.SIZE_BTN, new Runnable() {
            @Override public void run() { sendClanChat(input); }
        })).size(148.0f, 58.0f);

        outerBox.clearChildren();
        outerBox.top().left().pad(10.0f);
        outerBox.add(topBar).growX().padBottom(8.0f).row();
        outerBox.add(feedScroll).grow().padBottom(8.0f).row();
        outerBox.add(inputBar).growX().height(60.0f);

        Holder holder = new Holder(gfx, feedList, feedScroll, nameFont, bodyFont, sysFont, smallFont);
        HOLDERS.put(tabObj, holder);
        rebuildFeedIfChanged(holder);
    }

    public static void refreshNoticeTab(Object tabObj) {
        Holder holder = HOLDERS.get(tabObj);
        if (holder != null) {
            rebuildFeedIfChanged(holder);
        }
    }

    private static void sendClanChat(apr input) {
        if (input == null) return;
        if (afz.cm == null) {
            SocialActionPopupHelper.toast("Bạn chưa gia nhập bang hội!");
            return;
        }
        String raw = input.getText();
        if (raw == null || raw.trim().isEmpty()) return;
        adz.a().m(raw.trim());
        input.setText("");
    }

    private static boolean isHierarchyVisible(Actor actor) {
        Actor cur = actor;
        while (cur != null) {
            if (!cur.isVisible()) return false;
            Group parent = cur.getParent();
            if (parent == null) return cur.getStage() != null;
            cur = parent;
        }
        return false;
    }

    private static void rebuildFeedIfChanged(final Holder holder) {
        long now = System.currentTimeMillis();
        String sig = computeRenderSignature(now);
        if (sig.equals(holder.lastRenderSig)) {
            return;
        }
        holder.lastRenderSig = sig;
        holder.feedList.clearChildren();

        abh me = abh.aa();
        int myId = (me != null) ? me.a : -1;

        Array<ClanUiHelper.BeanReq> activeBeans = new Array<ClanUiHelper.BeanReq>();
        Set<String> activeBeanNames = new HashSet<String>();
        synchronized (ClanUiHelper.BEAN_REQUESTS) {
            for (int i = 0; i < ClanUiHelper.BEAN_REQUESTS.size; i++) {
                ClanUiHelper.BeanReq req = ClanUiHelper.BEAN_REQUESTS.get(i);
                if (req == null || req.recCount >= req.reqCount) continue;
                if (req.expiresAtMs > 0L && now >= req.expiresAtMs) continue;
                activeBeans.add(req);
                if (req.requesterName != null && !req.requesterName.isEmpty()) {
                    activeBeanNames.add(req.requesterName);
                }
            }
        }

        int added = 0;
        Array<ahk> chats = afz.s;
        if (chats != null && chats.size > 0) {
            for (int i = 0; i < chats.size; i++) {
                ahk item = chats.get(i);
                if (item == null) continue;
                item.d = true;
                if (item.a <= 0 && isDuplicateActiveBeanLog(item.c, activeBeanNames)) {
                    continue;
                }
                addMessageCard(holder, item.a, item.b, item.c, myId);
                added++;
            }
        } else if (afz.cm != null && afz.cm.r != null && afz.cm.r.size > 0) {
            for (int i = afz.cm.r.size - 1; i >= 0; i--) {
                String n = afz.cm.r.get(i);
                if (n == null || n.isEmpty() || isDuplicateActiveBeanLog(n, activeBeanNames)) continue;
                addMessageCard(holder, 0, "BANG HỘI", n, myId);
                added++;
            }
        }

        for (int i = 0; i < activeBeans.size; i++) {
            addBeanRequestCard(holder, activeBeans.get(i), myId);
            added++;
        }

        if (added == 0) {
            ClanChatCardWidgets.ChatCardTable emptyCard = new ClanChatCardWidgets.ChatCardTable(holder.gfx, CARD_SYS_TINT);
            TextraLabel emptyLbl = new TextraLabel(
                TAG_MUTED_BROWN + "Chưa có tin nhắn bang hội. Hãy gửi lời chào anh em!",
                holder.sysFont
            );
            emptyLbl.setWrap(true);
            emptyLbl.setAlignment(Align.center);
            emptyCard.add(emptyLbl).growX().center().pad(14.0f);
            holder.feedList.add(emptyCard).growX().padBottom(10.0f).row();
        }

        holder.feedList.invalidateHierarchy();
        holder.feedScroll.layout();
        holder.feedScroll.setScrollPercentY(1.0f);
        if (Gdx.app != null) {
            Gdx.app.postRunnable(new Runnable() {
                @Override
                public void run() {
                    holder.feedScroll.layout();
                    holder.feedScroll.setScrollPercentY(1.0f);
                }
            });
        }
    }

    private static boolean isDuplicateActiveBeanLog(String msg, Set<String> activeNames) {
        if (msg == null || activeNames.isEmpty()) return false;
        int idx = msg.indexOf(" đang xin ");
        if (idx <= 0 || !msg.contains("Đậu thần")) return false;
        return activeNames.contains(msg.substring(0, idx));
    }

    private static void addMessageCard(Holder holder, int senderId, String senderName, String msg, int myId) {
        boolean isSys = senderId <= 0;
        ClanChatCardWidgets.ChatCardTable card = new ClanChatCardWidgets.ChatCardTable(holder.gfx, isSys ? CARD_SYS_TINT : CARD_CHAT_TINT);
        int charDataId = isSys ? 0 : ClanUiHelper.resolveMemberCharDataId(senderId);
        ClanChatCardWidgets.AvatarActor avatar = new ClanChatCardWidgets.AvatarActor(holder.gfx, charDataId, isSys);
        card.add(avatar).size(AVATAR_BOX_SIZE, AVATAR_BOX_SIZE).top().left().padRight(14.0f);

        Table textCol = new Table().top().left();
        String titleMarkup = isSys
            ? (TAG_SELF_BLUE + "BANG HỘI")
            : buildPlayerTitleMarkup(senderId, senderName, myId, null);
        TextraLabel nameLbl = new TextraLabel(titleMarkup, isSys ? holder.sysFont : holder.nameFont);
        nameLbl.setWrap(true);
        nameLbl.setAlignment(Align.left);
        textCol.add(nameLbl).growX().left().padBottom(5.0f).row();

        String bodyColor = isSys ? TAG_SYS_DARK : TAG_MSG_DARK;
        TextraLabel msgLbl = new TextraLabel(bodyColor + escapeMarkup(safeStr(msg)), isSys ? holder.sysFont : holder.bodyFont);
        msgLbl.setWrap(true);
        msgLbl.setAlignment(Align.left);
        textCol.add(msgLbl).growX().left();

        card.add(textCol).growX().top().left();
        holder.feedList.add(card).growX().padBottom(10.0f).row();
    }

    private static void addBeanRequestCard(Holder holder, final ClanUiHelper.BeanReq req, int myId) {
        ClanChatCardWidgets.ChatCardTable card = new ClanChatCardWidgets.ChatCardTable(holder.gfx, CARD_BEAN_TINT);
        int charDataId = ClanUiHelper.resolveMemberCharDataId(req.requesterId);
        ClanChatCardWidgets.AvatarActor avatar = new ClanChatCardWidgets.AvatarActor(holder.gfx, charDataId, false);
        card.add(avatar).size(AVATAR_BOX_SIZE, AVATAR_BOX_SIZE).center().left().padRight(14.0f);

        Table textCol = new Table().top().left();
        String suffix = "  " + TAG_BEAN_BLUE + "(" + req.recCount + "/" + req.reqCount + ")";
        TextraLabel nameLbl = new TextraLabel(
            buildPlayerTitleMarkup(req.requesterId, req.requesterName, myId, suffix),
            holder.nameFont
        );
        nameLbl.setWrap(true);
        nameLbl.setAlignment(Align.left);
        textCol.add(nameLbl).growX().left().padBottom(5.0f).row();

        String beanText = (req.requesterId == myId)
            ? (TAG_BEAN_BLUE + "Bạn đang xin đậu thần (" + req.recCount + "/" + req.reqCount + ")")
            : (TAG_BEAN_BLUE + "Xin đậu thần — bấm Cho đậu để tặng (+2 CH)");
        TextraLabel msgLbl = new TextraLabel(beanText, holder.bodyFont);
        msgLbl.setWrap(true);
        msgLbl.setAlignment(Align.left);
        textCol.add(msgLbl).growX().left();

        card.add(textCol).growX().center().left().padRight(12.0f);

        if (req.requesterId != myId) {
            card.add(ClanUiHelper.makeBtn(holder.gfx, "Cho đậu", (int) UiPalette.SIZE_BTN, new Runnable() {
                @Override public void run() { ClanUiHelper.sendDonateBean(req.requesterId); }
            })).size(160.0f, 52.0f).center().right();
        } else {
            TextraLabel ownLbl = new TextraLabel(TAG_MUTED_BROWN + "Của bạn", holder.smallFont);
            ownLbl.setAlignment(Align.right);
            card.add(ownLbl).center().right().padRight(6.0f);
        }
        holder.feedList.add(card).growX().padBottom(10.0f).row();
    }

    private static String buildPlayerTitleMarkup(int pid, String name, int myId, String extraSuffix) {
        int role = ClanUiHelper.resolveMemberRole(pid);
        int spRole = ClanUiHelper.resolveMemberSpecialRole(pid);
        String col;
        String roleTag = "";
        if (role == 0) {
            col = TAG_LEADER_RED;
            roleTag = " (Bang chủ)";
        } else if (role == 1) {
            col = TAG_DEPUTY_GREEN;
            roleTag = " (Bang phó)";
        } else if (spRole >= 0) {
            col = TAG_SPECIAL_TEAL;
        } else if (pid == myId) {
            col = TAG_SELF_BLUE;
        } else {
            col = TAG_MEMBER_BROWN;
        }
        return col + escapeMarkup(safeStr(name)) + roleTag + (extraSuffix != null ? extraSuffix : "");
    }

    private static String computeRenderSignature(long now) {
        StringBuilder sb = new StringBuilder(96);
        sb.append("B").append(ClanUiHelper.getBeanListVersion()).append(":");
        synchronized (ClanUiHelper.BEAN_REQUESTS) {
            for (int i = 0; i < ClanUiHelper.BEAN_REQUESTS.size; i++) {
                ClanUiHelper.BeanReq br = ClanUiHelper.BEAN_REQUESTS.get(i);
                if (br == null || br.recCount >= br.reqCount) continue;
                if (br.expiresAtMs > 0L && now >= br.expiresAtMs) continue;
                sb.append(br.reqId).append(',').append(br.recCount).append('/').append(br.reqCount).append(';');
            }
        }
        Array<ahk> chats = afz.s;
        if (chats != null && chats.size > 0) {
            ahk first = chats.get(0);
            ahk last = chats.get(chats.size - 1);
            sb.append("|S").append(chats.size)
              .append(':').append(first != null ? first.a + ":" + safeStr(first.c) : "")
              .append('|').append(last != null ? last.a + ":" + safeStr(last.b) + ":" + safeStr(last.c) : "");
        } else if (afz.cm != null && afz.cm.r != null && afz.cm.r.size > 0) {
            sb.append("|N").append(afz.cm.r.size)
              .append(':').append(safeStr(afz.cm.r.get(0)))
              .append('|').append(safeStr(afz.cm.r.get(afz.cm.r.size - 1)));
        }
        return sb.toString();
    }

    private static String safeStr(String s) {
        return s != null ? s : "";
    }

    private static String escapeMarkup(String s) {
        if (s == null || s.isEmpty()) return "";
        return (s.indexOf('[') < 0) ? s : s.replace("[", "[[");
    }
}
