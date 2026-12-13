package tlr.server;

import java.util.concurrent.ThreadLocalRandom;

import static tlr.server.QuestManager.*;

/**
 * Xử lý tiến độ 42 Nhiệm Vụ Chính Tuyến: quái, Boss 1v1 / Thế Giới, CSKB (#505), thu thập, thoại NPC & trao thưởng.
 */
public final class StoryQuestProgressHandler {
    private StoryQuestProgressHandler() {}

    public static int rollQuestItemDrop(PlayerAccount killer, GameWorld.LiveMob m) {
        if (!FeatureFlags.ENABLE_STORY_QUESTS || killer == null || m == null) return -1;
        int tpl = m.templateId;
        int chance = (int) Math.min(100, Math.round(80 * DataMain.studioDropMultiplier));
        if (ThreadLocalRandom.current().nextInt(100) >= chance) return -1;
        if (killer.mainQuestId == 7 && killer.mainQuestStep == 1 && (tpl == 15 || tpl == 58 || tpl == 26)) return 180;
        if (killer.mainQuestId == 7 && killer.mainQuestStep == 2 && (tpl == 18 || tpl == 21 || tpl == 24 || tpl == 3 || tpl == 45 || tpl == 51)) return 181;
        if (killer.mainQuestId == 8 && killer.mainQuestStep == 2 && (tpl == 91 || tpl == 90 || tpl == 11 || tpl == 23 || tpl == 59 || tpl == 60 || tpl == 41 || tpl == 42 || tpl == 4)) return 177;
        return -1;
    }

    public static void onQuestItemPicked(PlayerAccount p, int itemTemplateId) {
        if (!FeatureFlags.ENABLE_STORY_QUESTS || p == null) return;
        if (itemTemplateId == MysteryCapsuleManager.ITEM_MYSTERY_CAPSULE && FeatureFlags.ENABLE_MYSTERY_CAPSULE) {
            if ((p.mainQuestId == 27 || p.mainQuestId == 30) && p.mainQuestStep == 1) {
                int target = (p.mainQuestId == 27) ? 30 : 50;
                advanceKillCounter(p, target, "Đã nhặt đủ " + target + " Capsule Kỳ Bí! Hãy quay về báo cáo Trunks Tương Lai.");
            }
            return;
        }
        syncCollectQuestProgress(p, itemTemplateId);
    }

    public static void syncCollectQuestProgress(PlayerAccount p, int itemTemplateId) {
        if (!FeatureFlags.ENABLE_STORY_QUESTS || p == null) return;
        if (p.mainQuestId == 7 && (itemTemplateId == 180 || itemTemplateId == 181)) {
            int h180 = Math.min(10, p.countItemInBag(180)), h181 = Math.min(10, p.countItemInBag(181));
            if (p.mainQuestStep >= 2 && h180 < 10) setStepAndNotify(p, 1, h180, "Thiếu Thịt heo rừng (" + h180 + "/10), hãy thu thập thêm!", true);
            else if (p.mainQuestStep == 1 && h180 >= 10) {
                if (h181 >= 10) setStepAndNotify(p, 3, 1, "Đã thu thập đủ Thịt heo rừng và Lông vũ! Hãy quay về báo cáo.", true);
                else setStepAndNotify(p, 2, h181, "Đã đủ 10 Thịt heo rừng! Tiếp tục thu thập 10 Lông vũ.", true);
            } else if (p.mainQuestStep == 3 && h181 < 10) setStepAndNotify(p, 2, h181, "Thiếu Lông vũ (" + h181 + "/10), hãy thu thập thêm!", true);
            else if (p.mainQuestStep == 2 && h181 >= 10) setStepAndNotify(p, 3, 1, "Đã thu thập đủ 10 Lông vũ! Hãy quay về gặp kỹ sư trạm tàu.", true);
            else if (p.mainQuestStep <= 2) { p.mainQuestProgress = (p.mainQuestStep == 1) ? h180 : h181; sendProgressTick(p); p.save(); }
        } else if (p.mainQuestId == 8 && itemTemplateId == 177 && p.mainQuestStep >= 2) {
            int have = Math.min(15, p.countItemInBag(177));
            if (p.mainQuestStep == 3 && have < 15) setStepAndNotify(p, 2, have, "Thiếu Vỏ ốc anh vũ (" + have + "/15), hãy thu thập thêm!", true);
            else if (p.mainQuestStep == 2 && have >= 15) setStepAndNotify(p, 3, 1, "Đã thu thập đủ 15 Vỏ ốc anh vũ! Hãy quay về gặp Quy lão Kame.", true);
            else if (p.mainQuestStep == 2) { p.mainQuestProgress = have; sendProgressTick(p); p.save(); }
        }
    }

