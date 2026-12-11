import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Array;
import com.github.tommyettinger.textra.Font;
import com.github.tommyettinger.textra.TextraLabel;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Helper giao diện & giao thức Bang hội Client (<= 400 dòng):
 *  - Đồng bộ 5 Kỹ năng Bang khớp Server (TNSM, HP, KI, SĐ, Vàng rơi).
 *  - Nút Cất đồ vào rương (cmd=95 sub=21), Cửa hàng bang (adz.s), Xin đậu / Cho đậu (sub=23/24/29).
 *  - Menu thành viên (phong Tài chủ / Kim chủ / Công thần sub=25), Hủy đơn (sub=27), Mời vào bang (sub=12).
 */
public final class ClanUiHelper {
    public static final class BeanReq {
        public final int reqId, requesterId, reqCount, recCount;
        public final String requesterName;
        public final long expiresAtMs;

        public BeanReq(int reqId, int requesterId, String requesterName, int reqCount, int recCount, long expiresAtMs) {
            this.reqId = reqId;
            this.requesterId = requesterId;
            this.requesterName = requesterName != null ? requesterName : "";
            this.reqCount = reqCount;
            this.recCount = recCount;
            this.expiresAtMs = expiresAtMs;
        }
    }

    private static final class NoticeHolder {
        final Table beanRows;
        int lastVer = -1;
        NoticeHolder(Table beanRows) { this.beanRows = beanRows; }
    }

    private static final String[] SKILL_NAMES = {
        "Tăng TNSM đánh quái", "Tăng HP tối đa", "Tăng KI tối đa", "Tăng Sức đánh", "Tăng Vàng rơi"
    };
    private static final String[] SKILL_DESCS = {
        "Tăng +5/10/15/20% TNSM khi đánh quái và Boss",
        "Tăng +3/6/9/12% HP tối đa cho toàn thành viên bang",
        "Tăng +3/6/9/12% KI tối đa cho toàn thành viên bang",
        "Tăng +3/5/8/10% Sức đánh cho toàn thành viên bang",
        "Tăng +5/10/15/20% Vàng rơi khi hạ quái và Boss"
    };

    public static final Array<BeanReq> BEAN_REQUESTS = new Array<BeanReq>();
    private static volatile int beanListVersion = 0;
    private static final Map<Object, NoticeHolder> NOTICE_HOLDERS = new WeakHashMap<Object, NoticeHolder>();
    private static final Map<String, Field> FIELD_CACHE = new HashMap<String, Field>();

    private ClanUiHelper() {}

    public static void onOpenClanTab() {
        syncClanSkillTemplates();
        sendCmd95Sub(29);
        adz.a().bg();
    }

    public static void syncClanSkillTemplates() {
        for (int i = 0; i < SKILL_NAMES.length; i++) {
            int id = i + 1;
            afj t = afj.a(id);
            if (t != null) {
                t.b = SKILL_NAMES[i];
                t.d = SKILL_DESCS[i];
                if (t.c <= 0) t.c = 14220 + i;
            } else {
                afj.a(new afj(id, SKILL_NAMES[i], 14220 + i, SKILL_DESCS[i]));
            }
        }
    }

    public static void handleCmd95Extra(final ajx screen, int sub, aee msg) {
        syncClanSkillTemplates();
        if (sub != 29 || msg == null) return;
        try {
            int n = msg.c() & 0xFF;
            synchronized (BEAN_REQUESTS) {
                BEAN_REQUESTS.clear();
                for (int i = 0; i < n; i++) {
                    BEAN_REQUESTS.add(new BeanReq(
                        msg.e(), msg.e(), msg.j(), msg.c() & 0xFF, msg.c() & 0xFF, msg.f()
                    ));
                }
                beanListVersion++;
            }
            if (Gdx.app != null) {
                Gdx.app.postRunnable(new Runnable() {
                    @Override public void run() {
                        if (screen != null && screen.k() != null) screen.k().az();
                    }
                });
            }
        } catch (Throwable ignored) {}
    }

    public static boolean canInviteToMyClan(int targetId) {
        if (afz.cm == null || targetId <= 0 || targetId >= 100_000) return false;
        if (afz.cm.a(targetId) != null) return false;
        int role = getMyClanRole();
        return role == 0 || role == 1;
    }

