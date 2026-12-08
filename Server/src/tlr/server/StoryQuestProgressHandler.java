package tlr.server;

import java.util.concurrent.ThreadLocalRandom;

import static tlr.server.QuestManager.*;

/**
 * Xử lý tiến độ hạ quái / Tinh Anh / Thủ Lĩnh / Boss, rơi và nhặt vật phẩm, thoại NPC và trao thưởng.
 */
public final class StoryQuestProgressHandler {
    private StoryQuestProgressHandler() {}

    public static int rollQuestItemDrop(PlayerAccount killer, GameWorld.LiveMob m) {
        if (!FeatureFlags.ENABLE_STORY_QUESTS || killer == null || m == null || killer.mainQuestStep != 1) return -1;
        int tpl = m.templateId;
        int chance = (int) Math.min(100, Math.round(80 * DataMain.studioDropMultiplier));
        if (ThreadLocalRandom.current().nextInt(100) >= chance) return -1;

        if (killer.mainQuestId == 7 && (tpl == 15 || tpl == 58 || tpl == 26)) return 180;
        if (killer.mainQuestId == 8 && (tpl == 18 || tpl == 21 || tpl == 24 || tpl == 3 || tpl == 45 || tpl == 51)) return 181;
        if (killer.mainQuestId == 12 && (tpl == 91 || tpl == 90 || tpl == 11 || tpl == 23 || tpl == 59 || tpl == 60 || tpl == 41 || tpl == 42)) return 177;
        return -1;
    }

    private static int collectItem(int qId) { return qId == 7 ? 180 : (qId == 8 ? 181 : (qId == 12 ? 177 : -1)); }
    private static int collectReq(int qId) { return qId == 12 ? 15 : 10; }

    public static void onQuestItemPicked(PlayerAccount p, int itemTemplateId) { syncCollectQuestProgress(p, itemTemplateId); }

    public static void syncCollectQuestProgress(PlayerAccount p, int itemTemplateId) {
        int ci = (FeatureFlags.ENABLE_STORY_QUESTS && p != null) ? collectItem(p.mainQuestId) : -1;
        if (ci <= 0 || itemTemplateId != ci) return;
        int req = collectReq(p.mainQuestId), have = Math.min(req, p.countItemInBag(ci));
        if (p.mainQuestStep == 2 && have < req) {
            p.mainQuestStep = 1;
            p.mainQuestProgress = have;
            PacketWriter.sendMainQuest(p.conn, p);
            PacketWriter.sendToast(p.conn, "Thiếu vật phẩm nhiệm vụ (" + have + "/" + req + "), hãy thu thập thêm!");
        } else if (p.mainQuestStep == 1 && have >= req) {
            p.mainQuestStep = 2;
            p.mainQuestProgress = 1;
            PacketWriter.sendMainQuest(p.conn, p);
            PacketWriter.sendToast(p.conn, "Đã thu thập đủ vật phẩm nhiệm vụ! Hãy quay về giao nhiệm vụ.");
        } else if (p.mainQuestStep == 1) { p.mainQuestProgress = have; sendProgressTick(p); }
        else return;
        p.save();
    }

    public static void onMobKilled(PlayerAccount killer, GameWorld.LiveMob m) {
        if (!FeatureFlags.ENABLE_STORY_QUESTS || killer == null || m == null) return;
        DailyQuestManager.onMobKilled(killer, m);

        int q = killer.mainQuestId;
        int st = killer.mainQuestStep;
        int tpl = m.templateId;
        boolean normalMob = (tpl != 20 && tpl != 95);
        boolean elite = normalMob && (m.variantId == 1 || m.variantId == 2);

        if (q == 2 && st == 1 && tpl == 20) {
            advanceKillCounter(killer, 5, "Đã đánh ngã 5 Người rơm! Hãy quay lại báo cáo.");
            return;
        }
        if (FeatureFlags.ENABLE_WORLD_BOSSES && m.isWorldBoss && m.bossDisplayName != null) {
            String bn = m.bossDisplayName.toLowerCase();
            if ((q == 24 && bn.contains("fide") && st >= 1 && st <= 3)
                    || (q == 31 && (bn.contains("xên") || bn.contains("cell")) && st >= 1 && st <= 3)
                    || (q == 35 && bn.contains("cooler") && st >= 1 && st <= 2)) {
                onBossPhaseDefeated(killer, m.bossDisplayName, st);
                return;
            }
        }
        if ((st == 1 || st == 2) && handleDualStepMobKill(killer, q, st, tpl, normalMob, elite)) return;
        if (st == 1) handleSingleStepKill(killer, m, q, tpl, normalMob, elite);
    }

