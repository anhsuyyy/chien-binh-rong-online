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
 * Cleaned PetSkillTable (aoi):
 *  - Removes the unused empty top passive-skill brown container (this.c) completely!
 *  - Displays ONLY the clean 4-slot Disciple skill row + skill description & Open/Change Skill button.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public class aoi extends aly {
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
    private akz i;
    private TextraLabel j;
    private alg k;
    private alg l;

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

        this.i = new akz(this.h) {
            private acy selPatch = acy.a("mainimg/47", 12);
            private acx plusIcon = acx.a(14307);

            @Override
            public void draw(Batch batch, float parentAlpha) {
                if (this.isChecked()) {
                    this.a.a(
                        this.selPatch.a(),
                        this.getX() + this.getWidth() / 2.0f,
                        this.getY() + this.getHeight() / 2.0f,
                        this.getWidth() + 10.0f,
                        this.getHeight() + 10.0f,
                        acv.e
                    );
                }
                this.a.a(this.isPressed() ? akx.a.b : Color.WHITE);
                this.a.b(this.plusIcon, this.getX(), this.getY(), this.getWidth(), this.getHeight(), 0.0f, acv.g);
                this.a.d();
            }
        };
        this.a.add(this.i);
        this.i.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                aoi.this.f();
            }
        });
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

        this.f = new TextraLabel("", aeh.a(aeh.g, 24, Color.WHITE, 2.7f));
        this.f.setAlignment(10);
        this.f.setWrap(true);
        this.e.add(this.f).grow();

        Table bottomBar = new Table().right().pad(5.0f);
        box.add(bottomBar).height(50.0f).growX();
        this.j = new TextraLabel("", aeh.a(aeh.g, 24));
        bottomBar.add(this.j).grow();
        this.j.setAlignment(10);

        Group btnGroup = new Group();
        bottomBar.add(btnGroup).size(160.0f, 50.0f).right();
        this.k = new alg(this.h, aeh.g, 24, "Đổi kỹ năng");
        btnGroup.addActor(this.k);
        this.k.setFillParent(true);
        this.k.setVisible(false);

        this.l = new alg(this.h, aeh.g, 24, "");
        btnGroup.addActor(this.l);
        this.l.setFillParent(true);
        this.l.setVisible(false);

        this.k.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                if (!afz.g) {
                    return;
                }
                adz.a().bm();
            }
        });
        this.l.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                aje sel = (aoi.this.g != null) ? aoi.this.g.e : null;
                if (sel == null || sel.at == null) {
                    return;
                }
                adz.a().cw(sel.at.a);
            }
        });
    }

    private static String applyFixedPetBeamCooldownText(int skillId, String rawDesc) {
        if (rawDesc == null) return "";
        String norm = UiPalette.normalizeMarkupTags(rawDesc);
        if (skillId != 33 && skillId != 34 && skillId != 35) {
            return norm;
        }
        String replaced = norm.replaceAll("(?i)(Th\\u1eddi gian h\\u1ed3i|H\\u1ed3i chi\\u00eau)\\s*:\\s*[0-9.,]+\\s*(gi\\u00e2y|ms|s)", "$1: 1 gi\u00e2y (c\u1ed1 \u0111\u1ecbnh \u0110\u1ec7 t\u1eed)");
        if (replaced.equals(norm)) {
            replaced = norm + "\n" + UiPalette.TAG_WHITE + "Th\u1eddi gian h\u1ed3i \u0110\u1ec7 t\u1eed: " + UiPalette.TAG_GOLD + "1.0 gi\u00e2y" + UiPalette.TAG_WHITE + " (c\u1ed1 \u0111\u1ecbnh)[reset]";
        }
        return replaced;
    }

    private void a(a slot) {
        if (slot == null) {
            return;
        }
        this.g = slot;
        if (this.g.f != null) {
            aez.a passive = this.g.f;
            this.f.setText(UiPalette.TAG_WHITE + passive.b + "[reset]");
            this.j.setVisible(false);
            this.l.setVisible(false);
            this.k.setVisible(false);
        } else if (this.g.e != null && this.g.e.at != null) {
            aje sk = this.g.e;
            int sid = sk.at.a;
            String body = (sk.au != null)
                ? applyFixedPetBeamCooldownText(sid, sk.au.n)
                : (UiPalette.TAG_RED + "Chưa học:\n[reset]" + applyFixedPetBeamCooldownText(sid, sk.at.f.get(0).n));
            String lvBadge = (sk.au != null)
                ? (" " + UiPalette.TAG_WHITE + "(" + UiPalette.TAG_GOLD + "Cấp " + sk.au.a + UiPalette.TAG_WHITE + ")[reset]")
                : "";
            this.f.setText(UiPalette.TAG_GOLD + sk.at.b + "[reset]" + lvBadge + "\n" + UiPalette.TAG_WHITE + sk.at.d + "\n" + body);
            ajf.a nextLv = (sk.au == null) ? sk.at.f.first() : sk.au.o;
            if (nextLv != null) {
                String countTag = (afz.bf >= nextLv.r) ? UiPalette.TAG_GREEN : UiPalette.TAG_RED;
                this.j.setText(UiPalette.TAG_WHITE + "Sách kỹ năng: " + countTag + afz.bf + UiPalette.TAG_WHITE + "/" + UiPalette.TAG_GOLD + nextLv.r + "[reset]");
            }
            this.l.a(sk.au == null ? "Học kỹ năng" : "Nâng cấp");
            this.j.setVisible(nextLv != null);
            this.l.setVisible(nextLv != null);
            this.k.setVisible(false);
        } else {
            this.k.setVisible(false);
        }
    }

    private void f() {
        this.g = null;
        String guide = (afz.h != null)
            ? UiPalette.normalizeMarkupTags(afz.h.replace("[#ffd166]", UiPalette.TAG_GOLD).replace("[#85FF4D]", UiPalette.TAG_GREEN))
            : "";
        this.f.setText(guide);
        this.k.setVisible(afz.g);
        this.l.setVisible(false);
        this.j.setVisible(false);
    }

    @Override
    public void a(float dt) {
        if (afz.d == null || afz.d.bd == null) {
            return;
        }
        int wantChildren = afz.d.bd.length + (afz.g ? 1 : 0);
        if (wantChildren != this.d.getChildren().size) {
            for (Actor actor : this.d.getChildren()) {
                if (actor instanceof a) {
                    this.b.free((a) actor);
                }
            }
            this.d.clear();
            for (int idx = 0; idx < afz.d.bd.length; idx++) {
                a cell = this.b.obtain();
                this.d.add(cell).size(100.0f).pad(5.0f);
            }
            if (afz.g) {
                this.d.add(this.i).size(100.0f).pad(5.0f);
            }
            if (afz.d.bd.length > 0 && this.g == null) {
                Actor first = this.d.getChild(0);
                if (first instanceof a) {
                    ((a) first).setChecked(true);
                    this.g = (a) first;
                }
            } else if (afz.d.bd.length == 0 && afz.g) {
                this.f();
            }
        }
        for (int idx = 0; idx < afz.d.bd.length; idx++) {
            int[] pair = afz.d.bd[idx];
            a cell = (a) this.d.getChild(idx);
            cell.a((aez.a) null);
            try {
                cell.a((pair != null && pair.length >= 2 && pair[0] > 0) ? new aje(pair[0], (byte) pair[1]) : null);
            } catch (Throwable ignored) {
                cell.a((aje) null);
            }
        }
        if (this.g != null) {
            this.a(this.g);
        } else {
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
