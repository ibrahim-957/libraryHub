package az.libraryhub.book.controller;

import az.libraryhub.book.model.request.BorrowRequest;
import az.libraryhub.book.model.response.BorrowResponse;
import az.libraryhub.book.model.response.common.ApiResponse;
import az.libraryhub.book.model.response.common.PageResponse;
import az.libraryhub.book.service.BorrowService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/borrows")
@RequiredArgsConstructor
public class BorrowController {
    private final BorrowService borrowService;

    @PostMapping
    public ResponseEntity<ApiResponse<BorrowResponse>> borrowBook(
            @Valid @RequestBody BorrowRequest request) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(borrowService.borrowBook(request)));
    }

    @PostMapping("/{id}/return")
    public ResponseEntity<ApiResponse<BorrowResponse>> returnBook(
            @PathVariable("id") @Positive(message = "Borrow ID must be positive.") Long borrowId) {
        return ResponseEntity.ok(ApiResponse.success(borrowService.returnBook(borrowId)));
    }

    @GetMapping("/my")
    public ResponseEntity<ApiResponse<PageResponse<BorrowResponse>>> getMyBorrows(
            @ParameterObject @PageableDefault(sort = "borrowedAt", direction = Sort.Direction.DESC) Pageable page) {
        Pageable pageable = PageSort.BORROWS.apply(page);
        return ResponseEntity.ok(ApiResponse.success(borrowService.getMyBorrows(pageable)));
    }

    @GetMapping("/overdue")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<PageResponse<BorrowResponse>>> getAllOverdue(
            @ParameterObject @PageableDefault(sort = "dueDate", direction = Sort.Direction.ASC) Pageable page) {
        Pageable pageable = PageSort.BORROWS.apply(page);
        return ResponseEntity.ok(ApiResponse.success(borrowService.getAllOverdue(pageable)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<BorrowResponse>> getById(@PathVariable @Positive(message = "ID must be positive.") Long id) {
        return ResponseEntity.ok(ApiResponse.success(borrowService.getById(id)));
    }
}
