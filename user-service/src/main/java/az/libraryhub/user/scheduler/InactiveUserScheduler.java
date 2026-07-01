package az.libraryhub.user.scheduler;

import az.libraryhub.user.entity.User;
import az.libraryhub.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class InactiveUserScheduler {
    private final UserRepository userRepository;

    @Scheduled(cron = "0 0 9 * * MON")
    public void logInactiveUser() {
        LocalDateTime cutOff = LocalDateTime.now().minusDays(90);
        List<User> inactiveUsers = userRepository.findInactiveUsersSince(cutOff);

        log.info("SCHEDULER Found {} inactive users (no login in 90+ days)", inactiveUsers.size());
        inactiveUsers.forEach(user -> log.info(
                "SCHEDULER Inactive User: id={}, username={}, email={}, lastLoginAt={}",
                user.getId(), user.getUsername(), user.getEmail(), user.getLastLoginAt()));
    }
}
