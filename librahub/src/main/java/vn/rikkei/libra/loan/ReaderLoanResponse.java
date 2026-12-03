package vn.rikkei.libra.loan;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** Một lượt mượn trong danh sách của bạn đọc (Mục 4.2.2). */
public record ReaderLoanResponse(Long id, Long bookId, String bookTitle,
                                 LocalDate borrowedAt, LocalDate dueDate, LocalDate returnedAt,
                                 Integer renewCount, LoanStatus status, long overdueDays, long lateFee) {

    /** Phí trễ hạn mỗi ngày (đồng). */
    public static final long LATE_FEE_PER_DAY = 5000L;

    /** Gọi trong transaction: book là LAZY. */
    public static ReaderLoanResponse from(Loan l, LocalDate today) {
        LoanStatus status = statusOf(l, today);
        long overdueDays = 0;
        if (status == LoanStatus.RETURNED) {
            overdueDays = Math.max(0, ChronoUnit.DAYS.between(l.getDueDate(), l.getReturnedAt()));
        } else if (status == LoanStatus.OVERDUE) {
            overdueDays = Math.max(0, ChronoUnit.DAYS.between(l.getDueDate(), today));
        }
        return new ReaderLoanResponse(l.getId(), l.getBook().getId(), l.getBook().getTitle(),
                l.getBorrowedAt(), l.getDueDate(), l.getReturnedAt(), l.getRenewCount(),
                status, overdueDays, overdueDays * LATE_FEE_PER_DAY);
    }

    public static LoanStatus statusOf(Loan l, LocalDate today) {
        if (l.getReturnedAt() != null) {
            return LoanStatus.RETURNED;
        }
        return l.getDueDate().isBefore(today) ? LoanStatus.OVERDUE : LoanStatus.ACTIVE;
    }
}
