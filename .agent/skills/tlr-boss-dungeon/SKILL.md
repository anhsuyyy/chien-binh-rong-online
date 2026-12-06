---
name: tlr-boss-dungeon
description: >-
  Use this skill when working on World Bosses, Boss AI (BossAiManager.java), the 19
  Boss-exclusive skills, 10 Boss special passives, N-Phase transformations, Cell + 7
  Cell Jrs, or the 7-room Red Ribbon Dungeon (Doanh Trai Doc Nhan).
---

# TLR Boss AI, N-Phase & Dungeons (`Reviewed: 2026-12-06`)

## Primary Files
- **Boss AI & Lifecycle**: [BossAiManager.java](../../../Server/src/tlr/server/BossAiManager.java)
- **Boss Specs & Spawns**: [WorldConfig.java](../../../Server/src/tlr/server/WorldConfig.java) (`WORLD_BOSSES`), `Server/data/studio-overrides.json`
- **Doanh Trại Độc Nhãn (7 Rooms)**: [DoanhTraiDungeon.java](../../../Server/src/tlr/server/DoanhTraiDungeon.java) (`#38 → #39 → #68 → #67 → #66 → #69 → #70` via Guard `#35` at `#19 Rừng Karin`)
- **Client Boss HUD, Stun & Movement**: [BossEngine.java](../../../Client/patch_src/BossEngine.java), [anr.java](../../../Client/patch_src/anr.java), [abn.java](../../../Client/patch_src/abn.java), [abx.java](../../../Client/patch_src/abx.java)

## Hard Technical Invariants (NEVER Violate)
1. **NEVER send `true` as the 5th boolean of `cmd=82` when a Boss is on the ground**:
   - On Client (`ady.m` → `abh.b(true)`), this sets `Box2D fixture.setSensor(true)` and makes gravity pull the Boss straight through the floor! Always send `false` and sync `cmd=16` on landing/ledge climb.
2. **Zero Permanent Boss Aura & Top Horizontal Boss HP Bar**:
   - All Bosses (`playerId >= 100_000`) keep `ssjLevel = 0` (no permanent aura) and render a `760px` top-center `[BOSS]` HP bar via `anr.java` (overhead HP bars in `yf.java` remain disabled).
3. **19 Boss-Exclusive Skills (`1 level only`)**:
   - `{36, 2, 5, 6, 8, 10, 11, 13, 14, 15, 17, 19, 20, 21, 23, 25, 26, 48, 49}`.
   - Melee `#36` strictly requires distance `≤ 74×70 px` (walk/fly or Teleport `CD = 5s` to target's ground `pl.y`, never air-punch from afar).
4. **Aggro, Pets & Respawn Rules**:
   - Bosses treat **Pets (`playerId < 0`)** as real combatants (`collectLivingCombatantsInZone`, including `#49 Choáng Boss`).
   - Intro talk: `5s` (`pkType = 0` white name, untargetable by skill keys `1..7`) → `pkType = 3` red name.
   - Phase transition (`N-Phase`): drops items immediately on ground (`cmd=20 sub=0`) + advances quest (`QuestManager.onBossPhaseDefeated`), talks `3s` in `pkType = 0`, then refills `100%` HP for next phase.
   - World notice: broadcast **once** per spawn; auto-reset after `15m` without player damage; respawn `15m` after final death.

## Build, Verify & New-Feature Rule
- **New Boss / Dungeon Rule (`tlr-new-feature`)**: Any new dungeon, raid, or world event MUST be created in its own dedicated `<DungeonOrEvent>Manager.java` (`<= 400` lines) under a `FeatureFlags.java` toggle — NEVER append into `GameWorld.java` or bloat `BossAiManager.java` further.
- Always run `python scripts/verify_game.py` (`VERIFY_GAME_ALL_GREEN`) after any edit (and `python scripts/build_client.py` if Client classes touched).
