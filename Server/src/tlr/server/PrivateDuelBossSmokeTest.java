package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

/**
 * Smoke test Boss Khiêu chiến 1v1 Chương 1 (Tàu Pảy Pảy, Raditz, Yajirobe):
 *  - Triệu hồi qua NPC, khóa 1 người/khu, 2 khu gọi độc lập không đè nhau
 *  - Khóa chủ gọi 2 chiều (player khác & pet player khác không đánh được; boss chỉ target chủ gọi)
 *  - Auto-despawn khi chết, đổi khu, disconnect, timeout 5 phút & hoàn thành bước NV 9 / NV 10.
 */
public final class PrivateDuelBossSmokeTest {
    private static int checks = 0;

    private PrivateDuelBossSmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("PRIVATE_DUEL_SMOKE_FAIL: " + msg);
        checks++;
    }

    private static Connection mockConn() {
        return new Connection() {
            @Override public boolean isConnected() { return true; }
            @Override public int sendTCP(Object obj) { return 1; }
        };
    }

    private static PlayerAccount mkFighter(int pid, String name, int cls, int mapId, byte zoneId) {
        PlayerAccount p = new PlayerAccount();
        p.username = "__duel_smoke_" + pid + "__";
        p.initCharacter(name, cls);
        p.playerId = pid;
        p.mapId = mapId;
        p.zoneId = zoneId;
        p.level = 25;
        p.conn = mockConn();
        for (int sid : WorldConfig.defaultSkillsForClass(cls)) {
            DataMain.SkillTemplateDef st = DataMain.SKILLS.get(sid);
            if (st != null) p.skills.put(sid, st.maxLevel());
        }
        p.recalcStats(true);
        DataMain.MapDef md = DataMain.MAPS.get(mapId);
        p.x = 1260f;
        p.y = (md != null ? md.findGroundY(1260f) : 396f) + 68f;
        return p;
    }

    private static void talkAndSelect(PlayerAccount p, int npcId, String option) {
        NpcDialogueManager.handleNpcTalk(p, npcId);
        int idx = p.lastNpcMenuOpts == null ? -1 : Arrays.asList(p.lastNpcMenuOpts).indexOf(option);
        check(idx >= 0, "NPC #" + npcId + " thiếu tùy chọn '" + option + "'");
        NpcDialogueManager.handleNpcMenuSelect(p, idx);
    }

    private static BossAiManager.BossRuntime findDuelRuntime(int ownerPlayerId, int mapId, byte zoneId) {
        for (BossAiManager.BossRuntime rt : BossSpawnSyncService.RUNTIMES_BY_PLAYER_ID.values()) {
            if (rt.isPrivateDuel() && rt.duelOwnerPlayerId == ownerPlayerId
                    && rt.actor.mapId == mapId && rt.actor.zoneId == zoneId) {
                return rt;
            }
        }
        return null;
    }

    public static int verifyAll(Path root) throws Exception {
        checks = 0;
        check(FeatureFlags.ENABLE_PRIVATE_DUEL_BOSS, "ENABLE_PRIVATE_DUEL_BOSS phải bật true");
        Path self = root.resolve("Server/src/tlr/server/PrivateDuelBossSmokeTest.java");
        check(Files.readAllLines(self).size() <= 350, "PrivateDuelBossSmokeTest.java vượt 350 dòng");

        verifyNpcSummonZoneLockAndMultiZone();
        verifyTwoWayOwnerLockAndPetIsolation();
        verifyAutoDespawnAndQuest9And10();
        verifyAntiFarmLootGuard();
        return checks;
    }

    private static void verifyNpcSummonZoneLockAndMultiZone() {
        PlayerAccount o0 = mkFighter(9501, "DuelOwner0", 4, 16, (byte) 0);
        PlayerAccount b0 = mkFighter(9502, "Bystander0", 1, 16, (byte) 0);
        PlayerAccount o1 = mkFighter(9503, "DuelOwner1", 3, 16, (byte) 1);
        GameWorld.ZoneInstance z0 = GameWorld.getZone(16, (byte) 0);
        GameWorld.ZoneInstance z1 = GameWorld.getZone(16, (byte) 1);
        z0.players.addAll(Arrays.asList(o0, b0));
        z1.players.add(o1);
        try {
            o0.mainQuestId = 9; o0.mainQuestStep = 3;
            NpcDialogueManager.handleNpcTalk(o0, 14);
            List<String> opts = Arrays.asList(o0.lastNpcMenuOpts);
            check(opts.contains("Khiêu chiến Tàu Pảy Pảy") && !opts.contains("Báo cáo nhiệm vụ"),
                "NV9 B3 tại Bora #14 chỉ hiện Khiêu chiến Tàu Pảy Pảy, chưa hiện Báo cáo nhiệm vụ");
            talkAndSelect(o0, 14, "Khiêu chiến Tàu Pảy Pảy");
            BossAiManager.BossRuntime rt0 = findDuelRuntime(o0.playerId, 16, (byte) 0);
            check(rt0 != null && "Tàu Pảy Pảy".equals(rt0.actor.name) && rt0.actor.bossCharDataId == 269
                && !rt0.mob.isWorldBoss && rt0.mob.noRespawn, "Phải triệu hồi Tàu Pảy Pảy 1v1 tại #16 khu 0");

            check(PrivateDuelBossManager.trySpawnPrivateDuel(o0, PrivateDuelBossManager.BOSS_TAU_PAY_PAY) == null,
                "Chủ gọi không thể gọi chồng thêm Boss cùng khu");
            check(PrivateDuelBossManager.trySpawnPrivateDuel(b0, PrivateDuelBossManager.BOSS_TAU_PAY_PAY) == null,
                "Người khác trong cùng khu 0 phải bị khóa gọi Boss 1v1");

            talkAndSelect(o1, 14, "Khiêu chiến Tàu Pảy Pảy");
            BossAiManager.BossRuntime rt1 = findDuelRuntime(o1.playerId, 16, (byte) 1);
            check(rt1 != null && rt1.actor.playerId != rt0.actor.playerId && rt1.actor.zoneId == 1,
                "2 khu gọi 1v1 phải độc lập, không đè nhau");

            // Sai map hoặc HP=0 phải từ chối gọi
            o0.mapId = 8;
            check(PrivateDuelBossManager.trySpawnPrivateDuel(o0, PrivateDuelBossManager.BOSS_TAU_PAY_PAY) == null,
                "Sai bản đồ phải từ chối gọi Tàu Pảy Pảy");
            o0.mapId = 16; o0.hp = 0L;
            check(PrivateDuelBossManager.trySpawnPrivateDuel(o0, PrivateDuelBossManager.BOSS_RADITZ) == null,
                "Khi HP=0 phải từ chối khiêu chiến");
            o0.hp = o0.maxHp;

            // Timeout 5 phút trên khu 1 (đẩy hạn khu 0 xa hơn 60s để chứng minh 2 khu hết giờ độc lập)
            long expireAt = rt1.duelExpireAtMs;
            rt0.duelExpireAtMs = expireAt + 60_000L;
            BossAiManager.tickAllBosses(expireAt + 50L);
            check(BossAiManager.getBossByPlayerId(rt1.actor.playerId) == null,
                "Hết thời gian 5 phút phải tự hủy Boss 1v1 khu 1");
            check(BossAiManager.getBossByPlayerId(rt0.actor.playerId) != null,
                "Hủy Boss khu 1 không được ảnh hưởng Boss khu 0");
        } finally {
            PrivateDuelBossManager.despawnByOwner(o0.playerId);
            PrivateDuelBossManager.despawnByOwner(o1.playerId);
            z0.players.removeAll(Arrays.asList(o0, b0));
            z1.players.remove(o1);
        }
    }

    private static void verifyTwoWayOwnerLockAndPetIsolation() {
        PlayerAccount owner = mkFighter(9504, "LockOwner", 4, 17, (byte) 0);
        PlayerAccount intruder = mkFighter(9505, "Intruder", 1, 17, (byte) 0);
        GameWorld.ZoneInstance z17 = GameWorld.getZone(17, (byte) 0);
        z17.players.addAll(Arrays.asList(owner, intruder));
        try {
            talkAndSelect(owner, 16, "Tập luyện Yajirobe");
            BossAiManager.BossRuntime yaji = findDuelRuntime(owner.playerId, 17, (byte) 0);
            check(yaji != null && "Yajirobe".equals(yaji.actor.name) && yaji.actor.bossCharDataId == 143,
                "NPC #16 tại #17 phải triệu hồi Yajirobe 1v1");

            synchronized (BossAiManager.BOSS_LOCK) {
                yaji.state = BossRuntime.STATE_ACTIVE;
                yaji.actor.pkType = 3;
                yaji.actor.blindUntilMs = System.currentTimeMillis() + 10_000L;
            }
            long now = System.currentTimeMillis();
            long hpInit = yaji.actor.hp;
            check(!PrivateDuelBossManager.canPlayerDamageBoss(yaji, intruder, false),
                "canPlayerDamageBoss phải từ chối người chơi khác");
            check(BossAiManager.applyPlayerHitToBoss(z17, intruder, yaji, 20_000L, true, 0, now) == 0L
                && yaji.actor.hp == hpInit, "Người chơi khác đánh Boss 1v1 phải trả 0 dame");
            check(CombatDamageEngine.resolveTargetBoss(z17, intruder, 1, yaji.actor.playerId) == null,
                "resolveTargetBoss phải chặn target Boss 1v1 của người khác");

            // Pet của người chơi khác không được target & không gây dame lên Boss 1v1
            PetManager.grantOrReplaceDisciple(intruder, false, false);
            intruder.pet.status = 1; intruder.pet.level = 40; intruder.pet.nroDameg = 1000L;
            PlayerAccount.recalcInlinePetStats(intruder.pet);
            intruder.pet.hp = intruder.pet.maxHp; intruder.pet.x = yaji.actor.x - 20f; intruder.pet.y = yaji.actor.y;
            PetMovementHelper.TargetInfo pt = PetMovementHelper.acquireTarget(z17, intruder, intruder.pet, DataMain.MAPS.get(17), 800f, now);
            check(pt == null || pt.boss != yaji, "Đệ tử người khác không được chọn Boss 1v1 làm mục tiêu");
            check(BossAiManager.applyPlayerHitToBoss(z17, intruder, -intruder.playerId, yaji, 15_000L, true, 0, now, 1, false) == 0L,
                "Đệ tử người khác đánh Boss 1v1 phải trả 0 dame");

            // Boss 1v1 chỉ target chủ gọi dù người ngoài đứng sát hơn
            intruder.x = yaji.actor.x + 15f;
            owner.x = yaji.actor.x + 250f;
            PlayerAccount pickedTarget = BossMovementAi.getPlayerAttackLocked(z17, yaji, now);
            List<PlayerAccount> validTargets = BossMovementAi.collectCombatantsForBoss(z17, yaji);
            check(pickedTarget == owner && validTargets.size() == 1 && validTargets.get(0) == owner,
                "Boss 1v1 chỉ được target duy nhất chủ gọi");

            // Chủ gọi đánh được Boss
            long ownerHit = BossAiManager.applyPlayerHitToBoss(z17, owner, yaji, 5_000L, true, 0, now);
            check(ownerHit == 5_000L && yaji.actor.hp == hpInit - 5_000L, "Chủ gọi phải đánh được Boss 1v1");
        } finally {
            PrivateDuelBossManager.despawnByOwner(owner.playerId);
            z17.players.removeAll(Arrays.asList(owner, intruder));
        }
    }

    private static void verifyAutoDespawnAndQuest9And10() {
        PlayerAccount p = mkFighter(9506, "QuestDuelHero", 4, 17, (byte) 0);
        GameWorld.ZoneInstance z17 = GameWorld.getZone(17, (byte) 0);
        z17.players.add(p);
        try {
            // 1. Auto-despawn khi chủ gọi chết
            BossAiManager.BossRuntime y1 = PrivateDuelBossManager.trySpawnPrivateDuel(p, PrivateDuelBossManager.BOSS_YAJIROBE);
            check(y1 != null, "Spawn Yajirobe test death");
            BossSkillExecutor.applyCommittedDamageToPlayer(z17, y1, p, p.maxHp + 1_000L, 0, false);
            check(p.hp == 0L && BossAiManager.getBossByPlayerId(y1.actor.playerId) == null,
                "Khi chủ gọi chết phải tự hủy Boss 1v1 ngay");
            p.hp = p.maxHp;

            // 2. Auto-despawn khi đổi khu / rời bản đồ
            BossAiManager.BossRuntime y2 = PrivateDuelBossManager.trySpawnPrivateDuel(p, PrivateDuelBossManager.BOSS_YAJIROBE);
            check(y2 != null, "Spawn Yajirobe test zone-leave");
            GameWorld.removeFromCurrentZone(p, (byte) 0);
            check(BossAiManager.getBossByPlayerId(y2.actor.playerId) == null,
                "Khi chủ gọi đổi khu/rời map phải tự hủy Boss 1v1 ngay");

            // 3. Auto-despawn khi disconnect (conn == null)
            z17.players.add(p);
            BossAiManager.BossRuntime y3 = PrivateDuelBossManager.trySpawnPrivateDuel(p, PrivateDuelBossManager.BOSS_YAJIROBE);
            check(y3 != null, "Spawn Yajirobe test disconnect");
            p.conn = null;
            BossAiManager.tickAllBosses(System.currentTimeMillis());
            check(BossAiManager.getBossByPlayerId(y3.actor.playerId) == null,
                "Khi chủ gọi mất kết nối phải tự hủy Boss 1v1");
            p.conn = new Connection() { @Override public boolean isConnected() { return false; } };
            BossAiManager.BossRuntime y4 = PrivateDuelBossManager.trySpawnPrivateDuel(p, PrivateDuelBossManager.BOSS_YAJIROBE);
            check(y4 != null, "Spawn Yajirobe test isConnected=false");
            BossAiManager.tickAllBosses(System.currentTimeMillis());
            check(BossAiManager.getBossByPlayerId(y4.actor.playerId) == null,
                "Khi conn.isConnected()==false phải tự hủy Boss 1v1");
            p.conn = mockConn();
            z17.players.remove(p);

            // 4. Hoàn thành trọn vẹn NV 9 (Bora -> Karin -> Tàu Pảy Pảy -> Bora) & NV 10 (Thượng đế -> Raditz -> Thượng đế)
            p.mainQuestId = 9; p.mainQuestStep = 1; p.mainQuestProgress = 0; p.mapId = 16; p.zoneId = 0;
            GameWorld.ZoneInstance z16 = GameWorld.getZone(16, (byte) 0);
            z16.players.add(p);
            try {
                talkAndSelect(p, 14, "Báo cáo nhiệm vụ");
                check(p.mainQuestId == 9 && p.mainQuestStep == 2, "NV9 B1->2 tại Bora");
                p.mapId = 17;
                talkAndSelect(p, 16, "Báo cáo nhiệm vụ");
                check(p.mainQuestId == 9 && p.mainQuestStep == 3, "NV9 B2->3 tại Karin");
                p.mapId = 16;
                talkAndSelect(p, 14, "Khiêu chiến Tàu Pảy Pảy");
                BossAiManager.BossRuntime tau = findDuelRuntime(p.playerId, 16, (byte) 0);
                check(tau != null, "NV9 B3 phải gọi được Tàu Pảy Pảy");
                synchronized (BossAiManager.BOSS_LOCK) {
                    tau.state = BossRuntime.STATE_ACTIVE; tau.actor.pkType = 3; tau.actor.hp = 1_000L; tau.shieldUntilMs = 0L;
                }
                long now = System.currentTimeMillis();
                BossAiManager.applyPlayerHitToBoss(z16, p, tau, 10_000L, true, 0, now);
                check(p.mainQuestId == 9 && p.mainQuestStep == 4 && p.mainQuestProgress == 1,
                    "Hạ Tàu Pảy Pảy phải đưa NV9 lên B4 sẵn sàng báo cáo Bora");
                BossAiManager.tickAllBosses(tau.stateUntilMs + 100L);
                check(BossAiManager.getBossByPlayerId(tau.actor.playerId) == null, "Hạ Tàu Pảy Pảy xong phải gỡ khỏi runtime");
                talkAndSelect(p, 14, "Báo cáo nhiệm vụ");
                check(p.mainQuestId == 10 && p.mainQuestStep == 1, "NV9 B4->NV10 tại Bora");
            } finally {
                PrivateDuelBossManager.despawnByOwner(p.playerId);
                z16.players.remove(p);
            }

            p.mapId = 18;
            GameWorld.ZoneInstance z18 = GameWorld.getZone(18, (byte) 0);
            z18.players.add(p);
            try {
                talkAndSelect(p, 18, "Báo cáo nhiệm vụ");
                check(p.mainQuestId == 10 && p.mainQuestStep == 2, "NV10 B1->2 tại Thượng đế");
                talkAndSelect(p, 18, "Khiêu chiến Raditz");
                BossAiManager.BossRuntime rad = findDuelRuntime(p.playerId, 18, (byte) 0);
                check(rad != null && "Raditz".equals(rad.actor.name) && rad.actor.bossCharDataId == 130,
                    "NV10 B2 phải gọi được Raditz tại #18");
                synchronized (BossAiManager.BOSS_LOCK) {
                    rad.state = BossRuntime.STATE_ACTIVE; rad.actor.pkType = 3; rad.actor.hp = 1_000L; rad.shieldUntilMs = 0L;
                }
                BossAiManager.applyPlayerHitToBoss(z18, p, rad, 10_000L, true, 0, System.currentTimeMillis());
                check(p.mainQuestId == 10 && p.mainQuestStep == 3 && p.mainQuestProgress == 1,
                    "Hạ Raditz phải đưa NV10 lên B3 sẵn sàng báo cáo Thượng đế");
                talkAndSelect(p, 18, "Báo cáo nhiệm vụ");
                check(p.mainQuestId == 11 && p.mainQuestStep == 1, "NV10 B3->NV11 tại Thượng đế");
            } finally {
                PrivateDuelBossManager.despawnByOwner(p.playerId);
                z18.players.remove(p);
            }
        } finally {
            z17.players.remove(p);
        }
    }

    private static void verifyAntiFarmLootGuard() {
        PrivateDuelBossManager.clearLootCooldownForTest();
        PlayerAccount hero = mkFighter(9507, "AntiFarmHero", 4, 17, (byte) 8);
        GameWorld.ZoneInstance zDrop = GameWorld.getZone(17, (byte) 8);
        zDrop.players.add(hero);
        try {
            BossAiManager.BossRuntime yaji = PrivateDuelBossManager.trySpawnPrivateDuel(hero, PrivateDuelBossManager.BOSS_YAJIROBE);
            check(yaji != null && yaji.mob.worldBossId <= -100_000, "Spawn Yajirobe test anti-farm");
            zDrop.drops.clear();
            MobDropPickupManager.onMobKilled(zDrop, hero, yaji.mob);
            check(zDrop.drops.size() >= 1 && zDrop.drops.size() <= 2,
                "Hạ Boss 1v1 lần đầu chỉ rơi 50k Vàng + tối đa 1 đồ riêng, thực tế=" + zDrop.drops.size());
            boolean has50kGold = false;
            for (GameWorld.GroundDrop d : zDrop.drops.values()) {
                if (d.templateId == 172 && d.goldAmount == 50_000L) has50kGold = true;
                else check(d.templateId == 193 || d.templateId == 102, "Boss 1v1 cấm rớt đồ dropEliteLoot #" + d.templateId);
            }
            check(has50kGold, "Hạ Boss 1v1 lần đầu phải rơi 50,000 Vàng");

            zDrop.drops.clear();
            MobDropPickupManager.onMobKilled(zDrop, hero, yaji.mob);
            check(zDrop.drops.isEmpty(), "Hạ lại Boss 1v1 trong < 15 phút phải cho 0 loot");

            PrivateDuelBossManager.despawnByOwner(hero.playerId);
            GameWorld.ZoneInstance z16 = GameWorld.getZone(16, (byte) 0);
            hero.mapId = 16; hero.zoneId = 0;
            z16.players.add(hero);
            try {
                for (int round = 1; round <= 2; round++) {
                    z16.drops.clear();
                    hero.mainQuestId = 9; hero.mainQuestStep = 3; hero.mainQuestProgress = 0;
                    talkAndSelect(hero, 14, "Khiêu chiến Tàu Pảy Pảy");
                    BossAiManager.BossRuntime tau = findDuelRuntime(hero.playerId, 16, (byte) 0);
                    check(tau != null, "Lần " + round + " vẫn phải gọi được Tàu Pảy Pảy làm NV9");
                    synchronized (BossAiManager.BOSS_LOCK) {
                        tau.state = BossRuntime.STATE_ACTIVE; tau.actor.pkType = 3; tau.actor.hp = 1_000L; tau.shieldUntilMs = 0L;
                    }
                    BossAiManager.applyPlayerHitToBoss(z16, hero, tau, 10_000L, true, 0, System.currentTimeMillis());
                    check(hero.mainQuestStep == 4 && hero.mainQuestProgress == 1, "Lần " + round + " vẫn hoàn thành B3 NV9");
                    if (round == 2) check(z16.drops.isEmpty(), "Lần 2 Tàu Pảy Pảy trong < 15p phải 0 loot");
                    PrivateDuelBossManager.despawnByOwner(hero.playerId);
                }
            } finally {
                PrivateDuelBossManager.despawnByOwner(hero.playerId);
                z16.drops.clear();
                z16.players.remove(hero);
            }
        } finally {
            PrivateDuelBossManager.despawnByOwner(hero.playerId);
            PrivateDuelBossManager.clearLootCooldownForTest();
            zDrop.drops.clear();
            zDrop.players.remove(hero);
        }
    }
}
