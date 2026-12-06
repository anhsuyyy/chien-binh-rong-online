# GDD & HƯỚNG DẪN KIẾN TRÚC KỸ THUẬT — CHIẾN BINH RỒNG ONLINE (TLR)

> [!IMPORTANT]
> **ĐỊNH TUYẾN NHANH CHO AI AGENT**:
> - Hãy đọc [AGENTS.md](AGENTS.md) trước và **chỉ kích hoạt đúng Skill chuyên biệt trong `.agent/skills/tlr-*/SKILL.md`** cho mảng bạn đang làm để tiết kiệm ngữ cảnh; bản đồ cấu trúc kho nằm tại [docs/architecture/repo-map.md](docs/architecture/repo-map.md).
> - **Phiên bản thiết kế**: Kiến trúc Làm Lại Từ Đầu (Clean Rebuild V2 — `2026-12-06`) · PC Windows (`.exe` / Java) & Android (`.apk`) · Server `Java 11` · Client `LibGDX Java 8` · Web Studio `:18888`.
> - File `GDD.md` này là tài liệu thiết kế tổng thể của dự án. Chỉ đọc phần liên quan và cập nhật lại khi thay đổi cơ chế / chỉ số / lộ trình thiết kế.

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

## Chương 2. Hệ Thống 71 Bản Đồ Gốc, Cổng Kết Nối & Quy Hoạch NPC (`#1 → #71`)

### 2.1. Chi tiết Cổng Kết Nối `71` Bản Đồ Gốc (`Lv.1 → Lv.80 MAX`)
- **Hành Tinh Trái Đất (`Lv.1 → Lv.60`)**:
  - **Trục chính tân thủ**: `#6 Núi Paozu` (Nhà) → `#7 Thung lũng Aru` → `#8 Làng Aru` *(Trạm tàu, ĐHVT `#35`)* → `#9 Thác nước Naoki` → `#10 Sông Naoki` → `#28 Đảo Kame`.
  - **Nhánh Thành phố (`Lv.31–42`)**: `#9 Thác nước Naoki` → `#20 Thành phố phía tây` → `#22 Thành phố Satan` → `#21 Thành phố phía đông`.
  - **Nhánh Sa mạc Manta (`Lv.36–51`)**: `#8 Làng Aru` → `#33 Thung lũng cát` → `#29 Sa mạc quỷ` → `#30 Thị trấn Manta` → `#31 Ốc đảo` → `#32 Làng cát`.
  - **Nhánh Núi đá & Karin (`Lv.12–42`)**: `#9 Thác nước Naoki` → `#40 Núi đá` → `#41 Thung lũng đá` → `#42 Cao nguyên đá` → `#43 Đông Karin` → `#16 Thánh địa Karin` *(→ `#17 Tháp Karin` → `#18 Thần điện`)* → `#19 Rừng Karin` *(Lính canh mở Phó bản Doanh Trại `#38..#70`)*.
  - **Nhánh Vực U Linh (`Lv.48–60`)**: `#43 Đông Karin` → `#44 Vách núi đen` → `#45 Thung lũng sương mù` → `#46 Bờ vực sương mù` → `#47 Vực u linh` → `#48 Dòng sông chết`.
- **Hành Tinh Namếc & Chiến Trường Fide (`Lv.1 → Lv.30`)**:
  - **Khởi đầu (`Lv.1–15`)**: `#1 Núi Moori` (Nhà) → `#2 Thị trấn Neiru` → `#3 Làng Neiru` *(Trạm tàu)* → `#4 Đảo Guru` → `#5 Nam Guru`.
  - **Chiến trường Fide (`Lv.16–30`)**: `#2 Thị trấn Neiru` → `#23 Cao nguyên Nazin` → `#24 Đỉnh núi mờ sương` → `#25 Dốc ba tầng` → `#26 Núi Maima` → `#27 Thung lũng Namek` *(Bàn thờ Porunga)* → `#71 Chiến trường Namek`.
- **Hành Tinh Xayda (`Lv.1 → Lv.15`)**:
  - **Khởi đầu**: `#11 Núi Savah` (Nhà) → `#12 Cao nguyên Savah` → `#13 Làng Kakarot` *(Trạm tàu, Bardock đi Kanassa, Vua Vegeta đi Vampa)* → `#14 Thảo nguyên Zita` → `#15 Đồng bằng Zita`.
- **Các Vùng Ngoài Hành Tinh & Phó Bản (`Lv.50 → Lv.80`)**:
  - **Phó bản Doanh Trại Độc Nhãn (`Lv.50–60`, 7 phòng)**: `#38 → #39 → #68 → #67 → #66 → #69 → #70` *(vào từ Lính canh `#35` tại `#19 Rừng Karin`; 5 Boss giữ tầng 101-pose: Silver `#194`, Blue `#148`, Murasaki `#191`, Violet `#149`, Buyon `#193` — mở qua `feature/doanh-trai`)*.
  - **Vùng Tuyết / Hành tinh Cold (`Lv.55–65`, 5 map)**: `#54 Làng Jingle` → `#52 Núi băng` → `#53 Rừng băng` → `#55 Cánh đồng tuyết` → `#56 Dòng sông băng` *(Debuff lạnh `-50% HP/SD` nếu chưa mặc Cải trang chống lạnh — mở khi `STRICT_4_EQUIP_SLOTS = false`)*.
  - **Endgame Kanassa (`Lv.66–72`, 3 map + Kugan)**: `#49 → #50 → #51 → #57 → #58 → #59` *(qua Bardock `#31` tại `#13`)*.
  - **Endgame Vampa (`Lv.73–80`, 6 map)**: `#60 → #61 → #62 → #63 → #64 → #65` *(qua Vua Vegeta `#9` tại `#13`)*.

