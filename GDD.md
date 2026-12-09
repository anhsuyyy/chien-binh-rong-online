# GAME DESIGN DOCUMENT (GDD) — CHIẾN BINH RỒNG ONLINE

> **Phiên bản thiết kế**: Kiến trúc Làm Lại Từ Đầu (Clean Rebuild V2 — `2026-12-06`)  
> **Nền tảng**: PC Windows (`.exe` / Java) & Android (`.apk`) · Server `Java 11` · Client `LibGDX Java 8` · Web Studio `:18888`

---

## Chương 1. Triết Lý Thiết Kế & Kiến Trúc Chống Lỗi Chéo

1. **Làm lại sạch từ nền tảng cốt lõi**: Loại bỏ toàn bộ cơ chế thừa, đá rác, chỉ số phình đại (inflation) và các file nghìn dòng chồng chéo cũ. Mọi con số chiến đấu xoay quanh trần **`Max Level 80`** rõ ràng, dễ tính nhẩm.
2. **Quy tắc `1 Chức năng = 1 File đơn nhiệm (<= 400 dòng)`**:
   - Mỗi cơ chế mới tách thành class độc lập trong `Server/src/tlr/server/` (và helper riêng trong `Client/patch_src/` nếu có giao diện mới).
   - Các file điều phối trung tâm chỉ đặt **1–3 dòng hook** kèm công tắc trong `FeatureFlags.java`.
3. **Cô lập nhánh & Kiểm thử tự động bắt buộc**:
   - Mọi tính năng mới phát triển trên nhánh `feature/<ten-tinh-nang>` tách từ `main`.
   - Trước khi gộp nhánh bắt buộc vượt qua `python scripts/build_client.py` (`-Xverify:all` trên toàn bộ `3,293` class) và `python scripts/verify_game.py` (`VERIFY_GAME_ALL_GREEN`).
4. **Nguồn tài nguyên duy nhất (`Assets_Game/`)**:
   - Toàn bộ hình ảnh, âm thanh, bản đồ quản lý tập trung tại `Assets_Game/` theo chuẩn mã `6` chữ số (`1CCCSS .. 7xxxxx`), đồng bộ qua `python scripts/sync_assets.py`.

---

## Chương 2. Thế Giới 71 Bản Đồ, Di Chuyển & Quy Hoạch NPC

### 2.1. Hệ thống 71 Bản đồ chuẩn (`#1 → #71`)
- Giữ nguyên vẹn **71 bản đồ gốc** chia theo các khu vực:
  - **Hành tinh Trái Đất**: Nhà Gohan (`#6`), Làng Aru (`#7`), Trạm tàu Trái Đất (`#8`), Đảo Kame (`#28`), Rừng Karin (`#19`), Tháp Karin (`#17`), Thần Điện (`#18`) và chuỗi rừng/thung lũng/thành phố.
  - **Hành tinh Namếc**: Nhà Moori (`#1`), Làng Moori (`#2`), Trạm tàu Namếc (`#3`), Đảo Guru (`#4`) và các vùng đầm lầy/thung lũng Namếc.
  - **Hành tinh Xayda**: Nhà Vegeta (`#11`), Làng Kakarot (`#12`), Trạm tàu Xayda (`#13`) và các vùng núi đá/hẻm vực Xayda.
  - **Các hành tinh viễn chinh cấp cao**:
    - **Hành tinh Kanassa (`#49 → #51`)**: Đi qua **Bardock (`#31`)** tại `#13 Trạm tàu Xayda`.
    - **Hành tinh Vampa (`#60 → #65`)**: Đi qua **Vua Vegeta (`#9`)** tại `#13 Trạm tàu Xayda`.
    - **Hành tinh Cold (`#54 → #59`)**: Đi qua `3` Trạm tàu vũ trụ khởi đầu (`#8, #3, #13`).
  - **Phó bản Doanh Trại Độc Nhãn (`7` phòng)**: Cổng vào qua **Lính canh tháp (`#35`)** tại `#19 Rừng Karin` *(mở trên nhánh `feature/doanh-trai`)*.

### 2.2. Di chuyển & Phương tiện
- **Waypoint biên bản đồ**: Chạm mép tự động chuyển map mượt không cần bấm phím.
- **Waypoint nội vùng** (Cửa nhà, Tháp Karin, Thần Điện...): Đứng trong vùng sáng và nhấn `Enter` / chạm cổng để vào.
- **Tàu vũ trụ & Capsule**:
  - `3` Trạm tàu (`#11 Dr. Brief`, `#12 Trưởng lão Neiru`, `#13 Ginger`): Di chuyển qua lại giữa `3` hành tinh khởi đầu và Hành tinh Cold (`#54`).
  - Vật phẩm hỗ trợ: Phi thuyền hành tinh (`#189, #190, #191`), Chiến thuyền Tenis (`#192`), Viên Capsule (`#224` — ghi nhớ bản đồ trước khi bay để quay lại nhanh).

