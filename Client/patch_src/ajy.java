import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.graphics.Camera;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import com.badlogic.gdx.utils.viewport.ScreenViewport;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Pool;
import com.badlogic.gdx.utils.Queue;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.github.tommyettinger.textra.TextraLabel;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * GirlkunScreen (ajy):
 *  - Base screen for PlayScreen (ajx), LoginScreen (ake), LoadingScreen, etc.
 *  - Patched cleanly from tlr103 bytecode to enforce Stage UI Z11..Z17 order
 *    via UiStageLayerPipeline.enforceStageZOrder(this, this.k) immediately before k.draw().
 */
public abstract class ajy implements Screen {
    private static Pattern a = Pattern.compile("\\[(\\d+)(?::(\\d+))?(?::(\\d+))?(?::(\\d+(?:\\.\\d+)?))?\\](.*)");
    private Pool<TextraLabel> b = new Pool<TextraLabel>() {
        @Override
        protected TextraLabel newObject() {
            TextraLabel label = new TextraLabel("", aeh.a(aeh.g, 26, 1.12f));
            label.setAlignment(1);
            return label;
        }
    };
    protected acw f;
    protected OrthographicCamera g;
    protected Viewport h;
    protected OrthographicCamera i;
    protected Viewport j;
    protected final Stage k;
    private int c;
    private int d;
    private long e;
    private int l = 100;
    private Queue<String> m = new Queue<String>();
    private Array<TextraLabel> n = new Array<TextraLabel>();

    public ajy() {
        this.g = new OrthographicCamera();
        this.g.setToOrtho(false, (float) ye.i, (float) ye.j);
        this.i = new OrthographicCamera();
        this.i.setToOrtho(false, (float) ye.i, (float) ye.j);
        this.h = new com.badlogic.gdx.utils.viewport.ScreenViewport(this.g);
        this.j = new ExtendViewport((float) ye.i, (float) ye.j, this.i);
        this.k = new Stage(this.j, xk.a.o);
        this.f = new acw(this.g, this.i);
        this.f.a(xk.a.o);
        this.a();
    }

    private static final float PC_REF_WORLD_W = 1280.0f;
    private static final float PC_REF_WORLD_H = 720.0f;
    private static final float ANDROID_MIN_WORLD_H = 560.0f;

    /**
     * Tính unitsPerPixel của World ScreenViewport trên Android để tỉ lệ zoom khớp bản PC (1280x720):
     *  - Màn 16:9 (1920x1080, 2560x1440): hiển thị đúng 1280x720 world px như PC.
     *  - Màn rộng 19.5:9 / 20:9 (2340x1080, 2400x1080, 2712x1220, 3088x1440, 1600x720):
     *    khớp bề ngang 1280 world px như PC (zoom gần hơn 22%..69%, bỏ hẳn bậc rơi avc.b() 1/2/3).
     *  - Giữ sàn chiều cao 560 world px để màn siêu rộng 21:9/Fold không bị cắt trần khi bay/đánh Boss.
     *  - Tablet 16:10 / 4:3 (2560x1600): giữ đúng chiều cao 720 world px như PC.
     */
    public static float computeAndroidWorldUnitsPerPixel(int width, int height, float ppm) {
        float safePpm = (ppm > 0.0f) ? ppm : 100.0f;
        if (width <= 0 || height <= 0) {
            return 2.0f / (safePpm * 3.0f);
        }
        float worldPxPerScreenPx = Math.max(
            ANDROID_MIN_WORLD_H / (float) height,
            Math.min(PC_REF_WORLD_W / (float) width, PC_REF_WORLD_H / (float) height)
        );
        return worldPxPerScreenPx / safePpm;
    }

    private static float computeWorldUnitsPerPixel(int width, int height) {
        float ppm = (xk.f > 0.0f) ? xk.f : 100.0f;
        if (Gdx.app != null && Gdx.app.getType() == Application.ApplicationType.Android
                && width > 0 && height > 0) {
            return computeAndroidWorldUnitsPerPixel(width, height, ppm);
        }
        return 2.0f / (ppm * (float) avc.b());
    }

    @Override
    public void resize(int width, int height) {
        ((com.badlogic.gdx.utils.viewport.ScreenViewport) this.h).setUnitsPerPixel(computeWorldUnitsPerPixel(width, height));
        this.h.update(width, height, false);
        this.j.update(width, height, false);
        this.k.getViewport().update(width, height, false);
        this.a(width, height);
        if (xk.a != null && xk.a.a() != null) {
            xk.a.a().a = true;
        }
    }

