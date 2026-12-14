# Thiết Kế Hệ Thống Cửa Hàng Bùa Chuẩn NRO (`Shop Bùa`)

**Ngày**: 2026-12-14  
**Nhánh triển khai dự kiến**: `feature/charm-shop` *(tách từ `main` sau khi gộp `feature/fix-apk-camera-zoom`)*  
**Công tắc cô lập**: `FeatureFlags.ENABLE_CHARM_SHOP = true`

---

## 1. Mục Đích & Bối Cảnh

Bổ sung hệ thống **Cửa Hàng Bùa chuẩn Ngọc Rồng Online (NRO)** vào *Chiến Binh Rồng Online* (`TLR103`):
- Tạo vòng tiêu thụ Ngọc xanh bền vững (`1 → 4,500 Ngọc`) phục vụ cày cấp, cày Đệ tử và farm quái PvE.
- Mang đúng cảm giác quen thuộc của NRO gốc: mua Bùa theo `3` gói thời gian (`1 giờ`, `8 giờ`, `1 tháng`), kích hoạt trực tiếp lên nhân vật không tốn ô hành trang, cộng dồn thời gian khi mua thêm, **trôi theo giờ thực kể cả khi offline**, và dùng trọn bộ icon `x4` (`64×64`) chuẩn NRO.

---

## 2. Mục Tiêu, Ngoài Phạm Vi & Chống Lỗi (Goals / Non-Goals / Anti-Goals)

### Goals (Bắt buộc đạt)
1. **10 loại Bùa chuẩn NRO** (`#506..#515` trong `version_item`, mỗi Bùa `1` file icon PNG `64×64` độc lập `419506.png..419515.png` nhập từ `Tham_Khao/Nguon_Ngoai/SRC NRO NEW 01/Server/resources/normal/image/4/icon/1403..1409.png`).
2. **Mở Shop Bùa 3 Tab (`Bùa 1 giờ | Bùa 8 giờ | Bùa 1 tháng`)** tại **Bà Hạt Mít (`#10`)** đặt ở **5 bản đồ**: `3` Làng trung tâm khởi đầu (`#8 Làng Aru`, `#3 Làng Neiru`, `#13 Làng Kakarot`), `#79 Siêu Thị`, và giữ nguyên `#28 Đảo Kame`.
3. **Kích hoạt tức thì & cộng dồn theo thời gian thực (`epoch millis`)**: không chiếm túi đồ, không thể giao dịch/ký gửi/gửi thư, tiếp tục đếm ngược cả khi nhân vật offline; mua xong tự cập nhật hạn mới ngay trên Shop Bùa mà **không nhảy về Tab 0**.
4. **Cộng dồn Bùa Trí Tuệ theo kiểu cộng thẳng (`×9` tối đa, không nhân chồng `×24`)**: mua cả `Trí Tuệ (×2) + x3 + x4` = `2 + 3 + 4 = ×9` TNSM đánh quái.
5. **Đủ bộ kiểm thử hồi quy (`CharmShopSmokeTest.java`)** và vượt qua `python scripts/build_client.py` (`-Xverify:all`) + `python scripts/verify_game.py` (`VERIFY_GAME_ALL_GREEN`).

### Non-Goals (Không làm trong đợt này)
- **Không** đưa Bùa vào Hành trang / Rương đồ / Giao dịch / Chợ Ký Gửi / Hòm Thư.
- **Không** đẩy `10` lá Bùa `1 tháng` lên thanh HUD `9` ô chiến đấu (`BossEngine.HudBuffActor`) để tránh chật HUD skill/thuốc và tránh tràn `int` (`24.85` ngày) của `cmd=92 sub=99`; người chơi xem hạn còn lại trực tiếp khi mở **Cửa hàng bùa** (chuẩn NRO gốc).
- **Không** áp dụng Bùa PvE (`Mạnh Mẽ`, `Da Trâu`, `Oai Hùng`, `Bất Tử`, `Đệ Tử`) cho **PvP giữa người chơi** hay **Boss Thế Giới / Boss Phó bản / Boss Khiêu chiến 1v1** để không phá cân bằng PvP & săn Boss.

