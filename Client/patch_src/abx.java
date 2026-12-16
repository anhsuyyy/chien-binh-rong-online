import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.physics.box2d.Fixture;
import com.badlogic.gdx.physics.box2d.RayCastCallback;

/**
 * Patched Movement component (abx):
 *  - Keeps 100% original local player (abh.aa()) movement & physics.
 *  - Eliminates the 100ms sonic-afterimage (aab) stutter-snap on Character Bosses (abh.a >= 100_000),
 *    gliding Bosses smoothly along (X, Y) at their true moveSpeed/flySpeed so players can cleanly outrun & kite them.
 *  - Smooths remote player ground (X, Y) interpolation and relaxes snap timeout to 400ms.
 */
public class abx extends xv<abh> {
    public boolean i = true;
    private Vector2 m = new Vector2();
    private Vector2 n = new Vector2();
    protected long j = System.currentTimeMillis();
    protected Vector2 k = new Vector2(-1.0f, -1.0f);
    private long o;
    private Vector2 p = new Vector2(-1.0f, -1.0f);
    private Vector2 q = new Vector2(-1.0f, -1.0f);
    private float r;
    private float s;
    private float t = 19.0f;
    public boolean l;
    private float u;
    private float v = 0.2f;
    private float w;
    private final Vector2[] x = new Vector2[]{new Vector2(), new Vector2()};
    private boolean y;
    private float z;
    private float aa;
    private final Vector2 bossLastPos = new Vector2(-999.0f, -999.0f);
    private float petDeadElapsed = 0.0f;
    private int lastSafeMapId = -999;
    private float dropThroughStartY = -999.0f;
    private float dropThroughElapsed = 0.0f;
    private boolean wasStunFrozen = false;
    private final Vector2 tmpTarget = new Vector2();
    private final Vector2 tmpNext = new Vector2();
    private final float[] probeYsTmp = new float[3];
    private long autoFlyGraceUntilMs = 0L;
    private long autoProgressMs = 0L;
    private final Vector2 autoProgressPos = new Vector2(-999.0f, -999.0f);
    private int autoStuckTargetId = Integer.MIN_VALUE;
    private xq autoStuckTargetKind = null;
    private boolean autoTeleportedForTarget = false;
    private long autoTeleportedAtMs = 0L;
    private int blockedWallDir = 0;
    private boolean rayHit;
    private float rayDir;
    private float rayBestFloat;
    private float rayMaxY;

    private final RayCastCallback cbOneWay = new RayCastCallback() {
        @Override
        public float reportRayFixture(Fixture fixture, Vector2 point, Vector2 normal, float fraction) {
            if (fixture.getUserData() == xr.b) {
                abx.this.rayHit = true;
                return 0.0f;
            }
            return -1.0f;
        }
    };

    private final RayCastCallback cbAnyGround = new RayCastCallback() {
        @Override
        public float reportRayFixture(Fixture fixture, Vector2 point, Vector2 normal, float fraction) {
            if (fixture.getUserData() != null && fixture.getUserData() instanceof xr) {
                abx.this.rayHit = true;
                return 0.0f;
            }
            return -1.0f;
        }
    };

    private final RayCastCallback cbWallStepGuard = new RayCastCallback() {
        @Override
        public float reportRayFixture(Fixture fixture, Vector2 point, Vector2 normal, float fraction) {
            if (fixture.getUserData() != null && fixture.getUserData() instanceof xr && fixture.getUserData() != xr.b) {
                if (normal != null && (abx.this.rayDir * normal.x) < -0.55f) {
                    if (Float.isNaN(abx.this.rayBestFloat)
                            || (abx.this.rayDir > 0.0f ? point.x < abx.this.rayBestFloat : point.x > abx.this.rayBestFloat)) {
                        abx.this.rayBestFloat = point.x;
                    }
                    return fraction;
                }
            }
            return 1.0f;
        }
    };

    private final RayCastCallback cbSkySolidGround = new RayCastCallback() {
        @Override
        public float reportRayFixture(Fixture fixture, Vector2 point, Vector2 normal, float fraction) {
            if (fixture.getUserData() == xr.a && (normal == null || normal.y > 0.5f) && point.y <= abx.this.rayMaxY) {
                if (point.y > abx.this.rayBestFloat) {
                    abx.this.rayBestFloat = point.y;
                }
            }
            return 1.0f;
        }
    };

    private final RayCastCallback cbRescueSolidGround = new RayCastCallback() {
        @Override
        public float reportRayFixture(Fixture fixture, Vector2 point, Vector2 normal, float fraction) {
            if (fixture.getUserData() == xr.a && (normal == null || normal.y > 0.5f)) {
                if (abx.this.rayBestFloat < -9000.0f || point.y > abx.this.rayBestFloat) {
                    abx.this.rayBestFloat = point.y;
                }
            }
            return 1.0f;
        }
    };

    private final RayCastCallback cbFlyWallLift = new RayCastCallback() {
        @Override
        public float reportRayFixture(Fixture fixture, Vector2 point, Vector2 normal, float fraction) {
            if (fixture.getUserData() != null && fixture.getUserData() instanceof xr && (xr) fixture.getUserData() != xr.b) {
                abx.this.tmpTarget.set(abx.this.tmpTarget.x, point.y + ((abh) abx.this.b).g().height / 2.0f);
                return 0.0f;
            }
            return 1.0f;
        }
    };

    private final RayCastCallback cbSnapGround = new RayCastCallback() {
        @Override
        public float reportRayFixture(Fixture fixture, Vector2 point, Vector2 normal, float fraction) {
            Object ud = fixture.getUserData();
            if ((ud == xr.a || ud == xr.b) && (normal == null || normal.y > 0.5f) && point.y <= abx.this.rayMaxY) {
                if (point.y > abx.this.rayBestFloat) {
                    abx.this.rayBestFloat = point.y;
                }
            }
            return 1.0f;
        }
    };

    private final RayCastCallback cbWalkStepLift = new RayCastCallback() {
        @Override
        public float reportRayFixture(Fixture fixture, Vector2 point, Vector2 normal, float fraction) {
            Object ud = fixture.getUserData();
            if ((ud == xr.a || (ud == xr.b && point.y <= abx.this.rayMaxY)) && (normal == null || normal.y > 0.5f)) {
                float candY = point.y + ((abh) abx.this.b).g().height / 2.0f;
                if (candY > abx.this.tmpTarget.y) {
                    abx.this.tmpTarget.set(abx.this.tmpTarget.x, candY);
                }
                return 0.0f;
            }
            return 1.0f;
        }
    };

    private final RayCastCallback cbWallCheck = new RayCastCallback() {
        @Override
        public float reportRayFixture(Fixture fixture, Vector2 point, Vector2 normal, float fraction) {
            if (fixture.getUserData() != null && fixture.getUserData() instanceof xr && (xr) fixture.getUserData() != xr.b) {
                if (normal != null && (abx.this.rayDir * normal.x) < -0.55f) {
                    abx.this.rayHit = true;
                    return 0.0f;
                }
            }
            return -1.0f;
        }
    };

    public abx(abh player) {
        super(player);
    }

    private static boolean isCharacterBoss(abh pl) {
        return pl != null && pl.a >= 100_000;
    }

    private static boolean isDiscipleActor(abh pl) {
        return pl != null && pl.a < 0;
    }

