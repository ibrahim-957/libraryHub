package az.libraryhub.book

import az.libraryhub.book.entity.Book
import az.libraryhub.book.entity.Category
import az.libraryhub.book.exception.DuplicateException
import az.libraryhub.book.exception.GlobalExceptionHandler
import az.libraryhub.book.exception.InvalidBookInventoryException
import az.libraryhub.book.exception.NotFoundException
import az.libraryhub.book.mapper.BookMapper
import az.libraryhub.book.model.enums.BorrowStatus
import az.libraryhub.book.model.request.CreateBookRequest
import az.libraryhub.book.model.request.UpdateBookRequest
import az.libraryhub.book.model.response.BookResponse
import az.libraryhub.book.repository.BookRepository
import az.libraryhub.book.repository.BorrowRepository
import az.libraryhub.book.repository.CategoryRepository
import az.libraryhub.book.service.impl.BookServiceImpl
import spock.lang.Specification
import spock.lang.Subject

class BookServiceSpec extends Specification {
    BookRepository bookRepository = Mock()
    BorrowRepository borrowRepository = Mock()
    CategoryRepository categoryRepository = Mock()
    BookMapper bookMapper = Mock()

    @Subject
    BookServiceImpl bookService = new BookServiceImpl(bookRepository, borrowRepository, categoryRepository, bookMapper)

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
        bookRepository.findByIdAndActiveTrue(99L) >> Optional.empty()

        when:
        bookService.getById(99L)

        then:
        thrown(NotFoundException)
    }

    def "setting total to #total recalculates availability from actual loans"() {
        given:
        def existing = Book.builder().id(1L).totalCopies(10).availableCopies(1).build()
        bookRepository.findByIdForUpdate(1L) >> Optional.of(existing)

        when:
        bookService.update(1L, new UpdateBookRequest(totalCopies: total))

        then:
        1 * borrowRepository.countByBookIdAndStatusIn(1L, [BorrowStatus.BORROWED, BorrowStatus.OVERDUE]) >> 7L
        0 * bookRepository.save(_)
        existing.totalCopies == total
        existing.availableCopies == available

        where:
        total | available
        15    | 8
        10    | 3
        8     | 1
        7     | 0
    }

    def "too few copies produces a conflict without changing the book"() {
        given:
        def existing = Book.builder().id(1L).totalCopies(10).availableCopies(3).build()
        bookRepository.findByIdForUpdate(1L) >> Optional.of(existing)
        borrowRepository.countByBookIdAndStatusIn(1L, _) >> 7L

        when:
        bookService.update(1L, new UpdateBookRequest(totalCopies: 5))

        then:
        def error = thrown(InvalidBookInventoryException)
        new GlobalExceptionHandler().handleInvalidInventory(error).statusCode.value() == 409
        existing.totalCopies == 10
        existing.availableCopies == 3
        0 * bookRepository.save(_)
        0 * bookMapper._
    }

    def "editing metadata skips the loan count"() {
        given:
        def existing = Book.builder().id(1L).totalCopies(10).availableCopies(3).build()
        bookRepository.findByIdForUpdate(1L) >> Optional.of(existing)

        when:
        bookService.update(1L, new UpdateBookRequest(title: 'Updated'))

        then:
        0 * borrowRepository._
        1 * bookMapper.updateBookFromRequest(_, existing)
        existing.availableCopies == 3
    }

    def "delete refuses outstanding loans without modifying the book"() {
        given:
        def book = Book.builder().id(1L).active(true).build()
        bookRepository.findByIdForUpdate(1L) >> Optional.of(book)

        when:
        bookService.delete(1L)

        then:
        1 * borrowRepository.countByBookIdAndStatusIn(1L, [BorrowStatus.BORROWED, BorrowStatus.OVERDUE]) >> 1L
        def error = thrown(InvalidBookInventoryException)
        new GlobalExceptionHandler().handleInvalidInventory(error).statusCode.value() == 409
        book.active
        0 * bookRepository.save(_)
    }

    def "should soft-delete book by setting active to false"() {
        given:
        def category = Category.builder().id(1L).build()
        def existing = Book.builder().id(1L).title("Book").category(category).active(true).build()
        bookRepository.findByIdForUpdate(1L) >> Optional.of(existing)
        borrowRepository.countByBookIdAndStatusIn(1L, _) >> 0L

        when:
        bookService.delete(1L)

        then:
        !existing.active
        0 * bookRepository.save(_)
    }
}
