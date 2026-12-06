import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.math.Vector3;

/**
 * Crisp overhead Player & Boss Name renderer:
 *  - Shows vivid Red name when Boss is in active combat (pkType == 3), hiding the colliding 11214 icon.
 *  - Uses crisp outlined Saira-Bold font with positive letter spacing (+1px) so names never blur or squish.
 *  - Dynamically updates GlyphLayout whenever character/Boss name changes (e.g. Phase-2 evolution).
 */
public class abn extends xv<abh> {
    private static final Color BOSS_COMBAT_RED = new Color(1.0f, 0.20f, 0.20f, 1.0f);
    private static BitmapFont CRISP_NAME_FONT;

    private Color i = new Color(0.52156866f, 1.0f, 0.3019608f, 1.0f);
    private BitmapFont j;
    private Vector3 k = new Vector3();
    private Color l = Color.WHITE;
    private GlyphLayout m;
    private String lastMeasuredName = null;

    public static BitmapFont getCrispWorldNameFont() {
        if (CRISP_NAME_FONT == null) {
            try {
                CRISP_NAME_FONT = aeh.a(
                    "Saira-Bold",
                    48,
                    Color.WHITE,
                    2.8f,
                    new Color(0.08f, 0.04f, 0.02f, 0.96f),
                    aeh.a,
                    1,
                    0,
                    Color.CLEAR,
                    0,
                    0
                );
            } catch (Throwable t) {
                CRISP_NAME_FONT = aeh.f != null ? aeh.f : aeh.g;
            }
        }
        return CRISP_NAME_FONT;
    }

    public abn(abh owner) {
        super(owner);
    }

    @Override
    protected void a(xx args) {
        this.j = getCrispWorldNameFont();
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
            this.j = getCrispWorldNameFont();
        }
        String disp = cleanDisplayName();
        if (this.m == null || !disp.equals(this.lastMeasuredName)) {
            this.lastMeasuredName = disp;
            aeh.a(this.j, 28.0f, Color.WHITE);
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
                // Boss in active combat -> vivid RED overhead name!
                this.l = BOSS_COMBAT_RED;
                break;
            }
            default: {
                this.l = Color.WHITE;
                break;
            }
        }
        this.k.set(this.e(), 0.0f);
    }

    @Override
    protected void c(acw g) {
        abh pl = (abh) this.b;
        if (pl == null || pl.t == null || pl.t.d == null) {
            return;
        }
        // Hide Boss overhead name as soon as Boss enters death pose (hp <= 0) before vanish puff!
        if (pl.a >= 100_000 && pl.q()) {
            return;
        }
        if (this.j == null) {
            this.j = getCrispWorldNameFont();
        }
        g.b(this.k);
        g.b();
        String disp = cleanDisplayName();
        GlyphLayout drawn = g.a(this.j, disp, this.k.x, this.k.y, acv.e, 28.0f, this.l);
        float textW = (drawn != null) ? drawn.width : (this.m != null ? this.m.width : 80.0f);

        switch (pl.t.d.f) {
            case 2: {
                g.b(acx.a(11212), this.k.x - textW / 2.0f - 10.0f, this.k.y, 32.0f, 32.0f, 0.0f, acv.f);
                break;
            }
            case 3: {
                // Omit 11214 icon so red Boss name is 100% clean and never overlapped.
                break;
            }
            case 4: {
                g.b(acx.a(14335), this.k.x - textW / 2.0f - 10.0f, this.k.y, 32.0f, 32.0f, 0.0f, acv.f);
                break;
            }
            default: {
                break;
            }
        }
        g.a();
    }
}