    private static boolean handleDualStepMobKill(
            PlayerAccount k, int q, int st, int tpl, boolean normalMob, boolean elite) {
        switch (q) {
            case 14:
                return !FeatureFlags.ENABLE_DOANH_TRAI && dualStep(k, st,
                    k.mapId == 19 && normalMob, 40, "Đã tiêu diệt 40 quái Rừng Karin! Tiếp tục hạ 2 Tinh Anh hoặc Thủ Lĩnh tại Rừng Karin.",
                    k.mapId == 19 && elite, 2, "Đã hoàn thành thử thách Rừng Karin! Hãy báo cáo Lính canh tháp tại Rừng Karin.");
            case 15:
                return dualStep(k, st,
                    k.mapId == 23 && tpl == 46, 80, "Đã đủ 80 Soldier! Tiếp tục tiêu diệt 80 Blueberry tại Cao nguyên Nazin.",
                    k.mapId == 23 && tpl == 47, 80, "Đã quét sạch Cao nguyên Nazin! Báo cáo Neiru tại Làng Neiru.");
            case 17:
                return dualStep(k, st,
                    k.mapId == 24 && tpl == 47, 100, "Đã đủ 100 Blueberry! Tiếp tục tiêu diệt 100 Raspberry tại Đỉnh núi mờ sương.",
                    k.mapId == 24 && tpl == 48, 100, "Đã chinh phục Đỉnh núi mờ sương! Báo cáo Neiru tại Làng Neiru.");
            case 19:
                return dualStep(k, st,
                    k.mapId == 25 && tpl == 48, 130, "Đã đủ 130 Raspberry! Tiếp tục tiêu diệt 130 Nabana tại Dốc ba tầng.",
                    k.mapId == 25 && tpl == 49, 130, "Đã vượt Dốc ba tầng! Báo cáo Neiru tại Làng Neiru.");
            case 21:
                return dualStep(k, st,
                    k.mapId == 26 && (tpl == 82 || tpl == 49), 160, "Đã đủ 160 quái Núi Maima! Tiến sang Thung lũng Namek diệt 160 Yuno hoặc Muno.",
                    k.mapId == 27 && (tpl == 83 || tpl == 84), 160, "Đã hoàn thành! Hãy báo cáo Neiru tại Làng Neiru.");
            case 23:
                return dualStep(k, st,
                    k.mapId == 71 && (tpl == 111 || tpl == 112), 200, "Đã đủ 200 Salza hoặc Neiz! Tiếp tục tiêu diệt 200 Dore hoặc Glacius tại Chiến trường Namek.",
                    k.mapId == 71 && (tpl == 113 || tpl == 114), 200, "Đã càn quét Chiến trường Namek! Hãy báo cáo Neiru tại Làng Neiru.");
            case 29:
                return dualStep(k, st,
                    (k.mapId == 33 || k.mapId == 29) && normalMob, 450, "Đã đủ 450 quái Sa mạc đầu! Tiến sang Thị trấn Manta, Ốc đảo hoặc Làng cát diệt 450 quái.",
                    (k.mapId >= 30 && k.mapId <= 32) && normalMob, 450, "Đã băng qua Sa mạc Manta! Báo cáo Trunks Tương Lai tại Thành phố phía tây.");
            case 30:
                return dualStep(k, st,
                    (k.mapId >= 44 && k.mapId <= 46) && normalMob, 600, "Đã vượt vùng sương mù! Tiến vào Vực u linh hoặc Dòng sông chết diệt 600 quái.",
                    (k.mapId == 47 || k.mapId == 48) && normalMob, 600, "Đã đột kích Vực U Linh! Báo cáo Trunks Tương Lai tại Thành phố phía tây.");
            case 33:
                return dualStep(k, st,
                    k.mapId == 54 && normalMob, 1_000, "Đã đủ 1,000 quái Làng Jingle! Tiến sang Núi băng diệt 1,000 quái.",
                    k.mapId == 52 && normalMob, 1_000, "Đã chinh phục Làng Jingle và Núi băng! Báo cáo Suno tại Làng Jingle.");
            case 34:
                return dualStep(k, st,
                    k.mapId == 53 && normalMob, 1_200, "Đã đủ 1,200 quái Rừng băng! Tiến sang Cánh đồng tuyết và Dòng sông băng diệt 1,500 quái.",
                    (k.mapId == 55 || k.mapId == 56) && normalMob, 1_500, "Đã dọn sạch vùng băng! Báo cáo Suno tại Làng Jingle.");
            default:
                return false;
        }
    }

