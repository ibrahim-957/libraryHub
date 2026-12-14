package az.libraryhub.user.messaging;

import az.libraryhub.user.logging.Correlation;
import az.libraryhub.user.entity.BorrowHistory;
import az.libraryhub.user.messaging.dto.BorrowEvent;
import az.libraryhub.user.model.enums.BorrowStatus;
import az.libraryhub.user.repository.BorrowHistoryRepository;
import az.libraryhub.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Component
@RequiredArgsConstructor
@Slf4j
public class BorrowEventConsumer {
    private final UserRepository userRepository;
    private final BorrowHistoryRepository borrowHistoryRepository;

    @RabbitListener(queues = "${rabbitmq.queue}")
    @Transactional
    public void handleBorrowEvent(BorrowEvent event,
            @Header(value = Correlation.HEADER, required = false) String correlationId) {
        try (var scope = new Correlation(correlationId)) {
            log.atInfo().addKeyValue("operation", "BorrowEvent.received").log("Message received");
            process(event);
        }
    }

    private void process(BorrowEvent event) {
        if (!userRepository.existsById(event.getUserId())) {
            log.warn("Received event for unknown userId={}", event.getUserId());
            return;
        }

        if (event.getEventType() == null) {
            log.warn("Discarding borrow event with null eventType for userId={}", event.getUserId());
            return;
        }

        switch (event.getEventType()) {
            case "BORROWED" -> handleBorrowed(event);
            case "RETURNED" -> handleReturned(event);
            default -> log.warn("Unsupported borrow event type");
        }
    }

    private void handleBorrowed(BorrowEvent event) {
        boolean alreadyRecorded = borrowHistoryRepository
                .findActiveBorrow(event.getUserId(), event.getBookId(), BorrowStatus.BORROWED)
                .isPresent();

        if (alreadyRecorded) {
            log.warn("Duplicated BORROWED event ignored for userId={}, bookId={}",
                    event.getUserId(), event.getBookId());
            return;
        }

        BorrowHistory history = BorrowHistory.builder()
                .userId(event.getUserId())
                .bookId(event.getBookId())
                .bookTitle(event.getBookTitle())
                .borrowedAt(event.getTimestamp() != null ? event.getTimestamp() : LocalDateTime.now())
                .status(BorrowStatus.BORROWED)
                .build();
        borrowHistoryRepository.save(history);
        log.info("Saved borrow history for userId={}, bookId={}", event.getUserId(), event.getBookId());
    }

    private void handleReturned(BorrowEvent event) {
        borrowHistoryRepository
                .findActiveBorrow(event.getUserId(), event.getBookId(), BorrowStatus.BORROWED)
                .ifPresent(history -> {
                    history.setStatus(BorrowStatus.RETURNED);
                    history.setReturnedAt(LocalDateTime.now());
                    borrowHistoryRepository.save(history);
                    log.info("Marked borrow as RETURNED for userId={}, bookId={}", event.getUserId(), event.getBookId());
                });
    }
}
