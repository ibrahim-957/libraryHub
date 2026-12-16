package az.libraryhub.book.model.request;

import az.libraryhub.book.validation.PublicationYear;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class CreateBookRequest {
    @NotBlank(message = "Title is required.")
    @Size(max = 255, message = "Title must not exceed 255 characters.")
    private String title;

    @NotBlank(message = "Author is required.")
    @Size(max = 150, message = "Author must not exceed 150 characters.")
    private String author;

    @NotBlank(message = "ISBN is required.")
    @Size(max = 20, message = "ISBN must not exceed 20 characters.")
    private String isbn;

    private String description;

    @NotNull(message = "Category ID is required.")
    @Positive(message = "Category ID must be positive.")
    private Long categoryId;

    @NotNull(message = "Total copies is required.")
    @Positive(message = "Total copies must be positive.")
    private Integer totalCopies;

    @PublicationYear
    private Integer publishedYear;
}