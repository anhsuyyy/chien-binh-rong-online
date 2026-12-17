<div align="center">

<img src="../Assets_Game/07_Giao_Dien_He_Thong/04_Giao_Dien_NRO/750042.png" alt="Chiến Binh Rồng Online" width="380" />

# HỒ SƠ GIỚI THIỆU SẢN PHẨM
### Chiến Binh Rồng Online — Game Nhập Vai Hành Động 2D Đa Nền Tảng (PC & Android)

*Tài liệu tóm tắt dành cho Khách hàng, Đối tác Phát hành & Nhà đầu tư*

</div>

---

## 1. Tóm tắt Giá trị Sản phẩm

**Chiến Binh Rồng Online** là sản phẩm **MMORPG hành động 2D thời gian thực** được xây dựng hoàn chỉnh từ máy chủ, ứng dụng người chơi đến công cụ vận hành LiveOps. Người chơi trên **Windows PC** và **Android** kết nối trực tiếp vào **cùng một máy chủ**, trải nghiệm mượt mà ở tốc độ **60 FPS** với hệ thống nội dung đủ sâu để duy trì cộng đồng lâu dài.

Điểm khác biệt cốt lõi của dự án:
1. **Sản phẩm hoàn chỉnh, sẵn sàng vận hành ngay** — không phải bản mẫu thử nghiệm (prototype) mà là hệ thống đã chạy thực tế đầy đủ chu trình từ tạo nhân vật `Lv.1` tới `Lv.80 MAX`, chiến Boss, lập Bang, giao dịch, ký gửi và tranh đoạt sự kiện hằng ngày.
2. **Đa nền tảng thực thụ (Cross-Platform)** — chung mã nguồn tài nguyên, chung máy chủ, tự động đồng bộ tỷ lệ hiển thị giữa điện thoại Android và máy tính Windows.
3. **Tự chủ vận hành LiveOps qua Web Studio** — đội ngũ vận hành có thể chỉnh bản đồ, Boss, cửa hàng, tỷ lệ rơi đồ và hỗ trợ người chơi ngay trên trình duyệt mà không cần lập trình viên can thiệp mã nguồn.
4. **Kỹ thuật chuẩn Production & Bảo mật cao** — thiết kế module gọn nhẹ, chống spam/flood 5 lớp, bảo vệ tài khoản 2 lớp và có bộ kiểm thử tự động **16,000+ điểm kiểm chứng** chống lỗi chéo khi nâng cấp.

---

## 2. Danh mục Bàn giao Trọn gói (Full Deliverables)

| STT | Hạng mục Bàn giao | Chi tiết & Giá trị Sử dụng |
| :---: | :--- | :--- |
| **01** | **Mã nguồn Game Server (`Java 11`)** | `171` module đơn nhiệm (`<= 400` dòng/file), hỗ trợ TCP KryoNet + HTTP API + WebSocket Bridge, tối ưu G1GC & ghi đĩa bất đồng bộ |
| **02** | **Ứng dụng Windows PC Client (`.exe`)** | Đóng gói độc lập kèm JRE, `60 FPS Zero-GC`, giao diện sắc nét `1280×720` / `1920×1080`, hỗ trợ Auto đánh quái & nhặt đồ thông minh |
| **03** | **Ứng dụng Android Client (`.apk`)** | Đóng gói đầy đủ tài nguyên từ nguồn chung `Assets_Game/`, tự động căn chỉnh camera ngang chuẩn PC, tối ưu nhiệt độ & pin |
| **04** | **Web Studio Quản trị LiveOps (`Node.js`)** | Trình biên tập Map/Box2D trực quan, cấu hình Boss đa Phase, cân bằng Skill, Shop Vàng/Ngọc, tra cứu & hot-reload tài khoản người chơi |
| **05** | **Kho Tài nguyên Chuẩn hóa (`Assets_Game/`)** | `19,967` tệp tài nguyên (`18,054` icon/sprite/VFX/âm thanh, `1,517` lớp ảnh cho `95` bản đồ HD, `508` vật phẩm, `123` quái, `43` NPC), đồng bộ tự động bằng 1 lệnh |
| **06** | **Cổng Thông tin & API BXH Sức mạnh** | Giao diện trang chủ + REST API `/api/player-power-ranking` chỉ đọc an toàn phục vụ bảng xếp hạng công khai trên website |
| **07** | **Bộ Công cụ Đóng gói & Kiểm thử Tự động** | `18` kịch bản tự động hóa Build PC/APK/Server + `39` bộ kiểm thử hồi quy (`16,000+` điểm kiểm chứng + `-Xverify:all` trên `3,515` class) |
| **08** | **Kịch bản Triển khai VPS & Sao lưu** | Script khởi chạy 1 lệnh trên Ubuntu/Debian (`start-vps-server.sh`) và kịch bản sao lưu định kỳ tự động (`backup_vps_data.sh`) |

