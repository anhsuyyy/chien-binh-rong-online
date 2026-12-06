package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

import static tlr.server.GameWorld.*;

/**
 * Quản lý Cửa Hàng NPC (2 Tab Cơ Bản: Trang bị 4 món & Vật phẩm) và Lệnh Chat Hỗ Trợ.
 */
public final class ShopManager {
    private ShopManager() {}

    public static void openClassShop(PlayerAccount p) {
        int planetPodId = WorldConfig.isXaydaClass(p.classId) ? 190 : (WorldConfig.isNamekClass(p.classId) ? 191 : 189);
        List<PlayerAccount.ItemInst> tabClassGear = new ArrayList<>();
        for (DataMain.ItemTemplateDef it : DataMain.ITEMS.values()) {
            if (it.classId == p.classId && it.type >= 1 && it.type <= 4) {
                tabClassGear.add(PlayerAccount.createStandardEquipItem(it.id));
            }
        }
        tabClassGear.sort(Comparator.comparingInt((PlayerAccount.ItemInst a) -> {
            DataMain.ItemTemplateDef d = DataMain.ITEMS.get(a.templateId);
            return d != null ? d.levelReq : 0;
        }).thenComparingInt(a -> {
            DataMain.ItemTemplateDef d = DataMain.ITEMS.get(a.templateId);
            return d != null ? d.type : 0;
        }));

        final int shopSeqId = 100 + (int) ((System.nanoTime() / 1000L) & 0x7FFF);
        if (FeatureFlags.STRICT_4_EQUIP_SLOTS) {
            List<PlayerAccount.ItemInst> tabBasicSupport = Arrays.asList(
                new PlayerAccount.ItemInst(planetPodId, 5),
                new PlayerAccount.ItemInst(192, 1),
                new PlayerAccount.ItemInst(193, 5),
                new PlayerAccount.ItemInst(195, 5),
                new PlayerAccount.ItemInst(197, 5),
                new PlayerAccount.ItemInst(200, 5),
                new PlayerAccount.ItemInst(207, 5),
                new PlayerAccount.ItemInst(235, 1)
            );
            PacketWriter.send(p.conn, 61, out -> {
                out.writeInt(shopSeqId);
                out.writeBoolean(true);
                out.writeByte(2);

                writeShopTab(out, "Trang bị", tabClassGear, 170);
                writeShopTab(out, "Vật phẩm", tabBasicSupport, 170);
            });
            return;
        }

        List<PlayerAccount.ItemInst> tabCostumes = new ArrayList<>();
        int[] costumeIds = new int[]{404, 405, 406, 407, 408, 152, 154, 155, 156, 157, 212, 253, 263, 303, 304, 455, 456};
        for (int cid : costumeIds) {
            if (DataMain.ITEMS.containsKey(cid)) tabCostumes.add(PlayerAccount.createStandardEquipItem(cid));
        }
        List<PlayerAccount.ItemInst> tabMountsAcc = new ArrayList<>();
        int[] mountAccIds = new int[]{213, 179, 217, 266, 272, 248, 249, 274, 309};
        for (int mid : mountAccIds) {
            if (DataMain.ITEMS.containsKey(mid)) tabMountsAcc.add(PlayerAccount.createStandardEquipItem(mid));
        }
        List<PlayerAccount.ItemInst> tabSupport = Arrays.asList(
            new PlayerAccount.ItemInst(planetPodId, 5),
            new PlayerAccount.ItemInst(192, 1),
            new PlayerAccount.ItemInst(193, 5),
            new PlayerAccount.ItemInst(195, 5),
            new PlayerAccount.ItemInst(197, 5),
            new PlayerAccount.ItemInst(200, 5),
            new PlayerAccount.ItemInst(224, 5),
            new PlayerAccount.ItemInst(373, 5),
            new PlayerAccount.ItemInst(374, 1),
            new PlayerAccount.ItemInst(207, 5)
        );

        PacketWriter.send(p.conn, 61, out -> {
            out.writeInt(shopSeqId);
            out.writeBoolean(true);
            out.writeByte(4);

            writeShopTab(out, "Trang bị", tabClassGear, 170);
            writeShopTab(out, "Cải trang", tabCostumes, 174);
            writeShopTab(out, "Thú cưỡi & Phụ kiện", tabMountsAcc, 174);
            writeShopTab(out, "Vật phẩm", tabSupport, 170);
        });
    }