    public static void onMobKilled(PlayerAccount killer, GameWorld.LiveMob m) {
        if (!FeatureFlags.ENABLE_STORY_QUESTS || killer == null || m == null) return;
        DailyQuestManager.onMobKilled(killer, m);
        int q = killer.mainQuestId, st = killer.mainQuestStep, tpl = m.templateId;
        boolean normalMob = (tpl != 20 && tpl != 95) && !m.isWorldBoss;
        if (q == 2 && st == 1 && tpl == 20) { advanceKillCounter(killer, 5, "Đã đánh ngã 5 Người rơm! Hãy quay lại báo cáo."); return; }
        if ((st == 1 || st == 2) && handleDualStepMobKill(killer, q, st, tpl, normalMob)) return;
        if (st == 1 || (q == 9 && st == 3) || (q == 10 && st == 2)) handleSingleStepKill(killer, st, q, tpl, normalMob);
    }

    private static boolean handleDualStepMobKill(PlayerAccount k, int q, int st, int tpl, boolean normalMob) {
        switch (q) {
            case 12: return dualStep(k, st, k.mapId == 23 && tpl == 46, 80, "Đã đủ 80 Soldier! Tiếp tục diệt 100 Blueberry.",
                (k.mapId == 23 || k.mapId == 24) && tpl == 47, 100, "Đã hoàn thành! Hãy báo cáo Neiru tại Làng Neiru.");
            case 14: return dualStep(k, st, k.mapId == 25 && tpl == 48, 130, "Đã đủ 130 Raspberry! Tiến sang Núi Maima diệt 160 Nabana hoặc Lính đầu trọc.",
                k.mapId == 26 && (tpl == 49 || tpl == 164 || tpl == 167), 160, "Đã xuyên thủng phòng tuyến Namek! Báo cáo Neiru tại Làng Neiru.");
            case 17: return dualStep(k, st, k.mapId == 71 && (tpl == 111 || tpl == 112), 200, "Đã đủ 200 Salza hoặc Neiz! Tiếp tục diệt 200 Dore hoặc Glacius.",
                k.mapId == 71 && (tpl == 113 || tpl == 114), 200, "Đã càn quét Chiến trường Namek! Báo cáo Neiru tại Làng Neiru.");
            case 24: return dualStep(k, st, k.mapId == 33 && normalMob, 400, "Đã đủ 400 quái Thung lũng cát! Tiến sang Sa mạc quỷ diệt 400 quái.",
                k.mapId == 29 && normalMob, 400, "Đã vượt Sa mạc Manta Đợt 1! Báo cáo Trunks Tương Lai.");
            case 25: return dualStep(k, st, (k.mapId == 30 || k.mapId == 31) && normalMob, 450, "Đã đủ 450 quái Manta hoặc Ốc đảo! Tiến tới Làng cát diệt 450 quái.",
                k.mapId == 32 && normalMob, 450, "Đã hoàn thành! Báo cáo Trunks Tương Lai nhận Máy dò Capsule.");
            case 26: return dualStep(k, st, k.mapId == 44 && normalMob, 450, "Đã đủ 450 quái Vách núi đen! Tiến sang Thung lũng sương mù diệt 450 quái.",
                k.mapId == 45 && normalMob, 450, "Đã đổ bộ Tương Lai Đổ Nát! Báo cáo Trunks Tương Lai.");
            case 28: return dualStep(k, st, k.mapId == 46 && normalMob, 550, "Đã đủ 550 quái Bờ vực sương mù! Tiến vào Vực u linh diệt 550 quái.",
                k.mapId == 47 && normalMob, 550, "Đã áp sát Vực U Linh! Báo cáo Trunks Tương Lai.");
            case 33: return dualStep(k, st, k.mapId == 54 && normalMob, 600, "Đã đủ 600 quái Làng Jingle! Tiến sang Núi băng diệt 700 quái.",
                k.mapId == 52 && normalMob, 700, "Đã chinh phục Làng Jingle và Núi băng! Báo cáo Suno.");
            case 34: return dualStep(k, st, k.mapId == 53 && normalMob, 850, "Đã đủ 850 quái Rừng băng! Tiến sang Cánh đồng tuyết diệt 900 quái.",
                k.mapId == 55 && normalMob, 900, "Đã xuyên qua bão tuyết! Báo cáo Suno tại Làng Jingle.");
            default: return false;
        }
    }

