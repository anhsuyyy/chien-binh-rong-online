package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

import static tlr.server.GameWorld.*;

/**
 * Quản lý Rơi đồ Quái/Boss, Nhặt Vật Phẩm, Hành Trang/Rương Đồ, Mặc 4 Món Cơ Bản & Dùng Đậu Thần/Vật Phẩm.
 */
public final class InventoryDropManager {
    private InventoryDropManager() {}

    static void onMobKilled(ZoneInstance z, PlayerAccount killer, LiveMob m) {
        // Bonus kill EXP for Tinh Anh / Thủ Lĩnh / World Boss
        if (m.isWorldBoss) {
            PlayerSkillCombatManager.addPlayerExp(killer, m.level * 15_000L);
            DataMain.MapDef md = DataMain.MAPS.get(z.mapId);
            PacketWriter.sendToast(killer.conn, "Chiến công hiển hách! Bạn đã hạ gục Boss " + (m.bossDisplayName != null ? m.bossDisplayName : "") + " tại " + (md != null ? md.name : "") + "!");
        } else if (m.variantId == 2) {
            PlayerSkillCombatManager.addPlayerExp(killer, m.level * 1_800L);
        } else if (m.variantId == 1) {
            PlayerSkillCombatManager.addPlayerExp(killer, m.level * 900L);
        }

        if (FeatureFlags.ENABLE_STORY_QUESTS) {
            QuestManager.onMobKilled(killer, m);
        }
        if (m.templateId == 20 || m.templateId == 95) return;

        DataMain.MapDef md = DataMain.MAPS.get(z.mapId);
        float dropX = m.x;
        // Drop onto the exact horizontal block right beneath the mob (upper ledge stays on upper ledge; flying mob drops onto highest block below!)
        float dropY = (md != null ? md.findSurfaceBelow(dropX, m.y) : m.y) + 22f;
        double dMult = DataMain.studioDropMultiplier;
        long now = System.currentTimeMillis();

        List<GroundDrop> spawned = new ArrayList<>();

        // 1. Gold drop (3x for Tinh Anh, 6x for Thủ Lĩnh, 25x for World Boss + #103 Linh hồn luyện tập +% Vàng!)
        long goldMult = m.isWorldBoss ? 25L : (m.variantId == 2 ? 6L : (m.variantId == 1 ? 3L : 1L));
        long baseGold = (180L + (long) m.level * 160L + ThreadLocalRandom.current().nextInt(140)) * goldMult;
        double soulGoldMult = 1.0 + Math.max(0, killer.bonusExpGoldPct) / 100.0;
        spawnDrop(z, spawned, baseGold >= 5000 ? 172 : 170, 1, Math.round(baseGold * dMult * soulGoldMult), dropX, dropY, killer.playerId, now);

        // 2. Active Quest Item drop (#180 Thịt heo rừng, #181 Lông vũ, #177 Vỏ ốc anh vũ)
        if (FeatureFlags.ENABLE_STORY_QUESTS) {
            int questItem = QuestManager.rollQuestItemDrop(killer, m);
            if (questItem > 0 && DataMain.ITEMS.containsKey(questItem)) {
                spawnDrop(z, spawned, questItem, 1, 0L, dropX - 30f, dropY, killer.playerId, now);
            }
        }

        // 3. Senzu / Upgrade Stone drops
        if (ThreadLocalRandom.current().nextInt(100) < Math.min(90, (int) (22 * dMult))) {
            int beanId = m.level >= 60 ? 196 : m.level >= 30 ? 195 : 193;
            spawnDrop(z, spawned, beanId, 1, 0L, dropX + 28f, dropY, killer.playerId, now);
        }
        if (FeatureFlags.ENABLE_FORGE) {
            int stoneChance = (int) Math.round((m.isWorldBoss ? 100 : m.variantId == 2 ? 65 : m.variantId == 1 ? 35 : 8) * dMult);
            if (ThreadLocalRandom.current().nextInt(100) < Math.min(100, stoneChance)) {
                int stoneId = (m.variantId >= 1 || m.isWorldBoss) ? 102 : 101; // Đá cực quang xanh or Mảnh đá
                spawnDrop(z, spawned, stoneId, 1, 0L, dropX + 52f, dropY, killer.playerId, now);
            }
        }

        // 4. Equipment / Crystal / Gem / Boss Signature drops
        if (m.isWorldBoss) {
            // Gem pile (#174) + Lucky Coin (#245) + 2 signature boss items
            spawnDrop(z, spawned, 174, Math.max(10, m.level / 2), 0L, dropX - 52f, dropY, killer.playerId, now);
            spawnDrop(z, spawned, 245, 2, 0L, dropX + 74f, dropY, killer.playerId, now);
            if (m.bossSpecialDrops != null && m.bossSpecialDrops.length > 0) {
                int s1 = m.bossSpecialDrops[ThreadLocalRandom.current().nextInt(m.bossSpecialDrops.length)];
                if (DataMain.ITEMS.containsKey(s1)) {
                    spawnDrop(z, spawned, s1, 1, 0L, dropX - 76f, dropY, killer.playerId, now);
                }
                if (m.bossSpecialDrops.length > 1 && ThreadLocalRandom.current().nextInt(100) < Math.min(100, (int) (45 * dMult))) {
                    int s2 = m.bossSpecialDrops[ThreadLocalRandom.current().nextInt(m.bossSpecialDrops.length)];
                    if (DataMain.ITEMS.containsKey(s2)) {
                        spawnDrop(z, spawned, s2, 1, 0L, dropX + 96f, dropY, killer.playerId, now);
                    }
                }
            }
        } else if (m.variantId >= 1) {
            if (FeatureFlags.ENABLE_FORGE) {
                int crystalPool[] = new int[]{117, 124, 131, 138, 145};
                if (ThreadLocalRandom.current().nextInt(100) < Math.min(100, (int) ((m.variantId == 2 ? 75 : 40) * dMult))) {
                    int cid = crystalPool[ThreadLocalRandom.current().nextInt(crystalPool.length)];
                    spawnDrop(z, spawned, cid, 1, 0L, dropX - 50f, dropY, killer.playerId, now);
                }
            }
            if (m.variantId == 2 && ThreadLocalRandom.current().nextInt(100) < Math.min(100, (int) (55 * dMult))) {
                spawnDrop(z, spawned, 174, 5, 0L, dropX + 76f, dropY, killer.playerId, now);
            }
            int gearId = rollClassEquipForLevel(killer.classId, m.level);
            if (gearId > 0 && ThreadLocalRandom.current().nextInt(100) < Math.min(100, (int) ((m.variantId == 2 ? 50 : 25) * dMult))) {
                spawnDrop(z, spawned, gearId, 1, 0L, dropX - 72f, dropY, killer.playerId, now);
            }
        } else if (ThreadLocalRandom.current().nextInt(100) < Math.min(80, (int) (5 * dMult))) {
            int gearId = rollClassEquipForLevel(killer.classId, m.level);
            if (gearId > 0) spawnDrop(z, spawned, gearId, 1, 0L, dropX - 48f, dropY, killer.playerId, now);
        }

        if (FeatureFlags.ENABLE_DOANH_TRAI) {
            DoanhTraiDungeon.onDungeonMobKilled(z, killer, m, spawned, now);
        }

        // Character-Bosses (m.isWorldBoss / abh) have no LiveMob aat in Client GameScreen.d(mobId),
        // so cmd=92 sub=5 is ignored on Client! Spawn ground drops directly via cmd=20 sub=0 so they appear immediately!
        if (m.isWorldBoss || z.findMob(m.mobId) == null) {
            for (GroundDrop d : spawned) {
                final GroundDrop dropRef = d;
                z.broadcast(20, out -> {
                    out.writeByte(0);
                    out.writeInt(dropRef.dropId);
                    out.writeInt(dropRef.templateId);
                    out.writeFloat(dropRef.x);
                    out.writeFloat(dropRef.y);
                    out.writeInt((int) Math.max(1000L, dropRef.expireAtMs - now));
                });
            }
        } else {
            z.broadcast(92, out -> {
                out.writeByte(5);
                out.writeInt(m.mobId);
                out.writeByte(spawned.size());
                for (GroundDrop d : spawned) {
                    out.writeInt(d.dropId);
                    out.writeInt(d.templateId);
                    out.writeFloat(d.x);
                    out.writeFloat(d.y);
                    out.writeInt((int) Math.max(1000L, d.expireAtMs - now));
                }
            });
        }
    }

