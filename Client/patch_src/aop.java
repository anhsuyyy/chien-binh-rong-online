import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.scenes.scene2d.utils.NinePatchDrawable;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Pool;
import com.github.tommyettinger.textra.TextraLabel;

/**
 * Minimalist 50/50 Left-Right Vertical Skill & NRO Potential Tab with Large Crisp Popups:
 *  - Left Column (TIỀM NĂNG): Large 80x80 icon + large vertically centered base stat rows.
 *    Clicking a row opens a wide 1060x298 single-line Potential Upgrade Popup (+1 / +5 / +10 điểm).
 *  - Right Column (KỸ NĂNG): Large 80x80 icon + large vertically centered skill name + level rows.
 *    Clicking a row opens a spacious 960x545 Skill Info Popup (92x92 Icon + Description + Học / Nâng cấp + Gán phím tắt).
 */
public class aop extends aly {
    // GDD §2A 5-Stat Point System: 1=HP (+400/pt), 2=KI (+400/pt), 3=Sức đánh (+20/pt), 5=Giáp (+2/pt), 4=Chí mạng (+0.1%/pt)
    private static final int POT_COUNT = 5;
    private static final int[] POT_STAT_IDS = new int[]{1, 2, 3, 5, 4};
    private static final int[] POT_ICON_IDS = new int[]{735301, 735302, 735303, 735304, 735305};
    private static final String[] POT_NAMES = new String[]{
        "HP gốc", "KI gốc", "Sức đánh gốc", "Giáp gốc", "Chí mạng gốc"
    };

    static final Color COL_GOLD    = UiPalette.GOLD;
    static final Color COL_GREEN   = UiPalette.GREEN;
    static final Color COL_RED     = UiPalette.RED;
    static final Color COL_UNLEARN = UiPalette.UNLEARNED;
    static final Color COL_CREAM   = UiPalette.CREAM_TEXT;

    private Table a; // Left column (Tiềm năng)
    private Table b; // Right column (Kỹ năng)

    private HeaderBanner potHeaderBanner;
    private Table i; // Potential vertical rows container
    private final b[] potRows = new b[POT_COUNT];
    private int selectedPotIdx = -1;

    private HeaderBanner skillHeaderBanner;
    private Table j; // Skill vertical rows container
    private int[] renderedSkillOrder = new int[0];
    private b l;     // Selected skill row

    // Modal Popups mounted on Stage when a row is clicked
    /** Z15 sub-modal backdrop marker so UiStageLayerPipeline ranks Skill/Potential sub-modals strictly above Z14 windows. */
    public static final class SubModalBackdrop extends Table {}

    private SubModalBackdrop potModalBackdrop;
    private PotPopupHeader potPopupHeader;
    private PotCostBar potCostBar;
    private a potBtn1;
    private a potBtn5;
    private a potBtn10;

    private SubModalBackdrop skillModalBackdrop;
    private aje activePopupSkill;
    private b skillPopupIconBox;
    private SkillPopupHeader skillPopupHeader;
    private Table skillDescInner;
    private TextraLabel skillPopupBaseDesc;
    private TextraLabel skillPopupDesc;
    private String lastPopupBaseDesc = null;
    private String lastPopupStatDesc = null;
    private SkillReqBar skillReqBar;
    private a o;          // Học button
    private a r;          // Nâng cấp button (returned by a())
    private a hotkeyBtn;  // Gán phím tắt button

    private static Drawable sharedDimDrawable;

    private final Pool<b> k;

    public aop(acw g) {
        super(g);
        this.k = new Pool<b>() {
            @Override
            protected b newObject() {
                final b row = new b(aop.this.h);
                row.addListener(new ClickListener() {
                    @Override
                    public void clicked(InputEvent event, float x, float y) {
                        if (row.potIdx >= 0) {
                            openPotentialPopup(row.potIdx);
                        } else if (row.e != null) {
                            openSkillPopup(row);
                        }
                    }
                });
                return row;
            }
        };
        buildLayout();
        buildPotentialPopup();
        buildSkillPopup();
        try {
            if (abh.aa() != null && abh.aa().t != null) {
                refreshPotentialUI();
                refreshSkillListUI();
            }
        } catch (Throwable ignored) {
        }
    }

    private void buildLayout() {
        this.clear();
        buildLeftPotentialColumn();
        buildRightSkillColumn();
    }

