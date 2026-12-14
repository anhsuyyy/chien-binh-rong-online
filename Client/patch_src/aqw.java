import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Pool;

/**
 * Override sạch TabShopV2 (aqw): tái dụng Pool<alx.a> của tlr103
 * và giữ nguyên tab đang chọn khi Shop Bùa (#700000..#799999) làm mới sau khi mua.
 */
public class aqw extends alx {
    private Pool<alx.a> a;
    private int b;

    public aqw(acw g) {
        super(g);
        this.a = new Pool<alx.a>() {
            @Override
            protected alx.a newObject() {
                return createTabButton();
            }
        };
        this.b = -1;
    }

    private alx.a createTabButton() {
        return new alx.a(this.h, "", new aqv(this.h), null);
    }

    @Override
    public void g() {
        this.b = -1;
    }

    @Override
    public void a(float dt) {
        aiu shop = afz.al;
        if (shop == null) return;
        if (this.b == shop.a) return;
        int prevShopId = this.b;
        int prevTab = this.d();
        this.b = shop.a;
        Array<alx.a> oldTabs = this.a();
        this.a.freeAll(oldTabs);
        int tabCount = (shop.c != null) ? shop.c.size : 0;
        for (int i = 0; i < tabCount; i++) {
            aiv tabData = shop.c.get(i);
            alx.a btn = this.a.obtain();
            btn.setChecked(false);
            aly inner = btn.a();
            if (inner instanceof aqv) {
                ((aqv) inner).a(tabData);
            }
            btn.a(tabData.c);
            this.a(btn);
        }
        int targetTab = 0;
        if (CharmShopClientHelper.isCharmShopId(prevShopId)
                && CharmShopClientHelper.isCharmShopId(shop.a)
                && prevTab >= 0 && prevTab < tabCount) {
            targetTab = prevTab;
        }
        this.b(targetTab);
        for (int i = 0; i < tabCount; i++) {
            alx.a tab = this.a(i);
            if (tab != null && tab.a() != null) {
                tab.a().setVisible(i == targetTab);
            }
        }
        super.a(dt);
    }
}