### 2.2. Di chuyển & Phương tiện
- **Waypoint biên bản đồ**: Chạm mép tự động chuyển map mượt không cần bấm phím.
- **Waypoint nội vùng** (Cửa nhà, Tháp Karin, Thần Điện...): Đứng trong vùng sáng và nhấn `Enter` / chạm cổng để vào.
- **Tàu vũ trụ & Capsule**:
  - `3` Trạm tàu (`#11 Dr. Brief`, `#12 Trưởng lão Neiru`, `#13 Ginger`): Di chuyển qua lại giữa `3` hành tinh khởi đầu và Hành tinh Cold (`#54`).
  - Vật phẩm hỗ trợ: Phi thuyền hành tinh (`#189, #190, #191`), Chiến thuyền Tenis (`#192`), Viên Capsule (`#224` — ghi nhớ bản đồ trước khi bay để quay lại nhanh).

### 2.3. Quy hoạch NPC chuẩn V2
- **Rương đồ (`#23`)**: Chỉ đặt duy nhất tại **3 Map Nhà** (`#6 Núi Paozu`, `#1 Núi Moori`, `#11 Núi Savah`).
- **Cây Đậu thần (`#20, #21, #22`)**: Thu hoạch Đậu thần Senzu định kỳ tại sân nhà.
- **Đảo Kame (`#28`) — Trung tâm giao thương & rèn đúc Trái Đất**:
  - **Quy Lão Kame (`#17`)**: Hướng dẫn & hồi phục.
  - **Bà Hạt Mít (`#10`)**: Cường hóa trang bị (`+1 → +10`), Khảm/Tháo Đá Ngũ Sắc (`5` ô), Ghép Đá Ngũ Sắc (`2 đá 50%` / `3 đá 100%`), Ghép Đá Cực Quang (`10 → 1`) và Cửa hàng Bảo vệ & Gỡ đá (`#239, #448`).
  - **Mr. Satan (`#25`)**: Cửa hàng bán **3 cấp Giáp Luyện Tập (`#219, #221, #220`)**, trang bị theo hệ và vật phẩm hỗ trợ.
- **Đảo Guru (`#4`) — Thánh địa Namếc**:
  - **Quốc Vương Namek (`#8`)**: Khai phá giới hạn Level (`50 → 60 → 70 → 80 MAX`), **Linh Hồn Hóa (`1 → 5 sao`)**, **Ép 7 Linh Hồn Rồng (`#103..#109`)** và **Hồi phục HP & MP**. *(Không mở shop bán Linh Hồn — Linh Hồn chỉ rớt khi săn Boss).*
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

### 3.2. Công thức 5 Chỉ Số gốc (Áp Dụng Chung Sư Phụ & Đệ Tử — `StatPointManager`)
- Nhân vật khởi đầu ở **`Lv.1`** với `1` điểm tự động ở mỗi chỉ số và **`10` điểm tiềm năng tự do**.
- Mỗi khi tăng **`+1 Level`**:
  1. Tự động cộng **`+1 điểm`** vào **cả 5 chỉ số gốc** (`HP`, `KI`, `Sức đánh`, **`Giáp`**, `Chí mạng`).
  2. Nhận thêm **`+10 điểm tự do`** để người chơi tự phân bổ (Tổng cộng ở `Lv.80` có **`800` điểm tự do**).
- **Quy đổi mỗi `1` điểm chỉ số**:
  - **HP**: `+400 HP` · **KI**: `+400 KI` · **Sức đánh**: `+20 SD` · **`Giáp`**: `+2 Giáp` *(trừ thẳng sát thương vật lý/chưởng nhận vào)* · **Chí mạng**: `+0.1% Tỉ lệ chí mạng` *(Sát thương chí mạng cơ bản = `200%`, cộng thêm từ Đá Cam)*.
- **Quy chuẩn chống lạm phát `%` & Đồng bộ Cải trang**:
  - Cải trang giới hạn **`+20% → +30%`**; Biến Hình giảm trần gọn (`+10% → +30%`); Hợp thể tính riêng chỉ số Sư phụ & Đệ tử rồi mới cộng gộp (không nhân chéo `%`).
  - **Kích thước Đệ tử & Cải trang**: Đệ tử **không mặc Cải trang** hiển thị ở **dạng Chibi (nhỏ)**; khi **mặc Cải trang (`type == 6`)** hiển thị **đúng 100% kích thước chuẩn của Cải trang (1:1 như Sư phụ)**.
- Hỗ trợ **Tẩy điểm tiềm năng** (`#235`) hoàn trả chính xác `100%` toàn bộ điểm tự do đã cộng ở cả `5` dòng.

| Mốc Level | Tổng Sức Mạnh | Điểm Tự Do | Tự Tăng (5 Chỉ Số) | Build **Full SD** | Build **Full HP** | HP Quái chuẩn |
| :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| **Lv.15** | `10 Triệu` | `150` | `6k HP · 6k KI · 300 SD · 30 Giáp · 1.5% CM` | `6k HP · 3,300 SD` | `66k HP · 300 SD` | `300 → 4,500` |
| **Lv.30** | `300 Triệu` | `300` | `12k HP · 12k KI · 600 SD · 60 Giáp · 3.0% CM` | `12k HP · 6,600 SD` | `132k HP · 600 SD` | `5,500 → 20,000` |
| **Lv.50** | `15 Tỷ` | `500` | `20k HP · 20k KI · 1,000 SD · 100 Giáp · 5.0% CM` | `20k HP · 11,000 SD` | `220k HP · 1,000 SD` | `23,000 → 75,000` |
| **Lv.65** | `38 Tỷ` | `650` | `26k HP · 26k KI · 1,300 SD · 130 Giáp · 6.5% CM` | `26k HP · 14,300 SD` | `286k HP · 1,300 SD` | `85,000 → 200,000` |
| **Lv.80 MAX** | `80 Tỷ` | `800` | `32k HP · 32k KI · 1,600 SD · 160 Giáp · 8.0% CM` | `32k HP · 17,600 SD` | `352k HP · 1,600 SD` | `220,000 → 500,000` |

### 3.3. Mở Giới Hạn Level (`50 → 60 → 70 → 80 MAX`)
Thực hiện tại **Quốc Vương Namek (`#8` — `#4 Đảo Guru`)** với `2` lựa chọn song song:

