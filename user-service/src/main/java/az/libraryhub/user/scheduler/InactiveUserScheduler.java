package az.libraryhub.user.scheduler;

import az.libraryhub.user.config.properties.InactiveUserProperties;
import az.libraryhub.user.logging.Correlation;
import az.libraryhub.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;

@Component
@RequiredArgsConstructor
@Slf4j
public class InactiveUserScheduler {
    private final UserRepository userRepository;
    private final InactiveUserProperties settings;

    @Scheduled(cron = "${app.scheduling.inactive-users.cron}")
    public void logInactiveUser() {
        try (var ignored = new Correlation(null)) {
            long start = System.nanoTime();
            try {
                long count = userRepository.countInactiveUsersSince(LocalDateTime.now().minusDays(settings.inactivityDays()));
                log.atInfo().addKeyValue("operation", "scheduler.inactive.completed")
                        .addKeyValue("affected_count", count)
                        .addKeyValue("duration_ms", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start))
                        .log("Scheduled check completed");
            } catch (RuntimeException ex) {
                log.atError().addKeyValue("operation", "scheduler.inactive.failed")
                        .addKeyValue("error_type", ex.getClass().getSimpleName())
                        .addKeyValue("duration_ms", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start))
                        .log("Scheduled check failed");
                throw ex;
            }
        }
    }
}
