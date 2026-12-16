package az.libraryhub.book.scheduler;

import az.libraryhub.book.logging.Correlation;
import az.libraryhub.book.repository.BorrowRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@RequiredArgsConstructor
public class OverdueBorrowScheduler {
    private final BorrowRepository borrowRepository;

    @EventListener(ApplicationReadyEvent.class)
    public void catchUpOnStartup() {
        try {
            markOverdueBorrowed();
        } catch (RuntimeException ignored) {
            // The check logged the failure. Leave the application available for the hourly retry.
        }
    }

    @Scheduled(cron = "${app.scheduling.overdue.cron}")
    public void markOverdueBorrowed() {
        try (var ignored = new Correlation(null)) {
            long start = System.nanoTime();
            try {
                long count = borrowRepository.markOverDueBorrows(LocalDate.now());
                log.atInfo().addKeyValue("operation", "scheduler.overdue.completed")
                        .addKeyValue("affected_count", count)
                        .addKeyValue("duration_ms", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start))
                        .log("Scheduled check completed");
            } catch (RuntimeException ex) {
                log.atError().addKeyValue("operation", "scheduler.overdue.failed")
                        .addKeyValue("error_type", ex.getClass().getSimpleName())
                        .addKeyValue("duration_ms", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start))
                        .log("Scheduled check failed");
                throw ex;
            }
        }
    }
}