    private static boolean dualStep(
            PlayerAccount k, int st, boolean s1Match, int t1, String m1, boolean s2Match, int t2, String m2) {
        if (st == 1 && s1Match) advanceKill(k, t1, 2, true, m1);
        else if (st == 2 && s2Match) advanceKill(k, t2, 3, false, m2);
        return true;
    }

    private static void handleSingleStepKill(
            PlayerAccount k, GameWorld.LiveMob m, int q, int tpl, boolean normalMob, boolean elite) {
        boolean noBoss = !FeatureFlags.ENABLE_WORLD_BOSSES;
        switch (q) {
            case 4: if (tpl == 1 || tpl == 2 || tpl == 14) advanceKillCounter(k, 15, null); break;
            case 5: if (tpl == 17 || tpl == 19 || tpl == 25) advanceKillCounter(k, 20, null); break;
            case 9: if (m.variantId >= 1 || m.isWorldBoss) advanceKillCounter(k, 1, null); break;
            case 10: if (k.mapId == 9 || k.mapId == 4 || k.mapId == 14) advanceKillCounter(k, 25, null); break;
            case 11: if (k.mapId == 10 || k.mapId == 40 || k.mapId == 5 || k.mapId == 15) advanceKillCounter(k, 30, null); break;
            case 14:
                if (FeatureFlags.ENABLE_DOANH_TRAI && (WorldRegions.isDoanhTraiMap(k.mapId) || tpl == 75 || tpl == 76 || tpl == 77
                        || tpl == 88 || tpl == 89 || tpl == 85 || tpl == 128 || tpl == 87 || tpl == 73 || tpl == 81 || tpl == 61
                        || tpl == 138 || tpl == 134 || tpl == 80 || tpl == 137 || tpl == 74 || tpl == 79 || tpl == 133 || tpl == 78)) {
                    advanceKillCounter(k, 30, "Đã tiêu diệt đủ quân Độc Nhãn! Hãy báo cáo Lính canh tháp tại Rừng Karin.");
                }
                break;
            case 16:
                if (noBoss ? ((k.mapId == 23 || k.mapId == 24) && elite) : (tpl == 140 || bossNameContains(m, "kuku", "kiwi")))
                    advanceKillCounter(k, noBoss ? 3 : 1, null);
                break;
            case 18:
                if (noBoss ? ((k.mapId == 24 || k.mapId == 25) && elite) : (tpl == 142 || bossNameContains(m, "đầu đinh", "dodoria")))
                    advanceKillCounter(k, noBoss ? 3 : 1, null);
                break;
            case 20:
                if (noBoss ? ((k.mapId == 25 || k.mapId == 26) && elite) : (tpl == 141 || bossNameContains(m, "rambo", "zarbon")))
                    advanceKillCounter(k, noBoss ? 4 : 1, null);
                break;
            case 22:
                if (noBoss ? ((k.mapId == 26 || k.mapId == 27) && elite) : (tpl == 35 || bossNameContains(m, "đội trưởng ginyu")))
                    advanceKillCounter(k, noBoss ? 5 : 1, noBoss ? null : "Đã đánh bại Đội trưởng Ginyu cùng Tiểu đội Sát Thủ!");
                break;
            case 24:
                if (noBoss && k.mapId == 71 && elite)
                    advanceKillCounter(k, 6, "Đã hoàn thành mục tiêu tại Chiến trường Namek! Hãy về Làng Aru báo cáo Bulma.");
                break;
            case 25:
                if (k.mapId == 20 && normalMob && !m.isWorldBoss)
                    advanceKillCounter(k, 300, "Đã tiêu diệt 300 quái Thành phố phía tây! Báo cáo Trunks Tương Lai.");
                break;
            case 26:
                if (noBoss ? (k.mapId == 20 && elite) : (m.isWorldBoss && bossNameContains(m, "20")))
                    advanceKillCounter(k, noBoss ? 5 : 1, noBoss ? null : "Đã đánh bại cặp Android APK 19 và 20!");
                break;
            case 27:
                if ((k.mapId == 22 || k.mapId == 21) && normalMob && !m.isWorldBoss)
                    advanceKillCounter(k, 400, "Đã dọn sạch Thành phố Satan và Phía Đông! Báo cáo Trunks Tương Lai.");
                break;
            case 28:
                if (noBoss ? (k.mapId == 21 && elite) : (m.isWorldBoss && bossNameContains(m, "king")))
                    advanceKillCounter(k, noBoss ? 6 : 1, noBoss ? null : "Đã đánh bại bộ ba Pic, Poc và King Kong!");
                break;
            case 31:
                if (noBoss && k.mapId == 47 && elite)
                    advanceKillCounter(k, 8, "Đã chinh phục Vực u linh! Hãy quay về Thành phố phía tây báo cáo Trunks Tương Lai.");
                break;
            case 32:
                if (noBoss ? (k.mapId == 48 && elite) : ((k.mapId == 48 || k.mapId == 35) && m.isWorldBoss && bossNameContains(m, "xên", "cell")))
                    advanceKillCounter(k, noBoss ? 6 : 1, noBoss ? "Đã hoàn thành mục tiêu tại Dòng sông chết! Hãy về Làng Aru báo cáo Tiến sĩ Brief." : "Đã chiến thắng Xên Hoàn Thiện!");
                break;
            case 35:
                if (noBoss && (k.mapId == 55 || k.mapId == 56) && elite)
                    advanceKillCounter(k, 10, "Đã chinh phục vùng băng giá! Hãy về Làng Jingle báo cáo Suno.");
                break;
        }
    }