    static void spawnDrop(ZoneInstance z, List<GroundDrop> list, int tplId, int qty, long goldAmt, float x, float y, int ownerId, long now) {
        GroundDrop d = new GroundDrop();
        d.dropId = NEXT_DROP_ID.getAndIncrement();
        d.templateId = tplId;
        d.quantity = Math.max(1, qty);
        d.goldAmount = goldAmt;
        d.x = x;
        d.y = y;
        d.ownerPlayerId = ownerId;
        d.createdAtMs = now;
        d.expireAtMs = now + 60_000L;
        z.drops.put(d.dropId, d);
        list.add(d);
    }

    private static int rollClassEquipForLevel(int classId, int mobLevel) {
        int targetTier = mobLevel >= 55 ? 50 : mobLevel >= 35 ? 30 : mobLevel >= 22 ? 20 : mobLevel >= 10 ? 10 : 0;
        List<Integer> matches = new ArrayList<>();
        for (DataMain.ItemTemplateDef it : DataMain.ITEMS.values()) {
            if (it.classId == classId && it.type >= 1 && it.type <= 4 && it.levelReq == targetTier) {
                matches.add(it.id);
            }
        }
        if (matches.isEmpty()) return -1;
        return matches.get(ThreadLocalRandom.current().nextInt(matches.size()));
    }

