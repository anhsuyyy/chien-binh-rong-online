package tlr.server;

import com.esotericsoftware.kryonet.Connection;
import java.io.*;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets; import java.nio.file.*; import java.time.LocalDate; import java.util.*;

import static tlr.server.CharmShopManager.*;

/**
 * Smoke test khóa hồi quy toàn diện Hệ thống Shop Bùa chuẩn NRO (#506..#515, <= 400 dòng).
 */
public final class CharmShopSmokeTest {
    private static int checks = 0;
    private CharmShopSmokeTest() {}
    private static void check(boolean cond, String msg) { if (!cond) throw new IllegalStateException("CHARM_SHOP_SMOKE_FAIL: " + msg); checks++; }

    private static final class SentPkt { final int cmd; final byte[] data; SentPkt(int cmd, byte[] data) { this.cmd = cmd; this.data = data; } }
    private static final class RecordingConn extends Connection {
        final List<SentPkt> sent = new ArrayList<>(); private Method mCmd, mData;
        @Override public boolean isConnected() { return true; }
        @Override public int sendTCP(Object obj) {
            try {
                if (mCmd == null) { Class<?> b = Class.forName("NetBridge"); mCmd = b.getMethod("getCmd", Object.class); mData = b.getMethod("getData", Object.class); }
                sent.add(new SentPkt(((Byte) mCmd.invoke(null, obj)) & 0xFF, Optional.ofNullable((byte[]) mData.invoke(null, obj)).orElse(new byte[0])));
            } catch (Exception e) { throw new RuntimeException(e); } return 1;
        }
        SentPkt lastCmd(int cmd) { for (int i = sent.size() - 1; i >= 0; i--) if (sent.get(i).cmd == cmd) return sent.get(i); return null; }
        boolean hasCmdSub(int cmd, int sub) { for (SentPkt p : sent) if (p.cmd == cmd && p.data.length > 0 && (p.data[0] & 0xFF) == sub) return true; return false; }
    }
    private static PlayerAccount mkPlayer(int pid, String name, int cls, int mapId) {
        PlayerAccount p = new PlayerAccount(); p.username = "__smoke_charm_" + pid + "__";
        p.initCharacter(name, cls); p.playerId = pid; p.mapId = mapId; p.zoneId = 4; p.level = 30; p.hasCharacter = true;
        p.recalcStats(true); p.hp = p.maxHp; p.mp = p.maxMp; return p;
    }
    private static GameWorld.LiveMob mkMob(int id, int tpl, int lv, long hp, float x, float y) {
        GameWorld.LiveMob m = new GameWorld.LiveMob();
        m.mobId = id; m.templateId = tpl; m.level = lv; m.baseMaxHp = hp; m.maxHp = hp; m.hp = hp; m.x = x; m.y = y; return m;
    }

    public static int verifyAll(Path root) throws Exception {
        checks = 0; verifyTemplatesIconsMapsAndSafeZone(root); verifyBuyDailyFreeAndJsonRoundTrip();
        verifyWisdomMatrixAndFirewalls(); verifyCombatAndMagnetCharms(); verifyDiscipleCharmAndServerWiring(root);
        return checks;
    }

