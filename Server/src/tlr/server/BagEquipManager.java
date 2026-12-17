package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

import static tlr.server.GameWorld.*;
import static tlr.server.CombatDamageEngine.*;

/**
 * Quản lý Hành Trang, Rương Đồ, Gán Phím Tắt & Mặc / Tháo 4 Món Trang Bị Cơ Bản (Áo, Quần, Găng, Giày).
 */
public final class BagEquipManager {
    private BagEquipManager() {}

    // === INVENTORY & EQUIPMENT ACTIONS (cmd=41) ===
    public static void handleInventoryAction(PlayerAccount p, byte sub, int idx1, int idx2) {
        if (p == null) return;
        if (sub != 9 && PlayerTradeManager.rejectIfTrading(p)) return;
        ZoneInstance z = getZone(p.mapId, p.zoneId);
        switch (sub) {
            case 0: { // Equip from Bag[idx1]
                long nowMs = System.currentTimeMillis();
                boolean expiredInBag = false, wasFrozen = false, advanceTut = false;
                int bodySlot = -1, mountId = 0;
                String failToast = null;
                synchronized (p) {
                    if (idx1 < 0 || idx1 >= p.bagItems.length || p.bagItems[idx1] == null) return;
                    PlayerAccount.ItemInst item = p.bagItems[idx1];
                    if (RankingTitleRewardManager.isExpired(item, nowMs)) {
                        expiredInBag = true;
                    } else {
                        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(item.templateId);
                        if (tpl == null) return;
                        if (PetGearTierManager.isPetDedicatedEquip(item.templateId) || tpl.classId > 5) {
                            failToast = "Trang bị này dành riêng cho Đệ tử " + PetGearTierManager.speciesNameForGearClass(tpl.classId) + ", Nhân vật không thể mặc!";
                        } else if (tpl.classId > 0 && tpl.classId <= 5 && tpl.classId != p.classId) {
                            DataMain.CharClassDef reqCls = DataMain.CLASSES.get(tpl.classId);
                            failToast = "Trang bị này dành riêng cho " + (reqCls != null ? reqCls.name : ("Hệ " + tpl.classId)) + "!";
                        } else if (p.level < tpl.levelReq) {
                            failToast = "Yêu cầu đạt Cấp " + tpl.levelReq + " để mặc!";
                        } else if (TitleWingEquipManager.isBlockedJunkItem(item.templateId)) {
                            failToast = "Vật phẩm này không thể sử dụng!";
                        } else {
                            int rawSlot = resolveRawEquipSlot(tpl.type);
                            if (rawSlot == CostumeSoulManager.SLOT_COSTUME_SOUL) {
                                if (!FeatureFlags.ENABLE_COSTUME_SOUL) failToast = "Ô trang bị này hiện chưa mở!";
                                else if (item.templateId == CostumeSoulManager.ITEM_PET_SOUL) failToast = "Linh hồn cải trang đệ tử chỉ dùng cho Đệ tử!";
                                else if (!CostumeSoulManager.isMasterCostumeSoul(item)) failToast = "Vật phẩm này không hợp lệ!";
                                else bodySlot = CostumeSoulManager.SLOT_COSTUME_SOUL;
                            } else if (rawSlot >= FeatureFlags.ACTIVE_EQUIP_SLOTS && !TitleWingEquipManager.isSupportedSlot(rawSlot)) {
                                failToast = "Ô trang bị này hiện chưa mở!";
                            } else if (TitleWingEquipManager.isSupportedSlot(rawSlot) && !TitleWingEquipManager.isAllowedTemplateId(item.templateId)) {
                                failToast = "Vật phẩm này không hợp lệ!";
                            } else {
                                bodySlot = resolveEquipSlot(tpl.type);
                            }
                            if (failToast == null && bodySlot >= 0 && bodySlot < p.bodyItems.length) {
                                wasFrozen = ExtendedEquipManager.isColdDebuffActive(p);
                                PlayerAccount.ItemInst old = p.bodyItems[bodySlot];
                                p.bodyItems[bodySlot] = item;
                                p.bagItems[idx1] = old;
                                if (bodySlot == TrainingArmorManager.BODY_SLOT_TRAINING_ARMOR) {
                                    TrainingArmorManager.onEquipTrainingArmor(p);
                                }
                                p.recalcStats(false);
                                mountId = p.getMountTemplateId();
                                advanceTut = FeatureFlags.ENABLE_STORY_QUESTS && p.mainQuestId == 3
                                    && p.mainQuestStep >= 1 && p.mainQuestStep <= 3 && bodySlot == 0;
                            }
                        }
                    }
                }
                if (expiredInBag) {
                    boolean purged = RankingTitleRewardManager.purgeExpiredItems(p, nowMs, true);
                    if (!purged) PacketWriter.sendToast(p.conn, "Vật phẩm đã hết hạn sử dụng!");
                    return;
                }
                if (failToast != null) { PacketWriter.sendToast(p.conn, failToast); return; }
                if (bodySlot < 0 || bodySlot >= p.bodyItems.length) {
                    ItemUseManager.useConsumable(p, idx1, 1);
                    return;
                }
                syncAfterEquipSlotChange(p, z, bodySlot, wasFrozen, mountId, false);
                if (advanceTut) advanceTutorialEquipQuest(p, true);
                p.save();
                break;
            }
            case 1: { // Unequip from Body[idx1]
                boolean bagFull = false, wasFrozen = false, forcedLand = false;
                int mountId = 0;
                synchronized (p) {
                    if (idx1 < 0 || idx1 >= p.bodyItems.length || p.bodyItems[idx1] == null) return;
                    PlayerAccount.ItemInst unequipped = p.bodyItems[idx1];
                    if (p.addItemToBag(unequipped) < 0) {
                        bagFull = true;
                    } else {
                        wasFrozen = ExtendedEquipManager.isColdDebuffActive(p);
                        boolean wasFreeFlight = ExtendedEquipManager.isFreeFlightMount(p);
                        p.bodyItems[idx1] = null;
                        if (idx1 == TrainingArmorManager.BODY_SLOT_TRAINING_ARMOR) {
                            TrainingArmorManager.onUnequipTrainingArmor(p, unequipped);
                        }
                        forcedLand = wasFreeFlight && !ExtendedEquipManager.isFreeFlightMount(p) && p.isFlying && p.mp <= 0;
                        if (forcedLand) p.isFlying = false;
                        p.recalcStats(false);
                        mountId = p.getMountTemplateId();
                    }
                }
                if (bagFull) { PacketWriter.sendToast(p.conn, "Hành trang đã đầy!"); return; }
                syncAfterEquipSlotChange(p, z, idx1, wasFrozen, mountId, forcedLand);
                p.save();
                break;
            }
            case 2: {
                ItemUseManager.useConsumable(p, idx1, Math.max(1, idx2));
                break;
            }
            case 3: {
                synchronized (p) {
                    if (idx1 >= 0 && idx1 < p.bagItems.length) {
                        if (PetManager.rejectIfLastPotaraInFusion(p, p.bagItems[idx1])) break;
                        if (CostumeSoulManager.rejectIfHasEmbeddedCostumes(p, p.bagItems[idx1], "vứt bỏ")) break;
                        int removedTplId = p.bagItems[idx1] != null ? p.bagItems[idx1].templateId : -1;
                        boolean wasArmor = removedTplId > 0 && TrainingArmorManager.isTrainingArmorId(removedTplId);
                        TrainingArmorManager.onRemoveFromActiveBag(p.bagItems[idx1]);
                        p.bagItems[idx1] = null;
                        if (wasArmor) {
                            p.recalcStats(false);
                            PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
                        }
                        PacketWriter.sendBagItems(p.conn, p);
                        if (FeatureFlags.ENABLE_STORY_QUESTS && removedTplId > 0) QuestManager.syncCollectQuestProgress(p, removedTplId);
                        p.save();
                    }
                }
                break;
            }
            case 4:
            case 5: { // "Sắp xếp" button in Bag (sub=4) / Box (sub=5)!
                synchronized (p) {
                    PlayerAccount.ItemInst[] target = (sub == 5) ? p.boxItems : p.bagItems;
                    List<PlayerAccount.ItemInst> compact = new ArrayList<>();
                    for (PlayerAccount.ItemInst it : target) if (it != null) compact.add(it);
                    Arrays.fill(target, null);
                    for (int i = 0; i < compact.size(); i++) target[i] = compact.get(i);
                    p.save();
                }
                PacketWriter.sendBagItems(p.conn, p);
                PacketWriter.sendBoxItems(p.conn, p);
                PacketWriter.sendItemShortcuts(p.conn, p);
                if (sub == 4 && FeatureFlags.ENABLE_COSTUME_SOUL) CostumeSoulManager.onBagSorted(p);
                break;
            }
            case 6: { // Bag -> Box
                boolean moved = false, wasArmor = false, clearedZero = false, isBean = false;
                String beanToast = null;
                synchronized (p) {
                    if (idx1 < 0 || idx1 >= p.bagItems.length || p.bagItems[idx1] == null) return;
                    if (PetManager.rejectIfLastPotaraInFusion(p, p.bagItems[idx1])) break;
                    PlayerAccount.ItemInst src = p.bagItems[idx1];
                    int movedTplId = src.templateId;
                    DataMain.ItemTemplateDef movedTpl = DataMain.ITEMS.get(movedTplId);
                    if (src.quantity <= 0) {
                        p.bagItems[idx1] = null;
                        p.save();
                        clearedZero = true;
                    } else if (movedTpl != null && movedTpl.type == 14) {
                        isBean = true;
                        int boxSpace = Math.max(0, MagicTreeManager.MAX_BEANS_IN_BOX - MagicTreeManager.countBeans(p.boxItems));
                        if (boxSpace <= 0) {
                            beanToast = "Rương đậu đã đầy (tối đa " + MagicTreeManager.MAX_BEANS_IN_BOX + " viên)!";
                        } else {
                            int origQty = src.quantity;
                            int moveQty = Math.min(origQty, boxSpace);
                            if (MagicTreeManager.tryAddBeansToArray(p.boxItems, movedTplId, moveQty)) {
                                src.quantity = origQty - moveQty;
                                if (src.quantity <= 0) p.bagItems[idx1] = null;
                                if (FeatureFlags.ENABLE_STORY_QUESTS) QuestManager.syncCollectQuestProgress(p, movedTplId);
                                p.save();
                                moved = true;
                                if (moveQty < origQty) {
                                    beanToast = "Đã cất " + moveQty + " Đậu thần vào Rương (tối đa " + MagicTreeManager.MAX_BEANS_IN_BOX + " viên)!";
                                }
                            }
                        }
                    } else {
                        for (int i = 0; i < p.boxItems.length; i++) {
                            if (p.boxItems[i] == null) {
                                wasArmor = TrainingArmorManager.isTrainingArmorId(movedTplId);
                                TrainingArmorManager.onRemoveFromActiveBag(src);
                                p.boxItems[i] = src;
                                p.bagItems[idx1] = null;
                                if (wasArmor) p.recalcStats(false);
                                if (FeatureFlags.ENABLE_STORY_QUESTS) QuestManager.syncCollectQuestProgress(p, movedTplId);
                                p.save();
                                moved = true;
                                break;
                            }
                        }
                    }
                }
                if (clearedZero) {
                    PacketWriter.sendBagItems(p.conn, p);
                    PacketWriter.sendItemShortcuts(p.conn, p);
                    break;
                }
                if (moved) {
                    if (wasArmor) PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
                    PacketWriter.sendBagItems(p.conn, p);
                    PacketWriter.sendBoxItems(p.conn, p);
                    if (isBean) PacketWriter.sendItemShortcuts(p.conn, p);
                    if (beanToast != null) PacketWriter.sendToast(p.conn, beanToast);
                    return;
                }
                PacketWriter.sendToast(p.conn, beanToast != null ? beanToast : "Rương đồ đã đầy!");
                break;
            }
            case 7: { // Box -> Bag
                boolean moved = false, wasArmor = false, tutAdvance = false, tutShirt = false, clearedZero = false, isBean = false;
                String beanToast = null;
                synchronized (p) {
                    if (idx1 < 0 || idx1 >= p.boxItems.length || p.boxItems[idx1] == null) return;
                    PlayerAccount.ItemInst src = p.boxItems[idx1];
                    int movedTplId = src.templateId;
                    DataMain.ItemTemplateDef movedTpl = DataMain.ITEMS.get(movedTplId);
                    if (src.quantity <= 0) {
                        p.boxItems[idx1] = null;
                        p.save();
                        clearedZero = true;
                    } else if (movedTpl != null && movedTpl.type == 14) {
                        isBean = true;
                        int maxBagBeans = BagExpansionManager.getMaxBeansInBag(p);
                        int bagSpace = Math.max(0, maxBagBeans - MagicTreeManager.countBeans(p.bagItems));
                        if (bagSpace <= 0) {
                            beanToast = "Hành trang đã đạt tối đa " + maxBagBeans + " Đậu thần!";
                        } else {
                            int origQty = src.quantity;
                            int moveQty = Math.min(origQty, bagSpace);
                            if (MagicTreeManager.tryAddBeansToArray(p.bagItems, movedTplId, moveQty)) {
                                src.quantity = origQty - moveQty;
                                if (src.quantity <= 0) p.boxItems[idx1] = null;
                                if (FeatureFlags.ENABLE_STORY_QUESTS) QuestManager.syncCollectQuestProgress(p, movedTplId);
                                p.save();
                                moved = true;
                                if (moveQty < origQty) {
                                    beanToast = "Đã lấy " + moveQty + " Đậu thần vào Hành trang (tối đa " + maxBagBeans + " viên)!";
                                }
                            }
                        }
                    } else {
                        wasArmor = TrainingArmorManager.isTrainingArmorId(movedTplId);
                        if (p.addItemToBag(src) >= 0) {
                            TrainingArmorManager.onRemoveFromActiveBag(src);
                            p.boxItems[idx1] = null;
                            if (wasArmor) p.recalcStats(false);
                            if (FeatureFlags.ENABLE_STORY_QUESTS && p.mainQuestId == 3
                                    && (p.mainQuestStep == 1 || p.mainQuestStep == 2)) {
                                boolean tookEquip = movedTpl != null && movedTpl.type >= 1 && movedTpl.type <= 4;
                                if (tookEquip || !hasBoxEquipType(p.boxItems, 1)) {
                                    tutAdvance = true;
                                    tutShirt = p.bodyItems[0] != null;
                                }
                            }
                            if (FeatureFlags.ENABLE_STORY_QUESTS) QuestManager.syncCollectQuestProgress(p, movedTplId);
                            p.save();
                            moved = true;
                        }
                    }
                }
                if (clearedZero) {
                    PacketWriter.sendBoxItems(p.conn, p);
                    break;
                }
                if (moved) {
                    if (wasArmor) PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
                    PacketWriter.sendBagItems(p.conn, p);
                    PacketWriter.sendBoxItems(p.conn, p);
                    if (isBean) PacketWriter.sendItemShortcuts(p.conn, p);
                    if (beanToast != null) PacketWriter.sendToast(p.conn, beanToast);
                    if (tutAdvance) advanceTutorialEquipQuest(p, tutShirt);
                } else {
                    PacketWriter.sendToast(p.conn, beanToast != null ? beanToast : "Hành trang đã đầy!");
                }
                break;
            }
            case 8: { // Quick eat Magic Bean (Space key!)
                for (int i = 0; i < p.bagItems.length; i++) {
                    if (p.bagItems[i] != null) {
                        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(p.bagItems[i].templateId);
                        if (tpl != null && tpl.type == 14) {
                            ItemUseManager.useConsumable(p, i, 1);
                            return;
                        }
                    }
                }
                PacketWriter.sendToast(p.conn, "Đã hết Đậu thần!");
                break;
            }
            case 9: { // Bind Bag[idx1] to shortcut slot idx2
                if (idx2 >= 0 && idx2 < 3) {
                    p.itemShortcuts[idx2] = idx1;
                    PacketWriter.sendItemShortcuts(p.conn, p);
                    if (FeatureFlags.ENABLE_STORY_QUESTS && p.mainQuestId == 1 && p.mainQuestStep == 3) {
                        p.mainQuestStep = 4;
                        p.mainQuestProgress = 0;
                        PacketWriter.sendMainQuest(p.conn, p);
                    }
                    p.save();
                }
                break;
            }
            case 10: { // Use shortcut
                int bagIdx = idx1;
                if (idx1 >= 0 && idx1 < 3 && p.itemShortcuts[idx1] >= 0 && (bagIdx >= p.bagItems.length || p.bagItems[bagIdx] == null)) {
                    bagIdx = p.itemShortcuts[idx1];
                }
                ItemUseManager.useConsumable(p, bagIdx, 1);
                break;
            }
            case 11: { // Đã xóa hoàn toàn cơ chế Khóa đồ — mọi vật phẩm luôn ở trạng thái tự do (locked = false)!
                if (idx1 >= 0 && idx1 < p.bagItems.length && p.bagItems[idx1] != null) {
                    p.bagItems[idx1].locked = false;
                    PacketWriter.sendBagItems(p.conn, p);
                }
                break;
            }
            case 12: { // "T.bị đệ tử" (adz.q(bagIdx) -> cmd=41 sub=12)!
                if (!FeatureFlags.ENABLE_PETS) {
                    PacketWriter.sendToast(p.conn, "Tính năng Đệ tử hiện chưa mở!");
                    break;
                }
                PetManager.handleEquipPetItem(p, idx1);
                break;
            }
            case 13: { // "Tháo bỏ" from Pet body (adz.r(petBodySlot) -> cmd=41 sub=13)!
                if (!FeatureFlags.ENABLE_PETS) {
                    break;
                }
                PetManager.handleUnequipPetItem(p, idx1);
                break;
            }
        }
    }