    private static boolean dualStep(PlayerAccount k, int st, boolean s1, int t1, String m1, boolean s2, int t2, String m2) {
        if (st == 1 && s1) advanceKill(k, t1, 2, true, m1);
        else if (st == 2 && s2) advanceKill(k, t2, 3, false, m2);
        return true;
    }

    private static void handleSingleStepKill(PlayerAccount k, int st, int q, int tpl, boolean normalMob) {
        boolean noWb = !FeatureFlags.ENABLE_WORLD_BOSSES;
        switch (q) {
            case 4: if (tpl == 1 || tpl == 5 || tpl == 14) advanceKillCounter(k, 15, null); break;
            case 5: if (tpl == 17 || tpl == 19 || tpl == 25) advanceKillCounter(k, 20, null); break;
            case 8:
                if ((k.mapId == 9 || k.mapId == 4 || k.mapId == 14 || k.mapId == 10 || k.mapId == 5 || k.mapId == 15) && normalMob) {
                    if (++k.mainQuestProgress >= 25) {
                        int h177 = Math.min(15, k.countItemInBag(177));
                        setStepAndNotify(k, h177 >= 15 ? 3 : 2, h177 >= 15 ? 1 : h177,
                            h177 >= 15 ? "Đã đủ 25 quái và 15 Vỏ ốc anh vũ! Hãy gặp Quy lão Kame." : "Đã diệt đủ 25 quái ngoại ô! Tới Sông Naoki nhặt 15 Vỏ ốc anh vũ.", true);
                    } else { sendProgressTick(k); k.save(); }
                }
                break;
            case 9: if (!FeatureFlags.ENABLE_PRIVATE_DUEL_BOSS && st == 3 && k.mapId == 16 && normalMob) advanceKill(k, 25, 4, false, "Đã diệt 25 quái Thánh địa Karin! Báo cáo Bora."); break;
            case 10: if (!FeatureFlags.ENABLE_PRIVATE_DUEL_BOSS && st == 2 && k.mapId == 19 && normalMob) advanceKill(k, 25, 3, false, "Đã diệt 25 quái Rừng Karin! Báo cáo Thượng đế."); break;
            case 11: if (k.mapId == 19 && normalMob) advanceKillCounter(k, 30, "Đã diệt 30 quái Rừng Karin! Tới Làng Neiru gặp Neiru."); break;
            case 13: if (noWb && k.mapId >= 23 && k.mapId <= 25 && normalMob) advanceKillCounter(k, 60, null); break;
            case 15: if (noWb && k.mapId >= 25 && k.mapId <= 27 && normalMob) advanceKillCounter(k, 120, null); break;
            case 16: if (k.mapId == 27 && (tpl == 164 || tpl == 165 || tpl == 166 || tpl == 168)) advanceKillCounter(k, 180, null); break;
            case 18: if (noWb && k.mapId == 71 && normalMob) advanceKillCounter(k, 250, "Đã quét sạch Chiến trường Namek! Về Làng Aru gặp Bulma."); break;
            case 19: if (k.mapId == 20 && normalMob) advanceKillCounter(k, 250, "Đã diệt 250 quái Thành phố phía tây! Báo cáo Trunks Tương Lai."); break;
            case 20: if (noWb && k.mapId == 20 && normalMob) advanceKillCounter(k, 250, null); break;
            case 21: if (k.mapId == 22 && normalMob) advanceKillCounter(k, 300, "Đã giải phóng Thành phố Satan! Báo cáo Trunks Tương Lai."); break;
            case 22: if (k.mapId == 21 && normalMob) advanceKillCounter(k, 350, "Đã tiến quân Thành phố phía đông! Báo cáo Trunks Tương Lai."); break;
            case 23: if (noWb && k.mapId == 21 && normalMob) advanceKillCounter(k, 350, null); break;
            case 27: if (!FeatureFlags.ENABLE_MYSTERY_CAPSULE && WorldRegions.isFutureWastelandMap(k.mapId) && normalMob) advanceKillCounter(k, 300, null); break;
            case 29: if (noWb && k.mapId == 47 && normalMob) advanceKillCounter(k, 500, null); break;
            case 30: if (!FeatureFlags.ENABLE_MYSTERY_CAPSULE && WorldRegions.isFutureWastelandMap(k.mapId) && normalMob) advanceKillCounter(k, 500, null); break;
            case 31: if (k.mapId == 48 && normalMob) advanceKillCounter(k, 750, "Đã dọn sạch Dòng sông chết! Báo cáo Trunks để lên Võ đài Xên."); break;
            case 32: if (noWb && k.mapId == 48 && normalMob) advanceKillCounter(k, 750, null); break;
            case 35: if (k.mapId == 56 && normalMob) advanceKillCounter(k, 1_000, "Đã diệt 1,000 quái Dòng sông băng! Báo cáo Suno."); break;
            case 36: if (noWb && k.mapId == 56 && normalMob) advanceKillCounter(k, 1_000, null); break;
            case 37: if (k.mapId == 72 && normalMob) advanceKillCounter(k, 900, "Đã diệt 900 quái Cửa Tàu Babidi! Báo cáo Thần Vũ Trụ Shin."); break;
            case 38: if (k.mapId == 73 && normalMob) advanceKillCounter(k, 1_000, "Đã đột nhập Tầng Hầm Ma Giới! Báo cáo Thần Vũ Trụ Shin."); break;
            case 39: if (noWb && k.mapId == 73 && normalMob) advanceKillCounter(k, 1_000, null); break;
            case 40:
                if (k.mapId == 74 && normalMob) {
                    if (FeatureFlags.ENABLE_WORLD_BOSSES) advanceKill(k, 1_200, 2, true, "Đã diệt 1,200 quái Phòng Kén Ma Bư! Hãy hạ gục Ma Bư Mập.");
                    else advanceKillCounter(k, 1_200, "Đã dọn sạch Phòng Kén Ma Bư! Báo cáo Thần Vũ Trụ Shin.");
                }
                break;
            case 41: if (k.mapId == 75 && normalMob) advanceKillCounter(k, 1_400, "Đã hoàn thành thử thách Thánh Địa Kaio! Báo cáo Thần Vũ Trụ Shin."); break;
            case 42: if (noWb && k.mapId == 75 && normalMob) advanceKillCounter(k, 1_500, "Đã bảo vệ Thánh Địa Kaio! Gặp Shin nhận thưởng tối thượng."); break;
        }
    }

