package az.libraryhub.user.security;

import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

@Component
@RequiredArgsConstructor
@Slf4j
public class Revocations {
    private static final String TOKEN = "auth:revoked:";
    private final StringRedisTemplate redis;
    private final JwtProperties jwt;

    public boolean isRevoked(String id) {
        try {
            return Boolean.TRUE.equals(redis.hasKey(TOKEN + id));
        } catch (DataAccessException ex) {
            log.warn("Redis revocation lookup failed, allowing verified JWT: {}", ex.getClass().getSimpleName());
            return false;
        }
    }

    public void logout(Claims claims) {
        Duration remaining = Duration.between(Instant.now(), claims.getExpiration().toInstant());
        if (remaining.toMillis() > 0) {
            write(TOKEN + claims.getId(), remaining);
        }
    }

    public void deactivate(Long userId) {
        write("denylist:user:" + userId, Duration.ofMillis(jwt.getExpiration()));
    }

    private void write(String key, Duration ttl) {
        try {
            redis.opsForValue().set(key, "1", ttl);
        } catch (DataAccessException ex) {
            throw new Unavailable(ex);
        }
    }

    public static class Unavailable extends RuntimeException {
        Unavailable(Throwable cause) {
            super("Unable to record revocation. Please retry.", cause);
        }
    }
}
