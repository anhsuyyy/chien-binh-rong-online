import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.physics.box2d.Body;
import com.badlogic.gdx.physics.box2d.BodyDef;

/**
 * Patched ItemMap (aaj): preserves drop lifecycle and exposes 3-tier glow quality
 * encoded in the units digit of expireMs (0=White, 1=Gold, 2=Red).
 */
public class aaj extends xy {
    private agn r;
    private Vector2 s;
    public boolean q;
    private long t;
    private int u;

    public aaj(int id, int itemTemplateId, Vector2 pos, int expireMs) {
        super(id, xq.k, new xx(new Object[] { Integer.valueOf(itemTemplateId), pos }));
        this.u = expireMs;
        this.t = System.currentTimeMillis();
    }

    @Override
    protected void b(float dt) {
        Body body = this.k();
        if (body != null) {
            body.setLinearVelocity(0.0f, body.getLinearVelocity().y);
        }
        if (avc.b(this.t, this.u)) {
            Gdx.app.postRunnable(new Runnable() {
                @Override
                public void run() {
                    if (aaj.this.b != null) {
                        aaj.this.b.a((xv) aaj.this, true);
                    }
                }
            });
        }
        super.b(dt);
    }

    @Override
    protected void a(xx params) {
        this.r = agn.a(((Integer) params.a(0, Integer.class)).intValue());
        this.a(new xv[] { new aam(this) });
        this.a(new xv[] { new aak(this) });
        this.a(new xv[] { new aal(this).a(0.5f, 0.5f) });
        yj holder = new yj(
            this,
            Vector2.Zero,
            yj.b.class.getEnumConstants()[0],
            yj.a.class.getEnumConstants()[0],
            30.0f
        );
        this.m = (yi) new yi(this).a(false);
        holder.a((xv) this.m, 10.0f);
        this.a(new xv[] { holder });
        this.s = (Vector2) params.a(1, Vector2.class);
    }

    @Override
    protected void a(aus bodyFactory) {
        this.l = bodyFactory.a(
            this.j, 0.0f, 0.0f, (float) this.r.g,
            BodyDef.BodyType.DynamicBody, this, aeg.f, false
        );
        this.l.setSleepingAllowed(false);
        this.a(this.s, 0.0f);
    }

    public agn aa() {
        return this.r;
    }

    public int getDropQualityTier() {
        int rem = this.u % 10;
        return (rem == 1 || rem == 2) ? rem : 0;
    }
}
