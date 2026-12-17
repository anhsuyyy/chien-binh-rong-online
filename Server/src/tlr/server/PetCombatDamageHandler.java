package tlr.server;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Xử lý Đệ tử nhận sát thương từ Quái / Boss (Né đòn, Phản ST, Sôcôla, đánh thức Ngủ),
 * Khiên Năng Lượng 1.0x (giữ HP >= 1), PvP CC (#3/#42/#45/#47), Trả thù và tử vong (60s hồi sinh).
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
        if (!PetZoneSyncService.isPetVisibleInWorld(master) || PetNroParityHelper.isMasterInSoloMode(z, master, now)) return;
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
            if (pet == null || pet.hp <= 0L || PetNroParityHelper.isMasterInSoloMode(z, master, now)) return;

            final int petId = -Math.abs(master.playerId);
            if (pet.dodgePct > 0 && ThreadLocalRandom.current().nextInt(100) < pet.dodgePct) {
                z.broadcast(92, out -> { out.writeByte(4); out.writeInt(m.mobId); out.writeInt(petId); out.writeLong(0L); });
                return;
            }
            if (now < pet.sleepUntilMs) wakeSleepingPetOnHit(z, master, now);

            long rawDmg = Math.max(5L, baseAtk - pet.defense);
            if (m.customAttack <= 0L && m.level - pet.level > 5) {
                rawDmg *= 2L;
            }
            if (now < pet.socolaUntilMs && pet.socolaBonusPct > 0) {
                rawDmg = Math.max(1L, Math.round(rawDmg * (1.0 + pet.socolaBonusPct / 100.0)));
            }
            if (FeatureFlags.ENABLE_CHARM_SHOP && CharmShopManager.hasCharm(master, CharmShopManager.CHARM_DISCIPLE, now)) {
                rawDmg = Math.max(1L, rawDmg / 2L);
            }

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
            if (!shieldHeld && pet.reflectPct > 0 && dealt > 1L && m.hp > 1L && m.templateId != 20 && m.templateId != 95) {
                long refl = Math.max(1L, (dealt * pet.reflectPct) / 100L);
                m.hp = Math.max(1L, m.hp - refl);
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
        GameWorld.ZoneInstance z = (master.currentZone != null && master.currentZone.mapId == master.mapId && master.currentZone.zoneId == master.zoneId)
            ? master.currentZone
            : (GameWorld.ZONES != null ? GameWorld.getZone(master.mapId, master.zoneId) : null);
        if (PetNroParityHelper.isMasterInSoloMode(z, master, System.currentTimeMillis())) return null;
        synchronized (pet) {
            PlayerAccount c = pet.cachedCombatantView;
            if (c == null) {
                c = new PlayerAccount();
                pet.cachedCombatantView = c;
            }
            c.playerId = -Math.abs(master.playerId);
            c.petOwnerMaster = master;
            String cleanName = (pet.name != null && !pet.name.trim().isEmpty())
                ? pet.name.trim().replace("#", "")
                : ("Đệ tử " + PetProfileGrowthService.getPetSpeciesName(pet));
            c.name = cleanName;
            c.mapId = master.mapId;
            c.zoneId = master.zoneId;
            c.x = pet.x != 0f ? pet.x : (master.x - PetAiLoopService.FOLLOW_STAND_GAP_X);
            c.y = pet.y != 0f ? pet.y : master.y;
            c.isFlying = pet.isFlying;
            c.hp = pet.hp;
            c.maxHp = Math.max(1L, pet.maxHp);
            c.mp = pet.mp;
            c.maxMp = Math.max(1L, pet.maxMp);
            c.attack = Math.max(0L, pet.attack);
            c.defense = Math.max(0L, pet.defense);
            c.crit = pet.crit;
            c.dodgePct = pet.dodgePct;
            c.reflectPct = pet.reflectPct;
            c.pkType = master.pkType;
            c.clanId = master.clanId;
            c.shieldUntilMs = pet.shieldUntilMs;
            c.blindUntilMs = pet.blindUntilMs;
            c.sleepUntilMs = pet.sleepUntilMs;
            c.bindUntilMs = pet.bindUntilMs;
            return c;
        }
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
            if (pet == null || pet.hp <= 0L || PetNroParityHelper.isMasterInSoloMode(z, master, now)) return false;
            if (!shieldAbsorbed && dealt > 0L && now < pet.sleepUntilMs) wakeSleepingPetOnHit(z, master, now);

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
        clearAllPetCc(z, master, true);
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
        pet.mobMeUntilMs = 0L; pet.mobMeLevel = 0;
        pet.huytSaoUntilMs = 0L; pet.huytSaoHpBonusPct = 0;
        pet.revengeTargetActorId = 0;
        pet.revengeUntilMs = 0L;
        pet.lastTargetMobId = 0;
        ++pet.pendingFusionSeq;
        pet.pendingFusion = false;
        pet.stuckTargetKey = 0;
        pet.stuckSinceMs = 0L;
        pet.stuckBestDist = Double.MAX_VALUE;
        pet.reviveAtMs = now + PetManager.PET_REVIVE_DELAY_MS;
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
        }
        clearAllPetCc(z, master, true);
        pet.isMonkey = false; pet.monkeyUntilMs = 0L; pet.ssjLevel = 0;
        pet.huytSaoUntilMs = 0L; pet.huytSaoHpBonusPct = 0;
        pet.shieldUntilMs = 0L; pet.mobMeUntilMs = 0L; pet.mobMeLevel = 0; pet.ttnlUntilMs = 0L; pet.lastTtnlTickMs = 0L;
        PlayerAccount.recalcInlinePetStats(pet);
    }

    static void tickPetHuytSaoExpiry(GameWorld.ZoneInstance z, PlayerAccount master, long now) {
        if (master == null || master.pet == null || master.pet.huytSaoUntilMs <= 0L || now < master.pet.huytSaoUntilMs) return;
        master.pet.huytSaoUntilMs = 0L; master.pet.huytSaoHpBonusPct = 0;
        PlayerAccount.recalcInlinePetStats(master.pet);
        PetZoneSyncService.syncPetHpMpToZone(z, master); PetZoneSyncService.sendPetStatsOnly(master.conn, master);
    }

    static boolean isPetCrowdControlled(PlayerAccount.PetData pet, long now) {
        return pet != null && (now < pet.blindUntilMs || now < pet.sleepUntilMs || now < pet.bindUntilMs || now < pet.socolaUntilMs);
    }

    static void clearExpiredPetCc(PlayerAccount.PetData pet, long now) {
        if (pet == null) return;
        if (pet.blindUntilMs > 0L && now >= pet.blindUntilMs) pet.blindUntilMs = 0L;
        if (pet.sleepUntilMs > 0L && now >= pet.sleepUntilMs) pet.sleepUntilMs = 0L;
        if (pet.bindUntilMs > 0L && now >= pet.bindUntilMs) pet.bindUntilMs = 0L;
        if (pet.socolaUntilMs > 0L && now >= pet.socolaUntilMs) { pet.socolaUntilMs = 0L; pet.socolaBonusPct = 0; }
    }

    static void clearAllPetCc(GameWorld.ZoneInstance z, PlayerAccount master, boolean notifyPackets) {
        if (master == null || master.pet == null) return;
        PlayerAccount.PetData pet = master.pet;
        final int petId = -Math.abs(master.playerId);
        boolean hadBlind = pet.clientStunLocked || pet.blindUntilMs > 0L;
        boolean hadSleep = pet.sleepUntilMs > 0L, hadBind = pet.bindUntilMs > 0L;
        boolean hadAnyCc = hadBlind || hadSleep || hadBind || pet.socolaUntilMs > 0L || pet.socolaBonusPct > 0;
        pet.blindUntilMs = 0L; pet.sleepUntilMs = 0L; pet.bindUntilMs = 0L;
        pet.socolaUntilMs = 0L; pet.socolaBonusPct = 0; pet.clientStunLocked = false;
        if (z != null) {
            GameWorld.releaseTroiOnTarget(z, (byte) 1, petId);
            if (notifyPackets) {
                if (hadBlind) z.broadcast(79, out -> { out.writeByte(12); out.writeInt(petId); out.writeBoolean(false); });
                if (hadSleep) z.broadcast(80, out -> { out.writeByte(5); out.writeByte(0); out.writeInt(petId); out.writeInt(0); });
                if (hadBind) z.broadcast(80, out -> { out.writeByte(6); out.writeByte(0); out.writeInt(petId); out.writeInt(0); });
                if (hadAnyCc) z.broadcast(92, out -> { out.writeByte(94); out.writeInt(petId); });
            }
        }
    }

    static void wakeSleepingPetOnHit(GameWorld.ZoneInstance z, PlayerAccount master, long now) {
        if (master == null || master.pet == null || now >= master.pet.sleepUntilMs) return;
        master.pet.sleepUntilMs = 0L;
        if (z != null) {
            final int petId = -Math.abs(master.playerId);
            z.broadcast(80, out -> { out.writeByte(5); out.writeByte(0); out.writeInt(petId); out.writeInt(0); });
            z.broadcast(18, out -> { out.writeInt(petId); out.writeByte(42); out.writeByte(2); out.writeByte(1); out.writeInt(petId); });
        }
    }

    private static void interruptPetTtnlLocked(GameWorld.ZoneInstance z, PlayerAccount.PetData pet, int petId) {
        if (pet.ttnlUntilMs > 0L) {
            pet.ttnlUntilMs = 0L;
            z.broadcast(18, out -> { out.writeInt(petId); out.writeByte(21); out.writeByte(1); });
        }
    }

    static boolean applyPvpCcToPet(GameWorld.ZoneInstance z, PlayerAccount caster, PlayerAccount master,
                                   int skillId, int durMs, int bonusPct, long now) {
        if (z == null || caster == null || master == null || PetNroParityHelper.isMasterInSoloMode(z, master, now)
                || !CombatDamageEngine.canPlayerAttackPlayer(caster, master, now)) return false;
        final int petId = -Math.abs(master.playerId);
        synchronized (master) {
            PlayerAccount.PetData pet = master.pet;
            if (!PetZoneSyncService.isPetVisibleInWorld(master) || pet == null || pet.hp <= 0L) return false;
            if (now < pet.shieldUntilMs) {
                if (caster.conn != null) PacketWriter.sendToast(caster.conn, "Mục tiêu đang bật Khiên năng lượng!");
                return false;
            }
            if (skillId == 42) {
                pet.sleepUntilMs = now + durMs;
                interruptPetTtnlLocked(z, pet, petId);
                z.broadcast(80, out -> { out.writeByte(5); out.writeByte(0); out.writeInt(petId); out.writeInt(durMs); });
                z.broadcast(18, out -> { out.writeInt(caster.playerId); out.writeByte(42); out.writeByte(0); out.writeByte(1); out.writeInt(petId); out.writeInt(durMs); });
                onMasterAttackedByActor(z, master, caster.playerId, caster.name, now);
                return true;
            }
            if (skillId == 45) {
                z.broadcast(18, out -> { out.writeInt(caster.playerId); out.writeByte(45); out.writeByte(0); out.writeByte(1); out.writeInt(petId); out.writeInt(durMs); });
                onMasterAttackedByActor(z, master, caster.playerId, caster.name, now);
                GameWorld.schedule(() -> {
                    synchronized (master) {
                        long tNow = System.currentTimeMillis();
                        if (GameWorld.getZone(master.mapId, master.zoneId) != z || !PetZoneSyncService.isPetVisibleInWorld(master)
                                || master.pet == null || master.pet.hp <= 0L || tNow < master.pet.shieldUntilMs) return;
                        master.pet.socolaUntilMs = tNow + durMs;
                        master.pet.socolaBonusPct = bonusPct;
                        interruptPetTtnlLocked(z, master.pet, petId);
                    }
                }, 320);
                return true;
            }
            if (skillId == 47) {
                GameWorld.releaseTroiOnTarget(z, (byte) 1, petId);
                caster.holdingTroiUntilMs = now + durMs; caster.holdingTroiStartedAtMs = now;
                caster.holdingTroiTargetType = 1; caster.holdingTroiTargetId = petId;
                caster.holdingTroiStartX = caster.x; caster.holdingTroiStartY = caster.y;
                pet.bindUntilMs = now + durMs;
                interruptPetTtnlLocked(z, pet, petId);
                z.broadcast(80, out -> { out.writeByte(6); out.writeByte(0); out.writeInt(petId); out.writeInt(durMs); });
                z.broadcast(18, out -> { out.writeInt(caster.playerId); out.writeByte(47); out.writeByte(0); out.writeByte(1); out.writeInt(petId); out.writeInt(durMs); });
                PacketWriter.sendHudBuffTimers(caster);
                onMasterAttackedByActor(z, master, caster.playerId, caster.name, now);
                return true;
            }
        }
        return false;
    }

    static void onTroiReleasedOnPet(GameWorld.ZoneInstance z, int petId) {
        if (z == null || petId >= 0) return;
        PlayerAccount master = GameWorld.findPlayerInZone(z, -petId);
        if (master != null) {
            synchronized (master) {
                if (master.pet != null) master.pet.bindUntilMs = 0L;
            }
        }
    }
}