### Anti-Goals (Cấm xảy ra)
- Không nhân chồng `×2 × 3 × 4 = ×24` hoặc nhân nhầm lên phần thưởng EXP Nhiệm vụ Chính tuyến / NV Ngày / Phó bản Doanh Trại.
- Không phát sinh lỗ hổng mua từ xa (chặn map không có NPC `#10`), không trừ Ngọc âm / race condition khi spam click, không cho phép spoof `qty > 1` làm cháy Ngọc.
- Không vi phạm luật Safe Zone `>= 500px` quanh NPC trên 3 Làng khởi đầu (`HubMapsSmokeTest`).
- Không vượt trần số dòng/byte của dự án (`CharmShopManager.java <= 400`, `CharmShopSmokeTest.java <= 400`, `PlayerAccount.java <= 1800`, `TlrServerMain.java <= 1400`, `GameWorld.java <= 700`, `AGENTS.md < 23,800` bytes).

---

## 3. Phương Án Kiến Trúc (Approaches)

- **Cách 1 (ĐÃ CHỌN)** — Tái dụng `ShopPanel` (`cmd=61`) gốc với `CHARM_SHOP_ID` riêng:
  - Dùng đúng giao thức `cmd=61` có sẵn để mở `ShopPanel` với `3` tab: **`Bùa 1 giờ` (`tabIdx=0`)**, **`Bùa 8 giờ` (`tabIdx=1`)**, **`Bùa 1 tháng` (`tabIdx=2`)**.
  - Cấp dải `shopId` riêng: `CHARM_SHOP_ID_BASE = 700_000` (xoay vòng `700_000..799_999` mỗi lần mở/làm mới) để tách bạch tuyệt đối khỏi Shop thường (`100..32900`) và Shop Bang (`600`).
  - **Sửa đồng bộ thứ tự trường wire `cmd=61 sub=0` ở `TlrServerMain.java`** *(kiểm chứng `javap adz.a(IIIII)` & `atq$19`)*: Client gửi `(itemSlotIdx, tabIdx, shopId, itemTplId, qty)` — đọc đúng `int itemSlotIdx = in.readInt(); int tabIdx = in.readInt(); int shopId = in.readInt();` (đồng thời sửa luôn lỗi ẩn cho Shop Bang `CLAN_SHOP_ID = 600`).
  - Mỗi lá Bùa gửi trong `cmd=61` được gán `item.expireMs = p.charmExpireMs.get(tplId)` (nếu đang còn hạn `> now`):
    - Client `atq` (`PopupInfoItem`) tự hiển thị **`Hạn sử dụng: HH:mm dd/MM/yyyy`**.
    - Hook nhỏ tại `ExtendedEquipTooltipHelper` + `CharmShopClientHelper` (`<= 120` dòng) hiển thị thêm dòng màu xanh lá **`Đang kích hoạt · Còn lại: X ngày Y giờ`** (hoặc **`Chưa kích hoạt`**) theo chuẩn `UiPalette` (`>= 24pt`).
    - Patch nhẹ **`ye.r()`** (hoặc `ady.class` `cmd=61`): nếu `ShopPanel` (`ye.am`) đang mở và nhận gói làm mới trong dải `[700_000..799_999]`, giữ mở thay vì gọi `alv.b()` làm đóng bảng Shop.
    - Patch nhẹ **`aqw.java` (`TabShopV2`)**: khi `shopId` cũ và mới cùng nằm trong `[700_000..799_999]`, giữ nguyên `tabIdx` người chơi đang đứng thay vì reset về tab `0`.
    - Patch nhẹ **`aqv$a$1`** (`scripts/patch_ady_v2.py` hoặc `CharmShopClientHelper`): ẩn nút **`"Mua nhiều"` (`atq.v`)** khi mở Shop Bùa (`[700_000..799_999]`), chỉ giữ duy nhất nút **`"Mua"` (`atq.u`, gửi `qty = 1`)** đúng chuẩn NRO gốc.
  - **Ưu điểm**: Tái dụng `100%` layout HD, ScrollPane, icon Ngọc, kiểm chứng `-Xverify:all` và tương thích PC + Android APK ngay lập tức.

