/**
 * KhamPhaLePanel -> Redesigned as KHẢM & THÁO ĐÁ NGŨ SẮC (5 Ô RIÊNG) (asg in tlr103, cmd=11)!
 */
public class asg extends alv {
    public asg(ye ye2) {
        super(ye2, alz.a, aod.resolveObfEnum("alv$d", "ah"), true);
        this.a(this.getWidth() - 45.0f, this.getHeight() - 45.0f, 60.0f, 60.0f);
    }

    @Override
    protected void i() {
        this.a("KHẢM & THÁO ĐÁ NGŨ SẮC (5 Ô RIÊNG)", new asx(this.a.m));
    }
}
