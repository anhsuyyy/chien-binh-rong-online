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
| `MainScreen` (Login & Char Create) / NPC Dialogue | `ake` / `ant` | **`ake`** / **`ant(aba)`** | NRO Login (`750042` + 4 orange buttons over `mainimg/113`) via `NroLoginCreateUi`/`NroLoginModalHelper`/`NroMFont`/`NroMGraphics`/`NroPaintPopUp`; 35 NPC dialogue portraits |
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

## Crisp Typography & UI Frame Rule (`1920x1080` Virtual -> `1280x720` Window)
Because `ye` uses a virtual `1920x1080` Stage running inside the default `1280x720` window (`0.6667x` scale) and `aeh.java` bakes TTF fonts at `32px` with `genMipMaps = false` and `Linear` filtering, all UI patches MUST follow these invariants:
1. **Strict Minimum Font Size (`fontSize >= 24.0f`)**:
   - **NEVER use `fontSize < 24.0f`** on Stage `1920x1080` so total texture minification stays `<= 2.0x` against the `32px` atlas (`aeh.java`).
   - Standard ranges:
     - Secondary labels / compact action buttons: **`24.0f – 25.0f`**
     - Body text / card titles / primary buttons: **`26.0f – 29.0f`**
     - Top tabs / main headers: **`29.0f – 34.0f`**
2. **High-Contrast Outlined Font (`aeh.g` / `aeh.f`) on Dark/Brown/Colored Backgrounds**:
   - On brown panels, dark backgrounds, or colored buttons/sub-tabs (`mainimg/46`, `mainimg/50`, `mainimg/53`, `mainimg/19..30`), **ALWAYS use light text (`Color.WHITE` or bright gold `akx.a.h`) with outlined `aeh.g` / `aeh.f`**.
   - **FORBIDDEN**: drawing dark un-outlined text (`aeh.e` with brown `akx.a.d`) onto brown NinePatch backgrounds. Reserve dark un-outlined `aeh.e` strictly for bright cream/white cards (`mainimg/52`, white WorldChat card).
3. **Anti-Aliased Rounded Frames & Physical-Pixel Snapping (`UiCrispUtil`)**:
   - **FORBIDDEN**: drawing rounded boxes with raw `Pixmap.fillCircle` (causes jagged stair-stepped corners at `1280x720`).
   - Always use native `tlr103` HD NinePatches (`acy.a("mainimg/...")`, e.g., `mainimg/52`, `mainimg/46`, `mainimg/50`, `mainimg/53`) OR generate SDF anti-aliased rounded regions via `UiCrispUtil.buildSdfRoundedRegion(...)` (`radial alpha = clamp(r - dist + 0.5f, 0, 1)`).
   - Snap custom actor & text draw coordinates to physical pixels via `UiCrispUtil.snap(v, physScale)` (`Math.round(v * physScale) / physScale`) so static and scrolling labels never blur on sub-pixel boundaries at `1280x720` or `1920x1080`.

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
