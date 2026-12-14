package az.libraryhub.user.repository;

import az.libraryhub.user.entity.AccountRestrictionHistory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.Repository;

public interface AccountRestrictionHistoryRepository extends Repository<AccountRestrictionHistory, Long> {
    AccountRestrictionHistory save(AccountRestrictionHistory entry);

    Page<AccountRestrictionHistory> findByUserIdOrderByCreatedAtDescIdDesc(Long userId, Pageable pageable);
}
