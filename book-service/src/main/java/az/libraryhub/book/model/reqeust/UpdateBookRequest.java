package az.libraryhub.book.model.reqeust;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class UpdateBookRequest {
    @Size(max = 255)
    private String title;

    @Size(max = 150)
    private String author;

    private String description;

    private Long categoryId;

    @Min(1)
    private Integer totalCopies;

    @Min(0)
    private Integer publishedYear;
}
