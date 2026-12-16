package az.libraryhub.user.config.properties;

import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("app.scheduling.inactive-users")
public record InactiveUserProperties(@Positive int inactivityDays) {
}
