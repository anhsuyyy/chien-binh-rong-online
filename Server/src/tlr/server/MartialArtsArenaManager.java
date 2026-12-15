package tlr.server;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Đại Hội Võ Thuật / Võ Đài Siêu Hạng 7 Vòng tại NPC Trọng Tài (#26, Map #35, <= 360 dòng):
 *  - 7 Võ sĩ 1v1 dùng 100% ALL_19_TLR_BOSS_SKILLS, safeSensor=false, ssjLevel=0, khóa 2 chiều & 3 phút/vòng.
 *  - Lưu tiến độ hằng ngày qua ArenaDailyStore; tách biệt BOSS_LOCK và I/O đĩa + broadcast.
 */
public final class MartialArtsArenaManager {
    public static final int NPC_REFEREE_ID = 26;
    public static final int ARENA_MAP_ID = 35;
    public static final int ITEM_PROTECT_STONE = 239;
    public static final long ARENA_TIMEOUT_MS = 180_000L;
    public static final int ARENA_PLAYER_ID_BASE = 400_000;
    public static final int ARENA_SPEC_ID_BASE = -300_000;

    static final class ArenaRound {
        final int round, level, charDataId, avatarIconId, mobTplId, gemReward;
        final String name;
        final long atk, maxHp, goldReward;
        ArenaRound(int round, String name, int level, long atk, long maxHp,
                   long goldReward, int gemReward, int charDataId, int avatarIconId, int mobTplId) {
            this.round = round; this.name = name; this.level = level; this.atk = atk; this.maxHp = maxHp;
            this.goldReward = goldReward; this.gemReward = gemReward;
            this.charDataId = charDataId; this.avatarIconId = avatarIconId; this.mobTplId = mobTplId;
        }
    }

    static final ArenaRound[] ROUNDS = new ArenaRound[]{
        new ArenaRound(1, "Sói Hẹc Quyn",    20,  4_500L,   1_500_000L,  1_000_000L,  5, 203, 120300,  31),
        new ArenaRound(2, "Ở Dơ",            30,  9_500L,   4_000_000L,  2_000_000L, 10, 193, 119300,  38),
        new ArenaRound(3, "Xinbatô",         40, 16_000L,   9_000_000L,  3_000_000L, 15, 191, 119100,  43),
        new ArenaRound(4, "Tàu Pảy Pảy",     50, 26_000L,  18_000_000L,  5_000_000L, 20, 269, 126900,  31),
        new ArenaRound(5, "Thiên Xin Hăng",  60, 42_000L,  35_000_000L,  8_000_000L, 30, 133, 113300,  56),
        new ArenaRound(6, "Ma Vương Piccolo",70, 62_000L,  65_000_000L, 12_000_000L, 40, 275, 127500,  56),
        new ArenaRound(7, "Jacky Chun",      80, 88_000L, 110_000_000L, 20_000_000L, 60, 239, 123900, 109)
    };

    private static final AtomicInteger ARENA_SEQ = new AtomicInteger(1);
    private static final ConcurrentHashMap<Integer, Integer> ACTIVE_ARENA_BY_PLAYER = new ConcurrentHashMap<>();

    private MartialArtsArenaManager() {}

    static ArenaRound getRoundSpec(int round) { return (round >= 1 && round <= ROUNDS.length) ? ROUNDS[round - 1] : null; }
    public static void setStorageFileForTest(Path path) { ArenaDailyStore.setStorageFileForTest(path); }
    public static void load() { ArenaDailyStore.load(); }
    public static int getTodayClearedRound(int playerId) { return ArenaDailyStore.getClearedRound(playerId); }
    public static void resetDailyForPlayer(int playerId) { ArenaDailyStore.resetPlayer(playerId); }

    public static void resetAllForTest() {
        ACTIVE_ARENA_BY_PLAYER.clear();
        synchronized (BossAiManager.BOSS_LOCK) {
            Iterator<BossAiManager.BossRuntime> it = BossSpawnSyncService.RUNTIMES_BY_PLAYER_ID.values().iterator();
            while (it.hasNext()) {
                BossAiManager.BossRuntime rt = it.next();
                if (rt != null && rt.isArenaBoss) {
                    GameWorld.ZoneInstance z = GameWorld.getZone(rt.actor.mapId, rt.actor.zoneId);
                    if (z != null) z.mobs.remove(rt.mob);
                    it.remove();
                }
            }
        }
        ArenaDailyStore.resetMemoryForTest();
    }

    public static boolean isPlayerInArena(int playerId) {
        return FeatureFlags.ENABLE_MARTIAL_ARTS_ARENA && playerId > 0 && ACTIVE_ARENA_BY_PLAYER.containsKey(playerId);
    }

    public static boolean rejectPkChangeIfInArena(PlayerAccount p) {
        if (!FeatureFlags.ENABLE_MARTIAL_ARTS_ARENA || p == null || !isPlayerInArena(p.playerId)) return false;
        PacketWriter.send(p.conn, 79, out -> { out.writeByte(3); out.writeInt(p.playerId); out.writeByte(p.pkType); });
        toast(p, "Đang thi đấu Đại Hội Võ Thuật, không thể đổi cờ PK!");
        return true;
    }

    public static boolean tryHandleArenaNpcSelect(PlayerAccount p, int npcId, String chosen, String portraitStr, String npcName) {
        if (!FeatureFlags.ENABLE_MARTIAL_ARTS_ARENA || p == null || chosen == null || npcId != NPC_REFEREE_ID) return false;
        if ("Đại hội võ thuật".equals(chosen)) {
            int cleared = getTodayClearedRound(p.playerId);
            if (cleared >= 7) {
                NpcDialogueManager.openNpcMenu(p, npcId, portraitStr, npcName,
                    "Chúc mừng Quán Quân! Hôm nay bạn đã chinh phục trọn vẹn 7/7 Vòng Đại Hội Võ Thuật (reset 00:00 mỗi ngày).",
                    new String[]{"Đấu lại Vòng 7", "Đóng"});
            } else {
                ArenaRound r = ROUNDS[cleared];
                NpcDialogueManager.openNpcMenu(p, npcId, portraitStr, npcName,
                    "Đại Hội Võ Thuật 7 Vòng — Tiến độ hôm nay: " + cleared + "/7.\n"
                        + "Kế tiếp Vòng " + r.round + ": " + r.name + " (Lv." + r.level + ", " + formatHp(r.maxHp) + " HP).\n"
                        + "Thưởng: " + InGameRankingManager.formatVnNumber(r.goldReward) + " Vàng + " + r.gemReward + " Ngọc"
                        + (r.round == 7 ? " + 1 Đá bảo vệ #239 (Khóa GD)" : "") + " · Giới hạn 3 phút!",
                    new String[]{"Thi đấu Vòng " + r.round, "Đóng"});
            }
            return true;
        }
        if (chosen.startsWith("Thi đấu Vòng ") || "Đấu lại Vòng 7".equals(chosen)) {
            int reqRound = "Đấu lại Vòng 7".equals(chosen) ? 7 : parseRoundSuffix(chosen);
            int allowed = Math.min(7, getTodayClearedRound(p.playerId) + 1);
            if (reqRound <= 0 || reqRound > allowed) { toast(p, "Bạn phải vượt qua Vòng " + allowed + " trước!"); return true; }
            startArenaMatch(p, reqRound);
            return true;
        }
        return false;
    }

    private static int parseRoundSuffix(String chosen) {
        try { return Integer.parseInt(chosen.substring("Thi đấu Vòng ".length()).trim()); }
        catch (Exception e) { return -1; }
    }

    public static BossAiManager.BossRuntime startArenaMatch(PlayerAccount p, int round) {
        if (!FeatureFlags.ENABLE_MARTIAL_ARTS_ARENA || p == null || !p.hasCharacter) return null;
        ArenaRound r = getRoundSpec(round);
        if (r == null) return null;
        if (p.mapId != ARENA_MAP_ID) { toast(p, "Hãy tới Đại Hội Võ Thuật (#35) gặp Trọng Tài để thi đấu!"); return null; }
        if (p.hp <= 0L) { toast(p, "Cần hồi phục trước khi bước lên võ đài!"); return null; }
        if (FeatureFlags.ENABLE_PLAYER_TRADE && PlayerTradeManager.isInActiveTrade(p.playerId)) {
            toast(p, "Không thể thi đấu võ đài khi đang giao dịch!"); return null;
        }
        if (FeatureFlags.ENABLE_PVP_DUEL && PlayerPvpDuelManager.isInActiveDuel(p.playerId)) {
            toast(p, "Không thể thi đấu võ đài khi đang PvP 1v1!"); return null;
        }
        if (FeatureFlags.ENABLE_BLACK_STAR_EVENT && BlackStarEventManager.isPlayerHoldingBall(p.playerId)) {
            toast(p, "Đang giữ Ngọc Rồng Sao Đen, không thể thi đấu võ đài!"); return null;
        }
        if (FeatureFlags.ENABLE_PRIVATE_DUEL_BOSS && PlayerTradeExecutor.isInPrivateDuel(p.playerId)) {
            toast(p, "Bạn đang khiêu chiến Boss 1v1 khác!"); return null;
        }
        if (ACTIVE_ARENA_BY_PLAYER.putIfAbsent(p.playerId, round) != null) {
            toast(p, "Bạn đang ở trong một trận Đại Hội Võ Thuật!"); return null;
        }

        DataMain.MapDef md = DataMain.MAPS.get(p.mapId);
        GameWorld.ZoneInstance z = GameWorld.getZone(p.mapId, p.zoneId);
        if (md == null || z == null) { ACTIVE_ARENA_BY_PLAYER.remove(p.playerId); return null; }

        long now = System.currentTimeMillis();
        BossAiManager.BossRuntime spawned = null;
        String denyMsg = null;

        synchronized (BossAiManager.BOSS_LOCK) {
            for (BossAiManager.BossRuntime ex : BossSpawnSyncService.RUNTIMES_BY_PLAYER_ID.values()) {
                if (ex != null && ex.isPrivateDuel() && ex.actor.mapId == z.mapId && ex.actor.zoneId == z.zoneId
                        && ex.actor.hp > 0L && ex.state != BossRuntime.STATE_REST && ex.state != BossRuntime.STATE_DYING) {
                    denyMsg = (ex.duelOwnerPlayerId == p.playerId)
                        ? "Bạn đang thi đấu trên võ đài rồi!"
                        : "Võ đài khu vực này đang có trận đấu khác, hãy đổi khu hoặc đợi kết thúc!";
                    break;
                }
            }
            if (denyMsg == null) {
                int seq = allocateSeqLocked();
                if (seq < 0) denyMsg = "Võ đài hiện đang quá tải, vui lòng thử lại sau!";
                else spawned = createArenaBossLocked(z, md, p, r, seq, now);
            }
        }
        if (spawned == null) {
            ACTIVE_ARENA_BY_PLAYER.remove(p.playerId);
            if (denyMsg != null) toast(p, denyMsg);
            return null;
        }
        BossPacketBroadcaster.broadcastBossSpawn(z, spawned, true);
        toast(p, "Bắt đầu Vòng " + r.round + "/7: " + r.name + " (Lv." + r.level + ") — Tối đa 3 phút!");
        return spawned;
    }

    private static BossAiManager.BossRuntime createArenaBossLocked(
            GameWorld.ZoneInstance z, DataMain.MapDef md, PlayerAccount p, ArenaRound r, int seq, long now) {
        int specId = ARENA_SPEC_ID_BASE - r.round;
        float sx = Math.max(180f, Math.min(md.pixelW - 180f, 1460f)), gy = BossRuntime.charGroundY(md, sx);

        WorldConfig.WorldBossSpec spec = new WorldConfig.WorldBossSpec(
            specId, r.mobTplId, 0, r.name, z.mapId, sx, r.level, r.atk, r.maxHp, 999, new int[0]
        ).withAppearance(r.charDataId, 0, r.avatarIconId, 0);

        PlayerAccount actor = BossRuntime.createBossPlayerAccount(spec);
        actor.playerId = ARENA_PLAYER_ID_BASE + seq; actor.bossWorldId = specId; actor.zoneId = z.zoneId;
        actor.x = sx; actor.y = gy; actor.hp = r.maxHp; actor.maxHp = r.maxHp;
        actor.pkType = 0; actor.ssjLevel = 0; actor.isFlying = false;

        GameWorld.LiveMob meta = new GameWorld.LiveMob();
        meta.mobId = actor.playerId; meta.templateId = r.mobTplId; meta.variantId = 1; meta.level = r.level;
        meta.baseMaxHp = r.maxHp; meta.maxHp = r.maxHp; meta.hp = r.maxHp; meta.x = sx; meta.y = gy;
        meta.noRespawn = true; meta.isWorldBoss = false; meta.worldBossId = specId;
        meta.bossDisplayName = r.name; meta.bossMapId = z.mapId; meta.bossZoneId = z.zoneId;

        BossAiManager.BossRuntime rt = new BossAiManager.BossRuntime(spec, actor, meta);
        rt.isArenaBoss = true; rt.arenaRound = r.round; rt.duelOwnerPlayerId = p.playerId;
        rt.buildCharacterSkills(spec.allowedSkills);
        rt.duelExpireAtMs = now + ARENA_TIMEOUT_MS; rt.homeX = sx; rt.homeY = gy; rt.roamFlyMode = false;
        rt.talkBefore[0] = "Ta là " + r.name + " (Vòng " + r.round + ") — Lên đài đi nhóc!";
        rt.talkAfter[rt.talkAfter.length - 1] = "Khá lắm... Ta thua rồi!";
        rt.state = BossRuntime.STATE_JOIN_ARRIVE; rt.stateUntilMs = now + 500L;
        rt.lastCombatActivityMs = now; rt.lastPlayerDamageAtMs = now;
        BossSpawnSyncService.RUNTIMES_BY_PLAYER_ID.put(actor.playerId, rt);
        return rt;
    }

    private static int allocateSeqLocked() {
        for (int i = 0; i < 90_000; i++) {
            int seq = ARENA_SEQ.getAndUpdate(v -> (v >= 89_999 ? 1 : v + 1));
            if (!BossSpawnSyncService.RUNTIMES_BY_PLAYER_ID.containsKey(ARENA_PLAYER_ID_BASE + seq)) return seq;
        }
        return -1;
    }

    public static PlayerAccount pickArenaTargetLocked(GameWorld.ZoneInstance z, BossRuntime rt, long now) {
        if (rt == null || !rt.isArenaBoss) return null;
        if (z == null) { despawnArenaBossLocked(null, rt, null); return null; }
        PlayerAccount owner = findOwnerInZone(z, rt.duelOwnerPlayerId);
        if (owner == null || owner.conn == null || !owner.conn.isConnected() || owner.mapId != z.mapId || owner.zoneId != z.zoneId) {
            despawnArenaBossLocked(z, rt, null);
            return null;
        }
        if (owner.hp <= 0L) {
            despawnArenaBossLocked(z, rt, "Bạn đã thua Vòng " + rt.arenaRound + " (" + rt.actor.name + "), hãy thử lại!");
            return null;
        }
        if (now >= rt.duelExpireAtMs) {
            despawnArenaBossLocked(z, rt, "Hết thời gian 3 phút ở Vòng " + rt.arenaRound + " — Xử thua, được đấu lại!");
            return null;
        }
        return owner;
    }

    public static void despawnArenaBossLocked(GameWorld.ZoneInstance z, BossRuntime rt, String reason) {
        if (rt == null) return;
        int ownerId = rt.duelOwnerPlayerId;
        ACTIVE_ARENA_BY_PLAYER.remove(ownerId);
        rt.state = BossRuntime.STATE_REST; rt.actor.hp = 0L; rt.targetPlayerId = 0;
        rt.mob.respawnAtMs = 0L; rt.mob.noRespawn = true;
        BossRuntime.syncMetadataMirror(rt);
        BossPhaseDeathManager.clearAllBossStatusDebuffsLocked(z, rt);
        BossSpawnSyncService.RUNTIMES_BY_PLAYER_ID.remove(rt.actor.playerId);
        if (z != null) {
            z.mobs.remove(rt.mob);
            BossPacketBroadcaster.broadcastBossExitMap(z, rt.actor.playerId, (byte) 0);
            if (reason != null && !reason.isEmpty()) toast(findOwnerInZone(z, ownerId), reason);
        }
    }

    public static void onPlayerDied(PlayerAccount p) { endArenaByExit(p, true); }

    public static void onPlayerLeaveOrDisconnect(PlayerAccount p) { endArenaByExit(p, false); }

    private static void endArenaByExit(PlayerAccount p, boolean died) {
        if (!FeatureFlags.ENABLE_MARTIAL_ARTS_ARENA || p == null) return;
        Integer lostRound = ACTIVE_ARENA_BY_PLAYER.remove(p.playerId);
        if (died && lostRound == null) return;
        GameWorld.ZoneInstance exitZone = null;
        int exitBossId = 0, roundFound = (lostRound != null) ? lostRound : 0;
        synchronized (BossAiManager.BOSS_LOCK) {
            for (BossAiManager.BossRuntime rt : new ArrayList<>(BossSpawnSyncService.RUNTIMES_BY_PLAYER_ID.values())) {
                if (rt != null && rt.isArenaBoss && rt.duelOwnerPlayerId == p.playerId) {
                    if (roundFound <= 0) roundFound = rt.arenaRound;
                    exitZone = GameWorld.getZone(rt.actor.mapId, rt.actor.zoneId);
                    exitBossId = rt.actor.playerId;
                    rt.state = BossRuntime.STATE_REST; rt.actor.hp = 0L; rt.targetPlayerId = 0;
                    rt.mob.respawnAtMs = 0L; rt.mob.noRespawn = true;
                    BossRuntime.syncMetadataMirror(rt);
                    BossPhaseDeathManager.clearAllBossStatusDebuffsLocked(exitZone, rt);
                    BossSpawnSyncService.RUNTIMES_BY_PLAYER_ID.remove(exitBossId);
                    if (exitZone != null) exitZone.mobs.remove(rt.mob);
                }
            }
        }
        if (exitZone != null && exitBossId > 0) BossPacketBroadcaster.broadcastBossExitMap(exitZone, exitBossId, (byte) 0);
        if (lostRound != null) {
            if (died) {
                ArenaRound r = getRoundSpec(roundFound);
                toast(p, "Bạn đã thua Vòng " + roundFound + " (" + (r != null ? r.name : "Võ đài") + "), hãy thử lại!");
            } else toast(p, "Bạn đã rời võ đài nên bị xử thua (có thể đăng ký đấu lại)!");
        }
    }

    static Runnable onBossFinalizedLocked(GameWorld.ZoneInstance z, BossRuntime rt, PlayerAccount killer) {
        final int arenaOwnerId = rt.duelOwnerPlayerId, arenaRound = rt.arenaRound;
        if (z != null) z.mobs.remove(rt.mob);
        return () -> onArenaBossKilled(z, killer, arenaOwnerId, arenaRound);
    }

    public static void onArenaBossKilled(GameWorld.ZoneInstance z, PlayerAccount killer, int arenaOwnerId, int round) {
        ACTIVE_ARENA_BY_PLAYER.remove(arenaOwnerId);
        if (!FeatureFlags.ENABLE_MARTIAL_ARTS_ARENA) return;
        ArenaRound r = getRoundSpec(round);
        PlayerAccount winner = (killer != null && killer.playerId == arenaOwnerId) ? killer : PlayerTradeExecutor.findOnlinePlayer(arenaOwnerId);
        if (r == null || winner == null) return;

        if (!ArenaDailyStore.tryClaimRound(winner.playerId, round)) {
            toast(winner, "Đã thắng giao hữu Vòng " + r.round + " (" + r.name + ")! (Hôm nay đã nhận thưởng vòng này)");
            return;
        }
        boolean stoneToMail = false;
        synchronized (winner) {
            winner.gold += r.goldReward; winner.gem += r.gemReward;
            if (r.round == 7) {
                PlayerAccount.ItemInst stone = new PlayerAccount.ItemInst(ITEM_PROTECT_STONE, 1);
                stone.locked = true;
                stoneToMail = (winner.addItemToBag(stone) < 0);
            }
        }
        PacketWriter.sendCurrencies(winner.conn, winner);
        if (r.round == 7 && !stoneToMail) PacketWriter.sendBagItems(winner.conn, winner);
        PlayerSaveScheduler.requestUrgentSave(winner);

        if (r.round == 7 && stoneToMail) {
            PlayerAccount.ItemInst mailStone = new PlayerAccount.ItemInst(ITEM_PROTECT_STONE, 1);
            mailStone.locked = true;
            MailboxManager.sendSystemMail(winner.playerId, "Thưởng Quán Quân Đại Hội Võ Thuật",
                "Chúc mừng " + winner.name + " vô địch Vòng 7! Hành trang đầy nên Đá bảo vệ #239 (Khóa GD) đã gửi vào Hòm Thư.",
                List.of(mailStone));
        }
        toast(winner, "Chiến thắng Vòng " + r.round + "/7 (" + r.name + "): +"
            + InGameRankingManager.formatVnNumber(r.goldReward) + " Vàng, +" + r.gemReward + " Ngọc"
            + (r.round == 7 ? (stoneToMail ? " + #239 gửi Hòm Thư!" : " + 1 Đá bảo vệ #239!") : "!"));
        if (r.round == 7) {
            TlrServerMain.broadcastWorldNotice("Chúc mừng " + winner.name + " đã xuất sắc chinh phục 7 Vòng Đại Hội Võ Thuật & trở thành Quán Quân hôm nay!");
        }
    }

    private static PlayerAccount findOwnerInZone(GameWorld.ZoneInstance z, int ownerId) {
        if (z == null || ownerId <= 0) return null;
        for (PlayerAccount pl : z.players) if (pl != null && pl.playerId == ownerId && !pl.isBoss) return pl;
        return null;
    }

    private static String formatHp(long hp) {
        return (hp >= 1_000_000L && hp % 1_000_000L == 0L) ? (hp / 1_000_000L) + "M" : InGameRankingManager.formatVnNumber(hp);
    }

    private static void toast(PlayerAccount p, String msg) {
        if (p != null && p.conn != null && p.conn.isConnected() && msg != null && !msg.isEmpty()) PacketWriter.sendToast(p.conn, msg);
    }
}
