package tlr.server;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Quản lý Hồ sơ, Loài, Ngoại hình, Cột mốc kỹ năng (Lv.1/10/25/40), EXP/Lên cấp,
 * Cộng điểm tự do 5 chỉ số và Chuẩn hóa dữ liệu Đệ tử khi tải save cũ.
 */
final class PetProfileGrowthService {
    static final byte[] PLANET_CLASS_POOL = new byte[]{4, 3, 1}; // 4=Trái Đất, 3=Namếc, 1=Xayda
    static final int[] SLOT0_MELEE_POOL = new int[]{1, 38, 39};  // Lv.1: Dragon, Demon, Galick (1/3)
    static final int[] SLOT1_BEAM_POOL  = new int[]{33, 34, 35}; // Lv.10: Kamejoko, Masenko, Antomic (1/3)
    static final int[] SLOT2_SPEC_POOL  = new int[]{37, 3, 44};  // Lv.25: Tái tạo NL, TDHS, Liên hoàn (1/3)
    static final int[] SLOT3_ULT_POOL   = new int[]{7, 43, 16};  // Lv.40: Biến khỉ, Đẻ trứng, Khiên NL (1/3)

    private PetProfileGrowthService() {}

    static String planetName(byte classId) {
        return (classId == 4 || classId == 5) ? "Trái Đất" : (classId == 3 ? "Namếc" : "Xayda");
    }

    static String getPetSpeciesName(PlayerAccount.PetData pet) {
        if (pet == null) return "Uub";
        boolean earth = (pet.classId == 4 || pet.classId == 5);
        boolean namek = (pet.classId == 3);
        if (pet.isElite) return earth ? "Pan" : (namek ? "Seeker" : "Kyabe");
        return earth ? "Uub" : (namek ? "Kagyu" : "Tarble");
    }

    static int defaultMeleeForPlanet(byte classId) {
        return (classId == 4 || classId == 5) ? 1 : (classId == 3 ? 38 : 39);
    }

    /** Equal 1/3 uniform probability across pool; guarantees different skill from excludeId when rerolling. */
    static int rollSkillFromPool(int[] pool, int excludeId) {
        if (pool.length <= 1) return pool[0];
        if (excludeId > 0) {
            int valid = 0;
            for (int c : pool) if (c != excludeId) valid++;
            if (valid > 0) {
                int pick = ThreadLocalRandom.current().nextInt(valid);
                for (int c : pool) if (c != excludeId && pick-- == 0) return c;
            }
        }
        return pool[ThreadLocalRandom.current().nextInt(pool.length)];
    }

    private static boolean containsSkill(int[] pool, int sid) {
        for (int c : pool) if (c == sid) return true;
        return false;
    }

    /** Fixed Disciple HUD portrait (118100..118600), locked even when Monkey or costumed. */
    static int getPetAvatarIconId(PlayerAccount.PetData pet) {
        if (pet == null) return 118100;
        boolean earth = (pet.classId == 4 || pet.classId == 5);
        boolean namek = (pet.classId == 3);
        if (pet.isElite) return earth ? 118400 : (namek ? 118600 : 118500);
        return earth ? 118100 : (namek ? 118200 : 118300);
    }

    /** Native charDataId (#181..#186 chibi 0.6f when uncostumed; mapped costume at 1.0f when slot 4 equipped; #1 when Monkey). */
    static int getPetCharDataId(PlayerAccount.PetData pet) {
        if (pet == null) return 181;
        if (pet.isMonkey) return 1;
        int costumeId = (pet.bodyItems.length > 4 && pet.bodyItems[4] != null) ? pet.bodyItems[4].templateId : -1;
        if (costumeId > 0) {
            int mapped = WorldConfig.mapCostumeToCharData(costumeId);
            if (mapped > 0 && DataMain.VALID_CHAR_ANIMS.contains(mapped)) return mapped;
        }
        boolean earth = (pet.classId == 4 || pet.classId == 5);
        boolean namek = (pet.classId == 3);
        int nativeId = pet.isElite ? (earth ? 184 : (namek ? 186 : 185)) : (earth ? 181 : (namek ? 182 : 183));
        return DataMain.VALID_CHAR_ANIMS.contains(nativeId) ? nativeId : 181;
    }

