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

## Chương 2. Thế Giới 88 Bản Đồ, Hệ Thống 13 Map Hub & Quy Hoạch NPC

### 2.1. Hệ thống 88 Bản đồ (`#1 → #88`) & 13 Map Hub An Toàn (`0` quái)
- Gồm **71 bản đồ gốc** (`#34` đổi tên thành **Võ đài Xên Bọ Hung**), **4 bản đồ Vùng Ma Giới (`#72 → #75`)** mở `24/7`, và **13 Map Hub An Toàn (`#76 → #88`, `0` quái tấn công, 13 bộ ảnh 3 lớp riêng biệt)**:
  - **3 Trạm Tàu Vũ Trụ riêng bản sắc (`#76 Trạm tàu Trái Đất`, `#77 Trạm tàu Namếc`, `#78 Trạm tàu Xayda`)**: Vào từ đầu `3` Làng (`#8, #3, #13`), mỗi hành tinh có bộ ảnh kiến trúc riêng (`076`, `077`, `078`), đặt Kỹ sư hành tinh (`#11 Brief`, `#12 Neiru`, `#13 Ginger`) + **Omega Shenron (`#32`)** sự kiện Sao Đen 20h, mở tuyến bay liên hành tinh, Hành tinh Cold và **Siêu Thị (`#79`)**.
  - **Siêu Thị (`#79`, `3000×1520`, `0` quái)**: Trung tâm mua bán, giao dịch & giải trí toàn server — đặt Kỹ sư bay về `3` Trạm Tàu, Shop `3` hành tinh (`Bulma, Dende, Appule`), **`Bà Hạt Mít (#10)`** (Đập đồ & Shop Bùa), `Mr. Satan (#25)`, **`Uron (#37)`** (Sách Kỹ Năng & Hỗ trợ), **`Ký Gửi (#38)`** (Chợ Vàng `cmd=33` & Cải trang Ngọc `cmd=111`), **`Vòng Quay (#28)`** (`cmd=19`) và **`Quản Lý Bang (#29)`** (có nút về `#88 Doanh Trại Bang Hội`).
  - **Căn Cứ Tương Lai (`#80`, `0` quái, nối trước `#20 TP Phía Tây`)**: Điểm đáp an toàn qua `Trunks Tương Lai (#41)`, đặt `Trunks`, `Launch (#19)` và `2` Máy đo lực đấm (`#95`).
  - **Doanh Trại Ma Giới (`#81`, `0` quái, nối trước `#72 Cửa Tàu Babidi`)**: Điểm đáp an toàn qua `Thần Vũ Trụ Shin (#42)` từ `#18 Thần Điện` hoặc Capsule sau Chương 5.
  - **Trạm Đáp Hành Tinh Cold (`#82`, `0` quái, ấm áp không bị lạnh `-50%`, nối phải ↔ `#54 Làng Jingle`)**: Điểm hạ cánh tàu vũ trụ (`#13`) và nhà gỗ của `Suno (#36)` (bán Áo khoác mùa đông & nhận trả NV `33..36`); bước ra `#54..#56` mới áp debuff lạnh `-50%`.
  - **Trạm Đáp Hành Tinh Vampa (`#83`, `0` quái, nối phải ↔ `#60 Đồi hoang`)**: Hang tàu `Cheelai (#34)` (có lối tắt sang `#63 Núi Vampa`) & `Lemo (#33)` (hồi phục/shop), thuộc cụm mở rộng Endgame.
  - **Hang Trú Ẩn Namek (`#84`, `0` quái, nối `#2 Thị trấn Neiru ↔ #84 ↔ #23 Cao nguyên Nazin`)**: Hang giấu tàu Capsule của `Bulma (#4)` & `Dende (#5)` (hồi phục `100%` HP/KI/Thể lực miễn phí + hỗ trợ Capsule sau Q12) làm điểm tập kết trước Chiến trường Fide.
  - **Tiền Đồn Kanassa (`#85`, `0` quái, nối phải ↔ `#49 Thung lũng Kanassa`)**: Trạm đáp an toàn của `Cheelai (#34)` & `Bardock (#31)`, thuộc cụm mở rộng Endgame.
  - **Phòng Tập Thời Gian (`#86`, `0` quái)**: Vào qua `Mr. Popo (#17)` tại `#18 Thần Điện` (và có cổng trái đi bộ về `#18`), trang bị `3` Máy đo lực đấm (`#95`) và hồi phục tại chỗ.
  - **Hành Tinh Thần Hủy Diệt (`#87`, `0` quái)**: Vào qua `Thiên Sứ Whis (#43)` tại `#18 Thần Điện`, cảnh giới tu luyện của Ngài Beerus kèm `2` Máy đo lực đấm (`#95`) và hồi phục thần lực.
  - **Doanh Trại Bang Hội (`#88`, `0` quái — Phòng riêng 24/7 theo Bang, không có Khu)**: Vào qua `#29 Quản Lý Bang` tại `#79 Siêu Thị` (yêu cầu đã có Bang, cổng trái đi bộ về `#79`), mỗi Bang có 1 phòng riêng biệt hoàn toàn không đụng Bang khác, ẩn hoàn toàn nút Khu trên HUD, có `3` Máy đo lực đấm (`#95`), hồi phục & đầy đủ tiện ích Bang Hội (rời/bị đuổi/giải tán Bang tự đưa về `#79`).
  - **Đảo Kame (`#28`, `0` quái)**: Hub Biển An Toàn (`Quy Lão Kame #7`, `Rùa Biển #30`, `Bà Hạt Mít #10`, `Mr. Satan #25`; `Ốc mượn hồn #91` & bước NV 8 `15 Vỏ ốc anh vũ` chuyển sang bờ Đông `#10 Sông Naoki`).
  - **Quy chuẩn Safe Zone `>= 500px`**: Toàn bộ map còn lại vừa có NPC vừa có quái (`#8, #3, #13, #4, #16, #19, #38, #70`) khóa cứng không spawn quái trong bán kính `< 500px` quanh mọi NPC.
  - **Vùng mở rộng dự trữ (`ENABLE_ENDGAME_EXPANSION_REGIONS = false`)**: Kanassa (`#85, #49..#51`), Kugan (`#57..#59`), Vampa (`#83, #60..#65`) tạm phong ấn chờ bản mở rộng `Lv.80 → Lv.150`.
  - **Phó bản Doanh Trại Độc Nhãn (`7` phòng — Không có Khu, mỗi Bang mở 1 phó bản riêng)**: Cổng vào qua **Lính canh tháp (`#35`)** tại đầu `#19 Rừng Karin` *(đã mở `ENABLE_DOANH_TRAI = true`, không giới hạn 5 phòng, ẩn nút Khu, 1 lượt/Bang & nhân vật/ngày)*.

### 2.2. Di chuyển & Phương tiện
- **Waypoint biên bản đồ**: Chạm mép tự động chuyển map mượt không cần bấm phím.
- **Waypoint nội vùng** (Cửa nhà, Tháp Karin, Thần Điện...): Đứng trong vùng sáng và nhấn `Enter` / chạm cổng để vào.
- **Tàu vũ trụ & Capsule**:
  - `3` Trạm tàu (`#11 Dr. Brief`, `#12 Trưởng lão Neiru`, `#13 Ginger`): Di chuyển qua lại giữa `3` hành tinh khởi đầu và Hành tinh Cold (`#54`).
  - Vật phẩm hỗ trợ: Phi thuyền hành tinh (`#189, #190, #191`), Chiến thuyền Tenis (`#192`), Viên Capsule (`#224` — ghi nhớ bản đồ trước khi bay để quay lại nhanh).

### 2.3. Quy hoạch NPC chuẩn V2
- **Rương đồ (`#23`)**: Chỉ đặt duy nhất tại **3 Map Nhà** (`#6 Nhà Gohan`, `#1 Nhà Moori`, `#11 Nhà Vegeta`).
- **Cây Đậu thần (`#20, #21, #22`)**: `8` cấp (`Lv.1 → 8`, `5 → 12` hạt, `60s → 420s`/hạt), thu hoạch Đậu thần `#193..#200` (`version_item v175`, hồi `200 → 150.000` HP/KI + `20% → 100%` Thể lực cho Chủ & Đệ tử, CD `5s` dùng chung tay & Auto) đổ tối đa `20` viên Túi (**`99` viên** khi kích hoạt **`#244 Túi đậu thần`** `100N`) rồi tràn sang `20` viên Rương; nâng cấp Vàng + thời gian / `Nâng nhanh` Ngọc / `Hủy` hoàn 50% Vàng; Cho Đậu Bang rút từ Rương nhà; **Hành trang & Rương (`BagExpansionManager`)** hỗ trợ mở rộng `40 → 80` ô (`4` bậc `10/20/35/50 Ngọc` hoặc `#243`, Rương `5M/10M/20M/35M Vàng`) tại Mr. Satan `#25`.
- **Đảo Kame (`#28`) — Trung tâm giao thương & rèn đúc Trái Đất**:
  - **Quy Lão Kame (`#7`)**: Hướng dẫn & hồi phục.
  - **Bà Hạt Mít (`#10` — đặt tại `#28 Đảo Kame`, `#79 Siêu Thị` và 3 Làng `#8 Làng Aru`, `#3 Làng Neiru`, `#13 Làng Kakarot`)**: Cường hóa trang bị (`+1 → +10`), Khảm/Tháo Đá Ngũ Sắc (`5` ô), Ghép Đá Ngũ Sắc (`2 đá 50%` / `3 đá 100%`), Ghép Đá Cực Quang (`10 → 1`), Cửa hàng Bảo vệ & Gỡ đá (`#239, #448`), **Cửa hàng Bùa chuẩn NRO (`#506..#515`)** và **Thưởng Bùa 1h miễn phí hằng ngày**.
  - **Mr. Satan (`#25`)**: Cửa hàng bán **Cải trang**, **Phụ kiện / Ván bay** bằng Ngọc (`#174`) & **3 cấp Giáp Luyện Tập (`#219, #221, #220`)** bằng Vàng (`#170`).
- **Đảo Guru (`#4`) — Thánh địa Namếc**:
  - **Quốc Vương Namek (`#8`)**: Khai phá giới hạn Level (`50 → 60 → 70 → 80 MAX`), **Linh Hồn Hóa (`1 → 5 sao`)**, **Ép `7` Ngọc Rồng (`#182..#188`) & `7` Linh Hồn Rồng (`#103..#109`)**, và **Nâng bậc trang bị Đệ tử (`Bậc 0 → 5`: `Lv.1 → 50` bằng 5 Đá Đệ tử `#365/#366/#368/#370/#371`)**. *(Không mở shop bán Linh Hồn hay Đá Đệ tử).*
- **Tháp Karin (`#17`)**: **Thần Mèo Karin (`#16`)** hồi phục thể lực *(Shop Bùa chuẩn NRO đặt tại Bà Hạt Mít `#10` ở 5 map `#8/#3/#13/#28/#79`)*.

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

### 3.4. Công thức tính Chỉ số chuẩn (`Gộp 1 Ngoặc % Duy Nhất`)
- **Bước 1 — Cộng toàn bộ chỉ số gốc & cộng thẳng (`Base + Flat`)**:
  - **`Base_HP`** = `HP gốc Tiềm năng (400 × [Lv + allocHp])` + `Quần (+HP, lãi kép +10%/cấp đập)` + `Đá Đỏ (4 món)` + `Áo khoác mùa đông (+HP)`
  - **`Base_KI`** = `KI gốc Tiềm năng (400 × [Lv + allocKi])` + `Giày (+KI, lãi kép +10%/cấp đập)` + `Đá Xanh dương (4 món)`
  - **`Base_SĐ`** = `SĐ gốc Tiềm năng (20 × [Lv + allocSd])` + `Găng (+SĐ, lãi kép +10%/cấp đập)` + `Đá Vàng (4 món)`
  - **`Base_Giáp`** = `Giáp gốc Tiềm năng (2 × [Lv + allocDef])` + `Áo (+Giáp, lãi kép +10%/cấp đập)` + `Áo khoác mùa đông (+Giáp)` + `Biến hình Piccolo (+Giáp phẳng)`
