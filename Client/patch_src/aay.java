import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.physics.box2d.Body;
import com.badlogic.gdx.physics.box2d.BodyDef;
import com.badlogic.gdx.physics.box2d.Fixture;
import com.badlogic.gdx.physics.box2d.RayCastCallback;
import com.badlogic.gdx.utils.Array;

/**
 * Patched MobMovementPlatform (aay — <= 400 lines, Zero-GC 60 FPS):
 *  - Speed 155 px/s (l() -> 1.55f when moveSpeed <= 1.05f), 0f on dummy or any CC.
 *  - Halts horizontal velocity immediately on CC (TDHS, Stun, Trói, Mafuba, Thôi miên, Sôcôla)
 *    with 0 sleepwalk and gravity-safe landing (no horizontal ice-skating off cliffs).
 *  - Server-synced chase (mode 1/2) & return (mode 3) within 600px leash, plus patrol (mode 0)
 *    with NPC Safe Zone (>= 500px), map bounds, and flying-mob wall guards.
 */
public class aay extends aax {
    private boolean p;
    private long lastObservedHp = -1L;
    private xy provokedBy = null;
    private long provokedUntilMs = 0L;
    private int syncMode = 0;
    private int syncTargetId = 0;
    private long lastSyncAtMs = 0L;
    private final Vector2 tmpPos = new Vector2();
    private boolean rayHitFlag;
    private boolean ignoreOneWayRay;

    private final RayCastCallback solidHitCallback = new RayCastCallback() {
        @Override public float reportRayFixture(Fixture f, Vector2 pt, Vector2 n, float fr) {
            Object ud = f.getUserData();
            if (ud instanceof xr && (!aay.this.ignoreOneWayRay || ud != xr.b)) { aay.this.rayHitFlag = true; return 0.0f; }
            return -1.0f;
        }
    };

    public aay(aat mob) {
        super(mob);
        this.p = avc.b(1, 2);
        if (avc.b(1, 3)) this.d((float) avc.a(0, 7));
    }

    public static void onServerAiSync(ajx screen, int mobId, int mode, int targetActorId, float xPx, float yPx) {
        if (screen == null) return;
        aat mob = screen.d(mobId);
        if (mob == null || mob.k() == null || mob.d() == null) return;
        Array<xv> ch = mob.d();
        for (int i = 0, n = ch.size; i < n; i++) {
            if (ch.get(i) instanceof aay) { ((aay) ch.get(i)).applyServerSync(mob, mode, targetActorId, xPx, yPx); return; }
        }
    }

    private void applyServerSync(aat mob, int mode, int targetActorId, float xPx, float yPx) {
        float scale = (xk.f > 0.0f) ? xk.f : 100.0f;
        float sx = xPx / scale, sy = yPx / scale;
        int prevMode = this.syncMode;
        this.syncMode = mode;
        this.syncTargetId = targetActorId;
        this.lastSyncAtMs = System.currentTimeMillis();
        if (mode != 0) { this.j.set(-1.0f, -1.0f); this.m = this.l; }
        else if (prevMode != 0) this.j.set(-1.0f, -1.0f);
        Vector2 cur = mob.e();
        if (cur != null && sx > 0.2f && sy > 0.2f && !mob.q() && !isMobHardCc(mob)
                && (Math.hypot(sx - cur.x, sy - cur.y) > (260.0f / scale) || (mode == 0 && Math.abs(sy - cur.y) > (65.0f / scale)))) {
            this.tmpPos.set(sx, sy);
            mob.a(this.tmpPos, 0.0f);
            if (mode == 0) haltHorizontalMovement(mob);
        }
    }

    private static void haltHorizontalMovement(aat mob) {
        if (mob == null || mob.k() == null) return;
        if (mob.aa() != null && mob.aa().c == 2) mob.k().setLinearVelocity(0.0f, 0.0f);
        else mob.k().setLinearVelocity(0.0f, mob.k().getLinearVelocity().y);
    }