### Cách 2 (BỎ) — Tự vẽ Popup Shop Bùa custom hoàn toàn trên Client
- Phải dựng lại toàn bộ bảng tab, thẻ vật phẩm, scroll, tooltip, đồng bộ cỡ chữ/layout Android APK; tốn gấp 3× công sức và dễ lệch UI mà không mang lại lợi ích UX hơn Cách 1.

---

## 4. Đặc Tả Chi Tiết Dữ Liệu, Vật Phẩm & Tài Nguyên

### 4.1. Bảng 10 Bùa mới trong `version_item` (`type = 19`, `classId = 0`, `maxStack = 1`, `isUpToUp = false`, `levelReq = 0`)

Toàn bộ `10` icon PNG (`64×64`) được sao chép vào `Assets_Game/04_Vat_Pham/19_Item_Time/` theo mã 6 chữ số `419506.png .. 419515.png` (mỗi item `1` file độc lập để sửa 1 không ảnh hưởng nhau), cập nhật `danh_sach_vat_pham.json` (nếu có) và chạy `python scripts/sync_assets.py`.

| Item ID | Icon ID | Nguồn NRO `x4` (`64×64`) | Tên Bùa | 1 giờ (`tab=0`) | 8 giờ (`tab=1`) | 1 tháng (`tab=2`) | Mô tả (`desc` trong `version_item`) |
| :---: | :---: | :---: | :--- | :---: | :---: | :---: | :--- |
| `#506` | `419506` | `1403.png` | **Bùa Trí Tuệ** | `5` Ngọc | `20` Ngọc | `500` Ngọc | `Tiềm năng và sức mạnh khi đánh quái tăng gấp đôi (×2). Cộng dồn thẳng với Bùa Trí Tuệ x3, x4 (tối đa ×9).` |
| `#507` | `419507` | `1404.png` | **Bùa Mạnh Mẽ** | `5` Ngọc | `20` Ngọc | `500` Ngọc | `Tăng +150% sát thương khi đánh Quái (không áp dụng cho Boss và PvP).` |
| `#508` | `419508` | `1405.png` | **Bùa Da Trâu** | `3` Ngọc | `10` Ngọc | `250` Ngọc | `Giảm 50% sát thương nhận vào khi bị Quái tấn công (không áp dụng cho Boss và PvP).` |
| `#509` | `419509` | `1406.png` | **Bùa Oai Hùng** | `7` Ngọc | `28` Ngọc | `700` Ngọc | `Quái Tinh Anh và Thủ Lĩnh khiếp sợ, đánh bạn yếu xuống ngang Quái thường.` |
| `#510` | `419510` | `1407.png` | **Bùa Bất Tử** | `7` Ngọc | `28` Ngọc | `700` Ngọc | `Không bao giờ bị Quái đánh chết (giữ lại 1 HP). Phải hồi máu trên 1 HP mới đánh tiếp được (không chống Boss và PvP).` |
| `#511` | `419511` | `1408.png` | **Bùa Dẻo Dai** | `1` Ngọc | `4` Ngọc | `100` Ngọc | `Thể lực nhân vật không bao giờ bị giảm khi chiến đấu.` |
| `#512` | `419512` | `1409.png` | **Bùa Thu Hút** | `2` Ngọc | `10` Ngọc | `250` Ngọc | `Vật phẩm rơi từ Quái/Boss thuộc quyền sở hữu của bạn tự động bay vào hành trang.` |
| `#513` | `419513` | `1403.png` | **Bùa Đệ Tử** | `10` Ngọc | `60` Ngọc | `1,500` Ngọc | `Đệ tử tự săn quái khắp khu không cần sư phụ đứng gần, giảm 50% sát thương từ Quái và ×2 TNSM khi đánh Quái.` |
| `#514` | `419514` | `1406.png` | **Bùa Trí Tuệ x3** | `15` Ngọc | `60` Ngọc | `1,500` Ngọc | `Tiềm năng và sức mạnh khi đánh quái tăng gấp ba (×3). Cộng dồn thẳng với Bùa Trí Tuệ thường & x4 (tối đa ×9).` |
| `#515` | `419515` | `1407.png` | **Bùa Trí Tuệ x4** | `45` Ngọc | `180` Ngọc | `4,500` Ngọc | `Tiềm năng và sức mạnh khi đánh quái tăng gấp bốn (×4). Cộng dồn thẳng với Bùa Trí Tuệ thường & x3 (tối đa ×9).` |

