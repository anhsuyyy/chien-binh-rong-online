import com.badlogic.gdx.math.Intersector;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Array;

/**
 * NRO-authentic targeting & focus controller (Zero-GC, 30Hz passive tick):
 *  - Passive proximity auto-focus across NPC / ItemMap / Mob / Player-Boss (skipped during Auto).
 *  - Respects manual click/Tab focus lock & 3.2s combat hold, clearing cleanly on death/map-exit/offscreen.
 *  - Pins PK Solo 1v1 opponent strictly; filters PK Free-for-all (pkType==3) to attackable Boss/Players.
 *  - Smart Tab / ButtonSwitchTarget priority cycling: Attackable Boss/PK -> Living Mob -> Drop -> NPC -> Friendly -> Disciple.
 */
public final class NroTargetingHelper {
    private static final float NPC_BOX_X = 1.20f;
    private static final float NPC_BOX_Y = 0.85f;
    private static final float ITEM_BOX_X = 0.85f;
    private static final float ITEM_BOX_Y = 0.85f;
    private static final float MOB_PAD_X = 0.30f;
    private static final float MOB_PAD_Y = 0.35f;
    private static final long COMBAT_HOLD_MS = 3200L;

    private static final Array<xy> SWITCH_CANDIDATES = new Array<xy>(32);

    private static int tickCount = 0;
    private static boolean manualFocusLocked = false;
    private static long combatHoldUntilMs = 0L;
    private static boolean passiveFocusSwitch = false;
    private static boolean suppressAutoPickOnFocus = false;

    private NroTargetingHelper() {}

    public static boolean isPassiveFocusSwitch() {
        return passiveFocusSwitch;
    }

    public static boolean isSuppressAutoPick() {
        return suppressAutoPickOnFocus;
    }

    public static boolean isManualFocusLocked() {
        return manualFocusLocked;
    }

    public static void onManualFocusSelected(xy entity) {
        if (entity != null) {
            manualFocusLocked = true;
        }
    }

    public static void onFocusCleared() {
        manualFocusLocked = false;
        combatHoldUntilMs = 0L;
    }

    public static void markCombatAction() {
        combatHoldUntilMs = System.currentTimeMillis() + COMBAT_HOLD_MS;
    }

    public static boolean isInScreen(ajx screen, xy ent) {
        if (screen == null || ent == null) return false;
        Rectangle camRect = screen.r();
        if (camRect == null) return false;
        Rectangle entRect = ent.g();
        if (entRect != null && entRect.width > 0.0f && entRect.height > 0.0f) {
            return Intersector.overlaps(camRect, entRect);
        }
        Vector2 pos = ent.e();
        return pos != null && camRect.contains(pos.x, pos.y);
    }

    private static boolean isEntityInMap(ajx screen, xy ent) {
        return screen != null && ent != null && screen.p() != null && screen.p().d().contains(ent, true);
    }

    private static boolean isVisibleAbh(abh pl) {
        return pl != null && pl.f() && !pl.q() && pl.ak != 2 && !pl.s;
    }

    private static abh findSoloOpponent(ajx screen, abh me) {
        if (me.t == null || me.t.d == null || me.t.d.f != 1 || afz.bc == null || afz.bc.c <= 0) {
            return null;
        }
        int oppId = afz.bc.c;
        Array<abh> players = screen.n();
        if (players == null) return null;
        for (int i = 0, n = players.size; i < n; i++) {
            abh other = players.get(i);
            if (other != null && other != me && other.a == oppId && isVisibleAbh(other)) {
                return other;
            }
        }
        return null;
    }

    private static void selectFocus(xy target, boolean manual, boolean suppressAutoPick) {
        if (target == null) return;
        boolean prevPassive = passiveFocusSwitch;
        boolean prevSuppress = suppressAutoPickOnFocus;
        passiveFocusSwitch = !manual;
        suppressAutoPickOnFocus = suppressAutoPick;
        try {
            target.m();
            if (manual) {
                manualFocusLocked = true;
            }
        } finally {
            passiveFocusSwitch = prevPassive;
            suppressAutoPickOnFocus = prevSuppress;
        }
    }

    private static boolean isAliveValidEntity(ajx screen, abh me, xy cur) {
        if (cur == null || cur == me || !cur.f() || cur.q() || !isEntityInMap(screen, cur)) {
            return false;
        }
        if (cur instanceof abh) {
            abh p = (abh) cur;
            if (p.ak == 2 || p.s) return false;
        }
        return isInScreen(screen, cur);
    }

