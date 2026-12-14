---
name: tlr-boss-dungeon
description: >-
  Use this skill when working on World Bosses, Boss AI (BossAiManager.java), the 19
  Boss-exclusive skills, 10 Boss special passives, N-Phase transformations, Cell + 7
  Cell Jrs, or the 7-room Red Ribbon Dungeon (Doanh Trai Doc Nhan).
---

# TLR Boss AI, N-Phase & Dungeons (`Reviewed: 2026-12-11`)

## Primary Files & FeatureFlags (`<= 400` Lines/File)
- **Feature Toggles (`2B · 3B`)**: [FeatureFlags.java](../../../Server/src/tlr/server/FeatureFlags.java) (`ENABLE_WORLD_BOSSES = true`; `ENABLE_BROLY_BOSSES = true`; `ENABLE_DOANH_TRAI = true`; `ENABLE_PRIVATE_DUEL_BOSS = true`; `ENABLE_BLACK_STAR_BOSSES = false` locks 7 Black Star Bosses `#289..295`; `ENABLE_EVENT_BOSSES = false` locks `Garlic Jr. #190` & `Võ Sĩ Dracula #212`; `ENABLE_ENDGAME_EXPANSION_REGIONS = false` locks Kanassa/Kugan/Vampa Bosses)
- **Facade & Lock**: [BossAiManager.java](../../../Server/src/tlr/server/BossAiManager.java) (`BOSS_LOCK` monitor)
- **Runtime, Constants, 19 Skills & Spec Filter**: [BossRuntime.java](../../../Server/src/tlr/server/BossRuntime.java) (`ALL_19_TLR_BOSS_SKILLS`, `BOSS_DETECT_RANGE = 1100`, `BOSS_AGGRO_LEASH_DIST = 1500`, `BOSS_MELEE_RANGE = 115×110`, `BOSS_RANGED_MAX_DY = 320`, `38L/42L`, `BOSS_TELE_MIN_GAP = 65f`, `isWorldBossSpecEnabled`, `isEventBossSpec`, `isEndgameExpansionBossSpec`)
- **Skill Tiering, Safe Ground Spawn & Cell Jr Loot**: [BossSkillTierConfig.java](../../../Server/src/tlr/server/BossSkillTierConfig.java) (`TIER1_BASIC`, `TIER2_MID`, `TIER2_FIDE_P3`, `TIER3_CELL`, `TIER3_BROLY`, `ALL_19_TLR_BOSS_SKILLS`, `pickRandomGroundSpawnX` `>= 500px` from NPC + `#34` fallback, `findSolidObstacleClearTop` skips `oneWay`)
- **Init, Squads, Zone Sync & Guards**: [BossSpawnSyncService.java](../../../Server/src/tlr/server/BossSpawnSyncService.java) (loads `26/38` enabled World Bosses across **`ZONES_PER_MAP = 5` (`0..4`)**: Siêu Xên `#34`, Android 21 `#53`, Broly Vampa `#55`, Bojack `#30..#32`, Ma Giới Dabura `#73`, Ma Bư `#74`, Super/Kid Bư `#75`)
- **Private 1v1 Duel Bosses (Chapter 1)**: [PrivateDuelBossManager.java](../../../Server/src/tlr/server/PrivateDuelBossManager.java) (`Tàu Pảy Pảy #16`, `Raditz #18`, `Yajirobe #17`: max 1/zone, 2-way `duelOwnerPlayerId` lock, Pet `<0` blocked, auto-despawn on death/zone-leave/disconnect/5m)
- **10Hz AI Tick & Roam/Chase Movement**: [BossTickRoamAi.java](../../../Server/src/tlr/server/BossTickRoamAi.java), [BossMovementAi.java](../../../Server/src/tlr/server/BossMovementAi.java) (Global Skill CD `2.5..3.5s` restricts to `#36`, `pkType=0` stays stationary in all non-combat states, Doanh Trại never flies on roam, no 15s empty-zone reset, `teleportBossNearPlayerLocked >= 65f`, `goToPlayerNroLocked` ignores high `oneWay` `1040px` `#75` & keeps `outFlying=true` without ground)
- **19 Skills & Effects**: [BossSkillExecutor.java](../../../Server/src/tlr/server/BossSkillExecutor.java), [BossSkillEffectsHelper.java](../../../Server/src/tlr/server/BossSkillEffectsHelper.java)
- **Incoming Damage & 10 Passives**: [BossDamagePassiveHandler.java](../../../Server/src/tlr/server/BossDamagePassiveHandler.java) (`Broly Type A` P1 `immuneBeam` + `10%` cap bypassed by `#9/#12/#22` `isPiercing`; `Super Broly` P2 non-`immuneBeam` + `10%` cap + Berserk `<30%`; `Siêu Xên #34` `0.0` cap + 7 Xên Con `TALK_BEFORE`/`!isWorldBoss`; `APK 19/20` absorb `#33` `100%` effective dmg & `#22` pierces; `#48` shield blocks CC `#3/#41/#42/#45/#47/#15`/Pet `#3`; overkill TNSM capped to `actualDealt`; `reflectDmgPct` on Pet never hits Master)
- **N-Phase, 7 Cell Jrs & Death/Squad Relay**: [BossPhaseDeathManager.java](../../../Server/src/tlr/server/BossPhaseDeathManager.java) (sole caller of `QuestManager.onBossPhaseDefeated`, clears `damageContributorIds` on phase evolution, early Squad deaths keep `respawnAtMs=0` until last dies)
- **Wire Broadcasts**: [BossPacketBroadcaster.java](../../../Server/src/tlr/server/BossPacketBroadcaster.java) (`safeSensor = false` on `cmd=82`)
- **Boss Specs & Spawns**: [WorldConfig.java](../../../Server/src/tlr/server/WorldConfig.java) (`WORLD_BOSSES`), `Server/data/studio-overrides.json`
- **Doanh Trại Độc Nhãn (7 Rooms, `ENABLE_DOANH_TRAI = true`)**: [DoanhTraiDungeon.java](../../../Server/src/tlr/server/DoanhTraiDungeon.java), [DoanhTraiBossSpawner.java](../../../Server/src/tlr/server/DoanhTraiBossSpawner.java), [DoanhTraiDailyStore.java](../../../Server/src/tlr/server/DoanhTraiDailyStore.java) (`1` run/clan & player/day, `5` parallel slots `0..4`, `5` floor Bosses strictly use `ALL_19_TLR_BOSS_SKILLS` scaled by `powerScale`, clear `#70` drops 4–7★ Dragon Balls + `#247` + `#102 ×3` & grants `+10M` Gold / `+5M` EXP / `+200k` Clan EXP)
- **Smoke Tests**: [WorldBossSmokeTest.java](../../../Server/src/tlr/server/WorldBossSmokeTest.java), [BossAiNroParitySmokeTest.java](../../../Server/src/tlr/server/BossAiNroParitySmokeTest.java), [DoanhTraiSmokeTest.java](../../../Server/src/tlr/server/DoanhTraiSmokeTest.java), [PrivateDuelBossSmokeTest.java](../../../Server/src/tlr/server/PrivateDuelBossSmokeTest.java), [StoryQuestSmokeTest.java](../../../Server/src/tlr/server/StoryQuestSmokeTest.java)
- **Client Boss HUD (`4B`), Stun & Movement**: [anr.java](../../../Client/patch_src/anr.java) (`<= 280` lines; Mob `tlr103` mode vs `760×96` top-center `[BOSS]` bar at Z12 via [UiStageLayerPipeline.java](../../../Client/patch_src/UiStageLayerPipeline.java), SDF `UiCrispUtil`, `>= 24pt`, Zero-GC), [ant.java](../../../Client/patch_src/ant.java), [anf.java](../../../Client/patch_src/anf.java), [BossEngine.java](../../../Client/patch_src/BossEngine.java), [abn.java](../../../Client/patch_src/abn.java), [abx.java](../../../Client/patch_src/abx.java) (`smoothStepBoss` resets `this.l` & restores `gravityScale(1f)` on ground stop)