### 2.3. Quy hoạch NPC chuẩn V2
- **Rương đồ (`#23`)**: Chỉ đặt duy nhất tại **3 Map Nhà** (`#6 Nhà Gohan`, `#1 Nhà Moori`, `#11 Nhà Vegeta`).
- **Cây Đậu thần (`#20, #21, #22`)**: Thu hoạch Đậu thần Senzu định kỳ tại sân nhà.
- **Đảo Kame (`#28`) — Trung tâm giao thương & rèn đúc Trái Đất**:
  - **Quy Lão Kame (`#17`)**: Hướng dẫn & hồi phục.
  - **Bà Hạt Mít (`#10`)**: Cường hóa trang bị (`+1 → +10`), Khảm/Tháo Đá Ngũ Sắc (`5` ô), Ghép Đá Ngũ Sắc (`2 đá 50%` / `3 đá 100%`), Ghép Đá Cực Quang (`10 → 1`) và Cửa hàng Bảo vệ & Gỡ đá (`#239, #448`).
  - **Mr. Satan (`#25`)**: Cửa hàng bán **3 cấp Giáp Luyện Tập (`#219, #221, #220`)**, trang bị theo hệ và vật phẩm hỗ trợ.
- **Đảo Guru (`#4`) — Thánh địa Namếc**:
  - **Quốc Vương Namek (`#8`)**: Khai phá giới hạn Level (`50 → 60 → 70 → 80 MAX`), **Linh Hồn Hóa (`1 → 5 sao`)** và **Ép 7 Linh Hồn Rồng (`#103..#109`)**. *(Không mở shop bán Linh Hồn — Linh Hồn chỉ rớt khi săn Boss).*
- **Tháp Karin (`#17`)**: **Thần Mèo Karin (`#16`)** hồi phục thể lực, **đã loại bỏ hoàn toàn cơ chế bán Bùa**.

---

## Chương 3. Nhân Vật, Hệ Thống 5 Chỉ Số & Mở Giới Hạn Level (`Max Lv.80`)

### 3.1. Năm Hệ Nhân vật (`3` Hành tinh)
| Class ID | Nhân vật | Hành tinh gốc | Bản đồ Nhà | Đặc trưng bộ kỹ năng |
| :---: | :--- | :--- | :--- | :--- |
| `1` | **Son Goku** | Xayda (`1`) | `#11` | Cận chiến bùng nổ, Biến Khỉ, Tự phát nổ, Khiên năng lượng |
| `2` | **Vegeta** | Xayda (`1`) | `#11` | Tốc độ & sát thương chí mạng, Huýt sáo, Trói, Biến Khỉ |
| `3` | **Piccolo** | Namếc (`3`) | `#1` | Trị thương, Makankosappo (Laze), Đẻ trứng MobMe, Sôcôla |
| `4` | **Son Gohan** | Trái Đất (`4`) | `#6` | Thái Dương Hạ San, Kaioken, Quả Cầu Kênh Khi, Thôi miên |
| `5` | **Trunks** | Trái Đất (`4`) | `#6` | Dịch Chuyển Tức Thời, Kiếm khí, Khống chế diện rộng |

### 3.2. Công thức 5 Chỉ Số gốc (`StatPointManager`)
- Nhân vật khởi đầu ở **`Lv.1`** với `1` điểm tự động ở mỗi chỉ số và **`10` điểm tiềm năng tự do**.
- Mỗi khi tăng **`+1 Level`**:
  1. Tự động cộng **`+1 điểm`** vào **tất cả 5 chỉ số gốc**.
  2. Nhận thêm **`+10 điểm tự do`** để người chơi tự phân bổ (Tổng cộng ở `Lv.80` có **`800` điểm tự do**).
- **Quy đổi mỗi `1` điểm chỉ số**:
  - **HP**: `+400 HP`
  - **KI**: `+400 KI`
  - **Sức đánh**: `+20 Sức đánh`
  - **Giáp**: `+2 Giáp` *(trừ thẳng sát thương vật lý/chưởng nhận vào)*
  - **Chí mạng**: `+0.1% Tỉ lệ chí mạng` *(Sát thương chí mạng cơ bản = `200%`, cộng thêm từ Đá Cam)*
- Hỗ trợ **Tẩy điểm tiềm năng** (`#235`) hoàn trả chính xác `100%` toàn bộ điểm tự do đã cộng ở cả `5` dòng.

