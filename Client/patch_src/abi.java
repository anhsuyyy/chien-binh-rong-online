import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.math.Vector3;

/**
 * Overhead Clan Badge & Name renderer (abi in tlr103):
 *  - Vẽ [TênBang] (30.0f UiPalette.GOLD #FFE040) + huy hiệu Bang chủ / Bang phó / Chức danh đặc biệt (0-GC).
 */
public class abi extends xv<abh> {
    public int i = -1;
    public String j = "";
    public int k = -1;
    public int l = -1;

    private BitmapFont m;
    private final Vector3 n = new Vector3();
    private final Color o = new Color(UiPalette.GOLD);
    private GlyphLayout p;
    private String lastMeasured = null;

    public abi(abh owner) {
        super(owner);
    }

    @Override
    protected void a(xx args) {
        this.m = aeh.g;
    }

    @Override
    protected void b(float dt) {
        this.n.set(this.e(), 0.0f);
    }

    public void a(int clanId, String clanName, int role, int specialRole) {
        this.i = clanId;
        this.j = clanName != null ? clanName : "";
        this.k = role;
        this.l = specialRole;
        if (this.m == null) {
            this.m = aeh.g;
        }
        aeh.a(this.m, UiPalette.SIZE_NPC_NAME, Color.WHITE);
        if (this.p == null) {
            this.p = new GlyphLayout(this.m, this.j);
            this.lastMeasured = this.j;
        } else if (!this.j.equals(this.lastMeasured)) {
            this.p.setText(this.m, this.j);
            this.lastMeasured = this.j;
        }
    }

    @Override
    protected void c(acw g) {
        if (this.i == -1 || this.j.isEmpty()) {
            return;
        }
        if (this.m == null) {
            this.m = aeh.g;
        }
        g.b(this.n);
        g.b();
        GlyphLayout drawn = g.a(this.m, this.j, this.n.x, this.n.y, acv.e, UiPalette.SIZE_NPC_NAME, this.o);
        float textW = (drawn != null) ? drawn.width : (this.p != null ? this.p.width : 80.0f);

        acx badge = resolveBadgeIcon();
        if (badge != null && badge.d() != null) {
            g.b(badge, this.n.x - textW * 0.5f - 10.0f, this.n.y, 35.0f, 35.0f, 0.0f, acv.f);
        }
        g.a();
    }

    private acx resolveBadgeIcon() {
        if (this.l >= 0) {
            acx sp = acx.a(14232 + this.l);
            return (sp != null && sp.d() != null) ? sp : acx.a(14232);
        }
        if (this.k == 0 || this.k == 1) {
            acx rl = acx.a(14230 + this.k);
            return (rl != null && rl.d() != null) ? rl : acx.a(14230);
        }
        return null;
    }
}
