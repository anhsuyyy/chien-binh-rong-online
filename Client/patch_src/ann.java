import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Event;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;

/**
 * Patched ButtonSkill (ann in tlr103):
 * Prevents pressing skill hotkeys 1..7 (or clicking skill buttons) from running up to or interacting
 * with NPCs (aba, xq.g), white-HP non-PK Bosses / friendly non-PK players (abh where !abj.a(target)),
 * portals (abg), or ground drops (aaj).
 */
public final class ann extends akz {
    private acx b = acx.a("mainimg/105");
    private acx c = acx.a("mainimg/114");
    private acx d = acx.a("mainimg/139");
    private acz e = new acz(acx.a("mainimg/139").d());
    private a f;
    private aje g;
    private float h;
    private long i;
    private float j;
    private float k;
    private aek.a l;

    public ann(acw graphics, aek.a hotkey) {
        super(graphics);
        this.e.a(true);
        this.e.a(false, true);
        this.f = new a(this.a);
        this.a(hotkey);
        this.f.setPosition(
            this.getX() + this.getWidth() + this.f.getWidth() * 1.0f / 6.0f,
            this.getY() - this.f.getHeight() * 1.0f / 6.0f
        );
        this.c();
        this.h = 7.0f;
    }

    private void c() {
        this.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent inputEvent, float x, float y) {
                ann.this.d();
            }
        });
    }

    /**
     * Returns true ONLY if cur is a valid hostile combat target (living Mob or PK-attackable Player/Boss).
     * Returns false for NPCs, white-HP non-PK Bosses, friendly players, portals, and item drops.
     */
    public static boolean canUseOffensiveSkillOnTarget(abh me, xy cur) {
        if (me == null || cur == null || !cur.f() || cur.q()) {
            return false;
        }
        if (cur.k == xq.j) {
            return true;
        }
        if (cur.k == xq.a && cur instanceof abh) {
            abh targetAbh = (abh) cur;
            abj atk = me.b(abj.class);
            return atk != null && atk.a(targetAbh);
        }
        return false;
    }

    static void dismissTroiIfReady(abh me, aje sk) {
        if (me == null || sk == null || !sk.a()) {
            return;
        }
        abj atk = me.b(abj.class);
        if (atk == null || atk.a(sk)) {
            V2SkillEngine.dismissLocalTroi(me);
        }
    }

    static void dismissTtnlOnCast(abh me, aje sk) {
        if (me == null || sk == null || sk.at == null || !abx.isChannelingTtnl(me)) {
            return;
        }
        int sid = sk.at.a;
        if (sid != 46 && sid != 17) {
            abx.dismissLocalTtnl(me);
        }
    }

    private void d() {
        abh me = abh.aa();
        if (me == null || me.u == null || me.q() || V2SkillEngine.isPlayerStunned(me) || V2SkillEngine.isChargingBigSkillPose(me)) {
            return;
        }
        boolean canAct = false;
        switch (me.h()) {
            case q:
            case de:
            case o:
            case db:
            case dc:
            case dd:
            case m:
            case cl:
            case cm:
            case ah:
            case ai:
            case aj:
            case ak:
            case aw:
            case ax:
            case cv:
            case cw:
            case cg:
            case ch:
            case ad:
            case ae:
                canAct = true;
                break;
            default:
                if (V2SkillEngine.isHoldingTroi(me)) {
                    canAct = true;
                }
                break;
        }
        if (!canAct || this.g == null || this.g.at == null) {
            return;
        }
        if (this.g.equals(me.u.a)) {
            ajx screen = xk.a != null ? xk.a.a() : null;
            xy cur = screen != null ? screen.c : null;
            int sid = this.g.at.a;
            switch (this.g.at.c) {
                case 4:
                case 6:
                case 9: {
                    // NRO rule: casting any ready skill while holding #47 Trói breaks the rope immediately!
                    dismissTroiIfReady(me, this.g);
                    dismissTtnlOnCast(me, this.g);
                    // Self-buff / Non-target AoE: cast right in place without moving to NPC or Boss!
                    adz.a().a(this.g.at.c, sid, -1, -1);
                    break;
                }
                case 3: {
                    dismissTroiIfReady(me, this.g);
                    // Heal (#18 Trị Thương): only walk to heal a real friendly human player; otherwise heal self in place!
                    if (screen != null && cur != null && cur.f() && !cur.q() && cur.k == xq.a && cur instanceof abh && ((abh) cur).a < 100_000) {
                        dismissTtnlOnCast(me, this.g);
                        screen.b();
                        screen.a(new MoveThenAttackAbh((abh) cur));
                    } else if (me.u.c()) {
                        dismissTtnlOnCast(me, this.g);
                        adz.a().a(this.g.at.c, sid, 1, me.a);
                    }
                    break;
                }
                case 1:
                case 2:
                case 5:
                case 7:
                case 8: {
                    // If pressing #47 Trói again while already holding Trói, send toggle-cancel directly!
                    if (sid == 47 && V2SkillEngine.isHoldingTroi(me)) {
                        V2SkillEngine.dismissLocalTroi(me);
                        dismissTtnlOnCast(me, this.g);
                        adz.a().a(this.g.at.c, 47, -1, -1);
                        break;
                    }
                    // Offensive target skills: NEVER auto-focus or run to NPCs, white-HP Bosses, portals, or drops!
                    if (screen != null && canUseOffensiveSkillOnTarget(me, cur)) {
                        NroTargetingHelper.markCombatAction();
                        dismissTroiIfReady(me, this.g);
                        dismissTtnlOnCast(me, this.g);
                        if (cur.k == xq.a && cur instanceof abh) {
                            screen.b();
                            if (!MoveThenAttackAbh.isTrackingTarget((abh) cur)) {
                                screen.a(new MoveThenAttackAbh((abh) cur));
                            }
                        } else {
                            screen.d();
                        }
                    }
                    break;
                }
                default:
                    break;
            }
        } else {
            adz.a().af(this.g.at.a);
        }
    }

    public void a(aje skill) {
        this.g = skill;
    }

    public aje a() {
        return this.g;
    }

    private void e() {
        if (this.g == null || this.g.au == null) {
            this.j = 0.0f;
            return;
        }
        this.i = (long) this.g.au.l - (System.currentTimeMillis() - this.g.av);
        if (this.i < 0L) {
            this.i = 0L;
        }
        this.j = (float) this.i * 1.0f / (float) this.g.au.l;
        this.k = this.j * 360.0f;
        if (this.k >= 360.0f) {
            this.k = 0.0f;
        }
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        this.e();
        if (xk.a.a().k().bd().b() && aeq.a().b(this.l.a)) {
            InputEvent ev = new InputEvent();
            ev.setType(InputEvent.Type.touchDown);
            ev.setStage(this.getStage());
            ev.setStageX(this.getX());
            ev.setStageY(this.getY());
            this.fire((Event) ev);
            ev.setType(InputEvent.Type.touchUp);
            this.fire((Event) ev);
        }
        if (this.isPressed()) {
            this.a.a(akx.a.b);
        }
        if (abh.aa() != null && abh.aa().u != null) {
            if (this.g != null && this.g.equals(abh.aa().u.a)) {
                this.a.b(this.c, this.getX(), this.getY(), this.getWidth(), this.getHeight(), 0.0f, acv.g);
            } else {
                this.a.b(this.b, this.getX(), this.getY(), this.getWidth(), this.getHeight(), 0.0f, acv.g);
            }
        }
        if (this.g != null && this.g.at != null) {
            acx icon = acx.a(this.g.at.e);
            this.a.b(
                icon,
                this.getX() + this.getWidth() / 2.0f,
                this.getY() + this.getHeight() / 2.0f,
                this.getWidth() - 2.0f * this.h,
                this.getHeight() - 2.0f * this.h,
                0.0f,
                acv.e
            );
        }
        if (this.j != 0.0f) {
            this.a.k();
            this.a.b(
                this.b,
                this.getX() + this.getWidth() / 2.0f,
                this.getY() + this.getHeight() / 2.0f,
                this.getWidth() - this.h * 1.6f,
                this.getHeight() - this.h * 1.6f,
                0.0f,
                acv.e
            );
            this.a.l();
            this.a.b(
                this.d,
                this.getX() + this.h * 0.8f,
                this.getY() + this.h * 0.8f,
                this.d.b(),
                (float) this.d.c() * this.j,
                0.0f,
                acv.g
            );
            this.a.n();
            float sec = (float) this.i / 1000.0f;
            String cdText = sec < 1.0f
                ? String.format("%.1f", Float.valueOf(sec)).replaceAll("\\.?0+$", "")
                : String.format("%.0f", Float.valueOf(sec));
            this.a.a(
                aeh.g,
                cdText,
                this.getX() + this.getWidth() / 2.0f,
                this.getY() + this.getHeight() / 2.0f,
                acv.e,
                24.0f,
                Color.WHITE
            );
        }
        this.a.d();
        super.draw(batch, parentAlpha);
    }

    public void a(aek.a hotkey) {
        this.l = hotkey;
        this.f.a(hotkey);
    }

    public aek.a b() {
        return this.l;
    }

    static class a extends Actor {
        private final Color a = new Color(0.2509804f, 0.09411765f, 0.0f, 1.0f);
        private acw b;
        private acx c;
        private BitmapFont d;
        private aek.a e;

        public a(acw graphics) {
            this.b = graphics;
            this.c = acx.a("ui/ingame/shortcut_skill_icon");
            this.d = aeh.g;
            this.setSize(30.0f, 30.0f);
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            this.b.b(this.c, this.getX(), this.getY(), this.getWidth(), this.getHeight(), 0.0f, acv.i);
            this.b.a(
                this.d,
                Input.Keys.toString(this.e.a),
                this.getX() - this.getWidth() / 2.0f,
                this.getY() + this.getHeight() / 2.0f,
                acv.e,
                20.0f,
                Color.WHITE
            );
        }

        public void a(aek.a hotkey) {
            this.e = hotkey;
        }
    }
}
