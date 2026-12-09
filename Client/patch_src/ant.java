import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;

/**
 * PlayerTargetHud (ant in tlr103) scaled cleanly (+15% = 496x174) with centered >=24pt barmeneb text:
 *  - NPC clicks leave ant hidden (handled 100% natively by anf.a(xy) -> arrow indicator above NPC).
 *  - Dynamic sx/sy scaling from 431x151 frame, centered HP/KI/Lv/Name on 0.5f.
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

    private long lastHp = -1L, lastMaxHp = -1L;
    private long lastMp = -1L, lastMaxMp = -1L;
    private int lastLv = -1;
    private String cachedHpText = "";
    private String cachedMpText = "";
    private String cachedLvText = "";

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
        this.k.setTouchable(Touchable.disabled);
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
        SocialActionPopupHelper.openPlayerPopup(
            this,
            x,
            y - 150.0f,
            this.l.a,
            this.l.r(),
            false,
            false
        );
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
    public void sizeChanged() {
        super.sizeChanged();
        if (this.k == null) {
            return;
        }
        float sx = (this.getWidth() > 0.0f) ? (this.getWidth() / 431.0f) : 1.0f;
        float sy = (this.getHeight() > 0.0f) ? (this.getHeight() / 151.0f) : 1.0f;
        this.k.setSize(219.0f * sx, 30.0f * sy);
        this.k.setPosition(180.0f * sx, 23.0f * sy);
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        this.a(Gdx.graphics.getDeltaTime());
        if (this.l == null || this.l.t == null) {
            return;
        }
        float x = this.getX();
        float y = this.getY();
        float sx = (this.getWidth() > 0.0f) ? (this.getWidth() / 431.0f) : 1.0f;
        float sy = (this.getHeight() > 0.0f) ? (this.getHeight() / 151.0f) : 1.0f;
        float ps = UiCrispUtil.physScale(this);

        if (this.isPressed()) {
            this.a.a(akx.a.b);
        }
        this.a.a(b);
        float avCx = x + 73.0f * sx;
        float avCy = y + 77.0f * sy;
        float avBgW = (float) this.c.b() * sx;
        float avBgH = (float) this.c.c() * sy;
        this.a.b(this.c, avCx, avCy, avBgW, avBgH, 0.0f, acv.e);
        this.a.d();
        this.a.a(this.g, avCx, avCy, avBgW, avBgH, acv.e, this.j);

        int avatarIconId = this.l.t.c;
        if (this.l.a < 0) {
            if (abh.aa() != null && this.l.a == -abh.aa().a && afz.d != null && isPetAvatarIcon(afz.d.i)) {
                avatarIconId = afz.d.i;
            } else if (!isPetAvatarIcon(avatarIconId)) {
                avatarIconId = 118100;
            }
        }
        acx avatarTex = acx.a(avatarIconId);
        if (avatarTex != null) {
            this.a.b(avatarTex, x + 74.5f * sx, avCy, (float) avatarTex.b() * sx, (float) avatarTex.c() * sy, 0.0f, acv.e);
        }
        this.a.b(this.f, x, y, this.getWidth(), this.getHeight(), 0.0f, acv.g);

        long curHp = Math.max(0L, this.l.t.j);
        long maxHp = Math.max(1L, this.l.t.o);
        if (curHp != this.lastHp || maxHp != this.lastMaxHp) {
            this.lastHp = curHp;
            this.lastMaxHp = maxHp;
            this.cachedHpText = HudTextUtil.formatPair(curHp, maxHp);
        }

        long curMp = Math.max(0L, this.l.t.k);
        long maxMp = Math.max(1L, this.l.t.p);
        if (curMp != this.lastMp || maxMp != this.lastMaxMp) {
            this.lastMp = curMp;
            this.lastMaxMp = maxMp;
            this.cachedMpText = HudTextUtil.formatPair(curMp, maxMp);
        }

        int lv = this.l.t.g;
        if (lv != this.lastLv) {
            this.lastLv = lv;
            this.cachedLvText = Integer.toString(lv);
        }

        float barX = x + 161.0f * sx;
        float hpBarY = y + 106.0f * sy;
        float hpBarW = (float) this.d.b() * sx;
        float barH = 26.0f * sy;
        HudTextUtil.drawScaledBar(this.a, this.d, barX, hpBarY, hpBarW, barH, this.h);
        HudTextUtil.drawFittedCentered(
            this.a,
            aeh.g,
            this.cachedHpText,
            UiCrispUtil.snap(barX + hpBarW * 0.5f, ps),
            UiCrispUtil.snap(hpBarY + barH * 0.5f, ps),
            25.0f,
            24.0f,
            hpBarW - 14.0f,
            Color.WHITE
        );

        float kiBarY = y + 72.0f * sy;
        float kiBarW = (float) this.e.b() * sx;
        HudTextUtil.drawScaledBar(this.a, this.e, barX, kiBarY, kiBarW, barH, this.i);
        HudTextUtil.drawFittedCentered(
            this.a,
            aeh.g,
            this.cachedMpText,
            UiCrispUtil.snap(barX + kiBarW * 0.5f, ps),
            UiCrispUtil.snap(kiBarY + barH * 0.5f, ps),
            25.0f,
            24.0f,
            kiBarW - 14.0f,
            Color.WHITE
        );

        this.a.a(
            aeh.g,
            this.cachedLvText,
            UiCrispUtil.snap(x + 144.0f * sx, ps),
            UiCrispUtil.snap(y + 25.0f * sy, ps),
            acv.e,
            25.0f,
            Color.WHITE
        );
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
        private String lastRawName;
        private String cachedDisp = "";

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
            String raw = target.r();
            if (raw != this.lastRawName && (raw == null || !raw.equals(this.lastRawName))) {
                this.lastRawName = raw;
                this.cachedDisp = (raw != null && !raw.isEmpty() && raw.charAt(0) == '#') ? raw.substring(1) : (raw != null ? raw : "");
            }
            float ps = UiCrispUtil.physScale(this);
            HudTextUtil.drawFittedCentered(
                this.h,
                aeh.e,
                this.cachedDisp,
                UiCrispUtil.snap(this.getX() + this.getWidth() * 0.5f, ps),
                UiCrispUtil.snap(this.getY() + this.getHeight() * 0.5f, ps),
                27.0f,
                24.0f,
                this.getWidth() - 18.0f,
                akx.a.d
            );
        }
    }
}
