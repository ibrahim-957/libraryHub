package az.libraryhub.user


import az.libraryhub.user.config.properties.InactiveUserProperties
import az.libraryhub.user.config.properties.JwtProperties
import az.libraryhub.user.config.properties.MessagingProperties
import org.springframework.boot.amqp.autoconfigure.RabbitProperties
import org.springframework.boot.context.properties.ConfigurationPropertiesScan
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.env.YamlPropertySourceLoader
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.context.annotation.Configuration
import org.springframework.core.io.ClassPathResource
import spock.lang.Specification

import java.time.Duration

class ConfigurationSpec extends Specification {
    @Configuration(proxyBeanMethods = false)
    @ConfigurationPropertiesScan(basePackageClasses = JwtProperties)
    @EnableConfigurationProperties(RabbitProperties)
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
            assert jwt.expiration() == Duration.ofHours(1)
            assert messaging.queue() == 'user.borrow.queue'
            assert context.getBean(InactiveUserProperties).inactivityDays() == 90
            def retry = context.getBean(RabbitProperties).listener.simple.retry
            assert retry.maxRetries == 2
            assert retry.initialInterval == Duration.ofSeconds(1)
        }
    }

    def "JWT expiration accepts duration overrides"() {
        expect:
        runner.withPropertyValues('jwt.expiration=15m').run { context ->
            assert context.getBean(JwtProperties).expiration() == Duration.ofMinutes(15)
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
                'app.messaging.queue=',
                'app.scheduling.inactive-users.inactivity-days=0',
                'jwt.expiration=0s'
        ]
    }
}
