package az.libraryhub.book.model.request;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class UpdateCategoryRequest {
    @Pattern(regexp = "(?Us).*\\S.*", message = "Name must not be blank.")
    @Size(max = 100, message = "Name must not exceed 100 characters.")
    private String name;

    private String description;
}
