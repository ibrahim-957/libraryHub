package az.libraryhub.book.config.properties;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("jwt")
public record JwtProperties(
        @NotBlank @Size(min = 32) String secret) {

    @Override
    public String toString() {
        return "JwtProperties[secret=REDACTED]";
    }
}
