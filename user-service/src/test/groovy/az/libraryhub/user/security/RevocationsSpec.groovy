package az.libraryhub.user.security

import az.libraryhub.user.config.properties.JwtProperties
import az.libraryhub.user.entity.User
import org.springframework.data.redis.RedisConnectionFailureException
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.data.redis.core.ValueOperations
import spock.lang.Specification

import java.time.Duration

class RevocationsSpec extends Specification {
    def jwt = new JwtProperties('test-only-' * 8, Duration.ofHours(1))
    def provider = new JwtTokenProvider(jwt)
    def user = new CustomUserDetails(User.builder().id(42L).username('reader').build())
    def redis = Mock(StringRedisTemplate)
    def values = Mock(ValueOperations)
    def revocations = new Revocations(redis, jwt)

    def "two logins have distinct token IDs and logout tracks only the first until expiry"() {
        given:
        def first = provider.verify(provider.generateToken(user))
        def second = provider.verify(provider.generateToken(user))
        redis.opsForValue() >> values

        when:
        revocations.logout(first)

        then:
        first.getId() != second.getId()
        first.getExpiration().time - first.getIssuedAt().time == 3600000L
        1 * values.set('auth:revoked:' + first.getId(), '1', { Duration ttl -> ttl.seconds >= 3590L && ttl.seconds <= 3600L })
        0 * values._
    }

    def "failed reads allow authenticated requests but failed logout must be reported"() {
        given:
        redis.hasKey(_) >> { throw new RedisConnectionFailureException('offline') }
        redis.opsForValue() >> values
        values.set(_, _, _ as Duration) >> { throw new RedisConnectionFailureException('offline') }

        expect:
        !revocations.isRevoked('token')

        when:
        revocations.logout(provider.verify(provider.generateToken(user)))

        then:
        thrown(Revocations.Unavailable)
    }

    def "account deactivation blocks existing tokens for the configured lifetime"() {
        given:
        redis.opsForValue() >> values

        when:
        revocations.deactivate(42L)

        then:
        1 * values.set('denylist:user:42', '1', Duration.ofHours(1))
    }
}
