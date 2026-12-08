import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;

/**
 * Patched ButtonAttack (ang in tlr103):
 * Blocks walking up to white-HP non-PK Bosses / non-attackable players when clicking the Fist button,
 * while preserving normal interaction with NPCs, portals, drops, mobs, and active red-name Bosses.
 */
public class ang extends akz {
    private acx b = acx.a("mainimg/91");
    private acx c = acx.a("mainimg/92");

    public ang(acw graphics) {
        super(graphics);
        this.setSize(210.0f, 210.0f);
        this.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                if (ang.handleAttackAction()) {
                    return;
                }
                xk.a.a().c();
            }
        });
    }

    /**
     * Handles ButtonAttack / ENTER on character targets (abh):
     *  - Blocks running to white-HP non-PK Bosses / friendly non-PK players.
     *  - For attackable Bosses / PK players, queues MoveThenAttackAbh so out-of-range skills walk into range & fire!
     *  - Returns false for Mobs, NPCs, portals, drops, or null target so ajx.c() runs normally.
     */
    public static boolean handleAttackAction() {
        ajx screen = xk.a != null ? xk.a.a() : null;
        abh me = abh.aa();
        if (screen == null || me == null) {
            return false;
        }
        if (me.q()) {
            return true;
        }
        xy cur = screen.c;
        if (cur == null || !cur.f() || cur.q()) {
            cur = NroTargetingHelper.autoFocusNearestForAttack(screen);
            if (cur == null) {
                return true;
            }
        }
        if (cur instanceof aba) {
            return false;
        }
        if (cur instanceof aaj) {
            MoveThenPickItem.onItemSelected((aaj) cur);
            return true;
        }
        if (cur.k == xq.a && cur instanceof abh) {
            abh targetAbh = (abh) cur;
            boolean isHealHuman = targetAbh.a < 100_000
                && me.u != null && me.u.a != null && me.u.a.at != null
                && me.u.a.at.c == 3;
            abj atk = me.b(abj.class);
            if (!isHealHuman && (atk == null || !atk.a(targetAbh))) {
                if (NroTargetingHelper.isManualFocusLocked()) {
                    return true; // Blocked white-HP Boss / non-PK player
                }
                cur = NroTargetingHelper.autoFocusNearestForAttack(screen);
                if (cur == null) {
                    return true;
                }
                if (cur instanceof aaj) {
                    MoveThenPickItem.onItemSelected((aaj) cur);
                    return true;
                }
                if (cur instanceof aat) {
                    NroTargetingHelper.markCombatAction();
                    if (ye.n && V2SkillEngine.isHoldingTroi(me)) {
                        V2SkillEngine.dismissLocalTroi(me);
                    }
                    return false;
                }
                if (cur instanceof abh) {
                    targetAbh = (abh) cur;
                    isHealHuman = targetAbh.a < 100_000
                        && me.u != null && me.u.a != null && me.u.a.at != null
                        && me.u.a.at.c == 3;
                    if (!isHealHuman && (atk == null || !atk.a(targetAbh))) {
                        return true;
                    }
                } else {
                    return true;
                }
            }
            if (ye.n) {
                NroTargetingHelper.markCombatAction();
                V2SkillEngine.dismissLocalTroi(me);
                screen.b();
                if (!MoveThenAttackAbh.isTrackingTarget(targetAbh)) {
                    screen.a(new MoveThenAttackAbh(targetAbh));
                }
            }
            return true;
        }
        if (cur instanceof aat) {
            NroTargetingHelper.markCombatAction();
        }
        if (ye.n && V2SkillEngine.isHoldingTroi(me)) {
            V2SkillEngine.dismissLocalTroi(me);
        }
        return false;
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        if (this.isPressed()) {
            this.a.b(this.c, this.getX() + this.getWidth() / 2.0f, this.getY() + this.getHeight() / 2.0f, 0.0f, acv.e);
        } else {
            this.a.b(this.b, this.getX() + this.getWidth() / 2.0f, this.getY() + this.getHeight() / 2.0f, 0.0f, acv.e);
        }
    }
}
