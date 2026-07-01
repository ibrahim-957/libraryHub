package az.libraryhub.user.model.response;

import lombok.Builder;

@Builder
public record FieldError(String field, String message, Object rejectedValue) {
}