    private static boolean isServerGlidedActor(abh pl) {
        return pl != null && (pl.a >= 100_000 || pl.a < 0);
    }

    public static boolean canLocalPlayerFly(abh pl) {
        if (pl == null || !pl.equals(abh.aa())) return true;
        if (afz.a != null && afz.a.size > 6) {
            agh mount = afz.a.get(6);
            if (mount != null && !mount.b() && mount.c != null && mount.c.b == 17) return true;
        }
        if (pl.t == null) return true;
        long maxMp = Math.max(1L, pl.t.p);
        long minNeed = Math.min(maxMp, Math.max(15L, Math.round(maxMp * 0.02)));
        return pl.t.k > 0L && pl.t.k >= minNeed;
    }

    private boolean hasOneWayOverlapInBody(abh pl) {
        Rectangle bounds = pl.g();
        Vector2 pos = pl.k().getPosition();
        this.rayHit = false;
        float yBot = pos.y - bounds.height * 0.5f - 0.04f;
        float yTop = pos.y + bounds.height * 0.5f + 0.04f;
        for (int side = -1; side <= 1; side += 2) {
            if (this.rayHit) break;
            float rx = pos.x + (bounds.width * 0.45f) * side;
            this.x[0].set(rx, yTop);
            this.x[1].set(rx, yBot);
            pl.l().f().rayCast(this.cbOneWay, this.x[0], this.x[1]);
        }
        return this.rayHit;
    }

    private boolean guardFloorAndMapLoad(abh pl, float dt) {
        if (!pl.equals(abh.aa()) || pl.k() == null) {
            return false;
        }
        this.blockedWallDir = 0;
        aar mapComp = (pl.b instanceof ajx) ? ((ajx) pl.b).h() : null;
        // 1. Freeze physics & clear isSensor while map Box2D floor is loading (aar.s == false) or right on map switch!
        if (mapComp != null) {
            if (!mapComp.s || mapComp.t) {
                this.l = false;
                this.dropThroughElapsed = 0.0f;
                pl.b(false);
                pl.k().setLinearVelocity(0.0f, 0.0f);
                pl.k().setGravityScale(0.0f);
                this.b(0);
                return true;
            }
            if (mapComp.j != this.lastSafeMapId) {
                this.lastSafeMapId = mapComp.j;
                this.l = false;
                this.dropThroughElapsed = 0.0f;
                pl.b(false);
                Vector2 v0 = pl.k().getLinearVelocity();
                if (v0.y != 0.0f) {
                    pl.k().setLinearVelocity(0.0f, 0.0f);
                }
            }
        }

        Vector2 pos = pl.k().getPosition();
        Vector2 vel = pl.k().getLinearVelocity();
        Rectangle bounds = pl.g();
        float halfW = (bounds != null && bounds.width > 0.05f) ? (bounds.width * 0.5f) : 0.30f;
        float halfH = (bounds != null && bounds.height > 0.1f) ? (bounds.height * 0.5f) : 0.675f;
        float footY = pos.y - halfH;

        // 2. Impenetrable Horizontal Solid-Step / Wall Ejection Guard (crucial when pl.p() isSensor==true during a running jump!):
        //    Starts rays from BEHIND center (pos.x - dir*0.35f) so Box2D RayCast ALWAYS hits even if edge entered a PolygonShape step!
        float moveDir = (Math.abs(vel.x) > 0.01f) ? (vel.x < 0.0f ? -1.0f : 1.0f) : (pl.i ? -1.0f : 1.0f);
        this.probeYsTmp[0] = footY + 0.10f;
        this.probeYsTmp[1] = pos.y;
        this.probeYsTmp[2] = pos.y + halfH - 0.06f;
        this.rayBestFloat = Float.NaN;
        this.rayDir = moveDir;
        for (int pyIdx = 0; pyIdx < 3; pyIdx++) {
            float py = this.probeYsTmp[pyIdx];
            this.x[0].set(pos.x - moveDir * 0.35f, py);
            this.x[1].set(pos.x + moveDir * (halfW + 0.08f), py);
            pl.l().f().rayCast(this.cbWallStepGuard, this.x[0], this.x[1]);
        }
        if (!Float.isNaN(this.rayBestFloat)) {
            float frontEdge = pos.x + moveDir * halfW;
            if ((moveDir > 0.0f && frontEdge > this.rayBestFloat - 0.01f) || (moveDir < 0.0f && frontEdge < this.rayBestFloat + 0.01f)) {
                this.blockedWallDir = (moveDir > 0.0f) ? 1 : -1;
                pos.x = this.rayBestFloat - moveDir * (halfW + 0.015f);
                pl.a(pos.x, pos.y, 0.0f);
                if (moveDir * vel.x > 0.0f) {
                    vel.x = 0.0f;
                    pl.k().setLinearVelocity(0.0f, vel.y);
                }
            }
        }

        if (TerrainFloorGuard.enforceLocalPlayerAboveGround(pl, mapComp)) {
            pos = pl.k().getPosition();
            vel = pl.k().getLinearVelocity();
            footY = pos.y - halfH;
            if (!pl.x) {
                this.l = false;
                this.dropThroughElapsed = 0.0f;
            }
        }

        // 3. Sky-Downward Solid Ground (xr.a) Guard (starts 8.0m HIGH ABOVE in the sky so Box2D RayCast is NEVER inside a PolygonShape box!):
        if (!pl.x) {
            this.rayBestFloat = -9999.0f;
            this.rayMaxY = pos.y + 0.05f; // Only ground/steps at or below waist, ignoring ceilings overhead!
            this.x[0].set(pos.x, pos.y + 8.0f);
            this.x[1].set(pos.x, -2.0f);
            pl.l().f().rayCast(this.cbSkySolidGround, this.x[0], this.x[1]);

            if (this.rayBestFloat > -9000.0f) {
                // First lift character cleanly ABOVE solid ground BEFORE disabling sensor so Box2D NEVER depenetrates downward!
                if (footY < this.rayBestFloat - 0.015f) {
                    pos.y = this.rayBestFloat + halfH + 0.01f;
                    footY = pos.y - halfH;
                    pl.a(pos.x, pos.y, 0.0f);
                    if (vel.y < 0.0f) {
                        vel.y = 0.0f;
                        pl.k().setLinearVelocity(vel.x, 0.0f);
                    }
                }
                if (pl.p() && vel.y <= 0.05f && (footY - this.rayBestFloat) <= 0.35f) {
                    this.l = false;
                    this.dropThroughElapsed = 0.0f;
                    pl.b(false);
                }
            } else if (pos.y < 0.22f) {
                // Emergency under-map rescue if player somehow reached y < 22px
                this.rayBestFloat = -9999.0f;
                this.x[0].set(pos.x, 25.0f);
                this.x[1].set(pos.x, -5.0f);
                pl.l().f().rayCast(this.cbRescueSolidGround, this.x[0], this.x[1]);
                float safeY = (this.rayBestFloat > -9000.0f) ? (this.rayBestFloat + halfH + 0.06f) : 3.5f;
                pl.a(pos.x, safeY, 0.0f);
                pl.k().setLinearVelocity(0.0f, 0.0f);
                this.l = false;
                pl.b(false);
            }
        }

        // 4. Reliable sensor reset after intentional drop-down (abx.m) or upward jump (abx.l)
        if (this.l) {
            this.dropThroughElapsed += dt;
            if (this.dropThroughElapsed >= 0.26f || (this.dropThroughStartY > -900.0f && pos.y <= this.dropThroughStartY - 0.40f)) {
                if (!hasOneWayOverlapInBody(pl)) {
                    this.l = false;
                    this.dropThroughElapsed = 0.0f;
                    if (this.p.epsilonEquals(-1.0f, -1.0f)) {
                        pl.b(false);
                    }
                }
            }
        } else if (pl.p() && this.p.epsilonEquals(-1.0f, -1.0f) && vel.y <= 0.05f) {
            if (!hasOneWayOverlapInBody(pl)) {
                pl.b(false);
            }
        }
        return false;
    }

