import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.ui.Button;
import com.badlogic.gdx.scenes.scene2d.ui.ButtonGroup;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Pool;
import com.github.tommyettinger.textra.TextraLabel;

/**
 * Cleaned PetSkillTable (aoi):
 *  - Removes legacy 50-gem skill reroll button and '+' early-unlock slot; slots 2/3/4 auto-unlock at Lv.10/25/40, reroll via Shenron.
 *  - Hides direct upgrade button; Disciple skills are upgraded exclusively via #518..#521 cards in Bag (Mr. Satan).
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public class aoi extends aly {
    private static final java.util.regex.Pattern COOLDOWN_RE = java.util.regex.Pattern.compile(
        "(?i)(Th\\u1eddi gian h\\u1ed3i|H\\u1ed3i chi\\u00eau)\\s*:\\s*[0-9.,]+\\s*(gi\\u00e2y|ms|s)");
    private static final String PET_SKILL_MILESTONE_HINT =
        UiPalette.TAG_WHITE + "Tự mở kỹ năng ở " + UiPalette.TAG_GOLD + "Lv.10 / Lv.25 / Lv.40"
            + UiPalette.TAG_WHITE + " · Đổi chiêu qua " + UiPalette.TAG_GOLD + "Rồng Thần[reset]";
    private static final String PET_SKILL_UPGRADE_CARD_HINT =
        UiPalette.TAG_WHITE + "Dùng thẻ " + UiPalette.TAG_GOLD + "Nâng kỹ năng Đệ tử"
            + UiPalette.TAG_WHITE + " trong Hành trang (Mr. Satan)[reset]";

    private ButtonGroup<Button> a = new ButtonGroup<Button>();
    private Pool<a> b = new Pool<a>() {
        @Override
        protected a newObject() {
            final a slot = new a(aoi.this.h);
            aoi.this.a.add(slot);
            slot.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    aoi.this.a(slot);
                }
            });
            return slot;
        }
    };
    private Table d;
    private Table e;
    private TextraLabel f;
    private a g;
    private TextraLabel j;
    private alg l;
    private String lastBodyText = "";
    private String lastHintText = PET_SKILL_MILESTONE_HINT;
    private a lastSelectedSlot;
    private int lastSelectedSkillId = Integer.MIN_VALUE;
    private int lastSelectedSkillLv = Integer.MIN_VALUE;
    private String lastGuideRaw;

    public aoi(acw graphics) {
        super(graphics);
        this.a();
    }

    private void a() {
        this.top();
        this.d();
        this.e();
    }

    private void d() {
        auh box = new auh(this.h) {
            acy bg = acy.a("mainimg/46", 7);

            @Override
            public void draw(Batch batch, float parentAlpha) {
                this.h.d();
                this.h.a(this.bg.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
                super.draw(batch, parentAlpha);
            }
        };
        this.d = new Table();
        ScrollPane scrollPane = avb.a((Actor) this.d, false);
        this.d.left();
        box.add(scrollPane).expand().fill();
        this.add(box).height(114.0f).expandX().fill().padBottom(8.0f).row();
    }

    private void e() {
        auh box = new auh(this.h) {
            acy bg = acy.a("mainimg/46", 7);

            @Override
            public void draw(Batch batch, float parentAlpha) {
                this.h.d();
                this.h.a(this.bg.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
                super.draw(batch, parentAlpha);
            }
        };
        this.e = new Table();
        ScrollPane scrollPane = avb.a((Actor) this.e, false);
        this.e.top().left();
        box.add(scrollPane).expand().fill().pad(8.0f).row();
        this.add(box).grow().row();

        this.f = new TextraLabel("", aeh.a(aeh.g, (int) UiPalette.SIZE_DESC, Color.WHITE, 2.7f));
        this.f.setAlignment(10);
        this.f.setWrap(true);
        this.e.add(this.f).grow();

        Table bottomBar = new Table().left().pad(5.0f, 8.0f, 5.0f, 8.0f);
        box.add(bottomBar).minHeight(54.0f).growX();
        this.j = new TextraLabel(PET_SKILL_MILESTONE_HINT, aeh.a(aeh.g, (int) UiPalette.SIZE_DESC, Color.WHITE, 2.7f));
        this.j.setAlignment(Align.left);
        this.j.setWrap(true);
        bottomBar.add(this.j).grow();

        this.l = new alg(this.h, aeh.g, (int) UiPalette.SIZE_BTN, "");
        this.l.setVisible(false);
    }

    private void setBodyText(String text) {
        String next = (text != null) ? text : "";
        if (!next.equals(this.lastBodyText)) {
            this.lastBodyText = next;
            this.f.setText(next);
        }
    }

    private void setHintText(String text) {
        String next = (text != null) ? text : "";
        if (!next.equals(this.lastHintText)) {
            this.lastHintText = next;
            this.j.setText(next);
        }
    }

    private static String applyFixedPetBeamCooldownText(int skillId, String rawDesc) {
        if (rawDesc == null) return "";
        String norm = UiPalette.normalizeMarkupTags(rawDesc);
        if (skillId != 33 && skillId != 34 && skillId != 35) {
            return norm;
        }
        String replaced = COOLDOWN_RE.matcher(norm).replaceAll("$1: 1 gi\u00e2y (c\u1ed1 \u0111\u1ecbnh \u0110\u1ec7 t\u1eed)");
        if (replaced.equals(norm)) {
            replaced = norm + "\n" + UiPalette.TAG_WHITE + "Th\u1eddi gian h\u1ed3i \u0110\u1ec7 t\u1eed: " + UiPalette.TAG_GOLD + "1.0 gi\u00e2y" + UiPalette.TAG_WHITE + " (c\u1ed1 \u0111\u1ecbnh)[reset]";
        }
        return replaced;
    }

    private static boolean strEquals(String a, String b) {
        return a == b || (a != null && a.equals(b));
    }

    private void a(a slot) {
        if (slot == null || this.f == null || this.j == null || this.l == null) {
            return;
        }
        this.g = slot;
        if (this.g.f != null) {
            aez.a passive = this.g.f;
            this.lastSelectedSlot = slot;
            this.lastSelectedSkillId = -2;
            this.lastSelectedSkillLv = passive.a;
            setBodyText(UiPalette.TAG_WHITE + passive.b + "[reset]");
            setHintText(PET_SKILL_MILESTONE_HINT);
            this.j.setVisible(true);
            this.l.setVisible(false);
        } else if (this.g.e != null && this.g.e.at != null) {
            aje sk = this.g.e;
            int sid = sk.at.a;
            this.lastSelectedSlot = slot;
            this.lastSelectedSkillId = sid;
            this.lastSelectedSkillLv = (sk.au != null) ? sk.au.a : 0;
            String firstDesc = (sk.at.f != null && sk.at.f.size > 0 && sk.at.f.get(0) != null) ? sk.at.f.get(0).n : "";
            String body = (sk.au != null)
                ? applyFixedPetBeamCooldownText(sid, sk.au.n)
                : (UiPalette.TAG_RED + "Chưa học:\n[reset]" + applyFixedPetBeamCooldownText(sid, firstDesc));
            String lvBadge = (sk.au != null)
                ? (" " + UiPalette.TAG_WHITE + "(" + UiPalette.TAG_GOLD + "Cấp " + sk.au.a + UiPalette.TAG_WHITE + ")[reset]")
                : "";
            setBodyText(
                UiPalette.TAG_GOLD + sk.at.b + "[reset]" + lvBadge + "\n"
                    + UiPalette.TAG_WHITE + sk.at.d + "\n" + body + "\n" + PET_SKILL_MILESTONE_HINT
            );
            ajf.a nextLv = (sk.au == null)
                ? ((sk.at.f != null && sk.at.f.size > 0) ? sk.at.f.first() : null)
                : sk.au.o;
            setHintText((nextLv != null) ? PET_SKILL_UPGRADE_CARD_HINT : PET_SKILL_MILESTONE_HINT);
            this.j.setVisible(true);
            this.l.setVisible(false);
        } else {
            this.f();
        }
    }

    private void f() {
        this.g = null;
        this.lastSelectedSlot = null;
        this.lastSelectedSkillId = -1;
        this.lastSelectedSkillLv = -1;
        this.lastGuideRaw = afz.h;
        if (this.f != null) {
            String guide = (afz.h != null && !afz.h.trim().isEmpty())
                ? UiPalette.normalizeMarkupTags(afz.h.replace("[#ffd166]", UiPalette.TAG_GOLD))
                : PET_SKILL_MILESTONE_HINT;
            setBodyText(guide);
        }
        if (this.j != null) {
            setHintText(PET_SKILL_MILESTONE_HINT);
            this.j.setVisible(true);
        }
        if (this.l != null) {
            this.l.setVisible(false);
        }
    }

    @Override
    public void a(float dt) {
        if (afz.d == null || afz.d.bd == null || this.d == null) {
            return;
        }
        int wantChildren = afz.d.bd.length;
        if (wantChildren != this.d.getChildren().size) {
            this.g = null;
            this.lastSelectedSlot = null;
            this.lastSelectedSkillId = Integer.MIN_VALUE;
            this.lastSelectedSkillLv = Integer.MIN_VALUE;
            for (Actor actor : this.d.getChildren()) {
                if (actor instanceof a) {
                    this.b.free((a) actor);
                }
            }
            this.d.clear();
            for (int idx = 0; idx < wantChildren; idx++) {
                a cell = this.b.obtain();
                this.d.add(cell).size(100.0f).pad(5.0f);
            }
            if (wantChildren > 0) {
                Actor first = this.d.getChild(0);
                if (first instanceof a) {
                    ((a) first).setChecked(true);
                    this.g = (a) first;
                }
            } else {
                this.f();
            }
        }
        for (int idx = 0; idx < wantChildren; idx++) {
            int[] pair = afz.d.bd[idx];
            a cell = (a) this.d.getChild(idx);
            cell.a((aez.a) null);
            aje cur = cell.getSkill();
            if (pair != null && pair.length >= 2 && pair[0] > 0) {
                int wantId = pair[0];
                byte wantLv = (byte) pair[1];
                boolean same = cur != null && cur.at != null && cur.at.a == wantId
                    && ((cur.au == null && wantLv <= 0) || (cur.au != null && cur.au.a == wantLv));
                if (!same) {
                    try {
                        cell.a(new aje(wantId, wantLv));
                    } catch (Throwable ignored) {
                        cell.a((aje) null);
                    }
                }
            } else if (cur != null) {
                cell.a((aje) null);
            }
        }
        if (this.g != null) {
            int curId = -1;
            int curLv = -1;
            if (this.g.f != null) {
                curId = -2;
                curLv = this.g.f.a;
            } else if (this.g.e != null && this.g.e.at != null) {
                curId = this.g.e.at.a;
                curLv = (this.g.e.au != null) ? this.g.e.au.a : 0;
            }
            if (curId == -1) {
                if (this.lastSelectedSkillId != -1 || !strEquals(this.lastGuideRaw, afz.h)) {
                    this.a(this.g);
                }
            } else if (this.g != this.lastSelectedSlot || curId != this.lastSelectedSkillId || curLv != this.lastSelectedSkillLv) {
                this.a(this.g);
            }
        } else if (this.lastSelectedSlot != null || this.lastSelectedSkillId != -1 || !strEquals(this.lastGuideRaw, afz.h)) {
            this.f();
        }
    }

    public static class a extends akz {
        private acy b = acy.a("mainimg/45", 12);
        private acy c = acy.a("mainimg/47", 12);
        private float d = 5.0f;
        private aje e;
        private aez.a f;
        private int lastSkLv = -1;
        private String cachedSkLv = "";
        private int lastPasLv = -1;
        private String cachedPasLv = "";

        public a(acw graphics) {
            super(graphics);
        }

        public void a(aje sk) {
            this.e = sk;
        }

        public aje getSkill() {
            return this.e;
        }

        public void a(aez.a pas) {
            this.f = pas;
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            this.a.d();
            if (!this.isChecked() && this.isPressed()) {
                this.a.a(akx.a.b);
            }
            if (this.isChecked()) {
                this.a.a(
                    this.c.a(),
                    this.getX() + this.getWidth() / 2.0f,
                    this.getY() + this.getHeight() / 2.0f,
                    this.getWidth() + 10.0f,
                    this.getHeight() + 10.0f,
                    acv.e
                );
            } else {
                this.a.a(this.b.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
            }
            if (this.e != null && this.e.at != null) {
                if (this.e.au == null) {
                    this.a.a(akx.a.g);
                }
                acx icon = acx.a(this.e.at.e);
                this.a.b(
                    icon,
                    this.getX() + this.d,
                    this.getY() + this.d,
                    this.getWidth() - 2.0f * this.d,
                    this.getHeight() - 2.0f * this.d,
                    0.0f,
                    acv.g
                );
                if (this.e.au != null) {
                    int lv = (int) this.e.au.a;
                    if (lv != this.lastSkLv) {
                        this.lastSkLv = lv;
                        this.cachedSkLv = Integer.toString(lv);
                    }
                    this.a.a(
                        aeh.g,
                        this.cachedSkLv,
                        this.getX() + this.getWidth() - 10.0f,
                        this.getY() + 10.0f,
                        acv.i,
                        UiPalette.SIZE_DESC,
                        UiPalette.GOLD
                    );
                }
            } else if (this.f != null) {
                acx icon = acx.a(this.f.d);
                this.a.b(
                    icon,
                    this.getX() + this.d,
                    this.getY() + this.d,
                    this.getWidth() - 2.0f * this.d,
                    this.getHeight() - 2.0f * this.d,
                    0.0f,
                    acv.g
                );
                if (this.f.a != this.lastPasLv) {
                    this.lastPasLv = this.f.a;
                    this.cachedPasLv = Integer.toString(this.f.a);
                }
                this.a.a(
                    aeh.g,
                    this.cachedPasLv,
                    this.getX() + this.getWidth() - 10.0f,
                    this.getY() + 10.0f,
                    acv.i,
                    UiPalette.SIZE_DESC,
                    UiPalette.GOLD
                );
            }
            this.a.d();
            super.draw(batch, parentAlpha);
        }
    }
}
