package az.libraryhub.book.security;

import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import org.springframework.dao.DataAccessException;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.jspecify.annotations.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthFilter extends OncePerRequestFilter {
    private final JwtTokenProvider jwtTokenProvider;
    private final StringRedisTemplate stringRedisTemplate;

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain)
            throws ServletException, IOException {
        String token = resolveToken(request);

        Claims claims = token == null ? null : jwtTokenProvider.verify(token);
        if (claims != null) {
            Long userId = claims.get("userId", Long.class);
            int denial = denialStatus(claims.getId(), userId);
            if (denial == HttpServletResponse.SC_UNAUTHORIZED) {
                filterChain.doFilter(request, response);
                return;
            }
            if (denial == HttpServletResponse.SC_FORBIDDEN) {
                writeForbidden(response, "Account is deactivated");
                return;
            }
            String role = claims.get("role", String.class);

            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(
                            userId,
                            null,
                            List.of(new SimpleGrantedAuthority("ROLE_" + role))
                    );

            SecurityContextHolder.getContext().setAuthentication(authentication);
            log.debug("JWT authenticated: userId={}, role={}", userId, role);
        }
        filterChain.doFilter(request, response);
    }

    private int denialStatus(String tokenId, Long userId) {
        try {
            List<String> flags = stringRedisTemplate.opsForValue()
                    .multiGet(List.of("auth:revoked:" + tokenId, "denylist:user:" + userId));
            if (flags != null && flags.get(0) != null) {
                return HttpServletResponse.SC_UNAUTHORIZED;
            }
            if (flags != null && flags.get(1) != null) {
                return HttpServletResponse.SC_FORBIDDEN;
            }
        } catch (DataAccessException ex) {
            log.warn("Redis unavailable during denylist check, failing open: {}", ex.getClass().getSimpleName());
        }
        return 0;
    }

    private void writeForbidden(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType("application/json");
        response.getWriter().write(String.format(
                "{\"status\":403,\"message\":\"%s\",\"timestamp\":\"%s\"}",
                message, LocalDateTime.now()));
    }

    private String resolveToken(HttpServletRequest request) {
        String bearerToken = request.getHeader("Authorization");
        if (StringUtils.hasText(bearerToken) && bearerToken.startsWith("Bearer ")) {
            return bearerToken.substring(7);
        }
        return null;
    }
}