### 3.3. Mở Giới Hạn Level (`50 → 60 → 70 → 80 MAX`)
Thực hiện tại **Quốc Vương Namek (`#8` — `#4 Đảo Guru`)** với `2` lựa chọn song song:

| Mốc khai phá | Mở thường (Miễn phí — đếm ngược khi Online, thoát game tạm dừng) | Mở nhanh (Hoàn tất tức thì) |
| :---: | :---: | :---: |
| **`Lv.50 → Lv.60`** | `5 giờ` online | `100 Ngọc` |
| **`Lv.60 → Lv.70`** | `6 giờ` online | `150 Ngọc` |
| **`Lv.70 → Lv.80 (MAX)`** | `7 giờ` online | `200 Ngọc` |

---

## Chương 4. Hệ Thống Kỹ Năng Nhân Vật Chuẩn NRO & Chiến Đấu

1. **Tách biệt tuyệt đối Kỹ năng (`8` chiêu chuẩn/hành tinh + Biến hình)**:
   - **27 Kỹ năng Nhân vật** (đã gỡ `#4 Thần lực` khỏi Xayda): Chia riêng cho Trái Đất (`EarthSkillExecutor`), Namếc (`NamekSkillExecutor`), Xayda & Chung (`XaydaSkillExecutor`), Đấm + 3 Chưởng V2 `#33, #34, #35` (`BasicAttackBeamSkills`) và hỗ trợ PvP dùng chung (`NroSkillPvpHelper`). Chuẩn hóa thông số & PvP theo NRO: `#16 Khiên` (`15..45s`, vỡ ở `> 1.0×` MaxHP nhưng đòn vỡ vẫn chỉ mất `1 HP`), `#41 DCTT` (`1100×650px`, `200%` + choáng `1..4s` + `100%` Crit đòn kế), `#42 Thôi miên` (`5..11s`, `0%` wake bonus), `#9 QCKK` (`450..750px`, `+10%` tổng HP quái & người chơi trong khu, nổ `380..560px`), `#18 Trị thương` (AoE `300..900px`, hồi sinh + tự hồi), `#22 Makankosappo` (`70..130%` KI hành trang, `950×550px`), `#43 Đẻ trứng` (`120..240s`, dame `30..90%`), `#45 Sôcôla` (`30s`, `+10..40%`), `#12 Bom` (`50%` HP hành trang / `HP Khỉ / 2.5`, `430..610px`), `#46 Huýt sáo` (`+40..100%` HP & giải Trói, không `+Crit`), `#47 Trói` (`5..35s` hỗ trợ PvP). Học/nâng cấp bằng `#207 Sách kỹ năng`.
   - **Biến hình (`#28..#32`, 6 bậc)**: Giới hạn tăng chỉ số gọn chống lạm phát từ **`+10% → +30%`** (`{10%, 14%, 18%, 22%, 26%, 30%}`) kèm tốc độ di chuyển và Né đòn (Saiyan) / Giáp (Piccolo).
   - **19 Kỹ năng độc quyền Boss**: Cô lập hoàn toàn trong cụm module `BossAiManager` (`BossRuntime`, `BossSkillExecutor`, `BossSkillEffectsHelper`), không bao giờ xuất hiện trong bảng kỹ năng người chơi.
2. **Luật Chênh lệch Cấp độ (`ΔLv ±5`) khi luyện quái**:
   - Đánh quái trong khoảng `|Lv_Người - Lv_Quái| <= 5` nhận `100%` EXP/Tiềm năng tối ưu; đánh quái quá thấp hoặc vượt quá xa cấp bị giảm hiệu suất nhằm định hướng người chơi di chuyển đúng bãi luyện theo cấp.
3. **Phân hạng Quái trên bản đồ**:
   - **Quái Thường** (`variantId = 0`) · **Quái Tinh Anh** (`variantId = 1`: máu/công cao hơn, `×3` Vàng, `×2` tỷ lệ rớt nguyên liệu) · **Quái Thủ Lĩnh** (`variantId = 2`: `×6` Vàng, `×3` tỷ lệ rớt nguyên liệu, cơ hội rớt Ngọc xanh `#174`).

---

## Chương 5. Hệ Thống Trang Bị 8 Ô, Tự Do Giao Dịch, Đập Đồ & Giáp Luyện Tập NRO

