# Bài làm Applied AI

Họ tên: Bàng Trọng Tú
Mã sinh viên: B24DTCN444
Lớp: CNTT3
Repository: 
Công cụ AI đã dùng (ví dụ ChatGPT, Gemini, Claude, Copilot): Gemini

## 1. Nhật ký dùng AI (Mục 4.4 – tối thiểu 5 dòng, mỗi dòng đủ 4 cột)

| # | Bạn hỏi / giao việc gì cho AI | AI trả lời / sinh ra gì (tóm tắt) | Bạn giữ, sửa hay bỏ – vì sao | Bạn kiểm chứng bằng cách nào (lệnh, test, kết quả) |
|---|---|---|---|---|
| 1 |  |  |  |  |
| 2 |  |  |  |  |
| 3 |  |  |  |  |
| 4 |  |  |  |  |
| 5 |  |  |  |  |

## 2. Lỗi đã sửa (Mục 4.1)

| Lỗi | Nguyên nhân (tệp, dòng) | Cách sửa | Test chứng minh |
|---|---|---|---|
| B1 | `src/main/java/vn/rikkei/helpdesk/ticket/TicketService.java`, dòng 38: phương thức `search()` sắp xếp tăng dần (`Sort.by("createdAt").ascending().and(Sort.by("id").ascending())`) nên đẩy yêu cầu cũ nhất lên đầu. | Đổi chiều sắp xếp thành giảm dần: `Sort.by("createdAt").descending().and(Sort.by("id").descending())` để yêu cầu mới nhất lên đầu (và giữ đúng thứ tự tạo khi hai yêu cầu có cùng giây `createdAt`). | `src/test/java/vn/rikkei/helpdesk/TicketApiTest.java` (`b1_danhSachYeuCauSapXepMoiNhatLenDau`, `b1_yeuCauMoiTaoXuatHienODauDanhSachVaDungThuTuKhiCungGiay`) + `TuKiemTraTest`. Trước khi sửa: fail 2/2 test B1 (trả về thứ tự id `[3, 1, 2, 4]` thay vì `[4, 2, 1, 3]`). Sau khi sửa: chạy Gradle `test --rerun-tasks` đạt 4/4 test (`BUILD SUCCESSFUL`). |
| B2 | `src/main/java/vn/rikkei/helpdesk/ticket/TicketService.java`, dòng 22: bảng chuyển trạng thái `CHUYEN` cho phép `"OPEN"` chuyển thẳng sang `"CLOSED"` (`List.of("IN_PROGRESS", "CLOSED")`), nên `changeStatus()` cho đóng trực tiếp yêu cầu chưa xử lý. | Loại bỏ `"CLOSED"` khỏi danh sách trạng thái đích của `"OPEN"`, chỉ giữ `List.of("IN_PROGRESS")` để từ `OPEN` bắt buộc qua `IN_PROGRESS` → `RESOLVED` rồi mới được `CLOSED` (chuyển thẳng `OPEN` → `CLOSED` sẽ ném `BusinessException` 409 `INVALID_TRANSITION`). | `src/test/java/vn/rikkei/helpdesk/TicketApiTest.java` (`b2_khongChoDongTrucTiepYeuCauDangOpen`, `b2_choPhepChuyenTrangThaiDungQuyTrinhTuOpenDenClosed`) + test B1 + `TuKiemTraTest`. Trước khi sửa: fail `b2_khongChoDongTrucTiepYeuCauDangOpen` (HTTP `200` thay vì `409`). Sau khi sửa: chạy Gradle `test --rerun-tasks` đạt 6/6 test (`BUILD SUCCESSFUL`). |
| B3 |  |  |  |

## 3. Tính năng AI POST /api/ai/triage (Mục 4.3)

### Prompt hệ thống bạn dùng (dán nguyên văn)

### Bạn xử lý thế nào khi mô hình trả sai định dạng, bịa dữ liệu, hoặc dịch vụ lỗi

### Một lần AI (trợ lý lập trình) gợi ý sai và bạn phát hiện ra
