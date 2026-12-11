import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.ui.Button;
import com.badlogic.gdx.scenes.scene2d.ui.Cell;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.Value;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.SnapshotArray;
import com.github.tommyettinger.textra.TextraLabel;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Helper Tab Thông tin Bang hội (amw$b, <= 400 dòng):
 *  - Nâng cỡ chữ chuẩn 4 tầng (Tiêu đề 30pt, Tên bang 27pt, Thông tin & Kỹ năng 25pt, Tiêu đề kỹ năng 28pt, giãn dòng 1.38f).
 *  - Ẩn hoàn toàn dòng Điểm ngọc rồng Namec & nút Đổi kỹ năng; đổi nhãn sang Kinh nghiệm bang (cur / next hoặc MAX).
 *  - Cho phép cả Bang chủ (0) & Bang phó (1) bấm Mở kỹ năng (cmd=95 sub=15) & đổi Khẩu hiệu; cache toàn bộ refs Zero-GC 60 FPS.
 */
public final class ClanInfoUiHelper {
    private static final String[] SKILL_NAMES = { "TNSM & Vàng", "HP & KI tối đa", "Sức đánh", "Chí mạng", "Né đòn" };
    private static final int[][] SKILL_VALUES_BY_TIER = {
        { 0, 5, 10, 15 }, { 0, 10, 15, 25 }, { 0, 5, 10, 15 }, { 0, 2, 4, 6 }, { 0, 3, 6, 10 }
    };
    private static final int[] SKILL_REQ_CLAN_LV = { 1, 3, 5, 7, 10 };
    private static final int[] SKILL_REQ_FLAGS = { 1, 5, 10, 15, 30 };
    private static final long[] LEVEL_EXP_NEXT = { 0L, 500_000L, 2_000_000L, 6_000_000L, 15_000_000L, 35_000_000L, 80_000_000L, 180_000_000L, 400_000_000L, 1_000_000_000L };

    private static final class UiRefs {
        TextraLabel headerLbl, nameLbl, logoLbl, bodyLbl, skillTitleLbl, skillDescLbl;
        Table actionBar, skillActionBox;
        Button goldBtn, gemBtn, disbandBtn, leaveBtn, sloganBtn, unlockBtn, swapBtn;
        Field aaField, abField;
        int lastLogoId = -1, lastTier = -1, lastBuiltActionRole = Integer.MIN_VALUE;
        long lastSecRem = Long.MIN_VALUE;
    }

    private static final Map<Object, UiRefs> REFS = new WeakHashMap<Object, UiRefs>();

    private ClanInfoUiHelper() {}

