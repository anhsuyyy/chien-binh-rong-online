package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.util.Locale;

/**
 * Quản lý Cây Đậu Thần 8 Cấp (NPC #20/#21/#22), Đậu Thần (#193..#200, CD 5s) & Hạn mức 20 Túi / 20 Rương.
 */
public final class MagicTreeManager {
    public static final int MIN_LEVEL = 1, MAX_LEVEL = 8, BEAN_TEMPLATE_BASE = 192;
    public static final int MAX_BEANS_IN_BAG = 20, MAX_BEANS_IN_BOX = 20;
    public static final long BEAN_COOLDOWN_MS = 5_000L;

    public static final int[] MAX_PEAS = {5, 6, 7, 8, 9, 10, 11, 12};
    public static final int[] MS_PER_PEA = {60_000, 90_000, 120_000, 180_000, 240_000, 300_000, 360_000, 420_000};
    public static final long[] UPGRADE_GOLD_COST = {20_000L, 100_000L, 300_000L, 1_000_000L, 3_000_000L, 8_000_000L, 20_000_000L};
    public static final long[] UPGRADE_DURATION_MS = {
        10L * 60_000L, 30L * 60_000L, 60L * 60_000L, 180L * 60_000L, 360L * 60_000L, 720L * 60_000L, 1440L * 60_000L
    };
    public static final int[] UPGRADE_FAST_GEM_COST = {5, 15, 30, 60, 100, 180, 300};
    public static final long[] BEAN_HEAL_HP_MP = {200L, 500L, 1_500L, 4_000L, 10_000L, 25_000L, 60_000L, 150_000L};
    public static final int[] BEAN_STAMINA_PCT = {20, 30, 40, 50, 65, 80, 90, 100};

    private MagicTreeManager() {}

    public static boolean isHomeMagicTreeMap(int mapId) { return mapId == 1 || mapId == 6 || mapId == 11; }
    public static int clampLevel(int level) { return Math.max(MIN_LEVEL, Math.min(MAX_LEVEL, level)); }
    public static int getLevel(PlayerAccount p) { return p == null ? MIN_LEVEL : clampLevel(p.magicTreeLevel); }
    public static int getMaxPeas(int level) { return MAX_PEAS[clampLevel(level) - 1]; }
    public static int getMsPerPea(int level) { return MS_PER_PEA[clampLevel(level) - 1]; }
    public static int getBeanTemplateId(int level) { return BEAN_TEMPLATE_BASE + clampLevel(level); }
    public static long getBeanHealAmount(int templateId) { return BEAN_HEAL_HP_MP[Math.max(0, Math.min(7, templateId - 193))]; }
    public static int getBeanStaminaPct(int templateId) { return BEAN_STAMINA_PCT[Math.max(0, Math.min(7, templateId - 193))]; }

    public static boolean isBeanTemplate(int templateId) {
        if (templateId >= 193 && templateId <= 200) return true;
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(templateId);
        return tpl != null && tpl.type == 14;
    }

