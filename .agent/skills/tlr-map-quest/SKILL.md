---
name: tlr-map-quest
description: >-
  Use this skill when modifying the 71 authentic maps, portals/waypoints, mob/NPC spawns,
  the +-5 level difference EXP/damage rule, Planet Cold -50% freeze debuff, or the
  main storyline quests (QuestManager.java).
---

# TLR Maps, Spawns & Main Quests (`Reviewed: 2026-12-06`)

## Primary Files (Read ONLY the single small file you touch!)
- **Map Portals, Enter Game & Zone Transfer (`381` lines)**: [MapTransferManager.java](../../../Server/src/tlr/server/MapTransferManager.java), [WorldConfig.java](../../../Server/src/tlr/server/WorldConfig.java), [WorldRegions.java](../../../Server/src/tlr/server/WorldRegions.java)
- **NPC Dialogues (`434` lines), Level Cap `50-60-70-80` (`119` lines) & Spaceports/Capsule (`187` lines)**: [NpcDialogueManager.java](../../../Server/src/tlr/server/NpcDialogueManager.java), [LevelCapManager.java](../../../Server/src/tlr/server/LevelCapManager.java), [SpaceportCapsuleManager.java](../../../Server/src/tlr/server/SpaceportCapsuleManager.java)
- **Quests (4-file split `<= 400` lines + Client UI)**: [QuestManager.java](../../../Server/src/tlr/server/QuestManager.java) (`196` lines facade, map gates & `#162` hook), [StoryQuestDefinitions.java](../../../Server/src/tlr/server/StoryQuestDefinitions.java) (`363` lines NV `1..36` + flag-adaptive bonus items), [StoryQuestProgressHandler.java](../../../Server/src/tlr/server/StoryQuestProgressHandler.java) (`393` lines progress/drops/turn-in/bag-guard/`#162`), [DailyQuestManager.java](../../../Server/src/tlr/server/DailyQuestManager.java) (`187` lines `5` daily quests `cmd=48` + box fallback), [ItemUseManager.java](../../../Server/src/tlr/server/ItemUseManager.java) (`261` lines `#162`/`#275`/`#250`/type-75), [StoryQuestSmokeTest.java](../../../Server/src/tlr/server/StoryQuestSmokeTest.java) (`396` lines) + [QuestItemsRamSmokeTest.java](../../../Server/src/tlr/server/QuestItemsRamSmokeTest.java) (`243` lines), Client [amc.java](../../../Client/patch_src/amc.java) / [arr.java](../../../Client/patch_src/arr.java) / [ars.java](../../../Client/patch_src/ars.java) / [aoa.java](../../../Client/patch_src/aoa.java)
- **Level Curve, Mob AI Loop (`492` lines) & `ΔLv ±5` Rule**: [PlayerExpLevelManager.java](../../../Server/src/tlr/server/PlayerExpLevelManager.java), [MobZoneAiLoop.java](../../../Server/src/tlr/server/MobZoneAiLoop.java), [PlayerAccount.java](../../../Server/src/tlr/server/PlayerAccount.java) (`hasColdResistCostume`, `recalcStats`)
- **Binary Map Table**: `Server/data/versions/version_map` (71 authentic TLR maps `#1..#71`, 168 mobs, 43 NPCs — editable via Web Studio `:18888`; V2 NPC layout active: Storage Box `#23` ONLY in 3 home maps `#6/#1/#11`, Bà Hạt Mít `#10` + Kame `#7` + Satan `#25` at `#28 Đảo Kame`, Quốc Vương Namek `#8` at `#4 Đảo Guru`)

## Core Verified Rules
1. **Map & Portal Rules (`71 Authentic Maps #1..#71`)**:
   - First portal on a map edge = walk-into border sensor (`enterOnClick = false`, `EDGE_PORTAL_W = 60f`); additional portals on the same side = in-map clickable doors (`enterOnClick = true`).
   - Ground mob placement (`spawnGroundHalf`): solid platforms `≥ 180px`, `oneWay ≥ 200px`, margin `65px`, flying mobs (`moveType == 2`) placed at `findHighestSurfaceY + 185f`.
   - Standard Mob HP curve (`Lv.1 → Lv.80`): `Lv.1–15: 300→4,500` | `Lv.16–30: 5.5k→20k` | `Lv.31–50: 23k→75k` | `Lv.51–65: 85k→200k` | `Lv.66–80: 220k→500k` (`TNSM ≈ HP × 1.2`).
2. **Level Difference Rule (`ΔLv = mobLv - playerLv`)**:
   - `|ΔLv| ≤ 5`: `100%` EXP/TN, `100%` mob damage.
   - `playerLv - mobLv > 5`: `50%` EXP/TN.
   - `mobLv - playerLv > 5`: `125%` EXP/TN, **`200%` (`2x`) mob damage**.
3. **Planet Cold Freeze Debuff (`Maps #52..#56`)**:
   - Applies `-50% MaxHP` & `-50% Attack` unless wearing a high-tier/ice-resistant costume checked in `PlayerAccount.hasColdResistCostume()`. Auto-restores `100%` stats on leaving `#52..#56`.
4. **Main Storyline Quests (`NV 1..36`) & Daily Quests (`ENABLE_STORY_QUESTS = true`)**:
   - `FeatureFlags.ENABLE_STORY_QUESTS = true` unlocks all 36 storyline quests across 3 planets with authentic NRO grind curve (`5..25` -> `80..200` -> `300..600` -> `1,000..1,500` at Cold), clean text (no `(#ID)`, `→`, `&`, `\u2013`), adaptive steps & rewards (`NV 12 -> #204` if `STRICT_4_EQUIP_SLOTS`, `NV 14 -> #204` if `!ENABLE_DOANH_TRAI`, `NV 22 -> #275`, `NV 35 -> #205 x3` if `!ENABLE_PETS`, plus `#162` quest skip, `#275` Kanassa `#49` warp, full-bag turn-in guard & daily-quest `boxItems` fallback).
   - Map gates (`QuestManager.checkMapGateReason`, enforced when `DataMain.studioUnlockAllMaps == false`): `<4` locks tier1, `<6` locks village `#8/#3/#13`, `<10` locks outer `#9/#4/#14/#40/#28`, `<13` locks `#41..#43` & `#16..#19`, `<15` locks Fide `#23..#27/#71`, `<25` locks West City/Manta/Vampa-branch, `<33` locks Cold `#52..#56`, `<36` locks Kanassa/Vampa. `syncLegacyHighLevelQuestIfUntouched(p)` runs on login before `sendMainQuest`.
   - Client UI: `arr.java` ("Nhiệm vụ ngày"), `ars.java` ("Phần thưởng", `afz.cf` null-guard, `cmd=48` sync), `aoa.java` (click quest body opens `ye.z()`, auto-opens once on receiving active main quest).

## Build, Verify & New-Feature Rule
- **New Map / NPC / Event Rule (`tlr-new-feature`)**: NEVER bloat `NpcDialogueManager.java` or `MapTransferManager.java` past `~450` lines. Any new NPC feature, dungeon, or quest arc MUST live in its own dedicated `<Feature>Manager.java` (`<= 400` lines) with a 1-line delegation hook and a `FeatureFlags.java` toggle.
- Always run `python scripts/verify_game.py` (`VERIFY_GAME_ALL_GREEN`) after any edit.
