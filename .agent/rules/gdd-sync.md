---
description: Định tuyến đọc đúng Skill chuyên biệt theo mảng công việc và giữ đồng bộ tài liệu mà không đọc tràn toàn bộ dự án
alwaysApply: true
---

# Quy Tắc Định Tuyến Skill & Đồng Bộ Tài Liệu (`TLR`)

1. Trước khi sửa tính năng nào trong `d:\VibeCode\TLR`, hãy tra bảng trong `AGENTS.md` và **chỉ đọc đúng `SKILL.md` tương ứng trong `.agent/skills/`** (không đọc toàn bộ `GDD.md`; **CẤM TUYỆT ĐỐI đọc, liệt kê hoặc tìm kiếm trong thư mục `Tham_Khao/` nếu không được người dùng yêu cầu trực tiếp**).
2. Khi thêm/sửa hình ảnh, thao tác trên `Assets_Game/` và chạy `python scripts/sync_assets.py`; giữ nguyên `Tham_Khao/Assets_ThamKhao/` làm kho tư liệu tham khảo.
3. Nếu thay đổi làm đổi cơ chế/chỉ số thiết kế của game, cập nhật lại `SKILL.md` của phân hệ đó và mục tương ứng trong `GDD.md`.
