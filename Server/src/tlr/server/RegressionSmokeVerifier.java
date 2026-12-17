package tlr.server;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

/**
 * Máy Quét Lỗi Chéo Tự Động (Headless Regression Smoke Verifier) — Chiến Binh Rồng Online.
 * Chạy trực tiếp trên RAM (saveDir = null, TUYỆT ĐỐI KHÔNG đụng vào dữ liệu players/*.json thật).
 */
public final class RegressionSmokeVerifier {
    private static int passed = 0;

    private static void check(boolean cond, String msg) {
        if (!cond) {
            throw new IllegalStateException("REGRESSION_FAIL: " + msg);
        }
        passed++;
    }

    public static void main(String[] args) throws Exception {
        Path root = Paths.get("").toAbsolutePath();
        if (root.getFileName() != null && "Server".equalsIgnoreCase(root.getFileName().toString())) root = root.getParent();
        Path serverDir = root.resolve("Server"), assetsDir = root.resolve("Assets_Game");
        check(Files.isDirectory(assetsDir), "Thiếu thư mục nguồn ảnh chuẩn Assets_Game/");
        check(!Files.exists(serverDir.resolve("resources")) && !Files.exists(root.resolve("Client").resolve("resources")), "Không được phép tái tạo resources/");
        DataMain.loadAll(serverDir.resolve("data").resolve("versions"), serverDir.resolve("data").resolve("studio-overrides.json"));
        WorldConfig.buildWorld();

        int baseMaps = FeatureFlags.ENABLE_HUB_MAPS ? 88 : 75, expectedMaps = baseMaps + 7;
        check(DataMain.MAPS.size() == expectedMaps, "Số lượng bản đồ chuẩn phải là " + expectedMaps + " (hiện tại: " + DataMain.MAPS.size() + ")");
        for (int m = 1; m <= baseMaps; m++) check(DataMain.MAPS.containsKey(m), "Thiếu bản đồ #" + m);
        check(!DataMain.MAPS.containsKey(baseMaps + 1) && !DataMain.MAPS.containsKey(95), "Còn sót bản đồ ngoài phạm vi #1..#" + baseMaps);
        if (FeatureFlags.ENABLE_BLACK_STAR_EVENT) {
            for (int s = 1; s <= 7; s++) {
                DataMain.MapDef bm = DataMain.MAPS.get(110 + s);
                check(bm != null && bm.visualMapId == 110 + s && bm.pixelW >= 5120 && GameWorld.getMaxZones(110 + s) == 5, "Sai map Sao Đen #" + (110 + s));
            }
            check(!DataMain.MAPS.containsKey(110) && !DataMain.MAPS.containsKey(118), "Sót map Sao Đen ngoài #111..#117");
        }
        check(DataMain.CLASSES.size() == 5, "Phải có đủ 5 nhân vật (Goku, Vegeta, Piccolo, Gohan, Trunks)");
        check(DataMain.ITEMS.size() >= 480, "Bảng vật phẩm thiếu dữ liệu: " + DataMain.ITEMS.size());

        // Kiểm tra 5 icon chỉ số Tiềm năng (HP, KI, SĐ, Giáp, Chí mạng)
        Path hudIcons = assetsDir.resolve("07_Giao_Dien_He_Thong").resolve("02_Bang_Tiem_Nang_HUD");
        for (int ic = 735301; ic <= 735305; ic++) {
            check(Files.isRegularFile(hudIcons.resolve(ic + ".png")), "Thiếu icon bảng chỉ số " + ic + ".png");
        }

        // 2. Kiểm tra quy hoạch NPC V2
        for (int mapId : DataMain.MAPS.keySet()) {
            List<WorldConfig.NpcSpawnSpec> npcs = WorldConfig.MAP_NPCS.get(mapId);
            if (npcs == null) continue;
            for (WorldConfig.NpcSpawnSpec s : npcs) {
                if (s.npcTemplateId == 23) {
                    check(mapId == 6 || mapId == 1 || mapId == 11,
                        "Rương đồ (#23) chỉ được đặt tại 3 Map Nhà (#6, #1, #11), phát hiện ở Map #" + mapId);
                }
            }
        }
        boolean hasGuruAt4 = WorldConfig.MAP_NPCS.getOrDefault(4, List.of()).stream().anyMatch(n -> n.npcTemplateId == 8);
        check(hasGuruAt4, "Thiếu Quốc Vương Namek (#8) tại #4 Đảo Guru");

        // 3. Kiểm tra tách biệt tuyệt đối 28 Kỹ năng Nhân vật vs 19 Kỹ năng Boss
        for (int cls = 1; cls <= 5; cls++) {
            List<Integer> sks = WorldConfig.defaultSkillsForClass(cls);
            check(!sks.isEmpty(), "Danh sách kỹ năng trống cho classId=" + cls);
            for (int sid : sks) {
                check(!BossAiManager.isBossExclusiveSkill(sid), "Kỹ năng Boss rò rỉ sang Nhân vật: skillId=" + sid);
                check(!WorldConfig.isDeprecatedPlayerSkill(sid), "Kỹ năng đã xóa (#24/#27) xuất hiện lại: skillId=" + sid);
            }
        }

        // 4. Kiểm tra Hệ thống 5 Chỉ Số gốc (HP, KI, Sức đánh, Giáp, Chí mạng) & Mở giới hạn Level
        DataMain.studioUnlockAllSkillsMax = false;
        DataMain.studioUnlockAllMaps = false;
        PlayerAccount p = new PlayerAccount();
        p.username = "__smoke_test_ram_only__";
        p.initCharacter("TestChiBinh", 1); // Goku (Xayda)
        p.recalcStats(true);

        check(p.level == 1, "Level khởi tạo phải là 1");
        check(p.nroHpg == 400L, "Lv.1 HP gốc phải là 400 (hiện tại: " + p.nroHpg + ")");
        check(p.nroMpg == 400L, "Lv.1 KI gốc phải là 400 (hiện tại: " + p.nroMpg + ")");
        check(p.nroDameg == 20L, "Lv.1 SĐ gốc phải là 20 (hiện tại: " + p.nroDameg + ")");
        check(p.nroDefg == 2, "Lv.1 Giáp gốc phải là 2 (hiện tại: " + p.nroDefg + ")");
        check(p.nroCritg == 1, "Lv.1 Chí mạng gốc phải là 0.1% / 1 tenth (hiện tại: " + p.nroCritg + ")");
        check(p.getFreeStatPoints() == 10, "Lv.1 phải có 10 điểm tự do");

        // Phân bổ 2 điểm vào từng chỉ số trong cả 5 chỉ số (tổng 10 điểm)
        GameWorld.handleUpgradePotential(p, 1 * 1000 + 2); // +2 HP (+800)
        GameWorld.handleUpgradePotential(p, 2 * 1000 + 2); // +2 KI (+800)
        GameWorld.handleUpgradePotential(p, 3 * 1000 + 2); // +2 SĐ (+40)
        GameWorld.handleUpgradePotential(p, 5 * 1000 + 2); // +2 Giáp (+4)
        GameWorld.handleUpgradePotential(p, 4 * 1000 + 2); // +2 CM (+0.2%)

        check(p.nroHpg == 1200L, "Sau +2đ HP, HP gốc phải là 1200");
        check(p.nroMpg == 1200L, "Sau +2đ KI, KI gốc phải là 1200");
        check(p.nroDameg == 60L, "Sau +2đ SĐ, SĐ gốc phải là 60");
        check(p.nroDefg == 6 && p.defense >= 6L, "Sau +2đ Giáp, Giáp gốc phải là 6 (nroDefg=" + p.nroDefg + ", def=" + p.defense + ")");
        check(p.nroCritg == 3, "Sau +2đ CM, CM gốc phải là 0.3% (3 tenths)");
        check(p.getFreeStatPoints() == 0, "Đã cộng hết 10 điểm tự do nhưng vẫn còn dư: " + p.getFreeStatPoints());

        // Tăng lên Lv.50 -> kiểm tra tự động +1 điểm cả 5 chỉ số mỗi cấp & khóa trần Lv.50
        p.level = 50;
        p.recalcStats(true);
        check(p.nroHpg == (50 + 2) * 400L, "Lv.50 auto +1/cấp sai HP gốc: " + p.nroHpg);
        check(p.nroDefg == (50 + 2) * 2, "Lv.50 auto +1/cấp sai Giáp gốc: " + p.nroDefg);
        check(p.getFreeStatPoints() == 490, "Lv.50 điểm tự do còn lại phải là 490: " + p.getFreeStatPoints());
        check(p.getEffectiveLevelCap() == 50 && p.getNextLevelCap() == 60, "Mốc khóa Level đầu tiên phải là 50 -> 60");
        check(p.getNormalUnlockHours() == 5 && p.getInstantUnlockGemCost() == 100, "Thông số mở khóa Lv.50->60 phải là 5h / 100 Ngọc");

        // Kiểm tra Tẩy điểm hoàn trả đủ cả 5 chỉ số
        long refunded = p.refundAllNroPotentials();
        p.recalcStats(true);
        check(refunded == 10L && p.allocDefPts == 0 && p.getFreeStatPoints() == 500,
            "Tẩy điểm 5 chỉ số hoàn trả sai: refunded=" + refunded + ", free=" + p.getFreeStatPoints());

        // 5. Kiểm tra đóng gói Wire Packet writePlayerDataDivery (không lệch byte với aga.java)
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        PacketWriter.writePlayerDataDivery(new DataOutputStream(baos), p, true, (byte) 0);
        check(baos.size() > 120, "Gói tin writePlayerDataDivery bất thường: " + baos.size() + " bytes");
        try (DataInputStream dis = new DataInputStream(new ByteArrayInputStream(baos.toByteArray()))) {
            check(dis.readBoolean(), "isFullData phải là true");
            check(dis.readInt() == p.playerId, "Sai playerId trên gói tin");
        }

        // 6. Kiểm tra Trang bị 8 ô (4x2), Không khóa đồ, Giáp Luyện Tập NRO & Hệ thống Đập Đồ (feature/forge-system + feature/extended-equips)
        check(!FeatureFlags.STRICT_4_EQUIP_SLOTS && FeatureFlags.ACTIVE_EQUIP_SLOTS == 8, "Phải mở 8 ô (0..7) và STRICT_4_EQUIP_SLOTS = false");
        check(FeatureFlags.ENABLE_FORGE, "Nhánh feature/forge-system phải bật ENABLE_FORGE = true");
        check(FeatureFlags.ENABLE_WORLD_BOSSES && FeatureFlags.ENABLE_PETS && FeatureFlags.ENABLE_BROLY_BOSSES
            && FeatureFlags.ENABLE_DOANH_TRAI && !FeatureFlags.ENABLE_BLACK_STAR_BOSSES && FeatureFlags.ENABLE_STORY_QUESTS,
            "Phải bật ENABLE_WORLD_BOSSES + ENABLE_STORY_QUESTS + ENABLE_PETS + ENABLE_BROLY_BOSSES + ENABLE_DOANH_TRAI và giữ tắt Boss Sao Đen");

        long defBeforeArmor = p.defense;
        p.bodyItems[0] = PlayerAccount.createStandardEquipItem(1); // Áo tân thủ Goku (#1, type=1)
        p.recalcStats(true);
        check(p.defense > defBeforeArmor, "Mặc Áo (#1) phải cộng thêm Giáp (trước=" + defBeforeArmor + ", sau=" + p.defense + ")");
        check(QuestManager.checkMapGateReason(p, 28) != null && QuestManager.checkMapGateReason(p, 54) != null,
            "Nhân vật NV 1 phải bị khóa cổng sang Đảo Kame và Hành tinh Cold");

        verifyForgeAndTrainingArmor();
        verifySingleMobKillExpNoDuplicate();
        verifyNpcMenuAndElderOnlyHeal();
        verifyWorldChatManager();
        check(FeatureFlags.ENABLE_SOCIAL_FRIENDS_PM, "Bạn bè, Chat riêng và Xem thông tin phải được bật");
        check(FriendSocialManager.verifySmokeCase(), "FriendSocialManager smoke test (thêm/đồng ý/huỷ bạn & JSON) phải đạt");
        check(PrivateChatInspectManager.verifySmokeCase(), "PrivateChatInspectManager smoke test (PM gói sub=1 & xem thông tin liên khu/offline) phải đạt");
        check(FeatureFlags.ENABLE_PLAYER_POWER_RANKING, "Bảng xếp hạng sức mạnh phải được bật");
        check(PlayerPowerRankingManager.verifySmokeCase(), "Bảng xếp hạng phải xếp theo tổng Sức mạnh, bỏ acc chưa có nhân vật và ẩn username/password");
        StoryQuestSmokeTest.verifyAll(root);

        // 7. Kiểm tra cầu nối KryoNet NetBridge sẵn sàng cho VPS mới tinh
        Class<?> bridgeCls = Class.forName("NetBridge");
        check(bridgeCls.getMethod("createPacket", int.class, byte[].class) != null,
            "Thiếu NetBridge.createPacket trong Server/classes");

        // 8. Chốt chặn chống phình file (ép buộc mọi chức năng mới phải tách file riêng <= 400 dòng)
        Path srvPkgDir = serverDir.resolve("src").resolve("tlr").resolve("server");
        try (java.util.stream.Stream<Path> paths = Files.list(srvPkgDir)) {
            for (Path jf : paths.filter(f -> f.toString().endsWith(".java")).toArray(Path[]::new)) {
                String fn = jf.getFileName().toString();
                long lines = Files.readAllLines(jf, java.nio.charset.StandardCharsets.UTF_8).size();
                long maxAllowed = 550;
                if (fn.startsWith("Forge") || fn.startsWith("StoryQuest") || fn.startsWith("Boss") || fn.startsWith("ExtendedEquip") || fn.startsWith("Pet") || fn.startsWith("Clan")
                        || java.util.Set.of("TrainingArmorManager.java", "PlayerPowerRankingManager.java", "WorldChatManager.java",
                            "FriendSocialManager.java", "FriendSocialStore.java", "PrivateChatInspectManager.java",
                            "QuestManager.java", "DailyQuestManager.java", "QuestItemsRamSmokeTest.java",
                            "FpsThermalPerfSmokeTest.java", "NroCombatTargetingSmokeTest.java", "NroSkillPvpHelper.java", "NroEightSkillsSmokeTest.java",
                            "DoanhTraiDailyStore.java", "DoanhTraiDungeon.java", "DoanhTraiBossSpawner.java", "DoanhTraiScalingHelper.java", "DoanhTraiSmokeTest.java", "WorldBossSmokeTest.java", "MobBossRebalanceSmokeTest.java", "PrivateDuelBossManager.java", "MysteryCapsuleManager.java", "PrivateDuelBossSmokeTest.java", "MysteryCapsuleSmokeTest.java", "ItemTradePolicy.java", "ItemBalanceTradeLockSmokeTest.java", "PickupAntiSpamGuard.java", "PickupAntiSpamSmokeTest.java", "TerrainAntiUndergroundGuard.java", "TerrainAntiUndergroundSmokeTest.java", "StatsDropGlowSmokeTest.java", "StudioDataExportService.java", "StudioAccountApiHandler.java", "WebStudioSmokeTest.java", "PlayerTradeManager.java", "PlayerTradeExecutor.java", "PlayerTradeSmokeTest.java", "InGameRankingManager.java", "MailboxDataStore.java", "MailboxManager.java", "WelfareDataStore.java", "WelfareManager.java", "FunctionTabsSmokeTest.java", "DragonShenronManager.java", "DragonBallFusionManager.java", "BlackStarEventManager.java", "BlackStarMapNpcHelper.java", "BlackStarRewardStore.java", "ShenronBlackStarSmokeTest.java", "PlayerPvpDuelManager.java", "MartialArtsArenaManager.java", "ArenaDailyStore.java", "PartyTeamManager.java", "PartyTeamPacketWriter.java", "PvpArenaPartySmokeTest.java", "ConsignmentDataStore.java", "ConsignmentManager.java", "LuckyWheelManager.java", "Password2Manager.java", "PasswordAuthHelper.java", "ConsignmentWheelPass2SmokeTest.java", "HubWorldManager.java", "HubExpansionManager.java", "HubMapsSmokeTest.java", "MobRebalanceSmokeTest.java", "MobAiNroService.java", "MobAiNroParitySmokeTest.java", "MobZoneAiLoop.java", "MobDropPickupManager.java", "TitleWingEquipManager.java", "TitleWingEquipSmokeTest.java", "RankingTitleRewardManager.java", "RankingTitleRewardSmokeTest.java", "CharmShopManager.java", "CharmShopSmokeTest.java", "MagicTreeManager.java", "SurvivalPkGuardHelper.java", "SurvivalPkMagicTreeSmokeTest.java", "EconomyFlightHelper.java", "EconomyItemsParitySmokeTest.java", "AsyncStoreIoExecutor.java", "ServerPerfCluster1SmokeTest.java", "CostumeSoulManager.java", "CostumeSoulSmokeTest.java", "NroPkFlagHelper.java", "NroPkFlagHardeningSmokeTest.java", "SkillPointsPetCardsSmokeTest.java", "BagExpansionManager.java", "BagExpansionSmokeTest.java", "CostumeArchetypeCatalog.java", "ItemOptionDiversityHelper.java", "ConsumableBuffDiversityHelper.java", "ItemOptionsDiversitySmokeTest.java").contains(fn)) maxAllowed = 400;
                else if ("PlayerAccount.java".equals(fn)) maxAllowed = 1800;
                else if ("TlrServerMain.java".equals(fn)) maxAllowed = 1400;
                else if ("WorldConfig.java".equals(fn)) maxAllowed = 1200;
                else if ("DataMain.java".equals(fn)) maxAllowed = 1100;
                else if ("GameWorld.java".equals(fn)) maxAllowed = 700;
                else if ("PacketWriter.java".equals(fn)) maxAllowed = 600;
                check(lines <= maxAllowed,
                    "File " + fn + " dài " + lines + " dòng (vượt trần " + maxAllowed + ") — BẮT BUỘC tách chức năng mới ra file riêng theo skill tlr-new-feature!");
            }
        }

        // 9. Kiểm chứng kiến trúc 19 lớp hiển thị chuẩn hóa Client (Z0 -> Z18, mỗi file điều phối <= 300 dòng)
        verifyClientLayerPipelines(root);
        verifyMonkeyDeathAndClientPatches(root);
        passed += FpsThermalPerfSmokeTest.verifyAll(root) + NroCombatTargetingSmokeTest.verifyAll(root) + NroEightSkillsSmokeTest.verifyAll(root) + WorldBossSmokeTest.verifyAll(root) + MobBossRebalanceSmokeTest.verifyAll(root) + PrivateDuelBossSmokeTest.verifyAll(root) + MysteryCapsuleSmokeTest.verifyAll(root) + ExtendedEquipSmokeTest.verifyAll(root) + ItemBalanceTradeLockSmokeTest.runAll() + ServerAntiSpamSmokeTest.runAll(root) + ServerPerfCluster1SmokeTest.runAll(root) + TerrainAntiUndergroundSmokeTest.runAll(root) + StatsDropGlowSmokeTest.runAll(root) + PetFusionSmokeTest.verifyAll(root) + PetGearTierSmokeTest.runAll(root) + WebStudioSmokeTest.runAll() + PlayerTradeSmokeTest.verifyAll(root) + ClanSmokeTest.verifyAll(root) + DoanhTraiSmokeTest.verifyAll(root) + FunctionTabsSmokeTest.verifyAll(root) + ShenronBlackStarSmokeTest.verifyAll(root) + PvpArenaPartySmokeTest.verifyAll(root) + ConsignmentWheelPass2SmokeTest.verifyAll(root) + HubMapsSmokeTest.verifyAll(root) + MobRebalanceSmokeTest.verifyAll(root) + MobAiNroParitySmokeTest.verifyAll(root) + TitleWingEquipSmokeTest.verifyAll(root) + RankingTitleRewardSmokeTest.verifyAll(root) + CharmShopSmokeTest.verifyAll(root) + SurvivalPkMagicTreeSmokeTest.runAll() + EconomyItemsParitySmokeTest.runAll() + NroPkFlagHardeningSmokeTest.verifyAll(root) + SkillPointsPetCardsSmokeTest.verifyAll(root) + BagExpansionSmokeTest.verifyAll(root) + ItemOptionsDiversitySmokeTest.verifyAll(root); CostumeSoulSmokeTest.verifyAll(root);
        System.out.println("REGRESSION_SMOKE_ALL_PASSED=" + passed);
    }

