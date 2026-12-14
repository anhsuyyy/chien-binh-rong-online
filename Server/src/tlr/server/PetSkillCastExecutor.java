package tlr.server;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Kiểm tra hồi chiêu / KI và thi triển toàn bộ kỹ năng của Đệ tử
 * (Cận chiến #1/#38/#39, Chưởng 1.0s CD #33/#34/#35, TDHS #3, TTNL #37, Liên hoàn #44, Khỉ #7, Khiên #16, Đẻ trứng #43, Huýt sáo #46).
 */
final class PetSkillCastExecutor {
    private PetSkillCastExecutor() {}

    static long getPetSkillCooldownMs(PlayerAccount.PetData pet, int sid, int slv) {
        if (sid == 33 || sid == 34 || sid == 35) return PetManager.FIXED_PET_BEAM_CD_MS;
        if (WorldConfig.isPlayerMeleeSkill(sid)) return 500L;
        if (sid == 44) return 1000L;
        DataMain.SkillTemplateDef st = DataMain.SKILLS.get(sid);
        DataMain.SkillLevelDef lvDef = st != null ? st.getLevel(slv) : null;
        return lvDef != null ? Math.max(1000L, lvDef.cooldownMs) : 3000L;
    }

    static boolean isPetSkillCooldownReady(PlayerAccount.PetData pet, int sid, long now) {
        int slv = resolvePetSkillLevel(pet, sid);
        long cd = getPetSkillCooldownMs(pet, sid, slv);
        long last = pet.lastSkillUseMs.getOrDefault(sid, 0L);
        return now - last >= cd;
    }

    static boolean hasPetManaForSkill(PlayerAccount.PetData pet, int sid) {
        int slv = resolvePetSkillLevel(pet, sid);
        DataMain.SkillTemplateDef st = DataMain.SKILLS.get(sid);
        DataMain.SkillLevelDef lvDef = st != null ? st.getLevel(slv) : null;
        long mpNeed = 0L;
        if (lvDef != null && lvDef.manaCost > 0) {
            mpNeed = (lvDef.manaType == 2) ? (pet.maxMp * lvDef.manaCost / 100L) : lvDef.manaCost;
        }
        return pet.mp >= mpNeed;
    }

    private static int resolvePetSkillLevel(PlayerAccount.PetData pet, int sid) {
        for (int[] pair : pet.skillSlots) {
            if (pair[0] == sid) return Math.max(1, pair[1]);
        }
        return 1;
    }

    static void executePetSkillCast(GameWorld.ZoneInstance z, PlayerAccount master, int skillId,
                                    BossAiManager.BossRuntime targetBoss, PlayerAccount targetPlayer,
                                    GameWorld.LiveMob targetMob, long now) {
        PlayerAccount.PetData pet = master.pet;
        int slv = resolvePetSkillLevel(pet, skillId);
        DataMain.SkillTemplateDef st = DataMain.SKILLS.get(skillId);
        DataMain.SkillLevelDef lvDef = st != null ? st.getLevel(slv) : null;
        if (lvDef != null && lvDef.manaCost > 0 && skillId != 37) {
            long mpNeed = (lvDef.manaType == 2) ? (pet.maxMp * lvDef.manaCost / 100L) : lvDef.manaCost;
            pet.mp = Math.max(0L, pet.mp - mpNeed);
        }
        pet.lastSkillUseMs.put(skillId, now);
        pet.lastAttackMs = now;
        pet.lastCastAnimLockMs = (skillId == 33 || skillId == 34 || skillId == 35) ? 620L
            : ((skillId == 40 || skillId == 44) ? 440L : (WorldConfig.isPlayerMeleeSkill(skillId) ? 260L : 550L));
        boolean hasDiscipleCharm = FeatureFlags.ENABLE_CHARM_SHOP && CharmShopManager.hasCharm(master, CharmShopManager.CHARM_DISCIPLE, now);
        int stamStep = hasDiscipleCharm ? 10 : 4;
        if (++pet.staminaHitCounter >= stamStep) {
            pet.staminaHitCounter = 0;
            pet.stamina = Math.max(0, pet.stamina - 1);
        }
        final int petId = -Math.abs(master.playerId);
        final int clampedLv = Math.max(1, Math.min(7, slv));

        if (tryExecuteSelfOrUtilitySkill(z, master, pet, petId, skillId, clampedLv, targetBoss, targetPlayer, now)) {
            return;
        }
        if (targetBoss == null && targetPlayer == null && targetMob == null) return;

        int dmgPct = lvDef != null && lvDef.damagePercent > 0 ? lvDef.damagePercent : 120;
        if (skillId == 40) {
            pet.hp = Math.max(1L, pet.hp - Math.max(1L, pet.maxHp / 10L));
        }
        boolean isCrit = pet.isMonkey || ThreadLocalRandom.current().nextInt(1000) < pet.crit;
        double critMult = isCrit ? (1.0 + pet.critDmgPct / 1000.0) : 1.0;
        long rawDmg = Math.max(1L, Math.round(pet.attack * (dmgPct / 100.0) * critMult));

        final boolean hitBoss = (targetBoss != null);
        final boolean hitPlayer = (!hitBoss && targetPlayer != null);
        final boolean hitActor = (hitBoss || hitPlayer);
        final byte primType = (byte) (hitActor ? 1 : 0);
        final int primId = hitBoss ? targetBoss.actor.playerId : (hitPlayer ? targetPlayer.playerId : targetMob.mobId);
        boolean isBeamCast = (skillId == 33 || skillId == 34 || skillId == 35);
        boolean hasMobMe = (pet.mobMeUntilMs > now && pet.mobMeLevel > 0);
        long mobMeRaw = hasMobMe ? Math.max(1L, Math.round(pet.attack * (NroSkillPvpHelper.getMobMeDamagePct(pet.mobMeLevel) / 100.0))) : 0L;
        long dealt, mobMeDmg = 0L;
        if (hitBoss) {
            if (!PrivateDuelBossManager.canPlayerDamageBoss(targetBoss, master, false, false)) return;
            dealt = BossAiManager.applyPlayerHitToBoss(z, master, petId, targetBoss, rawDmg, false, 120, now, skillId, false);
            if (hasMobMe && BossAiManager.isBossAttackableInZone(targetBoss, z)) {
                mobMeDmg = BossAiManager.applyPlayerHitToBoss(z, master, petId, targetBoss, mobMeRaw, false, isBeamCast ? 580 : 180, now, 43, false);
            }
            long totalBossDealt = dealt + mobMeDmg;
            long petBossExp = Math.max(30L, Math.min(totalBossDealt / 2L, 25_000L));
            if (isBeamCast) {
                GameWorld.schedule(() -> {
                    synchronized (master) { PetProfileGrowthService.addPetExp(z, master, petBossExp); }
                    ClanPartyFarmService.sharePetHitExpToClanAllies(z, master, targetBoss.mob, totalBossDealt, petBossExp);
                }, 520L);
            } else {
                PetProfileGrowthService.addPetExp(z, master, petBossExp);
                ClanPartyFarmService.sharePetHitExpToClanAllies(z, master, targetBoss.mob, totalBossDealt, petBossExp);
            }
        } else if (hitPlayer) {
            int petPierce = PetNroParityHelper.getPetSkillPiercePct(pet, skillId);
            dealt = CombatDamageEngine.applyActorHitToPlayer(z, petId, pet.name, targetPlayer, rawDmg, isCrit, isBeamCast ? 420 : 160, now, false, false, petPierce);
            if (hasMobMe && targetPlayer.hp > 0L) {
                mobMeDmg = CombatDamageEngine.applyActorHitToPlayer(z, petId, pet.name, targetPlayer, mobMeRaw, false, isBeamCast ? 480 : 220, now, false, false, PetNroParityHelper.getPetSkillPiercePct(pet, 43));
            }
            if (targetPlayer.hp <= 0L && pet.revengeTargetActorId == targetPlayer.playerId) {
                pet.revengeTargetActorId = 0;
                pet.revengeUntilMs = 0L;
            }
        } else {
            final boolean fromFieldMob = CharmShopManager.isFieldMobForWisdom(targetMob);
            if (hasDiscipleCharm && fromFieldMob) rawDmg *= 2L;
            dealt = GameWorld.applyDirectPetDamageToMob(z, master, targetMob, rawDmg, now, isBeamCast ? 520 : 0);
            if (hasMobMe && targetMob.hp > 0L) {
                long mRaw = (hasDiscipleCharm && fromFieldMob) ? (mobMeRaw * 2L) : mobMeRaw;
                mobMeDmg = GameWorld.applyDirectPetDamageToMob(z, master, targetMob, mRaw, now, isBeamCast ? 580 : 60);
            }
            if (targetMob.hp <= 0L && pet.lastTargetMobId == targetMob.mobId) {
                pet.lastTargetMobId = 0;
            }
            final long mobDealt = dealt + mobMeDmg;
            final long finalTn = PetNroParityHelper.computePetSelfCombatTiemNang(master, targetMob, mobDealt, now);
            if (isBeamCast) {
                GameWorld.schedule(() -> {
                    synchronized (master) { PetProfileGrowthService.addPetExp(z, master, finalTn, fromFieldMob); }
                    ClanPartyFarmService.sharePetHitExpToClanAllies(z, master, targetMob, mobDealt, finalTn);
                }, 520L);
            } else {
                PetProfileGrowthService.addPetExp(z, master, finalTn, fromFieldMob);
                ClanPartyFarmService.sharePetHitExpToClanAllies(z, master, targetMob, mobDealt, finalTn);
            }
        }

        final int castSid = skillId;
        final long finalDealt = dealt;
        final long finalMobMeDmg = mobMeDmg;
        final int hitCount = (finalMobMeDmg > 0L) ? 2 : 1;
        final byte critByte = (byte) (isCrit ? 1 : 0);
        boolean isV2Wave = (castSid == 33 || castSid == 34 || castSid == 35 || castSid == 40 || castSid == 44);
        z.broadcast(18, out -> {
            out.writeInt(petId);
            out.writeByte(castSid);
            if (isV2Wave) out.writeByte((byte) clampedLv);
            out.writeByte(primType);
            out.writeInt(primId);
            if (hitActor) {
                out.writeByte(0);
                out.writeByte(hitCount);
                out.writeInt(primId);
                out.writeLong(finalDealt);
                out.writeByte(critByte);
                if (finalMobMeDmg > 0L) {
                    out.writeInt(primId);
                    out.writeLong(finalMobMeDmg);
                    out.writeByte((byte) 0);
                }
            } else {
                out.writeByte(hitCount);
                out.writeInt(primId);
                out.writeLong(finalDealt);
                out.writeByte(critByte);
                if (finalMobMeDmg > 0L) {
                    out.writeInt(primId);
                    out.writeLong(finalMobMeDmg);
                    out.writeByte((byte) 0);
                }
                out.writeByte(0);
            }
        });
        if (hasMobMe) {
            z.broadcast(92, out -> {
                out.writeByte(96);
                out.writeInt(petId);
                out.writeByte(primType);
                out.writeInt(primId);
            });
        }
        PetZoneSyncService.syncPetHpMpToZone(z, master);
    }

    private static boolean tryExecuteSelfOrUtilitySkill(GameWorld.ZoneInstance z, PlayerAccount master,
                                                        PlayerAccount.PetData pet, int petId, int skillId, int clampedLv,
                                                        BossAiManager.BossRuntime targetBoss, PlayerAccount targetPlayer, long now) {
        if (skillId == 7) {
            pet.isMonkey = true;
            pet.monkeyUntilMs = now + 60_000L + clampedLv * 10_000L;
            PlayerAccount.recalcInlinePetStats(pet);
            pet.hp = pet.maxHp;
            z.broadcast(18, out -> { out.writeInt(petId); out.writeByte(7); out.writeByte(0); });
            GameWorld.schedule(() -> {
                synchronized (master) {
                    if (master.pet != null && master.pet.isMonkey && master.pet.hp > 0L
                            && PetZoneSyncService.isPetVisibleInWorld(master)
                            && z != null && GameWorld.getZone(master.mapId, master.zoneId) == z) {
                        z.broadcast(18, out -> { out.writeInt(petId); out.writeByte(7); out.writeByte(1); });
                        PetZoneSyncService.broadcastPetAppearanceInZone(z, master);
                        PetZoneSyncService.sendPetStatsOnly(master.conn, master);
                    }
                }
            }, 600L);
            return true;
        }
        if (skillId == 16) {
            int durMs = (clampedLv + 2) * 5000;
            pet.shieldUntilMs = now + durMs;
            z.broadcast(18, out -> { out.writeInt(petId); out.writeByte(16); out.writeByte(0); out.writeInt(durMs); });
            return true;
        }
        if (skillId == 37) {
            int durMs = 3500;
            pet.ttnlUntilMs = now + durMs;
            pet.lastTtnlTickMs = now;
            long initPct = 10L + clampedLv * 2L;
            pet.hp = Math.min(pet.maxHp, pet.hp + Math.max(25L, pet.maxHp * initPct / 100L));
            pet.mp = Math.min(pet.maxMp, pet.mp + Math.max(25L, pet.maxMp * initPct / 100L));
            z.broadcast(18, out -> { out.writeInt(petId); out.writeByte(21); out.writeByte(0); out.writeInt(durMs); });
            PetZoneSyncService.syncPetHpMpToZone(z, master);
            PetZoneSyncService.sendPetStatsOnly(master.conn, master);
            return true;
        }
        if (skillId == 46) {
            int durMs = DataMain.getSkillExtraDurationMs(46, clampedLv, 30_000);
            int hpBonus = DataMain.getSkillExtraEffectPct(46, clampedLv, (clampedLv + 3) * 10);
            float radPx = DataMain.getSkillExtraRadiusPx(46, clampedLv, 450f);
            List<Integer> buffedIds = XaydaSkillExecutor.applyHuytSaoAoE(z, pet.x, pet.y, radPx, hpBonus, durMs, now);
            final int count = Math.min(127, buffedIds.size());
            z.broadcast(18, out -> {
                out.writeInt(petId);
                out.writeByte(46);
                out.writeByte((byte) clampedLv);
                out.writeInt(3000);
                out.writeByte(count);
                for (int i = 0; i < count; i++) out.writeInt(buffedIds.get(i));
            });
            return true;
        }
        if (skillId == 3) {
            int blindMs = (clampedLv + 2) * 1000;
            List<GameWorld.LiveMob> hitMobs = new ArrayList<>();
            for (GameWorld.LiveMob m : z.mobs) {
                if (m.hp > 0L && !m.isWorldBoss && Math.hypot(m.x - pet.x, m.y - pet.y) <= 240.0) {
                    m.blindUntilMs = now + blindMs;
                    hitMobs.add(m);
                }
            }
            if (targetBoss != null && PrivateDuelBossManager.canPlayerDamageBoss(targetBoss, master, false, false)
                    && !targetBoss.spec.immuneCc && Math.hypot(targetBoss.actor.x - pet.x, targetBoss.actor.y - pet.y) <= 240.0) {
                boolean stunned = false;
                synchronized (BossAiManager.BOSS_LOCK) {
                    if (BossAiManager.isBossAttackableInZone(targetBoss, z)
                            && !BossRuntime.isBossShieldActive(targetBoss, now)) {
                        targetBoss.actor.blindUntilMs = Math.max(targetBoss.actor.blindUntilMs, now + blindMs);
                        stunned = true;
                    }
                }
                if (stunned) {
                    final int bId = targetBoss.actor.playerId;
                    z.broadcast(80, out -> { out.writeByte(4); out.writeByte(0); out.writeInt(bId); out.writeInt(blindMs); });
                }
            }
            if (targetPlayer != null && now >= targetPlayer.shieldUntilMs && Math.hypot(targetPlayer.x - pet.x, targetPlayer.y - pet.y) <= 240.0) {
                targetPlayer.blindUntilMs = Math.max(targetPlayer.blindUntilMs, now + blindMs);
                final int pId = targetPlayer.playerId;
                z.broadcast(80, out -> { out.writeByte(4); out.writeByte(0); out.writeInt(pId); out.writeInt(blindMs); });
                PacketWriter.sendHudBuffTimers(targetPlayer);
            }
            z.broadcast(18, out -> {
                out.writeInt(petId);
                out.writeByte(3);
                out.writeByte(0);
                out.writeByte(hitMobs.size());
                for (GameWorld.LiveMob hm : hitMobs) { out.writeInt(hm.mobId); out.writeInt(blindMs); }
            });
            return true;
        }
        if (skillId == 43) {
            final int durMs = DataMain.getSkillExtraDurationMs(43, clampedLv, (clampedLv + 5) * 20_000);
            pet.mobMeUntilMs = now + durMs;
            pet.mobMeLevel = clampedLv;
            z.broadcast(18, out -> {
                out.writeInt(petId);
                out.writeByte(43);
                out.writeByte(0);
                out.writeByte((byte) clampedLv);
                out.writeInt(durMs);
            });
            return true;
        }
        return false;
    }
}
