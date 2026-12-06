# GDD & HƯỚNG DẪN KIẾN TRÚC KỸ THUẬT — CHIẾN BINH RỒNG ONLINE (TLR)

> [!IMPORTANT]
> **ĐỊNH TUYẾN NHANH CHO AI AGENT**:
> - Hãy đọc [AGENTS.md](AGENTS.md) trước và **chỉ kích hoạt đúng Skill chuyên biệt trong `.agent/skills/tlr-*/SKILL.md`** cho mảng bạn đang làm để tiết kiệm ngữ cảnh; bản đồ cấu trúc kho nằm tại [docs/architecture/repo-map.md](docs/architecture/repo-map.md).
> - File `GDD.md` này là tài liệu thiết kế tổng thể của dự án. Chỉ đọc phần liên quan và cập nhật lại khi thay đổi cơ chế / chỉ số / lộ trình thiết kế.

---

## 1. Hệ Thống Map & Cổng Kết Nối Gốc TLR (`Lv.1 → Lv.80 MAX`)

### A. Hành Tinh Trái Đất (`Lv.1 → Lv.60`)
- **Trục chính tân thủ**: `#6 Núi Paozu` (Nhà) → `#7 Thung lũng Aru` → `#8 Làng Aru` *(Trạm tàu, ĐHVT `#35`)* → `#9 Thác nước Naoki` → `#10 Sông Naoki` → `#28 Đảo Kame`.
- **Nhánh Thành phố (`Lv.31–42`)**: `#9 Thác nước Naoki` → `#20 Thành phố phía tây` → `#22 Thành phố Satan` → `#21 Thành phố phía đông`.
- **Nhánh Sa mạc Manta (`Lv.36–51`)**: `#8 Làng Aru` → `#33 Thung lũng cát` → `#29 Sa mạc quỷ` → `#30 Thị trấn Manta` → `#31 Ốc đảo` → `#32 Làng cát`.
- **Nhánh Núi đá & Karin (`Lv.12–42`)**: `#9 Thác nước Naoki` → `#40 Núi đá` → `#41 Thung lũng đá` → `#42 Cao nguyên đá` → `#43 Đông Karin` → `#16 Thánh địa Karin` *(→ `#17 Tháp Karin` → `#18 Thần điện`)* → `#19 Rừng Karin` *(Lính canh mở Phó bản Doanh Trại `#38..#70`)*.
- **Nhánh Vực U Linh (`Lv.48–60`)**: `#43 Đông Karin` → `#44 Vách núi đen` → `#45 Thung lũng sương mù` → `#46 Bờ vực sương mù` → `#47 Vực u linh` → `#48 Dòng sông chết`.

### B. Hành Tinh Namếc & Chiến Trường Fide (`Lv.1 → Lv.30`)
- **Khởi đầu (`Lv.1–15`)**: `#1 Núi Moori` (Nhà) → `#2 Thị trấn Neiru` → `#3 Làng Neiru` *(Trạm tàu)* → `#4 Đảo Guru` → `#5 Nam Guru`.
- **Chiến trường Fide (`Lv.16–30`)**: `#2 Thị trấn Neiru` → `#23 Cao nguyên Nazin` → `#24 Đỉnh núi mờ sương` → `#25 Dốc ba tầng` → `#26 Núi Maima` → `#27 Thung lũng Namek` *(Bàn thờ Porunga)* → `#71 Chiến trường Namek`.

### C. Hành Tinh Xayda (`Lv.1 → Lv.15`)
- **Khởi đầu**: `#11 Núi Savah` (Nhà) → `#12 Cao nguyên Savah` → `#13 Làng Kakarot` *(Trạm tàu, Bardock đi Kanassa, Vua Vegeta đi Vampa)* → `#14 Thảo nguyên Zita` → `#15 Đồng bằng Zita`.

### D. Các Vùng Ngoài Hành Tinh & Phó Bản (`Lv.50 → Lv.80`)
- **Phó bản Doanh Trại Độc Nhãn (`Lv.50–60`, 7 phòng)**: `#38 → #39 → #68 → #67 → #66 → #69 → #70` *(vào từ Lính canh `#35` tại `#19 Rừng Karin`; 5 Boss giữ tầng 101-pose: Silver `#194`, Blue `#148`, Murasaki `#191`, Violet `#149`, Buyon `#193`)*.
- **Vùng Tuyết / Hành tinh Cold (`Lv.55–65`, 5 map)**: `#54 Làng Jingle` → `#52 Núi băng` → `#53 Rừng băng` → `#55 Cánh đồng tuyết` → `#56 Dòng sông băng` *(Debuff lạnh `-50% HP/SD` nếu chưa mặc Cải trang chống lạnh)*.
- **Endgame Kanassa (`Lv.66–72`, 3 map)**: `#49 → #50 → #51` *(qua Bardock `#13`)*.
- **Endgame Vampa (`Lv.73–80`, 6 map)**: `#60 → #61 → #62 → #63 → #64 → #65` *(qua Vua Vegeta `#13`)*.

---

## 2. Hệ Thống Level, Cộng Điểm 5 Chỉ Số & Cơ Chế Đập Đồ (`Max Lv.80`)

### A. Cơ Chế Cộng Điểm 5 Chỉ Số (Áp Dụng Chung Sư Phụ & Đệ Tử)
- **Mỗi khi lên `+1 Level`**: tự động cộng **`+1 điểm`** vào **cả 5 chỉ số** (`HP`, `KI`, `Sức đánh`, **`Giáp`**, `Chí mạng`) + nhận thêm **`+10 điểm tự do`**.
- **Quy đổi 1 điểm**: `1 điểm HP = +400 HP` · `1 điểm KI = +400 KI` · `1 điểm Sức đánh = +20 SD` · **`1 điểm Giáp = +2 Giáp`** · `1 điểm Chí mạng = +0.1% Chí mạng`.
- **Quy chuẩn chống lạm phát `%` & Đồng bộ Cải trang**:
  - Cải trang giới hạn **`+20% → +30%`**; Biến Hình giảm trần gọn (`+10% → +30%`); Hợp thể tính riêng chỉ số Sư phụ & Đệ tử rồi mới cộng gộp (không nhân chéo `%`).
  - **Kích thước Đệ tử & Cải trang**: Đệ tử **không mặc Cải trang** hiển thị ở **dạng Chibi (nhỏ)**; khi **mặc Cải trang (`type == 6`)** phải hiển thị **đúng 100% kích thước chuẩn của Cải trang (1:1 như Sư phụ, KHÔNG zoom bé lại)** để đồng bộ hoàn toàn sprite, hitbox, hào quang và độ cao tên.
- **Cơ Chế Mở Giới Hạn Level (`Lv.50 → 60 → 70 → 80 MAX` tại `#8 Quốc Vương Namek` — `#4 Đảo Guru`)**:
  - Từ `Lv.1 → Lv.50` lên cấp tự do không giới hạn; bắt đầu từ **`Lv.50`** có **3 mốc khóa trần (`50`, `60`, `70`)** cần gặp **Quốc Vương Namek (`#8` tại `#4 Đảo Guru`)** để mở khóa:
    1. **`Lv.50 → Lv.60`**: **Mở thường (Miễn phí)** đếm ngược **`5 tiếng`** online *(thoát game đóng băng thời gian, hiện icon `#300800` đếm ngược dưới HUD)* · hoặc **Mở nhanh tức thì**: **`100 Ngọc xanh`**.
    2. **`Lv.60 → Lv.70`**: **Mở thường (Miễn phí)** đếm ngược **`6 tiếng`** online *(+1 giờ)* · hoặc **Mở nhanh tức thì**: **`150 Ngọc xanh`**.
    3. **`Lv.70 → Lv.80 MAX`**: **Mở thường (Miễn phí)** đếm ngược **`7 tiếng`** online *(+1 giờ)* · hoặc **Mở nhanh tức thì**: **`200 Ngọc xanh`**.

| Mốc Level | Tổng Sức Mạnh | Điểm Tự Do | Tự Tăng (5 Chỉ Số) | Build **Full SD** | Build **Full HP** | HP Quái chuẩn |
| :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| **Lv.15** | `10 Triệu` | `150` | `6k HP · 6k KI · 300 SD · 30 Giáp · 1.5% CM` | `6k HP · 3,300 SD` | `66k HP · 300 SD` | `300 → 4,500` |
| **Lv.30** | `300 Triệu` | `300` | `12k HP · 12k KI · 600 SD · 60 Giáp · 3.0% CM` | `12k HP · 6,600 SD` | `132k HP · 600 SD` | `5,500 → 20,000` |
| **Lv.50** | `15 Tỷ` | `500` | `20k HP · 20k KI · 1,000 SD · 100 Giáp · 5.0% CM` | `20k HP · 11,000 SD` | `220k HP · 1,000 SD` | `23,000 → 75,000` |
| **Lv.65** | `38 Tỷ` | `650` | `26k HP · 26k KI · 1,300 SD · 130 Giáp · 6.5% CM` | `26k HP · 14,300 SD` | `286k HP · 1,300 SD` | `85,000 → 200,000` |
| **Lv.80 MAX** | `80 Tỷ` | `800` | `32k HP · 32k KI · 1,600 SD · 160 Giáp · 8.0% CM` | `32k HP · 17,600 SD` | `352k HP · 1,600 SD` | `220,000 → 500,000` |

### B. Cơ Chế Đập Đồ Đã Tách Đôi: `#10 Bà Hạt Mít` (`#28 Đảo Kame`) & `#8 Quốc Vương Namek` (`#4 Đảo Guru`) — 5 Món Chuẩn (`#1 Áo`, `#2 Quần`, `#3 Găng`, `#4 Giày`, `#27 Giáp luyện tập`)
- **`#10 Bà Hạt Mít` (đặt tại `#28 Đảo Kame` cùng Quy lão Kame & Mr. Satan)**: phụ trách **Cường hóa cấp đồ (`+1→+7`)**, **Khảm & Tháo 5 loại Đá**, **Ghép Đá (`3→1` & `10→1`)**, và **Cửa hàng Nguyên liệu Đá** *(đã bỏ hoàn toàn chức năng Bùa hỗ trợ farm)*.
- **`#8 Quốc Vương Namek` (đặt tại `#4 Đảo Guru`)**: phụ trách **Mở giới hạn Level (`50→60→70→80`)**, **Linh Hồn Hóa (`1→5 sao`)**, **Ép 7 Linh Hồn Rồng (`#103..#109`)**, và **Cửa hàng Linh Hồn**.
- **`#23 Rương đồ`**: chỉ đặt duy nhất tại **3 Map Nhà khởi đầu** (`#6 Núi Paozu`, `#1 Núi Moori`, `#11 Núi Savah`).
1. **Cường hóa (`+1 → +7`, `cmd=46` — `asi` / `asz`)**: dùng `#102 Đá cực quang xanh` (`{1, 2, 3, 5, 8, 12, 18}` viên, tự động điền khi chọn trang bị) + Vàng (`{100k, 300k, 800k, 2M, 5M, 12M, 25M}`, tỷ lệ `{90%, 80%, 65%, 50%, 35%, 22%, 12%}`). Hiển thị rõ **`[+1] .. [+7]` ngay cạnh tên trang bị** (`opt 40` trên tooltip `atq` & huy hiệu góc phải trên ô đồ `all`); mỗi cấp tăng **`+8%` chỉ số gốc** (`+56%` ở `+7`, tính trực tiếp từ chỉ số gốc của trang bị để không nhân chồng). Từ `+5 → +7` tự điền `#239 Đá bảo vệ` (nếu có trong hành trang) để không rớt cấp; tuyệt đối không nổ đồ.
2. **Linh Hồn Hóa (`1 → 5 sao`, `cmd=103` — `asd` / `asu`)**: tối đa **`5 sao`**, mỗi lần đập thành công tăng đúng **`+1 sao = +1 lỗ Linh Hồn`** (`opt 3 = 1..5`, giao diện căn giữa duy nhất 1 ô `[Trang bị]`, bỏ hoàn toàn ô `[Đá bảo thạch]` thừa); chỉ tốn Vàng (`{500k, 1.5M, 4M, 10M, 25M}`, tỷ lệ `{80%, 50%, 25%, 10%, 5%}`). Thất bại không nổ đồ, không tụt sao.
3. **Khảm 7 Linh Hồn Rồng (`cmd=1` — `ase` / `asv`, tỷ lệ `100%`, mở khóa 1:1 theo `1 → 5 sao`, cố định vĩnh viễn không tháo — bỏ khảm Ngọc Rồng)**:
   - `#103 Linh hồn luyện tập` (`+5% TNSM & Vàng rơi từ quái`), `#104 Linh hồn sinh lực` (`+5% Max HP`), `#105 Linh hồn trí lực` (`+5% Max KI`), `#106 Linh hồn hấp thụ` (`+5% Hút HP & KI`), `#107 Linh hồn nhanh nhẹn` (`+2% Né đòn`), `#108 Linh hồn phản kích` (`+5% Phản sát thương`), `#109 Linh hồn sức mạnh` (`+3% Sức đánh`).
4. **Khảm & Tháo 5 Loại Đá Ngũ Sắc (`cmd=11` — `asg` / `asx`, 5 ô tích hợp riêng mở sẵn không cần đục lỗ sao, tối đa 1 viên/màu, tháo bằng `#448 Bùa gỡ đá khảm`)**:
   - **Đỏ** (`#145..#151` / `#368`): `+1,500 → +25,000 HP`
   - **Xanh dương** (`#124..#130` / `#366`): `+1,500 → +25,000 KI`
   - **Vàng** (`#131..#137` / `#365`): `+100 → +1,500 Sức đánh`
   - **Cam** (`#138..#144` / `#371`): `+0.5% → +4.5% Sát thương chí mạng`
   - **Xanh lá** (`#117..#123` / `#370`): `+0.2% → +2.0% Chí mạng (%)`
5. **Ghép Đá (`100%`)**:
   - `cmd=43` (`ary` / `asp` — bỏ ô `[Đá bảo vệ]` thừa): `3 viên cùng màu Cấp 1..6 + 500k Vàng → 1 viên Cấp kế`.
   - `cmd=68` (`arx` / `aso` — tự điền `#101`, bỏ ô tích Ngọc thừa): `10 × #101 Mảnh đá cực quang + 200k Vàng → 1 × #102 Đá cực quang xanh`.
