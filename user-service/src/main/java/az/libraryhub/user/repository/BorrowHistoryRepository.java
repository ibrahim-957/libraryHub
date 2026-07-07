package az.libraryhub.user.repository;

import az.libraryhub.user.entity.BorrowHistory;
import az.libraryhub.user.model.enums.BorrowStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface BorrowHistoryRepository extends JpaRepository<BorrowHistory, Long> {
    Page<BorrowHistory> findByUserId(Long userId, Pageable pageable);

    @Query("SELECT bh FROM BorrowHistory bh " +
            "WHERE bh.userId = :userId " +
            "AND bh.bookId = :bookId " +
            "AND bh.status = :status")
    Optional<BorrowHistory> findActiveBorrow(
            @Param("userId") Long userId,
            @Param("bookId") Long bookId,
            @Param("status") BorrowStatus status);
}
