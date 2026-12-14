package tlr.server;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Kiểm thử hồi quy Chống spam nhặt đồ đa tầng (PickupAntiSpamGuard + MoveThenPickItem)
 * & Đồng bộ Đá Ngũ Sắc chung / loại bỏ #364..#371 (<= 240 dòng).
 */
public final class PickupAntiSpamSmokeTest {
    private static int checks = 0;

    private PickupAntiSpamSmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("PICKUP_ANTISPAM_SMOKE_FAIL: " + msg);
        checks++;
    }

    public static int runAll(Path root) throws Exception {
        checks = 0;
        verifySlidingWindowsAndDuplicate();
        verifyFailPenaltyToastAndAutoPick();
        verifyZoneDropCapAndMoveThenPick(root);
        verifyNoDeprecatedStones364To371(root);
        return checks;
    }

    private static void verifySlidingWindowsAndDuplicate() {
        long t0 = System.currentTimeMillis();
        int p1 = 990101, p2 = 990102;
        try {
            // Sliding window 5/1s & 15/5s across 3 waves
            for (int i = 0; i < 5; i++) {
                check(PickupAntiSpamGuard.allowManualPickup(p1, 1000 + i, t0 + i * 10L), "Wave1 pick #" + i + " phải ALLOW");
            }
            check(!PickupAntiSpamGuard.allowManualPickup(p1, 1005, t0 + 999L), "Pick #6 trong 1s phải DROP");

            for (int i = 0; i < 5; i++) {
                check(PickupAntiSpamGuard.allowManualPickup(p1, 1010 + i, t0 + 1_100L + i * 10L), "Wave2 pick #" + i + " phải ALLOW");
            }
            check(!PickupAntiSpamGuard.allowManualPickup(p1, 1015, t0 + 1_900L), "Wave2 pick #6 trong 1s phải DROP");

            for (int i = 0; i < 5; i++) {
                check(PickupAntiSpamGuard.allowManualPickup(p1, 1020 + i, t0 + 2_200L + i * 10L), "Wave3 pick #" + i + " phải ALLOW");
            }
            check(!PickupAntiSpamGuard.allowManualPickup(p1, 1030, t0 + 3_500L), "Pick #16 trong 5s phải DROP");
            check(!PickupAntiSpamGuard.allowManualPickup(p1, 1031, t0 + 4_999L), "Tại 4999ms vẫn chạm trần 15/5s phải DROP");
            check(PickupAntiSpamGuard.allowManualPickup(p1, 1032, t0 + 5_050L), "Sau 5000ms phải mở lại quota 5s");

            // Duplicate dropId: lần 1 & 2 trong 1.2s ALLOW, lần 3 DROP, >=1200ms mở lại
            check(PickupAntiSpamGuard.allowManualPickup(p2, 555, t0), "Duplicate dropId lần 1 phải ALLOW");
            check(PickupAntiSpamGuard.allowManualPickup(p2, 555, t0 + 300L), "Duplicate dropId lần 2 phải ALLOW");
            check(!PickupAntiSpamGuard.allowManualPickup(p2, 555, t0 + 1_199L), "Duplicate dropId lần 3 trong 1.2s phải DROP");
            check(PickupAntiSpamGuard.allowManualPickup(p2, 555, t0 + 1_200L), "Duplicate dropId sau >=1200ms phải mở lại");
        } finally {
            PickupAntiSpamGuard.onPlayerRemoved(p1);
            PickupAntiSpamGuard.onPlayerRemoved(p2);
        }
    }

    private static void verifyFailPenaltyToastAndAutoPick() {
        long t0 = System.currentTimeMillis();
        int p3 = 990103, p4 = 990104, p5 = 990105, pAuto = 990106;
        GameWorld.ZoneInstance z = GameWorld.getZone(1, (byte) 0);
        z.drops.clear();
        try {
            for (int i = 0; i < 9; i++) PickupAntiSpamGuard.recordPickupFailure(p3, t0 + i * 100L);
            check(PickupAntiSpamGuard.allowManualPickup(p3, 700, t0 + 900L), "9 lỗi nhặt chưa được khóa");
            PickupAntiSpamGuard.recordPickupFailure(p3, t0 + 1_000L);
            check(!PickupAntiSpamGuard.allowManualPickup(p3, 701, t0 + 3_999L), "Lỗi thứ 10 trong 5s phải khóa 3000ms");
            check(PickupAntiSpamGuard.allowManualPickup(p3, 702, t0 + 4_001L), "Sau 3001ms phải tự mở khóa");

            for (int i = 0; i < 9; i++) PickupAntiSpamGuard.recordPickupFailure(p5, t0);
            PickupAntiSpamGuard.recordPickupFailure(p5, t0 + 5_001L);
            check(PickupAntiSpamGuard.allowManualPickup(p5, 703, t0 + 5_002L),
                "9 lỗi ở t0 + 1 lỗi ở t0+5001ms ngoài cửa sổ 5s không được khóa");

            check(PickupAntiSpamGuard.shouldSendErrorToast(p4, t0), "Error toast lần 1 phải true");
            check(!PickupAntiSpamGuard.shouldSendErrorToast(p4, t0 + 1_499L), "Error toast <1500ms phải false");
            check(PickupAntiSpamGuard.shouldSendErrorToast(p4, t0 + 1_500L), "Error toast >=1500ms phải true");

            check(PickupAntiSpamGuard.allowAutoPickTick(p4, t0), "Auto-pick tick lần 1 phải true");
            check(!PickupAntiSpamGuard.allowAutoPickTick(p4, t0 + 399L), "Auto-pick <400ms phải false");
            check(PickupAntiSpamGuard.allowAutoPickTick(p4, t0 + 400L), "Auto-pick >=400ms phải true");

            for (int i = 0; i < 10; i++) PickupAntiSpamGuard.recordPickupFailure(pAuto, t0);
            check(!PickupAntiSpamGuard.allowManualPickup(pAuto, 704, t0 + 100L), "Đang penalty manual phải chặn allowManualPickup");
            PlayerAccount ap = new PlayerAccount();
            ap.initCharacter("AutoPenTest", 1);
            ap.playerId = pAuto; ap.mapId = 1; ap.zoneId = 0; ap.gold = 0L; ap.x = 100f; ap.y = 100f;
            List<GameWorld.GroundDrop> list = new ArrayList<>();
            MobDropPickupManager.spawnDrop(z, list, 170, 1, 777L, 120f, 100f, pAuto, t0);
            GameWorld.GroundDrop gd = list.get(0);
            MobDropPickupManager.handlePickItem(ap, gd.dropId);
            check(z.drops.containsKey(gd.dropId) && ap.gold == 0L, "Đang penalty manual không được nhặt tay");
            MobDropPickupManager.handleAutoPickItem(ap, gd.dropId);
            check(!z.drops.containsKey(gd.dropId) && ap.gold == 777L, "handleAutoPickItem vẫn phải nhặt được khi đang penalty manual");
        } finally {
            z.drops.clear();
            PickupAntiSpamGuard.onPlayerRemoved(p3);
            PickupAntiSpamGuard.onPlayerRemoved(p4);
            PickupAntiSpamGuard.onPlayerRemoved(p5);
            PickupAntiSpamGuard.onPlayerRemoved(pAuto);
        }
    }

    private static void verifyZoneDropCapAndMoveThenPick(Path root) throws Exception {
        long t0 = System.currentTimeMillis();
        GameWorld.ZoneInstance z = GameWorld.getZone(1, (byte) 0);
        z.drops.clear();
        try {
            List<GameWorld.GroundDrop> spawned = new ArrayList<>();
            MobDropPickupManager.spawnDrop(z, spawned, 170, 1, 100L, 100f, 100f, 1, t0 - 10_000L);
            int oldGoldId = spawned.get(0).dropId;
            MobDropPickupManager.spawnDrop(z, spawned, 188, 1, 0L, 120f, 100f, 1, t0 - 9_000L);
            int dbId = spawned.get(1).dropId;
            MobDropPickupManager.spawnDrop(z, spawned, 162, 1, 0L, 140f, 100f, 1, t0 - 8_000L);
            int questId = spawned.get(2).dropId;
            MobDropPickupManager.spawnDrop(z, spawned, 204, 1, 0L, 150f, 100f, 1, t0 - 7_000L);
            int c204Id = spawned.get(3).dropId;
            MobDropPickupManager.spawnDrop(z, spawned, 205, 1, 0L, 160f, 100f, 1, t0 - 6_000L);
            int c205Id = spawned.get(4).dropId;
            MobDropPickupManager.spawnDrop(z, spawned, 239, 1, 0L, 170f, 100f, 1, t0 - 5_000L);
            int p239Id = spawned.get(5).dropId;
            for (int i = 0; i < 122; i++) {
                MobDropPickupManager.spawnDrop(z, spawned, 170, 1, 100L, 200f, 100f, 1, t0 + i);
            }
            check(z.drops.size() <= PickupAntiSpamGuard.MAX_DROPS_PER_ZONE,
                "Zone drop cap phải <= 120 (hiện tại=" + z.drops.size() + ")");
            check(!z.drops.containsKey(oldGoldId), "Đồ vàng/thường cũ nhất phải bị evict khi vượt trần 120");
            check(z.drops.containsKey(dbId) && z.drops.containsKey(questId)
                    && z.drops.containsKey(c204Id) && z.drops.containsKey(c205Id) && z.drops.containsKey(p239Id),
                "Ngọc Rồng #188, NV #162, Rương #204/#205 và Đá bảo vệ #239 phải được bảo toàn khi dọn trần zone");
        } finally {
            z.drops.clear();
        }

        String moveSrc = Files.readString(root.resolve("Client/patch_src/MoveThenPickItem.java"), StandardCharsets.UTF_8);
        check(moveSrc.contains("GLOBAL_SEND_COOLDOWN_MS = 220L") && moveSrc.contains("SAME_ITEM_COOLDOWN_MS = 800L"),
            "MoveThenPickItem.java phải có GLOBAL_SEND_COOLDOWN_MS = 220L và SAME_ITEM_COOLDOWN_MS = 800L");
        String aBody = extractMethodBody(moveSrc, "public boolean a()");
        check(moveSrc.contains("private static int sendPickupOnce(int id)") && aBody.contains("sendPickupOnce(") && aBody.contains("!= 0"),
            "MoveThenPickItem.a() phải dùng sendPickupOnce(...) != 0 để không hủy task khi chờ 220ms");
        String mobDropSrc = Files.readString(root.resolve("Server/src/tlr/server/MobDropPickupManager.java"), StandardCharsets.UTF_8);
        check(extractMethodBody(mobDropSrc, "broadcastSpawnedDrops").contains("z.drops.containsKey"),
            "MobDropPickupManager.broadcastSpawnedDrops phải lọc z.drops.containsKey chống Ghost Drop");
    }

    private static void verifyNoDeprecatedStones364To371(Path root) throws Exception {
        int[][] legacyPairs = { {364, 134}, {367, 120}, {369, 141} };
        for (int[] pair : legacyPairs) {
            check(ForgeConfig.isDeprecatedJunkForgeItem(pair[0]), "ID cũ #" + pair[0] + " phải là deprecated junk");
            check(ForgeConfig.convertDeprecatedForgeItemId(pair[0]) == pair[1],
                "Sai mapping quy đổi #" + pair[0] + " -> #" + pair[1]);
        }
        int[] petStoneIds = { 365, 366, 368, 370, 371 };
        for (int id : petStoneIds) {
            check(!ForgeConfig.isDeprecatedJunkForgeItem(id) && ForgeConfig.convertDeprecatedForgeItemId(id) == id,
                "Đá Đệ tử #" + id + " không được là deprecated junk hoặc tự quy đổi");
            check(PetGearTierManager.isPetUpgradeStone(id), "Thiếu nhận diện Đá Đệ tử #" + id);
            check(ForgeConfig.getStoneColor(id) == -1 && ForgeConfig.getStoneLevel(id) == 0,
                "Đá Đệ tử #" + id + " không được nhận diện là Đá Ngũ Sắc trực tiếp");
        }

        PlayerAccount acc = new PlayerAccount();
        acc.initCharacter("CleanStone364", 1);
        for (int i = 0; i < legacyPairs.length; i++) acc.bagItems[i] = new PlayerAccount.ItemInst(legacyPairs[i][0], 1);
        for (int i = 0; i < petStoneIds.length; i++) acc.bagItems[5 + i] = new PlayerAccount.ItemInst(petStoneIds[i], 2);
        PlayerAccount.ItemInst armor = PlayerAccount.createStandardEquipItem(1);
        for (int[] pair : legacyPairs) armor.socketStones.add(new PlayerAccount.ItemInst(pair[0], 1));
        acc.bagItems[10] = armor;
        check(ForgeSystem.sanitizeAllPlayerForgeItems(acc), "Có đá cũ #364/#367/#369 phải trả true để lưu");
        check(!ForgeSystem.sanitizeAllPlayerForgeItems(acc), "Lần 2 đã sạch phải trả false");
        for (int i = 0; i < legacyPairs.length; i++) {
            check(acc.bagItems[i] != null && acc.bagItems[i].templateId == legacyPairs[i][1],
                "sanitizeAllPlayerForgeItems bag[" + i + "] phải về #" + legacyPairs[i][1]);
            check(armor.socketStones.get(i).templateId == legacyPairs[i][1],
                "sanitizeAllPlayerForgeItems socketStones[" + i + "] phải về #" + legacyPairs[i][1]);
        }
        for (int i = 0; i < petStoneIds.length; i++) {
            check(acc.bagItems[5 + i] != null && acc.bagItems[5 + i].templateId == petStoneIds[i]
                    && acc.bagItems[5 + i].quantity == 2,
                "sanitizeAllPlayerForgeItems phải giữ nguyên Đá Đệ tử #" + petStoneIds[i]);
        }

        PlayerAccount.ItemInst dupArmor = PlayerAccount.createStandardEquipItem(1);
        dupArmor.socketStones.add(new PlayerAccount.ItemInst(364, 1));
        dupArmor.socketStones.add(new PlayerAccount.ItemInst(137, 1));
        ForgeSystem.repairLegacyForgedOptions(dupArmor);
        check(dupArmor.socketStones.size() == 1 && dupArmor.socketStones.get(0).templateId == 137,
            "Trùng màu [#364->#134 Lv4, #137 Lv7] phải giữ viên cấp cao hơn #137");

        boolean foundBroly = false;
        for (WorldConfig.WorldBossSpec bs : WorldConfig.WORLD_BOSSES) {
            if (bs.displayName != null && bs.displayName.contains("Broly")) {
                foundBroly = true;
                for (int sid : bs.specialDropItems) check(sid != 365, bs.displayName + " specialDropItems vẫn còn #365");
                for (WorldConfig.BossPhaseSpec ph : bs.phases) {
                    for (int sid : ph.dropItems) check(sid != 365, bs.displayName + " phase " + ph.displayName + " vẫn còn #365");
                }
            }
        }
        check(foundBroly, "WorldConfig.WORLD_BOSSES phải chứa Broly");

        String amcSrc = Files.readString(root.resolve("Client/patch_src/amc.java"), StandardCharsets.UTF_8);
        String fnBody = extractMethodBody(amcSrc, "isValidSocketStoneId");
        check(!fnBody.isEmpty(), "Thiếu method isValidSocketStoneId trong Client/patch_src/amc.java");
        for (int oldId : new int[]{365, 366, 368, 370, 371}) {
            check(!fnBody.contains(String.valueOf(oldId)), "amc.isValidSocketStoneId vẫn còn ID cũ #" + oldId);
        }
    }

    private static String extractMethodBody(String src, String sig) {
        int idx = src.indexOf(sig);
        if (idx < 0) return "";
        int open = src.indexOf('{', idx);
        if (open < 0) return "";
        int depth = 0;
        for (int i = open; i < src.length(); i++) {
            char c = src.charAt(i);
            if (c == '{') depth++;
            else if (c == '}' && --depth == 0) return src.substring(open, i + 1);
        }
        return "";
    }
}
