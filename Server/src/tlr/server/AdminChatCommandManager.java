package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

import static tlr.server.GameWorld.*;
import static tlr.server.CombatDamageEngine.*;

/**
 * Quản lý Các Lệnh Chat Hỗ Trợ / Kiểm Thử (/hs, /lv, /vang, /ngoc, /map, /lvskill, /cd...).
 */
public final class AdminChatCommandManager {
    private static final Set<String> ADMIN_COMMANDS = Set.of(
        "help", "boss", "reload", "res", "lvskill", "skilllv", "cd", "hs", "revive",
        "nv", "quest", "tau", "tram", "map", "lv", "level", "vang", "gold", "ngoc", "gem",
        "item", "detu", "pet", "detuuutu", "petelite", "maxskill", "mailtest", "nap",
        "dtreset", "rsdragon", "nrsd", "arenareset", "chotbxh"
    );

    private AdminChatCommandManager() {}

    public static boolean handleChatCommand(PlayerAccount p, String msg) {
        if (p == null || msg == null || (!msg.startsWith("/") && !msg.startsWith("!"))) return false;
        String body = msg.substring(1).trim();
        if (body.isEmpty()) return false;
        String[] parts = body.split("\\s+");
        String cmd = parts[0].toLowerCase(Locale.ROOT);
        if (!ADMIN_COMMANDS.contains(cmd)) return false;
        if (!SurvivalPkGuardHelper.isAuthorizedAdmin(p)) {
            if (p.conn != null) PacketWriter.sendToast(p.conn, "Bạn không có quyền sử dụng lệnh quản trị!");
            return true;
        }
        try {
            switch (cmd) {
                case "help":
                    PacketWriter.sendToast(p.conn, "Lệnh test: /boss [1.." + WorldConfig.WORLD_BOSSES.size() + " | tên], /reload, /lvskill <1..7>, /cd, /hs, /map <1..75>, /lv <1..80>, /vang, /ngoc, /chotbxh");
                    return true;
                case "boss": {
                    if (!FeatureFlags.ENABLE_WORLD_BOSSES) {
                        PacketWriter.sendToast(p.conn, "Hệ thống Boss Thế Giới đang tạm tắt (ENABLE_WORLD_BOSSES=false).");
                        return true;
                    }
                    WorldConfig.WorldBossSpec spec = null;
                    if (parts.length < 2) {
                        for (WorldConfig.WorldBossSpec bs : WorldConfig.WORLD_BOSSES) {
                            if (bs.id == 12) { spec = bs; break; }
                        }
                    } else {
                        String arg = body.substring(parts[0].length()).trim();
                        try {
                            int targetBid = Integer.parseInt(parts[1]);
                            for (WorldConfig.WorldBossSpec bs : WorldConfig.WORLD_BOSSES) {
                                if (bs.id == targetBid) { spec = bs; break; }
                            }
                        } catch (NumberFormatException ignored) {
                            String q = arg.toLowerCase(Locale.ROOT);
                            for (WorldConfig.WorldBossSpec bs : WorldConfig.WORLD_BOSSES) {
                                if (bs.displayName != null && bs.displayName.toLowerCase(Locale.ROOT).contains(q)) {
                                    spec = bs;
                                    break;
                                }
                            }
                        }
                    }
                    if (spec == null) {
                        PacketWriter.sendToast(p.conn, "Không tìm thấy Boss! Dùng /boss [1.." + WorldConfig.WORLD_BOSSES.size() + " | tên Boss].");
                        return true;
                    }
                    if (!BossRuntime.isWorldBossSpecEnabled(spec)) {
                        String reason = BossRuntime.isBrolyBossSpec(spec)
                            ? "nhóm Broly đang tạm khóa (ENABLE_BROLY_BOSSES=false)"
                            : (BossRuntime.isBlackStarBossSpec(spec)
                                ? "nhóm Ngọc Rồng Sao Đen đang tạm khóa (ENABLE_BLACK_STAR_BOSSES=false)"
                                : "đang bị khóa cấu hình");
                        PacketWriter.sendToast(p.conn, "Boss " + spec.displayName + " chưa mở: " + reason + "!");
                        return true;
                    }
                    BossAiManager.BossRuntime rt = BossAiManager.getRuntimeByWorldBossId(spec.id);
                    if (rt != null) {
                        BossAiManager.forceSpawnNow(rt);
                        DataMain.MapDef md = DataMain.MAPS.get(rt.mob.bossMapId);
                        if (md != null) {
                            float px = Math.max(180f, Math.min(md.pixelW - 180f, rt.mob.x - 240f));
                            joinZoneAndSendMap(p, rt.mob.bossMapId, rt.mob.bossZoneId, px, md.findGroundY(px) + 68f, false);
                            PacketWriter.sendToast(p.conn, "Đã dịch chuyển tới Boss " + rt.mob.bossDisplayName + " (" + md.name + " - Khu " + rt.mob.bossZoneId + ")!");
                        }
                    }
                    return true;
                }
                case "reload":
                case "res":
                    TlrServerMain.reloadServerResourcesAndData("Đã quét lại Server/resources [" + ResourceSyncService.getGlobalHash().substring(0, 6) + "] và dữ liệu kỹ năng!");
                    return true;
                case "lvskill":
                case "skilllv": {
                    int targetLv = parts.length >= 2 ? Math.max(1, Math.min(7, Integer.parseInt(parts[1]))) : 7;
                    if (p.level < 60) p.level = 60;
                    synchronized (p.skills) {
                        p.skills.clear();
                        for (int sid : WorldConfig.defaultSkillsForClass(p.classId)) {
                            DataMain.SkillTemplateDef st = DataMain.SKILLS.get(sid);
                            if (st != null) {
                                int clamped = Math.min(st.maxLevel(), targetLv);
                                p.skills.put(sid, clamped);
                            }
                        }
                    }
                    int[] defBar = WorldConfig.defaultShortcutsForClass(p.classId);
                    for (int i = 0; i < 7; i++) {
                        p.skillShortcuts[i] = (i < defBar.length) ? defBar[i] : -1;
                    }
                    p.lastSkillUseMs.clear();
                    p.skillLockUntilMs = 0L;
                    p.chargingBigSkillUntilMs = 0L;
                    boolean hasBean = false;
                    for (PlayerAccount.ItemInst bi : p.bagItems) {
                        if (bi != null && bi.templateId >= 193 && bi.templateId <= 200) { hasBean = true; break; }
                    }
                    if (!hasBean) {
                        p.addItemToBag(new PlayerAccount.ItemInst(198, 50)); // 50 Đậu thần cấp 6 để test hồi sinh!
                        PacketWriter.sendBagItems(p.conn, p);
                    }
                    p.recalcStats(true);
                    p.ensureNroStatsMigrated();
                    PacketWriter.sendForceSkillListRebuild(p.conn, p);
                    PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
                    PacketWriter.sendToast(p.conn, "Đã chuyển toàn bộ kỹ năng sang Cấp " + targetLv + " và xóa hồi chiêu!");
                    p.save();
                    return true;
                }
                case "cd": {
                    p.lastSkillUseMs.clear();
                    p.skillLockUntilMs = 0L;
                    p.chargingBigSkillUntilMs = 0L;
                    p.hp = p.maxHp;
                    p.mp = p.maxMp;
                    PacketWriter.sendForceSkillListRebuild(p.conn, p);
                    PacketWriter.sendHpMpUpdate(p.conn, p);
                    PacketWriter.sendToast(p.conn, "Đã xóa toàn bộ thời gian hồi chiêu và hồi đầy HP, KI!");
                    return true;
                }
                case "hs":
                case "revive": {
                    boolean dead = (p.hp <= 0);
                    ZoneInstance zRev = getZone(p.mapId, p.zoneId);
                    ensureHumanFormOnRevive(zRev, p);
                    p.hp = p.maxHp;
                    p.mp = p.maxMp;
                    PacketWriter.sendHpMpUpdate(p.conn, p);
                    if (dead) {
                        PacketWriter.send(p.conn, 30, out -> out.writeByte(0));
                        zRev.broadcast(17, out -> {
                            out.writeByte(1);
                            out.writeInt(p.playerId);
                        });
                    }
                    PacketWriter.sendToast(p.conn, "Đã hồi sinh đầy HP và KI!");
                    return true;
                }
                case "nv":
                case "quest":
                    if (parts.length >= 2) {
                        p.mainQuestId = Math.max(1, Math.min(43, Integer.parseInt(parts[1])));
                        p.mainQuestStep = parts.length >= 3 ? Math.max(1, Integer.parseInt(parts[2])) : 1;
                        p.mainQuestProgress = 0;
                        PacketWriter.sendMainQuest(p.conn, p);
                        PacketWriter.sendToast(p.conn, "Đã chuyển sang Nhiệm vụ #" + p.mainQuestId + " (Bước " + p.mainQuestStep + ")");
                        p.save();
                    }
                    return true;
                case "tau":
                case "tram":
                    SpaceportCapsuleManager.openSpaceshipMenu(p);
                    return true;
                case "map":
                    if (parts.length >= 2) {
                        int mid = Integer.parseInt(parts[1]);
                        DataMain.MapDef md = DataMain.MAPS.get(mid);
                        if (md != null) {
                            float sx = Math.min(400f, md.pixelW * 0.35f);
                            joinZoneAndSendMap(p, mid, (byte) 0, sx, md.findGroundY(sx) + 68f, false);
                        } else PacketWriter.sendToast(p.conn, "Không tìm thấy map #" + mid);
                    }
                    return true;
                case "lv":
                case "level":
                    if (parts.length >= 2) {
                        p.level = Math.max(1, Math.min(80, Integer.parseInt(parts[1])));
                        p.exp = 0L;
                        p.recalcStats(true);
                        PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
                        PacketWriter.sendToast(p.conn, "Đã đặt Cấp độ = " + p.level + "/80 (Điểm tự do còn lại: " + p.getFreeStatPoints() + ")!");
                        p.save();
                    }
                    return true;
                case "vang":
                case "gold":
                    p.gold += 10_000_000L;
                    PacketWriter.sendCurrencies(p.conn, p);
                    PacketWriter.sendToast(p.conn, "+10.000.000 Vàng!");
                    p.save();
                    return true;
                case "ngoc":
                case "gem":
                    p.gem += 10_000L;
                    PacketWriter.sendCurrencies(p.conn, p);
                    PacketWriter.sendToast(p.conn, "+10.000 Ngọc!");
                    p.save();
                    return true;
                case "item":
                    if (parts.length >= 2) {
                        int id = Integer.parseInt(parts[1]);
                        int q = parts.length >= 3 ? Integer.parseInt(parts[2]) : 1;
                        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(id);
                        if (tpl != null) {
                            PlayerAccount.ItemInst inst = (tpl.type >= 1 && tpl.type <= 6 || tpl.type == 17 || tpl.type == 27)
                                ? PlayerAccount.createStandardEquipItem(id)
                                : new PlayerAccount.ItemInst(id, q);
                            p.addItemToBag(inst);
                            PacketWriter.sendBagItems(p.conn, p);
                            PacketWriter.sendToast(p.conn, "Nhận: " + tpl.name);
                            p.save();
                        }
                    }
                    return true;
                case "detu":
                case "pet":
                    if (!FeatureFlags.ENABLE_PETS) {
                        PacketWriter.sendToast(p.conn, "Hệ thống Đệ tử đang tạm tắt (ENABLE_PETS=false).");
                        return true;
                    }
                    PetManager.grantOrReplaceDisciple(p, false, false);
                    return true;
                case "detuuutu":
                case "petelite":
                    if (!FeatureFlags.ENABLE_PETS) {
                        PacketWriter.sendToast(p.conn, "Hệ thống Đệ tử đang tạm tắt (ENABLE_PETS=false).");
                        return true;
                    }
                    PetManager.grantOrReplaceDisciple(p, true, false);
                    return true;
                case "maxskill":
                    synchronized (p.skills) {
                        p.skills.clear();
                        int idx = 0;
                        for (int sid : WorldConfig.defaultSkillsForClass(p.classId)) {
                            DataMain.SkillTemplateDef st = DataMain.SKILLS.get(sid);
                            if (st != null) p.skills.put(sid, st.maxLevel());
                            if (idx < 7) p.skillShortcuts[idx++] = sid;
                        }
                    }
                    p.ensureNroStatsMigrated();
                    PacketWriter.sendForceSkillListRebuild(p.conn, p);
                    PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
                    PacketWriter.sendToast(p.conn, "Đã nâng tối đa toàn bộ kỹ năng!");
                    p.save();
                    return true;
                case "mailtest":
                    if (!FeatureFlags.ENABLE_MAILBOX) {
                        PacketWriter.sendToast(p.conn, "Hệ thống Hòm thư đang tạm tắt.");
                        return true;
                    }
                    PlayerAccount.ItemInst bh = new PlayerAccount.ItemInst(317, 2);
                    bh.locked = true;
                    MailboxManager.sendSystemMail(p.playerId, "Thư Thử Nghiệm",
                        "Chào " + p.name + "! Đây là thư kiểm thử từ Hệ thống.",
                        List.of(new PlayerAccount.ItemInst(170, 500_000), new PlayerAccount.ItemInst(174, 25), bh));
                    return true;
                case "nap":
                    if (!FeatureFlags.ENABLE_WELFARE) {
                        PacketWriter.sendToast(p.conn, "Hệ thống Phúc lợi đang tạm tắt.");
                        return true;
                    }
                    long vnd = parts.length >= 2 ? Math.max(1L, Long.parseLong(parts[1])) : 50_000L;
                    WelfareManager.addRechargeVnd(p, vnd);
                    PacketWriter.sendToast(p.conn, "Đã cộng +" + InGameRankingManager.formatVnNumber(vnd) + "đ vào Mốc nạp!");
                    return true;
                case "dtreset":
                    if (FeatureFlags.ENABLE_DOANH_TRAI) {
                        DoanhTraiDailyStore.resetForClanAndPlayer(p.clanId, p.playerId);
                        PacketWriter.sendToast(p.conn, "Đã đặt lại lượt Phó bản Doanh Trại hôm nay!");
                    }
                    return true;
                case "rsdragon":
                    if (!FeatureFlags.ENABLE_SHENRON) { PacketWriter.sendToast(p.conn, "Hệ thống Rồng Thần đang tạm tắt!"); return true; }
                    DragonShenronManager.resetCooldown(p);
                    if (parts.length >= 2 && "give".equalsIgnoreCase(parts[1])) {
                        for (int id = DragonShenronManager.BALL_MIN_ID; id <= DragonShenronManager.BALL_MAX_ID; id++) p.addItemToBag(new PlayerAccount.ItemInst(id, 1));
                        PacketWriter.sendBagItems(p.conn, p); PacketWriter.sendItemShortcuts(p.conn, p); p.save();
                        PacketWriter.sendToast(p.conn, "Đã xóa cooldown Rồng Thần & tặng đủ 7 viên Ngọc Rồng (1→7 sao)!");
                    } else PacketWriter.sendToast(p.conn, "Đã xóa hồi chiêu gọi Rồng Thần!");
                    return true;
                case "nrsd":
                    if (!FeatureFlags.ENABLE_BLACK_STAR_EVENT) { PacketWriter.sendToast(p.conn, "Sự kiện Ngọc Rồng Sao Đen đang tạm tắt!"); return true; }
                    String subNrsd = parts.length >= 2 ? parts[1].toLowerCase(Locale.ROOT) : "status";
                    if ("start".equals(subNrsd)) BlackStarEventManager.adminStartEvent(p);
                    else if ("stop".equals(subNrsd)) BlackStarEventManager.adminStopEvent(p);
                    else BlackStarEventManager.adminSendStatus(p);
                    return true;
                case "arenareset":
                    if (!FeatureFlags.ENABLE_MARTIAL_ARTS_ARENA) { PacketWriter.sendToast(p.conn, "Đại Hội Võ Thuật đang tạm tắt!"); return true; }
                    MartialArtsArenaManager.resetDailyForPlayer(p.playerId);
                    PacketWriter.sendToast(p.conn, "Đã đặt lại tiến độ Đại Hội Võ Thuật hôm nay!");
                    return true;
                case "chotbxh":
                    RankingTitleRewardManager.handleAdminForcePayout(p);
                    return true;
            }
        } catch (Exception ignored) {}
        return false;
    }
}
