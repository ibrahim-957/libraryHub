package az.libraryhub.user.messaging.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class BorrowEvent {
    private Long borrowId;
    private Long userId;
    private Long bookId;
    private String bookTitle;
    private String eventType;
    private LocalDateTime borrowedAt;
    private LocalDate dueDate;
    private LocalDateTime timestamp;
}