| Mốc khai phá | Mở thường (Miễn phí — đếm ngược khi Online, thoát game tạm dừng, icon `#300800`) | Mở nhanh (Hoàn tất tức thì) |
| :---: | :---: | :---: |
| **`Lv.50 → Lv.60`** | `5 giờ` online | `100 Ngọc xanh` |
| **`Lv.60 → Lv.70`** | `6 giờ` online | `150 Ngọc xanh` |
| **`Lv.70 → Lv.80 (MAX)`** | `7 giờ` online | `200 Ngọc xanh` |

---

## Chương 4. Hệ Thống 28 Kỹ Năng, Luật Chênh Lệch Level (`ΔLv ±5`) & Phân Hạng Quái

### 4.1. Tách biệt tuyệt đối 28 Kỹ năng Nhân Vật (`ID 1..28`) & 19 Kỹ năng Boss (`boss1..boss19`)
- **28 Kỹ năng Nhân Vật**: `{1, 38, 39, 40, 44, 33, 34, 35, 41, 42, 43, 45, 46, 47, 3, 4, 7, 9, 12, 16, 18, 22, 28, 29, 30, 31, 32, 37}` *(đã xóa vĩnh viễn `#24 Hoá Khổng Lồ` & `#27 Bước Sóng Tức Thời`; chia riêng Trái Đất `EarthSkillExecutor`, Namếc `NamekSkillExecutor`, Xayda & Chung `XaydaSkillExecutor`, Đòn đánh thường & 3 Chưởng V2 `#33/#34/#35` `BasicAttackBeamSkills` tầm cố định `500px`; `#22 Makankosappo` tính `200%→500% KI` tầm `440px`; Biến hình `#28..32` giới hạn trần gọn `+10%→+30%`; `#43 Đẻ trứng` nảy nở MobMe; `#47 Trói` giữ dây khi dùng `#37/#46`; `#16 Khiên NL` nhận `-1` dame và vỡ khi `> 1.5× MaxHP`)*. Học/nâng cấp bằng `#207 Sách kỹ năng` (chỉ kiểm tra `Sức mạnh`, không trừ điểm tự do).
- **19 Kỹ năng Độc quyền của Boss (`boss1 → boss19`, 1 cấp duy nhất)**: Cô lập hoàn toàn trong `BossAiManager` — `boss1` (`#36 Đánh thường Boss`, `100%`, CD `0.5s`, tầm `≤ 74px`), `boss2..17`, `boss18` (`#48 Khiên NL Boss`, `10s`, CD `60–180s`), `boss19` (`#49 Choáng Boss`, `5s`, CD `30–100s`), cấu hình qua Web Studio (`:18888`).

### 4.2. Luật Chênh lệch Cấp độ (`ΔLv = mobLv - playerLv`) & Đường cong Quái
| Trường hợp | Điều kiện | EXP & Tiềm năng nhận được | Sát thương quái gây lên người chơi | Mục đích thiết kế |
| :--- | :---: | :---: | :---: | :--- |
| **Đúng cấp** | `\|mobLv - playerLv\| ≤ 5` | **100%** | **100%** (bình thường) | Vùng farm tối ưu, mượt mà |
| **Quái quá yếu** | `playerLv - mobLv > 5` | **50%** *(giảm một nửa)* | **100%** | Chống đứng map tân thủ cày vượt cấp |
| **Quái vượt cấp** | `mobLv - playerLv > 5` | **125%** *(tăng +25%)* | **200%** *(gấp đôi sát thương)* | High risk / high reward — ép nâng trang bị & Tiềm năng |

- **HP Quái chuẩn (`WorldConfig.computeStandardMobHp`)**: `Lv.1–15` (`300 → 4,500`) | `Lv.16–30` (`5.5k → 20k`) | `Lv.31–50` (`23k → 75k`) | `Lv.51–65` (`85k → 200k`) | `Lv.66–80` (`220k → 500k`).
- **Tốc độ nổ Tiềm năng / Sức mạnh (`GameWorld.computeNroHitTiemNang`)**: `Sát_thương_thực × 1.2` (`≈ HP_quái × 1.2` mỗi con quái tiêu diệt, cộng thêm `bonusExpGoldPct` từ `#103 Linh hồn luyện tập` và điều chỉnh theo luật `ΔLv ±5`).
- **Phân hạng Quái trên bản đồ**:
  - **Quái Thường** (`variantId = 0`) · **Quái Tinh Anh** (`variantId = 1`: máu/công cao hơn, `×3` Vàng, `×2` tỷ lệ rớt nguyên liệu, hào quang `ahp`) · **Quái Thủ Lĩnh** (`variantId = 2`: `×6` Vàng, `×3` tỷ lệ rớt nguyên liệu, cơ hội rớt Ngọc xanh `#174`).

---

## Chương 5. Hệ Thống Trang Bị 8 Ô, Tự Do Giao Dịch, Đập Đồ & Giáp Luyện Tập NRO

### 5.1. Tám Ô Trang Bị Nhân Vật (`4 × 2`) & Nguyên Tắc Không Khóa Đồ
1. **Bố cục `8` ô trang bị nhân vật (`0 → 7`, `FeatureFlags.ACTIVE_EQUIP_SLOTS = 8`)** xếp cân đối `4 hàng × 2 cột`:
   - **`#0 Áo`** (`type = 1`): `+HP`, `+Giáp`
   - **`#1 Quần`** (`type = 2`): `+HP`, `+Hồi phục`
   - **`#2 Găng`** (`type = 3`): `+Sức đánh`, `+% Chí mạng`
   - **`#3 Giày`** (`type = 4`): `+KI`, `+Né đòn`
   - **`#4 Cải trang`** (`type = 6`): Ngoại hình & `+% HP/KI/SĐ` (trần tối đa `+30%`)
   - **`#5 Phụ kiện`** (`type = 5`): Đeo lưng / Phụ kiện chiến đấu
   - **`#6 Thú cưỡi`** (`type = 17`): Tăng tốc độ di chuyển & bay
   - **`#7 Giáp LT`** (`type = 27`): **Giáp Luyện Tập chuẩn NRO** *(không áp dụng Cường hóa `+1..+10` và không khảm Đá Ngũ Sắc; cho phép Linh Hồn Hóa `1-5 sao` & Ép Linh Hồn Rồng)*.
   *(Lưu ý: `FeatureFlags.STRICT_4_EQUIP_SLOTS = true` vẫn giữ cửa hàng NPC thường ở 2 tab cơ bản, tạm tắt debuff lạnh Cold và giữ Đệ tử ở 4 ô cho tới khi mở các nhánh `feature/extended-equips` & `feature/pet-fusion`.)*
