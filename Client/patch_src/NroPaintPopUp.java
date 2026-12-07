import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;

/**
 * Compact NRO Login/Modal Paint + Command + TField helper (keeps only Login-used assets).
 */
public final class NroPaintPopUp {
    private static NroMGraphics.NroImage goc, imgTf, bd2;
    private static NroMGraphics.NroImage btn0L, btn0M, btn0R, btn1L, btn1M, btn1R, btnL, btnLf;
    public static NroTField activeField = null;

    private NroPaintPopUp() {}

    public static void ensureLoaded() {
        if (goc != null) return;
        goc = NroMGraphics.loadImage("mainImage/myTexture2dbd3.png", true);
        imgTf = NroMGraphics.loadImage("mainImage/myTexture2dtf.png", true);
        bd2 = NroMGraphics.loadImage("mainImage/myTexture2dbd2.png", true);
        btn0L = NroMGraphics.loadImage("mainImage/btn0left.png", true);
        btn0M = NroMGraphics.loadImage("mainImage/btn0mid.png", true);
        btn0R = NroMGraphics.loadImage("mainImage/btn0right.png", true);
        btn1L = NroMGraphics.loadImage("mainImage/btn1left.png", true);
        btn1M = NroMGraphics.loadImage("mainImage/btn1mid.png", true);
        btn1R = NroMGraphics.loadImage("mainImage/btn1right.png", true);
        btnL = NroMGraphics.loadImage("mainImage/myTexture2dbtnl.png", false);
        btnLf = NroMGraphics.loadImage("mainImage/myTexture2dbtnlf.png", false);
    }

    public static void paintPopUp(NroMGraphics g, int x, int y, int w, int h, int color, boolean isButton) {
        ensureLoaded();
        g.setColor(0);
        g.fillRect(x + 6, y, w - 13, h);
        g.fillRect(x, y + 6, w, h - 11);
        g.setColor(color);
        g.fillRect(x + 6, y + 1, w - 12, h - 2);
        g.fillRect(x + 1, y + 6, w - 2, h - 12);
        if (goc != null) {
            g.drawRegion(goc, 0, 0, 7, 6, 0, x, y, 0);
            g.drawRegion(goc, 0, 0, 7, 6, 2, x + w - 7, y, 0);
            g.drawRegion(goc, 0, 0, 7, 6, 1, x, y + h - 6, 0);
            g.drawRegion(goc, 0, 0, 7, 6, 3, x + w - 7, y + h - 6, 0);
        }
    }

    public static void paintFrame(int x, int y, int w, int h, NroMGraphics g) {
        ensureLoaded();
        g.setColor(13524492);
        g.drawRect(x + 6, y, w - 12, h);
        g.drawRect(x, y + 6, w, h - 12);
        g.drawRect(x + 7, y + 1, w - 14, h - 2);
        g.drawRect(x + 1, y + 7, w - 2, h - 14);
        g.setColor(14338484);
        g.fillRect(x + 8, y + 2, w - 16, h - 3);
        g.fillRect(x + 2, y + 8, w - 3, h - 14);
        if (bd2 != null) {
            g.drawImage(bd2, x, y, NroMGraphics.TOP | NroMGraphics.LEFT);
            g.drawRegion(bd2, 0, 0, 16, 16, 2, x + w + 1, y, NroMGraphics.TOP | NroMGraphics.RIGHT);
            g.drawRegion(bd2, 0, 0, 16, 16, 1, x, y + h + 1, NroMGraphics.BOTTOM | NroMGraphics.LEFT);
            g.drawRegion(bd2, 0, 0, 16, 16, 3, x + w + 1, y + h + 1, NroMGraphics.BOTTOM | NroMGraphics.RIGHT);
        }
    }

    public static void paintFrameSimple(int x, int y, int w, int h, NroMGraphics g) {
        g.setColor(6702080);
        g.fillRect(x, y, w, h);
        g.setColor(14338484);
        g.fillRect(x + 1, y + 1, w - 2, h - 2);
    }