    private static void verifyForgeAndTrainingArmor() {
        // A. Toán học Lãi kép +10% Half-Up (+1..+10) & Mốc rớt về +4 / +7 kèm phạt -10% gốc khi không Đá bảo vệ
        check(ForgeConfig.MAX_UPGRADE_LEVEL == 10, "Trần cường hóa phải là 10");
        check(ForgeConfig.calcCompoundUpgradedStat(1000, 1) == 1100, "1000 ở +1 phải là 1100");
        check(ForgeConfig.calcCompoundUpgradedStat(1000, 2) == 1210, "1000 ở +2 phải là 1210");
        check(ForgeConfig.calcCompoundUpgradedStat(1000, 3) == 1331, "1000 ở +3 phải là 1331");
        check(ForgeConfig.calcCompoundUpgradedStat(1000, 4) == 1464, "1000 ở +4 phải là 1464");
        check(ForgeConfig.calcCompoundUpgradedStat(1000, 7) == 1948, "1000 ở +7 phải là 1948");
        check(ForgeConfig.calcCompoundUpgradedStat(1000, 10) == 2593, "1000 ở +10 phải là 2593");
        check(ForgeConfig.plus10PctHalfUp(1005) == 1106, "Làm tròn Half-Up: 1005 + 10% phải là 1106");
        check(ForgeConfig.minus10PctHalfUp(1000) == 900, "1000 giảm 10% gốc phải còn 900");
        check(ForgeConfig.calcCompoundUpgradedStat(900, 4) == 1318, "900 tính lại ở +4 phải đúng bằng 1318");
        check(ForgeConfig.calcUpgradeFailCheckpointLevel(3) == 3
            && ForgeConfig.calcUpgradeFailCheckpointLevel(4) == 4
            && ForgeConfig.calcUpgradeFailCheckpointLevel(6) == 4
            && ForgeConfig.calcUpgradeFailCheckpointLevel(7) == 7
            && ForgeConfig.calcUpgradeFailCheckpointLevel(9) == 7,
            "Sai mốc cấp trở về khi đập xịt (curLv 4..6 -> 4, curLv 7..9 -> 7)");

        // Giả lập găng tay gốc SĐ = 1000 ở [+6], đập lên [+7] xịt không bảo vệ -> về [+4], gốc còn 900, SĐ = 1318
        PlayerAccount.ItemInst glove = PlayerAccount.createStandardEquipItem(3); // Găng Goku (#3, type=3)
        glove.baseOpts.clear();
        glove.baseOpts.add(new PlayerAccount.ItemOpt(13, 1000));
        glove.baseOpts.add(new PlayerAccount.ItemOpt(16, 2));
        ForgeSystem.setOptParam(glove, ForgeConfig.OPT_UPGRADE_LEVEL, 6);
        ForgeSystem.repairLegacyForgedOptions(glove);
        check(ForgeSystem.getOptParam(glove, 13) == 1771, "Găng gốc 1000 ở [+6] phải hiển thị SĐ = 1771");
        ForgeSystem.setOptParam(glove, ForgeConfig.OPT_UPGRADE_LEVEL, ForgeConfig.calcUpgradeFailCheckpointLevel(6));
        ForgeConfig.applyFailBasePenalty10Pct(glove);
        ForgeSystem.repairLegacyForgedOptions(glove);
        check(ForgeSystem.getUpgradeLevel(glove) == 4, "Đập xịt ở +6 không #239 phải rớt về mốc +4");
        check(ForgeSystem.getOptParam(glove, 13) == 1318, "Sau rớt về +4 & phạt -10% gốc (900), SĐ phải bằng 1318");

        // B. Tỷ lệ thành công giảm dần (+1..+10) & Vàng ghép đá tăng theo cấp + Tỷ lệ rơi cấp đá 70/17/10/3%
        for (int lv = 2; lv <= 10; lv++) {
            check(ForgeConfig.UPGRADE_RATE[lv] < ForgeConfig.UPGRADE_RATE[lv - 1], "Tỷ lệ đập đồ phải giảm dần ở cấp +" + lv);
        }
        check(ForgeConfig.getMergeGoldForStoneLevel(1) == 100_000 && ForgeConfig.getMergeGoldForStoneLevel(6) == 5_000_000,
            "Sai mức Vàng nội suy ghép Đá Ngũ Sắc");
        check(MobDropPickupManager.rollDroppedStoneLevel(0) == 1 && MobDropPickupManager.rollDroppedStoneLevel(74) == 1
            && MobDropPickupManager.rollDroppedStoneLevel(75) == 2 && MobDropPickupManager.rollDroppedStoneLevel(92) == 2
            && MobDropPickupManager.rollDroppedStoneLevel(93) == 3 && MobDropPickupManager.rollDroppedStoneLevel(98) == 3
            && MobDropPickupManager.rollDroppedStoneLevel(99) == 4,
            "Sai phân phối cấp Đá Ngũ Sắc 75% / 18% / 6% / 1%");

        // C. Giáp Luyện Tập NRO (#219=10%, #221=20%, #220=30%, tối đa 1000 phút, quy tắc kích hoạt Linh Hồn)
        check(!ForgeConfig.isMain4ForgeEquip(220) && ForgeConfig.isSoulForgeEquip(220),
            "Giáp luyện tập (#220) cấm đập +1..+7 / Đá Ngũ Sắc nhưng phải cho phép Ép Linh Hồn");
        PlayerAccount tp = new PlayerAccount();
        tp.username = "__smoke_training_armor__";
        tp.initCharacter("TestGiapLT", 1);
        tp.level = 50; // Base SĐ = 50 * 20 = 1000!
        tp.recalcStats(true);
        check(tp.attack == 1000L, "Lv.50 chưa đồ phải có SĐ = 1000 (hiện tại: " + tp.attack + ")");

        PlayerAccount.ItemInst armor30 = TrainingArmorManager.createNewTrainingArmor(220, 120); // Giáp 30%, sẵn 120 phút
        ForgeSystem.setOptParam(armor30, ForgeConfig.OPT_STAR_SLOTS, 5);
        for (int i = 0; i < 5; i++) {
            armor30.socketSouls.add(new PlayerAccount.ItemInst(ForgeConfig.DRAGON_BALL_3, 1)); // 5 x +3% SĐ = +15% SĐ
        }
        TrainingArmorManager.rebuildTrainingArmorOptions(armor30, 120);

        // 1) Đang MẶC trên người (bodyItems[7]): -30% SĐ giáp + 15% SĐ Linh Hồn = -15% SĐ -> 1000 * 0.85 = 850!
        tp.bodyItems[TrainingArmorManager.BODY_SLOT_TRAINING_ARMOR] = armor30;
        TrainingArmorManager.onEquipTrainingArmor(tp);
        tp.recalcStats(true);
        check(tp.attack == 850L, "Mặc Giáp LT 30% có ép +15% SĐ Linh Hồn phải còn 850 SĐ (-15%), thực tế: " + tp.attack);

        // 2) Cởi armor30 ra Hành trang khi còn 120 phút: chỉ tính +30% SĐ của giáp (KHÔNG tính +15% Linh Hồn!) -> 1000 * 1.30 = 1300!
        tp.bodyItems[TrainingArmorManager.BODY_SLOT_TRAINING_ARMOR] = null;
        tp.bagItems[0] = armor30;
        TrainingArmorManager.onUnequipTrainingArmor(tp, armor30);
        tp.recalcStats(true);
        check(tp.attack == 1300L, "Tháo Giáp LT 30% (còn phút) ra túi chỉ được tính +30% SĐ (=1300), thực tế: " + tp.attack);

        // 3) Có sẵn armor30 (120 phút) trong túi, mặc armor10 (50 phút) rồi cởi armor10 ra -> chỉ tính +10% (armor10)!
        PlayerAccount.ItemInst armor10 = TrainingArmorManager.createNewTrainingArmor(TrainingArmorManager.ITEM_TIER1_10PCT, 50);
        tp.bagItems[1] = null;
        tp.bodyItems[TrainingArmorManager.BODY_SLOT_TRAINING_ARMOR] = armor10;
        TrainingArmorManager.onEquipTrainingArmor(tp);
        tp.recalcStats(true);
        check(tp.attack == 900L, "Mặc Giáp LT 10% phải còn 900 SĐ (-10%), thực tế: " + tp.attack);

        tp.bodyItems[TrainingArmorManager.BODY_SLOT_TRAINING_ARMOR] = null;
        tp.bagItems[1] = armor10;
        TrainingArmorManager.onUnequipTrainingArmor(tp, armor10);
        tp.recalcStats(true);
        check(TrainingArmorManager.findActiveBagArmorIndex(tp) == 1,
            "Chiếc Giáp LT cuối cùng cởi ra phải là armor10 ở bag[1]");
        check(tp.attack == 1100L,
            "Sau khi mặc & cởi armor10, dù túi còn armor30 (120p) vẫn chỉ được tính +10% (=1100), thực tế: " + tp.attack);

        // 4) armor10 về 0 phút trong túi -> ngắt hoàn toàn, KHÔNG tự nhảy sang armor30 (vẫn giữ 120p ở bag[0])!
        TrainingArmorManager.setMinutes(armor10, 0);
        tp.recalcStats(true);
        check(TrainingArmorManager.findActiveBagArmorIndex(tp) == -1 && TrainingArmorManager.getMinutes(armor30) == 120,
            "Khi armor10 hết phút, armor30 vẫn còn 120p nhưng không được tự kích hoạt");
        check(tp.attack == 1000L, "Giáp LT cuối cùng hết 0 phút phải về 1000 SĐ (không nhảy sang armor30), thực tế: " + tp.attack);

        // 5) Mặc lại armor30 rồi cởi armor30 ra -> mới tính lại +30% (=1300)!
        tp.bagItems[0] = null;
        tp.bodyItems[TrainingArmorManager.BODY_SLOT_TRAINING_ARMOR] = armor30;
        TrainingArmorManager.onEquipTrainingArmor(tp);
        tp.bodyItems[TrainingArmorManager.BODY_SLOT_TRAINING_ARMOR] = null;
        tp.bagItems[0] = armor30;
        TrainingArmorManager.onUnequipTrainingArmor(tp, armor30);
        tp.recalcStats(true);
        check(tp.attack == 1300L, "Sau khi mặc lại & cởi armor30 ra phải tính lại +30% (=1300), thực tế: " + tp.attack);

        // 6) Bán Giáp LT đang active (armor30 ở bag[0]) vào Shop NPC -> xóa active, recalcStats ngay về 1000 SĐ (không kẹt buff ảo)!
        long goldBeforeSell = tp.gold;
        ShopManager.handleShopSell(tp, 0, (byte) 1);
        check(tp.bagItems[0] == null && !armor30.activeTrainingArmor && tp.gold > goldBeforeSell
            && TrainingArmorManager.findActiveBagArmorIndex(tp) == -1 && tp.attack == 1000L,
            "Bán Giáp LT đang active vào Shop phải xóa active và trả SĐ về 1000, thực tế: " + tp.attack);

        // 7) Kiểm tra chặn trần tối đa 1000 phút
        TrainingArmorManager.setMinutes(armor30, 1500);
        check(TrainingArmorManager.getMinutes(armor30) == 1000, "Giáp LT phải khóa trần tối đa 1000 phút");
    }