2. **Không có cơ chế Khóa đồ (`No Item Lock`) & Hộp thoại Xác nhận Đập đồ**:
   - Xóa bỏ hoàn toàn nút/trạng thái `Khóa đồ` (`locked` luôn `false`) trên toàn bộ vật phẩm. Mọi trang bị, đá khảm, nguyên liệu và vật phẩm nằm trong danh mục cho phép đều **tự do giao dịch** giữa người chơi.
   - Mọi thao tác Cường hóa, Linh Hồn Hóa, Ép Linh Hồn Rồng, Khảm/Tháo Đá và Ghép Đá đều bắt buộc bật **hộp thoại xác nhận (`ato`)** trước khi thực hiện.

### 5.2. Cường Hóa Trang Bị Lãi Kép `+10%` (`+1 → +10`, `cmd=46` — Bà Hạt Mít `#10`)
- **Phạm vi**: Chỉ áp dụng cho **4 món chiến đấu chính** (`Áo, Quần, Găng, Giày`).
- **Màu viền & Hào quang riêng biệt (Không vẽ số `+N` trên ô vật phẩm)**:
  - Ô vật phẩm không hiện chữ `+N` ở góc trên mà phân biệt trực tiếp qua **màu khung viền (cứ `2` cấp đổi `1` màu mới: `+1/+2` Vàng → `+3/+4` Xanh lá → `+5/+6` Xanh lam → `+7/+8` Đỏ/Hồng → `+9/+10` Tím)** cùng `10` bậc hào quang và thông tin popup khi bấm xem (`[+1]..[+10]` qua `opt 40`).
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

### 5.3. Khảm & Ghép 5 Loại Đá Ngũ Sắc (`cmd=11, 43, 68` — Bà Hạt Mít `#10`)
1. **Khảm & Tháo Đá Ngũ Sắc (`cmd=11`)**:
   - Chỉ áp dụng cho **4 món chính** (`Áo, Quần, Găng, Giày`).
   - Toàn bộ **5 ô đá mở sẵn miễn phí** (không cần đục sao), tối đa **1 viên cho mỗi màu**:
     - **Đá Đỏ (`#145 → #151` / `#368`)**: `+1,500 / 3,500 / 6,500 / 10,000 / 14,000 / 19,000 / 25,000 HP`
     - **Đá Xanh Dương (`#124 → #130` / `#366`)**: `+1,500 / 3,500 / 6,500 / 10,000 / 14,000 / 19,000 / 25,000 KI`
     - **Đá Vàng (`#131 → #137` / `#365`)**: `+100 / 250 / 450 / 700 / 950 / 1,200 / 1,500 Sức đánh`
     - **Đá Cam (`#138 → #144` / `#371`)**: `+0.5% / 1.0% / 1.5% / 2.2% / 3.0% / 3.8% / 4.5% Sát thương chí mạng`
     - **Đá Xanh Lá (`#117 → #123` / `#370`)**: `+0.2% / 0.4% / 0.7% / 1.0% / 1.3% / 1.6% / 2.0% Tỉ lệ chí mạng`
   - Bấm vào viên đá đã khảm để tháo nguyên vẹn về túi bằng `1 × #448 Bùa gỡ đá khảm`.
2. **Ghép Đá Ngũ Sắc (`cmd=43`) — Hai Chế Độ Cược & Chắc Chắn**:
   - **`Ghép 2 đá (50%)`**: Tiêu hao `2` viên cùng màu cùng cấp — tỷ lệ thành công **`50%`**, thất bại **mất cả `2` viên**.
   - **`Ghép 3 đá (100%)`**: Tiêu hao `3` viên cùng màu cùng cấp — tỷ lệ thành công **`100%`** chắc chắn lên cấp kế.
   - **Chi phí Vàng tăng dần theo cấp đá đầu vào**: `Cấp 1 → 2`: **`100,000`** · `Cấp 2 → 3`: **`250,000`** · `Cấp 3 → 4`: **`500,000`** · `Cấp 4 → 5`: **`1,000,000`** · `Cấp 5 → 6`: **`2,500,000`** · `Cấp 6 → 7`: **`5,000,000`** Vàng.
3. **Ghép Đá Cực Quang (`cmd=68`)**:
   - `10 × #101 Mảnh đá cực quang xanh + 200,000 Vàng` → `1 × #102 Đá cực quang xanh` (Tỷ lệ `100%`, có nút ghép nhanh toàn bộ).

### 5.4. Linh Hồn Hóa (`1 → 5 Sao`) & Ép 7 Linh Hồn Rồng (`cmd=103, 1` — Quốc Vương Namek `#8`)
- **Phạm vi**: Áp dụng cho cả **4 món chính (`Áo, Quần, Găng, Giày`) VÀ Giáp Luyện Tập (`#219, #221, #220`)**.
- **Tách biệt giao diện Sao Linh Hồn với Viền Cấp Đồ**:
  - Linh Hồn Hóa **không làm đổi màu khung viền ô trang bị** (màu khung viền chỉ dành riêng cho cấp Cường hóa `+1..+10`).
  - Trong popup thông tin trang bị (`atq$d.class` vá trong `patch_ady_v2.py`), `1 → 5 sao` đổi màu icon sao tăng dần tương ứng với `5` bậc màu cấp đồ: **`1 sao` Vàng → `2 sao` Xanh lá → `3 sao` Xanh lam → `4 sao` Đỏ/Hồng → `5 sao` Tím**.
