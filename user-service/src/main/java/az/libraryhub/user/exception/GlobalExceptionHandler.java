package az.libraryhub.user.exception;

import az.libraryhub.user.model.response.common.ErrorResponse;
import az.libraryhub.user.model.response.common.FieldError;
import az.libraryhub.user.security.Revocations;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.List;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
                                                             HttpStatusCode status, WebRequest request) {
        List<FieldError> errors = List.of();
        String message;
        if (status.is5xxServerError()) {
            message = unexpectedMessage(ex);
        } else if (ex instanceof HandlerMethodValidationException invalid) {
            message = "Validation failed.";
            errors = invalid.getParameterValidationResults().stream()
                    .flatMap(result -> result.getResolvableErrors().stream()
                            .map(error -> new FieldError(result.getMethodParameter().getParameterName(),
                                    error.getDefaultMessage())))
                    .toList();
        } else if (ex instanceof MethodArgumentNotValidException invalid) {
            message = "Validation failed.";
            errors = invalid.getBindingResult().getFieldErrors().stream()
                    .map(error -> new FieldError(error.getField(),
                            error.isBindingFailure() ? "Invalid value." : error.getDefaultMessage()))
                    .toList();
        } else {
            HttpStatus known = HttpStatus.resolve(status.value());
            message = known == null ? "Request failed." : known.getReasonPhrase();
        }
        return new ResponseEntity<>(ErrorResponse.of(status, message, errors), headers, status);
    }

    @ExceptionHandler(InvalidSortException.class)
    public ResponseEntity<ErrorResponse> handleInvalidSort(InvalidSortException ex) {
        return error(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound() {
        return error(HttpStatus.NOT_FOUND, "Resource not found.");
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleDenied() {
        return error(HttpStatus.FORBIDDEN, "Access denied.");
    }

    @ExceptionHandler({DuplicateUsernameException.class, DuplicateEmailException.class})
    public ResponseEntity<ErrorResponse> handleDuplicate(RuntimeException ex) {
        return error(HttpStatus.CONFLICT, ex instanceof DuplicateEmailException
                ? "Email already exists." : "Username already exists.");
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ErrorResponse> handleAuthentication(AuthenticationException ex) {
        if (ex instanceof AuthenticationServiceException) {
            return handleUnexpected(ex);
        }
        if (ex instanceof DisabledException) {
            return error(HttpStatus.FORBIDDEN, "Account is deactivated");
        }
        return error(HttpStatus.UNAUTHORIZED, "Invalid credentials.");
    }

    @ExceptionHandler(Revocations.Unavailable.class)
    public ResponseEntity<ErrorResponse> handleUnavailable() {
        return error(HttpStatus.SERVICE_UNAVAILABLE, "Unable to record revocation. Please retry.");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleIntegrity(DataIntegrityViolationException ex) {
        for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation) {
                String name = violation.getConstraintName();
                if ("uq_users_username".equals(name)) {
                    return error(HttpStatus.CONFLICT, "Username already exists.");
                }
                if ("uq_users_email".equals(name)) {
                    return error(HttpStatus.CONFLICT, "Email already exists.");
                }
            }
        }
        return handleUnexpected(ex);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception ex) {
        return error(HttpStatus.INTERNAL_SERVER_ERROR, unexpectedMessage(ex));
    }

    private String unexpectedMessage(Exception ex) {
        Throwable cause = NestedExceptionUtils.getMostSpecificCause(ex);
        StackTraceElement[] trace = cause.getStackTrace();
        var event = log.atError().addKeyValue("operation", "request.failed")
                .addKeyValue("error_type", cause.getClass().getName());
        if (trace.length > 0) {
            StackTraceElement origin = trace[0];
            event.addKeyValue("error_location", origin.getClassName() + "." + origin.getMethodName()
                    + ":" + origin.getLineNumber());
        }
        event.log("Unexpected request failure");
        return "An unexpected error occurred.";
    }

    private ResponseEntity<ErrorResponse> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(ErrorResponse.of(status, message));
    }
}
