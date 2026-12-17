package tlr.server;

import com.badlogic.gdx.utils.JsonValue;

import java.util.Arrays;

/**
 * Helper chuẩn NRO cho Đệ tử: Lưu/Đọc JSON (HP/KI/Thể lực), Cô lập 3 chế độ Solo
 * (Boss 1v1 / Võ Đài ĐHVT / PvP 1v1), TNSM tự đánh theo cấp & trang bị Đệ tử,
 * Xuyên giáp / Hút / Phản ST và Hồi phục 5s/30s ngoài bản đồ (<= 380 dòng).
 */
final class PetNroParityHelper {
    private PetNroParityHelper() {}

    static void appendPetJson(StringBuilder sb, PlayerAccount owner, long saveNow) {
        PlayerAccount.PetData pet = owner != null ? owner.pet : null;
        sb.append("  \"pet\": ");
        if (pet == null || !pet.exists) {
            sb.append("null\n");
            return;
        }
        sb.append("{\n");
        sb.append("    \"exists\": true,\n");
        sb.append("    \"isElite\": ").append(pet.isElite).append(",\n");
        sb.append("    \"name\": ").append(PlayerAccount.q(pet.name)).append(",\n");
        sb.append("    \"classId\": ").append(pet.classId).append(",\n");
        sb.append("    \"level\": ").append(pet.level).append(",\n");
        sb.append("    \"exp\": ").append(pet.exp).append(",\n");
        sb.append("    \"tiemNang\": ").append(pet.tiemNang).append(",\n");
        sb.append("    \"statSystemV80\": true,\n");
        sb.append("    \"allocHpPts\": ").append(pet.allocHpPts).append(",\n");
        sb.append("    \"allocKiPts\": ").append(pet.allocKiPts).append(",\n");
        sb.append("    \"allocSdPts\": ").append(pet.allocSdPts).append(",\n");
        sb.append("    \"allocDefPts\": ").append(pet.allocDefPts).append(",\n");
        sb.append("    \"allocCritPts\": ").append(pet.allocCritPts).append(",\n");
        sb.append("    \"bonusStatPoints\": ").append(pet.bonusStatPoints).append(",\n");
        sb.append("    \"potBooksUsed\": ").append(pet.potBooksUsed).append(",\n");
        sb.append("    \"nroHpg\": ").append(pet.nroHpg).append(",\n");
        sb.append("    \"nroMpg\": ").append(pet.nroMpg).append(",\n");
        sb.append("    \"nroDameg\": ").append(pet.nroDameg).append(",\n");
        sb.append("    \"nroDefg\": ").append(pet.nroDefg).append(",\n");
        sb.append("    \"nroCritg\": ").append(pet.nroCritg).append(",\n");
        sb.append("    \"hp\": ").append(Math.max(0L, Math.min(pet.hp, pet.maxHp))).append(",\n");
        sb.append("    \"mp\": ").append(Math.max(0L, Math.min(pet.mp, pet.maxMp))).append(",\n");
        sb.append("    \"stamina\": ").append(Math.max(0, Math.min(pet.stamina, pet.maxStamina))).append(",\n");
        long fusionRemToSave = 0L;
        if (pet.status == 4 && pet.fusionType == 1) {
            fusionRemToSave = (owner.conn != null && pet.fusionUntilMs > 0L)
                ? Math.max(0L, pet.fusionUntilMs - saveNow)
                : Math.max(0L, pet.savedFusionRemMs);
        }
        long luongLongCdRemToSave = (owner.conn != null && pet.luongLongCdUntilMs > 0L)
            ? Math.max(0L, pet.luongLongCdUntilMs - saveNow)
            : Math.max(0L, pet.savedLuongLongCdRemMs);
        sb.append("    \"status\": ").append(pet.status).append(",\n");
        sb.append("    \"fusionType\": ").append(pet.fusionType).append(",\n");
        sb.append("    \"fusionUntilMs\": ").append(pet.fusionUntilMs).append(",\n");
        sb.append("    \"fusionRemMs\": ").append(fusionRemToSave).append(",\n");
        sb.append("    \"luongLongCdRemMs\": ").append(luongLongCdRemToSave).append(",\n");
        sb.append("    \"bodyItems\": ").append(PlayerAccount.itemsToJson(Arrays.copyOf(pet.bodyItems, pet.bodyItems.length))).append(",\n");
        sb.append("    \"skillSlots\": [");
        for (int si = 0; si < pet.skillSlots.length; si++) {
            if (si > 0) sb.append(",");
            sb.append("[").append(pet.skillSlots[si][0]).append(",").append(pet.skillSlots[si][1]).append("]");
        }
        sb.append("]\n  }\n");
    }

