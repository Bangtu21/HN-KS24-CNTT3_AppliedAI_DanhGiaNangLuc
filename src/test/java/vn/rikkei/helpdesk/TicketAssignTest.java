package vn.rikkei.helpdesk;

import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
class TicketAssignTest {

    @Autowired
    private MockMvc mvc;

    @Test
    @Transactional
    void phanCongYeuCauOpenChuyenSangInProgressVaLuuEmailChuThuong() throws Exception {
        mvc.perform(post("/api/tickets/1/assign")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assignee\":\"CS5@HelpDesk.VN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.customerEmail").value("an.nguyen@example.com"))
                .andExpect(jsonPath("$.subject").value("Không đăng nhập được"))
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.assignee").value("cs5@helpdesk.vn"))
                .andExpect(jsonPath("$.createdAt", notNullValue()))
                .andExpect(jsonPath("$.resolvedAt", nullValue()));

        mvc.perform(get("/api/tickets/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.assignee").value("cs5@helpdesk.vn"));
    }

    @Test
    @Transactional
    void phanCongLaiYeuCauInProgressGiuTrangThaiVaDoiNguoiPhuTrach() throws Exception {
        mvc.perform(post("/api/tickets/2/assign")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assignee\":\"CS9@HelpDesk.VN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(2))
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.assignee").value("cs9@helpdesk.vn"));

        mvc.perform(get("/api/tickets/2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.assignee").value("cs9@helpdesk.vn"));
    }

    @Test
    void phanCongYeuCauKhongTonTaiTra404NotFound() throws Exception {
        mvc.perform(post("/api/tickets/9999/assign")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assignee\":\"cs5@helpdesk.vn\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    @Transactional
    void phanCongYeuCauDaResolvedTra409InvalidState() throws Exception {
        mvc.perform(post("/api/tickets/3/assign")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assignee\":\"cs5@helpdesk.vn\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("INVALID_STATE"));

        mvc.perform(get("/api/tickets/3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"))
                .andExpect(jsonPath("$.assignee").value("cs2@helpdesk.vn"));
    }

    @Test
    @Transactional
    void phanCongYeuCauDaClosedTra409InvalidState() throws Exception {
        mvc.perform(patch("/api/tickets/3/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CLOSED\"}"))
                .andExpect(status().isOk());

        mvc.perform(post("/api/tickets/3/assign")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assignee\":\"cs5@helpdesk.vn\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("INVALID_STATE"));
    }

    @Test
    void phanCongSaiDinhDangHoacThieuEmailTra400ValidationFailed() throws Exception {
        mvc.perform(post("/api/tickets/1/assign")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[0].field").value("assignee"));

        mvc.perform(post("/api/tickets/1/assign")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assignee\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));

        mvc.perform(post("/api/tickets/1/assign")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assignee\":\"khong-phai-email\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));
    }
}
