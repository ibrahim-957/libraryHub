package az.libraryhub.book.config.properties;

import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("app.borrowing")
public record BorrowingProperties(@Positive int durationDays) {
}
