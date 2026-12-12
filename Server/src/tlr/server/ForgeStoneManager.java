package tlr.server;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

import static tlr.server.ForgeConfig.*;

/**
 * Quản lý Khảm & Tháo 5 Đá Ngũ Sắc (cmd=11, chỉ 4 món chính),
 * Ghép Đá 2 viên (50% mất cả 2) vs 3 viên (100%) tăng vàng theo cấp (cmd=43),
 * và Ghép Đá Cực Quang 10 -> 1 (cmd=68) tại Bà Hạt Mít #10 (<= 400 dòng).
 */
public final class ForgeStoneManager {
    private ForgeStoneManager() {}

    private static List<PlayerAccount.ItemInst> ensureStones(PlayerAccount.ItemInst equip) {
        if (equip.socketStones == null) equip.socketStones = new java.util.concurrent.CopyOnWriteArrayList<>();
        return equip.socketStones;
    }

    // ==================== 1. CMD 11: KHẢM & THÁO 5 ĐÁ NGŨ SẮC (4 MÓN CHÍNH) ====================
    public static void openSocketStoneUi(PlayerAccount p) {
        ForgeSystem.sanitizeAllPlayerForgeItems(p);
        PacketWriter.sendBagItems(p.conn, p);
        ForgeSession s = session(p);
        s.stoneEquipIdx = -1;
        PacketWriter.send(p.conn, 11, out -> out.writeByte(2));
        sendSocketStonePreview(p);
    }

    public static void sendSocketStonePreview(PlayerAccount p) {
        ForgeSession s = session(p);
        PlayerAccount.ItemInst eq = getBagItem(p, s.stoneEquipIdx);
        if (eq == null || !isMain4ForgeEquip(eq.templateId)) { s.stoneEquipIdx = -1; eq = null; }
        if (eq != null) ForgeSystem.repairLegacyForgedOptions(eq);
        final PlayerAccount.ItemInst eqOut = eq;
        final List<PlayerAccount.ItemInst> stones = (eq != null) ? ensureStones(eq) : Collections.emptyList();

        PacketWriter.send(p.conn, 11, out -> {
            out.writeByte(0);
            PacketWriter.writeItem(out, eqOut);
            for (int i = 0; i < 5; i++) {
                PacketWriter.writeItem(out, i < stones.size() ? stones.get(i) : null);
            }
        });
    }