    private static int getMyClanRole() {
        abh me = abh.aa();
        if (me == null) return -1;
        if (afz.cm != null) {
            afg mem = afz.cm.a(me.a);
            if (mem != null) return mem.a;
        }
        return (me.aq != null) ? me.aq.k : -1;
    }

    public static void sendCmd95Sub(int sub) {
        try {
            aee pkt = new aee(95);
            pkt.b(sub);
            adz.a().b().a(pkt);
            pkt.r();
        } catch (Throwable ignored) {}
    }

    private static void sendCmd95SubInt(int sub, int val) {
        try {
            aee pkt = new aee(95);
            pkt.b(sub);
            pkt.d(val);
            adz.a().b().a(pkt);
            pkt.r();
        } catch (Throwable ignored) {}
    }

    public static void sendDepositChestPicker() { sendCmd95Sub(21); }
    public static void sendRequestBean() { sendCmd95Sub(23); }
    public static void sendDonateBean(int requesterId) { sendCmd95SubInt(24, requesterId); }
    public static void sendCancelJoinRequest(int clanId) { sendCmd95SubInt(27, clanId); }

    public static void sendSetSpecialRole(int targetPid, byte spRole) {
        try {
            aee pkt = new aee(95);
            pkt.b(25);
            pkt.d(targetPid);
            pkt.b(spRole);
            adz.a().b().a(pkt);
            pkt.r();
        } catch (Throwable ignored) {}
    }

    private static alg makeBtn(acw gfx, String text, int size, final Runnable action) {
        alg btn = new alg(gfx, aeh.g, size, text);
        btn.addListener(new ClickListener() {
            @Override public void clicked(InputEvent event, float x, float y) { action.run(); }
        });
        return btn;
    }

    public static void decorateChestTab(Object tabObj) {
        if (!(tabObj instanceof aly)) return;
        aly tab = (aly) tabObj;
        acw gfx = getGraphics(tab);
        if (gfx == null) return;
        Table bar = new Table();
        bar.add(makeBtn(gfx, "Cất đồ", (int) UiPalette.SIZE_BTN, new Runnable() {
            @Override public void run() { sendDepositChestPicker(); }
        })).size(180.0f, 54.0f).padRight(14.0f);
        bar.add(makeBtn(gfx, "Cửa hàng", (int) UiPalette.SIZE_BTN, new Runnable() {
            @Override public void run() { adz.a().s(); }
        })).size(180.0f, 54.0f);
        tab.row();
        tab.add(bar).center().padTop(6.0f).padBottom(6.0f);
    }

    public static void decorateClanInfoTab(Object tabObj) {
        syncClanSkillTemplates();
        if (!(tabObj instanceof aly)) return;
        aly tab = (aly) tabObj;
        acw gfx = getGraphics(tab);
        if (gfx == null) return;
        tab.row();
        tab.add(makeBtn(gfx, "Cửa hàng bang", (int) UiPalette.SIZE_BTN, new Runnable() {
            @Override public void run() { adz.a().s(); }
        })).colspan(2).size(230.0f, 52.0f).center().padTop(4.0f).padBottom(4.0f);
    }

    public static void decorateNoticeTab(Object tabObj) {
        if (!(tabObj instanceof aly)) return;
        aly tab = (aly) tabObj;
        acw gfx = getGraphics(tab);
        Table contentTbl = (Table) getField(tabObj, "a");
        TextraLabel noticeLbl = (TextraLabel) getField(tabObj, "b");
        if (gfx == null || contentTbl == null || noticeLbl == null) return;

        noticeLbl.setFont(aeh.a(aeh.g, (int) UiPalette.SIZE_DESC, 1.35f), true);
        noticeLbl.setAlignment(Align.topLeft);

        Table bar = new Table();
        bar.add(makeBtn(gfx, "Xin đậu", (int) UiPalette.SIZE_BTN, new Runnable() {
            @Override public void run() { sendRequestBean(); }
        })).size(170.0f, 52.0f).padRight(12.0f);
        bar.add(makeBtn(gfx, "Làm mới", (int) UiPalette.SIZE_BTN, new Runnable() {
            @Override public void run() { sendCmd95Sub(29); }
        })).size(170.0f, 52.0f);

        Table beanRows = new Table().top().left();
        TextraLabel logTitle = new TextraLabel(UiPalette.TAG_GOLD + "Nhật ký thông báo bang", aeh.a(aeh.g, (int) UiPalette.SIZE_TITLE, 1.32f));
        logTitle.setAlignment(Align.left);

        contentTbl.clearChildren();
        contentTbl.add(bar).left().padBottom(10.0f).row();
        contentTbl.add(beanRows).growX().left().padBottom(10.0f).row();
        contentTbl.add(logTitle).growX().left().padBottom(6.0f).row();
        contentTbl.add(noticeLbl).grow().left();

        NoticeHolder holder = new NoticeHolder(beanRows);
        NOTICE_HOLDERS.put(tabObj, holder);
        rebuildBeanRows(holder, gfx);
    }

