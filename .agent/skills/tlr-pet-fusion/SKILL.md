---
name: tlr-pet-fusion
description: >-
  Use this skill when modifying Disciples/Pets (Normal #181..183 & Elite #184..186),
  Pet AI (PetManager.java), Pet skill unlocking, Pet equipment/UI tabs, or the two
  mutually-exclusive Fusion mechanics (Luong Long Nhat The vs Potara Earrings #374).
---

# TLR Disciples (Pets) & Fusion System (`Reviewed: 2026-12-10`)

## Primary Files (`<= 400` lines/file — 9 Pet Modules + SmokeTest)
- **Server Pet Modules (`Server/src/tlr/server/`)**: [PetManager.java](../../../Server/src/tlr/server/PetManager.java) (facade), [PetProfileGrowthService.java](../../../Server/src/tlr/server/PetProfileGrowthService.java) (identity/level/5-stat allocation), [PetZoneSyncService.java](../../../Server/src/tlr/server/PetZoneSyncService.java) (`cmd=99/100` & 6-slot view), [PetItemGearFusionService.java](../../../Server/src/tlr/server/PetItemGearFusionService.java) (`#337/#338/#373/#374`, 6 slots, fusion), [PetStatusCommandService.java](../../../Server/src/tlr/server/PetStatusCommandService.java) (`cmd=100` sub=0..3 & chat), [PetCombatDamageHandler.java](../../../Server/src/tlr/server/PetCombatDamageHandler.java), [PetAiLoopService.java](../../../Server/src/tlr/server/PetAiLoopService.java), [PetMovementHelper.java](../../../Server/src/tlr/server/PetMovementHelper.java), [PetSkillCastExecutor.java](../../../Server/src/tlr/server/PetSkillCastExecutor.java), [PetFusionSmokeTest.java](../../../Server/src/tlr/server/PetFusionSmokeTest.java), [PetAiParitySmokeTest.java](../../../Server/src/tlr/server/PetAiParitySmokeTest.java), [PlayerAccount.java](../../../Server/src/tlr/server/PlayerAccount.java) (`PetData`, `getPetFreeStatPoints`, `recalcInlinePetStats`)
- **Client Pet UI & Target HUD (`Client/patch_src/`)**: [PetStatUpgradeTab.java](../../../Client/patch_src/PetStatUpgradeTab.java) (`cmd=100 sub=3`), [aod.java](../../../Client/patch_src/aod.java), [aog.java](../../../Client/patch_src/aog.java) (6 slots), [aon.java](../../../Client/patch_src/aon.java) (4 sub-tabs), [aoj.java](../../../Client/patch_src/aoj.java), [aoi.java](../../../Client/patch_src/aoi.java), [aok.java](../../../Client/patch_src/aok.java), [amc.java](../../../Client/patch_src/amc.java), [ant.java](../../../Client/patch_src/ant.java), [apt.java](../../../Client/patch_src/apt.java), [WorldLayerPipeline.java](../../../Client/patch_src/WorldLayerPipeline.java)

## Core Verified Rules
1. **Character IDs, 6 Equip Slots & Visual Scale**:
   - **Normal Pets (`+100%` Fusion)**: `#181 Uub` (av `118100`), `#182 Kagyu` (av `118200`), `#183 Tarble` (av `118300`) — obtained by defeating Super Broly (note: Super Broly Phase 2 `420M HP` takes normal damage; only Phase 1 `15M HP` checks `< maxHp/80` armor when `currentPhaseIdx == 0`), or NV35 (`#338`, Trade-Locked).
   - **Elite Pets (`+120%` Fusion)**: `#184 Pan` (av `118400`), `#185 Kyabe` (av `118500`), `#186 Seeker` (av `118600`) — strictly item `#337` (never `#466` Golden Frieza costume!), drops independently at **`20%`** from Broly Vampa Phase 3 (`MobDropPickupManager.rollBrolyVampaP3EliteEgg`, protected at `prio = 2` in `PickupAntiSpamGuard`), requires current Pet `Lv.10+`.
   - **6 Equip Slots (`PET_STORAGE_SLOTS = {0, 1, 2, 3, 4, 8}`)**: `0=Áo`, `1=Quần`, `2=Găng`, `3=Giày`, `4=Cải trang`, `8=Linh hồn cải trang đệ tử (#458 only; #176 rejected)`. Legacy gear in slots `5/6/7` returns safely to Master Bag/Box on `sanitizeAndReconcileLoadedPet`.
   - Scale: `0.6f` chibi when uncostumed; **100% full `1.0f` scale** when wearing a Costume (`type == 6`). Target HUD portrait stays locked to `118100..118600` (`isPetAvatarIcon` in `ant.java`) even during Oozaru `#7`. Clicking Pet HUD (`pl.a < 0`) opens Pet Info/Gear/Skills directly.
2. **Manual 5-Stat Point Allocation (`cmd=100 sub=3`, `+10 free pts/level`)**:
   - Lv.1 starts with `10` free points (`alloc*=0`); every level up grants `+10` free points (never auto-spent). Players manually allocate `+1/+5/+10` via `PetStatUpgradeTab` (`cmd=100 sub=3`, `statId * 1000 + pts` for HP/KI/SĐ/Giáp/CM), synced live via `PetZoneSyncService.buildPetAccountView` and immediately updating Master stats if fused.
3. **4 Skill Slots (`Equal 1/3 Probability`, Zero Bias)**:
   - Slot 1 (`Lv.1`): `{#1 Dragon, #38 Demon, #39 Galick}`
   - Slot 2 (`Lv.10`): `{#33 Kamejoko, #34 Masenko, #35 Antomic}` — **fixed `1000ms` (`1.0s`) CD & `800px` range (`dy <= 460px` ground-shot)**
   - Slot 3 (`Lv.25`): `{#37 Tái tạo NL, #3 Thái Dương Hạ San, #44 Liên hoàn}`
   - Slot 4 (`Lv.40`): `{#7 Biến khỉ, #43 Đẻ trứng, #16 Khiên NL}`
4. **Combat AI, Home Regen, Fusion Flight, PvP CC & Revive (`60s`)**:
   - `Tấn công` (`status=1`): `1300px` scan / `1420px` leash (`2200px` / `2400px` with Bùa Đệ Tử `#513`); `Bảo vệ` (`status=2`): fixed `560px` scan / `620px` leash (not expanded by `#513`); hits both ground and flying (`moveType == 2`) mobs. Follow stand gap `130px` (`175px` trigger, `115..155px` idle), anti-ledge fall (`PetMovementHelper.resolveSafeFollowX`), smooth movement (`min 420px/s`), `1.2s` CD teleport (`cmd=16`) ONLY on `wallBlocked`, `dist > 700px`, or stuck `>= 1200ms`. When `master.hp <= 0L`, Pet stands completely still.
   - **Range-aware NRO Combat**: Close (`dx <= 110, dy <= 85`) prioritizes Slot 3 `#44` -> Slot 1 Melee (`#1/#38/#39`); Mid/Range (`dist <= 800, dy <= 460`) casts Slot 2 Beam (`1.0s` CD) **grounded** (`ensurePetGroundedBeforeCast`, `520px` standoff, stands still during `1.0s` CD without creeping; `teleportPetNearTarget` lands on ground when `dy <= 460px`).
   - **`Về nhà` (`status=3`) & Revive (`60s`)**: Revives after `PetManager.PET_REVIVE_DELAY_MS = 60_000L` (both in world and at home); recovers `HP +5%` (`>= 50`), `KI +5%` (`>= 50`), and `stamina +25` every `5s` (`tick % 50 == 0`). `petAutoBean` triggers when `pet.stamina <= 0`.
   - **Defense & PvP CC**: `dodgePct` dodges mob hits (`0L`), `reflectPct` reflects mob damage (`m.hp >= 1L`, excludes `#20/#95`); PvP CC (`#3 TDHS`, `#42 Thôi miên` wakes on hit, `#47 Trói` released by `#46 Huýt sáo` / `releaseCasterTroi`, `#45 Sôcôla` +damage after `320ms`) respects `#16 Khiên`, locks AI & interrupts `#37 TTNL`, and clears on death/fusion/despawn.
   - **Fusion Flight**: When visible in live zone at `dist > 85px`, `performFusion` sets `pendingFusion`, chats `"Hợp thể thôi sư phụ!"`, glides beside Master (`p.x ± 30f`, `cmd=82` `isSensor=false`), and completes fusion after `350ms` (immediate when `<= 85px` or `Về nhà`).
   - If Master is hit by a Player or Boss while Pet is in Attack/Protect, Pet chats `"Ngươi làm ta nổi giận rồi, <tên>"` and prioritizes that attacker. On death (`HP <= 0`), leaves soul sprite `xp.h` until revived.
5. **Two Mutually-Exclusive Fusions, Shop & TradeLock** *(1-bracket `%` independent sum — never cross-multiply Master `%` onto Pet; **always clears ALL temporary Pet buffs** — Huýt sáo, Biến Khỉ, SSJ, Khiên, MobMe, TTNL, Stun/Blind — and recalculates baseline Pet stats right before Fusion)*:
   - **Lưỡng Long (`fusionType = 1`, `10m`)**: Pet tab / chat `hop the`, VFX `509001..509010` (`zo.java`), icon `#509000`, forms `#190/#192`, persists across death & freezes timer across logout; **10-minute cooldown** (`luongLongCdRemMs`) after unfusing.
   - **Potara (`fusionType = 2`, permanent)**: Bag item `#374` (`400374.png`), VFX `509101..509110` (`zp.java`), icon `#509100`, 5 forms (`#244/#243/#188/#246/#189`). Sold at **Shop Mr. Satan `#25` — Tab `Đặc quyền` (`1,000 Ngọc`)**, Trade-Locked (`11561`).
   - **Táo xanh (`#373`)**: Sold at Planet Shop (`openClassShop`/`openJingleColdShop`) — Tab `Vật phẩm` (`1,000 Vàng`, **Tradable**). **Broly Costumes**: `#155` (`200 Ngọc`) & `#156` (`400 Ngọc`) in Shop Mr. Satan `#25` — Tab `Cải trang`. `#337` & `#338` are Trade-Locked (`11561`, `prio=2` drop protection).
6. **Shared 5-Color Stones (`#117..#151`, Lv.1→7)**:
   - Pets share the exact same 5-color Stones (`Lv.1..7`) as Players (`4` main equips); all `8` deprecated pet-only stones (`#364..#371`) are removed, `#365` is removed from Broly drops, and legacy `#364..#371` auto-convert to corresponding Lv.4 5-color stones on login (`MapTransferManager.enterGame`) or at Bà Hạt Mít (`ForgeSystem`).

## Build, Verify & New-Feature Rule
- **New Pet / Fusion Mechanic Rule (`tlr-new-feature`)**: Any new Pet evolution, skill, or fusion variant MUST be placed in a dedicated `<PetFeature>Manager.java` (`<= 400` lines) gated by `FeatureFlags.java` — NEVER dump Pet logic back into `GameWorld.java` or `PlayerAccount.java`.
- Always run `python scripts/verify_game.py` (`VERIFY_GAME_ALL_GREEN`) after any edit (and `python scripts/build_client.py` if Client modified).