    static void loadPetJson(PlayerAccount a, JsonValue root) {
        if (a == null || root == null) return;
        JsonValue petNode = root.get("pet");
        if (petNode == null || petNode.isNull() || !petNode.getBoolean("exists", false)) return;

        PlayerAccount.PetData pet = a.pet;
        pet.exists = true;
        pet.isElite = petNode.getBoolean("isElite", false);
        pet.name = petNode.getString("name", pet.isElite ? "Đệ tử Ưu Tú" : "Đệ tử");
        pet.classId = (byte) petNode.getInt("classId", 1);
        pet.level = Math.max(1, Math.min(80, petNode.getInt("level", 1)));
        pet.exp = Math.max(0L, petNode.getLong("exp", 0L));
        pet.tiemNang = Math.max(0L, petNode.getLong("tiemNang", 0L));
        pet.statSystemV80 = petNode.getBoolean("statSystemV80", false);
        pet.allocHpPts = Math.max(0, petNode.getInt("allocHpPts", 0));
        pet.allocKiPts = Math.max(0, petNode.getInt("allocKiPts", 0));
        pet.allocSdPts = Math.max(0, petNode.getInt("allocSdPts", 0));
        pet.allocDefPts = Math.max(0, petNode.getInt("allocDefPts", 0));
        pet.allocCritPts = Math.max(0, petNode.getInt("allocCritPts", 0));
        pet.bonusStatPoints = (int) Math.max(0L, Math.min((long) PlayerAccount.MAX_BONUS_STAT_POINTS, petNode.getLong("bonusStatPoints", 0L)));
        pet.potBooksUsed = Math.max(0, Math.min(PetCardService.MAX_POT_BOOKS, petNode.getInt("potBooksUsed", 0)));
        pet.nroHpg = Math.max(400L, petNode.getLong("nroHpg", 400L));
        pet.nroMpg = Math.max(400L, petNode.getLong("nroMpg", 400L));
        pet.nroDameg = Math.max(20L, petNode.getLong("nroDameg", 20L));
        pet.nroDefg = Math.max(0, petNode.getInt("nroDefg", 0));
        pet.nroCritg = Math.max(0, petNode.getInt("nroCritg", 1));
        pet.status = (byte) Math.max(0, Math.min(4, petNode.getInt("status", 0)));
        pet.fusionType = (byte) petNode.getInt("fusionType", 0);
        pet.fusionUntilMs = petNode.getLong("fusionUntilMs", 0L);
        pet.savedFusionRemMs = Math.max(0L, petNode.getLong("fusionRemMs", 0L));
        pet.savedLuongLongCdRemMs = Math.max(0L, petNode.getLong("luongLongCdRemMs", 0L));
        if (pet.status == 4 && pet.fusionType == 1) {
            if (pet.savedFusionRemMs <= 0L && pet.fusionUntilMs > System.currentTimeMillis()) {
                pet.savedFusionRemMs = pet.fusionUntilMs - System.currentTimeMillis();
            }
            if (pet.savedFusionRemMs < 500L) {
                pet.status = 0;
                pet.fusionType = 0;
                pet.fusionUntilMs = 0L;
                pet.savedFusionRemMs = 0L;
            }
        }
        PlayerAccount.readItemsJson(petNode.get("bodyItems"), pet.bodyItems);
        JsonValue ss = petNode.get("skillSlots");
        if (ss != null) {
            int si = 0;
            for (JsonValue sv = ss.child; sv != null && si < pet.skillSlots.length; sv = sv.next, si++) {
                if (sv.size >= 2) {
                    pet.skillSlots[si][0] = sv.get(0).asInt();
                    pet.skillSlots[si][1] = sv.get(1).asInt();
                }
            }
        }
        PetManager.sanitizeAndReconcileLoadedPet(a);
        PlayerAccount.recalcInlinePetStats(pet);
        pet.hp = petNode.has("hp") ? Math.max(0L, Math.min(pet.maxHp, petNode.getLong("hp", pet.maxHp))) : pet.maxHp;
        pet.mp = petNode.has("mp") ? Math.max(0L, Math.min(pet.maxMp, petNode.getLong("mp", pet.maxMp))) : pet.maxMp;
        pet.stamina = petNode.has("stamina")
            ? Math.max(0, Math.min(pet.maxStamina, petNode.getInt("stamina", pet.maxStamina)))
            : pet.maxStamina;
        if (petNode.has("hp") && pet.hp <= 0L && pet.reviveAtMs <= 0L) {
            pet.reviveAtMs = System.currentTimeMillis() + PetManager.PET_REVIVE_DELAY_MS;
        }
    }

