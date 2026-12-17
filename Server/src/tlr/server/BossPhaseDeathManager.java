package tlr.server;

import java.util.*;

/**
 * Handles N-Phase Boss evolutions, Cell + 7 Cell Juniors summoning, dying sequence,
 * Last-Hit rewards/quest phase progression, and Squad Relay handoff.
 */
final class BossPhaseDeathManager {
    private BossPhaseDeathManager() {}

    private static GameWorld.LiveMob copyMobSnapshot(
        GameWorld.LiveMob src, String bossDisplayName, float x, float y
    ) {
        GameWorld.LiveMob snap = new GameWorld.LiveMob();
        if (src != null) {
            snap.mobId = src.mobId;
            snap.templateId = src.templateId;
            snap.level = src.level;
            snap.isWorldBoss = src.isWorldBoss;
            snap.worldBossId = src.worldBossId;
            snap.bossMapId = src.bossMapId;
            snap.noRespawn = src.noRespawn;
            snap.variantId = src.variantId;
            snap.bossSpecialDrops = src.bossSpecialDrops != null ? src.bossSpecialDrops.clone() : null;
            snap.bossSpecialDropRates = src.bossSpecialDropRates != null ? src.bossSpecialDropRates.clone() : null;
        }
        snap.bossDisplayName = bossDisplayName;
        snap.x = x;
        snap.y = y;
        return snap;
    }

    /** Xóa sạch toàn bộ debuff/khống chế & trạng thái chiến đấu cũ của Boss trên cả Server lẫn Client (cmd=80 & cmd=92 sub=94). */
    static void clearAllBossStatusDebuffsLocked(GameWorld.ZoneInstance z, BossRuntime rt) {
        if (rt == null || rt.actor == null) return;
        PlayerAccount a = rt.actor;
        if (rt.kaiokenUntilMs > 0L) {
            rt.kaiokenUntilMs = 0L;
            if (z != null) z.broadcast(18, out -> { out.writeInt(a.playerId); out.writeByte(6); out.writeByte(1); });
        }
        rt.shieldUntilMs = 0L;
        rt.regenUntilMs = 0L;
        rt.mafubaUntilMs = 0L;
        rt.mafubaCasterId = -1;
        rt.mafubaTrueDmgPerSec = 0L;
        rt.nextMafubaTickMs = 0L;
        rt.berserkActive = false;

        a.blindUntilMs = 0L; a.bindUntilMs = 0L; a.sleepUntilMs = 0L;
        a.socolaUntilMs = 0L; a.socolaBonusPct = 0; a.skillLockUntilMs = 0L;

        if (z != null) {
            GameWorld.releaseTroiOnTarget(z, (byte) 1, a.playerId);
            z.broadcast(80, out -> { out.writeByte(0); out.writeByte(0); out.writeInt(a.playerId); out.writeInt(0); });
            z.broadcast(80, out -> { out.writeByte(5); out.writeByte(0); out.writeInt(a.playerId); out.writeInt(0); });
            z.broadcast(80, out -> { out.writeByte(6); out.writeByte(0); out.writeInt(a.playerId); out.writeInt(0); });
            z.broadcast(92, out -> { out.writeByte(94); out.writeInt(a.playerId); });
        }
    }