    private static void syncBodyType(aat mob) {
        Body body = mob.k();
        if (body == null) return;
        xp st = mob.h();
        BodyDef.BodyType want = (st == xp.cx || st == xp.cy || st == xp.h) ? BodyDef.BodyType.StaticBody : BodyDef.BodyType.DynamicBody;
        if (body.getType() != want) body.setType(want);
    }

    private static boolean isMobHardCc(aat mob) {
        if (mob == null) return false;
        if (mob.x != null) {
            if (mob.x.h && avc.b(mob.x.i, mob.x.j)) mob.x.h = false;
            if (mob.x.k && avc.b(mob.x.l, mob.x.m)) mob.x.k = false;
            if (mob.x.b && avc.b(mob.x.c, mob.x.d)) mob.x.b = false;
            if (mob.x.e && avc.b(mob.x.f, mob.x.g)) mob.x.e = false;
            if (mob.x.c() || mob.x.e) return true;
        }
        return (mob.w != null && (mob.w.a == 9 || mob.w.a == 10)) || V2SkillEngine.isEntityCcActive(mob);
    }

    private static boolean isStaticDummy(aat mob) {
        return mob.aa() != null && (mob.aa().a == 20 || mob.aa().a == 95 || mob.aa().a == 147 || mob.aa().d <= 0);
    }

    @Override
    protected float l() {
        aat mob = (aat) this.b;
        if (this.i <= 0.0f || mob == null || mob.q() || isMobHardCc(mob) || isStaticDummy(mob)) return 0.0f;
        return (this.i <= 1.05f) ? 1.55f : this.i;
    }

    @Override
    protected void b(float delta) {
        aat mob = (aat) this.b;
        if (mob == null || mob.k() == null) return;
        if (isMobHardCc(mob)) { haltHorizontalMovement(mob); this.j.set(-1.0f, -1.0f); syncBodyType(mob); return; }
        this.e(delta);
        syncBodyType(mob);
    }

    private abh resolveActor(ajx screen, int actorId) {
        if (actorId == 0) return null;
        abh me = abh.aa();
        return (me != null && me.a == actorId) ? me : ((screen != null) ? screen.a(actorId) : null);
    }

    private abh findNearestLivingPlayer(aat mob, float maxDistUnits, boolean skipSafeZone, float safeRadius) {
        Vector2 mobPos = mob.e();
        float bestDist = maxDistUnits;
        abh best = null;
        ajx screen = mob.l();
        if (screen != null && screen.n() != null) {
            Array<abh> players = screen.n();
            for (int i = 0, n = players.size; i < n; i++) {
                abh pl = players.get(i);
                if (pl == null || pl.q() || pl.e() == null) continue;
                if (skipSafeZone && hitsNpcSafeZone(screen, mobPos.x, pl.e().x, safeRadius, false)) continue;
                float d = (float) Math.hypot(pl.e().x - mobPos.x, pl.e().y - mobPos.y);
                if (d <= bestDist) { bestDist = d; best = pl; }
            }
        } else {
            abh me = abh.aa();
            if (me != null && !me.q() && me.e() != null && (!skipSafeZone || !hitsNpcSafeZone(screen, mobPos.x, me.e().x, safeRadius, false))
                    && (float) Math.hypot(me.e().x - mobPos.x, me.e().y - mobPos.y) <= bestDist) best = me;
        }
        return best;
    }

    private void updateProvocationState(aat mob, xp st) {
        if (mob.q() || mob.t <= 0L) { this.lastObservedHp = 0L; this.provokedBy = null; this.provokedUntilMs = 0L; return; }
        if (this.lastObservedHp < 0L) { this.lastObservedHp = mob.t; return; }
        if ((this.lastObservedHp == 0L && mob.t > 0L) || (mob.t > this.lastObservedHp && mob.t >= mob.u)) {
            this.lastObservedHp = mob.t; this.provokedBy = null; this.provokedUntilMs = 0L; this.syncMode = 0; this.syncTargetId = 0; return;
        }
        if (mob.t > this.lastObservedHp) this.lastObservedHp = mob.t;
        if (mob.t < this.lastObservedHp || st == xp.cz || st == xp.da || st == xp.b || st == xp.c) {
            this.lastObservedHp = mob.t;
            float scale = (xk.f > 0.0f) ? xk.f : 100.0f;
            abh attacker = findNearestLivingPlayer(mob, 900.0f / scale, false, 0.0f);
            if (attacker != null) { this.provokedBy = attacker; this.provokedUntilMs = System.currentTimeMillis() + 20_000L; }
        }
    }