    public static void openBabaForgeShop(PlayerAccount p) {
        List<PlayerAccount.ItemInst> tabForgeMats = Arrays.asList(
            new PlayerAccount.ItemInst(ForgeSystem.ITEM_REMOVE_CHARM, 1),   // #448 Gỡ đá khảm
            new PlayerAccount.ItemInst(ForgeSystem.ITEM_PROTECT_STONE, 1),  // #239 Đá bảo vệ
            new PlayerAccount.ItemInst(ForgeSystem.ITEM_AURORA_SHARD, 10),  // #101 Mảnh đá cực quang xanh
            new PlayerAccount.ItemInst(ForgeSystem.ITEM_AURORA_STONE, 1),   // #102 Đá cực quang xanh
            new PlayerAccount.ItemInst(145, 1), // Đá đỏ cấp 1 (+HP)
            new PlayerAccount.ItemInst(124, 1), // Đá xanh dương cấp 1 (+KI)
            new PlayerAccount.ItemInst(131, 1), // Đá vàng cấp 1 (+SD)
            new PlayerAccount.ItemInst(138, 1), // Đá cam cấp 1 (+ST Chí mạng)
            new PlayerAccount.ItemInst(117, 1)  // Đá xanh lá cấp 1 (+Chí mạng)
        );
        final int shopSeqId = 200 + (int) ((System.nanoTime() / 1000L) & 0x7FFF);
        PacketWriter.send(p.conn, 61, out -> {
            out.writeInt(shopSeqId);
            out.writeBoolean(true);
            out.writeByte(1);
            writeShopTab(out, "Nguyên liệu Đá", tabForgeMats, 170);
        });
    }

    public static void openGuruSoulShop(PlayerAccount p) {
        List<PlayerAccount.ItemInst> tabSouls = Arrays.asList(
            new PlayerAccount.ItemInst(ForgeSystem.SOUL_EXP_GOLD, 1),
            new PlayerAccount.ItemInst(ForgeSystem.SOUL_HP, 1),
            new PlayerAccount.ItemInst(ForgeSystem.SOUL_KI, 1),
            new PlayerAccount.ItemInst(ForgeSystem.SOUL_LEECH, 1),
            new PlayerAccount.ItemInst(ForgeSystem.SOUL_DODGE, 1),
            new PlayerAccount.ItemInst(ForgeSystem.SOUL_REFLECT, 1),
            new PlayerAccount.ItemInst(ForgeSystem.SOUL_DMG, 1)
        );
        final int shopSeqId = 250 + (int) ((System.nanoTime() / 1000L) & 0x7FFF);
        PacketWriter.send(p.conn, 61, out -> {
            out.writeInt(shopSeqId);
            out.writeBoolean(true);
            out.writeByte(1);
            writeShopTab(out, "Linh Hồn Rồng", tabSouls, 174);
        });
    }

    private static int getItemShopPrice(int templateId, int currencyTplId) {
        if (currencyTplId == 174) {
            if (templateId >= 103 && templateId <= 109) return 150;
            return 50;
        }
        if (templateId == ForgeSystem.ITEM_REMOVE_CHARM) return 500_000;
        if (templateId == ForgeSystem.ITEM_PROTECT_STONE) return 3_000_000;
        if (templateId == ForgeSystem.ITEM_AURORA_SHARD) return 25_000;
        if (templateId == ForgeSystem.ITEM_AURORA_STONE) return 300_000;
        if (ForgeSystem.getStoneColor(templateId) >= 0 && ForgeSystem.getStoneLevel(templateId) == 1) return 250_000;
        if (templateId == 189 || templateId == 190 || templateId == 191 || templateId == 224 || templateId == 373 || templateId == 193) return 1_000;
        if (templateId == 192) return 50_000;
        if (templateId == 374) return 500_000;
        if (templateId == 207) return 5_000;
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(templateId);
        if (tpl == null) return 2_000;
        if (tpl.levelReq >= 50) return 500_000;
        if (tpl.levelReq >= 30) return 150_000;
        if (tpl.levelReq >= 20) return 50_000;
        if (tpl.levelReq >= 10) return 15_000;
        return 3_000;
    }