- `ItemTradePolicy.isTradeLocked(int)`: chặn cứng toàn bộ `#506..#515` (`return true`), đồng thời `ShopManager.isPurchasableInShop` trả `false` để không thể mua qua luồng Shop thường vào túi.

### 4.2. Vị Trí NPC Bà Hạt Mít (`#10`) & Menu

- **5 bản đồ đặt Bà Hạt Mít (`#10`)**:
  1. `#28 Đảo Kame`: giữ nguyên (`x = 1080f, y = 360f`).
  2. `#8 Làng Aru` *(Trái Đất)*: đặt cụm trái an toàn (`Bulma #4` `500f`, `Trunks #41` `700f`, **Bà Hạt Mít `#10`** `900f` — cách quái đầu `1420f` đúng `520px >= 500px`).
  3. `#3 Làng Neiru` *(Namếc)*: `Dende #5` `420f`, **Bà Hạt Mít `#10`** `640f` (đẩy điểm bắt đầu quái từ `1000f -> 1160f`, đạt `520px >= 500px`).
  4. `#13 Làng Kakarot` *(Xayda)*: `Appule #6` `340f`, `Vua Vegeta #9` `520f`, `Bardock #31` `700f`, **Bà Hạt Mít `#10`** `880f` (cách quái đầu `1400f` đúng `520px >= 500px`).
  5. `#79 Siêu Thị` (`3000×1520, y = 250f`): giãn đều `10` NPC bước `280px` (`Brief 240`, `Bulma 520`, `Dende 800`, `Appule 1080`, **Bà Hạt Mít `#10` `1360`**, `Mr. Satan 1640`, `Uron 1920`, `Ký Gửi 2200`, `Vòng Quay 2480`, `Quản Lý Bang 2760`).
  - *(Mọi bản đồ đều chạy qua `HubWorldManager.enforceNpcSafeZones()` và cập nhật `HubMapsSmokeTest` kiểm tra đủ 10 NPC Siêu Thị).*
- **Menu Bà Hạt Mít (`NpcDialogueManager.java`)**:
  - Khi `FeatureFlags.ENABLE_CHARM_SHOP == true`:
    - Nếu nhân vật **chưa nhận thưởng hôm nay** (theo ngày giờ VN `Asia/Ho_Chi_Minh`): hiển thị thêm nút **`"Thưởng Bùa 1h miễn phí"`** ở đầu menu (chuẩn NRO gốc `NpcFactory.java:1933`). Bấm vào sẽ nhận ngẫu nhiên **`1` giờ (`60` phút)** của `1` trong `7` Bùa cơ bản (`#506..#512`, khớp `Util.nextInt(213, 219)`), cộng dồn thẳng vào hạn hiện có và khóa đến `00:00` ngày hôm sau (kiểm tra atomic trong `synchronized (p)`).
    - Hiển thị nút **`"Cửa hàng bùa"`** ngay trước `"Cửa hàng"` (giữ đầy đủ menu đập đồ/ghép đá/ghép Ngọc Rồng/cửa hàng bảo vệ thống nhất ở cả 5 bản đồ).
  - Chọn `"Cửa hàng bùa"` → gọi `CharmShopManager.openCharmShop(p)`.