    /**
     * Transitions Boss into STATE_TRANSFORMING under BOSS_LOCK and returns the reward/quest Runnable
     * to be executed or scheduled OUTSIDE BOSS_LOCK (avoids holding lock across disk I/O).
     */
    static Runnable triggerNextPhaseEvolutionLocked(
        GameWorld.ZoneInstance z, BossRuntime rt, PlayerAccount attacker, int impactDropDelayMs, long now
    ) {
        final int finishedPhaseNum = rt.currentPhaseIdx + 1;
        final String finishedName = rt.actor.name;
        rt.evolvedPhase2 = true;
        rt.state = BossRuntime.STATE_TRANSFORMING;
        rt.stateUntilMs = now + Math.max(0, impactDropDelayMs) + 850L;
        rt.castLockUntilMs = rt.stateUntilMs + 100L;
        clearAllBossStatusDebuffsLocked(z, rt);
        rt.transformTriggerAttacker = attacker;
        BossPacketBroadcaster.setBossPkType(z, rt, (byte) 0);
        BossMovementAi.groundWhitePkBossLocked(z, rt, now);

        String roar = rt.talkAfter.length > 0 ? rt.talkAfter[0] : "Ác quỷ biến hình, hêy aaa.......";
        BossPacketBroadcaster.broadcastBossChat(z, rt.actor.playerId, roar);
        z.broadcast(18, out -> { out.writeInt(rt.actor.playerId); out.writeByte(21); out.writeByte(0); out.writeInt(1407); });

        DataMain.MapDef md = DataMain.MAPS.get(z.mapId);
        float dropY = (md != null ? md.findGroundY(rt.actor.x) : (rt.actor.y - 68f)) + 22f;
        final GameWorld.LiveMob mobSnapshot = copyMobSnapshot(rt.mob, finishedName, rt.actor.x, dropY);
        final Set<Integer> damagers = new HashSet<>(rt.damageContributorIds);
        rt.damageContributorIds.clear();

        // Sole caller of QuestManager.onBossPhaseDefeated for mid-phase defeats (prevents double-advance)
        return () -> {
            if (attacker != null) {
                QuestManager.onBossPhaseDefeated(attacker, finishedName, finishedPhaseNum);
                if (!rt.isCellJrMinion && !rt.isDungeonBoss && !rt.isPrivateDuel()) {
                    ClanPartyFarmService.onWorldBossPhaseDefeatedByClanMember(z, attacker, finishedName, finishedPhaseNum, damagers);
                }
                GameWorld.onMobKilled(z, attacker, mobSnapshot, damagers);
            }
        };
    }

    static void completeNextPhaseEvolutionLocked(GameWorld.ZoneInstance z, BossRuntime rt, long now) {
        PlayerAccount a = rt.actor;
        z.broadcast(18, out -> {
            out.writeInt(a.playerId);
            out.writeByte(21);
            out.writeByte(1);
        });

        rt.currentPhaseIdx++;
        rt.buildCharacterSkills(rt.spec.allowedSkills);
        WorldConfig.BossPhaseSpec nextP;
        if (rt.currentPhaseIdx < rt.phases.size()) {
            nextP = rt.phases.get(rt.currentPhaseIdx);
        } else {
            nextP = new WorldConfig.BossPhaseSpec(
                rt.phase2DisplayName,
                rt.spec.phase2CharDataId > 0 ? rt.spec.phase2CharDataId : a.bossCharDataId,
                rt.spec.phase2AvatarIconId > 0 ? rt.spec.phase2AvatarIconId : a.bossAvatarIconId,
                rt.spec.nextFormTemplateId > 0 ? rt.spec.nextFormTemplateId : rt.mob.templateId,
                rt.phase2Dame,
                rt.phase2MaxHp,
                rt.spec.specialDropItems
            );
        }

        if (nextP.charDataId > 0) a.bossCharDataId = nextP.charDataId;
        if (nextP.avatarIconId > 0) a.bossAvatarIconId = nextP.avatarIconId;
        if (nextP.mobTemplateId > 0) rt.mob.templateId = nextP.mobTemplateId;
        rt.mob.bossSpecialDrops = nextP.dropItems;
        rt.mob.bossSpecialDropRates = nextP.dropRates;
        a.name = nextP.displayName;
        rt.currentDame = Math.max(50L, nextP.dame);
        a.attack = rt.currentDame;
        a.defense = Math.max(0L, nextP.armor);
        a.maxHp = Math.max(100L, nextP.maxHp);
        a.hp = a.maxHp;
        if (rt.isBaseBroly && rt.currentPhaseIdx == 1) {
            long minHp = BossDamagePassiveHandler.BROLY_EVOLVE_MIN_HP, maxHp = BossDamagePassiveHandler.BROLY_MAX_HP;
            long superHp = Math.min(maxHp, Math.max(minHp, rt.brolyKilledMaxHp > 0L ? rt.brolyKilledMaxHp : minHp));
            long superAtk = Math.max(12_000L, Math.min(20_000L, 12_000L + ((superHp - minHp) * 8_000L) / (maxHp - minHp)));
            a.maxHp = a.hp = superHp;
            rt.currentDame = a.attack = superAtk;
        }
        BossRuntime.syncMetadataMirror(rt);

        final int newCharId = a.getCharDataId();
        z.broadcast(65, out -> {
            out.writeInt(a.playerId);
            out.writeInt(newCharId);
        });
        z.broadcast(79, out -> {
            out.writeByte(10);
            out.writeInt(a.playerId);
            out.writeUTF(a.name);
        });
        clearAllBossStatusDebuffsLocked(z, rt);
        BossPacketBroadcaster.broadcastBossHpUpdate(z, rt);
        BossPacketBroadcaster.setBossPkType(z, rt, (byte) 0);
        rt.state = BossRuntime.STATE_PHASE_TALK;
        rt.stateUntilMs = now + 3_000L;
        rt.castLockUntilMs = rt.stateUntilMs;
        BossPacketBroadcaster.broadcastBossChat(z, a.playerId, "Hãy chiêm ngưỡng sức mạnh thật sự của " + a.name + "!!");
    }

