package vn.rikkei.libra;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Chứng minh đã sửa B1 (tìm kiếm), B2 (hạn trả), B3 (trả sách tăng số bản). */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class BugFixesTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void b1_timTheoTenSachKhongPhanBietHoaThuong() throws Exception {
        mvc.perform(get("/api/books").param("keyword", "holmes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Sherlock Holmes Toàn Tập"));
        mvc.perform(get("/api/books").param("keyword", "HOLMES"))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void b1_timTheoTenTacGia() throws Exception {
        mvc.perform(get("/api/books").param("keyword", "hawking"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].author").value("Stephen Hawking"));
    }

    @Test
    void b2_hanTraBangNgayMuonCong14Ngay() throws Exception {
        LocalDate today = LocalDate.now();
        mvc.perform(post("/api/loans").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":3,\"readerEmail\":\"test@x.com\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.borrowedAt").value(today.toString()))
                .andExpect(jsonPath("$.dueDate").value(today.plusDays(14).toString()));
    }

    @Test
    void b3_traSachLamSoBanConTangMot() throws Exception {
        // lượt mượn 1 là sách id 1 (3 bản còn trong dữ liệu mẫu), chưa trả
        mvc.perform(get("/api/books/1")).andExpect(jsonPath("$.availableCopies").value(3));
        mvc.perform(post("/api/loans/1/return"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.returnedAt").value(LocalDate.now().toString()));
        mvc.perform(get("/api/books/1")).andExpect(jsonPath("$.availableCopies").value(4));
        mvc.perform(post("/api/loans/1/return"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("ALREADY_RETURNED"));
    }
}
