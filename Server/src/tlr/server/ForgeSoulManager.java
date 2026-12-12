package tlr.server;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

import static tlr.server.ForgeConfig.*;

/**
 * Quản lý Linh Hồn Hóa (1 -> 5 sao, cmd=103) & Ép 7 Linh Hồn Rồng trùng loại (cmd=1, 100% cố định)
 * tại Quốc Vương Namek (#8 Đảo Guru) cho cả 4 món chính + Giáp luyện tập (<= 400 dòng).
 */
public final class ForgeSoulManager {
    private ForgeSoulManager() {}

    private static List<PlayerAccount.ItemInst> ensureSouls(PlayerAccount.ItemInst equip) {
        if (equip.socketSouls == null) equip.socketSouls = new java.util.concurrent.CopyOnWriteArrayList<>();
        return equip.socketSouls;
    }

    // ==================== 1. CMD 103: LINH HỒN HÓA (1 -> 5 SAO / LỖ) ====================
    public static void openSoulAwakenUi(PlayerAccount p) {
        ForgeSystem.sanitizeAllPlayerForgeItems(p);
        PacketWriter.sendBagItems(p.conn, p);
        ForgeSession s = session(p);
        s.awakenEquipIdx = -1;
        PacketWriter.send(p.conn, 103, out -> out.writeByte(2));
        sendSoulAwakenPreview(p);
    }

    public static void sendSoulAwakenPreview(PlayerAccount p) {
        ForgeSession s = session(p);
        PlayerAccount.ItemInst eq = getBagItem(p, s.awakenEquipIdx);
        if (eq == null || !isSoulForgeEquip(eq.templateId)) { s.awakenEquipIdx = -1; eq = null; }
        if (eq != null) ForgeSystem.repairLegacyForgedOptions(eq);

        final PlayerAccount.ItemInst eqOut = eq;
        final String slotLabel;
        final String detail;
        if (eq == null) {
            slotLabel = "[#FFFFFF]Chưa chọn trang bị";
            detail = "[#FFFFFF]Chọn Áo, Quần, Găng, Giày hoặc Giáp luyện tập bên phải.";
        } else {
            int cur = ForgeSystem.getSoulStarCount(eq);
            if (cur >= 5) {
                slotLabel = "[#85FF4D]Đã đạt tối đa 5/5 sao";
                detail = "[#85FF4D]Trang bị đã đạt tối đa 5/5 sao!";
            } else {
                int next = cur + 1;
                slotLabel = "[#FFF600]" + cur + "/5 sao  ->  " + next + "/5 sao";
                detail = "[#FFFFFF]Cấp sao: [#85FF4D]" + cur + "/5[#FFFFFF] -> [#FFF600]" + next + "/5 sao[#FFFFFF]\n"
                       + "Chi phí: [#FFF600]" + String.format("%,d", SOUL_SLOT_GOLD[next]) + " Vàng[#FFFFFF]\n"
                       + "Tỷ lệ: [#85FF4D]" + SOUL_SLOT_RATE[next] + "%[#FFFFFF]";
            }
        }
        PacketWriter.send(p.conn, 103, out -> {
            out.writeByte(0);
            PacketWriter.writeItem(out, eqOut);
            PacketWriter.writeItem(out, null);
            out.writeUTF(slotLabel);
            out.writeUTF("");
            out.writeUTF(detail);
        });
    }

    public static void handleCmd103(PlayerAccount p, DataInputStream in) throws IOException {
        if (p == null || PlayerTradeManager.rejectIfTrading(p) || Password2Manager.rejectIfLocked(p, "linh hồn hóa")) return;
        ForgeSession s = session(p);
        byte sub = in.readByte();
        if (sub == 0) {
            int bagIdx = in.readInt();
            PlayerAccount.ItemInst it = getBagItem(p, bagIdx);
            if (it == null) return;
            if (isSoulForgeEquip(it.templateId)) {
                s.awakenEquipIdx = bagIdx;
                ForgeSystem.repairLegacyForgedOptions(it);
            } else {
                PacketWriter.sendToast(p.conn, "Chỉ chọn 4 món chính (Áo/Quần/Găng/Giày) hoặc Giáp luyện tập!");
            }
            sendSoulAwakenPreview(p);
        } else if (sub == 1) {
            in.readInt();
            s.awakenEquipIdx = -1;
            sendSoulAwakenPreview(p);
        } else if (sub == 2) {
            PlayerAccount.ItemInst eq = getBagItem(p, s.awakenEquipIdx);
            if (eq == null || !isSoulForgeEquip(eq.templateId)) {
                PacketWriter.sendToast(p.conn, "Hãy chọn trang bị cần Linh Hồn Hóa!");
                return;
            }
            ForgeSystem.repairLegacyForgedOptions(eq);
            int cur = ForgeSystem.getSoulStarCount(eq);
            if (cur >= 5) {
                PacketWriter.sendToast(p.conn, "Trang bị đã đạt tối đa 5 sao!");
                return;
            }
            int next = cur + 1;
            int gold = SOUL_SLOT_GOLD[next];
            int rate = SOUL_SLOT_RATE[next];
            if (p.gold < gold) {
                PacketWriter.sendToast(p.conn, "Không đủ " + String.format("%,d", gold) + " Vàng!");
                return;
            }
            p.gold -= gold;
            if (ThreadLocalRandom.current().nextInt(100) < rate) {
                ForgeSystem.setOptParam(eq, OPT_STAR_SLOTS, next);
                ForgeSystem.repairLegacyForgedOptions(eq);
                PacketWriter.send(p.conn, 103, out -> out.writeByte(1));
                PacketWriter.sendToast(p.conn, "Linh hồn hóa thành công!");
                if (next >= 4) {
                    DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(eq.templateId);
                    String eqName = tpl != null ? tpl.name : "trang bị";
                    TlrServerMain.broadcastWorldNotice(
                        p.name + " đã linh hồn hóa thành công " + eqName + " lên " + next + " sao, mọi người đều ngưỡng mộ!"
                    );
                }
            } else {
                PacketWriter.sendToast(p.conn, "Linh hồn hóa thất bại!");
            }
            syncPlayerAfterForge(p);
            sendSoulAwakenPreview(p);
        }
    }

