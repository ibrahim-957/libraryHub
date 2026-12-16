package az.libraryhub.book.config.properties;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.hibernate.validator.constraints.time.DurationMax;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

@Validated
@ConfigurationProperties("app.outbox")
public record OutboxProperties(
        @Positive @Max(20) int maxAttempts,
        @Positive int batchSize,
        @NotNull @DurationMin(millis = 1) Duration confirmationTimeout,
        @NotNull @DurationMin(millis = 1) @DurationMax(days = 1) Duration initialRetryDelay,
        @Positive int retentionDays,
        @NotNull @DurationMin(millis = 1) Duration pollDelay) {

    public long retryDelayMillis(int attempt) {
        return initialRetryDelay.toMillis() << (attempt - 1);
    }
}
