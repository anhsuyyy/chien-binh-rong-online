package tlr.server;

import com.esotericsoftware.kryonet.Connection;

/**
 * Facade điều phối Hệ thống Đệ tử (Thường & Ưu Tú) và Hợp thể (Lưỡng Long / Potara).
 * Toàn bộ nghiệp vụ đã tách về 8 module đơn nhiệm (<= 400 dòng/file):
 *  - PetProfileGrowthService, PetZoneSyncService, PetItemGearFusionService, PetStatusCommandService,
 *    PetCombatDamageHandler, PetAiLoopService, PetMovementHelper, PetSkillCastExecutor.
 */
public final class PetManager {
    /** 6 ô trang bị chuẩn NRO của Đệ tử: 0=Áo, 1=Quần, 2=Găng, 3=Giày, 4=Cải trang, 8=Linh hồn CT đệ tử (#458). */
    public static final int[] PET_STORAGE_SLOTS = PetZoneSyncService.PET_STORAGE_SLOTS;

    public static final long FIXED_PET_BEAM_CD_MS   = 1000L;
    public static final long PET_REVIVE_DELAY_MS    = 60_000L;
    public static final long LUONG_LONG_DURATION_MS = 10L * 60_000L;

    private PetManager() {}

    // === Profile, Milestones, Growth & Manual Stat Allocation ===
    public static String planetName(byte classId) {
        return PetProfileGrowthService.planetName(classId);
    }

    public static String getPetSpeciesName(PlayerAccount.PetData pet) {
        return PetProfileGrowthService.getPetSpeciesName(pet);
    }

    public static int getPetAvatarIconId(PlayerAccount.PetData pet) {
        return PetProfileGrowthService.getPetAvatarIconId(pet);
    }

    public static int getPetCharDataId(PlayerAccount.PetData pet) {
        return PetProfileGrowthService.getPetCharDataId(pet);
    }

    public static boolean checkAutoUnlockSkillMilestones(PlayerAccount.PetData pet) {
        return PetProfileGrowthService.checkAutoUnlockSkillMilestones(pet);
    }

    public static void grantOrReplaceDisciple(PlayerAccount master, boolean elite, boolean fromSuperBrolyDrop) {
        PetProfileGrowthService.grantOrReplaceDisciple(master, elite, fromSuperBrolyDrop);
    }

    public static void tryGrantDiscipleFromSuperBroly(PlayerAccount killer, String defeatedBossName, int mobTemplateId) {
        PetProfileGrowthService.tryGrantDiscipleFromSuperBroly(killer, defeatedBossName, mobTemplateId);
    }

    public static long computePetTotalPower(PlayerAccount.PetData pet) {
        return PetProfileGrowthService.computePetTotalPower(pet);
    }

    public static void sanitizeAndReconcileLoadedPet(PlayerAccount p) {
        PetProfileGrowthService.sanitizeAndReconcileLoadedPet(p);
    }

    public static void sanitizeAndReconcileLoadedPet(PlayerAccount.PetData pet) {
        PetProfileGrowthService.sanitizeAndReconcileLoadedPet(pet);
    }

    public static void addPetExp(GameWorld.ZoneInstance z, PlayerAccount master, long rawGain) {
        PetProfileGrowthService.addPetExp(z, master, rawGain);
    }

    public static void handleUpgradePetStat(PlayerAccount p, int rawCode) {
        PetProfileGrowthService.handleUpgradePetStat(p, rawCode);
    }

    // === Zone Sync, Spawn/Despawn & Account View ===
    public static PlayerAccount buildPetAccountView(PlayerAccount master, boolean forWorldActor) {
        return PetZoneSyncService.buildPetAccountView(master, forWorldActor);
    }

    public static boolean isPetVisibleInWorld(PlayerAccount master) {
        return PetZoneSyncService.isPetVisibleInWorld(master);
    }

    public static void sendPetStatsOnly(Connection conn, PlayerAccount master) {
        PetZoneSyncService.sendPetStatsOnly(conn, master);
    }

    public static void sendPetFullInfo(Connection conn, PlayerAccount master) {
        PetZoneSyncService.sendPetFullInfo(conn, master);
    }

    public static void spawnPetInZone(GameWorld.ZoneInstance z, PlayerAccount master) {
        PetZoneSyncService.spawnPetInZone(z, master);
    }

    public static void despawnPetFromZone(GameWorld.ZoneInstance z, PlayerAccount master, byte exitType) {
        PetZoneSyncService.despawnPetFromZone(z, master, exitType);
    }

    public static void sendExistingPetsToJoiningPlayer(Connection conn, GameWorld.ZoneInstance z, PlayerAccount joiner) {
        PetZoneSyncService.sendExistingPetsToJoiningPlayer(conn, z, joiner);
    }

    public static void syncPetHpMpToZone(GameWorld.ZoneInstance z, PlayerAccount master) {
        PetZoneSyncService.syncPetHpMpToZone(z, master);
    }