    public static void handleCmd11(PlayerAccount p, DataInputStream in) throws IOException {
        if (p == null || PlayerTradeManager.rejectIfTrading(p) || Password2Manager.rejectIfLocked(p, "khảm/tháo đá")) return;
        ForgeSession s = session(p);
        byte sub = in.readByte();
        if (sub == 0) {
            int bagIdx = in.readInt();
            PlayerAccount.ItemInst it = getBagItem(p, bagIdx);
            if (it != null && TrainingArmorManager.isTrainingArmorId(it.templateId)) {
                PacketWriter.sendToast(p.conn, "Giáp luyện tập không khảm Đá Ngũ Sắc! Chỉ khảm trên 4 món chính (Áo/Quần/Găng/Giày).");
                return;
            }
            if (it == null || !isMain4ForgeEquip(it.templateId)) {
                PacketWriter.sendToast(p.conn, "Hãy chọn 1 trong 4 món trang bị chính (Áo/Quần/Găng/Giày)!");
                return;
            }
            ForgeSystem.repairLegacyForgedOptions(it);
            s.stoneEquipIdx = bagIdx;
            sendSocketStonePreview(p);
        } else if (sub == 1) {
            s.stoneEquipIdx = -1;
            sendSocketStonePreview(p);
        } else if (sub == 2) {
            int bagIdx = in.readInt();
            PlayerAccount.ItemInst eq = getBagItem(p, s.stoneEquipIdx);
            PlayerAccount.ItemInst st = getBagItem(p, bagIdx);
            if (eq == null || !isMain4ForgeEquip(eq.templateId)) {
                PacketWriter.sendToast(p.conn, "Hãy đặt trang bị chính (Áo/Quần/Găng/Giày) vào ô giữa trước!");
                return;
            }
            if (st == null) return;
            int color = getStoneColor(st.templateId);
            int lv = getStoneLevel(st.templateId);
            if (color < 0 || lv <= 0) {
                PacketWriter.sendToast(p.conn, "Chỉ được khảm 5 loại đá chuẩn (Đỏ/Xanh dương/Vàng/Cam/Xanh lá)!");
                return;
            }
            List<PlayerAccount.ItemInst> stones = ensureStones(eq);
            if (stones.size() >= 5) {
                PacketWriter.sendToast(p.conn, "Trang bị đã khảm đủ 5/5 ô đá ngũ sắc!");
                return;
            }
            for (PlayerAccount.ItemInst ex : stones) {
                if (getStoneColor(ex.templateId) == color) {
                    PacketWriter.sendToast(p.conn, "Đã có đá màu " + getColorName(color) + "! Mỗi màu chỉ khảm 1 viên.");
                    return;
                }
            }
            int stId = st.templateId;
            if (!consumeItem(p, stId, 1)) return;
            stones.add(new PlayerAccount.ItemInst(stId, 1));
            ForgeSystem.repairLegacyForgedOptions(eq);
            PacketWriter.send(p.conn, 11, out -> out.writeByte(1));
            PacketWriter.sendToast(p.conn, "Khảm đá " + getColorName(color) + " Cấp " + lv + " THÀNH CÔNG!");
            syncPlayerAfterForge(p);
            if (!FeatureFlags.ENABLE_WORLD_BOSSES && FeatureFlags.ENABLE_STORY_QUESTS) {
                QuestManager.incrementDaily(p, 4, 1);
            }
            sendSocketStonePreview(p);
        } else if (sub == 3) {
            int slotIdx = in.readInt();
            PlayerAccount.ItemInst eq = getBagItem(p, s.stoneEquipIdx);
            if (eq == null) return;
            List<PlayerAccount.ItemInst> stones = ensureStones(eq);
            if (slotIdx < 0 || slotIdx >= stones.size()) return;
            if (countItem(p, ITEM_REMOVE_CHARM) < 1) {
                PacketWriter.sendToast(p.conn, "Cần 1 Bùa gỡ đá khảm trong hành trang để tháo đá!");
                return;
            }
            if (!p.canFitInBag(stones.get(slotIdx).templateId)) {
                PacketWriter.sendToast(p.conn, "Hành trang đã đầy, hãy dọn trống ít nhất 1 ô trước khi tháo đá!");
                return;
            }
            if (!consumeItem(p, ITEM_REMOVE_CHARM, 1)) return;
            PlayerAccount.ItemInst removed = stones.remove(slotIdx);
            int color = getStoneColor(removed.templateId);
            int lv = getStoneLevel(removed.templateId);
            ForgeSystem.repairLegacyForgedOptions(eq);
            p.addItemToBag(new PlayerAccount.ItemInst(removed.templateId, 1));
            PacketWriter.sendToast(p.conn, "Đã tháo đá " + getColorName(color) + " Cấp " + lv + " về hành trang!");
            syncPlayerAfterForge(p);
            sendSocketStonePreview(p);
        }
    }

    // ==================== 2. CMD 43: GHÉP ĐÁ NGŨ SẮC (2 ĐÁ 50% vs 3 ĐÁ 100%, VÀNG TĂNG THEO CẤP) ====================
    public static int getNextLevelStoneTemplateId(int templateId) {
        int color = getStoneColor(templateId);
        int lv = getStoneLevel(templateId);
        if (color < 0 || lv <= 0 || lv >= 7) return -1;
        return getStoneTemplateId(color, lv + 1);
    }

    public static void openMergeStoneUi(PlayerAccount p) {
        ForgeSystem.sanitizeAllPlayerForgeItems(p);
        PacketWriter.sendBagItems(p.conn, p);
        ForgeSession s = session(p);
        s.mergeStoneIdx = -1;
        PacketWriter.send(p.conn, 43, out -> out.writeByte(3));
        sendMergeStonePreview(p);
    }

    public static void sendMergeStonePreview(PlayerAccount p) {
        ForgeSession s = session(p);
        PlayerAccount.ItemInst st = getBagItem(p, s.mergeStoneIdx);
        int nextStoneTpl = st != null ? getNextLevelStoneTemplateId(st.templateId) : -1;
        if (st == null || nextStoneTpl <= 0) {
            s.mergeStoneIdx = -1;
            st = null;
        }
        final int totalOwned = (st != null) ? countItem(p, st.templateId) : 0;
        final int stoneLv = (st != null) ? getStoneLevel(st.templateId) : 1;
        final int mergeGold = (st != null) ? getMergeGoldForStoneLevel(stoneLv) : 0;
        final PlayerAccount.ItemInst stOut = (st != null) ? new PlayerAccount.ItemInst(st.templateId, totalOwned) : null;
        final PlayerAccount.ItemInst resOut = (st != null) ? new PlayerAccount.ItemInst(nextStoneTpl, 1) : null;

        PacketWriter.send(p.conn, 43, out -> {
            out.writeByte(0);
            PacketWriter.writeItem(out, stOut);
            PacketWriter.writeItem(out, null);
            PacketWriter.writeItem(out, resOut);
            out.writeInt(stOut != null ? 2 : 0); // Tối thiểu từ 2 viên là đã bật nút Ghép 2 đá (50%)!
            out.writeInt(stOut != null ? 1 : 0);
            out.writeInt(mergeGold);
            out.writeFloat(stOut != null ? 100f : 0f);
        });
    }