    /** Trả về true nếu Sư phụ đang solo 1v1: Boss 1v1, Võ Đài ĐHVT hoặc PvP 1v1. */
    static boolean isMasterInSoloMode(GameWorld.ZoneInstance z, PlayerAccount master, long now) {
        if (master == null || master.isBoss || master.playerId <= 0) return false;
        if (FeatureFlags.ENABLE_PVP_DUEL && PlayerPvpDuelManager.isInActiveDuel(master.playerId)) return true;
        if (FeatureFlags.ENABLE_MARTIAL_ARTS_ARENA && MartialArtsArenaManager.isPlayerInArena(master.playerId)) return true;
        if (FeatureFlags.ENABLE_PRIVATE_DUEL_BOSS || FeatureFlags.ENABLE_MARTIAL_ARTS_ARENA) {
            for (BossAiManager.BossRuntime rt : BossSpawnSyncService.RUNTIMES_BY_PLAYER_ID.values()) {
                if (rt == null || !rt.isPrivateDuel() || rt.duelOwnerPlayerId != master.playerId) continue;
                if (rt.actor.hp <= 0L || rt.state == BossRuntime.STATE_REST || rt.state == BossRuntime.STATE_DYING) continue;
                if (rt.duelExpireAtMs > 0L && now >= rt.duelExpireAtMs) continue;
                if (!rt.isArenaBoss && !FeatureFlags.ENABLE_PRIVATE_DUEL_BOSS) continue;
                if (rt.isArenaBoss && !FeatureFlags.ENABLE_MARTIAL_ARTS_ARENA) continue;
                if (z == null || (rt.actor.mapId == z.mapId && rt.actor.zoneId == z.zoneId)) return true;
            }
        }
        return false;
    }

    /** Tính TNSM chuẩn NRO khi Đệ tử tự đánh quái: dùng cấp & % TNSM của chính Đệ tử, kèm x2 Bùa Đệ Tử #513. */
    static long computePetSelfCombatTiemNang(PlayerAccount master, GameWorld.LiveMob m, long dealt, long now) {
        if (master == null || master.pet == null || !master.pet.exists || m == null) return 0L;
        PlayerAccount.PetData pet = master.pet;
        if (m.templateId == 20) return 35L + (long) pet.level * 5L;
        if (m.templateId == 95) return Math.max(40L, Math.min(3500L, dealt / 2L + (long) pet.level * 12L));

        long effDmg = Math.min(Math.max(1L, dealt), Math.max(1L, m.maxHp));
        long base = Math.max(20L, Math.round(effDmg * 1.20));
        int levelDiff = m.level - pet.level;
        if (levelDiff > 5) base = (base * 125L) / 100L;
        else if (levelDiff < -5) base = base / 2L;
        int totalPetExpPct = Math.max(0, pet.bonusExpPct) + ItemOptionDiversityHelper.getPetTnsmBonusPct(master);
        if (totalPetExpPct > 0) base = Math.round(base * (1.0 + totalPetExpPct / 100.0));
        long eliteMult = m.isWorldBoss ? 5L : (m.variantId == 2 ? 3L : (m.variantId == 1 ? 2L : 1L));
        long tn = Math.max(5L, base * eliteMult);
        if (FeatureFlags.ENABLE_CHARM_SHOP && CharmShopManager.isFieldMobForWisdom(m)
                && CharmShopManager.hasCharm(master, CharmShopManager.CHARM_DISCIPLE, now)) {
            tn = Math.max(1L, tn * 2L);
        }
        return tn;
    }