    private static void verifyTemplatesIconsMapsAndSafeZone(Path root) throws Exception {
        check(FeatureFlags.ENABLE_CHARM_SHOP, "ENABLE_CHARM_SHOP phải bật");
        Path srv = root.resolve("Server/src/tlr/server");
        for (String fn : new String[]{"CharmShopManager.java", "CharmShopSmokeTest.java", "PetAiLoopService.java", "PetMovementHelper.java"}) {
            long lines = Files.readAllLines(srv.resolve(fn), StandardCharsets.UTF_8).size();
            check(lines <= 400, fn + " vượt trần 400 dòng: " + lines);
        }
        check(Files.readAllLines(srv.resolve("PlayerAccount.java"), StandardCharsets.UTF_8).size() <= 1800, "PlayerAccount <= 1800");
        Path iconDir = root.resolve("Assets_Game/04_Vat_Pham/19_Item_time");
        for (int id = 506; id <= 515; id++) {
            DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(id);
            check(tpl != null && tpl.type == 19 && tpl.maxStack == 1 && !tpl.isUpToUp && tpl.iconId == 419000 + id, "Sai template Bùa #" + id);
            Path png = iconDir.resolve((419000 + id) + ".png"); check(Files.isRegularFile(png), "Thiếu icon PNG: " + png);
            byte[] b = Files.readAllBytes(png);
            int w = ((b[16] & 0xFF) << 24) | ((b[17] & 0xFF) << 16) | ((b[18] & 0xFF) << 8) | (b[19] & 0xFF);
            int h = ((b[20] & 0xFF) << 24) | ((b[21] & 0xFF) << 16) | ((b[22] & 0xFF) << 8) | (b[23] & 0xFF);
            check(b.length >= 24 && b[0] == (byte) 0x89 && b[1] == 'P' && w == 64 && h == 64, "Icon #" + id + " phải là PNG 64x64");
        }
        for (int m : new int[]{28, 79, 8, 3, 13}) {
            check(isBabaCharmMap(m), "isBabaCharmMap phải true ở map #" + m);
            List<WorldConfig.NpcSpawnSpec> npcs = WorldConfig.MAP_NPCS.get(m);
            WorldConfig.NpcSpawnSpec baba = npcs == null ? null : npcs.stream().filter(n -> n.npcTemplateId == 10).findFirst().orElse(null);
            check(baba != null, "Thiếu NPC Bà Hạt Mít (#10) ở map #" + m);
            List<WorldConfig.MobSpawnSpec> mobs = WorldConfig.MAP_MOBS.get(m);
            if (m == 28 || m == 79) check(mobs == null || mobs.isEmpty(), "Hub #" + m + " phải 0 quái");
            else if (mobs != null) for (WorldConfig.MobSpawnSpec mb : mobs)
                if (mb.mobTemplateId != 20 && mb.mobTemplateId != 95) check(Math.abs(mb.x - baba.x) >= 500f, "SafeZone < 500px quanh #10 ở #" + m);
        }
        check(!isBabaCharmMap(1) && !isBabaCharmMap(7) && !isBabaCharmMap(54), "Map không có #10 phải false");
        check(WorldConfig.MAP_NPCS.get(79).size() == 10, "#79 Siêu Thị phải đủ 10 NPC gồm #10");
        for (int m : new int[]{3, 8, 13, 28, 79}) {
            for (WorldConfig.NpcSpawnSpec n : WorldConfig.MAP_NPCS.getOrDefault(m, List.of())) {
                for (WorldConfig.WaypointSpec w : WorldConfig.MAP_WAYPOINTS.getOrDefault(m, List.of())) {
                    check(!(Math.abs(n.x - w.x) < (n.w + w.w) * 0.5f && Math.abs(n.y - w.y) < (n.h + w.h) * 0.5f),
                        "Chồng hitbox NPC #" + n.npcTemplateId + " & WP #" + w.toMapId + " ở map #" + m);
                    if (m == 79) check(Math.abs(n.x - w.x) >= 100f, "#79 Siêu Thị: NPC #" + n.npcTemplateId + " quá gần WP #" + w.toMapId);
                }
                if (m == 8 && (n.npcTemplateId == 4 || n.npcTemplateId == 41 || n.npcTemplateId == 10))
                    check(Math.abs((n.y - n.h * 0.5f) - 285f) <= 0.5f, "#8 NPC #" + n.npcTemplateId + " phải đứng nền y=285");
            }
        }
        check(WorldConfig.MAP_WAYPOINTS.get(3).stream().anyMatch(w -> w.toMapId == 77 && Math.abs(w.x - 840f) <= 1f)
            && WorldConfig.MAP_WAYPOINTS.get(77).stream().anyMatch(w -> w.toMapId == 3 && Math.abs(w.destX - 840f) <= 1f), "WP #3<->#77 phải ở 840f");
        PlayerAccount np = mkPlayer(9701, "BabaMenu", 1, 8); NpcDialogueManager.handleNpcTalk(np, 10);
        List<String> m1 = Arrays.asList(np.lastNpcMenuOpts);
        check(m1.contains("Thưởng Bùa 1h miễn phí") && m1.contains("Cửa hàng bùa"), "Menu #10 trước khi nhận phải có Thưởng & Cửa hàng bùa");
        np.lastFreeCharmDate = LocalDate.now(VN_ZONE).toString(); NpcDialogueManager.handleNpcTalk(np, 10);
        List<String> m2 = Arrays.asList(np.lastNpcMenuOpts);
        check(!m2.contains("Thưởng Bùa 1h miễn phí") && m2.contains("Cửa hàng bùa"), "Menu #10 sau khi nhận phải ẩn Thưởng & giữ Cửa hàng bùa");
    }

