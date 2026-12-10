import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;

/**
 * Outer NRO-styled Login Menu & Modals drawn directly over NRO 7-Dragon-Ball login background (750050, fallback mainimg/113).
 * Character Creation (ake.d.g) delegates cleanly via EXTERNAL_OVERLAY to original 5-class aks panel.
 */
public class NroLoginCreateUi extends NroMGraphics.NroActor {
    public enum Mode {
        MENU, LOGIN, REGISTER, FORGET, SERVER, DISCONNECT, CLEAR_DATA, EXTERNAL_OVERLAY
    }

    private final ake mainScreen;
    private Mode mode = Mode.MENU;
    private NroMGraphics.NroImage statDots;
    private final NroPaintPopUp.NroCommand[] menuCmds = new NroPaintPopUp.NroCommand[4];
    private final NroLoginModalHelper modal = new NroLoginModalHelper();

    public NroLoginCreateUi(ake mainScreen) {
        this.mainScreen = mainScreen;
        initMenuCommands();
        installInput();
        openModal(Mode.MENU);
    }

    private void initMenuCommands() {
        menuCmds[0] = new NroPaintPopUp.NroCommand("Chơi ngay", new Runnable() {
            @Override public void run() {
                String u = aek.g(), p = aek.h();
                if (u != null && !u.trim().isEmpty() && p != null && !p.isEmpty()) adz.a().a(u.trim(), p);
                else openModal(Mode.LOGIN);
            }
        });
        menuCmds[1] = new NroPaintPopUp.NroCommand("Chơi mới", new Runnable() {
            @Override public void run() { adz.a().bf(); openModal(Mode.REGISTER); }
        });
        menuCmds[2] = new NroPaintPopUp.NroCommand("Đổi tài khoản", new Runnable() {
            @Override public void run() { openModal(Mode.LOGIN); }
        });
        menuCmds[3] = new NroPaintPopUp.NroCommand("Máy chủ", new Runnable() {
            @Override public void run() { openModal(Mode.SERVER); }
        });
        for (NroPaintPopUp.NroCommand c : menuCmds) c.setType();
    }

    private void installInput() {
        addListener(new InputListener() {
            @Override public boolean touchDown(InputEvent e, float x, float y, int p, int b) {
                if (mode == Mode.EXTERNAL_OVERLAY) return false;
                if (getStage() != null) getStage().setKeyboardFocus(NroLoginCreateUi.this);
                int nx = toNroX(x), ny = toNroY(y);
                if (mode == Mode.MENU) {
                    for (NroPaintPopUp.NroCommand c : menuCmds) if (c.onTouchDown(nx, ny)) return true;
                    return true;
                }
                return modal.onTouchDown(NroLoginCreateUi.this, mode, nx, ny);
            }
            @Override public void touchUp(InputEvent e, float x, float y, int p, int b) {
                if (mode == Mode.EXTERNAL_OVERLAY) return;
                int nx = toNroX(x), ny = toNroY(y);
                if (mode == Mode.MENU) {
                    int gw = NroMGraphics.w(), gh = NroMGraphics.h();
                    if (nx >= gw - 74 && ny >= gh - 24) { openModal(Mode.CLEAR_DATA); return; }
                    for (NroPaintPopUp.NroCommand c : menuCmds) if (c.onTouchUp(nx, ny)) return;
                    return;
                }
                modal.onTouchUp(NroLoginCreateUi.this, mode, nx, ny);
            }
            @Override public boolean keyTyped(InputEvent e, char ch) {
                return mode != Mode.EXTERNAL_OVERLAY && mode != Mode.MENU && modal.keyTyped(ch);
            }
            @Override public boolean keyDown(InputEvent e, int keycode) {
                if (mode == Mode.EXTERNAL_OVERLAY) return false;
                if (keycode == Input.Keys.ESCAPE && mode != Mode.MENU) {
                    returnToMenu();
                    return true;
                }
                return mode != Mode.MENU && modal.keyDown(keycode);
            }
        });
    }

