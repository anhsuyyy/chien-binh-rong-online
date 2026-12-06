import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.math.Vector3;

/**
 * Crisp overhead NPC Name renderer using outlined Saira-Bold font with positive letter spacing.
 */
public class abd extends xv<aba> {
    private static final Color NPC_NAME_COLOR = new Color(1.0f, 0.96f, 0.72f, 1.0f);
    private BitmapFont i;
    private Vector3 j = new Vector3();

    public abd(aba owner) {
        super(owner);
    }

    @Override
    protected void a(xx args) {
        this.i = abn.getCrispWorldNameFont();
    }

    @Override
    protected void b(float dt) {
        this.j.set(this.e(), 0.0f);
    }

    @Override
    protected void c(acw g) {
        aba npc = (aba) this.b;
        if (npc == null) return;
        if (this.i == null) {
            this.i = abn.getCrispWorldNameFont();
        }
        g.b(this.j);
        g.b();
        String label = (npc.q != null && npc.q.f()) ? npc.q.i : npc.r();
        if (label != null && !label.isEmpty()) {
            g.a(this.i, label, this.j.x, this.j.y, acv.e, 27.0f, NPC_NAME_COLOR);
        }
        g.a();
    }
}