    public static void onBossPhaseDefeated(PlayerAccount k, String bossName, int defeatedPhase) {
        if (!FeatureFlags.ENABLE_STORY_QUESTS || k == null || bossName == null) return;
        String bn = bossName.toLowerCase();
        int q = k.mainQuestId, st = k.mainQuestStep;
        if (q == 9 && st == 3 && FeatureFlags.ENABLE_PRIVATE_DUEL_BOSS && k.mapId == 16 && bn.contains("pảy")) {
            setStepAndNotify(k, 4, 1, "Đã đánh bại Tàu Pảy Pảy! Hãy báo cáo Bora tại Thánh địa Karin.", true); return;
        }
        if (q == 10 && st == 2 && FeatureFlags.ENABLE_PRIVATE_DUEL_BOSS && k.mapId == 18 && bn.contains("raditz")) {
            setStepAndNotify(k, 3, 1, "Đã đánh bại Raditz! Hãy báo cáo Thượng đế tại Thần điện.", true); return;
        }
        if (!FeatureFlags.ENABLE_WORLD_BOSSES) return;
        if (q == 13 && k.mapId >= 23 && k.mapId <= 27) {
            if (st == 1 && bn.contains("kuku")) setStepAndNotify(k, 2, 0, "Đã hạ Kuku! Tiếp tục truy diệt Mập Đầu Đinh.", true);
            else if (st == 2 && (bn.contains("đầu đinh") || bn.contains("dodoria"))) setStepAndNotify(k, 3, 0, "Đã hạ Mập Đầu Đinh! Tiếp tục truy diệt Rambo.", true);
            else if (st == 3 && (bn.contains("rambo") || bn.contains("zarbon"))) setStepAndNotify(k, 4, 1, "Đã hạ đủ 3 đệ tử Fide! Về Làng Neiru báo cáo Neiru.", true);
        } else if (q == 15 && k.mapId >= 23 && k.mapId <= 27) {
            if (st >= 1 && st <= 5 && bn.contains("đội trưởng ginyu")) setStepAndNotify(k, 6, 1, "Đã đánh bại Đội Trưởng Ginyu! Về Làng Neiru báo cáo Neiru.", true);
            else if (st == 1 && (bn.contains("số 4") || bn.contains("guldo"))) setStepAndNotify(k, 2, 0, "Đã hạ Số 4 Guldo! Tiếp tục hạ Số 3 Recoome.", true);
            else if (st == 2 && (bn.contains("số 3") || bn.contains("recoome"))) setStepAndNotify(k, 3, 0, "Đã hạ Số 3 Recoome! Tiếp tục hạ Số 2 Burter.", true);
            else if (st == 3 && (bn.contains("số 2") || bn.contains("burter"))) setStepAndNotify(k, 4, 0, "Đã hạ Số 2 Burter! Tiếp tục hạ Số 1 Jeice.", true);
            else if (st == 4 && (bn.contains("số 1") || bn.contains("jeice"))) setStepAndNotify(k, 5, 0, "Đã hạ Số 1 Jeice! Tiếp tục hạ Đội Trưởng Ginyu.", true);
        } else if (q == 18 && k.mapId == 71 && bn.contains("fide") && st == defeatedPhase && defeatedPhase >= 1 && defeatedPhase <= 3) {
            setStepAndNotify(k, defeatedPhase + 1, defeatedPhase == 3 ? 1 : 0, defeatedPhase < 3 ? ("Đã hạ Fide Cấp " + defeatedPhase + "! Tiếp tục hạ Fide Cấp " + (defeatedPhase + 1) + "!") : "Đã hạ gục Fide Cấp 3! Về Làng Aru gặp Bulma!", true);
        } else if (q == 20 && k.mapId == 20) {
            if (st == 1 && bn.contains("apk 19")) setStepAndNotify(k, 2, 0, "Đã hạ APK 19! Tiếp tục đánh bại APK 20.", true);
            else if (st == 2 && bn.contains("apk 20")) setStepAndNotify(k, 3, 1, "Đã hạ APK 20! Báo cáo Trunks Tương Lai.", true);
        } else if (q == 23 && k.mapId == 21) {
            if (st == 1 && bn.contains("pic")) setStepAndNotify(k, 2, 0, "Đã hạ Pic! Tiếp tục đánh bại Poc.", true);
            else if (st == 2 && bn.contains("poc")) setStepAndNotify(k, 3, 0, "Đã hạ Poc! Tiếp tục đánh bại King Kong.", true);
            else if (st == 3 && bn.contains("king")) setStepAndNotify(k, 4, 1, "Đã hạ bộ ba người máy! Báo cáo Trunks Tương Lai.", true);
        } else if (q == 29 && k.mapId == 47 && (bn.contains("xên") || bn.contains("cell")) && st == defeatedPhase && defeatedPhase >= 1 && defeatedPhase <= 3) {
            setStepAndNotify(k, defeatedPhase + 1, defeatedPhase == 3 ? 1 : 0, defeatedPhase < 3 ? ("Đã hạ Xên Cấp " + defeatedPhase + "! Tiếp tục hạ dạng tiếp theo!") : "Đã hạ Xên Hoàn Thiện tại Vực u linh! Báo cáo Trunks!", true);
        } else if (q == 32 && st == 1 && k.mapId == 34 && (bn.contains("xên") || bn.contains("cell")) && !bn.contains("xên con")) {
            setStepAndNotify(k, 2, 1, "Đã chiến thắng Võ đài Xên Bọ Hung! Về Làng Aru báo Tiến sĩ Brief.", true);
        } else if (q == 36 && k.mapId == 56 && bn.contains("cooler") && st == defeatedPhase && defeatedPhase >= 1 && defeatedPhase <= 2) {
            setStepAndNotify(k, defeatedPhase + 1, defeatedPhase == 2 ? 1 : 0, defeatedPhase == 1 ? "Đã hạ Cooler! Tiếp tục hạ Cooler Hoàn Thiện!" : "Đã hạ Cooler Hoàn Thiện! Báo cáo Suno!", true);
        } else if (q == 39 && st == 1 && k.mapId == 73 && bn.contains("dabura")) {
            setStepAndNotify(k, 2, 1, "Đã hạ Vua Ma Giới Dabura! Báo cáo Thần Vũ Trụ Shin.", true);
        } else if (q == 40 && k.mapId == 74 && bn.contains("ma bư")) {
            if (st == 2 && defeatedPhase == 1) setStepAndNotify(k, 3, 0, "Đã hạ Ma Bư Mập! Tiếp tục đánh bại Ma Bư Gầy.", true);
            else if (st == 3 && defeatedPhase == 2) setStepAndNotify(k, 4, 1, "Đã hạ Ma Bư Gầy! Báo cáo Thần Vũ Trụ Shin.", true);
        } else if (q == 42 && k.mapId == 75) {
            if (st == 1 && defeatedPhase == 1 && bn.contains("super bư")) setStepAndNotify(k, 2, 0, "Đã hạ Super Bư! Tiếp tục quyết chiến Kid Bư!", true);
            else if (st == 2 && defeatedPhase == 2 && bn.contains("kid bư")) setStepAndNotify(k, 3, 1, "CHIẾN CÔNG HIỂN HÁCH! Đã hạ Kid Bư! Gặp Thần Vũ Trụ Shin nhận thưởng!", true);
        }
    }

