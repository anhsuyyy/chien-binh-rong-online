import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Array;

/**
 * Patched InputManager (aeq in tlr103):
 * Prevents ENTER (aek.q) from walking up to white-HP non-PK Bosses / non-attackable players,
 * while preserving ENTER on NPCs, portals, ground drops, Mobs, and active red-name Bosses.
 */
public class aeq extends InputAdapter {
    private static final aeq c = new aeq();
    public boolean[] a = new boolean[4];
    private final Vector2 d = new Vector2();
    public final Vector2 b = new Vector2();
    private final Vector2 e = new Vector2();
    private final Vector3 f = new Vector3();
    private final Array<Integer> g = new Array<Integer>();
    private final Array<Integer> h = new Array<Integer>();
    private boolean typingOnKeyDown = false;

    public static aeq a() {
        return c;
    }

    private aeq() {
    }

    public void a(float delta) {
        this.g.clear();
        this.h.clear();
    }

    private void c() {
        this.d.y = this.a[0] && !this.a[1] ? 1.0f : (this.a[1] && !this.a[0] ? -1.0f : 0.0f);
        this.d.x = this.a[2] && !this.a[3] ? -1.0f : (this.a[3] && !this.a[2] ? 1.0f : 0.0f);
    }

    public float a(String axis) {
        switch (axis) {
            case "Horizontal":
                return this.d.x;
            case "Vertical":
                return this.d.y;
        }
        return 0.0f;
    }

    public final void a(Vector2 vec) {
        this.b.set(vec);
    }

    @Override
    public boolean keyDown(int keycode) {
        this.e(keycode);
        this.g.add(Integer.valueOf(keycode));
        return super.keyDown(keycode);
    }

    @Override
    public boolean keyUp(int keycode) {
        this.f(keycode);
        this.h.add(Integer.valueOf(keycode));
        return super.keyUp(keycode);
    }

    private static boolean isTextInputActive(ajx screen) {
        if (NroPaintPopUp.activeField != null) {
            return true;
        }
        if (screen != null) {
            com.badlogic.gdx.scenes.scene2d.Stage stage = screen.w();
            if (stage != null && stage.getKeyboardFocus() instanceof com.badlogic.gdx.scenes.scene2d.ui.TextField) {
                return true;
            }
            if (screen.k() != null && screen.k().bd() != null && !screen.k().bd().b()) {
                return true;
            }
        }
        return false;
    }

    private void e(int keycode) {
        if (!(xk.a.getScreen() instanceof ajx)) {
            this.typingOnKeyDown = false;
            return;
        }
        ajx screen = xk.a.a();
        this.typingOnKeyDown = isTextInputActive(screen);
        if (this.typingOnKeyDown) {
            this.a[0] = false;
            this.a[1] = false;
            this.a[2] = false;
            this.a[3] = false;
            this.c();
            return;
        }
        if (keycode == aek.l.a) {
            this.a[0] = true;
            this.c();
        }
        if (keycode == aek.m.a) {
            this.a[1] = true;
            this.c();
        }
        if (keycode == aek.n.a) {
            this.a[2] = true;
            this.c();
        }
        if (keycode == aek.o.a) {
            this.a[3] = true;
            this.c();
        }
    }

    private void f(int keycode) {
        if (!(xk.a.getScreen() instanceof ajx)) {
            return;
        }
        ajx screen = xk.a.a();
        if (keycode == aek.l.a) {
            this.a[0] = false;
            this.c();
        }
        if (keycode == aek.m.a) {
            this.a[1] = false;
            this.c();
        }
        if (keycode == aek.n.a) {
            this.a[2] = false;
            this.c();
        }
        if (keycode == aek.o.a) {
            this.a[3] = false;
            this.c();
        }
        if (ye.n) {
            boolean typingInField = this.typingOnKeyDown || isTextInputActive(screen);
            this.typingOnKeyDown = false;
            if (!typingInField) {
                if (keycode == aek.q.a) {
                    if (!ang.handleAttackAction()) {
                        screen.c();
                    }
                }
                if (keycode == aek.r.a) {
                    NroTargetingHelper.switchTarget(screen);
                }
                if (keycode == aek.s.a) {
                    adz.a().q();
                }
                if (keycode == aek.t.a) {
                    abh.aa().b(abj.class).k();
                }
                int chatKey = (aek.u.a > 0) ? aek.u.a : com.badlogic.gdx.Input.Keys.R;
                if (keycode == chatKey && screen.k() != null && screen.k().bd() != null) {
                    screen.k().bd().c();
                }
            }
        }
    }

    @Override
    public boolean touchDown(int screenX, int screenY, int pointer, int button) {
        if (xk.a.getScreen() instanceof ajx) {
            ajx screen = (ajx) xk.a.getScreen();
            this.f.set(screenX, screenY, 0.0f);
            screen.x().a(this.f);
            screen.a(this.f);
        }
        return super.touchDown(screenX, screenY, pointer, button);
    }

    @Override
    public boolean touchUp(int screenX, int screenY, int pointer, int button) {
        if (atq.a().isVisible()) {
            this.e.set(screenX, screenY);
            ((ajy) xk.a.getScreen()).w().screenToStageCoordinates(this.e);
            atq.a().parentToLocalCoordinates(this.e);
            if (atq.a().hit(this.e.x, this.e.y, true) == null) {
                atq.a().c();
            }
        }
        return super.touchUp(screenX, screenY, pointer, button);
    }

    public boolean a(int keycode) {
        adg chatInput = xk.a.a().q().b();
        if (chatInput != null && !chatInput.c()) {
            return false;
        }
        return Gdx.input.isKeyPressed(keycode);
    }

    public boolean b(int keycode) {
        adg chatInput = xk.a.a().q().b();
        if (chatInput != null && !chatInput.c()) {
            return false;
        }
        return Gdx.input.isKeyJustPressed(keycode);
    }

    public boolean c(int keycode) {
        return this.g.contains(Integer.valueOf(keycode), true);
    }

    public boolean d(int keycode) {
        return this.h.contains(Integer.valueOf(keycode), true);
    }

    public final void b() {
        this.b.set(0.0f, 0.0f);
        this.d.set(0.0f, 0.0f);
        for (int i = 0; i < this.a.length; i++) {
            this.a[i] = false;
        }
    }
}