### 5.1. Tám Ô Trang Bị Nhân Vật (`4 × 2`) & Nguyên Tắc Không Khóa Đồ
1. **Bố cục `8` ô trang bị nhân vật (`0 → 7`)** xếp cân đối `4 hàng × 2 cột`:
   - **`#0 Áo`** (`type = 1`): `+HP`, `+Giáp`
   - **`#1 Quần`** (`type = 2`): `+HP`, `+Hồi phục`
   - **`#2 Găng`** (`type = 3`): `+Sức đánh`, `+% Chí mạng`
   - **`#3 Giày`** (`type = 4`): `+KI`, `+Né đòn`
   - **`#4 Cải trang`** (`type = 6`): `3` bậc (`+15% / +22% / +28–30% HP/KI/SĐ`, trần `+30%`); bậc `2/3` miễn nhiễm lạnh Hành tinh Cold (`#52..#56`)
   - **`#5 Phụ kiện`** (`type = 5`): `4` bậc tăng dần Sức đánh, `% Chí mạng`, Né tránh (`#248/#249/#274/#309`)
   - **`#6 Thú cưỡi`** (`type = 17`): Tăng tốc độ di chuyển/bay phân bậc **+ miễn tiêu hao KI khi bay**
   - **`#7 Giáp LT / Áo khoác mùa đông`** (`type = 27`): **Giáp Luyện Tập chuẩn NRO** (`#219..#221`: linh hồn hóa `1-5 sao` & Ép Linh Hồn Rồng) hoặc **Áo khoác mùa đông** (`#432..#436`, `500,000 Vàng` tại Suno `#36` ở `#54` để chống lạnh Hành tinh Cold; không áp dụng Đập đồ / Linh Hồn Hóa).
2. **Không có cơ chế Khóa đồ (`No Item Lock`) & Hộp thoại Xác nhận Đập đồ**:
   - Xóa bỏ hoàn toàn nút/trạng thái `Khóa đồ` trên toàn bộ vật phẩm. Mọi trang bị, đá khảm, nguyên liệu và vật phẩm nằm trong danh mục cho phép đều **tự do giao dịch** giữa người chơi.
   - Mọi thao tác Cường hóa, Linh Hồn Hóa, Ép Linh Hồn Rồng, Khảm/Tháo Đá và Ghép Đá đều bắt buộc bật **hộp thoại xác nhận** trước khi thực hiện.

---

### 5.2. Cường Hóa Trang Bị Lãi Kép `+10%` (`+1 → +10`, `cmd=46` — Bà Hạt Mít `#10`)
- **Phạm vi**: Chỉ áp dụng cho **4 món chiến đấu chính** (`Áo, Quần, Găng, Giày`).
- **Màu viền & Hào quang riêng biệt (Không vẽ số `+N` trên ô vật phẩm)**:
  - Ô vật phẩm không hiện chữ `+N` ở góc trên mà phân biệt trực tiếp qua **màu khung viền (cứ `2` cấp đổi `1` màu mới: `+1/+2` Vàng → `+3/+4` Xanh lá → `+5/+6` Xanh lam → `+7/+8` Đỏ/Hồng → `+9/+10` Tím)** cùng `10` bậc hào quang và thông tin popup khi bấm xem.
- **Công thức Lãi Kép `+10%` cấp trước & Làm tròn Half-Up (`>= 0.5` lên, `< 0.5` xuống)**:
  $$\text{Stat}_{k} = \left\lfloor \frac{\text{Stat}_{k-1} \times 11 + 5}{10} \right\rfloor$$
  - Ví dụ gốc `1,000`: `[+1] = 1,100` → `[+2] = 1,210` → `[+3] = 1,331` → `[+4] = 1,464` → `[+5] = 1,610` → `[+6] = 1,771` → `[+7] = 1,948` → `[+8] = 2,143` → `[+9] = 2,357` → `[+10] = 2,593`.
  - Ví dụ làm tròn số lẻ `1,005`: `1,005 × 1.1 = 1,105.5` → làm tròn lên **`1,106`**.
- **Bảng Chi Phí, Đá Cực Quang (`#102`), Tỷ Lệ Giảm Dần & Mốc Rớt `+4` / `+7`**:

| Cấp đập | Vàng yêu cầu | `#102 Đá cực quang xanh` | Tỷ lệ thành công | Khi thất bại (Xịt) |
| :---: | :---: | :---: | :---: | :--- |
| **`0 → +1`** | `100,000` | `1` viên | **`90%`** | Chỉ mất Vàng & Đá |
| **`+1 → +2`** | `250,000` | `2` viên | **`80%`** | Chỉ mất Vàng & Đá |
| **`+2 → +3`** | `500,000` | `3` viên | **`70%`** | Chỉ mất Vàng & Đá |
| **`+3 → +4`** | `1,000,000` | `5` viên | **`55%`** | Chỉ mất Vàng & Đá |
| **`+4 → +5`** | `2,500,000` | `7` viên | **`42%`** | Có `#239`: giữ nguyên · Không `#239`: **về `+4` & giảm `-10%` gốc** |
| **`+5 → +6`** | `5,000,000` | `10` viên | **`32%`** | Có `#239`: giữ nguyên · Không `#239`: **về `+4` & giảm `-10%` gốc** |
| **`+6 → +7`** | `10,000,000` | `14` viên | **`24%`** | Có `#239`: giữ nguyên · Không `#239`: **về `+4` & giảm `-10%` gốc** |
| **`+7 → +8`** | `20,000,000` | `18` viên | **`16%`** | Có `#239`: giữ nguyên · Không `#239`: **về `+7` & giảm `-10%` gốc** |
| **`+8 → +9`** | `35,000,000` | `24` viên | **`10%`** | Có `#239`: giữ nguyên · Không `#239`: **về `+7` & giảm `-10%` gốc** |
| **`+9 → +10`** | `60,000,000` | `30` viên | **`5%`** | Có `#239`: giữ nguyên · Không `#239`: **về `+7` & giảm `-10%` gốc** |

- **Quy tắc tính lại khi giảm `-10%` chỉ số gốc (`baseOpts`)**:
  $$\text{Base}_{\text{mới}} = \max\!\left(1,\; \left\lfloor \frac{\text{Base}_{\text{cũ}} \times 9 + 5}{10} \right\rfloor\right)$$
  Sau đó tính lại lãi kép `+10%` từ gốc mới lên mốc cấp trở về (`+4` hoặc `+7`). *(Ví dụ: gốc `1,000` ở `+6` đang là `1,771` → đập lên `+7` xịt không `#239` → trở về `+4`, gốc còn `900` → chỉ số tại `+4` còn **`1,318`**).*

---

### 5.3. Khảm & Ghép 5 Loại Đá Ngũ Sắc (`cmd=11, 43, 68` — Bà Hạt Mít `#10`)
1. **Khảm & Tháo Đá Ngũ Sắc (`cmd=11`)**:
   - Chỉ áp dụng cho **4 món chính** (`Áo, Quần, Găng, Giày`).
   - Toàn bộ **5 ô đá mở sẵn miễn phí** (không cần đục sao), tối đa **1 viên cho mỗi màu**:
     - **Đá Đỏ (`#145 → #151`)**: `+1,500 / 3,500 / 6,500 / 10,000 / 14,000 / 19,000 / 25,000 HP`
     - **Đá Xanh Dương (`#124 → #130`)**: `+1,500 / 3,500 / 6,500 / 10,000 / 14,000 / 19,000 / 25,000 KI`
     - **Đá Vàng (`#131 → #137`)**: `+100 / 250 / 450 / 700 / 950 / 1,200 / 1,500 Sức đánh`
     - **Đá Cam (`#138 → #144`)**: `+0.5% / 1.0% / 1.5% / 2.2% / 3.0% / 3.8% / 4.5% Sát thương chí mạng`
     - **Đá Xanh Lá (`#117 → #123`)**: `+0.2% / 0.4% / 0.7% / 1.0% / 1.3% / 1.6% / 2.0% Tỉ lệ chí mạng`
   - Bấm vào viên đá đã khảm để tháo nguyên vẹn về túi bằng `1 × #448 Bùa gỡ đá khảm`.
2. **Ghép Đá Ngũ Sắc (`cmd=43`) — Hai Chế Độ Cược & Chắc Chắn**:
   - **`Ghép 2 đá (50%)`**: Tiêu hao `2` viên cùng màu cùng cấp — tỷ lệ thành công **`50%`**, thất bại **mất cả `2` viên**.
   - **`Ghép 3 đá (100%)`**: Tiêu hao `3` viên cùng màu cùng cấp — tỷ lệ thành công **`100%`** chắc chắn lên cấp kế.
   - **Chi phí Vàng tăng dần theo cấp đá đầu vào**:
     - `Cấp 1 → 2`: **`100,000` Vàng**
     - `Cấp 2 → 3`: **`250,000` Vàng**
     - `Cấp 3 → 4`: **`500,000` Vàng**
     - `Cấp 4 → 5`: **`1,000,000` Vàng**
     - `Cấp 5 → 6`: **`2,500,000` Vàng**
     - `Cấp 6 → 7`: **`5,000,000` Vàng**
3. **Ghép Đá Cực Quang (`cmd=68`)**:
   - `10 × #101 Mảnh đá cực quang xanh + 200,000 Vàng` → `1 × #102 Đá cực quang xanh` (Tỷ lệ `100%`, có nút ghép nhanh toàn bộ).

---