- **Bước 2 — Cộng dồn TẤT CẢ `%` vào 1 ngoặc duy nhất rồi mới nhân**:
  $$\text{MaxHP} = \text{Base\_HP} \times \left(1 + \frac{\%_{\text{Cải trang}} + \%_{\text{Phụ kiện}} + \%_{\text{NR 7 sao}} + \%_{\text{Biến hình}} + \%_{\text{Khỉ}} + \%_{\text{Huýt sáo}} + \%_{\text{Thuốc Buff HP}}}{100}\right)$$
  $$\text{MaxKI} = \text{Base\_KI} \times \left(1 + \frac{\%_{\text{Cải trang}} + \%_{\text{Phụ kiện}} + \%_{\text{NR 6 sao}} + \%_{\text{Biến hình}} + \%_{\text{Thuốc Buff KI}}}{100}\right)$$
  $$\text{Sức Đánh} = \text{Base\_SĐ} \times \left(1 + \frac{\%_{\text{Cải trang}} + \%_{\text{Phụ kiện}} + \%_{\text{NR 3 sao}} + \%_{\text{Giáp LT}} + \%_{\text{Biến hình}} + \%_{\text{Kaioken}} + \%_{\text{Thuốc Buff SĐ}}}{100}\right)$$
  $$\text{Giáp} = \text{Base\_Giáp} \times \left(1 + \frac{\%_{\text{NR 2 sao}} + \%_{\text{Biến hình}}}{100}\right)$$
- **Ngoại lệ & Chỉ số thứ cấp**: Hành tinh Cold (`#52..#56`) không có đồ chống lạnh → `MaxHP / 2` và `Sức Đánh / 2` sau bước nhân `%`. Hợp thể Đệ tử (`1.0×` Thường / `1.2×` Ưu Tú — Potara `#374` **không** cộng thêm thưởng) tính riêng chỉ số Sư phụ & Đệ tử rồi mới cộng gộp (không nhân chéo `%` Sư phụ lên Đệ tử). Trần đa dạng (`ItemOptionDiversityHelper`): Chí mạng `95%` (`Khỉ 100%`), Né đòn `60%`, Hút HP/KI `50%`, Phản ST `60%`, Xuyên giáp cận chiến/chưởng `60%`, Xuyên giáp phẳng `1,500`, SĐ Quái `60%`, Giảm hồi chiêu `25%`, Tốc chạy thêm `30%`, Giảm STCM nhận `35%`, Giảm Mù/Sôcôla `60%`, Hấp thụ ST→KI `6%`, TNSM Đệ `50%`.

---

## Chương 4. Hệ Thống Kỹ Năng Nhân Vật Chuẩn NRO & Chiến Đấu

1. **Tách biệt tuyệt đối Kỹ năng (`8` chiêu chuẩn/hành tinh + Biến hình)**:
   - **27 Kỹ năng Nhân vật** (đã gỡ `#4 Thần lực` khỏi Xayda): Chia riêng cho Trái Đất (`EarthSkillExecutor`), Namếc (`NamekSkillExecutor`), Xayda & Chung (`XaydaSkillExecutor`), Đấm + 3 Chưởng V2 `#33, #34, #35` (`BasicAttackBeamSkills`) và hỗ trợ PvP dùng chung (`NroSkillPvpHelper`). Chuẩn hóa thông số & PvP theo NRO: `#16 Khiên` (`15..45s`, vỡ ở `> 1.0×` MaxHP nhưng đòn vỡ vẫn chỉ mất `1 HP`), `#41 DCTT` (`1100×650px`, `200%` + choáng `1..4s` + `100%` Crit đòn kế), `#42 Thôi miên` (`5..11s`, `0%` wake bonus), `#9 QCKK` (tụ `4s`, `450..750px`, `+10%` tổng HP quái & người chơi trong khu, nổ `380..560px`), `#18 Trị thương` (AoE `300..900px`, hồi sinh + tự hồi), `#22 Makankosappo` (tụ `3s`, `70..130%` KI hành trang, `950×550px`), `#43 Đẻ trứng` (`120..240s`, dame `30..90%`), `#45 Sôcôla` (`30s`, `+10..40%`), `#12 Bom` (tụ `2s`, `50%` HP hành trang / `HP Khỉ / 2.5`, `430..610px`) — miễn `#47 Trói` & `#3 TDHS` khi đang tụ `#9/#22/#12`, `#46 Huýt sáo` (`+40..100%` HP & giải Trói cho mọi người, không `+Crit`, cấm nạn nhân đang CC/Trói tự bấm), `#47 Trói` (`5..35s` hỗ trợ PvP, đứt dây ngay khi caster di chuyển hoặc bấm bất kỳ chiêu nào), cùng khóa di chuyển + Auto Server–Client & cấm ăn Đậu thần khi bị CC (`Choáng`/`Thôi miên`/`Bị Trói`) hoặc kiệt sức (`hp<=0`). Học & nâng cấp bằng **Điểm Kỹ Năng** (`+1 điểm/Level`, `Lv.1..80`, tốn `1 điểm/cấp` trừ chiêu đấm cơ bản `Lv.1` miễn phí, yêu cầu Level tăng dần nghiêm ngặt `version_skill v195`, bảo toàn qua `#235 Vé tẩy điểm`).
   - **Biến hình (`#28..#32`, 6 bậc)**: Giới hạn tăng chỉ số gọn chống lạm phát từ **`+10% → +30%`** (`{10%, 14%, 18%, 22%, 26%, 30%}`) kèm Né đòn (Saiyan) / Giáp (Piccolo) *(tốc độ cơ bản chuẩn `55/55`; Biến hình và Biến Khỉ `#7` không cộng tốc độ)*.
   - **19 Kỹ năng độc quyền Boss**: Cô lập hoàn toàn trong cụm module `BossAiManager` (`BossRuntime`, `BossSkillExecutor`, `BossSkillEffectsHelper`), không bao giờ xuất hiện trong bảng kỹ năng người chơi.
2. **Luật Chênh lệch Cấp độ (`ΔLv ±5`) khi luyện quái**:
   - Đánh quái trong khoảng `|Lv_Người - Lv_Quái| <= 5` nhận `100%` EXP/Tiềm năng tối ưu; đánh quái quá thấp hoặc vượt quá xa cấp bị giảm hiệu suất nhằm định hướng người chơi di chuyển đúng bãi luyện theo cấp.
3. **Phân hạng & AI Quái chuẩn NRO (`MobAiNroService`, `aay.java`, `aaw.java`)**:
   - **Quái Thường** (`variantId = 0`) · **Quái Tinh Anh** (`variantId = 1`, tỉ lệ `1.5%`: `×4` Vàng, rớt đá/đồ cao) · **Quái Thủ Lĩnh** (`variantId = 2`, tỉ lệ `0.4%`: `×8` Vàng, cơ hội rớt Ngọc `#174`). Trần tối đa **`2` Tinh Anh / Thủ Lĩnh** mỗi khu (cấm tại **Doanh Trại** & **Sao Đen**).
   - **Tuần tra, Stand-and-Fight, Safe Zone & Vị trí Quái (`MobSpawnLayoutHelper`)**: Tốc độ gốc `100 px/s`, tuần tra nhẹ `200px` (`version_map v136`), animation `"run"` `8 FPS` (`aaw.java`, Boss giữ `15 FPS`), đánh tại bãi spawn (**stand-and-fight**, không chạy rượt đuổi/teleport), **`0` hồi HP ngoài giao tranh** và khóa **Safe Zone NPC `>= 500px`**. Chỉ chủ động tấn công ở `4` vùng nguy hiểm (**Tương Lai, Cold, Ma Giới, Doanh Trại**); các map khác `100%` thụ động tới khi bị đánh. Đứng im `0 px/s` khi dính CC (`TDHS, Stun, Trói, Mafuba #15, Thôi miên, Sôcôla`), kẹp rơi đồ trên bục + nhặt tay `120×120px` (`MoveThenPickItem`). Toàn bộ `79` bản đồ áp chuẩn mật độ thoáng (`4/6/8/10` quái đất theo độ rộng, giãn cách `>= 360px` cùng tầng / `>= 300px` 2D, xử lý sạch `appendExtraGroundMobs` giữ đủ loài NV) và quái bay (`2/3/4` con, giãn `>= 480px`) bay cao `+400px` đồng đều 1 tầng trời (`>= 320px` ngoài trời, `>= 240px` dưới gác mái trong nhà `#67/#68/#73`).

---

## Chương 5. Hệ Thống Trang Bị 8 Ô, Phẩm Chất, Khóa Giao Dịch, Đập Đồ & Kinh Tế Chuẩn NRO

### 5.1. Tám Ô Trang Bị Nhân Vật (`4 × 2`), Phẩm Chất (`Trắng · Vàng · Đỏ`) & Khóa Giao Dịch (`11561`)
1. **Bốn Món Trang Bị Chính (`Ô 0..3`, `🔓 Giao dịch tự do`, `Sạch — KHÔNG random option phụ`)**:
   - **Shop NPC**: luôn ra bản chuẩn **`100%` (Trắng)**.
   - **Rớt từ Quái / Tinh Anh / Thủ Lĩnh / Boss**: **Trắng** (`-5% → +5%`, tên `#FFFFFF`) · **Vàng** (`+6% → +15%`, tên `#FFE040`) · **Đỏ** (`+16% → +30%`, tên `#FF5555`). Nhận diện **chỉ bằng màu tên trong Popup (`atq`)** kèm đánh dấu ẩn `opt 124 (__TLR_Q__#)`.

   | Bậc (`Lv`) | Giá Shop Vàng | `Ô 0` Áo *(Thuần Giáp)* `+0` → `+10` | `Ô 1` Quần *(HP + Hồi HP/5s)* `+0` → `+10` | `Ô 2` Găng *(Thuần SĐ)* `+0` → `+10` | `Ô 3` Giày *(KI + Hồi KI/5s)* `+0` → `+10` |
   | :---: | :---: | :--- | :--- | :--- | :--- |
   | **Bậc 1 (`Lv.0`)** | `3,000` | `30` → **`78` Giáp** | `1,000 HP`, `100/5s` → **`2,594 HP`, `259/5s`** | `45` → **`117` SĐ** | `800 KI`, `100/5s` → **`2,075 KI`, `259/5s`** |
   | **Bậc 2 (`Lv.10`)** | `20,000` | `90` → **`233` Giáp** | `4,000 HP`, `300/5s` → **`10,375 HP`, `778/5s`** | `160` → **`415` SĐ** | `3,200 KI`, `300/5s` → **`8,300 KI`, `778/5s`** |
   | **Bậc 3 (`Lv.20`)** | `80,000` | `200` → **`519` Giáp** | `10,000 HP`, `700/5s` → **`25,937 HP`, `1,816/5s`** | `420` → **`1,089` SĐ** | `8,000 KI`, `700/5s` → **`20,750 KI`, `1,816/5s`** |
   | **Bậc 4 (`Lv.30`)** | `250,000` | `380` → **`986` Giáp** | `20,000 HP`, `1,400/5s` → **`51,874 HP`, `3,631/5s`** | `900` → **`2,334` SĐ** | `16,000 KI`, `1,400/5s` → **`41,500 KI`, `3,631/5s`** |
   | **Bậc 5 (`Lv.50`)** | `1,000,000` | `650` → **`1,686` Giáp** *(Đỏ `+30%`: `2,192`)* | `35,000 HP`, `2,500/5s` → **`90,781 HP`, `6,484/5s`** *(Đỏ: `118,015 HP`)* | `1,700` → **`4,409` SĐ** *(Đỏ: `5,732`)* | `28,000 KI`, `2,500/5s` → **`72,625 KI`, `6,484/5s`** *(Đỏ: `94,412 KI`)* |

