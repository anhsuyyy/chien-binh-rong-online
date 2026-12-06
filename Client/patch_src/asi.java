/**
 * NangCapTrangBiPanel (asi in tlr103, cmd=46):
 *  - Title: "CƯỜNG HÓA TRANG BỊ (+1 → +10)"
 */
public class asi extends alv {
    private asz f;

    public asi(ye ye2) {
        super(ye2, alz.a, aod.resolveObfEnum("alv$d", "ac"), true);
        this.a(this.getWidth() - 45.0f, this.getHeight() - 45.0f, 60.0f, 60.0f);
    }

    @Override
    protected void i() {
        this.f = new asz(this.a.m);
        this.a("CƯỜNG HÓA TRANG BỊ (+1 → +10)", this.f);
    }

    public asz j() {
        return this.f;
    }
}
