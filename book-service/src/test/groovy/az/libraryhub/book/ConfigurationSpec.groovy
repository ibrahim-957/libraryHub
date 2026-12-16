package az.libraryhub.book

import az.libraryhub.book.config.RedisConfig
import az.libraryhub.book.config.properties.*
import org.springframework.boot.context.properties.ConfigurationPropertiesScan
import org.springframework.boot.env.YamlPropertySourceLoader
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.context.annotation.Configuration
import org.springframework.core.io.ClassPathResource
import org.springframework.data.redis.connection.RedisConnectionFactory
import spock.lang.Specification

import java.time.Duration

class ConfigurationSpec extends Specification {
    @Configuration(proxyBeanMethods = false)
    @ConfigurationPropertiesScan(basePackageClasses = JwtProperties)
    static class Settings {}

    private final String testKey = 'test-only-' * 8
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(Settings)
            .withInitializer { context ->
                def yaml = new ClassPathResource('application.yaml')
                new YamlPropertySourceLoader().load('defaults', yaml).each {
                    context.environment.propertySources.addLast(it)
                }
            }
            .withPropertyValues('jwt.secret=' + testKey)

    def "service defaults bind and JWT settings redact their secret"() {
        expect:
        runner.run { context ->
            assert context.startupFailure == null
            def jwt = context.getBean(JwtProperties)
            assert jwt.secret() == testKey
            assert !jwt.toString().contains(testKey)
            def messaging = context.getBean(MessagingProperties)
            assert messaging.exchange() == 'library.events'
            assert messaging.routingKeys().borrowed() == 'borrow.created'
            assert messaging.routingKeys().returned() == 'borrow.returned'
            assert context.getBean(BorrowingProperties).durationDays() == 14
            assert context.getBean(BookCacheProperties).timeToLive() == Duration.ofMinutes(10)
            def outbox = context.getBean(OutboxProperties)
            assert outbox.batchSize() == 20
            assert outbox.maxAttempts() == 5
            assert outbox.confirmationTimeout() == Duration.ofSeconds(5)
            assert outbox.pollDelay() == Duration.ofSeconds(1)
            assert outbox.retryDelayMillis(3) == 20000L
        }
    }

    def "configured TTL reaches the cache manager and retry delays retain milliseconds"() {
        given:
        def connection = Mock(RedisConnectionFactory)

        expect:
        runner.withPropertyValues('spring.cache.redis.time-to-live=30m',
                'app.outbox.initial-retry-delay=250ms').run { context ->
            def manager = new RedisConfig().cacheManager(connection, context.getBean(BookCacheProperties))
            assert manager.getCache('books').targetCache.cacheConfiguration.ttlFunction.getTimeToLive('key', null) == Duration.ofMinutes(30)
            assert context.getBean(OutboxProperties).retryDelayMillis(2) == 500L
        }
    }

    def "rejects invalid setting #setting during startup"() {
        expect:
        runner.withPropertyValues(setting).run { context ->
            assert context.startupFailure != null
            assert context.startupFailure.toString().contains('Could not bind properties')
        }

        where:
        setting << [
                'app.messaging.exchange=',
                'app.messaging.routing-keys.borrowed=',
                'app.borrowing.duration-days=0',
                'app.outbox.batch-size=-1',
                'app.outbox.max-attempts=21',
                'app.outbox.confirmation-timeout=0s',
                'app.outbox.initial-retry-delay=0s',
                'app.outbox.retention-days=0',
                'app.outbox.poll-delay=0s',
                'spring.cache.redis.time-to-live=0s'
        ]
    }
}