## Hard Technical Invariants (NEVER Violate)
1. **NEVER send `true` as the 5th boolean of `cmd=82` when a Boss is on the ground**:
   - On Client (`ady.m` → `abh.b(true)`), this sets `Box2D fixture.setSensor(true)` and makes gravity pull the Boss straight through the floor! Always send `false` and sync `cmd=16` on landing/ledge climb.
2. **Zero Permanent Boss Aura & Top Horizontal `[BOSS]` Bar (`4B`)**:
   - All Bosses (`playerId >= 100_000`) keep `ssjLevel = 0` (no permanent aura) and render a `760×96px` top-center `[BOSS]` HP bar via `anr.java` (Z12, SDF `UiCrispUtil`, `>= 24pt` outlined fonts, Zero-GC cache, smooth trailing bar, `[Chờ chiến]` at `pkType = 0`, compact `tlr103` frame preserved for normal mobs; overhead HP bars in `yf.java` remain disabled).
3. **19 Boss-Exclusive Skills & Tiering (`1 level only`)**:
   - `{36, 2, 5, 6, 8, 10, 11, 13, 14, 15, 17, 19, 20, 21, 23, 25, 26, 48, 49}` partitioned via `BossSkillTierConfig` (`TIER1_BASIC`, `TIER2_MID`, `TIER2_FIDE_P3` with `#19`, `TIER3_CELL` with `#21`, `TIER3_BROLY` with `#6/#21`, Endgame/Doanh Trại/ĐHVT V7 with all `19`), gated by Global Skill CD (`2.5..3.5s`).
   - Melee `#36` strictly requires `115×110 px` (detect `1100`, leash `1500`, ranged `dy <= 320`, teleport gap `>= 65f` to target's ground `pl.y`, never air-punch from afar or jump onto high `1040px` `oneWay` ledges).
4. **Aggro, Pets & Respawn Rules**:
   - Bosses treat **Pets (`playerId < 0`)** as real combatants (`collectLivingCombatantsInZone`, including `#49 Choáng Boss`).
   - Intro talk: `5s` (`pkType = 0` white name, untargetable by skill keys `1..7`) → `pkType = 3` red name.
   - Phase transition (`N-Phase`): drops items immediately on ground (`cmd=20 sub=0`, Last-Hit owner locked `30s` first under rule `1A`, free-for-all `30..60s`) + advances quest **once** via `BossPhaseDeathManager` → `QuestManager.onBossPhaseDefeated` (map-verified so `#47` and `#48` never cross-advance), talks `3s` in `pkType = 0`, then refills `100%` HP for next phase.
   - World notice: broadcast **once** per spawn; auto-reset after `15m` without player damage; respawn `15m` after final death.

## Build, Verify & New-Feature Rule
- **New Boss / Dungeon Rule (`tlr-new-feature`)**: Any new dungeon, raid, or world event MUST be created in its own dedicated `<DungeonOrEvent>Manager.java` (`<= 400` lines) under a `FeatureFlags.java` toggle — NEVER append into `GameWorld.java` or bloat `BossAiManager.java` further.
- Always run `python scripts/verify_game.py` (`VERIFY_GAME_ALL_GREEN`) after any edit (and `python scripts/build_client.py` if Client classes touched).