    static int getPetSkillPiercePct(PlayerAccount.PetData pet, int skillId) {
        if (pet == null) return 0;
        if (WorldConfig.isPlayerMeleeSkill(skillId) || skillId == 6 || skillId == 40 || skillId == 41 || skillId == 44) {
            return Math.min(60, Math.max(0, pet.pierceMeleePct));
        }
        if (BossRuntime.isBeamPlayerSkill(skillId) || skillId == 43) {
            return Math.min(60, Math.max(0, pet.pierceKiPct));
        }
        return 0;
    }

    static void applyPetLeechOnHit(GameWorld.ZoneInstance z, PlayerAccount master, long dealt) {
        if (master == null || dealt <= 0L) return;
        synchronized (master) {
            PlayerAccount.PetData pet = master.pet;
            if (pet == null || !pet.exists || pet.hp <= 0L) return;
            if (pet.leechHpPct <= 0 && pet.leechKiPct <= 0) return;
            long prevHp = pet.hp, prevMp = pet.mp;
            if (pet.leechHpPct > 0) {
                long leechHp = Math.max(1L, Math.round(dealt * (pet.leechHpPct / 100.0)));
                pet.hp = Math.min(pet.maxHp, pet.hp + Math.min(leechHp, pet.maxHp / 5L));
            }
            if (pet.leechKiPct > 0) {
                long leechKi = Math.max(1L, Math.round(dealt * (pet.leechKiPct / 100.0)));
                pet.mp = Math.min(pet.maxMp, pet.mp + Math.min(leechKi, pet.maxMp / 5L));
            }
            if (pet.hp != prevHp || pet.mp != prevMp) {
                PetZoneSyncService.syncPetHpMpToZone(z, master);
                PetZoneSyncService.sendPetStatsOnly(master.conn, master);
            }
        }
    }

    static void applyPvpReflectToPet(GameWorld.ZoneInstance z, int petActorId, PlayerAccount victim, long dealt) {
        if (petActorId >= 0 || victim == null || victim.reflectPct <= 0 || dealt <= 1L) return;
        PlayerAccount master = CombatDamageEngine.findPlayerInZone(z, -petActorId);
        if (master == null && GameWorld.ZONES != null) master = PlayerTradeExecutor.findOnlinePlayer(-petActorId);
        if (master == null) return;
        synchronized (master) {
            PlayerAccount.PetData pet = master.pet;
            if (pet == null || !pet.exists || pet.hp <= 1L) return;
            int reflPct = Math.min(60, victim.reflectPct);
            long refl = Math.max(1L, (dealt * reflPct) / 100L);
            pet.hp = Math.max(1L, pet.hp - refl);
            PetZoneSyncService.syncPetHpMpToZone(z, master);
            PetZoneSyncService.sendPetStatsOnly(master.conn, master);
        }
    }

