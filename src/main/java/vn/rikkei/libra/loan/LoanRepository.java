package vn.rikkei.libra.loan;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LoanRepository extends JpaRepository<Loan, Long> {

    List<Loan> findByReaderEmailOrderByDueDateAscIdAsc(String readerEmail);

    /** Email không phân biệt hoa thường; sắp theo hạn trả tăng dần, bằng nhau thì theo id. */
    List<Loan> findByReaderEmailIgnoreCaseOrderByDueDateAscIdAsc(String readerEmail);
}