    private static void writeShopTab(java.io.DataOutputStream out, String title, List<PlayerAccount.ItemInst> items, int currencyTplId) throws IOException {
        out.writeUTF(title);
        out.writeByte(items.size());
        for (PlayerAccount.ItemInst it : items) {
            int price = getItemShopPrice(it.templateId, currencyTplId);
            out.writeInt(price);
            out.writeInt(price);
            out.writeBoolean(false);
            out.writeInt(currencyTplId);
            PacketWriter.writeItem(out, it);
        }
    }

    public static void handleShopBuy(PlayerAccount p, int tabIndex, int itemTemplateId, int quantity) {
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(itemTemplateId);
        if (tpl == null) return;
        int qty = Math.max(1, quantity);
        boolean gemTab = (tabIndex == 1 || tabIndex == 2) || (itemTemplateId >= 103 && itemTemplateId <= 109);
        long unitPrice = getItemShopPrice(itemTemplateId, gemTab ? 174 : 170);
        long total = unitPrice * qty;
        if (gemTab) {
            if (p.gem < total) { PacketWriter.sendToast(p.conn, "Không đủ Ngọc!"); return; }
            p.gem -= total;
        } else {
            if (p.gold < total) { PacketWriter.sendToast(p.conn, "Không đủ Vàng!"); return; }
            p.gold -= total;
        }
        PlayerAccount.ItemInst bought = (tpl.type >= 1 && tpl.type <= 6 || tpl.type == 17)
            ? PlayerAccount.createStandardEquipItem(itemTemplateId)
            : new PlayerAccount.ItemInst(itemTemplateId, qty);
        if (p.addItemToBag(bought) < 0) {
            PacketWriter.sendToast(p.conn, "Hành trang đã đầy!");
            return;
        }
        PacketWriter.sendCurrencies(p.conn, p);
        PacketWriter.sendBagItems(p.conn, p);
        PacketWriter.sendItemShortcuts(p.conn, p);
        PacketWriter.sendToast(p.conn, "Đã mua " + tpl.name + "!");
        QuestManager.incrementDaily(p, 3, 1);
        p.save();
    }

