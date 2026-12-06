package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

import static tlr.server.GameWorld.*;
import static tlr.server.CombatDamageEngine.*;

/**
 * Quản lý Cửa Hàng NPC (2 Tab Cơ Bản: Trang Bị 4 Món & Vật Phẩm) và Xử Lý Mua Hàng.
 */
public final class ShopManager {
    private ShopManager() {}

    public static void openClassShop(PlayerAccount p) {
        int planetPodId = WorldConfig.isXaydaClass(p.classId) ? 190 : (WorldConfig.isNamekClass(p.classId) ? 191 : 189);
        List<PlayerAccount.ItemInst> tabClassGear = new ArrayList<>();
        for (DataMain.ItemTemplateDef it : DataMain.ITEMS.values()) {
            if (it.classId == p.classId && it.type >= 1 && it.type <= 4) {
                tabClassGear.add(PlayerAccount.createStandardEquipItem(it.id));
            }
        }
        tabClassGear.sort(Comparator.comparingInt((PlayerAccount.ItemInst a) -> {
            DataMain.ItemTemplateDef d = DataMain.ITEMS.get(a.templateId);
            return d != null ? d.levelReq : 0;
        }).thenComparingInt(a -> {
            DataMain.ItemTemplateDef d = DataMain.ITEMS.get(a.templateId);
            return d != null ? d.type : 0;
        }));

        final int shopSeqId = 100 + (int) ((System.nanoTime() / 1000L) & 0x7FFF);
        if (FeatureFlags.STRICT_4_EQUIP_SLOTS) {
            List<PlayerAccount.ItemInst> tabBasicSupport = Arrays.asList(
                new PlayerAccount.ItemInst(planetPodId, 5),
                new PlayerAccount.ItemInst(192, 1),
                new PlayerAccount.ItemInst(193, 5),
                new PlayerAccount.ItemInst(195, 5),
                new PlayerAccount.ItemInst(197, 5),
                new PlayerAccount.ItemInst(200, 5),
                new PlayerAccount.ItemInst(207, 5),
                new PlayerAccount.ItemInst(235, 1)
            );
            PacketWriter.send(p.conn, 61, out -> {
                out.writeInt(shopSeqId);
                out.writeBoolean(true);
                out.writeByte(2);

                writeShopTab(out, "Trang bị", tabClassGear, 170);
                writeShopTab(out, "Vật phẩm", tabBasicSupport, 170);
            });
            return;
        }

        List<PlayerAccount.ItemInst> tabCostumes = new ArrayList<>();
        int[] costumeIds = new int[]{404, 405, 406, 407, 408, 152, 154, 155, 156, 157, 212, 253, 263, 303, 304, 455, 456};
        for (int cid : costumeIds) {
            if (DataMain.ITEMS.containsKey(cid)) tabCostumes.add(PlayerAccount.createStandardEquipItem(cid));
        }
        List<PlayerAccount.ItemInst> tabMountsAcc = new ArrayList<>();
        int[] mountAccIds = new int[]{213, 179, 217, 266, 272, 248, 249, 274, 309};
        for (int mid : mountAccIds) {
            if (DataMain.ITEMS.containsKey(mid)) tabMountsAcc.add(PlayerAccount.createStandardEquipItem(mid));
        }
        List<PlayerAccount.ItemInst> tabSupport = Arrays.asList(
            new PlayerAccount.ItemInst(planetPodId, 5),
            new PlayerAccount.ItemInst(192, 1),
            new PlayerAccount.ItemInst(193, 5),
            new PlayerAccount.ItemInst(195, 5),
            new PlayerAccount.ItemInst(197, 5),
            new PlayerAccount.ItemInst(200, 5),
            new PlayerAccount.ItemInst(224, 5),
            new PlayerAccount.ItemInst(373, 5),
            new PlayerAccount.ItemInst(374, 1),
            new PlayerAccount.ItemInst(207, 5)
        );

        PacketWriter.send(p.conn, 61, out -> {
            out.writeInt(shopSeqId);
            out.writeBoolean(true);
            out.writeByte(4);

            writeShopTab(out, "Trang bị", tabClassGear, 170);
            writeShopTab(out, "Cải trang", tabCostumes, 174);
            writeShopTab(out, "Thú cưỡi & Phụ kiện", tabMountsAcc, 174);
            writeShopTab(out, "Vật phẩm", tabSupport, 170);
        });
    }


    public static void openBabaForgeShop(PlayerAccount p) {
        List<PlayerAccount.ItemInst> tabForgeMats = Arrays.asList(
            new PlayerAccount.ItemInst(ForgeSystem.ITEM_REMOVE_CHARM, 1),   // #448 Gỡ đá khảm
            new PlayerAccount.ItemInst(ForgeSystem.ITEM_PROTECT_STONE, 1),  // #239 Đá bảo vệ
            new PlayerAccount.ItemInst(ForgeSystem.ITEM_AURORA_SHARD, 10),  // #101 Mảnh đá cực quang xanh
            new PlayerAccount.ItemInst(ForgeSystem.ITEM_AURORA_STONE, 1),   // #102 Đá cực quang xanh
            new PlayerAccount.ItemInst(145, 1), // Đá đỏ cấp 1 (+HP)
            new PlayerAccount.ItemInst(124, 1), // Đá xanh dương cấp 1 (+KI)
            new PlayerAccount.ItemInst(131, 1), // Đá vàng cấp 1 (+SD)
            new PlayerAccount.ItemInst(138, 1), // Đá cam cấp 1 (+ST Chí mạng)
            new PlayerAccount.ItemInst(117, 1)  // Đá xanh lá cấp 1 (+Chí mạng)
        );
        final int shopSeqId = 200 + (int) ((System.nanoTime() / 1000L) & 0x7FFF);
        PacketWriter.send(p.conn, 61, out -> {
            out.writeInt(shopSeqId);
            out.writeBoolean(true);
            out.writeByte(1);
            writeShopTab(out, "Nguyên liệu Đá", tabForgeMats, 170);
        });
    }

