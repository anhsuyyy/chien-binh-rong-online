import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.Vector2;

/**
 * Patched ItemMapMovement (aam in tlr103):
 *  - Disables gravity and pulls dropped item smoothly into player without 60Hz overshoot jitter.
 *  - Zero-GC per frame via reusable Vector2 and Runnable.
 */
public class aam extends xv<aaj> {
    private static final float MAX_PULL_SPEED = 16.0f;
    private static final float REMOVE_DIST_METERS = 0.35f;
    private static final float MAX_PULL_SEC = 0.45f;

    private float i = MAX_PULL_SPEED;
    private abh j;
    private boolean removeQueued = false;
    private float pullElapsedSec = 0.0f;
    private final Vector2 tmpDir = new Vector2();
    private final Runnable removeTask = new Runnable() {
        @Override
        public void run() {
            aaj owner = (aaj) aam.this.b;
            if (owner != null && owner.b instanceof ajx && !owner.j()) {
                ((ajx) owner.b).a((xv) owner, true);
            }
        }
    };

    public aam(aaj item) {
        super(item);
    }

    public void a(abh picker) {
        this.j = picker;
        this.removeQueued = false;
        this.pullElapsedSec = 0.0f;
        aaj owner = (aaj) this.b;
        if (owner != null) {
            owner.b(true);
            if (owner.k() != null) {
                owner.k().setGravityScale(0.0f);
                owner.k().setLinearVelocity(0.0f, 0.0f);
            }
        }
    }

    @Override
    protected void b(float dt) {
        if (this.j == null || this.removeQueued) {
            return;
        }
        aaj owner = (aaj) this.b;
        if (owner == null) {
            return;
        }
        if (!this.j.f() || owner.k() == null) {
            this.removeQueued = true;
            Gdx.app.postRunnable(this.removeTask);
            return;
        }
        float dx = this.j.e().x - owner.e().x;
        float dy = this.j.e().y - owner.e().y;
        float dist = (float) Math.hypot(dx, dy);
        float clampedDt = Math.min(Math.max(dt, 0.0f), 0.05f);
        this.pullElapsedSec += clampedDt;
        if (dist <= REMOVE_DIST_METERS || this.pullElapsedSec >= MAX_PULL_SEC) {
            owner.k().setLinearVelocity(0.0f, 0.0f);
            this.removeQueued = true;
            Gdx.app.postRunnable(this.removeTask);
            return;
        }
        float stepDt = Math.max(clampedDt, 0.01667f);
        float speed = Math.min(this.i, dist / stepDt);
        this.tmpDir.set((dx / dist) * speed, (dy / dist) * speed);
        owner.k().setGravityScale(0.0f);
        owner.k().setLinearVelocity(this.tmpDir);
    }
}
