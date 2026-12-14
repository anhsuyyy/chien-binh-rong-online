package tlr.server;

/**
 * Xử lý Đệ tử nhận sát thương từ Quái / Boss, Khiên Năng Lượng 1.0x (giữ HP >= 1),
 * cơ chế Trả thù khi Sư phụ bị đánh, dựng proxy combatant cho Boss AI và trạng thái tử vong (30s hồi sinh).
 */
final class PetCombatDamageHandler {
    private PetCombatDamageHandler() {}

    static void onMasterAttackedByActor(GameWorld.ZoneInstance z, PlayerAccount master,
                                        int attackerActorId, String attackerName, long now) {
        if (z == null || master == null || master.hp <= 0L || attackerActorId <= 0 || attackerActorId == master.playerId) {
            return;
        }
        if (attackerActorId >= PrivateDuelBossManager.PRIVATE_DUEL_PLAYER_ID_BASE) {
            BossAiManager.BossRuntime br = BossAiManager.getBossByPlayerId(attackerActorId);
            if (br != null && br.isPrivateDuel() && br.duelOwnerPlayerId != master.playerId) return;
        }
        if (!PetZoneSyncService.isPetVisibleInWorld(master)) return;
        PlayerAccount.PetData pet = master.pet;
        if (pet == null || pet.hp <= 0L || (pet.status != 1 && pet.status != 2)) {
            return;
        }
        String cleanName = PetZoneSyncService.stripColorTagsAndPrefix(attackerName);
        if (cleanName.isEmpty()) {
            cleanName = (attackerActorId >= 100_000) ? "Boss" : "Ngươi";
        }
        boolean switchedTarget = (pet.revengeTargetActorId != attackerActorId);
        pet.revengeTargetActorId = attackerActorId;
        pet.revengeUntilMs = now + 30_000L;
        pet.lastTargetMobId = 0;

        if (switchedTarget || (now - pet.lastRevengeChatMs >= 8_000L)) {
            pet.lastRevengeChatTargetId = attackerActorId;
            pet.lastRevengeChatMs = now;
            PetZoneSyncService.broadcastPetChat(z, master, "Ngươi làm ta nổi giận rồi, " + cleanName);
        }
    }

    static void applyMobHitToPet(GameWorld.ZoneInstance z, PlayerAccount master, GameWorld.LiveMob m, long baseAtk, long now) {
        if (z == null || master == null) return;
        synchronized (master) {
            if (!PetZoneSyncService.isPetVisibleInWorld(master)) return;
            PlayerAccount.PetData pet = master.pet;
            if (pet == null || pet.hp <= 0L) return;

            long rawDmg = Math.max(5L, baseAtk - pet.defense);
            if (m.level - pet.level > 5) {
                rawDmg *= 2L;
            }
            if (FeatureFlags.ENABLE_CHARM_SHOP && CharmShopManager.hasCharm(master, CharmShopManager.CHARM_DISCIPLE, now)) {
                rawDmg = Math.max(1L, rawDmg / 2L);
            }

            final int petId = -Math.abs(master.playerId);
            boolean shieldHeld = false;
            if (now < pet.shieldUntilMs) {
                if (rawDmg > pet.maxHp) {
                    pet.shieldUntilMs = 0L;
                    z.broadcast(18, out -> {
                        out.writeInt(petId);
                        out.writeByte(16);
                        out.writeByte(1);
                    });
                }
                rawDmg = 1L;
                shieldHeld = true;
            }

            final long dealt = rawDmg;
            if (shieldHeld) {
                pet.hp = Math.max(1L, pet.hp - 1L);
            } else {
                pet.hp = Math.max(0L, pet.hp - dealt);
            }

            z.broadcast(92, out -> {
                out.writeByte(4);
                out.writeInt(m.mobId);
                out.writeInt(petId);
                out.writeLong(dealt);
            });
            PetZoneSyncService.syncPetHpMpToZone(z, master);

            if (pet.hp <= 0L) {
                m.aggroPlayerId = -1;
                m.aggroUntilMs = 0L;
                handlePetKilledByEnemy(z, master, now, "Sư phụ ơi cứu con với, con kiệt sức rồi!");
            } else if (now - pet.lastInfoSyncMs >= 900L) {
                PetZoneSyncService.sendPetStatsOnly(master.conn, master);
            }
        }
    }

