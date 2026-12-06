/**
 * GhepDaPhaLePanel -> Redesigned as GHÉP ĐÁ KHẢM (3 VIÊN → CẤP KẾ) (ary in tlr103, cmd=43)!
 */
public class ary extends alv {
    public ary(ye ye2) {
        super(ye2, alz.a, aod.resolveObfEnum("alv$d", "z"), true);
        this.a(this.getWidth() - 45.0f, this.getHeight() - 45.0f, 60.0f, 60.0f);
    }

    @Override
    protected void i() {
        this.a("GHÉP ĐÁ KHẢM NGŨ SẮC (3 VIÊN → CẤP KẾ)", new asp(this.a.m));
    }
}
