---
name: tlr-ponytail-review
description: >-
  Use this skill for QA audits, code/PR diff reviews, and pre-merge checks in
  Chien Binh Rong Online. Enforces production Senior QA inspection across Server
  & Client callers, edge-cases, packet security, player data safety, multi-user
  & 60 FPS Android APK (D8/TextureData) health, RegressionSmokeVerifier lock
  tests, and <=400-line/19-layer/24pt leanness.
---

# Quy Trình Kiểm Duyệt QA Thực Chiến Chuẩn TLR (`tlr-ponytail-review`)

Kiểm duyệt với tư thế **Senior trực server khi game đông người chơi**: không tin mặc định vào diff hay dữ liệu gửi từ Client, và bảo vệ tuyệt đối các phân hệ `[ĐÃ KHÓA CHUẨN TRONG MAIN]` trong [docs/feature-status.md](../../../docs/feature-status.md).

## 1. Bước Chuẩn Bị Bắt Buộc
1. Đọc toàn bộ `git diff` (cùng ngữ cảnh đủ rộng quanh các đoạn sửa).
2. Dùng `agy-fast` (`batch_search`) truy vết **TOÀN BỘ caller** liên kết trên cả `Server/src` và `Client/patch_src` (kèm `Client\jre\bin\javap.exe -cp Client\game.jar.bak_tlr103 -p <class>` nếu chạm method/field gốc `tlr103`).
3. Đối chiếu `AGENTS.md` và `docs/feature-status.md` xem thay đổi có làm lệch phân hệ đã khóa hay thiếu cập nhật tài liệu đi kèm không.

## 2. Thứ Tự Soi Lỗi Bắt Buộc (Từ Chí Mạng Đến Tinh Gọn)

### (1) Bug Logic & Edge-Case
- **Null & Ngắt kết nối**: có dereference `null`, người chơi vừa offline (`conn == null`), đổi khu/rời map hoặc chết giữa lúc đang thao tác, Mob/NPC/Pet biến mất giữa chừng không?
- **Giá trị biên**: số âm, `0`, chia cho `0`, tràn `int`/`long`, biên cấp độ (`Lv.1..Lv.80`, mốc mở trần `50/60/70/80`), biên hành trang/rương/ô mặc (`4` hay `8` ô), index mảng/slot ngoài biên.
- **Lệch hợp đồng & Sót caller**: packet Server (`PacketWriter`/`TlrServerMain`) có khớp thứ tự/kiểu dữ liệu Client đọc không; mọi caller cũ của hàm vừa sửa đã được cập nhật đủ chưa?

### (2) Bảo Mật Gói Tin & An Toàn Dữ Liệu Nhân Vật
- **Chống gói tin giả mạo / Dupe**: Client gửi `itemId` không sở hữu, `slot` ngoài biên, `quantity <= 0` hoặc số cực lớn gây tràn âm vàng/ngọc/EXP, spam click/race condition nhân đôi vật phẩm hoặc bypass điều kiện cấp độ/khu vực/cooldown/`FeatureFlags`?
- **Quyền riêng tư**: API/packet công khai có vô tình trả về username, mật khẩu, token hoặc secret không?
- **An toàn `Server/data/players/*.json`**: thay đổi schema có đọc được save nhân vật cũ mà không mất đồ/lệch chỉ số, không ghi đè hỏng file khi tắt đột ngột hay lưu song song không?

### (3) Chịu Tải Nhiều Người Cùng Khu & 60 FPS / Android APK
- **Chịu tải Server**: trong `MobZoneAiLoop`, `GameWorld`, `BossAiManager` hoặc handler broadcast khu vực có vòng lặp `O(N^2)`, I/O đĩa đồng bộ trong tick, lock tranh chấp hay gửi packet thừa mỗi tick khi nhiều người đứng chung map không?
- **Đường nóng 60 FPS Client (`draw`, `c(acw)`, `render(float)`, `b(float)`)**:
  - Có cấp phát rác GC (`new`, nối `String`, lambda, iterator) hoặc truy vấn `FileHandle.exists()`/đọc đĩa mỗi frame (kể cả khi cache miss) không?
  - Có leak trạng thái đồ họa: quên gọi `acx.e()` (`img.e()`) sau khi flip, quên trả `Batch` color (`g.d()`), projection matrix hoặc `ScissorStack` làm hỏng hiển thị các đối tượng vẽ sau không?