6. **Quy tắc Loại Bỏ Đá & Vật Phẩm Đập Đồ Thừa + Cửa Hàng Hỗ Trợ Baba `#10` (BẮT BUỘC — Không để xuất hiện trong game)**:
   - Chỉ giữ đúng **4 vật phẩm hỗ trợ** (`#101 Mảnh đá cực quang`, `#102 Đá cực quang xanh`, `#239 Đá bảo vệ`, `#448 Bùa gỡ đá khảm`), **7 Linh Hồn Rồng** (`#103..#109`), và **5 bộ Đá khảm chuẩn** (`Đỏ #145..#151/#368`, `Xanh dương #124..#130/#366`, `Vàng #131..#137/#365`, `Cam #138..#144/#371`, `Xanh lá #117..#123/#370`); NPC Thầy Bói Baba `#10` có thêm mục **`"Mua Bùa & Đá bảo vệ"`** bán trực tiếp `#448`, `#239`, `#101/#102`, đá Cấp 1 & Linh Hồn Rồng.
   - **Mọi viên đá / vật phẩm đập đồ khác không nằm trong danh sách trên** (`#110..#116`, `#163..#169`, `#214..#215`, `#364`, `#367`, `#369`, `#437`, `#457`) **đã xóa sạch khỏi Shop NPC, Bảng rơi quái/Boss, Rương thưởng, Nhiệm vụ, bộ lọc UI Đập đồ (`amc`) và tự động quy đổi sang đá chuẩn khi tải tài khoản**.
7. **Bảng Chỉ Số Trang Bị Cân Bằng Theo Bậc (`Lv.1 → Lv.80 MAX`, chỉ số gốc `+0` — Cường hóa `+7` tăng thêm `+56%`)**:

| Bậc Trang Bị (Vùng Map) | `#1 Áo` (Giáp) | `#2 Quần` (HP) | `#3 Găng` (Sức đánh) | `#4 Giày` (KI) | `#27 Giáp Luyện Tập` (HP & KI / Giảm ST) | `#6 Cải Trang` (Giới hạn trần) |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| **Bậc 1 — Tân Thủ (`Lv.1–15`)** | `30 → 120` | `800 → 3,000` | `50 → 200` | `800 → 3,000` | `+1,000 HP/KI · -3% ST` | `+10% → +15%` |
| **Bậc 2 — Namek (`Lv.16–30`)** | `150 → 350` | `4,000 → 10,000` | `280 → 650` | `4,000 → 10,000` | `+4,000 HP/KI · -5% ST` | `+15% → +20%` |
| **Bậc 3 — TP & Xên (`Lv.31–50`)** | `400 → 750` | `12,000 → 25,000` | `800 → 1,600` | `12,000 → 25,000` | `+10,000 HP/KI · -8% ST` | `+20% → +25%` |
| **Bậc 4 — Ma Bư & Cold (`Lv.51–65`)** | `850 → 1,300` | `30,000 → 50,000` | `1,900 → 3,000` | `30,000 → 50,000` | `+20,000 HP/KI · -10% ST` | `+22% → +28%` |
| **Bậc 5 — Kanassa & Vampa (`Lv.66–80`)** | `1,500 → 2,200` | `60,000 → 90,000` | `3,500 → 5,200` | `60,000 → 90,000` | `+35,000 HP/KI · -12% ST` | **`+25% → +30% MAX`** |

> *(Ghi chú: `#5 Ván bay` chỉ cộng Tốc độ bay `+10% → +25%` và chỉ số phụ nhẹ `+1% → +5% HP/KI/SD`, không đập đồ; chỉ số trang bị bậc cao nhất kết hợp `+7` + Đá khảm + 7 Linh Hồn Rồng vẫn giữ nhịp cân bằng chuẩn theo mốc `Lv.80 MAX`.)*

### C. Chuỗi 48 Nhiệm Vụ Chính Tuyến (Tách Riêng NV Quái & NV Boss, Có NPC Giao/Trả)

#### Chương 1: Khởi Đầu Võ Đạo, Doanh Trại Độc Nhãn & Tháp Karin (`Lv.1 → Lv.15`) — *10 NV*
- **NPC Giao/Trả**: Ông nội Gohan (`#6`) / Moori (`#1`) / Paragus (`#11`) → Thầy bói Baba (`#10`) → Lính canh (`#19`) → Thượng Đế (`#18`) → Quy lão Kame (`#28`) / Trưởng làng (`#3`, `#13`).
1. **NV 1 — Bài học đầu tiên**: Đánh 5 Người rơm tại Nhà (`#6` / `#1` / `#11`). *(Trả: Ông nội / Moori / Paragus)*
2. **NV 2 — Thu hoạch Đậu thần**: Thu hoạch cây Đậu thần & dùng 1 hạt đậu hồi HP/KI. *(Trả: Ông nội / Moori / Paragus)*
3. **NV 3 — Diệt quái vùng ven**: Diệt 30 quái tại map đầu (`#7` / `#2` / `#12`). *(Trả: Ông nội / Moori / Paragus)*
4. **NV 4 — Nâng cấp kỹ năng**: Học / nâng 1 kỹ năng chiến đấu lên Cấp 2. *(Trả: Ông nội / Moori / Paragus)*
5. **NV 5 — Bảo vệ làng quê**: Diệt 60 quái tại `#9` / `#4` / `#14`. *(Trả: Quy lão Kame / Neiru / Paragus)*
6. **NV 6 — Rèn luyện bản lĩnh**: Diệt 100 quái tại `#10` / `#5` / `#15`. *(Trả: Quy lão Kame / Neiru / Paragus)*
7. **NV 7 — Làm quen Đập đồ**: Thử Cường hóa `+1` hoặc Khảm 1 viên Đá. *(Giao & Trả: Thầy bói Baba `#10`)*
8. **NV 8 — [PHÓ BẢN] Đột kích Doanh Trại Độc Nhãn**: Vượt 7 phòng (`#38..#70`) và hạ 5 Boss giữ tầng (**Silver → Blue → Murasaki → Violet → Buyon**). *(Giao & Trả: Lính canh `#19 Rừng Karin`)*
9. **NV 9 — Leo Tháp Karin & Thần Điện**: Qua `#16 Thánh địa` → `#17 Tháp Karin` → `#18 Thần điện` gặp Thần Mèo & Thượng Đế. *(Trả: Thượng Đế `#18`)*
10. **NV 10 — Bước ra vũ trụ**: Đạt **Lv.15**, mở khóa Trạm tàu liên hành tinh chuẩn bị sang Namek. *(Trả: Quy lão Kame `#28` / Trưởng làng)*

#### Chương 2: Chiến Trường Namek & Đế Chế Fide (`Lv.16 → Lv.30`) — *11 NV*
- **NPC Giao/Trả**: Neiru (`#3 Làng Neiru`) / Trưởng lão Guru (`#4 Đảo Guru`).
9. **NV 9 — Đổ bộ Cao nguyên Nazin**: Diệt 150 quái tại `#23 Cao nguyên Nazin`.
10. **NV 10 — [BOSS] Hạ gục Kuku / Kiwi**: Tiêu diệt Boss **Kuku / Kiwi** *(random `#23..#27`)*.
11. **NV 11 — Vượt Đỉnh núi mờ sương**: Diệt 200 quái tại `#24 Đỉnh núi mờ sương`.
12. **NV 12 — [BOSS] Hạ gục Dodoria**: Tiêu diệt Boss **Dodoria** *(random `#23..#27`)*.
13. **NV 13 — Tiến lên Dốc ba tầng**: Diệt 250 quái tại `#25 Dốc ba tầng`.
14. **NV 14 — [BOSS] Hạ gục Zarbon**: Tiêu diệt Boss **Zarbon** *(random `#23..#27`)*.
15. **NV 15 — Càn quét Núi Maima**: Diệt 300 quái tại `#26 Núi Maima`.
16. **NV 16 — Thung lũng Namek**: Diệt 350 quái tại `#27 Thung lũng Namek`.
17. **NV 17 — [BOSS] Đánh bại Tiểu Đội Ginyu**: Hạ trọn bộ **5 thành viên Tiểu đội Ginyu**.
18. **NV 18 — Chuẩn bị quyết chiến**: Linh Hồn Hóa mở ít nhất **1 lỗ Linh Hồn** tại Baba. *(Trả: Thầy bói Baba `#10`)*
19. **NV 19 — [BOSS] Quyết chiến Fide Đại Đế**: Hạ **Fide Đại Đế (3 Phase)** tại `#71 Chiến trường Namek`. *(Trả: Trưởng lão Guru `#4`)*

#### Chương 3: Thành Phố Hỗn Loạn & Võ Đài Xên Bọ Hung (`Lv.31 → Lv.50`) — *9 NV*
- **NPC Giao/Trả**: Bulma (`#8 Làng Aru`) & Quy lão Kame (`#28 Đảo Kame`).
20. **NV 20 — Giải cứu Thành phố Phía Tây**: Diệt 300 quái tại `#20 Thành phố phía tây`.
21. **NV 21 — [BOSS] Hạ gục APK 19 & APK 20**: Hạ tiểu đội **APK 19 (`#256`) → APK 20 (`#252`)** tại `#20`.
22. **NV 22 — Thành phố Phía Đông**: Diệt 350 quái tại `#21 Thành phố phía đông`.
23. **NV 23 — [BOSS] Hạ gục Pic, Poc & King Kong**: Hạ tiểu đội **Pic (`#253`) → Poc (`#255`) → King Kong (`#254`)** tại `#21`.
24. **NV 24 — Thành phố Satan**: Diệt 400 quái tại `#22 Thành phố Satan`.
25. **NV 25 — Truy vết Cao nguyên đá**: Diệt 450 quái tại `#40, #41, #42` *(Núi đá → Cao nguyên đá)*.
26. **NV 26 — [BOSS] Hạ gục Xên Bọ Hung (3 Phase)**: Hạ **Xên Bọ Hung Cấp 1 (`#257`) → Cấp 2 (`#258`) → Cấp 3 (`#259`)** tại `#42 Cao nguyên đá`.
27. **NV 27 — [BOSS] Đại Chiến Võ Đài Xên**: Tiến vào **Đại Hội Võ Thuật (`#35`)**, đánh bại **Siêu Xên Hoàn Thiện (`#259`)** & đàn **Xên Con (`#261`)**. *(Trả: Quy lão Kame `#28`)*
28. **NV 28 — Băng qua Sa mạc Manta**: Diệt 450 quái tại `#33, #29, #30, #31, #32` *(Sa mạc Manta → Làng cát)*.

#### Chương 4: Đại Chiến Ma Bư & Vực U Linh (`Lv.50 → Lv.60`) — *6 NV*
- **NPC Giao/Trả**: Thượng Đế (`#18`) & Thần Mèo Karin (`#17`).
31. **NV 31 — [BOSS] Thức tỉnh Ma Bư Mập**: Vào **Đại Hội Võ Thuật (`#35`)** / `#32 Làng cát`, đánh bại **Ma Bư Mập (`#262`)**. *(Trả: Thượng Đế `#18`)*
32. **NV 32 — [BOSS] Ma Bư Siêu Cấp**: Đánh bại **Super Buu (`#263`)** tại **Đại Hội Võ Thuật (`#35`)**. *(Trả: Thượng Đế `#18`)*
33. **NV 33 — [BOSS] Ác Mộng Kid Buu**: Đánh bại **Kid Buu (`#264`)** tại **Đại Hội Võ Thuật (`#35`)**. *(Trả: Thượng Đế `#18`)*
34. **NV 34 — Tiến vào Vách núi đen**: Diệt 500 quái tại `#44 Vách núi đen` & `#45 Thung lũng sương mù`. *(Trả: Thần Mèo `#17`)*
35. **NV 35 — Sâu trong Vực U Linh**: Diệt 550 quái tại `#46 Bờ vực sương mù` & `#47 Vực u linh`. *(Trả: Thần Mèo `#17`)*
36. **NV 36 — Thanh tẩy Dòng sông chết**: Diệt 600 quái tại `#48 Dòng sông chết`. *(Trả: Thượng Đế `#18`)*

#### Chương 5: Hành Tinh Băng Giá Cold (`Lv.55 → Lv.65`) — *4 NV*
- **NPC Giao/Trả**: Trưởng làng Jingle (`#54 Làng Jingle`).
37. **NV 37 — Dọn dẹp Núi băng**: Diệt 500 quái tại `#52 Núi băng`.
38. **NV 38 — Rừng băng giá**: Diệt 550 quái tại `#53 Rừng băng`.
39. **NV 39 — Cánh đồng tuyết trắng**: Diệt 600 quái tại `#55 Cánh đồng tuyết`.
40. **NV 40 — [BOSS] Hạ gục Cooler**: Hạ **Cooler (2 Phase)** tại `#56 Dòng sông băng`.

#### Chương 6: Huyền Thoại Kanassa & Vampa (`Lv.66 → Lv.80 MAX`) — *6 NV*
- **NPC Giao/Trả**: Bardock (`#13 Làng Kakarot` — NV 41–42) & Vua Vegeta (`#13 Làng Kakarot` — NV 43–46).
41. **NV 41 — Khám phá Hành tinh Kanassa**: Diệt 700 quái tại `#49..#51`. *(Giao & Trả: Bardock `#13`)*
42. **NV 42 — [BOSS] Đánh bại Biệt Đội Bardock**: Hạ **Biệt đội Bardock (4 người)** tại Kanassa. *(Trả: Bardock `#13`)*
43. **NV 43 — Đặt chân tới Vampa**: Diệt 800 quái tại `#60..#62`. *(Giao & Trả: Vua Vegeta `#13`)*
44. **NV 44 — Chiến địa Núi Vampa**: Diệt 900 quái tại `#63, #64`. *(Trả: Vua Vegeta `#13`)*
45. **NV 45 — [BOSS] Hạ gục Broly Vampa**: Đánh bại **Broly Vampa (3 Phase)** tại `#63 Núi Vampa`. *(Trả: Vua Vegeta `#13`)*
46. **NV 46 — Đỉnh Cao Chiến Binh (`Lv.80 MAX`)**: Diệt 1,000 quái tại `#65 Đồi cánh cứng` và đạt **Lv.80 MAX** → *Thưởng: Danh hiệu **Chiến Binh Huyền Thoại** + Đá Khảm Lv.6 + Linh Hồn Rồng tự chọn*. *(Trả: Vua Vegeta `#13`)*