    // ==================== 2. CMD 1: ÉP 7 LINH HỒN RỒNG (CHO PHÉP ÉP TRÙNG LOẠI, 100% CỐ ĐỊNH) ====================
    public static void openSocketSoulUi(PlayerAccount p) {
        ForgeSystem.sanitizeAllPlayerForgeItems(p);
        PacketWriter.sendBagItems(p.conn, p);
        ForgeSession s = session(p);
        s.soulEquipIdx = -1;
        PacketWriter.send(p.conn, 1, out -> out.writeByte(2));
        sendSocketSoulPreview(p);
    }

    public static void sendSocketSoulPreview(PlayerAccount p) {
        ForgeSession s = session(p);
        PlayerAccount.ItemInst eq = getBagItem(p, s.soulEquipIdx);
        if (eq == null || !isSoulForgeEquip(eq.templateId)) { s.soulEquipIdx = -1; eq = null; }
        if (eq != null) ForgeSystem.repairLegacyForgedOptions(eq);
        final PlayerAccount.ItemInst eqOut = eq;
        final List<PlayerAccount.ItemInst> souls = (eq != null) ? ensureSouls(eq) : Collections.emptyList();

        PacketWriter.send(p.conn, 1, out -> {
            out.writeByte(0);
            PacketWriter.writeItem(out, eqOut);
            for (int i = 0; i < 5; i++) {
                PacketWriter.writeItem(out, i < souls.size() ? souls.get(i) : null);
            }
        });
    }

    public static void handleCmd1(PlayerAccount p, DataInputStream in) throws IOException {
        if (p == null || PlayerTradeManager.rejectIfTrading(p) || Password2Manager.rejectIfLocked(p, "ép linh hồn")) return;
        ForgeSession s = session(p);
        byte sub = in.readByte();
        if (sub == 0) {
            int bagIdx = in.readInt();
            PlayerAccount.ItemInst it = getBagItem(p, bagIdx);
            if (it == null || !isSoulForgeEquip(it.templateId)) {
                PacketWriter.sendToast(p.conn, "Hãy chọn 4 món chính (Áo/Quần/Găng/Giày) hoặc Giáp luyện tập!");
                return;
            }
            ForgeSystem.repairLegacyForgedOptions(it);
            s.soulEquipIdx = bagIdx;
            sendSocketSoulPreview(p);
        } else if (sub == 1) {
            s.soulEquipIdx = -1;
            sendSocketSoulPreview(p);
        } else if (sub == 2) {
            int bagIdx = in.readInt();
            PlayerAccount.ItemInst eq = getBagItem(p, s.soulEquipIdx);
            PlayerAccount.ItemInst soul = getBagItem(p, bagIdx);
            if (eq == null || !isSoulForgeEquip(eq.templateId)) {
                PacketWriter.sendToast(p.conn, "Hãy đặt trang bị vào ô giữa trước!");
                return;
            }
            if (soul == null || !isValidStarSocketGem(soul.templateId)) {
                PacketWriter.sendToast(p.conn, "Chỉ được ép 7 Linh Hồn Rồng hoặc 7 Ngọc Rồng (1-7 sao)!");
                return;
            }
            ForgeSystem.repairLegacyForgedOptions(eq);
            int slots = ForgeSystem.getSoulStarCount(eq);
            List<PlayerAccount.ItemInst> souls = ensureSouls(eq);
            if (slots <= 0) {
                PacketWriter.sendToast(p.conn, "Trang bị chưa mở sao! Hãy Linh Hồn Hóa mở 1-5 sao trước.");
                return;
            }
            if (souls.size() >= slots) {
                PacketWriter.sendToast(p.conn, "Đã ép kín " + souls.size() + "/" + slots + " lỗ Linh Hồn!");
                return;
            }
            int sid = soul.templateId;
            if (!consumeItem(p, sid, 1)) return;
            souls.add(new PlayerAccount.ItemInst(sid, 1));
            ForgeSystem.repairLegacyForgedOptions(eq);
            PacketWriter.send(p.conn, 1, out -> out.writeByte(1));
            PacketWriter.sendToast(p.conn, isDragonBallSocketId(sid) ? "Ép Ngọc Rồng vào lỗ sao thành công!" : "Ép Linh Hồn Rồng thành công!");
            syncPlayerAfterForge(p);
            sendSocketSoulPreview(p);
        } else if (sub == 3) {
            in.readInt();
            PacketWriter.sendToast(p.conn, "Linh Hồn Rồng đã ép cố định, không thể tháo!");
        }
    }
}