    public static void decorateClanInfoTab(Object tabObj) {
        ClanUiHelper.syncClanSkillTemplates();
        if (!(tabObj instanceof aly)) return;
        aly tab = (aly) tabObj;
        acw gfx = ClanUiHelper.getGraphics(tab);
        if (gfx == null) return;

        UiRefs refs = new UiRefs();
        refs.headerLbl = asLabel(ClanUiHelper.getField(tabObj, "e"));
        refs.nameLbl = asLabel(ClanUiHelper.getField(tabObj, "f"));
        refs.logoLbl = asLabel(ClanUiHelper.getField(tabObj, "g"));
        refs.bodyLbl = asLabel(ClanUiHelper.getField(tabObj, "i"));
        refs.actionBar = asTable(ClanUiHelper.getField(tabObj, "l"));
        refs.goldBtn = asButton(ClanUiHelper.getField(tabObj, "m"));
        refs.gemBtn = asButton(ClanUiHelper.getField(tabObj, "n"));
        refs.disbandBtn = asButton(ClanUiHelper.getField(tabObj, "o"));
        refs.leaveBtn = asButton(ClanUiHelper.getField(tabObj, "p"));
        refs.sloganBtn = asButton(ClanUiHelper.getField(tabObj, "q"));
        refs.skillActionBox = asTable(ClanUiHelper.getField(tabObj, "s"));
        refs.skillDescLbl = asLabel(ClanUiHelper.getField(tabObj, "v"));
        refs.unlockBtn = asButton(ClanUiHelper.getField(tabObj, "w"));
        refs.swapBtn = asButton(ClanUiHelper.getField(tabObj, "z"));
        refs.aaField = findDeclaredField(tabObj.getClass(), "aa");
        refs.abField = findDeclaredField(tabObj.getClass(), "ab");

        if (refs.headerLbl != null) {
            refs.headerLbl.setFont(aeh.a(aeh.g, (int) UiPalette.SIZE_TITLE, 1.32f), true);
            refs.headerLbl.setText(UiPalette.TAG_GOLD + "Thông tin bang hội");
            refs.headerLbl.setAlignment(Align.left);
            unlockLabelCellHeight(refs.headerLbl, 40.0f, 6.0f);
        }
        if (refs.nameLbl != null) {
            refs.nameLbl.setFont(aeh.a(aeh.g, 27, 1.35f), true);
            refs.nameLbl.setAlignment(Align.left);
        }
        if (refs.logoLbl != null) {
            refs.logoLbl.setFont(aeh.a(aeh.g, 25, 1.35f), true);
            refs.logoLbl.setAlignment(Align.left);
            unlockLabelCellHeight(refs.logoLbl, 38.0f, 6.0f);
        }
        if (refs.bodyLbl != null) {
            refs.bodyLbl.setFont(aeh.a(aeh.g, 25, 1.38f), true);
            refs.bodyLbl.setAlignment(Align.left);
        }
        if (refs.swapBtn != null) refs.swapBtn.setVisible(false);
        if (refs.skillDescLbl != null) {
            refs.skillDescLbl.setFont(aeh.a(aeh.g, 25, 1.38f), true);
            refs.skillDescLbl.setAlignment(Align.left);
            if (refs.skillDescLbl.getParent() instanceof Table) {
                Table vParent = (Table) refs.skillDescLbl.getParent();
                vParent.clearChildren();
                vParent.top().left();
                TextraLabel skillTitleLbl = new TextraLabel("", aeh.a(aeh.g, 28, 1.32f));
                skillTitleLbl.setWrap(true);
                skillTitleLbl.setAlignment(Align.left);
                vParent.add(skillTitleLbl).growX().left().padBottom(6.0f).row();
                vParent.add(refs.skillDescLbl).growX().top().left().padBottom(10.0f);
                refs.skillTitleLbl = skillTitleLbl;
            }
        }
        REFS.put(tabObj, refs);

        tab.row();
        tab.add(ClanUiHelper.makeBtn(gfx, "Cửa hàng bang", (int) UiPalette.SIZE_BTN, new Runnable() {
            @Override public void run() { adz.a().s(); }
        })).colspan(2).size(240.0f, 52.0f).center().padTop(4.0f).padBottom(4.0f);

        if (afz.cm != null) refreshClanInfoTab(tabObj);
    }

    public static void updateLogoValidity(Object tabObj) {
        afd clan = afz.cm;
        if (clan == null || tabObj == null) return;
        UiRefs refs = REFS.get(tabObj);
        if (refs == null || refs.logoLbl == null) return;

        int logoId = (clan.j != null) ? clan.j.a : 1;
        int tier = resolveIconTier(logoId);
        long secRem = (clan.k == -1L) ? -1L : Math.max(0L, (clan.k - System.currentTimeMillis()) / 1000L);
        if (refs.lastLogoId == logoId && refs.lastTier == tier && refs.lastSecRem == secRem) return;
        refs.lastLogoId = logoId;
        refs.lastTier = tier;
        refs.lastSecRem = secRem;
        String logoName = (clan.j != null && clan.j.b != null && !clan.j.b.isEmpty()) ? clan.j.b : resolveIconName(logoId);
        String remText = (clan.k == -1L)
            ? (UiPalette.TAG_GREEN + "Vĩnh viễn")
            : (UiPalette.TAG_GOLD + ava.a(System.currentTimeMillis(), clan.k));
        refs.logoLbl.setText(
            UiPalette.TAG_WHITE + "Biểu tượng: " + UiPalette.TAG_GOLD + escapeMarkup(logoName)
                + " (Bậc " + tier + ")" + UiPalette.TAG_WHITE + " · " + remText
        );
    }