---

## 5. Đặc Tả Cơ Chế Hoạt Động Chi Tiết (10 Bùa & Lưu Trữ)

### 5.1. Lưu Trữ, Mua Cộng Dồn & Thưởng 1h Miễn Phí Hằng Ngày (`CharmShopManager.java` <= 400 dòng)
- **Trường dữ liệu trên `PlayerAccount`** (`2` dòng khai báo):
  ```java
  public final Map<Integer, Long> charmExpireMs = new ConcurrentHashMap<>();
  public String lastFreeCharmDate = "";
  ```
- **JSON persistence (`Server/data/players/*.json`)**: lưu object `"charms": {"506": 1797250000000, ...}` và `"lastFreeCharmDate": "2026-12-14"`; tự động bỏ qua/dọn entry đã hết hạn (`expireMs <= now`) khi load & save. Không đóng băng khi logout — thời gian trôi liên tục theo `System.currentTimeMillis()`.
- **Thưởng Bùa 1h miễn phí mỗi ngày (`handleClaimDailyFreeCharm(PlayerAccount p)`)**:
  - Yêu cầu `FeatureFlags.ENABLE_CHARM_SHOP`, nhân vật đang ở bản đồ có Bà Hạt Mít `#10` (`isBabaCharmMap(p.mapId)`).
  - Trong `synchronized (p)`: lấy ngày hiện tại `LocalDate.now(VN_ZONE).toString()`; nếu đã trùng `p.lastFreeCharmDate` → từ chối bằng Toast `"Hôm nay bạn đã nhận Bùa 1 giờ miễn phí rồi!"`.
  - Nếu chưa nhận: quay ngẫu nhiên `1` trong `7` Bùa cơ bản (`#506..#512`), cộng `+60` phút (`3_600_000L` ms, tôn trọng trần `365` ngày), cập nhật `p.lastFreeCharmDate = today`, gọi `p.save()`, gửi Toast `"Chúc mừng! Bạn nhận được 1 giờ <Tên Bùa> miễn phí! Tổng còn lại: ..."`.
- **Mua Bùa (`cmd=61 sub=0` khi `CharmShopManager.isCharmShopId(shopId)`)**:
  1. Kiểm tra `FeatureFlags.ENABLE_CHARM_SHOP`, `!PlayerTradeManager.rejectIfTrading(p)`, nhân vật đang đứng ở bản đồ có NPC `#10` (`isBabaCharmMap(p.mapId)`), `tabIdx ∈ {0, 1, 2}`, `itemTplId ∈ [506..515]`.
  2. Từ chối thẳng nếu `qty != 1` (Client đã ẩn `"Mua nhiều"` cho Shop Bùa, Server vẫn chặn cứng gói tin spoof `qty != 1` với Toast từ chối).
  3. Thời lượng gói: `tab 0 = 3_600_000L` (`1h`), `tab 1 = 28_800_000L` (`8h`), `tab 2 = 2_592_000_000L` (`30` ngày).
  4. Bên trong `synchronized (p)`: kiểm tra `p.gem >= price` → trừ `p.gem -= price`; tính `base = Math.max(now, curExpire)`, `next = Math.min(now + MAX_STACK_MS, base + durationMs)` với trần cộng dồn an toàn `MAX_STACK_MS = 365L * 86_400_000L` (`365` ngày — nếu đã đạt trần từ chối mua trước khi trừ Ngọc).
  5. Nếu mua `#511 Bùa Dẻo Dai` lúc `p.stamina <= 0`, nâng `p.stamina = Math.max(1, p.stamina)` để chiến đấu được ngay.
  6. Ngoài khóa (hoặc ngay sau cập nhật): `p.save()`, `PacketWriter.sendCurrencies(p.conn, p)`, `QuestManager.incrementDaily(p, 3, 1)`, gửi Toast `"Đã kích hoạt <Tên Bùa> (+<gói>)! Tổng còn lại: <X ngày Y giờ / X giờ Y phút>"`, và gọi `CharmShopManager.openCharmShop(p)` để làm mới hạn dùng ngay trên giao diện Shop.

