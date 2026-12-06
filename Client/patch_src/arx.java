/**
 * GhepDaCucQuangPanel (arx in tlr103, cmd=68):
 *  - Title: "GHÉP ĐÁ CỰC QUANG (10 MẢNH → 1 VIÊN)"
 */
public class arx extends alv {
    private aso f;

    public arx(ye ye2) {
        super(ye2, alz.a, aod.resolveObfEnum("alv$d", "y"), true);
        this.a(this.getWidth() - 45.0f, this.getHeight() - 45.0f, 60.0f, 60.0f);
    }

    @Override
    protected void i() {
        this.f = new aso(this.a.m);
        this.a("GHÉP ĐÁ CỰC QUANG (10 MẢNH → 1 VIÊN)", this.f);
    }

    public aso j() {
        return this.f;
    }
}
