package az.libraryhub.book

import az.libraryhub.book.entity.Category
import az.libraryhub.book.exception.CategoryInUseException
import az.libraryhub.book.exception.DuplicateException
import az.libraryhub.book.exception.NotFoundException
import az.libraryhub.book.mapper.CategoryMapper
import az.libraryhub.book.model.request.CreateCategoryRequest
import az.libraryhub.book.model.request.UpdateCategoryRequest
import az.libraryhub.book.model.response.CategoryResponse
import az.libraryhub.book.repository.BookRepository
import az.libraryhub.book.repository.CategoryRepository
import az.libraryhub.book.service.impl.CategoryServiceImpl
import spock.lang.Specification
import spock.lang.Subject

class CategoryServiceSpec extends Specification {
    CategoryRepository categoryRepository = Mock()
    BookRepository bookRepository = Mock()
    CategoryMapper categoryMapper = Mock()

    @Subject
    CategoryServiceImpl categoryService = new CategoryServiceImpl(categoryRepository, bookRepository, categoryMapper)

    def "should create category when name is unique"() {
        given:
        def request = new CreateCategoryRequest("Fiction", "Fiction books")
        def entity = Category.builder().id(1L).name("Fiction").description("Fiction books").build()
        def response = CategoryResponse.builder().id(1L).name("Fiction").description("Fiction books").build()

        categoryRepository.existsByName("Fiction") >> false
        categoryMapper.toEntity(request) >> entity
        categoryRepository.save(entity) >> entity
        categoryMapper.toResponse(entity) >> response

        when:
        def result = categoryService.create(request)

        then:
        result.name == "Fiction"
    }

    def "should throw DuplicateException when category name already exists"() {
        given:
        def request = new CreateCategoryRequest("Fiction", "desc")
        categoryRepository.existsByName("Fiction") >> true

        when:
        categoryService.create(request)

        then:
        thrown(DuplicateException)
    }

    def "should throw NotFoundException when category not found by id"() {
        given:
        categoryRepository.findById(99L) >> Optional.empty()

        when:
        categoryService.getById(99L)

        then:
        thrown(NotFoundException)
    }

    def "should update category name when new name is unique"() {
        given:
        def existing = Category.builder().id(1L).name("Old").build()
        def request = new UpdateCategoryRequest("New", null)
        def response = CategoryResponse.builder().id(1L).name("New").build()

        categoryRepository.findById(1L) >> Optional.of(existing)
        categoryRepository.existsByName("New") >> false
        categoryMapper.toResponse(existing) >> response

        when:
        def result = categoryService.update(1L, request)

        then:
        1 * categoryMapper.updateCategoryFromRequest(request, existing)
        result.name == "New"
    }

    def "should throw DuplicateException when updating to an already-used name"() {
        given:
        def existing = Category.builder().id(1L).name("Old").build()
        def request = new UpdateCategoryRequest("Taken", null)

        categoryRepository.findById(1L) >> Optional.of(existing)
        categoryRepository.existsByName("Taken") >> true

        when:
        categoryService.update(1L, request)

        then:
        thrown(DuplicateException)
    }

    def "should delete category when no books are assigned"() {
        given:
        def existing = Category.builder().id(1L).name("Fiction").build()
        categoryRepository.findById(1L) >> Optional.of(existing)
        bookRepository.existsByCategoryId(1L) >> false

        when:
        categoryService.delete(1L)

        then:
        1 * categoryRepository.delete(existing)
    }

    def "should throw CategoryInUseException when deleting category with assigned books"() {
        given:
        def existing = Category.builder().id(1L).name("Fiction").build()
        categoryRepository.findById(1L) >> Optional.of(existing)
        bookRepository.existsByCategoryId(1L) >> true

        when:
        categoryService.delete(1L)

        then:
        thrown(CategoryInUseException)
        0 * categoryRepository.delete(_)
    }
}