    public static void refreshNoticeTab(Object tabObj) {
        NoticeHolder holder = NOTICE_HOLDERS.get(tabObj);
        if (holder == null || holder.lastVer == beanListVersion) return;
        acw gfx = (tabObj instanceof aly) ? getGraphics((aly) tabObj) : null;
        if (gfx != null) rebuildBeanRows(holder, gfx);
    }

    private static void rebuildBeanRows(NoticeHolder holder, acw gfx) {
        holder.beanRows.clearChildren();
        holder.lastVer = beanListVersion;
        abh me = abh.aa();
        int myId = (me != null) ? me.a : -1;
        long now = System.currentTimeMillis();
        int shown = 0;
        Font descFont = aeh.a(aeh.g, (int) UiPalette.SIZE_DESC, 1.35f);
        synchronized (BEAN_REQUESTS) {
            for (int i = 0; i < BEAN_REQUESTS.size; i++) {
                final BeanReq req = BEAN_REQUESTS.get(i);
                if (req == null || req.recCount >= req.reqCount) continue;
                if (req.expiresAtMs > 0L && now >= req.expiresAtMs) continue;
                shown++;
                TextraLabel lbl = new TextraLabel(
                    UiPalette.TAG_WHITE + "- " + req.requesterName + " xin "
                        + UiPalette.TAG_GOLD + req.recCount + "/" + req.reqCount
                        + UiPalette.TAG_WHITE + " Đậu thần",
                    descFont
                );
                lbl.setWrap(true);
                lbl.setAlignment(Align.left);
                holder.beanRows.add(lbl).growX().left().padRight(10.0f);
                if (req.requesterId != myId) {
                    holder.beanRows.add(makeBtn(gfx, "Cho đậu", (int) UiPalette.SIZE_BTN, new Runnable() {
                        @Override public void run() { sendDonateBean(req.requesterId); }
                    })).size(145.0f, 48.0f);
                }
                holder.beanRows.row().padTop(6.0f);
            }
        }
        if (shown == 0) {
            TextraLabel empty = new TextraLabel(UiPalette.TAG_UNLEARNED + "Chưa có yêu cầu xin đậu nào", descFont);
            empty.setAlignment(Align.left);
            holder.beanRows.add(empty).left();
        }
    }

    public static void decorateNoClanTab(Object tabObj) {
        TextraLabel titleLbl = (TextraLabel) getField(tabObj, "a");
        TextraLabel reqLbl = (TextraLabel) getField(tabObj, "b");
        if (titleLbl != null) {
            titleLbl.setFont(aeh.a(aeh.g, (int) UiPalette.SIZE_TITLE_LG, 1.32f), true);
            titleLbl.setText(UiPalette.TAG_GOLD + "Tạo bang hội");
            titleLbl.setAlignment(Align.center);
        }
        if (reqLbl != null) {
            reqLbl.setFont(aeh.a(aeh.g, (int) UiPalette.SIZE_DESC, 1.35f), true);
            reqLbl.setText(UiPalette.TAG_RED + "Yêu cầu: cần 1 Cờ lệnh bang (#247)");
            reqLbl.setAlignment(Align.center);
        }
    }

    public static void onClickClanChestSlot(all slot) {
        if (slot == null) return;
        agh item = slot.a();
        if (item == null || item.b() || item.c == null) return;
        int role = getMyClanRole();
        if (item.c.b == 40) {
            if (role == 0) atq.a().a(atq.bj, (Actor) slot, item, amc.ATQ_MODE_C, atq.bj, atq.m);
            else atq.a().a((Actor) slot, item, amc.ATQ_MODE_C, atq.m);
            return;
        }
        if (role == 0 || role == 1) atq.a().a(atq.bj, (Actor) slot, item, amc.ATQ_MODE_C, atq.bi, atq.bj);
        else atq.a().a((Actor) slot, item, amc.ATQ_MODE_C, atq.m);
    }

