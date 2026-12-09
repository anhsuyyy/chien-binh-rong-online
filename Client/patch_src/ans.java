import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;

/**
 * MyPlayerHud (ans in tlr103) scaled cleanly (+15% = 496x174) with centered >=24pt barmeneb text:
 *  - Scales avatar circle, EXP ring, face icon, frame, HP/KI bars, Level circle & Name pill by getWidth()/getHeight().
 *  - Centers HP/KI/Lv/Name vertically on 0.5f (fixes tlr103 5/7 & 4/7 top bias on FreeType barmeneb).
 */
public class ans extends akz {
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
    private long l;
    private long m;

    private long lastHp = -1L, lastMaxHp = -1L;
    private long lastMp = -1L, lastMaxMp = -1L;
    private int lastLv = -1;
    private String cachedHpText = "";
    private String cachedMpText = "";
    private String cachedLvText = "";

    public ans(acw graphics) {
        super(graphics);
        this.c = acx.a("mainimg/103");
        this.d = acx.a("mainimg/102");
        this.e = acx.a("mainimg/101");
        this.f = acx.a("mainimg/99");

        this.g = new acz(acx.a("mainimg/103").d());
        this.g.a(true);
        this.g.a(true, true);
        this.g.a(new Color(1.0f, 0.9019608f, 0.2509804f, 1.0f));

        this.k = new a(this.a);
        this.k.setSize(219.0f, 30.0f);
        this.k.setPosition(180.0f, 23.0f);
        this.k.setTouchable(Touchable.disabled);
        this.addActor(this.k);

        this.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                xk.a.a().k().k();
            }
        });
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

    private void a(float dt) {
        abh me = abh.aa();
        if (me == null || me.t == null) {
            return;
        }
        long maxHp = Math.max(1L, me.t.o);
        long maxMp = Math.max(1L, me.t.p);
        this.h = Math.max(0.0f, Math.min(1.0f, ((float) me.t.j * 1.0f) / (float) maxHp));
        this.i = Math.max(0.0f, Math.min(1.0f, ((float) me.t.k * 1.0f) / (float) maxMp));
        this.a(me.t.h, me.t.i);
    }

    private void a(long exp, long maxExp) {
        if (this.l == exp && this.m == maxExp) {
            return;
        }
        this.l = exp;
        this.m = Math.max(1L, maxExp);
        this.j = (((float) this.l * 1.0f) / (float) this.m) * 360.0f;
        if (this.j > 360.0f || this.j == 0.0f) {
            this.j = 1.0E-4f;
        }
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        this.a(Gdx.graphics.getDeltaTime());
        abh me = abh.aa();
        if (me == null || me.t == null) {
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

        acx avatarTex = acx.a(me.t.c);
        if (avatarTex != null) {
            this.a.b(avatarTex, x + 74.5f * sx, avCy, (float) avatarTex.b() * sx, (float) avatarTex.c() * sy, 0.0f, acv.e);
        }
        this.a.b(this.f, x, y, this.getWidth(), this.getHeight(), 0.0f, acv.g);

        long curHp = Math.max(0L, me.t.j);
        long maxHp = Math.max(1L, me.t.o);
        if (curHp != this.lastHp || maxHp != this.lastMaxHp) {
            this.lastHp = curHp;
            this.lastMaxHp = maxHp;
            this.cachedHpText = HudTextUtil.formatPair(curHp, maxHp);
        }

        long curMp = Math.max(0L, me.t.k);
        long maxMp = Math.max(1L, me.t.p);
        if (curMp != this.lastMp || maxMp != this.lastMaxMp) {
            this.lastMp = curMp;
            this.lastMaxMp = maxMp;
            this.cachedMpText = HudTextUtil.formatPair(curMp, maxMp);
        }

        int lv = me.t.g;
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

    static class a extends auh {
        private acx a;
        private String lastRawName;
        private String cachedDisp = "";

        public a(acw graphics) {
            super(graphics);
            this.a = acx.a("mainimg/100");
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            this.h.b(this.a, this.getX(), this.getY(), this.getWidth(), this.getHeight(), 0.0f, acv.g);
            abh me = abh.aa();
            if (me == null) {
                return;
            }
            String raw = me.r();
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
