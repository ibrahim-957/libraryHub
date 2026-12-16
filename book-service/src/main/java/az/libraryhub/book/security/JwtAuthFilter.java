package az.libraryhub.book.security;

import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthFilter extends OncePerRequestFilter {
    private final SecurityErrorHandler securityErrors;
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
                securityErrors.forbidden(response, "Account is deactivated");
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
            log.atWarn().addKeyValue("operation", "redis.denylist.failure")
                    .addKeyValue("error_type", ex.getClass().getSimpleName())
                    .log("Redis lookup failed, allowing verified JWT");
        }
        return 0;
    }

    private String resolveToken(HttpServletRequest request) {
        String bearerToken = request.getHeader("Authorization");
        if (StringUtils.hasText(bearerToken) && bearerToken.startsWith("Bearer ")) {
            return bearerToken.substring(7);
        }
        return null;
    }
}