### 5.2. Công Thức & Điểm Hook Của 10 Bùa

1. **Bùa Trí Tuệ (`#506` `×2`), `x3` (`#514`), `x4` (`#515`)** *(Chuẩn NRO gốc + chốt cộng thẳng tối đa `×9`)*:
   - Hàm `CharmShopManager.getWisdomExpBonus(PlayerAccount p, long now)`:
     - `int sum = (has506 ? 2 : 0) + (has514 ? 3 : 0) + (has515 ? 4 : 0);`
     - Trả về `sum > 0 ? (sum - 1.0) : 0.0`.
   - **Phạm vi áp dụng chặt chuẩn NRO (`isFieldMobForWisdom(LiveMob m)`)**: Áp dụng cho **Sư phụ trực tiếp đánh Quái thực chiến** (Quái bản đồ & Quái phòng Phó bản Doanh Trại: `m != null && !m.isWorldBoss && m.worldBossId == 0 && m.templateId != 20 && m.templateId != 95`) **VÀ phần `30%` TNSM Sư phụ được chia khi Đệ tử đánh Quái thực chiến** (`PetProfileGrowthService.addPetExp` nhánh `fromFieldMob = true`).
     - **KHÔNG** nhân trên Boss Thế Giới, Boss Phó bản Doanh Trại, Xên Con, Boss 1v1 (`BossDamagePassiveHandler`).
     - **KHÔNG** nhân trên `#95` Máy đo lực đấm (khu an toàn) và `#20` Người rơm.
     - **KHÔNG** nhân trên phần thưởng EXP Nhiệm vụ Chính tuyến, NV Ngày, thưởng phá đảo Doanh Trại (`5M EXP`), hay đồng đội Bang AFK (`shareHitExpToClanAllies`).
   - Hook tại `PlayerExpLevelManager.addPlayerExp(PlayerAccount p, long gain, boolean isMobCombat)`:
     - Giữ overload cũ `addPlayerExp(p, gain)` gọi `addPlayerExp(p, gain, false)`.
     - Truyền `isMobCombat = true` từ `ClanPartyFarmService.grantHitExpOnImpact` (khi `CharmShopManager.isFieldMobForWisdom(m)`), `MobZoneAiLoop` (Mafuba kết liễu quái thường), và `PetProfileGrowthService.addPetExp` (nhánh chia `30%` cho Sư phụ từ quái thường khi `master.hp > 0L`).
     - Công thức tổng: `totalMult = p.getItemExpMultiplier(now) + (isMobCombat ? CharmShopManager.getWisdomExpBonus(p, now) : 0.0)`.
     - Kiểm chứng bảng giá trị (không dùng thức ăn): `0` bùa = `×1`; `x2` = `×2`; `x3` = `×3`; `x4` = `×4`; `x2+x3` = `×5`; `x2+x4` = `×6`; `x3+x4` = `×7`; `x2+x3+x4` = **`×9`** (không bao giờ `×24`); kèm Mật ong (`+1.0`) = `×10`.

2. **Bùa Mạnh Mẽ (`#507` — `+150%` sát thương lên Quái)**:
   - Hook tại `CombatDamageEngine.applyMobDamage` (khi `m != null && !m.isWorldBoss && m.templateId != 20`):
     - Nếu `CharmShopManager.hasCharm(p, CHARM_POWER, now)` → `raw *= 2.5` (`+150%`, khớp `SkillService.java:629-631` `dameHit += dameHit * 150 / 100`).
   - Không hook vào `applyFixedEquipMobDamage`, Boss Thế Giới / Phó bản / Khiêu chiến 1v1, hay PvP Player.