    private static void verifySingleMobKillExpNoDuplicate() {
        GameWorld.ZoneInstance z = new GameWorld.ZoneInstance(3, (byte) 0);
        PlayerAccount k = new PlayerAccount();
        k.username = "__smoke_mob_exp__";
        k.initCharacter("TesterExp", 1);
        k.playerId = 9997;
        k.mapId = 3;
        k.zoneId = 0;
        k.level = 20;
        k.exp = 0L;
        k.recalcStats(true);
        k.attack = 50_000L;

        for (byte vid : new byte[]{1, 2}) {
            k.level = 20;
            k.exp = 0L;
            GameWorld.LiveMob m = new GameWorld.LiveMob();
            m.mobId = 9000 + vid;
            m.templateId = 1;
            m.variantId = vid;
            m.level = 20;
            m.baseMaxHp = 100L;
            m.maxHp = 100L;
            m.hp = 100L;
            long dealt = CombatDamageEngine.applyMobDamage(z, k, m, 100, false, 0);
            long expected = Math.max(1L, Math.round(PlayerExpLevelManager.computeNroHitTiemNangPublic(k, m, dealt) * DataMain.studioExpMultiplier));
            check(m.hp == 0L, "Quái variantId=" + vid + " phải chết sau đòn kết liễu");
            check(k.exp == expected,
                "Kết liễu quái variantId=" + vid + " chỉ được cộng đúng 1 lần EXP (expected=" + expected + ", actual=" + k.exp + ")");
        }
    }

