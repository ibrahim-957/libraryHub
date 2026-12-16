package az.libraryhub.book

import az.libraryhub.book.controller.BookController
import az.libraryhub.book.controller.BorrowController
import az.libraryhub.book.service.BookService
import az.libraryhub.book.service.BorrowService
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.autoconfigure.EnableAutoConfiguration
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import spock.lang.Specification
import spock.mock.DetachedMockFactory
import tools.jackson.databind.json.JsonMapper

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get

@SpringBootTest(classes = DocsConfig, properties = [
        'spring.config.name=pagination-test', 'spring.cloud.vault.enabled=false',
        'spring.data.web.pageable.max-page-size=100'])
class PaginationDocsSpec extends Specification {
    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration(exclude = DataSourceAutoConfiguration)
    @Import([BookController, BorrowController])
    static class DocsConfig {
        @Bean
        BookService bookService() { new DetachedMockFactory().Mock(BookService) }

        @Bean
        BorrowService borrowService() { new DetachedMockFactory().Mock(BorrowService) }
    }

    @Autowired
    WebApplicationContext context

    def "Swagger exposes optional pagination with valid sorting defaults"() {
        given:
        def mvc = MockMvcBuilders.webAppContextSetup(context).build()
        def response = mvc.perform(get('/v3/api-docs')).andReturn().response
        def paths = JsonMapper.builder().build().readValue(response.contentAsString, Map).paths
        def defaults = [
                '/books'                      : 'createdAt,DESC',
                '/books/search'               : 'createdAt,DESC',
                '/books/category/{categoryId}': 'createdAt,DESC',
                '/borrows/my'                 : 'borrowedAt,DESC',
                '/borrows/overdue'            : 'dueDate,ASC'
        ]

        expect:
        defaults.each { path, order ->
            def parameters = paths[path].get.parameters.collectEntries { [(it.name): it] }
            assert parameters.page.schema.default == 0
            assert parameters.size.schema.default == 10
            assert parameters.keySet().containsAll(['page', 'size', 'sort'])
            assert !parameters.page.required && !parameters.size.required && !parameters.sort.required
            assert parameters.sort.schema.default == [order]
            def request = get(path, 1L)
                    .param('page', parameters.page.schema.default.toString())
                    .param('size', parameters.size.schema.default.toString())
                    .param('sort', parameters.sort.schema.default.first())
            if (parameters.keyword) request.param('keyword', 'library')
            assert mvc.perform(request).andReturn().response.status == 200
        }
    }
}
