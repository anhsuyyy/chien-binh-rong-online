package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

import static tlr.server.GameWorld.*;

/**
 * Quản lý Hội thoại Menu NPC V2, Mở Giới Hạn Level (Quốc Vương Namek #8) & Di chuyển Tàu Vũ Trụ / Capsule.
 */
public final class NpcTravelManager {
    private NpcTravelManager() {}

    // === NPC INTERACTION, HD PORTRAITS & DIALOGUE (cmd=54, 61, 89) ===
    // 100% Authentic Tinh Linh Rồng (71 maps, 5 planets + Phó bản Doanh Trại Độc Nhãn):
    //  - 3 starter spaceports (#8/#20 Brief, #3 Neiru, #13 Ginger): ONLY travel between Trái Đất / Namếc / Xayda (+ Về nhà).
    //  - Bardock (#31 at #13 Làng Kakarot): gateway to Hành tinh Kanassa (#49..#51).
    //  - Vua Vegeta (#9 at #13 Làng Kakarot): gateway to Hành tinh Vampa (#60..#65).
    //  - Lính canh tháp (#35 at #19 Rừng Karin): opens Phó bản Doanh Trại Độc Nhãn (7 rooms, 30 min, room-clear lock!).

    private static String[] withOptionalQuest(boolean isQuestTarget, String... baseOpts) {
        if (!isQuestTarget) return baseOpts;
        String[] out = new String[baseOpts.length + 1];
        out[0] = "Báo cáo nhiệm vụ";
        System.arraycopy(baseOpts, 0, out, 1, baseOpts.length);
        return out;
    }