> *(Ghi chú: Các Boss thuộc tuyến Dragon Ball Super / GT như **Golden Frieza `#250`**, **Black Goku SSJ Rosé `#251`**, **Super Android 17 `#260`**, **Thần Hủy Diệt Beerus `#265`**, **Sát Thủ Hit `#266`**, **Jiren**, **Rồng Omega `#210`** được tách sang nhóm **Boss Thế Giới / Mở rộng Saga sau** khi có đúng bản đồ cốt truyện tương ứng.)*

---

## 3. Hệ Thống Phân Chia Level Quái & Luật Chênh Lệch Cấp Độ (`ΔLv`)

### A. Công thức chênh lệch cấp độ (`ΔLv = mobLv - playerLv`)

| Trường hợp | Điều kiện | EXP & Tiềm năng nhận được | Sát thương quái gây lên người chơi | Mục đích thiết kế |
| :--- | :---: | :---: | :---: | :--- |
| **Đúng cấp** | `\|mobLv - playerLv\| ≤ 5` | **100%** | **100%** (bình thường) | Vùng farm tối ưu, mượt mà |
| **Quái quá yếu** | `playerLv - mobLv > 5` | **50%** *(giảm một nửa)* | **100%** | Chống đứng map tân thủ cày vượt cấp |
| **Quái vượt cấp** | `mobLv - playerLv > 5` | **125%** *(tăng +25%)* | **200%** *(gấp đôi sát thương)* | High risk / high reward — ép nâng trang bị & Tiềm năng |

### B. Đường cong chỉ số quái & quy đổi Điểm tự do theo mốc Level (`Max Lv.80`)
- **Điểm tự do & tự tăng theo Level (`PlayerAccount` & `PetManager`)**: Mỗi cấp (`Lv.1 → Lv.80`) tự cộng **`+1 điểm`** vào cả 4 chỉ số (`+400 HP`, `+400 KI`, `+20 SD`, `+0.1% CM`) + nhận **`+10 điểm tự do`** (`Lv.15 = 150đ` / `10M SM` → `Lv.30 = 300đ` / `300M SM` → `Lv.50 = 500đ` / `15B SM` → `Lv.65 = 650đ` / `38B SM` → `Lv.80 MAX = 800đ` / `80B SM`). Học/nâng kỹ năng chỉ kiểm tra `Sức mạnh` theo cấp yêu cầu, **không trừ điểm tự do**.
- **HP Quái chuẩn (`WorldConfig.computeStandardMobHp`)**: `Lv.1–15` (`300 → 4,500`) | `Lv.16–30` (`5.5k → 20k`) | `Lv.31–50` (`23k → 75k`) | `Lv.51–65` (`85k → 200k`) | `Lv.66–80` (`220k → 500k`).
- **Tốc độ nổ Tiềm năng / Sức mạnh (`GameWorld.computeNroHitTiemNang`)**: `Sát_thương_thực × 1.2` (`≈ HP_quái × 1.2` mỗi con quái tiêu diệt, cộng thêm `bonusExpGoldPct` từ `#103 Linh hồn luyện tập` và điều chỉnh theo luật `ΔLv ±5`).

---

## 4. Cơ Chế Chiến Đấu Boss Chuẩn NRO × TLR

### 1. Quy chuẩn chung cho MỌI Boss (`BossAiManager`)
- **Không hào quang cố định (`ssjLevel = 0`)**: Toàn bộ Boss nhiệm vụ và Boss thế giới đều tắt hào quang cố định để hình ảnh sắc nét (riêng **Quái Tinh Anh `variantId=1` & Thủ Lĩnh `variantId=2`** hiển thị hào quang `ahp` chuẩn Tinh Linh Rồng gốc qua `aav.java`).
- **Thanh máu ngang Boss, Bảng thông tin NPC & Tự động chuyển Focus trong màn hình**:
  - Khi chọn mục tiêu Boss (`playerId >= 100_000`), hiển thị **thanh máu ngang rộng `760px` giữa đỉnh màn hình (`anr.java`) kèm nhãn `[BOSS]`** phía trên thanh máu để phân biệt rõ với quái thường (`520px`).
  - Khi chọn **Người chơi thật** (`playerId < 100_000`) hoặc **click vào bất kỳ NPC nào (`aba`, `xq.g`)**, hiển thị bảng thông tin `ant.java` ở đỉnh màn hình kèm **Avatar tròn HD căn chuẩn khuôn mặt trên nền nâu đậm (`35201..35240.png`) + Tên NPC** (nhấn trực tiếp vào bảng NPC cũng mở hội thoại giao tiếp).
  - **Đồng bộ tầm kỹ năng Client–Server, Tự động di chuyển vào tầm đánh, Chỉ đổi Focus khi rời màn hình & Chặn phím 1–7 chạy tới NPC / Boss máu trắng**:
    - Sửa công thức tầm thi triển kỹ năng trên Client (`yk.java`, `abj.java`, `MoveThenAttackAbh.java`) dùng đúng bán kính ngang `0.93 × attackRangeX` thay vì công thức đường chéo lỗi `sqrt(rangeX² + rangeY²)` gốc, đồng bộ 100% với `GameWorld.java` trên Server: khi mục tiêu (cả Quái `aat` lẫn Boss `abh`) đứng ngoài tầm kỹ năng đang chọn, nhân vật **tự động chạy/bay mượt vào đúng tầm rồi tung chiêu ngay lập tức**.
    - Client giữ nguyên Focus chừng nào mục tiêu còn sống và còn hiển thị trên khung hình camera (`screen.a(cur)`); **chỉ khi mục tiêu đi ra khỏi màn hình camera (hoặc chết/biến mất)** thì `ant.java` mới tự hủy Focus cũ và chuyển sang thực thể gần nhất đang hiện diện trên màn hình.
    - Khi đang chọn **NPC (`aba`)** hoặc **Boss máu trắng / mục tiêu chưa bật PK (`pkType = 0`, `!abj.a`)**, bấm các phím kỹ năng số **`1..7` (`ann.java`)** tuyệt đối **không tự chạy tới và không tương tác hội thoại** với mục tiêu (các chiêu tự thân/buff vẫn dùng tại chỗ bình thường; nút Đánh / `ENTER` cũng không tự chạy tới Boss máu trắng qua `ang.java` & `aeq.java`).
  - **Thông báo Boss 1 lần duy nhất, Tự động Reset sau `15 phút` không nhận sát thương & Hồi sinh `15 phút` sau khi chết**:
    - Mỗi đợt Boss / Tiểu đội xuất hiện chỉ thông báo kênh Thế giới **đúng 1 lần duy nhất** (xóa hoàn toàn nhắc lại định kỳ 5 phút và thông báo biến hình).
    - Nếu sau **`15 phút` (`900,000ms`)** không có người chơi nào gây sát thương lên Boss / Tiểu đội (`lastPlayerDamageAtMs`), Server tự động hủy Boss cũ và khởi tạo đợt Boss mới (chọn lại map ngẫu nhiên nếu cấu hình đa map và thông báo 1 lần).
    - Khi Boss / Tiểu đội bị tiêu diệt hoàn toàn, mặc định **`15 phút` (`respawnMinutes = 15`)** sau sẽ ra đợt Boss mới.
  - Khi đáp tàu Capsule / gặp người chơi nói thoại mở màn (`~5 giây`, `BOSS_TALK_BEFORE_TOTAL_MS = 5000ms`) / đứng chờ tiểu đội / chờ 7 Xên Con: `pkType = 0` (tên trên đầu trắng, nhãn `[BOSS]` vàng, chưa thể tấn công).
  - Sau khi nói chuyện mở màn xong **`5 giây`**, Boss mới chuyển vào trạng thái chiến đấu (`STATE_ACTIVE`): `pkType = 3` → **Tên trên đầu chuyển sang ĐỎ TƯƠI** và nhãn `[BOSS]` trên thanh máu ngang chuyển sang đỏ tươi (nếu người chơi bỏ đi rời khu vực `> 15s` hoặc không ai giao chiến `> 45s` khi Boss đầy máu, Boss tự trở về `STATE_TALK_BEFORE` máu trắng để lần gặp tiếp theo vẫn nói chuyện `5s` trước khi đánh).
- **Tách riêng tuyệt đối 28 Kỹ năng Nhân Vật (`ID 1..28`) & 19 Kỹ năng Boss (`boss1..boss19`)**:
  - **28 Kỹ năng Nhân Vật**: `{1, 38, 39, 40, 44, 33, 34, 35, 41, 42, 43, 45, 46, 47, 3, 4, 7, 9, 12, 16, 18, 22, 28, 29, 30, 31, 32, 37}` *(đã xóa vĩnh viễn `#24 Hoá Khổng Lồ` & `#27 Bước Sóng Tức Thời`; 3 chiêu Chưởng `#33/#34/#35` cố định tầm `500px` cho cả Sư phụ & Đệ tử; `#22 Makankosappo` tính `200%→500% KI` tầm `440px`; Biến hình `#28..32` giới hạn trần gọn `+10%→+30%`)*. Nhân vật **tuyệt đối không thể học hay sử dụng** bất kỳ kỹ năng Boss nào.
  - **19 Kỹ năng Độc quyền của Boss (`boss1 → boss19`, 1 cấp duy nhất)**:
    - `boss1` (`#36 Đánh thường Boss`): Sát thương `100%`, CD cố định `0.5s`, tầm cận chiến `≤ 74px`.
    - `boss2 → boss17` (`{2, 5, 6, 8, 10, 11, 13, 14, 15, 17, 19, 20, 21, 23, 25, 26}`) + `boss18` (`#48 Khiên NL Boss`, `10s`, CD `60–180s`) + `boss19` (`#49 Choáng Boss`, `5s`, CD `30–100s`): cấu hình trực tiếp trên Web Studio (`:18888`).
- **Dịch chuyển tức thời CD `5s`, Khóa tầm đấm cận chiến `≤ 74px` & Tuần tra toàn bản đồ (`10–15s`)**:
  - **Khóa chặt tầm đấm cận chiến (`≤ 74×70 px`) & Vượt địa hình vách đá/nhiều tầng**: Boss tuyệt đối **không đấm gió từ xa** và **không bao giờ kẹt trên vách đá cao / dưới chân vách đá** (`DataMain.MapDef.hasSolidObstacleBetween`). Khi Dịch chuyển tức thời (`CD = 5s`), Boss đáp thẳng xuống đúng mặt sàn `pl.y` của người chơi; khi Dịch chuyển đang hồi mà gặp vách đá hoặc lệch tầng `> 58px`, Boss tự động chuyển sang bay vọt qua đỉnh vách đá để lao xuống sàn của người chơi.
  - Trong thời gian Dịch chuyển đang hồi (`5s`), tốc độ chạy/bay của Boss (`moveSpeed = 38` ~ `340 px/s`, `flySpeed = 42` ~ `380 px/s`) chậm hơn hẳn người chơi (`650 px/s`) và mượt 60 FPS (`abx.java`, chỉ hiện tàn ảnh `aab` + âm thanh `xm.bn` đúng lúc Boss Dịch chuyển `cmd=16`), giúp người chơi yếu máu vẫn có nhịp chạy thoát ra ngoài `680px` để ăn Đậu thần.
  - Tầm phát hiện `520px`, tầm nhả mục tiêu **`> 680px`**: khi người chơi chạy thoát quá `680px`, Boss **đứng lại ngay tại chỗ đó**, nghỉ **`10–15 giây`** rồi tự động **chạy/nhảy hoặc bay lượn ngẫu nhiên sang các khu vực khác khắp toàn bản đồ** để tìm kiếm người chơi.

### 2. Cơ chế Boss Biến Hình Nhiều Phase Tại Chỗ & 10 Cơ Chế Đặc Biệt Tùy Chọn Của Boss
- **Fide Đại Đế (`#71`)**: `Fide Cấp 1 (#134)` → `Fide Cấp 2 (#135)` → `Fide Cấp 3 (#129)`.
- **Xên Bọ Hung (`#47 Vực u linh`)**: `Xên Sơ Sinh` → `Xên Bán Hoàn Thiện` → `Xên Hoàn Thiện` *(cùng **Xên Hoàn Thiện + 7 Xên Con** tại `#48 Dòng sông chết`)*.
- **Cooler (`#56`)**: `Cooler Thường (#176)` → `Cooler Hoàn Thiện (#177)`.
- **Broly (`#60..#62`)**: `Broly (#128)` → **`Super Broly Huyền Thoại (#127)`** *(kết liễu trực tiếp thu phục **Đệ tử thường** ngẫu nhiên 3 hành tinh nếu chưa có Đệ tử!)*.
- **Broly Vampa (`#63`)**: `Broly Vampa (#178)` → `Super Broly Vampa (#180)` → **`Broly Huyền Thoại Vampa (#127)`** *(Phase 3 rơi vật phẩm giao dịch/mua bán **`#337 Đệ tử ưu tú`** & **`#374 Bông tai Potara`**)*.
- **10 Cơ chế Nội tại Đặc biệt cho từng Boss (`WorldBossSpec`, chỉnh trực tiếp trên Web Studio)**:
  1. `immuneBeam` (Miễn nhiễm đòn chưởng), 2. `absorbBeamPct` (Hấp thụ đòn chưởng hồi máu — mặc định `100%` trên `APK 19 / APK 20`), 3. `maxDmgPctHp` (Giới hạn sát thương tối đa `% MaxHP` mỗi đòn), 4. `fixedDmgTaken` (Sát thương cố định nhận vào mỗi đòn, ví dụ `1` dame), 5. `drainHpPct` + `drainMinSec..drainMaxSec` (Hấp thụ `% HP` người chơi ngẫu nhiên theo chu kỳ giây), 6. `immuneCc` (Kháng khống chế Choáng/Thôi miên/Trói/Sôcôla), 7. `reflectDmgPct` (Phản sát thương `%`), 8. `berserkHpPct` + `berserkBonusDmgPct` (Cuồng nộ tăng `%` Sức đánh khi máu thấp), 9. `burnKiPct` (Đốt `% KI` mục tiêu mỗi đòn), 10. `regenIdlePct` + `regenIdleEverySec` (Tự hồi `% HP` mỗi `X` giây).