- **Linh Hồn Hóa (`1 → 5 sao`, `cmd=103`)**:
  - Dùng Vàng để mở từng sao (`1 sao = 1 lỗ Linh Hồn`, tối đa `5 sao`): `1 sao`: `500,000` (`80%`) · `2 sao`: `1,500,000` (`50%`) · `3 sao`: `4,000,000` (`25%`) · `4 sao`: `10,000,000` (`10%`) · `5 sao`: `25,000,000` (`5%`).
  - **Khi lên thành công `4 sao` hoặc `5 sao` sẽ phát thông báo kênh Thế giới**: `"[Nhân vật] đã linh hồn hóa thành công [Trang bị] lên 4(5) sao, mọi người đều ngưỡng mộ!"`.
- **Ép 7 Linh Hồn Rồng (`cmd=1`) & Hiển thị Popup gọn (`agh.d()`)**:
  - Tỷ lệ **`100%`**, gắn cố định vĩnh viễn, **cho phép ép trùng nhiều viên cùng loại trên 1 trang bị**.
  - Trên popup trang bị hiển thị gọn mục **`Linh hồn rồng đã ép:`** kèm tổng `%` chỉ số ngay bên dưới:
    - `#103`: `+5% Tiềm năng sức mạnh & Vàng rơi từ quái`
    - `#104`: `+5% HP tối đa`
    - `#105`: `+5% KI tối đa`
    - `#106`: `+5% Hút HP & KI khi gây sát thương`
    - `#107`: `+2% Né đòn`
    - `#108`: `+5% Phản sát thương`
    - `#109`: `+3% Sức đánh`

### 5.5. Giáp Luyện Tập Chuẩn NRO (`Tối Đa 1,000 Phút` — Mr. Satan `#25`)
| Mã Item | Tên vật phẩm | Giá bán tại Mr. Satan (`#25`) | Hiệu ứng khi ĐANG MẶC (`bodyItems[7]`) | Hiệu ứng khi THÁO CẤT TÚI (`phút > 0`) |
| :---: | :--- | :---: | :---: | :---: |
| **`#219`** | **Tạ đeo tay** | `500,000` Vàng | Giảm `-10%` Sức đánh (`+1p` / phút online) | Tăng **`+10%`** Sức đánh (`-1p` / phút online) |
| **`#221`** | **Mai rùa** | `2,500,000` Vàng | Giảm `-20%` Sức đánh (`+1p` / phút online) | Tăng **`+20%`** Sức đánh (`-1p` / phút online) |
| **`#220`** | **Giáp luyện tập** | `10,000,000` Vàng | Giảm `-30%` Sức đánh (`+1p` / phút online) | Tăng **`+30%`** Sức đánh (`-1p` / phút online) |

- Hiển thị trực tiếp trên dòng thông tin vật phẩm trong Hành trang: `Thời gian hiệu lực: # phút` (`opt 38`). **Không hiển thị icon dưới thanh HUD**; thoát game tự động đóng băng thời gian.
- **Khi ĐANG MẶC trên người (`bodyItems[7]`)**: chịu phạt `-10%/-20%/-30%` SĐ, mỗi phút online `+1 phút` (trần **`1,000 phút`**), **kích hoạt đầy đủ các dòng Linh Hồn Rồng đã ép trên Giáp luyện tập** (VD: mặc `#220` `-30%` có ép `5 × #109` `+15%` → còn `-15% SĐ`).
- **Khi THÁO RA CẤT HÀNH TRANG (`bodyItems[7] == null`)**: chọn `1` chiếc cấp cao nhất đang có `phút > 0` để cộng **`+10%/+20%/+30%` SĐ** (`-1p`/phút online, về `0` tự ngắt). **Tuyệt đối KHÔNG kích hoạt dòng Linh Hồn Rồng ép trên Giáp luyện tập khi đang để trong túi**.

### 5.6. Bảng Tỷ Lệ Rơi Nguyên Liệu, Quy Hoạch Cửa Hàng & Chặn Đá Rác
| Nguồn rơi | `#101 Mảnh đá cực quang` | `#102 Đá cực quang xanh` | `Đá Ngũ Sắc` (`5` màu) | `7 Linh Hồn Rồng` (`#103..#109`) |
| :--- | :---: | :---: | :---: | :---: |
| **Quái Thường** (`×1`) | **`30%`** | **`15%`** | **`10%`** | `0%` |
| **Quái Tinh Anh** (`×2`) | **`60%`** | **`30%`** | **`20%`** | `0%` |
| **Quái Thủ Lĩnh** (`×3`) | **`90%`** | **`45%`** | **`30%`** | `0%` |
| **Boss Thế Giới** | — | **`100%`** (`2` viên) | — | **`25%`** (`1` viên ngẫu nhiên) |

- **Phân phối cấp độ viên Đá Ngũ Sắc khi rớt từ quái**: **Cấp 1**: **`70%`** · **Cấp 2**: **`17%`** · **Cấp 3**: **`10%`** · **Cấp 4**: **`3%`** *(Cấp 5 → 7 ghép tại Bà Hạt Mít)*.
- **Chống lạm phát Cửa hàng & Xóa đá rác**:
  - Cửa hàng **Bà Hạt Mít (`#10`)**: Chỉ bán `#448 Bùa gỡ đá khảm` (`500,000` Vàng) và `#239 Đá bảo vệ` (`3,000,000` Vàng). **Quốc Vương Namek (`#8`)**: Không bán Linh Hồn Rồng.
  - **Cấm đưa lại đá thừa đã loại bỏ**: `#110..#116`, `#163..#169`, `#214..#215`, `#218`, `#278`, `#364`, `#367`, `#369`, `#437`, `#457` (tự động quy đổi sang đá chuẩn qua `ForgeConfig.convertDeprecatedForgeItemId`).

---

## Chương 6. Đặc Tả Các Phân Hệ Tạm Khóa Chờ Mở Trên Nhánh `feature/*` Riêng