    private static void setStepAndNotify(PlayerAccount p, int step, int prog, String toast, boolean save) {
        p.mainQuestStep = step; p.mainQuestProgress = prog;
        PacketWriter.sendMainQuest(p.conn, p);
        if (toast != null) PacketWriter.sendToast(p.conn, toast);
        if (save) p.save();
    }

    private static void advanceKill(PlayerAccount p, int target, int nextStep, boolean resetZero, String doneMsg) {
        if (++p.mainQuestProgress >= target) setStepAndNotify(p, nextStep, resetZero ? 0 : 1, doneMsg, false);
        else sendProgressTick(p);
        p.save();
    }

    private static void advanceKillCounter(PlayerAccount p, int target, String customDoneMsg) {
        advanceKill(p, target, 2, false, customDoneMsg != null ? customDoneMsg : "Đã hoàn thành mục tiêu! Hãy đến gặp NPC để báo cáo nhiệm vụ.");
    }

    private static void sendProgressTick(PlayerAccount p) {
        PacketWriter.send(p.conn, 27, out -> { out.writeByte(1); out.writeInt(p.mainQuestProgress); });
    }

    public static boolean isQuestTargetNpc(PlayerAccount p, int npcId) {
        return FeatureFlags.ENABLE_STORY_QUESTS && p != null && StoryQuestDefinitions.buildMainQuestView(p).targetNpcId == npcId;
    }