- **Luật hoạt động**: Khi HP của 1 Phase chạm `1` → rơi đầy đủ vật phẩm của Phase đó + tính hoàn thành bước nhiệm vụ của Phase đó → vào `STATE_TRANSFORMING` (`pkType = 0`) → đổi ngoại hình (`cmd=65`) + đổi tên (`cmd=79 sub=10`) + hồi đầy `100%` HP Phase kế tiếp (`cmd=52 sub=5`) → giữ nguyên bộ chiêu và tốc độ đánh.

### 5. Hệ Thống Đệ Tử (`Đệ tử thường` & `Đệ tử Ưu Tú` — `PetManager.java`)
- **Đệ tử thường (`+100%` chỉ số khi Hợp thể — bộ nhân vật gốc `#181..#183`)**: Khi người chơi chưa có Đệ tử và tiêu diệt **Super Broly**, nhận trực tiếp 1 Đệ tử ngẫu nhiên 1 trong 3 hành tinh (**`#181 Uub` Trái Đất** avatar `15225` / **`#182 Kagyu` Namếc** avatar `15224` / **`#183 Tarble` Xayda** avatar `15221`), xuất hiện ngay cạnh chủ nhân (tỉ lệ chibi `0.6f`, `playerId = -master.playerId`) và nói: **`"<Tên nhân vật>, xin hãy nhận con làm đồ đệ!"`**.
- **Đệ tử Ưu Tú (`+120%` chỉ số khi Hợp thể — bộ nhân vật gốc `#184..#186`)**: Săn từ **Phase 3 của Boss Broly Vampa (`#63`)** rơi vật phẩm **`#337 Đệ tử ưu tú`** (có thể mua bán/giao dịch); yêu cầu đang sở hữu Đệ tử đạt từ **Cấp `10` trở lên** mới sử dụng được, đổi sang Đệ tử Ưu Tú ngẫu nhiên 3 hành tinh (**`#184 Pan` Trái Đất** avatar `15222` / **`#185 Kyabe` Xayda** avatar `15223` / **`#186 Seeker` Namếc** avatar `15226`) có tư chất tăng trưởng vượt trội và cộng **`120%` chỉ số** khi Hợp thể.
- **Khóa cứng Avatar HUD & Xem trực tiếp Thông tin + Đồ đạc + Kỹ năng khi ấn vào HUD Đệ tử**:
  - Thanh HUD mục tiêu của Đệ tử luôn cố định chân dung Đệ tử (`15221..15226`) trong mọi trạng thái (kể cả khi Đệ tử mặc giáp hay biến khỉ `#7` sang hình Oozaru `#1`, tuyệt đối không bị đổi sang mặt Goku `10287`).
  - Khi ấn vào thanh HUD của bất kỳ Đệ tử nào (`pl.a < 0`), Client **không bao giờ bật menu Kết bạn / Giao dịch / Thách đấu / Chat riêng** mà mở thẳng bảng **Thông tin + Đồ đạc (6 ô) + Kỹ năng** của Đệ tử đó (mở ngay tab `[Đệ tử]` trên `aod` nếu là Đệ tử của mình, hoặc bảng `Thông tin đệ tử` `cmd=53` `aps`/`apt` nếu là Đệ tử của người chơi khác).
- **Kỹ năng, Trang bị, AI Chiến đấu chuẩn 1:1 `Pet.java` Ngọc Rồng Online (`CD Chưởng cố định 1.0s`, Đi bộ trên mặt đất), Tỉ lệ mở skill chia đều `1/3`, Cộng Tiềm năng `increasePoint` chuẩn NRO & 2 Cơ chế Hợp thể loại trừ lẫn nhau**:
  - Tích hợp 100% khung giao diện Đệ tử trong bảng Nhân vật chính (`aod.java`, `cmd=99`, `cmd=100 sub=0..4`, mặc/tháo chuẩn **6 ô trang bị hiển thị (`Áo, Quần, Găng, Giày, Cải trang, Ván bay`) + hỗ trợ mặc `#27 Giáp luyện tập` (`storageSlot = 7`)** qua `cmd=41 sub=12/13`), tự mở 4 ô kỹ năng với **tỉ lệ mở/đổi chia đều `1/3` (`33.33%`) tuyệt đối không thiên vị**:
    - **Ô 1 (`Lv.1`)**: `#1 Dragon`, `#38 Demon`, `#39 Galick` (`1/3` mỗi chiêu)
    - **Ô 2 (`Lv.10`)**: `#33 Kamejoko`, `#34 Masenko`, `#35 Antomic` (`1/3` mỗi chiêu, **CD cố định `1000ms` (`1.0s`)** trên Đệ tử ở mọi cấp)
    - **Ô 3 (`Lv.25`)**: **`#37 Tái tạo năng lượng`, `#3 Thái Dương Hạ San`, `#44 Liên hoàn`** (`1/3` mỗi chiêu)
    - **Ô 4 (`Lv.40`)**: **`#7 Biến khỉ`, `#43 Đẻ trứng`, `#16 Khiên năng lượng`** (`1/3` mỗi chiêu)
  - **Cơ chế tự phân bổ Điểm tự do 4 chỉ số (`Max Lv.80`) cho Đệ tử (`PetManager.autoSpendPetPotential`)**: dùng chung hệ quy đổi 4 chỉ số với Sư phụ (`+1 điểm` tự tăng cả 4 chỉ số + `+10 điểm tự do`/cấp; `1đ HP = +400`, `1đ KI = +400`, `1đ SD = +20`, `1đ CM = +0.1%`), tự động chia cân bằng `35% HP · 20% KI · 40% Sức đánh · 5% Chí mạng` để Đệ tử luôn tăng trưởng mượt và không bao giờ kẹt điểm vào Chí mạng.
  - **AI Đa Mục Tiêu `1000px` / `300px`, Chưởng `500px` Làm Đòn Farm Chính (Hết KI Mới Áp Sát Đấm), Đánh Quái Bay, Nổi Giận Trả Thù & Boss Tấn Công / Làm Choáng Đệ Tử Như Người Chơi (`PetManager.java`, `GameWorld.java`, `BossAiManager.java`, `abx.java`, `version_skill v189`)**:
    - **Đồng bộ tầm Chưởng `500px` cho cả Sư phụ & Đệ tử (`#33 Kamejoko / #34 Masenko / #35 Antomic`)**: khi Đệ tử đã mở Chiêu 2 và đủ KI, Đệ tử **giữ khoảng cách tầm xa xả Chưởng liên tục mỗi `1.0s` làm đòn farm chính** (tuyệt đối không lao vào đấm xen kẽ; nếu mục tiêu ở ngoài `500px` / lệch độ cao / khuất tường thì dịch chuyển tới cự ly đứng bắn tầm xa `~260px` rồi bắn tiếp). Chỉ khi **chưa mở Chiêu 2** hoặc **không đủ KI dùng Chiêu 2 nhưng Chiêu 1 vẫn đủ KI** thì Đệ tử mới xin đậu thần và chuyển sang áp sát cận chiến (`gapX = 36px` + Đấm / Liên hoàn), có lại KI tự quay về farm bằng Chưởng.
    - **`Tấn công` (`status=1`, tầm **`1000px`** quanh sư phụ)** & **`Bảo vệ` (`status=2`, tầm **`300px`** quanh sư phụ)**: quét sạch toàn bộ quái còn sống (cả quái mặt đất lẫn quái bay `moveType == 2`), dịch chuyển nhanh (`CD 0.85s`, `cmd=16`) sang con tiếp theo ngay khi con cũ gục.
    - **Boss coi Đệ tử như 1 Người chơi thực thụ (`BossAiManager`)**: Boss tự động bắt mục tiêu, dịch chuyển, dồn đủ 19 chiêu thức (cận chiến, chưởng, AoE, đốt KI, hấp thụ máu) và **làm choáng Đệ tử (`#49 Choáng Boss` hiện sao choáng `37..40` & khóa cứng tư thế `xp.m`)** y hệt người chơi thật.
    - **Nổi giận trả thù khi Sư phụ bị Người chơi hoặc Boss tấn công**: khi đang ở `Tấn công` hoặc `Bảo vệ` mà Sư phụ bị bất kỳ **Người chơi PK** hoặc **Boss** nào tấn công, Đệ tử lập tức hiện bóng thoại **`"Ngươi làm ta nổi giận rồi, <tên>"`**, bỏ toàn bộ quái đang farm và khóa chặt kẻ đó làm mục tiêu ưu tiên số 1 chừng nào mục tiêu còn nằm trong vùng `1000px` (`Tấn công`) hoặc `300px` (`Bảo vệ`) quanh sư phụ.
    - **`Đi theo` (`status=0`)**: theo sát sư phụ + dạo bước `moveIdle`; **`Về nhà` (`status=3`)**: chào `"OK con về, bibi sư phụ"` đi bộ về rồi thu hồi; hỗ trợ lệnh chat **`tan cong / bao ve / ve nha / di theo / hop the`**; khi kiệt sức `HP <= 0` **để lại ảnh linh hồn `xp.h` tại chỗ cho đến lúc hồi sinh** (`30s` hoặc sư phụ ăn Đậu thần / Táo xanh).
  - **2 Cơ chế Hợp thể loại trừ lẫn nhau & Hồi chiêu `10 phút` sau khi tách Hợp thể thường (`PetManager.java`, `PlayerAccount.getFusionCharDataId`)**:
    1. **Hợp thể thường (`Lưỡng Long Nhất Thể`, `fusionType = 1`, `10 phút`, giữ khi chết & thoát game qua `fusionRemMs`)**: kích hoạt qua nút **`[Hợp thể]` trong trạng thái Đệ tử** hoặc chat **`hop the`** — phát hiệu ứng **`15637..15646` (`zo`)**, hiện **icon `#15848` đếm ngược `10p`**, có **2 dạng** (`#190` Namếc Piccolo & `#192` Gogeta). **Đang Hợp thể thường không thể dùng `#374 Bông tai`; sau khi tách Hợp thể thường phải chờ hồi chiêu `10 phút` (`luongLongCdRemMs`) mới Hợp thể thường tiếp được.**
    2. **Hợp thể Bông tai (`#374 Bông tai Potara`, `fusionType = 2`, vĩnh viễn)**: kích hoạt/tách duy nhất khi **sử dụng `#374 Bông tai` ở Hành trang** — phát hiệu ứng **`15647..15656` (`zp`)**, hiện **icon `#15849` vĩnh viễn**, có **5 dạng riêng cho 5 nhân vật** (`#244` Goku, `#243` Vegeta, `#188` Piccolo, `#246` Gohan, `#189` Trunks). **Đang Hợp thể Bông tai khóa toàn bộ nút đổi trạng thái / Hợp thể thường của Đệ tử.**

### 3. Cơ chế Đặc Biệt: Xên Hoàn Thiện & 7 Xên Con (`#48 Dòng sông chết`)
- Khi **Xên Hoàn Thiện** tụt xuống **`≤ 50% HP`** lần đầu: tung xúc xắc **`50%` tỉ lệ**:
  - **Kích hoạt (`50%`)**: Triệu hồi **7 Xên Con** quanh võ đài; bản thân Xên Hoàn Thiện chuyển sang `STATE_CELL_WAIT_JR` (`pkType = 0` — máu trắng đứng im như NPC, chỉ click xem tên/máu, không nhận sát thương). Khi cả 7 Xên Con bị tiêu diệt → Xên Hoàn Thiện bật lại `pkType = 3` lao ra đánh tiếp `50% HP` còn lại.
  - **Không kích hoạt (`50%`)**: Đánh thẳng tới chết không gọi Xên Con.

### 4. Cơ chế Hành Tinh Cold (`#54 → #52 → #53 → #55 → #56`)
- Bước vào bất kỳ map nào thuộc `#52..#56`:
  - **Chưa mặc Cải trang cấp cao chống lạnh**: bị debuff **`-50% MaxHP` & `-50% Sức đánh`** kèm cảnh báo lạnh.
  - **Đang mặc Cải trang cấp cao chống lạnh** *(chỉ nhóm Cải trang cấp cao / hệ băng giá như Cooler, Frieza, Snow/Broly Vampa, SSJ4, Jiren, Omega... — KHÔNG phải mọi Cải trang sơ cấp đều miễn nhiễm)*: giữ nguyên `100%` chỉ số.
- Rời khỏi `#52..#56`: tự động hồi lại `100%` chỉ số bình thường.

---

## 5. Bảng Trạng Thái Triển Khai Hiện Tại (Live Checklist)

