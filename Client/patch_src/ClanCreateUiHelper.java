import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.ButtonGroup;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Align;
import com.github.tommyettinger.textra.Font;
import com.github.tommyettinger.textra.TextraLabel;

/**
 * Màn Tạo Bang Hội mới (<= 320 dòng, Zero-GC draw):
 *  - Bước 1: Chọn trực tiếp 1 trong 7 Biểu tượng Bang (3 Bậc: 100 / 300 / 800 Ngọc), không cần #247.
 *  - Bước 2: Hiện thông tin Bậc Icon đang chọn & tóm tắt sức mạnh 5 Kỹ năng Bang ở bậc này.
 *  - Bước 3: Ô nhập tên bang (apr 26pt, 3-16 ký tự) + nút cam Tạo bang gửi cmd=95 sub=0 (name, iconId).
 */
public final class ClanCreateUiHelper {
    private static final int[] ICON_IDS = { 1, 6, 5, 3, 2, 4, 7 };
    private static final String[] ICON_NAMES = {
        "Mầm xanh", "Cỏ 4 lá", "Oozaru", "Hirudegarn", "Porunga", "Cell Max", "BA"
    };
    private static final int[] ICON_TIERS = { 1, 1, 2, 2, 3, 3, 3 };
    private static final int[] ICON_PRICES = { 100, 100, 300, 300, 800, 800, 800 };
    private static final int[] ICON_FALLBACK_SPRITES = {
        440302, 440314, 440301, 440299, 440298, 440300, 440313
    };
    private static final String[] TIER_DESC = { "", "Thường", "Hiếm", "Thần Thoại" };
    private static final int[][] TIER_SKILL_VALUES = {
        { 0, 0, 0, 0, 0 },
        { 5, 10, 5, 2, 3 },
        { 10, 15, 10, 4, 6 },
        { 15, 25, 15, 6, 10 }
    };
    private static acy slotNormalPatch, slotSelectedPatch, infoCardPatch;

    private ClanCreateUiHelper() {}

    static acy getSlotNormalPatch() { if (slotNormalPatch == null) slotNormalPatch = acy.a("mainimg/45", 12); return slotNormalPatch; }
    static acy getSlotSelectedPatch() { if (slotSelectedPatch == null) slotSelectedPatch = acy.a("mainimg/47", 12); return slotSelectedPatch; }
    static acy getInfoCardPatch() { if (infoCardPatch == null) infoCardPatch = acy.a("mainimg/119", 15); return infoCardPatch; }

    static int resolveIconSpriteId(int iconId, int fallbackSprite) {
        aff logo = aff.a(iconId);
        return (logo != null && logo.d != null && logo.d.length > 0 && logo.d[0] > 0) ? logo.d[0] : fallbackSprite;
    }

    private static final class CreateState {
        int selectedIdx = 0;
        TextraLabel infoTitleLbl;
        TextraLabel infoSkillsLbl;
        apr nameInput;
    }

    private static final class InfoBoxTable extends Table {
        private final acw gfx;

        InfoBoxTable(acw gfx) {
            this.gfx = gfx;
            this.top().left().pad(14.0f, 18.0f, 14.0f, 18.0f);
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float ps = UiCrispUtil.physScale(this);
            this.gfx.d();
            this.gfx.a(
                getInfoCardPatch().a(),
                UiCrispUtil.snap(this.getX(), ps),
                UiCrispUtil.snap(this.getY(), ps),
                this.getWidth(),
                this.getHeight(),
                acv.g
            );
            this.gfx.d();
            super.draw(batch, parentAlpha);
        }
    }

    private static final class IconSelectSlot extends akz {
        private final int iconId;
        private final int fallbackSprite;

