import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.utils.Array;

/**
 * ComponentFrontHolder & Character-Top Overhead Name Layer:
 *  - Renders all overhead world labels (yj: Player/Boss names, NPC names, Quest indicators, Target arrows)
 *    and ChatBubbles (ya) IMMEDIATELY AFTER the final character sprite (abh.aa()) finishes drawing in ajx.e(),
 *    BEFORE front projectiles (acb), explosions/VFX (zy), skill flashes, particles (abf), and foreground map layers!
 *  - Result:
 *      1) Names are NEVER covered by character, Boss, Mob, or NPC bodies/hair.
 *      2) Beams, explosions, impacts, and skill VFX naturally render ON TOP of names!
 */
public class yb extends xv<ajx> {
    private static long lastFlushedFrameId = -1L;

    public yb(ajx screen) {
        super(screen);
    }

    @Override
    protected void a(xx args) {
        this.a(new xv[]{new ack((ajx) this.b)});
        this.a(new xv[]{new acj((ajx) this.b)});
        this.a(new xv[]{new aci((ajx) this.b)});
    }

    private static void drawEntityOverhead(acw g, xy ent) {
        if (ent == null || !ent.f()) return;
        yj holder = ent.b(yj.class);
        if (holder != null && holder.f()) {
            holder.a(g);
        }
        ya bubble = ent.b(ya.class);
        if (bubble != null && bubble.f()) {
            bubble.a(g);
        }
    }

    /**
     * Called right at the end of abh.aa().a(g) (while g is in world camera projection),
     * placing all entity names strictly above all character/NPC/Boss sprites and strictly below all explosions & VFX!
     */
    public static void renderCharacterTopLayerFromWorldPass(acw g) {
        long frameId = Gdx.graphics.getFrameId();
        if (lastFlushedFrameId == frameId) {
            return;
        }
        lastFlushedFrameId = frameId;

        ajx screen = xk.a != null ? xk.a.a() : null;
        if (g == null || screen == null || screen.p() == null) {
            return;
        }
        if (screen.k() != null && screen.k().bc() != null) {
            return;
        }
        drawAllWorldOverheads(g, screen);
    }

    private static void drawAllWorldOverheads(acw g, ajx screen) {
        Array<xv> all = screen.p().d();
        if (all == null || all.size == 0) {
            return;
        }
        yj.FRONT_PASS = true;
        try {
            abh me = abh.aa();
            // 1. NPC names & quest indicators
            for (int i = 0; i < all.size; i++) {
                xv c = all.get(i);
                if (c instanceof aba) {
                    aba npc = (aba) c;
                    if (npc.f() && screen.a(npc)) {
                        drawEntityOverhead(g, npc);
                    }
                }
            }
            // 2. Mob target arrows & chat bubbles
            Array<aat> mobs = screen.o();
            if (mobs != null) {
                for (int i = 0; i < mobs.size; i++) {
                    aat mob = mobs.get(i);
                    if (mob != null && mob.f() && screen.a(mob)) {
                        drawEntityOverhead(g, mob);
                    }
                }
            }
            // 3. Other Players & Bosses (red combat Boss names clearly visible above sprites, below VFX)
            Array<abh> players = screen.n();
            if (players != null) {
                for (int i = 0; i < players.size; i++) {
                    abh pl = players.get(i);
                    if (pl != null && pl != me && pl.f() && screen.a(pl)) {
                        drawEntityOverhead(g, pl);
                    }
                }
            }
            // 4. Local Player
            if (me != null && me.f()) {
                drawEntityOverhead(g, me);
            }
        } catch (Throwable ignored) {
        } finally {
            yj.FRONT_PASS = false;
        }
    }

    @Override
    protected void d(acw g) {
        // Fallback ONLY when abh.aa() is hidden/inactive (e.g. free spectator camera)
        long frameId = Gdx.graphics.getFrameId();
        if (lastFlushedFrameId == frameId) {
            return;
        }
        lastFlushedFrameId = frameId;

        ajx screen = (ajx) this.b;
        if (screen == null || screen.p() == null) {
            return;
        }
        if (screen.k() != null && screen.k().bc() != null) {
            return;
        }
        g.a();
        try {
            drawAllWorldOverheads(g, screen);
        } finally {
            g.b();
        }
    }
}