    public static int countBeans(PlayerAccount.ItemInst[] arr) {
        if (arr == null) return 0;
        long total = 0L;
        for (PlayerAccount.ItemInst it : arr) {
            if (it != null && it.quantity > 0 && isBeanTemplate(it.templateId)) total += it.quantity;
        }
        return total >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) total;
    }

    public static boolean tryAddBeansToArray(PlayerAccount.ItemInst[] arr, int templateId, int qty) {
        if (arr == null || templateId <= 0 || qty <= 0) return false;
        for (PlayerAccount.ItemInst cur : arr) {
            if (cur != null && cur.templateId == templateId && !cur.locked && (long) cur.quantity + qty <= Integer.MAX_VALUE) {
                cur.quantity += qty;
                return true;
            }
        }
        for (int i = 0; i < arr.length; i++) {
            if (arr[i] == null) { arr[i] = new PlayerAccount.ItemInst(templateId, qty); return true; }
        }
        return false;
    }

    public static boolean refreshUpgradeState(PlayerAccount p, long now) {
        if (p == null) return false;
        boolean completed = false;
        synchronized (p) {
            p.magicTreeLevel = clampLevel(p.magicTreeLevel);
            if (p.magicTreeUpgradeEndMs > 0L && now >= p.magicTreeUpgradeEndMs) {
                p.magicTreeLevel = Math.min(MAX_LEVEL, p.magicTreeLevel + 1);
                p.magicTreeUpgradeStartMs = 0L;
                p.magicTreeUpgradeEndMs = 0L;
                p.magicTreeLastHarvestMs = now - (long) getMaxPeas(p.magicTreeLevel) * getMsPerPea(p.magicTreeLevel);
                completed = true;
            } else if (p.magicTreeLevel >= MAX_LEVEL && (p.magicTreeUpgradeEndMs > 0L || p.magicTreeUpgradeStartMs > 0L)) {
                p.magicTreeUpgradeStartMs = 0L;
                p.magicTreeUpgradeEndMs = 0L;
            }
        }
        if (completed) p.save();
        return completed;
    }

    public static int getReadyPeas(PlayerAccount p, long now) {
        if (p == null) return 0;
        int lv = getLevel(p), maxPeas = getMaxPeas(lv), msPerPea = getMsPerPea(lv);
        if (p.magicTreeLastHarvestMs <= 0L) return maxPeas;
        if (p.magicTreeLastHarvestMs > now) p.magicTreeLastHarvestMs = now;
        return (int) Math.min(maxPeas, Math.max(0L, now - p.magicTreeLastHarvestMs) / msPerPea);
    }

    public static void sendMagicTreeInfo(Connection conn, PlayerAccount p, int npcTemplateId) {
        if (p == null || conn == null || !isHomeMagicTreeMap(p.mapId)) return;
        long now = System.currentTimeMillis();
        refreshUpgradeState(p, now);
        final int msPerPea, maxPeas;
        final long lastHarvestMs, upStart, upDur;
        final boolean isUpgrading;
        synchronized (p) {
            int lv = getLevel(p);
            maxPeas = getMaxPeas(lv);
            msPerPea = getMsPerPea(lv);
            if (p.magicTreeLastHarvestMs <= 0L) p.magicTreeLastHarvestMs = now - (long) maxPeas * msPerPea;
            else if (p.magicTreeLastHarvestMs > now) p.magicTreeLastHarvestMs = now;
            lastHarvestMs = Math.min(now, p.magicTreeLastHarvestMs);
            isUpgrading = p.magicTreeUpgradeEndMs > now && lv < MAX_LEVEL;
            upStart = isUpgrading ? (p.magicTreeUpgradeStartMs > 0L ? p.magicTreeUpgradeStartMs : now) : 0L;
            upDur = isUpgrading ? Math.max(0L, p.magicTreeUpgradeEndMs - upStart) : 0L;
        }
        PacketWriter.send(conn, 64, out -> {
            out.writeInt(npcTemplateId); out.writeUTF("");
            out.writeInt(msPerPea); out.writeInt(maxPeas);
            out.writeLong(lastHarvestMs); out.writeBoolean(isUpgrading);
            out.writeLong(upStart); out.writeLong(upDur);
        });
    }

    public static void openTreeMenu(PlayerAccount p, int npcId, String portraitStr) {
        if (p == null) return;
        if (!isHomeMagicTreeMap(p.mapId)) {
            PacketWriter.sendToast(p.conn, "Hãy về nhà để sử dụng Cây đậu thần!");
            return;
        }
        long now = System.currentTimeMillis();
        if (refreshUpgradeState(p, now)) sendMagicTreeInfo(p.conn, p, npcId);
        int lv = getLevel(p);
        if (p.magicTreeUpgradeEndMs > now && lv < MAX_LEVEL) {
            int gemCost = UPGRADE_FAST_GEM_COST[lv - 1];
            String msg = "Cây đậu thần Cấp " + lv + " đang nâng cấp lên Cấp " + (lv + 1)
                + " (còn " + LevelCapManager.formatRemainDuration(p.magicTreeUpgradeEndMs - now) + ").\n"
                + "Nếu hủy nâng cấp sẽ hoàn trả 50% Vàng đã đóng.";
            NpcDialogueManager.openNpcMenu(p, npcId, portraitStr, "Đậu thần", msg,
                new String[]{"Nâng nhanh (" + gemCost + " Ngọc)", "Hủy nâng cấp", "Đóng"});
            return;
        }
        int maxPeas = getMaxPeas(lv), msPerPea = getMsPerPea(lv), ready = getReadyPeas(p, now), beanId = getBeanTemplateId(lv);
        String msg = "Cây đậu thần Cấp " + lv + "/" + MAX_LEVEL + " (" + ready + "/" + maxPeas
            + " hạt Đậu cấp " + lv + ", +" + formatDots(getBeanHealAmount(beanId)) + " HP/KI, +"
            + getBeanStaminaPct(beanId) + "% TL, " + (msPerPea / 60_000) + "p/hạt).";
        if (lv >= MAX_LEVEL) {
            NpcDialogueManager.openNpcMenu(p, npcId, portraitStr, "Đậu thần", msg + "\nCây đậu đã đạt cấp tối đa!", new String[]{"Thu hoạch", "Đóng"});
            return;
        }
        int nextLv = lv + 1;
        msg += "\nNâng cấp lên Cấp " + nextLv + ": " + formatDots(UPGRADE_GOLD_COST[lv - 1]) + " Vàng ("
            + LevelCapManager.formatRemainDuration(UPGRADE_DURATION_MS[lv - 1]) + ").";
        NpcDialogueManager.openNpcMenu(p, npcId, portraitStr, "Đậu thần", msg,
            new String[]{"Thu hoạch", "Nâng cấp (Cấp " + lv + "→" + nextLv + ")", "Đóng"});
    }

    public static void handleTreeMenuChoice(PlayerAccount p, int npcId, String chosen) {
        if (p == null || chosen == null) return;
        if (!isHomeMagicTreeMap(p.mapId)) {
            PacketWriter.sendToast(p.conn, "Hãy về nhà để sử dụng Cây đậu thần!");
            return;
        }
        if ("Thu hoạch".equals(chosen)) harvestTree(p, npcId);
        else if (chosen.startsWith("Nâng nhanh")) finishOrCancelUpgrade(p, npcId, true);
        else if ("Hủy nâng cấp".equals(chosen)) finishOrCancelUpgrade(p, npcId, false);
        else if ("Nâng cấp".equals(chosen) || chosen.startsWith("Nâng cấp (")) startUpgrade(p, npcId);
    }

    private static void harvestTree(PlayerAccount p, int npcId) {
        long now = System.currentTimeMillis();
        refreshUpgradeState(p, now);
        int lv, ready = 0, toBag = 0, toBox = 0, harvested = 0, bagSpace = 0, boxSpace = 0, maxBagBeans = MAX_BEANS_IN_BAG;
        long remToNextMs = 0L;
        boolean upgrading = false;
        synchronized (p) {
            lv = getLevel(p);
            if (p.magicTreeUpgradeEndMs > now && lv < MAX_LEVEL) {
                upgrading = true;
            } else {
                int maxPeas = getMaxPeas(lv), msPerPea = getMsPerPea(lv);
                if (p.magicTreeLastHarvestMs <= 0L) p.magicTreeLastHarvestMs = now - (long) maxPeas * msPerPea;
                else if (p.magicTreeLastHarvestMs > now) p.magicTreeLastHarvestMs = now;
                long elapsed = Math.max(0L, now - p.magicTreeLastHarvestMs);
                ready = (int) Math.min(maxPeas, elapsed / msPerPea);
                if (ready <= 0) {
                    remToNextMs = Math.max(1000L, msPerPea - (elapsed % msPerPea));
                } else {
                    int beanTplId = getBeanTemplateId(lv);
                    maxBagBeans = BagExpansionManager.getMaxBeansInBag(p);
                    bagSpace = Math.max(0, maxBagBeans - countBeans(p.bagItems));
                    boxSpace = Math.max(0, MAX_BEANS_IN_BOX - countBeans(p.boxItems));
                    if (bagSpace > 0) {
                        int want = Math.min(ready, bagSpace);
                        if (tryAddBeansToArray(p.bagItems, beanTplId, want)) toBag = want;
                    }
                    int rem = ready - toBag;
                    if (rem > 0 && boxSpace > 0) {
                        int want = Math.min(rem, boxSpace);
                        if (tryAddBeansToArray(p.boxItems, beanTplId, want)) toBox = want;
                    }
                    harvested = toBag + toBox;
                    if (harvested > 0) {
                        if (harvested >= ready) {
                            p.magicTreeLastHarvestMs = now - (ready >= maxPeas ? 0L : (elapsed % msPerPea));
                        } else {
                            long clampedBase = Math.max(p.magicTreeLastHarvestMs, now - (long) maxPeas * msPerPea);
                            p.magicTreeLastHarvestMs = Math.min(now, clampedBase + (long) harvested * msPerPea);
                        }
                    }
                }
            }
        }
        if (upgrading) { PacketWriter.sendToast(p.conn, "Cây đậu đang nâng cấp, không thể thu hoạch!"); return; }
        if (ready <= 0) {
            PacketWriter.sendToast(p.conn, "Cây đậu chưa có hạt nào chín! Hạt tiếp theo chín sau " + LevelCapManager.formatRemainDuration(remToNextMs) + ".");
            sendMagicTreeInfo(p.conn, p, npcId);
            return;
        }
        if (harvested <= 0) {
            PacketWriter.sendToast(p.conn, (bagSpace <= 0 && boxSpace <= 0)
                ? "Hành trang và Rương đậu đã đầy (tối đa " + maxBagBeans + " Túi / " + MAX_BEANS_IN_BOX + " Rương)!"
                : "Hành trang và Rương đậu không còn ô trống (tối đa " + maxBagBeans + " Túi / " + MAX_BEANS_IN_BOX + " Rương)!");
            return;
        }
        PacketWriter.sendBagItems(p.conn, p);
        if (toBox > 0) PacketWriter.sendBoxItems(p.conn, p);
        PacketWriter.sendItemShortcuts(p.conn, p);
        sendMagicTreeInfo(p.conn, p, npcId);
        String msg = (toBag > 0 && toBox > 0)
            ? "Thu hoạch " + harvested + " Đậu thần cấp " + lv + " (+" + toBag + " Hành trang, +" + toBox + " Rương nhà)!"
            : (toBox > 0 ? "Thu hoạch " + toBox + " Đậu thần cấp " + lv + " vào Rương nhà!" : "Thu hoạch được " + toBag + " Đậu thần cấp " + lv + "!");
        if (harvested < ready) msg += " (Còn " + (ready - harvested) + " hạt trên cây)";
        PacketWriter.sendToast(p.conn, msg);
        QuestManager.incrementDaily(p, 2, 1);
        if (FeatureFlags.ENABLE_STORY_QUESTS && p.mainQuestId == 1 && p.mainQuestStep == 2) {
            p.mainQuestStep = 3; p.mainQuestProgress = 0; PacketWriter.sendMainQuest(p.conn, p);
        }
        p.save();
    }

    private static void startUpgrade(PlayerAccount p, int npcId) {
        long now = System.currentTimeMillis();
        refreshUpgradeState(p, now);
        int curLv, nextLv;
        long goldCost = 0L, durMs = 0L, curGold;
        boolean alreadyUpgrading, maxLv;
        synchronized (p) {
            curLv = getLevel(p); nextLv = curLv + 1; maxLv = curLv >= MAX_LEVEL;
            alreadyUpgrading = !maxLv && p.magicTreeUpgradeEndMs > now; curGold = p.gold;
            if (!maxLv && !alreadyUpgrading) {
                goldCost = UPGRADE_GOLD_COST[curLv - 1]; durMs = UPGRADE_DURATION_MS[curLv - 1];
                if (p.gold >= goldCost) { p.gold -= goldCost; p.magicTreeUpgradeStartMs = now; p.magicTreeUpgradeEndMs = now + durMs; }
                else goldCost = -goldCost;
            }
        }
        if (maxLv) { PacketWriter.sendToast(p.conn, "Cây đậu thần đã đạt Cấp tối đa (" + MAX_LEVEL + ")!"); return; }
        if (alreadyUpgrading) { PacketWriter.sendToast(p.conn, "Cây đậu thần đang trong quá trình nâng cấp!"); sendMagicTreeInfo(p.conn, p, npcId); return; }
        if (goldCost < 0L) { PacketWriter.sendToast(p.conn, "Không đủ Vàng! Cần " + formatDots(-goldCost) + " Vàng (hiện có " + formatDots(curGold) + ")."); return; }
        p.save();
        PacketWriter.sendCurrencies(p.conn, p);
        sendMagicTreeInfo(p.conn, p, npcId);
        PacketWriter.sendToast(p.conn, "Đang nâng cấp Cây đậu lên Cấp " + nextLv + " (" + LevelCapManager.formatRemainDuration(durMs) + ")!");
    }

    private static void finishOrCancelUpgrade(PlayerAccount p, int npcId, boolean fast) {
        long now = System.currentTimeMillis();
        if (refreshUpgradeState(p, now)) {
            sendMagicTreeInfo(p.conn, p, npcId);
            PacketWriter.sendToast(p.conn, "Cây đậu đã hoàn tất nâng cấp lên Cấp " + getLevel(p) + "!");
            return;
        }
        int newLv = 0, gemCost = 0;
        long curGem = 0L, refundGold = 0L;
        boolean notUpgrading;
        synchronized (p) {
            int curLv = getLevel(p);
            notUpgrading = curLv >= MAX_LEVEL || p.magicTreeUpgradeEndMs <= now;
            if (!notUpgrading) {
                if (fast) {
                    curGem = p.gem; gemCost = UPGRADE_FAST_GEM_COST[curLv - 1];
                    if (p.gem >= gemCost) {
                        p.gem -= gemCost; newLv = Math.min(MAX_LEVEL, curLv + 1);
                        p.magicTreeLevel = newLv; p.magicTreeUpgradeStartMs = 0L; p.magicTreeUpgradeEndMs = 0L;
                        p.magicTreeLastHarvestMs = now - (long) getMaxPeas(newLv) * getMsPerPea(newLv);
                    } else gemCost = -gemCost;
                } else {
                    refundGold = UPGRADE_GOLD_COST[curLv - 1] / 2L;
                    p.gold += refundGold; p.magicTreeUpgradeStartMs = 0L; p.magicTreeUpgradeEndMs = 0L;
                }
            }
        }
        if (notUpgrading) { PacketWriter.sendToast(p.conn, "Cây đậu hiện không đang nâng cấp!"); sendMagicTreeInfo(p.conn, p, npcId); return; }
        if (fast && gemCost < 0) { PacketWriter.sendToast(p.conn, "Không đủ Ngọc! Cần " + (-gemCost) + " Ngọc (hiện có " + curGem + " Ngọc)."); return; }
        p.save();
        PacketWriter.sendCurrencies(p.conn, p);
        sendMagicTreeInfo(p.conn, p, npcId);
        PacketWriter.sendToast(p.conn, fast
            ? "Nâng nhanh thành công! Cây đậu đã lên Cấp " + newLv + " (đầy hạt thưởng)!"
            : "Đã hủy nâng cấp Cây đậu! Hoàn trả " + formatDots(refundGold) + " Vàng (50%).");
    }

    public static boolean tryUseSenzuBean(PlayerAccount p, int bagIdx, boolean isAuto) {
        if (p == null || PlayerTradeManager.rejectIfTrading(p)) return false;
        long now = System.currentTimeMillis(), heal = 0L;
        int stamPct = 0;
        String failToast = null;
        boolean consumed = false;
        synchronized (p) {
            if (bagIdx < 0 || bagIdx >= p.bagItems.length || p.bagItems[bagIdx] == null) return false;
            PlayerAccount.ItemInst it = p.bagItems[bagIdx];
            if (it.quantity <= 0) { p.bagItems[bagIdx] = null; return false; }
            DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(it.templateId);
            if (tpl == null || tpl.type != 14) return false;
            if (p.hp <= 0L) failToast = "Bạn đang kiệt sức! Hãy chọn Hồi sinh hoặc nhờ đồng đội Trị thương.";
            else if (p.isCrowdControlled(now)) failToast = "Đang bị khống chế, không thể ăn Đậu thần!";
            else if (p.lastBeanUseMs > 0L && now - p.lastBeanUseMs < BEAN_COOLDOWN_MS) {
                long remSec = Math.max(1L, (BEAN_COOLDOWN_MS - (now - p.lastBeanUseMs) + 999L) / 1000L);
                failToast = "Đậu thần đang hồi chiêu (còn " + remSec + " giây)!";
            } else {
                heal = getBeanHealAmount(it.templateId); stamPct = getBeanStaminaPct(it.templateId);
                it.quantity -= 1; if (it.quantity <= 0) p.bagItems[bagIdx] = null;
                p.lastBeanUseMs = now;
                long curHp = Math.max(0L, p.hp), curMp = Math.max(0L, p.mp);
                p.hp = curHp + Math.min(Math.max(0L, p.maxHp - curHp), heal);
                p.mp = curMp + Math.min(Math.max(0L, p.maxMp - curMp), heal);
                int addStam = stamPct >= 100 ? p.maxStamina : Math.max(1, (int) ((long) p.maxStamina * stamPct / 100L));
                p.stamina = Math.min(p.maxStamina, Math.max(0, p.stamina) + addStam);
                consumed = true;
            }
        }
        if (!consumed) { if (!isAuto && failToast != null) PacketWriter.sendToast(p.conn, failToast); return false; }
        if (FeatureFlags.ENABLE_PETS) PetManager.onMasterEatSenzuBean(p, heal, stamPct);
        PacketWriter.send(p.conn, 52, out -> { out.writeByte(11); out.writeInt(p.stamina); out.writeInt(p.maxStamina); });
        PacketWriter.sendHpMpUpdate(p.conn, p);
        PacketWriter.sendBagItems(p.conn, p);
        PacketWriter.sendItemShortcuts(p.conn, p);
        GameWorld.ZoneInstance zBean = GameWorld.getZone(p.mapId, p.zoneId);
        if (zBean != null) zBean.broadcast(17, out -> { out.writeByte(0); out.writeInt(p.playerId); });
        QuestManager.incrementDaily(p, 2, 1);
        if (FeatureFlags.ENABLE_STORY_QUESTS && p.mainQuestId == 1 && (p.mainQuestStep == 3 || p.mainQuestStep == 4)) {
            p.mainQuestStep = 5; p.mainQuestProgress = 1; PacketWriter.sendMainQuest(p.conn, p);
        }
        p.save();
        return true;
    }

    private static String formatDots(long val) { return String.format(Locale.US, "%,d", val).replace(',', '.'); }
}