    static void clearCellJrMinionsForParentLocked(int parentPlayerId) {
        Iterator<Map.Entry<Integer, BossAiManager.BossRuntime>> it =
            BossSpawnSyncService.RUNTIMES_BY_PLAYER_ID.entrySet().iterator();
        while (it.hasNext()) {
            BossRuntime m = it.next().getValue();
            if (m.isCellJrMinion && m.parentCellBossPlayerId == parentPlayerId) {
                GameWorld.ZoneInstance mz = GameWorld.getZone(m.actor.mapId, m.actor.zoneId);
                BossPacketBroadcaster.broadcastBossExitMap(mz, m.actor.playerId, (byte) 0);
                it.remove();
            }
        }
    }

    static int countAliveCellJrMinionsLocked(int parentPlayerId) {
        int cnt = 0;
        for (BossRuntime m : BossSpawnSyncService.RUNTIMES_BY_PLAYER_ID.values()) {
            if (m.isCellJrMinion
                && m.parentCellBossPlayerId == parentPlayerId
                && m.actor.hp > 0L
                && m.state != BossRuntime.STATE_REST
                && m.state != BossRuntime.STATE_DYING) {
                cnt++;
            }
        }
        return cnt;
    }

    static void summonSevenCellJuniorsLocked(
        GameWorld.ZoneInstance z, BossRuntime cellRt, PlayerAccount attacker, long now
    ) {
        clearCellJrMinionsForParentLocked(cellRt.actor.playerId);
        cellRt.state = BossRuntime.STATE_CELL_WAIT_JR;
        BossPacketBroadcaster.setBossPkType(z, cellRt, (byte) 0);
        BossMovementAi.groundWhitePkBossLocked(z, cellRt, now);
        BossPacketBroadcaster.broadcastBossChat(z, cellRt.actor.playerId, "Hahaha!! Ra đây chơi đùa với đối thủ đi, 7 đứa con Xên Con của ta!!");

        DataMain.MapDef md = DataMain.MAPS.get(z.mapId);
        float center = cellRt.actor.x;
        float[] offsets = new float[]{-330f, -220f, -110f, 90f, 190f, 290f, 390f};
        int jrLv = Math.max(35, cellRt.spec.level - 4);
        long jrDame = 10_000L;
        long jrHp = 5_000_000L;
        int initTarget = (attacker != null && attacker.playerId > 0) ? attacker.playerId : 0;

        for (int i = 0; i < 7; i++) {
            float sx = md != null ? Math.max(180f, Math.min(md.pixelW - 180f, center + offsets[i])) : (center + offsets[i]);
            float sy = BossRuntime.charGroundY(md, sx);
            int jrSpecId = 5000 + (cellRt.spec.id * 10) + i;
            String jrName = "Xên Con " + (i + 1);
            WorldConfig.WorldBossSpec jrSpec = new WorldConfig.WorldBossSpec(
                jrSpecId, 1, 0, jrName, z.mapId, sx, jrLv, jrDame, jrHp, 999, new int[]{475, 102, 195}
            ).withAppearance(257, 0, 125700, 0);

            PlayerAccount jrActor = BossRuntime.createBossPlayerAccount(jrSpec);
            jrActor.playerId = BossRuntime.BOSS_CELL_JR_ID_BASE + (cellRt.spec.id * 10) + i;
            jrActor.zoneId = z.zoneId; jrActor.x = sx; jrActor.y = sy;
            jrActor.hp = jrHp; jrActor.maxHp = jrHp; jrActor.pkType = 0; jrActor.isFlying = false;

            GameWorld.LiveMob meta = new GameWorld.LiveMob();
            meta.mobId = jrActor.playerId; meta.templateId = 1; meta.level = jrLv;
            meta.baseMaxHp = jrHp; meta.maxHp = jrHp; meta.hp = jrHp; meta.x = sx; meta.y = sy;
            meta.noRespawn = true; meta.isWorldBoss = false; meta.bossDisplayName = jrName;
            meta.bossMapId = z.mapId; meta.bossZoneId = z.zoneId;
            meta.bossSpecialDrops = new int[]{475, 102, 195};

            BossAiManager.BossRuntime jrRt = new BossAiManager.BossRuntime(jrSpec, jrActor, meta);
            jrRt.isCellJrMinion = true;
            jrRt.parentCellBossPlayerId = cellRt.actor.playerId;
            jrRt.homeX = sx; jrRt.homeY = sy;
            jrRt.buildCharacterSkills(jrSpec.allowedSkills);
            jrRt.state = BossRuntime.STATE_TALK_BEFORE;
            jrRt.talkStep = jrRt.talkBefore.length;
            jrRt.stateUntilMs = now + 1_500L;
            jrRt.roamActive = false;
            jrRt.targetPlayerId = initTarget;
            BossSpawnSyncService.RUNTIMES_BY_PLAYER_ID.put(jrActor.playerId, jrRt);
            BossPacketBroadcaster.broadcastBossSpawn(z, jrRt, true);
        }
        if (attacker != null && attacker.conn != null) {
            PacketWriter.sendToast(attacker.conn, "Xên Hoàn Thiện đã triệu hồi 7 Xên Con! Hãy tiêu diệt hết 7 Xên Con để đánh tiếp Xên Hoàn Thiện!");
        }
    }