### 5.4. Linh Hồn Hóa (`1 → 5 Sao`) & Ép 7 Linh Hồn Rồng (`cmd=103, 1` — Quốc Vương Namek `#8`)
- **Phạm vi**: Áp dụng cho cả **4 món chính (`Áo, Quần, Găng, Giày`) VÀ Giáp Luyện Tập (`#219, #221, #220`)**.
- **Tách biệt giao diện Sao Linh Hồn với Viền Cấp Đồ**:
  - Linh Hồn Hóa **không làm đổi màu khung viền ô trang bị** (màu khung viền chỉ dành riêng cho cấp Cường hóa `+1..+10`).
  - Trong popup thông tin trang bị, `1 → 5 sao` đổi màu icon sao tăng dần tương ứng với `5` bậc màu cấp đồ: **`1 sao` Vàng → `2 sao` Xanh lá → `3 sao` Xanh lam → `4 sao` Đỏ/Hồng → `5 sao` Tím**.
- **Linh Hồn Hóa (`1 → 5 sao`, `cmd=103`)**:
  - Dùng Vàng để mở từng sao (`1 sao = 1 lỗ Linh Hồn`, tối đa `5 sao`):
    - `1 sao`: `500,000` Vàng (`80%`) · `2 sao`: `1,500,000` Vàng (`50%`) · `3 sao`: `4,000,000` Vàng (`25%`) · `4 sao`: `10,000,000` Vàng (`10%`) · `5 sao`: `25,000,000` Vàng (`5%`).
  - Chỉ hiện gọn kết quả thành công / thất bại; **khi lên thành công `4 sao` hoặc `5 sao` sẽ phát thông báo kênh Thế giới**: `"[Nhân vật] đã linh hồn hóa thành công [Trang bị] lên 4(5) sao, mọi người đều ngưỡng mộ!"`.
- **Ép 7 Linh Hồn Rồng (`cmd=1`) & Hiển thị Popup gọn**:
  - Tỷ lệ **`100%`**, gắn cố định vĩnh viễn, **cho phép ép trùng nhiều viên cùng loại trên 1 trang bị**.
  - Trên popup trang bị không lặp tên từng viên Linh Hồn và không ghi dòng `Linh Hồn Hóa: 5/5 lỗ`, chỉ hiển thị gọn mục **`Linh hồn rồng đã ép:`** kèm tổng `%` chỉ số ngay bên dưới:
    - `#103`: `+5% Tiềm năng sức mạnh & Vàng rơi từ quái`
    - `#104`: `+5% HP tối đa`
    - `#105`: `+5% KI tối đa`
    - `#106`: `+5% Hút HP & KI khi gây sát thương`
    - `#107`: `+2% Né đòn`
    - `#108`: `+5% Phản sát thương`
    - `#109`: `+3% Sức đánh`

---

### 5.5. Giáp Luyện Tập Chuẩn NRO (`Tối Đa 1,000 Phút` — Mr. Satan `#25`)
1. **Ba Cấp Giáp Luyện Tập Cố Định `% Sức Đánh`**:

| Mã Item | Tên vật phẩm | Giá bán tại Mr. Satan (`#25`) | Hiệu ứng khi ĐANG MẶC (`bodyItems[7]`) | Hiệu ứng khi THÁO CẤT TÚI (`phút > 0`) |
| :---: | :--- | :---: | :---: | :---: |
| **`#219`** | **Tạ đeo tay** | `500,000` Vàng | Giảm `-10%` Sức đánh (`+1p` / phút online) | Tăng **`+10%`** Sức đánh (`-1p` / phút online) |
| **`#221`** | **Mai rùa** | `2,500,000` Vàng | Giảm `-20%` Sức đánh (`+1p` / phút online) | Tăng **`+20%`** Sức đánh (`-1p` / phút online) |
| **`#220`** | **Giáp luyện tập** | `10,000,000` Vàng | Giảm `-30%` Sức đánh (`+1p` / phút online) | Tăng **`+30%`** Sức đánh (`-1p` / phút online) |