    private static void verifyNpcMenuAndElderOnlyHeal() {
        PlayerAccount np = new PlayerAccount();
        np.initCharacter("TesterNpc", 1);
        np.playerId = 9996;
        np.mapId = 8;
        np.recalcStats(true);

        for (int elderId : new int[]{1, 2, 3}) {
            np.hp = 1L;
            np.mp = 1L;
            np.stamina = 1;
            NpcDialogueManager.handleNpcTalk(np, elderId);
            check(np.lastNpcMenuOpts != null && java.util.Arrays.asList(np.lastNpcMenuOpts).contains("Hồi phục"),
                "Trưởng lão #" + elderId + " phải có nút 'Hồi phục'");
            int healIdx = java.util.Arrays.asList(np.lastNpcMenuOpts).indexOf("Hồi phục");
            NpcDialogueManager.handleNpcMenuSelect(np, healIdx);
            check(np.hp == np.maxHp && np.mp == np.maxMp && np.stamina == np.maxStamina,
                "Trưởng lão #" + elderId + " phải hồi đầy HP/KI/Thể lực khi bấm 'Hồi phục'");
        }

        for (int otherNpc : new int[]{10, 8, 25, 16, 35, 9, 31, 19, 17}) {
            np.mapId = (otherNpc == 35) ? 19 : (otherNpc == 9 || otherNpc == 31) ? 13 : 28;
            np.hp = 5L;
            np.mp = 5L;
            NpcDialogueManager.handleNpcTalk(np, otherNpc);
            check(np.lastNpcMenuOpts != null, "NPC #" + otherNpc + " phải có menu tùy chọn");
            for (String opt : np.lastNpcMenuOpts) {
                check(!opt.toLowerCase(java.util.Locale.ROOT).contains("hồi phục"),
                    "Cấm NPC #" + otherNpc + " có nút Hồi phục: " + opt);
            }
            np.lastNpcId = otherNpc;
            np.lastNpcMenuOpts = new String[]{"Hồi phục"};
            NpcDialogueManager.handleNpcMenuSelect(np, 0);
            check(np.hp == 5L && np.mp == 5L,
                "NPC #" + otherNpc + " không được phép hồi phục HP/KI!");
        }

        NpcDialogueManager.handleNpcTalk(np, 10);
        java.util.List<String> expBaba = new java.util.ArrayList<>(FeatureFlags.ENABLE_CHARM_SHOP && !CharmShopManager.hasClaimedDailyFreeCharm(np) ? List.of("Thưởng Bùa 1h miễn phí") : List.of());
        java.util.Collections.addAll(expBaba, "Cường hóa", "Khảm tháo đá", "Ghép đá", "Ghép cực quang");
        if (FeatureFlags.ENABLE_SHENRON) expBaba.add("Ghép Ngọc Rồng"); if (FeatureFlags.ENABLE_CHARM_SHOP) expBaba.add("Cửa hàng bùa");
        java.util.Collections.addAll(expBaba, "Cửa hàng", "Đóng"); check(java.util.Arrays.equals(np.lastNpcMenuOpts, expBaba.toArray(new String[0])), "Sai nhãn nút Bà Hạt Mít (#10)");
        NpcDialogueManager.handleNpcTalk(np, 8);
        java.util.List<String> expGuru = new java.util.ArrayList<>(java.util.List.of("Mở giới hạn", "Linh hồn hóa", "Linh hồn rồng"));
        if (FeatureFlags.ENABLE_PETS) expGuru.add("Nâng bậc đồ Đệ tử"); if (FeatureFlags.ENABLE_COSTUME_SOUL) expGuru.add("Linh hồn cải trang");
        expGuru.add("Đóng"); check(java.util.Arrays.equals(np.lastNpcMenuOpts, expGuru.toArray(new String[0])), "Sai nhãn nút Quốc Vương Namek (#8)");
        NpcDialogueManager.handleNpcTalk(np, 25);
        java.util.List<String> expSatan = new java.util.ArrayList<>(java.util.List.of("Cửa hàng")); if (FeatureFlags.ENABLE_BAG_EXPANSION) expSatan.add(BagExpansionManager.MENU_OPEN_OPT);
        if (!FeatureFlags.ENABLE_HUB_MAPS) {
            if (FeatureFlags.ENABLE_CONSIGNMENT) java.util.Collections.addAll(expSatan, "Ký gửi đồ", "Ký gửi cải trang");
            if (FeatureFlags.ENABLE_LUCKY_WHEEL) expSatan.add("Vòng quay may mắn");
        }
        expSatan.add("Đóng"); check(java.util.Arrays.equals(np.lastNpcMenuOpts, expSatan.toArray(new String[0])), "Sai nhãn nút Mr. Satan (#25)");

        QuestManager.QuestView qv = QuestManager.buildMainQuestView(np);
        check(qv.qId == 1 && "Một Khởi Đầu Mới".equals(qv.title) && qv.steps != null && qv.steps.length == 5,
            "Khung Nhiệm vụ khi bật cốt truyện phải trả về NV 1 Một Khởi Đầu Mới");

        np.mainQuestId = 33;
        int[][] coldReturnExpect = FeatureFlags.ENABLE_HUB_MAPS
            ? new int[][]{{0, 76}, {1, 77}, {2, 78}} : new int[][]{{0, 8}, {1, 3}, {2, 13}};
        String[] coldLabels = new String[]{"Về Trái Đất", "Về Namếc", "Về Xayda"};
        int coldTestMap = FeatureFlags.ENABLE_HUB_MAPS ? HubExpansionManager.MAP_COLD_HUB : 54;
        for (int ci = 0; ci < coldReturnExpect.length; ci++) {
            np.mapId = coldTestMap; np.lastMapChangeMs = 0L;
            NpcDialogueManager.handleNpcTalk(np, 13);
            check(java.util.Arrays.equals(np.lastNpcMenuOpts, new String[]{"Về Trái Đất", "Về Namếc", "Về Xayda", "Đóng"}),
                "Sai nhãn nút NPC #13 tại Hành tinh Cold (#" + coldTestMap + ")");
            NpcDialogueManager.handleNpcMenuSelect(np, coldReturnExpect[ci][0]);
            check(np.mapId == coldReturnExpect[ci][1],
                "Chọn '" + coldLabels[ci] + "' ở NPC #13 (#" + coldTestMap + ") phải bay về mapId=" + coldReturnExpect[ci][1] + " (thực tế: " + np.mapId + ")");
        }
        np.mainQuestId = 1;

        java.util.List<int[]> shipRows = new java.util.ArrayList<>();
        java.util.List<String> shipLabels = new java.util.ArrayList<>();
        SpaceportCapsuleManager.buildStarterSpaceportMenu(np, shipRows, shipLabels);
        check(shipLabels.stream().noneMatch(s -> s.contains("Hành tinh Hành tinh"))
            && shipLabels.stream().anyMatch(s -> s.contains("Hành tinh Cold")),
            "Menu Tàu vũ trụ không được lặp 'Hành tinh Hành tinh': " + shipLabels);
    }

