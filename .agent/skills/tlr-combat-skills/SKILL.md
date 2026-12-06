---
name: tlr-combat-skills
description: >-
  Use this skill when modifying player combat, the 5-stat point allocation system
  (HP/KI/SD/Giáp/Crit up to Lv.80), the 28 player skills, damage formulas, status effects
  (Stun, Hypnosis, Socola, Troi, Shield), or client skill VFX in V2SkillEngine.java.
---

# TLR Combat, Stats & 28 Player Skills (`Reviewed: 2026-12-06`)

## Primary Files (Read ONLY the single small file you touch!)
- **5-Stat Allocation (`86` lines)**: [StatPointManager.java](../../../Server/src/tlr/server/StatPointManager.java), [PlayerAccount.java](../../../Server/src/tlr/server/PlayerAccount.java)
- **Skill Learning (`76` lines) & EXP/Level (`100` lines)**: [SkillLearnManager.java](../../../Server/src/tlr/server/SkillLearnManager.java), [PlayerExpLevelManager.java](../../../Server/src/tlr/server/PlayerExpLevelManager.java)
- **Skill Execution by Planet (`176–490` lines each)**: [SkillCastDispatcher.java](../../../Server/src/tlr/server/SkillCastDispatcher.java), [BasicAttackBeamSkills.java](../../../Server/src/tlr/server/BasicAttackBeamSkills.java), [EarthSkillExecutor.java](../../../Server/src/tlr/server/EarthSkillExecutor.java), [NamekSkillExecutor.java](../../../Server/src/tlr/server/NamekSkillExecutor.java), [XaydaSkillExecutor.java](../../../Server/src/tlr/server/XaydaSkillExecutor.java), [CombatDamageEngine.java](../../../Server/src/tlr/server/CombatDamageEngine.java)
- **Client Skill VFX & Input**: [V2SkillEngine.java](../../../Client/patch_src/V2SkillEngine.java), [abj.java](../../../Client/patch_src/abj.java), [yk.java](../../../Client/patch_src/yk.java), [MoveThenAttackAbh.java](../../../Client/patch_src/MoveThenAttackAbh.java), [ann.java](../../../Client/patch_src/ann.java), [zm.java](../../../Client/patch_src/zm.java)
- **Binary Skill Table**: `Server/data/versions/version_skill` (parsed/edited via `Studio/lib/binaryParser.mjs` & `:18888`)

## Hard Technical Invariants (NEVER Violate)
1. **Strict Separation of 28 Player Skills vs 19 Boss Skills**:
   - **28 Player Skills**: `{1, 38, 39, 40, 44, 33, 34, 35, 41, 42, 43, 45, 46, 47, 3, 4, 7, 9, 12, 16, 18, 22, 28, 29, 30, 31, 32, 37}`.
   - **Deprecated (Permanently Removed)**: `#24 Hoá Khổng Lồ` & `#27 Bước Sóng Tức Thời` — never re-enable.
   - Players must NEVER learn or cast Boss-exclusive skills (`{36, 2, 5, 6, 8, 10, 11, 13, 14, 15, 17, 19, 20, 21, 23, 25, 26, 48, 49}`).
2. **5-Stat Progression (`Max Lv.80 = 80 Tỷ SM`)**:
   - Every `+1 Level`: auto `+1` to all **5 stats** (`HP`, `KI`, `Sức đánh`, `Giáp`, `Chí mạng`) + `+10` free points (`Lv.80 = 800 free pts`).
   - Conversion: `1 HP pt = +400 HP` (`statId=1`), `1 KI pt = +400 KI` (`statId=2`), `1 SD pt = +20 Attack` (`statId=3`), **`1 Giáp pt = +2 Defense` (`statId=5`, icon `735304`, wired via `aih.aj[1..2]` in `PacketWriter.java` & `aga.java`)**, `1 Crit pt = +0.1% Crit` (`statId=4`, stored in tenths `1000` scale; formatted via `aop.fmtTenthsPct`).
   - Anti-inflation caps: Costumes capped at `+20% → +30%`; Transformations `#28..#32` capped at `+10% → +30%`.
3. **Key Skill Mechanics**:
   - **Beams (`#33 Kamejoko / #34 Masenko / #35 Antomic`)**: Fixed `attackRangeX = 500px` at ALL levels for both Master & Pet; visual scale `Lv.1–3 = 40%`, `Lv.4–6 = 70%`, `Lv.7 = 100%`.
   - **Pure Equipment-Stat Skills (`#9 Quả cầu kênh khi`, `#12 Tự phát nổ`, `#22 Makankosappo`)**: Computed strictly from `equipMaxHp / equipMaxMp / equipAttack` (no buff/debuff/crit multipliers). `#22 Makankosappo` deals `200% → 500% KI`, fixed `440px` range, consumes `100% KI`.
   - **`#47 Trói`**: Breaks immediately if caster moves, jumps, or casts target/attack skills; **does NOT break** when casting self-buffs `#37 Tái tạo năng lượng` or `#46 Huýt sáo`. All hits on bound target have `100%` Crit.
   - **`#16 Khiên NL`**: Takes `-1` damage (not `0`), breaks immediately if incoming hit `> 1.5 × MaxHP`.
   - **`#43 Đẻ trứng (MobMe)`**: Sends auxiliary bolts on **`cmd=92 sub=96`** (NEVER `cmd=18`, which overwrites `abh.u.c` and freezes Namek melee/beams).

## Build, Verify & New-Feature Rule
- **New Skill / Mechanic Rule (`tlr-new-feature`)**: NEVER bloat existing executors past `~450` lines or dump new mechanics into `GameWorld.java` / `PlayerAccount.java`. Any new combat subsystem MUST be created in its own dedicated `*Manager.java` / `*Executor.java` (`<= 400` lines) gated by `FeatureFlags.java`.
- Always run `python scripts/verify_game.py` (`VERIFY_GAME_ALL_GREEN`) after any edit; if Client modified, run `python scripts/build_client.py` first (`-Xverify:all`).
