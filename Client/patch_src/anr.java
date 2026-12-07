import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;

/**
 * MobTargetHud (anr in tlr103) synced to original tlr103 frame dimensions, coordinates & fonts:
 *  - Uses exact original size (mainimg/68 width + 32, height 74.0f) with zero stretching.
 *  - Displays HP & Level with aeh.e (21.0f) and Mob/Boss name with aeh.g (28.0f) matching tlr103 bytecode.
 *  - Supports Character Boss targets routed from ant.a(abh) (target.a >= 100_000).
 */
public class anr extends auh {
    private static final Color BOSS_COMBAT_RED = new Color(1.0f, 0.20f, 0.20f, 1.0f);
    private static anr ACTIVE_INSTANCE;

    private aat a;
    private abh bossTarget;
    private acx b;
    private acx c;
    private acx d;
    private float e;

    public anr(acw graphics) {
        super(graphics);
        this.b = acx.a("mainimg/67");
        this.c = acx.a("mainimg/68");
        this.d = acx.a("mainimg/69");
        if (this.c != null) {
            this.setSize((float) (this.c.b() + 32), 74.0f);
        }
        ACTIVE_INSTANCE = this;
    }

    public static void setBossTargetGlobal(abh boss) {
        if (ACTIVE_INSTANCE != null) {
            ACTIVE_INSTANCE.setBossTargetInternal(boss);
        }
    }

    public static void clearBossTargetGlobal() {
        if (ACTIVE_INSTANCE != null) {
            ACTIVE_INSTANCE.clearBossOnly();
        }
    }

    private void setBossTargetInternal(abh boss) {
        this.bossTarget = boss;
        if (boss != null) {
            this.a = null;
        }
        this.setVisible(this.bossTarget != null && this.bossTarget.t != null);
    }

    private void clearBossOnly() {
        if (this.bossTarget != null) {
            this.bossTarget = null;
            this.setVisible(this.a != null);
        }
    }

    private void a(float dt) {
        if (this.a != null) {
            this.e = this.a.t();
        }
    }

    public void a(aat mob) {
        this.a = mob;
        if (mob != null) {
            this.bossTarget = null;
        }
        this.setVisible(this.a != null);
    }

    private static String stripLeadingHash(String s) {
        if (s == null) return "";
        if (!s.isEmpty() && s.charAt(0) == '#') {
            return s.substring(1);
        }
        return s;
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        boolean isBoss = (this.bossTarget != null);
        if (isBoss) {
            if (this.bossTarget.t == null || this.bossTarget.b == null || !this.bossTarget.f() || this.bossTarget.q()) {
                this.bossTarget = null;
                this.setVisible(false);
                return;
            }
        } else if (this.a == null) {
            return;
        }

        long curHp;
        long maxHp;
        int lv;
        float pct;
        String displayName;
        Color nameColor = Color.WHITE;

        if (isBoss) {
            curHp = Math.max(0L, this.bossTarget.t.j);
            maxHp = Math.max(1L, this.bossTarget.t.o);
            lv = this.bossTarget.t.g;
            pct = Math.max(0.0f, Math.min(100.0f, ((float) curHp / (float) maxHp) * 100.0f));
            displayName = stripLeadingHash(this.bossTarget.r());
            if (this.bossTarget.t.d != null && this.bossTarget.t.d.f == 3) {
                nameColor = BOSS_COMBAT_RED;
            }
        } else {
            curHp = this.a.w();
            maxHp = this.a.x();
            lv = this.a.s();
            pct = Math.max(0.0f, Math.min(100.0f, this.a.t()));
            displayName = this.a.r();
        }

        float x = this.getX();
        float y = this.getY();
        float w = this.getWidth();
        float hgt = this.getHeight();

        this.h.b(this.c, x + w, y, 0.0f, acv.i);
        this.h.a(
            this.d,
            x + w - 5.0f - (float) this.d.b(),
            y + 5.0f,
            0.0f,
            0.0f,
            ((float) this.d.b() * pct) / 100.0f,
            (float) this.d.c(),
            acv.g
        );
        this.h.b(this.b, x, y, 0.0f, acv.g);

        this.h.a(aeh.e, curHp + "/" + maxHp, x + w / 2.0f, y + 18.0f, acv.e, 21.0f, Color.WHITE);
        this.h.a(aeh.g, displayName, x + w / 2.0f, y + hgt, acv.b, 28.0f, nameColor);
        this.h.a(aeh.e, "Lv" + lv, x + 34.0f, y + 18.0f, acv.e, 21.0f, Color.BROWN);
    }
}