    private static boolean isInPassiveBox(abh me, xy ent, float mobBoxX, float mobBoxY) {
        float dx = me.d(ent);
        float dy = me.e(ent);
        if (ent instanceof aba) return dx <= NPC_BOX_X && dy <= NPC_BOX_Y;
        if (ent instanceof aaj) return dx <= ITEM_BOX_X && dy <= ITEM_BOX_Y;
        if (ent instanceof aat) return !ent.q() && dx <= mobBoxX && dy <= mobBoxY;
        if (ent instanceof abh) {
            abh p = (abh) ent;
            return p != me && isVisibleAbh(p) && dx <= mobBoxX && dy <= mobBoxY;
        }
        return false;
    }

    public static void tickPassiveFocus(ajx screen, float dt) {
        if (screen == null || !ye.n || screen.p() == null) return;
        abh me = abh.aa();
        if (me == null || me.q() || me.t == null) return;
        if (screen.h() != null && (!screen.h().s || screen.h().t)) return;
        abj atk = (me.at != null) ? me.at : me.b(abj.class);
        if (atk != null && atk.n()) return;
        if ((++tickCount & 1) != 0) return;

        abh soloOpp = findSoloOpponent(screen, me);
        if (soloOpp != null) {
            if (screen.c != soloOpp) {
                selectFocus(soloOpp, false, true);
            }
            return;
        }

        xy cur = screen.c;
        boolean curValidOnScreen = isAliveValidEntity(screen, me, cur);
        if (!curValidOnScreen) {
            manualFocusLocked = false;
            combatHoldUntilMs = 0L;
        }
        long now = System.currentTimeMillis();
        if (manualFocusLocked && curValidOnScreen) {
            return;
        }
        boolean freePk = (me.t.d != null && me.t.d.f == 3);
        if (now < combatHoldUntilMs && curValidOnScreen) {
            if (!freePk || (cur instanceof abh && atk != null && atk.a((abh) cur))) {
                return;
            }
        }

        float mobBoxX = yk.computeEffectiveCastRangeX(me) + MOB_PAD_X;
        float mobBoxY = yk.computeEffectiveCastRangeY(me) + MOB_PAD_Y;

        if (freePk) {
            if (curValidOnScreen && cur instanceof abh && atk != null && atk.a((abh) cur)
                    && isInPassiveBox(me, cur, mobBoxX, mobBoxY)) {
                return;
            }
            abh bestPk = null;
            float bestCheb = Float.MAX_VALUE;
            Array<abh> players = screen.n();
            if (players != null) {
                for (int i = 0, n = players.size; i < n; i++) {
                    abh other = players.get(i);
                    if (other == null || other == me || !isVisibleAbh(other)) continue;
                    if (atk == null || !atk.a(other) || !isInScreen(screen, other)) continue;
                    float dx = me.d(other);
                    float dy = me.e(other);
                    if (dx > mobBoxX || dy > mobBoxY) continue;
                    float cheb = Math.max(dx, dy);
                    if (cheb < bestCheb) {
                        bestCheb = cheb;
                        bestPk = other;
                    }
                }
            }
            if (bestPk != null) {
                if (screen.c != bestPk) selectFocus(bestPk, false, true);
            } else if (screen.c != null) {
                screen.g();
            }
            return;
        }

        if (curValidOnScreen && isInPassiveBox(me, cur, mobBoxX, mobBoxY)) {
            return;
        }

        xy best = null;
        float bestCheb = Float.MAX_VALUE;
        int bestRank = Integer.MAX_VALUE;
        Array<xv> entities = screen.p().d();
        for (int i = 0, n = entities.size; i < n; i++) {
            xv raw = entities.get(i);
            if (!(raw instanceof xy)) continue;
            xy ent = (xy) raw;
            if (ent == me || !ent.f() || ent.q()) continue;
            int rank;
            if (ent instanceof aat) {
                rank = 0;
            } else if (ent instanceof aba) {
                rank = 1;
            } else if (ent instanceof abh) {
                abh p = (abh) ent;
                if (!isVisibleAbh(p)) continue;
                rank = p.ah() ? 4 : 2;
            } else if (ent instanceof aaj) {
                rank = 3;
            } else {
                continue;
            }
            if (!isInPassiveBox(me, ent, mobBoxX, mobBoxY) || !isInScreen(screen, ent)) continue;
            float cheb = Math.max(me.d(ent), me.e(ent));
            if (cheb < bestCheb - 0.005f || (Math.abs(cheb - bestCheb) <= 0.005f && rank < bestRank)) {
                bestCheb = cheb;
                bestRank = rank;
                best = ent;
            }
        }
        if (best != null) {
            if (screen.c != best) selectFocus(best, false, true);
        } else if (screen.c != null) {
            screen.g();
        }
    }

    private static int getSwitchGroup(abj atk, xy ent) {
        if (ent instanceof abh) {
            abh p = (abh) ent;
            if (atk != null && atk.a(p)) return 0;
            return (p.a < 0) ? 5 : 4;
        }
        if (ent instanceof aat) return 1;
        if (ent instanceof aaj) return 2;
        if (ent instanceof aba) return 3;
        return 6;
    }

