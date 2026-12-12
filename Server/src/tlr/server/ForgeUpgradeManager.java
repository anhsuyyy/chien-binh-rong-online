package tlr.server;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.concurrent.ThreadLocalRandom;

import static tlr.server.ForgeConfig.*;

/**
 * Cường Hóa 4 Món Trang Bị Chính (+1 -> +10, cmd=46 tại Bà Hạt Mít #10, <= 400 dòng):
 *  - Lãi kép +10% chỉ số của cấp trước (làm tròn Half-Up: >= .5 lên, < .5 xuống), 2 cấp lên 1 màu viền mới.
 *  - Cấp 1..4 (curLv < 4): đập xịt chỉ mất Vàng & Đá, giữ nguyên cấp và chỉ số gốc.
 *  - Từ cấp 4 trở lên (curLv 4..6): xịt không #239 trở về cấp +4 và giảm -10% chỉ số gốc.
 *  - Từ cấp 7 trở lên (curLv 7..9): xịt không #239 trở về cấp +7 và giảm -10% chỉ số gốc.
 */
public final class ForgeUpgradeManager {
    private ForgeUpgradeManager() {}

    public static void openUpgradeUi(PlayerAccount p) {
        ForgeSystem.sanitizeAllPlayerForgeItems(p);
        PacketWriter.sendBagItems(p.conn, p);
        ForgeSession s = session(p);
        s.upEquipIdx = s.upMatIdx = s.upInsIdx = -1;
        s.upMatQty = 0;
        s.upUserRemovedProtect = false;
        PacketWriter.send(p.conn, 46, out -> out.writeByte(3));
        sendUpgradePreview(p);
    }

    private static void autoFillUpgradeMaterials(PlayerAccount p, ForgeSession s, PlayerAccount.ItemInst eq) {
        if (eq == null) {
            s.upMatIdx = -1;
            s.upMatQty = 0;
            return;
        }
        int curLv = ForgeSystem.getUpgradeLevel(eq);
        if (curLv >= MAX_UPGRADE_LEVEL) {
            s.upMatIdx = -1;
            s.upMatQty = 0;
            s.upInsIdx = -1;
            return;
        }
        int needMat = UPGRADE_STONE_QTY[curLv + 1];
        PlayerAccount.ItemInst curMat = getBagItem(p, s.upMatIdx);
        if (curMat == null || curMat.templateId != ITEM_AURORA_STONE) {
            int autoIdx = findFirstBagIndex(p, ITEM_AURORA_STONE);
            if (autoIdx >= 0) {
                s.upMatIdx = autoIdx;
                s.upMatQty = needMat;
            }
        } else {
            s.upMatQty = needMat;
        }
        if (curLv >= 4 && s.upInsIdx < 0 && !s.upUserRemovedProtect) {
            int protIdx = findFirstBagIndex(p, ITEM_PROTECT_STONE);
            if (protIdx >= 0) s.upInsIdx = protIdx;
        }
    }

