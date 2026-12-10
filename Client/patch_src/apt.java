import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.ui.Button;
import com.badlogic.gdx.scenes.scene2d.ui.ButtonGroup;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Pool;
import com.github.tommyettinger.textra.TextraLabel;

/**
 * Enhanced InfoPlayerTab (apt) for cmd=53:
 *  - Left Pane: Model + Level + EXP + Thể lực + Equipment Grid (6 Pet slots when afz.bh.f < 0, or full Player slots when afz.bh.f > 0).
 *  - Right Pane:
 *      * When inspecting a Disciple (afz.bh.f < 0): [Thông tin] & [Kỹ năng] sub-tabs so clicking ANY Disciple's HUD
 *        directly shows full Thông tin + Đồ đạc + Kỹ năng (read-only)!
 *      * When inspecting another Player (afz.bh.f > 0): [Thông tin] stats table.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public class apt extends aly {
    private aog a;
    private Table rightContainer;
    private Table subTabBar;
    private SubTabBtn infoBtn;
    private SubTabBtn skillBtn;
    private aok b;
    private ReadOnlyPetSkillPane skillPane;
    private int lastTargetId = 0;
    private aga lastDataRef = null;

    public apt(acw graphics) {
        super(graphics);
        this.initLayout();
    }

    private void initLayout() {
        this.a = new aog(this.h, afz.bj, aod.resolveObfEnum("aog$b", "c"));
        this.add(this.a).grow().uniform().padRight(13.0f);

        this.rightContainer = new Table();
        this.rightContainer.top();
        this.add(this.rightContainer).grow().uniform().padLeft(13.0f);

        this.subTabBar = new auh(this.h) {
            private acy bg = acy.a("mainimg/46", 20);

            @Override
            public void draw(Batch batch, float parentAlpha) {
                this.h.a(this.bg.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
                super.draw(batch, parentAlpha);
            }
        };
        this.subTabBar.left().padLeft(5.0f).padRight(5.0f);

        ButtonGroup<SubTabBtn> group = new ButtonGroup<SubTabBtn>();
        this.infoBtn = new SubTabBtn(this.h, "Thông tin");
        this.skillBtn = new SubTabBtn(this.h, "Kỹ năng");
        group.add(this.infoBtn);
        group.add(this.skillBtn);
        this.subTabBar.add(this.infoBtn).size(200.0f, 58.0f);
        this.subTabBar.add(this.skillBtn).size(200.0f, 58.0f);

        this.b = new aok(this.h);
        this.skillPane = new ReadOnlyPetSkillPane(this.h);
        this.skillPane.setVisible(false);

        this.infoBtn.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                apt.this.b.setVisible(true);
                apt.this.skillPane.setVisible(false);
                apt.this.b.b(Gdx.graphics.getDeltaTime());
            }
        });
        this.skillBtn.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                apt.this.skillPane.setVisible(true);
                apt.this.b.setVisible(false);
                apt.this.skillPane.refreshFrom(afz.bh);
            }
        });

        rebuildRightMode(false);
    }

    private void rebuildRightMode(boolean isPet) {
        this.rightContainer.clearChildren();
        if (isPet) {
            this.rightContainer.add(this.subTabBar).height(66.0f).expandX().fill().padBottom(10.0f).row();
            Group bodyGroup = new Group();
            this.b.setFillParent(true);
            this.skillPane.setFillParent(true);
            bodyGroup.addActor(this.b);
            bodyGroup.addActor(this.skillPane);
            this.infoBtn.setChecked(true);
            this.b.setVisible(true);
            this.skillPane.setVisible(false);
            this.rightContainer.add(bodyGroup).grow();
        } else {
            this.b.setFillParent(false);
            this.b.setVisible(true);
            this.skillPane.setVisible(false);
            this.rightContainer.add(this.b).grow();
        }
    }

    @Override
    public void a(float dt) {
        aga data = afz.bh;
        boolean isPet = (data != null && data.f < 0);
        int curId = (data != null) ? data.f : 0;
        boolean idChanged = (curId != this.lastTargetId);
        boolean dataChanged = (data != this.lastDataRef);
        if (idChanged) {
            boolean prevPet = (this.lastTargetId < 0);
            if (this.lastTargetId == 0 || isPet != prevPet) {
                rebuildRightMode(isPet);
            } else if (isPet) {
                this.infoBtn.setChecked(true);
                this.b.setVisible(true);
                this.skillPane.setVisible(false);
            }
            this.lastTargetId = curId;
            if (this.a != null) {
                this.a.clearSlotsToPool();
            }
        }
        this.a.a((abh) null);
        this.a.a(data);
        this.a.a(dt);
        this.b.a((abh) null);
        this.b.a(data);
        if (idChanged || dataChanged) {
            this.lastDataRef = data;
            this.b.forceRefresh();
            if (isPet) {
                this.skillPane.refreshFrom(data);
            }
        }
    }

    @Override
    public void b(float dt) {
        this.a(dt);
        this.a.b(dt);
        if (this.b.isVisible()) {
            this.b.b(dt);
        }
    }

    private static class SubTabBtn extends akz {
        private final acy activeBg = acy.a("mainimg/50", 20);
        private final String label;

        SubTabBtn(acw graphics, String text) {
            super(graphics);
            this.label = text;
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            this.a.d();
            if (this.isChecked()) {
                this.a.a(this.activeBg.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
            }
            float ps = UiCrispUtil.physScale(this);
            this.a.a(
                aeh.g,
                this.label,
                UiCrispUtil.snap(this.getX() + this.getWidth() * 0.5f, ps),
                UiCrispUtil.snap(this.getY() + this.getHeight() * 0.5f, ps),
                acv.e,
                UiPalette.SIZE_BTN,
                this.isChecked() ? UiPalette.GOLD : UiPalette.WHITE
            );
            this.a.d();
        }
    }

    private static class ReadOnlyPetSkillPane extends aly {
        private final ButtonGroup<Button> btnGroup = new ButtonGroup<Button>();
        private final Pool<aoi.a> slotPool = new Pool<aoi.a>() {
            @Override
            protected aoi.a newObject() {
                final aoi.a cell = new aoi.a(ReadOnlyPetSkillPane.this.h);
                ReadOnlyPetSkillPane.this.btnGroup.add(cell);
                cell.addListener(new ClickListener() {
                    @Override
                    public void clicked(InputEvent event, float x, float y) {
                        selectSlot(cell);
                    }
                });
                return cell;
            }
        };
        private final Table rowTable;
        private final TextraLabel descLabel;
        private aoi.a selectedCell;

        ReadOnlyPetSkillPane(acw graphics) {
            super(graphics);
            this.top();

            auh topBox = new auh(this.h) {
                private acy bg = acy.a("mainimg/46", 7);

                @Override
                public void draw(Batch batch, float parentAlpha) {
                    this.h.d();
                    this.h.a(this.bg.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
                    super.draw(batch, parentAlpha);
                }
            };
            this.rowTable = new Table().left();
            ScrollPane spTop = avb.a((Actor) this.rowTable, false);
            topBox.add(spTop).expand().fill();
            this.add(topBox).height(114.0f).expandX().fill().padBottom(8.0f).row();

            auh descBox = new auh(this.h) {
                private acy bg = acy.a("mainimg/46", 7);

                @Override
                public void draw(Batch batch, float parentAlpha) {
                    this.h.d();
                    this.h.a(this.bg.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
                    super.draw(batch, parentAlpha);
                }
            };
            Table descInner = new Table().top().left();
            ScrollPane spDesc = avb.a((Actor) descInner, false);
            descBox.add(spDesc).expand().fill().pad(10.0f);
            this.descLabel = new TextraLabel("", aeh.a(aeh.g, 24, Color.WHITE, 2.7f));
            this.descLabel.setAlignment(10);
            this.descLabel.setWrap(true);
            descInner.add(this.descLabel).grow();
            this.add(descBox).grow();
        }

        private void selectSlot(aoi.a cell) {
            this.selectedCell = cell;
            if (cell == null) {
                this.descLabel.setText(UiPalette.TAG_GOLD + "Đệ tử chưa mở kỹ năng nào.[reset]");
                return;
            }
            // Read skill via reflection-free helper on cell if needed — wait: aoi.a.e is private in aoi, so let's expose package-private getter in aoi.a!
            aje sk = cell.getSkill();
            if (sk != null && sk.at != null) {
                int sid = sk.at.a;
                String raw = (sk.au != null) ? sk.au.n : (sk.at.f.size > 0 ? sk.at.f.get(0).n : "");
                String body = UiPalette.normalizeMarkupTags(raw);
                if (sid == 33 || sid == 34 || sid == 35) {
                    String rep = body.replaceAll("(?i)(Th\\u1eddi gian h\\u1ed3i|H\\u1ed3i chi\\u00eau)\\s*:\\s*[0-9.,]+\\s*(gi\\u00e2y|ms|s)", "$1: 1 gi\u00e2y (c\u1ed1 \u0111\u1ecbnh \u0110\u1ec7 t\u1eed)");
                    if (rep.equals(body)) {
                        rep = body + "\n" + UiPalette.TAG_WHITE + "Th\u1eddi gian h\u1ed3i \u0110\u1ec7 t\u1eed: " + UiPalette.TAG_GOLD + "1.0 gi\u00e2y" + UiPalette.TAG_WHITE + " (c\u1ed1 \u0111\u1ecbnh)[reset]";
                    }
                    body = rep;
                }
                String lvBadge = (sk.au != null)
                    ? (" " + UiPalette.TAG_WHITE + "(" + UiPalette.TAG_GOLD + "Cấp " + sk.au.a + UiPalette.TAG_WHITE + ")[reset]")
                    : "";
                this.descLabel.setText(UiPalette.TAG_GOLD + sk.at.b + "[reset]" + lvBadge + "\n" + UiPalette.TAG_WHITE + sk.at.d + "\n" + body);
            } else {
                this.descLabel.setText("");
            }
        }

        private void freeSkillSlotsToPool() {
            for (Actor child : this.rowTable.getChildren()) {
                if (child instanceof aoi.a) {
                    this.slotPool.free((aoi.a) child);
                }
            }
            this.rowTable.clearChildren();
            this.selectedCell = null;
        }

        void refreshFrom(aga data) {
            if (data == null || data.bd == null) {
                freeSkillSlotsToPool();
                this.descLabel.setText("");
                return;
            }
            int want = data.bd.length;
            if (this.rowTable.getChildren().size != want) {
                freeSkillSlotsToPool();
                for (int idx = 0; idx < want; idx++) {
                    aoi.a cell = this.slotPool.obtain();
                    this.rowTable.add(cell).size(100.0f).pad(5.0f);
                }
            }
            for (int idx = 0; idx < want; idx++) {
                int[] pair = data.bd[idx];
                aoi.a cell = (aoi.a) this.rowTable.getChild(idx);
                cell.a((aez.a) null);
                try {
                    cell.a((pair != null && pair.length >= 2 && pair[0] > 0) ? new aje(pair[0], (byte) pair[1]) : null);
                } catch (Throwable ignored) {
                    cell.a((aje) null);
                }
            }
            if (this.selectedCell == null && want > 0) {
                Actor first = this.rowTable.getChild(0);
                if (first instanceof aoi.a) {
                    ((aoi.a) first).setChecked(true);
                    this.selectedCell = (aoi.a) first;
                }
            }
            selectSlot(this.selectedCell);
        }
    }
}
