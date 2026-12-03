package vn.rikkei.libra.ai;

import com.fasterxml.jackson.core.JsonProcessingException;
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
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import vn.rikkei.libra.common.BusinessException;

/**
 * Client gọi API Chat Completions kiểu OpenAI. Cấu hình lấy từ llm.* (biến môi trường), không có khoá trong mã.
 * Mọi lỗi kết nối, mã HTTP lỗi hoặc quá thời gian đều thành 503 AI_UNAVAILABLE; không đưa khoá vào thông báo.
 */
@Component
public class LlmClient {

    private static final Logger log = LoggerFactory.getLogger(LlmClient.class);
    private static final long MAX_RETRY_AFTER_MS = 3000;
    private static final long DEFAULT_RETRY_AFTER_MS = 1000;

    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final int timeoutSeconds;
    private final ObjectMapper om;
    private final HttpClient http;

    public LlmClient(@Value("${llm.base-url}") String baseUrl,
                     @Value("${llm.api-key:}") String apiKey,
                     @Value("${llm.model}") String model,
                     @Value("${llm.timeout-seconds:20}") int timeoutSeconds,
                     ObjectMapper om) {
        this.baseUrl = baseUrl == null ? "" : baseUrl.trim().replaceAll("/+$", "");
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model;
        this.timeoutSeconds = timeoutSeconds > 0 ? timeoutSeconds : 20;
        this.om = om;
        this.http = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(this.timeoutSeconds))
                .build();
    }

    public String getModel() {
        return model;
    }

    /**
     * Gửi một tin system + một tin user, trả về nội dung choices[0].message.content
     * (chuỗi rỗng nếu phản hồi 2xx nhưng không có nội dung dùng được).
     */
    public String complete(String systemPrompt, String userPrompt) {
        try {
            HttpRequest request = buildRequest(systemPrompt, userPrompt);
            HttpResponse<String> response = send(request);
            if (response.statusCode() == 429) {
                // Vượt hạn mức: chờ (Retry-After, tối đa 3 giây) rồi thử lại đúng một lần.
                sleep(retryAfterMillis(response));
                response = send(request);
            }
            if (response.statusCode() / 100 != 2) {
                log.warn("LLM trả mã HTTP {}", response.statusCode());
                throw unavailable();
            }
            return extractContent(response.body());
        } catch (BusinessException e) {
            throw e;
        } catch (RuntimeException e) {
            log.warn("Gọi LLM thất bại: {}", e.getClass().getSimpleName());
            throw unavailable();
        }
    }

    private HttpRequest buildRequest(String systemPrompt, String userPrompt) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("temperature", 0.2);
        body.put("response_format", Map.of("type", "json_object"));
        body.put("messages", List.of(
                Map.of("role", "system", "content", systemPrompt),
                Map.of("role", "user", "content", userPrompt)));
        String json;
        try {
            json = om.writeValueAsString(body);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Không tạo được body", e);
        }
        return HttpRequest.newBuilder(URI.create(baseUrl + "/chat/completions"))
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
                .build();
    }

    /** Giới hạn cứng toàn bộ thời gian một lần gọi (gồm cả đọc body), không để request treo. */
    private HttpResponse<String> send(HttpRequest request) {
        try {
            return http.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                    .orTimeout(timeoutSeconds, TimeUnit.SECONDS)
                    .get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw unavailable();
        } catch (ExecutionException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            log.warn("Gọi LLM thất bại: {}", cause.getClass().getSimpleName());
            throw unavailable();
        }
    }

    private long retryAfterMillis(HttpResponse<String> response) {
        long ms = response.headers().firstValue("Retry-After").map(v -> {
            try {
                return Long.parseLong(v.trim()) * 1000;
            } catch (NumberFormatException e) {
                return DEFAULT_RETRY_AFTER_MS;
            }
        }).orElse(DEFAULT_RETRY_AFTER_MS);
        return Math.max(0, Math.min(ms, MAX_RETRY_AFTER_MS));
    }

    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw unavailable();
        }
    }

    private String extractContent(String body) {
        try {
            JsonNode content = om.readTree(body).path("choices").path(0).path("message").path("content");
            return content.isTextual() ? content.asText() : "";
        } catch (JsonProcessingException | RuntimeException e) {
            return "";
        }
    }

    private BusinessException unavailable() {
        return new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "AI_UNAVAILABLE",
                "Dịch vụ AI tạm thời không phản hồi");
    }
}