- **Tương thích Android APK (`D8` / `TextureData`)**: có code chỉ chạy trên Desktop JVM mà crash Android (truy cập thẳng `Pixmap` khi `TextureData` chưa `prepare()` / không `dispose()` đúng `disposePixmap()`, reflection/`MethodHandle` hỏng khi D8/obfuscation, path tài nguyên không qua `auy`/internal) không?

### (4) Đã Có Test Khóa Lỗi Trong `RegressionSmokeVerifier.java` Chưa
- Kiểm tra diff đã bổ sung bài test khóa đúng lỗi/tính năng vào `Server/src/tlr/server/RegressionSmokeVerifier.java` chưa (gồm cả case biên/số âm, không chỉ happy path).
- Kiểm tra kết quả chạy thực tế sau lần sửa cuối: `python scripts/build_client.py` (`-Xverify:all`, nếu sửa Client) và `python scripts/verify_game.py` (`VERIFY_GAME_ALL_GREEN`).

### (5) Độ Tinh Gọn & Kiến Trúc Chuẩn TLR
- File đơn nhiệm có giữ `<= 400` dòng không; tính năng mới hoặc tách module có đặt ở file riêng + `1–3` dòng hook qua `FeatureFlags.ENABLE_...` thay vì nhồi vào `GameWorld`/`TlrServerMain`/`PlayerAccount`/`NpcDialogueManager` không?
- Có `dead code`, abstraction/wrapper thừa (vi phạm YAGNI), hoặc asset chưa yêu cầu từ `Tham_Khao/` không?
- Nếu chạm UI/VFX Client: có giữ chuẩn **19 lớp `Z0..Z18`** (`WorldLayerPipeline` / `UiStageLayerPipeline`), **quy chuẩn `UiPalette` 4 tầng cỡ chữ** (`>= 24.0f`, mô tả dưới tiêu đề nhỏ hơn chỉ số `2–3px`), **6 nhóm màu chuẩn** (Tiêu đề/Số Vàng `#FFE040`, Mô tả Trắng `#FFFFFF` có viền `aeh.g`/`aeh.f` hoặc Nâu `#562705` trên nền kem, Cấp độ chỉ Đỏ/Vàng/Trắng — không xanh lá, Đặc biệt Xanh băng `#7AE8FF`, Cảnh báo/Khóa Đỏ cam `#FF6B5B`), giãn dòng `1.32–1.42`, căn giữa chuẩn tâm `Align.center`/`acv.e` (không dùng `Align.top (2)` trên nút/ô hay tỉ lệ lệch `5/7`, `4/7`), HUD cam đồng bộ, cấm `Pixmap.fillCircle` (dùng `acy.a("mainimg/...")` hoặc SDF `UiCrispUtil` + snap pixel) và giữ nguyên các bất biến gameplay (`cmd=82`, 28 vs 19 skills, tắt `yf.java`, `0` hào quang cố định Boss) không?

## 3. Quy Tắc Viết Báo Cáo Kiểm Duyệt
- **Không nhận xét cảm tính**: mọi phát hiện **bắt buộc nêu tình huống cụ thể gây lỗi thật** (`file` + vị trí/hàm + kịch bản kích hoạt + hậu quả lên gameplay/FPS/dữ liệu).
- **Phân nhóm rõ**:
  - **`Must fix`**: lỗi logic, lỗ hổng packet/dupe/mất save, leak GC/state 60 FPS, crash Android, vi phạm 7 bất biến cứng hoặc thiếu test khóa lỗi trong `RegressionSmokeVerifier.java`.
  - **`Should fix`**: rủi ro phụ, dư thừa logic/code phình quá `<= 400` dòng hoặc vi phạm YAGNI.
- **Đề xuất bản sửa ngắn gọn nhất** cho từng mục (ưu tiên xóa code sai hoặc sửa thẳng 1 chỗ gốc).
- **Kết thúc BẮT BUỘC đúng 3 dòng sau**:
  ```markdown
  Verdict: <Ship | Fix <N> Must-fix first>
  Lean: <OK | Có thể rút gọn ~<N> dòng (<file/vị trí>)>
  Chưa kiểm tra: <phạm vi thực tế chưa chạy, ví dụ test runtime client/APK/chịu tải nhiều CCU>
  ```
