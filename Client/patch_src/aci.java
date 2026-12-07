import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.scenes.scene2d.utils.ScissorStack;
import com.badlogic.gdx.utils.Queue;

/**
 * OnScreenNotify (aci):
 *  - Renders system marquee banner at Stage Z12 via UiStageLayerPipeline.MarqueeStageActor
 *    (so Z11 base HUD is behind it, while Z13+ dialogs/windows naturally cover it).
 *  - Zero per-frame Vector3/Rectangle allocations during draw.
 */
public class aci extends xv<ajx> {
    private final BitmapFont i;
    private Queue<String> j;
    private String k;
    private GlyphLayout l;
    private boolean m;
    private float n;
    private boolean o;
    private float p = 15.0f;
    private float q = 5.0f;
    private float r = 2.0f;
    private float s = 0.0f;
    private acy t;
    private boolean u;
    private boolean v;
    private float w = 800.0f;
    private float x = 0.0f;
    private float y = 60.0f;
    private float z = 60.0f;
    private float aa = ye.i / 2.0f;
    private float ab = (float) (ye.j * 21 / 100);

    private final Vector3 tmpProjPos = new Vector3();
    private final Vector3 tmpProjOrigin = new Vector3();
    private final Vector3 tmpProjSize = new Vector3();
    private final Rectangle tmpScissor = new Rectangle();

    public aci(ajx screen) {
        super(screen);
        this.i = aeh.e;
    }

    @Override
    protected void a(xx args) {
        this.j = new Queue<String>();
        this.l = new GlyphLayout();
        this.t = acy.a("mainimg/bg_notify_above", 12);
    }

    public void a(String text) {
        this.j.addLast(text + "");
    }

    @Override
    protected void b(float dt) {
        if (this.m) {
            if (this.u) {
                if (this.o) {
                    this.n -= this.p;
                    if (this.n <= this.aa - this.w * 2.0f / 5.0f) {
                        this.o = false;
                        this.s = 0.0f;
                    }
                } else if (this.s >= this.r) {
                    this.n -= this.q;
                    if (this.n <= (float) (ye.i / 2) - this.w * 2.0f / 5.0f - this.l.width) {
                        this.k = null;
                        this.m = false;
                    }
                } else {
                    this.s += dt;
                }
            }
        } else if (this.u) {
            if (!this.m && !this.j.isEmpty()) {
                this.k = this.j.removeFirst();
                aeh.a(this.i, 28.0f, Color.WHITE);
                this.l.setText(this.i, this.k);
                this.m = true;
                this.o = true;
                this.n = (float) (ye.i / 2) + this.w / 2.0f;
            } else {
                this.v = false;
            }
        } else if (!this.j.isEmpty()) {
            this.v = true;
        } else {
            this.v = false;
        }

        if (this.v) {
            this.x += this.z;
            if (this.x >= this.w) {
                this.x = this.w;
                this.u = true;
            }
        } else if (this.m) {
            this.v = true;
            this.u = false;
        } else {
            this.x -= this.z;
            if (this.x <= 0.0f) {
                this.x = 0.0f;
                this.u = false;
            }
        }
    }

    public void k() {
        this.j.clear();
    }

    @Override
    protected void d(acw g) {
        if (UiStageLayerPipeline.isMarqueeHostedOnStage()) {
            return;
        }
        renderOnStage(g);
    }

    /**
     * Z12 Stage-hosted marquee draw entry point.
     * Flushes batch strictly around ScissorStack push/pop so Stage.draw() batch state stays clean.
     */
    public void renderOnStage(acw g) {
        if (g == null || this.b == null) {
            return;
        }
        ajx screen = (ajx) this.b;
        if (screen.k() != null && screen.k().bd() != null && screen.k().bd().a != null
                && screen.k().bd().a.isVisible()) {
            return;
        }
        if (!(this.u || this.v) && !this.m) {
            return;
        }
        g.d();
        if ((this.u || this.v) && this.t != null) {
            g.a(this.t.a(), this.aa, this.ab, this.x, this.y, acv.b);
            g.h();
        }
        if (this.m && this.k != null) {
            this.tmpProjPos.set(this.aa, this.ab, 0.0f);
            g.c(this.tmpProjPos);
            this.tmpProjOrigin.set(0.0f, 0.0f, 0.0f);
            g.c(this.tmpProjOrigin);
            float clipW = this.w * 4.0f / 5.0f;
            this.tmpProjSize.set(clipW, 0.0f, 0.0f);
            g.c(this.tmpProjSize);
            float pxClipW = this.tmpProjSize.x - this.tmpProjOrigin.x;
            float pxHalfClip = pxClipW * 0.5f;
            this.tmpProjSize.set(this.y, 0.0f, 0.0f);
            g.c(this.tmpProjSize);
            float pxClipH = this.tmpProjSize.x - this.tmpProjOrigin.x;
            this.tmpScissor.set(
                this.tmpProjPos.x - pxHalfClip,
                this.tmpProjPos.y - pxClipH,
                pxClipW,
                pxClipH
            );
            if (ScissorStack.pushScissors(this.tmpScissor)) {
                try {
                    g.a(this.i, this.k, this.n, this.ab - this.y / 2.0f, acv.d, 28.0f, Color.WHITE);
                } finally {
                    g.h();
                    ScissorStack.popScissors();
                }
            }
        }
        g.d();
    }
}
