package az.libraryhub.user.model.response.common;

import az.libraryhub.user.logging.Correlation;
import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.http.HttpStatusCode;

import java.time.Instant;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record ErrorResponse(int status, String message, Instant timestamp,
                            String correlationId, List<FieldError> errors) {

    public static ErrorResponse of(HttpStatusCode status, String message) {
        return of(status, message, List.of());
    }

    public static ErrorResponse of(HttpStatusCode status, String message, List<FieldError> errors) {
        return new ErrorResponse(status.value(), message, Instant.now(), Correlation.current(), errors);
    }
}
