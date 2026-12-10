import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;

/**
 * Compact NRO cream-frame modals for Login, Register, Forget Password, Server Selector,
 * Disconnect, and ClearData drawn cleanly on top of NRO 7-Dragon-Ball login background (750050, fallback mainimg/113).
 */
public final class NroLoginModalHelper {
    private final NroPaintPopUp.NroTField tfA = new NroPaintPopUp.NroTField();
    private final NroPaintPopUp.NroTField tfB = new NroPaintPopUp.NroTField();
    private final NroPaintPopUp.NroTField tfC = new NroPaintPopUp.NroTField();
    private final NroPaintPopUp.NroTField tfD = new NroPaintPopUp.NroTField();
    private final NroPaintPopUp.NroCommand[] btns = new NroPaintPopUp.NroCommand[6];
    private int btnCount = 0, fieldCount = 0;
    private int cardX, cardY, cardW, cardH;

    public void prepare(final NroLoginCreateUi owner, NroLoginCreateUi.Mode mode) {
        fieldCount = 0; btnCount = 0;
        tfA.setFocus(false); tfB.setFocus(false); tfC.setFocus(false); tfD.setFocus(false);
        tfA.password = false; tfB.password = false; tfC.password = false; tfD.password = false;
        tfA.onEnter = null; tfB.onEnter = null; tfC.onEnter = null; tfD.onEnter = null;

        if (mode == NroLoginCreateUi.Mode.LOGIN) {
            tfA.hint = "Tài khoản"; tfA.setText(aek.g());
            tfB.hint = "Mật khẩu"; tfB.password = true; tfB.setText(aek.h());
            tfA.setFocus(true);
            fieldCount = 2;
            final Runnable doLogin = new Runnable() {
                @Override public void run() {
                    String u = tfA.getText().trim(), p = tfB.getText();
                    if (u.isEmpty() || p.isEmpty()) { if (xk.a != null) xk.a.a("Vui lòng nhập đầy đủ tài khoản và mật khẩu!"); return; }
                    aek.a(u, p); adz.a().a(u, p);
                }
            };
            tfA.onEnter = new Runnable() {
                @Override public void run() {
                    if (tfB.getText().isEmpty()) { tfA.setFocus(false); tfB.setFocus(true); }
                    else doLogin.run();
                }
            };
            tfB.onEnter = doLogin;
            addBtn("OK", doLogin);
            addBtn("Đăng ký", new Runnable() { @Override public void run() { adz.a().bf(); owner.openModal(NroLoginCreateUi.Mode.REGISTER); } });
        } else if (mode == NroLoginCreateUi.Mode.REGISTER) {
            tfA.hint = "Tài khoản"; tfA.setText("");
            tfB.hint = "Mật khẩu"; tfB.password = true; tfB.setText("");
            tfC.hint = "Mã CAPTCHA"; tfC.setText("");
            tfA.setFocus(true);
            fieldCount = 3;
            addBtn("Đăng ký", new Runnable() {
                @Override public void run() {
                    String u = tfA.getText().trim(), p = tfB.getText(), c = tfC.getText().trim();
                    if (u.isEmpty() || p.isEmpty()) { if (xk.a != null) xk.a.a("Nhập tài khoản và mật khẩu muốn tạo!"); return; }
                    aek.a(u, p); adz.a().a(u, p, c);
                }
            });
            addBtn("Quay lại", new Runnable() { @Override public void run() { owner.returnToMenu(); } });
        } else if (mode == NroLoginCreateUi.Mode.FORGET) {
            tfA.hint = "Tài khoản"; tfA.setText("");
            tfB.hint = "Mật khẩu mới"; tfB.password = true; tfB.setText("");
            tfC.hint = "Mật khẩu cấp 2"; tfC.password = true; tfC.setText("");
            tfD.hint = "Mã CAPTCHA"; tfD.setText("");
            tfA.setFocus(true);
            fieldCount = 4;
            addBtn("Xác nhận", new Runnable() {
                @Override public void run() { adz.a().a(tfA.getText().trim(), tfB.getText(), tfC.getText(), tfD.getText().trim()); }
            });
            addBtn("Đóng", new Runnable() { @Override public void run() { owner.openModal(NroLoginCreateUi.Mode.LOGIN); } });
        } else if (mode == NroLoginCreateUi.Mode.SERVER) {
            tfA.hint = "Để trống = SV Promax mới nhất"; tfA.setText("");
            fieldCount = 1;
            addBtn(aek.SERVER_NAME_TEST, new Runnable() { @Override public void run() { aek.selectTestServer(); reconnect(owner); } });
            addBtn(aek.SERVER_NAME_PROMAX, new Runnable() {
                @Override public void run() {
                    String t = tfA.getText().trim();
                    aek.selectPromaxServer((!t.isEmpty() && !aek.isAutoManagedEndpoint(t)) ? t : aek.fetchLatestHubEndpointBlocking());
                    reconnect(owner);
                }
            });
            addBtn("Tự động", new Runnable() {
                @Override public void run() { String ep = aek.fetchLatestHubEndpointBlocking(); tfA.setText(ep); aek.selectPromaxServer(ep); reconnect(owner); }
            });
            addBtn("Dán link", new Runnable() {
                @Override public void run() {
                    if (Gdx.app != null && Gdx.app.getClipboard() != null) {
                        String c = Gdx.app.getClipboard().getContents();
                        if (c != null) tfA.setText(c.trim().replace("\n", "").replace("\r", ""));
                    }
                }
            });
            addBtn("Kết nối", new Runnable() {
                @Override public void run() {
                    String t = tfA.getText().trim();
                    if (!t.isEmpty() && !aek.isAutoManagedEndpoint(t)) aek.selectPromaxServer(t);
                    else if (!aek.isPromaxSelected()) aek.selectTestServer();
                    else aek.selectPromaxServer(aek.fetchLatestHubEndpointBlocking());
                    reconnect(owner);
                }
            });
            addBtn("Đóng", new Runnable() { @Override public void run() { owner.returnToMenu(); } });
        } else if (mode == NroLoginCreateUi.Mode.CLEAR_DATA) {
            addBtn("Xóa ngay", new Runnable() {
                @Override public void run() { auy.b(); owner.returnToMenu(); if (xk.a != null) xk.a.a("Đã xóa dữ liệu tạm!"); }
            });
            addBtn("Đóng", new Runnable() { @Override public void run() { owner.returnToMenu(); } });
        } else if (mode == NroLoginCreateUi.Mode.DISCONNECT) {
            addBtn("Kết nối lại", new Runnable() { @Override public void run() { adz.a().b(50); owner.returnToMenu(); } });
            addBtn("Máy chủ", new Runnable() { @Override public void run() { owner.openModal(NroLoginCreateUi.Mode.SERVER); } });
        }
    }