    /** Auto-unlocks progressive NRO skill slots at Lv.1 / Lv.10 / Lv.25 / Lv.40 with equal 1/3 probability. */
    static boolean checkAutoUnlockSkillMilestones(PlayerAccount.PetData pet) {
        if (pet == null || !pet.exists) return false;
        boolean changed = false;
        if (pet.skillSlots[0][0] <= 0 || !containsSkill(SLOT0_MELEE_POOL, pet.skillSlots[0][0])) {
            pet.skillSlots[0][0] = defaultMeleeForPlanet(pet.classId);
            pet.skillSlots[0][1] = Math.max(1, pet.skillSlots[0][1]);
            changed = true;
        }
        changed |= reconcileSkillSlot(pet, 1, 10, SLOT1_BEAM_POOL, -1, -1);
        changed |= reconcileSkillSlot(pet, 2, 25, SLOT2_SPEC_POOL, 40, 44);
        changed |= reconcileSkillSlot(pet, 3, 40, SLOT3_ULT_POOL, -1, -1);
        return changed;
    }

    private static boolean reconcileSkillSlot(PlayerAccount.PetData pet, int slotIdx, int minLv,
                                              int[] pool, int legacySid, int migrateToSid) {
        int cur = pet.skillSlots[slotIdx][0];
        if (cur > 0 && !containsSkill(pool, cur)) {
            pet.skillSlots[slotIdx][0] = (legacySid > 0 && cur == legacySid) ? migrateToSid : rollSkillFromPool(pool, -1);
            pet.skillSlots[slotIdx][1] = Math.max(1, pet.skillSlots[slotIdx][1]);
            return true;
        }
        if (pet.level >= minLv && cur <= 0) {
            pet.skillSlots[slotIdx][0] = rollSkillFromPool(pool, -1);
            pet.skillSlots[slotIdx][1] = 1;
            return true;
        }
        return false;
    }

    static String buildSkillUnlockGuide(PlayerAccount.PetData pet) {
        String nextMilestone;
        if (pet.skillSlots[1][0] <= 0) {
            nextMilestone = "[#fff600]Ô Kỹ Năng 2 (Tự mở ở Cấp 10):[reset] Kamejoko / Masenko / Antomic (tỉ lệ đều 1/3, CD 1.0s)";
        } else if (pet.skillSlots[2][0] <= 0) {
            nextMilestone = "[#fff600]Ô Kỹ Năng 3 (Tự mở ở Cấp 25):[reset] Tái tạo NL / Thái Dương Hạ San / Liên hoàn (tỉ lệ đều 1/3)";
        } else if (pet.skillSlots[3][0] <= 0) {
            nextMilestone = "[#fff600]Ô Kỹ Năng 4 (Tự mở ở Cấp 40):[reset] Biến khỉ / Đẻ trứng / Khiên NL (tỉ lệ đều 1/3)";
        } else {
            nextMilestone = "[#85ff4d]Đã mở đủ 4 Ô Kỹ Năng của Đệ tử![reset]";
        }
        return "[#ffd166]" + (pet.isElite ? "Đệ tử Ưu Tú " : "Đệ tử ") + getPetSpeciesName(pet) + " (" + planetName(pet.classId) + ")[reset]\n"
            + nextMilestone + "\n"
            + "- Tự mở ô kỹ năng ở Lv.10 / Lv.25 / Lv.40; đổi chiêu qua Điều ước Rồng Thần";
    }

    static long computePetTotalPower(PlayerAccount.PetData pet) {
        if (pet == null || !pet.exists) return 0L;
        long sum = Math.max(0L, pet.exp);
        int maxLv = Math.max(1, Math.min(80, pet.level));
        for (int lv = 1; lv < maxLv; lv++) {
            long req = DataMain.expForLevel(lv);
            if (Long.MAX_VALUE - sum < req) return Long.MAX_VALUE / 2L;
            sum += req;
        }
        return sum;
    }

