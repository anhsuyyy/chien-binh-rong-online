/**
 * MoveThenPickItem (extends ym TaskGame):
 * 1-click ground item pickup: walks/flies cleanly into range, stops without spinning, and sends adz.a().h(itemId).
 */
public class MoveThenPickItem extends ym {
    private static final float PICK_RANGE_X = 1.20f;
    private static final float PICK_RANGE_Y = 1.20f;
    private static final long GLOBAL_SEND_COOLDOWN_MS = 220L;
    private static final long SAME_ITEM_COOLDOWN_MS = 800L;

    private static volatile MoveThenPickItem activeTask;
    private static volatile boolean internalNav = false;
    private static volatile long lastSendAtMs = 0L;
    private static volatile int lastSendItemId = -1;

    private final int itemId;
    private float targetX, targetY;
    private final long startedAtMs;

    public MoveThenPickItem(aaj item) {
        this.itemId = item.a;
        this.targetX = item.e().x;
        this.targetY = item.e().y;
        this.startedAtMs = System.currentTimeMillis();
    }

    public static boolean isInternalNav() { return internalNav; }

    public static boolean isTargetNear(float x, float y) {
        MoveThenPickItem t = activeTask;
        return t != null && Math.abs(t.targetX - x) < 0.08f && Math.abs(t.targetY - y) < 0.08f;
    }

    public static void cancelIfActive() {
        if (activeTask == null) return;
        activeTask = null;
    }

    public static void onItemSelected(aaj item) {
        ajx screen = xk.a != null ? xk.a.a() : null;
        abh me = abh.aa();
        if (!ye.n || screen == null || me == null || me.q() || item == null) return;
        if (V2SkillEngine.isPlayerStunned(me) || (me.v != null && me.v.c()) || V2SkillEngine.isChargingBigSkillPose(me)) return;
        if (inPickupRange(me, item)) {
            stopHorizontal(me);
            if (sendPickupOnce(item.a) != 0) {
                activeTask = null;
                return;
            }
        }
        MoveThenPickItem task = new MoveThenPickItem(item);
        activeTask = task;
        screen.a(task);
        if (!inPickupRange(me, item)) navigateStep(me, item);
    }

    private static boolean inPickupRange(abh me, aaj item) {
        return Math.abs(item.e().x - me.e().x) <= PICK_RANGE_X && Math.abs(item.e().y - me.e().y) <= PICK_RANGE_Y;
    }

    private static void stopHorizontal(abh me) {
        internalNav = true;
        try {
            me.ad().a(-1.0f, -1.0f, false);
            if (me.k() != null) me.k().setLinearVelocity(0.0f, me.k().getLinearVelocity().y);
        } finally { internalNav = false; }
    }

    private static int sendPickupOnce(int id) {
        long now = System.currentTimeMillis();
        if (lastSendItemId == id && (now - lastSendAtMs) < SAME_ITEM_COOLDOWN_MS) return -1;
        if ((now - lastSendAtMs) < GLOBAL_SEND_COOLDOWN_MS) return 0;
        lastSendItemId = id;
        lastSendAtMs = now;
        adz.a().h(id);
        return 1;
    }

    private static void navigateStep(abh me, aaj item) {
        float ix = item.e().x, iy = item.e().y;
        float meFootY = me.e().y - me.g().height * 0.5f, itemFootY = iy - 0.16f;
        internalNav = true;
        try {
            if (meFootY - itemFootY > 0.55f) yk.navigateToCombatTarget(me, ix, 0.0f, itemFootY, 0.35f);
            else me.ad().a(ix, iy, false);
        } finally { internalNav = false; }
    }

    @Override
    public boolean a() {
        if (activeTask != this) return true;
        ajx screen = xk.a != null ? xk.a.a() : null;
        abh me = abh.aa();
        if (!ye.n || screen == null || me == null || me.q()
                || V2SkillEngine.isPlayerStunned(me) || (me.v != null && me.v.c()) || V2SkillEngine.isChargingBigSkillPose(me)) {
            if (me != null) stopHorizontal(me);
            return true;
        }
        if (me.ad().hasManualMoveInput() || System.currentTimeMillis() - this.startedAtMs > 10000L) {
            if (!me.ad().hasManualMoveInput()) stopHorizontal(me);
            return true;
        }
        aaj cur = screen.e(this.itemId);
        if (cur == null) { stopHorizontal(me); return true; }
        this.targetX = cur.e().x;
        this.targetY = cur.e().y;
        if (inPickupRange(me, cur)) {
            stopHorizontal(me);
            return sendPickupOnce(cur.a) != 0;
        }
        navigateStep(me, cur);
        return false;
    }

    @Override
    public void b() { if (activeTask == this) activeTask = null; }
}
