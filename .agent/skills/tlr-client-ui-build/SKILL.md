---
name: tlr-client-ui-build
description: >-
  Use this skill whenever editing any file in Client/patch_src/, inspecting
  obfuscated classes in game.jar.bak_tlr103, modifying HUD/Auto/Dialogs/Server-selection,
  compiling the Desktop Client, verifying bytecode (-Xverify:all), or building TLR_Online.apk.
---

# TLR Client Patching, Obfuscated Map & Build (`Reviewed: 2026-12-06`)

## Critical Warning on Obfuscated Class Names (`v1.0.2` vs `tlr103 v1.0.3`)
- Reference decompiled files in `Tham_Khao/Nguon_Ngoai/ClientSrc/obf/` are **`v1.0.2`**, whereas the real base JAR is **`Client/game.jar.bak_tlr103` (`v1.0.3`)**. Classes from `ah*` onward shifted names!
- **ALWAYS run `Client\jre\bin\javap.exe -cp Client\game.jar.bak_tlr103 -p <class>`** before patching a new Client class!

## Key Verified `tlr103` Class Mapping
| Role | `v1.0.2` | **`tlr103` (Actual)** | Notes |
| :--- | :---: | :---: | :--- |
| `GameScreen` / `GirlkunScreen` / `GamePanel` | `ajo` / `ajy?` / `amw` | **`ajx`** / **`ajy`** / **`anf`** | `ajx.k()` = UI stage `ye`; `ajx.e(float)` hooked -> `WorldLayerPipeline`; `ajy.render(float)` hooked -> `UiStageLayerPipeline` |
| `OnScreenNotify` / `Toast` / `FloatingDamage` | `ci` / `cj` / `ck` | **`aci`** / **`acj`** / **`acm+acn`** | `aci` draws on Stage Z12 (`MarqueeStageActor`); `ack` (`UnderScreenNotify`) & `acj` (`AlertNotify`) stay in `yb`; `acm`/`acn` (`TextDamage`/`TextRecovery` in `ajx.ak`) flush at end of Z10 before Stage |
| `PopupConfirm` / `PopupInput` / `SelectChar/Item` | `ato` / `atp` / `atz/aua` | **`ato`** / **`atr`** / **`atz+aua`** | Note: in `tlr103`, `atr` = `PopupInput` (`atp` = empty `PopupDetailOptionInfo`); `atz`/`aua` sit at Stage Z14 (`atq` owner check) |
| `MyPlayerHud` / `PlayerTargetHud` / `MobTargetHud` | `anj` / `ank` / `ani` | **`ans`** / **`ant`** / **`anr`** | `ans.class` & `abd.class` run 100% original `tlr103` (delete any `ans.java`/`abd.java` patch); `abn`/`ant`/`anr` sync `tlr103` layout & fonts (`aeh.g`/`aeh.e`), `ant` hides on NPC (`aba`) click, routes Boss to `anr`, keeps Disciple (`<0`) portrait & Tab 3 / `cmd=53` inspect; overhead HP bar `yf` stays disabled |
| `MainScreen` (Login & Char Create) / NPC Dialogue | `ake` / `ant` | **`ake`** / **`ant(aba)`** | NRO Login (`750042` + 4 orange buttons over `750050` fallback `mainimg/113`) via `NroLoginCreateUi`/`NroLoginModalHelper`/`NroMFont`/`NroMGraphics`/`NroPaintPopUp`; 35 NPC dialogue portraits |
| `ButtonSkill` / `ButtonAttack` / `Input` | `ane` / `amx` / `aeq` | **`ann`** / **`ang`** / **`aeq`** | Blocks keys `1..7` walking to NPC / `pkType=0` |
| `Dialog` / `SkillTab` / `TuDongTable` | `alm` / `aog` / `aqh` | **`alv`** / **`aop`** / **`aqt`** | |
| `GenericPanel` / `PetDialog` / `InfoPlayer` | `anu` / `ant` / `apg+aph` | **`aod`** / **`aoe`** / **`aps+apt`** | |
| `Item` / `SlotItem` / `BagTable` / `PopupInfo` | `agd` / `alc` / `alt` / `atb` | **`agh`** / **`all`** / **`amc`** / **`atq`** | Use `aod.resolveObfEnum("alv$d"\|"atq$e"\|"atq$b", ...)` to avoid field shadowing! |
| `ServerSelect` / `Settings` / `ResourceLoader` | `akl` / `aeb` / `act+auo` | **`aku`** / **`aek`** / **`acx+auy`** | Locked `60 FPS` VSync (`World.step` cap `0.0133f`) |