    public static void handleNpcTalk(PlayerAccount p, int npcTemplateId) {
        p.lastNpcId = npcTemplateId;
        DataMain.NpcTemplateDef npc = DataMain.NPCS.get(npcTemplateId);
        String npcName = npc != null ? npc.name : "NPC";
        String portraitStr = npc != null && npc.portraitFrame > 0 ? String.valueOf(npc.portraitFrame) : "10456";

        if (npcTemplateId == ForgeSystem.NPC_BABA) { // Bà Hạt Mít / Thầy bói Baba (#10 tại #28 Đảo Kame)
            if (!FeatureFlags.ENABLE_FORGE) {
                openNpcMenu(p, npcTemplateId, portraitStr, "Bà Hạt Mít",
                    "Chào chiến binh " + p.name + "! Lò rèn nâng cấp trang bị tại Đảo Kame đang chuẩn bị khai mở.",
                    new String[]{"Hồi phục HP & MP", "Đóng"});
                return;
            }
            openNpcMenu(p, npcTemplateId, portraitStr, "Bà Hạt Mít",
                "Ta chuyên Cường hóa cấp trang bị ([+1]→[+7]), Khảm/Tháo 5 loại Đá Ngũ Sắc và Ghép Đá cho 5 món: Áo, Quần, Găng, Giày, Giáp luyện tập!",
                new String[]{
                    "Cường hóa (+1→+7)",
                    "Khảm & Tháo Đá (5 ô)",
                    "Ghép Đá Khảm (3→1)",
                    "Ghép Đá Cực Quang (10→1)",
                    "Cửa hàng Đá & Bảo vệ",
                    "Đóng"
                });
            return;
        }
        if (npcTemplateId == 8) { // Quốc Vương Namek (#8 tại #4 Đảo Guru): Mở giới hạn Level (+ Linh Hồn khi mở Forge)
            boolean isQuest8 = FeatureFlags.ENABLE_STORY_QUESTS && QuestManager.isQuestTargetNpc(p, npcTemplateId);
            int curCap = p.getEffectiveLevelCap();
            int nextCap = p.getNextLevelCap();
            long nowMs = System.currentTimeMillis();
            String capStatus;
            if (curCap >= 80) {
                capStatus = "Giới hạn cấp độ của con đã đạt tối đa Lv.80 MAX!";
            } else if (p.levelCapUnlockUntilMs > nowMs) {
                capStatus = "Đang khai phá giới hạn Lv." + curCap + " → Lv." + nextCap
                    + " (còn " + formatRemainDuration(p.levelCapUnlockUntilMs - nowMs) + " online, thoát game tạm dừng).";
            } else {
                capStatus = "Giới hạn hiện tại: Lv." + curCap + "/80 (Cấp của con: Lv." + p.level + ").";
            }
            if (!FeatureFlags.ENABLE_FORGE) {
                openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                    "Chào chiến binh " + p.name + "! " + capStatus
                        + "\nTa nắm giữ bí thuật Khai phá giới hạn sức mạnh từ Lv.50 lên Lv.80 MAX!",
                    withOptionalQuest(isQuest8,
                        "Mở giới hạn Level",
                        "Hồi phục HP & MP",
                        "Đóng"));
            } else {
                openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                    "Chào chiến binh " + p.name + "! " + capStatus
                        + "\nTa nắm giữ bí thuật Khai phá giới hạn sức mạnh, Linh Hồn Hóa (1→5 sao) và Ép Linh Hồn Rồng!",
                    withOptionalQuest(isQuest8,
                        "Mở giới hạn Level",
                        "Linh Hồn Hóa (1→5 sao)",
                        "Ép Linh Hồn Rồng",
                        "Cửa hàng Linh Hồn",
                        "Đóng"));
            }
            return;
        }
        if (npcTemplateId == 25) { // Mr. Satan (#25 tại #28 Đảo Kame)
            boolean isQuest25 = FeatureFlags.ENABLE_STORY_QUESTS && QuestManager.isQuestTargetNpc(p, npcTemplateId);
            openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                "Hahaha! Ta là nhà vô địch thế giới Mr. Satan! Cửa hàng của ta tại Đảo Kame có đủ trang bị và vật phẩm hỗ trợ!",
                withOptionalQuest(isQuest25, "Cửa hàng", "Hồi phục HP & MP", "Đóng"));
            return;
        }
        if (npcTemplateId == 16) { // Thần mèo Karin (#16 tại #17 Tháp Karin — đã bỏ chức năng Bùa)
            boolean isQuest16 = FeatureFlags.ENABLE_STORY_QUESTS && QuestManager.isQuestTargetNpc(p, npcTemplateId);
            openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                "Meow! Leo lên được Tháp Karin là khá lắm! Hãy rèn luyện thật vững vàng trước khi bước lên Thần Điện nhé!",
                withOptionalQuest(isQuest16, "Hồi phục HP & MP", "Đóng"));
            return;
        }
        if (npcTemplateId == 23) { // Rương đồ
            if (FeatureFlags.ENABLE_STORY_QUESTS && p.mainQuestId == 3 && p.mainQuestStep == 1) {
                p.mainQuestStep = 2;
                p.mainQuestProgress = 0;
                PacketWriter.sendMainQuest(p.conn, p);
                p.save();
            }
            PacketWriter.send(p.conn, 45, null);
            return;
        }
        if (npcTemplateId == 20 || npcTemplateId == 21 || npcTemplateId == 22) { // Cây Đậu thần
            openNpcMenu(p, npcTemplateId, portraitStr, "Đậu thần",
                "Cây đậu thần Senzu đang kết trái xanh tươi, giúp hồi phục sinh lực và năng lượng.",
                new String[]{"Thu hoạch", "Nâng cấp", "Đóng"});
            return;
        }

        boolean isQuestTarget = FeatureFlags.ENABLE_STORY_QUESTS && QuestManager.isQuestTargetNpc(p, npcTemplateId);

        if (npcTemplateId == 1 || npcTemplateId == 2 || npcTemplateId == 3) {
            openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                FeatureFlags.ENABLE_STORY_QUESTS ? buildElderGreeting(p) : ("\"Chào con " + p.name + "! Hãy kiên trì rèn luyện để trở thành chiến binh mạnh nhất nhé!\""),
                FeatureFlags.ENABLE_STORY_QUESTS
                    ? new String[]{"Nói chuyện", "Hồi phục HP & MP", "Đóng"}
                    : new String[]{"Hồi phục HP & MP", "Đóng"});
            return;
        }

        // 1. Phó bản Doanh Trại Độc Nhãn — Cổng vào tại #19 Rừng Karin (Lính canh tháp #35)
        if (npcTemplateId == 35 && p.mapId == DoanhTraiDungeon.ENTRY_NPC_MAP_ID) {
            if (!FeatureFlags.ENABLE_DOANH_TRAI) {
                openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                    "Khu vực Trại Độc Nhãn phía trước đang được phong tỏa.",
                    new String[]{"Hồi phục HP & MP", "Đóng"});
                return;
            }
            openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                DoanhTraiDungeon.describeStatusForPlayer(p),
                withOptionalQuest(isQuestTarget, "Vào Phó bản Trại Độc Nhãn (30 phút)", "Hồi phục HP & MP", "Đóng"));
            return;
        }
        // Bên trong Phó bản Doanh Trại Độc Nhãn (#38 Độc nhãn #29 / Lính canh tháp #35, #70 Lính canh tháp #35)
        if ((npcTemplateId == 29 || npcTemplateId == 35) && WorldRegions.isDoanhTraiMap(p.mapId)) {
            openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                DoanhTraiDungeon.describeStatusForPlayer(p),
                withOptionalQuest(isQuestTarget, "Rời Phó bản (Về Rừng Karin)", "Hồi phục HP & MP", "Đóng"));
            return;
        }

        // 1b. Return from Hành tinh Cold (#54 Làng Jingle) -> 3 hành tinh khởi đầu (#8 / #3 / #13)
        if (npcTemplateId == 13 && p.mapId == 54) {
            openNpcMenu(p, npcTemplateId, portraitStr, "NPC Vận chuyển",
                "Vùng Tuyết Hành tinh Cold lạnh thấu xương! Chiến binh " + p.name + " muốn bay về hành tinh nào?",
                withOptionalQuest(isQuestTarget, "Về Làng Aru (Trái Đất)", "Về Làng Neiru (Namếc)", "Về Làng Kakarot (Xayda)", "Đóng"));
            return;
        }

        // 2. 3 Trạm tàu sơ cấp (#8/#20 Brief, #3 Neiru, #13 Ginger): đi lại giữa 3 hành tinh + Hành tinh Cold (#54)
        if (npcTemplateId == 11 || npcTemplateId == 12 || npcTemplateId == 13) {
            if (isQuestTarget) {
                openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                    "Phi thuyền trạm trung chuyển sẵn sàng đưa chiến binh " + p.name + " qua lại giữa các hành tinh!",
                    new String[]{"Báo cáo nhiệm vụ", "Tàu vũ trụ", "Đóng"});
            } else {
                openStarterSpaceportMenu(p);
            }
            return;
        }

        // 3. Hành tinh Kanassa (#49..#51) — đi qua Bardock (#31) tại Làng Kakarot (#13, Xayda)
        if (npcTemplateId == 31 && p.mapId == 13) {
            openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                "Ta là Bardock! Biệt đội Saiyan từng chiến đấu ác liệt tại Hành tinh Kanassa. Chiến binh " + p.name + " muốn hành quân tới Kanassa không?",
                withOptionalQuest(isQuestTarget, "Đến Hành tinh Kanassa", "Hồi phục HP & MP", "Đóng"));
            return;
        }

        // 4. Hành tinh Vampa (#60..#65) — đi qua Vua Vegeta (#9) tại Làng Kakarot (#13, Xayda)
        if (npcTemplateId == 9 && p.mapId == 13) {
            openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                "Hừ! Hành tinh Vampa đầy quái thú hoang dã là nơi ta đã đày tên Broly ra đó. Chiến binh " + p.name + " có dám tới Vampa thử sức không?",
                withOptionalQuest(isQuestTarget, "Đến Hành tinh Vampa", "Hồi phục HP & MP", "Đóng"));
            return;
        }

        // 5. Return NPCs tại Hành tinh Kanassa (#49) & Hành tinh Vampa (#60, #63) -> Về Làng Kakarot (#13, Xayda)
        if ((npcTemplateId == 33 || npcTemplateId == 34) && (p.mapId == 49 || p.mapId == 60 || p.mapId == 63)) {
            String planetMsg = (p.mapId == 49)
                ? "Tàu thoát hiểm tại Hành tinh Kanassa luôn sẵn sàng, chiến binh " + p.name + "! Cậu muốn bay về Làng Kakarot không?"
                : "Hành tinh Vampa khắc nghiệt và đầy hiểm nguy, chiến binh " + p.name + "! Cậu muốn bay về Làng Kakarot không?";
            openNpcMenu(p, npcTemplateId, portraitStr, npcName, planetMsg,
                withOptionalQuest(isQuestTarget, "Về Làng Kakarot (Xayda)", "Hồi phục HP & MP", "Cửa hàng", "Đóng"));
            return;
        }

        // 6. Regular Shop NPCs (Bulma #4, Dende #5, Appule #6, Launch #19)
        if (npcTemplateId == 4 || npcTemplateId == 5 || npcTemplateId == 6 || npcTemplateId == 19) {
            openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                "Xin chào " + p.name + "! Cửa hàng có đầy đủ võ phục, trang bị và vật phẩm hỗ trợ cho " + p.getClassDisplayName() + ".",
                withOptionalQuest(isQuestTarget, "Cửa hàng", "Đóng"));
            return;
        }

        // 7. Default NPCs (Quy lão Kame, Quốc vương Namek, Bora, Thần mèo Karin, Thượng đế, Suno, Dr. Flappe...)
        openNpcMenu(p, npcTemplateId, portraitStr, npcName,
            "Chào chiến binh " + p.name + "! Hãy chăm chỉ tu luyện để vượt qua mọi giới hạn sức mạnh.",
            withOptionalQuest(isQuestTarget, "Hồi phục HP & MP", "Cửa hàng", "Đóng"));
    }

    private static String buildElderGreeting(PlayerAccount p) {
        if (p.mainQuestId == 1 && p.mainQuestStep == 1) {
            return "\"Ồ! Chào con... Ta đã không nghĩ rằng lại có khách đến chơi nơi hẻo lánh này.\"";
        }
        if (p.mainQuestId == 1 && p.mainQuestStep == 5) {
            return "\"Tốt lắm! Con đã biết cách sử dụng đậu thần Senzu rồi đó.\"";
        }
        if (p.mainQuestId == 2 && p.mainQuestStep == 2) {
            return "\"Đòn đánh rất dứt khoát! Ta đã chuẩn bị sẵn một bộ võ phục cho con trong Rương đồ.\"";
        }
        if (p.mainQuestId == 3 && p.mainQuestStep == 6) {
            return "\"Tuyệt vời! Bây giờ con đã sẵn sàng bước ra thế giới rộng lớn rồi!\"";
        }
        return "\"Chào con " + p.name + "! Hãy kiên trì rèn luyện để trở thành chiến binh mạnh nhất nhé!\"";
    }

    public static void handleNpcMenuSelect(PlayerAccount p, int optionIndex) {
        String[] prevOpts = p.lastNpcMenuOpts;
        p.lastNpcMenuOpts = null;
        String chosen = (prevOpts != null && optionIndex >= 0 && optionIndex < prevOpts.length)
            ? prevOpts[optionIndex].trim() : null;
        if (chosen == null || "Đóng".equalsIgnoreCase(chosen)) {
            return;
        }

        int npcId = p.lastNpcId;
        DataMain.NpcTemplateDef npc = DataMain.NPCS.get(npcId);
        String npcName = npc != null ? npc.name : "NPC";
        String portraitStr = npc != null && npc.portraitFrame > 0 ? String.valueOf(npc.portraitFrame) : "10456";

        if (npcId == ForgeSystem.NPC_BABA) {
            if ("Hồi phục HP & MP".equals(chosen)) {
                healPlayerFull(p);
                return;
            }
            if (!FeatureFlags.ENABLE_FORGE) return;
            if (chosen.startsWith("Cường hóa")) ForgeSystem.openUpgradeUi(p);
            else if (chosen.startsWith("Khảm & Tháo Đá") || chosen.startsWith("Khảm Đá") || chosen.startsWith("Tháo Đá")) ForgeSystem.openSocketStoneUi(p);
            else if (chosen.startsWith("Ghép Đá Cực Quang")) ForgeSystem.openMergeAuroraUi(p);
            else if (chosen.startsWith("Ghép Đá")) ForgeSystem.openMergeStoneUi(p);
            else if (chosen.startsWith("Cửa hàng Đá")) ShopManager.openBabaForgeShop(p);
            return;
        }
        if (npcId == 8) {
            if ("Hồi phục HP & MP".equals(chosen)) {
                healPlayerFull(p);
                return;
            }
            if ("Báo cáo nhiệm vụ".equals(chosen)) {
                if (!FeatureFlags.ENABLE_STORY_QUESTS) return;
                String reply = QuestManager.handleQuestStepOrTurnIn(p, npcId);
                if (reply != null) openNpcMenu(p, npcId, portraitStr, npcName, reply, new String[]{"Đóng"});
                return;
            }
            if (chosen.startsWith("Mở giới hạn Level")) {
                openGuruLevelCapMenu(p, portraitStr, npcName);
                return;
            }
            if (chosen.startsWith("Mở thường (Miễn phí")) {
                handleGuruNormalUnlock(p, portraitStr, npcName);
                return;
            }
            if (chosen.startsWith("Mở nhanh (")) {
                handleGuruInstantUnlock(p, portraitStr, npcName);
                return;
            }
            if (!FeatureFlags.ENABLE_FORGE) return;
            if (chosen.startsWith("Linh Hồn Hóa")) {
                ForgeSystem.openSoulAwakenUi(p);
                return;
            }
            if (chosen.startsWith("Ép Linh Hồn") || chosen.startsWith("Khảm Linh Hồn")) {
                ForgeSystem.openSocketSoulUi(p);
                return;
            }
            if (chosen.startsWith("Cửa hàng Linh Hồn")) {
                ShopManager.openGuruSoulShop(p);
                return;
            }
            return;
        }
        if (npcId == 20 || npcId == 21 || npcId == 22) {
            if ("Thu hoạch".equals(chosen)) {
                int slot = p.addItemToBag(new PlayerAccount.ItemInst(193, 5));
                p.magicTreeLastHarvestMs = System.currentTimeMillis();
                PacketWriter.sendBagItems(p.conn, p);
                PacketWriter.sendItemShortcuts(p.conn, p);
                sendMagicTreeInfo(p.conn, p, npcId);
                PacketWriter.sendToast(p.conn, slot >= 0 ? "Thu hoạch được 5 Đậu thần cấp 1!" : "Hành trang đã đầy!");
                QuestManager.incrementDaily(p, 2, 1);
                if (p.mainQuestId == 1 && p.mainQuestStep == 2) {
                    p.mainQuestStep = 3;
                    p.mainQuestProgress = 0;
                    PacketWriter.sendMainQuest(p.conn, p);
                }
                p.save();
            } else if ("Nâng cấp".equals(chosen)) {
                PacketWriter.sendToast(p.conn, "Cây đậu thần hiện đang ở Cấp 1 (5/5 hạt).");
            }
            return;
        }

        if (npcId == 1 || npcId == 2 || npcId == 3) {
            if ("Nói chuyện".equals(chosen)) {
                String reply = QuestManager.handleQuestStepOrTurnIn(p, npcId);
                if (reply != null) {
                    openNpcMenu(p, npcId, portraitStr, npcName, reply, new String[]{"Đóng"});
                } else {
                    QuestManager.QuestView qv = QuestManager.buildMainQuestView(p);
                    openNpcMenu(p, npcId, portraitStr, npcName,
                        "\"Nhiệm vụ hiện tại: " + qv.title + " — " + qv.steps[qv.curStepIdx][0] + ". Hãy hoàn thành rồi quay lại gặp ta nhé!\"",
                        new String[]{"Đóng"});
                }
            } else if ("Hồi phục HP & MP".equals(chosen)) {
                healPlayerFull(p);
            }
            return;
        }

        switch (chosen) {
            case "Báo cáo nhiệm vụ": {
                String reply = QuestManager.handleQuestStepOrTurnIn(p, npcId);
                if (reply != null) {
                    openNpcMenu(p, npcId, portraitStr, npcName, reply, new String[]{"Đóng"});
                }
                return;
            }
            case "Tàu vũ trụ":
            case "Tàu vũ trụ (3 hành tinh)":
                openStarterSpaceportMenu(p);
                return;
            case "Vào Phó bản Trại Độc Nhãn (30 phút)":
                DoanhTraiDungeon.openOrEnter(p);
                return;
            case "Rời Phó bản (Về Rừng Karin)":
                DoanhTraiDungeon.leaveDungeon(p, "Bạn đã rời Phó bản Trại Độc Nhãn về Rừng Karin.");
                return;
            case "Đến Hành tinh Cold":
                travelViaNpc(p, 54, 1400f);
                return;
            case "Về Làng Aru (Trái Đất)":
                travelViaNpc(p, 8, 2790f);
                return;
            case "Về Làng Neiru (Namếc)":
                travelViaNpc(p, 3, 3100f);
                return;
            case "Đến Hành tinh Kanassa":
                travelViaNpc(p, 49, 620f);
                return;
            case "Đến Hành tinh Vampa":
                travelViaNpc(p, 60, 620f);
                return;
            case "Về Làng Kakarot (Xayda)":
                travelViaNpc(p, 13, 2500f);
                return;
            case "Hồi phục HP & MP":
                healPlayerFull(p);
                return;
            case "Cửa hàng":
                ShopManager.openClassShop(p);
                return;
            default:
                return;
        }
    }

    private static void travelViaNpc(PlayerAccount p, int targetMapId, float targetX) {
        String gateMsg = QuestManager.checkMapGateReason(p, targetMapId);
        if (gateMsg != null) {
            PacketWriter.sendToast(p.conn, gateMsg);
            return;
        }
        if (!canUseShip(p)) return;
        DataMain.MapDef md = DataMain.MAPS.get(targetMapId);
        if (md == null) return;
        p.shipMenu = null;
        float sx = Math.max(160f, Math.min(md.pixelW - 160f, targetX));
        float sy = md.findGroundY(sx) + 68f;
        joinZoneAndSendMap(p, targetMapId, pickZoneForMapChange(targetMapId), sx, sy, true);
    }

    private static void healPlayerFull(PlayerAccount p) {
        boolean wasDead = (p.hp <= 0);
        ZoneInstance z = getZone(p.mapId, p.zoneId);
        if (wasDead) {
            ensureHumanFormOnRevive(z, p);
        }
        p.hp = p.maxHp;
        p.mp = p.maxMp;
        p.stamina = p.maxStamina;
        PacketWriter.send(p.conn, 52, out -> {
            out.writeByte(11);
            out.writeInt(p.stamina);
            out.writeInt(p.maxStamina);
        });
        PacketWriter.sendHpMpUpdate(p.conn, p);
        if (wasDead) {
            PacketWriter.send(p.conn, 30, out -> out.writeByte(0));
            z.broadcast(17, out -> { out.writeByte(1); out.writeInt(p.playerId); });
        } else {
            z.broadcast(17, out -> { out.writeByte(0); out.writeInt(p.playerId); });
        }
        PacketWriter.sendToast(p.conn, "Đã hồi phục 100% HP, KI và Thể lực!");
        p.save();
    }

    private static void openNpcMenu(PlayerAccount p, int npcId, String avatar, String title, String text, String[] options) {
        p.lastNpcMenuOpts = options;
        PacketWriter.send(p.conn, 54, out -> {
            out.writeByte(1);
            out.writeInt(npcId);
            out.writeUTF(avatar);
            out.writeUTF(title);
            out.writeUTF(text);
            out.writeByte(options.length);
            for (String op : options) out.writeUTF(op);
        });
    }

    /** Convenience alias used by /tau & /tram commands: opens authentic Capsule menu (3 starter planets only). */
    public static void openSpaceshipMenu(PlayerAccount p) {
        openCapsuleMenu(p);
    }

    /**
     * 3 Starter Spaceports (Brief #8/#20, Neiru #3, Ginger #13):
     * Travels between Trái Đất, Namếc, Xayda, and Vùng Tuyết / Hành tinh Cold (#54 Làng Jingle).
     */
    public static void openStarterSpaceportMenu(PlayerAccount p) {
        int homeMap = WorldConfig.homeMapForClass(p.classId);
        DataMain.MapDef homeMd = DataMain.MAPS.get(homeMap);
        WorldRegions.Planet here = WorldRegions.planetOfMap(p.mapId);

        List<int[]> rows = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        rows.add(new int[]{0, homeMap, 0, 0});
        labels.add("Về nhà (" + (homeMd != null ? homeMd.name : ("Map " + homeMap)) + ")");

        for (WorldRegions.Planet pl : WorldRegions.PLANETS) {
            if (!pl.starterPlanet && pl.id != WorldRegions.COLD) continue;
            DataMain.MapDef entryMd = DataMain.MAPS.get(pl.entryMapId);
            String destName = entryMd != null ? entryMd.name : ("Map " + pl.entryMapId);
            String label = "Hành tinh " + pl.name + " (" + destName + ")";
            if (here != null && here.id == pl.id) label += " (đang ở đây)";
            if (QuestManager.checkMapGateReason(p, pl.entryMapId) != null) label = "[Khóa] " + label;
            rows.add(new int[]{1, pl.entryMapId, Math.round(pl.entryX), 0});
            labels.add(label);
        }
        sendShipMenu(p, rows, labels);
    }

    private static final int[][] CAPSULE_HUBS = new int[][]{
        {8,  2790}, // Làng Aru (Trái Đất)
        {28, 1050}, // Đảo Kame (Trái Đất)
        {20, 1750}, // Thành phố phía tây (Trái Đất)
        {30, 1850}, // Thị trấn Manta (Sa mạc Manta)
        {16, 800},  // Thánh địa Karin
        {19, 1300}, // Rừng Karin (Phó bản Trại Độc Nhãn)
        {18, 800},  // Thần điện Thượng đế
        {35, 700},  // Đại hội võ thuật
        {3,  3100}, // Làng Neiru (Namếc -> Chiến trường Fide)
        {4,  320},  // Đảo Guru (Namếc)
        {13, 2500}  // Làng Kakarot (Xayda — Bardock/Vua Vegeta)
    };
    private static final String[] CAPSULE_HUB_LABELS = new String[]{
        "Làng Aru · Trái Đất",
        "Đảo Kame · Trái Đất",
        "Thành phố phía tây · Trái Đất",
        "Thị trấn Manta · Sa mạc Manta",
        "Thánh địa Karin · Trái Đất",
        "Rừng Karin · Trái Đất (Phó bản Trại Độc Nhãn)",
        "Thần điện Thượng đế · Trái Đất",
        "Đại hội võ thuật · Trái Đất",
        "Làng Neiru · Namếc (Đi Chiến trường Fide)",
        "Đảo Guru · Namếc",
        "Làng Kakarot · Xayda (Bardock / Vua Vegeta)"
    };

    /**
     * Authentic NRO Capsule Kỳ Bí (matches MapService.getMapCapsule):
     * lists "Về chỗ cũ" (only starter-planet maps), "Về nhà", and main hubs of the 3 starter planets.
     * NEVER bypasses NPC gateways into Nappa / Cold / Tương Lai / Ngục Tù / Champa.
     */
    public static void openCapsuleMenu(PlayerAccount p) {
        int homeMap = WorldConfig.homeMapForClass(p.classId);
        DataMain.MapDef homeMd = DataMain.MAPS.get(homeMap);

        List<int[]> rows = new ArrayList<>();
        List<String> labels = new ArrayList<>();

        if (p.mapBeforeCapsule > 0 && p.mapBeforeCapsule != p.mapId && WorldRegions.isStarterPlanetMap(p.mapBeforeCapsule)) {
            DataMain.MapDef prevMd = DataMain.MAPS.get(p.mapBeforeCapsule);
            if (prevMd != null) {
                rows.add(new int[]{2, p.mapBeforeCapsule, Math.round(p.beforeCapsuleX), 1});
                labels.add("Về chỗ cũ: " + prevMd.name);
            }
        }

        rows.add(new int[]{0, homeMap, 0, 1});
        labels.add("Về nhà (" + (homeMd != null ? homeMd.name : ("Map " + homeMap)) + ")");

        for (int i = 0; i < CAPSULE_HUBS.length; i++) {
            int mid = CAPSULE_HUBS[i][0];
            int sx = CAPSULE_HUBS[i][1];
            String label = CAPSULE_HUB_LABELS[i];
            if (p.mapId == mid) label += " (đang ở đây)";
            if (QuestManager.checkMapGateReason(p, mid) != null) label = "[Khóa] " + label;
            rows.add(new int[]{2, mid, sx, 1});
            labels.add(label);
        }
        sendShipMenu(p, rows, labels);
    }

    private static void sendShipMenu(PlayerAccount p, List<int[]> rows, List<String> labels) {
        p.shipMenu = rows;
        PacketWriter.send(p.conn, 89, out -> {
            out.writeByte(0);
            out.writeInt(0);
            out.writeByte(labels.size());
            for (String s : labels) out.writeUTF(s);
        });
    }

    public static void handleSpaceshipTravel(PlayerAccount p, int destIndex) {
        if (p == null || p.conn == null) return;
        List<int[]> rows = p.shipMenu;
        if (rows == null || destIndex < 0 || destIndex >= rows.size()) {
            openCapsuleMenu(p);
            return;
        }
        int[] row = rows.get(destIndex);
        int type = row[0];
        int targetMapId = row[1];
        float targetX = row[2];
        boolean fromCapsule = (row.length > 3 && row[3] == 1);

        if (type == 0) { // Về nhà
            if (!canUseShip(p)) return;
            if (fromCapsule && WorldRegions.isStarterPlanetMap(p.mapId)) {
                p.mapBeforeCapsule = p.mapId;
                p.beforeCapsuleX = p.x;
            }
            p.shipMenu = null;
            int homeMap = WorldConfig.homeMapForClass(p.classId);
            joinZoneAndSendMap(p, homeMap, pickZoneForMapChange(homeMap),
                WorldConfig.homeSpawnXForClass(p.classId), WorldConfig.homeSpawnYForClass(p.classId), true);
            return;
        }

        // Spaceport (type=1) allows starter planets + Hành tinh Cold (#54); Capsule (type=2) allows starter planets only.
        boolean allowDest = WorldRegions.isStarterPlanetMap(targetMapId) || (type == 1 && targetMapId == 54);
        if (!allowDest) {
            PacketWriter.sendToast(p.conn, "Khu vực này cần di chuyển qua NPC vận chuyển tương ứng!");
            p.shipMenu = null;
            return;
        }

        String gateMsg = QuestManager.checkMapGateReason(p, targetMapId);
        if (gateMsg != null) {
            PacketWriter.sendToast(p.conn, gateMsg);
            if (fromCapsule) openCapsuleMenu(p);
            else openStarterSpaceportMenu(p);
            return;
        }
        if (!canUseShip(p)) return;
        DataMain.MapDef md = DataMain.MAPS.get(targetMapId);
        if (md == null) return;

        if (fromCapsule && WorldRegions.isStarterPlanetMap(p.mapId)) {
            p.mapBeforeCapsule = p.mapId;
            p.beforeCapsuleX = p.x;
        }
        p.shipMenu = null;
        float sx = Math.max(160f, Math.min(md.pixelW - 160f, targetX > 0f ? targetX : md.pixelW * 0.35f));
        float sy = md.findGroundY(sx) + 68f;
        joinZoneAndSendMap(p, targetMapId, pickZoneForMapChange(targetMapId), sx, sy, true);
    }

    private static boolean canUseShip(PlayerAccount p) {
        if (p.hp <= 0) {
            PacketWriter.sendToast(p.conn, "Không thể dùng Tàu vũ trụ khi đang kiệt sức!");
            return false;
        }
        long now = System.currentTimeMillis();
        if (now - p.lastMapChangeMs < 1200L || now < p.skillLockUntilMs) return false;
        if (p.energyRecovUntilMs > 0L) cancelEnergyRecovery(p);
        return true;
    }


    static String formatRemainDuration(long remMs) {
        long totalSec = Math.max(1L, (remMs + 999L) / 1000L);
        long hrs = totalSec / 3600L;
        long mins = (totalSec % 3600L) / 60L;
        long secs = totalSec % 60L;
        if (hrs > 0) return hrs + "h " + mins + "p " + secs + "s";
        if (mins > 0) return mins + "p " + secs + "s";
        return secs + "s";
    }

    private static void openGuruLevelCapMenu(PlayerAccount p, String portraitStr, String npcName) {
        int curCap = p.getEffectiveLevelCap();
        int nextCap = p.getNextLevelCap();
        if (curCap >= 80 || nextCap < 0) {
            openNpcMenu(p, 8, portraitStr, npcName,
                "Con đã khai phá toàn bộ giới hạn sức mạnh lên mốc tối đa Lv.80 MAX rồi!",
                new String[]{"Đóng"});
            return;
        }
        int hours = p.getNormalUnlockHours();
        int gemCost = p.getInstantUnlockGemCost();
        long nowMs = System.currentTimeMillis();
        if (p.levelCapUnlockUntilMs > nowMs) {
            openNpcMenu(p, 8, portraitStr, npcName,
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
            openNpcMenu(p, 8, portraitStr, npcName,
                "Cấp độ hiện tại của con là Lv." + p.level + "/" + curCap
                    + ".\nHãy tu luyện đạt đến mốc Lv." + curCap + " rồi quay lại gặp ta để mở khóa lên Lv." + nextCap + " nhé!"
                    + "\n(Mốc Lv." + curCap + " → Lv." + nextCap + ": Mở thường miễn phí " + hours + " tiếng online hoặc Mở nhanh " + gemCost + " Ngọc xanh)",
                new String[]{"Đóng"});
            return;
        }
        openNpcMenu(p, 8, portraitStr, npcName,
            "Con đã đạt mốc giới hạn Lv." + curCap + "! Hãy chọn cách khai phá lên mốc Lv." + nextCap + ":\n"
                + "• Mở thường: Miễn phí (đếm ngược " + hours + " tiếng online, thoát game không tính giờ)\n"
                + "• Mở nhanh: Hoàn tất tức thì với " + gemCost + " Ngọc xanh (Đang có: " + p.gem + " Ngọc)",
            new String[]{
                "Mở thường (Miễn phí - " + hours + " giờ)",
                "Mở nhanh (" + gemCost + " Ngọc xanh)",
                "Đóng"
            });
    }

    private static void handleGuruNormalUnlock(PlayerAccount p, String portraitStr, String npcName) {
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
        openNpcMenu(p, 8, portraitStr, npcName,
            "Ta đã bắt đầu truyền nội lực khai phá giới hạn Lv." + curCap + " → Lv." + nextCap + " cho con!\n"
                + "⏳ Thời gian mở: " + hours + " tiếng online (hiển thị đếm ngược dưới thanh máu, thoát game sẽ tạm dừng).",
            new String[]{"Đóng"});
    }

    private static void handleGuruInstantUnlock(PlayerAccount p, String portraitStr, String npcName) {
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
        openNpcMenu(p, 8, portraitStr, npcName,
            "Tuyệt vời! Sức mạnh tiềm ẩn của con đã bùng nổ, giới hạn cấp độ mới là Lv." + nextCap + (nextCap >= 80 ? " MAX!" : "!"),
            new String[]{"Đóng"});
    }
}
