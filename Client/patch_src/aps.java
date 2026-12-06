/**
 * Patched InfoPlayerPanel (aps):
 *  - Separate clean tabs for "Thông tin đệ tử" (when afz.bh.f < 0) and "Thông tin nhân vật" (when afz.bh.f > 0)
 *    by toggling visibility on the two tab buttons via alv.a(idx, visible) & alv.a(idx)!
 */
public class aps extends alv {
    private apt playerTab;
    private apt petTab;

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
        boolean isPet = (afz.bh != null && afz.bh.f < 0);
        this.a(0, !isPet);
        this.a(1, isPet);
        this.a(isPet ? 1 : 0);
    }

    @Override
    public void b() {
        syncActiveInspectorTab();
        super.b();
    }
}