    public static String handleQuestStepOrTurnIn(PlayerAccount p, int npcId) {
        if (!FeatureFlags.ENABLE_STORY_QUESTS || p == null) return null;
        QuestView v = StoryQuestDefinitions.buildMainQuestView(p);
        if (v.targetNpcId != npcId) return null;

        if (p.mainQuestId == 1 && p.mainQuestStep == 1) return advanceTalkStep(p, 2, 0, "\"Con thấy bụi cây ở đằng kia không? Đó chính là đậu thần Senzu, hãy qua đó và thu hoạch lấy vài hạt nhé\"");
        if (p.mainQuestId == 1 && p.mainQuestStep == 5) { grantQuestRewards(p, v, 2, 1); return "\"Giỏi lắm! Giờ con hãy ra sân tập phía bên phải và đánh ngã 5 Người rơm để rèn luyện đòn đánh cơ bản nhé!\""; }
        if (p.mainQuestId == 2 && p.mainQuestStep == 2) { grantQuestRewards(p, v, 3, 1); return "\"Rất khá! Hãy mở Rương đồ ngay cạnh nhà, lấy bộ võ phục mặc lên người và cộng điểm Tiềm năng đầu tiên nhé!\""; }
        if (p.mainQuestId == 3 && p.mainQuestStep == 6) { grantQuestRewards(p, v, 4, 1); return "\"Con đã trưởng thành thật rồi! Cổng sang " + tier1MapNameFor(p.classId) + " đã mở, hãy lên đường rèn luyện nhé!\""; }
        if (p.mainQuestId == 6 && p.mainQuestStep == 1) return advanceTalkStep(p, 2, 0, "\"Chào mừng chiến binh mới tới " + villageMapNameFor(p.classId) + "! Hãy ghé qua sân tàu vũ trụ gặp " + nName(villageShipNpcFor(p.classId)) + " nhé!\"");
        if (p.mainQuestId == 9 && p.mainQuestStep == 1) return advanceTalkStep(p, 2, 1, "\"Tàu Pảy Pảy là sát thủ cực kỳ nguy hiểm! Hãy leo Tháp Karin hỏi thăm Thần mèo Karin trước khi quay xuống khiêu chiến hắn!\"");
        if (p.mainQuestId == 9 && p.mainQuestStep == 2) return advanceTalkStep(p, 3, 0, "\"Meow! Đủ bản lĩnh rồi đấy! Hãy quay xuống gặp Bora bấm Khiêu chiến hạ Tàu Pảy Pảy đi!\"");
        if (p.mainQuestId == 10 && p.mainQuestStep == 1) return advanceTalkStep(p, 2, 0, "\"Tên Saiyan Raditz đã tìm tới Thần điện! Hãy chuẩn bị kỹ rồi bấm Khiêu chiến hạ gục hắn!\"");

        if (p.mainQuestId >= 4 && p.mainQuestId <= 42 && v.steps != null && v.curStepIdx == v.steps.length - 1 && v.progress >= v.targetCount) {
            if (p.mainQuestId == 7) {
                int h180 = p.countItemInBag(180), h181 = p.countItemInBag(181);
                if (h180 < 10) { setStepAndNotify(p, 1, h180, null, true); PacketWriter.sendBagItems(p.conn, p); return "\"Con chưa có đủ 10 Thịt heo rừng (" + h180 + "/10).\""; }
                if (h181 < 10) { setStepAndNotify(p, 2, h181, null, true); PacketWriter.sendBagItems(p.conn, p); return "\"Con chưa có đủ 10 Lông vũ (" + h181 + "/10).\""; }
                if (!hasSpace(p, v.bonusItemId, 0, 180, 10, 181, 10)) return denyFullBag(p);
                p.consumeItemFromBag(180, 10); p.consumeItemFromBag(181, 10);
            } else if (p.mainQuestId == 8) {
                int h177 = p.countItemInBag(177);
                if (h177 < 15) { setStepAndNotify(p, 2, h177, null, true); PacketWriter.sendBagItems(p.conn, p); return "\"Con chưa có đủ 15 Vỏ ốc anh vũ (" + h177 + "/15).\""; }
                if (!hasSpace(p, v.bonusItemId, 0, 177, 15, 0, 0)) return denyFullBag(p);
                p.consumeItemFromBag(177, 15);
            } else if (!hasSpace(p, v.bonusItemId, p.mainQuestId == 42 ? 205 : 0, 0, 0, 0, 0)) {
                return denyFullBag(p);
            }
            grantQuestRewards(p, v, p.mainQuestId + 1, 1);
            return "\"Xuất sắc lắm chiến binh " + p.name + "! Đây là phần thưởng xứng đáng cho nỗ lực của bạn. Hãy tiếp tục nhiệm vụ tiếp theo nhé!\"";
        }
        return null;
    }