    public static void handleCmd43(PlayerAccount p, DataInputStream in) throws IOException {
        if (p == null || PlayerTradeManager.rejectIfTrading(p) || Password2Manager.rejectIfLocked(p, "ghép đá")) return;
        ForgeSession s = session(p);
        byte sub = in.readByte();
        if (sub == 0) {
            int bagIdx = in.readInt();
            PlayerAccount.ItemInst it = getBagItem(p, bagIdx);
            if (it == null || getNextLevelStoneTemplateId(it.templateId) <= 0) {
                PacketWriter.sendToast(p.conn, "Hãy chọn Đá Ngũ Sắc Cấp 1..6 để ghép lên cấp kế tiếp!");
                return;
            }
            s.mergeStoneIdx = bagIdx;
            sendMergeStonePreview(p);
        } else if (sub == 2 || sub == 3) {
            s.mergeStoneIdx = -1;
            sendMergeStonePreview(p);
        } else if (sub == 1 || sub == 4) {
            // sub == 1 (adz.ac): Ghép 2 đá (50% thành công, xịt mất cả 2 viên)
            // sub == 4 (adz.ad): Ghép 3 đá (100% thành công)
            PlayerAccount.ItemInst st = getBagItem(p, s.mergeStoneIdx);
            if (st == null) { PacketWriter.sendToast(p.conn, "Hãy chọn Đá Ngũ Sắc cần ghép!"); return; }
            int tplId = st.templateId;
            int outTplId = getNextLevelStoneTemplateId(tplId);
            if (outTplId <= 0) return;

            int needQty = (sub == 1) ? 2 : 3;
            int rate = (sub == 1) ? 50 : 100;
            int curLv = getStoneLevel(tplId);
            int goldCost = getMergeGoldForStoneLevel(curLv);

            if (countItem(p, tplId) < needQty) {
                PacketWriter.sendToast(p.conn, "Cần đủ " + needQty + " viên cùng màu Cấp " + curLv + "!");
                return;
            }
            if (p.gold < goldCost) {
                PacketWriter.sendToast(p.conn, "Không đủ " + String.format("%,d", goldCost) + " Vàng!");
                return;
            }
            if (!p.canFitInBag(outTplId) && countItem(p, tplId) > needQty) {
                PacketWriter.sendToast(p.conn, "Hành trang đã đầy!");
                return;
            }

            p.gold -= goldCost;
            consumeItem(p, tplId, needQty);
            boolean ok = (rate >= 100) || (ThreadLocalRandom.current().nextInt(100) < rate);
            if (ok) {
                p.addItemToBag(new PlayerAccount.ItemInst(outTplId, 1));
                s.mergeStoneIdx = findFirstBagIndex(p, tplId);
                PacketWriter.send(p.conn, 43, out -> out.writeByte(2));
                PacketWriter.sendToast(p.conn, "Ghép " + needQty + " đá (" + rate + "%) THÀNH CÔNG! Nhận 1 Đá "
                        + getColorName(getStoneColor(outTplId)) + " Cấp " + getStoneLevel(outTplId) + "!");
            } else {
                s.mergeStoneIdx = findFirstBagIndex(p, tplId);
                PacketWriter.send(p.conn, 43, out -> out.writeByte(1));
                PacketWriter.sendToast(p.conn, "Ghép 2 đá (50%) THẤT BẠI! Đã mất cả 2 viên đá.");
            }
            syncPlayerAfterForge(p);
            if (!FeatureFlags.ENABLE_WORLD_BOSSES && FeatureFlags.ENABLE_STORY_QUESTS) {
                QuestManager.incrementDaily(p, 4, 1);
            }
            sendMergeStonePreview(p);
        }
    }

