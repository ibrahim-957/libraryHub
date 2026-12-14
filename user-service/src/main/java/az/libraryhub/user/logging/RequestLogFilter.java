package az.libraryhub.user.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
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
                Object route = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
                int status = completed ? response.getStatus() : 500;
                var record = status >= 500 ? log.atError() : status >= 400 ? log.atWarn() : log.atInfo();
                record.addKeyValue("operation", "http.request")
                        .addKeyValue("method", request.getMethod())
                        .addKeyValue("route", route == null ? "unmatched" : route.toString())
                        .addKeyValue("status_code", status)
                        .addKeyValue("duration_ms", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start))
                        .log("HTTP request completed");
            }
        }
    }
}