## 19-Layer Standardized Render Pipeline (`Z0 -> Z18`, `Reviewed: 2026-12-08`)
- **`WorldLayerPipeline.java` (`Z0 -> Z10`, hooked from `ajx.e(float)` via `patch_ady_v2.py`)**:
  - `Z0..Z1` map far/terrain; `Z2` portals, objects, ground VFX & monkey transform dust (`zm.renderGroundDust`); `Z3` NPCs (`aba`) -> Mobs (`aat`); `Z4` behind auras (`abr` w/ `IN_Z4_PASS`: TTNL `129..140` + `45..48` & `V2BehindAuraEffect.renderBehind`); `Z5` players/pets/mounts (`abq`, `abm`, `Socola`, `V2MobMe`, `abz/aby`); `Z6` front body/CC VFX (`IN_Z6_PASS`: shield, `V2Cast`, `Kaioken`, `LienHoan`, `zm` burst, `Troi`/`Sleep`/`Stun`, `aau`/`yn`); `Z7` projectiles (`ad`) -> impacts/slashes (`Z7.1 -> Z7.2`); `Z8` map foreground particles/layers; `Z9` dropped loot (`aaj`: `aal` + `yj`) above foreground; `Z10` world overheads (`yj` + `ya` NPC->Mob->Other->Me) then UI-cam `acm`/`acn` damage/recovery numbers (`ajx.ak`) before Stage.
- **`UiStageLayerPipeline.java` (`Z11 -> Z18`, hooked from `anf.m()` & `ajy.render(float)` before `Stage.draw()`)**:
  - Within `anf`: `Z11` base HUD < `Z12` (`aoa`, `anz`, `WorldChatTopHudHelper.HudGroup`) < `Z13` (`anq` quick chat).
  - On `Stage.getRoot()`: `Z11/Z12` (`anf` + `MarqueeStageActor` hosting `aci.renderOnStage`) < `Z13` (`aty`) < `Z14` (`alv`/`atz`/`aua` primary windows, auto-hiding orphan `atq`) < `Z15` (`atq`, `aop.SubModalBackdrop`, `auc`, `aub`) < `Z16` (`atu`) < `Z17` (`ato`/`atr`/`att`/`atv`/`atx`/`auh` blocking modals) < `Z18` (`TextraLabel` & post-Stage `ajx.c(float)` `acj` toast/auto-attack label). Keep `ya.f_()` strictly returning `yj.FRONT_PASS` (never flush names inside `ya.c`).

## New Client UI / VFX Modular Rule (`tlr-new-feature`)
- When adding a new UI panel, HUD widget, or VFX engine on the Client, **create a standalone helper class** in `Client/patch_src/<FeatureName>Helper.java` (`<= 400` lines) and place only a **1–3 line call hook** inside the obfuscated class (`ajx.java`, `aod.java`, `ant.java`, etc.). Never inject hundreds of lines directly into obfuscated classes.

## Crisp Typography, `UiPalette` Color Standard, Alignment & Unified Orange HUD (`1920x1080` Virtual -> `1280x720` Window)
Because `ye` uses a virtual `1920x1080` Stage running inside the default `1280x720` window (`0.6667x` scale) and `aeh.java` bakes NRO TTF fonts (`barmeneb.ttf` / `chelthm.ttf`) at `32px` with `genMipMaps = false` and `Linear` filtering, ALL new and edited UI patches MUST import/follow **`UiPalette.java`** and obey these invariants:
1. **Strict 4-Tier Font Size Hierarchy (`fontSize >= 24.0f`, NEVER `< 24.0f`)**:
   - **Tier 1 (World Overheads)**: Player & Boss overhead name (`abn`) = **`34.0f`**; NPC overhead name (`abd`) = **`30.0f`**.
   - **Tier 2 (Major Titles & Main Tabs)**: Top tabs, popup item/skill/quest headers, Bag character name (`aog`), Boss HUD name (`anr`) = **`30.0f – 33.0f`**.
   - **Tier 3 (Primary Info, Stats & Buttons)**: Top-left HUD `+15%` (`ans`/`ant`: `HP/KI/Lv` **`25.0f`**, name pill **`27.0f`**), Boss HUD (`[BOSS]`/`Lv`/`HP` **`26.0f`**), Map/Zone pills (`ank`/`anl` **`26.0f`**), Stat lines (`+HP/+KI/SD/CD` **`27.0f`**), Orange/Purple buttons (`alj` **`26.0f`**), Equip slot labels (`all` **`25.0f`**).
   - **Tier 4 (Sub-Descriptions & Notes)**: Item/Skill/Quest descriptions & secondary notes = **`24.0f – 25.0f`** (always **`2–3px` smaller** than stat/primary info lines by using a separate `24–25pt` `TextraLabel` — **NEVER** use `[%90]` markup because `TextraTypist` quantizes `[%N]` in `25%` steps down to `75% < 24pt`; single-label legacy popups like `atq` stay at uniform `27pt`).
