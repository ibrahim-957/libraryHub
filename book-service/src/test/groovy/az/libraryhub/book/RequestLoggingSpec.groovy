package az.libraryhub.book

import az.libraryhub.book.logging.RequestLogFilter
import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.core.read.ListAppender
import jakarta.servlet.FilterChain
import org.slf4j.LoggerFactory
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.web.servlet.HandlerMapping
import spock.lang.Specification

class RequestLoggingSpec extends Specification {
    def "HTTP #status logs at #level without exposing the request"() {
        given:
        Logger logger = LoggerFactory.getLogger(RequestLogFilter)
        def capture = new ListAppender()
        capture.start()
        logger.addAppender(capture)
        def request = new MockHttpServletRequest('GET', '/sensitive')
        request.addHeader('Authorization', 'sensitive')
        def response = new MockHttpServletResponse()

        when:
        new RequestLogFilter().doFilter(request, response, { req, res -> res.status = status } as FilterChain)

        then:
        capture.list.size() == 1
        def event = capture.list.first()
        event.level.toString() == level
        def fields = event.keyValuePairs.collectEntries { [(it.key): it.value] }
        fields.operation == 'http.request'
        fields.status_code == status
        fields.route == 'unmatched'
        !fields.toString().contains('sensitive')
        !event.formattedMessage.contains('sensitive')

        cleanup:
        logger.detachAppender(capture)
        capture.stop()

        where:
        status | level
        200    | 'INFO'
        302    | 'INFO'
        400    | 'INFO'
        401    | 'WARN'
        403    | 'WARN'
        404    | 'INFO'
        409    | 'INFO'
        500    | 'ERROR'
    }

    def "request summary for #path at #status uses #expected with a safe route and matching ID"() {
        given:
        Logger logger = LoggerFactory.getLogger(RequestLogFilter)
        def previous = logger.level
        logger.level = Level.DEBUG
        def capture = new ListAppender()
        capture.start()
        logger.addAppender(capture)
        def request = new MockHttpServletRequest('GET', '/api' + path)
        request.contextPath = '/api'
        request.servletPath = path
        request.queryString = 'token=sensitive'
        request.addHeader('X-Correlation-ID', 'trace-77')
        request.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, route)
        def response = new MockHttpServletResponse()

        when:
        new RequestLogFilter().doFilter(request, response, { req, res -> res.status = status } as FilterChain)

        then:
        capture.list.size() == 1
        def event = capture.list.first()
        event.level.toString() == expected
        def fields = event.keyValuePairs.collectEntries { [(it.key): it.value] }
        fields.route == route
        fields.duration_ms >= 0
        response.getHeader('X-Correlation-ID') == 'trace-77'
        event.formattedMessage == "HTTP GET $route | status=$status | duration=${fields.duration_ms}ms | correlationId=trace-77"

        cleanup:
        logger.level = previous
        logger.detachAppender(capture)
        capture.stop()

        where:
        path                          | route                         | status | expected
        '/books/123'                  | '/books/{id}'                 | 200    | 'INFO'
        '/swagger-ui.html'            | '/swagger-ui.html'            | 302    | 'DEBUG'
        '/swagger-ui/index.html'      | '/swagger-ui/*index.html'     | 200    | 'DEBUG'
        '/swagger-ui/swagger-ui.css'  | '/swagger-ui/**'              | 304    | 'DEBUG'
        '/v3/api-docs'                | '/v3/api-docs'                | 200    | 'DEBUG'
        '/v3/api-docs/swagger-config' | '/v3/api-docs/swagger-config' | 200    | 'DEBUG'
        '/favicon.ico'                | '/**'                         | 200    | 'DEBUG'
        '/v3/api-docs-extra'          | '/v3/api-docs-extra'          | 200    | 'INFO'
        '/swagger-ui/index.html'      | '/swagger-ui/**'              | 403    | 'WARN'
        '/swagger-ui/missing'         | '/swagger-ui/**'              | 404    | 'INFO'
        '/v3/api-docs'                | '/v3/api-docs'                | 500    | 'ERROR'
    }
}
