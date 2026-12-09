import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.math.Vector3;

/**
 * NpcName (abd in tlr103):
 *  - Preserves 100% original tlr103 NPC overhead name logic and upgrades font size from 26.0f -> 30.0f.
 */
public class abd extends xv<aba> {
    private BitmapFont i;
    private Vector3 j = new Vector3();

    public abd(aba owner) {
        super(owner);
    }

    @Override
    protected void a(xx args) {
        this.i = aeh.g;
    }

    @Override
    protected void b(float dt) {
        this.j.set(this.e(), 0.0f);
    }

    @Override
    protected void c(acw g) {
        aba npc = (aba) this.b;
        if (npc == null) {
            return;
        }
        if (this.i == null) {
            this.i = aeh.g;
        }
        g.b(this.j);
        g.b();
        String name = (npc.q != null && npc.q.f()) ? npc.q.i : npc.r();
        g.a(this.i, name, this.j.x, this.j.y, acv.e, 30.0f, Color.WHITE);
        g.a();
    }
}
