import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.github.tommyettinger.textra.TextraLabel;

/**
 * SlotItem (all in tlr103):
 *  - Maps 1..5 stars (c() = 1..5) directly to the full 5-tier frame & aura progression (b[0..4] & c[1,3,5,7,9])
 *    and upgrades (+1..+7) to crisp [+N] badge at top-right + subtle tier frame!
 */
public class all extends akz {
    private static final int[] b = new int[]{11339, 11340, 11341, 11342, 11343};
    private static final int[][] c = new int[][]{
        {11231, 11232, 11233, 11234},
        {11235, 11236, 11237, 11238},
        {11239, 11240, 11241, 11242},
        {11243, 11244, 11245, 11246},
        {11247, 11248, 11249, 11250},
        {11251, 11252, 11253, 11254},
        {11255, 11256, 11257, 11258},
        {11259, 11260, 11261, 11262},
        {11263, 11264, 11265, 11266},
        {11267, 11268, 11269, 11270}
    };
    private static final Color UPGRADE_BADGE_GOLD = new Color(1.0f, 0.95f, 0.25f, 1.0f);
    private static final Color UPGRADE_BADGE_MAX  = new Color(1.0f, 0.55f, 1.0f, 1.0f);

    private int d;
    private long e;
    private int f = 80;
    private acy g = acy.a("mainimg/45", 12);
    private acy h = acy.a("mainimg/47", 12);
    private acy i = acy.a("mainimg/48", 12);
    private acy j = acy.a("mainimg/slotitem_disabled", 12);
    private agh k;
    private BitmapFont l = aeh.g;
    private String m;
    private boolean n;
    private boolean o = true;
    private boolean p;
    private boolean q = true;
    private boolean r = true;
    private TextraLabel s = new TextraLabel("", aeh.a(aeh.e, 22, 2.5f));
    private alp t;

    public all(acw acw2) {
        super(acw2);
        this.s.setWrap(true);
        this.s.setAlignment(2);
        this.add(this.s).expandX().fill().padBottom(25.0f);
    }

    public void a(alp alp2) {
        this.t = alp2;
    }

    public void a(agh agh2) {
        this.k = agh2;
        if (this.k != null && !this.k.b()) {
            this.m = avc.b((long) this.k.e, "#,###");
        } else {
            this.setChecked(false);
        }
    }

    public all a(boolean bl2) {
        this.q = bl2;
        return this;
    }

    public all b(boolean bl2) {
        this.r = bl2;
        return this;
    }

    public all a(String string, int n2) {
        this.g = acy.a(string, n2);
        return this;
    }

    public all b(String string, int n2) {
        this.i = acy.a(string, n2);
        return this;
    }

    public all c(String string, int n2) {
        this.j = acy.a(string, n2);
        return this;
    }

    public agh a() {
        return this.k != null ? this.k : agh.a;
    }

    public void a(String string) {
        this.s.setText(string);
    }

    public void a(Color color) {
        this.s.setColor(color);
    }

    /** Maps 1..5 stars (or +1..+7 upgrade if 0 stars) to visual tier index! */
    private int resolveVisualTier() {
        if (this.k == null || this.k.b()) return -1;
        int stars = this.k.c(); // 0..5
        if (stars > 0) {
            return Math.max(0, Math.min(4, stars - 1)); // 1..5 stars -> tier 0..4 (Gold -> Green -> Cyan -> Red -> Purple)
        }
        int upLv = this.k.upgradeLevel();
        if (upLv >= 7) return 3;
        if (upLv >= 5) return 2;
        if (upLv >= 3) return 0;
        return -1;
    }

    private int resolveAuraRow() {
        if (this.k == null || this.k.b()) return -1;
        int stars = this.k.c(); // 0..5
        if (stars > 0) {
            // 1->1, 2->3, 3->5, 4->7, 5->9 across the 10 aura rows
            return Math.max(0, Math.min(9, stars * 2 - 1));
        }
        int upLv = this.k.upgradeLevel();
        if (upLv >= 7) return 6;
        if (upLv >= 5) return 4;
        if (upLv >= 3) return 0;
        return -1;
    }