### 6.1. Lộ trình Các Nhánh Tính Năng Mở Tiếp Theo
1. **`feature/forge-system`** *(Đã hoàn thiện & gộp)*: Hệ thống Đập đồ Lãi kép `+10%` (`+1..+10`), `8` ô trang bị, Không khóa đồ, Đá Ngũ Sắc `2/3` viên, Linh Hồn Rồng & Giáp Luyện Tập NRO `1,000` phút (`ENABLE_FORGE = true`, `ACTIVE_EQUIP_SLOTS = 8`).
2. **`feature/world-bosses`**: Hệ thống Boss Thế Giới đa Phase, biến hình nối tiếp, Tiểu đội Sát thủ / Ginyu & săn Linh Hồn Rồng (`ENABLE_WORLD_BOSSES`).
3. **`feature/doanh-trai`**: Phó bản Doanh Trại Độc Nhãn `7` phòng liên hoàn giới hạn `30` phút (`ENABLE_DOANH_TRAI`).
4. **`feature/pet-fusion`**: Hệ thống Đệ tử chiến đấu (`Thường` / `Ưu Tú`), tự động cộng `5` chỉ số & Hợp thể Lưỡng Long Nhất Thể / Bông tai Potara (`ENABLE_PETS`).
5. **`feature/extended-equips`**: Mở bán Cải trang chống lạnh Hành tinh Cold (trần chỉ số `+20% → +30%`), Ván bay, Thú cưỡi & Danh hiệu (`STRICT_4_EQUIP_SLOTS = false`).
6. **`feature/story-quests`**: Chuỗi Nhiệm vụ chính tuyến dẫn dắt tân thủ & `5` Nhiệm vụ hàng ngày (`ENABLE_STORY_QUESTS`).
7. **`feature/shenron` & `feature/clan`**: Triệu hồi Rồng Thần ước Ngọc Rồng `1–7` sao, Giao dịch người chơi & Bang hội.

### 6.2. Đặc tả Boss Thế Giới, Phó bản Doanh Trại & Hành Tinh Cold (`ENABLE_WORLD_BOSSES` / `ENABLE_DOANH_TRAI`)
- **Quy chuẩn chung cho MỌI Boss (`BossAiManager`)**:
  - **Không hào quang cố định (`ssjLevel = 0`)**; tắt thanh máu đỏ trên đầu (`yf.java`); thanh máu ngang Boss rộng `760px` kèm nhãn `[BOSS]` (`anr.java`); khi chọn NPC/Boss máu trắng (`pkType=0`), phím `1..7` (`ann`) / đánh (`ang`/`aeq`) không tự chạy tới; chỉ chuyển Focus (`ant.java`) khi mục tiêu rời khỏi màn hình camera.
  - **Mở màn & Hồi sinh**: Thông báo Thế giới **đúng 1 lần**; nói chuyện `5s` (`pkType=0` tên trắng) rồi chiến đấu (`pkType=3` tên đỏ); tự reset sau `15 phút` không nhận sát thương; hồi sinh sau `15 phút` khi chết.
  - **Dịch chuyển tức thời CD `5s`, khóa tầm đấm `≤ 74×70px`, tuần tra toàn bản đồ (`10–15s`)** sau khi người chơi thoát quá `680px` (phát hiện `520px`, tốc chạy `38` / bay `42`, vượt vách đá theo `hasSolidObstacleBetween`).
- **Boss Đa Phase & 10 Cơ chế Đặc biệt (`WorldBossSpec` trên Web Studio)**:
  - **Fide Đại Đế (`#71`)**: Cấp 1 (`#134`) → Cấp 2 (`#135`) → Cấp 3 (`#129`).
  - **Xên Bọ Hung (`#47`, `#48`)**: Sơ Sinh → Bán Hoàn Thiện → Hoàn Thiện; **Xên Hoàn Thiện + 7 Xên Con** (`≤ 50% HP`, `50%` tỉ lệ kích hoạt `STATE_CELL_WAIT_JR`).
  - **Cooler (`#56`)**: Thường (`#176`) → Hoàn Thiện (`#177`).
  - **Broly (`#60..#62`)**: Broly (`#128`) → Super Broly (`#127`) *(thu phục Đệ tử thường)*.
  - **Broly Vampa (`#63`)**: Broly Vampa (`#178`) → Super Broly Vampa (`#180`) → Broly Huyền Thoại Vampa (`#127`) *(rơi `#337 Đệ tử ưu tú` & `#374 Bông tai Potara`)*.
  - **10 Nội tại Đặc biệt**: `immuneBeam`, `absorbBeamPct`, `maxDmgPctHp`, `fixedDmgTaken`, `drainHpPct`, `immuneCc`, `reflectDmgPct`, `berserkHpPct`, `burnKiPct`, `regenIdlePct`. Khi qua Phase mới vào `STATE_PHASE_TALK` (`3s`, `pkType=0`), rơi đồ từng Phase ngay.
- **Doanh Trại Độc Nhãn (`#38 → #39 → #68 → #67 → #66 → #69 → #70`)**: 5 Boss 101-pose (Silver `#194`, Blue `#148`, Murasaki `#191`, Violet `#149`, Buyon `#193`), khóa cửa từng tầng.
- **Hành Tinh Cold (`#54 → #52 → #53 → #55 → #56`)**: Debuff `-50% MaxHP & SĐ` nếu chưa mặc Cải trang chống lạnh (kích hoạt khi `STRICT_4_EQUIP_SLOTS = false`).

