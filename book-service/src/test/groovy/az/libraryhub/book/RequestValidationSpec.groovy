package az.libraryhub.book

import az.libraryhub.book.controller.BookController
import az.libraryhub.book.controller.BorrowController
import az.libraryhub.book.controller.CategoryController
import az.libraryhub.book.exception.CategoryInUseException
import az.libraryhub.book.exception.GlobalExceptionHandler
import az.libraryhub.book.model.request.UpdateBookRequest
import az.libraryhub.book.service.BookService
import az.libraryhub.book.service.BorrowService
import az.libraryhub.book.service.CategoryService
import jakarta.validation.Validation
import org.springframework.data.web.PageableHandlerMethodArgumentResolver
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import spock.lang.Specification

import java.time.Year

class RequestValidationSpec extends Specification {
    def service = Mock(BookService)
    def categories = Mock(CategoryService)
    def loans = Mock(BorrowService)
    def resolver = new PageableHandlerMethodArgumentResolver()
    def mvc

    def setup() {
        resolver.setMaxPageSize(100)
        mvc = MockMvcBuilders.standaloneSetup(
                new BookController(service), new BorrowController(loans), new CategoryController(categories))
                .setCustomArgumentResolvers(resolver)
                .setControllerAdvice(new GlobalExceptionHandler()).build()
    }

    def "pagination normalizes limits and sorts ties by id"() {
        when:
        def response = mvc.perform(get('/books?page=-1&size=500&sort=title,asc&sort=createdAt,desc')).andReturn().response

        then:
        1 * service.getAll({ page ->
            assert page.pageNumber == 0
            assert page.pageSize == 100
            assert page.sort.collect { it.property } == ['title', 'createdAt', 'id']
            assert page.sort.getOrderFor('createdAt').descending
        })
        response.status == 200
    }

    def "default page has ten items with stable ordering"() {
        when:
        mvc.perform(get('/books'))

        then:
        1 * service.getAll({ page ->
            assert page.pageSize == 10
            assert page.sort.collect { it.property } == ['createdAt', 'id']
        })
    }

    def "invalid request #url returns 400 before reaching the service"() {
        when:
        def response = mvc.perform(get(url)).andReturn().response

        then:
        response.status == 400
        response.contentAsString.contains(message)
        0 * service._

        where:
        url                         | message
        '/books?sort=password,asc'  | 'Unsupported sorting field'
        '/books/0'                  | 'ID must be positive.'
        '/books/search?keyword=   ' | 'Keyword is required.'
        '/books/category/-1'        | 'ID must be positive.'
    }

    def "partial update validates supplied values only"() {
        given:
        def factory = Validation.buildDefaultValidatorFactory()

        expect:
        factory.validator.validate(new UpdateBookRequest(fields)).empty == valid

        cleanup:
        factory.close()

        where:
        fields                                | valid
        [:]                                   | true
        [publishedYear: 1]                    | true
        [publishedYear: Year.now().value]     | true
        [publishedYear: Year.now().value + 1] | false
        [publishedYear: 0]                    | false
        [categoryId: -1L]                     | false
        [title: '  ']                         | false
        [author: '']                          | false
    }

    def "overdue loans prioritize earliest due date unless explicitly sorted"() {
        when:
        def response = mvc.perform(get(url)).andReturn().response

        then:
        1 * loans.getAllOverdue({ page ->
            assert page.sort.collect { it.property } == [field, 'id']
            assert page.sort.getOrderFor(field).ascending == ascending
        })
        response.status == 200

        where:
        url                                     | field        | ascending
        '/borrows/overdue'                      | 'dueDate'    | true
        '/borrows/overdue?sort=borrowedAt,desc' | 'borrowedAt' | false
    }

    def "return route passes the borrowing record ID to the service"() {
        when:
        def response = mvc.perform(post('/borrows/101/return')).andReturn().response

        then:
        1 * loans.returnBook(101L)
        response.status == 200
    }

    def "deleting a category with assigned books returns a conflict"() {
        when:
        def response = mvc.perform(delete('/categories/7')).andReturn().response

        then:
        1 * categories.delete(7L) >> { throw new CategoryInUseException() }
        response.status == 409
        response.contentAsString.contains('Category still has books assigned.')
    }
}
