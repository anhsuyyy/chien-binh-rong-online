package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

import static tlr.server.GameWorld.*;
import static tlr.server.CombatDamageEngine.*;

/**
 * Quản lý Hội Thoại Menu NPC Chuẩn V2, Hồi Phục HP/KI & Thu Hoạch Cây Đậu Thần.
 */
public final class NpcDialogueManager {
    private NpcDialogueManager() {}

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
                "Ta chuyên Cường hóa trang bị (+1 -> +10, lãi kép +10%/cấp), Khảm/Tháo 5 Đá Ngũ Sắc và Ghép Đá cho 4 món chính: Áo, Quần, Găng, Giày!",
                new String[]{
                    "Cường hóa (+1 -> +10)",
                    "Khảm & Tháo Đá (5 ô)",
                    "Ghép Đá Ngũ Sắc",
                    "Ghép Đá Cực Quang (10 -> 1)",
                    "Cửa hàng Bảo vệ & Gỡ đá",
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
                capStatus = "Đang khai phá giới hạn Lv." + curCap + " -> Lv." + nextCap
                    + " (còn " + LevelCapManager.formatRemainDuration(p.levelCapUnlockUntilMs - nowMs) + " online, thoát game tạm dừng).";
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
                        + "\nTa nắm giữ bí thuật Khai phá giới hạn sức mạnh, Linh Hồn Hóa (1-5 sao) và Ép Linh Hồn Rồng (Linh Hồn Rồng rớt khi săn Boss Thế Giới)!",
                    withOptionalQuest(isQuest8,
                        "Mở giới hạn Level",
                        "Linh Hồn Hóa (1-5 sao)",
                        "Ép Linh Hồn Rồng",
                        "Hồi phục HP & MP",
                        "Đóng"));
            }
            return;
        }
        if (npcTemplateId == 25) { // Mr. Satan (#25 tại #28 Đảo Kame)
            boolean isQuest25 = FeatureFlags.ENABLE_STORY_QUESTS && QuestManager.isQuestTargetNpc(p, npcTemplateId);
            String satanGreet = FeatureFlags.ENABLE_FORGE
                ? "Hahaha! Ta là nhà vô địch thế giới Mr. Satan! Cửa hàng của ta tại Đảo Kame có bán 3 cấp Giáp Luyện Tập (10% / 20% / 30% tích tối đa 1.000 phút) cùng trang bị và vật phẩm!"
                : "Hahaha! Ta là nhà vô địch thế giới Mr. Satan! Cửa hàng của ta tại Đảo Kame có đủ trang bị và vật phẩm hỗ trợ!";
            openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                satanGreet,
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
                SpaceportCapsuleManager.openStarterSpaceportMenu(p);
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
            else if (chosen.startsWith("Cửa hàng")) ShopManager.openBabaForgeShop(p);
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
                LevelCapManager.openGuruLevelCapMenu(p, portraitStr, npcName);
                return;
            }
            if (chosen.startsWith("Mở thường (Miễn phí")) {
                LevelCapManager.handleGuruNormalUnlock(p, portraitStr, npcName);
                return;
            }
            if (chosen.startsWith("Mở nhanh (")) {
                LevelCapManager.handleGuruInstantUnlock(p, portraitStr, npcName);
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
                SpaceportCapsuleManager.openStarterSpaceportMenu(p);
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
                if (npcId == 25 && FeatureFlags.ENABLE_FORGE) {
                    ShopManager.openSatanShop(p);
                } else {
                    ShopManager.openClassShop(p);
                }
                return;
            default:
                return;
        }
    }

    static void travelViaNpc(PlayerAccount p, int targetMapId, float targetX) {
        String gateMsg = QuestManager.checkMapGateReason(p, targetMapId);
        if (gateMsg != null) {
            PacketWriter.sendToast(p.conn, gateMsg);
            return;
        }
        if (!SpaceportCapsuleManager.canUseShip(p)) return;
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

    static void openNpcMenu(PlayerAccount p, int npcId, String avatar, String title, String text, String[] options) {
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
}