2. **Bốn Ô Mở Rộng (`Ô 4..7`, `🔒 KHÓA GIAO DỊCH — Hiện Icon Ổ Khóa 11561`)** *(Ngân sách `6` Archetype cân bằng — `version_item v179`, kích hoạt 15 option đa dạng `ItemOptionDiversityHelper`)*:
   - **`Ô 4` Cải trang (`85` mẫu — `CostumeArchetypeCatalog`)**: Bậc 1 (`17` mẫu, `80N`, không chống lạnh, có đủ chỉ số phẳng Tân Thủ) · Bậc 2 (`30` mẫu, `200N`, chống lạnh) · Bậc 3A (`17` mẫu, `400N`, chống lạnh) · Bậc 3B (`21` mẫu, `450–500N`, chống lạnh); chia 5 lối chơi (**Chiến Binh** `STCM/CM` + `+20% SĐ <50% HP` `opt 70`, **Tank** `+38% HP/Giáp/Phản` hoặc `opt 49` giảm STCM, **Pháp Sư** `+38% KI/Xuyên chưởng/CDR opt 130` hoặc `opt 74` hấp thụ 2%→KI, **Nông Dân** `14/128` ST quái/`Vàng`/`+Tốc 44`/`129` TNSM Đệ, **Sát Thủ** `Né/Hút`/`50/85` kháng CC; trần riêng cải trang `42% HP/KI`).
   - **`Ô 5` Phụ kiện — Vai trò Rada NRO (`4` mẫu)**: `#248 Kính mắt quy lão` (`60N`: `+3% CM · +5% HP/KI · +300 SĐ · +3.000 HP/KI · -30% Mù`) · `#249 Scouter` (`120N`: `+5% CM · +10% HP/KI · +5% SĐ · +700/+10% Quái · +10% TNSM & Vàng`) · `#274 Oatmeal` (`220N`: `+7% CM · +12% HP/KI · +8% SĐ · +500 SĐ · +10% STCM · +8% Xuyên`) · `#309 Tai BA` (`350N`: `+9% CM · +15% HP/KI · +10% SĐ · +900 SĐ · +12k HP/KI · +12% STCM · +6% Né`).
   - **`Ô 6` Thú cưỡi / Ván bay (`9` mẫu — Nền tốc độ `55/55`, `60..70` + `opt 44` `+5..+15%` tốc chạy, miễn KI bay + chỉ số phẳng bổ trợ)**:
     - `#213 Cân đẩu vân` (`80N`, `60/60`, `+5% tốc`): `+5% TNSM & Vàng · +2.500 HP/KI`
     - `#179 Phi cơ Độc nhãn` (`150N`, `62/62`, `+7% tốc`): `+8% TNSM & Vàng · +300 HP & KI/5s · +3.500 HP/KI · +120 Giáp`
     - `#217 Icarus` (`220N`, `63/63`, `+8% tốc`): `+5% Hút HP & KI · +500 HP & KI/5s · +5.000 HP · +400 SĐ`
     - `#272 Frieza Pod` (`320N`, `64/64`, `+9% tốc`): `+10% TNSM & Vàng · +5% Hút HP & KI · +7.000 KI · +550 SĐ · +200 Giáp`
     - `#446 Xe tuần lộc` (`400N SK`, `66/66`, `+11% tốc`): `+12% TNSM & Vàng · +800 HP & KI/5s · +10.000 HP/KI · +250 Giáp`
     - `#451 Pod xanh` (`420N SK`, `67/67`, `+12% tốc`): `+10% TNSM & Vàng · +8% Hút KI · +1.000 KI/5s · +12.000 KI · +650 SĐ`
     - `#266 Icarus vàng` (`450N`, `68/68`, `+13% tốc`): `+15% TNSM & Vàng · +8% Hút HP & KI · +1.000 HP & KI/5s · +12k HP/KI · +800 SĐ`
     - `#452 Pod đỏ` (`460N SK`, `69/69`, `+14% tốc`): `+12% TNSM & Vàng · +8% Hút HP · +1.000 HP/5s · +14.000 HP · +900 SĐ · +300 Giáp`
     - `#453 Pod trắng` (`500N SK`, `70/70`, `+15% tốc`): `+15% TNSM & Vàng · +10% Hút HP & KI · +1.200 HP & KI/5s · +15k HP/KI · +1.100 SĐ · +350 Giáp`
   - **`Ô 7` Giáp LT & Áo khoác mùa đông**: `#219..#221` (linh hồn hóa `1–5` sao & ép sao) và **Áo khoác mùa đông (`#432..#436`)** (`+6,000 HP`, `+150 Giáp`, chống lạnh Cold `-50%`, không đập đồ / không mở sao).
   - **`Ô 9/10/12` Mảng 3A (`ENABLE_TITLES_WINGS = true`, bảng `11` ô `2×6` cuộn dọc, `8` món bán tại Shop Mr. Satan `#25` Tab `"Pet & Đeo lưng"` ở `#28/#79`, 🔒 Khóa GD `11561`, chặn `#201`/`#412`/`#383`/`#385`)**:
     - **`Ô 9` Pet bay đầu (`4` mẫu cố định)**: `#265 Puar` (`180N`: `+10% TNSM & Vàng, +5% Hút HP & KI`) · `#271 Gregory` (`180N`: `+10% Max KI, +5% Hồi KI/30s`) · `#305 Giru` (`220N`: `+10% Max HP, +10% Phản ST`) · `#410 Usher` (`320N`: `+8% SĐ, +5% Hút HP & KI`).
     - **`Ô 9` Pet bay Săn Boss (`3` mẫu `550N`, roll RANDOM `[min, max]` khi mua/nhận — lưu vĩnh viễn JSON, Shop preview `maxVal`)**: `#464 Pet Frost` (`15–20% Max KI, 5–10% Hồi KI/30s, 5–10% Né`) · `#462 Pet bay Friza` (`10–15% SĐ, 10–15% Hút HP & KI, 5–10% STCM opt 18`) · `#463 Pet Janempa` (`15–20% Max HP, 15–20% Phản ST`).
     - **`Ô 10` Đeo lưng**: `#267 Gậy như ý` (`400N`: `+10% Max HP, +10% Max KI, +7% SĐ`).
     - **`Ô 12` Danh hiệu (Thưởng Top `1–3` BXH, HSD `30` ngày, không bán Shop)**: `#383 Thống lĩnh` (Top `1–3` BXH `Cấp độ`: `+16% Max HP, +16% Max KI, +10% SĐ`) · `#385 Đại gia` (Top `1–3` BXH `Phú hộ`, Vàng `>= 1`: `+20% TNSM & Vàng, +10% Hút HP & KI`); tự chốt mỗi ngày giờ VN (`ranking_title_payout.json`, lệnh `/chotbxh`), chống spam thư bằng gia hạn trực tiếp trên người/túi/rương/thư chưa nhận & tự thu hồi khi hết hạn.
3. **Chính sách Khóa Giao Dịch (`ItemTradePolicy.java` + Icon Ổ Khóa `11561` + Tooltip)**:
   - **🔒 KHÓA (hiện icon ổ khóa `11561` ở góc ô đồ `all.java` + dòng `Không thể giao dịch` trong Popup `atq`)**: Cải trang (`76` mẫu), Phụ kiện (`4` mẫu), Thú cưỡi/Ván bay (`9` mẫu), Giáp Luyện Tập (`#219..#221`), Áo khoác mùa đông (`#432..#436`), Rương quà (`#203..#205`, hộp SK, `#337/#338`), `6` Thẻ Đệ tử (`#516..#521`), Vật phẩm nhiệm vụ (`type=75` trừ `#448`), `#192 Chiến thuyền Tenis`, Vé phó bản/chiến trường (`#178, #250, #275, #315, #378`), `#235 Vé tẩy điểm`, và các đồ cá nhân mở sau (`Potara, Danh hiệu, Pet bay, Đeo lưng, NR Sao Đen`).
   - **🔓 TỰ DO (không hiện ổ khóa)**: 4 Món Chính (`Trắng/Vàng/Đỏ`, kể cả đã đập `+1..+10` / Khảm Đá / Ép sao), `#101/#102`, `5` Đá Ngũ Sắc, `7` Linh Hồn Rồng, `7` Ngọc Rồng thường, `#239 Đá bảo vệ`, `#448 Bùa gỡ đá`, `#175 Thỏi vàng`, `#207/#428` Sách Tiềm Năng Sư Phụ/Đệ Tử, Đậu thần, Phi thuyền 1 lần, Thuốc buff & Thức ăn, Xu, Loa.
   - Mọi thao tác Cường hóa, Linh Hồn Hóa, Ép sao, Khảm/Tháo Đá và Ghép Đá đều bắt buộc bật **hộp thoại xác nhận (`ato`)**.

---

### 5.2. Cường Hóa Trang Bị Lãi Kép `+10%` (`+1 → +10`, `cmd=46` — Bà Hạt Mít `#10`)
- **Phạm vi**: Chỉ áp dụng cho **4 món chiến đấu chính** (`Áo, Quần, Găng, Giày`).
- **Màu viền & Hào quang riêng biệt (Không vẽ số `+N` trên ô vật phẩm)**:
  - Ô vật phẩm không hiện chữ `+N` ở góc trên mà phân biệt trực tiếp qua **màu khung viền (cứ `2` cấp đổi `1` màu mới: `+1/+2` Vàng → `+3/+4` Xanh lá → `+5/+6` Xanh lam → `+7/+8` Đỏ/Hồng → `+9/+10` Tím)** cùng `10` bậc hào quang và thông tin popup khi bấm xem.
- **Công thức Lãi Kép `+10%` cấp trước & Làm tròn Half-Up (`>= 0.5` lên, `< 0.5` xuống)**:
  $$\text{Stat}_{k} = \left\lfloor \frac{\text{Stat}_{k-1} \times 11 + 5}{10} \right\rfloor$$
  - Ví dụ gốc `1,000`: `[+1] = 1,100` → `[+2] = 1,210` → `[+3] = 1,331` → `[+4] = 1,464` → `[+5] = 1,610` → `[+6] = 1,771` → `[+7] = 1,948` → `[+8] = 2,143` → `[+9] = 2,357` → `[+10] = 2,593`.
  - Ví dụ làm tròn số lẻ `1,005`: `1,005 × 1.1 = 1,105.5` → làm tròn lên **`1,106`**.
- **Bảng Chi Phí, Đá Cực Quang (`#102`), Tỷ Lệ Giảm Dần & Mốc Rớt `+4` / `+7`** *(độ khó leo bậc NRO kết hợp nguồn đá dồi dào)*:

| Cấp đập | Vàng yêu cầu | `#102 Đá cực quang xanh` | Tỷ lệ thành công | Khi thất bại (Xịt) |
| :---: | :---: | :---: | :---: | :--- |
| **`0 → +1`** | `50,000` | `2` viên | **`85%`** | Chỉ mất Vàng & Đá |
| **`+1 → +2`** | `150,000` | `4` viên | **`70%`** | Chỉ mất Vàng & Đá |
| **`+2 → +3`** | `400,000` | `6` viên | **`55%`** | Chỉ mất Vàng & Đá |
| **`+3 → +4`** | `800,000` | `9` viên | **`40%`** | Chỉ mất Vàng & Đá |
| **`+4 → +5`** | `2,000,000` | `12` viên | **`28%`** | Có `#239`: giữ nguyên · Không `#239`: **về `+4` & giảm `-10%` gốc** |
| **`+5 → +6`** | `4,000,000` | `16` viên | **`20%`** | Có `#239`: giữ nguyên · Không `#239`: **về `+4` & giảm `-10%` gốc** |
| **`+6 → +7`** | `8,000,000` | `20` viên | **`14%`** | Có `#239`: giữ nguyên · Không `#239`: **về `+4` & giảm `-10%` gốc** |
| **`+7 → +8`** | `15,000,000` | `26` viên | **`9%`** | Có `#239`: giữ nguyên · Không `#239`: **về `+7` & giảm `-10%` gốc** |
| **`+8 → +9`** | `28,000,000` | `32` viên | **`5%`** | Có `#239`: giữ nguyên · Không `#239`: **về `+7` & giảm `-10%` gốc** |
| **`+9 → +10`** | `50,000,000` | `40` viên | **`3%`** | Có `#239`: giữ nguyên · Không `#239`: **về `+7` & giảm `-10%` gốc** |

- **Quy tắc tính lại khi giảm `-10%` chỉ số gốc (`baseOpts`)**:
  $$\text{Base}_{\text{mới}} = \max\!\left(1,\; \left\lfloor \frac{\text{Base}_{\text{cũ}} \times 9 + 5}{10} \right\rfloor\right)$$
  Sau đó tính lại lãi kép `+10%` từ gốc mới lên mốc cấp trở về (`+4` hoặc `+7`).

---

### 5.3. Khảm & Ghép 5 Loại Đá Ngũ Sắc (`cmd=11, 43, 68` — Bà Hạt Mít `#10`)
1. **Khảm & Tháo Đá Ngũ Sắc (`cmd=11`)** *(chỉ `4` món chính, **dùng chung Cấp 1→7 cho cả Nhân vật lẫn Đệ tử**, `5` ô mở sẵn miễn phí, tối đa `1` viên/màu, tháo bằng `1 × #448`; `3` viên cũ `#364/#367/#369` quy đổi sang Đá Ngũ Sắc Cấp 4 khi đăng nhập/ghé Bà Hạt Mít; `5` Đá Đệ tử `#365/#366/#368/#370/#371` dùng riêng cho **Nâng bậc 5 tầng trang bị Đệ tử** tại Quốc Vương Namek `#8`, giữ nguyên gỡ `#365` khỏi drop Boss Broly)*:

