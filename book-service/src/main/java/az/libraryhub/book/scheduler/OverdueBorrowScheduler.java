package az.libraryhub.book.scheduler;

import az.libraryhub.book.repository.BorrowRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

@Slf4j
@Component
@RequiredArgsConstructor
public class OverdueBorrowScheduler {
    private final BorrowRepository borrowRepository;

    @Scheduled(cron = "0 0 0 * * ?")
    @Transactional
    public void markOverdueBorrowed() {
        LocalDate today = LocalDate.now();
        log.info("Running overdue-borrow check for date={}", today);

        int updated = borrowRepository.markOverDueBorrows(today);

        log.info("Marked {} borrow(s) as OVERDUE", updated);
    }
}
