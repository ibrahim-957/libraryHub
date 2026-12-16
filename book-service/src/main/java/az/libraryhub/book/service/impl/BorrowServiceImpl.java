package az.libraryhub.book.service.impl;

import az.libraryhub.book.config.properties.BorrowingProperties;
import az.libraryhub.book.entity.Book;
import az.libraryhub.book.entity.Borrow;
import az.libraryhub.book.exception.AlreadyBorrowedException;
import az.libraryhub.book.exception.NotFoundException;
import az.libraryhub.book.mapper.BorrowMapper;
import az.libraryhub.book.messaging.BorrowEventProducer;
import az.libraryhub.book.messaging.BorrowEventType;
import az.libraryhub.book.model.enums.BorrowStatus;
import az.libraryhub.book.model.request.BorrowRequest;
import az.libraryhub.book.model.response.BorrowResponse;
import az.libraryhub.book.model.response.common.PageResponse;
import az.libraryhub.book.repository.BookRepository;
import az.libraryhub.book.repository.BorrowRepository;
import az.libraryhub.book.security.SecurityUtils;
import az.libraryhub.book.service.BorrowService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
@Transactional(readOnly = true)
@Slf4j
@RequiredArgsConstructor
public class BorrowServiceImpl implements BorrowService {
    private final BorrowRepository borrowRepository;
    private final BookRepository bookRepository;
    private final BorrowMapper borrowMapper;
    private final BorrowEventProducer eventProducer;
    private final BorrowingProperties borrowing;

    @Override
    @Transactional
    @CacheEvict(value = "books", key = "#result.bookId")
    public BorrowResponse borrowBook(BorrowRequest request) {
        Long userId = SecurityUtils.getCurrentUserId();
        Long bookId = request.getBookId();

        Book book = bookRepository.findByIdForUpdate(bookId)
                .orElseThrow(() -> new NotFoundException("Book not found with id: " + bookId));

        book.requireAvailableCopy();
        boolean alreadyBorrowed = borrowRepository.existsByBookIdAndUserIdAndStatusIn(
                bookId, userId, List.of(BorrowStatus.BORROWED, BorrowStatus.OVERDUE));

        if (alreadyBorrowed) {
            throw new AlreadyBorrowedException("Book already borrowed: " + book.getTitle());
        }

        book.borrowCopy();

        Borrow borrow = Borrow.builder()
                .book(book)
                .userId(userId)
                .dueDate(LocalDate.now().plusDays(borrowing.durationDays()))
                .status(BorrowStatus.BORROWED)
                .build();
        Borrow saved = borrowRepository.save(borrow);

        eventProducer.enqueue(borrowMapper.toEvent(saved, BorrowEventType.BORROWED));
        return borrowMapper.toResponse(saved);
    }

    @Override
    @Transactional
    @CacheEvict(value = "books", key = "#result.bookId")
    public BorrowResponse returnBook(Long borrowId) {
        Long actorId = SecurityUtils.getCurrentUserId();
        Borrow borrow = (SecurityUtils.isAdmin()
                ? borrowRepository.findForAdminReturn(borrowId)
                : borrowRepository.findOwnedForUpdate(borrowId, actorId))
                .orElseThrow(() -> new NotFoundException("Borrow not found with id: " + borrowId));

        if (borrow.getStatus() == BorrowStatus.RETURNED) {
            return borrowMapper.toResponse(borrow);
        }

        Book book = bookRepository.findByIdForUpdate(borrow.getBook().getId())
                .orElseThrow(() -> new NotFoundException("Book not found with id: " + borrow.getBook().getId()));

        borrow.setStatus(BorrowStatus.RETURNED);
        borrow.setReturnedBy(actorId);
        borrow.setReturnedAt(LocalDateTime.now().truncatedTo(ChronoUnit.MICROS));

        book.returnCopy();

        eventProducer.enqueue(borrowMapper.toEvent(borrow, BorrowEventType.RETURNED));
        return borrowMapper.toResponse(borrow);
    }

    @Override
    public PageResponse<BorrowResponse> getMyBorrows(Pageable pageable) {
        Long userId = SecurityUtils.getCurrentUserId();
        return PageResponse.of(
                borrowRepository.findByUserId(userId, pageable)
                        .map(borrowMapper::toResponse)
        );
    }

    @Override
    public PageResponse<BorrowResponse> getAllOverdue(Pageable pageable) {
        return PageResponse.of(
                borrowRepository.findAllOverdue(pageable)
                        .map(borrowMapper::toResponse)
        );
    }

    @Override
    public BorrowResponse getById(Long id) {
        return borrowMapper.toResponse(
                borrowRepository.findWithBookById(id)
                        .orElseThrow(() -> new NotFoundException("Borrow not found with id: " + id))
        );
    }
}