    private void c() {
        int auraRow = resolveAuraRow();
        if (auraRow >= 0 && avc.b(this.e, this.f)) {
            this.e = System.currentTimeMillis();
            ++this.d;
            if (this.d > c[auraRow].length - 1) {
                this.d = 0;
            }
        }
    }

    @Override
    public void draw(Batch batch, float f2) {
        acx acx2;
        this.c();
        int tier = resolveVisualTier();
        int auraRow = resolveAuraRow();
        this.a.d();
        if (this.o && this.isPressed()) {
            this.a.a(akx.a.b);
        }
        if (this.q) {
            if (tier >= 0) {
                acx2 = acx.a(b[tier]);
                this.a.b(acx2, this.getX() + this.getWidth() / 2.0f, this.getY() + this.getHeight() / 2.0f, this.getWidth(), this.getHeight(), 0.0f, acv.e);
            } else {
                this.a.a(!this.o ? this.j.a() : (this.n ? this.i.a() : this.g.a()), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
            }
        }
        this.a.d();
        if (this.r && this.isChecked()) {
            if (tier >= 0) {
                acx2 = acx.a(b[tier]);
                this.a.b(acx2, this.getX() + this.getWidth() / 2.0f, this.getY() + this.getHeight() / 2.0f, this.getWidth(), this.getHeight(), 0.0f, acv.e);
            } else {
                this.a.a(this.h.a(), this.getX() + this.getWidth() / 2.0f, this.getY() + this.getHeight() / 2.0f, this.getWidth() + 10.0f, this.getHeight() + 10.0f, acv.e);
            }
        }
        if (this.k != null && !this.k.b() && this.k.c != null) {
            this.a.b(acx.a(this.k.c.f), this.getX() + this.getWidth() / 2.0f, this.getY() + this.getHeight() / 2.0f, 0.0f, acv.e);
            if (auraRow >= 0) {
                int frameIdx = Math.max(0, Math.min(c[auraRow].length - 1, this.d));
                acx2 = acx.a(c[auraRow][frameIdx]);
                this.a.b(acx2, this.getX() + this.getWidth() / 2.0f, this.getY() + this.getHeight() / 2.0f, this.getWidth() * 1.55f, this.getHeight() * 1.55f, 0.0f, acv.e);
            }
            if (this.k.h) {
                this.a.b(acx.a(11561), this.getX() + 14.0f, this.getY() + this.getHeight() - 17.0f, 18.0f, 24.0f, 0.0f, acv.e);
            }
            // Draw crisp "+1".."+7" badge at top-right of upgraded equipment slots!
            int upLv = this.k.upgradeLevel();
            if (upLv > 0) {
                Color badgeCol = (upLv >= 7) ? UPGRADE_BADGE_MAX : UPGRADE_BADGE_GOLD;
                this.a.a(this.l, "+" + upLv, this.getX() + this.getWidth() - 7.0f, this.getY() + this.getHeight() - 16.0f, acv.i, 20.0f, badgeCol);
            }
        }
        if (this.p && this.k != null && !this.k.b() && this.k.c != null && this.k.e > 1) {
            this.a.a(this.l, this.m, this.getX() + this.getWidth() - 5.0f, this.getY() + 15.0f, acv.i, 20.0f, Color.WHITE);
        }
        this.s.setVisible(this.k == null || this.k.b());
        super.draw(batch, f2);
        if (this.t != null) {
            this.t.a(this.a, this.getX() + this.getWidth() / 2.0f, this.getY() + this.getHeight() / 2.0f);
            if (this.t.a) {
                this.t.a();
                this.t = null;
            }
        }
    }

    public boolean b() {
        return this.n;
    }

    public void c(boolean bl2) {
        this.n = bl2;
    }

    public void d(boolean bl2) {
        this.o = bl2;
    }

    public all e(boolean bl2) {
        this.p = bl2;
        return this;
    }
}
