package vn.rikkei.libra.ai;

/** title, author lấy từ CSDL; reason lấy từ mô hình. */
public record RecommendationItem(Long bookId, String title, String author, String reason) {
}
