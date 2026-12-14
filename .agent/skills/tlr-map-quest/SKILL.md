---
name: tlr-map-quest
description: >-
  Use this skill when working on the 75 maps (#1..#75), portals/waypoints, mob/NPC spawns,
  the +-5 level difference EXP/damage rule, Planet Cold -50% freeze debuff, or the
  42 main storyline quests (QuestManager.java).
---

# TLR Maps, Spawns & Main Quests (`Reviewed: 2026-12-11`)

## Primary Files (Read ONLY the single small file you touch!)
- **Map Portals, Enter Game & Zone Transfer**: [MapTransferManager.java](../../../Server/src/tlr/server/MapTransferManager.java), [WorldConfig.java](../../../Server/src/tlr/server/WorldConfig.java), [WorldRegions.java](../../../Server/src/tlr/server/WorldRegions.java)
- **NPC Dialogues, Level Cap `50-60-70-80` & Spaceports/Capsule**: [NpcDialogueManager.java](../../../Server/src/tlr/server/NpcDialogueManager.java), [LevelCapManager.java](../../../Server/src/tlr/server/LevelCapManager.java), [SpaceportCapsuleManager.java](../../../Server/src/tlr/server/SpaceportCapsuleManager.java)
- **Quests, Private 1v1 Duel & Mystery Capsule (`<= 400` lines + Client UI)**: [QuestManager.java](../../../Server/src/tlr/server/QuestManager.java) (facade, map gates & legacy sync), [StoryQuestDefinitions.java](../../../Server/src/tlr/server/StoryQuestDefinitions.java) (NV `1..25`), [StoryQuestLateDefinitions.java](../../../Server/src/tlr/server/StoryQuestLateDefinitions.java) (NV `26..42` + `43`), [StoryQuestProgressHandler.java](../../../Server/src/tlr/server/StoryQuestProgressHandler.java) (progress/drops/CSKB/turn-in/`#162`), [PrivateDuelBossManager.java](../../../Server/src/tlr/server/PrivateDuelBossManager.java) (Boss 1v1 `Tàu Pảy Pảy / Raditz / Yajirobe`), [MysteryCapsuleManager.java](../../../Server/src/tlr/server/MysteryCapsuleManager.java) (`#316` Máy dò `50k Vàng` `30p` & `#505` CSKB), [DailyQuestManager.java](../../../Server/src/tlr/server/DailyQuestManager.java) (`5` daily quests `cmd=48`), [ItemUseManager.java](../../../Server/src/tlr/server/ItemUseManager.java), [StoryQuestSmokeTest.java](../../../Server/src/tlr/server/StoryQuestSmokeTest.java), [QuestItemsRamSmokeTest.java](../../../Server/src/tlr/server/QuestItemsRamSmokeTest.java), [PrivateDuelBossSmokeTest.java](../../../Server/src/tlr/server/PrivateDuelBossSmokeTest.java), [MysteryCapsuleSmokeTest.java](../../../Server/src/tlr/server/MysteryCapsuleSmokeTest.java), Client [amc.java](../../../Client/patch_src/amc.java) / [arr.java](../../../Client/patch_src/arr.java) / [ars.java](../../../Client/patch_src/ars.java) / [aoa.java](../../../Client/patch_src/aoa.java)
- **Level Curve, Mob AI Loop & `ΔLv ±5` Rule**: [PlayerExpLevelManager.java](../../../Server/src/tlr/server/PlayerExpLevelManager.java), [MobZoneAiLoop.java](../../../Server/src/tlr/server/MobZoneAiLoop.java), [PlayerAccount.java](../../../Server/src/tlr/server/PlayerAccount.java) (`hasColdResistCostume`, `recalcStats`)
- **Binary Map Table**: `Server/data/versions/version_map` (75 maps `#1..#75`: 71 gốc + `#34 Võ đài Xên Bọ Hung` + 4 map Ma Giới `#72..#75` mở 24/7; V2 NPC layout active: Storage Box `#23` ONLY in 3 home maps `#6/#1/#11`, Bà Hạt Mít `#10` at `#28/#79/#8/#3/#13` + Kame `#7` + Satan `#25` at `#28`, Quốc Vương Namek `#8` at `#4`, Trunks `#41` at `#8/#20`, Shin `#42` at `#18/#72`)

## Core Verified Rules
1. **Map & Portal Rules (`75 Maps #1..#75`)**:
   - First portal on a map edge = walk-into border sensor (`enterOnClick = false`, `EDGE_PORTAL_W = 60f`); additional portals on the same side = in-map clickable doors (`enterOnClick = true`).
   - Ground mob placement (`spawnGroundHalf`): solid platforms `≥ 180px`, `oneWay ≥ 200px`, margin `65px`, flying mobs (`moveType == 2`) placed at `findHighestSurfaceY + 185f`.
   - Standard Mob HP curve (`Lv.1 → Lv.80`): `Lv.1–15: 300→4,500` | `Lv.16–30: 5.5k→20k` | `Lv.31–50: 23k→75k` | `Lv.51–65: 85k→200k` | `Lv.66–80: 220k→500k` (`TNSM ≈ HP × 1.2`).
2. **Level Difference Rule (`ΔLv = mobLv - playerLv`)**:
   - `|ΔLv| ≤ 5`: `100%` EXP/TN, `100%` mob damage.
   - `playerLv - mobLv > 5`: `50%` EXP/TN.
   - `mobLv - playerLv > 5`: `125%` EXP/TN, **`200%` (`2x`) mob damage**.
3. **Planet Cold Freeze Debuff (`Maps #52..#56`)**:
   - Applies `-50% MaxHP` & `-50% Attack` unless wearing a high-tier/ice-resistant costume checked in `PlayerAccount.hasColdResistCostume()`. Auto-restores `100%` stats on leaving `#52..#56`.
4. **Main Storyline Quests (`NV 1..42`, 6 Chapters) & Daily Quests (`ENABLE_STORY_QUESTS = true`)**:
   - `FeatureFlags.ENABLE_STORY_QUESTS = true` + `ENABLE_PRIVATE_DUEL_BOSS = true` + `ENABLE_MYSTERY_CAPSULE = true`: 42 storyline quests across 6 Chapters (`Lv.1 -> Lv.80 MAX`), clean text (no `(#ID)`, `→`, `&`, `\u2013`), **ZERO Level locks** and **ZERO Tinh Anh / Thủ Lĩnh steps** anywhere in `1..42` (including fallback paths!).
   - `NV 7` collects `10 #180` -> `10 #181`; `NV 8` kills `25` outer mobs -> `15 #177` (`#248` reward); `NV 9` & `NV 10` challenge `Tàu Pảy Pảy` / `Raditz` 1v1 via `PrivateDuelBossManager`; `NV 27` (`30` `#505`) & `NV 30` (`50` `#505`) increment on `#505` pickup at `#44..#48` (`#316` detector active, `18/45/80%`) and NEVER consume `#505` on turn-in; `NV 32` defeats `Xên Hoàn Thiện` at `#34 Võ đài Xên Bọ Hung`; `NV 37..42` clear Ma Giới (`#72..#75`: Dabura, Ma Bư Mập/Gầy, Super/Kid Bư -> `mainQuestId = 43`).
   - Map gates (`QuestManager.checkMapGateReason`, enforced when `DataMain.studioUnlockAllMaps == false`, NO `p.level` check): `<4` locks tier1 (`#7/#2/#12`), `<6` locks village (`#8/#3/#13`), `<8` locks outer/Kame (`#9/#4/#14/#10/#5/#15/#28`), `<9` locks Karin (`#40..#43/#16..#19`), `<11` locks Doanh Trại (when enabled), `<12` locks Fide (`#23..#27/#71`), `<19` locks City/Manta (`#20..#22, #29..#33`), `<26` locks Future Wasteland (`#44..#48`), `<32` locks `#34 Võ đài Xên`, `<33` locks Cold (`#52..#56`), `<37` locks Ma Giới (`#72..#75`), and Endgame `#49..#51/#57..#65` locked when `!ENABLE_ENDGAME_EXPANSION_REGIONS` (or `<43`). `syncLegacyHighLevelQuestIfUntouched(p)` clamps `>43` to `43` and auto-syncs untouched legacy saves.
   - Client UI: `arr.java` ("Nhiệm vụ ngày"), `ars.java` ("Phần thưởng", `afz.cf` null-guard, `cmd=48` sync), `aoa.java` (click quest body opens `ye.z()`, auto-opens once on receiving active main quest).

## Build, Verify & New-Feature Rule
- **New Map / NPC / Event Rule (`tlr-new-feature`)**: NEVER bloat `NpcDialogueManager.java` or `MapTransferManager.java` past `~450` lines. Any new NPC feature, dungeon, or quest arc MUST live in its own dedicated `<Feature>Manager.java` (`<= 400` lines) with a 1-line delegation hook and a `FeatureFlags.java` toggle.
- Always run `python scripts/verify_game.py` (`VERIFY_GAME_ALL_GREEN`) after any edit.