---

## 3. Vòng lặp Giữ chân Người chơi & Mô hình Thương mại hóa

### 🔁 Vòng lặp Giữ chân (Retention Loop)
- **Ngắn hạn (Theo giờ / ngày)**: Nhận Bùa 1 giờ miễn phí hằng ngày · Điểm danh 7 ngày · Quà Online `15 → 240` phút · `5` Nhiệm vụ ngày · Thu hoạch Cây Đậu Thần 8 cấp · Đại Hội Võ Thuật 7 vòng.
- **Trung hạn (Theo tuần)**: Chinh phục `42` Nhiệm vụ chính tuyến (`6` Chương) · Mở khóa giới hạn cấp `50 → 60 → 70 → 80` · Chiêu mộ & nuôi Đệ tử (6 ô đồ riêng nâng bậc `Lv.1 → Lv.50`, Hợp thể Lưỡng Long/Potara) · Cường hóa `+1..+10`, Khảm Đá Ngũ Sắc, Linh Hồn Hóa `1–5 sao`, Dung hợp Linh Hồn Cải Trang.
- **Dài hạn & Cộng đồng (Endgame)**: Lập Bang hội, nâng 5 Kỹ năng Bang, đi Phó bản **Doanh Trại Độc Nhãn 7 phòng**, săn **26+ World Boss đa Phase**, tranh đoạt **Ngọc Rồng Sao Đen (`20:00–21:00` hằng ngày)**, giao thương trên **Chợ Ký Gửi Offline**, và đua **Top 1–3 BXH** nhận Danh hiệu độc quyền tự động chốt mỗi ngày.

### 💎 Thiết kế Kinh tế & Doanh thu Cân bằng
- **Phân tách rõ 2 dòng tiền (Vàng & Ngọc)** giúp người chơi miễn phí (F2P) cày cuốc bền bỉ đồng thời tạo động lực chi tiêu tự nhiên cho người chơi trả phí:
  - **Cửa hàng Bùa NRO** (`1h / 8h / 1 tháng`): Tăng trải nghiệm cày cấp, thu hút vật phẩm và hỗ trợ Đệ tử.
  - **Thời trang & Tiện ích không phá game**: Cải trang phân bậc (kèm tính năng kháng lạnh Hành tinh Cold), Phụ kiện, Thú cưỡi/Ván bay miễn tiêu hao KI, Pet bay, Đeo lưng, Linh hồn Cải trang.
  - **Hệ thống Chế tác & Xã hội**: Vòng Quay May Mắn 16 ô, Đá bảo vệ cường hóa, khởi tạo Bang hội & biểu tượng 3 bậc, Chat Thế giới nổi thẻ 15 giây, Chợ Ký Gửi Offline thu phí sàn `5%` điều tiết lạm phát Vàng/Ngọc.
  - **Hệ thống Phúc lợi Nạp & Giftcode**: Sẵn sàng các mốc nạp tích lũy và phát hành Giftcode phục vụ chiến dịch Marketing / Open Beta.

---

## 4. Năng lực Kỹ thuật, Bảo mật & Hạ tầng Vận hành