    /**
     * Transitions Boss into STATE_DYING under BOSS_LOCK and returns the reward/quest Runnable
     * to be executed or scheduled OUTSIDE BOSS_LOCK.
     */
    static Runnable startBossDyingSequenceLocked(
        GameWorld.ZoneInstance z, BossRuntime rt, PlayerAccount killer, int impactDropDelayMs, long now
    ) {
        final int finalPhaseNum = rt.currentPhaseIdx + 1;
        final String defeatedBossName = rt.actor.name;
        final int defeatedMobTplId = rt.mob.templateId;
        rt.state = BossRuntime.STATE_DYING;
        rt.stateUntilMs = now + Math.max(0, impactDropDelayMs) + 650L;
        rt.finalKiller = killer;
        clearAllBossStatusDebuffsLocked(z, rt);
        rt.targetPlayerId = 0;
        BossPacketBroadcaster.setBossPkType(z, rt, (byte) 0);

        final int expectedGen = rt.spawnGen;
        final boolean allowQuestAndPet = !rt.isCellJrMinion && !rt.isDungeonBoss && !rt.isArenaBoss;
        final boolean countBossKill = !rt.isCellJrMinion && !rt.isArenaBoss && !rt.isPrivateDuel();
        final boolean allowClanFlagDrop = FeatureFlags.ENABLE_CLAN_SYSTEM
            && allowQuestAndPet
            && !rt.isPrivateDuel()
            && rt.mob != null
            && rt.mob.isWorldBoss
            && rt.mob.worldBossId > -100_000;
        final String deathChat = rt.talkAfter.length > 0 ? rt.talkAfter[rt.talkAfter.length - 1] : null;
        DataMain.MapDef md = DataMain.MAPS.get(z.mapId);
        float dropY = (md != null ? md.findGroundY(rt.actor.x) : (rt.actor.y - 68f)) + 22f;
        final GameWorld.LiveMob mobSnapshot = copyMobSnapshot(rt.mob, defeatedBossName, rt.actor.x, dropY);
        final Set<Integer> damagers = new HashSet<>(rt.damageContributorIds);

        return () -> {
            synchronized (BossAiManager.BOSS_LOCK) {
                if (rt.spawnGen == expectedGen && rt.state == BossRuntime.STATE_DYING) {
                    rt.actor.hp = 0L;
                    BossPacketBroadcaster.broadcastBossHpUpdate(z, rt);
                    if (deathChat != null) {
                        BossPacketBroadcaster.broadcastBossChat(z, rt.actor.playerId, deathChat);
                    }
                }
            }
            if (killer != null) {
                if (countBossKill && !killer.isBoss) { synchronized (killer) { killer.bossKills++; } killer.save(); }
                if (allowQuestAndPet) {
                    QuestManager.onBossPhaseDefeated(killer, defeatedBossName, finalPhaseNum);
                    if (!rt.isPrivateDuel()) {
                        ClanPartyFarmService.onWorldBossPhaseDefeatedByClanMember(z, killer, defeatedBossName, finalPhaseNum, damagers);
                    }
                    if (FeatureFlags.ENABLE_PETS) {
                        PetManager.tryGrantDiscipleFromSuperBroly(killer, defeatedBossName, defeatedMobTplId);
                    }
                }
                if (!rt.isArenaBoss) GameWorld.onMobKilled(z, killer, mobSnapshot, damagers);
                if (rt.isCellJrMinion) BossSkillTierConfig.dropCellJrSpecialLoot(z, killer, mobSnapshot);
                if (allowClanFlagDrop) {
                    tryDropClanFlagOnFinalBossDeath(z, killer, mobSnapshot);
                }
            }
        };
    }

