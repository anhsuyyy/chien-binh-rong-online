package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

import static tlr.server.GameWorld.*;
import static tlr.server.CombatDamageEngine.*;

/**
 * Quản lý Sử Dụng Đậu Thần, Vé Tẩy Điểm, Sách Tiềm Năng, Rương Quà, Capsule & Thức Ăn Buff.
 */
public final class ItemUseManager {
    private ItemUseManager() {}

    static void useConsumable(PlayerAccount p, int bagIdx, int qty) {
        if (p == null || PlayerTradeManager.rejectIfTrading(p) || bagIdx < 0 || bagIdx >= p.bagItems.length || p.bagItems[bagIdx] == null) return;
        PlayerAccount.ItemInst it = p.bagItems[bagIdx];
        if (it.quantity <= 0) { p.bagItems[bagIdx] = null; return; }
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(it.templateId);
        if (tpl == null) return;

        if (FeatureFlags.ENABLE_SHENRON && tpl.id >= DragonShenronManager.BALL_MIN_ID && tpl.id <= DragonShenronManager.BALL_MAX_ID) {
            DragonShenronManager.trySummonFromBag(p, bagIdx);
            return;
        }

        if (FeatureFlags.ENABLE_PETS && PetManager.tryHandlePetConsumable(p, bagIdx, tpl)) {
            return;
        }
        if (!FeatureFlags.ENABLE_PETS && (tpl.id == 337 || tpl.id == 338 || tpl.id == 373 || tpl.id == 374)) {
            PacketWriter.sendToast(p.conn, "Tính năng Đệ tử và Hợp thể hiện chưa mở!");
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
                PacketWriter.sendToast(p.conn, "Đã dùng Đậu thần hồi sinh đầy HP và KI!");
            } else {
                zBean.broadcast(17, out -> {
                    out.writeByte(0);
                    out.writeInt(p.playerId);
                });
            }
            QuestManager.incrementDaily(p, 2, 1);

            if (FeatureFlags.ENABLE_STORY_QUESTS && p.mainQuestId == 1 && (p.mainQuestStep == 3 || p.mainQuestStep == 4)) {
                p.mainQuestStep = 5;
                p.mainQuestProgress = 1;
                PacketWriter.sendMainQuest(p.conn, p);
            }
            p.save();
        } else if (tpl.id == 207) { // Sách kỹ năng (type=18, counted in afv.be for learning/upgrading skills!)
            PacketWriter.sendToast(p.conn, "Hãy mở mục Kỹ Năng để dùng Sách kỹ năng học và nâng cấp chiêu thức!");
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
                    PacketWriter.sendToast(p.conn, "Mở " + tpl.name + ": +" + stoneCnt + " Đá cực quang xanh, +1 Đá khảm và +1 Linh Hồn Rồng!");
                } else {
                    PacketWriter.sendToast(p.conn, "Mở " + tpl.name + ": +" + stoneCnt + " Đá cực quang xanh và +1 Đá khảm ngũ sắc!");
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
                if (tpl.id == 315 && !FeatureFlags.ENABLE_ENDGAME_EXPANSION_REGIONS) {
                    PacketWriter.sendToast(p.conn, "Cánh cổng tới Hành tinh Vampa đang phong ấn — sẽ mở khi ra bản mở rộng Lv.80 → Lv.150!");
                    return;
                }
                int targetMap = (tpl.id == 178) ? 38 : (tpl.id == 315 ? 63 : 52);
                String gateMsg = QuestManager.checkMapGateReason(p, targetMap);
                if (gateMsg != null) {
                    PacketWriter.sendToast(p.conn, gateMsg);
                    return;
                }
                if (tpl.id == 178) {
                    if (WorldRegions.isDoanhTraiMap(p.mapId)) {
                        PacketWriter.sendToast(p.conn, "Bạn đang ở trong Phó bản Trại Độc Nhãn rồi!");
                        return;
                    }
                    if (!DoanhTraiDungeon.openOrEnter(p)) return;
                    it.quantity -= 1;
                    if (it.quantity <= 0) p.bagItems[bagIdx] = null;
                    PacketWriter.sendBagItems(p.conn, p);
                    PacketWriter.sendItemShortcuts(p.conn, p);
                } else {
                    it.quantity -= 1;
                    if (it.quantity <= 0) p.bagItems[bagIdx] = null;
                    PacketWriter.sendBagItems(p.conn, p);
                    PacketWriter.sendItemShortcuts(p.conn, p);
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
                SpaceportCapsuleManager.openSpaceshipMenu(p);
            }
            p.save();
        } else if (tpl.id == 162) { // Hỗ trợ nhiệm vụ -> bỏ qua nhiệm vụ chính tuyến hiện tại
            QuestManager.useQuestSupportItem(p, bagIdx);
        } else if (tpl.id == 275 || tpl.type == 38) { // Vé chiến trường -> bay tới Hành tinh Kanassa (#49)
            if (!FeatureFlags.ENABLE_ENDGAME_EXPANSION_REGIONS) {
                PacketWriter.sendToast(p.conn, "Cánh cổng tới Hành tinh Kanassa đang phong ấn — sẽ mở khi ra bản mở rộng Lv.80 → Lv.150!");
                return;
            }
            if (p.hp <= 0) {
                PacketWriter.sendToast(p.conn, "Không thể sử dụng Vé chiến trường khi đang kiệt sức!");
                return;
            }
            String gateMsg = QuestManager.checkMapGateReason(p, 49);
            if (gateMsg != null) {
                PacketWriter.sendToast(p.conn, gateMsg);
                return;
            }
            it.quantity -= 1;
            if (it.quantity <= 0) p.bagItems[bagIdx] = null;
            PacketWriter.sendBagItems(p.conn, p);
            PacketWriter.sendItemShortcuts(p.conn, p);
            DataMain.MapDef md = DataMain.MAPS.get(49);
            if (md != null) {
                float sx = Math.min(950f, md.pixelW * 0.35f);
                joinZoneAndSendMap(p, 49, pickZoneForMapChange(49), sx, md.findGroundY(sx) + 68f, true);
            }
            p.save();
        } else if (tpl.id == MysteryCapsuleManager.ITEM_MYSTERY_CAPSULE) {
            MysteryCapsuleManager.openMysteryCapsule(p, bagIdx);
        } else if (tpl.id == 250 && !FeatureFlags.ENABLE_DOANH_TRAI) {
            PacketWriter.sendToast(p.conn, "Phó bản Doanh Trại Độc Nhãn hiện chưa mở!");
        } else if (tpl.id == 177 || tpl.id == 180 || tpl.id == 181 || tpl.type == 75) {
            PacketWriter.sendToast(p.conn, "Vật phẩm nhiệm vụ - hãy thu thập đủ số lượng rồi giao cho NPC!");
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
        } else if (FeatureFlags.ENABLE_CLAN_SYSTEM && tpl.id == ClanManager.ITEM_CLAN_FLAG) {
            PacketWriter.sendToast(p.conn, "Cất vào Rương bang hoặc giữ trong Hành trang để khai mở Kỹ năng Bang hội!");
        } else if (FeatureFlags.ENABLE_CLAN_SYSTEM && tpl.type == 40) {
            PacketWriter.sendToast(p.conn, "Cất Biểu tượng bang vào Rương bang để Bang chủ đổi cờ bang!");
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
            case MysteryCapsuleManager.ITEM_CAPSULE_DETECTOR: return MysteryCapsuleManager.DETECTOR_DURATION_MS;
            default:  return 10L * 60_000L;
        }
    }
}