    // ==================== 3. CMD 68: GHÉP ĐÁ CỰC QUANG (10 -> 1, 100%) ====================
    private static final int MERGE_AURORA_GOLD = 100_000;

    public static void openMergeAuroraUi(PlayerAccount p) {
        ForgeSystem.sanitizeAllPlayerForgeItems(p);
        PacketWriter.sendBagItems(p.conn, p);
        ForgeSession s = session(p);
        s.mergeAuroraIdx = findFirstBagIndex(p, ITEM_AURORA_SHARD);
        PacketWriter.send(p.conn, 68, out -> out.writeByte(3));
        sendMergeAuroraPreview(p);
    }

    public static void sendMergeAuroraPreview(PlayerAccount p) {
        ForgeSession s = session(p);
        PlayerAccount.ItemInst mat = getBagItem(p, s.mergeAuroraIdx);
        if (mat == null || mat.templateId != ITEM_AURORA_SHARD) { s.mergeAuroraIdx = -1; mat = null; }
        final int totalOwned = (mat != null) ? countItem(p, ITEM_AURORA_SHARD) : 0;
        final PlayerAccount.ItemInst matOut = (mat != null) ? new PlayerAccount.ItemInst(ITEM_AURORA_SHARD, totalOwned) : null;
        final PlayerAccount.ItemInst resOut = (mat != null) ? new PlayerAccount.ItemInst(ITEM_AURORA_STONE, 1) : null;
        PacketWriter.send(p.conn, 68, out -> {
            out.writeByte(0);
            PacketWriter.writeItem(out, matOut);
            PacketWriter.writeItem(out, resOut);
            out.writeInt(matOut != null ? 10 : 0);
            out.writeInt(matOut != null ? 1 : 0);
            out.writeInt(matOut != null ? MERGE_AURORA_GOLD : 0);
            out.writeInt(0);
        });
    }

    public static void handleCmd68(PlayerAccount p, DataInputStream in) throws IOException {
        if (p == null || PlayerTradeManager.rejectIfTrading(p) || Password2Manager.rejectIfLocked(p, "ghép đá cực quang")) return;
        ForgeSession s = session(p);
        byte sub = in.readByte();
        if (sub == 0) {
            int bagIdx = in.readInt();
            PlayerAccount.ItemInst it = getBagItem(p, bagIdx);
            if (it == null || it.templateId != ITEM_AURORA_SHARD) {
                PacketWriter.sendToast(p.conn, "Hãy chọn Mảnh đá cực quang xanh!");
                return;
            }
            s.mergeAuroraIdx = bagIdx;
            sendMergeAuroraPreview(p);
        } else if (sub == 2) {
            s.mergeAuroraIdx = -1;
            sendMergeAuroraPreview(p);
        } else if (sub == 1 || sub == 3) {
            in.readInt();
            int maxTimes = (sub == 3) ? Math.min(countItem(p, ITEM_AURORA_SHARD) / 10, (int) Math.min(Integer.MAX_VALUE, p.gold / MERGE_AURORA_GOLD)) : 1;
            if (maxTimes <= 0 || countItem(p, ITEM_AURORA_SHARD) < 10 || p.gold < MERGE_AURORA_GOLD) {
                PacketWriter.sendToast(p.conn, "Cần ít nhất 10 Mảnh đá cực quang và 100,000 Vàng!");
                return;
            }
            int remainShards = countItem(p, ITEM_AURORA_SHARD) - 10 * maxTimes;
            if (!p.canFitInBag(ITEM_AURORA_STONE) && remainShards > 0) {
                PacketWriter.sendToast(p.conn, "Hành trang đã đầy!");
                return;
            }
            p.gold -= (long) MERGE_AURORA_GOLD * maxTimes;
            consumeItem(p, ITEM_AURORA_SHARD, 10 * maxTimes);
            p.addItemToBag(new PlayerAccount.ItemInst(ITEM_AURORA_STONE, maxTimes));
            s.mergeAuroraIdx = findFirstBagIndex(p, ITEM_AURORA_SHARD);
            PacketWriter.send(p.conn, 68, out -> out.writeByte(2));
            PacketWriter.sendToast(p.conn, "Ghép THÀNH CÔNG " + maxTimes + " viên Đá cực quang xanh!");
            syncPlayerAfterForge(p);
            if (!FeatureFlags.ENABLE_WORLD_BOSSES && FeatureFlags.ENABLE_STORY_QUESTS) {
                QuestManager.incrementDaily(p, 4, 1);
            }
            sendMergeAuroraPreview(p);
        }
    }
}