    private static String denyFullBag(PlayerAccount p) {
        PacketWriter.sendToast(p.conn, "Hành trang đã đầy! Hãy dọn trống thêm ô trước khi nhận thưởng.");
        return "\"Hành trang của con đã đầy rồi! Hãy dọn trống ô chứa rồi quay lại nhận thưởng nhé!\"";
    }

    public static boolean canReceiveQuestBonus(PlayerAccount p, int bonusItemId, int consumeTplId, int consumeQty) {
        return hasSpace(p, bonusItemId, 0, consumeTplId, consumeQty, 0, 0);
    }

    private static boolean hasSpace(PlayerAccount p, int b1, int b2, int c1, int q1, int c2, int q2) {
        if (p == null) return false;
        int free = 0;
        for (PlayerAccount.ItemInst s : p.bagItems) if (s == null) free++;
        free += freedSlots(p, c1, q1) + (c2 != c1 ? freedSlots(p, c2, q2) : 0);
        return free >= needSlot(p, b1, c1, c2) + needSlot(p, b2, c1, c2);
    }

    private static int freedSlots(PlayerAccount p, int tplId, int qty) {
        if (tplId <= 0 || qty <= 0) return 0;
        int rem = qty, freed = 0;
        for (PlayerAccount.ItemInst s : p.bagItems) if (s != null && s.templateId == tplId && rem > 0) {
            if (s.quantity <= rem) { rem -= s.quantity; freed++; } else rem = 0;
        }
        return freed;
    }

    private static int needSlot(PlayerAccount p, int bonusId, int c1, int c2) {
        if (bonusId <= 0 || !DataMain.ITEMS.containsKey(bonusId)) return 0;
        DataMain.ItemTemplateDef t = DataMain.ITEMS.get(bonusId);
        boolean eq = t != null && ((t.type >= 1 && t.type <= 6) || t.type == 17 || t.type == 27 || t.type == 34);
        boolean st = t != null && !eq && (t.isUpToUp || t.type == 14 || t.type == 15 || t.type == 18 || t.type == 19 || t.type == 31 || t.type == 10 || t.type == 12 || t.type == 75 || t.type == 7 || t.type == 8 || t.type == 33 || t.type == 22 || t.type == 26 || t.type == 39 || t.type == 41 || t.type == 47);
        return (st && bonusId != c1 && bonusId != c2 && p.countItemInBag(bonusId) > 0) ? 0 : 1;
    }

