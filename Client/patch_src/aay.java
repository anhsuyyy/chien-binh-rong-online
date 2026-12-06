import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.physics.box2d.Fixture;
import com.badlogic.gdx.physics.box2d.RayCastCallback;
import com.badlogic.gdx.utils.Array;

/**
 * Patched MobMovementPlatform (aay):
 * Self-contained per-mob NRO patrol vs stand-and-fight AI:
 *  - Immediately zeroes Box2D horizontal velocity during HURT (cz/da), ATTACK (b/c), or DIE (cx/cy)
 *    so Tinh Anh, Thủ Lĩnh, and Quái thường never slide while fighting or taking hits.
 *  - Tinh Anh (variantId=1) & Thủ Lĩnh (variantId=2): stop patrolling immediately when any
 *    living player enters attack range (<= 245px), stand still facing the player to attack,
 *    and resume patrolling as soon as no living player is in range.
 *  - Quái thường (variantId=0): patrol passively until provoked (HP drops or hurt/attack state);
 *    while provoked and attacker is in range (<= 215px), stand still facing the player to fight,
 *    and resume patrolling when the player leaves range or aggro expires.
 */
public class aay extends aax {
    private boolean p;
    private long lastObservedHp = -1L;
    private xy provokedBy = null;
    private long provokedUntilMs = 0L;

    public aay(aat mob) {
        super(mob);
        this.p = avc.b(1, 2);
        if (avc.b(1, 3)) {
            this.d((float) avc.a(0, 7));
        }
    }

    private static void haltHorizontalMovement(aat mob) {
        if (mob != null && mob.k() != null) {
            if (mob.aa() != null && mob.aa().c == 2) {
                mob.k().setLinearVelocity(0.0f, 0.0f);
            } else {
                mob.k().setLinearVelocity(0.0f, mob.k().getLinearVelocity().y);
            }
        }
    }

    private abh findNearestLivingPlayer(aat mob, float maxDistUnits) {
        Vector2 mobPos = mob.e();
        float bestDist = maxDistUnits;
        abh best = null;
        ajx screen = mob.l();
        if (screen != null && screen.n() != null) {
            Array<abh> players = screen.n();
            for (int idx = 0; idx < players.size; idx++) {
                abh pl = players.get(idx);
                if (pl == null || pl.q()) continue;
                Vector2 plPos = pl.e();
                float d = (float) Math.hypot(plPos.x - mobPos.x, plPos.y - mobPos.y);
                if (d <= bestDist) {
                    bestDist = d;
                    best = pl;
                }
            }
        } else {
            abh me = abh.aa();
            if (me != null && !me.q()) {
                Vector2 plPos = me.e();
                float d = (float) Math.hypot(plPos.x - mobPos.x, plPos.y - mobPos.y);
                if (d <= bestDist) best = me;
            }
        }
        return best;
    }

    private void updateProvocationState(aat mob, xp st) {
        if (mob.q() || mob.t <= 0L) {
            this.lastObservedHp = 0L;
            this.provokedBy = null;
            this.provokedUntilMs = 0L;
            return;
        }
        if (this.lastObservedHp <= 0L || mob.t > this.lastObservedHp) {
            // Fresh spawn or full heal/respawn
            this.lastObservedHp = mob.t;
            if (mob.t >= mob.u) {
                this.provokedBy = null;
                this.provokedUntilMs = 0L;
            }
        }
        boolean tookHitOrFighting = (mob.t < this.lastObservedHp)
            || st == xp.cz || st == xp.da
            || st == xp.b || st == xp.c;
        if (tookHitOrFighting) {
            this.lastObservedHp = mob.t;
            float scale = (xk.f > 0.0f) ? xk.f : 100.0f;
            abh attacker = findNearestLivingPlayer(mob, 900.0f / scale);
            if (attacker != null) {
                this.provokedBy = attacker;
                this.provokedUntilMs = System.currentTimeMillis() + 20_000L;
            }
        }
    }

    private xy findEngagedTarget(aat mob) {
        if (mob == null || mob.q() || mob.aa() == null) return null;
        int tplId = mob.aa().a;
        if (tplId == 20 || tplId == 95) return null; // Dummy / Cọc gỗ

        int varId = (mob.w != null) ? mob.w.a : 0;
        if (varId == 9 || varId == 10) return null; // Socola / Mafuba

        float scale = (xk.f > 0.0f) ? xk.f : 100.0f;
        boolean aggressive = (varId >= 1 && varId <= 8);

        if (aggressive) {
            return findNearestLivingPlayer(mob, 245.0f / scale);
        }

        // Normal mob (variantId == 0): passive until provoked, stands & fights while attacker <= 215px
        if (this.provokedBy != null && System.currentTimeMillis() < this.provokedUntilMs && !this.provokedBy.q()) {
            Vector2 mobPos = mob.e();
            Vector2 plPos = this.provokedBy.e();
            float d = (float) Math.hypot(plPos.x - mobPos.x, plPos.y - mobPos.y);
            if (d <= 215.0f / scale) {
                return this.provokedBy;
            }
        }
        return null;
    }

