package vn.rikkei.helpdesk;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import vn.rikkei.helpdesk.ai.LlmClient;
import vn.rikkei.helpdesk.article.ArticleRepository;
import vn.rikkei.helpdesk.ticket.TicketRepository;

@SpringBootTest
@AutoConfigureMockMvc
class AiTriageTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private TicketRepository ticketRepository;

    @Autowired
    private ArticleRepository articleRepository;

    @MockBean
    private LlmClient llmClient;

    @Test
    void triageHopLeTra200DungCauTrucVaKhongLuuDb() throws Exception {
        long ticketsBefore = ticketRepository.count();
        long articlesBefore = articleRepository.count();

        when(llmClient.complete(anyString(), anyString())).thenReturn("""
                {
                  "category": "BILLING",
                  "priority": "URGENT",
                  "articleIds": [3],
                  "replyDraft": "Chào anh/chị, vui lòng cung cấp mã giao dịch để bộ phận thanh toán hỗ trợ hoàn tiền trong 3–5 ngày làm việc."
                }
                """);

        mvc.perform(post("/api/ai/triage")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "subject": "Bị trừ tiền 2 lần",
                                  "body": "Đơn #A12 bị trừ tiền 2 lần khi thanh toán."
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.category").value("BILLING"))
                .andExpect(jsonPath("$.priority").value("URGENT"))
                .andExpect(jsonPath("$.articles", hasSize(1)))
                .andExpect(jsonPath("$.articles[0].id").value(3))
                .andExpect(jsonPath("$.articles[0].title").value("Hoàn tiền khi bị trừ tiền hai lần"))
                .andExpect(jsonPath("$.replyDraft").value(
                        "Chào anh/chị, vui lòng cung cấp mã giao dịch để bộ phận thanh toán hỗ trợ hoàn tiền trong 3–5 ngày làm việc."))
                .andExpect(jsonPath("$.needsReview").value(false))
                .andExpect(jsonPath("$.model").value("gemini-2.5-flash"));

        verify(llmClient).complete(anyString(), anyString());
        assertEquals(ticketsBefore, ticketRepository.count());
        assertEquals(articlesBefore, articleRepository.count());
    }

    @Test
    void triageDauVaoKhongHopLeTra400ValidationFailedVaKhongGoiLlm() throws Exception {
        // Thiếu hoặc rỗng subject / body
        mvc.perform(post("/api/ai/triage")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"subject\":\"\",\"body\":\"Nội dung hợp lệ\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[0].field").value("subject"));

        mvc.perform(post("/api/ai/triage")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"subject\":\"Tiêu đề hợp lệ\",\"body\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[0].field").value("body"));

        // Vượt độ dài tối đa: subject > 200 ký tự
        String longSubject = objectMapper.writeValueAsString(
                Map.of("subject", "a".repeat(201), "body", "Nội dung hợp lệ"));
        mvc.perform(post("/api/ai/triage")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(longSubject))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[0].field").value("subject"));

        // Vượt độ dài tối đa: body > 4000 ký tự
        String longBody = objectMapper.writeValueAsString(
                Map.of("subject", "Tiêu đề hợp lệ", "body", "b".repeat(4001)));
        mvc.perform(post("/api/ai/triage")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(longBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[0].field").value("body"));

        // Đảm bảo tuyệt đối không gọi LLM khi dữ liệu đầu vào sai
        verifyNoInteractions(llmClient);
    }

    @Test
    void triageBienDoDaiToiDa200Va4000DuocChapNhan() throws Exception {
        when(llmClient.complete(anyString(), anyString())).thenReturn("""
                {
                  "category": "TECHNICAL",
                  "priority": "MEDIUM",
                  "articleIds": [4],
                  "replyDraft": "Chào anh/chị, vui lòng xoá bộ nhớ đệm và cập nhật ứng dụng."
                }
                """);

        String maxValid = objectMapper.writeValueAsString(
                Map.of("subject", "s".repeat(200), "body", "b".repeat(4000)));
        mvc.perform(post("/api/ai/triage")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(maxValid))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.category").value("TECHNICAL"))
                .andExpect(jsonPath("$.articles[0].id").value(4));
    }

    @Test
    void triageLocBoBaiVietBiaTrungToiDa3GiuThuTuVaChuanHoaChuHoa() throws Exception {
        when(llmClient.complete(anyString(), anyString())).thenReturn("""
                ```json
                {
                  "category": "  billing ",
                  "priority": "urgent",
                  "articleIds": [5, 999, 3, 5, "abc", 1, 2, 4],
                  "replyDraft": "   Chào anh/chị, chúng tôi đã tiếp nhận yêu cầu.   "
                }
                ```
                """);

        mvc.perform(post("/api/ai/triage")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"subject\":\"Trừ tiền\",\"body\":\"Bị trừ tiền sai\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.category").value("BILLING"))
                .andExpect(jsonPath("$.priority").value("URGENT"))
                .andExpect(jsonPath("$.articles", hasSize(3)))
                .andExpect(jsonPath("$.articles[*].id", contains(5, 3, 1)))
                .andExpect(jsonPath("$.articles[0].title").value("Theo dõi đơn hàng"))
                .andExpect(jsonPath("$.articles[1].title").value("Hoàn tiền khi bị trừ tiền hai lần"))
                .andExpect(jsonPath("$.articles[2].title").value("Đổi mật khẩu tài khoản"))
                .andExpect(jsonPath("$.replyDraft").value("Chào anh/chị, chúng tôi đã tiếp nhận yêu cầu."))
                .andExpect(jsonPath("$.needsReview").value(false))
                .andExpect(jsonPath("$.model").value("gemini-2.5-flash"));
    }

    @Test
    void triageCategoryHoacPrioritySaiHoacThieuDeNullVaBatNeedsReview() throws Exception {
        // category ngoài danh sách cho phép -> null, needsReview = true
        when(llmClient.complete(anyString(), anyString())).thenReturn("""
                {
                  "category": "PAYMENT_UNKNOWN",
                  "priority": "HIGH",
                  "articleIds": [3],
                  "replyDraft": "Chào anh/chị."
                }
                """);

        mvc.perform(post("/api/ai/triage")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"subject\":\"Hỏi về phí\",\"body\":\"Nội dung\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.category", nullValue()))
                .andExpect(jsonPath("$.priority").value("HIGH"))
                .andExpect(jsonPath("$.needsReview").value(true));

        // priority thiếu, replyDraft thiếu -> priority null, replyDraft "", needsReview = true
        when(llmClient.complete(anyString(), anyString())).thenReturn("""
                {
                  "category": "ACCOUNT",
                  "articleIds": []
                }
                """);

        mvc.perform(post("/api/ai/triage")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"subject\":\"Quên mật khẩu\",\"body\":\"Không vào được\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.category").value("ACCOUNT"))
                .andExpect(jsonPath("$.priority", nullValue()))
                .andExpect(jsonPath("$.articles", hasSize(0)))
                .andExpect(jsonPath("$.replyDraft").value(""))
                .andExpect(jsonPath("$.needsReview").value(true));
    }

    @Test
    void triageReplyDraftCatKhoangTrangVaToiDa1000KyTu() throws Exception {
        String longDraft = "   " + "a".repeat(1200) + "   ";
        when(llmClient.complete(anyString(), anyString())).thenReturn(
                objectMapper.writeValueAsString(Map.of(
                        "category", "SHIPPING",
                        "priority", "LOW",
                        "articleIds", new int[]{5},
                        "replyDraft", longDraft)));

        mvc.perform(post("/api/ai/triage")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"subject\":\"Đơn hàng\",\"body\":\"Tra cứu đơn\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.replyDraft").value("a".repeat(1000)))
                .andExpect(jsonPath("$.needsReview").value(false));
    }
}