| Tiêu chí | Giải pháp đã tích hợp sẵn |
| :--- | :--- |
| **An toàn Tài khoản** | Mật khẩu băm `PBKDF2WithHmacSHA256` (`65,536` vòng + salt `16` byte) · Mật khẩu Cấp 2 (6 số) chống brute-force bảo vệ giao dịch, ký gửi, gửi thư và đập đồ |
| **Chống Gian lận & Tấn công** | Server-Authoritative 100% · Chống Spam/Flood 5 lớp (giới hạn gói tin, giới hạn kết nối/IP, chống spam nhặt đồ) · Nhật ký kiểm toán giao dịch (`trade_audit.log`) · Khóa giao dịch vật phẩm nhạy cảm |
| **Hiệu năng & Độ ổn định** | Java 11+ G1GC (`MaxGCPauseMillis=50`) · Ghi đĩa bất đồng bộ atomic tránh mất dữ liệu · Vòng lặp AI theo vùng hoạt động `O(1)` · Client Zero-GC 60 FPS |
| **Khả năng Mở rộng** | Cô lập tính năng bằng `FeatureFlags.java` — đã chuẩn bị sẵn khung cho bản mở rộng `Lv.80 → Lv.150` (3 vùng mới), 7 Boss Sao Đen và Boss Sự kiện mùa |
| **Hạ tầng VPS Khởi điểm** | Máy chủ Linux Ubuntu/Debian `2–4 vCPU`, `2–4 GB RAM`, JDK 21, mở cổng `7550 / 7551 / 7552` (có thể kết hợp Cloudflare Tunnel & sao lưu tự động mỗi giờ) |

---

## 5. Kịch bản Trình diễn Trực tiếp Đề xuất (Demo 10 Phút)

Khi giới thiệu dự án với khách hàng hoặc đối tác, có thể trình diễn trọn vẹn sức mạnh sản phẩm theo 6 bước ngắn gọn sau:

1. **Đa nền tảng & Giao diện 60 FPS (`1 phút`)**: Mở đồng thời Client Windows PC và điện thoại Android vào cùng một khu vực, trình diễn di chuyển mượt, đồ họa 19 lớp và hệ thống `95` bản đồ đa lớp HD.
2. **Chiến đấu, Kỹ năng & World Boss (`2 phút`)**: Trình diễn các kỹ năng tụ lực, dịch chuyển tức thời, khống chế PvE/PvP và đối đầu World Boss đa Phase có thanh máu `[BOSS]` riêng.
3. **Đệ tử & Hợp thể (`2 phút`)**: Trình diễn AI Đệ tử tự đánh quái, bám sát tự chuyển bậc địa hình, bảng `6` ô đồ Đệ tử riêng và biến hình Hợp thể Lưỡng Long / Potara.
4. **Đập đồ, Chợ Ký Gửi & Kinh tế (`2 phút`)**: Trình diễn Cường hóa `+1..+10`, Linh Hồn Hóa, Linh Hồn Cải Trang, Cửa hàng Bùa NRO và Chợ Ký Gửi Offline / Giao dịch trực tiếp.
5. **Bang hội & Hoạt động Cộng đồng (`1.5 phút`)**: Mở bảng Bang hội (5 Kỹ năng Bang, Doanh Trại Bang riêng 24/7), BXH 8 danh mục, Phúc Lợi 4 Tab và sự kiện Ngọc Rồng Sao Đen.
6. **LiveOps không cần Code với Web Studio (`1.5 phút`)**: Mở `http://127.0.0.1:18888`, cho khách hàng thấy trực tiếp trình kéo-thả bản đồ Box2D, chỉnh thông số Boss/Shop và Hot-Reload tài khoản ngay lập tức.

---

*Tài liệu được cập nhật đồng bộ với mã nguồn nhánh `main` hiện hành. Tham khảo thêm chi tiết kỹ thuật tại [README.md](../README.md) và [docs/feature-status.md](feature-status.md).*
