package tlr.server;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Quản lý Sách Tiềm Năng Sư Phụ/Đệ Tử (#207/#428) và 6 Thẻ Đệ Tử (#516..#521).
 */
public final class PetCardService {
    public static final int ITEM_MASTER_POT_BOOK = 207;
    public static final int ITEM_PET_POT_BOOK = 428;
    public static final int MAX_POT_BOOKS = 10;
    public static final int POT_BOOK_POINTS = 10;

    public static final int ITEM_PET_RENAME = 516;
    public static final int ITEM_PET_CHANGE = 517;
    public static final int ITEM_PET_UP_SKILL1 = 518;
    public static final int ITEM_PET_UP_SKILL2 = 519;
    public static final int ITEM_PET_UP_SKILL3 = 520;
    public static final int ITEM_PET_UP_SKILL4 = 521;

    public static final String CHANGE_PET_CONFIRM_MSG = "Đổi đệ tử sẽ mất hết đồ trong hành trang,vui lòng kiểm tra lại";

    private static final Pattern RENAME_CHAT_PATTERN =
        Pattern.compile("^ten[ \\t]+con[ \\t]+la(?:[ \\t]+(.*))?$", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    private PetCardService() {}

    public static boolean isPetCardItem(int tplId) {
        return tplId >= ITEM_PET_RENAME && tplId <= ITEM_PET_UP_SKILL4;
    }

    public static int getPetCardGemPrice(int tplId) {
        switch (tplId) {
            case ITEM_PET_RENAME: return 50;
            case ITEM_PET_CHANGE: return 100;
            case ITEM_PET_UP_SKILL1: return 100;
            case ITEM_PET_UP_SKILL2: return 150;
            case ITEM_PET_UP_SKILL3: return 200;
            case ITEM_PET_UP_SKILL4: return 300;
            default: return 0;
        }
    }

    public static List<PlayerAccount.ItemInst> buildSatanPetCardTab() {
        List<PlayerAccount.ItemInst> list = new ArrayList<>(6);
        for (int id = ITEM_PET_RENAME; id <= ITEM_PET_UP_SKILL4; id++) {
            list.add(new PlayerAccount.ItemInst(id, 1));
        }
        return list;
    }

    public static void handleUsePetCard(PlayerAccount p, int bagIdx, int tplId) {
        if (p == null || PlayerTradeManager.rejectIfTrading(p)) return;
        if (!FeatureFlags.ENABLE_PETS) {
            PacketWriter.sendToast(p.conn, "Tính năng Đệ tử hiện chưa mở!");
            return;
        }
        if (tplId == ITEM_PET_RENAME) {
            usePetRenameCard(p);
        } else if (tplId == ITEM_PET_CHANGE) {
            requestChangePetConfirm(p, bagIdx);
        } else if (tplId >= ITEM_PET_UP_SKILL1 && tplId <= ITEM_PET_UP_SKILL4) {
            usePetSkillUpgradeCard(p, bagIdx, tplId);
        }
    }

    public static void useMasterPotBook(PlayerAccount p, int bagIdx) {
        if (p == null || PlayerTradeManager.rejectIfTrading(p)) return;
        synchronized (p) {
            if (bagIdx < 0 || bagIdx >= p.bagItems.length) return;
            PlayerAccount.ItemInst cur = p.bagItems[bagIdx];
            if (cur == null || cur.templateId != ITEM_MASTER_POT_BOOK || cur.quantity <= 0) {
                if (cur != null && cur.quantity <= 0) p.bagItems[bagIdx] = null;
                return;
            }
            if (p.masterPotBooksUsed >= MAX_POT_BOOKS) {
                PacketWriter.sendToast(p.conn, "Bạn đã dùng tối đa 10 cuốn Sách Tiềm Năng Sư Phụ!");
                return;
            }
            cur.quantity -= 1;
            if (cur.quantity <= 0) p.bagItems[bagIdx] = null;
            p.masterPotBooksUsed = Math.max(0, p.masterPotBooksUsed) + 1;
            p.bonusStatPoints = Math.min(PlayerAccount.MAX_BONUS_STAT_POINTS, Math.max(0, p.bonusStatPoints) + POT_BOOK_POINTS);
            p.ensureNroStatsMigrated();
            int used = p.masterPotBooksUsed;

            PacketWriter.sendSkillPoints(p.conn, p);
            PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
            PacketWriter.sendBagItems(p.conn, p);
            PacketWriter.sendItemShortcuts(p.conn, p);
            PacketWriter.sendToast(p.conn, "Đã lĩnh hội Sách Tiềm Năng Sư Phụ: +10 điểm tiềm năng vĩnh viễn! (Đã dùng " + used + "/10 cuốn)");
            p.save();
        }
    }

    public static void usePetPotBook(PlayerAccount p, int bagIdx) {
        if (p == null || PlayerTradeManager.rejectIfTrading(p)) return;
        synchronized (p) {
            if (!FeatureFlags.ENABLE_PETS) {
                PacketWriter.sendToast(p.conn, "Tính năng Đệ tử hiện chưa mở!");
                return;
            }
            if (p.pet == null || !p.pet.exists) {
                PacketWriter.sendToast(p.conn, "Bạn chưa thu phục Đệ tử!");
                return;
            }
            if (bagIdx < 0 || bagIdx >= p.bagItems.length) return;
            PlayerAccount.ItemInst cur = p.bagItems[bagIdx];
            if (cur == null || cur.templateId != ITEM_PET_POT_BOOK || cur.quantity <= 0) {
                if (cur != null && cur.quantity <= 0) p.bagItems[bagIdx] = null;
                return;
            }
            if (p.pet.potBooksUsed >= MAX_POT_BOOKS) {
                PacketWriter.sendToast(p.conn, "Đệ tử đã dùng tối đa 10 cuốn Sách Tiềm Năng Đệ Tử!");
                return;
            }
            cur.quantity -= 1;
            if (cur.quantity <= 0) p.bagItems[bagIdx] = null;
            p.pet.potBooksUsed = Math.max(0, p.pet.potBooksUsed) + 1;
            p.pet.bonusStatPoints = Math.min(PlayerAccount.MAX_BONUS_STAT_POINTS, Math.max(0, p.pet.bonusStatPoints) + POT_BOOK_POINTS);
            PetProfileGrowthService.sanitizeAndReconcileLoadedPet(p);
            PlayerAccount.recalcInlinePetStats(p.pet);
            int used = p.pet.potBooksUsed;

            PetZoneSyncService.sendPetFullInfo(p.conn, p);
            PacketWriter.sendBagItems(p.conn, p);
            PacketWriter.sendItemShortcuts(p.conn, p);
            PacketWriter.sendToast(p.conn, "Đệ tử đã lĩnh hội Sách Tiềm Năng Đệ Tử: +10 điểm tiềm năng vĩnh viễn! (Đã dùng " + used + "/10 cuốn)");
            p.save();
        }
    }

    public static void usePetRenameCard(PlayerAccount p) {
        if (p == null) return;
        PacketWriter.sendToast(p.conn, "Giữ thẻ Đặt tên đệ tử trong Hành trang và chat: ten con la <tên mới> để đổi tên cho Đệ tử!");
    }

    public static boolean tryHandlePetRenameChat(PlayerAccount p, String rawText) {
        if (p == null || rawText == null) return false;
        Matcher m = RENAME_CHAT_PATTERN.matcher(rawText.trim());
        if (!m.matches()) return false;
        if (PlayerTradeManager.rejectIfTrading(p)) return true;
        if (!FeatureFlags.ENABLE_PETS) {
            PacketWriter.sendToast(p.conn, "Tính năng Đệ tử hiện chưa mở!");
            return true;
        }
        String rawSuffix = m.group(1) != null ? m.group(1) : "";
        if (p.pet == null || !p.pet.exists) {
            PacketWriter.sendToast(p.conn, "Bạn chưa thu phục Đệ tử!");
            return true;
        }
        if (p.countItemInBag(ITEM_PET_RENAME) <= 0) {
            PacketWriter.sendToast(p.conn, "Bạn cần có thẻ Đặt tên đệ tử trong Hành trang!");
            return true;
        }
        if (rawSuffix.indexOf('\n') >= 0 || rawSuffix.indexOf('\r') >= 0) {
            PacketWriter.sendToast(p.conn, "Tên Đệ tử không được chứa ký tự xuống dòng hoặc ký tự đặc biệt!");
            return true;
        }
        String cleanName = Normalizer.normalize(rawSuffix.trim().replaceAll("\\s+", " "), Normalizer.Form.NFC);
        if (!isValidPetName(cleanName)) {
            PacketWriter.sendToast(p.conn, "Tên Đệ tử phải dài 3-16 ký tự (chỉ gồm chữ cái, số và dấu cách)!");
            return true;
        }
        synchronized (p) {
            if (p.pet == null || !p.pet.exists) {
                PacketWriter.sendToast(p.conn, "Bạn chưa thu phục Đệ tử!");
                return true;
            }
            if (!p.consumeItemFromBag(ITEM_PET_RENAME, 1)) {
                PacketWriter.sendToast(p.conn, "Bạn cần có thẻ Đặt tên đệ tử trong Hành trang!");
                return true;
            }
            p.pet.name = cleanName;
            p.save();
            PacketWriter.sendBagItems(p.conn, p);
            PacketWriter.sendItemShortcuts(p.conn, p);
            PetZoneSyncService.sendPetFullInfo(p.conn, p);
            GameWorld.ZoneInstance z = (GameWorld.ZONES != null) ? GameWorld.getZoneIfPresent(p.mapId, p.zoneId) : null;
            if (z != null && PetZoneSyncService.isPetVisibleInWorld(p)) {
                boolean solo = PetNroParityHelper.isMasterInSoloMode(z, p, System.currentTimeMillis());
                if (p.pet.hp > 0L && !solo) {
                    PetZoneSyncService.despawnPetFromZone(z, p, (byte) 0);
                    PetZoneSyncService.spawnPetInZone(z, p);
                    PetZoneSyncService.broadcastPetChat(z, p, "Cảm ơn sư phụ đã đặt tên mới cho con!");
                } else {
                    PetZoneSyncService.broadcastPetAppearanceInZone(z, p);
                }
            }
            PacketWriter.sendToast(p.conn, "Đã đổi tên Đệ tử thành " + cleanName + "!");
        }
        return true;
    }

    private static boolean isValidPetName(String s) {
        if (s == null || s.length() < 3 || s.length() > 16) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != ' ' && !Character.isLetterOrDigit(c)) return false;
        }
        return true;
    }

    public static void requestChangePetConfirm(PlayerAccount p, int bagIdx) {
        if (p == null || PlayerTradeManager.rejectIfTrading(p)) return;
        synchronized (p) {
            if (!FeatureFlags.ENABLE_PETS) {
                PacketWriter.sendToast(p.conn, "Tính năng Đệ tử hiện chưa mở!");
                return;
            }
            if (p.pet == null || !p.pet.exists) {
                PacketWriter.sendToast(p.conn, "Bạn chưa thu phục Đệ tử!");
                return;
            }
            if (p.pet.status == 4) {
                PacketWriter.sendToast(p.conn, "Hãy tách Hợp thể trước khi dùng thẻ Đổi đệ tử!");
                return;
            }
            if (bagIdx < 0 || bagIdx >= p.bagItems.length) return;
            PlayerAccount.ItemInst cur = p.bagItems[bagIdx];
            if (cur == null || cur.templateId != ITEM_PET_CHANGE || cur.quantity <= 0) {
                if (cur != null && cur.quantity <= 0) p.bagItems[bagIdx] = null;
                return;
            }
            DataMain.NpcTemplateDef npc = DataMain.NPCS.get(25);
            String portraitStr = (npc != null && npc.portraitFrame > 0) ? String.valueOf(npc.portraitFrame) : "302500";
            String npcName = (npc != null && npc.name != null && !npc.name.isEmpty()) ? npc.name : "Mr. Satan";
            NpcDialogueManager.openNpcMenu(p, 25, portraitStr, npcName, CHANGE_PET_CONFIRM_MSG,
                new String[]{"Đồng ý đổi", "Hủy"});
            p.lastNpcId = 25;
            p.pendingPetChangeConfirm = true;
        }
    }

    public static boolean handleConfirmChangePet(PlayerAccount p, String chosenOption) {
        if (p == null) return false;
        synchronized (p) {
            if (!p.pendingPetChangeConfirm || p.lastNpcId != 25) {
                p.pendingPetChangeConfirm = false;
                return false;
            }
            p.pendingPetChangeConfirm = false;
            if (!"Đồng ý đổi".equals(chosenOption)) return true;
            if (PlayerTradeManager.rejectIfTrading(p)) return true;
            if (p.pet == null || !p.pet.exists) {
                PacketWriter.sendToast(p.conn, "Bạn chưa thu phục Đệ tử!");
                return true;
            }
            if (p.pet.status == 4) {
                PacketWriter.sendToast(p.conn, "Hãy tách Hợp thể trước khi dùng thẻ Đổi đệ tử!");
                return true;
            }
            if (!p.consumeItemFromBag(ITEM_PET_CHANGE, 1)) {
                PacketWriter.sendToast(p.conn, "Không còn thẻ Đổi đệ tử trong Hành trang!");
                return true;
            }
            byte curCls = p.pet.classId;
            byte nextClassId = (curCls == 4 || curCls == 5) ? (byte) 3 : (curCls == 3 ? (byte) 1 : (byte) 4);
            PetProfileGrowthService.replaceDiscipleHardcore(p, nextClassId);
        }
        return true;
    }

    public static void usePetSkillUpgradeCard(PlayerAccount p, int bagIdx, int tplId) {
        if (p == null || PlayerTradeManager.rejectIfTrading(p)) return;
        int slotIdx = tplId - ITEM_PET_UP_SKILL1;
        if (slotIdx < 0 || slotIdx > 3) return;
        synchronized (p) {
            if (!FeatureFlags.ENABLE_PETS) {
                PacketWriter.sendToast(p.conn, "Tính năng Đệ tử hiện chưa mở!");
                return;
            }
            if (p.pet == null || !p.pet.exists) {
                PacketWriter.sendToast(p.conn, "Bạn chưa thu phục Đệ tử!");
                return;
            }
            if (bagIdx < 0 || bagIdx >= p.bagItems.length) return;
            PlayerAccount.ItemInst cur = p.bagItems[bagIdx];
            if (cur == null || cur.templateId != tplId || cur.quantity <= 0) {
                if (cur != null && cur.quantity <= 0) p.bagItems[bagIdx] = null;
                return;
            }
            int skillId = p.pet.skillSlots[slotIdx][0];
            if (skillId <= 0) {
                PacketWriter.sendToast(p.conn, "Ô kỹ năng " + (slotIdx + 1) + " của Đệ tử chưa mở khóa!");
                return;
            }
            DataMain.SkillTemplateDef st = DataMain.SKILLS.get(skillId);
            if (st == null) return;
            int curLv = Math.max(1, p.pet.skillSlots[slotIdx][1]);
            if (curLv >= st.maxLevel()) {
                PacketWriter.sendToast(p.conn, "Kỹ năng " + st.name + " của Đệ tử đã đạt cấp tối đa!");
                return;
            }
            cur.quantity -= 1;
            if (cur.quantity <= 0) p.bagItems[bagIdx] = null;
            int newLv = curLv + 1;
            p.pet.skillSlots[slotIdx][1] = newLv;
            p.save();

            PacketWriter.sendBagItems(p.conn, p);
            PacketWriter.sendItemShortcuts(p.conn, p);
            PetZoneSyncService.sendPetFullInfo(p.conn, p);
            GameWorld.ZoneInstance z = (GameWorld.ZONES != null) ? GameWorld.getZoneIfPresent(p.mapId, p.zoneId) : null;
            if (z != null && PetZoneSyncService.isPetVisibleInWorld(p) && p.pet.hp > 0L) {
                PetZoneSyncService.broadcastPetChat(z, p, "Cảm ơn sư phụ");
            }
            PacketWriter.sendToast(p.conn, "Đệ tử đã nâng " + st.name + " lên Cấp " + newLv + "!");
        }
    }
}
