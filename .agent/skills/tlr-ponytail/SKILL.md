---
name: tlr-ponytail
description: >-
  Use this skill for ALL code writing, bug fixing, refactoring, and module
  splitting in Chien Binh Rong Online (Server & Client). Enforces minimalist
  Senior Dev discipline adapted 100% to TLR: strict YAGNI, tlr103/helper
  reuse first, <=400-line single-responsibility splits via FeatureFlags hooks,
  full caller tracing with batch_search/javap, zero-GC 60 FPS & Android D8/TextureData
  safety, and all 7 AGENTS.md hard invariants.
---

# Kỷ Luật Senior Dev Tối Giản Chuẩn TLR (`tlr-ponytail`)

Áp dụng cho **mọi tác vụ viết code, sửa bug và tách module** trên cả Server (`Server/src/tlr/server/`) và Client (`Client/patch_src/`) của **Chiến Binh Rồng Online** (`D:\VibeCode\TLR`).

## 1. YAGNI Nghiêm Ngặt (Không Code Thừa)
- **Không viết thứ chưa được yêu cầu**: cấm thêm tính năng, tham số cấu hình, tùy chọn dự phòng, interface chỉ có 1 implementation, class wrapper trung gian hoặc code "để dành sau này".
- **Xóa tốt hơn thêm**: loại bỏ code chết (`dead code`), nhánh lặp, biến thừa và tránh comment dài dòng kể lể lịch sử (chỉ comment ngắn gọn *tại sao* ở chỗ không hiển nhiên).
- **Cấm đọc `Tham_Khao/` & Không tự ý kéo asset**: **CẤM TUYỆT ĐỐI** đọc, liệt kê, tìm kiếm hoặc lấy bất kỳ file/ảnh/mã nguồn/vật phẩm nào từ `Tham_Khao/` nếu không có yêu cầu trực tiếp từ người dùng.
- **Không che lỗi**: cấm dùng `try/catch` nuốt exception mơ hồ hoặc fallback vá triệu chứng thay vì sửa đúng nguyên nhân gốc.

## 2. Tái Sử Dụng Đồ Gốc `tlr103` & Helper Dự Án Trước Tiên
Trước khi viết class/tiện ích mới, kiểm tra và dùng lại đúng đồ có sẵn trong repo:
- **Client (`Client/patch_src/` & `Client/game.jar.bak_tlr103`)**:
  - Ưu tiên widget, base class và NinePatch gốc của `tlr103`: `lv`, `aly`, `alg`, `all`, `amc`, `ans`, `atq`, `ato`, `atr`, `atu`, `acy.a("mainimg/...")` (`mainimg/46`, `50`, `52`, `53`, `113`, `19..30`).
  - Luôn chạy `Client\jre\bin\javap.exe -cp Client\game.jar.bak_tlr103 -p <class>` trước khi chạm class obfuscated mới (tránh nhầm tên lớp `v1.0.2` trong `Tham_Khao/` với `tlr103`).
  - Tái sử dụng helper dự án sẵn có: `UiPalette`, `UiCrispUtil`, `WorldLayerPipeline`, `UiStageLayerPipeline`, `SocialActionPopupHelper`, `V2SkillEngine` (cùng bộ đăng nhập/font `NroLoginCreateUi`, `NroLoginModalHelper`, `NroMFont`, `NroMGraphics`, `NroPaintPopUp`).
- **Server (`Server/src/tlr/server/`)**:
  - Tái sử dụng các lõi có sẵn: `PacketWriter`, `DataMain`, `WorldConfig`, `ForgeConfig`, `CombatDamageEngine` (cùng `FeatureFlags`, `WorldRegions`, `PlayerAccount`).

## 3. Hòa Hợp Tuyệt Đối Với Luật Tách File Đơn Nhiệm (`<= 400` Dòng)
Khắc phục xung đột giữa tối giản cực đoan và chống phình file cũ trong `AGENTS.md`:
- **Sửa bug / chỉnh nhỏ tính năng đã có**: sửa ngắn gọn nhất ngay tại gốc rễ trong **đúng file đơn nhiệm** của nó theo Bảng Định Tuyến `AGENTS.md` (xóa code thừa tốt hơn thêm code mới).
- **Làm tính năng mới hoặc tách file cũ `> 500` dòng**: **BẮT BUỘC** tạo file riêng `<= 400` dòng + chỉ đặt **`1–3` dòng hook** kèm công tắc `FeatureFlags.ENABLE_...` tại file điều phối cũ (theo `tlr-new-feature`). **Tuyệt đối không** viện cớ "code ngắn" để nhồi logic mới vào `GameWorld.java`, `TlrServerMain.java`, `PlayerAccount.java`, `NpcDialogueManager.java`, `ItemUseManager.java`, `BagEquipManager.java` hay các class obfuscated gốc.
- **Bên trong file mới**: viết tối giản, trực diện nhất (**lý tưởng `80–250` dòng**, trần cứng `<= 400` dòng), đi thẳng vào nghiệp vụ chính, không boilerplate rườm rà, không đẻ thêm interface/wrapper vụn vặt.

