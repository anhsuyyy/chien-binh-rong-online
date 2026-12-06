import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.math.Vector3;

/**
 * Overhead ChatBubble deferred to Front Pass (yb.d) alongside yj so chat bubbles
 * also sit cleanly above lifted names and on top of all character/NPC sprites.
 */
public class ya extends xv<xy> {
    private acy i;
    private BitmapFont j;
    private GlyphLayout k;
    private String l;
    private float m;
    private float n;
    private float o = 40.0f;
    private float p = 420.0f;
    private acx q;
    private Vector3 r = new Vector3();
    private boolean s;
    private long t;
    private int u;

    public ya(xy owner) {
        super(owner);
    }

    @Override
    protected boolean f_() {
        if (yj.FRONT_PASS) {
            return true;
        }
        abh me = abh.aa();
        return me != null && this.b == me;
    }

    @Override
    protected void a(xx args) {
        this.k = new GlyphLayout();
        this.j = aeh.e;
        this.i = acy.a("mainimg/71", 20);
        this.q = acx.a("mainimg/70");
    }

    public final void a(String text) {
        if (text == null) return;
        this.u = (int) ((float) text.split(" ").length / 200.0f * 60.0f * 1000.0f);
        if (this.u < 3000) this.u = 3000;
        if (this.u > 15000) this.u = 15000;
        this.l = text;
        aeh.a(this.j, 26.0f, Color.WHITE);
        this.k.setText(this.j, text);
        if (this.k.width > this.p) {
            String[] lines = text.split("\\n");
            StringBuilder sb = new StringBuilder();
            float curW = 0.0f;
            for (String line : lines) {
                GlyphLayout gl = new GlyphLayout(this.j, line);
                if (gl.width > this.p) {
                    for (String word : line.split(" ")) {
                        GlyphLayout wl = new GlyphLayout(this.j, word);
                        if (wl.width > this.p) {
                            int avg = Math.max(1, (int) (wl.width / Math.max(1, wl.glyphCount)));
                            int chunkLen = Math.max(1, (int) (this.p / avg));
                            for (int pos = 0; pos < word.length(); pos += chunkLen) {
                                sb.append(word, pos, Math.min(word.length(), pos + chunkLen)).append("\n");
                            }
                            continue;
                        }
                        if (curW + wl.width > this.p) {
                            sb.append("\n");
                            curW = 0.0f;
                        }
                        sb.append(word).append(" ");
                        curW += wl.width;
                    }
                    sb.append("\n");
                    curW = 0.0f;
                } else {
                    sb.append(line).append("\n");
                    curW = 0.0f;
                }
            }
            while (sb.length() > 0 && (sb.charAt(sb.length() - 1) == '\n' || sb.charAt(sb.length() - 1) == ' ')) {
                sb.deleteCharAt(sb.length() - 1);
            }
            this.l = sb.toString();
        }
        this.k.setText(this.j, this.l);
        this.m = Math.max(this.o, this.k.width);
        this.n = this.k.height;
        this.t = System.currentTimeMillis();
        this.s = true;
    }

    @Override
    protected void b(float dt) {
        if (!this.s) return;
        if (System.currentTimeMillis() - this.t >= (long) this.u) {
            this.s = false;
            return;
        }
        xy ent = (xy) this.b;
        if (ent == null) return;
        yj holder = ent.b(yj.class);
        this.r.set(ent.e().cpy().add(0.0f, ent.g().height / 2.0f + (float) this.q.c() / xk.f), 0.0f);
        if (holder != null) {
            this.r.y += holder.k();
        }
    }

    @Override
    protected void c(acw g) {
        if (!yj.FRONT_PASS) {
            abh me = abh.aa();
            if (me != null && this.b == me) {
                yb.renderCharacterTopLayerFromWorldPass(g);
            }
            return;
        }
        if (!this.s) return;
        g.b();
        g.b(this.r);
        this.a(g, this.l, this.r.x, this.r.y + this.d.y * xk.f);
        g.a();
    }

    private void a(acw g, String text, float x, float y) {
        g.a(this.i.a(), x, y + this.d.y * xk.f, this.m + (float) this.i.h(), this.n + (float) this.i.g(), acv.h);
        g.a(this.j, text, x, y + (float) this.i.f() + this.d.y * xk.f, acv.h, 26.0f, akx.a.d);
        g.b(this.q, x + 10.0f, y + 2.0f + this.d.y * xk.f, 0.0f, acv.b);
    }
}
