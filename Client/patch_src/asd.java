/**
 * KhamDaBaoThachPanel -> Redesigned as LINH HỒN HÓA (1 → 5 SAO) (asd in tlr103, cmd=103)!
 */
public class asd extends alv {
    public asd(ye ye2) {
        super(ye2, alz.a, aod.resolveObfEnum("alv$d", "am"), true);
        this.a(this.getWidth() - 45.0f, this.getHeight() - 45.0f, 60.0f, 60.0f);
    }

    @Override
    protected void i() {
        this.a("LINH HỒN HÓA TRANG BỊ (TỐI ĐA 5 SAO)", new asu(this.a.m));
    }
}