    private static float dist2(abh me, xy ent) {
        float dx = me.e().x - ent.e().x;
        float dy = me.e().y - ent.e().y;
        return dx * dx + dy * dy;
    }

    public static void switchTarget(ajx screen) {
        if (screen == null || !ye.n || screen.p() == null) return;
        abh me = abh.aa();
        if (me == null || me.q() || me.t == null) return;

        abh soloOpp = findSoloOpponent(screen, me);
        if (soloOpp != null) {
            if (soloOpp == screen.c) manualFocusLocked = true;
            else selectFocus(soloOpp, true, true);
            return;
        }

        abj atk = (me.at != null) ? me.at : me.b(abj.class);
        boolean freePk = (me.t.d != null && me.t.d.f == 3);
        SWITCH_CANDIDATES.clear();
        Array<xv> entities = screen.p().d();
        for (int i = 0, n = entities.size; i < n; i++) {
            xv raw = entities.get(i);
            if (!(raw instanceof xy)) continue;
            xy ent = (xy) raw;
            if (ent == me || !ent.f() || ent.q() || !isInScreen(screen, ent)) continue;
            if (ent instanceof abh) {
                abh p = (abh) ent;
                if (!isVisibleAbh(p)) continue;
                if (freePk && (atk == null || !atk.a(p))) continue;
            } else if (freePk || (!(ent instanceof aat) && !(ent instanceof aaj) && !(ent instanceof aba))) {
                continue;
            }
            SWITCH_CANDIDATES.add(ent);
        }
        if (SWITCH_CANDIDATES.size == 0) {
            return;
        }

        for (int i = 1, n = SWITCH_CANDIDATES.size; i < n; i++) {
            xy key = SWITCH_CANDIDATES.get(i);
            int keyGrp = getSwitchGroup(atk, key);
            float keyD2 = dist2(me, key);
            int j = i - 1;
            while (j >= 0) {
                xy prev = SWITCH_CANDIDATES.get(j);
                int prevGrp = getSwitchGroup(atk, prev);
                float prevD2 = dist2(me, prev);
                boolean greater = (prevGrp > keyGrp)
                    || (prevGrp == keyGrp && (prevD2 > keyD2 + 0.0001f || (Math.abs(prevD2 - keyD2) <= 0.0001f && prev.a > key.a)));
                if (!greater) break;
                SWITCH_CANDIDATES.set(j + 1, prev);
                j--;
            }
            SWITCH_CANDIDATES.set(j + 1, key);
        }

        int curIdx = (screen.c != null) ? SWITCH_CANDIDATES.indexOf(screen.c, true) : -1;
        int nextIdx = (curIdx + 1) % SWITCH_CANDIDATES.size;
        xy next = SWITCH_CANDIDATES.get(nextIdx);
        SWITCH_CANDIDATES.clear();
        if (next == screen.c) manualFocusLocked = true;
        else selectFocus(next, true, true);
    }

    public static xy autoFocusNearestForAttack(ajx screen) {
        return autoFocusInScreen(screen, true);
    }

    public static xy autoFocusCombatTargetOnly(ajx screen) {
        return autoFocusInScreen(screen, false);
    }

    private static xy autoFocusInScreen(ajx screen, boolean allowItems) {
        if (screen == null || !ye.n || screen.p() == null) return null;
        abh me = abh.aa();
        if (me == null || me.q() || me.t == null) return null;

        abh soloOpp = findSoloOpponent(screen, me);
        if (soloOpp != null) {
            selectFocus(soloOpp, true, true);
            return soloOpp;
        }

        abj atk = (me.at != null) ? me.at : me.b(abj.class);
        boolean freePk = (me.t.d != null && me.t.d.f == 3);
        xy best = null;
        int bestGrp = Integer.MAX_VALUE;
        float bestD2 = Float.MAX_VALUE;

        Array<xv> entities = screen.p().d();
        for (int i = 0, n = entities.size; i < n; i++) {
            xv raw = entities.get(i);
            if (!(raw instanceof xy)) continue;
            xy ent = (xy) raw;
            if (ent == me || !ent.f() || ent.q() || !isInScreen(screen, ent)) continue;
            int grp;
            if (ent instanceof abh) {
                abh p = (abh) ent;
                if (!isVisibleAbh(p) || atk == null || !atk.a(p)) continue;
                grp = 0;
            } else if (!freePk && ent instanceof aat) {
                grp = 1;
            } else if (!freePk && allowItems && ent instanceof aaj) {
                grp = 2;
            } else {
                continue;
            }
            float d2 = dist2(me, ent);
            if (grp < bestGrp || (grp == bestGrp && d2 < bestD2)) {
                bestGrp = grp;
                bestD2 = d2;
                best = ent;
            }
        }
        if (best != null) {
            selectFocus(best, true, true);
        }
        return best;
    }
}