    private void buildLeftPotentialColumn() {
        this.a = new Table();
        this.a.top();
        this.add(this.a).width(668.0f).height(651.0f).fill().padRight(12.0f);

        this.potHeaderBanner = new HeaderBanner(this.h, "ĐIỂM TỰ DO: ", "0");
        this.a.add(this.potHeaderBanner).width(668.0f).height(62.0f).fill().padBottom(8.0f).row();

        Table listFrame = new Table();
        listFrame.setBackground(new NinePatchDrawable(acy.a("mainimg/46", 10).a()));
        listFrame.top().pad(8.0f, 6.0f, 8.0f, 6.0f);

        this.i = new Table();
        this.i.top().left();
        for (int idx = 0; idx < POT_COUNT; idx++) {
            final int pIdx = idx;
            b row = new b(this.h);
            row.setPotentialIndex(pIdx);
            row.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    openPotentialPopup(pIdx);
                }
            });
            this.potRows[idx] = row;
            this.i.add(row).width(642.0f).height(98.0f).pad(5.0f, 6.0f, 5.0f, 6.0f).row();
        }

        ScrollPane potScroll = avb.a(this.i, false);
        listFrame.add(potScroll).expand().fill();
        this.a.add(listFrame).width(668.0f).height(581.0f).fill();
    }

    private void buildRightSkillColumn() {
        this.b = new Table();
        this.b.top();
        this.add(this.b).width(668.0f).height(651.0f).fill();

        this.skillHeaderBanner = new HeaderBanner(this.h, "ĐIỂM KỸ NĂNG: ", "0");
        this.b.add(this.skillHeaderBanner).width(668.0f).height(62.0f).fill().padBottom(8.0f).row();

        Table skillListFrame = new Table();
        skillListFrame.setBackground(new NinePatchDrawable(acy.a("mainimg/46", 10).a()));
        skillListFrame.top().pad(8.0f, 6.0f, 8.0f, 6.0f);

        this.j = new Table();
        this.j.top().left();
        ScrollPane skillScroll = avb.a(this.j, false);
        skillListFrame.add(skillScroll).expand().fill();
        this.b.add(skillListFrame).width(668.0f).height(581.0f).fill();
    }

    private static Drawable makeDimBackdrop() {
        if (sharedDimDrawable != null) {
            return sharedDimDrawable;
        }
        try {
            if (Gdx.gl != null) {
                Pixmap pm = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
                pm.setColor(0.0f, 0.0f, 0.0f, 0.64f);
                pm.fill();
                Texture tex = new Texture(pm);
                pm.dispose();
                sharedDimDrawable = new TextureRegionDrawable(new TextureRegion(tex));
                return sharedDimDrawable;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private void buildPotentialPopup() {
        this.potModalBackdrop = new SubModalBackdrop();
        this.potModalBackdrop.setName("UiLayerZ15_PotModal");
        this.potModalBackdrop.setFillParent(true);
        this.potModalBackdrop.setTouchable(Touchable.enabled);
        this.potModalBackdrop.setBackground(makeDimBackdrop());
        this.potModalBackdrop.center();

        final Table card = new Table();
        card.setTouchable(Touchable.enabled);
        card.setBackground(new NinePatchDrawable(acy.a("mainimg/43", 12).a()));
        card.top().pad(22.0f, 30.0f, 22.0f, 30.0f);
        card.addListener(new InputListener() {
            @Override
            public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
                event.stop();
                return true;
            }
        });

        this.potModalBackdrop.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                if (event.getTarget() == aop.this.potModalBackdrop) {
                    closePopups();
                }
            }
        });

        Table topRow = new Table();
        this.potPopupHeader = new PotPopupHeader(this.h);
        a closeBtn = new a(this.h, "Đóng", 24.0f);
        closeBtn.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                closePopups();
            }
        });
        topRow.add(this.potPopupHeader).expandX().fillX().height(54.0f).left();
        topRow.add(closeBtn).size(118.0f, 48.0f).right();
        card.add(topRow).expandX().fillX().padBottom(14.0f).row();

        this.potCostBar = new PotCostBar(this.h);
        card.add(this.potCostBar).expandX().fillX().height(48.0f).padBottom(20.0f).row();

        Table btnRow = new Table();
        btnRow.center();
        this.potBtn1 = new a(this.h, "+1 điểm (+400 HP)", 24.5f);
        this.potBtn5 = new a(this.h, "+5 điểm (+2.000 HP)", 24.5f);
        this.potBtn10 = new a(this.h, "+10 điểm (+4.000 HP)", 24.5f);

        this.potBtn1.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                if (!potBtn1.isDisabled()) upgradeSelectedPotential(1);
            }
        });
        this.potBtn5.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                if (!potBtn5.isDisabled()) upgradeSelectedPotential(5);
            }
        });
        this.potBtn10.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                if (!potBtn10.isDisabled()) upgradeSelectedPotential(10);
            }
        });

        btnRow.add(this.potBtn1).size(298.0f, 64.0f).padRight(18.0f);
        btnRow.add(this.potBtn5).size(298.0f, 64.0f).padRight(18.0f);
        btnRow.add(this.potBtn10).size(298.0f, 64.0f);
        card.add(btnRow).expandX().fillX().height(66.0f);

        this.potModalBackdrop.add(card).width(1060.0f).height(294.0f);
        this.potModalBackdrop.setVisible(false);
    }

    private void buildSkillPopup() {
        this.skillModalBackdrop = new SubModalBackdrop();
        this.skillModalBackdrop.setName("UiLayerZ15_SkillModal");
        this.skillModalBackdrop.setFillParent(true);
        this.skillModalBackdrop.setTouchable(Touchable.enabled);
        this.skillModalBackdrop.setBackground(makeDimBackdrop());
        this.skillModalBackdrop.center();

        final Table card = new Table();
        card.setTouchable(Touchable.enabled);
        card.setBackground(new NinePatchDrawable(acy.a("mainimg/46", 12).a()));
        card.top().pad(22.0f, 26.0f, 22.0f, 26.0f);
        card.addListener(new InputListener() {
            @Override
            public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
                event.stop();
                return true;
            }
        });

        this.skillModalBackdrop.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                if (event.getTarget() == aop.this.skillModalBackdrop) {
                    closePopups();
                }
            }
        });

        // Popup Header: Large 92x92 Icon + Crisp 2-line Title/Level + Close
        Table headerRow = new Table();
        headerRow.left();
        this.skillPopupIconBox = new b(this.h);
        this.skillPopupIconBox.iconOnly = true;
        this.skillPopupIconBox.setTouchable(Touchable.disabled);

        this.skillPopupHeader = new SkillPopupHeader(this.h);

        a closeBtn = new a(this.h, "Đóng", 24.0f);
        closeBtn.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                closePopups();
            }
        });

        headerRow.add(this.skillPopupIconBox).size(92.0f, 92.0f).padRight(18.0f);
        headerRow.add(this.skillPopupHeader).expandX().fillX().height(92.0f).left();
        headerRow.add(closeBtn).size(118.0f, 48.0f).top().right();
        card.add(headerRow).expandX().fillX().height(94.0f).padBottom(14.0f).row();

        // Scrollable description box: 24pt pure white baseDesc + 27pt statDesc (white + #FFE040 numbers)
        Table descBox = new Table();
        descBox.setBackground(new NinePatchDrawable(acy.a("mainimg/43", 12).a()));
        descBox.top().left().pad(14.0f, 20.0f, 14.0f, 20.0f);

        this.skillPopupBaseDesc = new TextraLabel("", aeh.a(aeh.g, (int) UiPalette.SIZE_DESC, Color.WHITE, 1.85f));
        this.skillPopupBaseDesc.setAlignment(Align.topLeft);
        this.skillPopupBaseDesc.setWrap(true);

        this.skillPopupDesc = new TextraLabel("", aeh.a(aeh.g, (int) UiPalette.SIZE_STAT, Color.WHITE, 1.85f));
        this.skillPopupDesc.setAlignment(Align.topLeft);
        this.skillPopupDesc.setWrap(true);

        this.skillDescInner = new Table();
        this.skillDescInner.top().left();
        this.skillDescInner.add(this.skillPopupDesc).expand().fill();
        ScrollPane descScroll = avb.a(this.skillDescInner, false);
        descBox.add(descScroll).expand().fill();
        card.add(descBox).expand().fill().padBottom(16.0f).row();

        // Bottom action bar: Requirements on left, Học / Nâng cấp + Gán phím tắt on right
        Table footer = new Table();
        footer.left();
        this.skillReqBar = new SkillReqBar(this.h);
        footer.add(this.skillReqBar).expandX().fillX().height(60.0f).left().padRight(14.0f);

        this.o = new a(this.h, "Học", 24.0f);
        this.o.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                if (!aop.this.o.isDisabled() && aop.this.activePopupSkill != null && aop.this.activePopupSkill.at != null) {
                    adz.a().ag(aop.this.activePopupSkill.at.a);
                }
            }
        });

        this.r = new a(this.h, "Nâng cấp", 24.0f);
        this.r.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                if (!aop.this.r.isDisabled() && aop.this.activePopupSkill != null && aop.this.activePopupSkill.at != null) {
                    adz.a().ah(aop.this.activePopupSkill.at.a);
                }
            }
        });

        this.hotkeyBtn = new a(this.h, "Gán phím tắt", 24.0f);
        this.hotkeyBtn.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                aje target = aop.this.activePopupSkill;
                if (target != null && target.au != null) {
                    closePopups();
                    aub.a().a(target);
                }
            }
        });

        footer.add(this.o).size(174.0f, 58.0f).padRight(10.0f);
        footer.add(this.r).size(174.0f, 58.0f).padRight(10.0f);
        footer.add(this.hotkeyBtn).size(216.0f, 58.0f);
        card.add(footer).expandX().fillX().height(62.0f);

        this.skillModalBackdrop.add(card).width(960.0f).height(545.0f);
        this.skillModalBackdrop.setVisible(false);
    }

    private Stage resolveUiStage() {
        if (this.getStage() != null) return this.getStage();
        if (xk.a != null && xk.a.a() != null) return xk.a.a().w();
        return null;
    }

    private boolean isTabActuallyShowing() {
        if (this.getStage() == null) return false;
        Actor cur = this;
        while (cur != null) {
            if (!cur.isVisible()) return false;
            cur = cur.getParent();
        }
        return true;
    }

    private void closePopups() {
        if (this.potModalBackdrop != null) {
            this.potModalBackdrop.setVisible(false);
            this.potModalBackdrop.remove();
        }
        if (this.skillModalBackdrop != null) {
            this.skillModalBackdrop.setVisible(false);
            this.skillModalBackdrop.remove();
        }
    }

    private void openPotentialPopup(int idx) {
        if (idx < 0 || idx >= POT_COUNT) return;
        closePopups();
        this.selectedPotIdx = idx;
        for (int m = 0; m < POT_COUNT; m++) {
            if (this.potRows[m] != null) this.potRows[m].a(m == idx);
        }
        Stage stage = resolveUiStage();
        if (stage != null) {
            stage.addActor(this.potModalBackdrop);
            this.potModalBackdrop.setVisible(true);
            this.potModalBackdrop.toFront();
        }
        refreshPotentialUI();
    }

    private void openSkillPopup(b row) {
        if (row == null || row.e == null) return;
        closePopups();
        if (this.l != null) this.l.a(false);
        this.l = row;
        this.l.a(true);
        this.activePopupSkill = row.e;
        refreshSkillPopupUI();
        Stage stage = resolveUiStage();
        if (stage != null) {
            stage.addActor(this.skillModalBackdrop);
            this.skillModalBackdrop.setVisible(true);
            this.skillModalBackdrop.toFront();
        }
    }

    private void upgradeSelectedPotential(int mult) {
        if (this.selectedPotIdx < 0 || this.selectedPotIdx >= POT_COUNT) return;
        int statId = POT_STAT_IDS[this.selectedPotIdx];
        adz.a().ai(statId * 1000 + mult);
    }

    static String fmtTenthsPct(long tenths) {
        long whole = tenths / 10L;
        long frac = Math.abs(tenths % 10L);
        return frac == 0L ? (whole + ".0%") : (whole + "." + frac + "%");
    }

    static String fmt(long v) {
        boolean neg = v < 0;
        String s = Long.toString(neg ? -v : v);
        int len = s.length();
        if (len <= 3) return neg ? ("-" + s) : s;
        StringBuilder sb = new StringBuilder(len + len / 3 + 2);
        if (neg) sb.append('-');
        int first = len % 3;
        if (first == 0) first = 3;
        sb.append(s, 0, first);
        for (int pos = first; pos < len; pos += 3) {
            sb.append('.').append(s, pos, pos + 3);
        }
        return sb.toString();
    }

    private void refreshPotentialUI() {
        abh me = abh.aa();
        if (me == null || me.t == null) return;
        aih t = me.t;
        long freePts = Math.max(0L, t.ae);
        int lv = Math.max(1, Math.min(80, t.g));
        long capPts = (t.ad > 0L) ? t.ad : ((long) lv * 10L);
        this.potHeaderBanner.setTexts("ĐIỂM TỰ DO: ", fmt(freePts) + " / " + fmt(capPts));

        long hpg = Math.max(400L, t.af);
        long mpg = Math.max(400L, (long) t.ag);
        long dameg = Math.max(20L, (long) t.ah);
        long defg = (t.aj != null && t.aj.length > 1 && t.aj[1] > 0) ? (long) t.aj[1] : (lv * 2L);
        long critTenths = (t.ai != null && t.ai.length > 2) ? Math.max(1, t.ai[2]) : (long) lv;

        int allocHp  = (t.ai != null && t.ai.length > 1) ? Math.max(0, t.ai[1]) : 0;
        int allocKi  = (t.ai != null && t.ai.length > 3) ? Math.max(0, t.ai[3]) : 0;
        int allocSd  = (t.ai != null && t.ai.length > 4) ? Math.max(0, t.ai[4]) : 0;
        int allocDef = (t.aj != null && t.aj.length > 2) ? Math.max(0, t.aj[2]) : 0;
        int allocCm  = (t.ai != null && t.ai.length > 5) ? Math.max(0, t.ai[5]) : 0;
        int[] allocPts = new int[]{allocHp, allocKi, allocSd, allocDef, allocCm};
        long[] curBases = new long[]{hpg, mpg, dameg, defg, critTenths};

        for (int idx = 0; idx < POT_COUNT; idx++) {
            b row = this.potRows[idx];
            if (row == null) continue;
            int statId = POT_STAT_IDS[idx];
            long baseVal = curBases[idx];
            String valTxt = (statId == 4) ? fmtTenthsPct(baseVal) : fmt(baseVal);
            String rightBadge = "+" + allocPts[idx] + " điểm";
            row.setRowContent(POT_NAMES[idx] + ": ", Color.WHITE, valTxt, COL_GOLD, rightBadge, COL_GREEN);
            row.a(idx == this.selectedPotIdx && this.potModalBackdrop.isVisible());
        }

        if (this.potModalBackdrop != null && this.potModalBackdrop.isVisible()
                && this.selectedPotIdx >= 0 && this.selectedPotIdx < POT_COUNT) {
            int selStatId = POT_STAT_IDS[this.selectedPotIdx];
            long selBase = curBases[this.selectedPotIdx];
            String valStr = (selStatId == 4) ? fmtTenthsPct(selBase) : fmt(selBase);
            this.potPopupHeader.setData(this.selectedPotIdx, POT_NAMES[this.selectedPotIdx] + ": ", valStr);

            String gain1;
            String gain5;
            String gain10;
            if (selStatId == 1) {
                gain1 = "+400 HP"; gain5 = "+2.000 HP"; gain10 = "+4.000 HP";
            } else if (selStatId == 2) {
                gain1 = "+400 KI"; gain5 = "+2.000 KI"; gain10 = "+4.000 KI";
            } else if (selStatId == 3) {
                gain1 = "+20 SĐ"; gain5 = "+100 SĐ"; gain10 = "+200 SĐ";
            } else if (selStatId == 5) {
                gain1 = "+2 Giáp"; gain5 = "+10 Giáp"; gain10 = "+20 Giáp";
            } else {
                gain1 = "+0.1% CM"; gain5 = "+0.5% CM"; gain10 = "+1.0% CM";
            }

            this.potBtn1.a("+1 điểm (" + gain1 + ")");
            this.potBtn5.a("+5 điểm (" + gain5 + ")");
            this.potBtn10.a("+10 điểm (" + gain10 + ")");
            this.potBtn5.setVisible(true);
            this.potBtn10.setVisible(true);
            this.potBtn1.setDisabled(freePts < 1L);
            this.potBtn5.setDisabled(freePts < 1L);
            this.potBtn10.setDisabled(freePts < 1L);

            this.potCostBar.setMultiTier(
                "1 điểm = ", gain1, freePts >= 1L ? COL_GREEN : COL_RED,
                "Đã cộng: ", "+" + allocPts[this.selectedPotIdx] + " điểm", COL_GOLD,
                "Còn lại: ", fmt(freePts) + " điểm", freePts >= 1L ? COL_GREEN : COL_RED
            );
        }
    }

    private void refreshSkillListUI() {
        abh me = abh.aa();
        if (me == null || me.t == null || me.u == null) return;
        int freeSkillPts = Math.max(0, me.t.am);
        this.skillHeaderBanner.setTexts("ĐIỂM KỸ NĂNG: ", Integer.toString(freeSkillPts));

        Array<aje> skills = me.u.b();
        boolean needRebuild = (skills.size != this.renderedSkillOrder.length)
            || (this.j.getChildren().size != skills.size);
        if (!needRebuild) {
            for (int idx = 0; idx < skills.size; idx++) {
                aje sk = skills.get(idx);
                int skId = (sk != null && sk.at != null) ? sk.at.a : -1;
                if (this.renderedSkillOrder[idx] != skId) {
                    needRebuild = true;
                    break;
                }
            }
        }

        if (needRebuild) {
            int activeSkId = (this.activePopupSkill != null && this.activePopupSkill.at != null)
                ? this.activePopupSkill.at.a : -1;
            for (Actor child : this.j.getChildren()) {
                if (child instanceof b) this.k.free((b) child);
            }
            this.j.clear();
            this.l = null;
            this.renderedSkillOrder = new int[skills.size];

            for (int idx = 0; idx < skills.size; idx++) {
                aje sk = skills.get(idx);
                int skId = (sk != null && sk.at != null) ? sk.at.a : -1;
                this.renderedSkillOrder[idx] = skId;
                b row = this.k.obtain();
                row.a(sk);
                row.a(skId == activeSkId && this.skillModalBackdrop.isVisible());
                if (skId == activeSkId) {
                    this.l = row;
                    this.activePopupSkill = sk;
                }
                this.j.add(row).width(642.0f).height(98.0f).pad(5.0f, 6.0f, 5.0f, 6.0f).row();
            }
        }

        for (int idx = 0; idx < skills.size && idx < this.j.getChildren().size; idx++) {
            Actor actor = this.j.getChild(idx);
            if (!(actor instanceof b)) continue;
            b row = (b) actor;
            aje sk = skills.get(idx);
            row.a(sk);
            if (sk != null && sk.at != null) {
                if (sk.au != null) {
                    row.setRowContent(sk.at.b, COL_GOLD, "", Color.WHITE, "Cấp " + sk.au.a, COL_GOLD);
                } else {
                    row.setRowContent(sk.at.b, COL_UNLEARN, "", Color.WHITE, "Chưa học", COL_RED);
                }
            }
            boolean isActive = (this.skillModalBackdrop != null && this.skillModalBackdrop.isVisible() && row == this.l);
            row.a(isActive);
        }

        if (this.skillModalBackdrop != null && this.skillModalBackdrop.isVisible()) {
            refreshSkillPopupUI();
        }
    }

    private void refreshSkillPopupUI() {
        abh me = abh.aa();
        if (me == null || me.t == null || this.activePopupSkill == null || this.activePopupSkill.at == null) {
            closePopups();
            return;
        }
        aje latest = me.u != null ? me.u.b(this.activePopupSkill.at.a) : null;
        if (latest != null) this.activePopupSkill = latest;

        aje sk = this.activePopupSkill;
        boolean learned = (sk.au != null);

        this.skillPopupIconBox.a(sk);
        this.skillPopupHeader.setData(
            sk.at.b != null ? sk.at.b : "",
            learned ? ("Cấp " + sk.au.a) : "Chưa học",
            learned ? COL_GOLD : COL_RED
        );

        String baseDesc = (sk.at.d != null) ? sk.at.d.replace("\r\n", "\n").replace("\r", "\n").trim() : "";
        String statDesc = "";
        if (learned) {
            statDesc = sk.au.n != null ? sk.au.n : "";
        } else if (sk.at.f != null && sk.at.f.size > 0 && sk.at.f.get(0) != null) {
            statDesc = sk.at.f.get(0).n != null ? sk.at.f.get(0).n : "";
        }
        statDesc = UiPalette.normalizeMarkupTags(statDesc.replace("\r\n", "\n").replace("\r", "\n").trim());
        if (!baseDesc.equals(this.lastPopupBaseDesc) || !statDesc.equals(this.lastPopupStatDesc)) {
            this.lastPopupBaseDesc = baseDesc;
            this.lastPopupStatDesc = statDesc;
            this.skillDescInner.clearChildren();
            if (!baseDesc.isEmpty()) {
                this.skillPopupBaseDesc.setText(UiPalette.TAG_WHITE + baseDesc);
                this.skillDescInner.add(this.skillPopupBaseDesc).expandX().fillX().top().left().padBottom(12.0f).row();
            } else {
                this.skillPopupBaseDesc.setText("");
            }
            this.skillPopupDesc.setText(statDesc);
            this.skillDescInner.add(this.skillPopupDesc).expand().fill().top().left();
            this.skillDescInner.invalidateHierarchy();
        }

        this.hotkeyBtn.setVisible(learned);
        this.hotkeyBtn.setDisabled(!learned);

        int freeSkillPts = Math.max(0, me.t.am);
        if (!learned) {
            ajf.a lv1 = (sk.at.f != null && sk.at.f.size > 0) ? sk.at.f.get(0) : null;
            int reqLv = lv1 != null ? lv1.q : 1;
            int reqSk = (lv1 != null && lv1.p > 0) ? lv1.p : 1;
            this.skillReqBar.setRequirements(
                "Yêu cầu Cấp: ", Integer.toString(reqLv), UiPalette.levelColor(me.t.g >= reqLv),
                "Điểm kỹ năng: ", freeSkillPts + "/" + reqSk, (freeSkillPts >= reqSk) ? COL_GREEN : COL_RED
            );
            this.o.setVisible(true);
            this.o.setDisabled(me.t.g < reqLv || freeSkillPts < reqSk);
            this.r.setVisible(false);
        } else if (sk.au.o != null) {
            int reqLv = sk.au.o.q;
            int reqSk = (sk.au.o.p > 0) ? sk.au.o.p : 1;
            this.skillReqBar.setRequirements(
                "Lên Cấp " + sk.au.o.a + " - Cấp: ", Integer.toString(reqLv), UiPalette.levelColor(me.t.g >= reqLv),
                "Điểm kỹ năng: ", freeSkillPts + "/" + reqSk, (freeSkillPts >= reqSk) ? COL_GREEN : COL_RED
            );
            this.o.setVisible(false);
            this.r.setVisible(true);
            this.r.setDisabled(me.t.g < reqLv || freeSkillPts < reqSk);
        } else {
            this.skillReqBar.setMaxed("Đã đạt cấp tối đa");
            this.o.setVisible(false);
            this.r.setVisible(false);
        }
    }

    @Override
    public void act(float delta) {
        super.act(delta);
        if (!isTabActuallyShowing()) {
            closePopups();
        }
    }

    @Override
    public void a(float delta) {
        if (!isTabActuallyShowing()) {
            closePopups();
        }
        if (abh.aa() == null || abh.aa().t == null) return;
        refreshPotentialUI();
        refreshSkillListUI();
    }

    public b a(int index) {
        if (index < 0 || index >= this.i.getChildren().size) return null;
        Actor child = this.i.getChild(index);
        return (child instanceof b) ? (b) child : null;
    }

    public b b(int index) {
        if (index < 0 || index >= this.j.getChildren().size) return null;
        Actor child = this.j.getChild(index);
        return (child instanceof b) ? (b) child : null;
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        this.i();
        super.draw(batch, parentAlpha);
    }

    public a a() {
        return this.r;
    }

    // =========================================================================
    // COLUMN HEADER BANNER (Perfect vertical & horizontal GlyphLayout centering)
    // =========================================================================
    private static final class HeaderBanner extends akz {
        private final acy bg;
        private String prefix = "";
        private String value = "";
        private final GlyphLayout gl1 = new GlyphLayout();
        private final GlyphLayout gl2 = new GlyphLayout();

        HeaderBanner(acw g, String prefix, String value) {
            super(g);
            this.bg = acy.a("mainimg/71", 12);
            this.prefix = prefix;
            this.value = value;
            this.setTouchable(Touchable.disabled);
        }

        void setTexts(String prefix, String value) {
            this.prefix = prefix != null ? prefix : "";
            this.value = value != null ? value : "";
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            this.a.d();
            this.a.a(akx.a.p);
            this.a.a(this.bg.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
            this.a.d();

            float cy = this.getY() + this.getHeight() * 0.5f;
            float cx = this.getX() + this.getWidth() * 0.5f;
            float fontSize = 26.5f;

            if (this.value == null || this.value.isEmpty()) {
                this.a.a(aeh.g, this.prefix, cx, cy, acv.e, fontSize, COL_GOLD);
            } else {
                aeh.a(aeh.g, fontSize, COL_GOLD);
                gl1.setText(aeh.g, this.prefix);
                gl2.setText(aeh.g, this.value);
                float totalW = gl1.width + gl2.width;
                float maxW = this.getWidth() - 28.0f;
                if (totalW > maxW && totalW > 1.0f) {
                    fontSize = fontSize * (maxW / totalW);
                    aeh.a(aeh.g, fontSize, COL_GOLD);
                    gl1.setText(aeh.g, this.prefix);
                    gl2.setText(aeh.g, this.value);
                    totalW = gl1.width + gl2.width;
                }
                float startX = cx - totalW * 0.5f;
                GlyphLayout drawn1 = this.a.a(aeh.g, this.prefix, startX, cy, acv.d, fontSize, COL_GOLD);
                float w1 = drawn1 != null ? drawn1.width : gl1.width;
                this.a.a(aeh.g, this.value, startX + w1, cy, acv.d, fontSize, COL_GREEN);
            }
            this.a.d();
        }
    }

    // =========================================================================
    // POTENTIAL POPUP HEADER (Icon + Stat Name + Base Value)
    // =========================================================================
    private static final class PotPopupHeader extends akz {
        private final acy iconFrame;
        private int potIdx = 0;
        private String label = "";
        private String val = "";

        PotPopupHeader(acw g) {
            super(g);
            this.iconFrame = acy.a("mainimg/45", 10);
            this.setTouchable(Touchable.disabled);
        }

        void setData(int idx, String label, String val) {
            this.potIdx = idx;
            this.label = label != null ? label : "";
            this.val = val != null ? val : "";
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            this.a.d();
            float iconSz = 52.0f;
            float ix = this.getX();
            float iy = this.getY() + (this.getHeight() - iconSz) * 0.5f;
            this.a.a(this.iconFrame.a(), ix, iy, iconSz, iconSz, acv.g);
            if (this.potIdx >= 0 && this.potIdx < POT_ICON_IDS.length) {
                acx tex = acx.a(POT_ICON_IDS[this.potIdx]);
                if (tex != null) {
                    this.a.b(tex, ix + 3.0f, iy + 3.0f, iconSz - 6.0f, iconSz - 6.0f, 0.0f, acv.g);
                }
            }
            float tx = ix + iconSz + 14.0f;
            float cy = this.getY() + this.getHeight() * 0.5f;
            GlyphLayout g1 = this.a.a(aeh.g, this.label, tx, cy, acv.d, 29.0f, Color.WHITE);
            float w1 = g1 != null ? g1.width : 0.0f;
            this.a.a(aeh.g, this.val, tx + w1 + 2.0f, cy, acv.d, 29.0f, COL_GOLD);
            this.a.d();
        }
    }

    // =========================================================================
    // SINGLE-LINE AUTO-FIT POTENTIAL COST BAR (Never wraps onto a second line!)
    // =========================================================================
    private static final class PotCostBar extends akz {
        private boolean multi = true;
        private String k1 = "", v1 = "", k2 = "", v2 = "", k3 = "", v3 = "";
        private Color c1 = COL_GREEN, c2 = COL_GREEN, c3 = COL_GREEN;
        private final GlyphLayout measure = new GlyphLayout();

        PotCostBar(acw g) {
            super(g);
            this.setTouchable(Touchable.disabled);
        }

        void setMultiTier(String k1, String v1, Color c1, String k2, String v2, Color c2, String k3, String v3, Color c3) {
            this.multi = true;
            this.k1 = k1; this.v1 = v1; this.c1 = c1;
            this.k2 = k2; this.v2 = v2; this.c2 = c2;
            this.k3 = k3; this.v3 = v3; this.c3 = c3;
        }

        void setSingleTier(String k1, String v1, Color c1) {
            this.multi = false;
            this.k1 = k1; this.v1 = v1; this.c1 = c1;
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            this.a.d();
            float cy = this.getY() + this.getHeight() * 0.5f;
            float startX = this.getX();
            float availW = Math.max(400.0f, this.getWidth() - 4.0f);

            if (!this.multi) {
                float fs = 25.5f;
                float x = startX;
                GlyphLayout g0 = this.a.a(aeh.g, "Chi phí TN:   ", x, cy, acv.d, fs, Color.WHITE);
                x += (g0 != null ? g0.width : 0f);
                GlyphLayout gk = this.a.a(aeh.g, this.k1, x, cy, acv.d, fs, COL_CREAM);
                x += (gk != null ? gk.width : 0f);
                this.a.a(aeh.g, this.v1, x, cy, acv.d, fs, this.c1);
                this.a.d();
                return;
            }

            String pfx = "Quy đổi:  ";
            String sep = "   |   ";
            String fullPlain = pfx + this.k1 + this.v1 + sep + this.k2 + this.v2 + sep + this.k3 + this.v3;
            float fs = 25.0f;
            aeh.a(aeh.g, fs, Color.WHITE);
            measure.setText(aeh.g, fullPlain);
            if (measure.width > availW && measure.width > 1.0f) {
                fs = Math.max(18.0f, fs * (availW / measure.width));
            }

            float x = startX;
            GlyphLayout g;
            g = this.a.a(aeh.g, pfx, x, cy, acv.d, fs, Color.WHITE);     x += (g != null ? g.width : 0f);
            g = this.a.a(aeh.g, this.k1, x, cy, acv.d, fs, COL_CREAM);   x += (g != null ? g.width : 0f);
            g = this.a.a(aeh.g, this.v1, x, cy, acv.d, fs, this.c1);     x += (g != null ? g.width : 0f);
            g = this.a.a(aeh.g, sep, x, cy, acv.d, fs, Color.LIGHT_GRAY); x += (g != null ? g.width : 0f);
            g = this.a.a(aeh.g, this.k2, x, cy, acv.d, fs, COL_CREAM);   x += (g != null ? g.width : 0f);
            g = this.a.a(aeh.g, this.v2, x, cy, acv.d, fs, this.c2);     x += (g != null ? g.width : 0f);
            g = this.a.a(aeh.g, sep, x, cy, acv.d, fs, Color.LIGHT_GRAY); x += (g != null ? g.width : 0f);
            g = this.a.a(aeh.g, this.k3, x, cy, acv.d, fs, COL_CREAM);   x += (g != null ? g.width : 0f);
            this.a.a(aeh.g, this.v3, x, cy, acv.d, fs, this.c3);
            this.a.d();
        }
    }

    // =========================================================================
    // SKILL POPUP HEADER (Crisp non-overlapping 2-line Title + Level beside 92x92 Icon)
    // =========================================================================
    private static final class SkillPopupHeader extends akz {
        private String title = "";
        private String levelTxt = "";
        private Color levelColor = COL_GOLD;

        SkillPopupHeader(acw g) {
            super(g);
            this.setTouchable(Touchable.disabled);
        }

        void setData(String title, String levelTxt, Color levelColor) {
            this.title = title != null ? title : "";
            this.levelTxt = levelTxt != null ? levelTxt : "";
            this.levelColor = levelColor != null ? levelColor : COL_GOLD;
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            this.a.d();
            float x = this.getX();
            float yTop = this.getY() + this.getHeight() * 0.72f + 2.0f;
            float yBot = this.getY() + this.getHeight() * 0.27f + 2.0f;
            this.a.a(aeh.g, this.title, x, yTop, acv.d, UiPalette.SIZE_TITLE, COL_GOLD);
            this.a.a(aeh.g, this.levelTxt, x, yBot, acv.d, UiPalette.SIZE_SLOT, this.levelColor);
            this.a.d();
        }
    }

    // =========================================================================
    // SKILL POPUP FOOTER REQUIREMENT BAR
    // =========================================================================
    private static final class SkillReqBar extends akz {
        private boolean maxed = true;
        private String maxText = "";
        private String l1Key = "", l1Val = "", l2Key = "", l2Val = "";
        private Color l1Col = COL_GREEN, l2Col = COL_GREEN;

        SkillReqBar(acw g) {
            super(g);
            this.setTouchable(Touchable.disabled);
        }

        void setMaxed(String txt) {
            this.maxed = true;
            this.maxText = txt != null ? txt : "";
        }

        void setRequirements(String k1, String v1, Color c1, String k2, String v2, Color c2) {
            this.maxed = false;
            this.l1Key = k1; this.l1Val = v1; this.l1Col = c1;
            this.l2Key = k2; this.l2Val = v2; this.l2Col = c2;
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            this.a.d();
            float x = this.getX();
            if (this.maxed) {
                float cy = this.getY() + this.getHeight() * 0.5f;
                this.a.a(aeh.g, this.maxText, x, cy, acv.d, 24.5f, COL_GREEN);
            } else {
                float y1 = this.getY() + this.getHeight() * 0.74f + 2.0f;
                float y2 = this.getY() + this.getHeight() * 0.25f + 2.0f;
                GlyphLayout g1 = this.a.a(aeh.g, this.l1Key, x, y1, acv.d, 24.0f, Color.WHITE);
                this.a.a(aeh.g, this.l1Val, x + (g1 != null ? g1.width : 0f), y1, acv.d, 24.0f, this.l1Col);
                GlyphLayout g2 = this.a.a(aeh.g, this.l2Key, x, y2, acv.d, 24.0f, Color.WHITE);
                this.a.a(aeh.g, this.l2Val, x + (g2 != null ? g2.width : 0f), y2, acv.d, 24.0f, this.l2Col);
            }
            this.a.d();
        }
    }

    static class a extends akz {
        private final ada b;
        private final ada c;
        private String d;
        private final float fontSize;

        public a(acw g, String text) {
            this(g, text, 24.0f);
        }

        public a(acw g, String text, float fontSize) {
            super(g);
            this.d = text;
            this.fontSize = fontSize;
            this.b = new ada("mainimg/19", "mainimg/20", "mainimg/21", false);
            this.c = new ada("mainimg/22", "mainimg/23", "mainimg/24", false);
        }

        public void a(String text) {
            this.d = text;
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            if (!this.isVisible()) return;
            if (this.isDisabled()) {
                this.a.a(this.c, this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
            } else {
                this.a.d();
                if (this.isPressed()) {
                    this.a.a(akx.a.b);
                }
                this.a.a(this.b, this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
                this.a.d();
            }
            this.a.a(
                aeh.g, this.d,
                this.getX() + this.getWidth() / 2.0f,
                this.getY() + this.getHeight() / 2.0f + 1.5f,
                acv.e, this.fontSize, Color.WHITE
            );
        }
    }

    public class b extends akz {
        private final acy bgNormal;
        private final acy bgSelected;
        aje e;
        aez.a f;
        int potIdx = -1;
        boolean iconOnly = false;
        private boolean g;

        private String leftPrimary = "";
        private Color leftPrimaryColor = COL_GOLD;
        private String leftSecondary = "";
        private Color leftSecondaryColor = Color.WHITE;
        private String rightText = "";
        private Color rightColor = COL_GREEN;

        public b(acw graphics) {
            super(graphics);
            this.bgNormal = acy.a("mainimg/45", 12);
            this.bgSelected = acy.a("mainimg/47", 12);
        }

        void setPotentialIndex(int idx) {
            this.potIdx = idx;
            this.e = null;
            this.f = null;
        }

        public void a(aje skill) {
            this.e = skill;
            this.potIdx = -1;
            this.f = null;
        }

        public void a(aez.a pot) {
            this.f = pot;
        }

        public void a(boolean selected) {
            this.g = selected;
        }

        public boolean a() {
            return this.g;
        }

        void setRowContent(String l1, Color c1, String l2, Color c2, String rTxt, Color rCol) {
            this.leftPrimary = l1 != null ? l1 : "";
            this.leftPrimaryColor = c1 != null ? c1 : COL_GOLD;
            this.leftSecondary = l2 != null ? l2 : "";
            this.leftSecondaryColor = c2 != null ? c2 : Color.WHITE;
            this.rightText = rTxt != null ? rTxt : "";
            this.rightColor = rCol != null ? rCol : COL_GREEN;
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            this.a.d();
            if (this.iconOnly) {
                this.a.a(this.bgNormal.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
                if (this.e != null && this.e.at != null) {
                    if (this.e.au == null) this.a.a(Color.GRAY);
                    acx tex = acx.a(this.e.at.e);
                    if (tex != null) {
                        this.a.b(tex, this.getX() + 6.0f, this.getY() + 6.0f, this.getWidth() - 12.0f, this.getHeight() - 12.0f, 0.0f, acv.g);
                    }
                    this.a.d();
                }
                return;
            }

            if (!this.g && this.isPressed()) {
                this.a.a(akx.a.b);
            }
            if (this.g) {
                this.a.a(
                    this.bgSelected.a(),
                    this.getX() + this.getWidth() / 2.0f,
                    this.getY() + this.getHeight() / 2.0f,
                    this.getWidth() + 6.0f,
                    this.getHeight() + 6.0f,
                    acv.e
                );
            } else {
                this.a.a(
                    this.bgNormal.a(),
                    this.getX(),
                    this.getY(),
                    this.getWidth(),
                    this.getHeight(),
                    acv.g
                );
            }
            this.a.d();

            // Large 78x78 icon slot vertically centered inside 98px row
            float iconSize = 78.0f;
            float iconX = this.getX() + 10.0f;
            float iconY = this.getY() + (this.getHeight() - iconSize) / 2.0f;
            this.a.a(this.bgNormal.a(), iconX - 2.0f, iconY - 2.0f, iconSize + 4.0f, iconSize + 4.0f, acv.g);

            if (this.potIdx >= 0 && this.potIdx < POT_ICON_IDS.length) {
                acx tex = acx.a(POT_ICON_IDS[this.potIdx]);
                if (tex != null) {
                    this.a.b(tex, iconX + 2.0f, iconY + 2.0f, iconSize - 4.0f, iconSize - 4.0f, 0.0f, acv.g);
                }
            } else if (this.e != null && this.e.at != null) {
                if (this.e.au == null) {
                    this.a.a(Color.GRAY);
                }
                acx tex = acx.a(this.e.at.e);
                if (tex != null) {
                    this.a.b(tex, iconX + 2.0f, iconY + 2.0f, iconSize - 4.0f, iconSize - 4.0f, 0.0f, acv.g);
                }
                this.a.d();
            }

            // Crisp GlyphLayout-centered row labels (zero downward baseline drift!)
            float textY = this.getY() + this.getHeight() * 0.5f;
            float textX = iconX + iconSize + 18.0f;

            if (!this.leftPrimary.isEmpty()) {
                GlyphLayout g1 = this.a.a(aeh.g, this.leftPrimary, textX, textY, acv.d, 26.5f, this.leftPrimaryColor);
                if (!this.leftSecondary.isEmpty()) {
                    float w1 = (g1 != null) ? g1.width : 0.0f;
                    this.a.a(aeh.g, this.leftSecondary, textX + w1 + 2.0f, textY, acv.d, 27.0f, this.leftSecondaryColor);
                }
            }
            if (!this.rightText.isEmpty()) {
                float rightX = this.getX() + this.getWidth() - 20.0f;
                this.a.a(aeh.g, this.rightText, rightX, textY, acv.f, 24.5f, this.rightColor);
            }

            this.a.d();
            super.draw(batch, parentAlpha);
        }
    }
}