## 4. Kỷ Luật Sửa Bug & Đường Nóng 60 FPS / Đa Nền Tảng
- **Truy vết đủ caller trước khi sửa**: Trước khi đổi chữ ký, kiểu trả về hoặc hành vi một hàm/trường, dùng `agy-fast` (`batch_search`) tìm **TOÀN BỘ caller** trên cả `Server/src` và `Client/patch_src` (kèm `javap` nếu chạm class gốc `tlr103`). Sửa **1 chỗ gốc duy nhất** và cập nhật đủ mọi caller — không tạo hàm `...V2` để giữ xác hàm cũ.
- **Đường nóng Render Client (`draw`, `c(acw)`, `render(float)`, `b(float)`) & AI/Tick Server (`MobZoneAiLoop`, `GameWorld`)**:
  - **`0` cấp phát rác GC mỗi frame**: tái sử dụng field (`Vector2`, `IntIntMap`, buffer/mảng tĩnh, vòng lặp index); cấm `new`, nối chuỗi `String`, lambda/iterator tạo rác mỗi frame/tick.
  - **`0` truy vấn ổ đĩa lặp lại mỗi frame**: load và cache một lần vào RAM — **cache cả kết quả miss/không có file** (như `EMPTY_BELOW_CACHE.put(key, 0)` trong `aal.java`) để không gọi `exists()` hoặc đọc đĩa ở các frame sau.
  - **Luôn hoàn trả trạng thái đồ họa**: gọi `acx.e()` (`img.e()`) sau khi flip/vẽ `acx` cached, khôi phục `Batch` color (`g.d()` / `Color.WHITE`), projection matrix và `ScissorStack` sau khi vẽ xong.
  - **Chạy đúng trên cả PC JVM lẫn Android APK (`TextureData` / D8)**: không dùng reflection/`MethodHandle` dễ gãy khi shrink/D8; khi đọc pixel/kích thước texture phải xử lý an toàn `TextureData` (`prepare()` / `consumePixmap()` / `disposePixmap()`) kèm fallback `FileHandle`/`Gdx2DPixmap` trên Android và luôn `dispose()` `Pixmap` tự tạo trong `finally`.

## 5. Giữ Nguyên 7 Bất Biến Cứng Của `AGENTS.md`
Không bao giờ "tối giản" bằng cách cắt bỏ kiểm tra an toàn hoặc bước xác minh:
- **An toàn Packet & Dữ liệu Server**: kiểm tra chặt mọi đầu vào packet từ Client (chống số âm, `0` bất hợp lệ, tràn `int`/`long` vàng/ngọc/EXP/số lượng, sai slot/owner, race condition/dupe); bảo vệ tuyệt đối dữ liệu nhân vật `Server/data/players/*.json` (tương thích save cũ, không xóa/ghi đè bừa bãi).
- **UI/VFX & Gameplay Client**: bắt buộc dùng **`UiPalette.java`** theo quy chuẩn **4 tầng cỡ chữ** (`34/30` tên ngoài map, `30–33` tiêu đề, `25–27` HUD/chỉ số/nút, `24–25` mô tả bé hơn chỉ số `2–3px`, cấm `< 24.0f`), **6 nhóm màu chuẩn** (Tiêu đề/Số Vàng `#FFE040`, Mô tả Trắng `#FFFFFF` có viền `aeh.g`/`aeh.f` hoặc Nâu `#562705` trên nền kem, Cấp độ **CHỈ Trắng/Vàng/Đỏ**, Đạt/Gợi ý Xanh lá `#7CFF5B`, Đặc biệt Xanh băng `#7AE8FF`, Cảnh báo/Khóa Đỏ cam `#FF6B5B`), giãn dòng `1.32–1.42`, căn giữa chuẩn tâm `Align.center`/`acv.e` (cấm `Align.top (2)` trên nút/ô), HUD nền Cam đồng bộ, bo góc bằng `acy.a("mainimg/...")` hoặc SDF `UiCrispUtil` + snap bước pixel vật lý (cấm `Pixmap.fillCircle`), tuân thủ trục **19 lớp `Z0..Z18`** (`WorldLayerPipeline` + `UiStageLayerPipeline`), giữ đúng bất biến gameplay (`cmd=82` `isSensor=false` khi Boss ở mặt đất, tách `28` skill Player vs `19` skill Boss, tắt `yf.java`, `0` hào quang cố định trên Boss).
- **Khóa test & Quy trình Git**: thêm ít nhất **1 bài test khóa lỗi/tính năng** vào `Server/src/tlr/server/RegressionSmokeVerifier.java`, chạy `python scripts/build_client.py` (nếu sửa `Client/patch_src/`, bắt buộc đạt `-Xverify:all`) và `python scripts/verify_game.py` (đạt `VERIFY_GAME_ALL_GREEN`), làm trên nhánh `feature/<ten>`, đẩy và **GIỮ NGUYÊN** nhánh phụ `origin/feature/<ten>` sau khi gộp `main`.

## 6. Báo Cáo Gọn & Trung Thực
- Chỉ báo cáo đúng file, symbol, kết quả chạy lệnh thực tế đã quan sát sau lần sửa cuối cùng.
- Cuối mỗi báo cáo **luôn kết thúc bằng 1–2 dòng**:
  ```markdown
  Chưa kiểm tra: <phạm vi chưa test thực tế, ví dụ runtime Android APK / load nhiều user>
  Rủi ro cần lưu ý: <edge-case hoặc điểm nhạy cảm cần theo dõi>
  ```
