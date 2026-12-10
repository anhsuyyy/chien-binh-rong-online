import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.ui.ButtonGroup;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.SnapshotArray;
import com.github.tommyettinger.textra.TextraLabel;

/**
 * PetStatusTable (aoj): 5 nút trạng thái Đệ tử (Đi theo, Tấn công, Bảo vệ, Về nhà, Hợp thể).
 * Tuân thủ UiPalette: font viền aeh.g >= 24pt, Align.center, 0-GC khi trạng thái không đổi.
 */
public class aoj extends aly {
    acy a = acy.a("mainimg/46", 7);
    private TextraLabel b;
    private Table c;
    private byte lastStatus = -99;

    public aoj(acw graphics) {
        super(graphics);
        this.a();
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        this.h.d();
        this.h.a(this.a.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
        super.draw(batch, parentAlpha);
    }

    private void a() {
        this.top().pad(8.0f);
        this.b = new TextraLabel("", aeh.a(aeh.g, (int) UiPalette.SIZE_STAT, Color.WHITE, 1.08f));
        this.b.setAlignment(Align.center);
        this.add(this.b).height(44.0f).expandX().fill().padBottom(8.0f).row();

        this.c = new Table().top().pad(5.0f);
        ScrollPane sp = avb.d(this.c, false);
        this.add(sp).grow();

        ButtonGroup<StatusBtn> grp = new ButtonGroup<StatusBtn>();
        String[] labels = { "Đi theo", "Tấn công", "Bảo vệ", "Về nhà", "Hợp thể" };
        for (int code = 0; code < labels.length; code++) {
            StatusBtn btn = new StatusBtn(this.h, labels[code], code);
            grp.add(btn);
            this.c.add(btn).height(60.0f).expandX().fill().padBottom(6.0f).row();
        }
    }

    @Override
    public void a(float dt) {
        byte curStatus = afz.f;
        if (curStatus == this.lastStatus) return;
        this.lastStatus = curStatus;

        SnapshotArray<Actor> children = this.c.getChildren();
        for (int idx = 0; idx < children.size; idx++) {
            Actor child = children.get(idx);
            if (child instanceof StatusBtn) {
                StatusBtn btn = (StatusBtn) child;
                if (btn.statusCode == curStatus) {
                    btn.setChecked(true);
                    this.b.setText(UiPalette.TAG_WHITE + "Trạng thái: " + UiPalette.TAG_GOLD + btn.label + "[reset]");
                }
            }
        }
    }

    private static final class StatusBtn extends akz {
        private final acy bgNormal = acy.a("mainimg/45", 12);
        private final acy bgActive = acy.a("mainimg/50", 20);
        final String label;
        final int statusCode;

        StatusBtn(acw graphics, String label, final int statusCode) {
            super(graphics);
            this.label = (label != null) ? label : "";
            this.statusCode = statusCode;
            this.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    adz.a().cv(statusCode);
                }
            });
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            this.a.d();
            if (!this.isChecked() && this.isPressed()) {
                this.a.a(akx.a.b);
            }
            acy patch = this.isChecked() ? this.bgActive : this.bgNormal;
            this.a.a(patch.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
            float ps = UiCrispUtil.physScale(this);
            this.a.a(
                aeh.g,
                this.label,
                UiCrispUtil.snap(this.getX() + this.getWidth() * 0.5f, ps),
                UiCrispUtil.snap(this.getY() + this.getHeight() * 0.5f, ps),
                acv.e,
                UiPalette.SIZE_BTN,
                this.isChecked() ? UiPalette.GOLD : UiPalette.WHITE
            );
            this.a.d();
        }
    }
}