    public static void onClickClanMember(amn row, float x, float y) {
        if (row == null || row.a() == null) return;
        final afg mem = row.a();
        abh me = abh.aa();
        if (me != null && me.a == mem.c) return;
        ye ui = SocialActionPopupHelper.getCanvas();
        if (ui == null || ui.m == null) return;

        Array<atu.a> menu = new Array<atu.a>();
        menu.add(atu.h.a(Integer.valueOf(mem.c)));
        menu.add(atu.g.a(Integer.valueOf(mem.c)));
        menu.add((SocialActionPopupHelper.isFriend(mem.c) ? atu.i : atu.b).a(Integer.valueOf(mem.c)));

        int myRole = getMyClanRole();
        if (myRole == 0) {
            if (mem.a == 2) menu.add(atu.m.a(Integer.valueOf(mem.c)));
            else if (mem.a == 1) menu.add(atu.n.a(Integer.valueOf(mem.c)));
            addSpecialRoleOption(menu, ui.m, "Phong Tài chủ", mem.c, (byte) 0);
            addSpecialRoleOption(menu, ui.m, "Phong Kim chủ", mem.c, (byte) 1);
            addSpecialRoleOption(menu, ui.m, "Phong Công thần", mem.c, (byte) 2);
            if (mem.b >= 0) addSpecialRoleOption(menu, ui.m, "Bỏ chức danh", mem.c, (byte) -1);
            menu.add(atu.o.a(Integer.valueOf(mem.c)));
            menu.add(atu.p.a(Integer.valueOf(mem.c)));
        } else if (myRole == 1 && mem.a == 2) {
            menu.add(atu.p.a(Integer.valueOf(mem.c)));
        }
        showClampedPopup((Actor) row, x, menu);
    }

    private static void addSpecialRoleOption(Array<atu.a> menu, acw gfx, String label, final int targetId, final byte spRole) {
        menu.add(new atu.a(gfx, label, new atu.b() {
            @Override public void a(Object arg) { sendSetSpecialRole(targetId, spRole); }
        }));
    }

    public static void onClickClanListRow(final amv listTab, final amr row, float x, float y) {
        if (row == null || row.a() == null) return;
        final afd clan = row.a();
        ye ui = SocialActionPopupHelper.getCanvas();
        if (ui == null || ui.m == null) return;

        Array<atu.a> menu = new Array<atu.a>();
        if (afz.cm == null) {
            menu.add(atu.k.a(Integer.valueOf(clan.a)));
            menu.add(new atu.a(ui.m, "Hủy đơn xin vào", new atu.b() {
                @Override public void a(Object arg) { sendCancelJoinRequest(clan.a); }
            }));
        }
        menu.add(new atu.a(ui.m, "Thông tin bang hội", new atu.b() {
            @Override public void a(Object arg) {
                if (listTab != null) {
                    amu parent = (amu) getField(listTab, "a");
                    if (parent != null) { parent.a().a(clan); parent.a(1); }
                }
            }
        }));
        showClampedPopup((Actor) row, x, menu);
    }

    private static void showClampedPopup(Actor anchor, float x, Array<atu.a> menu) {
        atu popup = atu.a();
        popup.a(anchor, x, 0.0f, menu);
        float maxW = Math.max(16.0f, (float) ye.i - popup.getWidth() - 16.0f);
        float maxH = Math.max(16.0f, (float) ye.j - popup.getHeight() - 16.0f);
        popup.setPosition(Math.max(16.0f, Math.min(maxW, popup.getX())), Math.max(16.0f, Math.min(maxH, popup.getY())));
    }

    private static acw getGraphics(aly tab) {
        Object g = getField(tab, "h");
        return (g instanceof acw) ? (acw) g : null;
    }

    private static Object getField(Object obj, String name) {
        if (obj == null) return null;
        Class<?> c = obj.getClass();
        while (c != null && c != Object.class) {
            String key = c.getName() + "#" + name;
            Field f = FIELD_CACHE.get(key);
            if (f == null) {
                try {
                    f = c.getDeclaredField(name);
                    f.setAccessible(true);
                    FIELD_CACHE.put(key, f);
                } catch (NoSuchFieldException ignored) { c = c.getSuperclass(); continue; }
            }
            try { return f.get(obj); } catch (Throwable ignored) { return null; }
        }
        return null;
    }
}