    @Override
    protected void b(float dt) {
        abh pl = (abh) this.b;
        if (pl == null || pl.t == null || pl.k() == null) {
            return;
        }
        if (guardFloorAndMapLoad(pl, dt)) {
            return;
        }
        // Player Stun Freeze: suspend completely still (hovering in mid-air if airborne!) in hurt pose (xp.m)!
        if (!pl.q() && !isCharacterBoss(pl) && V2SkillEngine.isPlayerStunned(pl)) {
            this.wasStunFrozen = true;
            pl.k().setLinearVelocity(0.0f, 0.0f);
            pl.k().setGravityScale(0.0f);
            if (pl.equals(abh.aa())) {
                this.m.set(0.0f, 0.0f);
                this.b(0);
            }
            if (pl.h() != xp.m) {
                pl.a(xp.m);
            }
            return;
        } else if (this.wasStunFrozen) {
            this.wasStunFrozen = false;
            if (!pl.q()) {
                pl.k().setGravityScale(pl.x ? 0.0f : 1.0f);
                if (pl.h() == xp.m) {
                    pl.a(pl.x ? xp.de : xp.db);
                }
            }
        }
        if (isCharacterBoss(pl)) {
            // Live combat Boss (pkType == 3) never enters tombstone; authoritative Server hp<=0 + pkType!=3 cleanly plays death pose.
            if (pl.t.d != null && pl.t.d.f == 3 && pl.t.j <= 0L) {
                pl.t.j = 1L;
            }
            if (pl.t.j <= 0L && (pl.t.d == null || pl.t.d.f != 3)) {
                this.b(0);
                if (pl.h() != xp.h) {
                    pl.a(xp.h);
                    pl.ae();
                }
                return;
            }
            if (pl.h() == xp.h && pl.t.j > 0L) {
                pl.a(pl.x ? xp.de : xp.db);
            }
        }
        if (isServerGlidedActor(pl) && !pl.q() && pl.t.j > 0L) {
            Vector2 curPos = pl.e();
            if (this.bossLastPos.x > -900.0f && curPos.dst(this.bossLastPos) >= 0.95f) {
                // Boss or Disciple executed an Instant Teleport (cmd=16)! Spawn crisp afterimage at departure + lock target p!
                if (pl.b instanceof ajx) {
                    aab afterImg = new aab((ajx) pl.b);
                    afterImg.a(this.bossLastPos.x, this.bossLastPos.y, 0.0f);
                    ((ajx) pl.b).a((xv) afterImg);
                }
                aem.a().a(xm.bn);
                this.p.set(curPos);
            }
            this.bossLastPos.set(curPos);
        }
        if (isDiscipleActor(pl)) {
            // Purge any older duplicate actor in screen.n() sharing the same petId so tombstones never duplicate on respawn!
            if (pl.b instanceof ajx) {
                com.badlogic.gdx.utils.Array<abh> actors = ((ajx) pl.b).n();
                for (int idx = actors.size - 1; idx >= 0; idx--) {
                    abh other = actors.get(idx);
                    if (other != null && other != pl && other.a == pl.a) {
                        if (abh.ab() == other) {
                            other.l().a((xv) other, true);
                        } else if (abh.ab() == pl) {
                            other.l().a((xv) other, true);
                        }
                    }
                }
            }
            // Keep Disciple fixture solid on ground so Box2D never drags it through one-way platforms!
            if (!pl.x && pl.p()) {
                pl.b(false);
            }
            if (pl.q() || pl.t.j <= 0L) {
                // Leave dead Disciple's soul/gravestone (xp.h) at its death spot until revival!
                this.b(0);
                if (pl.x) {
                    pl.c(false);
                }
                pl.k().setGravityScale(1.0f);
                pl.k().setLinearVelocity(0.0f, pl.k().getLinearVelocity().y);
                if (pl.h() != xp.h) {
                    pl.a(xp.h);
                }
                return;
            } else {
                this.petDeadElapsed = 0.0f;
                if (pl.h() == xp.h) {
                    pl.a(pl.x ? xp.de : xp.db);
                }
            }
        }
        this.r = (float) pl.t.w / 10.0f;
        this.s = (float) pl.t.x / 10.0f;
        this.m(dt);
        if (this.y) {
            return;
        }
        this.q();
        this.r();
        this.o();
        this.d(dt);
        this.h(dt);
        this.g(dt);
        this.s();
        this.k(dt);
        boolean holdAirSkill = V2SkillEngine.isHoldingTroi(pl) || (pl.x && isChannelingTtnl(pl));
        if (holdAirSkill && (!pl.equals(abh.aa()) || (!this.hasManualMoveInput() && this.p.epsilonEquals(-1.0f, -1.0f)))) {
            pl.k().setLinearVelocity(0.0f, 0.0f);
            pl.k().setGravityScale(0.0f);
        } else if (isDiscipleActor(pl)) {
            // Keep living Disciple completely Server-authoritative (no Box2D gravity drop/xp.o flicker on ground)!
            pl.k().setGravityScale(0.0f);
            if (!pl.x && pl.k().getLinearVelocity().y != 0.0f) {
                pl.k().setLinearVelocity(0.0f, 0.0f);
            }
        } else if (!pl.x) {
            if (this.p() || (isServerGlidedActor(pl) && !this.p.epsilonEquals(-1.0f, -1.0f) && Math.abs(this.p.y - pl.e().y) > 0.04f)) {
                pl.k().setGravityScale(0.0f);
            } else {
                pl.k().setGravityScale(1.0f);
            }
        }
        if (pl.q()) {
            if (pl.k().getGravityScale() == 0.0f) {
                pl.k().setGravityScale(1.0f);
            }
            pl.k().setLinearVelocity(0.0f, pl.k().getLinearVelocity().y);
        }
        if (pl.k().getLinearVelocity().x != 0.0f) {
            if (pl.equals(abh.aa()) && Math.abs(pl.k().getLinearVelocity().x) > 0.005f) {
                pl.i = pl.k().getLinearVelocity().x < 0.0f;
            }
            if (this.l(12.0f / xk.f)) {
                pl.k().setLinearVelocity(0.0f, pl.k().getLinearVelocity().y);
            }
        }
        pl.d(this.p());
        if (isServerGlidedActor(pl)) {
            this.bossLastPos.set(pl.e());
        }
    }

