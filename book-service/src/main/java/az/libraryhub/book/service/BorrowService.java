package az.libraryhub.book.service;

import az.libraryhub.book.model.reqeust.BorrowRequest;
import az.libraryhub.book.model.response.BorrowResponse;
import az.libraryhub.book.model.response.common.PageResponse;
import org.springframework.data.domain.Pageable;

public interface BorrowService {
    BorrowResponse borrowBook(BorrowRequest request);

    BorrowResponse returnBook(Long bookId);

    PageResponse<BorrowResponse> getMyBorrows(Pageable pageable);

    PageResponse<BorrowResponse> getAllOverdue(Pageable pageable);

    BorrowResponse getById(Long id);
}
