package az.libraryhub.book

import az.libraryhub.book.config.properties.BorrowingProperties
import az.libraryhub.book.entity.Book
import az.libraryhub.book.entity.Borrow
import az.libraryhub.book.exception.AlreadyBorrowedException
import az.libraryhub.book.exception.NoCopiesAvailableException
import az.libraryhub.book.exception.NotFoundException
import az.libraryhub.book.mapper.BorrowMapper
import az.libraryhub.book.messaging.BorrowEventProducer
import az.libraryhub.book.model.enums.BorrowStatus
import az.libraryhub.book.model.request.BorrowRequest
import az.libraryhub.book.repository.BookRepository
import az.libraryhub.book.repository.BorrowRepository
import az.libraryhub.book.service.impl.BorrowServiceImpl
import org.mapstruct.factory.Mappers
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import spock.lang.Specification
import spock.lang.Subject

class BorrowServiceSpec extends Specification {
    BorrowRepository borrowRepository = Mock()
    BookRepository bookRepository = Mock()
    BorrowMapper borrowMapper = Mappers.getMapper(BorrowMapper)
    BorrowEventProducer eventProducer = Mock()

    @Subject
    BorrowServiceImpl borrowService = new BorrowServiceImpl(
            borrowRepository, bookRepository, borrowMapper, eventProducer, new BorrowingProperties(14)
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

        and: "no active borrow exists for this user/book"
        bookRepository.findByIdForUpdate(5L) >> Optional.of(book)
        borrowRepository.existsByBookIdAndUserIdAndStatusIn(5L, 1L, _) >> false
        borrowRepository.save(_ as Borrow) >> savedBorrow

        when: "borrowBook is called"
        def result = borrowService.borrowBook(request)

        then: "available copies is decremented and event is published"
        book.getAvailableCopies() == 2
        0 * bookRepository.save(_)
        1 * eventProducer.enqueue({ it.eventType == 'BORROWED' && it.bookId == 5L && it.borrowId == 10L })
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
        0 * borrowRepository.existsByBookIdAndUserIdAndStatusIn(_, _, _)
        0 * borrowRepository.save(_)
        0 * eventProducer.enqueue(_)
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
        0 * eventProducer.enqueue(_)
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
        def book = Book.builder().id(5L).title("Clean Code").availableCopies(1).totalCopies(2).build()
        def borrow = Borrow.builder().id(10L).book(book).userId(1L)
                .status(BorrowStatus.BORROWED).build()

        borrowRepository.findOwnedForUpdate(10L, 1L) >> Optional.of(borrow)
        bookRepository.findByIdForUpdate(5L) >> Optional.of(book)
        borrowRepository.save(_ as Borrow) >> borrow

        when: "returnBook is called"
        def result = borrowService.returnBook(10L)

        then: "status is RETURNED and copies incremented"
        borrow.getStatus() == BorrowStatus.RETURNED
        0 * borrowRepository.save(_)
        0 * bookRepository.save(_)
        borrow.returnedBy == 1L
        book.getAvailableCopies() == 2
        1 * eventProducer.enqueue({ it.eventType == 'RETURNED' && it.timestamp == borrow.returnedAt })
        result.status == BorrowStatus.RETURNED
    }

    def "admin records a return on behalf of the original borrower"() {
        given:
        SecurityContextHolder.context.authentication = new UsernamePasswordAuthenticationToken(
                99L, null, org.springframework.security.core.authority.AuthorityUtils.createAuthorityList('ROLE_ADMIN'))
        def book = Book.builder().id(5L).availableCopies(0).totalCopies(1).build()
        def loan = new Borrow(id: 10L, userId: 1L, book: book, status: status)
        bookRepository.findByIdForUpdate(5L) >> Optional.of(book)

        when:
        borrowService.returnBook(10L)

        then:
        1 * borrowRepository.findForAdminReturn(10L) >> Optional.of(loan)
        loan.userId == 1L
        loan.returnedBy == 99L
        book.availableCopies == 1
        1 * eventProducer.enqueue({ it.userId == 1L && it.borrowId == 10L })

        where:
        status << [BorrowStatus.BORROWED, BorrowStatus.OVERDUE]
    }

    def "a retry returns the saved record without another inventory change or event"() {
        given:
        def borrow = new Borrow(id: 10L, userId: 1L, status: BorrowStatus.RETURNED)
        borrowRepository.findOwnedForUpdate(10L, 1L) >> Optional.of(borrow)

        when:
        def response = borrowService.returnBook(10L)

        then:
        response.id == 10L && response.status == BorrowStatus.RETURNED
        0 * borrowRepository.save(_)
        0 * bookRepository._
        0 * eventProducer._
    }

    def "a missing or unowned loan cannot be returned"() {
        when:
        borrowService.returnBook(10L)

        then:
        1 * borrowRepository.findOwnedForUpdate(10L, 1L) >> Optional.empty()
        thrown(NotFoundException)
        0 * bookRepository._
        0 * eventProducer._
    }
}
