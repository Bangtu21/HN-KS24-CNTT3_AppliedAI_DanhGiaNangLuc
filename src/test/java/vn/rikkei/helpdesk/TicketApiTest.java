package vn.rikkei.helpdesk;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
class TicketApiTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void b1_danhSachYeuCauSapXepMoiNhatLenDau() throws Exception {
        // Dữ liệu mẫu data.sql: id=4 (-2h), id=2 (-6h), id=1 (-30h), id=3 (-80h)
        mvc.perform(get("/api/tickets"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.content[*].id", contains(4, 2, 1, 3)))
                .andExpect(jsonPath("$.content[0].subject").value("App bị treo"))
                .andExpect(jsonPath("$.content[3].subject").value("Giao hàng chậm"));
    }

    @Test
    @Transactional
    void b1_yeuCauMoiTaoXuatHienODauDanhSachVaDungThuTuKhiCungGiay() throws Exception {
        String body1 = """
                {
                  "customerEmail": "new1@example.com",
                  "subject": "Yêu cầu mới 1",
                  "body": "Nội dung yêu cầu mới 1",
                  "priority": "HIGH"
                }
                """;
        String body2 = """
                {
                  "customerEmail": "new2@example.com",
                  "subject": "Yêu cầu mới 2",
                  "body": "Nội dung yêu cầu mới 2",
                  "priority": "HIGH"
                }
                """;

        MvcResult r1 = mvc.perform(post("/api/tickets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body1))
                .andExpect(status().isCreated())
                .andReturn();
        MvcResult r2 = mvc.perform(post("/api/tickets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body2))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode t1 = objectMapper.readTree(r1.getResponse().getContentAsString());
        JsonNode t2 = objectMapper.readTree(r2.getResponse().getContentAsString());
        int id1 = t1.get("id").asInt();
        int id2 = t2.get("id").asInt();

        mvc.perform(get("/api/tickets").param("size", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id", contains(id2, id1, 4)));

        // Đảm bảo bộ lọc status + phân trang vẫn hoạt động đúng theo thứ tự mới nhất trước
        mvc.perform(get("/api/tickets")
                        .param("status", "OPEN")
                        .param("page", "0")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id", contains(id2, id1)));
    }

    @Test
    @Transactional
    void b2_khongChoDongTrucTiepYeuCauDangOpen() throws Exception {
        // Ticket id=1 đang có trạng thái OPEN trong data.sql
        mvc.perform(patch("/api/tickets/1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CLOSED\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("INVALID_TRANSITION"));

        // Trạng thái của ticket id=1 vẫn giữ nguyên OPEN
        mvc.perform(get("/api/tickets/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OPEN"));
    }

    @Test
    @Transactional
    void b2_choPhepChuyenTrangThaiDungQuyTrinhTuOpenDenClosed() throws Exception {
        // OPEN -> IN_PROGRESS
        mvc.perform(patch("/api/tickets/1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));

        // IN_PROGRESS -> RESOLVED
        mvc.perform(patch("/api/tickets/1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"RESOLVED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"));

        // RESOLVED -> IN_PROGRESS (mở lại để xử lý tiếp)
        mvc.perform(patch("/api/tickets/1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));

        // IN_PROGRESS -> RESOLVED -> CLOSED
        mvc.perform(patch("/api/tickets/1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"RESOLVED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"));

        mvc.perform(patch("/api/tickets/1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CLOSED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"));

        // CLOSED không thể chuyển sang trạng thái khác
        mvc.perform(patch("/api/tickets/1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("INVALID_TRANSITION"));
    }

    @Test
    @Transactional
    void b3_chuyenSangResolvedPhaiCapNhatResolvedAtVaXoaKhiMoLai() throws Exception {
        // Ticket id=2 đang IN_PROGRESS và resolvedAt = null trong data.sql
        MvcResult resolvedRes = mvc.perform(patch("/api/tickets/2/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"RESOLVED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"))
                .andExpect(jsonPath("$.resolvedAt", notNullValue()))
                .andReturn();

        String resolvedAt = objectMapper.readTree(resolvedRes.getResponse().getContentAsString())
                .get("resolvedAt").asText();

        // Kiểm tra lại bằng GET để chắc chắn đã lưu xuống DB
        mvc.perform(get("/api/tickets/2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resolvedAt").value(resolvedAt));

        // Mở lại RESOLVED -> IN_PROGRESS phải xoá resolvedAt về null
        mvc.perform(patch("/api/tickets/2/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.resolvedAt", nullValue()));
    }

    @Test
    @Transactional
    void b3_dongYeuCauTuResolvedGiuNguyenResolvedAt() throws Exception {
        // Ticket id=3 đang RESOLVED và đã có sẵn resolvedAt trong data.sql
        MvcResult before = mvc.perform(get("/api/tickets/3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"))
                .andExpect(jsonPath("$.resolvedAt", notNullValue()))
                .andReturn();
        String originalResolvedAt = objectMapper.readTree(before.getResponse().getContentAsString())
                .get("resolvedAt").asText();

        mvc.perform(patch("/api/tickets/3/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CLOSED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"))
                .andExpect(jsonPath("$.resolvedAt").value(originalResolvedAt));
    }
}
