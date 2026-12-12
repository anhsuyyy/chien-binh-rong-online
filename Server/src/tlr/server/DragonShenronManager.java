package tlr.server;

import java.io.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Hệ thống Gọi Rồng Thần & 6 Điều Ước chuẩn NRO (cmd=24 + cmd=54, <= 390 dòng):
 *  - Kích hoạt khi dùng bất kỳ Ngọc Rồng 1..7 sao (#182..#188) trong hành trang.
 *  - Chờ ước tối đa 60s (hết hạn / chuyển map / chết / disconnect / Hủy ước không trừ ngọc), cooldown 5 phút sau ước.
 */
public final class DragonShenronManager {
    public static final int SHENRON_NPC_ID = -900;
    public static final byte DRAGON_TYPE_EARTH = 0;
    public static final int BALL_MIN_ID = 182;
    public static final int BALL_MAX_ID = 188;
    public static final long SESSION_TIMEOUT_MS = 60_000L;
    public static final long SUMMON_COOLDOWN_MS = 5L * 60_000L;
    public static final long WISH_BUFF_DURATION_MS = 60L * 60_000L;
    public static final long WISH_GOLD_AMOUNT = 100_000_000L;
    public static final long WISH_GEM_AMOUNT = 300L;
    public static final int SHENRON_BUFF_ICON_ID = 412182;

    public static final String[] WISH_OPTIONS = new String[]{
        "Giàu có (+100.000.000 Vàng)",
        "Ngọc xanh (+300 Ngọc)",
        "Đổi kỹ năng Đệ tử (Ô 2 & 3)",
        "Sức mạnh Rồng Thần (+20% SĐ · 60p)",
        "Thể lực Rồng Thần (+30% HP & KI · 60p)",
        "Chí mạng Rồng Thần (+10% CM · 60p)",
        "Hủy ước"
    };

    static final class ShenronSession {
        final int playerId, mapId;
        final byte zoneId, dragonType;
        final long expiresAtMs;
        ShenronSession(int playerId, int mapId, byte zoneId, byte dragonType, long expiresAtMs) {
            this.playerId = playerId; this.mapId = mapId; this.zoneId = zoneId;
            this.dragonType = dragonType; this.expiresAtMs = expiresAtMs;
        }
    }

    static final class ShenronBuff {
        long atkUntilMs, hpMpUntilMs, critUntilMs;
        long maxUntilMs() { return Math.max(atkUntilMs, Math.max(hpMpUntilMs, critUntilMs)); }
    }

    private static final ConcurrentHashMap<Integer, ShenronSession> ACTIVE_SESSIONS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Integer, Long> COOLDOWN_UNTIL_MS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Integer, ShenronBuff> ACTIVE_BUFFS = new ConcurrentHashMap<>();

    private DragonShenronManager() {}

    public static boolean hasActiveSession(int playerId) { return ACTIVE_SESSIONS.containsKey(playerId); }
    public static void resetCooldown(int playerId) { COOLDOWN_UNTIL_MS.remove(playerId); }
    public static void resetAllForTest() { ACTIVE_SESSIONS.clear(); COOLDOWN_UNTIL_MS.clear(); ACTIVE_BUFFS.clear(); }

    public static long getCooldownRemainingMs(int playerId, long now) {
        return Math.max(0L, COOLDOWN_UNTIL_MS.getOrDefault(playerId, 0L) - now);
    }

    public static void trySummonFromBag(PlayerAccount p, int bagIdx) {
        trySummonFromBag(p, bagIdx, System.currentTimeMillis());
    }

    static boolean trySummonFromBag(PlayerAccount p, int bagIdx, long now) {
        if (!FeatureFlags.ENABLE_SHENRON || p == null || !p.hasCharacter) return false;
        if (p.hp <= 0L) { PacketWriter.sendToast(p.conn, "Không thể triệu hồi Rồng Thần khi đang kiệt sức!"); return false; }
        if (WorldRegions.isDoanhTraiMap(p.mapId)) {
            PacketWriter.sendToast(p.conn, "Không thể triệu hồi Rồng Thần trong Doanh Trại Độc Nhãn!");
            return false;
        }
        if (WorldRegions.isBlackStarMap(p.mapId)) {
            PacketWriter.sendToast(p.conn, "Không thể triệu hồi Rồng Thần trong Hành tinh Sao Đen!");
            return false;
        }
        if (FeatureFlags.ENABLE_PLAYER_TRADE && PlayerTradeManager.isInActiveTrade(p.playerId)) {
            PacketWriter.sendToast(p.conn, "Đang giao dịch, không thể triệu hồi Rồng Thần!");
            return false;
        }
        ShenronSession existing = ACTIVE_SESSIONS.get(p.playerId);
        if (existing != null) {
            if (now < existing.expiresAtMs) {
                PacketWriter.sendToast(p.conn, "Rồng Thần đang chờ bạn chọn điều ước!");
                openWishMenu(p);
                return false;
            }
            if (ACTIVE_SESSIONS.remove(p.playerId, existing)) {
                broadcastDismiss(zoneOf(existing), p.playerId, existing.dragonType);
            }
        }
        long cdRem = getCooldownRemainingMs(p.playerId, now);
        if (cdRem > 0L) {
            PacketWriter.sendToast(p.conn, "Rồng Thần đang hồi phục! Cần chờ " + formatRemain(cdRem) + " nữa.");
            return false;
        }
        String missing;
        boolean summoned = false;
        synchronized (p) {
            if (bagIdx < 0 || bagIdx >= p.bagItems.length || p.bagItems[bagIdx] == null) return false;
            int usedId = p.bagItems[bagIdx].templateId;
            if (usedId < BALL_MIN_ID || usedId > BALL_MAX_ID) return false;
            missing = findMissingStarsText(p);
            if (missing == null) {
                ShenronSession sess = new ShenronSession(p.playerId, p.mapId, p.zoneId, DRAGON_TYPE_EARTH, now + SESSION_TIMEOUT_MS);
                summoned = ACTIVE_SESSIONS.putIfAbsent(p.playerId, sess) == null;
            }
        }
        if (missing != null) {
            PacketWriter.sendToast(p.conn, "Cần đủ 7 viên Ngọc Rồng 1→7 sao (thiếu: " + missing + ")! Gặp Bà Hạt Mít (#10) để ghép 7 viên lên sao cao hơn.");
            return false;
        }
        if (!summoned) return false;
        GameWorld.ZoneInstance z = GameWorld.ZONES != null ? GameWorld.getZone(p.mapId, p.zoneId) : null;
        broadcastSummon(z, p, DRAGON_TYPE_EARTH);
        openWishMenu(p);
        PacketWriter.sendToast(p.conn, "Rồng Thần đã xuất hiện! Hãy chọn 1 điều ước trong 60 giây.");
        return true;
    }

    private static String findMissingStarsText(PlayerAccount p) {
        StringBuilder sb = null;
        for (int id = BALL_MIN_ID; id <= BALL_MAX_ID; id++) {
            if (p.countItemInBag(id) < 1) {
                if (sb == null) sb = new StringBuilder();
                else sb.append(", ");
                sb.append(id - BALL_MIN_ID + 1).append(" sao");
            }
        }
        return sb == null ? null : sb.toString();
    }

    static void openWishMenu(PlayerAccount p) {
        if (p == null) return;
        p.lastNpcId = SHENRON_NPC_ID;
        NpcDialogueManager.openNpcMenu(p, SHENRON_NPC_ID, "302400", "Rồng Thần",
            "Ngươi đã thu thập đủ 7 viên Ngọc Rồng! Hãy nói ra điều ước của ngươi:", WISH_OPTIONS);
    }

    public static void handleWishMenuSelect(PlayerAccount p, String chosen) {
        handleWishMenuSelect(p, chosen, System.currentTimeMillis());
    }

    static boolean handleWishMenuSelect(PlayerAccount p, String chosen, long now) {
        if (p == null) return false;
        if (p.hp <= 0L) {
            ShenronSession deadSess = ACTIVE_SESSIONS.remove(p.playerId);
            if (deadSess != null) broadcastDismiss(zoneOf(deadSess), p.playerId, deadSess.dragonType);
            PacketWriter.sendToast(p.conn, "Không thể thực hiện điều ước khi đang kiệt sức!");
            return false;
        }
        ShenronSession sess = ACTIVE_SESSIONS.get(p.playerId);
        if (sess == null || now >= sess.expiresAtMs) {
            if (sess != null && ACTIVE_SESSIONS.remove(p.playerId, sess)) broadcastDismiss(zoneOf(sess), p.playerId, sess.dragonType);
            PacketWriter.sendToast(p.conn, "Phiên điều ước Rồng Thần đã hết hạn!");
            return false;
        }
        if (chosen == null || "Hủy ước".equalsIgnoreCase(chosen.trim()) || "Đóng".equalsIgnoreCase(chosen.trim())) {
            if (ACTIVE_SESSIONS.remove(p.playerId, sess)) broadcastDismiss(zoneOf(sess), p.playerId, sess.dragonType);
            PacketWriter.sendToast(p.conn, "Đã hủy ước! 7 viên Ngọc Rồng vẫn còn nguyên trong hành trang.");
            return false;
        }
        int wishIdx = resolveWishIndex(chosen);
        if (wishIdx < 0) { openWishMenu(p); return false; }

        String worldNotice = null, toastMsg = null, failToast = null;
        boolean reopenMenu = false, dismissOnFail = false, sendPet = false;
        synchronized (p) {
            if (wishIdx == 2) {
                if (!FeatureFlags.ENABLE_PETS || p.pet == null || !p.pet.exists) {
                    failToast = "Bạn chưa thu phục Đệ tử nên không thể đổi kỹ năng! Ngọc Rồng không bị mất.";
                    reopenMenu = true;
                } else if (p.pet.skillSlots[1][0] <= 0) {
                    failToast = "Đệ tử chưa mở Ô kỹ năng 2 (đạt Lv.10 để mở)! Hãy chọn điều ước khác.";
                    reopenMenu = true;
                }
            }
            if (failToast == null) {
                String missing = findMissingStarsText(p);
                if (missing != null) {
                    if (ACTIVE_SESSIONS.remove(p.playerId, sess)) dismissOnFail = true;
                    failToast = "Không còn đủ 7 viên Ngọc Rồng (" + missing + ")!";
                } else if (!ACTIVE_SESSIONS.remove(p.playerId, sess)) {
                    return false;
                } else {
                    List<Integer> consumedIds = new ArrayList<>(7);
                    for (int id = BALL_MIN_ID; id <= BALL_MAX_ID; id++) {
                        if (!p.consumeItemFromBag(id, 1)) {
                            for (int prevId : consumedIds) p.addItemToBag(new PlayerAccount.ItemInst(prevId, 1));
                            dismissOnFail = true;
                            failToast = "Không còn đủ 7 viên Ngọc Rồng để thực hiện điều ước!";
                            break;
                        }
                        consumedIds.add(id);
                    }
                    if (failToast == null) {
                        switch (wishIdx) {
                            case 0:
                                p.gold = MailboxManager.safeAdd(p.gold, WISH_GOLD_AMOUNT);
                                toastMsg = "Điều ước thành công: +100.000.000 Vàng!";
                                worldNotice = p.name + " đã triệu hồi Rồng Thần và ước được Giàu có (+100.000.000 Vàng)!";
                                break;
                            case 1:
                                p.gem = MailboxManager.safeAdd(p.gem, WISH_GEM_AMOUNT);
                                toastMsg = "Điều ước thành công: +300 Ngọc!";
                                worldNotice = p.name + " đã triệu hồi Rồng Thần và ước được +300 Ngọc xanh!";
                                break;
                            case 2: {
                                int n1 = PetProfileGrowthService.rollSkillFromPool(PetProfileGrowthService.SLOT1_BEAM_POOL, p.pet.skillSlots[1][0]);
                                p.pet.skillSlots[1][0] = n1; p.pet.skillSlots[1][1] = 1;
                                String skInfo = skillName(n1);
                                if (p.pet.skillSlots[2][0] > 0) {
                                    int n2 = PetProfileGrowthService.rollSkillFromPool(PetProfileGrowthService.SLOT2_SPEC_POOL, p.pet.skillSlots[2][0]);
                                    p.pet.skillSlots[2][0] = n2; p.pet.skillSlots[2][1] = 1;
                                    skInfo += " & " + skillName(n2);
                                }
                                sendPet = true;
                                toastMsg = "Điều ước thành công: Đổi kỹ năng Đệ tử sang " + skInfo + "!";
                                worldNotice = p.name + " đã ước Rồng Thần đổi kỹ năng Đệ tử (" + skInfo + ")!";
                                break;
                            }
                            case 3:
                                grantBuff(p.playerId, 3, now); p.recalcStats(false);
                                toastMsg = "Điều ước thành công: +20% Sức đánh trong 60 phút!";
                                worldNotice = p.name + " đã nhận Sức mạnh Rồng Thần (+20% SĐ trong 60 phút)!";
                                break;
                            case 4:
                                grantBuff(p.playerId, 4, now); p.recalcStats(false);
                                toastMsg = "Điều ước thành công: +30% HP & KI tối đa trong 60 phút!";
                                worldNotice = p.name + " đã nhận Thể lực Rồng Thần (+30% HP & KI trong 60 phút)!";
                                break;
                            default:
                                grantBuff(p.playerId, 5, now); p.recalcStats(false);
                                toastMsg = "Điều ước thành công: +10% Chí mạng trong 60 phút!";
                                worldNotice = p.name + " đã nhận Chí mạng Rồng Thần (+10% CM trong 60 phút)!";
                                break;
                        }
                        COOLDOWN_UNTIL_MS.put(p.playerId, now + SUMMON_COOLDOWN_MS);
                        p.saveNow();
                    }
                }
            }
        }
        if (failToast != null) {
            if (dismissOnFail) broadcastDismiss(zoneOf(sess), p.playerId, sess.dragonType);
            PacketWriter.sendToast(p.conn, failToast);
            if (reopenMenu) openWishMenu(p);
            return false;
        }
        if (sendPet) PetZoneSyncService.sendPetFullInfo(p.conn, p);
        PacketWriter.sendBagItems(p.conn, p);
        PacketWriter.sendItemShortcuts(p.conn, p);
        PacketWriter.sendCurrencies(p.conn, p);
        PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
        PacketWriter.sendToast(p.conn, toastMsg);
        TlrServerMain.broadcastWorldNotice(worldNotice);
        broadcastDismiss(zoneOf(sess), p.playerId, sess.dragonType);
        return true;
    }

    private static int resolveWishIndex(String chosen) {
        for (int i = 0; i < 6; i++) if (WISH_OPTIONS[i].equals(chosen)) return i;
        return -1;
    }

    private static void grantBuff(int playerId, int wishIdx, long now) {
        ShenronBuff b = ACTIVE_BUFFS.computeIfAbsent(playerId, k -> new ShenronBuff());
        synchronized (b) {
            if (wishIdx == 3) b.atkUntilMs = now + WISH_BUFF_DURATION_MS;
            else if (wishIdx == 4) b.hpMpUntilMs = now + WISH_BUFF_DURATION_MS;
            else if (wishIdx == 5) b.critUntilMs = now + WISH_BUFF_DURATION_MS;
        }
    }

    public static void applyActiveBuffs(PlayerAccount p, PlayerAccount.EquipBonus eb) {
        applyActiveBuffs(p, eb, System.currentTimeMillis());
    }

    static void applyActiveBuffs(PlayerAccount p, PlayerAccount.EquipBonus eb, long now) {
        if (!FeatureFlags.ENABLE_SHENRON || p == null || eb == null) return;
        ShenronBuff b = ACTIVE_BUFFS.get(p.playerId);
        if (b == null) return;
        synchronized (b) {
            if (b.atkUntilMs > now) eb.pctAtk += 20;
            if (b.hpMpUntilMs > now) { eb.pctHp += 30; eb.pctMp += 30; }
            if (b.critUntilMs > now) eb.critTenths += 100;
        }
    }

    static void appendHudBuffs(PlayerAccount p, long now, List<int[]> entries) {
        if (!FeatureFlags.ENABLE_SHENRON || p == null) return;
        ShenronBuff b = ACTIVE_BUFFS.get(p.playerId);
        if (b == null) return;
        long maxUntil;
        synchronized (b) { maxUntil = b.maxUntilMs(); }
        if (maxUntil > now) entries.add(new int[]{SHENRON_BUFF_ICON_ID, (int) Math.min(Integer.MAX_VALUE, Math.max(500L, maxUntil - now))});
    }

    static long getHudSig(PlayerAccount p, long now) {
        if (!FeatureFlags.ENABLE_SHENRON || p == null) return 0L;
        ShenronBuff b = ACTIVE_BUFFS.get(p.playerId);
        if (b == null) return 0L;
        synchronized (b) {
            return (b.atkUntilMs > now ? b.atkUntilMs / 500L : 0L)
                ^ (b.hpMpUntilMs > now ? (b.hpMpUntilMs / 500L) * 31L : 0L)
                ^ (b.critUntilMs > now ? (b.critUntilMs / 500L) * 97L : 0L);
        }
    }

    public static void onPlayerLeaveMapOrDisconnect(PlayerAccount p) {
        if (p == null) return;
        ShenronSession sess = ACTIVE_SESSIONS.remove(p.playerId);
        if (sess != null) broadcastDismiss(zoneOf(sess), p.playerId, sess.dragonType);
    }

    public static void tick(long now) {
        if (!FeatureFlags.ENABLE_SHENRON) return;
        for (ShenronSession sess : new ArrayList<>(ACTIVE_SESSIONS.values())) {
            if (now >= sess.expiresAtMs && ACTIVE_SESSIONS.remove(sess.playerId, sess)) {
                broadcastDismiss(zoneOf(sess), sess.playerId, sess.dragonType);
                PlayerAccount pl = PlayerTradeExecutor.findOnlinePlayer(sess.playerId);
                if (pl != null && pl.conn != null && pl.conn.isConnected()) {
                    PacketWriter.sendToast(pl.conn, "Rồng Thần đã rời đi vì hết 60 giây chờ điều ước (Ngọc Rồng vẫn còn nguyên).");
                }
            }
        }
        for (Map.Entry<Integer, ShenronBuff> e : ACTIVE_BUFFS.entrySet()) {
            ShenronBuff b = e.getValue();
            boolean anyExpired = false, allEmpty;
            synchronized (b) {
                if (b.atkUntilMs > 0L && b.atkUntilMs <= now) { b.atkUntilMs = 0L; anyExpired = true; }
                if (b.hpMpUntilMs > 0L && b.hpMpUntilMs <= now) { b.hpMpUntilMs = 0L; anyExpired = true; }
                if (b.critUntilMs > 0L && b.critUntilMs <= now) { b.critUntilMs = 0L; anyExpired = true; }
                allEmpty = b.maxUntilMs() <= 0L;
            }
            if (allEmpty) ACTIVE_BUFFS.remove(e.getKey(), b);
            if (anyExpired) {
                PlayerAccount pl = PlayerTradeExecutor.findOnlinePlayer(e.getKey());
                if (pl != null) {
                    pl.recalcStats(false);
                    if (pl.conn != null && pl.conn.isConnected()) PacketWriter.sendFullMyPlayerRefresh(pl.conn, pl);
                }
            }
        }
    }

    public static void broadcastSummon(GameWorld.ZoneInstance z, PlayerAccount p, byte dragonType) {
        if (z != null && p != null) z.broadcast(24, out -> writeSummonPayload(out, p, dragonType));
    }

    public static void broadcastDismiss(GameWorld.ZoneInstance z, int playerId, byte dragonType) {
        if (z != null) z.broadcast(24, out -> writeDismissPayload(out, playerId, dragonType));
    }

    static void writeSummonPayload(DataOutputStream out, PlayerAccount p, byte dragonType) throws IOException {
        out.writeByte(0);
        out.writeByte(dragonType);
        out.writeByte(7);
        for (int id = BALL_MIN_ID; id <= BALL_MAX_ID; id++) {
            DataMain.ItemTemplateDef t = DataMain.ITEMS.get(id);
            out.writeInt(t != null ? t.iconId : 0);
        }
        DataMain.MapDef md = DataMain.MAPS.get(p.mapId);
        int visMapId = (md != null && md.visualMapId > 0) ? md.visualMapId : p.mapId;
        out.writeInt(p.playerId); out.writeInt(visMapId); out.writeInt(p.zoneId & 0xFF);
        out.writeFloat(p.x); out.writeFloat(p.y);
    }

    static void writeDismissPayload(DataOutputStream out, int playerId, byte dragonType) throws IOException {
        out.writeByte(1); out.writeByte(dragonType); out.writeInt(playerId);
    }

    private static GameWorld.ZoneInstance zoneOf(ShenronSession s) {
        return (GameWorld.ZONES != null && s != null) ? GameWorld.getZone(s.mapId, s.zoneId) : null;
    }

    private static String skillName(int sid) {
        DataMain.SkillTemplateDef st = DataMain.SKILLS.get(sid);
        return st != null ? st.name : ("#" + sid);
    }

    private static String formatRemain(long ms) {
        long sec = Math.max(1L, (ms + 999L) / 1000L);
        long m = sec / 60L, s = sec % 60L;
        return m > 0L ? (m + "p" + (s > 0L ? (s + "s") : "")) : (s + "s");
    }
}