    public static void useQuestSupportItem(PlayerAccount p, int bagIdx) {
        if (!FeatureFlags.ENABLE_STORY_QUESTS) { if (p != null) PacketWriter.sendToast(p.conn, "Hệ thống nhiệm vụ hiện chưa mở!"); return; }
        if (p == null || bagIdx < 0 || bagIdx >= p.bagItems.length || p.bagItems[bagIdx] == null) return;
        if (p.mainQuestId >= 43) { PacketWriter.sendToast(p.conn, "Bạn đã hoàn thành toàn bộ nhiệm vụ chính tuyến!"); return; }
        PlayerAccount.ItemInst support = p.bagItems[bagIdx];
        if (support.templateId != 162 || support.quantity <= 0) { if (support.quantity <= 0) p.bagItems[bagIdx] = null; return; }
        QuestView v = StoryQuestDefinitions.buildMainQuestView(p);
        int q = p.mainQuestId, extra2 = (q == 42) ? 205 : 0;
        int c1 = (q == 7) ? 180 : (q == 8 ? 177 : 0), q1 = (q == 7) ? Math.min(p.countItemInBag(180), 10) : (q == 8 ? Math.min(p.countItemInBag(177), 15) : 0);
        int c2 = (q == 7) ? 181 : 0, q2 = (q == 7) ? Math.min(p.countItemInBag(181), 10) : 0;
        if (support.quantity > 1 && !hasSpace(p, v.bonusItemId, extra2, c1, q1, c2, q2)) {
            PacketWriter.sendToast(p.conn, "Hành trang đã đầy! Hãy dọn trống ô trước khi dùng Hỗ trợ nhiệm vụ."); return;
        }
        if (--support.quantity <= 0) p.bagItems[bagIdx] = null;
        if (q1 > 0) p.consumeItemFromBag(c1, q1);
        if (q2 > 0) p.consumeItemFromBag(c2, q2);
        grantQuestRewards(p, v, q + 1, 1);
        PacketWriter.sendToast(p.conn, "Đã dùng Hỗ trợ nhiệm vụ hoàn thành: " + v.title + "!");
    }

    private static String advanceTalkStep(PlayerAccount p, int nextStep, int nextProgress, String reply) {
        setStepAndNotify(p, nextStep, nextProgress, null, true);
        return reply;
    }

    private static void grantQuestRewards(PlayerAccount p, QuestView v, int nextQuestId, int nextStepId) {
        int q = p.mainQuestId;
        p.gem += (q == 3 ? 25L : (q >= 37 ? 100L : q >= 32 ? 80L : q >= 24 ? 50L : q >= 12 ? 30L : (q >= 4 ? 15L : 0L)));
        p.gold += v.goldReward;
        p.skillPoints += (nextQuestId >= 20 ? 3 : 2);
        GameWorld.addPlayerExp(p, v.expReward);
        giveRewardItem(p, v.bonusItemId, v.bonusItemQty);
        if (q == 42) giveRewardItem(p, 205, 2);

        p.mainQuestId = nextQuestId; p.mainQuestStep = nextStepId; p.mainQuestProgress = 0;
        if (p.mainQuestId == 7) {
            int h180 = Math.min(10, p.countItemInBag(180)), h181 = Math.min(10, p.countItemInBag(181));
            if (h180 >= 10) { p.mainQuestStep = (h181 >= 10) ? 3 : 2; p.mainQuestProgress = (h181 >= 10) ? 1 : h181; }
            else p.mainQuestProgress = h180;
        }
        PacketWriter.sendCurrencies(p.conn, p); PacketWriter.sendBagItems(p.conn, p);
        PacketWriter.sendItemShortcuts(p.conn, p); PacketWriter.sendSkillPoints(p.conn, p);
        PacketWriter.sendMainQuest(p.conn, p);
        PacketWriter.sendToast(p.conn, "Hoàn thành nhiệm vụ: +" + v.goldReward + " Vàng, +" + v.expReward + " EXP!");
        p.save();
    }

    private static void giveRewardItem(PlayerAccount p, int itemId, int qty) {
        if (itemId <= 0 || !DataMain.ITEMS.containsKey(itemId)) return;
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(itemId);
        p.addItemToBag((tpl.type >= 1 && tpl.type <= 6 || tpl.type == 17)
            ? PlayerAccount.createStandardEquipItem(itemId) : new PlayerAccount.ItemInst(itemId, Math.max(1, qty)));
    }
}