    private static boolean bossNameContains(GameWorld.LiveMob m, String... keys) {
        if (m.bossDisplayName == null) return false;
        String bn = m.bossDisplayName.toLowerCase();
        for (String key : keys) if (bn.contains(key)) return true;
        return false;
    }

    public static void onBossPhaseDefeated(PlayerAccount killer, String bossName, int defeatedPhase) {
        if (!FeatureFlags.ENABLE_STORY_QUESTS || !FeatureFlags.ENABLE_WORLD_BOSSES || killer == null || bossName == null) return;
        String bn = bossName.toLowerCase();
        int q = killer.mainQuestId, st = killer.mainQuestStep;
        if (q == 24 && bn.contains("fide") && st == defeatedPhase && defeatedPhase >= 1 && defeatedPhase <= 3) {
            advanceBossPhase(killer, defeatedPhase, 3,
                "Đã hạ Fide Cấp " + defeatedPhase + "! Tiếp tục tiêu diệt Fide Cấp " + (defeatedPhase + 1) + "!",
                "Đã hạ gục Fide Cấp 3! Hãy quay về Làng Aru gặp Bulma nhận thưởng mở nhánh Thành phố!");
        } else if (q == 31 && (bn.contains("xên") || bn.contains("cell")) && st == defeatedPhase && defeatedPhase >= 1 && defeatedPhase <= 3) {
            advanceBossPhase(killer, defeatedPhase, 3,
                "Đã hạ Xên Bọ Hung Cấp " + defeatedPhase + "! Tiếp tục tiêu diệt Xên Bọ Hung Cấp " + (defeatedPhase + 1) + "!",
                "Đã hạ gục Xên Hoàn Thiện Cấp 3! Hãy quay về Thành phố phía tây báo cáo Trunks Tương Lai!");
        } else if (q == 35 && bn.contains("cooler") && st == defeatedPhase && defeatedPhase >= 1 && defeatedPhase <= 2) {
            advanceBossPhase(killer, defeatedPhase, 2,
                "Đã hạ Cooler Thường! Tiếp tục tiêu diệt Cooler Hoàn Thiện!",
                "Đã hạ gục Cooler Hoàn Thiện! Hãy về Làng Jingle báo cáo Suno!");
        }
    }