    public static void broadcastPetAppearanceInZone(GameWorld.ZoneInstance z, PlayerAccount master) {
        PetZoneSyncService.broadcastPetAppearanceInZone(z, master);
    }

    public static void broadcastPetChat(GameWorld.ZoneInstance z, PlayerAccount master, String text) {
        PetZoneSyncService.broadcastPetChat(z, master, text);
    }

    // === Consumables, Equipment (6 Slots) & Fusion ===
    public static boolean tryHandlePetConsumable(PlayerAccount p, int bagIdx, DataMain.ItemTemplateDef tpl) {
        return PetItemGearFusionService.tryHandlePetConsumable(p, bagIdx, tpl);
    }

    public static void onMasterEatSenzuBean(PlayerAccount master) {
        onMasterEatSenzuBean(master, Long.MAX_VALUE / 4L, 100);
    }

    public static void onMasterEatSenzuBean(PlayerAccount master, long healAmount, int staminaPct) {
        PetItemGearFusionService.onMasterEatSenzuBean(master, healAmount, staminaPct);
    }

    public static void performFusion(PlayerAccount master, byte fusionType, long fusionUntilMs) {
        PetItemGearFusionService.performFusion(master, fusionType, fusionUntilMs);
    }

    public static void performUnfuse(PlayerAccount master, byte nextStatus, String toastMsg) {
        PetItemGearFusionService.performUnfuse(master, nextStatus, toastMsg);
    }

    public static void handleEquipPetItem(PlayerAccount p, int bagIdx) {
        PetItemGearFusionService.handleEquipPetItem(p, bagIdx);
    }

    public static void handleUnequipPetItem(PlayerAccount p, int uiSlot) {
        PetItemGearFusionService.handleUnequipPetItem(p, uiSlot);
    }

    public static boolean rejectIfLastPotaraInFusion(PlayerAccount p, PlayerAccount.ItemInst item) {
        if (!PetItemGearFusionService.isProtectedLastPotara(p, item)) return false;
        PacketWriter.sendToast(p.conn, "Đang hợp thể Potara! Hãy tách hợp thể trước khi bán/vứt/cất Bông tai Potara cuối cùng.");
        return true;
    }

    // === Status, Chat Commands & cmd=100 Dispatch ===
    public static void changePetStatus(PlayerAccount p, byte newStatus, boolean fromChat) {
        PetStatusCommandService.changePetStatus(p, newStatus, fromChat);
    }

    public static boolean tryHandlePetChatCommand(PlayerAccount master, String rawText) {
        return PetStatusCommandService.tryHandlePetChatCommand(master, rawText);
    }

    public static void handlePetCommand(PlayerAccount p, byte sub, java.io.DataInputStream in) throws Exception {
        PetStatusCommandService.handlePetCommand(p, sub, in);
    }

    // === Combat Damage, Revenge & Boss Combatant Proxy ===
    public static void onMasterAttackedByActor(GameWorld.ZoneInstance z, PlayerAccount master,
                                               int attackerActorId, String attackerName, long now) {
        PetCombatDamageHandler.onMasterAttackedByActor(z, master, attackerActorId, attackerName, now);
    }

    public static void applyMobHitToPet(GameWorld.ZoneInstance z, PlayerAccount master, GameWorld.LiveMob m, long baseAtk, long now) {
        PetCombatDamageHandler.applyMobHitToPet(z, master, m, baseAtk, now);
    }

    public static PlayerAccount buildLivePetCombatant(PlayerAccount master) {
        return PetCombatDamageHandler.buildLivePetCombatant(master);
    }

    public static boolean applyBossSkillDamageToPet(GameWorld.ZoneInstance z, PlayerAccount master,
                                                    BossAiManager.BossRuntime rt, long dealt, long now) {
        return PetCombatDamageHandler.applyBossSkillDamageToPet(z, master, rt, dealt, now);
    }

    public static boolean applyBossSkillDamageToPet(GameWorld.ZoneInstance z, PlayerAccount master,
                                                    BossAiManager.BossRuntime rt, long dealt, long now, boolean shieldAbsorbed) {
        return PetCombatDamageHandler.applyBossSkillDamageToPet(z, master, rt, dealt, now, shieldAbsorbed);
    }

    public static void handlePetKilledByEnemy(GameWorld.ZoneInstance z, PlayerAccount master, long now, String deathChat) {
        PetCombatDamageHandler.handlePetKilledByEnemy(z, master, now, deathChat);
    }

    // === 10Hz AI Loop & Skill Cooldown ===
    public static void tickAllPets(long now) {
        PetAiLoopService.tickAllPets(now);
    }

    public static void tickPlayerPet(GameWorld.ZoneInstance z, PlayerAccount master, long now, long tickCounter) {
        PetAiLoopService.tickPlayerPet(z, master, now, tickCounter);
    }

    public static long getPetSkillCooldownMs(PlayerAccount.PetData pet, int sid, int slv) {
        return PetSkillCastExecutor.getPetSkillCooldownMs(pet, sid, slv);
    }
}
