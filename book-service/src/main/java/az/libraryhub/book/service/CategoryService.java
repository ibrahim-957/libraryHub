package az.libraryhub.book.service;

import az.libraryhub.book.model.reqeust.CreateCategoryRequest;
import az.libraryhub.book.model.reqeust.UpdateCategoryRequest;
import az.libraryhub.book.model.response.CategoryResponse;

import java.util.List;

public interface CategoryService {
    CategoryResponse create(CreateCategoryRequest request);

    CategoryResponse getById(Long id);

    List<CategoryResponse> getAll();

    CategoryResponse update(Long id, UpdateCategoryRequest request);

    void delete(Long id);
}
