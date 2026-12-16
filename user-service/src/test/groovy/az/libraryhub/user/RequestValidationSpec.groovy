package az.libraryhub.user

import az.libraryhub.user.controller.UserController
import az.libraryhub.user.exception.GlobalExceptionHandler
import az.libraryhub.user.model.request.UpdateProfileRequest
import az.libraryhub.user.security.CustomUserDetails
import az.libraryhub.user.service.UserService
import jakarta.validation.Validation
import org.springframework.data.domain.Page
import org.springframework.data.web.PageableHandlerMethodArgumentResolver
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import spock.lang.Specification

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get

class RequestValidationSpec extends Specification {
    def service = Mock(UserService)
    def resolver = new PageableHandlerMethodArgumentResolver()
    def mvc

    def setup() {
        resolver.setMaxPageSize(100)
        mvc = MockMvcBuilders.standaloneSetup(new UserController(service))
                .setCustomArgumentResolvers(resolver, new AuthenticationPrincipalArgumentResolver())
                .setControllerAdvice(new GlobalExceptionHandler()).build()
    }

    def "pagination normalizes limits and sorts ties by id"() {
        when:
        def response = mvc.perform(get('/users?page=-1&size=500&sort=username,asc&sort=createdAt,desc')).andReturn().response

        then:
        1 * service.getAll({ page ->
            assert page.pageNumber == 0
            assert page.pageSize == 100
            assert page.sort.collect { it.property } == ['username', 'createdAt', 'id']
            assert page.sort.getOrderFor('createdAt').descending
        }) >> Page.empty()
        response.status == 200
    }

    def "default page has ten items with stable ordering"() {
        when:
        mvc.perform(get('/users'))

        then:
        1 * service.getAll({ page ->
            assert page.pageSize == 10
            assert page.sort.collect { it.property } == ['username', 'id']
            assert page.sort.getOrderFor('username').ascending
        }) >> Page.empty()
    }

    def "invalid request #url returns 400 before reaching the service"() {
        when:
        def response = mvc.perform(get(url)).andReturn().response

        then:
        response.status == 400
        response.contentAsString.contains(message)
        0 * service._

        where:
        url                        | message
        '/users?sort=password,asc' | 'Unsupported sorting field'
        '/users/0'                 | 'ID must be positive.'
    }

    def "partial update validates supplied values only"() {
        given:
        def factory = Validation.buildDefaultValidatorFactory()

        expect:
        factory.validator.validate(new UpdateProfileRequest(fields)).empty == valid

        cleanup:
        factory.close()

        where:
        fields                                      | valid
        [:]                                         | true
        [email: '']                                 | false
        [email: 'a' * 60 + '@' + 'b' * 40 + '.org'] | false
        [email: 'reader@example.org']               | true
        [fullName: '   ']                           | false
    }

    def "personal history starts with the most recent loan"() {
        given:
        def reader = Stub(CustomUserDetails) { getId() >> 42L }
        SecurityContextHolder.context.authentication = new UsernamePasswordAuthenticationToken(reader, null)

        when:
        def response = mvc.perform(get('/users/me/borrows')).andReturn().response

        then:
        1 * service.getMyBorrows(42L, { page ->
            assert page.sort.collect { it.property } == ['borrowedAt', 'id']
            assert page.sort.getOrderFor('borrowedAt').descending
        }) >> Page.empty()
        response.status == 200

        cleanup:
        SecurityContextHolder.clearContext()
    }
}