    /** Hồi HP/KI 5s (cộng thêm hpRegen/mpRegen từ đồ Đệ) và % mỗi 30s khi Đệ đang ở ngoài bản đồ. */
    static void tickPetMapRegen(GameWorld.ZoneInstance z, PlayerAccount master, PlayerAccount.PetData pet,
                                long now, long tickCounter) {
        if (z == null || master == null || pet == null || pet.status >= 3 || pet.hp <= 0L) return;
        boolean changed = false;
        if (tickCounter % 50L == 0L && (pet.hp < pet.maxHp || pet.mp < pet.maxMp)) {
            long prevHp = pet.hp, prevMp = pet.mp;
            pet.hp = Math.min(pet.maxHp, pet.hp + Math.max(20L, pet.maxHp / 40L) + Math.max(0L, pet.hpRegen));
            pet.mp = Math.min(pet.maxMp, pet.mp + Math.max(20L, pet.maxMp / 30L) + Math.max(0L, pet.mpRegen));
            changed = (pet.hp != prevHp || pet.mp != prevMp);
        }
        if (pet.regen30sHpPct > 0 || pet.regen30sKiPct > 0) {
            if (pet.last30sRegenMs == 0L) {
                pet.last30sRegenMs = now;
            } else if (now - pet.last30sRegenMs >= 30_000L) {
                pet.last30sRegenMs = now;
                long addHp = (pet.regen30sHpPct > 0) ? Math.round(pet.maxHp * pet.regen30sHpPct / 100.0) : 0L;
                long addMp = (pet.regen30sKiPct > 0) ? Math.round(pet.maxMp * pet.regen30sKiPct / 100.0) : 0L;
                long prevHp = pet.hp, prevMp = pet.mp;
                pet.hp = Math.min(pet.maxHp, pet.hp + addHp);
                pet.mp = Math.min(pet.maxMp, pet.mp + addMp);
                if (pet.hp != prevHp || pet.mp != prevMp) changed = true;
            }
        }
        if (changed) {
            PetZoneSyncService.syncPetHpMpToZone(z, master);
            PetZoneSyncService.sendPetStatsOnly(master.conn, master);
        }
    }

    /** Tìm mặt bục thực sự bên dưới chân với mép an toàn thụt vào trong (>=18px) để Đệ không bao giờ treo lơ lửng ngoài mép bục. */
    static float findStrictFootSurfaceY(DataMain.MapDef md, float x, float actorCenterY) {
        if (md == null) return actorCenterY;
        float footY = Math.max(0f, actorCenterY - 68f);
        float ceil = footY + 32f;
        float best = -1f;
        for (int i = 0, n = md.bounds.size(); i < n; i++) {
            DataMain.BoundRect b = md.bounds.get(i);
            if (b.type == 0 || b.type == 1) {
                if (b.w < 40f) continue;
                float inset = Math.min(18f, b.w * 0.22f);
                if (x >= b.cx - b.w * 0.5f + inset && x <= b.cx + b.w * 0.5f - inset) {
                    float top = b.cy + b.h * 0.5f;
                    if (top <= ceil && top > best && top < md.pixelH - 80f) best = top;
                }
            } else if (b.type == 2 && b.poly != null && b.poly.length >= 4) {
                float minPx = Float.MAX_VALUE, maxPx = -Float.MAX_VALUE, maxPy = -Float.MAX_VALUE;
                for (int k = 0; k + 1 < b.poly.length; k += 2) {
                    float vx = b.cx + b.poly[k], vy = b.cy + b.poly[k + 1];
                    if (vx < minPx) minPx = vx;
                    if (vx > maxPx) maxPx = vx;
                    if (vy > maxPy) maxPy = vy;
                }
                float inset = Math.min(18f, Math.max(0f, (maxPx - minPx) * 0.22f));
                if (x >= minPx + inset && x <= maxPx - inset && maxPy <= ceil && maxPy > best && maxPy < md.pixelH - 80f) {
                    best = maxPy;
                }
            }
        }
        return best > 0f ? (best + 68f) : -1f;
    }

    /** Chỉ xác nhận Sư phụ đã chạm đất ổn định khi không bay, chân sát mặt sàn <=20px và đứng/chạy êm >=450ms (tránh tốc biến sớm giữa không trung). */
    static boolean updateMasterLandedStable(PlayerAccount master, PlayerAccount.PetData pet, float masterSurfY, long now) {
        boolean onGround = !master.isFlying && Math.abs(master.y - masterSurfY) <= 20f;
        boolean steadyY = !Float.isNaN(pet.lastMasterStableY) && Math.abs(master.y - pet.lastMasterStableY) <= 4.0f;
        pet.lastMasterStableY = master.y;
        if (!onGround || !steadyY) {
            pet.masterLandedSinceMs = 0L;
            return false;
        }
        if (pet.masterLandedSinceMs <= 0L) {
            pet.masterLandedSinceMs = now;
            return false;
        }
        return (now - pet.masterLandedSinceMs) >= 450L;
    }
}
