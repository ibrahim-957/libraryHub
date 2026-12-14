package az.libraryhub.user.logging

import org.springframework.amqp.core.Message
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import spock.lang.Specification

class CorrelationSpec extends Specification {
    def "HTTP and AMQP share an ID and restore the enclosing scope"() {
        given:
        def request = new MockHttpServletRequest('GET', '/books')
        request.addHeader(Correlation.HEADER, 'loan-check-1')
        def response = new MockHttpServletResponse()
        def outer = new Correlation('previous')
        def message = new Message(new byte[0])

        when:
        new RequestLogFilter().doFilter(request, response, { req, res ->
            Correlation.propagate(message)
        } as jakarta.servlet.FilterChain)

        then:
        response.getHeader(Correlation.HEADER) == 'loan-check-1'
        message.messageProperties.headers[Correlation.HEADER] == 'loan-check-1'
        Correlation.current() == 'previous'

        cleanup:
        outer.close()
    }

    def "missing and unsafe IDs are replaced and cleaned up"() {
        given:
        def scope = new Correlation(incoming)
        def generated = Correlation.current()

        when:
        scope.close()

        then:
        UUID.fromString(generated)
        Correlation.current() == null

        where:
        incoming << [null, "bad\nheader", "x" * 65]
    }
}