### 6.3. Đặc tả Hệ Thống Đệ Tử & Hợp Thể (`ENABLE_PETS`, `PetManager.java`)
- **Đệ tử thường (`+100%` Hợp thể)**: `#181 Uub` (`15225`), `#182 Kagyu` (`15224`), `#183 Tarble` (`15221`) — tỉ lệ chibi `0.6f`, `playerId = -master.playerId`.
- **Đệ tử Ưu Tú (`+120%` Hợp thể)**: `#184 Pan` (`15222`), `#185 Kyabe` (`15223`), `#186 Seeker` (`15226`) — dùng `#337` khi Đệ tử hiện tại `Lv.10+`.
- **Kỹ năng & AI (`Pet.java` NRO)**: 4 ô mở theo `Lv.1 / 10 / 25 / 40` chia đều `1/3` mỗi chiêu (`Ô 2` Chưởng `#33/#34/#35` CD cố định `1.0s` tầm `500px`), tự phân bổ 5 chỉ số (`autoSpendPetPotential`), `Đi theo / Tấn công (1000px) / Bảo vệ (300px) / Về nhà`, nổi giận trả thù khi Sư phụ bị PK/Boss đánh, Boss đánh & làm choáng Đệ tử bình thường.
- **2 Hợp thể loại trừ lẫn nhau**:
  1. **Lưỡng Long Nhất Thể (`fusionType = 1`, `10 phút`, hồi chiêu `10 phút`)**: Icon `#15848`, VFX `zo` (`15637..15646`), 2 dạng (`#190` Namếc / `#192` Gogeta).
  2. **Bông tai Potara (`#374`, `fusionType = 2`, vĩnh viễn)**: Icon `#15849`, VFX `zp` (`15647..15656`), 5 dạng (`#244` Goku, `#243` Vegeta, `#188` Piccolo, `#246` Gohan, `#189` Trunks).

### 6.4. Chuỗi 46 Nhiệm Vụ Chính Tuyến (`ENABLE_STORY_QUESTS`, `QuestManager.java`)
- **Chương 1 (`Lv.1–15`, 10 NV)**: NV 1 (5 Người rơm) → NV 2 (Đậu thần) → NV 3 (30 quái map đầu) → NV 4 (Nâng chiêu Cấp 2) → NV 5 (60 quái `#9/#4/#14`) → NV 6 (100 quái `#10/#5/#15`) → NV 7 (Làm quen Đập đồ Baba `#10`) → NV 8 (Phó bản Doanh Trại `#38..#70`) → NV 9 (Tháp Karin & Thần Điện `#16..#18`) → NV 10 (`Lv.15` mở Trạm tàu).
- **Chương 2 (`Lv.16–30`, Chiến trường Fide `#23..#27, #71`)**: Quái từng map xen kẽ Boss Kuku/Kiwi, Dodoria, Zarbon, Tiểu đội Ginyu, Linh Hồn Hóa, Fide Đại Đế 3 Phase (`#71`).
- **Chương 3 (`Lv.31–50`, Thành phố & Sa mạc `#20..#22, #40..#42, #33..#32`)**: APK 19/20 (`#20`), Pic/Poc/King Kong (`#21`), Xên Bọ Hung 3 Phase (`#42`) & Võ Đài Xên (`#35`).
- **Chương 4 (`Lv.50–60`, Ma Bư & Vực U Linh `#44..#48`)**: Ma Bư Mập, Super Buu, Kid Buu & quái Vực U Linh.
- **Chương 5 (`Lv.55–65`, Cold `#52..#56`)**: Quái Núi/Rừng/Đồng/Sông băng & Boss Cooler 2 Phase (`#56`).
- **Chương 6 (`Lv.66–80 MAX`, Kanassa `#49..#51` & Vampa `#60..#65`)**: Biệt đội Bardock, Broly Vampa 3 Phase (`#63`) & đạt `Lv.80 MAX`.

---

## Chương 7. Cẩm Nang Kỹ Thuật & Bẫy Cần Tránh Dành Cho AI

### 7.1. Quy trình Build, Kiểm tra Bytecode & Đồng bộ Hình ảnh Chuẩn (`scripts/`)
- **Server** (`Java 11`, `Server/src/tlr/server/*.java`): `python scripts/build_server.py`
- **Client** (`Java 8` trên nền `Client/game.jar.bak_tlr103` + `patch_ady_v2.py` + `package_client_v2.py` + `-Xverify:all`): `python scripts/build_client.py`
- **Kiểm chứng toàn cục (`Zero-Regression`)**: `python scripts/verify_game.py` (`VERIFY_GAME_ALL_GREEN`)
- **Hình ảnh & Âm thanh đang dùng (`Assets_Game/` — Kho gốc DUY NHẤT)**: `python scripts/sync_assets.py`
  - `1CCCSS.png` (`100100..126699`): `01_NhanVat_CaiTrang_Boss/` (`00` = Avatar/Icon, `01..02` = Linh hồn chết, `03..98` = Pose, `99` = Icon phụ)
  - `2MMMSS.png` (`200101..216399`): `02_Quai_Mob/`
  - `3NNNSS.png` (`300100..304399`): `03_NPC/` (`00` = Avatar tròn HUD, `01..09` = Pose đứng, `10` = Chân dung)
  - `4TTIII.png` (`401001..475488`): `04_Vat_Pham/`
  - `5KKKSS.png` (`500100..509199`): `05_Ky_Nang_VFX/`
  - `6MMMLL.png` (`600101..608499`): `06_Ban_Do_Map/` (mọi PNG `< 2 MB` theo giới hạn bộ đệm `agv.class`)
  - `7xxxxx.png` (`700000..735305`) & `08_Am_Thanh_Va_Hat/`: Giao diện UI, hạt, SFX, BGM.
  - Kho tham khảo `Tham_Khao/Assets_ThamKhao/` tuyệt đối không tự ý đưa vào game khi chưa yêu cầu. Đóng gói bản PC (`.exe`) qua `build_pc_client.py` & Android (`Releases/TLR_Online.apk`) qua `build_tlr_apk.py`, hỗ trợ `60 FPS` VSync, `WsTcpBridge` (`:7552`) và Web Portal / Cloud sync.

### 7.2. Bảng đối chiếu Class Obfuscated (`ClientSrc` v1.0.2 vs `game.jar.bak_tlr103` v1.0.3)
> [!WARNING]
> Thư mục `ClientSrc/obf/` là bản decompile v1.0.2 tham khảo, còn file thực chạy là **`Client/game.jar.bak_tlr103` (v1.0.3)**. **LUÔN dùng `javap -cp Client/game.jar.bak_tlr103 -p <class>` trước khi viết patch Client!**

