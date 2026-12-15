package az.libraryhub.book.service.impl;

import az.libraryhub.book.entity.Book;
import az.libraryhub.book.entity.Borrow;
import az.libraryhub.book.exception.AlreadyBorrowedException;
import az.libraryhub.book.exception.NoCopiesAvailableException;
import az.libraryhub.book.exception.NotFoundException;
import az.libraryhub.book.mapper.BorrowMapper;
import az.libraryhub.book.messaging.BorrowEventProducer;
import az.libraryhub.book.messaging.dto.BorrowEvent;
import az.libraryhub.book.model.enums.BorrowStatus;
import az.libraryhub.book.model.reqeust.BorrowRequest;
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
@Slf4j
@RequiredArgsConstructor
public class BorrowServiceImpl implements BorrowService {
    private static final int DEFAULT_BORROW_DAYS = 14;

    private final BorrowRepository borrowRepository;
    private final BookRepository bookRepository;
    private final BorrowMapper borrowMapper;
    private final BorrowEventProducer eventProducer;

    @Override
    @Transactional
    @CacheEvict(value = "books", key = "#result.bookId")
    public BorrowResponse borrowBook(BorrowRequest request) {
        Long userId = SecurityUtils.getCurrentUserId();
        Long bookId = request.getBookId();

        Book book = bookRepository.findByIdForUpdate(bookId)
                .orElseThrow(() -> new NotFoundException("Book not found with id: " + bookId));

        if (book.getAvailableCopies() <= 0) {
            throw new NoCopiesAvailableException("Dont have copies available for: " + book.getTitle());
        }

        boolean alreadyBorrowed = borrowRepository.existsByBookIdAndUserIdAndStatusIn(
                bookId, userId, List.of(BorrowStatus.BORROWED, BorrowStatus.OVERDUE));

        if (alreadyBorrowed) {
            throw new AlreadyBorrowedException("Book already borrowed: " + book.getTitle());
        }

        book.setAvailableCopies(book.getAvailableCopies() - 1);
        bookRepository.save(book);

        Borrow borrow = Borrow.builder()
                .book(book)
                .userId(userId)
                .dueDate(LocalDate.now().plusDays(DEFAULT_BORROW_DAYS))
                .status(BorrowStatus.BORROWED)
                .build();
        Borrow saved = borrowRepository.save(borrow);

        eventProducer.enqueue(toBorrowEvent(saved, book, "BORROWED"));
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
        Borrow saved = borrowRepository.save(borrow);

        book.setAvailableCopies(book.getAvailableCopies() + 1);
        bookRepository.save(book);

        eventProducer.enqueue(toBorrowEvent(saved, book, "RETURNED"));
        return borrowMapper.toResponse(saved);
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
    @Transactional(readOnly = true)
    public BorrowResponse getById(Long id) {
        return borrowMapper.toResponse(
                borrowRepository.findById(id)
                        .orElseThrow(() -> new NotFoundException("Borrow not found with id: " + id))
        );
    }

    private BorrowEvent toBorrowEvent(Borrow borrow, Book book, String eventType) {
        return BorrowEvent.builder()
                .borrowId(borrow.getId())
                .bookId(book.getId())
                .bookTitle(book.getTitle())
                .userId(borrow.getUserId())
                .eventType(eventType)
                .borrowedAt(borrow.getBorrowedAt())
                .timestamp(borrow.getReturnedAt() == null ? borrow.getBorrowedAt() : borrow.getReturnedAt())
                .build();
    }
}
