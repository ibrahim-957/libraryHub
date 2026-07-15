package az.libraryhub.book

import az.libraryhub.book.entity.Book
import az.libraryhub.book.entity.Category
import az.libraryhub.book.exception.DuplicateException
import az.libraryhub.book.exception.NotFoundException
import az.libraryhub.book.mapper.BookMapper
import az.libraryhub.book.model.reqeust.CreateBookRequest
import az.libraryhub.book.model.reqeust.UpdateBookRequest
import az.libraryhub.book.model.response.BookResponse
import az.libraryhub.book.repository.BookRepository
import az.libraryhub.book.repository.CategoryRepository
import az.libraryhub.book.service.impl.BookServiceImpl
import spock.lang.Specification
import spock.lang.Subject

class BookServiceSpec extends Specification {
    BookRepository bookRepository = Mock()
    CategoryRepository categoryRepository = Mock()
    BookMapper bookMapper = Mock()

    @Subject
    BookServiceImpl bookService = new BookServiceImpl(bookRepository, categoryRepository, bookMapper)

    def "should create book when isbn is unique"() {
        given:
        def request = new CreateBookRequest("1984", "Orwell", "111", "desc", 1L, 5, 1949)
        def category = Category.builder().id(1L).name("Fiction").build()
        def entity = Book.builder().id(1L).title("1984").isbn("111").totalCopies(5).availableCopies(5).build()
        def response = BookResponse.builder().id(1L).title("1984").isbn("111").build()

        bookRepository.existsByIsbn("111") >> false
        categoryRepository.findById(1L) >> Optional.of(category)
        bookMapper.toEntity(request) >> entity
        bookRepository.save(entity) >> entity
        bookMapper.toResponse(entity) >> response

        when:
        def result = bookService.create(request)

        then:
        result.isbn == "111"
        entity.category == category
    }

    def "should throw DuplicateException when isbn already exists"() {
        given:
        def request = new CreateBookRequest("1984", "Orwell", "111", "desc", 1L, 5, 1949)
        bookRepository.existsByIsbn("111") >> true

        when:
        bookService.create(request)

        then:
        thrown(DuplicateException)
    }

    def "should throw NotFoundException when category does not exist on create"() {
        given:
        def request = new CreateBookRequest("1984", "Orwell", "111", "desc", 1L, 5, 1949)
        bookRepository.existsByIsbn("111") >> false
        categoryRepository.findById(1L) >> Optional.empty()

        when:
        bookService.create(request)

        then:
        thrown(NotFoundException)
    }

    def "should throw NotFoundException when book not found by id"() {
        given:
        bookRepository.findById(99L) >> Optional.empty()

        when:
        bookService.getById(99L)

        then:
        thrown(NotFoundException)
    }

    def "should not allow available copies to go negative when reducing total copies"() {
        given:
        def category = Category.builder().id(1L).build()
        def existing = Book.builder().id(1L).title("Book").category(category)
                .totalCopies(5).availableCopies(0).build()
        def request = new UpdateBookRequest(null, null, null, null, 2, null)
        def response = BookResponse.builder().id(1L).availableCopies(0).build()

        bookRepository.findById(1L) >> Optional.of(existing)
        bookRepository.save(existing) >> existing
        bookMapper.toResponse(existing) >> response

        when:
        bookService.update(1L, request)

        then:
        1 * bookMapper.updateBookFromRequest(request, existing)
        existing.availableCopies == 0
    }

    def "should soft-delete book by setting active to false"() {
        given:
        def category = Category.builder().id(1L).build()
        def existing = Book.builder().id(1L).title("Book").category(category).active(true).build()
        bookRepository.findById(1L) >> Optional.of(existing)

        when:
        bookService.delete(1L)

        then:
        1 * bookRepository.save({ Book b -> !b.active })
    }
}