### `[x]` ĐÃ HOÀN THÀNH TRONG MÃ NGUỒN
- `[x]` **Quy hoạch Toàn Bộ Hệ Thống Map, Cổng Kết Nối, Cộng Điểm 4 Chỉ Số & Cơ Chế Đập Đồ `Max Lv.80` (`version_resources v171`, `version_item v146`, `version_skill v188`)**:
  - **Map & Cổng kết nối (`WorldRegions.java`, `WorldConfig.java`, `QuestManager.java`)**: đồng bộ 100% các nhánh Trái Đất (`#6→#7→#8→#9→#10→#28`, Thành phố `#9→#20→#22→#21`, Sa mạc Manta `#8→#33→#29→#30→#31→#32`, Núi đá & Karin `#9→#40→#41→#42→#43→#16→#17→#18` + `#19 Rừng Karin` Lính canh mở Doanh Trại `#38..#70`, Vực U Linh `#43→#44→#45→#46→#47→#48`), Namếc & Chiến trường Fide (`#1..#5`, `#2→#23→#24→#25→#26→#27→#71`), Xayda (`#11..#15`, Bardock `#13` đi Kanassa `#49..#51`, Vua Vegeta `#13` đi Vampa `#60..#65`), và Vùng Tuyết Cold (`#54→#52→#53→#55→#56`).
  - **Hệ thống `Max Lv.80` (`80 Tỷ SM`) & Cộng Điểm 4 Chỉ Số (`PlayerAccount.java`, `PetManager.java`, `PacketWriter.java`, `aop.java`, `aok.java`, `Studio/server.mjs`, `Studio/public/index.html`)**: mỗi cấp tự tăng `+1 điểm` cả 4 chỉ số + nhận `+10 điểm tự do` (`1đ HP = +400`, `1đ KI = +400`, `1đ SD = +20`, `1đ CM = +0.1%`, hiển thị số thập phân `0.1%` qua `aop.fmtTenthsPct` và hỗ trợ cộng `+1 / +10 / +100 điểm` trên `aop.java`); giới hạn Cải trang `+20% → +30%`, Biến Hình `#28..#32` `+10% → +30%`, Hợp thể tính riêng chỉ số Sư phụ & Đệ tử rồi mới cộng gộp (không nhân chéo `%`).
  - **Cơ chế & Giao diện Đập Đồ đồng bộ 100% tại Thầy Bói Baba `#10` (`ForgeSystem.java`, `PlayerAccount.java`, `GameWorld.java`, `WorldConfig.java`, `QuestManager.java`, `BossAiManager.java`, `Client/patch_src/agh.java`, `all.java`, `amc.java`, `asi.java`, `asz.java`, `asd.java`, `asu.java`, `ase.java`, `asv.java`, `asg.java`, `asx.java`, `ary.java`, `asp.java`, `arx.java`, `aso.java`)**: áp dụng cho 5 món chuẩn (`#1 Áo`, `#2 Quần`, `#3 Găng`, `#4 Giày`, `#27 Giáp luyện tập`) trên cả Sư phụ & Đệ tử — Cường hóa `+1→+7` hiển thị **`[+1]..[+7]` cạnh tên & góc phải ô đồ** (`opt 40`, `+8%/cấp` chỉ số gốc từ `createStandardEquipItem`, tự điền `#102` & `#239`), Linh Hồn Hóa tối đa **`5 sao`** (`+1 sao = +1 lỗ` mỗi lần đập, bỏ ô `[Đá bảo thạch]` thừa), Khảm cố định 7 Linh Hồn Rồng (`100%`, mở 1:1 theo `1..5 sao`), Khảm & Tháo 5 loại Đá Ngũ Sắc trên 5 ô độc lập mở sẵn không gán sao giả (`#448 Bùa gỡ đá khảm`), Ghép đá `3→1` & `10×#101 → #102` (`100%`), lọc sạch đá thừa và mở thêm Shop `"Mua Bùa & Đá bảo vệ"` tại Baba `#10`.
- `[x]` **12 Map HD mới (`#72..#83`, tổng 83 map) & Quy hoạch cổng `WorldRegions` / `WorldConfig`**:
  - Đã tạo đủ `#72..#74` (Namếc), `#75..#77` (Xayda - TP Vegeta), `#78..#82` (Tương Lai), `#83` (Võ Đài Xên) và nối chuỗi cổng trong `Server/src/tlr/server/WorldRegions.java` & `WorldConfig.java`.
- `[x]` **Hệ thống Boss Nhân Vật 101-Pose (`abh`), Tách riêng Kỹ năng Nhân Vật (`1..28`) / Boss (`boss1..boss19`), 10 Nội tại Đặc biệt của Boss & Tiểu đội (`GINYU`, `APK_19_20`, `PIC_POC_KK`, `BARDOCK`)**:
  - Đã chuẩn hóa `version_skill` (`v189`, xóa bỏ 2 kỹ năng thừa `#24 Hoá Khổng Lồ` & `#27 Bước Sóng Tức Thời`) thành **28 kỹ năng Nhân vật (`ID 1..28`, đối chiếu 1:1 `ngocrong.sql` cả 3 hành tinh: 3 chiêu Chưởng `#33 Kamejoko / #34 Masenko / #35 Antomic` khóa cứng tầm bắn cố định `500px` ở mọi cấp độ đồng bộ cả Sư phụ & Đệ tử; `#22 Makankosappo` tính chuẩn `200% → 500% KI` hành trang với tầm cố định `440px` & tiêu hao `100% KI`; `#43 Đẻ trứng` đập trứng xuống đất nảy nứt nở ra MobMe tồn tại `60s → 180s` / CD `60s → 120s` và bắn đạn qua `cmd=92 sub=96` không bao giờ kẹt chiêu đấm/chưởng Namếc; `#47 Trói` hỗ trợ giữ dây cả khi đang bay trên không với đầu tia căn chuẩn chính giữa 2 bàn tay và pose Khỉ `8666/8667`, **ngắt chiêu ngay khi di chuyển hoặc dùng kỹ năng chọn mục tiêu/tấn công, nhưng giữ nguyên dây Trói khi dùng đồng thời `#37 Tái tạo năng lượng` / `#46 Huýt sáo`**; `#9 Quả cầu kênh khi`, `#12 Tự phát nổ`, `#22 Makankosappo` tính thuần theo chỉ số hành trang/trang bị `equipMaxHp/equipMaxMp/equipAttack` không nhân buff/debuff hay chí mạng; `#16 Khiên NL` & `#48 Khiên NL Boss` nhận `-1` dame và vỡ ngay khi sát thương `> 1.5× MaxHP`)** và **19 kỹ năng độc quyền của Boss (`boss1..boss19`)** kèm **10 Cơ chế Nội tại Đặc biệt tùy chọn cho từng Boss** trên Web Studio (`Studio/public/index.html`, `Studio/server.mjs`).
  - Boss có **Dịch chuyển tức thời CD `5s`**, khóa chặt tầm đấm cận chiến `≤ 74px` (muốn đấm phải đi tới hoặc dịch chuyển tới sát người chơi, không bao giờ đấm xa), sửa triệt để lỗi bật `Kaioken Boss` làm kẹt pose mất hiệu ứng chưởng (`Client/patch_src/abm.java` `fps=8` + watchdog `0.95s`), quá tầm `680px` đứng nghỉ `10–15s` rồi đi tuần toàn bản đồ, chống rơi xuyên đất (`isSensor = false`).
- `[x]` **Đồng bộ nhiều người chơi trong cùng khu vực (`PacketWriter.java`, `GameWorld.java`, `TlrServerMain.java`)**:
  - Đồng bộ tức thì `HP / MaxHP`, `KI / MaxKI`, ngoại hình/cấp độ và trạng thái **Chết / Hồi sinh đứng dậy** hai chiều qua `cmd=52 sub=3` + `cmd=52 sub=1`.
- `[x]` **Phó bản Doanh Trại Độc Nhãn 7 phòng + 5 Boss giữ tầng 101-pose**:
  - Đã triển khai trong `Server/src/tlr/server/DoanhTraiDungeon.java` & `BossAiManager.spawnDoanhTraiInstanceBosses`: Tầng 1 `Đại tá Silver (#194)`, Tầng 2 `Đại tướng Blue (#148)`, Tầng 3 `Ninja Murasaki (#191)`, Tầng 4 `Đại tá Violet (#149)`, Hầm cuối `Buyon (#193)`. Khóa cửa từng tầng cho đến khi diệt sạch cả lính thường lẫn Boss.
- `[x]` **Hệ thống UI, HUD, Hào quang Tinh Anh/Thủ Lĩnh, Tên trên đầu, Pose trúng đòn & Hiệu ứng kỹ năng V2**:
  - Bỏ hoàn toàn thanh máu đỏ trên đầu mọi thực thể (`Client/patch_src/yf.java`); khôi phục hào quang `ahp` chuẩn Tinh Linh Rồng gốc cho **Quái Tinh Anh & Thủ Lĩnh** (`Client/patch_src/aav.java`).
  - Tên Boss đỏ khi vào chiến đấu (`Client/patch_src/abn.java`), vẽ lớp Tên & Bóng thoại ngay sát trên đỉnh lớp Nhân vật cuối cùng (`abh.aa()` → `yb.renderCharacterTopLayerFromWorldPass`, nằm **trên toàn bộ Nhân vật/Boss/NPC** nhưng **nằm dưới toàn bộ VFX chưởng, vụ nổ, hạt ánh sáng & tiền cảnh** trong `yb.java`, `yj.java`, `abd.java`, `ya.java`) kèm bảng đo chính xác đỉnh đầu thật `CHAR_HEAD_PX[249]` cho từng nhân vật/Boss.
  - Sửa lỗi mất pose trúng đòn `hurt` (`xp.m`) cho cả người chơi và Boss (`Client/patch_src/add.java`).
  - Mở rộng thanh `MyPlayerHud` (`ans.java` — tích hợp **dãy Icon `ItemTime` cỡ lớn `52px/44px` bên dưới bảng tên nhân vật kèm font `Saira-Bold` sắc nét tự quy đổi gọn đơn vị `45s / 1p5s / 1h30p / 1d5h`**, hiển thị chuẩn **icon Hợp thể Bông tai `#15849` vĩnh viễn** và **icon Hợp thể thường Lưỡng Long `#15848` đếm ngược `10p`** qua `BossEngine.java` `cmd=92 sub=99`), bỏ lớp màn hình trắng xóa khi bị choáng và khóa đứng yên/lơ lửng giữa không trung ở tư thế `hurt` (`xp.m`) kèm sao choáng quay trên đầu (`abx.java`), `PlayerTargetHud` (`ant.java` cho người chơi & NPC — **chỉ đổi Focus khi mục tiêu rời khỏi màn hình camera**), chặn phím kỹ năng `1..7` (`ann.java`) và nút đánh/ENTER (`ang.java`, `aeq.java`) tự chạy tới hoặc tương tác với NPC / Boss máu trắng, và **chuyển máu Boss sang thanh ngang rộng `760px` giữa đỉnh màn hình kèm chữ `[BOSS]`** (`anr.java`), tách dòng tên quái/Boss cách đỉnh thanh máu `10px` không bị đè chữ, số có dấu chấm hàng nghìn (`HudTextUtil.java`).
  - Bảng `Tiềm năng & Kỹ năng` chuẩn NRO (`aop.java`), Biến khỉ có hiệu ứng gồng `19–22` (`zm.java`), Kỹ năng V2 (`#33–35` chia 3 bậc kích thước đồng bộ **`Lv.1–3 = 40%` / `Lv.4–6 = 70%` / `Lv.7 = 100%`** cho cả **Tụ chưởng + Đạn bay + Vụ nổ**, riêng `#35 Antomic` Xayda dùng tư thế 2 tay dang ngang `xp.aw/xp.ax` không che mặt; cùng **`#40 Kaioken` 7 cấp chuẩn NRO `SkillPaint 63..69`** trong `V2SkillEngine.java` kết hợp hào quang lửa đỏ gốc Tinh Linh Rồng `15..18` + 14 pose/VFX HD `35311..35324.png`), cố định thông báo chết `"Bạn đã kiệt sức! Chọn hồi sinh hoặc quay về!"`.

- `[x]` **Hạng mục A — Cân bằng Level Quái (`Lv.1 → Lv.80`), Luật `ΔLv ±5` & Phân bố đều quái trên bản đồ**:
  - Đã áp dụng đường cong HP Quái chuẩn `Lv.1–80` (`300 → 500,000 HP`, `TNSM ≈ HP × 1.2`) trong `WorldConfig.computeStandardMobHp` cùng công thức `|ΔLv| ≤ 5` (`100%`), quái yếu hơn `> 5` cấp (`50%` EXP/TN), quái mạnh hơn `> 5` cấp (`125%` EXP/TN & `200%` sát thương quái) trong `GameWorld.java`.
  - Đã tinh chỉnh `WorldConfig.spawnGroundHalf` (ngưỡng bệ cứng `≥ 180px`, bệ `oneWay ≥ 200px`, lề `65px`, rải đều tối đa 2 quái/nửa map trên nhiều tầng `oneWay`, giữ chuẩn độ cao `findHighestSurfaceY + 185f` cho quái bay) để quái trải đều khắp mọi bệ/tầng trên cả 83 map.
- `[x]` **Hạng mục B — Debuff Lạnh Hành tinh Cold (`-50% HP & -50% SD`)**:
  - Đã kích hoạt debuff khi vào `#52..#56` trong `PlayerAccount.recalcStats` + `GameWorld.joinZoneAndSendMap`, kiểm tra miễn nhiễm qua `PlayerAccount.hasColdResistCostume()` (chỉ miễn nhiễm khi mặc đúng nhóm Cải trang cấp cao / hệ băng giá `#152..154, #280..281, #303..304, #310..312, #329, #380, #404..409, #411, #455..456` hoặc `levelReq >= 45`).
