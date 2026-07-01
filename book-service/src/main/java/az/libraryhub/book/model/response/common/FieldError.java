package az.libraryhub.book.model.response.common;

import lombok.Builder;

@Builder
public record FieldError(String field, String message, Object rejectedValue) {
}
