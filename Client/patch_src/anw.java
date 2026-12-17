import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import com.badlogic.gdx.scenes.scene2d.ui.Cell;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;

/**
 * TableButtonsTypeCombat (anw in tlr103):
 * 3x3 NRO Dragon Ball Flag selector (9 flags: Off, 7 Colors, Black).
 */
public class anw extends auh {
    private acy a;
    private acy cellNormal;
    private acy cellSelected;
    private boolean b;
    private float c;
    private float d;

    public anw(acw g) {
        super(g);
        this.a = acy.a("mainimg/95", 12);
        this.cellNormal = acy.a("mainimg/45", 12);
        this.cellSelected = acy.a("mainimg/47", 12);
        this.c = 8.0f;
        this.d();
    }

    public boolean a() {
        return this.b;
    }

    private void d() {
        this.pad(6.0f);
        int[] flags = NroPkFlagHelper.SELECTABLE_FLAGS;
        for (int i = 0; i < flags.length; i++) {
            Cell<a> cell = this.add(new a(this.h, flags[i], this)).expand().fill().uniform().pad(2.0f);
            if ((i % 3) == 2) {
                cell.row();
            }
        }
    }

    public void b() {
        this.clearActions();
        this.addAction(Actions.sequence(
            Actions.moveToAligned(514.0f, (float) (ye.j - 70), 10, 0.5f, Interpolation.swingOut)
        ));
        this.d = 0.0f;
        this.b = true;
    }

    public void c() {
        this.clearActions();
        this.addAction(Actions.sequence(
            Actions.moveToAligned(514.0f, (float) ye.j, 12, 0.5f, Interpolation.swingIn)
        ));
        this.b = false;
    }

    public void a(float dt) {
        if (this.b) {
            this.d += dt;
            if (this.d >= this.c) {
                this.c();
            }
        }
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        if (!this.b && !this.hasActions() && this.getY() >= (float) ye.j - 1.0f) {
            return;
        }
        if (this.a != null && this.a.a() != null) {
            this.h.a(this.a.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
        }
        super.draw(batch, parentAlpha);
    }

    static class a extends akz {
        public int b;
        private acx c;
        private final anw parent;

        public a(acw g, int flagId, final anw parent) {
            super(g);
            this.b = flagId;
            this.parent = parent;
            this.c = NroPkFlagHelper.getIconById(NroPkFlagHelper.iconIdForPkType(flagId));
            this.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    abh me = abh.aa();
                    if (me != null && me.t != null && me.t.d != null) {
                        int cur = me.t.d.f;
                        if (cur != a.this.b && cur != NroPkFlagHelper.PK_DUEL_INTERNAL) {
                            adz.a().aa(a.this.b);
                        }
                    }
                    parent.c();
                }
            });
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            abh me = abh.aa();
            int curPk = (me != null && me.t != null && me.t.d != null) ? me.t.d.f : -1;
            acy frame = (curPk == this.b) ? this.parent.cellSelected : this.parent.cellNormal;
            if (frame != null && frame.a() != null) {
                this.a.a(frame.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
            }
            acx icon = (this.c != null) ? this.c : NroPkFlagHelper.getIconById(NroPkFlagHelper.iconIdForPkType(this.b));
            if (icon != null) {
                float size = Math.max(24.0f, Math.min(this.getWidth(), this.getHeight()) - 12.0f);
                this.a.b(icon,
                    this.getX() + this.getWidth() * 0.5f,
                    this.getY() + this.getHeight() * 0.5f,
                    size, size, 0.0f, acv.e);
            }
        }
    }
}