    public static void openGuruSoulShop(PlayerAccount p) {
        List<PlayerAccount.ItemInst> tabSouls = Arrays.asList(
            new PlayerAccount.ItemInst(ForgeSystem.SOUL_EXP_GOLD, 1),
            new PlayerAccount.ItemInst(ForgeSystem.SOUL_HP, 1),
            new PlayerAccount.ItemInst(ForgeSystem.SOUL_KI, 1),
            new PlayerAccount.ItemInst(ForgeSystem.SOUL_LEECH, 1),
            new PlayerAccount.ItemInst(ForgeSystem.SOUL_DODGE, 1),
            new PlayerAccount.ItemInst(ForgeSystem.SOUL_REFLECT, 1),
            new PlayerAccount.ItemInst(ForgeSystem.SOUL_DMG, 1)
        );
        final int shopSeqId = 250 + (int) ((System.nanoTime() / 1000L) & 0x7FFF);
        PacketWriter.send(p.conn, 61, out -> {
            out.writeInt(shopSeqId);
            out.writeBoolean(true);
            out.writeByte(1);
            writeShopTab(out, "Linh Hồn Rồng", tabSouls, 174);
        });
    }

    private static int getItemShopPrice(int templateId, int currencyTplId) {
        if (currencyTplId == 174) {
            if (templateId >= 103 && templateId <= 109) return 150;
            return 50;
        }
        if (templateId == ForgeSystem.ITEM_REMOVE_CHARM) return 500_000;
        if (templateId == ForgeSystem.ITEM_PROTECT_STONE) return 3_000_000;
        if (templateId == ForgeSystem.ITEM_AURORA_SHARD) return 25_000;
        if (templateId == ForgeSystem.ITEM_AURORA_STONE) return 300_000;
        if (ForgeSystem.getStoneColor(templateId) >= 0 && ForgeSystem.getStoneLevel(templateId) == 1) return 250_000;
        if (templateId == 189 || templateId == 190 || templateId == 191 || templateId == 224 || templateId == 373 || templateId == 193) return 1_000;
        if (templateId == 192) return 50_000;
        if (templateId == 374) return 500_000;
        if (templateId == 207) return 5_000;
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(templateId);
        if (tpl == null) return 2_000;
        if (tpl.levelReq >= 50) return 500_000;
        if (tpl.levelReq >= 30) return 150_000;
        if (tpl.levelReq >= 20) return 50_000;
        if (tpl.levelReq >= 10) return 15_000;
        return 3_000;
    }

    private static void writeShopTab(java.io.DataOutputStream out, String title, List<PlayerAccount.ItemInst> items, int currencyTplId) throws IOException {
        out.writeUTF(title);
        out.writeByte(items.size());
        for (PlayerAccount.ItemInst it : items) {
            int price = getItemShopPrice(it.templateId, currencyTplId);
            out.writeInt(price);
            out.writeInt(price);
            out.writeBoolean(false);
            out.writeInt(currencyTplId);
            PacketWriter.writeItem(out, it);
        }
    }

    public static void handleShopBuy(PlayerAccount p, int tabIndex, int itemTemplateId, int quantity) {
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(itemTemplateId);
        if (tpl == null) return;
        int qty = Math.max(1, quantity);
        boolean gemTab = (tabIndex == 1 || tabIndex == 2) || (itemTemplateId >= 103 && itemTemplateId <= 109);
        long unitPrice = getItemShopPrice(itemTemplateId, gemTab ? 174 : 170);
        long total = unitPrice * qty;
        if (gemTab) {
            if (p.gem < total) { PacketWriter.sendToast(p.conn, "Không đủ Ngọc!"); return; }
            p.gem -= total;
        } else {
            if (p.gold < total) { PacketWriter.sendToast(p.conn, "Không đủ Vàng!"); return; }
            p.gold -= total;
        }
        PlayerAccount.ItemInst bought = (tpl.type >= 1 && tpl.type <= 6 || tpl.type == 17)
            ? PlayerAccount.createStandardEquipItem(itemTemplateId)
            : new PlayerAccount.ItemInst(itemTemplateId, qty);
        if (p.addItemToBag(bought) < 0) {
            PacketWriter.sendToast(p.conn, "Hành trang đã đầy!");
            return;
        }
        PacketWriter.sendCurrencies(p.conn, p);
        PacketWriter.sendBagItems(p.conn, p);
        PacketWriter.sendItemShortcuts(p.conn, p);
        PacketWriter.sendToast(p.conn, "Đã mua " + tpl.name + "!");
        QuestManager.incrementDaily(p, 3, 1);
        p.save();
    }
}
