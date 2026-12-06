/**
 * KhamLinhHonRongThiengPanel (ase in tlr103, cmd=1):
 *  - Title: "KHẢM LINH HỒN RỒNG (1 → 5 SAO CỐ ĐỊNH)"
 */
public class ase extends alv {
    public ase(ye ye2) {
        super(ye2, alz.a, aod.resolveObfEnum("alv$d", "ab"), true);
        this.a(this.getWidth() - 45.0f, this.getHeight() - 45.0f, 60.0f, 60.0f);
    }

    @Override
    protected void i() {
        this.a("KHẢM LINH HỒN RỒNG (1 → 5 SAO CỐ ĐỊNH)", new asv(this.a.m));
    }
}