    private static void verifyWorldChatManager() throws Exception {
        check(FeatureFlags.ENABLE_WORLD_CHAT_CARD, "FeatureFlags.ENABLE_WORLD_CHAT_CARD phải được bật");
        check(WorldChatManager.WORLD_CHAT_GEM_COST == 5, "Phí Chat Thế Giới phải là 5 Ngọc");

        PlayerAccount wc = new PlayerAccount();
        wc.username = "__smoke_world_chat__";
        wc.initCharacter("ChienBinhChat", 1);
        wc.playerId = 8888;

        // 1) Dưới 5 Ngọc -> bị chặn, không trừ Ngọc, không phát tin
        wc.gem = 4L;
        WorldChatManager.ChatResult failRes = WorldChatManager.tryHandleWorldChat(wc, "Alo cả server!", List.of());
        check(failRes.handled && !failRes.broadcastSent && wc.gem == 4L
            && WorldChatManager.INSUFFICIENT_GEM_MSG.equals(failRes.notice),
            "Khi < 5 Ngọc phải chặn Chat Thế Giới và giữ nguyên 4 Ngọc");

        // 2) Lệnh /... -> bỏ qua (không trừ Ngọc)
        wc.gem = 10L;
        WorldChatManager.ChatResult cmdRes = WorldChatManager.tryHandleWorldChat(wc, "/hs", List.of());
        check(!cmdRes.handled && !cmdRes.broadcastSent && wc.gem == 10L,
            "Lệnh chat bắt đầu bằng '/' không được trừ 5 Ngọc ở WorldChatManager");

        // 3) Đủ >= 5 Ngọc -> trừ đúng 5 Ngọc & phát gói tin kèm charDataId > 0
        WorldChatManager.ChatResult okRes = WorldChatManager.tryHandleWorldChat(wc, "Chào anh em Chiến Binh Rồng!", List.of());
        check(okRes.handled && okRes.broadcastSent && wc.gem == 5L,
            "Đủ Ngọc gửi Chat Thế Giới phải trừ đúng 5 Ngọc (còn 5 Ngọc), thực tế: " + wc.gem);

        // 4) Kiểm tra tách biệt tuyệt đối packet Player World Chat (playerId > 0) vs System Notice (playerId == 0)
        byte[] playerBytes = WorldChatManager.buildWorldChatPacketBytes(wc.playerId, wc.name, "Hello", wc.getCharDataId());
        try (DataInputStream dis = new DataInputStream(new ByteArrayInputStream(playerBytes))) {
            check(dis.readByte() == 2, "Sub packet Chat Thế Giới phải là 2");
            check(dis.readInt() == 8888, "Player World Chat phải có senderId > 0");
            check("ChienBinhChat".equals(dis.readUTF()), "Sai tên người gửi Chat Thế Giới");
            check("Hello".equals(dis.readUTF()), "Sai nội dung Chat Thế Giới");
            check(dis.readInt() == wc.getCharDataId() && wc.getCharDataId() > 0, "Phải đính kèm charDataId > 0 để vẽ nhân vật");
        }
        byte[] sysBytes = WorldChatManager.buildSystemNoticePacketBytes("BOSS Broly vừa xuất hiện!");
        try (DataInputStream dis = new DataInputStream(new ByteArrayInputStream(sysBytes))) {
            check(dis.readByte() == 2, "Sub packet System Notice phải là 2");
            check(dis.readInt() == 0, "System Notice (broadcastWorldNotice) phải giữ senderId == 0 để tách biệt khỏi Thẻ Trắng");
            check("THÔNG BÁO".equals(dis.readUTF()), "Sai nhãn System Notice");
            check("BOSS Broly vừa xuất hiện!".equals(dis.readUTF()), "Sai nội dung System Notice");
        }
    }

