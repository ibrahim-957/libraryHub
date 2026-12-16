package az.libraryhub.book

import az.libraryhub.book.entity.Book
import az.libraryhub.book.exception.InvalidBookInventoryException
import az.libraryhub.book.exception.NoCopiesAvailableException
import spock.lang.Specification

class BookInventorySpec extends Specification {
    def book = Book.builder().totalCopies(2).availableCopies(1).build()

    def "borrowing the last copy prevents another checkout"() {
        when:
        book.borrowCopy()
        book.borrowCopy()

        then:
        thrown(NoCopiesAvailableException)
        book.availableCopies == 0
    }

    def "a return cannot exceed the total number of copies"() {
        when:
        book.returnCopy()
        book.returnCopy()

        then:
        thrown(IllegalStateException)
        book.availableCopies == 2
    }

    def "rejected inventory adjustment leaves both counts intact"() {
        given:
        book.borrowCopy()

        when:
        book.changeTotalCopies(1, 2)

        then:
        thrown(InvalidBookInventoryException)
        book.totalCopies == 2
        book.availableCopies == 0
    }
}
