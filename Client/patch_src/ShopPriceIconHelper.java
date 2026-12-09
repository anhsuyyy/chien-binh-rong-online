import com.badlogic.gdx.scenes.scene2d.ui.Table;

/**
 * Aligns currency icons (Gold #170 / Gem #174) beside the "Giá: ..." TextraLabel
 * inside obfuscated shop item cards (aqv$a & aqy$a) so icons sit level with the price text
 * instead of floating upward into the item title above.
 */
public final class ShopPriceIconHelper {
    private ShopPriceIconHelper() {}

    public static void addMainPriceIcon(Table row, als icon) {
        if (row == null || icon == null) return;
        icon.a(0.0f, -12.0f);
        row.add(icon).size(30.0f).expandX().left().padLeft(8.0f).row();
    }

    public static void addSpecialPriceIcon(Table row, als icon) {
        if (row == null || icon == null) return;
        icon.a(0.0f, -10.0f);
        row.add(icon).size(26.0f).expandX().left().padLeft(6.0f).row();
    }
}