    private static void advanceBossPhase(PlayerAccount k, int phase, int maxPhase, String nextMsg, String doneMsg) {
        k.mainQuestStep = phase + 1;
        k.mainQuestProgress = (phase == maxPhase) ? 1 : 0;
        PacketWriter.sendMainQuest(k.conn, k);
        PacketWriter.sendToast(k.conn, phase < maxPhase ? nextMsg : doneMsg);
        k.save();
    }

    private static void advanceKill(PlayerAccount p, int target, int nextStep, boolean resetZero, String doneMsg) {
        p.mainQuestProgress++;
        if (p.mainQuestProgress >= target) {
            p.mainQuestStep = nextStep;
            p.mainQuestProgress = resetZero ? 0 : 1;
            PacketWriter.sendMainQuest(p.conn, p);
            PacketWriter.sendToast(p.conn, doneMsg);
        } else {
            sendProgressTick(p);
        }
        p.save();
    }

    private static void advanceKillCounter(PlayerAccount p, int target, String customDoneMsg) {
        advanceKill(p, target, 2, false, customDoneMsg != null ? customDoneMsg
            : "Đã hoàn thành mục tiêu! Hãy đến gặp NPC để báo cáo nhiệm vụ.");
    }

    private static void sendProgressTick(PlayerAccount p) {
        PacketWriter.send(p.conn, 27, out -> { out.writeByte(1); out.writeInt(p.mainQuestProgress); });
    }

    public static boolean isQuestTargetNpc(PlayerAccount p, int npcId) {
        if (!FeatureFlags.ENABLE_STORY_QUESTS || p == null) return false;
        return buildMainQuestView(p).targetNpcId == npcId;
    }

