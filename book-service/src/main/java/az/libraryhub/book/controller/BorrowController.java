package az.libraryhub.book.controller;

import az.libraryhub.book.model.reqeust.BorrowRequest;
import az.libraryhub.book.model.response.BorrowResponse;
import az.libraryhub.book.model.response.common.ApiResponse;
import az.libraryhub.book.model.response.common.PageResponse;
import az.libraryhub.book.service.BorrowService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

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
    public ResponseEntity<ApiResponse<BorrowResponse>> returnBook(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(borrowService.returnBook(id)));
    }

    @GetMapping("/my")
    public ResponseEntity<ApiResponse<PageResponse<BorrowResponse>>> getMyBorrows(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        Pageable pageable = PageRequest.of(page, size);
        return ResponseEntity.ok(ApiResponse.success(borrowService.getMyBorrows(pageable)));
    }

    @GetMapping("/overdue")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<PageResponse<BorrowResponse>>> getAllOverdue(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        Pageable pageable = PageRequest.of(page, size);
        return ResponseEntity.ok(ApiResponse.success(borrowService.getAllOverdue(pageable)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<BorrowResponse>> getById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(borrowService.getById(id)));
    }
}
