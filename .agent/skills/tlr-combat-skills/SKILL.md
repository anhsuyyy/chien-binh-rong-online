---
name: tlr-combat-skills
description: >-
  Use this skill when modifying player combat, the 5-stat point allocation system
  (HP/KI/SD/Giáp/Crit up to Lv.80), the 28 player skills, damage formulas, status effects
  (Stun, Hypnosis, Socola, Troi, Shield), or client skill VFX in V2SkillEngine.java.
---

# TLR Combat, Stats & Player Skills (`Reviewed: 2026-12-14`)

## Primary Files (Read ONLY the single small file you touch!)
- **5-Stat Allocation (`86` lines)**: [StatPointManager.java](../../../Server/src/tlr/server/StatPointManager.java), [PlayerAccount.java](../../../Server/src/tlr/server/PlayerAccount.java)
- **Skill Learning (`76` lines) & EXP/Level (`100` lines)**: [SkillLearnManager.java](../../../Server/src/tlr/server/SkillLearnManager.java), [PlayerExpLevelManager.java](../../../Server/src/tlr/server/PlayerExpLevelManager.java)
- **Skill Execution by Planet & PvP (`176–485` lines each)**: [SkillCastDispatcher.java](../../../Server/src/tlr/server/SkillCastDispatcher.java), [BasicAttackBeamSkills.java](../../../Server/src/tlr/server/BasicAttackBeamSkills.java), [EarthSkillExecutor.java](../../../Server/src/tlr/server/EarthSkillExecutor.java), [NamekSkillExecutor.java](../../../Server/src/tlr/server/NamekSkillExecutor.java), [XaydaSkillExecutor.java](../../../Server/src/tlr/server/XaydaSkillExecutor.java), [NroSkillPvpHelper.java](../../../Server/src/tlr/server/NroSkillPvpHelper.java), [CombatDamageEngine.java](../../../Server/src/tlr/server/CombatDamageEngine.java), [NroEightSkillsSmokeTest.java](../../../Server/src/tlr/server/NroEightSkillsSmokeTest.java)
- **Client Skill VFX & Input**: [aii.java](../../../Client/patch_src/aii.java), [V2SkillEngine.java](../../../Client/patch_src/V2SkillEngine.java), [abx.java](../../../Client/patch_src/abx.java), [abj.java](../../../Client/patch_src/abj.java), [yk.java](../../../Client/patch_src/yk.java), [MoveThenAttackAbh.java](../../../Client/patch_src/MoveThenAttackAbh.java), [ang.java](../../../Client/patch_src/ang.java), [ann.java](../../../Client/patch_src/ann.java), [zm.java](../../../Client/patch_src/zm.java)
- **Binary Skill Table**: `Server/data/versions/version_skill` (parsed/edited via `Studio/lib/binaryParser.mjs` & `:18888`)

## Hard Technical Invariants (NEVER Violate)
1. **Strict Separation of 27 Player Skills (`8/hành tinh + Biến hình`) vs 19 Boss Skills**:
   - **27 Player Skills**: `{1, 38, 39, 40, 44, 33, 34, 35, 41, 42, 43, 45, 46, 47, 3, 7, 9, 12, 16, 18, 22, 28, 29, 30, 31, 32, 37}` (`9` skills/class: `8` base + `1` Transformation).
   - **Deprecated (Permanently Removed)**: `#4 Thần Lực Trói Buộc` (gỡ khỏi Xayda), `#24 Hoá Khổng Lồ` & `#27 Bước Sóng Tức Thời` — never re-enable.
   - Players must NEVER learn or cast Boss-exclusive skills (`{36, 2, 5, 6, 8, 10, 11, 13, 14, 15, 17, 19, 20, 21, 23, 25, 26, 48, 49}`).
2. **5-Stat Progression (`Max Lv.80 = 80 Tỷ SM`)**:
   - Every `+1 Level`: auto `+1` to all **5 stats** (`HP`, `KI`, `Sức đánh`, `Giáp`, `Chí mạng`) + `+10` free points (`Lv.80 = 800 free pts`).
   - Conversion: `1 HP pt = +400 HP` (`statId=1`), `1 KI pt = +400 KI` (`statId=2`), `1 SD pt = +20 Attack` (`statId=3`), **`1 Giáp pt = +2 Defense` (`statId=5`, icon `735304`, wired via `aih.aj[1..2]` in `PacketWriter.java` & `aga.java`)**, `1 Crit pt = +0.1% Crit` (`statId=4`, stored in tenths `1000` scale; formatted via `aop.fmtTenthsPct`).
   - Anti-inflation caps: Costumes capped at `+20% → +30%`; Transformations `#28..#32` capped at `+10% → +30%`.