3. **Bùa Da Trâu (`#508` — giảm `50%` sát thương từ Quái)**:
   - Hook tại `MobZoneAiLoop` (nhánh Quái đánh `PlayerAccount victim`):
     - Sau khi trừ Giáp & áp luật chênh cấp `> 5`, nếu `CharmShopManager.hasCharm(victim, CHARM_TOUGH_SKIN, now)` → `rawDmg = Math.max(1L, rawDmg / 2L)` (khớp `MobService.java:145-147`).
   - Không áp cho Boss hay PvP.

4. **Bùa Oai Hùng (`#509` — Quái Tinh Anh / Thủ Lĩnh đánh yếu như Quái thường)**:
   - Hook tại `MobZoneAiLoop` (nhánh Quái đánh `PlayerAccount victim`):
     - Bình thường `baseAtk = (variantId == 2) ? round(level * 34) : (variantId == 1 ? level * 24 : level * 12)`.
     - Nếu `m.variantId > 0 && CharmShopManager.hasCharm(victim, CHARM_MAJESTIC, now)` → `baseAtk = m.level * 12L`.

5. **Bùa Bất Tử (`#510` — Quái không đánh chết được, giữ `1 HP`, đánh quái `0` dame lúc `1 HP`)** *(Chuẩn NRO gốc `Player.java:1053` & `SkillService.java:626`)*:
   - Hook 1 (`MobZoneAiLoop`, nhánh Quái đánh `PlayerAccount victim`):
     - Nếu `!shieldHeld && CharmShopManager.hasCharm(victim, CHARM_IMMORTAL, now)` và `victim.hp > 0L` và `dealt >= victim.hp`: kẹp `dealt = Math.max(0L, victim.hp - 1L)` → `victim.hp` luôn giữ đúng `1L`, không bật popup chết, vẫn đồng bộ HP & damage về Client.
   - Hook 2 (`CombatDamageEngine.applyMobDamage` & `applyFixedEquipMobDamage`, nhánh đánh `LiveMob`):
     - Nếu `p.hp <= 1L && CharmShopManager.hasCharm(p, CHARM_IMMORTAL, now)`: sát thương đánh vào Quái = **`0L`** (không trừ máu quái, không cộng TNSM, vẫn cho bấm chiêu/ăn Đậu/hồi máu `#18/#21/#37` bình thường; khi HP `> 1L` lập tức đánh lại bình thường!).
   - Hoàn toàn không đụng tới Boss hay PvP (không bao giờ gây khóa chiêu nhầm trong Boss/PvP).

6. **Bùa Dẻo Dai (`#511` — Thể lực không giảm)** *(Chuẩn NRO gốc `SkillService.java:125-132`)*:
   - Hook tại `SkillCastDispatcher.handleSkillUse`:
     - Nếu `CharmShopManager.hasCharm(p, CHARM_STAMINA, now)`: không trừ `p.stamina` mỗi `5` đòn (khi mua `#511` mà `p.stamina == 0`, tự phục hồi tối thiểu lên `1` để chiến đấu ngay).

7. **Bùa Thu Hút (`#512` — Tự hút vật phẩm của bạn VÀ của Đệ tử đánh rơi vào túi Sư phụ)** *(Chuẩn NRO gốc `MobService.java:104-122`)*:
   - Lưu ý trong TLR: cả khi nhân vật chính lẫn khi Đệ tử giết quái (`MobDropPickupManager.onMobKilled`), `d.ownerPlayerId` đều gán bằng `master.playerId`.
   - Hook tại `MobZoneAiLoop.tryAutoPickInZone(ZoneInstance z, PlayerAccount p, long now)`:
     - Chạy ngay cả khi `p.autoPickItem == false` nếu `CharmShopManager.hasCharm(p, CHARM_MAGNET, now)`.
     - Với mọi vật phẩm thuộc quyền sở hữu của `p` (`gd.ownerPlayerId == p.playerId`, cả do Sư phụ hay Đệ tử giết quái/Boss rơi ra, loại trừ Ngọc Rồng Sao Đen `#289..#295`, đã rớt `>= 350ms`): tự động hút vào túi Sư phụ toàn khu (không giới hạn `640px`, tôn trọng chỗ trống túi & `PickupAntiSpamGuard.allowAutoPickTick`, kích hoạt hiệu ứng bay đồ `aam.java`).
     - Vật phẩm không thuộc quyền sở hữu của `p` vẫn chỉ nhặt khi bật `p.autoPickItem` trong `640px`.