    static int getClanFlagDropChancePct(GameWorld.ZoneInstance z, GameWorld.LiveMob m) {
        if (m == null || !m.isWorldBoss || m.worldBossId <= -100_000) return 0;
        boolean isMaGioi = (z != null && WorldRegions.isMaGioiMap(z.mapId)) || WorldRegions.isMaGioiMap(m.bossMapId);
        String nm = m.bossDisplayName != null ? m.bossDisplayName.toLowerCase(Locale.ROOT) : "";
        boolean isBrolyVampa = nm.contains("broly") && nm.contains("vampa");
        if (m.level >= 70 || isMaGioi || isBrolyVampa) return 55;
        if (m.level >= 45) return 40;
        return 25;
    }

    static void tryDropClanFlagOnFinalBossDeath(GameWorld.ZoneInstance z, PlayerAccount killer, GameWorld.LiveMob m) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || z == null || killer == null || m == null) return;
        if (!DataMain.ITEMS.containsKey(ClanManager.ITEM_CLAN_FLAG)) return;
        int chancePct = getClanFlagDropChancePct(z, m);
        if (chancePct <= 0 || java.util.concurrent.ThreadLocalRandom.current().nextInt(100) >= chancePct) return;
        long now = System.currentTimeMillis();
        List<GameWorld.GroundDrop> spawned = new ArrayList<>(1);
        MobDropPickupManager.spawnDrop(z, spawned, ClanManager.ITEM_CLAN_FLAG, 1, 0L, m.x + 24f, m.y, killer.playerId, now);
        MobDropPickupManager.broadcastSpawnedDrops(z, m, spawned, now);
    }

    static Runnable finalizeBossDeathAndDespawnLocked(GameWorld.ZoneInstance z, BossRuntime rt, long now) {
        PlayerAccount killer = rt.finalKiller;
        rt.finalKiller = null;
        rt.damageContributorIds.clear();
        rt.brolyKilledMaxHp = 0L;
        rt.state = BossRuntime.STATE_REST;

        if (rt.isDungeonBoss || rt.isCellJrMinion || rt.isPrivateDuel()) {
            rt.mob.respawnAtMs = 0L;
            rt.mob.noRespawn = true;
            BossRuntime.syncMetadataMirror(rt);
            BossPacketBroadcaster.broadcastBossExitMap(z, rt.actor.playerId, (byte) 0);
            BossSpawnSyncService.RUNTIMES_BY_PLAYER_ID.remove(rt.actor.playerId);
            if (rt.isArenaBoss && FeatureFlags.ENABLE_MARTIAL_ARTS_ARENA) return MartialArtsArenaManager.onBossFinalizedLocked(z, rt, killer);
            if (rt.isDungeonBoss && FeatureFlags.ENABLE_DOANH_TRAI) {
                final GameWorld.LiveMob deadBoss = rt.mob;
                return () -> DoanhTraiDungeon.onDungeonBossKilled(z, killer, deadBoss, now);
            }
            return null;
        }

        if (rt.spec.squadKey != null) {
            List<BossAiManager.BossRuntime> members = BossSpawnSyncService.getSquadMembers(rt.spec.squadKey);
            BossRuntime nextMember = null;
            for (BossRuntime mem : members) {
                if (mem.spec.squadOrder > rt.spec.squadOrder && mem.state == BossRuntime.STATE_SQUAD_STANDBY && mem.actor.hp > 0) {
                    nextMember = mem;
                    break;
                }
            }
            if (nextMember != null) {
                rt.mob.respawnAtMs = 0L;
                BossRuntime.syncMetadataMirror(rt);
                BossPacketBroadcaster.broadcastBossExitMap(z, rt.actor.playerId, (byte) 0);
                nextMember.state = BossRuntime.STATE_TALK_BEFORE;
                nextMember.talkStep = 0;
                nextMember.stateUntilMs = now + 600L;
                nextMember.targetPlayerId = killer != null ? killer.playerId : 0;
                BossDamagePassiveHandler.touchBossPlayerDamageTimerLocked(nextMember, now);
                if (killer != null && killer.conn != null) {
                    PacketWriter.sendToast(killer.conn, nextMember.actor.name + " đã bước lên tiếp chiến!");
                }
            } else {
                BossPacketBroadcaster.broadcastBossExitMap(z, rt.actor.playerId, (byte) 0);
                long squadRespawnAt = now + Math.max(1, rt.spec.respawnMinutes) * 60_000L;
                for (BossRuntime mem : members) {
                    mem.mob.respawnAtMs = squadRespawnAt;
                    BossRuntime.syncMetadataMirror(mem);
                }
            }
        } else {
            rt.mob.respawnAtMs = now + Math.max(1, rt.spec.respawnMinutes) * 60_000L;
            BossRuntime.syncMetadataMirror(rt);
            BossPacketBroadcaster.broadcastBossExitMap(z, rt.actor.playerId, (byte) 0);
        }
        return null;
    }
}
