package az.libraryhub.book.repository;

import az.libraryhub.book.entity.Borrow;
import az.libraryhub.book.model.enums.BorrowStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface BorrowRepository extends JpaRepository<Borrow, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM Borrow b WHERE b.id = :id AND b.userId = :userId")
    Optional<Borrow> findOwnedForUpdate(@Param("id") Long id, @Param("userId") Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM Borrow b WHERE b.id = :id")
    Optional<Borrow> findForAdminReturn(@Param("id") Long id);

    @Modifying
    @Query("UPDATE Borrow b " +
            "SET b.status = OVERDUE " +
            "WHERE b.status = BORROWED " +
            "AND b.dueDate < :today")
    int markOverDueBorrows(@Param("today") LocalDate today);

    long countByBookIdAndStatusIn(Long bookId, List<BorrowStatus> statuses);

    boolean existsByBookIdAndUserIdAndStatusIn(Long bookId, Long userId, List<BorrowStatus> statuses);

    @Query("SELECT b FROM Borrow b " +
            "JOIN FETCH b.book " +
            "WHERE b.userId = :userId")
    Page<Borrow> findByUserId(@Param("userId") Long userId, Pageable pageable);

    @Query("SELECT b FROM Borrow b " +
            "JOIN FETCH b.book " +
            "WHERE b.status = OVERDUE")
    Page<Borrow> findAllOverdue(Pageable pageable);
}