    private void o() {
        abh pl = (abh) this.b;
        if (!pl.equals(abh.aa())) {
            return;
        }
        if (pl.b(abj.class).n() || !this.p.epsilonEquals(-1.0f, -1.0f)) {
            if (this.hasManualMoveInput()) {
                this.b(1);
                pl.b(abj.class).b(false);
            }
            this.k();
        }
        if (this.p()) {
            this.k();
        }
    }

    private boolean p() {
        abh pl = (abh) this.b;
        if (V2SkillEngine.isHoldingTroi(pl)) {
            return false;
        }
        switch (pl.h()) {
            case at:
            case au:
            case z:
            case aa:
            case ab:
            case ac:
            case am:
            case an:
            case ao:
            case as:
            case az:
            case ay:
            case ax:
            case be:
            case bf:
            case bw:
            case cg:
            case ci:
            case cj:
            case ck:
            case cq:
            case co:
            case cr:
            case ct:
            case cs:
            case cu:
            case cd:
            case ce:
            case cv:
            case cw:
            case ar:
            case ap:
            case aq:
            case bj:
            case bk:
            case bn:
            case bo:
            case bl:
            case bm:
            case bp:
            case bq:
            case ah:
            case ai:
            case aj:
            case ak:
            case df:
            case br:
            case bs:
            case bt:
            case bu:
            case bz:
            case ca:
            case cb:
            case cc:
            case ba:
            case bb:
            case bc:
            case bd:
            case dg:
            case dh:
            case di:
            case dj:
            case r:
            case u:
            case s:
            case v:
            case t:
            case w:
            case dk:
            case dl:
            case h:
            case cn:
            case cp:
            case ch:
            case cf: {
                return true;
            }
            default: {
                return false;
            }
        }
    }

    private void q() {
    }

    private void r() {
        abh pl = (abh) this.b;
        if (pl.equals(abh.aa())) {
            if (isMoveBlocked(pl)) {
                this.m.set(0.0f, 0.0f);
                return;
            }
            this.m.set(aeq.a().a("Horizontal"), aeq.a().a("Vertical")).add(aeq.a().b);
            if (Math.abs(aeq.a().b.x) > 0.08f) {
                pl.i = aeq.a().b.x < 0.0f;
            }
            if (this.hasManualMoveInput()) {
                ((ajx) pl.b).a((ym) null);
                if (V2SkillEngine.isHoldingTroi(pl)) {
                    V2SkillEngine.dismissLocalTroi(pl);
                }
                dismissLocalTtnl(pl);
            } else {
                if (V2SkillEngine.isHoldingTroi(pl)
                        && (aeq.a().a(aek.l.a) || aeq.a().b(aek.m.a))) {
                    V2SkillEngine.dismissLocalTroi(pl);
                }
                if (isChannelingTtnl(pl)
                        && (aeq.a().a(aek.l.a) || aeq.a().b(aek.m.a) || aeq.a().a(aek.m.a))) {
                    dismissLocalTtnl(pl);
                }
            }
        }
    }

    private void d(float dt) {
        abh pl = (abh) this.b;
        if (!pl.equals(abh.aa())) {
            return;
        }
        if (!this.u() || V2SkillEngine.isChargingBigSkillPose(pl)) {
            return;
        }
        if (!ye.n) {
            return;
        }
        if (pl.x) {
            this.e(dt);
        } else {
            this.f(dt);
        }
    }

    private void e(float dt) {
        this.q.set(this.m.nor().scl(this.s));
        if (aeq.a().b.y < -0.4f || aeq.a().a(aek.m.a)) {
            this.q.y = 0.0f;
            adz.a().u();
        }
        ((abh) this.b).k().setLinearVelocity(this.q);
    }

    private void f(float dt) {
        abh pl = (abh) this.b;
        float horiz = aeq.a().a("Horizontal");
        float rawHoriz = horiz + aeq.a().b.x;
        this.n.set(rawHoriz, 0.0f).nor().scl(this.r);
        if (Math.abs(rawHoriz) > 0.08f) {
            pl.b(abj.class).b(false);
        }
        this.n.set(this.n.x, pl.k().getLinearVelocity().y);
        if (this.p()) {
            this.n.y = 0.0f;
        }
        pl.k().setLinearVelocity(this.n);
        if (aeq.a().b.y > 0.4f) {
            this.t();
        } else if (aeq.a().b.y < -0.9f) {
            this.m();
        }
        if (aeq.a().a(aek.l.a)) {
            this.t();
        }
        if (aeq.a().b(aek.m.a)) {
            this.m();
        }
    }

    private void g(float dt) {
        abh pl = (abh) this.b;
        if (!pl.equals(abh.aa())) {
            return;
        }
        Vector2 vel = pl.k().getLinearVelocity();
        if (!pl.x) {
            if (this.m.y > 0.0f && vel.y < -5.0f && canLocalPlayerFly(pl)) {
                pl.c(true);
            }
        } else if (V2SkillEngine.isHoldingTroi(pl) || V2SkillEngine.isChargingBigSkillPose(pl)
                || (isChannelingTtnl(pl) && !this.hasManualMoveInput() && this.p.epsilonEquals(-1.0f, -1.0f))) {
            // Keep mid-air hover during #47 Trói hold, #9/#22/#12 charge, and stationary #37 TTNL!
            this.k();
        } else if (this.m.epsilonEquals(Vector2.Zero)) {
            this.u += dt;
            if (this.u >= 0.5f) {
                adz.a().u();
            }
        } else {
            this.k();
        }
        switch (pl.h()) {
            case at:
            case av: {
                if (pl.k().getLinearVelocity().y < 0.0f) {
                    pl.k().setLinearVelocity(0.0f, 0.0f);
                }
                break;
            }
            default: {
                break;
            }
        }
    }

    public void k() {
        this.u = 0.0f;
    }

    private void smoothStepBoss(abh boss, float dt) {
        if (this.p.epsilonEquals(-1.0f, -1.0f)) {
            this.l = false;
            return;
        }
        Vector2 cur = boss.e();
        float dx = this.p.x - cur.x;
        float dy = this.p.y - cur.y;
        float dist = (float) Math.hypot(dx, dy);

        // If hugely desynced (> 650px), snap silently without sonic afterimage
        if (dist > 6.5f && avc.b(this.o, 1200)) {
            this.l = false;
            boss.a(this.p, 0.0f);
            boss.k().setGravityScale(boss.x ? 0.0f : 1.0f);
            boss.k().setLinearVelocity(Vector2.Zero);
            this.b(3);
            return;
        }

        if (Math.abs(dx) > 0.004f) {
            boss.i = dx < 0.0f;
        }

        float minSpd = isDiscipleActor(boss) ? 4.4f : 2.2f;
        float spd = Math.max(minSpd, boss.x ? this.s : this.r);
        // Catch up briskly if Disciple ever trails > 85px behind authoritative server position!
        if (isDiscipleActor(boss) && dist > 0.85f) {
            spd = Math.max(spd, Math.min(14.0f, dist * 4.8f));
        }
        float maxStep = spd * Math.min(0.05f, Math.max(0.004f, dt));
        if (dist <= maxStep || dist < 0.02f) {
            this.l = false;
            boss.a(this.p.x, this.p.y, 0.0f);
            boolean zeroG = boss.x || isDiscipleActor(boss);
            boss.k().setGravityScale(zeroG ? 0.0f : 1.0f);
            boss.k().setLinearVelocity(0.0f, zeroG ? 0.0f : boss.k().getLinearVelocity().y);
            this.b(3);
            return;
        }

        float inv = maxStep / dist;
        float nx = cur.x + dx * inv;
        float ny = cur.y + dy * inv;
        this.l = (dy < -0.06f); // Smoothly pass down through one-way ledges only while descending!
        boss.a(nx, ny, 0.0f);
        if (boss.x || isDiscipleActor(boss) || Math.abs(dy) > 0.03f) {
            boss.k().setGravityScale(0.0f);
            boss.k().setLinearVelocity(0.0f, 0.0f);
        } else {
            boss.k().setGravityScale(1.0f);
            boss.k().setLinearVelocity(0.0f, boss.k().getLinearVelocity().y);
        }
    }