    private static void verifyClientLayerPipelines(Path rootDir) throws Exception {
        Path patchSrc = rootDir.resolve("Client").resolve("patch_src");
        Path worldPipeFile = patchSrc.resolve("WorldLayerPipeline.java");
        Path stagePipeFile = patchSrc.resolve("UiStageLayerPipeline.java");
        check(Files.isRegularFile(worldPipeFile) && Files.isRegularFile(stagePipeFile), "Thiếu WorldLayerPipeline.java hoặc UiStageLayerPipeline.java trong Client/patch_src");
        String worldPipe = Files.readString(worldPipeFile, java.nio.charset.StandardCharsets.UTF_8);
        String stagePipe = Files.readString(stagePipeFile, java.nio.charset.StandardCharsets.UTF_8);
        long worldLines = Files.readAllLines(worldPipeFile, java.nio.charset.StandardCharsets.UTF_8).size();
        long stageLines = Files.readAllLines(stagePipeFile, java.nio.charset.StandardCharsets.UTF_8).size();
        check(worldLines <= 300 && stageLines <= 300, "File điều phối lớp hiển thị vượt trần 300 dòng (World=" + worldLines + ", Stage=" + stageLines + ")");

        check(worldPipe.contains("Z0_PARALLAX_FAR = 0") && worldPipe.contains("Z10_WORLD_OVERLAYS = 10")
            && worldPipe.contains("LAYER_NAMES") && worldPipe.contains("IN_Z4_PASS") && worldPipe.contains("IN_Z6_PASS")
            && worldPipe.contains("renderWorldPass("),
            "WorldLayerPipeline thiếu hằng số Z0..Z10, LAYER_NAMES hoặc renderWorldPass");
        check(stagePipe.contains("Z11_BASE_COMBAT_HUD = 11") && stagePipe.contains("Z18_SYSTEM_TOP_OVERLAY = 18")
            && stagePipe.contains("enforceAnfZOrder(") && stagePipe.contains("enforceStageZOrder(")
            && stagePipe.contains("MarqueeStageActor") && stagePipe.contains("aop.SubModalBackdrop")
            && stagePipe.contains("atr") && stagePipe.contains("atz") && stagePipe.contains("aua"),
            "UiStageLayerPipeline thiếu hằng số Z11..Z18 hoặc thứ tự khóa lớp Stage/HUD");

        String ajySrc = Files.readString(patchSrc.resolve("ajy.java"), java.nio.charset.StandardCharsets.UTF_8);
        String anfSrc = Files.readString(patchSrc.resolve("anf.java"), java.nio.charset.StandardCharsets.UTF_8);
        String abrSrc = Files.readString(patchSrc.resolve("abr.java"), java.nio.charset.StandardCharsets.UTF_8);
        String absSrc = Files.readString(patchSrc.resolve("abs.java"), java.nio.charset.StandardCharsets.UTF_8);
        String v2Src = Files.readString(patchSrc.resolve("V2SkillEngine.java"), java.nio.charset.StandardCharsets.UTF_8);
        String zmSrc = Files.readString(patchSrc.resolve("zm.java"), java.nio.charset.StandardCharsets.UTF_8);
        String yaSrc = Files.readString(patchSrc.resolve("ya.java"), java.nio.charset.StandardCharsets.UTF_8);
        String aciSrc = Files.readString(patchSrc.resolve("aci.java"), java.nio.charset.StandardCharsets.UTF_8);
        String aopSrc = Files.readString(patchSrc.resolve("aop.java"), java.nio.charset.StandardCharsets.UTF_8);
        String patchPy = Files.readString(rootDir.resolve("scripts").resolve("patch_ady_v2.py"), java.nio.charset.StandardCharsets.UTF_8);

        check(ajySrc.contains("UiStageLayerPipeline.enforceStageZOrder(this, this.k);"), "ajy.render() phải gọi enforceStageZOrder");
        check(anfSrc.contains("UiStageLayerPipeline.enforceAnfZOrder(this);"), "anf.m() phải gọi enforceAnfZOrder");
        check(abrSrc.contains("WorldLayerPipeline.IN_Z4_PASS") && abrSrc.contains("V2BehindAuraEffect"), "abr phải gác IN_Z4_PASS và vẽ V2BehindAuraEffect sau lưng nhân vật");
        check(!absSrc.contains("REGEN_AURA_129_140") && absSrc.contains("REGEN_SWIRL"), "abs chỉ giữ hiệu ứng xoáy Z6 của TTNL (hào quang nền Z4 phải ở abr)");
        check(v2Src.contains("public void renderBehind(acw g)") && v2Src.contains("WorldLayerPipeline.IN_Z6_PASS"), "V2SkillEngine phải tách V2BehindAuraEffect sang Z4 và tách Socola/CC theo IN_Z6_PASS");
        check(zmSrc.contains("public void renderGroundDust(acw g)"), "zm phải tách DUST_FRAMES sang renderGroundDust Z2");
        check(!yaSrc.contains("renderCharacterTopLayerFromWorldPass"), "ya.java phải bỏ flush sớm renderCharacterTopLayerFromWorldPass");
        check(aciSrc.contains("isMarqueeHostedOnStage()") && aciSrc.contains("public void renderOnStage(acw g)"), "aci phải render dải thông báo qua Stage Z12 (renderOnStage)");
        check(aopSrc.contains("public static final class SubModalBackdrop extends Table"), "aop phải bọc pot/skill modal backdrop bằng SubModalBackdrop Z15");
        check(patchPy.contains("def patch_ajx():") && patchPy.contains("WorldLayerPipeline") && patchPy.contains("renderWorldPass"), "patch_ady_v2.py phải nối ajx.e(float) -> WorldLayerPipeline.renderWorldPass");

        Path gameJar = rootDir.resolve("Client").resolve("game.jar");
        if (Files.isRegularFile(gameJar)) {
            try (java.util.zip.ZipFile zf = new java.util.zip.ZipFile(gameJar.toFile())) {
                check(zf.getEntry("WorldLayerPipeline.class") != null && zf.getEntry("UiStageLayerPipeline.class") != null,
                    "Client/game.jar thiếu WorldLayerPipeline.class hoặc UiStageLayerPipeline.class");
                java.util.zip.ZipEntry ajxEntry = zf.getEntry("ajx.class");
                check(ajxEntry != null, "Client/game.jar thiếu ajx.class");
                byte[] ajxBytes = zf.getInputStream(ajxEntry).readAllBytes();
                String ajxCp = new String(ajxBytes, java.nio.charset.StandardCharsets.ISO_8859_1);
                check(ajxCp.contains("WorldLayerPipeline") && ajxCp.contains("renderWorldPass"),
                    "ajx.class trong Client/game.jar chưa hook WorldLayerPipeline.renderWorldPass");
            }
        }
    }

