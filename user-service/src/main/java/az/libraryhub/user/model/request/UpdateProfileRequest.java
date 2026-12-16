package az.libraryhub.user.model.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class UpdateProfileRequest {
    @Pattern(regexp = "(?Us).*\\S.*", message = "Full name must not be blank.")
    @Size(max = 100, message = "Full name must not exceed 100 characters.")
    private String fullName;

    @Pattern(regexp = "(?Us).*\\S.*", message = "Email must not be blank.")
    @Email(message = "Invalid email address.")
    @Size(max = 100, message = "Email must not exceed 100 characters.")
    private String email;
}
