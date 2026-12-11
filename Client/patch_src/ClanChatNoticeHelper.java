import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.Cell;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Array;
import com.github.tommyettinger.textra.Font;
import com.github.tommyettinger.textra.TextraLabel;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Tab Chat Bang + Xin/Cho Đậu thần + Thông báo Bang ngay cạnh [Thông tin] (kiểu Ngọc Rồng Online, <= 400 dòng):
 *  - Thanh trên cùng cố định: [Xin đậu] [Làm mới] + nhãn mô tả.
 *  - Khối thẻ Xin/Cho Đậu thần tự ẩn hoàn toàn (0px) khi không có yêu cầu nào đang mở.
 *  - Khung giữa cuộn dọc hiển thị thống nhất tin Chat Bang & Thông báo Bang từ afz.s (fallback afz.cm.r).
 *  - Thanh đáy cố định: ô nhập apr (TextFieldChat) + nút [Gửi] gửi cmd=95 sub=20 miễn phí, tự nhả focus khi ẩn tab.
 */
public final class ClanChatNoticeHelper {
    private static final class Holder {
        final Table beanRows;
        final Cell<Table> beanCell;
        final Table chatList;
        final ScrollPane chatScroll;
        final Font lineFont;
        final Font beanFont;
        int lastBeanVer = -1;
        String lastChatSig = null;

        Holder(Table beanRows, Cell<Table> beanCell, Table chatList, ScrollPane chatScroll, Font lineFont, Font beanFont) {
            this.beanRows = beanRows;
            this.beanCell = beanCell;
            this.chatList = chatList;
            this.chatScroll = chatScroll;
            this.lineFont = lineFont;
            this.beanFont = beanFont;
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

        Font lineFont = aeh.a(aeh.g, (int) UiPalette.SIZE_DESC, 1.35f);
        Font beanFont = aeh.a(aeh.g, (int) UiPalette.SIZE_DESC, 1.35f);

        Table topBar = new Table();
        topBar.left();
        topBar.add(ClanUiHelper.makeBtn(gfx, "Xin đậu", (int) UiPalette.SIZE_BTN, new Runnable() {
            @Override public void run() { ClanUiHelper.sendRequestBean(); }
        })).size(168.0f, 48.0f).padRight(10.0f);
        topBar.add(ClanUiHelper.makeBtn(gfx, "Làm mới", (int) UiPalette.SIZE_BTN, new Runnable() {
            @Override public void run() { ClanUiHelper.sendCmd95Sub(29); }
        })).size(168.0f, 48.0f).padRight(14.0f);
        TextraLabel hintLbl = new TextraLabel(UiPalette.TAG_WHITE + "Chat bang & Thông báo miễn phí", lineFont);
        hintLbl.setAlignment(Align.right);
        topBar.add(hintLbl).growX().right();

        Table beanRows = new Table().top().left();

        Table chatList = new Table().top().left();
        chatList.pad(4.0f, 6.0f, 8.0f, 10.0f);
        ScrollPane chatScroll = avb.c(chatList, true);
        chatScroll.setScrollingDisabled(true, false);

        final apr input = new apr(gfx, aeh.h, "", UiPalette.CREAM_BROWN, 26);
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
        inputBar.add(input).growX().height(56.0f).padRight(10.0f);
        inputBar.add(ClanUiHelper.makeBtn(gfx, "Gửi", (int) UiPalette.SIZE_BTN, new Runnable() {
            @Override public void run() { sendClanChat(input); }
        })).size(144.0f, 56.0f);

        outerBox.clearChildren();
        outerBox.top().left().pad(10.0f);
        outerBox.add(topBar).growX().padBottom(8.0f).row();
        Cell<Table> beanCell = outerBox.add(beanRows).growX().left();
        outerBox.row();
        outerBox.add(chatScroll).grow().padBottom(8.0f).row();
        outerBox.add(inputBar).growX().height(58.0f);

        Holder holder = new Holder(beanRows, beanCell, chatList, chatScroll, lineFont, beanFont);
        HOLDERS.put(tabObj, holder);
        rebuildBeanRows(holder, gfx);
        rebuildChatIfChanged(holder);
    }

    public static void refreshNoticeTab(Object tabObj) {
        Holder holder = HOLDERS.get(tabObj);
        if (holder == null) return;
        if (holder.lastBeanVer != ClanUiHelper.getBeanListVersion()) {
            acw gfx = (tabObj instanceof aly) ? ClanUiHelper.getGraphics((aly) tabObj) : null;
            if (gfx != null) rebuildBeanRows(holder, gfx);
        }
        rebuildChatIfChanged(holder);
    }