    public static void sendUpgradePreview(PlayerAccount p) {
        ForgeSession s = session(p);
        PlayerAccount.ItemInst eq = getBagItem(p, s.upEquipIdx);
        if (eq == null || !isMain4ForgeEquip(eq.templateId)) { s.upEquipIdx = -1; eq = null; }
        if (eq != null) {
            ForgeSystem.repairLegacyForgedOptions(eq);
            autoFillUpgradeMaterials(p, s, eq);
        }
        PlayerAccount.ItemInst mat = getBagItem(p, s.upMatIdx);
        if (mat == null || mat.templateId != ITEM_AURORA_STONE) { s.upMatIdx = -1; s.upMatQty = 0; mat = null; }
        PlayerAccount.ItemInst ins = getBagItem(p, s.upInsIdx);
        if (ins == null || ins.templateId != ITEM_PROTECT_STONE) { s.upInsIdx = -1; ins = null; }

        int curLv = eq != null ? ForgeSystem.getUpgradeLevel(eq) : 0;
        int nextLv = Math.min(MAX_UPGRADE_LEVEL, curLv + 1);
        final int goldCost = (eq != null && curLv < MAX_UPGRADE_LEVEL) ? UPGRADE_GOLD[nextLv] : 0;
        final int needMat = (eq != null && curLv < MAX_UPGRADE_LEVEL) ? UPGRADE_STONE_QTY[nextLv] : 0;
        final int ownedMat = countItem(p, ITEM_AURORA_STONE);
        final float ratePct = (eq != null && curLv < MAX_UPGRADE_LEVEL) ? UPGRADE_RATE[nextLv] : 0f;

        final PlayerAccount.ItemInst eqOut = eq;
        final PlayerAccount.ItemInst matPreview = (mat != null && curLv < MAX_UPGRADE_LEVEL && ownedMat >= needMat)
                ? new PlayerAccount.ItemInst(ITEM_AURORA_STONE, needMat)
                : (mat != null && curLv < MAX_UPGRADE_LEVEL ? new PlayerAccount.ItemInst(ITEM_AURORA_STONE, Math.max(1, ownedMat)) : null);
        final PlayerAccount.ItemInst insPreview = (ins != null && curLv >= 4 && curLv < MAX_UPGRADE_LEVEL)
                ? new PlayerAccount.ItemInst(ins.templateId, 1) : null;
        final float activeRate = (matPreview != null && ownedMat >= needMat) ? ratePct : 0f;

        PacketWriter.send(p.conn, 46, out -> {
            out.writeByte(0);
            PacketWriter.writeItem(out, eqOut);
            PacketWriter.writeItem(out, matPreview);
            PacketWriter.writeItem(out, insPreview);
            out.writeInt(goldCost);
            out.writeFloat(activeRate);
            out.writeFloat(ratePct);
            out.writeInt(needMat);
        });
    }