    public static void paintOngMau(NroMGraphics.NroImage img0, NroMGraphics.NroImage img1, NroMGraphics.NroImage img2, int x, int y, int size, NroMGraphics g) {
        if (img0 == null || img1 == null || img2 == null) return;
        for (int i = 10; i <= size - 20; i += 10) g.drawImage(img1, x + i, y, 0);
        int rem = size % 10;
        if (rem > 0) g.drawRegion(img1, 0, 0, rem, 24, 0, x + size - 10 - rem, y, 0);
        g.drawImage(img0, x, y, 0);
        g.drawImage(img2, x + size - 10, y, 0);
    }

    public static class NroCommand {
        public String caption;
        public int x, y, w = 68, h = 25, type = 0;
        public boolean isFocus = false;
        public Runnable action;

        public NroCommand(String caption, Runnable action) {
            this.caption = caption != null ? caption : "";
            this.action = action;
        }
        public void setType() { this.type = 1; this.w = 160; this.h = 24; }
        public void setPos(int x, int y) { this.x = x; this.y = y; }
        public boolean hit(int px, int py) { return px >= x && px <= x + w && py >= y && py <= y + h; }

        public boolean onTouchDown(int px, int py) {
            isFocus = hit(px, py);
            return isFocus;
        }

        public boolean onTouchUp(int px, int py) {
            boolean ok = isFocus && hit(px, py);
            isFocus = false;
            if (ok && action != null) action.run();
            return ok;
        }

        public void paint(NroMGraphics g) {
            ensureLoaded();
            NroMFont f = isFocus ? NroMFont.tahoma_7b_green2 : NroMFont.tahoma_7b_dark;
            if (type == 1) {
                if (!isFocus) paintOngMau(btn0L, btn0M, btn0R, x, y, w, g);
                else paintOngMau(btn1L, btn1M, btn1R, x, y, w, g);
                f.drawString(g, caption, x + w / 2, y + (h - f.getHeight()) / 2 + 1, NroMFont.CENTER);
            } else {
                NroMGraphics.NroImage b = isFocus ? btnLf : btnL;
                if (b != null) g.drawScaled(b, x, y, w, h, 0);
                else paintOngMau(isFocus ? btn1L : btn0L, isFocus ? btn1M : btn0M, isFocus ? btn1R : btn0R, x, y, w, g);
                f.drawString(g, caption, x + w / 2, y + (h - f.getHeight()) / 2 + 1, NroMFont.CENTER);
            }
        }
    }

    public static class NroTField {
        public int x, y, width = 140, height = 22;
        public String text = "", hint = "";
        public boolean password = false, isFocus = false;
        public Runnable onEnter;
        private int caretPos = 0, offsetX = 0;

        public void setText(String t) {
            this.text = t != null ? t : "";
            this.caretPos = this.text.length();
            updateOffset();
        }
        public String getText() { return text; }

        public boolean hit(int px, int py) { return px >= x && px <= x + width && py >= y - 2 && py <= y + height + 4; }

        public boolean onTouchDown(int px, int py) {
            if (hit(px, py)) {
                setFocus(true);
                return true;
            }
            return false;
        }

        public void setFocus(boolean f) {
            this.isFocus = f;
            if (f) {
                activeField = this;
                if (Gdx.app != null && Gdx.app.getType() == Application.ApplicationType.Android) {
                    Gdx.input.setOnscreenKeyboardVisible(true);
                }
            } else if (activeField == this) {
                activeField = null;
            }
        }

        private String paintedText() {
            if (!password) return text;
            StringBuilder sb = new StringBuilder(text.length());
            for (int i = 0; i < text.length(); i++) sb.append('*');
            return sb.toString();
        }