2. **Quy tắc Tích & Xả Thời Gian (`0 → 1,000 Phút`)**:
   - Hiển thị trực tiếp trên dòng thông tin vật phẩm trong Hành trang: `Thời gian hiệu lực: # phút` (`opt 38`). **Không hiển thị icon dưới thanh HUD**; thoát game tự động đóng băng thời gian.
   - **Khi ĐANG MẶC trên người (`bodyItems[7]`)**:
     - Chịu phạt `-10% / -20% / -30%` Sức đánh, cứ mỗi `1 phút` online cộng `+1 phút` tích lũy (trần tối đa **`1,000 phút`**).
     - **Kích hoạt đầy đủ các dòng Linh Hồn Rồng đã ép trên Giáp luyện tập** (ví dụ: mặc Giáp `#220` `-30% SĐ` có ép `5` viên `#109` `+3% SĐ` = `+15% SĐ` → thực tế chỉ bị giảm `-15% SĐ`; hoặc ép `5` viên `#103` để nhận `+25% TNSM/Vàng` khi treo máy tích phút).
   - **Khi THÁO RA CẤT TRONG HÀNH TRANG (`bodyItems[7] == null`)**:
     - Hệ thống **chỉ tính duy nhất chiếc Giáp luyện tập cuối cùng vừa được cởi ra** (nếu còn `phút > 0`) để cộng **`+10% / +20% / +30%` Sức đánh**, cứ mỗi `1 phút` online trừ `-1 phút`; khi về `0 phút` tự ngắt cộng `% Sức đánh`. Nếu đem bán chiếc giáp đang kích hoạt vào Shop NPC, hệ thống lập tức hủy trạng thái active và cập nhật lại Sức đánh thực cho nhân vật.
     - Các chiếc Giáp luyện tập khác đang nằm sẵn trong Hành trang dù còn hiệu lực cũng sẽ **không được tính và không bị trừ phút** cho tới khi được người chơi mặc vào rồi cởi ra lại.
     - **Tuyệt đối KHÔNG kích hoạt dòng Linh Hồn Rồng ép trên Giáp luyện tập khi đang để trong túi** (ví dụ tháo Giáp `30%` có ép `+15% SĐ` Linh Hồn cất túi thì chỉ nhận đúng `+30% SĐ` gốc của giáp).

---

### 5.6. Bảng Tỷ Lệ Rơi Nguyên Liệu & Quy Hoạch Cửa Hàng

| Nguồn rơi | `#101 Mảnh đá cực quang` | `#102 Đá cực quang xanh` | `Đá Ngũ Sắc` (`5` màu) | `7 Linh Hồn Rồng` (`#103..#109`) |
| :--- | :---: | :---: | :---: | :---: |
| **Quái Thường** (`×1`) | **`30%`** | **`15%`** | **`10%`** | `0%` |
| **Quái Tinh Anh** (`×2`) | **`60%`** | **`30%`** | **`20%`** | `0%` |
| **Quái Thủ Lĩnh** (`×3`) | **`90%`** | **`45%`** | **`30%`** | `0%` |
| **Boss Thế Giới** | — | **`100%`** (`2` viên) | — | **`25%`** (`1` viên ngẫu nhiên) |

- **Phân phối cấp độ viên Đá Ngũ Sắc khi rớt từ quái**:
  - **Cấp 1**: **`70%`** · **Cấp 2**: **`17%`** · **Cấp 3**: **`10%`** · **Cấp 4**: **`3%`** *(từ Cấp 5 → Cấp 7 bắt buộc người chơi ghép lên tại Bà Hạt Mít)*.
- **Nguyên tắc chống lạm phát Cửa hàng**:
  - Cửa hàng **Bà Hạt Mít (`#10`)**: Chỉ bán `#448 Bùa gỡ đá khảm` (`500,000` Vàng) và `#239 Đá bảo vệ` (`3,000,000` Vàng). Không bán bất kỳ loại đá nguyên liệu hay đá khảm nào.
  - **Quốc Vương Namek (`#8`)**: Không bán Linh Hồn Rồng bằng Ngọc/Vàng.

---

## Chương 6. Lộ Trình Các Nhánh Tính Năng Mở Tiếp Theo

Toàn bộ các hệ thống nâng cao dưới đây được mở tuần tự từng nhánh độc lập (`feature/*`) sau khi nhánh trước đã khóa chuẩn vào `main`:

