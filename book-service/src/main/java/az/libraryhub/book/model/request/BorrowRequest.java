package az.libraryhub.book.model.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class BorrowRequest {
    @NotNull(message = "Book ID is required.")
    @Positive(message = "Book ID must be positive.")
    private Long bookId;
}