    private static void verifyBuyDailyFreeAndJsonRoundTrip() throws Exception {
        PlayerAccount p = mkPlayer(9702, "CharmBuyer", 1, 28);
        RecordingConn rc = new RecordingConn(); p.conn = rc; p.gem = 10_000L;
        openCharmShop(p);
        SentPkt p61 = rc.lastCmd(61); check(p61 != null, "openCharmShop phải gửi gói cmd=61");
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(p61.data))) {
            int shopId = in.readInt(); boolean useGem = in.readBoolean(); int tabs = in.readByte();
            check(isCharmShopId(shopId) && useGem && tabs == 3, "Sai header cmd=61 Shop Bùa");
            check("Bùa 1 giờ".equals(in.readUTF()) && in.readByte() == 10, "Tab 0 phải là Bùa 1 giờ gồm 10 lá");
            in.readInt(); in.readInt(); in.readBoolean(); check(in.readInt() == 174, "Tiền tệ Shop Bùa phải là Ngọc #174");
            in.readInt(); in.readInt(); check(in.readLong() == -1L, "Bùa chưa kích hoạt phải gửi expireMs=-1L");
        }
        for (Runnable op : new Runnable[]{ () -> ShopManager.openClassShop(p), () -> ShopManager.openJingleColdShop(p),
                () -> ShopManager.openSatanShop(p), () -> ShopManager.openBabaForgeShop(p), () -> ShopManager.openUronSupportShop(p) }) {
            op.run(); int sid = readFirstInt(rc.lastCmd(61));
            check(sid >= 1100 && sid != ClanSkillChestService.CLAN_SHOP_ID, "ShopManager shopSeqId >= 1100 (actual=" + sid + ")");
        }

        handleCharmShopBuy(p, 0, CHARM_WISDOM_X2, 1);
        check(p.gem == 9_995L && hasCharm(p, 506, System.currentTimeMillis()), "Mua Bùa 1h phải trừ 5 Ngọc & kích hoạt");
        long t1 = p.charmExpireMs.get(506); handleCharmShopBuy(p, 1, CHARM_WISDOM_X2, 1);
        check(p.gem == 9_975L && p.charmExpireMs.get(506) >= t1 + DUR_8H_MS - 1_000L, "Mua thêm 8h phải cộng dồn +8h");
        long t2 = p.charmExpireMs.get(506); handleCharmShopBuy(p, 2, CHARM_WISDOM_X2, 1);
        check(p.gem == 9_475L && p.charmExpireMs.get(506) >= t2 + DUR_30D_MS - 1_000L, "Mua thêm 1 tháng phải cộng dồn +30d");

        p.stamina = 0; handleCharmShopBuy(p, 0, CHARM_STAMINA, 1);
        check(p.gem == 9_474L && p.stamina == 1, "Mua #511 lúc 0 thể lực phải hồi tối thiểu lên 1");
        handleCharmShopBuy(p, 0, CHARM_DISCIPLE, 1); handleCharmShopBuy(p, 0, CHARM_WISDOM_X4, 1);
        check(p.gem == 9_419L, "Giá 1h #513=10N & #515=45N không khớp");

        long capExp = System.currentTimeMillis() + MAX_STACK_MS, gBefore = p.gem;
        p.charmExpireMs.put(507, capExp); handleCharmShopBuy(p, 2, CHARM_POWER, 1);
        check(p.gem == gBefore && p.charmExpireMs.get(507) == capExp, "Vượt trần 365 ngày phải từ chối trước khi trừ Ngọc");

        for (int badQty : new int[]{0, -1, 2, 99}) handleCharmShopBuy(p, 0, 508, badQty);
        handleCharmShopBuy(p, -1, 508, 1); handleCharmShopBuy(p, 3, 508, 1);
        handleCharmShopBuy(p, 0, 505, 1); handleCharmShopBuy(p, 0, 1, 1);
        p.mapId = 7; handleCharmShopBuy(p, 0, 508, 1);
        p.mapId = 28; p.gem = 2L; handleCharmShopBuy(p, 0, 508, 1);
        check(p.gem == 2L && !hasCharm(p, 508, System.currentTimeMillis()), "Input spoof / sai map / thiếu Ngọc không được trừ Ngọc");

        GameWorld.ZoneInstance z28 = GameWorld.getZone(28, (byte) 4);
        PlayerAccount peer = mkPlayer(9703, "TradePeer", 1, 28); peer.conn = new RecordingConn();
        p.x = 1080f; p.y = 360f; peer.x = 1100f; peer.y = 360f; p.gem = 500L;
        try {
            z28.players.add(p); z28.players.add(peer);
            PlayerTradeManager.handleCmd91(p, pktTrade((byte) 0, peer.playerId));
            PlayerTradeManager.handleCmd91(peer, pktTrade((byte) 1, p.playerId));
            handleCharmShopBuy(p, 0, 508, 1);
            check(p.gem == 500L && !hasCharm(p, 508, System.currentTimeMillis()), "Đang giao dịch phải chặn mua Bùa");
        } finally { PlayerTradeManager.handleCmd91(p, pktTrade((byte) 2, peer.playerId)); z28.players.remove(p); z28.players.remove(peer); }
        for (int id = 506; id <= 515; id++) check(ItemTradePolicy.isNonTradable(id) && !ShopManager.isPurchasableInShop(p, id), "Bùa #" + id + " phải khóa GD & cấm Shop thường");
        PlayerAccount fp = mkPlayer(9704, "FreeCharm", 1, 7);
        check(handleClaimDailyFreeCharm(fp) == -1 && fp.lastFreeCharmDate.isEmpty(), "Ngoài map #10 phải chặn nhận thưởng Bùa 1h");
        fp.mapId = 8; int granted = handleClaimDailyFreeCharm(fp);
        check(granted >= 506 && granted <= 512 && fp.lastFreeCharmDate.equals(LocalDate.now(VN_ZONE).toString()), "Nhận thưởng lần 1 sai");
        long expAfter1 = fp.charmExpireMs.get(granted);
        check(handleClaimDailyFreeCharm(fp) == -1 && fp.charmExpireMs.get(granted) == expAfter1, "Nhận thưởng lần 2 cùng ngày phải từ chối");
        fp.lastFreeCharmDate = LocalDate.now(VN_ZONE).minusDays(1).toString(); int granted2 = handleClaimDailyFreeCharm(fp);
        check(granted2 >= 506 && granted2 <= 512 && fp.charmExpireMs.get(granted2) >= System.currentTimeMillis() + DUR_1H_MS - 1_000L, "Sang ngày mới phải nhận lại được");
        RecordingConn frc = new RecordingConn(); fp.conn = frc; int tries = 0;
        while (tries++ < 200) { fp.lastFreeCharmDate = ""; fp.stamina = 0; frc.sent.clear(); if (handleClaimDailyFreeCharm(fp) == CHARM_STAMINA) break; }
        check(tries <= 200 && fp.stamina == 1 && frc.hasCmdSub(52, 11), "Thưởng #511 lúc 0 thể lực phải hồi stamina=1 & gửi 52/11");
        fp.conn = null;
        Path prevDir = PlayerAccount.saveDir, tmpDir = Files.createTempDirectory("charm_json_smoke_");
        try {
            PlayerAccount.saveDir = tmpDir; long activeExp = System.currentTimeMillis() + 3_600_000L;
            fp.charmExpireMs.clear(); fp.charmExpireMs.put(506, activeExp); fp.charmExpireMs.put(507, System.currentTimeMillis() - 1_000L);
            fp.lastFreeCharmDate = "2026-12-14"; check(fp.saveImmediate(), "saveImmediate thất bại");
            PlayerAccount loaded = PlayerAccount.loadFromJson(tmpDir.resolve(fp.username + ".json"));
            check(loaded != null && Long.valueOf(activeExp).equals(loaded.charmExpireMs.get(506))
                && !loaded.charmExpireMs.containsKey(507) && "2026-12-14".equals(loaded.lastFreeCharmDate), "JSON round-trip Bùa sai");
        } finally {
            PlayerAccount.saveDir = prevDir;
            try (var st = Files.walk(tmpDir)) { st.sorted(Comparator.reverseOrder()).forEach(x -> { try { Files.deleteIfExists(x); } catch (IOException ignored) {} }); }
        }
        check(formatRemainDuration(2 * 86_400_000L + 3 * 3_600_000L).contains("ngày")
            && formatRemainDuration(90 * 60_000L).contains("giờ") && formatRemainDuration(15 * 60_000L).contains("phút"), "formatRemainDuration sai định dạng");
    }
    private static int readFirstInt(SentPkt pkt) throws IOException { try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(pkt.data))) { return in.readInt(); } }
    private static DataInputStream pktTrade(byte sub, int id) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream(8); try (DataOutputStream dos = new DataOutputStream(baos)) { dos.writeByte(sub); dos.writeInt(id); }
        return new DataInputStream(new ByteArrayInputStream(baos.toByteArray()));
    }

    private static void verifyWisdomMatrixAndFirewalls() {
        double prevMult = DataMain.studioExpMultiplier; DataMain.studioExpMultiplier = 1.0;
        try {
            long fut = System.currentTimeMillis() + 600_000L;
            int[][] cases = { {0,0,0,1}, {1,0,0,2}, {0,1,0,3}, {0,0,1,4}, {1,1,0,5}, {1,0,1,6}, {0,1,1,7}, {1,1,1,9} };
            for (int[] c : cases) {
                PlayerAccount p = mkPlayer(9710, "Wisdom", 1, 8); p.level = 1; p.exp = 0L;
                if (c[0] == 1) p.charmExpireMs.put(506, fut); if (c[1] == 1) p.charmExpireMs.put(514, fut); if (c[2] == 1) p.charmExpireMs.put(515, fut);
                PlayerExpLevelManager.addPlayerExp(p, 100L, true); check(p.exp == 100L * c[3], "Ma trận Trí Tuệ x" + c[3] + ": " + p.exp);
            }
            PlayerAccount p223 = mkPlayer(9713, "HoneyTNSM", 1, 8); p223.level = 1; p223.exp = 0L;
            GameWorld.LiveMob m223 = mkMob(1, 17, 1, 10_000L, 0, 0); long baseTn223 = PlayerExpLevelManager.computeNroHitTiemNang(p223, m223, 100L);
            p223.itemBuffUntilMs.put(223, fut); p223.recalcStats(true); PlayerExpLevelManager.addPlayerExp(p223, 100L, false);
            check(p223.bonusExpPct == 100 && PlayerExpLevelManager.computeNroHitTiemNang(p223, m223, 100L) == baseTn223 * 2L && p223.exp == 100L,
                "#223 Mật ong phải +100% bonusExpPct -> x2 TNSM quái & không nhân Quest");

            PlayerAccount master = mkPlayer(9711, "Firewall", 1, 8); master.level = 1; master.exp = 0L;
            master.charmExpireMs.put(506, fut); master.charmExpireMs.put(514, fut); master.charmExpireMs.put(515, fut);
            PlayerExpLevelManager.addPlayerExp(master, 100L);
            check(master.exp == 100L, "EXP ngoài chiến đấu quái (Quest/Clear) không được nhân Trí Tuệ");
            GameWorld.ZoneInstance z = GameWorld.getZone(8, (byte) 4);
            PlayerAccount ally = mkPlayer(9712, "AfkAlly", 1, 8); ally.level = 1; ally.exp = 0L;
            ally.charmExpireMs.put(506, fut); ally.charmExpireMs.put(514, fut); ally.charmExpireMs.put(515, fut);
            try {
                z.players.add(master); z.players.add(ally);
                GameWorld.LiveMob worldBoss = mkMob(100_001, 1, 50, 1_000_000L, 0, 0); worldBoss.isWorldBoss = true; worldBoss.worldBossId = 1;
                GameWorld.LiveMob dungeonBoss = mkMob(200_001, 87, 54, 4_500_000L, 0, 0); dungeonBoss.bossDisplayName = "Đại tá Silver";
                GameWorld.LiveMob duelBoss = mkMob(300_001, 1, 30, 500_000L, 0, 0); duelBoss.worldBossId = -100_001;
                GameWorld.LiveMob dummy = mkMob(2, 95, 1, 1000L, 0, 0), straw = mkMob(3, 20, 1, 10L, 0, 0);
                for (GameWorld.LiveMob bm : new GameWorld.LiveMob[]{worldBoss, dungeonBoss, duelBoss, dummy, straw}) {
                    master.exp = 0L; ClanPartyFarmService.grantHitExpOnImpact(z, master, bm, 100L, 100L);
                    check(master.exp == 100L, "Không được nhân Bùa Trí Tuệ lên Boss/#95/#20 (tpl=" + bm.templateId + ", actual=" + master.exp + ")");
                }
                GameWorld.LiveMob fieldMob = mkMob(1, 17, 7, 50_000L, 0, 0);
                check(fieldMob.worldBossId == -1 && isFieldMobForWisdom(fieldMob), "Quái thường worldBossId=-1 phải được hưởng Bùa Trí Tuệ");
                master.clanId = 888; ally.clanId = 888; master.exp = 0L; ally.exp = 0L;
                ClanPartyFarmService.grantHitExpOnImpact(z, master, fieldMob, 100L, 100L);
                check(master.exp == 945L, "Người đánh chính quái thường (1 ally +5% & x9) phải nhận 945 (actual=" + master.exp + ")");
                long expAlly = Math.max(1L, Math.round(PlayerExpLevelManager.computeNroHitTiemNang(ally, fieldMob, 100L) * ClanPartyFarmService.ALLY_EXP_SHARE_RATIO));
                check(ally.exp == expAlly, "Đồng đội Bang AFK không được nhân Trí Tuệ");
                master.clanId = 0; PetManager.grantOrReplaceDisciple(master, false, false);
                master.exp = 0L; PetProfileGrowthService.addPetExp(z, master, 1000L, true);
                check(master.exp == 2700L, "30% share từ Đệ đánh quái phải ăn Trí Tuệ (2700, actual=" + master.exp + ")");
                master.exp = 0L; PetProfileGrowthService.addPetExp(z, master, 1000L, false);
                check(master.exp == 300L, "30% share từ Đệ đánh Boss không được ăn Trí Tuệ (300, actual=" + master.exp + ")");
            } finally { z.players.remove(master); z.players.remove(ally); }
        } finally { DataMain.studioExpMultiplier = prevMult; }
    }
    private static void verifyCombatAndMagnetCharms() {
        long now = System.currentTimeMillis(), fut = now + 600_000L;
        GameWorld.ZoneInstance z = GameWorld.getZone(7, (byte) 4);
        PlayerAccount p = mkPlayer(9720, "CombatHero", 1, 7); RecordingConn rc = new RecordingConn(); p.conn = rc;
        p.attack = 1000L; p.defense = 0L; p.crit = 0L; p.x = 2000f; p.y = 300f; p.dodgePct = 0; p.reflectPct = 0; p.skills.put(1, 7);
        GameWorld.LiveMob mob = mkMob(77001, 17, 10, 5_000_000L, 2000f, 300f);
        List<GameWorld.LiveMob> savedMobs = new ArrayList<>(z.mobs);
        try {
            z.mobs.clear(); z.players.add(p); z.mobs.add(mob);
            long baseHit = CombatDamageEngine.applyMobDamage(z, p, mob, 100, false, 0);
            p.charmExpireMs.put(CHARM_POWER, fut);
            long powerHit = CombatDamageEngine.applyMobDamage(z, p, mob, 100, false, 0);
            check(baseHit >= 950L && baseHit <= 1050L && powerHit >= 2375L && powerHit <= 2625L, "Bùa Mạnh Mẽ phải tăng +150% dame quái");
            check(CombatDamageEngine.applyFixedEquipMobDamage(z, p, mob, 1000L, 0) == 1000L, "Bùa Mạnh Mẽ không nhân applyFixedEquipMobDamage");
            PlayerAccount pvpVictim = mkPlayer(9721, "PvpTarget", 1, 7);
            pvpVictim.defense = 0L; pvpVictim.maxHp = 100_000L; pvpVictim.hp = 100_000L; pvpVictim.pkType = 3; p.pkType = 3; pvpVictim.x = 2010f; pvpVictim.y = 300f;
            z.players.add(pvpVictim);
            BasicAttackBeamSkills.tryExecute(z, p, 1, 7, 7, DataMain.SKILLS.get(1).getLevel(7), 160, 0L, 1, pvpVictim.playerId, now);
            check(pvpVictim.hp < 100_000L && 100_000L - pvpVictim.hp < 2000L, "Bùa Mạnh Mẽ đánh PvP bình thường & không được nhân sát thương");
            z.players.remove(pvpVictim); p.charmExpireMs.remove(CHARM_POWER);
            mob.variantId = 2; mob.level = 10; mob.lastAttackMs = 0L; p.charmExpireMs.put(CHARM_MAJESTIC, fut);
            long hpBefore = p.hp; MobZoneAiLoop.tickWorld();
            check(hpBefore - p.hp == 200L, "Bùa Oai Hùng phải ép Thủ Lĩnh đánh 200 dame (actual=" + (hpBefore - p.hp) + ")");
            mob.lastAttackMs = 0L; p.charmExpireMs.put(CHARM_TOUGH_SKIN, fut);
            hpBefore = p.hp; MobZoneAiLoop.tickWorld();
            check(hpBefore - p.hp == 100L, "Bùa Da Trâu phải giảm 50% còn 100 dame");
            p.charmExpireMs.put(CHARM_IMMORTAL, fut);
            check(CombatDamageEngine.applyActorHitToPlayer(z, pvpVictim.playerId, pvpVictim.name, p, 100L, false, 0, now, false, false) == 100L, "Da Trâu không giảm PvP");
            p.hp = 50L; mob.lastAttackMs = 0L; rc.sent.clear(); MobZoneAiLoop.tickWorld();
            check(p.hp == 1L && rc.hasCmdSub(52, 2) && !rc.hasCmdSub(30, 1), "Bùa Bất Tử phải giữ 1 HP, gửi sync HP và không hiện popup chết");
            long mobHp1 = mob.hp, exp1 = p.exp;
            check(CombatDamageEngine.applyMobDamage(z, p, mob, 100, false, 0) == 0L && CombatDamageEngine.applyFixedEquipMobDamage(z, p, mob, 1000L, 0) == 0L
                && mob.hp == mobHp1 && p.exp == exp1, "Ở 1 HP với Bùa Bất Tử phải đánh quái 0 dame & 0 EXP");
            p.hp = 500L; check(CombatDamageEngine.applyMobDamage(z, p, mob, 100, false, 0) > 0L, "Hồi máu > 1 HP phải đánh bình thường");
            p.hp = 100L; CombatDamageEngine.applyActorHitToPlayer(z, pvpVictim.playerId, pvpVictim.name, p, 500L, false, 0, now, false, false);
            check(p.hp == 0L, "Bùa Bất Tử không chống PvP");
            p.hp = 100L; CombatDamageEngine.applyActorHitToPlayer(z, BossRuntime.BOSS_PLAYER_ID_BASE + 1, "Boss", p, 500L, false, 0, now, false, false);
            check(p.hp == 0L, "Bùa Bất Tử không chống Boss");
            p.charmExpireMs.clear();
            p.hp = p.maxHp; p.mp = p.maxMp; p.stamina = 100; p.staminaHitCounter = 0; p.charmExpireMs.put(CHARM_STAMINA, fut);
            for (int i = 0; i < 6; i++) { p.lastSkillUseMs.clear(); SkillCastDispatcher.handleUseSkill(p, 0, 1, 0, mob.mobId); }
            check(p.stamina == 100, "Bùa Dẻo Dai phải giữ nguyên 100 thể lực sau 6 đòn");
            p.stamina = 0; long hpSt1 = mob.hp; p.lastSkillUseMs.clear(); SkillCastDispatcher.handleUseSkill(p, 0, 1, 0, mob.mobId);
            check(mob.hp < hpSt1 && p.stamina == 0, "Có #511 với 0 thể lực vẫn phải xuất chiêu được");
            p.charmExpireMs.remove(CHARM_STAMINA); long hpSt0 = mob.hp; p.lastSkillUseMs.clear(); SkillCastDispatcher.handleUseSkill(p, 0, 1, 0, mob.mobId);
            check(mob.hp == hpSt0, "Hết #511 với 0 thể lực phải bị chặn xuất chiêu");
            p.stamina = 100; p.staminaHitCounter = 0;
            for (int i = 0; i < 5; i++) { p.lastSkillUseMs.clear(); SkillCastDispatcher.handleUseSkill(p, 0, 1, 0, mob.mobId); }
            check(p.stamina == 99, "Không có Bùa Dẻo Dai 5 đòn phải trừ 1 thể lực");
            p.autoPickItem = false; p.charmExpireMs.put(CHARM_MAGNET, fut);
            long tPick = now + 10_000L;
            GameWorld.GroundDrop farOwn = MobDropPickupManager.addDrop(z, new ArrayList<>(), 193, 1, 0L, 4500f, 300f, p.playerId, tPick - 1000L);
            GameWorld.GroundDrop foreign = MobDropPickupManager.addDrop(z, new ArrayList<>(), 193, 1, 0L, p.x, p.y, 999999, tPick - 40_000L);
            GameWorld.GroundDrop blackBall = MobDropPickupManager.addDrop(z, new ArrayList<>(), 289, 1, 0L, p.x, p.y, p.playerId, tPick - 1000L);
            MobZoneAiLoop.tryAutoPickInZone(z, p, tPick);
            check(p.countItemInBag(193) == 1 && !z.drops.containsKey(farOwn.dropId), "Bùa Thu Hút phải tự nhặt đồ mình xa 2500px");
            MobZoneAiLoop.tryAutoPickInZone(z, p, tPick + 500L); MobZoneAiLoop.tryAutoPickInZone(z, p, tPick + 1000L);
            check(z.drops.containsKey(foreign.dropId) && z.drops.containsKey(blackBall.dropId) && p.countItemInBag(289) == 0, "Thu Hút không nhặt đồ ngoài chủ & Sao đen #289");
            z.drops.clear();
            GameWorld.LiveMob petKillMob = mkMob(77002, 17, 10, 10L, 4200f, 300f); petKillMob.variantId = 2;
            GameWorld.applyDirectPetDamageToMob(z, p, petKillMob, 100L, tPick, 0);
            for (GameWorld.GroundDrop gd : z.drops.values()) gd.createdAtMs = tPick - 1000L;
            check(!z.drops.isEmpty() && z.drops.values().iterator().next().ownerPlayerId == p.playerId, "Đệ tử giết quái gán owner=master");
            int bag0 = countTotalItems(p); MobZoneAiLoop.tryAutoPickInZone(z, p, tPick + 2000L);
            check(z.drops.isEmpty() || countTotalItems(p) > bag0 || p.gold > 0L, "Bùa Thu Hút phải hút đồ do Đệ tử rơi");
        } finally { z.players.remove(p); z.mobs.clear(); z.mobs.addAll(savedMobs); z.drops.clear(); }
    }
    private static int countTotalItems(PlayerAccount p) { int c = 0; for (PlayerAccount.ItemInst it : p.bagItems) if (it != null) c += it.quantity; return c; }
    private static void verifyDiscipleCharmAndServerWiring(Path root) throws Exception {
        long now = System.currentTimeMillis(), fut = now + 600_000L;
        GameWorld.ZoneInstance z = GameWorld.getZone(11, (byte) 4);
        DataMain.MapDef md11 = DataMain.MAPS.get(11);
        float surfY = md11 != null ? (md11.findSurfaceBelow(500f, 750f) + 68f) : WorldConfig.homeSpawnYForClass(1);
        PlayerAccount master = mkPlayer(9730, "PetCharmMaster", 1, 11); master.x = 500f; master.y = surfY;
        PetManager.grantOrReplaceDisciple(master, false, false);
        master.pet.status = 1; master.pet.level = 20; master.pet.nroDameg = 500L; PlayerAccount.recalcInlinePetStats(master.pet);
        master.pet.crit = 0L; master.pet.hp = master.pet.maxHp; master.pet.mp = master.pet.maxMp; master.pet.x = 520f; master.pet.y = surfY;
        master.pet.skillSlots[0] = new int[]{1, 1};
        GameWorld.LiveMob mob = mkMob(77101, 1, 10, 5_000_000L, 540f, surfY);
        try {
            z.players.add(master); z.mobs.add(mob);
            master.pet.stamina = 100; master.pet.staminaHitCounter = 0;
            long hp0 = mob.hp, exp0 = master.pet.exp;
            PetSkillCastExecutor.executePetSkillCast(z, master, 1, null, null, mob, now);
            long dmgNo = hp0 - mob.hp, expNo = master.pet.exp - exp0;
            check(master.pet.stamina == 100, "3 đòn đầu chưa trừ thể lực");

            master.charmExpireMs.put(CHARM_DISCIPLE, fut); master.pet.stamina = 100; master.pet.staminaHitCounter = 0;
            for (int i = 0; i < 9; i++) PetSkillCastExecutor.executePetSkillCast(z, master, 1, null, null, mob, now + (i + 1) * 1000L);
            check(master.pet.stamina == 100, "Bùa Đệ Tử phải mất 10 đòn mới trừ thể lực");
            PetSkillCastExecutor.executePetSkillCast(z, master, 1, null, null, mob, now + 10_000L);
            check(master.pet.stamina == 99, "Đòn thứ 10 với Bùa Đệ Tử mới trừ 1 thể lực");

            master.pet.level = 20; master.pet.exp = 0L; PlayerAccount.recalcInlinePetStats(master.pet); master.pet.crit = 0L;
            long hp1 = mob.hp, exp1 = master.pet.exp;
            PetSkillCastExecutor.executePetSkillCast(z, master, 1, null, null, mob, now + 11_000L);
            check((hp1 - mob.hp) == dmgNo * 2L && (master.pet.exp - exp1) >= expNo * 2L - 2L, "Bùa Đệ Tử phải x2 sát thương & x2 TNSM quái");

            GameWorld.LiveMob dummy95 = mkMob(77102, 95, 1, 5_000_000L, 540f, surfY);
            RecordingConn mrc = new RecordingConn(); master.conn = mrc;
            master.charmExpireMs.remove(CHARM_DISCIPLE); master.pet.crit = 0L; long pExp0 = master.pet.exp;
            PetSkillCastExecutor.executePetSkillCast(z, master, 1, null, null, dummy95, now + 14_000L);
            long dDmg0 = readMobSkillDealt(mrc.lastCmd(18)), dExp0 = master.pet.exp - pExp0;
            master.charmExpireMs.put(CHARM_DISCIPLE, fut); master.pet.crit = 0L; long pExp1 = master.pet.exp;
            PetSkillCastExecutor.executePetSkillCast(z, master, 1, null, null, dummy95, now + 15_000L);
            long dDmg1 = readMobSkillDealt(mrc.lastCmd(18)), dExp1 = master.pet.exp - pExp1;
            check(dDmg0 > 0L && dDmg1 == dDmg0 && dExp1 == dExp0, "Bùa Đệ Tử không được x2 dame/TNSM lên #95 Máy đo lực đấm");
            master.conn = null;

            WorldConfig.WorldBossSpec bSpec = new WorldConfig.WorldBossSpec(9901, 1, 0, "BossTest", 11, 560f, 10, 1000L, 1_000_000L, 15, null);
            PlayerAccount bActor = BossRuntime.createBossPlayerAccount(bSpec);
            bActor.playerId = BossRuntime.BOSS_PLAYER_ID_BASE + 9901; bActor.zoneId = 4; bActor.x = 560f; bActor.y = surfY; bActor.pkType = 3;
            GameWorld.LiveMob bMob = mkMob(bActor.playerId, 1, 10, 1_000_000L, 560f, surfY); bMob.isWorldBoss = true; bMob.bossDisplayName = "BossTest";
            BossAiManager.BossRuntime rt = new BossAiManager.BossRuntime(bSpec, bActor, bMob);
            rt.state = BossRuntime.STATE_ACTIVE; rt.actor.blindUntilMs = now + 120_000L;
            master.charmExpireMs.remove(CHARM_DISCIPLE); long bHp0 = rt.actor.hp;
            PetSkillCastExecutor.executePetSkillCast(z, master, 1, rt, null, null, now + 12_000L);
            long petBossNo = bHp0 - rt.actor.hp;
            master.charmExpireMs.put(CHARM_DISCIPLE, fut); long bHp1 = rt.actor.hp;
            PetSkillCastExecutor.executePetSkillCast(z, master, 1, rt, null, null, now + 13_000L);
            check(petBossNo == (bHp1 - rt.actor.hp), "Bùa Đệ Tử không được x2 dame lên Boss");

            master.charmExpireMs.remove(CHARM_DISCIPLE); master.pet.defense = 0L; master.pet.hp = master.pet.maxHp;
            PetCombatDamageHandler.applyMobHitToPet(z, master, mob, 1000L, now);
            long takenNo = master.pet.maxHp - master.pet.hp;
            master.charmExpireMs.put(CHARM_DISCIPLE, fut); master.pet.hp = master.pet.maxHp;
            PetCombatDamageHandler.applyMobHitToPet(z, master, mob, 1000L, now);
            check(takenNo == 1000L && (master.pet.maxHp - master.pet.hp) == 500L, "Bùa Đệ Tử phải giảm 50% sát thương quái lên Đệ");
            master.pet.hp = master.pet.maxHp; PetCombatDamageHandler.applyBossSkillDamageToPet(z, master, rt, 600L, now);
            check(master.pet.maxHp - master.pet.hp == 600L, "Bùa Đệ Tử không giảm sát thương Boss lên Đệ");

            mob.x = 2300f; mob.y = md11 != null ? (md11.findSurfaceBelow(2300f, 750f) + 68f) : surfY;
            master.pet.x = 2260f; master.pet.y = mob.y; master.pet.lastAttackMs = 0L; master.pet.lastSkillUseMs.clear();
            long hpFar0 = mob.hp; PetAiLoopService.tickPlayerPet(z, master, now + 20_000L, 1L);
            check(mob.hp < hpFar0, "Bùa Đệ Tử phải cho phép Đệ săn quái xa 1800px khi Sư phụ sống");

            master.pet.revengeTargetActorId = 999888; master.pet.revengeUntilMs = now + 50_000L;
            PlayerAccount revPl = mkPlayer(999888, "FarPk", 1, 11); revPl.x = 2000f; revPl.y = surfY; revPl.pkType = 3; master.pkType = 3;
            z.players.add(revPl);
            PetMovementHelper.TargetInfo ti = PetMovementHelper.acquireTarget(z, master, master.pet, md11, 2200f, now + 20_000L);
            check(ti == null || ti.player != revPl, "acquireTarget với 2200f phải kẹp PvP revenge <= 900f");
            z.players.remove(revPl);

            master.hp = 0L; master.exp = 0L; master.pet.lastAttackMs = 0L; master.pet.lastSkillUseMs.clear();
            long hpDead0 = mob.hp; PetAiLoopService.tickPlayerPet(z, master, now + 25_000L, 2L);
            PetProfileGrowthService.addPetExp(z, master, 1000L, true);
            check(mob.hp == hpDead0 && master.exp == 0L && master.hp == 0L, "Khi Sư phụ chết Đệ phải dừng đánh và không chia EXP");
        } finally { z.players.remove(master); z.mobs.remove(mob); }
        String srvMain = Files.readString(root.resolve("Server/src/tlr/server/TlrServerMain.java"), StandardCharsets.UTF_8);
        int idx61 = srvMain.indexOf("case 61:");
        String s61 = idx61 > 0 ? srvMain.substring(idx61, Math.min(srvMain.length(), idx61 + 700)) : "";
        check(s61.contains("itemSlotIdx = in.readInt()") && s61.contains("tabIdx = in.readInt()") && s61.contains("shopId = in.readInt()")
            && s61.contains("CharmShopManager.isCharmShopId(shopId)"), "TlrServerMain cmd=61 thiếu thứ tự wire/CharmShopManager");
        Path patchDir = root.resolve("Client/patch_src");
        String ch = Files.readString(patchDir.resolve("CharmShopClientHelper.java"), StandardCharsets.UTF_8);
        String ca = Files.readString(patchDir.resolve("aqw.java"), StandardCharsets.UTF_8);
        String th = Files.readString(patchDir.resolve("ExtendedEquipTooltipHelper.java"), StandardCharsets.UTF_8);
        String py = Files.readString(root.resolve("scripts/patch_ady_v2.py"), StandardCharsets.UTF_8);
        check(ch.contains("shouldKeepShopOpenOnRefresh") && ch.contains("buildShopPopupButtons") && ch.contains("appendCharmTooltipLine"), "CharmShopClientHelper thiếu hook");
        check(ca.contains("isCharmShopId") && th.contains("appendCharmTooltipLine"), "aqw/Tooltip thiếu hook Charm");
        check(py.contains("CharmShopClientHelper") && py.contains("patch_ye_shop_refresh") && py.contains("patch_aqv_shop_buttons"), "patch_ady_v2.py thiếu hook");
    }
    private static long readMobSkillDealt(SentPkt pkt) throws IOException {
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(pkt.data))) {
            in.readInt(); in.readByte(); in.readByte(); in.readInt(); in.readByte(); in.readInt(); return in.readLong();
        }
    }
}