- `[x]` **Hạng mục C — Boss Đa Phase (N-Phase) rơi đồ từng Phase, Random 5 map Fide, Tiểu đội Tương Lai, `Xên Hoàn Thiện + 7 Xên Con` & Web Studio Full Editor**:
  - Đã nâng cấp `WorldConfig.WorldBossSpec` & `BossAiManager.BossRuntime` lên **N-Phase** rơi vật phẩm hiển thị tức thì dưới đất không cần đổi khu (`GameWorld.onMobKilled` → `cmd=20 sub=0`) & tăng tiến độ Nhiệm vụ (`QuestManager.onBossPhaseDefeated`) ngay khi kết thúc mỗi Phase (`Fide Đại Đế Cấp 1→2→3` tại `#71`, `Xên Bọ Hung Cấp 1→2→3` tại `#82`, `Cooler 2 Phase` tại `#56`, `Broly → Super Broly`, `Android 21 → Majin 21`), đồng thời khi tiến hóa sang Phase mới Boss đứng máu trắng (`pkType=0`, `STATE_PHASE_TALK`) nói lời thoại chuyển Phase trong **`3 giây`** rồi mới chuyển sang trạng thái chiến đấu máu đỏ (`pkType=3`).
  - Cho `Kiwi`, `Dodoria`, `Zarbon`, `Tiểu đội Sát Thủ Ginyu (5 người)` chọn ngẫu nhiên map trong `#23..#27` mỗi lần hồi sinh; thêm Tiểu đội `APK 19 → APK 20` (`#20`), `Pic → Poc → King Kong` (`#21`), và `Xên Hoàn Thiện + 7 Xên Con` (`#83`, cơ chế `STATE_CELL_WAIT_JR` ở `≤ 50% HP` với `50%` tỉ lệ); chuẩn hóa **thông báo Boss đúng 1 lần duy nhất**, **tự động reset đợt Boss mới sau `15 phút` không nhận sát thương** và **hồi sinh đợt mới `15 phút` sau khi Boss chết** (`respawnMinutes = 15`).
  - Nâng cấp toàn diện **Web Studio (`:18888`)**: trình chỉnh sửa Full thông số Boss (Tên, Lv, Dame, HP, Bộ skill, Thời gian hồi sinh, Đa điểm xuất hiện ngẫu nhiên, Đa Phase, Triệu hồi ngay), phân loại 20 kỹ năng Nhân vật kèm bán kính `% Map` & thông số Thời gian/Hiệu lực Buff/CC, sửa lỗi đặt Quái/NPC lên các bệ cao (`findSurfaceNearY`) và thêm trình chỉnh sửa Title + Block chặn địa hình (`version_map` trực tiếp).
- `[x]` **Hạng mục D — Chuỗi 35 Nhiệm vụ chính tuyến xen kẽ Quái từng map → Boss (`QuestManager.java`) & NPC Trung chuyển**:
  - Đã cập nhật **35 nhiệm vụ chính tuyến** theo nhịp chuẩn NRO: mỗi map đều có nhiệm vụ tiêu diệt **2 loại quái riêng biệt** (`Bước 1: Mob A → Bước 2: Mob B → Bước 3: Báo cáo`) xen kẽ giữa các Boss ở Chiến trường Fide (`NV 15–24`, `200–400 con/loại`), Thành phố Tương Lai (`NV 25–32`, `500 con/loại`: `#20 → APK 19/20 → #21 → Pic/Poc/KK → #22/#81 → #82 → Xên 3 Phase → Võ Đài Xên #83`), và Hành tinh Cold (`NV 33–35`, `500 con/loại → Cooler 2 Phase`).
  - Bổ sung hook `QuestManager.onBossPhaseDefeated(killer, bossName, defeatedPhase)` và sửa điều kiện trả nhiệm vụ hỗ trợ trọn vẹn tới `NV 35`.
- `[x]` **Hạng mục E — Hệ thống Đệ Tử Thường & Đệ Tử Ưu Tú (`PetManager.java`) + Lưu Cài Đặt & Auto Client toàn diện (`aqt.java`, `AutoSettingsExt.java`, `abj.java`, `yk.java`)**:
  - Hoàn thiện trọn vẹn **Đệ tử thường (`#181 Uub / #182 Kagyu / #183 Tarble`, `+100%` Hợp thể, nhận trực tiếp khi hạ Super Broly)** & **Đệ tử Ưu Tú (`#184 Pan / #185 Kyabe / #186 Seeker`, `+120%` Hợp thể, rơi vật phẩm `#337` từ Phase 3 Boss Broly Vampa, yêu cầu Đệ tử hiện tại `Lv.10+`)**: khóa cứng chân dung HUD Đệ tử (`15221..15226`) không bị đổi sang Goku khi biến khỉ; ấn vào HUD Đệ tử mở thẳng bảng **Thông tin + Đồ đạc (6 ô) + Kỹ năng** (không bật menu Kết bạn/Giao dịch, hỗ trợ cả Đệ tử bản thân qua `aod` lẫn Đệ tử người khác qua `cmd=53` `aps`/`apt`); tích hợp tab **`[Đệ tử]` nằm ngay cạnh `[Kỹ năng]` trong hộp thoại Nhân vật chính (`aod.java`, `aoe.java`, ẩn nút lẻ `anm.java`)**, giới hạn chuẩn **6 ô trang bị Đệ tử (`Áo, Quần, Găng, Giày, Cải trang, Ván bay`)**, 4 ô kỹ năng tự mở theo mốc `Lv.1 / 10 / 25 / 40`, **AI chiến đấu chuẩn 1:1 `Pet.java` Ngọc Rồng Online với tốc độ CD Chưởng Ô 2 cố định `1000ms` (`1.0s`) cho cả `#33 Kamejoko / #34 Masenko / #35 Antomic` đứng tầm xa bắn chưởng liên tục không chạy vào cận chiến** (`Đi theo + moveIdle` / **`Tấn công` đi farm khắp toàn bản đồ** / **`Bảo vệ` đánh trong tầm nhìn màn hình sư phụ** / `Về nhà` + hỗ trợ lệnh chat **`tan cong / bao ve / ve nha / di theo / hop the`**, đồng thời **Quái & Boss phản đòn trực tiếp lên Đệ tử**, khi chết **để lại ảnh linh hồn `xp.h` cho đến lúc hồi sinh**), và **tách riêng 2 kiểu Hợp thể (`Hợp thể thường Lưỡng Long` ở bảng Đệ tử/chat: VFX `15637..15646` `zo`, icon `#15848`, 2 dạng `#190/#192`, giữ khi chết & đóng băng thời gian khi thoát game; `Hợp thể Bông tai #374` ở Hành trang: VFX `15647..15656` `zp`, icon `#15849`, 5 dạng `#244/#243/#188/#246/#189`)**.
  - Lưu trữ bền vững toàn bộ `CÀI ĐẶT` & phím tắt qua JSON, sửa dứt điểm `Tự nhặt`, `Tự đậu` (cả sư phụ & đệ tử), `Tự táo`, `Tự đánh`, bổ sung **`[Đánh Quái]`**, **`[Đánh Boss]`**, **`[Né Boss (Đổi khu an toàn)]`** trong bảng Tự động (`aqt.java`), căn chân 248 nhân vật bằng mặt phẳng NPC (`abm.java`), và sửa triệt để lỗi kẹt trên mỏm đá cứng phía trên quái (`yk.java`, `MoveThenAttackAbh.java`, `abx.java`).

---

## 6. Cẩm Nang Kỹ Thuật & Bẫy Cần Tránh Dành Cho AI

### 6.1. Quy trình Build, Kiểm tra Bytecode & Đồng bộ Hình ảnh Chuẩn (`scripts/`)
- **Server** (`Java 11`, mã nguồn tại `Server/src/tlr/server/*.java`):
  ```powershell
  python scripts/build_server.py
  ```
- **Client** (`Java 8` trên nền `Client/game.jar.bak_tlr103` + `patch_ady_v2.py` + `package_client_v2.py` + **`-Xverify:all`** bắt buộc):
  ```powershell
  python scripts/build_client.py
  ```
- **Hình ảnh & Âm thanh đang dùng (`Assets_Game/` — Kho gốc DUY NHẤT, cả Server, Client, Studio & APK đều đọc trực tiếp, xóa bỏ hoàn toàn `Server/resources/` & `Client/resources/`)**:
  ```powershell
  python scripts/sync_assets.py
  ```
  - **Nguyên tắc "Sửa 1 chỗ" (Không dùng chung frame chéo giữa các bộ)**: Mỗi Nhân vật / Cải trang / Boss / Đệ tử / Hợp thể / Quái / NPC / Kỹ năng / Map đều gom trọn toàn bộ ảnh của riêng nó (`Icon đại diện + Ảnh linh hồn khi chết + Toàn bộ Pose/VFX/Nền`) vào cùng 1 thư mục kèm file `mo_ta_*.json` chú thích từng số:
    - `1CCCSS.png` (`100100..126699`): `01_NhanVat_CaiTrang_Boss/` (`01_Goku` .. `08_Boss_Va_Cai_Trang`, `00` = Avatar/Icon Cải trang `type==6`, `01..02` = Linh hồn chết, `03..98` = Pose, `99` = Icon phụ).
    - `2MMMSS.png` (`200101..216399`): `02_Quai_Mob/` (`001..163`, tách biệt từng bộ quái).
    - `3NNNSS.png` (`300100..304399`): `03_NPC/` (`00` = Avatar tròn HUD, `01..09` = Pose đứng, `10` = Chân dung).
    - `4TTIII.png` (`401001..475488`): `04_Vat_Pham/` chia khớp 1:1 thành 46 thư mục Loại (`01_Ao` .. `75_Vat_Pham_Nhiem_Vu`, `TT` = mã Loại, `III` = mã Item — VD: `#193 Đậu thần` → `414193.png`, `#374 Potara` → `444374.png`; riêng 27 món đồ đeo có hoạt ảnh như `#17 Thú cưỡi`, `#36 Pet bay`, `#37 Đeo lưng`, `#40 Logo clan`, `#46 Danh hiệu`, `#48 Hồn ma Gotenks` có thư mục con riêng chứa trọn Icon hành trang + các frame bay/lấp lánh `4TT8xx.png`).
    - `5KKKSS.png` (`500100..509199`): `05_Ky_Nang_VFX/` (`00` = Icon kỹ năng & HUD, `01..99` = Pose/Sóng/MobMe/Hợp thể `zo`/`zp`).
    - `6MMMLL.png` (`600101..608499`): `06_Ban_Do_Map/` (`001..084`, tách biệt nền & cảnh động `agr` riêng cho từng Map, mọi PNG `< 2 MB`).
    - `7xxxxx.png` (`700000..735305`) & `08_Am_Thanh_Va_Hat/`: `719` icon Giao diện & Hiệu ứng hệ thống gốc (`acx.java` tự động ánh xạ O(1) `700000 + id`), bảng tiềm năng `735301..735305`, khung `mainimg/*`, hạt, SFX, BGM — **không còn bất kỳ file ảnh `< 100000` nào trong `resources/icon/`**.
  *(Toàn bộ kho icon cũ & ảnh chưa dùng được cất tại `Tham_Khao/Assets_ThamKhao/`, tuyệt đối không tự ý đưa vào game khi chưa yêu cầu; bản cài Android nằm tại `Releases/TLR_Online.apk`, đóng gói qua `python scripts/build_tlr_apk.py`.)*
- **Android APK Full Tài Nguyên (`TLR_Online.apk` ~545 MB đồng bộ 1:1 với bản PC, tự tải bù ảnh mới & khóa mượt chuẩn `60 FPS` VSync)**:
  - Đóng gói sẵn trọn bộ **18,378 tệp hình ảnh/âm thanh/bản đồ** (`assets/resources/...` dạng `ZIP_STORED` cho `.png/.mp3/.ogg` để Android đọc trực tiếp không tốn bộ nhớ giải nén) cùng 6 tệp `version-*` mới nhất ngay trong APK — cài xong vào chơi ngay cả trên **Wi-Fi lẫn 4G** mà không cần tải cục 500 MB lần đầu.
  - Các class hệ thống trên `Client/patch_src/` (`auy.java`, `aef.java`, `aek.java`, `acx.java`, `xk.java`, `aku.java`, `akv.java`, `akl.java`, `com/girlkun/DesktopLauncher.java`) đọc phân tầng ưu tiên `Gdx.files.local` (tài nguyên mới tải về sau này) → `Gdx.files.internal` (tài nguyên đóng gói sẵn trong APK): khi thêm/sửa ảnh mới trên Server, `acx.java` tự động tải bù (`delta sync` + `fetchMissingIconAsync` theo từng ID ảnh) lưu vào `local`; chỉ khi sửa mã nguồn logic Client mới cần cài đè APK.
  - Khôi phục vòng lặp khung hình, camera và vật lý Box2D chuẩn gốc **`60 FPS` (`VSync = true`, trần `World.step = 0.0133f`)** mượt ổn định trên cả PC lẫn Android (bỏ hoàn toàn chế độ `120 FPS`); bổ sung lớp bảo vệ chống rơi xuyên sàn `guardFloorAndMapLoad` trong `abx.java` + kiểm tra mặt đất/reset `isSensor=false` (`cmd=16`) khi qua cổng trong `GameWorld.java` & `TlrServerMain.java`; tích hợp **2 máy chủ `SV Test` (Local/LAN) & `SV Promax` (cho phép Nhập / Dán / Lưu địa chỉ IP:Port hoặc link Cloud trực tiếp trong `aku.java`, đồng bộ tên hiển thị cả bên trong lẫn ngoài màn hình Đăng nhập)** hỗ trợ đồng thời cả **Cloudflare Tunnel / Ngrok miễn phí (`ClientWsTunnel.java` ↔ `WsTcpBridge.java` `:7552` cho cả gói tin game `/ws` lẫn tải bù hình ảnh HTTPS)** và **TCP trực tiếp (`ngrok tcp`, VPS, Wi-Fi LAN)**, đóng gói qua Google `D8` + `zipalign` + ký phát hành riêng `tlr_release.jks` (V2/V3).
- **Trang Chủ Chính Thức, Đăng Ký Tài Khoản Web, Tự Động Trỏ Link `SV Promax` & Đồng Bộ Nhân Vật 2 Chiều PC ↔ Cloud (`https://anhsuyyy.github.io/tinh-linh-rong/`)**:
  - **Web Portal (`d:\VibeCode\TLR\WebPortal` -> Public Repo `anhsuyyy/tinh-linh-rong`)**: hiển thị trực tiếp trạng thái `🟢 ĐANG ONLINE (PC Server / GitHub Cloud)`, số người chơi, tổng tài khoản, cẩm nang lộ trình `Lv.1 → Lv.80`, và form **Đăng ký tài khoản / Đổi mật khẩu** gọi thẳng `POST /api/register` & `/api/change-password` trên `TlrServerMain.java`.
  - **Tự động điều hướng `SV Promax` không cần dán IP (`Client/patch_src/aek.java`, `aku.java`)**: khi mở game hoặc bấm `SV Promax` / `[Tự động]`, Client tự tải `server.txt` mới nhất từ `raw.githubusercontent.com/anhsuyyy/tinh-linh-rong/main/server.txt` (dự phòng `anhsuyyy.github.io`), kèm nút `[Trang chủ ĐK]` mở thẳng trang đăng ký.
  - **Đồng bộ dữ liệu nhân vật 2 chiều `data/players/*.json` & Cloud Server (`Chay-Online-PC-Dong-Bo.bat` / `tools/pc_online_sync.ps1` ↔ `d:\VibeCode\TLR\CloudDeploy` / `anhsuyyy/tlr-online-server`)**: trước khi bật Server (trên PC hay trên GitHub Codespaces) đều tự `git pull` kéo bản lưu nhân vật mới nhất về trước khi nạp RAM, tự đẩy link `trycloudflare.com` mới lên `anhsuyyy/tinh-linh-rong/server.txt` + `server.json`, và tự động lưu đẩy `data/players/*.json` lên GitHub mỗi `45 giây` (cũng như ngay khi tắt Server) để chuyển đổi qua lại giữa PC và GitHub Cloud không bao giờ lệch hay mất dữ liệu nhân vật.