    public static void handlePickItem(PlayerAccount p, int itemMapId) {
        ZoneInstance z = getZone(p.mapId, p.zoneId);
        GroundDrop d = z.drops.get(itemMapId);
        if (d == null) return;

        long now = System.currentTimeMillis();
        // 30s đầu chỉ người kết liễu (ownerPlayerId) được nhặt; từ 30s..60s ai cũng nhặt được; sau 60s tự biến mất!
        if (d.ownerPlayerId > 0 && d.ownerPlayerId != p.playerId && (now - d.createdAtMs) < 30_000L) {
            long secLeft = Math.max(1L, (30_000L - (now - d.createdAtMs) + 999L) / 1000L);
            PacketWriter.sendToast(p.conn, "Vật phẩm của người khác! Chờ " + secLeft + "s nữa.");
            return;
        }

        if (d.goldAmount <= 0 && d.templateId != 174 && !p.canFitInBag(d.templateId)) {
            PacketWriter.sendToast(p.conn, "Hành trang đã đầy!");
            return;
        }

        if (!z.drops.remove(itemMapId, d)) return;

        z.broadcast(20, out -> {
            out.writeByte(2);
            out.writeInt(d.dropId);
            out.writeInt(p.playerId);
        });

        QuestManager.incrementDaily(p, 3, 1);

        if (d.goldAmount > 0) {
            p.gold += d.goldAmount;
            PacketWriter.sendCurrencies(p.conn, p);
            PacketWriter.sendToast(p.conn, "+" + d.goldAmount + " Vàng");
        } else if (d.templateId == 174) { // Ngọc!
            p.gem += d.quantity;
            PacketWriter.sendCurrencies(p.conn, p);
            PacketWriter.sendToast(p.conn, "+" + d.quantity + " Ngọc!");
        } else {
            DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(d.templateId);
            PlayerAccount.ItemInst inst = (tpl != null && (tpl.type >= 1 && tpl.type <= 6 || tpl.type == 17))
                ? PlayerAccount.createStandardEquipItem(d.templateId)
                : new PlayerAccount.ItemInst(d.templateId, d.quantity);
            int slot = p.addItemToBag(inst);
            if (slot >= 0) {
                PacketWriter.sendBagItems(p.conn, p);
                PacketWriter.sendItemShortcuts(p.conn, p);
                PacketWriter.sendToast(p.conn, "Nhặt được " + d.quantity + " " + (tpl != null ? tpl.name : "vật phẩm"));
                QuestManager.onQuestItemPicked(p, d.templateId);
            }
        }
        p.save();
    }

