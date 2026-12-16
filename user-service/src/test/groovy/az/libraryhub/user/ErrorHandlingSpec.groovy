package az.libraryhub.user

import az.libraryhub.user.exception.GlobalExceptionHandler
import az.libraryhub.user.logging.Correlation
import az.libraryhub.user.logging.RequestLogFilter
import az.libraryhub.user.security.SecurityErrorHandler
import jakarta.validation.Valid
import jakarta.validation.constraints.Email
import org.hibernate.exception.ConstraintViolationException
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.bind.annotation.*
import spock.lang.Specification
import tools.jackson.databind.json.JsonMapper

import java.sql.SQLException
import java.time.Instant

class ErrorHandlingSpec extends Specification {
    def mapper = JsonMapper.builder().build()
    def mvc = MockMvcBuilders.standaloneSetup(new FixtureController())
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestLogFilter()).build()

    def "MVC returns safe correlated errors for #scenario"() {
        when:
        def response = mvc.perform(request.header('X-Correlation-ID', 'test-id')).andReturn().response
        def payload = mapper.readValue(response.contentAsString, Map)

        then:
        response.status == expected
        payload.status == expected
        payload.correlationId == 'test-id'
        response.getHeader('X-Correlation-ID') == payload.correlationId
        Instant.parse(payload.timestamp)
        payload.message
        !response.contentAsString.contains('sensitive')
        !payload.containsKey('path')
        !payload.containsKey('code')
        if (scenario == 'validation') {
            assert payload.errors == [[field: 'email', message: 'Invalid email address.']]
        } else {
            assert !payload.containsKey('errors')
        }
        if (expected == 405) assert response.getHeader('Allow').contains('GET')

        where:
        scenario     | request                                                                         | expected
        'validation' | post('/input').contentType('application/json').content('{"email":"sensitive"}') | 400
        'syntax'     | post('/input').contentType('application/json').content('{')                     | 400
        'type'       | get('/check?id=sensitive')                                                      | 400
        'missing'    | get('/check')                                                                   | 400
        'method'     | put('/check')                                                                   | 405
        'media'      | post('/input').contentType('text/plain').content('sensitive')                   | 415
        'unexpected' | get('/check?id=1')                                                              | 500
    }

    def "security errors use the same format for #status"() {
        given:
        def handler = new SecurityErrorHandler(mapper)
        def request = new MockHttpServletRequest()
        def response = new MockHttpServletResponse()
        def scope = new Correlation('security-test')

        when:
        if (status == 401) handler.commence(request, response, null)
        else handler.handle(request, response, null)
        def payload = mapper.readValue(response.contentAsString, Map)

        then:
        response.status == status
        payload.status == status
        payload.correlationId == 'security-test'
        !payload.containsKey('errors')
        if (status == 401) assert response.getHeader('WWW-Authenticate') == 'Bearer'

        cleanup:
        scope.close()

        where:
        status << [401, 403]
    }

    def "only recognized unique constraints produce conflicts"() {
        given:
        def cause = new ConstraintViolationException('sensitive', new SQLException(), name)
        def failure = new DataIntegrityViolationException('sensitive', cause)

        expect:
        new GlobalExceptionHandler().handleIntegrity(failure).statusCode.value() == status

        where:
        name             | status
        'uq_users_email' | 409
        'unknown'        | 500
    }

    static class Input {
        @Email(message = 'Invalid email address.')
        String email
    }

    @RestController
    static class FixtureController {
        @PostMapping('/input')
        void input(@Valid @RequestBody Input input) {}

        @GetMapping('/check')
        void check(@RequestParam('id') Long id) {
            throw new IllegalStateException('sensitive')
        }
    }
}
