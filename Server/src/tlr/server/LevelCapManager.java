package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

import static tlr.server.GameWorld.*;
import static tlr.server.CombatDamageEngine.*;

/**
 * Quản lý Mở Giới Hạn Level (Lv.50 -> 60 -> 70 -> 80 MAX) tại Quốc Vương Namek (#8 Đảo Guru).
 */
public final class LevelCapManager {
    private LevelCapManager() {}

    static String formatRemainDuration(long remMs) {
        long totalSec = Math.max(1L, (remMs + 999L) / 1000L);
        long hrs = totalSec / 3600L;
        long mins = (totalSec % 3600L) / 60L;
        long secs = totalSec % 60L;
        if (hrs > 0) return hrs + "h " + mins + "p " + secs + "s";
        if (mins > 0) return mins + "p " + secs + "s";
        return secs + "s";
    }

    static void openGuruLevelCapMenu(PlayerAccount p, String portraitStr, String npcName) {
        int curCap = p.getEffectiveLevelCap();
        int nextCap = p.getNextLevelCap();
        if (curCap >= 80 || nextCap < 0) {
            NpcDialogueManager.openNpcMenu(p, 8, portraitStr, npcName,
                "Con đã khai phá toàn bộ giới hạn sức mạnh lên mốc tối đa Lv.80 MAX rồi!",
                new String[]{"Đóng"});
            return;
        }
        int hours = p.getNormalUnlockHours();
        int gemCost = p.getInstantUnlockGemCost();
        long nowMs = System.currentTimeMillis();
        if (p.levelCapUnlockUntilMs > nowMs) {
            NpcDialogueManager.openNpcMenu(p, 8, portraitStr, npcName,
                "Con đang trong quá trình khai phá giới hạn Lv." + curCap + " → Lv." + nextCap
                    + "\n⏳ Thời gian còn lại: " + formatRemainDuration(p.levelCapUnlockUntilMs - nowMs)
                    + " (chỉ tính khi online, thoát game tạm dừng).\nCon có muốn dùng " + gemCost + " Ngọc xanh để hoàn tất ngay lập tức không?",
                new String[]{
                    "Mở nhanh (" + gemCost + " Ngọc xanh)",
                    "Đóng"
                });
            return;
        }
        if (p.level < curCap) {
            NpcDialogueManager.openNpcMenu(p, 8, portraitStr, npcName,
                "Cấp độ hiện tại của con là Lv." + p.level + "/" + curCap
                    + ".\nHãy tu luyện đạt đến mốc Lv." + curCap + " rồi quay lại gặp ta để mở khóa lên Lv." + nextCap + " nhé!"
                    + "\n(Mốc Lv." + curCap + " → Lv." + nextCap + ": Mở thường miễn phí " + hours + " tiếng online hoặc Mở nhanh " + gemCost + " Ngọc xanh)",
                new String[]{"Đóng"});
            return;
        }
        NpcDialogueManager.openNpcMenu(p, 8, portraitStr, npcName,
            "Con đã đạt mốc giới hạn Lv." + curCap + "! Hãy chọn cách khai phá lên mốc Lv." + nextCap + ":\n"
                + "• Mở thường: Miễn phí (đếm ngược " + hours + " tiếng online, thoát game không tính giờ)\n"
                + "• Mở nhanh: Hoàn tất tức thì với " + gemCost + " Ngọc xanh (Đang có: " + p.gem + " Ngọc)",
            new String[]{
                "Mở thường (Miễn phí - " + hours + " giờ)",
                "Mở nhanh (" + gemCost + " Ngọc xanh)",
                "Đóng"
            });
    }

    static void handleGuruNormalUnlock(PlayerAccount p, String portraitStr, String npcName) {
        int curCap = p.getEffectiveLevelCap();
        int nextCap = p.getNextLevelCap();
        if (curCap >= 80 || nextCap < 0) return;
        long nowMs = System.currentTimeMillis();
        if (p.levelCapUnlockUntilMs > nowMs) {
            PacketWriter.sendToast(p.conn, "Đang đếm ngược mở giới hạn (còn " + formatRemainDuration(p.levelCapUnlockUntilMs - nowMs) + ")!");
            return;
        }
        if (p.level < curCap) {
            PacketWriter.sendToast(p.conn, "Bạn cần đạt Lv." + curCap + " mới có thể bắt đầu mở giới hạn!");
            return;
        }
        int hours = p.getNormalUnlockHours();
        p.levelCapUnlockUntilMs = nowMs + hours * 3600_000L;
        p.savedLevelCapUnlockRemMs = hours * 3600_000L;
        p.save();
        PacketWriter.sendHudBuffTimers(p);
        NpcDialogueManager.openNpcMenu(p, 8, portraitStr, npcName,
            "Ta đã bắt đầu truyền nội lực khai phá giới hạn Lv." + curCap + " → Lv." + nextCap + " cho con!\n"
                + "⏳ Thời gian mở: " + hours + " tiếng online (hiển thị đếm ngược dưới thanh máu, thoát game sẽ tạm dừng).",
            new String[]{"Đóng"});
    }

    static void handleGuruInstantUnlock(PlayerAccount p, String portraitStr, String npcName) {
        int curCap = p.getEffectiveLevelCap();
        int nextCap = p.getNextLevelCap();
        if (curCap >= 80 || nextCap < 0) return;
        long nowMs = System.currentTimeMillis();
        if (p.level < curCap && p.levelCapUnlockUntilMs <= nowMs) {
            PacketWriter.sendToast(p.conn, "Bạn cần đạt Lv." + curCap + " mới có thể mở giới hạn!");
            return;
        }
        int gemCost = p.getInstantUnlockGemCost();
        if (p.gem < gemCost) {
            PacketWriter.sendToast(p.conn, "Không đủ Ngọc xanh! Cần " + gemCost + " Ngọc (hiện có " + p.gem + " Ngọc).");
            return;
        }
        p.gem -= gemCost;
        p.levelCap = nextCap;
        p.levelCapUnlockUntilMs = 0L;
        p.savedLevelCapUnlockRemMs = 0L;
        p.save();
        PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
        PacketWriter.sendToast(p.conn, "Khai phá thành công! Giới hạn cấp độ đã tăng lên Lv." + nextCap + "!");
        NpcDialogueManager.openNpcMenu(p, 8, portraitStr, npcName,
            "Tuyệt vời! Sức mạnh tiềm ẩn của con đã bùng nổ, giới hạn cấp độ mới là Lv." + nextCap + (nextCap >= 80 ? " MAX!" : "!"),
            new String[]{"Đóng"});
    }
}
