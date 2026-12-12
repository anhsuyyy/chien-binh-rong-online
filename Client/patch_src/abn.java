import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.math.Vector3;

/**
 * Overhead Player & Boss Name renderer synced to original tlr103 abn.class (aeh.g, upgraded to 34.0f):
 *  - Strips leading '#' prefix on Boss/Disciple names cleanly.
 *  - Uses vivid Red name when Boss (id >= 100_000) is in active combat (pkInfo.f == 3) without colliding 11214 icon.
 *  - Hides Boss overhead name as soon as Boss dies before vanish puff.
 */
public class abn extends xv<abh> {
    private static final Color BOSS_COMBAT_RED = new Color(1.0f, 0.20f, 0.20f, 1.0f);

    private Color i = new Color(0.52156866f, 1.0f, 0.3019608f, 1.0f);
    private BitmapFont j;
    private Vector3 k = new Vector3();
    private Color l = Color.WHITE;
    private GlyphLayout m;
    private String lastMeasuredName = null;

    public abn(abh owner) {
        super(owner);
    }

    @Override
    protected void a(xx args) {
        this.j = aeh.g;
    }

    static boolean isSameClanPlayer(abh pl) {
        if (pl == null || pl.a <= 0 || pl.a >= 100_000 || afz.cm == null) {
            return false;
        }
        abh me = abh.aa();
        if (me == null || pl == me) {
            return false;
        }
        if (pl.aq != null && pl.aq.i > 0 && pl.aq.i == afz.cm.a) {
            return true;
        }
        return afz.cm.a(pl.a) != null;
    }

    private String cleanDisplayName() {
        String raw = ((abh) this.b).r();
        if (raw == null) return "";
        if (!raw.isEmpty() && raw.charAt(0) == '#') {
            return raw.substring(1);
        }
        return raw;
    }

    @Override
    protected void b(float dt) {
        abh pl = (abh) this.b;
        if (pl == null || pl.t == null || pl.t.d == null) {
            return;
        }
        if (this.j == null) {
            this.j = aeh.g;
        }
        String disp = cleanDisplayName();
        if (this.m == null || !disp.equals(this.lastMeasuredName)) {
            this.lastMeasuredName = disp;
            aeh.a(this.j, 34.0f, Color.WHITE);
            if (this.m == null) {
                this.m = new GlyphLayout(this.j, disp);
            } else {
                this.m.setText(this.j, disp);
            }
        }

        aig pkInfo = pl.t.d;
        switch (pkInfo.f) {
            case 0: {
                if (pl.ak == 2) {
                    this.l = Color.WHITE;
                } else if (pl.ak == 1) {
                    this.l = Color.CYAN;
                } else {
                    this.l = Color.WHITE;
                    if (abh.aa() != null && afz.k != null && abh.aa() != pl && afz.k.a(pl.a) != null) {
                        this.l = this.i;
                    }
                }
                break;
            }
            case 1: {
                this.l = akx.a.h;
                break;
            }
            case 2: {
                this.l = Color.WHITE;
                break;
            }
            case 3: {
                this.l = (pl.a >= 100_000) ? BOSS_COMBAT_RED : Color.WHITE;
                break;
            }
            default: {
                this.l = Color.WHITE;
                break;
            }
        }
        if (isSameClanPlayer(pl)) {
            this.l = UiPalette.GREEN;
        }
        this.k.set(this.e(), 0.0f);
    }

    @Override
    protected void c(acw g) {
        abh pl = (abh) this.b;
        if (pl == null || pl.t == null || pl.t.d == null) {
            return;
        }
        if (pl.a >= 100_000 && pl.q()) {
            return;
        }
        if (this.j == null) {
            this.j = aeh.g;
        }
        g.b(this.k);
        g.b();
        String disp = cleanDisplayName();
        GlyphLayout drawn = g.a(this.j, disp, this.k.x, this.k.y, acv.e, 34.0f, this.l);
        float textW = (drawn != null) ? drawn.width : (this.m != null ? this.m.width : 80.0f);

        switch (pl.t.d.f) {
            case 2: {
                g.b(acx.a(11212), this.k.x - textW / 2.0f - 10.0f, this.k.y, 35.0f, 35.0f, 0.0f, acv.f);
                break;
            }
            case 3: {
                if (pl.a < 100_000) {
                    g.b(acx.a(11214), this.k.x - textW / 2.0f - 10.0f, this.k.y, 35.0f, 35.0f, 0.0f, acv.f);
                }
                break;
            }
            case 4: {
                g.b(acx.a(14335), this.k.x - textW / 2.0f - 10.0f, this.k.y, 35.0f, 35.0f, 0.0f, acv.f);
                break;
            }
            default: {
                break;
            }
        }
        if (pl.a > 0 && pl.a < 100_000) {
            int bsStar = BlackStarClientState.getStar(pl.a);
            if (bsStar > 0) {
                acx bsTex = BlackStarClientState.getStarIcon(bsStar);
                if (bsTex != null && bsTex.d() != null) {
                    g.b(bsTex, this.k.x + textW / 2.0f + 10.0f, this.k.y, 44.0f, 44.0f, 0.0f, acv.d);
                }
                String timer = BlackStarClientState.getOverheadTimer(pl.a, System.currentTimeMillis());
                if (!timer.isEmpty()) {
                    Color tc = (BlackStarClientState.getProtMult(pl.a) > 1) ? UiPalette.RED : UiPalette.GOLD;
                    g.a(this.j, timer, this.k.x, this.k.y + 30.0f, acv.e, 24.0f, tc);
                }
            }
        }
        g.a();
    }
}
