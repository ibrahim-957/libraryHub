package az.libraryhub.book.service;

import az.libraryhub.book.model.reqeust.CreateBookRequest;
import az.libraryhub.book.model.reqeust.UpdateBookRequest;
import az.libraryhub.book.model.response.BookResponse;
import az.libraryhub.book.model.response.common.PageResponse;
import org.springframework.data.domain.Pageable;

public interface BookService {
    BookResponse create(CreateBookRequest request);

    BookResponse getById(Long id);

    PageResponse<BookResponse> getAll(Pageable pageable);

    PageResponse<BookResponse> search(String keyword, Pageable pageable);

    PageResponse<BookResponse> getByCategory(Long categoryId, Pageable pageable);

    BookResponse update(Long id, UpdateBookRequest request);

    void delete(Long id);
}