        IconSelectSlot(acw gfx, int iconId, int fallbackSprite) {
            super(gfx);
            this.iconId = iconId;
            this.fallbackSprite = fallbackSprite;
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float ps = UiCrispUtil.physScale(this);
            float x = UiCrispUtil.snap(this.getX(), ps);
            float y = UiCrispUtil.snap(this.getY(), ps);
            float w = this.getWidth();
            float h = this.getHeight();
            this.a.d();
            if (this.isPressed()) {
                this.a.a(akx.a.b);
            }
            this.a.a(getSlotNormalPatch().a(), x, y, w, h, acv.g);
            this.a.d();
            if (this.isChecked()) {
                this.a.a(
                    getSlotSelectedPatch().a(),
                    UiCrispUtil.snap(x + w * 0.5f, ps),
                    UiCrispUtil.snap(y + h * 0.5f, ps),
                    w + 10.0f,
                    h + 10.0f,
                    acv.e
                );
            }
            acx tex = acx.a(resolveIconSpriteId(this.iconId, this.fallbackSprite));
            if (tex != null && tex.d() != null && tex.b() > 0 && tex.c() > 0) {
                float maxBox = Math.max(24.0f, Math.min(w, h) - 18.0f);
                float iw = (float) tex.b();
                float ih = (float) tex.c();
                float scale = Math.min(maxBox / iw, maxBox / ih);
                this.a.b(
                    tex,
                    UiCrispUtil.snap(x + w * 0.5f, ps),
                    UiCrispUtil.snap(y + h * 0.5f, ps),
                    iw * scale,
                    ih * scale,
                    0.0f,
                    acv.e
                );
            }
            this.a.d();
            super.draw(batch, parentAlpha);
        }
    }

    public static void decorateNoClanTab(Object tabObj) {
        if (!(tabObj instanceof aly)) return;
        aly tab = (aly) tabObj;
        final acw gfx = ClanUiHelper.getGraphics(tab);
        if (gfx == null) return;

        tab.clearChildren();
        final CreateState state = new CreateState();

        Font titleFont = aeh.a(aeh.g, (int) UiPalette.SIZE_TITLE, 1.32f);
        Font subTitleFont = aeh.a(aeh.g, 25, 1.35f);
        Font tierBadgeFont = aeh.a(aeh.g, (int) UiPalette.SIZE_DESC, 1.32f);
        Font infoTitleFont = aeh.a(aeh.g, (int) UiPalette.SIZE_STAT, 1.35f);
        Font infoBodyFont = aeh.a(aeh.g, 25, 1.38f);
        Font noteFont = aeh.a(aeh.g, (int) UiPalette.SIZE_DESC, 1.35f);

        Table root = new Table() {
            @Override
            public void act(float delta) {
                super.act(delta);
                Stage st = this.getStage();
                if (st != null && state.nameInput != null && st.getKeyboardFocus() == state.nameInput
                        && !isHierarchyVisible(this)) {
                    st.setKeyboardFocus(null);
                    try { aeu.b(); } catch (Throwable ignored) {}
                }
            }
        };
        root.top().pad(14.0f, 20.0f, 14.0f, 20.0f);

        TextraLabel titleLbl = new TextraLabel(UiPalette.TAG_GOLD + "Tạo bang hội", titleFont);
        titleLbl.setAlignment(Align.center);
        root.add(titleLbl).growX().center().padBottom(8.0f).row();

        TextraLabel step1Lbl = new TextraLabel(
            UiPalette.TAG_WHITE + "Bước 1: Chọn Biểu tượng Bang (" + UiPalette.TAG_GOLD + "7 Biểu tượng · 3 Bậc" + UiPalette.TAG_WHITE + ")",
            subTitleFont
        );
        step1Lbl.setAlignment(Align.center);
        root.add(step1Lbl).growX().center().padBottom(12.0f).row();

        Table iconRow = new Table().center();
        ButtonGroup<IconSelectSlot> bg = new ButtonGroup<IconSelectSlot>();
        bg.setMinCheckCount(1);
        bg.setMaxCheckCount(1);
        for (int i = 0; i < ICON_IDS.length; i++) {
            final int idx = i;
            Table col = new Table().top();
            IconSelectSlot slot = new IconSelectSlot(gfx, ICON_IDS[i], ICON_FALLBACK_SPRITES[i]);
            slot.addListener(new ClickListener() {
                @Override public void clicked(InputEvent event, float x, float y) {
                    state.selectedIdx = idx;
                    updateSelectedInfo(state);
                }
            });
            bg.add(slot);
            if (i == 0) slot.setChecked(true);
            col.add(slot).size(84.0f, 84.0f).center().padBottom(6.0f).row();

            int tier = ICON_TIERS[i];
            String tierTag = (tier == 3) ? UiPalette.TAG_GOLD : ((tier == 2) ? UiPalette.TAG_ICE : UiPalette.TAG_WHITE);
            TextraLabel badgeLbl = new TextraLabel(
                tierTag + "B" + tier + UiPalette.TAG_WHITE + " · " + UiPalette.TAG_GOLD + ICON_PRICES[i] + "N",
                tierBadgeFont
            );
            badgeLbl.setAlignment(Align.center);
            col.add(badgeLbl).width(128.0f).center();
            iconRow.add(col).padLeft(6.0f).padRight(6.0f);
        }
        root.add(iconRow).growX().center().padBottom(14.0f).row();

        InfoBoxTable infoCard = new InfoBoxTable(gfx);
        state.infoTitleLbl = new TextraLabel("", infoTitleFont);
        state.infoTitleLbl.setWrap(true);
        state.infoTitleLbl.setAlignment(Align.left);
        infoCard.add(state.infoTitleLbl).growX().left().padBottom(8.0f).row();

        state.infoSkillsLbl = new TextraLabel("", infoBodyFont);
        state.infoSkillsLbl.setWrap(true);
        state.infoSkillsLbl.setAlignment(Align.left);
        infoCard.add(state.infoSkillsLbl).growX().left().padBottom(8.0f).row();

        TextraLabel noteLbl = new TextraLabel(
            UiPalette.TAG_ICE + "Biểu tượng chỉ nâng bậc sức mạnh của 5 kỹ năng bang (mở tuần tự bằng Cờ lệnh bang #247 săn Boss).",
            noteFont
        );
        noteLbl.setWrap(true);
        noteLbl.setAlignment(Align.left);
        infoCard.add(noteLbl).growX().left();
        root.add(infoCard).growX().padBottom(18.0f).row();

        state.nameInput = new apr(gfx, aeh.h, "", UiPalette.CREAM_BROWN, 26);
        state.nameInput.setMessageText("Nhập tên bang (3-16 ký tự)...");
        state.nameInput.setMaxLength(16);
        state.nameInput.setAlignment(Align.center);
        state.nameInput.setTextFieldListener(new TextField.TextFieldListener() {
            @Override public void keyTyped(TextField tf, char ch) {
                if (ch == '\n' || ch == '\r') submitCreateClan(state);
            }
        });

        Table submitRow = new Table().center();
        submitRow.add(state.nameInput).size(480.0f, 62.0f).padRight(16.0f);
        submitRow.add(ClanUiHelper.makeBtn(gfx, "Tạo bang", (int) UiPalette.SIZE_BTN, new Runnable() {
            @Override public void run() { submitCreateClan(state); }
        })).size(200.0f, 62.0f);
        root.add(submitRow).center();

        updateSelectedInfo(state);
        tab.add(root).grow();
    }