    private xy findEngagedTarget(aat mob, float scale) {
        if (mob == null || mob.q() || mob.aa() == null || mob.e() == null || isMobHardCc(mob)) return null;
        float safeRadius = 500.0f / scale;
        ajx screen = mob.l();
        int varId = (mob.w != null) ? mob.w.a : 0;
        if (varId >= 1 && varId <= 8) return findNearestLivingPlayer(mob, 240.0f / scale, true, safeRadius);
        if (this.provokedBy != null && System.currentTimeMillis() < this.provokedUntilMs && !this.provokedBy.q() && this.provokedBy.e() != null
                && !hitsNpcSafeZone(screen, mob.e().x, this.provokedBy.e().x, safeRadius, false)
                && (float) Math.hypot(this.provokedBy.e().x - mob.e().x, this.provokedBy.e().y - mob.e().y) <= (210.0f / scale)) {
            return this.provokedBy;
        }
        return null;
    }

    @Override
    protected void e(float delta) {
        aat mob = (aat) this.b;
        if (mob == null || mob.k() == null || mob.aa() == null) return;
        if (BossEngine.isBoss(mob)) { BossEngine.updateBossMovement(mob, delta); return; }

        xp st = mob.h();
        updateProvocationState(mob, st);
        if (mob.q() || mob.t <= 0L) {
            this.syncMode = 0; this.syncTargetId = 0; this.j.set(-1.0f, -1.0f); haltHorizontalMovement(mob); return;
        }
        if (isMobHardCc(mob) || st == xp.m || st == xp.b || st == xp.c
                || st == xp.cz || st == xp.da || st == xp.cx || st == xp.cy || st == xp.h) {
            haltHorizontalMovement(mob);
            if (!isMobHardCc(mob) && st != xp.m && this.provokedBy != null) mob.a(this.provokedBy);
            return;
        }
        if (this.i <= 0.0f || isStaticDummy(mob)) { haltHorizontalMovement(mob); return; }

        ajx screen = mob.l();
        float scale = (xk.f > 0.0f) ? xk.f : 100.0f, safeRadius = 500.0f / scale, leash = 600.0f / scale;
        boolean isFlying = (mob.aa().c == 2);
        if (this.syncMode == 1 || this.syncMode == 2) { runChaseMode(mob, screen, st, scale, safeRadius, leash, isFlying); return; }
        if (this.syncMode == 3) { runReturnMode(mob, screen, st, scale, safeRadius, isFlying); return; }

        xy target = findEngagedTarget(mob, scale);
        if (target != null) {
            haltHorizontalMovement(mob); this.j.set(-1.0f, -1.0f); this.m = this.l; mob.a(target);
            if (st == xp.dc) mob.a(xp.db);
            return;
        }
        runPatrolMode(mob, screen, st, delta, scale, safeRadius, isFlying);
    }

