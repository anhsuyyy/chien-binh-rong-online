<div align="center">

<img src="Assets_Game/07_Giao_Dien_He_Thong/04_Giao_Dien_NRO/750042.png" alt="Chiến Binh Rồng Online" width="460" />

# CHIẾN BINH RỒNG ONLINE

**Game Nhập Vai Hành Động 2D Đa Nền Tảng (Windows PC & Android) · Thời Gian Thực · Kèm Hệ Sinh Thái Vận Hành LiveOps Toàn Diện**

[![Platform](https://img.shields.io/badge/Platform-Windows%20PC%20%7C%20Android%20APK-FF6B00?style=for-the-badge)](docs/CLIENT_BROCHURE.md)
[![Server](https://img.shields.io/badge/Server-Java%2011%20%C2%B7%20KryoNet%20%2B%20WS-E76F00?style=for-the-badge)](#kien-truc)
[![Client](https://img.shields.io/badge/Client-LibGDX%2060%20FPS%20%C2%B7%20Zero--GC-1E88E5?style=for-the-badge)](#gameplay)
[![LiveOps](https://img.shields.io/badge/LiveOps-Web%20Studio%20%3A18888-2E7D32?style=for-the-badge)](#web-studio)
[![QA](https://img.shields.io/badge/Automated%20QA-16%2C000%2B%20Checks%20Passing-00897B?style=for-the-badge)](#kien-truc)

[Tổng quan](#tong-quan) •
[Tính năng Gameplay](#gameplay) •
[Web Studio LiveOps](#web-studio) •
[Kiến trúc & Bảo mật](#kien-truc) •
[Triển khai nhanh](#trien-khai) •
[Hồ sơ Khách hàng](docs/CLIENT_BROCHURE.md)

</div>

---

<a id="tong-quan"></a>
## 📌 Tổng quan Dự án

**Chiến Binh Rồng Online** là tựa game **2D Side-Scrolling Action MMORPG** lấy cảm hứng từ thế giới Ngọc Rồng kinh điển, cho phép người chơi trên **Windows PC (`.exe`)** và **Android (`.apk`)** đăng nhập, tổ đội và chiến đấu **chung máy chủ thời gian thực (Cross-Platform Multiplayer)**.

Dự án được thiết kế và hoàn thiện như một **hệ sinh thái sản phẩm thương mại trọn gói**, không chỉ dừng lại ở game client/server mà bao gồm đầy đủ:

- **Máy chủ Game thời gian thực (Java 11)**: Tối ưu tải cao, xử lý chiến đấu – kinh tế – chống gian lận hoàn toàn ở phía máy chủ (*Server-Authoritative*).
- **Client Đa nền tảng 60 FPS (Windows PC & Android)**: Đồ họa 2D đa lớp sắc nét, kiến trúc 19 tầng hiển thị chuẩn hóa, đồng bộ khung hình PC & Mobile.
- **Web Studio Quản trị LiveOps (`:18888`)**: Công cụ chỉnh sửa bản đồ, vật lý địa hình Box2D, Boss, kỹ năng, cửa hàng và tài khoản trực quan ngay trên trình duyệt — **không cần sửa mã nguồn**.
- **Hệ thống Đóng gói & Kiểm thử Tự động (CI/QA Gate)**: Đóng gói một lệnh ra bộ cài PC/APK và quét hồi quy tự động hơn **16,000+ điểm kiểm chứng** trước mỗi bản phát hành.

> 📄 **Dành cho Đối tác & Khách hàng**: Xem bản tóm tắt thương mại, danh mục bàn giao trọn gói và kịch bản demo 10 phút tại [**Hồ sơ Giới thiệu Dự án (`docs/CLIENT_BROCHURE.md`)**](docs/CLIENT_BROCHURE.md).

---

## 📊 Quy mô & Con số Nổi bật

| Hạng mục | Quy mô đã hoàn thiện & kiểm chứng |
| :--- | :--- |
| **Thế giới & Bản đồ** | **95 bản đồ đa lớp HD** (`75` bản đồ cốt truyện/chiến đấu · `13` Map Hub an toàn có Safe Zone `>= 500px` · `7` Hành tinh Ngọc Rồng Sao Đen riêng biệt) |
| **Nhân vật, Quái & Vật phẩm** | **5 hệ nhân vật · 3 hành tinh** · **27 kỹ năng nhân vật** & **19 kỹ năng Boss** · **508 vật phẩm/trang bị** · **123 mẫu quái** · **43 NPC** |
| **Cốt truyện & PvE** | **42 nhiệm vụ chính tuyến (`6` Chương, `Lv.1 → Lv.80 MAX`)** · Nhiệm vụ ngày · Boss Khiêu chiến 1v1 · **26+ World Boss đa Phase & Tiểu đội** |
| **Hoạt động Đỉnh cao** | Phó bản **Doanh Trại Độc Nhãn 7 phòng** (tách instance riêng mỗi Bang) · **Đại Hội Võ Thuật 7 vòng** · **Ngọc Rồng Sao Đen** 20:00–21:00 hằng ngày · **Triệu hồi Rồng Thần** |
| **Đồ họa & Tài nguyên** | **19,967 tệp tài nguyên** (`18,054` icon/sprite, `1,517` lớp ảnh bản đồ, âm thanh & VFX) đồng bộ tự động · Kiến trúc render **19 lớp (`Z0 → Z18`)**, **60 FPS Zero-GC** |
| **Kiến trúc Mã nguồn** | **171 module Server** (Java 11) + **144 module Client** (Java 8 LibGDX) + **24 module Web Studio** (Node.js) + **18 kịch bản tự động hóa** (Python) |
| **Chất lượng & Ổn định** | **39 bộ kiểm thử tự động** (`16,000+` điểm kiểm chứng hồi quy) · Xác thực bytecode **`-Xverify:all` 0 lỗi** trên `3,515` class |

---

<a id="gameplay"></a>
## 🎮 Hệ thống Gameplay Toàn diện

### 1. Thế giới Mở 95 Bản đồ & Cốt truyện 6 Chương
- **3 Hành tinh đặc trưng**: Trái Đất (*Goku, Gohan*), Namếc (*Piccolo*), Xayda (*Vegeta, Trunks*) kết nối qua **Trạm tàu vũ trụ**, **Phi thuyền Capsule** và hệ thống cổng dịch chuyển.
- **13 Map Hub An toàn (`0` quái tấn công)**: 3 Trạm tàu vũ trụ riêng bản sắc, Siêu Thị trung tâm, Căn Cứ Tương Lai, Doanh Trại Ma Giới, Trạm đáp Hành tinh Cold/Vampa, Hang Trú Ẩn Namek, Phòng Tập Thời Gian, Hành Tinh Thần Hủy Diệt và **Doanh Trại Bang Hội riêng 24/7**.
- **42 Nhiệm vụ Chính tuyến (`Lv.1 → Lv.80`)**: Dẫn dắt trọn vẹn 6 chương truyện kết hợp **Nhiệm vụ ngày**, **Boss Khiêu chiến 1v1 riêng tư** (Tàu Pảy Pảy, Raditz, Yajirobe), **Máy dò & Capsule Kỳ Bí**, cùng hiệu ứng thời tiết **Hành tinh Cold (`-50%` HP/SĐ)** tạo chiều sâu trang bị chống lạnh.

### 2. Chiến đấu Hành động, World Boss Đa Phase & PvP
- **Hệ thống 5 chỉ số & Mở giới hạn cấp**: `HP · KI · Sức đánh · Giáp · Chí mạng` phân bổ tự do mỗi cấp (`+10` điểm/cấp, tổng `800` điểm ở `Lv.80`), đột phá giới hạn `Lv.50 → 60 → 70 → 80` tại Quốc Vương Namek.
- **Bộ kỹ năng chuẩn hành tinh**: Đầy đủ kỹ năng tụ lực, dịch chuyển tức thời, khống chế (*Thái Dương Hạ San, Thôi Miên, Sôcôla, Trói, Khiên Năng Lượng, Tái Tạo Năng Lượng, Quả Cầu Kênh Khi, Makankosappo, Tự Phát Nổ, Đẻ Trứng, Biến Khỉ...*) đồng bộ hiệu ứng PvE & PvP.
- **26+ World Boss đa Phase & Tiểu đội**: AI linh hoạt phân tầng kỹ năng, cơ chế biến hình nhiều giai đoạn (*Fide, Tiểu đội Sát thủ, Xên Bọ Hung & 7 Xên Con, Broly & Super Broly...*), thanh máu `[BOSS]` trực quan trên HUD.
- **Phó bản, Võ đài & Sự kiện hằng ngày**:
  - **Doanh Trại Độc Nhãn (7 phòng)**: Tách phòng instance độc lập không giới hạn số Bang hội, 5 Boss tầng dùng trọn bộ 19 kỹ năng Boss.
  - **Đại Hội Võ Thuật (7 vòng)**: Thử thách solo 7 bậc đối thủ từ `Lv.20 → Lv.80` nhận thưởng Vàng, Ngọc và vật phẩm bảo vệ cường hóa.
  - **Sự kiện Ngọc Rồng Sao Đen (`20:00–21:00` hằng ngày)**: Tranh đoạt trên **7 Hành tinh Sao Đen** đa lớp, hỗ trợ Phù hộ, giữ ngọc 5 phút mang về buff 24 giờ cho toàn Bang hội.
  - **PvP Thách đấu 1v1 & Cờ PK**: Tự do giao đấu, bảo vệ nghiêm ngặt người chơi tại 7 bản đồ an toàn.

### 3. Hệ thống Đệ tử & Hợp thể Chiến đấu
- **AI Đệ tử thông minh**: Tự động chiến đấu, bảo vệ, nhặt/hồi phục theo lệnh Sư phụ; bám sát mượt mà và tự động dịch chuyển chuyển bậc địa hình không bị kẹt tường/vách đá.
- **Phát triển chuyên sâu**: Mở khóa 4 ô kỹ năng theo cấp (`Lv.1/10/25/40`), cộng điểm thủ công 5 chỉ số, nâng cấp Đệ tử Ưu Tú, cùng **6 ô trang bị riêng biệt cho 6 loài Đệ tử** có thể nâng bậc từ `Lv.1 → Lv.50`.
- **2 Cơ chế Hợp thể kinh điển**: **Lưỡng Long Nhất Thể** và **Bông tai Potara** giúp cộng hưởng sức mạnh trực tiếp giữa Sư phụ và Đệ tử.

### 4. Đập đồ Chuyên sâu, Thời trang & Kinh tế Cân bằng
- **Bảng Trang bị 12 ô (`2×6`)**: Áo, Quần, Găng, Giày, Cải trang, Phụ kiện, Thú cưỡi/Ván bay (miễn tiêu hao KI khi bay), Giáp Luyện Tập (tích lũy `1,000` phút mở sức mạnh), Pet bay (kèm dòng roll chỉ số ngẫu nhiên cho Pet Săn Boss), Đeo lưng, Linh hồn Cải trang và Danh hiệu BXH.
- **Hệ thống Chế tác & Cường hóa đa tầng**:
  - **Cường hóa `+1 → +10`** theo cơ chế lãi kép `+10%`, phân màu viền theo bậc và có vật phẩm bảo vệ mốc.
  - **Khảm & Ghép Đá Ngũ Sắc** (`2` đá tỉ lệ `50%` / `3` đá tỉ lệ `100%`).
  - **Linh Hồn Hóa `1 → 5 sao`** & khảm **7 Linh Hồn Rồng** tương ứng.
  - **Linh Hồn Cải Trang**: Dung hợp tối đa `10` cải trang vĩnh viễn để kế thừa thêm chỉ số mà vẫn giữ tự do phối ngoại hình.
- **Kinh tế mở nhưng kiểm soát chặt lạm phát**:
  - **Cửa hàng Bùa chuẩn NRO (`10` loại Bùa)** chia theo gói `1 giờ / 8 giờ / 1 tháng` + **nhận Bùa 1 giờ miễn phí mỗi ngày** giúp tăng tỷ lệ giữ chân người chơi (DAU).
  - **Giao dịch trực tiếp `0%` thuế** (tối đa 12 món & 2 tỷ Vàng/lần, khóa an toàn 2 bước + nhật ký kiểm toán).
  - **Chợ Ký Gửi Offline** giao dịch bằng cả Vàng và Ngọc (phí sàn `5%`, tự động thanh toán qua Hòm thư kể cả khi người bán offline).
  - **Vòng Quay May Mắn 16 ô**, **Cây Đậu Thần 8 cấp** và **chính sách Khóa giao dịch** trực quan bằng biểu tượng khóa.

### 5. Bang hội, Xã hội & Hệ thống Vinh danh
- **Bang hội hoàn chỉnh**: Khởi tạo Bang với 7 biểu tượng chia 3 bậc, 6 chức vụ, **5 Kỹ năng Bang**, Rương bang 40 ô, Cửa hàng bang, Chat & Xin đậu bang, **Doanh Trại Bang riêng 24/7**, cùng **Tổ đội Bang** chia sẻ TNSM, nhiệm vụ và hiển thị đồng đội rìa màn hình.
- **Tương tác cộng đồng**: Bạn bè, Chat Thế giới nổi thẻ 15 giây góc màn hình, Chat riêng, Xem chi tiết hồ sơ & trang bị liên khu, Hòm Thư kèm vật phẩm.
- **Phúc lợi & Vinh danh**: Hệ thống **Phúc Lợi 4 Tab** (*Quà Online ngày · Mốc nạp · Điểm danh 7 ngày · Giftcode*), **Bảng Xếp Hạng 8 danh mục Top 50** (*Cấp độ, Sức đánh, HP, KI, Phú hộ, Đệ tử, Bang hội, Săn Boss*) tích hợp **Danh hiệu Top BXH tự động chốt mỗi ngày**, **BXH Sức mạnh trên Website** và **Triệu hồi Rồng Thần** chọn 1 trong 6 điều ước.

<details>
<summary><b>🔍 Xem chi tiết kỹ thuật các phân hệ đã khóa chuẩn trong nhánh chính</b></summary>

Toàn bộ chi tiết thông số từng phân hệ, công thức cân bằng, chỉ số trang bị và ánh xạ tệp nguồn được lưu trữ công khai tại [docs/feature-status.md](docs/feature-status.md) và [GDD.md](GDD.md).

</details>

---

<a id="web-studio"></a>
## 🛠️ Bộ Công cụ Vận hành LiveOps — Web Studio

Một điểm mạnh nổi bật của **Chiến Binh Rồng Online** dành cho đơn vị phát hành là bộ **Web Studio quản trị trực quan chạy trên trình duyệt (`http://127.0.0.1:18888`)**, cho phép đội ngũ vận hành (Game Designer / Operator) điều chỉnh nội dung game mà không cần can thiệp mã nguồn Java:

| Module Web Studio | Chức năng Vận hành Trực quan |
| :--- | :--- |
| **Trình biên tập Bản đồ & Vật lý (`Map Canvas`)** | Kéo-thả trực tiếp khối địa hình Box2D (sàn rắn, bục OneWay, tường), vị trí NPC, cổng dịch chuyển và điểm xuất hiện quái trên canvas đa lớp |
| **Quản lý World Boss & Đa Phase (`Boss Editor`)** | Tùy biến HP, Sức đánh, kịch bản biến hình N-Phase, bộ 19 kỹ năng Boss và bảng tỷ lệ rơi đồ tùy chỉnh |
| **Cân bằng Kỹ năng (`Skill Editor`)** | Chỉnh sửa thông số sát thương, thời gian hồi chiêu, tầm đánh và tiêu hao KI của 27 kỹ năng nhân vật |
| **Quản lý Vật phẩm & Cửa hàng (`Item & Shop Editor`)** | Chỉnh chỉ số trang bị, quản lý danh mục Cửa hàng NPC, chuyển đổi giá bán Vàng / Ngọc linh hoạt |
| **Quản trị Tài khoản Live (`Account Hot-Reload`)** | Tra cứu, hỗ trợ người chơi, cấp vật phẩm/quà sự kiện và cập nhật trực tiếp trạng thái tài khoản |
| **Thư viện Tài nguyên (`Visual Picker`)** | Duyệt và chọn nhanh sprite, icon, hiệu ứng từ kho `18,054+` tài nguyên theo mã ID 6 chữ số |

---

<a id="kien-truc"></a>
## 🏗️ Kiến trúc Hệ thống, Hiệu năng & Bảo mật

```mermaid
flowchart LR
    subgraph Clients["Người chơi Đa nền tảng (60 FPS)"]
        PC["Windows PC Client (.exe · LibGDX)"]
        APK["Android Mobile Client (.apk · LibGDX)"]
        WEB["Web Portal & BXH Sức mạnh"]
    end

    subgraph Server["Máy chủ Chiến Binh Rồng Online (Java 11 · G1GC)"]
        NET["KryoNet TCP (:7550) & WS Bridge (:7552)"]
        HTTP["HTTP API & Resource Sync (:7551)"]
        SEC["5-Layer Anti-Spam & PBKDF2 / Pass2"]
        CORE["171 Modular Services (max 400 LOC · FeatureFlags)"]
        AI["O(1) Active-Zone AI (Mob / Boss / Pet)"]
        IO["AsyncStoreIoExecutor & Atomic Save"]
    end

    subgraph Ops["Vận hành & Kho Tài nguyên"]
        STUDIO["Web Studio LiveOps (Node.js :18888)"]
        ASSETS["Assets_Game/ (18,054+ Resources)"]
        DATA["Player / Clan / Market / Audit Storage"]
        QA["Automated QA Gate (verify_game.py · 16,000+ Checks)"]
    end

    PC --> NET
    APK --> NET
    PC --> HTTP
    APK --> HTTP
    WEB --> HTTP

    NET --> SEC --> CORE
    HTTP --> SEC
    CORE --> AI
    CORE --> IO --> DATA
    CORE --> ASSETS

    STUDIO --> ASSETS
    STUDIO --> HTTP
    QA -.-> CORE
    QA -.-> PC
```

### ⚡ Hiệu năng & Khả năng Chịu tải
- **Máy chủ tối ưu độ trễ thấp**: Vận hành trên Java 11+ với bộ thu gom rác **G1GC (`MaxGCPauseMillis=50`)**, bộ đệm KryoNet tối ưu, luồng tác vụ bất đồng bộ `AsyncStoreIoExecutor` gom ghi đĩa tránh nghẽn I/O, và vòng lặp AI chỉ xử lý các khu vực đang có người chơi (`ACTIVE_ZONES` `O(1)`).
- **Client 60 FPS Zero-GC**: Tái cấu trúc **19 lớp hiển thị (`Z0 → Z18`)**, triệt tiêu cấp phát bộ nhớ thừa trong vòng lặp render, cơ chế theo dõi tài nguyên `WatchService` (`0%` CPU khi nhàn rỗi) và chuẩn hóa góc nhìn Android khớp màn hình PC `1280×720` / `1920×1080`.

### 🔐 Bảo mật & Chống Gian lận
- **Bảo vệ tài khoản 2 lớp**: Mật khẩu đăng nhập băm chuẩn **`PBKDF2WithHmacSHA256` (`65,536` vòng + salt `16` byte)** kết hợp **Mật khẩu Cấp 2 (6 số)** chống brute-force bảo vệ giao dịch, gửi thư kèm đồ, ký gửi và đập đồ.
- **Phòng vệ 5 tầng chống Spam/Flood**: Giới hạn tốc độ gói tin phân loại (`ServerRateLimiter`), giới hạn kết nối/IP trên `WsTcpBridge`, bảo vệ spam nhặt đồ (`PickupAntiSpamGuard`), xác thực toàn bộ sát thương & giao dịch trên Server, lưu nhật ký kiểm toán (`trade_audit.log`) và hỗ trợ sao lưu VPS tự động theo giờ (`scripts/backup_vps_data.sh`).

### ✅ Quy chuẩn Kỹ thuật & Kiểm thử Tự động
- **Kiến trúc Module sạch**: Tách nhỏ từng nghiệp vụ thành module đơn nhiệm (`<= 400` dòng/file), cô lập tính năng qua bảng công tắc [`FeatureFlags.java`](Server/src/tlr/server/FeatureFlags.java) giúp mở/tắt hoặc nâng cấp từng mảng mà không ảnh hưởng hệ thống cũ.
- **Chốt chặn chất lượng tự động (Zero-Regression)**: Một lệnh `python scripts/verify_game.py` tự động biên dịch Server, xác thực toàn bộ `3,515` class Client bằng `-Xverify:all` và chạy **39 bộ SmokeTest (`16,000+` điểm kiểm chứng)**.

---

## 📂 Cấu trúc Thư mục Chính

```text
chien-binh-rong-online/
├── Server/                  # Máy chủ Java 11 (171 module nghiệp vụ + 39 bộ SmokeTest)
│   ├── src/tlr/server/      # Logic chiến đấu, Boss, Đệ tử, Bang hội, Kinh tế, Bảo mật...
│   └── data/versions/       # Bảng dữ liệu nhị phân (map, item, skill, mob, character, resources)
├── Client/                  # Client đa nền tảng LibGDX (Java 8)
│   └── patch_src/           # 144 module UI, VFX, 19 lớp hiển thị, điều khiển PC & Android
├── Studio/                  # Web Studio Quản trị LiveOps (Node.js :18888, 24 module)
├── Assets_Game/             # Kho tài nguyên đồ họa & âm thanh tập trung (18,054+ tệp)
├── scripts/                 # 18 kịch bản Python: build PC/APK, đồng bộ asset, kiểm thử tự động
├── docs/                    # Hồ sơ khách hàng, sổ trạng thái tính năng & kiến trúc dự án
├── GDD.md                   # Tài liệu Thiết kế Game tổng thể (Game Design Document)
└── start-vps-server.sh      # Kịch bản triển khai nhanh trên máy chủ VPS Linux
```

---

<a id="trien-khai"></a>
## 🚀 Triển khai & Đóng gói Nhanh

### 1. Chạy thử nghiệm nội bộ trên Windows
- Khởi chạy Máy chủ Game (`TCP :7550` · `HTTP :7551` · `WS :7552`): chạy `Chay-Server-TLR.bat`
- Khởi chạy Client PC (`60 FPS`): chạy `Chay-Client-TLR.bat`
- Khởi chạy Web Studio Quản trị (`http://127.0.0.1:18888`): chạy `Chay-Web-Studio.bat`

### 2. Triển khai Máy chủ Production (VPS Linux — Ubuntu/Debian)
```bash
sudo apt update && sudo apt install -y openjdk-21-jdk-headless python3 git
bash start-vps-server.sh
```
*(Mở 3 cổng `7550`, `7551`, `7552` hoặc định tuyến qua tunnel bảo mật; cấu hình cron chạy `scripts/backup_vps_data.sh` sao lưu định kỳ mỗi giờ.)*

### 3. Quy trình Build, Đóng gói & Kiểm chứng Tự động
```bash
# Đồng bộ tài nguyên từ Assets_Game/
python scripts/sync_assets.py

# Biên dịch & xác thực Client (-Xverify:all trên 3,515 class)
python scripts/build_client.py

# Chạy toàn bộ 16,000+ điểm kiểm thử hồi quy (VERIFY_GAME_ALL_GREEN)
python scripts/verify_game.py

# Đóng gói bản phát hành Windows PC (.exe) và Android (.apk)
python scripts/build_pc_client.py
python scripts/build_tlr_apk.py
```

---

## 🗺️ Lộ trình Mở rộng Sẵn sàng (Expansion Roadmap)

Kiến trúc `FeatureFlags.java` đã chuẩn bị sẵn nền tảng cho các bản cập nhật mùa tiếp theo mà không cần đập đi xây lại lõi hệ thống:

- [ ] **Bản mở rộng `Lv.80 → Lv.150`**: Mở khóa 3 vùng Endgame (*Hành tinh Kanassa, Hành tinh Kugan, Hành tinh Vampa*) & tuyến cốt truyện Đội Bardock.
- [ ] **Chuỗi 7 World Boss Ngọc Rồng Sao Đen**: *Bojack, Super Android 17, Janemba, Golden Frieza, Black Goku, Jiren, Rồng Omega*.
- [ ] **Hệ thống Boss & Hoạt động Sự kiện theo mùa**: *Garlic Jr., Võ Sĩ Dracula* và các sự kiện lễ hội.

---

## 📚 Tài liệu Tham khảo Trong Dự án

- 📄 [**Hồ sơ Giới thiệu Sản phẩm cho Khách hàng & Đối tác (`docs/CLIENT_BROCHURE.md`)**](docs/CLIENT_BROCHURE.md)
- 📋 [**Sổ Trạng thái & Quy chuẩn Tính năng (`docs/feature-status.md`)**](docs/feature-status.md)
- 🗺️ [**Bản đồ Kiến trúc Kho mã nguồn (`docs/architecture/repo-map.md`)**](docs/architecture/repo-map.md)
- 📖 [**Tài liệu Thiết kế Game Tổng thể (`GDD.md`)**](GDD.md)