| Vai trò Class | Tên trong `ClientSrc` (v1.0.2) | Tên thật trong `tlr103` (`game.jar`) | Ghi chú quan trọng |
| :--- | :---: | :---: | :--- |
| Màn hình thế giới (`GameScreen`) | `ajo` | **`ajx`** | `ajx.k()` trả về `ye` (UI Stage); `ye.bc()` trả về hộp thoại `alv` đang mở |
| Bảng điều khiển chính (`GamePanel`) | `amw` | **`anf`** | Chứa `ans c`, `ant s`, `anr t` |
| Thanh HUD bản thân / Mục tiêu / Boss | `anj` / `ank` / `ani` | **`ans`** / **`ant`** / **`anr`** | `anr`: Boss `760px` `[BOSS]`, Mob `520px`; `ant`: chỉ đổi Focus khi rời camera |
| Nút Kỹ năng (`1..7`) / Đánh / Bàn phím | `ane` / `amx` / `aeq` | **`ann`** / **`ang`** / **`aeq`** | Chặn phím `1..7` chạy tới / tương tác NPC & Boss máu trắng (`pkType=0`) |
| Tự chạy vào tầm đánh (`PlayerAttack` / `TaskGame`) | `abj` / `yk` | **`abj`** / **`yk`** / **`MoveThenAttackAbh`** | Đồng bộ bán kính kỹ năng `0.93 × attackRangeX` Client–Server |
| Hộp thoại (`Dialog`) & Bảng Kỹ năng (`SkillTab`) | `alm` / `aog` | **`alv`** / **`aop`** | Dùng `aod.resolveObfEnum("alv$d", ...)` |
| Thông tin nhân vật / Hoạt ảnh / Mô hình | `aib` / `ahz` / `abm` / `add` | **`aih`** / **`aif`** / **`abm`** / **`add`** | `abh.t.d.f` là `pkType`; `abm` vá `kaioken` `fps=8`; `add` giữ 1-frame `hurt` |
| Cấu hình / Tự động / Tải DL / Camera | `aqb` / `aqh` / `akm` / `akc` / `aue` | **`aqn`** / **`aqt`** / **`akv`** / **`akl`** / **`aut`** | `60 FPS` VSync; `aqt` tích hợp `[Đánh Quái]`, `[Đánh Boss]`, `[Né Boss]` |
| Nhân vật, Đệ tử & Xem thông tin | `anu`/`ant`/`anx`/`and`/`aof`/`aob`/`anz`/`apg`/`aph` | **`aod`/`aoe`/`aog`/`anm`/`aoo`/`aok`/`aoi`/`aps`/`apt`** | `aog`: 8 ô nhân vật (`0..7`), 4 ô Đệ tử |
| Vật phẩm & 6 Giao diện Đập Đồ | `agd`/`alc`/`alt`/`atb`/`art+ask`/`aro+asf`/`arp+asg`/`arr+asi`/`arj+asa`/`ari+arz` | **`agh`/`all`/`amc`/`atq`/`asi+asz`/`asd+asu`/`ase+asv`/`asg+asx`/`ary+asp`/`arx+aso`** | `opt 40` = `+1..+10` (màu viền 2 cấp/màu, bỏ chữ `+N`), `opt 3` = `1..5 sao` (`atq$d.class`) |
| Thanh máu trên đầu / Giữ tên / Lớp trước | `yf` / `yj` / `yb` | **`yf` / `yj` / `yb`** | Giữ nguyên tên giữa 2 bản |

### 7.3. Các bất biến kỹ thuật CẤM làm hỏng
1. **CẤM gửi `true` ở boolean thứ 5 của `cmd=82` khi Boss ở mặt đất** (gây rơi xuyên sàn trong Box2D).
2. **CẤM trộn lẫn `28` Kỹ năng Nhân Vật và `19` Kỹ năng Boss**.
3. **CẤM bật lại `yf` (thanh máu đỏ trên đầu) hoặc hào quang cố định trên Boss** (`ssjLevel = 0`; chỉ giữ `ahp` cho Quái Tinh Anh/Thủ Lĩnh trong `aav.java`).
4. **Giữ nguyên thứ tự vẽ thân nhân vật & VFX** (`abh.aa()` → `yb.renderCharacterTopLayerFromWorldPass` nằm dưới lớp Đạn chưởng `acb` & Vụ nổ `zy`, `abf`).

---

## Chương 8. Nhật Ký Cập Nhật Cơ Chế (Changelog Gần Nhất)

- **2026-12-07 (`feature/forge-system` — Hệ thống Đập Đồ Lãi Kép `+10%`, `8` Ô Trang Bị, Không Khóa Đồ & Giáp Luyện Tập NRO `1,000` Phút + Đóng gói `v0`)**:
  - Tách gọn mô-đun Đập đồ thành `5` file đơn nhiệm (`<= 300` dòng/file): `ForgeConfig`, `ForgeUpgradeManager`, `ForgeStoneManager`, `ForgeSoulManager`, `TrainingArmorManager` + facade `ForgeSystem`; bật `FeatureFlags.ENABLE_FORGE = true` & `ACTIVE_EQUIP_SLOTS = 8`.
  - Cường hóa `+1 → +10` lãi kép `+10%` Half-Up, 2 cấp đổi 1 màu viền (bỏ chữ `+N` trên ô), mốc rớt `+4` / `+7` kèm giảm `-10%` gốc khi không `#239`. Ghép Đá Ngũ Sắc `2 đá (50%) / 3 đá (100%)` vàng tăng theo cấp; Linh Hồn Hóa `1..5 sao` (5 màu sao riêng trong `atq$d.class`, loa Thế giới `4–5 sao`); Ép trùng 7 Linh Hồn Rồng (`agh.d()` gộp gọn).
  - Giáp Luyện Tập `#219/#221/#220` (`10%/20%/30%`) bán tại `#25 Mr. Satan`, tích `1,000` phút, kích hoạt Linh Hồn khi mặc và cộng `%` SĐ khi để hành trang (ngắt ngay khi cất rương/vứt). Xóa cơ chế Khóa đồ, hộp thoại `ato` xác nhận mọi thao tác đập đồ, cập nhật bảng rơi quái/Boss & đóng gói Client PC/APK `v0`.

> 📚 **Xem toàn bộ lịch sử cập nhật các đợt trước tại**: [docs/changelog-archive.md](docs/changelog-archive.md)