    private void runChaseMode(aat mob, ajx screen, xp st, float scale, float safeRadius, float leash, boolean isFlying) {
        abh target = resolveActor(screen, this.syncTargetId);
        if (target == null || target.q() || target.e() == null) {
            haltHorizontalMovement(mob);
            if (System.currentTimeMillis() - this.lastSyncAtMs > 4_000L) { this.syncMode = 0; this.syncTargetId = 0; }
            return;
        }
        Vector2 mobPos = mob.e(), tPos = target.e();
        boolean outLeash = isFlying
            ? (Math.hypot(tPos.x - mob.q.x, tPos.y - mob.q.y) > leash || Math.hypot(mobPos.x - mob.q.x, mobPos.y - mob.q.y) > leash + 0.30f)
            : (Math.abs(tPos.x - mob.q.x) > leash || Math.abs(mobPos.x - mob.q.x) > leash + 0.30f);
        if (hitsNpcSafeZone(screen, mobPos.x, tPos.x, safeRadius, false) || outLeash) {
            haltHorizontalMovement(mob); mob.a(target); return;
        }
        int varId = (mob.w != null) ? mob.w.a : 0;
        float atkRange = (varId >= 1 && varId <= 8) ? (240.0f / scale) : (210.0f / scale);
        if ((float) Math.hypot(tPos.x - mobPos.x, tPos.y - mobPos.y) <= atkRange) {
            haltHorizontalMovement(mob); mob.a(target);
            if (st == xp.dc) mob.a(xp.db);
            return;
        }
        if (st != xp.db && st != xp.dc) { haltHorizontalMovement(mob); return; }
        if (!moveMobTowards(mob, screen, tPos.x, tPos.y, scale, safeRadius, leash, isFlying)) {
            haltHorizontalMovement(mob); mob.a(target);
        } else if (Math.abs(mob.k().getLinearVelocity().x) <= 0.08f) mob.a(target);
    }

    private void runReturnMode(aat mob, ajx screen, xp st, float scale, float safeRadius, boolean isFlying) {
        Vector2 mobPos = mob.e();
        float dist = isFlying ? (float) Math.hypot(mob.q.x - mobPos.x, mob.q.y - mobPos.y) : Math.abs(mob.q.x - mobPos.x);
        if (dist <= (35.0f / scale)) {
            if (!mob.q() && !isMobHardCc(mob) && (isFlying || Math.abs(mob.q.y - mobPos.y) > (65.0f / scale))) mob.a(mob.q, 0.0f);
            haltHorizontalMovement(mob); this.syncMode = 0; this.syncTargetId = 0; return;
        }
        if (st != xp.db && st != xp.dc) { haltHorizontalMovement(mob); return; }
        boolean timedOut = (System.currentTimeMillis() - this.lastSyncAtMs > 5_000L);
        if (timedOut || !moveMobTowards(mob, screen, mob.q.x, mob.q.y, scale, safeRadius, 9999.0f, isFlying)) {
            haltHorizontalMovement(mob);
            if (timedOut) { this.syncMode = 0; this.syncTargetId = 0; }
        }
    }

    private boolean moveMobTowards(aat mob, ajx screen, float destX, float destY, float scale, float safeRadius, float leash, boolean isFlying) {
        float speed = this.l();
        if (speed <= 0.0f) return false;
        Vector2 mobPos = mob.e();
        float mapW = getMapDim(screen, scale, true), mapH = getMapDim(screen, scale, false);
        float dx = destX - mobPos.x, dy = destY - mobPos.y;
        if (isFlying) {
            float d = (float) Math.hypot(dx, dy);
            if (d <= 0.05f) return false;
            float vx = (dx / d) * speed, vy = (dy / d) * speed;
            float cx = mobPos.x + vx * 0.05f, cy = mobPos.y + vy * 0.05f;
            double lsx = cx - mob.q.x, lsy = cy - mob.q.y, lsd = Math.hypot(lsx, lsy);
            if (lsd > leash) {
                if (Math.hypot(mobPos.x - mob.q.x, mobPos.y - mob.q.y) >= leash - 0.02f && lsd > Math.hypot(mobPos.x - mob.q.x, mobPos.y - mob.q.y)) return false;
                float s = (float) (leash / lsd);
                cx = mob.q.x + (float) lsx * s; cy = mob.q.y + (float) lsy * s;
                vx = (cx - mobPos.x) / 0.05f; vy = (cy - mobPos.y) / 0.05f;
            }
            if (cx < 0.5f || cx > mapW - 0.5f || hitsNpcSafeZone(screen, mobPos.x, cx, safeRadius, true)
                    || (Math.abs(vx) > 0.01f && hasWallRay(mob, vx > 0.0f ? 1.0f : -1.0f, 0.0f))) vx = 0.0f;
            if (cy < 0.6f || cy > mapH - 0.8f || (Math.abs(vy) > 0.01f && hasWallRay(mob, 0.0f, vy > 0.0f ? 1.0f : -1.0f))) vy = 0.0f;
            if (vx == 0.0f && vy == 0.0f) return false;
            mob.k().setLinearVelocity(vx, vy);
            return true;
        }
        if (Math.abs(dx) <= 0.14f) return false;
        float dir = (dx >= 0.0f) ? 1.0f : -1.0f;
        this.p = (dir > 0.0f);
        float candX = mobPos.x + dir * 0.25f;
        if (candX < 0.4f || candX > mapW - 0.4f || Math.abs(candX - mob.q.x) > leash
                || hitsNpcSafeZone(screen, mobPos.x, candX, safeRadius, true) || !this.m() || this.n()) return false;
        mob.k().setLinearVelocity(dir * speed, mob.k().getLinearVelocity().y);
        return true;
    }

