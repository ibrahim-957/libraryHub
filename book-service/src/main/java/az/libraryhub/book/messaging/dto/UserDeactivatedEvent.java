package az.libraryhub.book.messaging.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class UserDeactivatedEvent {
    private Long userId;
    private LocalDateTime deactivatedAt;
}
