package az.libraryhub.book.model.request;

import az.libraryhub.book.validation.PublicationYear;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class UpdateBookRequest {
    @Pattern(regexp = "(?Us).*\\S.*", message = "Title must not be blank.")
    @Size(max = 255, message = "Title must not exceed 255 characters.")
    private String title;

    @Pattern(regexp = "(?Us).*\\S.*", message = "Author must not be blank.")
    @Size(max = 150, message = "Author must not exceed 150 characters.")
    private String author;

    private String description;

    @Positive(message = "Category ID must be positive.")
    private Long categoryId;

    @Positive(message = "Total copies must be positive.")
    private Integer totalCopies;

    @PublicationYear
    private Integer publishedYear;
}