    private void runPatrolMode(aat mob, ajx screen, xp st, float delta, float scale, float safeRadius, boolean isFlying) {
        if (st != xp.db && st != xp.dc) { haltHorizontalMovement(mob); return; }
        this.m += delta;
        if (this.m < this.l) return;
        float speed = this.l();
        if (speed <= 0.0f) { haltHorizontalMovement(mob); return; }

        float mapW = getMapDim(screen, scale, true), mapH = getMapDim(screen, scale, false);
        float minX = 0.5f, maxX = Math.max(1.2f, mapW - 0.5f);
        if (mob.aa().d <= 0) { haltHorizontalMovement(mob); return; }
        float range = (float) mob.aa().d / scale;

        if (this.j.x == -1.0f || this.j.y == -1.0f) {
            float candL = Math.max(minX, mob.q.x - range), candR = Math.min(maxX, mob.q.x + range);
            float chosenX = this.p ? candL : candR;
            if (hitsNpcSafeZone(screen, mob.q.x, chosenX, safeRadius, false)) {
                float altX = this.p ? candR : candL;
                if (!hitsNpcSafeZone(screen, mob.q.x, altX, safeRadius, false)) { chosenX = altX; this.p = !this.p; }
                else chosenX = clampXOutsideNpcSafeZone(screen, mob.q.x, chosenX, safeRadius, minX, maxX);
            }
            float chosenY = isFlying ? Math.max(0.6f, Math.min(Math.max(0.8f, mapH - 0.8f), mob.q.y)) : mob.q.y;
            this.j.set(chosenX, chosenY);
            this.p = !this.p;
        }

        Vector2 mobPos = mob.e();
        float dx = this.j.x - mobPos.x, dir = (dx >= 0.0f) ? 1.0f : -1.0f;
        this.p = (dir > 0.0f);
        boolean hitSafe = hitsNpcSafeZone(screen, mobPos.x, mobPos.x + dir * 0.28f, safeRadius, true);
        boolean hitEdgeX = (mobPos.x <= minX && dir < 0.0f) || (mobPos.x >= maxX && dir > 0.0f);
        boolean blocked = isFlying
            ? (hitSafe || hitEdgeX || mobPos.y < 0.6f || mobPos.y > Math.max(0.8f, mapH - 0.8f) || hasWallRay(mob, dir, 0.0f))
            : (hitSafe || hitEdgeX || !this.m() || this.n());
        boolean reached = isFlying
            ? (Math.abs(dx) <= 0.25f || this.j.epsilonEquals(mobPos, 0.30f))
            : (Math.abs(dx) <= 0.35f || this.j.epsilonEquals(mobPos, 0.45f));

        if (reached || blocked) {
            haltHorizontalMovement(mob);
            if (blocked) this.p = (dir > 0.0f);
            if (avc.b(30, 100)) this.d((float) avc.a(1, 5)); else this.j.set(-1.0f, -1.0f);
            return;
        }
        if (isFlying) { this.k.set(this.j).sub(mobPos); mob.k().setLinearVelocity(this.k.nor().scl(speed)); }
        else mob.k().setLinearVelocity(dir * speed, mob.k().getLinearVelocity().y);
    }

