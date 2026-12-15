package az.libraryhub.user.repository;

import az.libraryhub.user.entity.BorrowHistory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BorrowHistoryRepository extends JpaRepository<BorrowHistory, Long> {
    Page<BorrowHistory> findByUserId(Long userId, Pageable pageable);
}
