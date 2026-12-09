---
name: tlr-pet-fusion
description: >-
  Use this skill when modifying Disciples/Pets (Normal #181..183 & Elite #184..186),
  Pet AI (PetManager.java), Pet skill unlocking, Pet equipment/UI tabs, or the two
  mutually-exclusive Fusion mechanics (Luong Long Nhat The vs Potara Earrings #374).
---

# TLR Disciples (Pets) & Fusion System (`Reviewed: 2026-12-06`)

## Primary Files
- **Server Pet AI, Stats & Fusion**: [PetManager.java](../../../Server/src/tlr/server/PetManager.java), [PlayerAccount.java](../../../Server/src/tlr/server/PlayerAccount.java) (`PetData`, `getFusionCharDataId`), [GameWorld.java](../../../Server/src/tlr/server/GameWorld.java)
- **Client Pet UI & Target HUD**: [ant.java](../../../Client/patch_src/ant.java), [aod.java](../../../Client/patch_src/aod.java), [aoe.java](../../../Client/patch_src/aoe.java), [aog.java](../../../Client/patch_src/aog.java), [aoi.java](../../../Client/patch_src/aoi.java), [aok.java](../../../Client/patch_src/aok.java), [aps.java](../../../Client/patch_src/aps.java), [apt.java](../../../Client/patch_src/apt.java)

## Core Verified Rules
1. **Character IDs & Visual Scale**:
   - **Normal Pets (`+100%` Fusion)**: `#181 Uub` (av `118100`), `#182 Kagyu` (av `118200`), `#183 Tarble` (av `118300`) — obtained by defeating Super Broly.
   - **Elite Pets (`+120%` Fusion)**: `#184 Pan` (av `118400`), `#185 Kyabe` (av `118500`), `#186 Seeker` (av `118600`) — item `#337` from Broly Vampa Phase 3 (requires current Pet `Lv.10+`).
   - Scale: `0.6f` chibi when uncostumed; **100% full `1.0f` scale** when wearing a Costume (`type == 6`). Target HUD portrait stays locked to `118100..118600` (`isPetAvatarIcon` in `ant.java`) even during Oozaru `#7`. Clicking Pet HUD (`pl.a < 0`) opens Pet Info/Gear/Skills directly (no Friend/Trade popup).
2. **4 Skill Slots (`Equal 1/3 Probability`, Zero Bias)**:
   - Slot 1 (`Lv.1`): `{#1 Dragon, #38 Demon, #39 Galick}`
   - Slot 2 (`Lv.10`): `{#33 Kamejoko, #34 Masenko, #35 Antomic}` — **fixed `1000ms` (`1.0s`) CD & `500px` range**
   - Slot 3 (`Lv.25`): `{#37 Tái tạo NL, #3 Thái Dương Hạ San, #44 Liên hoàn}`
   - Slot 4 (`Lv.40`): `{#7 Biến khỉ, #43 Đẻ trứng, #16 Khiên NL}`
3. **Combat AI & Revenge**:
   - `Tấn công` (`status=1`): `1000px` radius around master; `Bảo vệ` (`status=2`): `300px` radius; hits both ground and flying (`moveType == 2`) mobs with `0.85s` CD quick-teleport (`cmd=16`).
   - Uses Slot 2 Beam (`500px`) as main farm attack every `1.0s`; switches to melee (`gapX = 36px`) ONLY if Slot 2 is locked or KI is insufficient for Slot 2 while Slot 1 has enough KI.
   - If Master is hit by a Player or Boss while Pet is in Attack/Protect, Pet chats `"Ngươi làm ta nổi giận rồi, <tên>"` and prioritizes that attacker. On death (`HP <= 0`), leaves soul sprite `xp.h` until revived.
4. **Two Mutually-Exclusive Fusions** *(stats computed independently then summed — never cross-multiply Master `%` onto Pet)*:
   - **Lưỡng Long (`fusionType = 1`, `10m`)**: Pet tab / chat `hop the`, VFX `509001..509010` (`zo.java`), icon `#509000`, forms `#190/#192`, persists across death & freezes timer across logout; **10-minute cooldown** (`luongLongCdRemMs`) after unfusing.
   - **Potara (`fusionType = 2`, permanent)**: Bag item `#374` (`400374.png`), VFX `509101..509110` (`zp.java`), icon `#509100`, 5 forms (`#244/#243/#188/#246/#189`). Cannot use while in Lưỡng Long and vice versa.
5. **Shared 5-Color Stones (`#117..#151`, Lv.1→7)**:
   - Pets share the exact same 5-color Stones (`Lv.1..7`) as Players (`4` main equips); all `8` deprecated pet-only stones (`#364..#371`) are removed, `#365` is removed from Broly drops, and legacy `#364..#371` auto-convert to corresponding Lv.4 5-color stones on login (`MapTransferManager.enterGame`) or at Bà Hạt Mít (`ForgeSystem`).

## Build, Verify & New-Feature Rule
- **New Pet / Fusion Mechanic Rule (`tlr-new-feature`)**: Any new Pet evolution, skill, or fusion variant MUST be placed in a dedicated `<PetFeature>Manager.java` (`<= 400` lines) gated by `FeatureFlags.java` — NEVER dump Pet logic back into `GameWorld.java` or `PlayerAccount.java`.
- Always run `python scripts/verify_game.py` (`VERIFY_GAME_ALL_GREEN`) after any edit (and `python scripts/build_client.py` if Client modified).