    public static void handleCmd46(PlayerAccount p, DataInputStream in) throws IOException {
        if (p == null || PlayerTradeManager.rejectIfTrading(p) || Password2Manager.rejectIfLocked(p, "cường hóa trang bị")) return;
        ForgeSession s = session(p);
        byte sub = in.readByte();
        if (sub == 0) {
            int bagIdx = in.readInt();
            int qty = in.readInt();
            PlayerAccount.ItemInst it = getBagItem(p, bagIdx);
            if (it == null) return;
            if (isMain4ForgeEquip(it.templateId)) {
                s.upEquipIdx = bagIdx;
                s.upUserRemovedProtect = false;
                ForgeSystem.repairLegacyForgedOptions(it);
                if (ForgeSystem.getUpgradeLevel(it) >= 4) {
                    int protIdx = findFirstBagIndex(p, ITEM_PROTECT_STONE);
                    if (protIdx >= 0) s.upInsIdx = protIdx;
                } else {
                    s.upInsIdx = -1;
                }
            } else if (it.templateId == ITEM_AURORA_STONE) {
                s.upMatIdx = bagIdx;
                s.upMatQty = Math.max(1, qty);
            } else if (it.templateId == ITEM_PROTECT_STONE) {
                s.upInsIdx = bagIdx;
                s.upUserRemovedProtect = false;
            } else if (TrainingArmorManager.isTrainingArmorId(it.templateId)) {
                PacketWriter.sendToast(p.conn, "Giáp luyện tập không đập cấp! Hãy sang Quốc Vương Namek để Linh Hồn Hóa và Ép Linh Hồn.");
                return;
            } else {
                PacketWriter.sendToast(p.conn, "Chỉ chọn 4 món chính (Áo/Quần/Găng/Giày), Đá cực quang xanh hoặc Đá bảo vệ!");
            }
            sendUpgradePreview(p);
        } else if (sub == 1) {
            int tplId = in.readInt();
            PlayerAccount.ItemInst eq = getBagItem(p, s.upEquipIdx);
            if (eq != null && eq.templateId == tplId) {
                s.upEquipIdx = -1;
                s.upMatIdx = -1;
                s.upInsIdx = -1;
                s.upUserRemovedProtect = false;
            } else if (tplId == ITEM_AURORA_STONE) {
                s.upMatIdx = -1;
                s.upMatQty = 0;
            } else if (tplId == ITEM_PROTECT_STONE) {
                s.upInsIdx = -1;
                s.upUserRemovedProtect = true;
            }
            sendUpgradePreview(p);
        } else if (sub == 2) {
            PlayerAccount.ItemInst eq = getBagItem(p, s.upEquipIdx);
            if (eq == null || !isMain4ForgeEquip(eq.templateId)) {
                PacketWriter.sendToast(p.conn, "Hãy chọn 1 trong 4 món trang bị chính (Áo/Quần/Găng/Giày)!");
                return;
            }
            ForgeSystem.repairLegacyForgedOptions(eq);
            int curLv = ForgeSystem.getUpgradeLevel(eq);
            if (curLv >= MAX_UPGRADE_LEVEL) {
                PacketWriter.sendToast(p.conn, "Trang bị đã đạt cấp tối đa +10!");
                return;
            }
            int nextLv = curLv + 1;
            int gold = UPGRADE_GOLD[nextLv];
            int stones = UPGRADE_STONE_QTY[nextLv];
            int rate = UPGRADE_RATE[nextLv];
            if (p.gold < gold) {
                PacketWriter.sendToast(p.conn, "Không đủ " + String.format("%,d", gold) + " Vàng!");
                return;
            }
            if (countItem(p, ITEM_AURORA_STONE) < stones) {
                PacketWriter.sendToast(p.conn, "Cần đủ " + stones + " viên Đá cực quang xanh!");
                return;
            }
            p.gold -= gold;
            consumeItem(p, ITEM_AURORA_STONE, stones);

            PlayerAccount.ItemInst insBag = getBagItem(p, s.upInsIdx);
            boolean useProtect = (curLv >= 4) && (insBag != null && insBag.templateId == ITEM_PROTECT_STONE);
            boolean ok = ThreadLocalRandom.current().nextInt(100) < rate;
            if (ok) {
                ForgeSystem.setOptParam(eq, OPT_UPGRADE_LEVEL, nextLv);
                ForgeSystem.repairLegacyForgedOptions(eq);
                PacketWriter.send(p.conn, 46, out -> out.writeByte(2));
                PacketWriter.sendToast(p.conn, "Cường hóa thành công lên cấp +" + nextLv + "!");
            } else {
                if (curLv >= 4) {
                    if (useProtect && consumeItem(p, ITEM_PROTECT_STONE, 1)) {
                        s.upInsIdx = findFirstBagIndex(p, ITEM_PROTECT_STONE);
                        PacketWriter.sendToast(p.conn, "Cường hóa thất bại! Đã dùng 1 Đá bảo vệ.");
                    } else {
                        int dropLv = calcUpgradeFailCheckpointLevel(curLv);
                        ForgeSystem.setOptParam(eq, OPT_UPGRADE_LEVEL, dropLv);
                        applyFailBasePenalty10Pct(eq);
                        ForgeSystem.repairLegacyForgedOptions(eq);
                        PacketWriter.sendToast(p.conn, "Cường hóa thất bại! Trang bị về cấp +" + dropLv + " và giảm 10% chỉ số gốc!");
                    }
                } else {
                    PacketWriter.sendToast(p.conn, "Cường hóa thất bại!");
                }
                PacketWriter.send(p.conn, 46, out -> out.writeByte(1));
            }
            syncPlayerAfterForge(p);
            if (!FeatureFlags.ENABLE_WORLD_BOSSES && FeatureFlags.ENABLE_STORY_QUESTS) {
                QuestManager.incrementDaily(p, 4, 1);
            }
            sendUpgradePreview(p);
        }
    }
}
