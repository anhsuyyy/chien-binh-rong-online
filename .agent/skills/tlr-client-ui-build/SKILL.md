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
| `GameScreen` / `GamePanel` | `ajo` / `amw` | **`ajx`** / **`anf`** | `ajx.k()` = UI stage `ye` |
| `MyPlayerHud` / `PlayerTargetHud` / `MobTargetHud` | `anj` / `ank` / `ani` | **`ans`** / **`ant`** / **`anr`** | `ans.class` & `abd.class` run 100% original `tlr103` (delete any `ans.java`/`abd.java` patch); `abn`/`ant`/`anr` sync `tlr103` layout & fonts (`aeh.g`/`aeh.e`), `ant` hides on NPC (`aba`) click, routes Boss to `anr`, keeps Disciple (`<0`) portrait & Tab 3 / `cmd=53` inspect; overhead HP bar `yf` stays disabled |
| `MainScreen` (Login & Char Create) / NPC Dialogue | `ake` / `ant` | **`ake`** / **`ant(aba)`** | NRO Login (`750042` + 4 orange buttons over `mainimg/113`) via `NroLoginCreateUi`/`NroLoginModalHelper`/`NroMFont`/`NroMGraphics`/`NroPaintPopUp`; 35 NPC dialogue portraits |
| `ButtonSkill` / `ButtonAttack` / `Input` | `ane` / `amx` / `aeq` | **`ann`** / **`ang`** / **`aeq`** | Blocks keys `1..7` walking to NPC / `pkType=0` |
| `Dialog` / `SkillTab` / `TuDongTable` | `alm` / `aog` / `aqh` | **`alv`** / **`aop`** / **`aqt`** | |
| `GenericPanel` / `PetDialog` / `InfoPlayer` | `anu` / `ant` / `apg+aph` | **`aod`** / **`aoe`** / **`aps+apt`** | |
| `Item` / `SlotItem` / `BagTable` / `PopupInfo` | `agd` / `alc` / `alt` / `atb` | **`agh`** / **`all`** / **`amc`** / **`atq`** | Use `aod.resolveObfEnum("alv$d"\|"atq$e"\|"atq$b", ...)` to avoid field shadowing! |
| `ServerSelect` / `Settings` / `ResourceLoader` | `akl` / `aeb` / `act+auo` | **`aku`** / **`aek`** / **`acx+auy`** | Locked `60 FPS` VSync (`World.step` cap `0.0133f`) |

## Render Layer Invariant (`yb.java` / `yj.java` / `ya.java`)
- Character names & chat bubbles flush via `yb.renderCharacterTopLayerFromWorldPass` immediately after `abh.aa()` — **above** all Character/Boss/NPC bodies, **below** projectiles (`acb`) and explosions/VFX (`zy`, `V2SkillEngine`, `abf`). Never push overlapping names vertically.

## New Client UI / VFX Modular Rule (`tlr-new-feature`)
- When adding a new UI panel, HUD widget, or VFX engine on the Client, **create a standalone helper class** in `Client/patch_src/<FeatureName>Helper.java` (`<= 400` lines) and place only a **1–3 line call hook** inside the obfuscated class (`ajx.java`, `aod.java`, `ant.java`, etc.). Never inject hundreds of lines directly into obfuscated classes.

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
