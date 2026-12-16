import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;

/**
 * Patched ButtonAttack (ang in tlr103):
 *  - Never auto-focuses a target when pressing Attack/ENTER without focus (casts self-buff/heal in place or does nothing).
 *  - Blocks walking up to white-HP non-PK Bosses / non-attackable players without switching focus away.
 *  - Preserves normal interaction with NPCs, plants/portals, drops, mobs, and active red-name Bosses.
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
     * Handles ButtonAttack / ENTER:
     *  - With no valid focus: casts active self-buff/AoE (4,6,9) or self-heal (3) in place; otherwise consumes click so ajx.c() never auto-focuses.
     *  - Blocks running to white-HP non-PK Bosses / friendly non-PK players without switching focus.
     *  - For attackable Bosses / PK players, queues MoveThenAttackAbh so out-of-range skills walk into range & fire.
     *  - Returns false for Mobs, NPCs, or plants/portals so ajx.c() handles them normally.
     */
    public static boolean handleAttackAction() {
        ajx screen = xk.a != null ? xk.a.a() : null;
        abh me = abh.aa();
        if (screen == null || me == null) {
            return false;
        }
        if (me.q() || V2SkillEngine.isPlayerStunned(me) || (me.v != null && me.v.c()) || V2SkillEngine.isChargingBigSkillPose(me)) {
            return true;
        }
        xy cur = screen.c;
        if (cur == null || !cur.f() || cur.q()) {
            aje activeSk = (me.u != null) ? me.u.a : null;
            if (ye.n && !V2SkillEngine.isPlayerStunned(me) && activeSk != null && activeSk.at != null) {
                int c = activeSk.at.c;
                int sid = activeSk.at.a;
                abj atk = me.b(abj.class);
                if (c == 4 || c == 6 || c == 9) {
                    ann.dismissTroiIfReady(me, activeSk);
                    ann.dismissTtnlOnCast(me, activeSk);
                    adz.a().a(c, sid, -1, -1);
                    return true;
                }
                if (c == 3) {
                    if (activeSk.a() && me.u.c() && (atk == null || atk.a(activeSk))) {
                        V2SkillEngine.dismissLocalTroi(me);
                    }
                    if (me.u.c()) {
                        ann.dismissTtnlOnCast(me, activeSk);
                        adz.a().a(3, sid, 1, me.a);
                    }
                    return true;
                }
            }
            return true;
        }
        if (cur instanceof aba) {
            return false;
        }
        if (cur instanceof abg) {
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
                return true; // Blocked white-HP Boss / non-PK player without auto-switching focus
            }
            if (ye.n) {
                NroTargetingHelper.markCombatAction();
                aje activeSk = (me.u != null) ? me.u.a : null;
                ann.dismissTroiIfReady(me, activeSk);
                ann.dismissTtnlOnCast(me, activeSk);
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
        if (ye.n) {
            aje activeSk = (me.u != null) ? me.u.a : null;
            if (V2SkillEngine.isHoldingTroi(me)) {
                ann.dismissTroiIfReady(me, activeSk);
            }
            if (cur instanceof aat) {
                ann.dismissTtnlOnCast(me, activeSk);
            }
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
