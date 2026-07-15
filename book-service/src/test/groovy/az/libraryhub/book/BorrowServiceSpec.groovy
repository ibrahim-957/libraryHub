package az.libraryhub.book

import az.libraryhub.book.entity.Book
import az.libraryhub.book.entity.Borrow
import az.libraryhub.book.exception.AlreadyBorrowedException
import az.libraryhub.book.exception.NoCopiesAvailableException
import az.libraryhub.book.exception.NotFoundException
import az.libraryhub.book.mapper.BorrowMapper
import az.libraryhub.book.messaging.BorrowEventProducer
import az.libraryhub.book.messaging.dto.BorrowEvent
import az.libraryhub.book.model.enums.BorrowStatus
import az.libraryhub.book.model.reqeust.BorrowRequest
import az.libraryhub.book.model.response.BorrowResponse
import az.libraryhub.book.repository.BookRepository
import az.libraryhub.book.repository.BorrowRepository
import az.libraryhub.book.service.impl.BorrowServiceImpl
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import spock.lang.Specification
import spock.lang.Subject

class BorrowServiceSpec extends Specification {
    BorrowRepository borrowRepository = Mock()
    BookRepository bookRepository = Mock()
    BorrowMapper borrowMapper = Mock()
    BorrowEventProducer eventProducer = Mock()

    @Subject
    BorrowServiceImpl borrowService = new BorrowServiceImpl(
            borrowRepository, bookRepository, borrowMapper, eventProducer
    )

    def setup() {
        def authentication = new UsernamePasswordAuthenticationToken(1L, null, [])
        SecurityContextHolder.getContext().setAuthentication(authentication)
    }

    def cleanup() {
        SecurityContextHolder.clearContext()
    }

    def "should borrow book successfully when copies available"() {
        given: "an available book"
        def request = new BorrowRequest(5L)
        def book = Book.builder()
                .id(5L).title("Clean Code").availableCopies(3).totalCopies(5)
                .build()
        def savedBorrow = Borrow.builder().id(10L).book(book).userId(1L)
                .status(BorrowStatus.BORROWED).build()
        def expectedResponse = BorrowResponse.builder().id(10L).bookId(5L).build()

        and: "no active borrow exists for this user/book"
        bookRepository.findByIdForUpdate(5L) >> Optional.of(book)
        borrowRepository.existsByBookIdAndUserIdAndStatusIn(5L, 1L, _) >> false
        borrowRepository.save(_ as Borrow) >> savedBorrow
        borrowMapper.toResponse(savedBorrow) >> expectedResponse

        when: "borrowBook is called"
        def result = borrowService.borrowBook(request)

        then: "available copies is decremented and event is published"
        book.getAvailableCopies() == 2
        1 * bookRepository.save(book)
        1 * eventProducer.publishBorrowCreated(_ as BorrowEvent)
        result.id == 10L
    }

    def "should throw NoCopiesAvailableException when no copies left"() {
        given: "a book with zero available copies"
        def request = new BorrowRequest(5L)
        def book = Book.builder().id(5L).title("Clean Code").availableCopies(0).build()
        bookRepository.findByIdForUpdate(5L) >> Optional.of(book)

        when: "borrowBook is called"
        borrowService.borrowBook(request)

        then: "an exception is thrown and nothing is saved"
        thrown(NoCopiesAvailableException)
        0 * borrowRepository.save(_)
        0 * eventProducer.publishBorrowCreated(_)
    }

    def "should throw AlreadyBorrowedException when user already has an active borrow"() {
        given: "a user who already borrowed this book"
        def request = new BorrowRequest(5L)
        def book = Book.builder().id(5L).title("Clean Code").availableCopies(2).build()
        bookRepository.findByIdForUpdate(5L) >> Optional.of(book)
        borrowRepository.existsByBookIdAndUserIdAndStatusIn(5L, 1L, _) >> true

        when: "borrowBook is called"
        borrowService.borrowBook(request)

        then: "an exception is thrown and copies are unchanged"
        thrown(AlreadyBorrowedException)
        book.getAvailableCopies() == 2
        0 * eventProducer.publishBorrowCreated(_)
    }

    def "should throw NotFoundException when book does not exist"() {
        given: "a non-existent book id"
        def request = new BorrowRequest(99L)
        bookRepository.findByIdForUpdate(99L) >> Optional.empty()

        when: "borrowBook is called"
        borrowService.borrowBook(request)

        then: "a NotFoundException is thrown"
        thrown(NotFoundException)
    }

    def "should return book successfully and increment available copies"() {
        given: "an active borrow owned by the current user"
        def book = Book.builder().id(5L).title("Clean Code").availableCopies(1).build()
        def borrow = Borrow.builder().id(10L).book(book).userId(1L)
                .status(BorrowStatus.BORROWED).build()
        def expectedResponse = BorrowResponse.builder().id(10L).status(BorrowStatus.RETURNED).build()

        borrowRepository.findById(10L) >> Optional.of(borrow)
        bookRepository.findByIdForUpdate(5L) >> Optional.of(book)
        borrowRepository.save(_ as Borrow) >> borrow
        borrowMapper.toResponse(borrow) >> expectedResponse

        when: "returnBook is called"
        def result = borrowService.returnBook(10L)

        then: "status is RETURNED and copies incremented"
        borrow.getStatus() == BorrowStatus.RETURNED
        book.getAvailableCopies() == 2
        1 * eventProducer.publishBorrowReturned(_ as BorrowEvent)
        result.status == BorrowStatus.RETURNED
    }
}
