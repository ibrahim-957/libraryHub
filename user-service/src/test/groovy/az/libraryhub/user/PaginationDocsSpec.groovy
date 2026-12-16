package az.libraryhub.user

import az.libraryhub.user.controller.UserController
import az.libraryhub.user.entity.User
import az.libraryhub.user.security.CustomUserDetails
import az.libraryhub.user.service.UserService
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.autoconfigure.EnableAutoConfiguration
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Import
import org.springframework.data.domain.Page
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import spock.lang.Specification
import tools.jackson.databind.json.JsonMapper

import static org.mockito.ArgumentMatchers.any
import static org.mockito.ArgumentMatchers.anyLong
import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.mock
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get

@SpringBootTest(classes = DocsConfig, properties = [
        'spring.config.name=pagination-test', 'spring.cloud.vault.enabled=false',
        'spring.data.web.pageable.max-page-size=100'])
class PaginationDocsSpec extends Specification {
    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration(exclude = DataSourceAutoConfiguration)
    @Import([UserController])
    static class DocsConfig {
        @Bean
        UserService userService() {
            def service = mock(UserService)
            doReturn(Page.empty()).when(service).getAll(any())
            doReturn(Page.empty()).when(service).getMyBorrows(anyLong(), any())
            return service
        }
    }

    @Autowired
    WebApplicationContext context

    def "Swagger exposes optional pagination with valid sorting defaults"() {
        given:
        def principal = new CustomUserDetails(new User(id: 42L, username: 'reader'))
        SecurityContextHolder.context.authentication = new UsernamePasswordAuthenticationToken(principal, null, [])
        def mvc = MockMvcBuilders.webAppContextSetup(context).build()
        def response = mvc.perform(get('/v3/api-docs')).andReturn().response
        def paths = JsonMapper.builder().build().readValue(response.contentAsString, Map).paths
        def defaults = [
                '/users'           : 'username,ASC',
                '/users/me/borrows': 'borrowedAt,DESC'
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

        cleanup:
        SecurityContextHolder.clearContext()
    }
}