    public void syncFromScreenState(ake.d st) {
        if (st == ake.d.b || st == ake.d.c || st == ake.d.d || st == ake.d.g
            || st == ake.d.h || st == ake.d.i || st == ake.d.k || st == ake.d.l) {
            if (this.mode != Mode.EXTERNAL_OVERLAY) openModal(Mode.EXTERNAL_OVERLAY);
        } else if (st == ake.d.f) {
            if (this.mode != Mode.SERVER) openModal(Mode.SERVER);
        } else if (st == ake.d.j) {
            if (this.mode != Mode.REGISTER) openModal(Mode.REGISTER);
        } else if (st == ake.d.m) {
            if (this.mode != Mode.FORGET) openModal(Mode.FORGET);
        } else if (st == ake.d.e) {
            if (this.mode != Mode.DISCONNECT && this.mode != Mode.SERVER) openModal(Mode.DISCONNECT);
        } else if (this.mode == Mode.EXTERNAL_OVERLAY) {
            openModal(Mode.MENU);
        }
    }

    public void returnToMenu() {
        if (mainScreen != null && mainScreen.b() != ake.d.a) {
            mainScreen.c();
        } else {
            openModal(Mode.MENU);
        }
    }

    public void openModal(Mode next) {
        this.mode = next;
        NroPaintPopUp.activeField = null;
        if (next != Mode.MENU && next != Mode.EXTERNAL_OVERLAY) {
            modal.prepare(this, next);
        }
    }

    public Mode getMode() { return mode; }
    public boolean handlesOwnUi() { return this.mode != Mode.EXTERNAL_OVERLAY; }

    private void ensureDotLoaded() {
        if (statDots == null) statDots = NroMGraphics.loadImage("mainImage/myTexture2dstat.png", true);
    }

    @Override
    protected void paintNro(NroMGraphics g) {
        if (mode == Mode.EXTERNAL_OVERLAY) return;
        ensureDotLoaded();
        int gw = NroMGraphics.w(), gh = NroMGraphics.h();
        String ver = (xk.g != null && !xk.g.trim().isEmpty()) ? xk.g.trim() : "v0";
        NroMFont.tahoma_7_white.drawStringBorder(g, ver, gw - 6, 5, NroMFont.RIGHT, NroMFont.tahoma_7_grey);

        if (mode == Mode.MENU) {
            paintOuterMenu(g, gw, gh);
        } else {
            modal.paint(g, this, mode, gw, gh);
        }
    }

    public static void drawLogo(NroMGraphics g, int cx, int cy) {
        drawLogo(g, cx, cy, 134, 74);
    }

    public static void drawLogo(NroMGraphics g, int cx, int cy, int maxW, int maxH) {
        acx logo = acx.a(750042);
        if (logo == null || logo.d() == null) logo = acx.a("mainimg/165");
        if (logo != null && logo.d() != null) {
            TextureRegion tr = logo.d();
            g.drawTextureRegionFit(tr, cx, cy, maxW, maxH);
        }
    }

    private void paintOuterMenu(NroMGraphics g, int gw, int gh) {
        int startY = Math.max(86, gh / 2 - 24);
        drawLogo(g, gw / 2, startY - 43, 134, 74);

        String u = aek.g();
        if (u != null && !u.trim().isEmpty()) {
            String trimmed = u.trim();
            if (trimmed.length() > 14) trimmed = trimmed.substring(0, 12) + "..";
            menuCmds[0].caption = "Chơi TK: " + trimmed;
        } else {
            menuCmds[0].caption = "Chơi ngay";
        }
        menuCmds[3].caption = "Máy chủ: " + aek.d();

        for (int i = 0; i < menuCmds.length; i++) {
            menuCmds[i].setPos((gw - menuCmds[i].w) / 2, startY + i * 28);
            menuCmds[i].paint(g);
        }
        if (statDots != null) {
            boolean conn = adz.a().c();
            int dotRow = conn ? 2 : 0;
            int tx = Math.max(menuCmds[3].x + 8, (gw - NroMFont.tahoma_7b_dark.getWidth(menuCmds[3].caption)) / 2 - 10);
            g.drawRegion(statDots, 0, dotRow * 7, 7, 7, 0, tx, menuCmds[3].y + 8, 0);
        }
        NroMFont.tahoma_7_white.drawStringBorder(g, "Xóa dữ liệu", gw - 6, gh - 15, NroMFont.RIGHT, NroMFont.tahoma_7_grey);
    }
}
