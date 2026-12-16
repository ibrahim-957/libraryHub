package az.libraryhub.user.config.properties;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("app.messaging")
public record MessagingProperties(
        @NotBlank String exchange,
        @NotBlank String queue,
        @NotNull @Valid RoutingKeys routingKeys) {

    public record RoutingKeys(@NotBlank String borrowed, @NotBlank String returned) {
    }
}
