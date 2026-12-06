import com.badlogic.gdx.graphics.g2d.Animation;
import com.badlogic.gdx.utils.Array;

/**
 * Patched GirlkunAnimation (add<G>):
 * Fixes vanilla 1-frame animation bug where a[length - 1] == a[0] fired onComplete at c == 0.0f
 * on the very first render tick — which prevented 1-frame "hurt" (xp.m) poses from ever showing
 * on Players or Character-Bosses when hit!
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public class add<G> extends Animation<G> {
    private String b;
    private float c;
    private boolean d;
    public aco[] a;
    private adb e;

    public add(add add2) {
        super(add2.getFrameDuration(), add2.i());
        this.a = new aco[add2.a.length];
        this.setPlayMode(add2.getPlayMode());
    }

    public add(int fps, Array<? extends G> frames) {
        super(1.0f / (float) fps, frames);
        this.a = new aco[frames.size];
        frames.clear();
        this.setPlayMode(Animation.PlayMode.NORMAL);
    }

    public add(int fps, Array<? extends G> frames, Animation.PlayMode playMode) {
        this(fps, frames);
        this.setPlayMode(playMode);
    }

    public void a(adb listener) {
        this.e = listener;
    }

    public void a() {
        if (!this.d) {
            this.d = true;
        }
    }

    public void b() {
        if (this.d) {
            this.d = false;
        }
    }

    public void c() {
        if (this.c != 0.0f) {
            this.c = 0.0f;
        }
        if (this.d) {
            this.d = false;
        }
    }

    public void a(float dt) {
        if (this.d) {
            this.c += dt;
        }
    }

    public void d() {
        if (this.c != 0.0f) {
            this.c = 0.0f;
        }
    }

    private boolean shouldFireCallback(int frameIdx) {
        if (this.a == null || frameIdx < 0 || frameIdx >= this.a.length || this.a[frameIdx] == null) {
            return false;
        }
        if (this.a.length == 1) {
            float holdSec = Math.min(0.26f, Math.max(0.22f, this.getFrameDuration()));
            if (this.c < holdSec) {
                return false;
            }
            this.c = 0.0f;
        }
        return true;
    }

    public G a(boolean looping) {
        int idx = this.k();
        if (shouldFireCallback(idx)) {
            this.a[idx].a();
        }
        if (this.e != null) {
            this.e.a(idx, this.c);
            if (idx == 0) {
                this.e.a(this.c);
            }
            if (idx == this.j() - 1) {
                this.e.b(this.c);
            }
        }
        return (G) this.getKeyFrame(this.c, looping);
    }

    public G e() {
        int idx = this.k();
        if (shouldFireCallback(idx)) {
            this.a[idx].a();
        }
        if (this.e != null) {
            this.e.a(idx, this.c);
            if (idx == 0) {
                this.e.a(this.c);
            }
            if (idx == this.j() - 1) {
                this.e.b(this.c);
            }
        }
        return (G) this.getKeyFrame(this.c);
    }

    public boolean f() {
        return this.isAnimationFinished(this.c);
    }

    public boolean g() {
        return this.d;
    }

    public void a(String name) {
        this.b = name;
    }

    public String h() {
        return this.b;
    }

    public void a(Array<G> frames) {
        Object[] arr = new Object[frames.size];
        for (int i = 0; i < arr.length; i++) {
            arr[i] = frames.get(i);
        }
        super.setKeyFrames((G[]) arr);
        this.a = new aco[frames.size];
    }

    public Array<G> i() {
        Array out = new Array();
        out.addAll(this.getKeyFrames());
        return out;
    }

    public int j() {
        return this.getKeyFrames().length;
    }

    public int k() {
        return this.getKeyFrameIndex(this.c);
    }

    public G a(int frameIdx) {
        return (G) this.getKeyFrame(this.getFrameDuration() * (float) frameIdx);
    }

    public void a(int idx, aco cb) {
        if (idx >= 0 && idx <= this.a.length - 1) {
            this.a[idx] = cb;
        }
    }

    public void b(int idx) {
        if (idx >= 0 && idx <= this.a.length - 1) {
            this.a[idx] = null;
        }
    }

    public void a(aco cb) {
        if (this.a.length == 0) {
            return;
        }
        this.a[this.a.length - 1] = cb;
    }

    public void b(aco cb) {
        if (this.a.length > 0) {
            this.a[0] = cb;
        }
    }

    public void c(int fps) {
        if (fps == 0) {
            throw new IllegalArgumentException("FPS phải lớn hơn 0");
        }
        this.setFrameDuration(1.0f / (float) fps);
    }
}