    public static void refreshClanInfoTab(Object tabObj) {
        ClanUiHelper.syncClanSkillTemplates();
        afd clan = afz.cm;
        if (clan == null || tabObj == null) return;

        UiRefs refs = REFS.get(tabObj);
        if (refs == null) return;
        refs.lastLogoId = -1;
        updateLogoValidity(tabObj);
        syncActionBarByRole(refs, ClanUiHelper.getMyClanRole());

        if (refs.headerLbl != null) refs.headerLbl.setText(UiPalette.TAG_GOLD + "Thông tin bang hội");
        if (refs.nameLbl != null) refs.nameLbl.setText(UiPalette.TAG_GOLD + "Tên bang: " + UiPalette.TAG_WHITE + escapeMarkup(safe(clan.c)));

        if (refs.bodyLbl != null) {
            StringBuilder sb = new StringBuilder(220);
            String slogan = safe(clan.d).trim();
            sb.append(UiPalette.TAG_WHITE).append("Khẩu hiệu: ").append(slogan.isEmpty() ? "(Chưa có)" : escapeMarkup(slogan));
            sb.append('\n').append(UiPalette.TAG_WHITE).append("Cấp độ: ").append(UiPalette.TAG_GOLD).append(clan.e);
            if (clan.e >= 10) sb.append(' ').append(UiPalette.TAG_GREEN).append("(MAX)");
            int memCount = (clan.h != null) ? clan.h.size : 0;
            sb.append('\n').append(UiPalette.TAG_WHITE).append("Thành viên: ").append(UiPalette.TAG_GOLD).append(memCount).append('/').append(Math.max(10, clan.f));
            sb.append('\n').append(UiPalette.TAG_WHITE).append("Kinh nghiệm bang: ").append(UiPalette.TAG_GOLD).append(HudTextUtil.formatDots(clan.p));
            if (clan.e >= 10) {
                sb.append(' ').append(UiPalette.TAG_GREEN).append("(MAX)");
            } else {
                long nextExp = (clan.e >= 1 && clan.e < LEVEL_EXP_NEXT.length) ? LEVEL_EXP_NEXT[clan.e] : 1_000_000_000L;
                sb.append(UiPalette.TAG_WHITE).append(" / ").append(UiPalette.TAG_GOLD).append(HudTextUtil.formatDots(nextExp));
            }
            if (clan.m != null && clan.m.length > 0) {
                sb.append("\n\n").append(UiPalette.TAG_GOLD).append("Chỉ số bang đang kích hoạt:");
                for (int i = 0; i < clan.m.length; i++) {
                    agi st = clan.m[i];
                    if (st == null) continue;
                    String optStr = UiPalette.normalizeMarkupTags(st.a());
                    if (optStr != null && !optStr.isEmpty()) sb.append('\n').append(UiPalette.TAG_WHITE).append(optStr);
                }
            }
            refs.bodyLbl.setText(sb.toString());
        }
        refreshSkillDetail(tabObj);
    }