    private void h(float dt) {
        abh pl = (abh) this.b;
        if (pl.q()) {
            return;
        }
        if (!this.u()) {
            pl.k().setLinearVelocity(Vector2.Zero);
            // CRITICAL: Do NOT wipe this.p on Server-glided Bosses/Disciples during attack animations!
            // Wiping this.p stranded the Disciple far away after finishing a punch!
            if (!isServerGlidedActor(pl)) {
                this.b(2);
            } else {
                this.l = false;
            }
            if (pl.equals(abh.aa())) {
                this.autoProgressMs = 0L;
            }
            return;
        }
        if (isServerGlidedActor(pl)) {
            smoothStepBoss(pl, dt);
            return;
        }
        abj localAtk = pl.equals(abh.aa()) ? pl.b(abj.class) : null;
        boolean isAuto = localAtk != null && localAtk.n();
        boolean stunned = pl.equals(abh.aa()) && V2SkillEngine.isPlayerStunned(pl);
        boolean chargingBig = pl.equals(abh.aa()) && V2SkillEngine.isChargingBigSkillPose(pl);
        long nowMs = System.currentTimeMillis();
        if (!this.p.epsilonEquals(-1.0f, -1.0f) && !pl.ag() && avc.b(this.o, 400)) {
            if (pl.e().dst(this.p) > 0.8f) {
                aab afterImg = new aab((ajx) pl.b);
                afterImg.a(pl.e().x, pl.e().y, 0.0f);
                ((ajx) pl.b).a((xv) afterImg);
            }
            this.tmpTarget.set(this.p);
            pl.a(this.tmpTarget, 0.0f);
            pl.k().setLinearVelocity(Vector2.Zero);
            this.b(3);
            return;
        }
        if (pl.equals(abh.aa())) {
            xy curTarget = (isAuto && (pl.b instanceof ajx)) ? ((ajx) pl.b).c : null;
            boolean validAutoTarget = isAuto && curTarget != null && (curTarget.k == xq.j || curTarget.k == xq.a);
            if (validAutoTarget && !stunned && !chargingBig) {
                int curTid = curTarget.a;
                xq curKind = curTarget.k;
                if (curTid != this.autoStuckTargetId || curKind != this.autoStuckTargetKind) {
                    this.autoStuckTargetId = curTid;
                    this.autoStuckTargetKind = curKind;
                    this.autoTeleportedForTarget = false;
                    this.autoTeleportedAtMs = 0L;
                    this.autoProgressPos.set(pl.e());
                    this.autoProgressMs = nowMs;
                } else {
                    boolean trackingCur = (curKind == xq.j && curTarget instanceof aat && yk.isTrackingTarget((aat) curTarget))
                            || (curKind == xq.a && curTarget instanceof abh && MoveThenAttackAbh.isTrackingTarget((abh) curTarget));
                    boolean hasNavDest = !this.p.epsilonEquals(-1.0f, -1.0f);
                    boolean outOfRange = (pl.d(curTarget) > yk.computeEffectiveCastRangeX(pl)
                            || pl.e(curTarget) > yk.computeEffectiveCastRangeY(pl));
                    if (this.autoTeleportedForTarget) {
                        if (this.autoTeleportedAtMs > 0L
                                && (trackingCur || hasNavDest || outOfRange)
                                && (nowMs - this.autoTeleportedAtMs) >= 2500L) {
                            abj.markTargetUnreachable(curTarget, 8000L);
                            if (pl.b instanceof ajx) {
                                ((ajx) pl.b).a((ym) null);
                                ((ajx) pl.b).g();
                            }
                            this.resetAutoStuckState();
                            this.b(3);
                            return;
                        }
                    } else if (hasNavDest || outOfRange) {
                        if (this.autoProgressMs == 0L || pl.e().dst(this.autoProgressPos) >= 0.25f) {
                            this.autoProgressPos.set(pl.e());
                            this.autoProgressMs = nowMs;
                        } else if ((nowMs - this.autoProgressMs) >= 3000L) {
                            aar mapComp = (pl.b instanceof ajx) ? ((ajx) pl.b).h() : null;
                            if (hasNavDest) {
                                this.tmpTarget.set(this.p);
                            } else {
                                this.tmpTarget.set(curTarget.e().x, curTarget.e().y);
                            }
                            snapTargetToGroundSurface(pl, this.tmpTarget);
                            TerrainFloorGuard.clampTeleportTarget(pl, mapComp, this.tmpTarget);
                            if (pl.e().dst(this.tmpTarget) > 0.8f && (pl.b instanceof ajx)) {
                                aab afterImg = new aab((ajx) pl.b);
                                afterImg.a(pl.e().x, pl.e().y, 0.0f);
                                ((ajx) pl.b).a((xv) afterImg);
                            }
                            pl.a(this.tmpTarget, 0.0f);
                            pl.k().setLinearVelocity(Vector2.Zero);
                            if (isTargetNearGroundSurface(pl, mapComp, this.tmpTarget)) {
                                if (pl.x) {
                                    pl.c(false);
                                }
                                pl.b(false);
                            } else if (canLocalPlayerFly(pl)) {
                                if (!pl.x) {
                                    pl.c(true);
                                }
                                pl.k().setGravityScale(0.0f);
                            } else {
                                if (pl.x) {
                                    pl.c(false);
                                }
                                pl.b(false);
                            }
                            this.autoTeleportedForTarget = true;
                            this.autoTeleportedAtMs = nowMs;
                            this.autoProgressPos.set(this.tmpTarget);
                            this.autoProgressMs = nowMs;
                            this.p.set(-1.0f, -1.0f);
                            return;
                        }
                    } else {
                        this.autoProgressMs = 0L;
                    }
                }
            } else if (!validAutoTarget) {
                this.resetAutoStuckState();
            } else {
                this.autoProgressMs = 0L;
            }
        }
        if (pl.x) {
            this.i(dt);
        } else {
            this.j(dt);
        }
    }

    private void i(float dt) {
        abh pl = (abh) this.b;
        if (!this.m.epsilonEquals(Vector2.Zero)) {
            this.b(4);
            this.n.set(Vector2.Zero);
            return;
        }
        if (this.p.epsilonEquals(-1.0f, -1.0f) || this.b == null || pl.k() == null) {
            return;
        }
        float flyStopTolX = Math.max(0.06f, this.s * dt * 1.5f);
        if (Math.abs(this.p.x - pl.e().x) > flyStopTolX) {
            pl.i = this.p.x < pl.e().x;
        }
        final Vector2 target = this.tmpTarget.set(this.p);
        if (pl.equals(abh.aa())) {
            snapTargetToGroundSurface(pl, target);
        }
        if (this.l(0.14f)) {
            this.x[0].set(pl.e().x + pl.g().width * (pl.i ? -1.0f : 1.0f), pl.e().y + pl.g().height * 3.0f);
            this.x[1].set(pl.e().x + pl.g().width * (pl.i ? -1.0f : 1.0f), pl.e().y - pl.g().height / 2.0f);
            pl.l().f().rayCast(this.cbFlyWallLift, this.x[0], this.x[1]);
        }
        this.a(dt, target);
    }