### 6.2. Bảng đối chiếu Class Obfuscated (`ClientSrc` v1.0.2 vs `game.jar.bak_tlr103` v1.0.3)
> [!WARNING]
> Thư mục `ClientSrc/obf/` là bản decompile v1.0.2 để đọc tham khảo logic, còn file thực chạy là **`Client/game.jar.bak_tlr103` (v1.0.3)**. Một số class từ vần `ah..` trở đi đã dịch tên trong `tlr103` — **LUÔN dùng `javap -cp Client/game.jar.bak_tlr103 -p <class>` trước khi viết patch Client!**

| Vai trò Class | Tên trong `ClientSrc` (v1.0.2) | Tên thật trong `tlr103` (`game.jar`) | Ghi chú quan trọng |
| :--- | :---: | :---: | :--- |
| Màn hình thế giới (`GameScreen`) | `ajo` | **`ajx`** | `ajx.k()` trả về `ye` (UI Stage); `ye.bc()` trả về hộp thoại `alv` đang mở |
| Bảng điều khiển chính (`GamePanel`) | `amw` | **`anf`** | Chứa `ans c`, `ant s`, `anr t` |
| Thanh HUD bản thân (`MyPlayerHud`) | `anj` | **`ans`** (`ans$a`) | Dùng `NinePatch(region99, 195, 30, 0, 0)` |
| Thanh HUD mục tiêu Người chơi & NPC (`PlayerTargetHud`) | `ank` | **`ant`** (`ant$a`) | Hiển thị Người chơi thật, **Avatar tròn HD + Tên NPC (`35201..35240`)**, chỉ nhả Focus khi mục tiêu rời khỏi màn hình camera |
| Thanh HUD ngang mục tiêu Quái & Boss (`MobTargetHud`) | `ani` | **`anr`** | Quái Mob (`520px`) & Boss 101-pose (`760px` kèm chữ `[BOSS]`) |
| Nút Kỹ năng (`1..7`) / Nút Đánh / Bàn phím | `ane` / `amx` / `aeq` | **`ann`** / **`ang`** / **`aeq`** | Chặn phím `1..7` chạy tới / tương tác NPC & Boss máu trắng (`pkType=0`) |
| Tự chạy vào tầm đánh (`PlayerAttack` / `TaskGame`) | `abj` / `yk` | **`abj`** / **`yk`** / **`MoveThenAttackAbh`** | Đồng bộ bán kính kỹ năng Client–Server, tự chạy/bay vào tầm rồi tung chiêu trên cả Quái & Boss |
| Hộp thoại (`Dialog`) & Bảng Kỹ năng (`SkillTab`) | `alm` / `aog` | **`alv`** / **`aop`** | |
| Thông tin nhân vật (`PlayerInfo` trên `abh.t`) | `aib` | **`aih`** | `abh.t.d.f` là `pkType` (`0` = trắng, `3` = Boss đỏ) |
| Trạng thái hiệu ứng kỹ năng (`abh.v`) | `aic` / `ais` | **`aii`** / **`ajb`** | |
| Dữ liệu hoạt ảnh nhân vật (`CharacterData`) | `ahz` | **`aif`** (`aie`) | `1..248` bộ hoạt ảnh (101 clips/bộ) |
| Bảng màu giao diện (`Assets`) | `ako.a` | **`akx.a`** | Ví dụ màu chữ nâu: `akx.a.d` |
| Mô hình hoạt ảnh nhân vật (`PlayerModel`) | `abm` | **`abm`** | Đã vá `kaioken` `fps=8` + watchdog `0.95s` chống mất VFX chưởng |
| Hoạt ảnh khung hình (`GirlkunAnimation`) | `add` | **`add`** | Đã vá giữ 1-frame `hurt` (`xp.m`) trong `0.22–0.26s` |
| Bảng Cấu hình, Tự động, Tải dữ liệu, Camera & Màn hình nền (`ConfigurationTable` / `TuDongTable` / `SplashPanel` / `DataDownloadPanel` / `CameraUtils` / `GirlkunScreen`) | `aqb` / `aqh` / `akm` / `akc` / `aue` / `ajp` | **`aqn`** / **`aqt`** / **`akv`** / **`akl`** / **`aut`** / **`ajy`** | Giữ nguyên vòng lặp chuẩn gốc **`60 FPS` (`VSync = true`)**; `aqt` tích hợp `[Đánh Quái]`, `[Đánh Boss]`, `[Né Boss]` |
| Giao diện Nhân vật, Đệ tử & Xem thông tin (`GenericPanel` / `PetDialog` / `CharacterTableV2` / `ButtonPet` / `PetTab` / `PetInfo` / `PetSkill` / `InfoPlayerPanel` / `InfoPlayerTab`) | `anu` / `ant` / `anx` / `and` / `aof` / `aob` / `anz` / `apg` / `aph` | **`aod`** / **`aoe`** / **`aog`** / **`anm`** / **`aoo`** / **`aok`** / **`aoi`** / **`aps`** / **`apt`** | Tab `[Đệ tử]` tích hợp thẳng vào `aod`; ấn HUD Đệ tử mở thẳng `aod` (Đệ tử mình) hoặc `aps`/`apt` `cmd=53` (Đệ tử người khác) hiển thị đủ Đồ đạc 6 ô + Thông tin + Kỹ năng |
| Hệ thống Vật phẩm & 6 Giao diện Đập Đồ Baba `#10` (`Item` / `SlotItem` / `BagTable` / `PopupInfoItem` / Cường hóa / Linh Hồn Hóa / Khảm Linh Hồn / Khảm 5 Đá / Ghép Đá Khảm / Ghép Đá Cực Quang) | `agd` / `alc` / `alt` / `atb` / `art+ask` / `aro+asf` / `arp+asg` / `arr+asi` / `arj+asa` / `ari+arz` | **`agh`** / **`all`** / **`amc`** / **`atq`** / **`asi+asz`** / **`asd+asu`** / **`ase+asv`** / **`asg+asx`** / **`ary+asp`** / **`arx+aso`** | Dùng `aod.resolveObfEnum("alv$d" \| "atq$e" \| "atq$b", ...)` để tránh bẫy trùng tên biến trong `alv` & `atq`; `opt 40` = `[+1]..[+7]`, `opt 3` = `1..5 sao` |
| Thanh máu trên đầu / Giữ tên / Lớp trước | `yf` / `yj` / `yb` | **`yf` / `yj` / `yb`** | Giữ nguyên tên giữa 2 bản |

### 6.3. Các bất biến kỹ thuật CẤM làm hỏng
1. **CẤM gửi `true` ở boolean thứ 5 của `cmd=82` khi Boss ở mặt đất**: Trên Client (`ady.m` → `abh.b(boolean)`), tham số này bật `Box2D fixture.setSensor(true)` khiến trọng lực kéo Boss rơi thẳng xuyên qua sàn đất! Luôn gửi `false` và đồng bộ `cmd=16` khi Boss đáp đất / leo bậc cao (`>= 34px`).
2. **CẤM trộn lẫn Kỹ năng Nhân Vật (`ID 1..28`) và Kỹ năng Boss (`boss1..boss19`)**: Nhân vật chỉ được học/dùng 28 kỹ năng `{1, 38, 39, 40, 44, 33, 34, 35, 41, 42, 43, 45, 46, 47, 3, 4, 7, 9, 12, 16, 18, 22, 28, 29, 30, 31, 32, 37}` (đã gỡ vĩnh viễn `24 Hoá Khổng Lồ` & `27 Bước Sóng Tức Thời`); Boss chỉ dùng 19 kỹ năng độc quyền `{36, 2, 5, 6, 8, 10, 11, 13, 14, 15, 17, 19, 20, 21, 23, 25, 26, 48, 49}` (1 cấp duy nhất, `bossSkillConfigs` cấu hình riêng tích chọn CD Ngẫu nhiên `minCdSec–maxCdSec` hoặc Cố định `cdSec` + `durationSec` trên Studio). Boss muốn đấm cận chiến bắt buộc ở trong tầm `≤ 74px` (đi tới hoặc Dịch chuyển CD `5s`).
3. **CẤM bật lại `yf` (thanh máu đỏ trên đầu) hoặc hào quang cố định của Boss (`BossEngine` / `ssjLevel > 0`)** — chỉ giữ hào quang `ahp` gốc trên Quái Tinh Anh (`variantId=1`) & Thủ Lĩnh (`variantId=2`) trong `aav.java`.
4. **Giữ nguyên thứ tự vẽ thân nhân vật & VFX gốc của game**: Vẽ lớp tên/bóng thoại (`yj`, `ya`) ngay sau thực thể nhân vật cuối cùng (`abh.aa()`) thông qua `yb.renderCharacterTopLayerFromWorldPass` — lớn hơn lớp Nhân vật/Boss/NPC nhưng **nhỏ hơn lớp Đạn chưởng (`acb`), Vụ nổ & VFX (`zy`, `abf`)** để hiệu ứng nổ che phủ tên tự nhiên; giữ độ cao đỉnh đầu thật `CHAR_HEAD_PX`, không tự đẩy lệch dòng tên khi 2 nhân vật đứng cạnh nhau.

---

## 7. Nhật Ký Cập Nhật Cơ Chế (Changelog Gần Nhất)

- **2026-12-06 (Khóa Nền Tảng `main` Cơ Bản Chuẩn — `Chiến Binh Rồng Online`, Nâng Cấp Hệ 5 Chỉ Số Thêm `Giáp gốc`, Rút Gọn 4 Ô Trang Bị & Máy Quét Hồi Quy Tự Động `verify_game.py`)**:
  - **Nâng cấp Hệ thống 5 Chỉ Số gốc (`PlayerAccount.java`, `PacketWriter.java`, `GameWorld.java`, `aop.java`, `aga.java`)**: mỗi khi lên `+1 Level` tự động cộng `+1 điểm` vào **cả 5 chỉ số** (`HP +400`, `KI +400`, `Sức đánh +20`, **`Giáp +2`**, `Chí mạng +0.1%`) + nhận `+10 điểm tự do`; bổ sung dòng **`Giáp gốc` (`735304.png`)** vào bảng Tiềm năng (`+1 / +10 / +100 điểm`) và sửa đồng bộ mảng `aih.ai[1..5]` / `aih.aj[1..5]` trong `aga.java`.
  - **Cô lập Bản `main` Tinh Gọn Chống Lỗi Chéo (`FeatureFlags.java`, `aog.java`, `aod.java`, `amc.java`, `aqt.java`, [docs/feature-status.md](docs/feature-status.md))**: khóa chặt `STRICT_4_EQUIP_SLOTS = true` chỉ hiển thị & mặc đúng **4 món cơ bản (`Áo, Quần, Găng, Giày`)**, rút gọn Cửa hàng NPC còn 2 tab (`Trang bị` 4 món & `Vật phẩm` cơ bản), ẩn hoàn toàn Ván bay / Thú cưỡi / Cải trang / Pet bay và tạm đóng công tắc Đệ tử (`ENABLE_PETS`), Đập đồ (`ENABLE_FORGE`), Boss (`ENABLE_WORLD_BOSSES`), Phó bản (`ENABLE_DOANH_TRAI`), Nhiệm vụ dài (`ENABLE_STORY_QUESTS`) để mở dần từng nhánh `feature/*` riêng.
  - **Thiết lập Máy Quét Lỗi Chéo Tự Động (`scripts/verify_game.py` + `RegressionSmokeVerifier.java`)**: kiểm tra tự động `213` điều kiện bất biến trên RAM (71 Map gốc, NPC V2, 5 Chỉ số + Giáp, Mở cấp `50-60-70-80`, 28 Kỹ năng, 4 Ô trang bị, Bytecode `-Xverify:all` trên `3,283` class).

- **2026-12-06 (Quy hoạch NPC Chuẩn V2 trên 71 Map Gốc, Tách đôi Đập Đồ `Bà Hạt Mít #28` vs `Quốc Vương Namek #4`, Mở Giới Hạn Level `50-60-70` & Bỏ Bùa)**:
  - **Quy hoạch NPC gọn chuẩn V2 (`WorldConfig.java`, `QuestManager.java`)**: Rương đồ (`#23`) chỉ đặt ở 3 nhà khởi đầu (`#6, #1, #11`); chuyển `#25 Mr. Satan` sang `#28 Đảo Kame`; ẩn sạch NPC trang trí thừa; đồng bộ NV 25–31 trả cho `#41 Trunks Tương Lai` (`#20`) và NV 33–35 trả cho `#36 Suno` (`#54`); bỏ hoàn toàn chức năng Bùa.
  - **Tách đôi Đập Đồ & Thêm Mở Giới Hạn Level (`PlayerAccount.java`, `GameWorld.java`, `PacketWriter.java`)**: `#10 Bà Hạt Mít` (`#28 Đảo Kame`) chuyên Cường hóa `+1→+7`, Khảm/Tháo 5 Đá, Ghép Đá; `#8 Quốc Vương Namek` (`#4 Đảo Guru`) chuyên Linh Hồn Hóa `1→5 sao`, Ép 7 Linh Hồn Rồng và **Mở giới hạn Level 3 mốc `50 → 60 → 70 → 80 MAX`** (Mở thường miễn phí đếm ngược `5h / 6h / 7h` online hiển thị icon `#300800` dưới HUD, thoát game tạm dừng; hoặc Mở nhanh tức thì `100 / 150 / 200 Ngọc xanh`).