1. **`feature/forge-system`** *(Đã hoàn thiện & gộp vào main)*: Hệ thống Đập đồ Lãi kép `+10%`, Đá Ngũ Sắc `2/3` viên, Linh Hồn Rồng & Giáp Luyện Tập NRO `1,000` phút (`ENABLE_FORGE = true`).
2. **UI Tinh Linh Gốc 60 FPS, Đăng nhập NRO, Chân dung NPC & Bảng Xếp Hạng Sức Mạnh Website** *(Đã hoàn thiện & gộp vào main)*: Giao diện `60 FPS`, màn Đăng nhập Logo `750042` + 4 nút cam trên nền `mainimg/113`, `35` chân dung ô thoại NPC, HUD/font/tương tác click `tlr103` gốc (`ans`/`abd`/`abn`/`ant`/`anr`) và Bảng Xếp Hạng Sức Mạnh trên Website (`ENABLE_PLAYER_POWER_RANKING = true`).
3. **`feature/hud-worldchat-functions`** *(Đã hoàn thiện & gộp vào main)*: Góc phải trên thay bằng **Thẻ Trắng Chat Thế Giới 15s** (wall-clock luôn chạy khi mở tab khác, `ENABLE_WORLD_CHAT_CARD = true`, thu `5 Ngọc`/lần) + **Nút tròn cam Chat** (phím `R` bật khung Chat cam NRO `anq`); Cửa sổ Tin nhắn `3` kênh (`Thế giới`, `Chat riêng`, `Hệ thống`); Tab `Chức năng` gồm `7` thẻ NinePatch HD (`Thông báo, Bạn bè, Nhiệm vụ, BXH, Hòm thư, Phúc lợi, Cài đặt`) + `[Đổi tài khoản]`; hoàn chỉnh **Bạn bè (`cmd=67`), Chat riêng (`sub=1/9`), Kết bạn & Xem thông tin liên khu (`cmd=53`)** ở Chat & HUD (`ant`), chuẩn hóa toàn bộ font UI mới `>= 24pt` + viền bo góc NinePatch HD / SDF anti-aliased & căn pixel vật lý sắc nét ở `1280x720` và `1920x1080`.
4. **`feature/world-bosses`** *(Đã hoàn thiện trên nhánh tính năng)*: Bật `ENABLE_WORLD_BOSSES = true` với **27/36 Boss** (Early/Mid, Chiến trường Fide, Tiểu đội Ginyu/APK/Pic-Poc-KK/Bardock, Fide 3 Phase, Xên 3 Phase, Xên Hoàn Thiện + 7 Xên Con, Cooler 2 Phase, Android 21), tạm khóa 7 Boss Ngọc Rồng Sao Đen (`ENABLE_BLACK_STAR_BOSSES = false`) & 2 Broly (`ENABLE_BROLY_BOSSES = false`), luật **1A** Last Hit độc quyền nhặt đồ `30s` đầu + chống nhảy cóc Quest N-Phase, tách lõi 10 module Server `<= 400` dòng đồng bộ `BOSS_LOCK`, và nâng cấp thanh ngang **`[BOSS]` `760×96px`** căn giữa đỉnh màn hình tầng `Z12` (`anr.java` chuẩn nét `>= 24pt`, SDF `UiCrispUtil`, Zero-GC 60 FPS).
5. **`feature/doanh-trai`**: Phó bản Doanh Trại Độc Nhãn `7` phòng liên hoàn giới hạn `30` phút (`ENABLE_DOANH_TRAI`).
6. **`feature/pet-fusion`**: Hệ thống Đệ tử chiến đấu (`Thường` / `Ưu Tú`), tự động cộng `5` chỉ số & Hợp thể Lưỡng Long Nhất Thể / Bông tai Potara (`ENABLE_PETS`).
7. **`feature/extended-equips`** *(Đã hoàn thiện trên nhánh tính năng)*: Mở `STRICT_4_EQUIP_SLOTS = false` (`8` ô `4×2`), Shop NPC `4` tab phân tầng giá Ngọc (ẩn `#374` & Broly theo cờ), Shop Suno `#36` (`#54`) bán Áo khoác mùa đông `#432..#436` bằng `500,000 Vàng`, Cải trang `3` bậc (`+15/+22/+28..30%`, bậc `2/3` chống lạnh Cold `-50%`), Phụ kiện `4` bậc, Thú cưỡi/Ván bay phân bậc tốc chạy/bay + miễn KI khi bay, kèm cảnh báo HUD `Lạnh -50%` & tooltip trang bị *(Danh hiệu/Pet bay tách sang nhánh sau)*.
8. **`feature/story-quests` & `feature/quest-items-ram-hardening`** *(Đã hoàn thiện)*: Bật `ENABLE_STORY_QUESTS = true`, tách chuẩn file đơn nhiệm `<= 400` dòng (`QuestManager`, `StoryQuestDefinitions`, `StoryQuestProgressHandler`, `DailyQuestManager`), chuỗi `36` Nhiệm vụ chính tuyến `3` hành tinh với đường cong quái NRO gốc (`5–25` → `80–200` → `300–600` → `1,000–1,500` tại Cold), thích ứng thưởng theo cờ (`NV 12/14 → #204`, `NV 22 → #275`, `NV 35 → #205 ×3`), chống mất thưởng khi đầy túi (chặn trả NV chính & chuyển thưởng NV ngày vào `boxItems`), mở sử dụng `#162 Hỗ trợ nhiệm vụ` & `#275 Vé chiến trường` (bay tới `#49 Kanassa`), khóa kiểm thử RAM `QuestItemsRamSmokeTest` và UI `arr`/`ars`/`aoa`/`amc`.
9. **`feature/shenron` & `feature/clan`**: Triệu hồi Rồng Thần ước Ngọc Rồng `1–7` sao, Giao dịch người chơi & Bang hội.
