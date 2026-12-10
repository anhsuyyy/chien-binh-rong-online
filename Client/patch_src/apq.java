import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Pool;

/**
 * PrivateChatPlayer (apq in tlr103):
 *  - Giữ nguyên khung danh sách cuộc trò chuyện bên trái của Chat riêng.
 *  - Thêm nút [TT] để mở menu [Xem thông tin | Kết bạn / Huỷ kết bạn] ngay trên danh sách Chat riêng.
 */
public class apq extends akz {
    private static final Color c = Color.WHITE;
    private static final Color d = new Color(0.9490196f, 0.5921569f, 0.21960784f, 1.0f);

    public static Pool<apq> b = new Pool<apq>() {
        @Override
        protected apq newObject() {
            return new apq(xk.a.a().x());
        }
    };

    private boolean e;
    private apj f;
    private final acy g;
    private final com.badlogic.gdx.graphics.g2d.BitmapFont i;
    private ActionBtn actionBtn;
    private CloseBtn j;
    private ahm k;
    private final afc l;

    public apq(acw graphics) {
        super(graphics);
        this.g = acy.a("mainimg/95", 8);
        this.i = aeh.g;
        this.initButtons();
        this.setTouchable(Touchable.enabled);
        this.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                if (apq.this.f != null) {
                    apq.this.f.a(apq.this);
                }
            }
        });
        this.l = new afc() {
            @Override
            public boolean a() {
                if (apq.this.k == null || apq.this.k.a() == null) {
                    return false;
                }
                for (int idx = 0; idx < apq.this.k.a().size; idx++) {
                    ahk msg = apq.this.k.a().get(idx);
                    if (msg != null && !msg.d) {
                        return true;
                    }
                }
                return false;
            }
        };
    }

    public ahm a() {
        return this.k;
    }

    public apq a(apj owner) {
        this.f = owner;
        return this;
    }

    public apq a(ahm conv) {
        this.k = conv;
        return this;
    }

    public apq a(boolean selected) {
        this.e = selected;
        return this;
    }

    private void initButtons() {
        this.actionBtn = new ActionBtn(this.a);
        this.actionBtn.setSize(46.0f, 36.0f);
        this.actionBtn.setPosition(286.0f, 18.0f);
        this.addActor(this.actionBtn);
        this.actionBtn.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                event.stop();
                if (apq.this.f != null) {
                    apq.this.f.a(apq.this);
                }
                if (apq.this.k != null && apq.this.k.a > 0) {
                    SocialActionPopupHelper.openPlayerPopup(
                        apq.this.actionBtn, 0.0f, -10.0f, apq.this.k.a, apq.this.k.b, true, false
                    );
                }
            }
        });

        this.j = new CloseBtn(this.a);
        this.j.setSize(32.0f, 32.0f);
        this.j.setPosition(342.0f, 20.0f);
        this.addActor(this.j);
        this.j.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                event.stop();
                if (apq.this.f != null) {
                    apq.this.f.d = null;
                }
                if (afz.q != null) {
                    afz.q.removeValue(apq.this.k, true);
                }
                if (xk.a != null && xk.a.a() != null && xk.a.a().k() != null) {
                    xk.a.a().k().az();
                }
            }
        });
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        if (this.e) {
            this.a.a(this.g.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
        }
        if (this.k != null) {
            Color textColor = this.e ? d : c;
            String title = this.k.b != null ? this.k.b : "";
            if (title.length() > 12) {
                title = title.substring(0, 12) + "..";
            }
            this.a.a(
                this.i,
                title,
                this.getX() + 34.0f,
                this.getY() + this.getHeight() * 0.5f,
                acv.d,
                27.0f,
                textColor
            );
        }
        this.l.a(this.a, this.getX() + 15.0f, this.getY() + this.getHeight() * 0.5f - 2.0f);
        super.draw(batch, parentAlpha);
    }

    private static final class ActionBtn extends akz {
        private final acy bg = acy.a("mainimg/53", 6);

        ActionBtn(acw graphics) {
            super(graphics);
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            if (this.isPressed()) {
                this.a.a(akx.a.b);
            }
            this.a.a(this.bg.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
            this.a.a(
                aeh.g,
                "TT",
                UiCrispUtil.snap(this, this.getX() + this.getWidth() * 0.5f),
                UiCrispUtil.snap(this, this.getY() + this.getHeight() * 0.50f),
                acv.e,
                24.0f,
                Color.WHITE
            );
            this.a.d();
        }
    }

    private static final class CloseBtn extends akz {
        private final acx b = acx.a("mainimg/62");

        CloseBtn(acw graphics) {
            super(graphics);
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            if (this.isPressed()) {
                this.a.a(akx.a.b);
            }
            this.a.b(this.b, this.getX(), this.getY(), this.getWidth(), this.getHeight(), 0.0f, acv.g);
            this.a.d();
        }
    }
}
