package az.libraryhub.book.repository;

import az.libraryhub.book.entity.Borrow;
import az.libraryhub.book.model.enums.BorrowStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface BorrowRepository extends JpaRepository<Borrow, Long> {
    @Modifying
    @Query("UPDATE Borrow b " +
            "SET b.status = OVERDUE " +
            "WHERE b.status = BORROWED " +
            "AND b.dueDate < :today")
    int markOverDueBorrows(@Param("today") LocalDate today);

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
