import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Array;

/**
 * PlayerTargetHud (ant in tlr103) synced to original tlr103 layout, dimensions, coordinates & fonts:
 *  - NPC clicks leave ant hidden (handled 100% natively by anf.a(xy) -> arrow indicator above NPC).
 *  - Original 431x151 frame, 219x30 name pill at (180, 23) with aeh.e, HP/KI/Lv with aeh.g.
 *  - Preserves 2 safety guards:
 *      (a) Boss entities (target.a >= 100_000) route cleanly to anr (Mob/Boss HP bar).
 *      (b) Disciple entities (target.a < 0) lock true Disciple face avatar and open Tab 3 / cmd=53 inspector.
 */
public class ant extends akz {
    private static final Color b = new Color(0.2901961f, 0.20784314f, 0.14901961f, 1.0f);

    private acx c;
    private acx d;
    private acx e;
    private acx f;
    private acz g;
    private float h;
    private float i;
    private float j;
    private a k;
    private abh l;
    private long m;
    private long n;

    public ant(acw graphics) {
        super(graphics);
        this.c = acx.a("mainimg/103");
        this.d = acx.a("mainimg/102");
        this.e = acx.a("mainimg/101");
        this.f = acx.a("mainimg/99");

        this.g = new acz(acx.a("mainimg/103").d());
        this.g.a(true);
        this.g.a(true, true);
        this.g.a(new Color(1.0f, 0.9019608f, 0.2509804f, 1.0f));

        this.k = new a(this.a, this);
        this.k.setSize(219.0f, 30.0f);
        this.k.setPosition(180.0f, 23.0f);
        this.addActor(this.k);

        this.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                ant.a(ant.this, x, y - 150.0f);
            }
        });
    }

    public void a(abh target) {
        if (target != null && target.a >= 100_000) {
            this.l = null;
            this.setVisible(false);
            anr.setBossTargetGlobal(target);
            return;
        }
        anr.clearBossTargetGlobal();
        this.l = target;
        this.setVisible(this.l != null);
    }

    private void a(float x, float y) {
        if (this.l == null || this.l.a >= 100_000 || abh.aa() == null) {
            return;
        }
        if (this.l.a < 0) {
            ye ui = (xk.a != null && xk.a.a() != null) ? xk.a.a().k() : null;
            if (this.l.a == -abh.aa().a && ui != null && afz.d != null) {
                ui.k();
                alv panel = ui.bh();
                if (panel != null) {
                    panel.a(3, true);
                    panel.a(3);
                }
            } else {
                adz.a().be(this.l.a);
            }
            return;
        }
        Array<atu.a> menu = new Array<atu.a>();
        menu.add(atu.b.a(Integer.valueOf(this.l.a)));
        if (afz.k != null) {
            ajn myMember = afz.k.a(abh.aa().a);
            if (myMember != null && myMember.c == 0) {
                menu.add(atu.a.a(Integer.valueOf(this.l.a)));
            }
        }
        if (afz.cm != null) {
            afg pt = afz.cm.a(abh.aa().a);
            if (pt != null && pt.a == 0 && this.l.aq != null && this.l.aq.i == -1) {
                menu.add(atu.q.a(Integer.valueOf(this.l.a)));
            }
        }
        menu.add(atu.e.a(Integer.valueOf(this.l.a)));
        menu.add(atu.f.a(Integer.valueOf(this.l.a)));
        menu.add(atu.g.a(Integer.valueOf(this.l.a)));
        menu.add(atu.h.a(Integer.valueOf(this.l.a)));
        atu.a().a(this, x, y, menu);
    }

    private void a(float dt) {
        if (this.l == null || this.l.t == null) {
            return;
        }
        long maxHp = Math.max(1L, this.l.t.o);
        long maxMp = Math.max(1L, this.l.t.p);
        this.h = Math.max(0.0f, Math.min(1.0f, ((float) this.l.t.j * 1.0f) / (float) maxHp));
        this.i = Math.max(0.0f, Math.min(1.0f, ((float) this.l.t.k * 1.0f) / (float) maxMp));
        this.a(this.l.t.h, this.l.t.i);
    }

    private void a(long exp, long maxExp) {
        if (this.m == exp && this.n == maxExp) {
            return;
        }
        this.m = exp;
        this.n = Math.max(1L, maxExp);
        this.j = (((float) this.m * 1.0f) / (float) this.n) * 360.0f;
        if (this.j > 360.0f) {
            this.j = 0.0f;
        }
    }

    private static boolean isPetAvatarIcon(int id) {
        return id >= 118100 && id <= 118600 && (id % 100) == 0;
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        this.a(Gdx.graphics.getDeltaTime());
        if (this.l == null || this.l.t == null) {
            return;
        }
        float x = this.getX();
        float y = this.getY();

        if (this.isPressed()) {
            this.a.a(akx.a.b);
        }
        this.a.a(b);
        this.a.b(this.c, x + 73.0f, y + 77.0f, 0.0f, acv.e);
        this.a.d();
        this.a.a(this.g, x + 73.0f, y + 77.0f, (float) this.c.b(), (float) this.c.c(), acv.e, this.j);

        int avatarIconId = this.l.t.c;
        if (this.l.a < 0) {
            if (abh.aa() != null && this.l.a == -abh.aa().a && afz.d != null && isPetAvatarIcon(afz.d.i)) {
                avatarIconId = afz.d.i;
            } else if (!isPetAvatarIcon(avatarIconId)) {
                avatarIconId = 118100;
            }
        }
        this.a.b(acx.a(avatarIconId), x + 74.5f, y + 77.0f, 0.0f, acv.e);
        this.a.b(this.f, x, y, this.getWidth(), this.getHeight(), 0.0f, acv.g);

        this.a.a(this.d, x + 161.0f, y + 106.0f, 0.0f, 0.0f, (float) this.d.b() * this.h, 26.0f, acv.g);
        this.a.a(
            aeh.g,
            this.l.t.j + " / " + this.l.t.o,
            x + 161.0f + (float) (this.d.b() / 2),
            y + 106.0f + (float) (this.d.c() * 5 / 7),
            acv.e,
            20.0f,
            Color.WHITE
        );

        this.a.a(this.e, x + 161.0f, y + 72.0f, 0.0f, 0.0f, (float) this.e.b() * this.i, 26.0f, acv.g);
        this.a.a(
            aeh.g,
            this.l.t.k + " / " + this.l.t.p,
            x + 161.0f + (float) (this.e.b() / 2),
            y + 72.0f + (float) (this.e.c() * 5 / 7),
            acv.e,
            20.0f,
            Color.WHITE
        );

        this.a.a(aeh.g, this.l.t.g + "", x + 144.0f, y + 25.0f, acv.e, 21.0f, Color.WHITE);
        this.a.d();
        super.draw(batch, parentAlpha);
    }

    static void a(ant hud, float x, float y) {
        hud.a(x, y);
    }

    static abh a(ant hud) {
        return hud.l;
    }

    static class a extends auh {
        private acx a;
        private ant b;

        public a(acw graphics, ant owner) {
            super(graphics);
            this.a = acx.a("mainimg/100");
            this.b = owner;
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            this.h.b(this.a, this.getX(), this.getY(), this.getWidth(), this.getHeight(), 0.0f, acv.g);
            abh target = ant.a(this.b);
            if (target == null) {
                return;
            }
            String disp = target.r();
            if (disp != null && !disp.isEmpty() && disp.charAt(0) == '#') {
                disp = disp.substring(1);
            }
            this.h.a(
                aeh.e,
                disp,
                this.getX() + this.getWidth() / 2.0f,
                this.getY() + (this.getHeight() * 4.0f) / 7.0f,
                acv.e,
                23.0f,
                akx.a.d
            );
        }
    }
}
