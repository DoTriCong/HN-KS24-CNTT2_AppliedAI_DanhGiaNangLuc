package vn.rikkei.libra.loan;

import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.rikkei.libra.book.Book;
import vn.rikkei.libra.book.BookRepository;
import vn.rikkei.libra.common.BadRequestException;
import vn.rikkei.libra.common.BusinessException;
import vn.rikkei.libra.common.ResourceNotFoundException;

@Service
@Transactional
public class LoanService {

    /** Mỗi lượt mượn được giữ sách 14 ngày. */
    public static final int LOAN_DAYS = 14;

    /** Mỗi lần gia hạn thêm 7 ngày, tối đa 2 lần. */
    public static final int RENEW_DAYS = 7;
    public static final int MAX_RENEWALS = 2;

    private final LoanRepository loanRepository;
    private final BookRepository bookRepository;

    public LoanService(LoanRepository loanRepository, BookRepository bookRepository) {
        this.loanRepository = loanRepository;
        this.bookRepository = bookRepository;
    }

    public LoanResponse borrow(CreateLoanRequest req) {
        Book book = bookRepository.findById(req.bookId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy sách id=" + req.bookId()));
        if (book.getAvailableCopies() <= 0) {
            throw new BusinessException(HttpStatus.CONFLICT, "NO_COPY_AVAILABLE", "Sách đã được mượn hết");
        }
        book.setAvailableCopies(book.getAvailableCopies() - 1);
        Loan loan = new Loan();
        loan.setBook(book);
        loan.setReaderEmail(req.readerEmail().trim().toLowerCase());
        LocalDate today = LocalDate.now();
        loan.setBorrowedAt(today);
        loan.setDueDate(today.plusDays(LOAN_DAYS));
        return LoanResponse.from(loanRepository.save(loan));
    }

    public LoanResponse returnBook(Long loanId) {
        Loan loan = loanRepository.findById(loanId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy lượt mượn id=" + loanId));
        if (loan.getReturnedAt() != null) {
            throw new BusinessException(HttpStatus.CONFLICT, "ALREADY_RETURNED", "Lượt mượn này đã trả sách");
        }
        loan.setReturnedAt(LocalDate.now());
        Book book = loan.getBook();
        book.setAvailableCopies(book.getAvailableCopies() + 1);
        return LoanResponse.from(loan);
    }

    /** Gia hạn: kiểm tra lần lượt 404, ALREADY_RETURNED, OVERDUE, RENEW_LIMIT. */
    public LoanResponse renew(Long loanId) {
        Loan loan = loanRepository.findById(loanId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy lượt mượn id=" + loanId));
        if (loan.getReturnedAt() != null) {
            throw new BusinessException(HttpStatus.CONFLICT, "ALREADY_RETURNED", "Lượt mượn này đã trả sách");
        }
        if (loan.getDueDate().isBefore(LocalDate.now())) {
            throw new BusinessException(HttpStatus.CONFLICT, "OVERDUE", "Lượt mượn đã quá hạn, không thể gia hạn");
        }
        int renewed = loan.getRenewCount() == null ? 0 : loan.getRenewCount();
        if (renewed >= MAX_RENEWALS) {
            throw new BusinessException(HttpStatus.CONFLICT, "RENEW_LIMIT",
                    "Đã gia hạn tối đa " + MAX_RENEWALS + " lần");
        }
        loan.setDueDate(loan.getDueDate().plusDays(RENEW_DAYS));
        loan.setRenewCount(renewed + 1);
        return LoanResponse.from(loan);
    }

    /** Lượt mượn của một bạn đọc, tùy chọn lọc theo status (ACTIVE, OVERDUE, RETURNED). */
    @Transactional(readOnly = true)
    public List<ReaderLoanResponse> findLoansOfReader(String email, String status) {
        LoanStatus filter = null;
        if (status != null && !status.isBlank()) {
            try {
                filter = LoanStatus.valueOf(status.trim());
            } catch (IllegalArgumentException e) {
                throw new BadRequestException("status phải là ACTIVE, OVERDUE hoặc RETURNED");
            }
        }
        LocalDate today = LocalDate.now();
        final LoanStatus wanted = filter;
        return loanRepository.findByReaderEmailIgnoreCaseOrderByDueDateAscIdAsc(email.trim()).stream()
                .map(l -> ReaderLoanResponse.from(l, today))
                .filter(r -> wanted == null || r.status() == wanted)
                .toList();
    }
}
