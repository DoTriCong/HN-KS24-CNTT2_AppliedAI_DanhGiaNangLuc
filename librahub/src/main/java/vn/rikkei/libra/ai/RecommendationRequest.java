package vn.rikkei.libra.ai;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body của POST /api/ai/recommendations. limit không bắt buộc (mặc định 3). */
public record RecommendationRequest(
        @NotBlank(message = "query là bắt buộc, không được rỗng")
        @Size(max = 500, message = "query tối đa 500 ký tự") String query,
        @Min(value = 1, message = "limit tối thiểu là 1")
        @Max(value = 5, message = "limit tối đa là 5") Integer limit) {

    public static final int DEFAULT_LIMIT = 3;

    public int limitOrDefault() {
        return limit == null ? DEFAULT_LIMIT : limit;
    }
}