    static PlayerAccount buildLivePetCombatant(PlayerAccount master) {
        if (!PetZoneSyncService.isPetVisibleInWorld(master)) return null;
        PlayerAccount.PetData pet = master.pet;
        if (pet == null || pet.hp <= 0L) return null;
        PlayerAccount c = new PlayerAccount();
        c.playerId = -Math.abs(master.playerId);
        c.petOwnerMaster = master;
        String cleanName = (pet.name != null && !pet.name.trim().isEmpty())
            ? pet.name.trim().replace("#", "")
            : ("Đệ tử " + PetProfileGrowthService.getPetSpeciesName(pet));
        c.name = cleanName;
        c.mapId = master.mapId;
        c.zoneId = master.zoneId;
        c.x = pet.x != 0f ? pet.x : (master.x - 48f);
        c.y = pet.y != 0f ? pet.y : master.y;
        c.isFlying = pet.isFlying;
        c.hp = pet.hp;
        c.maxHp = Math.max(1L, pet.maxHp);
        c.mp = pet.mp;
        c.maxMp = Math.max(1L, pet.maxMp);
        c.defense = Math.max(0L, pet.defense);
        c.dodgePct = pet.dodgePct;
        c.reflectPct = pet.reflectPct;
        c.shieldUntilMs = pet.shieldUntilMs;
        c.blindUntilMs = pet.blindUntilMs;
        return c;
    }

    static boolean applyBossSkillDamageToPet(GameWorld.ZoneInstance z, PlayerAccount master,
                                             BossAiManager.BossRuntime rt, long dealt, long now) {
        return applyBossSkillDamageToPet(z, master, rt, dealt, now, false);
    }

    static boolean applyBossSkillDamageToPet(GameWorld.ZoneInstance z, PlayerAccount master,
                                             BossAiManager.BossRuntime rt, long dealt, long now, boolean shieldAbsorbed) {
        if (z == null || master == null || rt == null || dealt <= 0L) return false;
        synchronized (master) {
            if (!PetZoneSyncService.isPetVisibleInWorld(master)) return false;
            PlayerAccount.PetData pet = master.pet;
            if (pet == null || pet.hp <= 0L) return false;

            if (shieldAbsorbed || (dealt == 1L && pet.shieldUntilMs > now)) {
                pet.hp = Math.max(1L, pet.hp - 1L);
            } else {
                pet.hp = Math.max(0L, pet.hp - dealt);
                if (rt.spec.burnKiPct > 0 && pet.hp > 0L) {
                    long kiBurn = Math.max(1L, (pet.maxMp * rt.spec.burnKiPct) / 100L);
                    pet.mp = Math.max(0L, pet.mp - kiBurn);
                }
                if (pet.reflectPct > 0 && dealt > 1L && rt.actor.hp > 1L) {
                    long refl = Math.max(1L, (dealt * pet.reflectPct) / 100L);
                    rt.actor.hp = Math.max(1L, rt.actor.hp - refl);
                }
            }
            PetZoneSyncService.syncPetHpMpToZone(z, master);

            if (pet.hp <= 0L) {
                handlePetKilledByEnemy(z, master, now, "Sư phụ ơi Boss mạnh quá, cứu con với!");
                return true;
            } else if (now - pet.lastInfoSyncMs >= 900L) {
                PetZoneSyncService.sendPetStatsOnly(master.conn, master);
            }
            return false;
        }
    }