    private static void sendClanChat(apr input) {
        if (input == null) return;
        if (afz.cm == null) {
            SocialActionPopupHelper.toast("Bạn chưa gia nhập bang hội!");
            return;
        }
        String raw = input.getText();
        if (raw == null || raw.trim().isEmpty()) {
            return;
        }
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

    private static void rebuildBeanRows(Holder holder, acw gfx) {
        holder.beanRows.clearChildren();
        holder.lastBeanVer = ClanUiHelper.getBeanListVersion();
        abh me = abh.aa();
        int myId = (me != null) ? me.a : -1;
        long now = System.currentTimeMillis();
        int shown = 0;
        synchronized (ClanUiHelper.BEAN_REQUESTS) {
            for (int i = 0; i < ClanUiHelper.BEAN_REQUESTS.size; i++) {
                final ClanUiHelper.BeanReq req = ClanUiHelper.BEAN_REQUESTS.get(i);
                if (req == null || req.recCount >= req.reqCount) continue;
                if (req.expiresAtMs > 0L && now >= req.expiresAtMs) continue;
                shown++;
                TextraLabel lbl = new TextraLabel(
                    UiPalette.TAG_WHITE + "• " + UiPalette.TAG_GOLD + escapeMarkup(req.requesterName)
                        + UiPalette.TAG_WHITE + " xin " + UiPalette.TAG_GOLD + req.recCount + "/" + req.reqCount
                        + UiPalette.TAG_WHITE + " Đậu thần",
                    holder.beanFont
                );
                lbl.setWrap(true);
                lbl.setAlignment(Align.left);
                holder.beanRows.add(lbl).growX().left().padRight(10.0f);
                if (req.requesterId != myId) {
                    holder.beanRows.add(ClanUiHelper.makeBtn(gfx, "Cho đậu", (int) UiPalette.SIZE_BTN, new Runnable() {
                        @Override public void run() { ClanUiHelper.sendDonateBean(req.requesterId); }
                    })).size(146.0f, 46.0f);
                }
                holder.beanRows.row().padTop(4.0f);
            }
        }
        holder.beanCell.padBottom(shown > 0 ? 8.0f : 0.0f);
        holder.beanRows.invalidateHierarchy();
    }

    private static void rebuildChatIfChanged(final Holder holder) {
        String sig = computeChatSignature();
        if (sig.equals(holder.lastChatSig)) {
            return;
        }
        holder.lastChatSig = sig;
        holder.chatList.clearChildren();

        abh me = abh.aa();
        int myId = (me != null) ? me.a : -1;
        Array<ahk> chats = afz.s;
        int added = 0;
        if (chats != null && chats.size > 0) {
            for (int i = 0; i < chats.size; i++) {
                ahk item = chats.get(i);
                if (item == null) continue;
                item.d = true;
                String line;
                if (item.a <= 0) {
                    line = UiPalette.TAG_ICE + "[BANG HỘI] " + UiPalette.TAG_WHITE + escapeMarkup(item.c);
                } else if (item.a == myId) {
                    line = UiPalette.TAG_GREEN + escapeMarkup(item.b) + ": " + UiPalette.TAG_WHITE + escapeMarkup(item.c);
                } else {
                    line = UiPalette.TAG_GOLD + escapeMarkup(item.b) + ": " + UiPalette.TAG_WHITE + escapeMarkup(item.c);
                }
                addChatRow(holder, line);
                added++;
            }
        } else if (afz.cm != null && afz.cm.r != null && afz.cm.r.size > 0) {
            for (int i = afz.cm.r.size - 1; i >= 0; i--) {
                String n = afz.cm.r.get(i);
                if (n == null || n.isEmpty()) continue;
                addChatRow(holder, UiPalette.TAG_ICE + "[BANG HỘI] " + UiPalette.TAG_WHITE + escapeMarkup(n));
                added++;
            }
        }

        if (added == 0) {
            addChatRow(holder, UiPalette.TAG_UNLEARNED + "Chưa có tin nhắn bang hội. Hãy gửi lời chào anh em!");
        }

        holder.chatList.invalidateHierarchy();
        holder.chatScroll.layout();
        holder.chatScroll.setScrollPercentY(1.0f);
        if (Gdx.app != null) {
            Gdx.app.postRunnable(new Runnable() {
                @Override
                public void run() {
                    holder.chatScroll.layout();
                    holder.chatScroll.setScrollPercentY(1.0f);
                }
            });
        }
    }

    private static void addChatRow(Holder holder, String markup) {
        TextraLabel lbl = new TextraLabel(markup, holder.lineFont);
        lbl.setWrap(true);
        lbl.setAlignment(Align.left);
        holder.chatList.add(lbl).growX().left().padBottom(6.0f).row();
    }

    private static String computeChatSignature() {
        Array<ahk> chats = afz.s;
        if (chats != null && chats.size > 0) {
            ahk first = chats.get(0);
            ahk last = chats.get(chats.size - 1);
            return "S:" + chats.size
                + "|" + (first != null ? first.a + ":" + safeStr(first.c) : "")
                + "|" + (last != null ? last.a + ":" + safeStr(last.b) + ":" + safeStr(last.c) : "");
        }
        if (afz.cm != null && afz.cm.r != null && afz.cm.r.size > 0) {
            return "N:" + afz.cm.r.size + "|" + safeStr(afz.cm.r.get(0)) + "|" + safeStr(afz.cm.r.get(afz.cm.r.size - 1));
        }
        return "EMPTY";
    }

    private static String safeStr(String s) {
        return s != null ? s : "";
    }

    private static String escapeMarkup(String s) {
        if (s == null || s.isEmpty()) return "";
        if (s.indexOf('[') < 0) return s;
        return s.replace("[", "[[");
    }
}