    private static float getMapDim(ajx screen, float scale, boolean width) {
        if (screen != null && screen.h() != null) { int raw = width ? screen.h().m : screen.h().n; if (raw > 0) return (float) raw / scale; }
        return width ? 200.0f : 100.0f;
    }

    private static boolean hitsNpcSafeZone(ajx screen, float curX, float candX, float safeRadius, boolean onlyIfCloser) {
        if (screen == null || screen.p() == null || screen.p().d() == null) return false;
        Array<xv> ents = screen.p().d();
        for (int i = 0, n = ents.size; i < n; i++) {
            xv ent = ents.get(i);
            if (ent instanceof aba && ((aba) ent).f() && ((aba) ent).e() != null) {
                float nx = ((aba) ent).e().x, dCand = Math.abs(candX - nx);
                if (dCand < safeRadius && (!onlyIfCloser || dCand < Math.abs(curX - nx))) return true;
            }
        }
        return false;
    }

    private static float clampXOutsideNpcSafeZone(ajx screen, float fromX, float destX, float safeRadius, float minX, float maxX) {
        if (screen == null || screen.p() == null || screen.p().d() == null) return destX;
        Array<xv> ents = screen.p().d();
        float cur = destX;
        for (int i = 0, n = ents.size; i < n; i++) {
            xv ent = ents.get(i);
            if (ent instanceof aba && ((aba) ent).f() && ((aba) ent).e() != null) {
                float nx = ((aba) ent).e().x;
                if (Math.abs(cur - nx) < safeRadius) cur = (fromX >= nx) ? (nx + safeRadius) : (nx - safeRadius);
            }
        }
        return Math.max(minX, Math.min(maxX, cur));
    }

    private boolean hasWallRay(aat mob, float dirX, float dirY) {
        if (mob.l() == null || mob.l().f() == null) return false;
        float scale = (xk.f > 0.0f) ? xk.f : 100.0f, step = 12.0f / scale;
        Rectangle bounds = mob.g(); Vector2 pos = mob.e();
        this.ignoreOneWayRay = true; this.rayHitFlag = false;
        if (Math.abs(dirX) >= Math.abs(dirY)) {
            float dir = (dirX < 0.0f) ? -1.0f : 1.0f, hw = bounds.width * 0.5f, hh = bounds.height * 0.5f;
            this.o[0].set(pos.x + hw * dir, pos.y + hh); this.o[1].set(pos.x + (hw + step) * dir, pos.y - hh);
            mob.l().f().rayCast(this.solidHitCallback, this.o[0], this.o[1]);
            if (!this.rayHitFlag) {
                this.o[0].set(pos.x + hw * dir, pos.y - hh); this.o[1].set(pos.x + (hw + step) * dir, pos.y + hh);
                mob.l().f().rayCast(this.solidHitCallback, this.o[0], this.o[1]);
            }
        } else {
            float dir = (dirY < 0.0f) ? -1.0f : 1.0f, hw = bounds.width * 0.4f, hh = bounds.height * 0.5f;
            this.o[0].set(pos.x - hw, pos.y + hh * dir); this.o[1].set(pos.x + hw, pos.y + (hh + step) * dir);
            mob.l().f().rayCast(this.solidHitCallback, this.o[0], this.o[1]);
        }
        return this.rayHitFlag;
    }

    private boolean n() { return hasWallRay((aat) this.b, this.p ? 1.0f : -1.0f, 0.0f); }

    public boolean m() {
        aat mob = (aat) this.b;
        if (mob.l() == null || mob.l().f() == null) return true;
        float scale = (xk.f > 0.0f) ? xk.f : 100.0f, drop = 15.0f / scale;
        Vector2 bodyPos = mob.k().getPosition();
        float dir = this.p ? 1.0f : -1.0f;
        this.o[0].set(bodyPos.x, bodyPos.y);
        this.o[1].set(bodyPos.x + (mob.g().width / 2.0f + drop) * dir, bodyPos.y - mob.g().height / 2.0f - drop);
        this.ignoreOneWayRay = false; this.rayHitFlag = false;
        mob.l().f().rayCast(this.solidHitCallback, this.o[0], this.o[1]);
        return this.rayHitFlag;
    }
}