    // === INVENTORY & EQUIPMENT ACTIONS (cmd=41) ===
    public static void handleInventoryAction(PlayerAccount p, byte sub, int idx1, int idx2) {
        ZoneInstance z = getZone(p.mapId, p.zoneId);
        switch (sub) {
            case 0: { // Equip from Bag[idx1]
                if (idx1 < 0 || idx1 >= p.bagItems.length || p.bagItems[idx1] == null) return;
                PlayerAccount.ItemInst item = p.bagItems[idx1];
                DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(item.templateId);
                if (tpl == null) return;
                if (tpl.classId > 0 && tpl.classId <= 5 && tpl.classId != p.classId) {
                    DataMain.CharClassDef reqCls = DataMain.CLASSES.get(tpl.classId);
                    PacketWriter.sendToast(p.conn, "Trang bị này dành riêng cho " + (reqCls != null ? reqCls.name : ("Hệ " + tpl.classId)) + "!");
                    return;
                }
                if (p.level < tpl.levelReq) {
                    PacketWriter.sendToast(p.conn, "Yêu cầu đạt Cấp " + tpl.levelReq + " để mặc!");
                    return;
                }
                int rawSlot = resolveRawEquipSlot(tpl.type);
                if (FeatureFlags.STRICT_4_EQUIP_SLOTS && rawSlot >= 4) {
                    PacketWriter.sendToast(p.conn, "Loại trang bị này hiện chưa mở trong phiên bản cơ bản!");
                    return;
                }
                int bodySlot = resolveEquipSlot(tpl.type);
                if (bodySlot < 0 || bodySlot >= p.bodyItems.length) {
                    useConsumable(p, idx1, 1);
                    return;
                }
                PlayerAccount.ItemInst old = p.bodyItems[bodySlot];
                p.bodyItems[bodySlot] = item;
                p.bagItems[idx1] = old;
                p.recalcStats(false);
                PacketWriter.sendBodyItems(p.conn, p);
                PacketWriter.sendBagItems(p.conn, p);
                PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
                broadcastAppearance(z, p);
                int mountId = p.getMountTemplateId();
                z.broadcast(79, out -> {
                    out.writeByte(4);
                    out.writeInt(p.playerId);
                    out.writeInt(mountId);
                });

                if (p.mainQuestId == 3 && p.mainQuestStep == 3 && bodySlot == 0) {
                    p.mainQuestStep = 4;
                    p.mainQuestProgress = 0;
                    PacketWriter.sendMainQuest(p.conn, p);
                }
                p.save();
                break;
            }
            case 1: { // Unequip from Body[idx1]
                if (idx1 < 0 || idx1 >= p.bodyItems.length || p.bodyItems[idx1] == null) return;
                int free = p.addItemToBag(p.bodyItems[idx1]);
                if (free < 0) {
                    PacketWriter.sendToast(p.conn, "Hành trang đã đầy!");
                    return;
                }
                p.bodyItems[idx1] = null;
                p.recalcStats(false);
                PacketWriter.sendBodyItems(p.conn, p);
                PacketWriter.sendBagItems(p.conn, p);
                PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
                broadcastAppearance(z, p);
                int mountId = p.getMountTemplateId();
                z.broadcast(79, out -> {
                    out.writeByte(4);
                    out.writeInt(p.playerId);
                    out.writeInt(mountId);
                });
                p.save();
                break;
            }
            case 2: {
                useConsumable(p, idx1, Math.max(1, idx2));
                break;
            }
            case 3: {
                if (idx1 >= 0 && idx1 < p.bagItems.length) {
                    p.bagItems[idx1] = null;
                    PacketWriter.sendBagItems(p.conn, p);
                    p.save();
                }
                break;
            }
            case 4:
            case 5: { // "Sắp xếp" button in Bag (sub=4) / Box (sub=5)!
                PlayerAccount.ItemInst[] target = (sub == 5) ? p.boxItems : p.bagItems;
                List<PlayerAccount.ItemInst> compact = new ArrayList<>();
                for (PlayerAccount.ItemInst it : target) if (it != null) compact.add(it);
                Arrays.fill(target, null);
                for (int i = 0; i < compact.size(); i++) target[i] = compact.get(i);
                PacketWriter.sendBagItems(p.conn, p);
                PacketWriter.sendBoxItems(p.conn, p);
                PacketWriter.sendItemShortcuts(p.conn, p);
                p.save();
                break;
            }
            case 6: { // Bag -> Box
                if (idx1 < 0 || idx1 >= p.bagItems.length || p.bagItems[idx1] == null) return;
                for (int i = 0; i < p.boxItems.length; i++) {
                    if (p.boxItems[i] == null) {
                        p.boxItems[i] = p.bagItems[idx1];
                        p.bagItems[idx1] = null;
                        PacketWriter.sendBagItems(p.conn, p);
                        PacketWriter.sendBoxItems(p.conn, p);
                        p.save();
                        return;
                    }
                }
                PacketWriter.sendToast(p.conn, "Rương đồ đã đầy!");
                break;
            }
            case 7: { // Box -> Bag
                if (idx1 < 0 || idx1 >= p.boxItems.length || p.boxItems[idx1] == null) return;
                if (p.addItemToBag(p.boxItems[idx1]) >= 0) {
                    p.boxItems[idx1] = null;
                    PacketWriter.sendBagItems(p.conn, p);
                    PacketWriter.sendBoxItems(p.conn, p);
                    if (p.mainQuestId == 3 && p.mainQuestStep == 2) {
                        boolean hasAnyBoxItem = false;
                        for (PlayerAccount.ItemInst bi : p.boxItems) {
                            if (bi != null) { hasAnyBoxItem = true; break; }
                        }
                        if (!hasAnyBoxItem) {
                            p.mainQuestStep = 3;
                            p.mainQuestProgress = 0;
                            PacketWriter.sendMainQuest(p.conn, p);
                        }
                    }
                    p.save();
                } else {
                    PacketWriter.sendToast(p.conn, "Hành trang đã đầy!");
                }
                break;
            }
            case 8: { // Quick eat Magic Bean (Space key!)
                for (int i = 0; i < p.bagItems.length; i++) {
                    if (p.bagItems[i] != null) {
                        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(p.bagItems[i].templateId);
                        if (tpl != null && tpl.type == 14) {
                            useConsumable(p, i, 1);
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
                    if (p.mainQuestId == 1 && p.mainQuestStep == 3) {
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
                useConsumable(p, bagIdx, 1);
                break;
            }
            case 11: {
                if (idx1 >= 0 && idx1 < p.bagItems.length && p.bagItems[idx1] != null) {
                    p.bagItems[idx1].locked = !p.bagItems[idx1].locked;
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

    private static int resolveRawEquipSlot(int itemType) {
        DataMain.ItemCategoryDef cat = DataMain.ITEM_CATEGORIES.get(itemType);
        if (cat != null && cat.bodyPart >= 0 && cat.bodyPart < 14) {
            return cat.bodyPart;
        }
        return -1;
    }

    private static int resolveEquipSlot(int itemType) {
        if (FeatureFlags.STRICT_4_EQUIP_SLOTS && (itemType < 1 || itemType > 4)) {
            return -1;
        }
        return resolveRawEquipSlot(itemType);
    }

    static void useConsumable(PlayerAccount p, int bagIdx, int qty) {
        if (bagIdx < 0 || bagIdx >= p.bagItems.length || p.bagItems[bagIdx] == null) return;
        PlayerAccount.ItemInst it = p.bagItems[bagIdx];
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(it.templateId);
        if (tpl == null) return;

        if (FeatureFlags.ENABLE_PETS && PetManager.tryHandlePetConsumable(p, bagIdx, tpl)) {
            return;
        }
        if (!FeatureFlags.ENABLE_PETS && (tpl.id == 337 || tpl.id == 338 || tpl.id == 373 || tpl.id == 374)) {
            PacketWriter.sendToast(p.conn, "Tính năng Đệ tử & Hợp thể hiện chưa mở!");
            return;
        }

        if (tpl.type == 14) { // Đậu thần (#193..200)
            boolean wasDead = (p.hp <= 0);
            it.quantity -= 1;
            if (it.quantity <= 0) p.bagItems[bagIdx] = null;
            p.hp = p.maxHp;
            p.mp = p.maxMp;
            p.stamina = p.maxStamina;
            if (FeatureFlags.ENABLE_PETS) {
                PetManager.onMasterEatSenzuBean(p);
            }
            PacketWriter.sendHpMpUpdate(p.conn, p);
            PacketWriter.sendBagItems(p.conn, p);
            PacketWriter.sendItemShortcuts(p.conn, p);
            ZoneInstance zBean = getZone(p.mapId, p.zoneId);
            if (wasDead) {
                ensureHumanFormOnRevive(zBean, p);
                PacketWriter.send(p.conn, 30, out -> out.writeByte(0));
                zBean.broadcast(17, out -> {
                    out.writeByte(1);
                    out.writeInt(p.playerId);
                });
                PacketWriter.sendToast(p.conn, "Đã dùng Đậu thần hồi sinh đầy HP & KI!");
            } else {
                zBean.broadcast(17, out -> {
                    out.writeByte(0);
                    out.writeInt(p.playerId);
                });
            }
            QuestManager.incrementDaily(p, 2, 1);

            if (p.mainQuestId == 1 && p.mainQuestStep == 4) {
                p.mainQuestStep = 5;
                p.mainQuestProgress = 1;
                PacketWriter.sendMainQuest(p.conn, p);
            }
            p.save();
        } else if (tpl.id == 207) { // Sách kỹ năng (type=18, counted in afv.be for learning/upgrading skills!)
            PacketWriter.sendToast(p.conn, "Hãy mở mục Kỹ Năng để dùng Sách kỹ năng học & nâng cấp chiêu thức!");
        } else if (tpl.id == 428) { // Sách tiềm năng
            it.quantity -= 1;
            if (it.quantity <= 0) p.bagItems[bagIdx] = null;
            p.skillPoints += 5;
            PacketWriter.sendSkillPoints(p.conn, p);
            PacketWriter.sendBagItems(p.conn, p);
            PacketWriter.sendToast(p.conn, "Đã lĩnh hội " + tpl.name + ": +5 Điểm kỹ năng!");
            p.save();
        } else if (tpl.id == 175) { // Thỏi vàng (+1,000,000 Vàng)
            it.quantity -= 1;
            if (it.quantity <= 0) p.bagItems[bagIdx] = null;
            p.gold += 1_000_000L;
            PacketWriter.sendCurrencies(p.conn, p);
            PacketWriter.sendBagItems(p.conn, p);
            PacketWriter.sendToast(p.conn, "+1.000.000 Vàng!");
            p.save();
        } else if (tpl.id == 203 || tpl.id == 204 || tpl.id == 205) { // Rương hoạt động / Rương báu vật xanh / tím
            it.quantity -= 1;
            if (it.quantity <= 0) p.bagItems[bagIdx] = null;
            if (tpl.id == 203) {
                p.gem += 25L;
                p.addItemToBag(new PlayerAccount.ItemInst(245, 2));
                p.addItemToBag(new PlayerAccount.ItemInst(207, 1));
                PacketWriter.sendToast(p.conn, "Mở Rương hoạt động: +25 Ngọc, +2 Xu, +1 Sách kỹ năng!");
            } else {
                int stoneCnt = tpl.id == 205 ? 5 : 3;
                int[] validLv3Pool = new int[]{119, 126, 133, 140, 147};
                int[] validLv4Pool = new int[]{120, 127, 134, 141, 148};
                int[] pool = tpl.id == 205 ? validLv4Pool : validLv3Pool;
                int crysId = pool[ThreadLocalRandom.current().nextInt(pool.length)];
                p.addItemToBag(new PlayerAccount.ItemInst(102, stoneCnt));
                p.addItemToBag(new PlayerAccount.ItemInst(crysId, 1));
                if (tpl.id == 205 && ThreadLocalRandom.current().nextInt(100) < 35) {
                    int soulId = 103 + ThreadLocalRandom.current().nextInt(7); // #103..#109 Linh Hồn Rồng
                    p.addItemToBag(new PlayerAccount.ItemInst(soulId, 1));
                    PacketWriter.sendToast(p.conn, "Mở " + tpl.name + ": +" + stoneCnt + " Đá cực quang xanh, +1 Đá khảm & +1 Linh Hồn Rồng!");
                } else {
                    PacketWriter.sendToast(p.conn, "Mở " + tpl.name + ": +" + stoneCnt + " Đá cực quang xanh & +1 Đá khảm ngũ sắc!");
                }
            }
            PacketWriter.sendCurrencies(p.conn, p);
            PacketWriter.sendBagItems(p.conn, p);
            p.save();
        } else if (tpl.id == 235) { // Vé tẩy điểm
            it.quantity -= 1;
            if (it.quantity <= 0) p.bagItems[bagIdx] = null;
            long refunded = p.refundAllNroPotentials();
            p.recalcStats(true);
            PacketWriter.sendSkillPoints(p.conn, p);
            PacketWriter.sendBagItems(p.conn, p);
            PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
            PacketWriter.sendToast(p.conn, "Đã tẩy toàn bộ điểm phân bổ! Hoàn trả +" + refunded + " điểm tự do (Tổng: " + p.getFreeStatPoints() + " điểm).");
            p.save();
        } else if (tpl.type == 13 || tpl.id == 178 || tpl.id == 315 || tpl.id == 378) { // Phi thuyền / Viên Capsule bay nhanh (chuẩn NRO + setup102!)
            if (p.hp <= 0) {
                PacketWriter.sendToast(p.conn, "Không thể sử dụng Capsule / Phi thuyền khi đang kiệt sức!");
                return;
            }
            if (tpl.id == 178 || tpl.id == 315 || tpl.id == 378) {
                if (tpl.id == 178 && !FeatureFlags.ENABLE_DOANH_TRAI) {
                    PacketWriter.sendToast(p.conn, "Phó bản Trại Độc Nhãn hiện chưa mở!");
                    return;
                }
                int targetMap = (tpl.id == 178) ? 38 : (tpl.id == 315 ? 63 : 52);
                String gateMsg = QuestManager.checkMapGateReason(p, targetMap);
                if (gateMsg != null) {
                    PacketWriter.sendToast(p.conn, gateMsg);
                    return;
                }
                it.quantity -= 1;
                if (it.quantity <= 0) p.bagItems[bagIdx] = null;
                PacketWriter.sendBagItems(p.conn, p);
                PacketWriter.sendItemShortcuts(p.conn, p);
                if (tpl.id == 178) {
                    DoanhTraiDungeon.openOrEnter(p);
                } else {
                    DataMain.MapDef md = DataMain.MAPS.get(targetMap);
                    if (md != null) {
                        float sx = Math.min(950f, md.pixelW * 0.35f);
                        joinZoneAndSendMap(p, targetMap, pickZoneForMapChange(targetMap), sx, md.findGroundY(sx) + 68f, true);
                    }
                }
            } else {
                if (tpl.id != 192) { // #192 Chiến thuyền Tenis dùng vĩnh viễn như Capsule Kì Bí!
                    it.quantity -= 1;
                    if (it.quantity <= 0) p.bagItems[bagIdx] = null;
                    PacketWriter.sendBagItems(p.conn, p);
                    PacketWriter.sendItemShortcuts(p.conn, p);
                }
                NpcTravelManager.openSpaceshipMenu(p);
            }
            p.save();
        } else if (isPersistentTimedBuffItem(tpl.id)) {
            long durMs = getTimedBuffItemDurationMs(tpl.id);
            long now = System.currentTimeMillis();
            it.quantity -= 1;
            if (it.quantity <= 0) p.bagItems[bagIdx] = null;
            long prevMaxHp = p.maxHp;
            long prevMaxMp = p.maxMp;
            long baseUntil = Math.max(now, p.itemBuffUntilMs.getOrDefault(tpl.id, 0L));
            p.itemBuffUntilMs.put(tpl.id, baseUntil + durMs);
            p.recalcStats(false);
            if (tpl.id == 254) { // Cà rốt also heals 50% HP & MP!
                p.hp = Math.min(p.maxHp, p.hp + p.maxHp / 2L);
                p.mp = Math.min(p.maxMp, p.mp + p.maxMp / 2L);
            } else {
                if (p.maxHp > prevMaxHp) p.hp = Math.min(p.maxHp, p.hp + (p.maxHp - prevMaxHp));
                if (p.maxMp > prevMaxMp) p.mp = Math.min(p.maxMp, p.mp + (p.maxMp - prevMaxMp));
            }
            PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
            PacketWriter.sendHpMpUpdate(p.conn, p);
            PacketWriter.sendBagItems(p.conn, p);
            PacketWriter.sendItemShortcuts(p.conn, p);
            PacketWriter.sendHudBuffTimers(p);
            PacketWriter.sendToast(p.conn, "Đã sử dụng " + tpl.name + "!");
            p.save();
        } else if (tpl.type == 19 || tpl.type == 31) {
            it.quantity -= 1;
            if (it.quantity <= 0) p.bagItems[bagIdx] = null;
            p.stamina = p.maxStamina;
            p.hp = Math.min(p.maxHp, p.hp + p.maxHp / 2);
            p.mp = Math.min(p.maxMp, p.mp + p.maxMp / 2);
            PacketWriter.send(p.conn, 52, out -> {
                out.writeByte(11);
                out.writeInt(p.stamina);
                out.writeInt(p.maxStamina);
            });
            PacketWriter.sendHpMpUpdate(p.conn, p);
            PacketWriter.sendBagItems(p.conn, p);
            PacketWriter.sendToast(p.conn, "Đã dùng " + tpl.name + "!");
            p.save();
        } else {
            PacketWriter.sendToast(p.conn, "Đã sử dụng " + tpl.name);
        }
    }

    private static boolean isPersistentTimedBuffItem(int itemId) {
        for (int id : PlayerAccount.PERSISTENT_BUFF_ITEM_ORDER) {
            if (id == itemId) return true;
        }
        return false;
    }

    private static long getTimedBuffItemDurationMs(int itemId) {
        switch (itemId) {
            case 254: return 60_000L;            // Cà rốt (60s)
            case 306:                            // Cuồng huyết (10p chuẩn NRO/TLR)
            case 307:                            // Nộ khí (10p)
            case 308:                            // Giáp Xên Bọ Hung (10p)
            case 317:                            // Bổ huyết (10p)
            case 318:                            // Bổ khí (10p)
            case 319:                            // Thần giáp Cell Max (10p)
            case 320: return 10L * 60_000L;      // Cuồng nộ (10p)
            case 238:                            // Siêu thần thuỷ (10p)
            case 418: case 419: case 420:
            case 421: case 422: case 423:
                return 10L * 60_000L;            // Kẹo sự kiện (10p)
            case 222:                            // Phô mai (30p)
            case 223:                            // Mật ong (30p)
            case 237: return 30L * 60_000L;      // Siêu thánh thuỷ (30p)
            case 273: return 8L * 3_600_000L;    // Bùa bảo vệ (8h)
            default:  return 10L * 60_000L;
        }
    }
}