    private static void initFreshDiscipleCore(PlayerAccount.PetData pet, byte classId, boolean elite) {
        pet.exists = true; pet.isElite = elite; pet.classId = classId;
        pet.name = "Đệ tử " + getPetSpeciesName(pet);
        pet.level = 1; pet.exp = 0L; pet.statSystemV80 = true;
        resetAllocatedStats(pet);
        pet.tiemNang = 10L; pet.stamina = 1000; pet.maxStamina = 1000;
        pet.status = 0; pet.fusionType = 0; pet.fusionUntilMs = 0L; pet.savedFusionRemMs = 0L;
        ++pet.pendingFusionSeq; pet.pendingFusion = false;
        pet.isMonkey = false; pet.ssjLevel = 0; pet.monkeyUntilMs = 0L; pet.shieldUntilMs = 0L; pet.reviveAtMs = 0L;
        pet.skillSlots[0][0] = defaultMeleeForPlanet(classId); pet.skillSlots[0][1] = 1;
        for (int i = 1; i < pet.skillSlots.length; i++) { pet.skillSlots[i][0] = -1; pet.skillSlots[i][1] = 0; }
    }

    private static void finishDiscipleReset(PlayerAccount master) {
        sanitizeAndReconcileLoadedPet(master);
        PlayerAccount.recalcInlinePetStats(master.pet);
        master.pet.hp = master.pet.maxHp; master.pet.mp = master.pet.maxMp;
        master.recalcStats(false); master.save();
    }

    /** Grants a new Normal/Elite Disciple keeping valid gear; starts with 0 spent & 10 free stat points. */
    static void grantOrReplaceDisciple(PlayerAccount master, boolean elite, boolean fromSuperBrolyDrop) {
        if (master == null) return;
        GameWorld.ZoneInstance z = GameWorld.ZONES != null ? GameWorld.getZone(master.mapId, master.zoneId) : null;
        if (master.pet != null && master.pet.exists && master.pet.status == 4) PetItemGearFusionService.performUnfuse(master, (byte) 0, null);
        if (z != null && master.pet != null && master.pet.exists) PetZoneSyncService.despawnPetFromZone(z, master, (byte) 0);
        if (master.pet == null) master.pet = new PlayerAccount.PetData();
        PlayerAccount.ItemInst[] keptGear = Arrays.copyOf(master.pet.bodyItems, master.pet.bodyItems.length);
        PlayerAccount.PetData pet = master.pet;
        byte pickedClass = PLANET_CLASS_POOL[ThreadLocalRandom.current().nextInt(PLANET_CLASS_POOL.length)];
        initFreshDiscipleCore(pet, pickedClass, elite);
        System.arraycopy(keptGear, 0, pet.bodyItems, 0, pet.bodyItems.length);
        finishDiscipleReset(master);

        if (master.conn != null && master.conn.isConnected()) {
            PetZoneSyncService.sendPetFullInfo(master.conn, master);
            PacketWriter.sendFullMyPlayerRefresh(master.conn, master);
            if (z != null) {
                PetZoneSyncService.spawnPetInZone(z, master);
                final String greetLine = fromSuperBrolyDrop
                    ? (master.name + ", xin hãy nhận con làm đồ đệ!")
                    : (elite
                        ? ("Sư phụ " + master.name + "! Đệ tử Ưu Tú hệ " + planetName(pet.classId) + " xin ra mắt người!")
                        : (master.name + ", xin hãy nhận con làm đồ đệ!"));
                GameWorld.schedule(() -> PetZoneSyncService.broadcastPetChat(z, master, greetLine), 350L);
            }
            PacketWriter.sendToast(master.conn, elite
                ? ("Chúc mừng! Bạn đã nhận được Đệ tử Ưu Tú hệ " + planetName(pet.classId) + " (+120% chỉ số Hợp thể)!")
                : ("Thu phục thành công Đệ tử hệ " + planetName(pet.classId) + " (+100% chỉ số Hợp thể)!"));
        }
    }