    private void a(float dt, Vector2 target) {
        abh pl = (abh) this.b;
        this.q.set(target).sub(pl.e());
        float flyStopTolX = Math.max(0.06f, this.s * dt * 1.5f);
        float flyStopTolY = this.n() ? 0.65f : 0.16f;
        if ((Math.abs(target.x - pl.e().x) <= flyStopTolX && Math.abs(target.y - pl.e().y) <= flyStopTolY)
                || pl.e().epsilonEquals(target, this.s * dt)) {
            this.b(5);
            pl.k().setLinearVelocity(0.0f, 0.0f);
            return;
        }
        int wantDir = (target.x < pl.e().x) ? -1 : 1;
        boolean wallAhead = pl.equals(abh.aa()) && (this.l(0.14f) || this.blockedWallDir == wantDir);
        if (wallAhead) {
            this.q.x = 0.0f;
            if (this.q.y < 1.2f) {
                this.q.y = 1.2f;
            }
        }
        pl.k().setLinearVelocity(this.q.nor().scl(this.s));
        if (!pl.p()) {
            pl.b(true);
        }
        long nowMs = System.currentTimeMillis();
        if (this.n()
                && nowMs >= this.autoFlyGraceUntilMs
                && target.y <= pl.e().y + 0.05f
                && !wallAhead) {
            pl.c(false);
        }
        if (!pl.equals(abh.aa()) && target.y > pl.e().y && !pl.x) {
            pl.c(true);
        }
    }

    private void snapTargetToGroundSurface(final abh pl, final Vector2 target) {
        if (pl == null || pl.l() == null || pl.l().f() == null || target == null) {
            return;
        }
        float origX = target.x;
        float origY = target.y;
        float halfH = pl.g().height * 0.5f;
        this.rayBestFloat = -9999.0f;
        this.rayMaxY = origY + 0.35f;
        this.x[0].set(origX, origY + 0.90f);
        this.x[1].set(origX, origY - 0.55f);
        pl.l().f().rayCast(this.cbSnapGround, this.x[0], this.x[1]);
        if (this.rayBestFloat > -9000.0f) {
            float liftedY = this.rayBestFloat + halfH;
            if (liftedY > target.y) {
                target.set(target.x, liftedY);
            }
        }
    }

    private boolean isTargetNearGroundSurface(final abh pl, final aar mapComp, final Vector2 pos) {
        float halfH = (pl.g() != null && pl.g().height > 0.1f) ? (pl.g().height * 0.5f) : 0.675f;
        float footY = pos.y - halfH;
        float floorTop = TerrainFloorGuard.getBottomFloorTopM(mapComp, pos.x);
        if (floorTop > 0.0f && footY <= floorTop + 0.30f) {
            return true;
        }
        if (pl.l() == null || pl.l().f() == null) {
            return false;
        }
        this.rayBestFloat = -9999.0f;
        this.rayMaxY = footY + 0.30f;
        this.x[0].set(pos.x, footY + 0.40f);
        this.x[1].set(pos.x, footY - 0.30f);
        pl.l().f().rayCast(this.cbSnapGround, this.x[0], this.x[1]);
        return this.rayBestFloat > -9000.0f && Math.abs(footY - this.rayBestFloat) <= 0.30f;
    }

    private void j(float dt) {
        abh pl = (abh) this.b;
        if (!this.m.epsilonEquals(Vector2.Zero)) {
            this.b(6);
            return;
        }
        if (this.p.epsilonEquals(-1.0f, -1.0f)) {
            return;
        }
        float stopTolX = Math.max(0.06f, this.r * dt * 1.5f);
        if (Math.abs(this.p.x - pl.e().x) > stopTolX) {
            pl.i = this.p.x < pl.e().x;
        }
        Vector2 cur = pl.e();
        if (pl.equals(abh.aa())) {
            final Vector2 target = this.tmpTarget.set(this.p);
            snapTargetToGroundSurface(pl, target);
            boolean wallRay = this.l(0.14f);
            if (wallRay) {
                this.x[0].set(pl.e().x + pl.g().width * (pl.i ? -1.0f : 1.0f), pl.e().y + pl.g().height * 3.0f);
                this.x[1].set(pl.e().x + pl.g().width * (pl.i ? -1.0f : 1.0f), pl.e().y - pl.g().height / 2.0f);
                this.rayMaxY = this.p.y + 0.35f;
                pl.l().f().rayCast(this.cbWalkStepLift, this.x[0], this.x[1]);
            }
            int wantDir = (target.x < cur.x) ? -1 : 1;
            boolean wallAhead = wallRay || (this.blockedWallDir == wantDir);
            if (Math.abs(target.x - cur.x) > stopTolX && wallAhead) {
                if (canLocalPlayerFly(pl)) {
                    pl.c(true);
                    this.autoFlyGraceUntilMs = System.currentTimeMillis() + 350L;
                    pl.k().setLinearVelocity(0.0f, Math.max(this.s * 0.85f, 5.5f));
                } else if (this.n()) {
                    this.t();
                }
                return;
            }
            this.a(dt, cur, target);
        } else {
            Vector2 next = this.tmpNext.set(cur);
            float lerpAlpha = 1.0f - (float) Math.pow(0.65, Math.min(0.05f, Math.max(0.002f, dt)) * 60.0f);
            next.lerp(this.p, lerpAlpha);
            if (next.x != cur.x) {
                pl.i = next.x < cur.x;
            }
            float ny = Math.abs(this.p.y - cur.y) > 0.08f ? next.y : cur.y;
            pl.a(next.x, ny, 0.0f);
            if (cur.epsilonEquals(this.p, Math.max(0.03f, this.r * dt / xk.f))) {
                pl.k().setLinearVelocity(Vector2.Zero);
                pl.a(this.p.x, this.p.y, 0.0f);
                this.b(9);
            }
        }
    }

