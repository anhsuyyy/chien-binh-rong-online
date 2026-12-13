---
name: tlr-assets-pipeline
description: >-
  Use this skill when adding, editing, replacing, or auditing game images/audio/maps
  in Assets_Game/, allocating new 6-digit sprite/icon IDs, syncing hardlinks to
  Server/Client, retrieving reference sprites from Tham_Khao/Assets_ThamKhao/, or
  editing binary version_* tables with Web Studio (:18888).
---

# TLR Self-Contained 6-Digit Asset Pipeline (`Reviewed: 2026-12-06`)

## 1. Single Source of Truth (`Assets_Game/`) vs Reference Vault (`Tham_Khao/Assets_ThamKhao/`)
- **Self-Contained Entity Principle ("Sửa 1 chỗ")**: Every Character, Costume, Boss, Pet, Fusion, Mob, NPC, Skill, and Map folder inside `Assets_Game/` holds **100% of its own isolated assets** (dedicated Icon/Avatar + dedicated Death/Soul frames + dedicated Poses/VFX/Backgrounds). **NEVER share sprite/background IDs across two different entities or maps** — editing an image inside one entity's folder MUST only affect that exact entity!
- **`Tham_Khao/Assets_ThamKhao/` (Reference Vault — NEVER Auto-Synced to Players)**:
  - Holds archived legacy icons (`Icon_Chua_Dung/`), unused map backgrounds, and reference sprite packs.
  - **STRICT RULE**: NEVER read, list, search, inspect, or copy ANY file from `Tham_Khao/` (including `Tham_Khao/Assets_ThamKhao/`) into `Assets_Game/` or `Server/resources/` unless explicitly requested by the user!

## 2. Structured 6-Digit Pure Numeric ID Convention (No Text Suffixes in `.png` Filenames)
Each entity folder includes a descriptive `mo_ta_*.json` / `danh_sach_vat_pham.json` mapping pure numeric filenames to pose/item names:

| Prefix Band | Folder in `Assets_Game/` | Exact Slot Formula | Next Free Block |
| :--- | :--- | :--- | :--- |
| **`1CCCSS`** (`100100..126699`) | `01_NhanVat_CaiTrang_Boss/` (`01_Goku` .. `08_Boss_Va_Cai_Trang`) | `CCC = charDataId (001..266)`:<br>• `1CCC00.png` = Avatar HUD & Primary Costume Icon (`type == 6` in `version_item`)<br>• `1CCC01..02.png` = Isolated Death / Soul frames (`death` clip)<br>• `1CCC03..98.png` = Isolated Pose frames<br>• `1CCC99.png` = Secondary Costume Item Icon (when shared) | **`CCC = 267+` (`126700+`)** |
| **`2MMMSS`** (`200101..218499`) | `02_Quai_Mob/` (`001` .. `184`) | `MMM = mobAnimId (001..184)`: `2MMM01..99.png` = Isolated mob poses & `die_1/die_2` | **`MMM = 185+` (`218501+`)** |
| **`3NNNSS`** (`300100..304399`) | `03_NPC/` (`001` .. `043`) | `NNN = npcId (001..043)`:<br>• `3NNN00.png` = Round HUD Avatar (`ant.java`: `300000 + npcId * 100`)<br>• `3NNN01..04.png` = Map standing frames (`version_map`)<br>• `<lastFrame + 1>.png` (`3NNN03.png`, hoặc `301305.png` / `303105.png` với NPC 4 frame đứng `#13`, `#31`) = Dialogue portrait `1500x1500` (`DataMain.portraitFrame` / `PopupNpc` `aty.java`) | **`NNN = 044+` (`304400+`)** |
| **`4TTIII`** (`401001..475488`) | `04_Vat_Pham/` (`01_Ao` .. `75_Vat_Pham_Nhiem_Vu`, 46 active category folders) | `TT = itemType (01..75)`, `III = itemId (001..488)` (`#005 Áo` → `401005.png`, `#193 Đậu thần` → `414193.png`, `#374 Potara` → `444374.png`). Animated equip items (`#17 Thú cưỡi`, `#36 Pet bay`, `#37 Đeo lưng`, `#40 Logo clan`, `#46 Danh hiệu`, `#48 Hồn ma Gotenks`) have dedicated sub-folders containing `4TTIII.png` + worn frames `4TT801..999.png`! Costumes (`type == 6`) point to `1CCC00.png`. | **`III = 489+`** |
| **`5KKKSS`** (`500100..509199`) | `05_Ky_Nang_VFX/` (`01_Ky_Nang_Nhan_Vat`, `02_Ky_Nang_Boss`, `03_Hop_The_VFX`) | `KKK = skillId (001..049)` + `090` Lưỡng Long (`zo.java`) + `091` Potara (`zp.java`):<br>• `5KKK00.png` = Skill button & HUD `ItemTime` icon<br>• `5KKK01..99.png` = All custom V2 poses, waves, MobMe & darts of that skill | **`KKK = 050+` (`505000+`)** |
| **`6MMMLL`** (`600101..608899`, `611101..611718`) | `06_Ban_Do_Map/` (`001` .. `088`, `111` .. `117`) | `MMM = mapId` (`001..088` map thường/Hub, `111..117` 7 Hành tinh Ngọc Rồng Sao Đen): `6MMM01..99.png` = Isolated sky/ground/decor animation frames per map (`agr` cloned as `mapId * 100 + idx`). **HARD CLIENT LIMIT (`agv.class` `byte[2097152]`)**: EVERY map PNG MUST be **`< 2 MB`** (256-color Mode `P`)! | **`MMM = 089+` (`608901+`)** |
| **`7xxxxx`** (`700000..735305`) | `07_Giao_Dien_He_Thong/` & `08_Am_Thanh_Va_Hat/` | `700000 + oldId` for the `719` genuine UI/engine VFX icons (`acx.java` auto-maps any `< 100000` lookup to `700000 + id` in O(1)!), `mainimg/*`, stat banners (`735301..735305`), particles, SFX, BGM — **ZERO `< 100000` files in `icon/`!** | **`750000+`** |

