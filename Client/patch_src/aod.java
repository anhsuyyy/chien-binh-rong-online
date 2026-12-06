/**
 * Unified Character Dialog (aod / GenericPanel):
 *  - Tabs: [Nhân vật] [Hành trang] [Kỹ năng] [Đệ tử]
 *  - Places [Đệ tử] directly right next to [Kỹ năng] and dynamically toggles its visibility
 *    whenever the player acquires or owns a Disciple (afz.d != null).
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public class aod extends alv {
    private aom f;
    private aop g;
    private aoo petTab;
    private boolean lastHasPet = false;

    @SuppressWarnings({"rawtypes", "unchecked"})
    static <E extends Enum<E>> E resolveObfEnum(String binaryClassName, String constName) {
        try {
            Class cls = Class.forName(binaryClassName);
            java.lang.reflect.Field f = cls.getDeclaredField(constName);
            f.setAccessible(true);
            return (E) f.get(null);
        } catch (Throwable t) {
            throw new RuntimeException(t);
        }
    }

    public aod(ye canvas) {
        super(canvas, alz.a, aod.resolveObfEnum("alv$d", "b"), true);
        this.a(this.getWidth() - 45.0f, this.getHeight() - 45.0f, 60.0f, 60.0f);
    }

    @Override
    protected void i() {
        this.b("Nhân vật", new aol(this.a.m));
        this.f = new aom(this.a.m, aod.resolveObfEnum("amc$b", "a"));
        this.b("Hành trang", this.f);
        this.g = new aop(this.a.m);
        this.b("Kỹ năng", this.g);
        this.petTab = new aoo(this.a.m);
        this.b("Đệ tử", this.petTab);
        this.lastHasPet = false;
        this.a(3, false);
    }

    private void syncPetTabVisibility() {
        // Bản main cơ bản: ẩn tab Đệ tử (sẽ mở lại trên nhánh riêng)
        if (this.lastHasPet) {
            this.lastHasPet = false;
            this.a(3, false);
        }
    }

    @Override
    public void b() {
        syncPetTabVisibility();
        super.b();
    }

    @Override
    public void a(float dt) {
        syncPetTabVisibility();
        super.a(dt);
    }

    public aom j() {
        return this.f;
    }

    public aop k() {
        return this.g;
    }

    public aoo l() {
        return this.petTab;
    }
}