    public static String handleQuestStepOrTurnIn(PlayerAccount p, int npcId) {
        if (!FeatureFlags.ENABLE_STORY_QUESTS || p == null) return null;
        QuestView v = buildMainQuestView(p);
        if (v.targetNpcId != npcId) return null;

        if (p.mainQuestId == 1 && p.mainQuestStep == 1)
            return advanceTalkStep(p, 2, 0, "\"Con thấy bụi cây ở đằng kia không? Đó chính là đậu thần Senzu, hãy qua đó và thu hoạch lấy vài hạt nhé\"");
        if (p.mainQuestId == 1 && p.mainQuestStep == 5) {
            grantQuestRewards(p, v, 2, 1);
            return "\"Giỏi lắm! Giờ con hãy ra sân tập phía bên phải và đánh ngã 5 Người rơm để rèn luyện đòn đánh cơ bản nhé!\"";
        }
        if (p.mainQuestId == 2 && p.mainQuestStep == 2) {
            grantQuestRewards(p, v, 3, 1);
            return "\"Rất khá! Hãy mở Rương đồ ngay cạnh nhà, lấy bộ võ phục mặc lên người và cộng điểm Tiềm năng đầu tiên nhé!\"";
        }
        if (p.mainQuestId == 3 && p.mainQuestStep == 6) {
            grantQuestRewards(p, v, 4, 1);
            return "\"Con đã trưởng thành thật rồi! Cổng sang " + tier1MapNameFor(p.classId) + " đã mở, hãy lên đường rèn luyện nhé!\"";
        }
        if (p.mainQuestId == 6 && p.mainQuestStep == 1)
            return advanceTalkStep(p, 2, 0, "\"Chào mừng chiến binh mới tới " + villageMapNameFor(p.classId) + "! Hãy ghé qua sân tàu vũ trụ gặp " + nName(villageShipNpcFor(p.classId)) + " nhé!\"");
        if (p.mainQuestId == 6 && p.mainQuestStep == 2) {
            if (!canReceiveQuestBonus(p, v.bonusItemId, 0, 0)) return denyFullBag(p);
            grantQuestRewards(p, v, 7, 1);
            return "\"Trạm tàu vũ trụ luôn sẵn sàng! Trước khi bay xa, hãy giúp dân làng thu thập 10 Thịt heo rừng nhé!\"";
        }
        if (p.mainQuestId == 13 && p.mainQuestStep == 1)
            return advanceTalkStep(p, 2, 1, "\"Chào chiến binh trẻ! Hãy bước vào cổng chân tháp để leo lên gặp Thần mèo Karin nhé!\"");
        if (p.mainQuestId == 13 && p.mainQuestStep == 2)
            return advanceTalkStep(p, 3, 1, "\"Meo~ Khá lắm! Hãy tiến lên Thần điện diện kiến Thượng đế ngay đi!\"");
        if (p.mainQuestId == 13 && p.mainQuestStep == 3) {
            if (!canReceiveQuestBonus(p, v.bonusItemId, 0, 0)) return denyFullBag(p);
            grantQuestRewards(p, v, 14, 1);
            return FeatureFlags.ENABLE_DOANH_TRAI
                ? "\"Tốt lắm! Giờ con đã đủ sức mở Phó bản Doanh Trại Độc Nhãn tại Rừng Karin rồi!\""
                : "\"Tốt lắm! Hãy tiến xuống Rừng Karin hoàn thành thử thách để chuẩn bị ra Chiến trường Fide nhé!\"";
        }
        if (p.mainQuestId >= 4 && p.mainQuestId <= 35 && v.steps != null
                && v.curStepIdx == v.steps.length - 1 && v.progress >= v.targetCount) {
            int ci = collectItem(p.mainQuestId), req = (ci > 0) ? collectReq(p.mainQuestId) : 0;
            if (ci > 0) {
                int have = p.countItemInBag(ci);
                if (have < req) {
                    p.mainQuestStep = 1; p.mainQuestProgress = Math.min(req, have);
                    PacketWriter.sendMainQuest(p.conn, p); PacketWriter.sendBagItems(p.conn, p); p.save();
                    DataMain.ItemTemplateDef it = DataMain.ITEMS.get(ci);
                    return "\"Con chưa có đủ " + req + " " + (it != null ? it.name : "vật phẩm nhiệm vụ")
                        + " trong hành trang (hiện có " + have + "/" + req + "). Hãy thu thập đủ rồi quay lại nhé!\"";
                }
            }
            if (!canReceiveQuestBonus(p, v.bonusItemId, ci, req)) return denyFullBag(p);
            if (ci > 0 && !p.consumeItemFromBag(ci, req)) return null;
            grantQuestRewards(p, v, p.mainQuestId + 1, 1);
            return "\"Xuất sắc lắm chiến binh " + p.name + "! Đây là phần thưởng xứng đáng cho nỗ lực của bạn. Hãy tiếp tục nhiệm vụ tiếp theo nhé!\"";
        }
        return null;
    }

    private static String denyFullBag(PlayerAccount p) {
        PacketWriter.sendToast(p.conn, "Hành trang đã đầy! Hãy dọn trống ít nhất 1 ô trước khi nhận thưởng.");
        return "\"Hành trang của con đã đầy rồi! Hãy dọn trống ít nhất 1 ô rồi quay lại nhận thưởng nhé!\"";
    }

    public static boolean canReceiveQuestBonus(PlayerAccount p, int bonusItemId, int consumeTplId, int consumeQty) {
        if (p == null || bonusItemId <= 0 || !DataMain.ITEMS.containsKey(bonusItemId) || p.canFitInBag(bonusItemId)) return true;
        if (consumeTplId <= 0 || consumeQty <= 0) return false;
        int rem = consumeQty;
        for (int i = 0; i < p.bagItems.length && rem > 0; i++) {
            PlayerAccount.ItemInst slot = p.bagItems[i];
            if (slot != null && slot.templateId == consumeTplId) {
                if (slot.quantity <= rem) return true;
                rem -= slot.quantity;
            }
        }
        return false;
    }