    @Override
    protected void e(float delta) {
        aat mob = (aat) this.b;
        if (mob == null || mob.k() == null || mob.aa() == null) return;

        if (BossEngine.isBoss(mob)) {
            BossEngine.updateBossMovement(mob, delta);
            return;
        }

        xp st = mob.h();
        updateProvocationState(mob, st);

        if (mob.q()
                || st == xp.m
                || st == xp.b || st == xp.c
                || st == xp.cz || st == xp.da
                || st == xp.cx || st == xp.cy) {
            haltHorizontalMovement(mob);
            if (this.provokedBy != null && !mob.q()) {
                mob.a(this.provokedBy);
            }
            return;
        }

        // Stand still & face engaged player when within combat range; resume patrol when out of range
        xy target = findEngagedTarget(mob);
        if (target != null) {
            haltHorizontalMovement(mob);
            this.j.set(-1.0f, -1.0f);
            this.m = this.l;
            mob.a(target);
            if (st == xp.dc) {
                mob.a(xp.db);
            }
            return;
        }

        if (mob.aa().c == 2) {
            if (st != xp.db && st != xp.dc) {
                haltHorizontalMovement(mob);
                return;
            }
            this.m += delta;
            if (this.m < this.l) return;

            if (this.j.x == -1.0f || this.j.y == -1.0f) {
                float range = (float) mob.aa().d / xk.f;
                if (this.p) {
                    this.j.set(mob.q.x - range, mob.q.y);
                } else {
                    this.j.set(mob.q.x + range, mob.q.y);
                }
                this.p = !this.p;
            }

            this.k.set(this.j).sub(mob.e());
            mob.k().setLinearVelocity(this.k.nor().scl(this.l()));

            if (this.j.epsilonEquals(mob.e(), 0.3f)) {
                if (avc.b(30, 100)) {
                    this.d((float) avc.a(1, 5));
                }
                this.j.set(-1.0f, -1.0f);
            } else if ((this.p && mob.e().x > this.j.x) || (!this.p && mob.e().x < this.j.x)) {
                if (avc.b(30, 100)) {
                    this.d((float) avc.a(1, 5));
                }
                this.j.set(-1.0f, -1.0f);
            }
            return;
        }

        if (st != xp.db && st != xp.dc) {
            haltHorizontalMovement(mob);
            return;
        }

        this.m += delta;
        if (this.m < this.l) return;

        if (this.j.x == -1.0f || this.j.y == -1.0f) {
            float range = (float) mob.aa().d / xk.f;
            if (this.p) {
                this.j.set(mob.q.x - range, mob.q.y);
            } else {
                this.j.set(mob.q.x + range, mob.q.y);
            }
            this.p = !this.p;
        }

        this.k.set(this.j).sub(mob.e());
        float vx = this.k.nor().scl(this.l()).x;
        mob.k().setLinearVelocity(vx, mob.k().getLinearVelocity().y);

        if (this.j.epsilonEquals(mob.e(), 0.5f)
                || (mob.aa().c != 2 && !this.m())
                || this.n()) {
            if (avc.b(30, 100)) {
                this.d((float) avc.a(1, 5));
            }
            this.j.set(-1.0f, -1.0f);
        }
    }

    private boolean n() {
        aat mob = (aat) this.b;
        Vector2 vel = mob.k().getLinearVelocity();
        float step = 12.0f / xk.f;
        Rectangle bounds = mob.g();
        Vector2 pos = mob.e();
        final boolean[] hitWall = new boolean[]{false};
        float dir = vel.x < 0.0f ? -1.0f : 1.0f;

        this.o[0].set(pos.x + (bounds.width / 2.0f) * dir, pos.y + bounds.height / 2.0f);
        this.o[1].set(pos.x + (bounds.width / 2.0f + step) * dir, pos.y - bounds.height / 2.0f);
        mob.l().f().rayCast(new RayCastCallback() {
            @Override
            public float reportRayFixture(Fixture fixture, Vector2 point, Vector2 normal, float fraction) {
                if (fixture.getUserData() != null && fixture.getUserData() instanceof xr) {
                    hitWall[0] = true;
                    return 0.0f;
                }
                return -1.0f;
            }
        }, this.o[0], this.o[1]);

        if (!hitWall[0]) {
            this.o[0].set(pos.x + (bounds.width / 2.0f) * dir, pos.y - bounds.height / 2.0f);
            this.o[1].set(pos.x + (bounds.width / 2.0f + step) * dir, pos.y + bounds.height / 2.0f);
            mob.l().f().rayCast(new RayCastCallback() {
                @Override
                public float reportRayFixture(Fixture fixture, Vector2 point, Vector2 normal, float fraction) {
                    if (fixture.getUserData() != null && fixture.getUserData() instanceof xr) {
                        hitWall[0] = true;
                        return 0.0f;
                    }
                    return -1.0f;
                }
            }, this.o[0], this.o[1]);
        }
        return hitWall[0];
    }

    public boolean m() {
        aat mob = (aat) this.b;
        float drop = 15.0f / xk.f;
        Vector2 bodyPos = mob.k().getPosition();
        float dir = this.p ? 1.0f : -1.0f;
        this.o[0].set(bodyPos.x, bodyPos.y);
        this.o[1].set(
            bodyPos.x + (mob.g().width / 2.0f + drop) * dir,
            bodyPos.y - mob.g().height / 2.0f - drop
        );
        final boolean[] hasGround = new boolean[]{false};
        mob.l().f().rayCast(new RayCastCallback() {
            @Override
            public float reportRayFixture(Fixture fixture, Vector2 point, Vector2 normal, float fraction) {
                if (fixture.getUserData() != null && fixture.getUserData() instanceof xr) {
                    hasGround[0] = true;
                    return 0.0f;
                }
                return -1.0f;
            }
        }, this.o[0], this.o[1]);
        return hasGround[0];
    }
}
