package az.libraryhub.book.controller;

import az.libraryhub.book.model.request.CreateBookRequest;
import az.libraryhub.book.model.request.UpdateBookRequest;
import az.libraryhub.book.model.response.BookResponse;
import az.libraryhub.book.model.response.common.ApiResponse;
import az.libraryhub.book.model.response.common.PageResponse;
import az.libraryhub.book.service.BookService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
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
@RequestMapping("/books")
@RequiredArgsConstructor
public class BookController {
    private final BookService bookService;

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<BookResponse>> create(
            @Valid @RequestBody CreateBookRequest request) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(bookService.create(request)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<BookResponse>> getById(@PathVariable @Positive(message = "ID must be positive.") Long id) {
        return ResponseEntity.ok(ApiResponse.success(bookService.getById(id)));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<BookResponse>>> getAll(
            @ParameterObject @PageableDefault(sort = "createdAt", direction = Sort.Direction.DESC) Pageable page) {
        Pageable pageable = PageSort.BOOKS.apply(page);
        return ResponseEntity.ok(ApiResponse.success(bookService.getAll(pageable)));
    }

    @GetMapping("/search")
    public ResponseEntity<ApiResponse<PageResponse<BookResponse>>> search(
            @RequestParam @NotBlank(message = "Keyword is required.")
            @Size(max = 100, message = "Keyword must not exceed 100 characters.") String keyword,
            @ParameterObject @PageableDefault(sort = "createdAt", direction = Sort.Direction.DESC) Pageable page) {
        Pageable pageable = PageSort.BOOKS.apply(page);
        return ResponseEntity.ok(ApiResponse.success(bookService.search(keyword, pageable)));
    }

    @GetMapping("/category/{categoryId}")
    public ResponseEntity<ApiResponse<PageResponse<BookResponse>>> getAllByCategory(
            @PathVariable @Positive(message = "ID must be positive.") Long categoryId,
            @ParameterObject @PageableDefault(sort = "createdAt", direction = Sort.Direction.DESC) Pageable page) {
        Pageable pageable = PageSort.BOOKS.apply(page);
        return ResponseEntity.ok(ApiResponse.success(bookService.getByCategory(categoryId, pageable)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<BookResponse>> update(
            @PathVariable @Positive(message = "ID must be positive.") Long id,
            @Valid @RequestBody UpdateBookRequest request) {
        return ResponseEntity.ok(ApiResponse.success(bookService.update(id, request)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<BookResponse>> delete(@PathVariable @Positive(message = "ID must be positive.") Long id) {
        bookService.delete(id);
        return ResponseEntity.ok(ApiResponse.success(null));
    }
}