    private static void syncAfterEquipSlotChange(PlayerAccount p, ZoneInstance z, int slot, boolean wasFrozen, int mountId, boolean forcedLand) {
        PacketWriter.sendBodyItems(p.conn, p);
        PacketWriter.sendBagItems(p.conn, p);
        PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
        ExtendedEquipManager.onEquipOrUnequipColdCheck(p, wasFrozen);
        if (z != null) {
            broadcastAppearance(z, p);
            z.broadcast(79, out -> { out.writeByte(4); out.writeInt(p.playerId); out.writeInt(mountId); });
            if (forcedLand) z.broadcast(79, out -> { out.writeByte(0); out.writeInt(p.playerId); out.writeByte(0); });
        }
        if (TitleWingEquipManager.isSupportedSlot(slot)) TitleWingEquipManager.broadcastLiveSlotChange(p, slot);
        if (FeatureFlags.ENABLE_CLAN_SYSTEM && slot == 4 && p.clanId > 0) {
            ClanDataStore.ClanRecord c = ClanManager.getPlayerClan(p);
            if (c != null) ClanPacketWriter.broadcastBeanRequests(c);
        }
    }

    private static int resolveRawEquipSlot(int itemType) {
        DataMain.ItemCategoryDef cat = DataMain.ITEM_CATEGORIES.get(itemType);
        if (cat != null && cat.bodyPart >= 0 && cat.bodyPart < 14) {
            return cat.bodyPart;
        }
        return -1;
    }

    private static int resolveEquipSlot(int itemType) {
        int raw = resolveRawEquipSlot(itemType);
        return TitleWingEquipManager.isBodySlotExposed(raw) ? raw : -1;
    }

    private static void advanceTutorialEquipQuest(PlayerAccount p, boolean wearingShirt) {
        if (!wearingShirt) {
            p.mainQuestStep = 3;
            p.mainQuestProgress = 0;
        } else {
            boolean hasAlloc = (p.allocHpPts + p.allocKiPts + p.allocSdPts + p.allocDefPts + p.allocCritPts) > 0;
            p.mainQuestStep = hasAlloc ? 6 : 4;
            p.mainQuestProgress = (p.mainQuestStep == 6) ? 1 : 0;
        }
        PacketWriter.sendMainQuest(p.conn, p);
    }

    private static boolean hasBoxEquipType(PlayerAccount.ItemInst[] boxItems, int itemType) {
        for (PlayerAccount.ItemInst bi : boxItems) {
            if (bi == null) continue;
            DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(bi.templateId);
            if (tpl != null && tpl.type == itemType) return true;
        }
        return false;
    }
}