| Màu Đá | Chỉ số | Lv.1 | Lv.2 | Lv.3 | Lv.4 | Lv.5 | Lv.6 | Lv.7 | Max `×4` |
| :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| **Đỏ** (`#145..#151`) | `+HP` | `1,000` | `2,500` | `5,000` | `8,500` | `13,000` | `18,500` | `25,000` | **`+100,000 HP`** |
| **Xanh dương** (`#124..#130`) | `+KI` | `1,000` | `2,500` | `5,000` | `8,500` | `13,000` | `18,500` | `25,000` | **`+100,000 KI`** |
| **Vàng** (`#131..#137`) | `+Sức đánh` | `60` | `150` | `300` | `500` | `750` | `1,050` | `1,400` | **`+5,600 SĐ`** |
| **Cam** (`#138..#144`) | `+% ST Chí mạng` | `+0.5%` | `+1.0%` | `+1.5%` | `+2.2%` | `+3.0%` | `+3.8%` | `+4.5%` | **`+18.0% STCM`** |
| **Xanh lá** (`#117..#123`) | `+% Chí mạng` | `+0.2%` | `+0.4%` | `+0.7%` | `+1.0%` | `+1.3%` | `+1.6%` | `+2.0%` | **`+8.0% CM`** |

2. **Ghép Đá Ngũ Sắc (`cmd=43`) — Hai Chế Độ Cược & Chắc Chắn**:
   - **`Ghép 2 đá (50%)`**: Tiêu hao `2` viên cùng màu cùng cấp — tỷ lệ thành công **`50%`**, thất bại **mất cả `2` viên**.
   - **`Ghép 3 đá (100%)`**: Tiêu hao `3` viên cùng màu cùng cấp — tỷ lệ thành công **`100%`** chắc chắn lên cấp kế.
   - **Chi phí Vàng tăng dần theo cấp đá đầu vào**: `1→2`: `100,000` · `2→3`: `250,000` · `3→4`: `500,000` · `4→5`: `1,000,000` · `5→6`: `2,500,000` · `6→7`: `5,000,000` Vàng.
3. **Ghép Đá Cực Quang (`cmd=68`)**:
   - `10 × #101 Mảnh đá cực quang xanh + 100,000 Vàng` → `1 × #102 Đá cực quang xanh` (Tỷ lệ `100%`, có nút ghép nhanh toàn bộ).

---

### 5.4. Ép `1 → 5` Lỗ Sao Chuẩn NRO: 7 Ngọc Rồng & 7 Linh Hồn Rồng (`cmd=103, 1` — Quốc Vương Namek `#8`)
- **Phạm vi**: Áp dụng cho cả **4 món chính (`Áo, Quần, Găng, Giày`) VÀ Giáp Luyện Tập (`#219, #221, #220`)**.
- **Tách biệt giao diện Sao Linh Hồn với Viền Cấp Đồ**:
  - Mở lỗ sao **không đổi màu khung viền ô trang bị** (màu khung viền chỉ dành cho `+1..+10`). Trong popup, `1 → 5 sao` đổi màu: **`1 sao` Vàng → `2 sao` Xanh lá → `3 sao` Xanh lam → `4 sao` Đỏ/Hồng → `5 sao` Tím**.
- **Mở lỗ sao (`1 → 5 sao`, `cmd=103`)**:
  - `1 sao`: `500,000` Vàng (`80%`) · `2 sao`: `1,500,000` Vàng (`50%`) · `3 sao`: `4,000,000` Vàng (`25%`) · `4 sao`: `10,000,000` Vàng (`10%`) · `5 sao`: `25,000,000` Vàng (`5%`). Lên `4 sao` hoặc `5 sao` phát loa Thế giới.
- **Ép chung `7` Ngọc Rồng (`#182..#188`) + `7` Linh Hồn Rồng (`#103..#109`) (`cmd=1`)**:
  - Tỷ lệ **`100%`**, mỗi lỗ chứa `1` viên cố định (không ép đè), **cho phép ép trùng nhiều viên cùng loại trên 1 trang bị**. Popup gộp gọn tổng `%` các dòng đã ép.

#### A. Bảy Viên Ngọc Rồng (`#182..#188`) — Triệu Hồi Rồng Thần & Ép Sao Chiến Đấu Chuẩn TeaMobi NRO
- **Mô tả vật phẩm trong Hành trang (`version_item`)**: Chỉ ghi gọn chuẩn NRO gốc **`"Thu thập đủ 7 viên Ngọc rồng từ 1 đến 7 sao để triệu hồi Rồng Thần thực hiện điều ước."`** *(không ghi dòng ép đồ / `+...%` trên mô tả viên ngọc; hiệu ứng cộng chỉ số chỉ kích hoạt và hiển thị khi ép vào lỗ sao tại Quốc Vương Namek `#8`)*.
| Mã ID | Tên | Tác dụng / 1 viên | Nguồn rớt |
| :---: | :--- | :--- | :--- |
| **`#188`** | **Ngọc Rồng 7 sao** | **`+5% Max HP`** | Quái Thường `0.15%` · TA `2%` · TL `8%` · Boss Early |
| **`#187`** | **Ngọc Rồng 6 sao** | **`+5% Max KI`** | Quái Thường `0.10%` · TA `1.5%` · TL `6%` · Boss Early |
| **`#186`** | **Ngọc Rồng 5 sao** | **`Hồi +5% MaxHP` mỗi 30s** | TA `1%` · TL `3%` · Boss Early–Mid |
| **`#185`** | **Ngọc Rồng 4 sao** | **`Hồi +5% MaxKI` mỗi 30s** | TL `3%` · Boss Mid |
| **`#184`** | **Ngọc Rồng 3 sao** | **`+3% Sức đánh`** | Boss Trung–Cao (`Lv.25+`) |
| **`#183`** | **Ngọc Rồng 2 sao** | **`+2% Giáp`** | Boss Cao (`Lv.40+`) |
| **`#182`** | **Ngọc Rồng 1 sao** | **`+2% Né đòn`** *(trần tổng `60%`)* | Boss Endgame (`Lv.60+`) |

#### B. Bảy Linh Hồn Rồng (`#103..#109` = **7 Sao Pha Lê NRO** — Khớp 100% Màu Icon PNG `409103..409109.png`)
| Mã ID | Màu icon PNG | Tên chuẩn (`version_item v162`) | Tác dụng chuẩn Sao Pha Lê NRO |
| :---: | :---: | :--- | :--- |
| **`#103`** | **Hồng** (`409103.png`) | **Linh hồn phản kích** | **`+5% Phản sát thương`** *(trần `60%`)* |
| **`#104`** | **Xanh lá** (`409104.png`) | **Linh hồn luyện tập** | **`+5% Tiềm năng & Sức mạnh (TNSM)`** |
| **`#105`** | **Xanh dương** (`409105.png`) | **Linh hồn sinh khí** | **`+5% Hút KI`** *(trần `50%`)* |
| **`#106`** | **Đỏ** (`409106.png`) | **Linh hồn sinh lực** | **`+5% Hút HP`** *(trần `50%`)* |
| **`#107`** | **Vàng** (`409107.png`) | **Linh hồn tài lộc** | **`+5% Vàng rơi từ quái`** |
| **`#108`** | **Tím** (`409108.png`) | **Linh hồn phá giáp** | **`+5% Xuyên giáp cận chiến`** *(trần `60%`)* |
| **`#109`** | **Cam** (`409109.png`) | **Linh hồn phá khí** | **`+5% Xuyên giáp chưởng`** *(trần `60%`)* |

---

### 5.5. Giáp Luyện Tập Chuẩn NRO (`1,000 Phút` — Mr. Satan `#25`) & Áo Khoác Mùa Đông (`#54`)
1. **Ba Cấp Giáp Luyện Tập Cố Định `% Sức Đánh` (`🔒 Khóa giao dịch`)**:

| Mã Item | Tên vật phẩm | Giá bán tại Mr. Satan (`#25`) | Hiệu ứng khi ĐANG MẶC (`bodyItems[7]`) | Hiệu ứng khi THÁO CẤT TÚI (`phút > 0`) |
| :---: | :--- | :---: | :---: | :---: |
| **`#219`** | **Tạ đeo tay** | `1,000,000` Vàng | Giảm `-10%` Sức đánh (`+1p` / phút online) | Tăng **`+10%`** Sức đánh (`-1p` / phút online) |
| **`#221`** | **Mai rùa** | `5,000,000` Vàng | Giảm `-20%` Sức đánh (`+1p` / phút online) | Tăng **`+20%`** Sức đánh (`-1p` / phút online) |
| **`#220`** | **Giáp luyện tập** | `20,000,000` Vàng | Giảm `-30%` Sức đánh (`+1p` / phút online) | Tăng **`+30%`** Sức đánh (`-1p` / phút online) |

2. **Quy tắc Tích & Xả Thời Gian (`0 → 1,000 Phút`)**:
   - Hiển thị trong Hành trang: `Thời gian hiệu lực: # phút` (`opt 38`), không hiện icon HUD, thoát game tự đóng băng.
   - **Đang mặc (`bodyItems[7]`)**: chịu `-10%/-20%/-30%` SĐ (`+1p`/phút online, tối đa `1,000` phút) và **kích hoạt toàn bộ Ngọc Rồng / Linh Hồn Rồng đã ép trên Giáp LT**.
   - **Tháo cất túi (`bodyItems[7] == null`)**: **chỉ kích hoạt duy nhất chiếc Giáp LT cuối cùng vừa tháo ra** (`+10%/+20%/+30%` SĐ, `-1p`/phút online, bán Shop hủy active ngay) và **tuyệt đối KHÔNG kích hoạt dòng sao đã ép trên Giáp LT**.
3. **Áo khoác mùa đông (`#432..#436`, Suno `#36` ở `#54`, `500,000` Vàng, `🔒 Khóa`)**: `+6,000 HP`, `+150 Giáp`, **miễn nhiễm lạnh Cold `-50%`**, không cường hóa / không khảm đá / không mở sao.

---

### 5.6. Tỉ Lệ Xuất Hiện TA/TL, Bảng Rớt Đồ & Phân Định Cửa Hàng Vàng vs Ngọc Chuẩn NRO
1. **Xuất hiện Quái Đặc Biệt, Vàng & Đồ Rớt**:
   - **Tỉ lệ xuất hiện**: **Quái Tinh Anh `1.5%`** · **Quái Thủ Lĩnh `0.4%`**.
   - **Công thức Vàng rớt chuẩn NRO**: `baseGold = 120 + lv × 150 + rand(100)`, nhân theo hạng (**TA `×4`**, **TL `×8`**, **Boss `×25`**) và `+% Vàng` (`#107 Linh hồn tài lộc` + Ván bay).
   - **Giới hạn & Bãi yếu**: Quái thường rớt tối đa **`2` món** (+ Đồ NV riêng); đánh bãi yếu (`Lv Quái < Lv - 10`) giảm tỉ lệ rớt đồ/đá xuống còn **`1/3`** (giữ nguyên Đồ NV).
   - **Phân phối cấp Đá Ngũ Sắc khi rớt**: **Cấp 1: `75%`** · **Cấp 2: `18%`** · **Cấp 3: `6%`** · **Cấp 4: `1%`** *(Cấp 5→7 chỉ có qua ghép tại Bà Hạt Mít)*.

| Nguồn | Vàng / Đậu | `#101 Mảnh CQ` | `#102 Đá CQ` | `Đá Ngũ Sắc` *(75/18/6/1%)* | `7 Linh Hồn Rồng` | `Trang bị 4 món` *(Trắng/Vàng/Đỏ)* | `Ngọc Rồng / Boss` |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: | :--- |
| **Quái Thường** *(max 2 món)* | Vàng `45%` · Đậu `3%` | **`18%`** | **`5%`** | **`4%`** | **`0.5%`** | **`1.2%`** *(80/18/2%)* | NR 7s `0.15%` · NR 6s `0.10%` |
| **Quái Tinh Anh** (`1.5%` spawn) | Vàng `100% (×4)` · Đậu `5%` | **`45%`** | **`20%`** | **`18%`** | **`6%`** | **`12%`** *(50/40/10%)* | NR 5–7s (`4.5%` tổng) |
| **Quái Thủ Lĩnh** (`0.4%` spawn) | Vàng `100% (×8)` | — | **`60%` (`1–2v`)** | **`35%`** | **`18%`** | **`35%`** *(25/50/25%)* | NR 4–7s (`20%`) · Ngọc `#174`: `25%` (`1–2v`) |
| **Boss Thế Giới** | Vàng `100% (×25)` | — | `100%` (`3v`) | — | **`30%`** | **`40%`** *(0/65/35%)* | NR theo cấp Boss `25%` · Đồ/CT Boss `25%` · Ngọc `5–15v` *(Lv.40+: `15%` `#175`)* · Sách Tiềm Năng `#207/#428` *(tỉ lệ thấp)* |