        private void updateOffset() {
            String pt = paintedText();
            if (caretPos > pt.length()) caretPos = pt.length();
            int cw = NroMFont.tahoma_8b.getWidth(pt.substring(0, caretPos));
            int avail = Math.max(20, width - 12);
            if (cw + offsetX > avail) offsetX = avail - cw;
            if (cw + offsetX < 4) offsetX = Math.min(0, 4 - cw);
        }

        public boolean keyTyped(char ch) {
            if (!isFocus) return false;
            if (ch == '\r' || ch == '\n') { if (onEnter != null) onEnter.run(); return true; }
            if (ch == '\b') {
                if (caretPos > 0 && !text.isEmpty()) {
                    text = text.substring(0, caretPos - 1) + text.substring(caretPos);
                    caretPos--;
                    updateOffset();
                }
                return true;
            }
            if (ch == 127) {
                if (caretPos < text.length()) {
                    text = text.substring(0, caretPos) + text.substring(caretPos + 1);
                    updateOffset();
                }
                return true;
            }
            if (ch < 32) return false;
            if (text.length() < 80) {
                text = text.substring(0, caretPos) + ch + text.substring(caretPos);
                caretPos++;
                updateOffset();
            }
            return true;
        }

        public boolean keyDown(int keycode) {
            if (!isFocus) return false;
            if (keycode == Input.Keys.LEFT && caretPos > 0) { caretPos--; updateOffset(); return true; }
            if (keycode == Input.Keys.RIGHT && caretPos < text.length()) { caretPos++; updateOffset(); return true; }
            if ((Gdx.input.isKeyPressed(Input.Keys.CONTROL_LEFT) || Gdx.input.isKeyPressed(Input.Keys.CONTROL_RIGHT))
                && keycode == Input.Keys.V && Gdx.app != null && Gdx.app.getClipboard() != null) {
                String clip = Gdx.app.getClipboard().getContents();
                if (clip != null) {
                    clip = clip.replace("\n", "").replace("\r", "");
                    text = text.substring(0, caretPos) + clip + text.substring(caretPos);
                    caretPos += clip.length();
                    updateOffset();
                }
                return true;
            }
            return false;
        }

        public void paint(NroMGraphics g) {
            ensureLoaded();
            int yDraw = y - 1;
            int rowBase = isFocus ? 81 : 0;
            if (imgTf != null) {
                g.drawRegion(imgTf, 0, rowBase, 29, 27, 0, x, yDraw, 0);
                g.drawRegion(imgTf, 0, rowBase + 54, 29, 27, 0, x + width - 29, yDraw, 0);
                g.drawRegion(imgTf, 0, rowBase + 27, 29, 27, 0, x + width - 58, yDraw, 0);
                for (int i = 0; i < (width - 58) / 29; i++) {
                    g.drawRegion(imgTf, 0, rowBase + 27, 29, 27, 0, x + 29 + i * 29, yDraw, 0);
                }
            } else {
                paintFrameSimple(x, yDraw, width, 27, g);
            }
            g.setClip(x + 4, yDraw + 1, width - 8, 25);
            String pt = paintedText();
            int textX = x + 6 + offsetX;
            int textY = y + (height - NroMFont.tahoma_8b.getHeight()) / 2 + 1;
            if (!pt.isEmpty()) {
                NroMFont.tahoma_8b.drawString(g, pt, textX, textY, NroMFont.LEFT);
            } else if (hint != null && !hint.isEmpty()) {
                (isFocus ? NroMFont.tahoma_7b_focus : NroMFont.tahoma_7b_unfocus).drawString(g, hint, textX, textY, NroMFont.LEFT);
            }
            if (isFocus && (System.currentTimeMillis() / 400L) % 2L == 0L) {
                int cx = textX + NroMFont.tahoma_8b.getWidth(pt.substring(0, Math.min(caretPos, pt.length())));
                g.setColor(7999781);
                g.fillRect(cx, y + 3, 1, Math.max(10, height - 4));
            }
            g.resetClip();
        }
    }
}