    public static boolean handleChatCommand(PlayerAccount p, String msg) {
        if (msg == null || (!msg.startsWith("/") && !msg.startsWith("!"))) return false;
        String[] parts = msg.substring(1).trim().split("\\s+");
        String cmd = parts[0].toLowerCase(Locale.ROOT);
        try {
            switch (cmd) {
                case "help":
                    PacketWriter.sendToast(p.conn, "Lệnh test: /boss [1..24], /reload, /lvskill <1..7>, /cd, /hs, /map <1..71>, /lv <1..150>, /vang, /ngoc");
                    return true;
                case "boss": {
                    int targetBid = parts.length >= 2 ? Math.max(1, Math.min(WorldConfig.WORLD_BOSSES.size(), Integer.parseInt(parts[1]))) : 12; // Default #12 Tiểu đội Ginyu (2-phase)!
                    BossAiManager.BossRuntime rt = BossAiManager.getRuntimeByWorldBossId(targetBid);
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
                    TlrServerMain.reloadServerResourcesAndData("Đã quét lại Server/resources [" + ResourceSyncService.getGlobalHash().substring(0, 6) + "] & dữ liệu kỹ năng!");
                    return true;
                case "lvskill":
                case "skilllv": {
                    int targetLv = parts.length >= 2 ? Math.max(1, Math.min(7, Integer.parseInt(parts[1]))) : 7;
                    if (p.level < 60) p.level = 60;
                    p.skills.clear();
                    int sIdx = 0;
                    for (int sid : WorldConfig.defaultSkillsForClass(p.classId)) {
                        DataMain.SkillTemplateDef st = DataMain.SKILLS.get(sid);
                        if (st != null) {
                            int clamped = Math.min(st.maxLevel(), targetLv);
                            p.skills.put(sid, clamped);
                        }
                    }
                    int[] defBar = WorldConfig.defaultShortcutsForClass(p.classId);
                    for (int i = 0; i < 7; i++) {
                        p.skillShortcuts[i] = (i < defBar.length) ? defBar[i] : -1;
                    }
                    p.lastSkillUseMs.clear();
                    p.skillLockUntilMs = 0L;
                    boolean hasBean = false;
                    for (PlayerAccount.ItemInst bi : p.bagItems) {
                        if (bi != null && bi.templateId >= 193 && bi.templateId <= 200) { hasBean = true; break; }
                    }
                    if (!hasBean) {
                        p.addItemToBag(new PlayerAccount.ItemInst(198, 50)); // 50 Đậu thần cấp 6 để test hồi sinh!
                        PacketWriter.sendBagItems(p.conn, p);
                    }
                    p.recalcStats(true);
                    PacketWriter.sendForceSkillListRebuild(p.conn, p);
                    PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
                    PacketWriter.sendToast(p.conn, "Đã chuyển toàn bộ kỹ năng sang Cấp " + targetLv + " & xóa hồi chiêu!");
                    p.save();
                    return true;
                }
                case "cd": {
                    p.lastSkillUseMs.clear();
                    p.skillLockUntilMs = 0L;
                    p.hp = p.maxHp;
                    p.mp = p.maxMp;
                    PacketWriter.sendForceSkillListRebuild(p.conn, p);
                    PacketWriter.sendHpMpUpdate(p.conn, p);
                    PacketWriter.sendToast(p.conn, "Đã xóa toàn bộ thời gian hồi chiêu & hồi đầy HP/KI!");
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
                    PacketWriter.sendToast(p.conn, "Đã hồi sinh đầy HP & KI!");
                    return true;
                }
                case "nv":
                case "quest":
                    if (parts.length >= 2) {
                        p.mainQuestId = Math.max(1, Math.min(39, Integer.parseInt(parts[1])));
                        p.mainQuestStep = parts.length >= 3 ? Math.max(1, Integer.parseInt(parts[2])) : 1;
                        p.mainQuestProgress = 0;
                        PacketWriter.sendMainQuest(p.conn, p);
                        PacketWriter.sendToast(p.conn, "Đã chuyển sang Nhiệm vụ #" + p.mainQuestId + " (Bước " + p.mainQuestStep + ")");
                        p.save();
                    }
                    return true;
                case "tau":
                case "tram":
                    NpcTravelManager.openSpaceshipMenu(p);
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
                            PlayerAccount.ItemInst inst = (tpl.type >= 1 && tpl.type <= 6 || tpl.type == 17)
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
                    PetManager.grantOrReplaceDisciple(p, false, false);
                    return true;
                case "detuuutu":
                case "petelite":
                    PetManager.grantOrReplaceDisciple(p, true, false);
                    return true;
                case "maxskill":
                    p.skills.clear();
                    int idx = 0;
                    for (int sid : WorldConfig.defaultSkillsForClass(p.classId)) {
                        DataMain.SkillTemplateDef st = DataMain.SKILLS.get(sid);
                        if (st != null) p.skills.put(sid, st.maxLevel());
                        if (idx < 7) p.skillShortcuts[idx++] = sid;
                    }
                    PacketWriter.sendForceSkillListRebuild(p.conn, p);
                    PacketWriter.sendToast(p.conn, "Đã nâng tối đa toàn bộ kỹ năng!");
                    p.save();
                    return true;
            }
        } catch (Exception ignored) {}
        return false;
    }
}