    private static void verifyMonkeyDeathAndClientPatches(Path rootDir) throws Exception {
        PlayerAccount mp = new PlayerAccount(); mp.initCharacter("TestKhiDot", 1); mp.level = 30; mp.recalcStats(true);
        int baseCid = mp.getCharDataId(); long baseHp = mp.maxHp, baseCrit = mp.crit;
        mp.isMonkey = true; mp.monkeyUntilMs = System.currentTimeMillis() + 60_000L; mp.recalcStats(true);
        check(mp.getCharDataId() == 1 && mp.maxHp > baseHp && mp.crit == 1000L, "Biến khỉ phải tăng HP/chí mạng & cid=1");
        mp.hp = 0L;
        check(XaydaSkillExecutor.clearMonkeyOnDeathIfActive(mp) && !mp.isMonkey && mp.monkeyUntilMs == 0L
            && mp.getCharDataId() == baseCid && mp.maxHp == baseHp && mp.crit == baseCrit && mp.hp == 0L
            && !XaydaSkillExecutor.clearMonkeyOnDeathIfActive(mp), "Chết trong Biến khỉ phải hủy Khỉ & trả chỉ số gốc, giữ hp=0");
        Path srv = rootDir.resolve("Server").resolve("src").resolve("tlr").resolve("server"), cli = rootDir.resolve("Client").resolve("patch_src");
        for (String f : new String[]{"MobZoneAiLoop.java", "CombatDamageEngine.java", "BossSkillExecutor.java", "XaydaSkillExecutor.java"}) check(Files.readString(srv.resolve(f)).contains("clearMonkeyOnDeathIfActive"), f + " thiếu hook clearMonkeyOnDeathIfActive");
        List<String> aalLines = Files.readAllLines(cli.resolve("aal.java"), java.nio.charset.StandardCharsets.UTF_8);
        String aalSrc = String.join("\n", aalLines), abmSrc = Files.readString(cli.resolve("abm.java")), yjSrc = Files.readString(cli.resolve("yj.java"));
        check(aalLines.size() <= 160 && aalSrc.contains("0.022f") && aalSrc.contains("getVisualTopY") && aalSrc.contains("getTextureData") && aalSrc.contains("disposePixmap") && abmSrc.contains("isDeadOrTomb") && abmSrc.contains("xp.h") && abmSrc.contains("this.d.y - this.y") && yjSrc.contains("aal.getVisualTopY"), "Thiếu fix aal/abm/yj");
    }
}