    public static void useQuestSupportItem(PlayerAccount p, int bagIdx) {
        if (!FeatureFlags.ENABLE_STORY_QUESTS) { if (p != null) PacketWriter.sendToast(p.conn, "Hệ thống nhiệm vụ hiện chưa mở!"); return; }
        if (p == null || bagIdx < 0 || bagIdx >= p.bagItems.length || p.bagItems[bagIdx] == null) return;
        if (p.mainQuestId >= 36) { PacketWriter.sendToast(p.conn, "Bạn đã hoàn thành toàn bộ nhiệm vụ chính tuyến!"); return; }
        PlayerAccount.ItemInst support = p.bagItems[bagIdx];
        if (support.templateId != 162 || support.quantity <= 0) { if (support.quantity <= 0) p.bagItems[bagIdx] = null; return; }
        QuestView v = StoryQuestDefinitions.buildMainQuestView(p);
        int completedId = p.mainQuestId, ci = collectItem(completedId);
        int cleanQty = (ci > 0) ? Math.min(p.countItemInBag(ci), collectReq(completedId)) : 0;
        if (support.quantity > 1 && !canReceiveQuestBonus(p, v.bonusItemId, ci, cleanQty)) {
            PacketWriter.sendToast(p.conn, "Hành trang đã đầy! Hãy dọn trống ít nhất 1 ô trước khi dùng Hỗ trợ nhiệm vụ.");
            return;
        }
        if (--support.quantity <= 0) p.bagItems[bagIdx] = null;
        if (cleanQty > 0) p.consumeItemFromBag(ci, cleanQty);
        grantQuestRewards(p, v, completedId + 1, 1);
        PacketWriter.sendToast(p.conn, "Đã dùng Hỗ trợ nhiệm vụ hoàn thành: " + v.title + "!");
    }

    private static String advanceTalkStep(PlayerAccount p, int nextStep, int nextProgress, String reply) {
        p.mainQuestStep = nextStep; p.mainQuestProgress = nextProgress;
        PacketWriter.sendMainQuest(p.conn, p); p.save();
        return reply;
    }

    private static void grantQuestRewards(PlayerAccount p, QuestView v, int nextQuestId, int nextStepId) {
        int q = p.mainQuestId;
        p.gem += (q == 3 ? 25L : (q >= 32 ? 80L : q >= 24 ? 50L : q >= 15 ? 30L : (q >= 4 ? 15L : 0L)));
        p.gold += v.goldReward;
        p.skillPoints += (nextQuestId >= 20 ? 3 : 2);
        GameWorld.addPlayerExp(p, v.expReward);
        if (v.bonusItemId > 0 && DataMain.ITEMS.containsKey(v.bonusItemId)) {
            DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(v.bonusItemId);
            PlayerAccount.ItemInst reward = (tpl.type >= 1 && tpl.type <= 6 || tpl.type == 17)
                ? PlayerAccount.createStandardEquipItem(v.bonusItemId)
                : new PlayerAccount.ItemInst(v.bonusItemId, Math.max(1, v.bonusItemQty));
            p.addItemToBag(reward);
        }
        p.mainQuestId = nextQuestId;
        p.mainQuestStep = nextStepId;
        p.mainQuestProgress = 0;

        int nextCi = collectItem(p.mainQuestId);
        if (nextCi > 0) {
            int req = collectReq(p.mainQuestId), have = Math.min(req, p.countItemInBag(nextCi));
            p.mainQuestStep = (have >= req) ? 2 : 1;
            p.mainQuestProgress = (have >= req) ? 1 : have;
        }

        PacketWriter.sendCurrencies(p.conn, p);
        PacketWriter.sendBagItems(p.conn, p);
        PacketWriter.sendItemShortcuts(p.conn, p);
        PacketWriter.sendSkillPoints(p.conn, p);
        PacketWriter.sendMainQuest(p.conn, p);
        PacketWriter.sendToast(p.conn, "Hoàn thành nhiệm vụ: +" + v.goldReward + " Vàng, +" + v.expReward + " EXP!");
        p.save();
    }
}
