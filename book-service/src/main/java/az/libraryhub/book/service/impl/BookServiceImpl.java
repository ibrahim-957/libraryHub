package az.libraryhub.book.service.impl;

import az.libraryhub.book.entity.Book;
import az.libraryhub.book.entity.Category;
import az.libraryhub.book.exception.DuplicateException;
import az.libraryhub.book.exception.InvalidBookInventoryException;
import az.libraryhub.book.exception.NotFoundException;
import az.libraryhub.book.mapper.BookMapper;
import az.libraryhub.book.model.enums.BorrowStatus;
import az.libraryhub.book.model.reqeust.CreateBookRequest;
import az.libraryhub.book.model.reqeust.UpdateBookRequest;
import az.libraryhub.book.model.response.BookResponse;
import az.libraryhub.book.model.response.common.PageResponse;
import az.libraryhub.book.repository.BookRepository;
import az.libraryhub.book.repository.BorrowRepository;
import az.libraryhub.book.repository.CategoryRepository;
import az.libraryhub.book.service.BookService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class BookServiceImpl implements BookService {
    private final BookRepository bookRepository;
    private final BorrowRepository borrowRepository;
    private final CategoryRepository categoryRepository;
    private final BookMapper bookMapper;

    @Override
    @Transactional
    public BookResponse create(CreateBookRequest request) {
        if (bookRepository.existsByIsbn(request.getIsbn())) {
            throw new DuplicateException("ISBN already exists");
        }

        Category category = findCategoryOrThrow(request.getCategoryId());

        Book book = bookMapper.toEntity(request);
        book.setCategory(category);
        return bookMapper.toResponse(bookRepository.save(book));
    }

    @Override
    @Cacheable(value = "books", key = "#id")
    public BookResponse getById(Long id) {
        return bookMapper.toResponse(findOrThrow(id));
    }

    @Override
    public PageResponse<BookResponse> getAll(Pageable pageable) {
        return PageResponse.of(
                bookRepository.findAllWithCategory(pageable)
                        .map(bookMapper::toResponse)
        );
    }

    @Override
    public PageResponse<BookResponse> search(String keyword, Pageable pageable) {
        return PageResponse.of(
                bookRepository.searchByKeyword(keyword, pageable)
                        .map(bookMapper::toResponse)
        );
    }

    @Override
    public PageResponse<BookResponse> getByCategory(Long categoryId, Pageable pageable) {
        if (!categoryRepository.existsById(categoryId)) {
            throw new NotFoundException("Category not found with id: " + categoryId);
        }
        return PageResponse.of(
                bookRepository.findByCategoryId(categoryId, pageable)
                        .map(bookMapper::toResponse)
        );
    }

    @Override
    @Transactional
    @CacheEvict(value = "books", key = "#id")
    public BookResponse update(Long id, UpdateBookRequest request) {
        Book book = lockActiveBook(id);

        Integer total = request.getTotalCopies();
        if (total != null) {
            long outstanding = outstandingLoans(id);
            if (total < outstanding) {
                throw new InvalidBookInventoryException(total, outstanding);
            }
            book.setTotalCopies(total);
            book.setAvailableCopies(Math.toIntExact(total - outstanding));
        }

        if (request.getCategoryId() != null &&
                !request.getCategoryId().equals(book.getCategory().getId())) {
            Category category = findCategoryOrThrow(request.getCategoryId());
            book.setCategory(category);
        }

        bookMapper.updateBookFromRequest(request, book);
        return bookMapper.toResponse(bookRepository.save(book));
    }

    @Override
    @Transactional
    @CacheEvict(value = "books", key = "#id")
    public void delete(Long id) {
        Book book = lockActiveBook(id);
        long outstanding = outstandingLoans(id);
        if (outstanding > 0) {
            throw new InvalidBookInventoryException(outstanding);
        }
        book.setActive(false);
        bookRepository.save(book);
    }

    private Book lockActiveBook(Long id) {
        return bookRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Book not found with id: " + id));
    }

    private long outstandingLoans(Long id) {
        return borrowRepository.countByBookIdAndStatusIn(
                id, List.of(BorrowStatus.BORROWED, BorrowStatus.OVERDUE));
    }

    private Book findOrThrow(Long id) {
        return bookRepository.findByIdAndActiveTrue(id)
                .orElseThrow(() -> new NotFoundException("Book not found with id: " + id));
    }

    private Category findCategoryOrThrow(Long categoryId) {
        return categoryRepository.findById(categoryId)
                .orElseThrow(() -> new NotFoundException("Category not found with id: " + categoryId));
    }
}
