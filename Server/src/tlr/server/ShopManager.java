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

    private static List<PlayerAccount.ItemInst> buildClassGearTab(byte classId) {
        List<PlayerAccount.ItemInst> tabClassGear = new ArrayList<>();
        for (DataMain.ItemTemplateDef it : DataMain.ITEMS.values()) {
            if (it.classId == classId && it.type >= 1 && it.type <= 4) {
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
        return tabClassGear;
    }

    static boolean isBaseGemShopItem(int templateId) {
        return ExtendedEquipManager.isGemEquipItem(templateId)
            || TitleWingEquipManager.isShopItemId(templateId)
            || templateId == ForgeSystem.ITEM_PROTECT_STONE
            || templateId == ForgeSystem.ITEM_REMOVE_CHARM
            || templateId == 192
            || templateId == 235
            || templateId == 374
            || PetCardService.isPetCardItem(templateId)
            || CostumeSoulManager.isCostumeSoulId(templateId)
            || templateId == BagExpansionManager.ITEM_BEAN_POUCH;
    }

    public static boolean isGemShopItem(int templateId) {
        boolean baseGem = isBaseGemShopItem(templateId);
        if (!DataMain.studioShopPriceOverrides.isEmpty()) {
            long[] ov = DataMain.studioShopPriceOverrides.get(templateId);
            if (ov != null && ov.length >= 2) {
                if (ov[1] >= 0L && ov[0] < 0L) return true;
                if (ov[0] >= 0L && ov[1] < 0L) return false;
            }
        }
        return baseGem;
    }

    static List<PlayerAccount.ItemInst> buildSupportTab(byte classId, boolean extendedShop) {
        int planetPodId = WorldConfig.isXaydaClass(classId) ? 190 : (WorldConfig.isNamekClass(classId) ? 191 : 189);
        List<PlayerAccount.ItemInst> list = new ArrayList<>(8);
        list.add(new PlayerAccount.ItemInst(planetPodId, 5));
        list.add(new PlayerAccount.ItemInst(193, 5));
        list.add(new PlayerAccount.ItemInst(224, 5));
        if (FeatureFlags.ENABLE_PETS) {
            list.add(new PlayerAccount.ItemInst(373, 5));
        }
        if (FeatureFlags.ENABLE_MYSTERY_CAPSULE) {
            list.add(new PlayerAccount.ItemInst(MysteryCapsuleManager.ITEM_CAPSULE_DETECTOR, 1));
        }
        list.add(new PlayerAccount.ItemInst(192, 1));
        list.add(new PlayerAccount.ItemInst(235, 1));
        return list;
    }

    static List<PlayerAccount.ItemInst> buildSatanPrivilegeTab() {
        List<PlayerAccount.ItemInst> list = new ArrayList<>(4);
        if (FeatureFlags.ENABLE_PETS) list.add(new PlayerAccount.ItemInst(374, 1));
        if (FeatureFlags.ENABLE_COSTUME_SOUL) {
            list.add(new PlayerAccount.ItemInst(CostumeSoulManager.ITEM_MASTER_SOUL, 1));
            list.add(new PlayerAccount.ItemInst(CostumeSoulManager.ITEM_PET_SOUL, 1));
        }
        if (FeatureFlags.ENABLE_BAG_EXPANSION) list.add(new PlayerAccount.ItemInst(BagExpansionManager.ITEM_BEAN_POUCH, 1));
        return list;
    }

    private static int nextShopSeqId(int base) {
        return base + (int) ((System.nanoTime() / 1000L) & 0x7FFF);
    }

    /** Cửa hàng 3 Hành tinh (Bunma / Dende / Appule): Trang bị (Vàng), Vật phẩm & Đồ Đệ tử (nếu ở #4/#5/#6). */
    public static void openClassShop(PlayerAccount p) {
        List<PlayerAccount.ItemInst> tabClassGear = buildClassGearTab(p.classId);
        List<PlayerAccount.ItemInst> tabBasicSupport = buildSupportTab(p.classId, false);
        int petNpcId = (p.lastNpcId == 4 || p.lastNpcId == 5 || p.lastNpcId == 6) ? p.lastNpcId
            : (p.mapId == 8 ? 4 : (p.mapId == 3 ? 5 : (p.mapId == 13 ? 6 : -1)));
        List<PlayerAccount.ItemInst> tabPetGear = FeatureFlags.ENABLE_PETS
            ? PetGearTierManager.buildShopTabForNpc(petNpcId) : Collections.emptyList();
        final int shopSeqId = nextShopSeqId(1100);
        PacketWriter.send(p.conn, 61, out -> {
            out.writeInt(shopSeqId);
            out.writeBoolean(true);
            out.writeByte(tabPetGear.isEmpty() ? 2 : 3);
            writeShopTab(out, "Trang bị", tabClassGear, 170);
            writeShopTab(out, "Vật phẩm", tabBasicSupport, 170);
            if (!tabPetGear.isEmpty()) writeShopTab(out, "Đồ Đệ tử", tabPetGear, 170);
        });
    }

    /** Cửa hàng Làng Jingle tại NPC Suno (#36, map #54): bán Áo khoác mùa đông đúng hệ (#432..#436, 500,000 Vàng). */
    public static void openJingleColdShop(PlayerAccount p) {
        int coatId = ExtendedEquipManager.getWinterCoatIdForClass(p.classId);
        List<PlayerAccount.ItemInst> tabColdCoats = Collections.singletonList(PlayerAccount.createStandardEquipItem(coatId));
        List<PlayerAccount.ItemInst> tabClassGear = buildClassGearTab(p.classId);
        List<PlayerAccount.ItemInst> tabBasicSupport = buildSupportTab(p.classId, false);
        final int shopSeqId = nextShopSeqId(1125);
        PacketWriter.send(p.conn, 61, out -> {
            out.writeInt(shopSeqId);
            out.writeBoolean(true);
            out.writeByte(3);
            writeShopTab(out, "Áo khoác mùa đông", tabColdCoats, 170);
            writeShopTab(out, "Trang bị", tabClassGear, 170);
            writeShopTab(out, "Vật phẩm", tabBasicSupport, 170);
        });
    }

    /** Cửa hàng Mr. Satan (#25 tại Đảo Kame): Cải trang, Phụ kiện (Ngọc), Giáp LT (Vàng) & Đặc quyền (#374 Potara). */
    public static void openSatanShop(PlayerAccount p) {
        List<PlayerAccount.ItemInst> tabTrainingArmor = Arrays.asList(
            TrainingArmorManager.createNewTrainingArmor(TrainingArmorManager.ITEM_TIER1_10PCT, 0), // #219 Tạ đeo tay (10%)
            TrainingArmorManager.createNewTrainingArmor(TrainingArmorManager.ITEM_TIER2_20PCT, 0), // #221 Mai rùa (20%)
            TrainingArmorManager.createNewTrainingArmor(TrainingArmorManager.ITEM_TIER3_30PCT, 0)  // #220 Giáp luyện tập (30%)
        );
        final int shopSeqId = nextShopSeqId(1150);
        if (FeatureFlags.STRICT_4_EQUIP_SLOTS) {
            PacketWriter.send(p.conn, 61, out -> {
                out.writeInt(shopSeqId);
                out.writeBoolean(true);
                out.writeByte(1);
                writeShopTab(out, "Giáp LT", tabTrainingArmor, 170);
            });
            return;
        }

        List<PlayerAccount.ItemInst> tabCostumes = ExtendedEquipManager.buildShopCostumes();
        List<PlayerAccount.ItemInst> tabAccessories = ExtendedEquipManager.buildShopMountsAndAccs();
        List<PlayerAccount.ItemInst> tabTitlesWings = FeatureFlags.ENABLE_TITLES_WINGS
            ? TitleWingEquipManager.buildShopItems()
            : Collections.emptyList();
        List<PlayerAccount.ItemInst> tabPrivilege = buildSatanPrivilegeTab();
        List<PlayerAccount.ItemInst> tabPetCards = FeatureFlags.ENABLE_PETS ? PetCardService.buildSatanPetCardTab() : Collections.emptyList();
        int tabCount = (tabCostumes.isEmpty() ? 0 : 1) + 2 + (tabTitlesWings.isEmpty() ? 0 : 1) + (tabPrivilege.isEmpty() ? 0 : 1) + (tabPetCards.isEmpty() ? 0 : 1);
        PacketWriter.send(p.conn, 61, out -> {
            out.writeInt(shopSeqId);
            out.writeBoolean(true);
            out.writeByte(tabCount);
            if (!tabCostumes.isEmpty()) writeShopTab(out, "Cải trang", tabCostumes, 174);
            writeShopTab(out, "Phụ kiện", tabAccessories, 174);
            if (!tabTitlesWings.isEmpty()) writeShopTab(out, "Pet & Đeo lưng", tabTitlesWings, 174);
            writeShopTab(out, "Giáp LT", tabTrainingArmor, 170);
            if (!tabPrivilege.isEmpty()) writeShopTab(out, "Đặc quyền", tabPrivilege, 174);
            if (!tabPetCards.isEmpty()) writeShopTab(out, "Đệ Tử", tabPetCards, 174);
        });
    }

    /** Cửa hàng Bà Hạt Mít (#10): CHỈ bán Bùa gỡ đá khảm (#448 - 15 Ngọc) và Đá bảo vệ (#239 - 25 Ngọc); đá & nguyên liệu chỉ rớt từ quái! */
    public static void openBabaForgeShop(PlayerAccount p) {
        List<PlayerAccount.ItemInst> tabForgeMats = Arrays.asList(
            new PlayerAccount.ItemInst(ForgeSystem.ITEM_REMOVE_CHARM, 1),   // #448 Bùa gỡ đá khảm (15 Ngọc)
            new PlayerAccount.ItemInst(ForgeSystem.ITEM_PROTECT_STONE, 1)   // #239 Đá bảo vệ (25 Ngọc)
        );
        final int shopSeqId = nextShopSeqId(1200);
        PacketWriter.send(p.conn, 61, out -> {
            out.writeInt(shopSeqId);
            out.writeBoolean(true);
            out.writeByte(1);
            writeShopTab(out, "Bảo vệ và Gỡ đá", tabForgeMats, 174);
        });
    }

    /** Cửa hàng Uron tại #79 Siêu Thị: Sách Kỹ Năng & Vật Phẩm Hỗ Trợ (Đợt 1; Đợt 2 nâng cấp full Sách NRO từng cấp). */
    public static void openUronSupportShop(PlayerAccount p) {
        List<PlayerAccount.ItemInst> tabSupport = buildSupportTab(p.classId, true);
        final int shopSeqId = nextShopSeqId(1210);
        PacketWriter.send(p.conn, 61, out -> {
            out.writeInt(shopSeqId);
            out.writeBoolean(true);
            out.writeByte(1);
            writeShopTab(out, "Sách và Hỗ trợ", tabSupport, 170);
        });
    }

    static long getBaseItemShopPrice(int templateId, int currencyTplId) {
        if (currencyTplId == 174) {
            if (templateId == BagExpansionManager.ITEM_BEAN_POUCH) return BagExpansionManager.BEAN_POUCH_GEM_PRICE;
            if (PetCardService.isPetCardItem(templateId)) return PetCardService.getPetCardGemPrice(templateId);
            if (CostumeSoulManager.isCostumeSoulId(templateId)) return CostumeSoulManager.SOUL_SHOP_GEM_PRICE;
            if (TitleWingEquipManager.isShopItemId(templateId)) {
                return TitleWingEquipManager.getGemPrice(templateId);
            }
            return ExtendedEquipManager.getShopGemPrice(templateId);
        }
        if (ExtendedEquipManager.isWinterCoatId(templateId)) {
            return ExtendedEquipManager.WINTER_COAT_GOLD_PRICE;
        }
        if (TrainingArmorManager.isTrainingArmorId(templateId)) {
            return TrainingArmorManager.getShopGoldPrice(templateId);
        }
        if (templateId == 189 || templateId == 190 || templateId == 191 || templateId == 224) return 2_000L;
        if (templateId == 193 || templateId == 373) return 1_000L;
        if (templateId == MysteryCapsuleManager.ITEM_CAPSULE_DETECTOR) return MysteryCapsuleManager.DETECTOR_SHOP_GOLD_PRICE;
        if (PetGearTierManager.isPetDedicatedEquip(templateId)) return PetGearTierManager.SHOP_PRICE_GOLD;
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(templateId);
        if (tpl == null) return 3_000L;
        if (tpl.levelReq >= 50) return 1_000_000L;
        if (tpl.levelReq >= 30) return 250_000L;
        if (tpl.levelReq >= 20) return 80_000L;
        if (tpl.levelReq >= 10) return 20_000L;
        return 3_000L;
    }

    public static int getItemShopPrice(int templateId, int currencyTplId) {
        long basePrice = getBaseItemShopPrice(templateId, currencyTplId);
        if (!DataMain.studioShopPriceOverrides.isEmpty()) {
            long[] ov = DataMain.studioShopPriceOverrides.get(templateId);
            if (ov != null && ov.length >= 2) {
                long ovPrice = (currencyTplId == 174) ? ov[1] : ov[0];
                if (ovPrice >= 0L) return (int) Math.min(Integer.MAX_VALUE, ovPrice);
            }
        }
        return (int) Math.min(Integer.MAX_VALUE, basePrice);
    }

    private static void writeShopTab(java.io.DataOutputStream out, String title, List<PlayerAccount.ItemInst> items, int currencyTplId) throws IOException {
        out.writeUTF(title);
        out.writeByte(items.size());
        for (PlayerAccount.ItemInst it : items) {
            int itemCurrency = isGemShopItem(it.templateId) ? 174 : 170;
            int price = getItemShopPrice(it.templateId, itemCurrency);
            out.writeInt(price);
            out.writeInt(price);
            out.writeBoolean(false);
            out.writeInt(itemCurrency);
            PacketWriter.writeItem(out, it);
        }
    }

    public static boolean isPurchasableInShop(PlayerAccount p, int itemTemplateId) {
        if (p == null || TitleWingEquipManager.isBlockedJunkItem(itemTemplateId)
                || CharmShopManager.isCharmItemId(itemTemplateId)) return false;
        if ((itemTemplateId == 373 || itemTemplateId == 374) && !FeatureFlags.ENABLE_PETS) return false;
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(itemTemplateId);
        if (tpl == null) return false;
        if (PetGearTierManager.isPetDedicatedEquip(itemTemplateId)) {
            return PetGearTierManager.canBuyPetGearAtShop(p, tpl.classId);
        }
        if (tpl.type >= 1 && tpl.type <= 4 && tpl.classId > 0 && tpl.classId == p.classId) {
            return true;
        }
        if (itemTemplateId == 192 || itemTemplateId == 235) {
            return true;
        }
        if (TitleWingEquipManager.isShopItemId(itemTemplateId)) {
            return FeatureFlags.ENABLE_TITLES_WINGS && !FeatureFlags.STRICT_4_EQUIP_SLOTS
                && TitleWingEquipManager.isSatanShopMap(p.mapId);
        }
        if (itemTemplateId == 374 && FeatureFlags.ENABLE_PETS) {
            return TitleWingEquipManager.isSatanShopMap(p.mapId) && !FeatureFlags.STRICT_4_EQUIP_SLOTS;
        }
        if (PetCardService.isPetCardItem(itemTemplateId)) {
            return FeatureFlags.ENABLE_PETS && !FeatureFlags.STRICT_4_EQUIP_SLOTS && TitleWingEquipManager.isSatanShopMap(p.mapId);
        }
        if (CostumeSoulManager.isCostumeSoulId(itemTemplateId)) {
            return FeatureFlags.ENABLE_COSTUME_SOUL && !FeatureFlags.STRICT_4_EQUIP_SLOTS
                && TitleWingEquipManager.isSatanShopMap(p.mapId);
        }
        if (itemTemplateId == BagExpansionManager.ITEM_BEAN_POUCH) {
            return FeatureFlags.ENABLE_BAG_EXPANSION && !FeatureFlags.STRICT_4_EQUIP_SLOTS
                && TitleWingEquipManager.isSatanShopMap(p.mapId);
        }
        for (PlayerAccount.ItemInst it : buildSupportTab(p.classId, !FeatureFlags.STRICT_4_EQUIP_SLOTS)) {
            if (it.templateId == itemTemplateId) return true;
        }
        if (!FeatureFlags.STRICT_4_EQUIP_SLOTS) {
            if (TitleWingEquipManager.isSatanShopMap(p.mapId)) {
                for (PlayerAccount.ItemInst it : ExtendedEquipManager.buildShopCostumes()) {
                    if (it.templateId == itemTemplateId) return true;
                }
                for (PlayerAccount.ItemInst it : ExtendedEquipManager.buildShopMountsAndAccs()) {
                    if (it.templateId == itemTemplateId) return true;
                }
            }
            if (p.mapId == 54 && itemTemplateId == ExtendedEquipManager.getWinterCoatIdForClass(p.classId)) {
                return true;
            }
        }
        if (FeatureFlags.ENABLE_FORGE) {
            boolean isSatanArmor = itemTemplateId == TrainingArmorManager.ITEM_TIER1_10PCT
                || itemTemplateId == TrainingArmorManager.ITEM_TIER2_20PCT
                || itemTemplateId == TrainingArmorManager.ITEM_TIER3_30PCT;
            if ((isSatanArmor && TitleWingEquipManager.isSatanShopMap(p.mapId))
                    || itemTemplateId == ForgeSystem.ITEM_REMOVE_CHARM
                    || itemTemplateId == ForgeSystem.ITEM_PROTECT_STONE) {
                return true;
            }
        }
        return false;
    }

    public static void handleShopBuy(PlayerAccount p, int tabIndex, int itemTemplateId, int quantity) {
        if (p == null || PlayerTradeManager.rejectIfTrading(p)) return;
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(itemTemplateId);
        if (tpl == null) return;
        if (CharmShopManager.isCharmItemId(itemTemplateId)) {
            PacketWriter.sendToast(p.conn, "Bùa chỉ bán trong Cửa hàng bùa tại Bà Hạt Mít!");
            return;
        }
        // Cấm mua bán các loại Đá rớt từ quái (#101, #102, Đá Ngũ Sắc), Linh Hồn Rồng (#103..#109) và đá rác cũ!
        if (TitleWingEquipManager.isBlockedJunkItem(itemTemplateId)
                || ForgeConfig.isDeprecatedJunkForgeItem(itemTemplateId)
                || PetGearTierManager.isPetUpgradeStone(itemTemplateId)
                || itemTemplateId == ForgeConfig.ITEM_AURORA_SHARD
                || itemTemplateId == ForgeConfig.ITEM_AURORA_STONE
                || itemTemplateId == CostumeSoulManager.ITEM_SOUL_STONE
                || ForgeConfig.getStoneColor(itemTemplateId) >= 0
                || (itemTemplateId >= 103 && itemTemplateId <= 109)) {
            PacketWriter.sendToast(p.conn, "Vật phẩm này không bán trong cửa hàng - hãy săn Quái hoặc Boss để thu thập!");
            return;
        }
        if ((itemTemplateId == 373 || itemTemplateId == 374 || PetCardService.isPetCardItem(itemTemplateId)) && !FeatureFlags.ENABLE_PETS) {
            PacketWriter.sendToast(p.conn, "Tính năng Đệ tử / Bông tai Potara hiện chưa mở!");
            return;
        }
        if (ExtendedEquipManager.isBrolyCostumeId(itemTemplateId) && !FeatureFlags.ENABLE_BROLY_BOSSES) {
            PacketWriter.sendToast(p.conn, "Cải trang Broly hiện đang tạm khóa!");
            return;
        }
        if (ExtendedEquipManager.isGemEquipItem(itemTemplateId) && FeatureFlags.STRICT_4_EQUIP_SLOTS) {
            PacketWriter.sendToast(p.conn, "Cửa hàng Trang bị mở rộng hiện chưa mở!");
            return;
        }
        if (TitleWingEquipManager.isAllowedTemplateId(itemTemplateId) && !TitleWingEquipManager.isShopItemId(itemTemplateId)) {
            PacketWriter.sendToast(p.conn, "Danh hiệu này chỉ nhận qua thưởng Top BXH, không bán trong cửa hàng!");
            return;
        }
        if (!isPurchasableInShop(p, itemTemplateId)) {
            PacketWriter.sendToast(p.conn, "Vật phẩm này không bán trong cửa hàng!");
            return;
        }
        boolean isTitleWing = TitleWingEquipManager.isShopItemId(itemTemplateId);
        if (isTitleWing && !FeatureFlags.ENABLE_TITLES_WINGS) {
            PacketWriter.sendToast(p.conn, "Cửa hàng Pet & Đeo lưng hiện chưa mở!");
            return;
        }
        boolean isTrainingArmor = TrainingArmorManager.isTrainingArmorId(itemTemplateId);
        boolean isWinterCoat = ExtendedEquipManager.isWinterCoatId(itemTemplateId);
        boolean isSingleEquip = isTrainingArmor || isWinterCoat || isTitleWing || (tpl.type >= 1 && tpl.type <= 6) || tpl.type == 17
            || tpl.type == 34 || itemTemplateId == 192 || itemTemplateId == 374;
        int qty = (isSingleEquip || itemTemplateId == BagExpansionManager.ITEM_BEAN_POUCH) ? 1 : Math.max(1, Math.min(9999, quantity));
        boolean gemTab = isGemShopItem(itemTemplateId);
        long unitPrice = getItemShopPrice(itemTemplateId, gemTab ? 174 : 170);
        long total = unitPrice * qty;
        PlayerAccount.ItemInst bought = isTrainingArmor
            ? TrainingArmorManager.createNewTrainingArmor(itemTemplateId, 0)
            : (PetGearTierManager.isPetDedicatedEquip(itemTemplateId)
                ? PetGearTierManager.createShopPetEquip(itemTemplateId)
                : (isSingleEquip ? PlayerAccount.createStandardEquipItem(itemTemplateId) : new PlayerAccount.ItemInst(itemTemplateId, qty)));
        if (CostumeSoulManager.isCostumeSoulId(itemTemplateId)) bought.locked = true;
        String failToast = null;
        synchronized (p) {
            if (BagExpansionManager.rejectDuplicateBeanPouchBuy(p.conn, p, itemTemplateId)) return;
            if (gemTab ? p.gem < total : p.gold < total) failToast = gemTab ? "Không đủ Ngọc!" : "Không đủ Vàng!";
            else if (p.addItemToBag(bought) < 0) failToast = "Hành trang đã đầy!";
            else if (gemTab) p.gem -= total;
            else p.gold -= total;
        }
        if (failToast != null) { PacketWriter.sendToast(p.conn, failToast); return; }
        PacketWriter.sendCurrencies(p.conn, p);
        PacketWriter.sendBagItems(p.conn, p);
        PacketWriter.sendItemShortcuts(p.conn, p);
        PacketWriter.sendToast(p.conn, "Đã mua " + tpl.name + "!");
        QuestManager.incrementDaily(p, 3, 1);
        p.save();
    }

    public static void handleShopSell(PlayerAccount p, int slotIdx, byte container) {
        EconomyFlightHelper.handleShopSell(p, slotIdx, container);
    }
}
