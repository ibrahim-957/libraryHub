package az.libraryhub.user.repository;

import az.libraryhub.user.entity.BorrowHistory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;

public interface BorrowHistoryRepository extends JpaRepository<BorrowHistory, Long> {
    // Compute status before sorting and paging. Missing deadlines keep their recorded status.
    @Query(value = """
            SELECT h.id AS id, h.bookId AS bookId, h.bookTitle AS bookTitle,
                   h.borrowedAt AS borrowedAt, h.dueDate AS dueDate, h.returnedAt AS returnedAt,
                   CASE WHEN h.status = BORROWED AND h.dueDate < :today
                        THEN 'OVERDUE'
                        ELSE CAST(h.status AS string) END AS status
            FROM BorrowHistory h WHERE h.userId = :userId
            """, countQuery = "SELECT COUNT(h) FROM BorrowHistory h WHERE h.userId = :userId")
    Page<HistoryRow> findByUserId(@Param("userId") Long userId, @Param("today") LocalDate today, Pageable pageable);

    interface HistoryRow {
        Long getId();

        Long getBookId();

        String getBookTitle();

        LocalDateTime getBorrowedAt();

        LocalDate getDueDate();

        LocalDateTime getReturnedAt();

        String getStatus();
    }
}
