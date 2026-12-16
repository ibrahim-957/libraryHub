package az.libraryhub.user.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.event.Level;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class RequestLogFilter extends OncePerRequestFilter {
    private static Level levelFor(HttpServletRequest request, int status) {
        if (status >= 500) {
            return Level.ERROR;
        }
        if (status == 401 || status == 403) {
            return Level.WARN;
        }
        if (status >= 200 && status < 400 && isDocumentation(request.getServletPath())) {
            return Level.DEBUG;
        }
        return Level.INFO;
    }

    private static boolean isDocumentation(String path) {
        return path.equals("/swagger-ui.html") || path.startsWith("/swagger-ui/")
                || path.equals("/v3/api-docs") || path.startsWith("/v3/api-docs/")
                || path.equals("/v3/api-docs.yaml") || path.equals("/favicon.ico");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        try (var scope = new Correlation(request.getHeader(Correlation.HEADER))) {
            response.setHeader(Correlation.HEADER, Correlation.current());
            long start = System.nanoTime();
            boolean completed = false;
            try {
                chain.doFilter(request, response);
                completed = true;
            } finally {
                // Only route templates, never raw URLs, query strings, headers or payloads.
                Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
                String route = pattern == null ? "unmatched" : pattern.toString();
                int status = completed ? response.getStatus() : 500;
                long duration = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
                log.atLevel(levelFor(request, status))
                        .addKeyValue("operation", "http.request")
                        .addKeyValue("method", request.getMethod())
                        .addKeyValue("route", route)
                        .addKeyValue("status_code", status)
                        .addKeyValue("duration_ms", duration)
                        .log("HTTP {} {} | status={} | duration={}ms | correlationId={}",
                                request.getMethod(), route, status, duration, Correlation.current());
            }
        }
    }
}