    private void a(float dt, Vector2 cur, Vector2 target) {
        abh pl = (abh) this.b;
        this.q.set(target).sub(cur);
        if (this.q.epsilonEquals(Vector2.Zero)) {
            return;
        }
        float dx = target.x - cur.x;
        float dy = target.y - cur.y;
        float stopTolX = Math.max(0.06f, this.r * dt * 1.5f);
        float stopTolY = this.n() ? 0.65f : (pl.x ? 0.16f : 0.12f);
        if (Math.abs(dx) <= stopTolX && Math.abs(dy) <= stopTolY) {
            pl.k().setLinearVelocity(0.0f, this.n() ? pl.k().getLinearVelocity().y : 0.0f);
            this.b(8);
            return;
        }
        if (cur.epsilonEquals(target, this.r * dt)) {
            pl.k().setLinearVelocity(this.q.x / 100.0f, pl.k().getLinearVelocity().y);
            this.b(8);
            return;
        }
        if (Math.abs(dx) > stopTolX) {
            float vy = this.q.y;
            if ((double) dy < 0.1 || !canLocalPlayerFly(pl)) {
                vy = pl.k().getLinearVelocity().y;
            }
            pl.k().setLinearVelocity(dx > 0.0f ? this.r : -this.r, vy);
        } else {
            pl.k().setLinearVelocity(0.0f, pl.k().getLinearVelocity().y);
            if (Math.abs(dy) <= stopTolY) {
                this.b(8);
                return;
            }
        }
        if (dy > 0.1f) {
            if (canLocalPlayerFly(pl)) {
                pl.c(true);
                this.autoFlyGraceUntilMs = System.currentTimeMillis() + 350L;
            } else if (this.n() && dy >= 0.4f) {
                this.t();
            }
        } else if (cur.y > target.y && Math.abs(dy) >= pl.g().height / 2.0f) {
            this.m();
        }
    }

    private void s() {
        if (!this.i) {
            return;
        }
        abh pl = (abh) this.b;
        if (pl == null || !pl.equals(abh.aa())) {
            return;
        }
        if (this.k.epsilonEquals(pl.e())) {
            return;
        }
        if (!this.u()) {
            return;
        }
        this.j = System.currentTimeMillis();
        this.k.set(pl.e());
        adz.a().a(pl.e().x * xk.f, pl.e().y * xk.f, pl.x, pl.p());
    }

    private void k(float dt) {
        abh pl = (abh) this.b;
        if (pl.p()) {
            return;
        }
        Vector2 vel = pl.k().getLinearVelocity();
        if (vel.x == 0.0f) {
            this.w = 0.0f;
            return;
        }
        this.w += dt;
        if (this.w < this.v) {
            return;
        }
        if (this.l(12.0f / xk.f)) {
            pl.k().setLinearVelocity(0.0f, vel.y);
        }
    }

    public static boolean isChannelingTtnl(abh pl) {
        if (pl == null || pl.q()) return false;
        return (pl.v != null && pl.v.al) || pl.h() == xp.cl || pl.h() == xp.cm;
    }

    public static void dismissLocalTtnl(abh pl) {
        if (pl == null || !pl.equals(abh.aa()) || !isChannelingTtnl(pl)) return;
        if (pl.v != null) {
            pl.v.al = false;
        }
        if (pl.h() == xp.cl || pl.h() == xp.cm) {
            pl.a(pl.x ? xp.de : xp.db);
        }
    }

    private static boolean isMoveBlocked(abh pl) {
        if (pl == null || isCharacterBoss(pl)) {
            return false;
        }
        return V2SkillEngine.isPlayerStunned(pl) || V2SkillEngine.isChargingBigSkillPose(pl);
    }

    private void t() {
        abh pl = (abh) this.b;
        if (pl.h() == xp.dd || isMoveBlocked(pl) || !this.n()) {
            return;
        }
        adz.a().g();
    }

    public void l() {
        abh pl = (abh) this.b;
        if (isMoveBlocked(pl) || (pl.equals(abh.aa()) && !this.n())) {
            return;
        }
        if (this.v()) {
            pl.b(true);
        }
        pl.k().setLinearVelocity(pl.k().getLinearVelocity().x, this.t);
    }

    public void m() {
        abh pl = (abh) this.b;
        if (isMoveBlocked(pl) || !this.n() || !this.w()) {
            return;
        }
        this.l = true;
        this.dropThroughStartY = pl.e().y;
        this.dropThroughElapsed = 0.0f;
        pl.b(true);
    }

    public boolean hasManualMoveInput() {
        return Math.abs(this.m.x) > 0.08f || Math.abs(this.m.y) > 0.08f;
    }

    public void a(float destX, float destY, boolean allowAfterImage) {
        abh pl = (abh) this.b;
        if (destX != -1.0f && destY != -1.0f && isMoveBlocked(pl)) {
            return;
        }
        if (!MoveThenPickItem.isInternalNav() && destX != -1.0f && destY != -1.0f) {
            if (MoveThenPickItem.isTargetNear(destX, destY)) {
                return;
            }
            MoveThenPickItem.cancelIfActive();
        }
        if (pl.equals(abh.aa()) && destX != -1.0f && destY != -1.0f) {
            if (V2SkillEngine.isHoldingTroi(pl)) {
                V2SkillEngine.dismissLocalTroi(pl);
            }
            dismissLocalTtnl(pl);
        }
        if (allowAfterImage && destX != -1.0f && destY != -1.0f && pl.equals(abh.aa()) && (pl.b instanceof ajx)) {
            this.tmpTarget.set(destX, destY);
            TerrainFloorGuard.clampTeleportTarget(pl, ((ajx) pl.b).h(), this.tmpTarget);
            destX = this.tmpTarget.x;
            destY = this.tmpTarget.y;
        }
        // Never trigger sonic afterimage (aab) on Character Boss or Disciple movement updates!
        if (!isServerGlidedActor(pl) && allowAfterImage && destX != -1.0f && destY != -1.0f && Math.abs(destX - pl.e().x) >= 220.0f / xk.f) {
            aab afterImg = new aab((ajx) pl.b);
            afterImg.a(pl.e().x, pl.e().y, 0.0f);
            ((ajx) pl.b).a((xv) afterImg);
            pl.a(destX, destY, 0.0f);
        }
        if (!this.p.epsilonEquals(destX, destY)) {
            this.o = System.currentTimeMillis();
        }
        this.p.set(destX, destY);
    }

    public void a(Vector2 dest, boolean allowAfterImage) {
        abh pl = (abh) this.b;
        if (dest != null && dest.x != -1.0f && dest.y != -1.0f && isMoveBlocked(pl)) {
            return;
        }
        if (!MoveThenPickItem.isInternalNav() && dest != null && dest.x != -1.0f && dest.y != -1.0f) {
            if (MoveThenPickItem.isTargetNear(dest.x, dest.y)) {
                return;
            }
            MoveThenPickItem.cancelIfActive();
        }
        if (pl.equals(abh.aa()) && dest != null && dest.x != -1.0f && dest.y != -1.0f) {
            if (V2SkillEngine.isHoldingTroi(pl)) {
                V2SkillEngine.dismissLocalTroi(pl);
            }
            dismissLocalTtnl(pl);
        }
        float dx = dest.x;
        float dy = dest.y;
        if (allowAfterImage && dx != -1.0f && dy != -1.0f && pl.equals(abh.aa()) && (pl.b instanceof ajx)) {
            this.tmpTarget.set(dx, dy);
            TerrainFloorGuard.clampTeleportTarget(pl, ((ajx) pl.b).h(), this.tmpTarget);
            dx = this.tmpTarget.x;
            dy = this.tmpTarget.y;
        }
        if (!isServerGlidedActor(pl) && allowAfterImage && dx != -1.0f && dy != -1.0f && pl.e().dst(dx, dy) >= 2.2f) {
            aab afterImg = new aab((ajx) pl.b);
            afterImg.a(pl.e().x, pl.e().y, 0.0f);
            ((ajx) pl.b).a((xv) afterImg);
            pl.a(dx, dy, 0.0f);
        }
        if (!this.p.epsilonEquals(dx, dy)) {
            this.o = System.currentTimeMillis();
        }
        this.p.set(dx, dy);
    }