8. **Bùa Đệ Tử (`#513` — `×2` Sát thương, `-50%` ST từ Quái, `×2` TNSM Đệ tử & lâu tụt thể lực)** *(Chuẩn NRO gốc `NPoint.java:1205, 1332` & `SkillService.java:114-118`)*:
   - Hook 1 (`PetSkillCastExecutor.executePetSkillCast`):
     - **Lâu tụt thể lực hơn**: bình thường `4` đòn trừ `1` thể lực → khi Sư phụ có `CHARM_DISCIPLE`: **`10` đòn** mới trừ `1` thể lực (giảm `2.5×` tốc độ hao thể lực khớp tỉ lệ `2 → 5` của NRO gốc).
     - **Sát thương Đệ tử ×2 khi đánh Quái** (`!hitBoss && !hitPlayer && targetMob != null && !targetMob.isWorldBoss`): `rawDmg *= 2L` (không nhân khi đánh Boss/PvP).
     - **×2 TNSM cho Đệ tử khi đánh Quái**: `tn = Math.max(1L, tn * 2L)` truyền vào `PetProfileGrowthService.addPetExp(z, master, tn, true)` (truyền cờ `fromFieldMob = true` để phần `30%` chia về Sư phụ đang sống cũng được ăn `Bùa Trí Tuệ` của Sư phụ, không áp lên Boss!).
   - Hook 2 (`PetCombatDamageHandler.applyMobHitToPet`):
     - **Giảm `50%` sát thương từ Quái**: nếu `CharmShopManager.hasCharm(master, CHARM_DISCIPLE, now)` → `rawDmg = Math.max(1L, rawDmg / 2L)`.
   - Hook 3 (`PetAiLoopService.tickCombatAi`):
     - Mở rộng phạm vi quét/đeo bám Quái thường của Đệ tử khi Sư phụ còn sống (`master.hp > 0L`, `pet.status == 1 || pet.status == 2`) để Đệ tử chủ động săn quái xa hơn mà không cần Sư phụ bám sát từng con; **khi Sư phụ chết (`master.hp <= 0L`), giữ nguyên quy tắc NRO: Đệ tử dừng đánh** (không cày/ăn đậu/tự hồi sinh khi sư phụ đang chết).

---

## 6. Phần Giao Lại Cho Đội Kỹ Thuật Quyết Định (Left to Builder)

- Cấu trúc nội bộ `CharmShopManager.java` (mảng hằng `CharmDef`, cách định dạng chuỗi thời gian còn lại `"X ngày Y giờ"` / `"X giờ Y phút"` / `"X phút"`).
- Cài đặt chi tiết `scripts/import_charm_icons.py` (tạo 10 file `419506..419515.png` từ 7 file NRO `1403..1409.png` và thêm 10 mục `#506..#515` vào `version_item`, tăng `itemVersion` +1, tương thích Web Studio `/api/studio-meta`).
- Chi tiết cắt ghép bytecode / source `Client/patch_src/aqw.java` & `Client/patch_src/CharmShopClientHelper.java` giữ nguyên tab khi refresh Shop Bùa và hiện trạng thái/thời gian còn lại gọn gàng đúng chuẩn `UiPalette` (`>= 24pt`, Zero-GC).
- Chi tiết các bài test trong `CharmShopSmokeTest.java` (khóa toàn bộ 10 Bùa, bảng cộng dồn `x2/x3/x4 -> x5/x6/x7/x9`, tường lửa không áp PvP/Boss/Quest EXP, lưu/đọc JSON trôi giờ thực, chặn mua sai map/thiếu Ngọc/spoof `qty`, và 5 vị trí NPC `#10` + Safe Zone `>= 500px`).
