package az.libraryhub.book

import az.libraryhub.book.entity.Book
import az.libraryhub.book.entity.Borrow
import az.libraryhub.book.mapper.BookMapper
import az.libraryhub.book.mapper.BorrowMapper
import az.libraryhub.book.mapper.CategoryMapper
import az.libraryhub.book.messaging.BorrowEventType
import az.libraryhub.book.model.request.CreateBookRequest
import az.libraryhub.book.model.request.CreateCategoryRequest
import az.libraryhub.book.model.request.UpdateBookRequest
import az.libraryhub.book.model.request.UpdateCategoryRequest
import org.mapstruct.factory.Mappers
import spock.lang.Specification

import java.time.LocalDate

class MapperSpec extends Specification {
    def books = Mappers.getMapper(BookMapper)
    def categories = Mappers.getMapper(CategoryMapper)

    def "new books start active with all copies available"() {
        when:
        def book = books.toEntity(new CreateBookRequest(title: '1984', author: 'Orwell',
                isbn: '123', description: 'Novel', totalCopies: 4, publishedYear: 1949, categoryId: 7L))

        then:
        book.active
        book.totalCopies == 4
        book.availableCopies == 4
        book.title == '1984'
        book.author == 'Orwell'
        book.isbn == '123'
        book.description == 'Novel'
        book.publishedYear == 1949
        book.category == null
    }

    def "partial updates preserve service-managed inventory and relationships"() {
        given:
        def book = books.toEntity(new CreateBookRequest(title: 'Old', author: 'Author', totalCopies: 5))
        def category = categories.toEntity(new CreateCategoryRequest(name: 'Fiction'))
        book.category = category
        3.times { book.borrowCopy() }
        book.active = false

        when:
        books.updateBookFromRequest(new UpdateBookRequest(title: 'New', totalCopies: 8, categoryId: 9L), book)

        then:
        book.title == 'New'
        book.author == 'Author'
        book.totalCopies == 5
        book.availableCopies == 2
        book.category.is(category)
        !book.active
    }

    def "category updates preserve omitted fields and linked books"() {
        given:
        def category = categories.toEntity(new CreateCategoryRequest(name: 'Art', description: 'Original'))
        category.books.add(books.toEntity(new CreateBookRequest(title: 'Drawing')))

        when:
        categories.updateCategoryFromRequest(new UpdateCategoryRequest(name: 'Arts'), category)

        then:
        category.name == 'Arts'
        category.description == 'Original'
        category.books*.title == ['Drawing']
    }

    def "both event types carry the actual deadline for #type"() {
        given:
        def due = LocalDate.of(2027, 1, 8)
        def loan = new Borrow(id: 9L, book: Book.builder().id(4L).build(), dueDate: due)

        expect:
        Mappers.getMapper(BorrowMapper).toEvent(loan, type).dueDate == due

        where:
        type << BorrowEventType.values()
    }
}