    public void resetAutoStuckState() {
        this.autoProgressMs = 0L;
        this.autoProgressPos.set(-999.0f, -999.0f);
        this.autoTeleportedForTarget = false;
        this.autoTeleportedAtMs = 0L;
        this.autoStuckTargetId = Integer.MIN_VALUE;
        this.autoStuckTargetKind = null;
    }

    protected void b(int reason) {
        this.p.set(-1.0f, -1.0f);
        if (reason != 5 && reason != 8) {
            this.autoProgressMs = 0L;
            this.autoProgressPos.set(-999.0f, -999.0f);
        }
    }

    private boolean u() {
        abh pl = (abh) this.b;
        if (!this.i) {
            return false;
        }
        if (pl.an || pl.ao || (!isCharacterBoss(pl) && V2SkillEngine.isPlayerStunned(pl))) {
            return false;
        }
        if (pl.q.i) {
            return false;
        }
        if (pl.r.i) {
            return false;
        }
        if (V2SkillEngine.isHoldingTroi(pl) && !pl.q() && !V2SkillEngine.isPlayerStunned(pl)) {
            return !pl.v.c();
        }
        switch (pl.h()) {
            case z:
            case aa:
            case ab:
            case ac:
            case am:
            case an:
            case ao:
            case as:
            case az:
            case ay:
            case ax:
            case be:
            case bf:
            case bw:
            case cg:
            case ci:
            case cj:
            case ck:
            case cq:
            case co:
            case cr:
            case ct:
            case cs:
            case cu:
            case cd:
            case ce:
            case cv:
            case cw:
            case ar:
            case ap:
            case aq:
            case bj:
            case bk:
            case bn:
            case bo:
            case bl:
            case bm:
            case bp:
            case bq:
            case ah:
            case ai:
            case aj:
            case ak:
            case df:
            case br:
            case bs:
            case bt:
            case bu:
            case bz:
            case ca:
            case cb:
            case cc:
            case ba:
            case bb:
            case bc:
            case bd:
            case dg:
            case dh:
            case di:
            case dj:
            case r:
            case u:
            case s:
            case v:
            case t:
            case w:
            case dk:
            case dl:
            case h:
            case cn:
            case cp:
            case ch:
            case cf:
            case al:
            case ad:
            case ae: {
                if (isCharacterBoss(pl) || V2SkillEngine.isHoldingTroi(pl)) {
                    break;
                }
                return false;
            }
            case aw:
            case bv: {
                if (V2SkillEngine.isHoldingTroi(pl)) {
                    break;
                }
                return false;
            }
            default: {
                break;
            }
        }
        return !pl.v.c();
    }

    private boolean v() {
        abh pl = (abh) this.b;
        Rectangle bounds = pl.g();
        Vector2 pos = pl.e();
        this.rayHit = false;
        this.x[0].set(pos.x - bounds.width / 2.0f, pos.y);
        this.x[1].set(pos.x - bounds.width / 2.0f, pos.y + bounds.height * 2.0f);
        pl.l().f().rayCast(this.cbOneWay, this.x[0], this.x[1]);
        if (!this.rayHit) {
            this.x[0].set(pos.x + bounds.width / 2.0f, pos.y);
            this.x[1].set(pos.x + bounds.width / 2.0f, pos.y + bounds.height * 2.0f);
            pl.l().f().rayCast(this.cbOneWay, this.x[0], this.x[1]);
        }
        return this.rayHit;
    }

    private boolean l(float step) {
        abh pl = (abh) this.b;
        Rectangle bounds = pl.g();
        Vector2 pos = pl.e();
        this.rayHit = false;
        this.rayDir = pl.i ? -1.0f : 1.0f;
        float halfW = bounds.width * 0.5f;
        float halfH = bounds.height * 0.5f;
        this.probeYsTmp[0] = pos.y - halfH + 0.08f;
        this.probeYsTmp[1] = pos.y;
        this.probeYsTmp[2] = pos.y + halfH - 0.05f;
        for (int idx = 0; idx < 3 && !this.rayHit; idx++) {
            this.x[0].set(pos.x, this.probeYsTmp[idx]);
            this.x[1].set(pos.x + (halfW + step) * this.rayDir, this.probeYsTmp[idx]);
            pl.l().f().rayCast(this.cbWallCheck, this.x[0], this.x[1]);
        }
        return this.rayHit;
    }

    public boolean n() {
        abh pl = (abh) this.b;
        float drop = pl.g().height / 2.0f * 0.05f;
        Vector2 bodyPos = pl.k().getPosition();
        this.rayHit = false;
        this.x[0].set(bodyPos.x - pl.g().width / 2.0f, bodyPos.y - pl.g().height / 2.0f);
        this.x[1].set(bodyPos.x - pl.g().width / 2.0f, bodyPos.y - pl.g().height / 2.0f - drop);
        pl.l().f().rayCast(this.cbAnyGround, this.x[0], this.x[1]);
        if (!this.rayHit) {
            this.x[0].set(bodyPos.x + pl.g().width / 2.0f, bodyPos.y - pl.g().height / 2.0f);
            this.x[1].set(bodyPos.x + pl.g().width / 2.0f, bodyPos.y - pl.g().height / 2.0f - drop);
            pl.l().f().rayCast(this.cbAnyGround, this.x[0], this.x[1]);
        }
        return this.rayHit;
    }

    private boolean w() {
        abh pl = (abh) this.b;
        float drop = pl.g().height / 2.0f * 0.05f;
        Vector2 bodyPos = pl.k().getPosition();
        this.rayHit = false;
        this.x[0].set(bodyPos.x - pl.g().width / 2.0f, bodyPos.y - pl.g().height / 2.0f);
        this.x[1].set(bodyPos.x - pl.g().width / 2.0f, bodyPos.y - pl.g().height / 2.0f - drop);
        pl.l().f().rayCast(this.cbOneWay, this.x[0], this.x[1]);
        if (!this.rayHit) {
            this.x[0].set(bodyPos.x + pl.g().width / 2.0f, bodyPos.y - pl.g().height / 2.0f);
            this.x[1].set(bodyPos.x + pl.g().width / 2.0f, bodyPos.y - pl.g().height / 2.0f - drop);
            pl.l().f().rayCast(this.cbOneWay, this.x[0], this.x[1]);
        }
        return this.rayHit;
    }

    private void m(float dt) {
        if (this.y && this.aa < this.z) {
            this.aa += dt;
        }
        if (this.y && this.aa >= this.z) {
            this.y = false;
            if (!((abh) this.b).x) {
                ((abh) this.b).k().setGravityScale(1.0f);
            }
        }
    }

    public void a(float duration, float speedX) {
        abh pl = (abh) this.b;
        this.y = true;
        this.z = duration;
        this.aa = 0.0f;
        if (pl.equals(abh.aa())) {
            pl.k().setLinearVelocity(speedX, 0.0f);
            pl.k().setGravityScale(0.0f);
        }
        aab afterImg = new aab((ajx) pl.b);
        afterImg.a(pl.e().x, pl.e().y, 0.0f);
        ((ajx) pl.b).a((xv) afterImg);
        aem.a().a(xm.bn);
    }
}