    private static void updateSelectedInfo(CreateState state) {
        int idx = Math.max(0, Math.min(ICON_IDS.length - 1, state.selectedIdx));
        int tier = ICON_TIERS[idx];
        int price = ICON_PRICES[idx];
        String name = ICON_NAMES[idx];
        int[] vals = TIER_SKILL_VALUES[tier];

        if (state.infoTitleLbl != null) {
            state.infoTitleLbl.setText(
                UiPalette.TAG_GOLD + name + " — Bậc " + tier + " (" + TIER_DESC[tier] + ")"
                    + UiPalette.TAG_WHITE + "   |   Phí lập bang: " + UiPalette.TAG_GOLD + price + " Ngọc"
            );
        }
        if (state.infoSkillsLbl != null) {
            state.infoSkillsLbl.setText(
                UiPalette.TAG_WHITE + "5 Kỹ năng Bang ở Bậc " + tier + ": "
                    + "TNSM & Vàng " + UiPalette.TAG_GOLD + "+" + vals[0] + "% "
                    + UiPalette.TAG_WHITE + "· HP & KI " + UiPalette.TAG_GOLD + "+" + vals[1] + "% "
                    + UiPalette.TAG_WHITE + "· SĐ " + UiPalette.TAG_GOLD + "+" + vals[2] + "% "
                    + UiPalette.TAG_WHITE + "· CM " + UiPalette.TAG_GOLD + "+" + vals[3] + "% "
                    + UiPalette.TAG_WHITE + "· Né " + UiPalette.TAG_GOLD + "+" + vals[4] + "%"
            );
        }
    }

    private static void submitCreateClan(CreateState state) {
        if (state == null || state.nameInput == null) return;
        String raw = state.nameInput.getText();
        String name = (raw != null) ? raw.trim() : "";
        if (name.length() < 3 || name.length() > 16) {
            SocialActionPopupHelper.toast("Tên bang hội cần từ 3 đến 16 ký tự!");
            return;
        }
        int idx = Math.max(0, Math.min(ICON_IDS.length - 1, state.selectedIdx));
        int iconId = ICON_IDS[idx];
        try {
            aee pkt = new aee(95);
            pkt.b(0);
            pkt.c(name);
            pkt.d(iconId);
            adz.a().b().a(pkt);
            pkt.r();
        } catch (Throwable ignored) {}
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
}