2. **Unified 6-Group `UiPalette` Color Standard**:
   - **Titles / Skill Names / Stat Numbers**: Gold **`#FFE040`** (all stat lines MUST use **White label + Gold number**, including item description bonuses via `ExtendedEquipTooltipHelper.highlightDescStatNumbers`; item titles keep 3 drop quality tiers **White `#FFFFFF` / Yellow `#FFE040` / Red `#FF5555`** + upgrade `+N` `#D68FFF`).
   - **Descriptions / Body Text**: Bright **White `#FFFFFF`** with dark outline (`aeh.g` / `aeh.f`) on brown/dark/colored backgrounds (**FORBIDDEN**: dark un-outlined `aeh.e` brown on brown). Reserve un-outlined Dark Brown **`#562705`** (`aeh.e`) strictly for bright cream/white cards (`mainimg/52`, `mainimg/100`, `mainimg/125`, WorldChat card).
   - **Levels (`Cấp độ yêu cầu`, `Cấp X`, `Lv`)**: **ONLY White `#FFFFFF`, Gold `#FFE040`, or Red `#FF6B5B`** (White+Gold when met/normal, Red when unmet/unlearned — **NEVER green for levels**).
   - **Class Requirement Met / Quest Hints / Maxed**: Bright Green **`#7CFF5B`**.
   - **Special Effects (`Kháng lạnh Cold`, `Bay miễn KI`, `Linh hồn đã ép`)**: Ice Blue **`#7AE8FF`**.
   - **Warnings / Trade-Lock (`Không thể giao dịch`) / Unmet**: Red-Orange **`#FF6B5B`**.
3. **Line Spacing, Strict Centering & Unified Orange HUD**:
   - **Line Spacing (`aeh.java`)**: Normalize TextraLabel `effLineHeight` in **`[1.32f, 1.42f]`** (clean Vietnamese diacritic clearance without huge gaps).
   - **Exact Centering**: All buttons (`alj`) & item slots (`all`) MUST use **`Align.center` (`1`)** (NEVER `Align.top (2)` or legacy `padBottom(25f)`). All `acw` HUD/pill text MUST center on real midpoint `0.5f` with `acv.e` (NEVER legacy `Saira-Bold` offsets `5/7`, `4/7`, `5/9`).
   - **Unified Orange HUD & Anti-Aliased Frames (`UiCrispUtil`)**: Top HUD panels (`ans`, `ant`, `anr` Boss HUD, `ank`, `anl`) share the cohesive **glossy NRO orange + dark-brown border** theme. **FORBIDDEN**: `Pixmap.fillCircle` — always use HD NinePatch `acy.a("mainimg/...")` or SDF `UiCrispUtil.buildSdfRoundedRegion(...)` + `UiCrispUtil.snap(v, physScale)`.

## Standardized Build & Bytecode Verification Commands (`Original Lightweight Architecture`)
1. **Desktop Dev Jar (`--release 8` + `patch_ady_v2` + `package_client_v2` + `-Xverify:all`)**:
   ```powershell
   python scripts/build_client.py
   ```
   *(Never skip `-Xverify:all` — must print `ALL_CLASSES_VERIFIED_OK=...` and `CLIENT_BUILD_AND_VERIFY_SUCCESS`!)*
2. **Standalone PC Release (`Releases/ChienBinhRong_PC_v0/ChienBinhRong.exe` + `.zip` via `jlink` + `jpackage`)**:
   ```powershell
   python scripts/build_pc_client.py
   ```
   *(Original-style native `.exe` + slim self-contained JRE + lightweight `game.jar`; standalone player PCs auto-download resource pack into `%USERPROFILE%/AppData/LocalLow/ChienBinhRongOnline/` from Server `:7551/android-res/` via `ClientResourcePackService.java`).*
3. **Android Release APK (`Releases/ChienBinhRong_v0.apk` — `~17 MB` Original Slim Architecture)**:
   ```powershell
   python scripts/build_tlr_apk.py
   ```
   *(Pass `--full` ONLY if explicitly asked to embed all 538 MB of `Assets_Game/` offline inside the APK).*