    /** Hardcore NRO #517 swap: destroys all 6 worn pet slots (never master bagItems), resets Normal Lv.1. */
    static void replaceDiscipleHardcore(PlayerAccount master, byte nextClassId) {
        if (master == null || master.pet == null) return;
        GameWorld.ZoneInstance z = GameWorld.ZONES != null ? GameWorld.getZoneIfPresent(master.mapId, master.zoneId) : null;
        if (z != null && master.pet.exists) PetZoneSyncService.despawnPetFromZone(z, master, (byte) 0);
        PlayerAccount.PetData pet = master.pet;
        Arrays.fill(pet.bodyItems, null);
        pet.bonusStatPoints = 0; pet.potBooksUsed = 0;
        pet.luongLongCdUntilMs = 0L; pet.savedLuongLongCdRemMs = 0L;
        pet.mobMeUntilMs = 0L; pet.mobMeLevel = 0; pet.ttnlUntilMs = 0L; pet.lastTtnlTickMs = 0L;
        pet.blindUntilMs = 0L; pet.sleepUntilMs = 0L; pet.bindUntilMs = 0L;
        pet.socolaUntilMs = 0L; pet.socolaBonusPct = 0; pet.huytSaoUntilMs = 0L; pet.huytSaoHpBonusPct = 0;
        pet.clientStunLocked = false; pet.goHomeDespawnAtMs = 0L;
        pet.lastSkillUseMs.clear();
        initFreshDiscipleCore(pet, nextClassId, false);
        finishDiscipleReset(master);

        if (master.conn != null && master.conn.isConnected()) {
            if (z != null && !PetNroParityHelper.isMasterInSoloMode(z, master, System.currentTimeMillis())) PetZoneSyncService.spawnPetInZone(z, master);
            PacketWriter.sendBagItems(master.conn, master);
            PacketWriter.sendItemShortcuts(master.conn, master);
            PetZoneSyncService.sendPetFullInfo(master.conn, master);
            PacketWriter.sendFullMyPlayerRefresh(master.conn, master);
            PacketWriter.sendToast(master.conn, "Đã đổi sang Đệ tử hệ " + planetName(nextClassId) + " (Lv.1)!");
        }
    }

    static void tryGrantDiscipleFromSuperBroly(PlayerAccount killer, String defeatedBossName, int mobTemplateId) {
        if (killer == null || (killer.pet != null && killer.pet.exists)) return;
        String lower = defeatedBossName != null ? defeatedBossName.toLowerCase(Locale.ROOT) : "";
        if (mobTemplateId == 32 || (lower.contains("super broly") && !lower.contains("vampa"))) {
            grantOrReplaceDisciple(killer, false, true);
        }
    }

    /** Reconciles loaded Pet stats (all 5 stat points, no auto-spend) and safely returns invalid legacy gear to Master. */
    static void sanitizeAndReconcileLoadedPet(PlayerAccount p) {
        if (p == null || p.pet == null || !p.pet.exists) return;
        sanitizePetCore(p.pet);
        PlayerAccount.PetData pet = p.pet;
        boolean hasUnreturnedLegacy = false;
        for (int idx = 0; idx < pet.bodyItems.length; idx++) {
            PlayerAccount.ItemInst it = pet.bodyItems[idx];
            if (it == null) continue;
            boolean validSlot = (idx <= 4) || (idx == 8 && it.templateId == 458);
            if (!validSlot) {
                if (returnItemSafelyToMaster(p, it)) {
                    pet.bodyItems[idx] = null;
                } else {
                    hasUnreturnedLegacy = true;
                }
            } else {
                ExtendedEquipManager.normalizeLegacyEquipStats(it);
            }
        }
        if (hasUnreturnedLegacy && p.conn != null) {
            PacketWriter.sendToast(p.conn, "Hành trang và Rương đều đã đầy! Hãy dọn 1 ô trống rồi đăng nhập lại để nhận đồ Đệ tử cũ.");
        }
        PetGearTierManager.migrateLegacyGearOnLoad(p);
    }

    static void sanitizeAndReconcileLoadedPet(PlayerAccount.PetData pet) {
        if (pet == null || !pet.exists) return;
        sanitizePetCore(pet);
    }