    private void addBtn(String cap, Runnable r) {
        if (btnCount >= btns.length) return;
        NroPaintPopUp.NroCommand c = new NroPaintPopUp.NroCommand(cap, r);
        c.w = 68; c.h = 25;
        btns[btnCount++] = c;
    }

    private static void reconnect(NroLoginCreateUi owner) {
        xk.syncResourceUrls(); aux.a = 0;
        if (adz.a().c()) adz.a().bq(); else adz.a().b(50);
        owner.returnToMenu();
    }

    public void paint(NroMGraphics g, NroLoginCreateUi owner, NroLoginCreateUi.Mode mode, int gw, int gh) {
        if (mode == NroLoginCreateUi.Mode.LOGIN) {
            cardW = 172; cardH = 88; cardX = (gw - cardW) / 2; cardY = Math.max(82, gh / 2 - 26);
            NroLoginCreateUi.drawLogo(g, gw / 2, cardY - 41, 134, 74);
            NroPaintPopUp.paintFrame(cardX, cardY, cardW, cardH, g);
            tfA.x = cardX + 12; tfA.y = cardY + 18; tfA.width = cardW - 24;
            tfB.x = cardX + 12; tfB.y = cardY + 48; tfB.width = cardW - 24;
            tfA.paint(g); tfB.paint(g);
            btns[0].setPos(gw / 2 - 74, cardY + cardH + 8);
            btns[1].setPos(gw / 2 + 6, cardY + cardH + 8);
            btns[0].paint(g); btns[1].paint(g);
            NroMFont.tahoma_7_yellow.drawStringBorder(g, "Quên mật khẩu?", gw / 2, cardY + cardH + 36, NroMFont.CENTER, NroMFont.tahoma_7_grey);
        } else if (mode == NroLoginCreateUi.Mode.REGISTER) {
            cardW = 184; cardH = 114; cardX = (gw - cardW) / 2; cardY = Math.max(78, gh / 2 - 42);
            NroLoginCreateUi.drawLogo(g, gw / 2, cardY - 39, 124, 68);
            NroPaintPopUp.paintFrame(cardX, cardY, cardW, cardH, g);
            NroMFont.tahoma_7b_dark.drawString(g, "ĐĂNG KÝ TÀI KHOẢN", gw / 2, cardY + 7, NroMFont.CENTER);
            tfA.x = cardX + 12; tfA.y = cardY + 22; tfA.width = cardW - 24;
            tfB.x = cardX + 12; tfB.y = cardY + 50; tfB.width = cardW - 24;
            tfC.x = cardX + 12; tfC.y = cardY + 78; tfC.width = 90;
            tfA.paint(g); tfB.paint(g); tfC.paint(g);
            paintCaptcha(g, cardX + 108, cardY + 77, 64, 24);
            btns[0].setPos(gw / 2 - 74, cardY + cardH + 8);
            btns[1].setPos(gw / 2 + 6, cardY + cardH + 8);
            btns[0].paint(g); btns[1].paint(g);
        } else if (mode == NroLoginCreateUi.Mode.FORGET) {
            cardW = 184; cardH = 142; cardX = (gw - cardW) / 2; cardY = Math.max(24, gh / 2 - 72);
            NroPaintPopUp.paintFrame(cardX, cardY, cardW, cardH, g);
            NroMFont.tahoma_7b_dark.drawString(g, "QUÊN MẬT KHẨU", gw / 2, cardY + 7, NroMFont.CENTER);
            tfA.x = cardX + 12; tfA.y = cardY + 22; tfA.width = cardW - 24;
            tfB.x = cardX + 12; tfB.y = cardY + 50; tfB.width = cardW - 24;
            tfC.x = cardX + 12; tfC.y = cardY + 78; tfC.width = cardW - 24;
            tfD.x = cardX + 12; tfD.y = cardY + 106; tfD.width = 90;
            tfA.paint(g); tfB.paint(g); tfC.paint(g); tfD.paint(g);
            paintCaptcha(g, cardX + 108, cardY + 105, 64, 24);
            btns[0].setPos(gw / 2 - 74, cardY + cardH + 8);
            btns[1].setPos(gw / 2 + 6, cardY + cardH + 8);
            btns[0].paint(g); btns[1].paint(g);
        } else if (mode == NroLoginCreateUi.Mode.SERVER) {
            cardW = 224; cardH = 112; cardX = (gw - cardW) / 2; cardY = Math.max(40, gh / 2 - 58);
            NroPaintPopUp.paintFrame(cardX, cardY, cardW, cardH, g);
            NroMFont.tahoma_7b_dark.drawString(g, "MÁY CHỦ (" + aek.d() + ")", gw / 2, cardY + 8, NroMFont.CENTER);
            btns[0].setPos(cardX + 20, cardY + 26);
            btns[1].setPos(cardX + cardW - 88, cardY + 26);
            btns[0].paint(g); btns[1].paint(g);
            NroMFont.tahoma_7b_dark.drawString(g, "Địa chỉ máy chủ riêng (nếu có):", cardX + 12, cardY + 58, NroMFont.LEFT);
            tfA.x = cardX + 12; tfA.y = cardY + 73; tfA.width = cardW - 24;
            tfA.paint(g);
            int rowX = gw / 2 - 145;
            for (int i = 2; i < 6; i++) { btns[i].setPos(rowX + (i - 2) * 74, cardY + cardH + 8); btns[i].paint(g); }
        } else {
            cardW = 204; cardH = 82; cardX = (gw - cardW) / 2; cardY = Math.max(40, gh / 2 - 48);
            NroPaintPopUp.paintPopUp(g, cardX, cardY, cardW, cardH, 0xFFFFFF, false);
            String title = (mode == NroLoginCreateUi.Mode.CLEAR_DATA) ? "Xóa dữ liệu" : "Mất kết nối";
            String body = (mode == NroLoginCreateUi.Mode.CLEAR_DATA)
                ? "Bạn có chắc muốn xóa dữ liệu tải về (server, version, resources)?"
                : ("Không thể kết nối tới " + aek.d() + ". Bạn muốn thử lại?");
            NroMFont.tahoma_7b_dark.drawString(g, title, gw / 2, cardY + 10, NroMFont.CENTER);
            String[] ls = NroMFont.tahoma_7.splitFontArray(body, cardW - 20);
            for (int i = 0; i < ls.length; i++) NroMFont.tahoma_7.drawString(g, ls[i], gw / 2, cardY + 28 + i * 12, NroMFont.CENTER);
            btns[0].setPos(gw / 2 - 74, cardY + cardH + 8);
            btns[1].setPos(gw / 2 + 6, cardY + cardH + 8);
            btns[0].paint(g); btns[1].paint(g);
        }
    }

