package az.libraryhub.book.service.impl;

import az.libraryhub.book.entity.Category;
import az.libraryhub.book.exception.DuplicateException;
import az.libraryhub.book.exception.NotFoundException;
import az.libraryhub.book.mapper.CategoryMapper;
import az.libraryhub.book.model.reqeust.CreateCategoryRequest;
import az.libraryhub.book.model.reqeust.UpdateCategoryRequest;
import az.libraryhub.book.model.response.CategoryResponse;
import az.libraryhub.book.repository.BookRepository;
import az.libraryhub.book.repository.CategoryRepository;
import az.libraryhub.book.service.CategoryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@RequiredArgsConstructor
@Service
public class CategoryServiceImpl implements CategoryService {
    private final CategoryRepository categoryRepository;
    private final BookRepository bookRepository;
    private final CategoryMapper categoryMapper;

    @Override
    @Transactional
    public CategoryResponse create(CreateCategoryRequest request) {
        if (categoryRepository.existsByName(request.getName())) {
            throw new DuplicateException("Category with name " + request.getName() + " already exists");
        }
        Category category = categoryMapper.toEntity(request);
        return categoryMapper.toResponse(categoryRepository.save(category));
    }

    @Override
    public CategoryResponse getById(Long id) {
        return categoryMapper.toResponse(findOrThrow(id));
    }

    @Override
    public List<CategoryResponse> getAll() {
        return categoryRepository.findAll().stream()
                .map(categoryMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional
    @CacheEvict(value = "books", allEntries = true, condition = "#request.name != null")
    public CategoryResponse update(Long id, UpdateCategoryRequest request) {
        Category category = findOrThrow(id);

        boolean nameChanged = request.getName() != null
                && !category.getName().equalsIgnoreCase(request.getName());

        if (nameChanged && categoryRepository.existsByName(request.getName())) {
            throw new DuplicateException("Category with name " + request.getName() + " already exists");
        }

        categoryMapper.updateCategoryFromRequest(request, category);
        return categoryMapper.toResponse(categoryRepository.save(category));
    }

    @Override
    @Transactional
    public void delete(Long id) {
        Category category = findOrThrow(id);
        if (bookRepository.existsByCategoryId(id)) {
            throw new DuplicateException("Cannot delete category with id " + id + ": book are still assigned to it");
        }
        categoryRepository.delete(category);
    }

    private Category findOrThrow(Long id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Category not found with id: " + id));
    }
}