3. **Key Skill Mechanics (NRO Standardized)**:
   - **Melee (`#1/#38/#39`) & Beams (`#33/#34/#35`)**: Melee `90×75`, `mc=[1,2,4,8,16,32,70]`. Beams fixed `attackRangeX = 500px` at ALL levels for both Master & Pet; visual scale `Lv.1–3 = 40%`, `Lv.4–6 = 70%`, `Lv.7 = 100%`.
   - **`#3 TDHS`, `#40 Kaioken`, `#41 DCTT`, `#42 Thôi miên`**: `#3` blinds Mob/Boss/PvP (`3..9s`, `300..480px`). `#40` rolls `crit/1000` (`nextInt(1000)` + `100%` if bound/`dcttNextHitCrit`). `#41` has `1100×650px` range (`yk.java` & `MAX_PLAYER_RANGED_DIST = 1350px`), deals `200%` (not forced Crit), stuns `1.0..4.0s`, and enables `dcttNextHitCrit = true` (`100%` Crit on next hit). `#42` sleeps Mob/Boss/PvP `5..11s` with `0%` wake-up bonus damage.
   - **Pure Equipment-Stat Skills (`#9 QCKK`, `#12 Bom Hi Sinh`, `#22 Makankosappo`)**: Computed strictly from `equipAttack / equipMaxHp / equipMaxMp` (no buff/debuff/crit multipliers), hitting Mob, Boss, and valid PvP Players while respecting `#16 Khiên NL`. Charge times synced Server+Client (`4.0s` QCKK, `3.0s` Makankosappo, `2.0s` Bom; immune to `#47 Trói` & `#3 TDHS` while charging, and `abx`/`abj` hold hover/lock Auto safely). `#9 QCKK` throws at `450..750px`, adds `10%` MaxHP of ALL living non-Boss non-`#95` mobs & living real players in zone, AoE `380..560px`. `#12 Bom` deals `50% equipMaxHp` (or `Monkey equipMaxHp / 2.5` while `#7 Hóa Khỉ`), AoE `430..610px`. `#22 Makankosappo` deals `70% → 130% equipMaxMp`, fixed `950×550px` range, drains `100% KI`.
   - **`#18 Trị thương`, `#43 Đẻ trứng`, `#45 Biến Sôcôla`**: `#18` heals `50..80%` MaxHP & MaxKI to **ALL** players & visible Pets within `300..900px` (revives knocked-out players & Pets, regardless of PK/Clan) and self-heals caster. `#43` lasts `120..240s` (CD `360..540s`), MobMe deals `30..90%` (`NroSkillPvpHelper.getMobMeDamagePct`), sends bolts on **`cmd=92 sub=96`** (NEVER `cmd=18`). `#45` lasts `30s` fixed (`+10..+40%` damage taken) on Mob/Boss/PvP.
   - **`#16 Khiên NL`, `#46 Huýt sáo`, `#47 Trói` & CC Locks**: `#16` (`15..45s`) reduces every hit to `1 HP`; incoming damage `> 1.0 × MaxHP` shatters Shield **while that breaking hit still deducts only `1 HP`**. `#46` grants `+40..+100%` MaxHP for `30s` (`450px`) and cures `bindUntilMs` (`#47` bị Trói) for **ALL** living players & visible Pets in range (regardless of PK/Clan; both player-cast and pet-cast), with NO Crit bonus; CC victims (`Choáng #3/#41`, `Thôi miên #42`, `Bị Trói #47`) cannot self-cast `#46` or eat Senzu Beans (`ItemUseManager`), and Server+Client (`aii.java`/`V2SkillEngine`/`abx`/`abj`/`MoveThenAttackAbh`/`MoveThenPickItem`) lock movement, ground clicks & Auto while CC'd or `hp <= 0`. `#47` binds Mob/Boss/PvP `5..35s` (`500..5000` KI, `100%` Crit on all hits) and breaks immediately on caster move (caster holding Trói retains free walk to cut rope) or ANY skill cast (`SkillCastDispatcher`, `V2TroiHoldComponent`, `ann`, `ang`).
   - **`#37 Tái tạo năng lượng (TTNL)`**: Channels up to `10s` (`+4..+10%` HP/KI per sec, no HUD buff timer icon `503700`); mid-air TTNL hovers via velocity/gravity-zero in `abx` without `StaticBody` lock and cancels immediately on movement (`> 6px` after `180ms` coast grace), drop/jump, attack, or any skill cast except `#46` (pressing `#37` again toggle-cancels even during cooldown).

## Build, Verify & New-Feature Rule
- **New Skill / Mechanic Rule (`tlr-new-feature`)**: NEVER bloat existing executors past `~450` lines or dump new mechanics into `GameWorld.java` / `PlayerAccount.java`. Any new combat subsystem MUST be created in its own dedicated `*Manager.java` / `*Executor.java` (`<= 400` lines) gated by `FeatureFlags.java`.
- Always run `python scripts/verify_game.py` (`VERIFY_GAME_ALL_GREEN`) after any edit; if Client modified, run `python scripts/build_client.py` first (`-Xverify:all`).