## 3. Direct Single-Folder Architecture (ZERO `Server/resources/` or `Client/resources/`)
- **Server** (`ResourceSyncService.java`), **Desktop Client** (`auy.java` + `acx.java`), **Web Studio** (`Studio/server.mjs`), and **Android APK Builder** (`scripts/build_tlr_apk.py`) ALL read **directly from `Assets_Game/`**!
- Do **NOT** recreate `Server/resources/` or `Client/resources/`.
- When adding or validating assets in `Assets_Game/`, you can optionally run:
  ```powershell
  python scripts/sync_assets.py
  ```
  to normalize PNG headers, verify `< 2 MB` map limits, and update [asset-manifest.jsonl](../../../docs/architecture/asset-manifest.jsonl). Live `ResourceSyncService` automatically detects modified files in `Assets_Game/` within `2.5s` and hot-reloads them to connected Clients!

## 4. Quy Chuẩn Thiết Kế Map Mới (`5120×1600` / `6580×1800` Chuẩn TLR)
1. **Chiều cao & độ hùng vĩ**: Map farm chuẩn rộng `5120×1600` (5 mảnh `1024px`) hoặc `6580×1800` (6 mảnh `1024` + `436px`); địa hình `LG[1]` vươn cao `65%–80%` chiều cao map, bậc đứng cao nhất đạt `55%–66%` (`y = 820–1060px`), chừa `~35%` trời thoáng phía trên cho bay & quái bay.
2. **Tuyệt đối bất đối xứng & vách bậc thang liền khối (KHÔNG bệ bay lơ lửng)**: Bố cục cao độ mặt tiền `Solid` & các bậc vách phía sau `oneWay` thay đổi tự nhiên (không đối xứng Trái=Phải, công trình điểm nhấn đặt lệch tự nhiên), mọi tầng trên đều có vách đá/trụ chống cắm liền xuống đất.
3. **Đủ 3 lớp & đúng công thức `aap`/`aaq` (`layerX = baseX - camPx * px`)**:
   - `LG[0]` (4 lớp parallax `1714px`): nền trời/mây/núi xa dùng `px < 0` (`-0.90 → -0.70`), lặp 3 bản `bx = -1714, 0, +1714`, luôn giữ **`auto_scroll = false`**; ảnh điểm nhấn cố định theo sân (như Kén Ma Bư `#74`) bắt buộc `px = 1.0`; ảnh đơn bầu trời (`repeatX = false` như 2 mặt trời `#75`) phải tính `baseX = centerX - w/2 - |px| * centerX` để luôn nằm trong khung hình.
   - `LG[1]` (mảnh `1024px`, `px = 1.0`, nền trời trong suốt) + `LG[2]` (tiền cảnh đáy `1024×300`, `px = 1.0`, tầng `Z8`).
   - Toàn bộ vùng đáp cổng biên (`leftPortalY` / `rightPortalY`) và bãi Boss phải nằm trên `Solid` (`!oneWay`) để `DataMain.findGroundY` luôn trả đúng cao độ mặt đất.
