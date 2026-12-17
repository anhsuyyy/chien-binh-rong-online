import com.badlogic.gdx.graphics.g2d.Batch;

/**
 * ButtonTypeCombat (anv in tlr103):
 * Displays current NRO PK flag icon centered on mainimg/95 HUD button (Zero-GC).
 */
public class anv extends akz {
    private acy b;

    public anv(acw g) {
        super(g);
        this.b = acy.a("mainimg/95", 12);
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        if (this.b != null && this.b.a() != null) {
            this.a.a(this.b.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
        }
        abh me = abh.aa();
        if (me == null || me.t == null || me.t.d == null) {
            return;
        }
        acx icon = NroPkFlagHelper.getIconById(NroPkFlagHelper.iconIdForPkType(me.t.d.f));
        if (icon != null) {
            this.a.b(icon,
                this.getX() + this.getWidth() * 0.5f,
                this.getY() + this.getHeight() * 0.5f,
                46.0f, 46.0f, 0.0f, acv.e);
        }
    }
}