    protected void a(int width, int height) {
    }

    protected abstract void a(float dt);

    protected abstract void b(float dt);

    protected void c(float dt) {
    }

    protected void a() {
    }

    @Override
    public void render(float dt) {
        this.b();
        for (int idx = 0, sz = this.n.size; idx < sz; idx++) {
            this.n.get(idx).toFront();
        }
        dt = Math.min(dt, 0.033333335f);
        this.c();
        this.a(dt);
        if (this instanceof ajx) {
            NroTargetingHelper.tickPassiveFocus((ajx) this, dt);
        }
        this.k.act(dt);
        this.b(dt);
        this.k.getViewport().apply();
        UiStageLayerPipeline.enforceStageZOrder(this, this.k);
        this.k.draw();
        this.c(dt);
        if (aeq.a().b(47) && aek.a) {
            this.k.setDebugAll(!this.k.isDebugAll());
        }
    }

    private void b() {
        if (this.m.isEmpty()) {
            return;
        }
        if (!avc.b(this.e, this.l)) {
            return;
        }
        this.e = System.currentTimeMillis();
        this.a(this.m.removeFirst());
    }

    @Override
    public void show() {
    }

    @Override
    public void pause() {
    }

    @Override
    public void resume() {
    }

    @Override
    public void hide() {
    }

    @Override
    public void dispose() {
    }

    public void t() {
    }

    public void s() {
        for (int idx = this.n.size - 1; idx >= 0; idx--) {
            TextraLabel label = this.n.get(idx);
            label.clearActions();
            label.remove();
            this.b.free(label);
        }
        this.n.clear();
    }

    private void a(String raw) {
        Matcher matcher = a.matcher(raw);
        int x = ye.i / 2;
        int y = 300;
        int dy = avc.a(50, 120);
        float dur = avc.a(1.0f, 2.0f);
        String msg = raw;
        if (matcher.matches()) {
            x = Integer.parseInt(matcher.group(1));
            if (matcher.group(2) != null) {
                y = Integer.parseInt(matcher.group(2));
            }
            if (matcher.group(3) != null) {
                dy = Integer.parseInt(matcher.group(3));
            }
            if (matcher.group(4) != null) {
                dur = Float.parseFloat(matcher.group(4));
            }
            msg = matcher.group(5).trim();
        }
        final TextraLabel label = this.b.obtain();
        label.setVisible(true);
        label.setText(msg);
        label.pack();
        label.setPosition((float) x, (float) y, 1);
        label.addAction(Actions.sequence(
            Actions.moveBy(0.0f, (float) dy, dur, Interpolation.fastSlow),
            Actions.run(new Runnable() {
                @Override
                public void run() {
                    label.remove();
                    ajy.this.n.removeValue(label, true);
                    ajy.this.b.free(label);
                }
            })
        ));
        this.n.add(label);
        this.k.addActor(label);
    }

    public void c(String msg) {
        this.m.addLast(msg);
    }

    public final OrthographicCamera u() {
        return this.i;
    }

    public final OrthographicCamera v() {
        return this.g;
    }

    public final Stage w() {
        return this.k;
    }

    public acw x() {
        return this.f;
    }

    private void c() {
        if (this.d == this.c) {
            return;
        }
        this.d = this.c;
        Camera cam = this.k.getCamera();
        Viewport vp = this.k.getViewport();
        float screenH = (float) Gdx.graphics.getHeight();
        float worldH = vp.getWorldHeight();
        float kbWorldY = (float) this.c * (worldH / screenH);
        float baseCamY = worldH / 2.0f;
        Actor focus = this.k.getKeyboardFocus();
        if (focus == null) {
            cam.position.y = baseCamY;
        } else {
            Vector2 pos = focus.localToStageCoordinates(new Vector2(0.0f, 0.0f));
            float actorY = pos.y;
            float thresholdY = kbWorldY + 40.0f;
            if (actorY < thresholdY) {
                float delta = thresholdY - actorY;
                cam.position.y = baseCamY - delta;
                System.out.println("\uD83D\uDCCC Actor b\u1ECB che, k\u00E9o camera xu\u1ED1ng" + delta);
            } else {
                cam.position.y = baseCamY;
            }
        }
        cam.update();
    }

    public void g(int kbHeight) {
        this.c = kbHeight;
    }
}