    static void handlePetKilledByEnemy(GameWorld.ZoneInstance z, PlayerAccount master, long now, String deathChat) {
        if (master == null || master.pet == null) return;
        PlayerAccount.PetData pet = master.pet;
        final int petId = -Math.abs(master.playerId);
        boolean wasMonkey = pet.isMonkey;
        boolean hadMobMe = (pet.mobMeUntilMs > 0L);
        boolean hadShield = (pet.shieldUntilMs > 0L);
        if (pet.ttnlUntilMs > 0L) {
            pet.ttnlUntilMs = 0L;
            if (z != null) z.broadcast(18, out -> { out.writeInt(petId); out.writeByte(21); out.writeByte(1); });
        }
        if (pet.clientStunLocked || pet.blindUntilMs > 0L) {
            pet.clientStunLocked = false;
            pet.blindUntilMs = 0L;
            if (z != null) {
                z.broadcast(79, out -> {
                    out.writeByte(12);
                    out.writeInt(petId);
                    out.writeBoolean(false);
                });
            }
        }
        if (wasMonkey) {
            pet.isMonkey = false;
            pet.monkeyUntilMs = 0L;
            PlayerAccount.recalcInlinePetStats(pet);
            pet.hp = 0L;
            if (z != null) {
                z.broadcast(18, out -> { out.writeInt(petId); out.writeByte(7); out.writeByte(2); });
                PetZoneSyncService.broadcastPetAppearanceInZone(z, master);
            }
        }
        if (hadShield && z != null) {
            z.broadcast(18, out -> { out.writeInt(petId); out.writeByte(16); out.writeByte(1); });
        }
        if (hadMobMe && z != null) {
            z.broadcast(18, out -> { out.writeInt(petId); out.writeByte(43); out.writeByte(2); });
        }
        pet.shieldUntilMs = 0L;
        pet.mobMeUntilMs = 0L;
        pet.huytSaoUntilMs = 0L; pet.huytSaoHpBonusPct = 0;
        pet.revengeTargetActorId = 0;
        pet.revengeUntilMs = 0L;
        pet.lastTargetMobId = 0;
        ++pet.pendingFusionSeq;
        pet.pendingFusion = false;
        pet.stuckTargetKey = 0;
        pet.stuckSinceMs = 0L;
        pet.stuckBestDist = Double.MAX_VALUE;
        pet.reviveAtMs = now + 30_000L;
        if (z != null && deathChat != null && !deathChat.isEmpty()) {
            PetZoneSyncService.broadcastPetChat(z, master, deathChat);
        }
        PetZoneSyncService.sendPetFullInfo(master.conn, master);
    }

    /** Xóa toàn bộ buff/trạng thái tạm trên Đệ tử trước khi Hợp thể để Đệ tử về đúng chỉ số chuẩn. */
    static void clearAllPetBuffsBeforeFusionLocked(GameWorld.ZoneInstance z, PlayerAccount master) {
        if (master == null || master.pet == null || !master.pet.exists) return;
        PlayerAccount.PetData pet = master.pet;
        final int petId = -Math.abs(master.playerId);
        if (z != null) {
            if (pet.isMonkey) z.broadcast(18, out -> { out.writeInt(petId); out.writeByte(7); out.writeByte(2); });
            if (pet.shieldUntilMs > 0L) z.broadcast(18, out -> { out.writeInt(petId); out.writeByte(16); out.writeByte(1); });
            if (pet.mobMeUntilMs > 0L) z.broadcast(18, out -> { out.writeInt(petId); out.writeByte(43); out.writeByte(2); });
            if (pet.ttnlUntilMs > 0L) z.broadcast(18, out -> { out.writeInt(petId); out.writeByte(21); out.writeByte(1); });
            if (pet.clientStunLocked || pet.blindUntilMs > 0L) z.broadcast(79, out -> { out.writeByte(12); out.writeInt(petId); out.writeBoolean(false); });
        }
        pet.isMonkey = false; pet.monkeyUntilMs = 0L; pet.ssjLevel = 0;
        pet.huytSaoUntilMs = 0L; pet.huytSaoHpBonusPct = 0;
        pet.shieldUntilMs = 0L; pet.mobMeUntilMs = 0L; pet.ttnlUntilMs = 0L; pet.lastTtnlTickMs = 0L;
        pet.blindUntilMs = 0L; pet.clientStunLocked = false;
        PlayerAccount.recalcInlinePetStats(pet);
    }

    static void tickPetHuytSaoExpiry(GameWorld.ZoneInstance z, PlayerAccount master, long now) {
        if (master == null || master.pet == null || master.pet.huytSaoUntilMs <= 0L || now < master.pet.huytSaoUntilMs) return;
        master.pet.huytSaoUntilMs = 0L; master.pet.huytSaoHpBonusPct = 0;
        PlayerAccount.recalcInlinePetStats(master.pet);
        PetZoneSyncService.syncPetHpMpToZone(z, master); PetZoneSyncService.sendPetStatsOnly(master.conn, master);
    }
}
