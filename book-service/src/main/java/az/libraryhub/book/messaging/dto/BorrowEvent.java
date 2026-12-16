package az.libraryhub.book.messaging.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class BorrowEvent {
    private Long borrowId;
    private Long bookId;
    private String bookTitle;
    private Long userId;
    private String eventType;
    private LocalDateTime borrowedAt;
    private LocalDate dueDate;
    private LocalDateTime timestamp;
}
