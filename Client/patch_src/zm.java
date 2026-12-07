import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Pool;

/**
 * TransformMonkeyEffect: Keeps the 2.0s Biến khỉ (#7) charge-up ("tụ lực")
 * visibly active with golden spiked burst frames 19..22 + ground shockwave dust 23..30
 * until the character completes transformation into Ozaru!
 */
public class zm extends yn {
    public static final Pool<zm> r = new Pool<zm>() {
        @Override
        protected zm newObject() {
            return new zm();
        }
    };

    private static final int[] DUST_FRAMES  = {23, 24, 25, 26, 27, 28, 29, 30};
    private static final int[] BURST_FRAMES = {19, 20, 21, 22};

    private long startMs;
    private int dustIdx;
    private long dustTick;
    private int burstIdx;
    private long burstTick;
    private final Vector2 tmpBodyCenter = new Vector2();

    public zm() {
        super();
    }

    @Override
    public yn b(xy target) {
        super.b(target);
        long now = System.currentTimeMillis();
        this.startMs = now;
        this.dustIdx = 0;
        this.burstIdx = 0;
        this.dustTick = now;
        this.burstTick = now;
        return this;
    }

    private void clearMonkeyChargePoseIfNeeded() {
        if (this.q instanceof abh) {
            abh pl = (abh) this.q;
            if (!pl.q() && (pl.h() == xp.dk || pl.h() == xp.dl || pl.h() == xp.cv || pl.h() == xp.cw)) {
                pl.a(pl.x ? xp.de : xp.db);
            }
        }
    }

    @Override
    protected void b(float dt) {
        if (this.startMs <= 0L) {
            this.startMs = System.currentTimeMillis();
        }
        if (this.q == null || avc.b(this.startMs, 1920)) {
            if (this.q instanceof abh && (((abh) this.q).aa || ((abh) this.q).w == 1)) {
                clearMonkeyChargePoseIfNeeded();
            }
            this.aa();
            return;
        }
        if (this.q instanceof abh) {
            abh pl = (abh) this.q;
            if (pl.aa || pl.w == 1 || pl.q()) {
                if (!pl.q()) {
                    clearMonkeyChargePoseIfNeeded();
                }
                this.aa();
                return;
            }
            // Maintain Biến khỉ charge pose throughout the channel BEFORE monkey form activates
            if (pl.h() != xp.dk && pl.h() != xp.dl) {
                pl.a(pl.x ? xp.dl : xp.dk);
            }
        }
        if (avc.b(this.burstTick, 45)) {
            this.burstTick = System.currentTimeMillis();
            this.burstIdx = (this.burstIdx + 1) % BURST_FRAMES.length;
        }
        if (avc.b(this.dustTick, 55)) {
            this.dustTick = System.currentTimeMillis();
            this.dustIdx = (this.dustIdx + 1) % DUST_FRAMES.length;
        }
    }

    @Override
    protected void c(acw g) {
        if (this.q == null) return;
        if (this.q.k == xq.a && ((abh) this.q).s) {
            return;
        }
        if (this.q instanceof abh) {
            abh pl = (abh) this.q;
            if (pl.aa || pl.w == 1) return;
            V2SkillEngine.getBodyCenterWorld(pl, this.tmpBodyCenter);
            float dynScale = 1.24f * V2SkillEngine.bodyScaleRatio(pl) * V2SkillEngine.silhouetteBulkFactor(pl);
            V2SkillEngine.drawIconScaled(
                g, BURST_FRAMES[this.burstIdx % BURST_FRAMES.length],
                this.tmpBodyCenter.x, this.tmpBodyCenter.y,
                dynScale, 0.0f, pl.i, acv.e
            );
        }
    }

    /** Z2: Ground dust ring when transforming into Giant Ape (rendered under feet/shadow). */
    public void renderGroundDust(acw g) {
        if (this.q == null) return;
        if (this.q.k == xq.a && ((abh) this.q).s) {
            return;
        }
        if (this.q instanceof abh) {
            abh pl = (abh) this.q;
            if (pl.aa || pl.w == 1) return;
        }
        acx dust = acx.a(DUST_FRAMES[this.dustIdx % DUST_FRAMES.length]);
        if (dust != null) {
            dust.a(this.q.i);
            g.a(
                dust,
                this.q.e().x,
                this.q.e().y - this.q.g().height * 0.5f,
                0.0f, acv.h
            );
            dust.e();
        }
    }

    @Override
    public void ab() {
        this.startMs = 0L;
        r.free(this);
    }
}
