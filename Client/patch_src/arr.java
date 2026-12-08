/**
 * TaskPanel (arr in tlr103):
 *  - Hai tab chuẩn: [Nhiệm vụ chính] và [Nhiệm vụ ngày] (sửa chính tả gốc, vừa khít 1 dòng 305px).
 */
public class arr extends alv {
    public arr(ye canvas) {
        super(canvas, alz.a, aod.resolveObfEnum("alv$d", "w"), true);
        this.a(this.getWidth() - 45.0f, this.getHeight() - 45.0f, 60.0f, 60.0f);
    }

    @Override
    protected void i() {
        this.b("Nhiệm vụ chính", new art(this.a.m));
        this.b("Nhiệm vụ ngày", new ars(this.a.m));
    }
}