    private static void sanitizePetCore(PlayerAccount.PetData pet) {
        pet.level = Math.max(1, Math.min(80, pet.level));
        if (pet.level >= 80) {
            pet.exp = 0L;
        } else {
            long req = DataMain.expForLevel(pet.level);
            if (pet.exp >= req) pet.exp = Math.max(0L, req - 1L);
        }
        checkAutoUnlockSkillMilestones(pet);

        pet.bonusStatPoints = Math.max(0, Math.min(PlayerAccount.MAX_BONUS_STAT_POINTS, pet.bonusStatPoints));
        pet.potBooksUsed = Math.max(0, Math.min(PetCardService.MAX_POT_BOOKS, pet.potBooksUsed));
        long totalCap = (long) pet.level * 10L + (long) pet.bonusStatPoints;
        if (!pet.statSystemV80) {
            resetAllocatedStats(pet);
            pet.statSystemV80 = true;
        }
        pet.allocHpPts = Math.max(0, pet.allocHpPts);
        pet.allocKiPts = Math.max(0, pet.allocKiPts);
        pet.allocSdPts = Math.max(0, pet.allocSdPts);
        pet.allocDefPts = Math.max(0, pet.allocDefPts);
        pet.allocCritPts = Math.max(0, pet.allocCritPts);
        long spent = (long) pet.allocHpPts + pet.allocKiPts + pet.allocSdPts + pet.allocDefPts + pet.allocCritPts;
        if (spent > totalCap) resetAllocatedStats(pet);
        pet.tiemNang = PlayerAccount.getPetFreeStatPoints(pet);
    }

    private static void resetAllocatedStats(PlayerAccount.PetData pet) {
        pet.allocHpPts = 0; pet.allocKiPts = 0; pet.allocSdPts = 0; pet.allocDefPts = 0; pet.allocCritPts = 0;
    }

    private static boolean returnItemSafelyToMaster(PlayerAccount p, PlayerAccount.ItemInst it) {
        if (p.addItemToBag(it) >= 0) return true;
        for (int i = 0; i < p.boxItems.length; i++) {
            if (p.boxItems[i] == null) { p.boxItems[i] = it; return true; }
        }
        return false;
    }

    /** Grants EXP to Disciple up to Max Lv.80; preserves +10 free points/level without auto-spending. */
    static void addPetExp(GameWorld.ZoneInstance z, PlayerAccount master, long rawGain) {
        addPetExp(z, master, rawGain, false);
    }

    static void addPetExp(GameWorld.ZoneInstance z, PlayerAccount master, long rawGain, boolean fromFieldMob) {
        if (master == null || master.pet == null || !master.pet.exists) return;
        PlayerAccount.PetData pet = master.pet;
        long gain = Math.max(1L, Math.round(rawGain * DataMain.studioExpMultiplier));

        boolean leveled = false;
        if (pet.level < 80) {
            pet.exp += gain;
            long needed = DataMain.expForLevel(pet.level);
            while (pet.level < 80 && pet.exp >= needed) {
                pet.exp -= needed;
                pet.level++;
                leveled = true;
                needed = DataMain.expForLevel(pet.level);
            }
            if (pet.level >= 80) pet.exp = 0L;
        }

        boolean unlockedMilestone = checkAutoUnlockSkillMilestones(pet);
        PlayerAccount.recalcInlinePetStats(pet);
        if (leveled) {
            pet.hp = pet.maxHp;
            pet.mp = pet.maxMp;
            if (pet.status == 4) {
                long oldMasterMaxHp = master.maxHp, oldMasterMaxMp = master.maxMp;
                master.recalcStats(false);
                if (master.hp > 0L && master.maxHp > oldMasterMaxHp) master.hp = Math.min(master.maxHp, master.hp + (master.maxHp - oldMasterMaxHp));
                if (master.maxMp > oldMasterMaxMp) master.mp = Math.min(master.maxMp, master.mp + (master.maxMp - oldMasterMaxMp));
                PacketWriter.sendFullMyPlayerRefresh(master.conn, master);
                PacketWriter.sendHpMpUpdate(master.conn, master);
            }
            if (z != null && PetZoneSyncService.isPetVisibleInWorld(master)) {
                PetZoneSyncService.broadcastPetChat(z, master, "Yay! Con đã lên Cấp " + pet.level + " rồi sư phụ ơi!");
                PetZoneSyncService.syncPetHpMpToZone(z, master);
            }
            if (master.conn != null) {
                PacketWriter.sendToast(master.conn, "Đệ tử đã lên cấp " + pet.level + "! (+10 điểm tự do)");
                if (unlockedMilestone) {
                    PacketWriter.sendToast(master.conn, "Đệ tử đạt Cấp " + pet.level + " và vừa tự lĩnh ngộ kỹ năng mới!");
                }
            }
        }
        if (master.hp > 0L) {
            long masterShare = ClanPartyFarmService.computeLeaderPartyBonusExp(z, master, Math.max(1L, gain * 30L / 100L));
            PlayerExpLevelManager.addPlayerExp(master, masterShare, fromFieldMob);
        }
        if (leveled || unlockedMilestone) {
            PetZoneSyncService.sendPetFullInfo(master.conn, master);
        } else if (System.currentTimeMillis() - pet.lastInfoSyncMs >= 1000L) {
            PetZoneSyncService.sendPetStatsOnly(master.conn, master);
        }
    }

