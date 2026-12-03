package vn.rikkei.helpdesk;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import vn.rikkei.helpdesk.ticket.Ticket;
import vn.rikkei.helpdesk.ticket.TicketRepository;

@SpringBootTest
@AutoConfigureMockMvc
class TicketSlaBreachTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private TicketRepository ticketRepository;

    @Test
    void duLieuMauChiTraVeYeuCauOpenHoacInProgressTreSlaVaDungTruong() throws Exception {
        // data.sql:
        // id=1: HIGH (SLA 24), OPEN, -30h -> trễ 6h
        // id=2: URGENT (SLA 4), IN_PROGRESS, -6h -> trễ 2h
        // id=3: MEDIUM (SLA 72), RESOLVED, -80h -> bỏ qua (RESOLVED)
        // id=4: LOW (SLA 168), OPEN, -2h -> chưa trễ
        mvc.perform(get("/api/tickets/sla-breaches"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[*].id", contains(1, 2)))
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].subject").value("Không đăng nhập được"))
                .andExpect(jsonPath("$[0].priority").value("HIGH"))
                .andExpect(jsonPath("$[0].status").value("OPEN"))
                .andExpect(jsonPath("$[0].createdAt", notNullValue()))
                .andExpect(jsonPath("$[0].hoursOpen").value(30))
                .andExpect(jsonPath("$[0].slaHours").value(24))
                .andExpect(jsonPath("$[1].id").value(2))
                .andExpect(jsonPath("$[1].subject").value("Bị trừ tiền 2 lần"))
                .andExpect(jsonPath("$[1].priority").value("URGENT"))
                .andExpect(jsonPath("$[1].status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$[1].createdAt", notNullValue()))
                .andExpect(jsonPath("$[1].hoursOpen").value(6))
                .andExpect(jsonPath("$[1].slaHours").value(4));
    }

    @Test
    @Transactional
    void khongTinhTreKhiHoursOpenBangDungSlaVaTinhLamTronXuong() throws Exception {
        LocalDateTime now = LocalDateTime.now();

        // Đúng biên làm tròn xuống (4h59p -> 4 <= 4, 72h50p -> 72 <= 72, 168h55p -> 168 <= 168): không trễ
        saveTicket("URGENT", "OPEN", now.minusHours(4).minusMinutes(59));
        saveTicket("MEDIUM", "OPEN", now.minusHours(72).minusMinutes(50));
        saveTicket("LOW", "IN_PROGRESS", now.minusHours(168).minusMinutes(55));
        // Đã CLOSED dù mở lâu: bỏ qua
        saveTicket("URGENT", "CLOSED", now.minusHours(100));

        // Vừa vượt SLA 1 giờ (hoursOpen > slaHours): tính trễ
        Ticket medBreach = saveTicket("MEDIUM", "OPEN", now.minusHours(73).minusMinutes(10));
        Ticket lowBreach = saveTicket("LOW", "IN_PROGRESS", now.minusHours(169).minusMinutes(5));

        mvc.perform(get("/api/tickets/sla-breaches"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(4)))
                // id=1 (trễ 6), id=2 (trễ 2), medBreach (trễ 1), lowBreach (trễ 1, id lớn hơn)
                .andExpect(jsonPath("$[*].id",
                        contains(1, 2, medBreach.getId().intValue(), lowBreach.getId().intValue())))
                .andExpect(jsonPath("$[2].hoursOpen").value(73))
                .andExpect(jsonPath("$[2].slaHours").value(72))
                .andExpect(jsonPath("$[3].hoursOpen").value(169))
                .andExpect(jsonPath("$[3].slaHours").value(168));
    }

    @Test
    @Transactional
    void sapXepTheoMucTreGiamDanVaBangNhauThiIdTangDan() throws Exception {
        LocalDateTime now = LocalDateTime.now();

        // Cùng mức trễ 6h với id=1 (30 - 24 = 6), nhưng id lớn hơn 1
        Ticket tieA = saveTicket("URGENT", "OPEN", now.minusHours(10).minusMinutes(15));       // 10 - 4 = 6
        Ticket tieB = saveTicket("HIGH", "IN_PROGRESS", now.minusHours(30).minusMinutes(15));  // 30 - 24 = 6
        // Mức trễ cao nhất: 14 - 4 = 10
        Ticket top = saveTicket("URGENT", "OPEN", now.minusHours(14).minusMinutes(15));        // 14 - 4 = 10

        mvc.perform(get("/api/tickets/sla-breaches"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", contains(
                        top.getId().intValue(),
                        1,
                        tieA.getId().intValue(),
                        tieB.getId().intValue(),
                        2)));
    }

    @Test
    @Transactional
    void khongCoYeuCauTreSlaTraVeMangRong() throws Exception {
        ticketRepository.deleteAll();

        mvc.perform(get("/api/tickets/sla-breaches"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    private Ticket saveTicket(String priority, String status, LocalDateTime createdAt) {
        Ticket t = new Ticket();
        t.setCustomerEmail("sla@example.com");
        t.setSubject("SLA " + priority + " " + status);
        t.setBody("Nội dung kiểm thử SLA");
        t.setPriority(priority);
        t.setStatus(status);
        t.setCreatedAt(createdAt);
        return ticketRepository.saveAndFlush(t);
    }
}
