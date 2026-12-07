/**
 * Patched InfoPlayerPanel (aps):
 *  - Separate clean tabs for "Thông tin đệ tử" (when afz.bh.f < 0) and "Thông tin nhân vật" (when afz.bh.f > 0)
 *    by toggling visibility on the two tab buttons via alv.a(idx, visible) & alv.a(idx).
 *  - Uses re-entrancy guard + setVisible(true) so alv.a(int) never recurses into b() while hidden!
 */
public class aps extends alv {
    private apt playerTab;
    private apt petTab;
    private boolean syncingTab = false;

    public aps(ye canvas) {
        super(canvas, alz.a, aod.resolveObfEnum("alv$d", "o"), true);
        this.a(this.getWidth() - 45.0f, this.getHeight() - 45.0f, 60.0f, 60.0f);
    }

    @Override
    protected void i() {
        this.playerTab = new apt(this.a.m);
        this.petTab = new apt(this.a.m);
        this.b("Thông tin nhân vật", this.playerTab);
        this.b("Thông tin đệ tử", this.petTab);
        syncActiveInspectorTab();
    }

    private void syncActiveInspectorTab() {
        if (this.syncingTab) {
            return;
        }
        this.syncingTab = true;
        try {
            boolean isPet = (afz.bh != null && afz.bh.f < 0);
            int targetIdx = isPet ? 1 : 0;
            this.a(0, !isPet);
            this.a(1, isPet);
            if (this.isVisible() && this.g() != targetIdx) {
                this.a(targetIdx);
            }
        } finally {
            this.syncingTab = false;
        }
    }

    @Override
    public void setVisible(boolean visible) {
        if (visible) {
            syncActiveInspectorTab();
        }
        super.setVisible(visible);
        if (visible) {
            syncActiveInspectorTab();
            this.b(com.badlogic.gdx.Gdx.graphics.getDeltaTime());
        }
    }
}