    private void paintCaptcha(NroMGraphics g, int x, int y, int w, int h) {
        g.setColor(0xFFFFFF); g.fillRect(x, y, w, h);
        g.setColor(0x553311); g.drawRect(x, y, w, h);
        if (afz.cj != null && afz.cj.d() != null) g.drawTextureRegionFit(afz.cj.d(), x + w / 2, y + h / 2, w - 4, h - 4);
        else NroMFont.tahoma_7_grey.drawString(g, "Đổi mã", x + w / 2, y + 6, NroMFont.CENTER);
    }

    public boolean onTouchDown(NroLoginCreateUi owner, NroLoginCreateUi.Mode mode, int nx, int ny) {
        for (int i = 0; i < btnCount; i++) if (btns[i].onTouchDown(nx, ny)) return true;
        NroPaintPopUp.NroTField[] fs = {tfA, tfB, tfC, tfD};
        boolean hitAny = false;
        for (int i = 0; i < fieldCount; i++) {
            boolean h = fs[i].onTouchDown(nx, ny);
            fs[i].setFocus(h);
            if (h) hitAny = true;
        }
        return hitAny || (nx >= cardX && nx <= cardX + cardW && ny >= cardY && ny <= cardY + cardH);
    }

    public void onTouchUp(NroLoginCreateUi owner, NroLoginCreateUi.Mode mode, int nx, int ny) {
        for (int i = 0; i < btnCount; i++) if (btns[i].onTouchUp(nx, ny)) return;
        int gw = NroMGraphics.w();
        if (mode == NroLoginCreateUi.Mode.LOGIN && ny >= cardY + cardH + 30 && ny <= cardY + cardH + 54 && Math.abs(nx - gw / 2) <= 55) {
            adz.a().bf(); owner.openModal(NroLoginCreateUi.Mode.FORGET); return;
        }
        if (mode == NroLoginCreateUi.Mode.REGISTER || mode == NroLoginCreateUi.Mode.FORGET) {
            int capY = cardY + (mode == NroLoginCreateUi.Mode.REGISTER ? 77 : 105);
            if (nx >= cardX + 108 && nx <= cardX + 172 && ny >= capY && ny <= capY + 24) {
                adz.a().bf(); return;
            }
        }
        if (!(nx >= cardX && nx <= cardX + cardW && ny >= cardY && ny <= cardY + cardH)) {
            owner.returnToMenu();
        }
    }

    public boolean keyTyped(char ch) {
        if (NroPaintPopUp.activeField != null) return NroPaintPopUp.activeField.keyTyped(ch);
        return false;
    }

    public boolean keyDown(int keycode) {
        if (keycode == Input.Keys.TAB && fieldCount > 1) {
            NroPaintPopUp.NroTField[] fs = {tfA, tfB, tfC, tfD};
            int cur = 0;
            for (int i = 0; i < fieldCount; i++) if (fs[i].isFocus) cur = i;
            for (int i = 0; i < fieldCount; i++) fs[i].setFocus(i == ((cur + 1) % fieldCount));
            return true;
        }
        if (NroPaintPopUp.activeField != null) return NroPaintPopUp.activeField.keyDown(keycode);
        return false;
    }
}