    public static void refreshSkillDetail(Object tabObj) {
        afd clan = afz.cm;
        if (clan == null || tabObj == null) return;
        UiRefs refs = REFS.get(tabObj);
        if (refs == null) return;

        afi selSkill = readSelectedSkill(refs, tabObj);
        if (selSkill != null) {
            int selSid = (selSkill.a != null) ? selSkill.a.a : -1;
            afi matched = null;
            if (selSid > 0 && clan.q != null) {
                for (int i = 0; i < clan.q.size; i++) {
                    afi it = clan.q.get(i);
                    if (it != null && it.a != null && it.a.a == selSid) { matched = it; break; }
                }
            }
            if (matched == null) {
                selSkill = null;
                clearSelectedSkill(refs, tabObj);
            } else {
                selSkill = matched;
            }
        }

        if (refs.swapBtn != null) refs.swapBtn.setVisible(false);
        if (refs.skillActionBox != null) {
            refs.skillActionBox.clear();
            int role = ClanUiHelper.getMyClanRole();
            boolean canUnlock = clan.t && (role == 0 || role == 1) && refs.unlockBtn != null;
            if (canUnlock) {
                refs.unlockBtn.setVisible(true);
                refs.skillActionBox.add(refs.unlockBtn).size(196.0f, 52.0f).expandX().right();
            } else if (refs.unlockBtn != null) {
                refs.unlockBtn.setVisible(false);
            }
        }

        int logoId = (clan.j != null) ? clan.j.a : 1;
        int iconTier = resolveIconTier(logoId);
        int unlocked = (clan.q != null) ? clan.q.size : 0;
        TextraLabel titleLbl = refs.skillTitleLbl;
        TextraLabel skillDescLbl = refs.skillDescLbl;

        if (selSkill == null) {
            if (titleLbl != null) titleLbl.setText(UiPalette.TAG_GOLD + "Mở kỹ năng bang (" + unlocked + "/5)");
            if (skillDescLbl != null) skillDescLbl.setText(buildNextSkillBody(clan, iconTier, unlocked));
            return;
        }

        int sid = (selSkill.a != null) ? selSkill.a.a : 1;
        int slot = sid - 1;
        String sname = (selSkill.a != null && selSkill.a.b != null) ? selSkill.a.b : ("Kỹ năng #" + sid);
        String sdesc = (selSkill.a != null && selSkill.a.d != null) ? selSkill.a.d : "";
        if (titleLbl != null) titleLbl.setText(UiPalette.TAG_GOLD + escapeMarkup(sname));
        if (skillDescLbl != null) {
            StringBuilder sb = new StringBuilder(200);
            if (slot >= 0 && slot < SKILL_VALUES_BY_TIER.length) {
                int val = SKILL_VALUES_BY_TIER[slot][iconTier];
                sb.append(UiPalette.TAG_WHITE).append("Hiệu lực hiện tại (Bậc ").append(iconTier).append("): ")
                  .append(UiPalette.TAG_GOLD).append('+').append(val).append('%').append('\n');
            }
            sb.append(UiPalette.TAG_WHITE).append(ExtendedEquipTooltipHelper.highlightDescStatNumbers(sdesc));
            if (clan.t && unlocked < SKILL_NAMES.length) {
                int reqLv = SKILL_REQ_CLAN_LV[unlocked];
                int reqFlags = SKILL_REQ_FLAGS[unlocked];
                boolean lvOk = clan.e >= reqLv;
                sb.append("\n\n").append(UiPalette.TAG_ICE).append("Ô tiếp theo (").append(unlocked + 1).append("/5): ")
                  .append(UiPalette.TAG_GOLD).append(SKILL_NAMES[unlocked])
                  .append('\n').append(lvOk ? UiPalette.TAG_WHITE : UiPalette.TAG_RED).append("Cần Bang Lv.")
                  .append(lvOk ? UiPalette.TAG_GOLD : UiPalette.TAG_RED).append(reqLv)
                  .append(UiPalette.TAG_WHITE).append(" + ").append(UiPalette.TAG_GOLD).append(reqFlags)
                  .append(UiPalette.TAG_WHITE).append(" Cờ lệnh bang (#247)");
            } else {
                sb.append("\n\n").append(UiPalette.TAG_GREEN).append("Đã khai mở toàn bộ 5/5 kỹ năng bang!");
            }
            skillDescLbl.setText(sb.toString());
        }
    }

    private static String buildNextSkillBody(afd clan, int iconTier, int unlocked) {
        if (!clan.t || unlocked >= SKILL_NAMES.length) {
            return UiPalette.TAG_GREEN + "Đã khai mở toàn bộ 5/5 kỹ năng bang!";
        }
        int val = SKILL_VALUES_BY_TIER[unlocked][iconTier];
        int reqLv = SKILL_REQ_CLAN_LV[unlocked];
        int reqFlags = SKILL_REQ_FLAGS[unlocked];
        boolean lvOk = clan.e >= reqLv;
        StringBuilder sb = new StringBuilder(220);
        sb.append(UiPalette.TAG_WHITE).append("Kỹ năng kế tiếp: ")
          .append(UiPalette.TAG_GOLD).append(SKILL_NAMES[unlocked]).append(" (+").append(val).append("%)");
        sb.append('\n').append(UiPalette.TAG_WHITE).append("Sức mạnh theo Biểu tượng Bậc ")
          .append(iconTier).append(": ").append(UiPalette.TAG_GOLD).append('+').append(val).append('%');
        sb.append('\n').append(lvOk ? UiPalette.TAG_WHITE : UiPalette.TAG_RED).append("Yêu cầu: ")
          .append(lvOk ? UiPalette.TAG_GOLD : UiPalette.TAG_RED).append("Bang Lv.").append(reqLv)
          .append(UiPalette.TAG_WHITE).append(" + ").append(UiPalette.TAG_GOLD).append(reqFlags)
          .append(UiPalette.TAG_WHITE).append(" Cờ lệnh bang (#247)");
        sb.append("\n\n").append(UiPalette.TAG_ICE)
          .append("Trừ Cờ #247 từ Rương bang trước, thiếu mới lấy thêm ở Hành trang.");
        int role = ClanUiHelper.getMyClanRole();
        if (role != 0 && role != 1) {
            sb.append('\n').append(UiPalette.TAG_RED).append("Chỉ Bang chủ hoặc Bang phó mới có quyền mở.");
        }
        return sb.toString();
    }

