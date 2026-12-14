package az.libraryhub.user.repository

import az.libraryhub.user.entity.*
import az.libraryhub.user.model.enums.RestrictionAction
import az.libraryhub.user.model.enums.Role
import org.hibernate.Hibernate
import org.springframework.boot.WebApplicationType
import org.springframework.boot.autoconfigure.EnableAutoConfiguration
import org.springframework.boot.builder.SpringApplicationBuilder
import org.springframework.boot.persistence.autoconfigure.EntityScan
import org.springframework.context.annotation.Configuration
import org.springframework.data.domain.PageRequest
import org.springframework.data.jpa.repository.config.EnableJpaRepositories
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import spock.lang.Requires
import spock.lang.Specification
import spock.util.concurrent.PollingConditions

import java.time.Instant
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

// Run via test-auth-persistence.sh against a disposable PostgreSQL 16 container.
@Requires({ System.getenv('AUTH_TEST_PORT') })
class AuthPersistenceSpec extends Specification {
    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = User)
    @EnableJpaRepositories(basePackageClasses = UserRepository)
    static class DatabaseConfig {}

    def context = new SpringApplicationBuilder(DatabaseConfig)
            .web(WebApplicationType.NONE)
            .run('--spring.config.name=auth-persistence-test',
                    '--spring.cloud.vault.enabled=false',
                    '--spring.datasource.url=jdbc:postgresql://127.0.0.1:' + System.getenv('AUTH_TEST_PORT') + '/postgres',
                    '--spring.datasource.username=postgres',
                    '--spring.datasource.password=' + System.getenv('POSTGRES_PASSWORD'),
                    '--spring.liquibase.change-log=classpath:/db/changelog/db.changelog-master.yaml',
                    '--spring.jpa.hibernate.ddl-auto=validate')
    def tx = new TransactionTemplate(context.getBean(PlatformTransactionManager))
    def users = context.getBean(UserRepository)
    def sessions = context.getBean(UserSessionRepository)
    def tokens = context.getBean(RefreshTokenRepository)
    def history = context.getBean(AccountRestrictionHistoryRepository)
    def jdbc = context.getBean(JdbcTemplate)
    def now = Instant.parse('2026-12-14T12:00:00Z')
    def expiry = now.plusSeconds(3600)

    def cleanup() {
        context.close()
    }

    def "session ownership, account restrictions and history survive a database round trip"() {
        given:
        def admin = users.save(new User(username: 'admin', email: 'admin@test', password: 'test', role: Role.ADMIN))
        def owner = users.save(new User(username: 'reader', email: 'reader@test', password: 'test',
                bannedBy: admin, bannedAt: now, suspendedUntil: expiry, banReason: 'test'))
        def session = sessions.save(new UserSession(user: owner, createdAt: now, lastUsedAt: now,
                expiresAt: expiry, ipAddress: InetAddress.getByName('::1')))
        tx.execute {
            history.save(AccountRestrictionHistory.builder().user(owner).admin(admin)
                    .createdAt(now).action(RestrictionAction.SUSPEND).reason('test').suspendedUntil(expiry).build())
        }

        expect:
        users.findById(owner.id).get().suspendedUntil == expiry
        history.findByUserIdOrderByCreatedAtDescIdDesc(owner.id, PageRequest.of(0, 10)).content*.admin*.id == [admin.id]
        sessions.findByIdAndUserId(session.id, admin.id).empty
        !Hibernate.isInitialized(sessions.findById(session.id).get().user)
        sessions.findById(session.id).get().ipAddress == session.ipAddress
        sessions.findByUserIdAndRevokedAtIsNullAndExpiresAtAfterOrderByLastUsedAtDesc(owner.id, expiry).empty
        tx.execute { sessions.findForUpdateByIdAndUserId(session.id, owner.id).present }
    }

    def "a concurrent refresh waits for rotation and sees the consumed token"() {
        given:
        def owner = users.save(new User(username: 'mobile', email: 'mobile@test', password: 'test'))
        def session = sessions.save(new UserSession(user: owner, createdAt: now, lastUsedAt: now, expiresAt: expiry))
        def hash = 'a' * 64
        tokens.save(new RefreshToken(session: session, tokenHash: hash, createdAt: now, expiresAt: expiry))
        CompletableFuture waiter
        def used = now.plusSeconds(60)

        when:
        def successor = tx.execute {
            def original = tokens.findByTokenHash(hash).get()
            def pid = jdbc.queryForObject('select pg_backend_pid()', Integer)
            waiter = CompletableFuture.supplyAsync {
                tx.execute { tokens.findByTokenHash(hash).get() }
            }
            new PollingConditions(timeout: 5).eventually {
                assert jdbc.queryForObject('select exists(select 1 from pg_stat_activity where ? = any(pg_blocking_pids(pid)))', Boolean, pid)
            }
            original.usedAt = used
            tokens.flush()
            original.replacedBy = tokens.save(new RefreshToken(session: session, tokenHash: 'b' * 64,
                    createdAt: used, expiresAt: expiry))
            original.replacedBy.id
        }
        def observed = waiter.get(5, TimeUnit.SECONDS)

        then:
        observed.usedAt == used
        observed.replacedBy.id == successor
    }
}