    /** Allocates free stat points for Disciple using identical StatPointManager encoding (statId * 1000 + reqPts). */
    static void handleUpgradePetStat(PlayerAccount p, int rawCode) {
        if (!FeatureFlags.ENABLE_PETS || p == null || p.pet == null || !p.pet.exists) return;
        int statId = rawCode >= 1000 ? (rawCode / 1000) : rawCode;
        int reqPts = rawCode >= 1000 ? (rawCode % 1000) : 1;
        if (statId == 6) statId = 3;
        if (statId < 1 || statId > 5 || reqPts <= 0) return;

        PlayerAccount.PetData pet = p.pet;
        int free = PlayerAccount.getPetFreeStatPoints(pet);
        if (free <= 0) {
            PacketWriter.sendToast(p.conn, "Đệ tử đã phân bổ hết điểm tự do! Hãy cho Đệ tử lên thêm cấp (+10 điểm/cấp).");
            return;
        }
        int spend = Math.min(free, reqPts);
        long hpAdded = 0L, mpAdded = 0L;
        String toastMsg;
        switch (statId) {
            case 1: pet.allocHpPts += spend; hpAdded = spend * 400L; toastMsg = "Đã cộng +" + spend + " điểm HP cho Đệ tử (+" + hpAdded + " HP gốc)!"; break;
            case 2: pet.allocKiPts += spend; mpAdded = spend * 400L; toastMsg = "Đã cộng +" + spend + " điểm KI cho Đệ tử (+" + mpAdded + " KI gốc)!"; break;
            case 3: pet.allocSdPts += spend; toastMsg = "Đã cộng +" + spend + " điểm Sức đánh cho Đệ tử (+" + (spend * 20L) + " SĐ gốc)!"; break;
            case 4: pet.allocCritPts += spend; toastMsg = String.format(Locale.US, "Đã cộng +%d điểm Chí mạng cho Đệ tử (+%.1f%% Chí mạng gốc)!", spend, spend * 0.1); break;
            case 5: pet.allocDefPts += spend; toastMsg = "Đã cộng +" + spend + " điểm Giáp cho Đệ tử (+" + (spend * 2L) + " Giáp gốc)!"; break;
            default: return;
        }

        long oldMasterMaxHp = p.maxHp, oldMasterMaxMp = p.maxMp;
        PlayerAccount.recalcInlinePetStats(pet);
        if (hpAdded > 0L && pet.hp > 0L) pet.hp = Math.min(pet.maxHp, pet.hp + hpAdded);
        if (mpAdded > 0L) pet.mp = Math.min(pet.maxMp, pet.mp + mpAdded);
        p.recalcStats(false);
        if (p.hp > 0L && p.maxHp > oldMasterMaxHp) p.hp = Math.min(p.maxHp, p.hp + (p.maxHp - oldMasterMaxHp));
        if (p.maxMp > oldMasterMaxMp) p.mp = Math.min(p.maxMp, p.mp + (p.maxMp - oldMasterMaxMp));

        PetZoneSyncService.sendPetFullInfo(p.conn, p);
        if (PetZoneSyncService.isPetVisibleInWorld(p)) {
            PetZoneSyncService.syncPetHpMpToZone(GameWorld.getZone(p.mapId, p.zoneId), p);
        }
        PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
        PacketWriter.sendHpMpUpdate(p.conn, p);
        PacketWriter.sendToast(p.conn, toastMsg);
        p.save();
    }
}