    private static int resolveIconTier(int iconId) {
        if (iconId == 2 || iconId == 4 || iconId == 7) return 3;
        return (iconId == 3 || iconId == 5) ? 2 : 1;
    }

    private static String resolveIconName(int iconId) {
        switch (iconId) {
            case 2: return "Porunga";
            case 3: return "Hirudegarn";
            case 4: return "Cell Max";
            case 5: return "Oozaru";
            case 6: return "Cỏ 4 lá";
            case 7: return "BA";
            default: return "Mầm xanh";
        }
    }

    @SuppressWarnings({"rawtypes"})
    private static void unlockLabelCellHeight(TextraLabel lbl, float minH, float padBottom) {
        if (lbl == null || !(lbl.getParent() instanceof Table)) return;
        Table parent = (Table) lbl.getParent();
        Cell cell = parent.getCell(lbl);
        if (cell != null) {
            cell.height(Value.prefHeight).minHeight(minH).padBottom(padBottom);
            parent.invalidateHierarchy();
        }
    }

    private static void syncActionBarByRole(UiRefs refs, int myRole) {
        if (refs == null || refs.actionBar == null) return;
        if (refs.lastBuiltActionRole == myRole && actionBarMatchesRole(refs, myRole)) return;
        if (!actionBarMatchesRole(refs, myRole)) {
            refs.actionBar.clear();
            addActionBtn(refs.actionBar, refs.goldBtn);
            addActionBtn(refs.actionBar, refs.gemBtn);
            if (myRole == 0) {
                addActionBtn(refs.actionBar, refs.sloganBtn);
                addActionBtn(refs.actionBar, refs.disbandBtn);
            } else if (myRole == 1) {
                addActionBtn(refs.actionBar, refs.sloganBtn);
                addActionBtn(refs.actionBar, refs.leaveBtn);
            } else {
                addActionBtn(refs.actionBar, refs.leaveBtn);
            }
        }
        refs.lastBuiltActionRole = myRole;
    }

    private static boolean actionBarMatchesRole(UiRefs refs, int myRole) {
        SnapshotArray<Actor> ch = refs.actionBar.getChildren();
        if (myRole == 0) return ch.size == 4 && ch.get(0) == refs.goldBtn && ch.get(1) == refs.gemBtn && ch.get(2) == refs.sloganBtn && ch.get(3) == refs.disbandBtn;
        if (myRole == 1) return ch.size == 4 && ch.get(0) == refs.goldBtn && ch.get(1) == refs.gemBtn && ch.get(2) == refs.sloganBtn && ch.get(3) == refs.leaveBtn;
        return ch.size == 3 && ch.get(0) == refs.goldBtn && ch.get(1) == refs.gemBtn && ch.get(2) == refs.leaveBtn;
    }

    private static void addActionBtn(Table bar, Button btn) {
        if (btn != null) bar.add(btn).size(130.0f, 50.0f).expandX().uniform().center();
    }

    private static Field findDeclaredField(Class<?> cls, String name) {
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            try { Field f = c.getDeclaredField(name); f.setAccessible(true); return f; }
            catch (NoSuchFieldException ignored) {}
        }
        return null;
    }

    private static afi readSelectedSkill(UiRefs refs, Object tabObj) {
        if (refs.aaField == null) return null;
        try { Object v = refs.aaField.get(tabObj); return (v instanceof afi) ? (afi) v : null; }
        catch (Throwable ignored) { return null; }
    }

    private static void clearSelectedSkill(UiRefs refs, Object tabObj) {
        try {
            if (refs.aaField != null) refs.aaField.set(tabObj, null);
            if (refs.abField != null) refs.abField.setInt(tabObj, -1);
        } catch (Throwable ignored) {}
    }

    private static TextraLabel asLabel(Object o) { return (o instanceof TextraLabel) ? (TextraLabel) o : null; }
    private static Button asButton(Object o) { return (o instanceof Button) ? (Button) o : null; }
    private static Table asTable(Object o) { return (o instanceof Table) ? (Table) o : null; }
    private static String safe(String s) { return s != null ? s : ""; }
    private static String escapeMarkup(String s) {
        if (s == null || s.isEmpty()) return "";
        return (s.indexOf('[') < 0) ? s : s.replace("[", "[[");
    }
}