- **2026-12-06 (Chuẩn hóa về đúng `71` Bản Đồ Gốc Tinh Linh Rồng `#1..#71` — `version_map v118` & Tạm ẩn toàn bộ NPC chờ duyệt quy hoạch mới)**:
  - Đối chiếu `_backup_setup102/version_map` và gỡ bỏ 13 map chế thêm (`#72..#84`, cất tài nguyên vào `Tham_Khao/Assets_ThamKhao/Ban_Do_Du_Phong_072_084/`), giữ chuẩn **71 bản đồ gốc Tinh Linh Rồng (`#1..#71`)** kèm 100% `168` Quái & `43` mẫu NPC trong `version_map v118`, nối liền mạch nhánh Kugan (`#49 → #50 → #51 → #57 → #58 → #59`) và đồng bộ nhãn `71 Bản Đồ` trên Web Studio (`Studio/public/index.html`).
  - Tạm ẩn toàn bộ NPC xuất hiện trên bản đồ (`MAP_NPCS.clear()` trong `WorldConfig.java`) để rà soát và duyệt lại toàn bộ vị trí, bản đồ & chức năng của từng NPC.

- **2026-12-06 (Quy hoạch lại toàn bộ `Assets_Game/` theo mô hình Tự Chứa Từng Thực Thể "Sửa 1 Chỗ" & Chuẩn hóa Hệ Mã ID 6 Chữ Số `1CCCSS .. 6MMMLL` đồng bộ 6 bảng `version_*`, Server, Client & Studio)**:
  - **Xóa bỏ hoàn toàn cơ chế dùng chung frame chéo (`000_Frame_Dung_Chung`)**: tách độc lập 100% tài nguyên cho từng bộ trong `266` Nhân vật/Cải trang/Boss/Đệ tử/Hợp thể (`01_Goku` .. `08_Boss_Va_Cai_Trang`, mỗi thư mục chứa trọn `1CCC00.png` Avatar/Icon Cải trang + `1CCC01..02.png` Ảnh linh hồn khi chết + `1CCC03+.png` Toàn bộ Pose + `mo_ta_pose.json`), `163` Quái (`2MMMSS.png`), `43` NPC (`3NNNSS.png`), `488` Vật phẩm (`400III.png` trùng khít `itemId`, riêng `76` Cải trang trỏ thẳng vào `1CCC00.png` trong thư mục nhân vật tương ứng), `49` Kỹ năng + Hợp thể (`5KKK00.png` Icon + `5KKK01+.png` VFX `V2SkillEngine.java`, `zo.java`, `zp.java`), và `84` Map (`6MMMLL.png` kèm nhân bản riêng `backgroundAnimations` `agr` cho từng map).
  - **Đồng bộ nhị phân & mã nguồn**: biên dịch lại 6 bảng `version_*`, cập nhật `vanilla_baseline.idx`, `studio-overrides.json`, `PetManager.java`, `PacketWriter.java`, `WorldConfig.java`, `BossAiManager.java`, `ant.java`, `abm.java`, `V2SkillEngine.java`, `zo.java`, `zp.java`, `scripts/sync_assets.py` và lưu trữ toàn bộ kho icon cũ vào `Tham_Khao/Assets_ThamKhao/Icon_Chua_Dung/Kho_Icon_Cu_Tham_Khao/`.

- **2026-12-06 (Nâng cấp Map HD `#84 Hành tinh Hủy Diệt` lên chuẩn Siêu Nét 1:1 Multi-Layer — `version_map v116`, `900.png` `930 KB` + `901.png` `290 KB`)**:
  - Phát hiện giới hạn cứng trong `Client/game.jar` (`agv.class`: bộ đệm đọc ảnh nền map cố định `byte[2097152]` = **`2 MB`** — ảnh `> 2 MB` sẽ tràn bộ đệm và hiện trời xanh trống).
  - Vẽ riêng **3 mảnh cận cảnh 1:1** (Bầu trời vũ trụ ghép đối xứng `1280×2`, Đại thụ + Kim tự tháp Đền Beerus 1:1 `1024×1024` không kéo giãn, Sân đá Đền Ai Cập supersampled `2752px → 2560px`) rồi nén chuẩn **PNG 256 màu Mode `P`** (`900.png` `930 KB` + `901.png` `290 KB`), căn chuẩn mặt sàn đứng `y = 205px`, thêm 2 mái hiên `oneWay` ở `y = 606px` (`version_map v116`, `WorldConfig.java`), đồng bộ vào `Assets_Game/06_Ban_Do_Map/084_Hanh_tinh_Huy_Diet/`, `Server/resources/map/backgrounds/` và `Client/resources/map/backgrounds/`.

- **2026-12-06 (Tái cấu trúc gọn dự án: Chia kho ảnh đang dùng `Assets_Game/` theo tên tiếng Việt + Hardlink 0 MB, Tách `1,955` icon dư sang `Tham_Khao/`, Đưa bộ script build về `scripts/` & Thiết lập 7 AI Skills tiết kiệm Token)**:
  - **Phân loại 100% tài nguyên đang dùng vào `Assets_Game/` (`scripts/sync_assets.py`, `Dong-Bo-Assets.bat`, `docs/architecture/asset-manifest.jsonl`)**: tách rõ 8 nhóm (`01_NhanVat_CaiTrang_Boss` 266 bộ, `02_Quai_Mob` 163 bộ, `03_NPC` 43 NPC, `04_Vat_Pham`, `05_Ky_Nang_VFX`, `06_Ban_Do_Map` 84 map, `07_Giao_Dien_UI`, `08_Am_Thanh_Va_Hat` — tổng `17,271` icon + `772` nền map) nối Hardlink về `Server/resources/` & `Client/resources/`; di chuyển `1,955` icon dư và `16` ảnh nền map không dùng sang `Tham_Khao/Assets_ThamKhao/`.
  - **Gom gọn thư mục gốc & chuẩn hóa `scripts/`**: chuyển các kho tham khảo ngoài vào `Tham_Khao/Nguon_Ngoai/`, bản cài APK vào `Releases/TLR_Online.apk`, và lưu trữ chuẩn các script build (`build_client.py`, `build_server.py`, `patch_ady_v2.py`, `package_client_v2.py`, `verify_bytecode.py`, `build_tlr_apk.py`, `sync_assets.py`) ngay trong `scripts/`.
  - **Tối ưu 7 Workspace Skills trong `.agent/skills/` & tinh gọn `AGENTS.md` / `GDD.md`**: áp dụng Progressive Disclosure để AI chỉ đọc đúng phân hệ liên quan, lưu trữ toàn bộ lịch sử cũ tại [docs/changelog-archive.md](docs/changelog-archive.md).

- **2026-12-06 (Xây dựng Trang chủ & Web Đăng ký Tài khoản `anhsuyyy.github.io/tinh-linh-rong/`, Tự động trỏ `SV Promax` về Server đang bật & Đồng bộ Nhân vật 2 chiều `PC ↔ GitHub Cloud`)**:
  - **Trang chủ chính thức & Đăng ký tài khoản trực tuyến (`d:\VibeCode\TLR\WebPortal`, `TlrServerMain.java`)**: xuất bản trang chủ `https://anhsuyyy.github.io/tinh-linh-rong/` tích hợp đèn báo trạng thái máy chủ thời gian thực, form Đăng ký tài khoản (`POST /api/register`) & Đổi mật khẩu (`POST /api/change-password`), hướng dẫn vào game và bảng lộ trình GDD `Lv.1 → Lv.80`; chặn tự tạo tài khoản ngẫu nhiên khi gõ nhầm lúc Đăng nhập (`cmd=60 sub=0`).
  - **Tự động nhận diện link Server mới nhất trên Client (`Client/patch_src/aek.java`, `aku.java`)**: `aek.refreshFromHubAsync()` & `fetchLatestHubEndpointBlocking()` tự đọc `server.txt` từ kho `anhsuyyy/tinh-linh-rong` ngay khi mở game hoặc bấm `SV Promax` / `[Tự động]`, thêm nút `[Trang chủ ĐK]` mở trình duyệt đăng ký tài khoản ngay trong màn hình Chọn máy chủ.
  - **Đồng bộ dữ liệu nhân vật 2 chiều tự động giữa PC và GitHub Codespaces (`Chay-Online-PC-Dong-Bo.bat`, `tools/pc_online_sync.ps1`, `CloudDeploy/start_online.sh`, `.devcontainer/devcontainer.json`)**: tự động kéo hồ sơ `data/players/*.json` mới nhất trước khi mở Server, tự động đẩy `data/players/*.json` lên kho Private `anhsuyyy/tlr-online-server` mỗi `45 giây` (và khi tắt máy chủ), đồng thời tự cập nhật địa chỉ `trycloudflare.com` mới lên `anhsuyyy/tinh-linh-rong` mỗi lần bật Server ở bất kỳ đâu.

- **2026-12-06 (Chuẩn hóa Server đa nền tảng Linux/Windows & Triển khai Cloud Server miễn phí trên GitHub Codespaces `anhsuyyy/tlr-online-server` không cần tên miền)**:
  - **Đa nền tảng `TlrServerMain.java` & `WsTcpBridge.java`**: tự nhận diện thư mục gốc hiện tại `./` trên Linux container (`data/versions`), chuẩn hóa đường dẫn tương đối tới `baseDir`, và mở `WsTcpBridge` trên `0.0.0.0:7552`.
  - **Đóng gói bộ `CloudDeploy` gọn nhẹ (`83.4 MB`) & Tự động hóa GitHub Codespaces (`.devcontainer/devcontainer.json`, `start_online.sh`)**: trích xuất đúng `2,407` tệp delta resource (`60 MB`) + `game-proto.jar` tinh gọn (`20 MB`) đẩy lên kho Private `https://github.com/anhsuyyy/tlr-online-server`; mỗi khi mở Codespace tự động khởi chạy Java 21 Server cùng `cloudflared` Quick Tunnel và xuất link HTTPS miễn phí vào `LINK_VAO_GAME.txt`.

- **2026-12-05 (Làm lại toàn diện Cơ chế & 6 Giao diện Đập Đồ tại Thầy Bói Baba `#10` theo chuẩn GDD §2B: Hiển thị `[+1]..[+7]` cạnh tên & góc phải ô đồ, Linh Hồn Hóa tối đa `5 sao` `+1 sao/lần` bỏ ô `[Đá bảo thạch]`, Khảm Linh Hồn 1:1 `1..5 sao`, Khảm & Tháo 5 Đá Ngũ Sắc không gán 10 sao giả, Ghép Đá `100%` & Dọn sạch đá thừa)**:
  - **Cường hóa Trang bị `+1 → +7` (`ForgeSystem.java`, `PlayerAccount.java`, `Client/patch_src/agh.java`, `all.java`, `asi.java`, `asz.java`)**: chuyển cấp cường hóa sang `OPT_UPGRADE_LEVEL = 40` để `atq` hiển thị trực tiếp **`[+1] .. [+7]` ngay cạnh tên trang bị** kèm huy hiệu `+1..+7` trên góc phải ô đồ (`all.java`), tự động chuyển đổi trang bị cũ từ `opt 2` sang `opt 40` và tính chuẩn `+8%/cấp` chỉ số gốc từ `createStandardEquipItem` (không nhân chồng, giữ nguyên dòng chỉ số phụ bẩm sinh `opt 90..99`); tự động điền `#102 Đá cực quang xanh` & `#239 Đá bảo vệ` ngay khi chọn trang bị.
  - **Linh Hồn Hóa `1 → 5 sao` & Khảm Linh Hồn Rồng `100%` (`ForgeSystem.java`, `Client/patch_src/asd.java`, `asu.java`, `ase.java`, `asv.java`)**: sửa dứt điểm lỗi nhân đôi `next * 2 = 10 sao`, khóa trần tối đa **`5 sao`** (`+1 sao = +1 lỗ Linh Hồn` mỗi lần thành công, tự động chuẩn hóa đồ `6..10 sao` cũ về `1..5 sao` và chia đều 5 bậc khung viền hào quang trong `all.java`); **xóa bỏ hoàn toàn ô `[Đá bảo thạch]` thừa** trên giao diện `asu.java`, căn giữa duy nhất 1 ô `[Trang bị]` cùng bảng hướng dẫn tỷ lệ & chi phí Vàng rõ ràng; mở khóa 5 lỗ Linh Hồn theo tỉ lệ 1:1 (`1 sao = Lỗ 1` ... `5 sao = Lỗ 5`) cho 7 Linh Hồn Rồng `#103..#109`.
  - **Khảm & Tháo 5 Loại Đá Ngũ Sắc độc lập + Ghép Đá `100%` + Dọn sạch đá thừa (`ForgeSystem.java`, `GameWorld.java`, `WorldConfig.java`, `QuestManager.java`, `Client/patch_src/amc.java`, `asg.java`, `asx.java`, `ary.java`, `asp.java`, `arx.java`, `aso.java`)**: mở sẵn cả 5 ô đá trên `asx.java` ngay khi đặt trang bị mà **không gán giả `opt 3 = 10` trên Server** (sửa triệt để lỗi đặt đồ vào Khảm Đá bị biến thành 10 sao tím), bấm vào viên đá đã khảm hiện nút **`[Tháo đá]`** bằng `#448 Bùa gỡ đá khảm`; bỏ ô `[Đá bảo vệ]` thừa ở `asp.java` (`3 viên → Cấp kế`, `100%`) và bỏ ô tích Ngọc thừa ở `aso.java` (`10 mảnh #101 → 1 viên #102`, `100%`); lọc chuẩn hành trang `amc.java`, xóa đá hồng/tím/Titan thừa khỏi bảng rơi/rương/nhiệm vụ, tự quy đổi đá cũ sang 5 màu chuẩn và thêm mục **`"Mua Bùa & Đá bảo vệ"`** tại NPC Thầy Bói Baba `#10`.

> 📚 **Xem toàn bộ lịch sử cập nhật các đợt trước tại**: [docs/changelog-archive.md](docs/changelog-archive.md)
