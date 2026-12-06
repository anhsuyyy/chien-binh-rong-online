import com.badlogic.gdx.Application;
import com.badlogic.gdx.Game;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.FPSLogger;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.PolygonSpriteBatch;
import com.badlogic.gdx.utils.ScreenUtils;
import com.esotericsoftware.minlog.Log;

public class xk extends Game {
    private static final Color p = new Color(0.6666667f, 0.8156863f, 1.0f, 1.0f);
    public static xk a;
    public static final String b = "Chi\u1ebfn Binh R\u1ed3ng Online";
    public static final int c = 1280;
    public static final int d = 720;
    public static final boolean e = false;
    public static float f;
    public static String g;
    public static final int h = 60;
    public static final boolean i = true;
    public static int j;
    public static int k;
    public static boolean l;
    private ajx q;
    public ake m;
    public FPSLogger n = new FPSLogger();
    public Batch o;
    private xu r;
    private long nextAndroidFrameNs = 0L;

    public static void syncResourceUrls() {
        String base = aek.getActiveHttpBase();
        aei.m = base + "/android-res/info.txt";
        aei.n = base + "/android-res/";
        aei.o = base + "/update-version/version_resources";
        aei.p = base + "/resources/";
        aei.q.clear();
        String testEp = aek.getTestEndpoint();
        int colon = testEp.lastIndexOf(':');
        String testHost = colon > 0 ? testEp.substring(0, colon) : testEp;
        aei.q.add(new adx(aek.SERVER_NAME_TEST, testHost, 7550));
        aei.q.add(new adx(aek.SERVER_NAME_PROMAX, aek.getPromaxEndpoint(), 443));
        if (!auy.hasCoreResources()) {
            try {
                FileHandle rv = auy.localWrite("resources-version");
                if (rv.exists()) {
                    rv.delete();
                }
            } catch (Throwable ignored) {}
            aei.a = "";
            aei.b = -1;
        }
    }

    @Override
    public void create() {
        Gdx.graphics.setContinuousRendering(true);
        a = this;
        Log.NONE();
        aek.a();
        aek.applyTargetFps();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread thread, Throwable throwable) {
                System.out.println("L\u1ed7i v\u00f4 danh");
                throwable.printStackTrace();
                adz.a().g(throwable.getMessage());
            }
        });
        this.r = new xu(this);
        this.o = new PolygonSpriteBatch();
        auu.h();
        aef.a();
        aei.a();
        syncResourceUrls();
        aej.a().a(ake.d.h);
        if (Gdx.app.getType() == Application.ApplicationType.Desktop && aek.b()) {
            Gdx.graphics.setWindowedMode(640, 360);
        }
        avc.c();
    }

    public ajx a() {
        if (this.q == null) {
            this.q = aej.a().a(ajx.class);
        }
        return this.q;
    }

    @Override
    public void setScreen(Screen screen) {
        if (this.r != null && screen instanceof ajy) {
            this.r.a((ajy) screen);
            return;
        }
        super.setScreen(screen);
    }

    public void a(Screen screen) {
        if (this.screen != null) {
            if (this.screen instanceof ajy) {
                ((ajy) this.screen).s();
            }
            this.screen.hide();
        }
        this.screen = screen;
        if (this.screen != null) {
            this.screen.show();
            this.screen.resize(Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
            if (this.screen instanceof ajy) {
                ((ajy) this.screen).t();
            }
        }
    }

    @Override
    public void render() {
        this.b();
        adv.a().b();
        ScreenUtils.clear(p);
        super.render();
        if (this.r != null) {
            this.r.a(Gdx.graphics.getDeltaTime());
        }
    }

    @Override
    public void resume() {
        super.resume();
        aek.applyTargetFps();
    }

    private void b() {
        if (++j > 100000) {
            j = 0;
        }
        if (k > 0) {
            --k;
        }
    }

    public boolean a(ake.d d2) {
        if (this.m == null) {
            return false;
        }
        return d2.equals((Object) this.m.b());
    }

    public void a(String string) {
        Screen screen = this.getScreen();
        if (screen instanceof ajy) {
            ((ajy) screen).c(string);
        }
    }

    @Override
    public void dispose() {
        l = true;
        adz.a().dispose();
        this.o.dispose();
        this.q = null;
        this.o = null;
        xj.a();
    }

    public void a(int keypadHeight) {
        Screen screen = this.getScreen();
        if (screen instanceof ajy) {
            ((ajy) screen).g(keypadHeight);
        }
    }

    static {
        f = 100.0f;
        g = "v0";
        l = false;
    }
}
