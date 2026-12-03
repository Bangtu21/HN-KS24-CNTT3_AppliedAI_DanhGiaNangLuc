package vn.rikkei.helpdesk.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import vn.rikkei.helpdesk.common.BusinessException;

@Component
public class OpenAiCompatibleLlmClient implements LlmClient {

    private static final Logger log = LoggerFactory.getLogger(OpenAiCompatibleLlmClient.class);

    private final LlmProperties properties;
    private final ObjectMapper objectMapper;

    public OpenAiCompatibleLlmClient(LlmProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Override
    public String complete(String systemPrompt, String userPrompt) {
        String baseUrl = properties.getBaseUrl() == null ? "" : properties.getBaseUrl().trim();
        if (baseUrl.isEmpty()) {
            throw unavailable("Dịch vụ AI chưa được cấu hình địa chỉ kết nối");
        }

        String apiKey = properties.getApiKey() == null ? "" : properties.getApiKey().trim();
        if (apiKey.isEmpty() && !isLocalhost(baseUrl)) {
            throw unavailable("Dịch vụ AI tạm thời không khả dụng");
        }

        Duration timeout = Duration.ofSeconds(Math.max(1, properties.getTimeoutSeconds()));
        String endpoint = baseUrl.endsWith("/") ? baseUrl + "chat/completions" : baseUrl + "/chat/completions";

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("model", properties.getModel());
        payload.put("temperature", 0.2);
        payload.put("response_format", Map.of("type", "json_object"));
        payload.put("messages", List.of(
                Map.of("role", "system", "content", systemPrompt),
                Map.of("role", "user", "content", userPrompt)));

        CompletableFuture<HttpResponse<String>> future = null;
        try {
            String requestBody = objectMapper.writeValueAsString(payload);
            URI uri = URI.create(endpoint);
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(timeout)
                    .build();
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(uri)
                    .timeout(timeout)
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody, StandardCharsets.UTF_8))
                    .build();

            future = client.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            HttpResponse<String> response = future.get(timeout.toMillis(), TimeUnit.MILLISECONDS);

            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.warn("Dịch vụ LLM trả về mã HTTP lỗi {}", response.statusCode());
                throw unavailable("Dịch vụ AI tạm thời không khả dụng");
            }

            JsonNode root;
            try {
                root = objectMapper.readTree(response.body());
            } catch (Exception ex) {
                throw new LlmBadOutputException("Phản hồi từ dịch vụ AI không phải JSON hợp lệ");
            }

            JsonNode content = root.path("choices").path(0).path("message").path("content");
            if (content.isMissingNode() || content.isNull() || !content.isTextual() || content.asText().isBlank()) {
                throw new LlmBadOutputException("Dịch vụ AI không trả về nội dung hợp lệ");
            }
            return content.asText();
        } catch (BusinessException | LlmBadOutputException ex) {
            throw ex;
        } catch (TimeoutException ex) {
            if (future != null) {
                future.cancel(true);
            }
            log.warn("Hết thời gian chờ dịch vụ LLM sau {}s", timeout.toSeconds());
            throw unavailable("Dịch vụ AI tạm thời không khả dụng do quá thời gian chờ");
        } catch (InterruptedException ex) {
            if (future != null) {
                future.cancel(true);
            }
            Thread.currentThread().interrupt();
            throw unavailable("Dịch vụ AI tạm thời không khả dụng");
        } catch (ExecutionException ex) {
            log.warn("Không kết nối được tới dịch vụ LLM: {}", safeCauseName(ex.getCause()));
            throw unavailable("Dịch vụ AI tạm thời không khả dụng");
        } catch (Exception ex) {
            log.warn("Lỗi khi gọi dịch vụ LLM: {}", safeCauseName(ex));
            throw unavailable("Dịch vụ AI tạm thời không khả dụng");
        }
    }

    private static BusinessException unavailable(String message) {
        return new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "AI_UNAVAILABLE", message);
    }

    private static boolean isLocalhost(String url) {
        try {
            String host = URI.create(url).getHost();
            if (host == null) {
                return false;
            }
            String lower = host.toLowerCase(Locale.ROOT);
            return lower.equals("localhost") || lower.equals("127.0.0.1") || lower.equals("::1");
        } catch (Exception ex) {
            return false;
        }
    }

    private static String safeCauseName(Throwable t) {
        return t == null ? "unknown" : t.getClass().getSimpleName();
    }
}
