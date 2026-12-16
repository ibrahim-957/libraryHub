package az.libraryhub.book.config.properties;

import jakarta.validation.constraints.NotNull;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

@Validated
@ConfigurationProperties("spring.cache.redis")
public record BookCacheProperties(@NotNull @DurationMin(millis = 1) Duration timeToLive) {
}