2. **Phân Định Cửa Hàng Chuẩn NRO (`Vàng #170` vs `Ngọc #174`)**:

| Tiền tệ | Cửa hàng (NPC) | Vật phẩm & Giá chuẩn mới | Giao dịch |
| :---: | :--- | :--- | :---: |
| **VÀNG (`#170`)** | **Shop Hệ — Tab Trang bị** | 4 Món chính (Trắng `100%`): `Lv.0: 3k` · `Lv.10: 20k` · `Lv.20: 80k` · `Lv.30: 250k` · `Lv.50: 1,000,000 Vàng` | 🔓 Tự do |
| **VÀNG (`#170`)** | **Shop Hệ — Tab Đồ Đệ tử (`#4/#5/#6`)** | `#339..#363` Trang bị riêng `6` loài Đệ tử (Bậc `0` Lv.1 Trắng `100%`): **`20,000 Vàng`** *(tự do; không bán Đá Đệ tử)* | 🔓 Tự do |
| **VÀNG (`#170`) / NGỌC (`#174`)** | **Shop Hệ — Tab Vật phẩm** | Vàng: `#189..#191 Phi thuyền 1 lần (2,000V)` · `#193 Đậu Lv.1 (1,000V)` · `#224 Bánh mì (2,000V)` · `#373 Táo xanh Đệ tử (1,000V)` · Đặc quyền Ngọc (🔒 Khóa): `#192 Chiến thuyền Tenis (50N)` · `#235 Vé tẩy điểm (30N)` | 🔓 Thường / 🔒 ĐQ |
| **VÀNG (`#170`)** | **Shop Suno `#36` (`#54`)** | `#432..#436 Áo khoác mùa đông`: **`500,000 Vàng`** | 🔒 Khóa |
| **VÀNG (`#170`)** | **Shop Mr. Satan `#25` — Tab Giáp LT** | `#219 Tạ đeo tay (1,000,000V)` · `#221 Mai rùa (5,000,000V)` · `#220 Giáp LT (20,000,000V)` | 🔒 Khóa |
| **NGỌC (`#174`)** | **Shop Bà Hạt Mít `#10`** | **`#448 Bùa gỡ đá khảm (15 Ngọc)`** · **`#239 Đá bảo vệ (25 Ngọc)`** · **Cửa hàng Bùa `#506..#515`** (`1h / 8h / 1 tháng`: `1 → 4,500 Ngọc`, kích hoạt trực tiếp) & **Thưởng 1h miễn phí/ngày** | 🔓 Tự do *(Bùa 🔒)* |
| **NGỌC (`#174`)** | **Shop Mr. Satan `#25` — Tab Cải trang** | Tạm gỡ khỏi Shop mặc định; `85` Cải trang `6` Archetype `80 / 200 / 400 / 450–500 Ngọc` (rớt Boss / sự kiện / cấu hình Admin) | 🔒 Khóa |
| **NGỌC (`#174`)** | **Shop Mr. Satan `#25` — Tab Phụ kiện** | Phụ kiện **`60 / 120 / 220 / 350N`** (`+3..9% CM`, `+5..15% HP/KI`, `+0..10% SĐ` + option đa dạng) · `9` Ván bay / Thú cưỡi **`80 → 500N`** | 🔒 Khóa |
| **NGỌC (`#174`)** | **Shop Mr. Satan `#25` — Tab Đặc quyền** | **`#374 Bông tai Potara (1,000N)`** *(1.0×/1.2×)* · **`#176/#458 Linh hồn CT (300N)`** · **`#244 Túi đậu thần (100N)`** *(99 viên)* | 🔒 Khóa |
| **NGỌC (`#174`)** | **Shop Mr. Satan `#25` — Tab Đệ Tử** | `#516 Đặt tên (50N)` · `#517 Đổi đệ tử (100N)` · `#518..#521 Nâng kỹ năng 1..4 (100/150/200/300N)` *(dùng trực tiếp trong Hành trang)* | 🔒 Khóa |
| **KHÔNG BÁN** | — | `#101/#102` Đá CQ · `5` Đá Ngũ Sắc · `7` Linh Hồn Rồng · `7` Ngọc Rồng · Thuốc Buff NRO (`#306..#320`: Cấp 2 `#306 +120%+25k HP`, `#307 +120%+25k KI`, `#319 -60% DR+800 Giáp` ghi đè `#317/#318/#308`) · Thức ăn `#224..#227` (`#224` bán Shop 2kV, `10p` ghi đè nhau, `#227` buff Chủ & Đệ) · `#207/#428` Sách Tiềm Năng *(rơi World Boss tỉ lệ thấp)* | 🔓 Tự do |

### 5.7. Cửa Hàng Bùa Chuẩn NRO (`#506..#515` — Bà Hạt Mít `#10`) & Thưởng Bùa 1h Miễn Phí
- **Vị trí Bà Hạt Mít (`#10`, `ENABLE_CHARM_SHOP = true`)**: đặt tại **`#28 Đảo Kame` (`1080f`)**, **`#79 Siêu Thị` (`1360f`)**, và `3` Làng trung tâm khởi đầu (**`#8 Làng Aru` `900f`**, **`#3 Làng Neiru` `640f`**, **`#13 Làng Kakarot` `880f`** — Safe Zone `>= 500px`).
- **Thưởng Bùa 1h miễn phí hằng ngày**: mỗi ngày (`Asia/Ho_Chi_Minh`) nhân vật nhận ngẫu nhiên `1` giờ của `1` trong `7` Bùa cơ bản (`#506..#512`) ngay trên menu Bà Hạt Mít `#10`.
- **Cơ chế chung**: `3` tab (`1 giờ`, `8 giờ`, `1 tháng`), kích hoạt trực tiếp không tốn ô hành trang (khóa GD/Shop thường), cộng dồn thời gian thực tối đa `365` ngày (tiếp tục đếm ngược cả khi offline); `Bùa Trí Tuệ` (`#506/#514/#515`) cộng thẳng tối đa `2 + 3 + 4 = ×9` chỉ cho Quái thực chiến & `30%` chia Đệ tử (không áp Boss/PvP/NV/`#95`/`#20`/AFK Bang).

| ID | Tên Bùa | `1h` | `8h` | `1 tháng` | Công dụng chuẩn NRO |
| :---: | :--- | :---: | :---: | :---: | :--- |
| `#506` | **Bùa Trí Tuệ** | `5N` | `20N` | `500N` | `×2` TNSM đánh quái (cộng thẳng `#514/#515` tối đa `×9`) |
| `#507` | **Bùa Mạnh Mẽ** | `5N` | `20N` | `500N` | `+150%` sát thương đánh Quái (không Boss/PvP) |
| `#508` | **Bùa Da Trâu** | `3N` | `10N` | `250N` | Giảm `50%` sát thương nhận từ Quái (không Boss/PvP) |
| `#509` | **Bùa Oai Hùng** | `7N` | `28N` | `700N` | Quái Tinh Anh & Thủ Lĩnh đánh yếu xuống ngang Quái thường |
| `#510` | **Bùa Bất Tử** | `7N` | `28N` | `700N` | Quái không đánh chết được (giữ `1 HP`, lúc `1 HP` đánh Quái `0` dame/EXP đến khi hồi máu `> 1 HP`; không chống Boss/PvP) |
| `#511` | **Bùa Dẻo Dai** | `1N` | `4N` | `100N` | Thể lực nhân vật không bị giảm khi chiến đấu |
| `#512` | **Bùa Thu Hút** | `2N` | `10N` | `250N` | Tự động hút vật phẩm rơi thuộc quyền sở hữu của Sư phụ/Đệ tử toàn khu (trừ NR Sao Đen `#289..#295`) |
| `#513` | **Bùa Đệ Tử** | `10N` | `60N` | `1,500N` | Đệ tử tự săn quái xa (`master.hp > 0`), `×2` ST quái, `-50%` ST nhận từ quái, `×2` TNSM Đệ, giảm hao thể lực `2.5×` |
| `#514` | **Bùa Trí Tuệ x3** | `15N` | `60N` | `1,500N` | `×3` TNSM đánh quái (cộng thẳng `#506/#515` tối đa `×9`) |
| `#515` | **Bùa Trí Tuệ x4** | `45N` | `180N` | `4,500N` | `×4` TNSM đánh quái (cộng thẳng `#506/#514` tối đa `×9`) |

### 5.8. Linh Hồn Cải Trang (`#176` / `#458` / `#457` — Quốc Vương Namek `#8`)
- **Mở Ô 8 (`12` ô `2×6`, `ENABLE_COSTUME_SOUL = true`, `version_item v177`)**: `#176 Linh hồn cải trang` (Nhân vật) và `#458 Linh hồn cải trang đệ tử` (Đệ tử) bán giá **`300 Ngọc`** tại Tab `Đặc quyền` Shop Mr. Satan `#25` (`#28/#79`, 🔒 Khóa GD `11561`, `maxStack = 1`).
- **Ghép & Gỡ tại Quốc Vương Namek (`#8` Đảo Guru, `cmd=35/112`)**: Ghép tối đa **`10` cải trang vĩnh viễn khác nhau** vào mỗi Linh hồn (tỉ lệ `100%`, ô thứ `n` tốn `n` viên `#457 Đá linh hồn` + `n × 1,000,000 Vàng`; tổng `1..10` là `55` Đá + `55M` Vàng). Mỗi cải trang kế thừa **`10%` chỉ số gốc** (làm tròn Half-Up `min 1`, **KHÔNG** kế thừa Kháng lạnh và không đổi ngoại hình); hỗ trợ **Gỡ trả nguyên bản gốc** về hành trang với phí **`20 Ngọc`** qua hộp thoại xác nhận `ato`.
- **Nguồn `#457 Đá linh hồn` (🔓 Tự do, `maxStack = 20`, không bán Shop)**: rớt từ **World Boss (`35%`)**, **Thủ Lĩnh Lv.30+ (`12%`)** và **Boss Doanh Trại (`25%`)**.

---

## Chương 6. Lộ Trình Các Nhánh Tính Năng Mở Tiếp Theo

Toàn bộ các hệ thống nâng cao dưới đây được mở tuần tự từng nhánh độc lập (`feature/*`) sau khi nhánh trước đã khóa chuẩn vào `main`:

1. **`feature/forge-system`** *(Đã hoàn thiện & gộp vào main)*: Hệ thống Đập đồ Lãi kép `+10%`, Đá Ngũ Sắc `2/3` viên, Linh Hồn Rồng & Giáp Luyện Tập NRO `1,000` phút (`ENABLE_FORGE = true`).
2. **UI Tinh Linh Gốc 60 FPS, Đăng nhập NRO, Chân dung NPC & Bảng Xếp Hạng Sức Mạnh Website** *(Đã hoàn thiện & gộp vào main)*: Giao diện `60 FPS`, màn Đăng nhập Logo `750042` + 4 nút cam trên nền `mainimg/113`, `35` chân dung ô thoại NPC, HUD/font/tương tác click `tlr103` gốc (`ans`/`abd`/`abn`/`ant`/`anr`) và Bảng Xếp Hạng Sức Mạnh trên Website (`ENABLE_PLAYER_POWER_RANKING = true`).
3. **`feature/hud-worldchat-functions`** *(Đã hoàn thiện & gộp vào main)*: Góc phải trên thay bằng **Thẻ Trắng Chat Thế Giới 15s** (wall-clock luôn chạy khi mở tab khác, `ENABLE_WORLD_CHAT_CARD = true`, thu `5 Ngọc`/lần) + **Nút tròn cam Chat** (phím `R` bật khung Chat cam NRO `anq`); Cửa sổ Tin nhắn `3` kênh (`Thế giới`, `Chat riêng`, `Hệ thống`); Tab `Chức năng` gồm `7` thẻ NinePatch HD (`Thông báo, Bạn bè, Nhiệm vụ, BXH, Hòm thư, Phúc lợi, Cài đặt`) + `[Đổi tài khoản]`; hoàn chỉnh **Bạn bè (`cmd=67`), Chat riêng (`sub=1/9`), Kết bạn & Xem thông tin liên khu (`cmd=53`)** ở Chat & HUD (`ant`), chuẩn hóa toàn bộ font UI mới `>= 24pt` + viền bo góc NinePatch HD / SDF anti-aliased & căn pixel vật lý sắc nét ở `1280x720` và `1920x1080`.
4. **`feature/world-bosses`** *(Đã hoàn thiện trên nhánh tính năng)*: Bật `ENABLE_WORLD_BOSSES = true` với **27/36 Boss** ban đầu (Early/Mid, Chiến trường Fide, Tiểu đội Ginyu/APK/Pic-Poc-KK/Bardock, Fide 3 Phase, Xên 3 Phase, Xên Hoàn Thiện + 7 Xên Con, Cooler 2 Phase, Android 21), tạm khóa 7 Boss Ngọc Rồng Sao Đen (`ENABLE_BLACK_STAR_BOSSES = false`), luật **1A** Last Hit độc quyền nhặt đồ `30s` đầu + chống nhảy cóc Quest N-Phase, tách lõi 10 module Server `<= 400` dòng đồng bộ `BOSS_LOCK`, và nâng cấp thanh ngang **`[BOSS]` `760×96px`** căn giữa đỉnh màn hình tầng `Z12` (`anr.java` chuẩn nét `>= 24pt`, SDF `UiCrispUtil`, Zero-GC 60 FPS).
5. **`feature/doanh-trai-and-function-tabs`** *(Đã hoàn thiện trên nhánh tính năng)*: Mở Phó bản Bang hội **Doanh Trại Độc Nhãn** `7` phòng liên hoàn `30` phút (`ENABLE_DOANH_TRAI = true`, tách riêng không có Khu & bỏ giới hạn 5 phòng — mỗi Bang mở `1` phó bản riêng độc lập, `1` lượt/Bang/ngày & `1` lượt/nhân vật/ngày lưu `DoanhTraiDailyStore`, `5` Boss dùng `19` skill chuẩn `ALL_19_TLR_BOSS_SKILLS` scale theo `powerScale`, phá đảo `#70` rơi Ngọc Rồng `4–7` sao + `#247` + `#102 ×3`, thưởng `+10M` Vàng / `+5M` EXP / `+200k` EXP Bang, `DoanhTraiSmokeTest`); đồng thời hoàn thiện **3 Tab Chức năng** (`ENABLE_IN_GAME_RANKINGS`, `ENABLE_MAILBOX`, `ENABLE_WELFARE = true`): **BXH trong game (`cmd=40`)** `8` danh mục Top `50` (`Cấp độ, Sức đánh, HP, KI, Phú hộ, Đệ tử, Bang hội, Săn Boss`, cache `15s`, ép `classId 1..5`, tab `Bang hội` hiển thị `-` ở cột `Nhân vật`), **Hòm thư (`cmd=60`)** gửi/nhận tối đa `5` vật phẩm khóa `ItemTradePolicy`/`locked`, nhận tất cả dừng sạch khi đầy túi, lưu `mail_store.json`, **Phúc lợi 4 Tab** (`cmd=75` Online `15→240p`, `cmd=39` Mốc nạp `50k→2M`, `cmd=59` Điểm danh `7` ngày xoay vòng, `cmd=44` Giftcode fallback Hòm thư), cùng Client `CharacterFunctionTab` Badge đỏ Zero-GC (`Hòm thư` & `Phúc lợi`), chuẩn `>= 24pt` & chống NPE/đính kèm đồ khóa (`FunctionTabsUiHelper`, `patch_ady_v2.py`, `FunctionTabsSmokeTest`).
6. **`feature/pet-fusion`** *(Đã hoàn thiện trên nhánh tính năng)*: Bật `ENABLE_PETS = true` & `ENABLE_BROLY_BOSSES = true` (`29/36 Boss`, vá giáp P1 Broly chỉ áp dụng khi `currentPhaseIdx == 0`, Broly Vampa P3 rớt `#337` độc lập `20%` & ưu tiên `prio=2` cùng `#338/#374`). Tách `PetManager` thành `9` module `<= 400` dòng; `6` ô trang bị Đệ tử (`0..4` + ô `8` `#458`), cộng điểm thủ công `5` chỉ số (`cmd=100 sub=3`, `PetStatUpgradeTab`, `+10` điểm/cấp), vá đụng ID `#466` (chỉ `#337` Lv.10+ nâng Đệ Ưu Tú), Hợp thể **Lưỡng Long (`10p`, CD `10p`)** xung khắc **Potara `#374` (`1,000N` tại Shop Satan Tab Đặc quyền, khóa GD)**, `#373 Táo xanh` (`1,000V` tại Tab Vật phẩm hành tinh, tự do), `#155 (200N)` & `#156 (400N)` ở Shop Satan; chuẩn hóa tốc độ gốc `55/55` (`9` Ván bay `60..70` `+5..+15`, SSJ/Biến Khỉ không cộng tốc độ) và AI Đệ tử chuẩn NRO (`Về nhà` hồi `5%` HP/KI & `+25` Thể lực/5s, chạy mượt không spam teleport, tầm gần ưu tiên `#44`/Slot 1 & tầm trung Slot 2, Hợp thể xa bay về cạnh Sư phụ `350ms`), khóa hồi quy `PetFusionSmokeTest.java`.
7. **`feature/extended-equips`** *(Đã hoàn thiện & gộp vào `main`)*: Mở `STRICT_4_EQUIP_SLOTS = false` (`8` ô `4×2`), Shop NPC `4` tab phân tầng giá Ngọc (ẩn `#374` & Broly theo cờ), Shop Suno `#36` (`#54`) bán Áo khoác mùa đông `#432..#436` bằng `500,000 Vàng`, Cải trang `3` bậc (`+15/10% → +35/22%` HP/KI & SĐ theo chuẩn `1.5×–2×`, bậc `2/3` chống lạnh Cold `-50%`), Phụ kiện `4` bậc (`+6/3% → +15/10%` HP/KI & SĐ), Thú cưỡi/Ván bay phân bậc tốc chạy/bay + miễn KI khi bay, kèm cảnh báo HUD `Lạnh -50%` & tooltip trang bị *(Danh hiệu/Pet bay tách sang nhánh sau)*.
8. **`feature/story-quests` & `feature/quest-items-ram-hardening`** *(Đã hoàn thiện)*: Bật `ENABLE_STORY_QUESTS = true`, tách chuẩn file đơn nhiệm `<= 400` dòng (`QuestManager`, `StoryQuestDefinitions`, `StoryQuestProgressHandler`, `DailyQuestManager`), chuỗi `36` Nhiệm vụ chính tuyến `3` hành tinh với đường cong quái NRO gốc (`5–25` → `80–200` → `300–600` → `1,000–1,500` tại Cold), thích ứng thưởng theo cờ (`NV 12/14 → #204`, `NV 22 → #275`, `NV 35 → #205 ×3`), chống mất thưởng khi đầy túi (chặn trả NV chính & chuyển thưởng NV ngày vào `boxItems`), mở sử dụng `#162 Hỗ trợ nhiệm vụ` & `#275 Vé chiến trường` (bay tới `#49 Kanassa`), khóa kiểm thử RAM `QuestItemsRamSmokeTest` và UI `arr`/`ars`/`aoa`/`amc`.
9. **`feature/item-balance-tradelock`** *(Đã hoàn thiện & gộp vào `main`)*: Chuẩn hóa công thức chỉ số 1 ngoặc `%`, tách `hpRegen`/`mpRegen`, 4 món chính (`Áo/Quần/Găng/Giày`) Shop trắng `100%` và rớt 3 phẩm chất **Trắng / Vàng / Đỏ** (`opt 124`), Phụ kiện Rada & `9` Ván bay cân bằng 3 hành tinh, Áo khoác mùa đông `+6,000 HP / +150 Giáp`, bảng Cường hóa `+1..+10` & `5` Đá Ngũ Sắc mới, ép `1..5` lỗ sao chung `7` Ngọc Rồng (`#182..#188`) + `7` Linh Hồn Rồng (`#103..#109` chuẩn màu PNG), hạ spawn TA `1.5%` / TL `0.4%` + max `2` món + bãi yếu `1/3`, phân định Vàng vs Ngọc, cập nhật `version_item v165` và chính sách Khóa giao dịch (`ItemTradePolicy.java`, icon `11561` trong `all.java`, `ItemBalanceTradeLockSmokeTest.java`).
10. **`feature/font-barmeneb-anti-spam`** *(Đã hoàn thiện)*: Đổi font toàn game sang NRO (`barmeneb.ttf` + `chelthm.ttf` trong `aeh.java`), phòng thủ Server 5 lớp chống spam/flood/Async atomic save (`ServerRateLimiter`, `PlayerSaveScheduler`, `WsTcpBridge`), khóa **Quy Chuẩn UI Vĩnh Viễn (`UiPalette`)** (`4` tầng cỡ chữ `>= 24pt`, `6` nhóm màu chuẩn, giãn dòng `1.32–1.42`, căn giữa chuẩn tâm `Align.center`/`acv.e`, HUD Cam đồng bộ), vá Tự động đánh và focus Boss gần chết.
11. **`feature/storyline-v2-cskb-duel`** *(Đã hoàn thiện trên nhánh tính năng)*: Mở rộng `75` bản đồ (`#72..#75` Vùng Ma Giới mở `24/7`, đổi tên `#34 Võ đài Xên Bọ Hung`), tạm khóa `3` vùng Endgame (`ENABLE_ENDGAME_EXPANSION_REGIONS = false`) & `2` Boss Sự kiện (`ENABLE_EVENT_BOSSES = false`, tổng **26/38** Boss Thế Giới hoạt động gồm Dabura/Ma Bư/Super+Kid Bư & Bojack), thiết kế lại chuỗi **42 Nhiệm Vụ Chính Tuyến (`6` Chương · `Lv.1 → Lv.80 MAX`)** trong `StoryQuestDefinitions` (`1..25`) + `StoryQuestLateDefinitions` (`26..42`), **KHÔNG ràng buộc Level**, **KHÔNG Tinh Anh / Thủ Lĩnh**, tích hợp **Boss Khiêu chiến 1v1 (`PrivateDuelBossManager`: Tàu Pảy Pảy, Raditz, Yajirobe)** và **Máy dò `#316` (`50k Vàng`, `30p`) + Capsule Kỳ Bí `#505` (`MysteryCapsuleManager`: rơi `18/45/80%` CHỈ ở `#44..#48` cho `NV 27`/`NV 30` không xóa túi khi trả NV)**, khóa hồi quy bằng `PrivateDuelBossSmokeTest` + `MysteryCapsuleSmokeTest` + `StoryQuestSmokeTest`.
12. **`feature/shenron-and-black-star`, `feature/black-star-dedicated-maps`, `feature/black-star-v2-polish` & `feature/npc32-omega-shenron`** *(Đã hoàn thiện V2 trên nhánh tính năng)*: Bật `ENABLE_SHENRON = true` & `ENABLE_BLACK_STAR_EVENT = true` (giữ `ENABLE_BLACK_STAR_BOSSES = false` & `ENABLE_ENDGAME_EXPANSION_REGIONS = false`): Triệu hồi Rồng Thần `cmd=24` (`6` Điều ước, chờ `60s`, CD `5p`), Ghép Ngọc Rồng `cmd=66/97/106` (tại Bà Hạt Mít `#10`), và Sự kiện Ngọc Rồng Sao Đen `20:00–21:00` trên **`7` Hành tinh Sao Đen có asset đa lớp riêng (`#111 Hành Tinh Imecka` → `#117 Tân Hành Tinh Tuffle`, `version_map v127`, `102` PNG `611101..611718`, mỗi map `5` khu = `35` viên)** qua **NPC `#32 Omega Shenron`** (`303200..303203`, `portraitFrame=303203`) tại `3` Trạm tàu vũ trụ `#76..#78` (khi mở: `Tham gia`, `Thông tin`, `Đóng` → bảng dọc `cmd=89` 7 hành tinh; trong map: `Phù hộ`, `Thông tin`, `Về Trạm tàu`, `Đóng`), tự bật `pkType=2`, đồng đội cùng Bang miễn sát thương cả khi ôm ngọc `pkType=3` (`abj.java`), hỗ trợ **Phù hộ `×3 (50 Ngọc)` / `×7 (100 Ngọc)`** cho người ôm ngọc (nhân HP/KI/SĐ & hồi đầy, mất ngay khi rơi ngọc/chết/rời map/đổi khu/thoát/thắng/hết giờ), cho phép hồi sinh `1` Ngọc tại chỗ (`sub=1`) & Namek `#18` hồi sinh đồng đội cùng Bang (chặn địch), `sub=2` về `#28`, ôm `300s` trao **7 buff Sao Đen mới** (`1s: +10% SĐ`, `2s: +15% HP`, `3s: +15% KI`, `4s: +20% TNSM & Vàng`, `5s: +10% CM`, `6s: +20% Phản ST` trong 24h & `7s: +100 Ngọc xanh` 1 lần/ngày) không cộng dồn trùng sao cho cả Bang; Client (`cmd=92 sub=62` gồm `action=2` sync `eventActive`) phóng to viên ngọc `2.5×` dưới đất (`aal`/`DropGlowHelper`), giữ icon `44×44` cạnh tên (đã bỏ text đếm giây trên đầu ở `abn`) và `< Tên` / `Tên >` rìa màn hình (`BlackStarClientState`, `ClanOffscreenEdgeActor`), gỡ kênh `Bang hội` khỏi cửa sổ Thông báo (còn `3` kênh: `Thế giới, Chat riêng, Hệ thống` ở `apf`/`ape`/`CharacterFunctionTab`), và thêm **bong bóng chat tự nổi luân phiên `11s` (`4.5s` hiện / `6.5s` nghỉ) trên đầu `7` nhóm NPC** (`#32, #26, #35/#29, #25, #10, #8, #41` — `NpcAmbientChatHelper`, `ShenronBlackStarSmokeTest`).
13. **`feature/trade-and-clan` (Cụm 1 — Giao dịch `cmd=91`)** *(Đã hoàn thiện trên nhánh tính năng)*: Giao dịch trực tiếp **0% thuế** (`ENABLE_PLAYER_TRADE = true`, cùng Map/Khu `<= 450px`, không khóa Level, CD mời `5s`, TTL `15s`, timeout `120s`, tối đa `12` ô & `2` tỷ Vàng/lần, khóa 2 tài khoản `minId -> maxId` chống deadlock, chặn `ItemTradePolicy` / `item.locked` / Duel 1v1, độ trễ an toàn `3000ms` sau khi cả 2 cùng Khóa, mô phỏng chỗ trống `40` ô, `saveNow()` + ghi `trade_audit.log`, tự hủy khi chết/chuyển khu/disconnect), kèm tùy chọn `Giao dịch` trong `SocialActionPopupHelper` và `TradeUiHelper` (`PlayerTradeManager`, `PlayerTradeExecutor`, `PlayerTradeSmokeTest`).
14. **`feature/trade-and-clan` (Cụm 2 & 3 — Bang hội `cmd=95/96/98/5/61/79` & Tổ đội Bang)** *(Đã hoàn thiện trên nhánh tính năng)*: `ENABLE_CLAN_SYSTEM = true`, tạo bang trực tiếp bằng Ngọc cá nhân (`100 / 300 / 800 Ngọc`, KHÔNG cần `#247`) chọn sẵn `1` trong `7` Biểu tượng `3` Bậc (`100N`: `#302 Mầm xanh`, `#314 Cỏ 4 lá`; `300N`: `#301 Oozaru`, `#299 Hirudegarn`; `800N`: `#298 Porunga`, `#300 Cell Max`, `#313 BA`) qua `ClanCreateUiHelper`; `#247 Cờ lệnh bang` gỡ khỏi Shop Satan & chỉ rớt World Boss cuối phase (`25/40/55%`); `5` Kỹ năng Bang mở tuần tự (`cmd=95 sub=15`, Bang chủ & Bang phó mở được, trừ `#247` Rương bang trước → Hành trang, lực theo Bậc Biểu tượng B1/B2/B3): `TNSM & Vàng` (`Lv.1 · 1 Cờ: +5/10/15%`), `HP & KI tối đa` (`Lv.3 · 5 Cờ: +10/15/25%`), `Sức đánh` (`Lv.5 · 10 Cờ: +5/10/15%`), `Chí mạng` (`Lv.7 · 15 Cờ: +2/4/6%`), `Né đòn` (`Lv.10 · 30 Cờ: +3/6/10%`); sức chứa `10 → 15`, `EXP Bang` (`500k..1B` Lv.2..10, chỉ tăng từ farm chung kể cả Max Lv.80), `6` chức vụ, Rương bang `40` ô chặn đồ khóa, Cửa hàng bang `CLAN_SHOP_ID = 600` (`2` tab: Biểu tượng `174` & Vật phẩm `170/174`), Chat bang miễn phí avatar icon đầu/Cải trang 6 chữ số (`cmd=95 sub=29`) đặt cạnh Thông tin, Thông báo (`<= 30`), Xin đậu (`5p`, tối đa `5`) & Cho đậu, `ClanInfoUiHelper` (`25–29pt`, ẩn `Đổi kỹ năng` & `Điểm NR Namếc`), căn giữa tab ngang `alw.java`, lưu atomic `Server/data/clans/clan_<id>.json`; **Tổ đội Bang (`ClanPartyFarmService`, toàn khu Map/Khu, sống, gồm Đệ tử)**: bonus `+5%..+25%` TNSM người đánh, chia `35%` TNSM (luật `±5` cấp, trần `25%/cấp`), chia NV quái/Boss (chặn Boss 1v1 & Boss Thế Giới AFK không damage), `+10%` Vàng rơi (giữ khóa 30s), chặn đánh nhầm PvP & ưu tiên `#18/#46`; Client qua `ClanUiHelper`, `ClanCreateUiHelper`, `ClanInfoUiHelper`, `ClanChatNoticeHelper`, `ClanChatCardWidgets`, `ClanOffscreenEdgeActor`, `alw`, `abn`, `abi`, `aph`, `apf`, `ape`, `aod`, `anf`, `SocialActionPopupHelper`, `patch_ady_v2.py` & Server `ClanIconSkillConfig`, `ClanSmokeTest`, `ClanV2SmokeTest`.
15. **`feature/pvp-arena-party` (Đợt B — PvP 1v1, Đại Hội Võ Thuật 7 Vòng, Tổ Đội & Cờ PK)** *(Đã hoàn thiện trên nhánh tính năng; sau đợt parity sinh tồn đặt `ENABLE_PARTY_TEAM = false` & gỡ nút `Mời vào tổ đội` để thống nhất dùng Tổ đội Bang `ClanPartyFarmService`)*: `ENABLE_PVP_DUEL = true`, `ENABLE_MARTIAL_ARTS_ARENA = true`, `ENABLE_PARTY_TEAM = false`: **PvP 1v1 (`cmd=7`)** (`<= 600px`, CD `5s`, TTL `15s`, trận `5p`, tự bật/tắt `pkType=1/0`, vượt kiểm tra Bang/Cờ `0`, chặn người ngoài & đổi cờ PK, nút `Thách đấu` ở `SocialActionPopupHelper`); **Đại Hội Võ Thuật 7 Vòng** tại NPC Trọng Tài `#26` (`#35`: `Sói Hẹc Quyn Lv.20 1.5M → Jacky Chun Lv.80 110M HP`, dùng `100%` `ALL_19_TLR_BOSS_SKILLS`, giới hạn `3p`/vòng, thưởng Vàng/Ngọc 1 lần/ngày + Vòng 7 tặng `#239 Đá bảo vệ` khóa GD fallback Hòm thư & loa Thế giới, lưu atomic `Server/data/arena_daily.json`, `/arenareset`); và chuẩn hóa **Cờ PK (`cmd=79 sub=3`)** chỉ nhận `0..3`, chặn khi ôm Sao Đen / PvP 1v1 / Võ Đài / `7` Safe Map, CD `60s` (`PlayerPvpDuelManager`, `MartialArtsArenaManager`, `ArenaDailyStore`, `PartyTeamManager`, `PartyTeamPacketWriter`, `PvpArenaPartySmokeTest`).
16. **`feature/consignment-wheel-pass2` (Đợt C — Chợ Ký Gửi Offline, Vòng Quay May Mắn & Mật Khẩu Cấp 2)** *(Đang triển khai trên nhánh tính năng)*: `ENABLE_CONSIGNMENT = true`, `ENABLE_LUCKY_WHEEL = true`, `ENABLE_PASSWORD2 = true`: **Chợ Ký Gửi Offline (`cmd=33` Trang bị/Vật phẩm Vàng `10k..2B` & `cmd=111` Cải trang/Phụ kiện/Thú cưỡi Ngọc `1..100k`)** mở qua Mr. Satan `#25`, tối đa `10` tin/người, phí treo `8/16/24h` (`15k/30k/50k` Vàng hoặc `5/10/15` Ngọc), thu `5%` phí sàn & trả `95%` tiền bán qua Hòm thư hệ thống (hỗ trợ offline), hủy bán (`sub=2`), mua (`sub=3`), tự hoàn trả tin hết hạn qua Hòm thư, lưu atomic `Server/data/consignment/listings.json` + log `consignment_audit.log` (`ConsignmentDataStore`, `ConsignmentManager`, `ConsignmentWheelUiHelper`); **Vòng Quay May Mắn (`cmd=19`)** `16` ô phần thưởng (`10N` x1 / `180N` x20, fallback Hòm thư khi đầy túi, `LuckyWheelManager`); và **Mật Khẩu Cấp 2 (`cmd=29`)** `6` chữ số lưu SHA-256 + salt (`Server/data/password2/pass2_store.json`), mặc định khóa mỗi phiên đăng nhập mới, brute-force `5` lần khóa `60s`, bảo vệ Giao dịch / Gửi thư kèm đồ / Ký gửi / Đập đồ (`Password2Manager`, `ConsignmentWheelPass2SmokeTest`).
17. **`feature/mob-rebalance-5-regions` (Quy chuẩn Quái Gối Map 11/11 Vùng & 29 Quái Mới `#148..#176`)** *(Đã hoàn thiện 100% trên nhánh tính năng)*: Xây dựng trình nhập quái chuẩn `scripts/import_mob_sprite.py` (`730×730 → 365×365`, kiểm tra khớp byte nhị phân), nhập `29` bộ quái mới (`8` Ma Giới `#148..#155`, `8` Đội Quân Cold `#156..#163`, `5` Chiến trường Fide `#164..#168`, `1` Doanh Trại `#169 Robot bảo vệ`, `2` Sa mạc Manta `#170 Quỷ đất` & `#171 Quỷ đất mẹ`, `3` Núi đá & Karin `#172 Bulon`, `#173 Khủng long mẹ` & `#174 Thằn lằn mẹ [BAY]`, `2` Vực U Linh `#175 Kinkarn` & `#176 Quỷ chim [BAY]`; `animId 164..192`, `version_mob v92`, `version_map v134`), bổ sung biến thể `Tinh anh/Thủ lĩnh` cho `#5 Frogu` & `#129..#132`, hoàn tất quy chuẩn gối map `11/11` vùng (`53/53` map: Trái Đất `#10` thêm `#90`, Namếc `#2` kích hoạt `#5 Frogu` & trả `#2 Cymbal` về Karin, Xayda `#15` đón `#4 Khỉ giáp vàng`, TP Tương Lai `#20/#22/#21` → `#129..#132`, Ma Giới `#72..#75` → `#148..#155`, Hành tinh Cold `#54/#52/#53/#55/#56` → `#156..#163`, Chiến trường Fide `#23..#27/#71` → `#164..#168`, Doanh Trại `#39/#67/#70` bỏ `#88 Sói đỏ` & vá trùng `#73` bằng `#169`, Sa mạc Manta `#33/#29..#32` bỏ `#62/#63/#64/#66` → `#170/#171` + băng cướp `#27..#30`, Núi đá & Karin `#40..#43/#16/#19` bỏ `#10 Chuỳ gai` → `#9/#8 → #172 → #173 → #2/#12/#13` + `#174/#6` bay, Vực U Linh `#44..#48` bỏ `#67..#70/#146` → `#82..#84 → #118/#119 → #175` + `#71/#72/#176` bay) và đồng bộ nhiệm vụ `NV 4, 8, 14, 16, 19, 21, 22, 33, 34, 35` (`MobRebalanceSmokeTest`).
18. **`feature/titles-wings` (Mảng 3A — Mở 3 Ô Trang Bị Mới #9, #10, #12 & Danh hiệu BXH 30 ngày)** *(Đang triển khai trên nhánh tính năng)*: Bật `ENABLE_TITLES_WINGS = true` (giữ khóa Ô `8`, `11` & `13` `#412`), mở bảng `11` ô (`2×6` cuộn dọc ScrollPane ở `aog.java`/`amc.java`) với `8` vật phẩm khóa giao dịch bán bằng Ngọc tại Tab **`Pet & Đeo lưng`** (Shop Mr. Satan `#25`), rút `#383/#385` khỏi Shop sang thưởng Top `1–3` BXH (`Cấp độ`/`Phú hộ`, HSD `30` ngày, tự chốt hằng ngày giờ VN & `/chotbxh`, gia hạn chống spam & thu hồi hết hạn qua `RankingTitleRewardManager`), chặn item test `#201`, đồng bộ live giữa khu (`cmd=79 sub=7/8`, `cmd=92 sub=93` qua `BossEngine.java`, `cmd=52`), khóa hồi quy bằng `TitleWingEquipSmokeTest.java` & `RankingTitleRewardSmokeTest.java`.
19. **`feature/charm-shop` (Cửa Hàng Bùa chuẩn NRO `#506..#515` & Thưởng Bùa 1h miễn phí)** *(Hoàn thiện trên nhánh tính năng)*: Bật `ENABLE_CHARM_SHOP = true`, thêm `10` Bùa chuẩn NRO (`419506..419515.png`), đặt **Bà Hạt Mít `#10`** tại `5` map (`#28/#79/#8/#3/#13`, Safe Zone `>= 500px`), thưởng 1h ngẫu nhiên `#506..#512` 1 lần/ngày (giờ VN), kích hoạt trực tiếp & cộng dồn thời gian thực (`epoch millis`, trần `365d`), `Bùa Trí Tuệ` cộng thẳng tối đa `×9` chỉ cho quái thực chiến & `30%` chia Đệ tử, fix wire `cmd=61 sub=0`, giữ mở/giữ tab & hiện thời hạn Client (`CharmShopClientHelper`, `aqw.java`, `ExtendedEquipTooltipHelper`, `patch_ady_v2.py`), khóa hồi quy bằng `CharmShopSmokeTest.java`.
20. **`feature/pet-ai-nro-parity` (Chuẩn hóa AI & Chiến đấu Đệ tử theo NRO)** *(Hoàn thiện trên nhánh tính năng)*: Quy đổi khoảng cách NRO → TLR (`đi theo 130px`, `ngưỡng 175px`, `idle 115..155px`, `chống rớt mép bục` qua `PetMovementHelper.resolveSafeFollowX`); Chưởng Slot 2 đứng đất tầm `800px` (`dy <= 460px`, standoff `520px`, đáp đất khi teleport, đứng yên suốt `1.0s` CD không nhích); `Bảo vệ` (`status=2`) giữ cố định `560px/620px` kể cả khi có Bùa `#513` (`Tấn công` dùng `1300px`/`2200px`); đứng yên hoàn toàn khi Sư phụ chết (`master.hp <= 0L`); `petAutoBean` tự cho ăn Đậu khi `pet.stamina <= 0`; hỗ trợ `dodgePct` & `reflectPct` trước đòn quái (`m.hp >= 1L`, trừ `#20/#95`); đồng bộ PvP CC (`#3 TDHS`, `#42 Thôi miên` đánh thức khi trúng đòn, `#47 Trói` giải bằng `#46 Huýt sáo`/`releaseCasterTroi`, `#45 Sôcôla` sau `320ms`, tôn trọng `#16 Khiên`, khóa AI + ngắt `#37 TTNL`); đổi hồi sinh Đệ thành `60s` (`PET_REVIVE_DELAY_MS = 60_000L`, giữ `Về nhà` hồi `5% HP/KI + 25 thể lực` mỗi `5s`), khóa hồi quy qua `PetAiParitySmokeTest.java`.
21. **`feature/boss-ai-nro-parity` (Chuẩn hóa Boss AI NRO & 5 Khu)** *(Hoàn thiện trên nhánh tính năng)*: Rút gọn mỗi map chuẩn **`5` khu (`0..4`, `ZONES_PER_MAP = 5`)**, Boss spawn ngẫu nhiên trên nền đất né NPC `>= 500px` (+ fallback `#34`); phân tầng chiêu Boss qua `BossSkillTierConfig` (`TIER1_BASIC` đầu game/1v1/ĐHVT V1–2, `TIER2_MID`/`TIER2_FIDE_P3` trung cấp, `TIER3_CELL` Xên, `TIER3_BROLY` Broly, `19` chiêu cho Endgame/Doanh Trại/ĐHVT V7) kèm Global Skill CD `2.5..3.5s`; quy đổi tầm đánh TLR (`detect 1100`, `leash 1500`, `melee 115×110`, `ranged dy<=320`, `38L/42L`), teleport giữ `>= 65f`, `goToPlayerNroLocked` bỏ qua bục trời `oneWay` `1040px` (`#75`) & giữ `isFlying=true` khi không có nền; chuẩn hóa passive NRO (**Broly P1** miễn `#33` & trần `10%`, **Super Broly P2** ăn `#33` + trần `10%` + Cuồng nộ `<30%`, `#9/#12/#22` xuyên miễn/trần; **Siêu Xên `#34`** không trần `10%` + 7 Xên Con `TALK_BEFORE`/`!isWorldBoss`/rớt `bossSpecialDrops`; **APK 19/20** hút `#33` `100%` ST thực & `#22` xuyên qua); máu trắng `pkType=0` đứng im ở mọi state chờ, Doanh Trại không bay roam, tắt reset 15s trống khu, Khiên `#48` chặn CC, vá overkill TNSM / clear `damageContributorIds` / Đệ bị chặn ở Boss 1v1 & ĐHVT / `reflectDmgPct` / Tiểu đội respawn con cuối, và Client `abx.smoothStepBoss` reset `this.l` + khôi phục `gravityScale(1f)`, khóa hồi quy qua `BossAiNroParitySmokeTest.java`.
22. **`feature/pet-fusion-gear-parity` (Chuẩn hóa Đệ tử NRO & Bộ Trang Bị Đệ Tử 6 Loài `version_item v174`)** *(Hoàn thiện trên nhánh tính năng)*: Bỏ mở/đổi kỹ năng 50 Ngọc (`cmd=100 sub=1` & nút `Đổi kỹ năng`/`+` ở `aoi.java`, tự mở `Lv.1/10/25/40`, đổi chiêu Ô 2–3 qua Rồng Thần), `#43 Đẻ trứng` MobMe thật (`120..240s`, `cmd=92 sub=96`), TNSM tự đánh theo cấp & đồ Đệ (`+#513`), lưu JSON `hp/mp/stamina`, Đậu thần bỏ qua `Về nhà`, Táo xanh `#373` chỉ hồi `100%` Thể lực, cô lập đứng yên ở Boss 1v1/ĐHVT/PvP 1v1, mở Hợp thể khi `Về nhà`/hết thể lực (chặn khi chết/CC), cải trang Đệ không truyền kháng lạnh; thêm bộ trang bị riêng `6` loài (`#339..#363`, `classId 6..11`, `levelReq=1`), Shop 3 Hành tinh (`20k` Vàng) & phân tầng rớt, kích hoạt lại `5` Đá Đệ tử (`#365/#366/#368/#370/#371`) nâng bậc `6` tầng (`Lv.1→50`, `{80,60,40,20,10}%`, `{50k..2.5M}` Vàng) tại `#8 Quốc Vương Namek` bảo toàn `%` phẩm chất (`opt 127` ẩn trên Client) + `+1..+10` + sao + đá, định dạng `UiPalette` cho `opt 125/126` & bỏ lặp `Cấp độ yêu cầu: 1` (`ExtendedEquipTooltipHelper`, `amc`/`BagForgeFilterHelper`, `PetNroParitySmokeTest`, `PetGearTierSmokeTest`).
23. **`feature/nro-survival-pk-parity` (Chuẩn hóa Cây Đậu 8 Cấp, Đậu Thần `v175`, PK An Toàn & Hồi Sinh 1 Ngọc)** *(Hoàn thiện trên nhánh tính năng)*: Cây Đậu Thần `Lv.1→8` (`MagicTreeManager`, chặn thu hoạch `ready==0`, đổ `20` Túi + tràn `20` Rương, nâng cấp Vàng / `Nâng nhanh` Ngọc / `Hủy` hoàn 50% Vàng / tự lên cấp hết giờ); Đậu `#193..#200` (`version_item v175`: `200→150.000` HP/KI + `20%→100%` TL cho Chủ & Đệ, CD `5s` chung tay + Auto, Cho Đậu Bang chỉ rút từ `boxItems` & nhận vượt `20` Túi, bỏ `#273`); chặn PK cờ `2/3` tại `7` Safe Map (`#1/#3/#6/#8/#11/#13/#79`, giữ PvP Duel 1v1), CD cờ PK `60s`, chặn Cờ Đen đánh ĐHVT `#35`, chặn người thứ 3 bơm `#18` vào PvP 1v1, `#18` hồi sinh reset `isFlying=false`, Hồi sinh `1` Ngọc hồi `100%` HP/KI không hồi `stamina` + miễn thương/CC `3s` (mất khi ra chiêu) qua `SurvivalPkGuardHelper`; tắt `ENABLE_PARTY_TEAM = false` (gỡ `"Mời vào tổ đội"` ở `SocialActionPopupHelper`), thêm `ENABLE_ADMIN_COMMANDS_FOR_ALL = true` (`Server/data/admins.json`), khóa hồi quy `SurvivalPkMagicTreeSmokeTest`.
24. **`feature/nro-items-economy-parity` (Chuẩn hóa Kinh tế, Buff 10p, Bay tốn KI, Chợ Ký Gửi <= 48 KB, Rồng Thần JSON & Hòm Thư)** *(Hoàn thiện trên nhánh tính năng)*: `version_item v176` (`EconomyFlightHelper`): `4` Item Buff `10p` (`#320 Cuồng nộ +100% SĐ` không trừ HP, `#317 Bổ huyết +100% HP` không cộng dồn `#306`, `#318 Bổ khí +100% KI` không cộng dồn `#307`, `#308 Giáp Xên -50% ST` không cộng dồn `#319`); `#175 Thỏi vàng` dùng/bán Shop `1M` tính chung `20` thỏi/ngày (giờ VN); giá bán Shop Vàng `25%`, đồ rơi theo Lv + `opt 124` + `+25k/bậc +1..+10`, đồ Ngọc `500V/Ngọc` (trần `500k`), giữ `#337 = 5M` & `#338 = 1M`; bay tốn `max(15, 2% MaxKI)/s` (cạn KI tự hạ cánh, chặn bay khi `KI <= 0`, Thú cưỡi miễn KI); dọn item rỗng (`#250/#243/#244/#242/#252/#260`); Chợ Ký Gửi ưu tiên tin người xem & giới hạn `<= 60` tin / `<= 48 KB` (`ConsignmentDataStore.selectSafePacketListings`); Rồng Thần lưu bền buff `60p` & cooldown `5p` vào JSON `PlayerAccount`; Hòm Thư thu `50.000 Vàng` khi gửi kèm đồ & `getInbox` ưu tiên thư còn quà chưa nhận trong Top `50`; `DailyQuestManager.VN_ZONE` (`Asia/Ho_Chi_Minh`); khóa hồi quy `EconomyItemsParitySmokeTest`.
25. **`feature/costume-soul` (Linh Hồn Cải Trang `#176 / #458 / #457`)** *(Hoàn thiện trên nhánh tính năng)*: `ENABLE_COSTUME_SOUL = true`, `version_item v177`: Mở Ô `8` (`12` ô `2×6` `aog.java`), bán `#176/#458` (`300 Ngọc`, khóa GD) tại Tab `Đặc quyền` Mr. Satan `#25`, `#457 Đá linh hồn` (tự do) rớt World Boss `35%` / Thủ Lĩnh Lv.30+ `12%` / Doanh Trại `25%`, ghép tối đa `10` cải trang vĩnh viễn khác nhau tại Quốc Vương Namek `#8` (`n` Đá + `n×1M` Vàng, `100%`, kế thừa `10%` Half-Up `min 1`, không kháng lạnh) & gỡ trả nguyên gốc `20 Ngọc` (`CostumeSoulManager`, `asn/asm/CostumeSoulUiHelper`, `CostumeSoulSmokeTest`).
26. **`feature/bag-expansion`, `feature/mob-boss-rebalance` & `feature/item-options-diversity` (`version_item v179`)**: Mở rộng Hành trang/Rương `40 → 80` ô + Túi đậu `#244` (`99` viên, `BagExpansionManager`); cân bằng đường cong Quái `Lv.5..80` & Boss (`bossDef=Lv×30`, Authentic Broly `1,500 HP / 50 ATK` trần `10%`, ĐHVT 7 vòng, Doanh Trại scale động); và đa dạng hóa Option (`CostumeArchetypeCatalog` `85` cải trang `6` Archetype, `ItemOptionDiversityHelper` `15` opt, `4` Phụ kiện, `9` Ván bay +`opt 44`/phẳng, nội tại `7` Biểu tượng & `5` Kỹ năng Bang, `ConsumableBuffDiversityHelper` Thức ăn `#224..#227` & Buff Cấp 2 `#306/#307/#319`, giữ **4 món chính sạch không random opt phụ** & **Potara `#374` `1.0×/1.2×` không cộng thêm thưởng**, `ItemOptionsDiversitySmokeTest`).
