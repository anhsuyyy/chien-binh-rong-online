/**
 * Redirects any legacy PetPanel (aoe / ye.l()) open call directly to the [Đệ tử] tab (index 3)
 * inside the unified Character Dialog (aod / GenericPanel).
 */
public class aoe extends alv {
    public aoe(ye canvas) {
        super(canvas, alz.a, aod.resolveObfEnum("alv$d", "c"), true);
        this.a(this.getWidth() - 45.0f, this.getHeight() - 45.0f, 60.0f, 60.0f);
    }

    @Override
    protected void i() {
    }

    @Override
    public void b() {
        if (this.a != null && afz.d != null) {
            this.a.k();
            if (this.a.l != null) {
                this.a.l.a(3, true);
                this.a.l.a(3);
            }
        }
    }
}
