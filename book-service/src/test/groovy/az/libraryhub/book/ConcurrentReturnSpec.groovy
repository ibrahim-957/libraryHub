package az.libraryhub.book

import az.libraryhub.book.config.RedisConfig
import az.libraryhub.book.config.properties.BookCacheProperties
import az.libraryhub.book.config.properties.BorrowingProperties
import az.libraryhub.book.config.properties.MessagingProperties
import az.libraryhub.book.config.properties.OutboxProperties
import az.libraryhub.book.entity.Book
import az.libraryhub.book.exception.InvalidBookInventoryException
import az.libraryhub.book.exception.NotFoundException
import az.libraryhub.book.mapper.BookMapper
import az.libraryhub.book.mapper.BorrowMapper
import az.libraryhub.book.mapper.CategoryMapper
import az.libraryhub.book.messaging.BorrowEventProducer
import az.libraryhub.book.messaging.OutboxPublisher
import az.libraryhub.book.model.enums.BorrowStatus
import az.libraryhub.book.model.request.BorrowRequest
import az.libraryhub.book.model.request.UpdateBookRequest
import az.libraryhub.book.model.request.UpdateCategoryRequest
import az.libraryhub.book.repository.BookRepository
import az.libraryhub.book.service.BookService
import az.libraryhub.book.service.BorrowService
import az.libraryhub.book.service.CategoryService
import az.libraryhub.book.service.impl.BookServiceImpl
import az.libraryhub.book.service.impl.BorrowServiceImpl
import az.libraryhub.book.service.impl.CategoryServiceImpl
import org.mapstruct.factory.Mappers
import org.springframework.amqp.rabbit.connection.CorrelationData
import org.springframework.amqp.rabbit.core.RabbitTemplate
import org.springframework.boot.WebApplicationType
import org.springframework.boot.autoconfigure.EnableAutoConfiguration
import org.springframework.boot.builder.SpringApplicationBuilder
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.persistence.autoconfigure.EntityScan
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Import
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.data.domain.PageRequest
import org.springframework.data.jpa.repository.config.EnableJpaRepositories
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import spock.lang.Requires
import spock.lang.Shared
import spock.lang.Specification
import spock.util.concurrent.PollingConditions
import tools.jackson.databind.ObjectMapper

import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit

@Requires({ System.getenv('RETURN_TEST_PORT') && System.getenv('CACHE_TEST_PORT') })
class ConcurrentReturnSpec extends Specification {
    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EnableConfigurationProperties([BookCacheProperties, BorrowingProperties, MessagingProperties, OutboxProperties])
    @EntityScan(basePackageClasses = Book)
    @EnableJpaRepositories(basePackageClasses = BookRepository)
    @Import([BorrowServiceImpl, BookServiceImpl, CategoryServiceImpl, RedisConfig, BorrowEventProducer])
    static class DatabaseConfig {
        @Bean
        BookMapper bookMapper() { Mappers.getMapper(BookMapper) }

        @Bean
        BorrowMapper borrowMapper() { Mappers.getMapper(BorrowMapper) }

        @Bean
        CategoryMapper categoryMapper() { Mappers.getMapper(CategoryMapper) }
    }

    private static def returnAs(BorrowService service, Long userId, boolean admin = false) {
        def roles = admin ? org.springframework.security.core.authority.AuthorityUtils.createAuthorityList('ROLE_ADMIN') : []
        SecurityContextHolder.context.authentication = new UsernamePasswordAuthenticationToken(userId, null, roles)
        try {
            return service.returnBook(1L)
        } finally {
            SecurityContextHolder.clearContext()
        }
    }

    @Shared
    def context

    def setupSpec() {
        context = startContext(System.getenv('CACHE_TEST_PORT'))
    }

    private static def startContext(String redisPort) {
        new SpringApplicationBuilder(DatabaseConfig)
                .web(WebApplicationType.NONE)
                .properties(['spring.datasource.password': System.getenv('POSTGRES_PASSWORD')])
                .run('--spring.config.name=return-test', '--spring.cloud.vault.enabled=false',
                        '--spring.datasource.url=jdbc:postgresql://127.0.0.1:' + System.getenv('RETURN_TEST_PORT') + '/postgres',
                        '--spring.data.redis.host=127.0.0.1', '--spring.data.redis.port=' + redisPort,
                        '--spring.data.redis.timeout=1s', '--spring.data.redis.connect-timeout=1s',
                        '--spring.datasource.username=postgres',
                        '--app.messaging.exchange=test', '--app.messaging.routing-keys.borrowed=created',
                        '--app.messaging.routing-keys.returned=returned', '--app.borrowing.duration-days=14',
                        '--spring.cache.redis.time-to-live=10m', '--app.outbox.max-attempts=5',
                        '--app.outbox.batch-size=20', '--app.outbox.confirmation-timeout=5s',
                        '--app.outbox.initial-retry-delay=5s', '--app.outbox.retention-days=7',
                        '--app.outbox.poll-delay=1s',
                        '--spring.liquibase.change-log=classpath:/db/changelog/db.changelog-master.yaml',
                        '--spring.jpa.hibernate.ddl-auto=validate')
    }

    def cleanupSpec() {
        context?.close()
    }

    def "overlapping returns of one overdue loan restore one copy and publish one event"() {
        given:
        def jdbc = context.getBean(JdbcTemplate)
        def service = context.getBean(BorrowService)
        def tx = new TransactionTemplate(context.getBean(PlatformTransactionManager))
        jdbc.execute("INSERT INTO categories(name) VALUES ('History')")
        jdbc.execute("""INSERT INTO books(title,author,isbn,category_id,total_copies,available_copies)
                        VALUES ('Test','Author','123',1,1,0)""")
        jdbc.execute("""INSERT INTO borrows(book_id,user_id,due_date,status)
                        VALUES (1,42,current_date-1,'OVERDUE')""")
        CompletableFuture retry

        when: "the first caller holds its transaction open until PostgreSQL confirms contention"
        def first = tx.execute {
            def pid = jdbc.queryForObject('select pg_backend_pid()', Integer)
            def result = returnAs(service, 99L, true)
            retry = CompletableFuture.supplyAsync { returnAs(service, 42L) }
            new PollingConditions(timeout: 5).eventually {
                assert jdbc.queryForObject('select exists(select 1 from pg_stat_activity where ? = any(pg_blocking_pids(pid)))', Boolean, pid)
            }
            result
        }

        then:
        first.status == BorrowStatus.RETURNED
        first.returnedAt != null
        first.userId == 42L
        first.returnedBy == 99L
        jdbc.queryForObject('select returned_by from borrows where id=1', Long) == 99L
        retry.get(10, TimeUnit.SECONDS) == first
        jdbc.queryForObject('select available_copies from books where id=1', Integer) == 1
        jdbc.queryForObject("select count(*) from borrow_outbox where borrow_id=1 and event_type='RETURNED'", Integer) == 1

        when: "another user tries the same return"
        returnAs(service, 43L)

        then:
        thrown(NotFoundException)

        when: "a separate writer tries to exceed the stock limit"
        jdbc.update('update books set available_copies=2 where id=1')

        then:
        def error = thrown(DataIntegrityViolationException)
        error.mostSpecificCause.message.contains('chk_books_inventory')
    }

    def "inventory update waits for a borrow and counts active plus overdue loans only"() {
        given:
        def jdbc = context.getBean(JdbcTemplate)
        def books = context.getBean(BookService)
        def loans = context.getBean(BorrowService)
        def tx = new TransactionTemplate(context.getBean(PlatformTransactionManager))
        jdbc.execute("INSERT INTO categories(id,name) VALUES (101,'Art')")
        jdbc.execute("""INSERT INTO books(id,title,author,isbn,category_id,total_copies,available_copies)
                        VALUES (101,'Art','Author','456',101,4,3)""")
        jdbc.execute("""INSERT INTO borrows(id,book_id,user_id,due_date,status) VALUES
                        (101,101,1,current_date-1,'OVERDUE'), (102,101,2,current_date,'RETURNED')""")
        CompletableFuture update

        when:
        tx.execute {
            def pid = jdbc.queryForObject('select pg_backend_pid()', Integer)
            SecurityContextHolder.context.authentication = new UsernamePasswordAuthenticationToken(3L, null, [])
            try {
                loans.borrowBook(new BorrowRequest(101L))
            } finally {
                SecurityContextHolder.clearContext()
            }
            update = CompletableFuture.supplyAsync {
                books.update(101L, new UpdateBookRequest(totalCopies: 1))
            }
            new PollingConditions(timeout: 5).eventually {
                assert jdbc.queryForObject('select exists(select 1 from pg_stat_activity where ? = any(pg_blocking_pids(pid)))', Boolean, pid)
            }
        }
        update.get(10, TimeUnit.SECONDS)

        then:
        def failure = thrown(ExecutionException)
        failure.cause instanceof InvalidBookInventoryException
        jdbc.queryForObject('select total_copies from books where id=101', Integer) == 4
        jdbc.queryForObject('select available_copies from books where id=101', Integer) == 2

        when: "the new total exactly covers both outstanding loans"
        def response = books.update(101L, new UpdateBookRequest(totalCopies: 2))

        then:
        response.totalCopies == 2
        response.availableCopies == 0
        jdbc.queryForObject('select available_copies from books where id=101', Integer) == 0
    }

    def "delete waits for a loan, blocks until return and keeps history visible"() {
        given:
        def jdbc = context.getBean(JdbcTemplate)
        def books = context.getBean(BookService)
        def loans = context.getBean(BorrowService)
        def tx = new TransactionTemplate(context.getBean(PlatformTransactionManager))
        def page = PageRequest.of(0, 20)
        jdbc.execute("INSERT INTO categories(id,name) VALUES (201,'Poetry')")
        jdbc.execute("""INSERT INTO books(id,title,author,isbn,category_id,total_copies,available_copies)
                        VALUES (201,'Sonnet','Bard','789',201,2,2)""")
        SecurityContextHolder.context.authentication = new UsernamePasswordAuthenticationToken(55L, null, [])
        CompletableFuture deletion

        when:
        def loan = tx.execute {
            def pid = jdbc.queryForObject('select pg_backend_pid()', Integer)
            def result = loans.borrowBook(new BorrowRequest(201L))
            deletion = CompletableFuture.runAsync { books.delete(201L) }
            new PollingConditions(timeout: 5).eventually {
                assert jdbc.queryForObject('select exists(select 1 from pg_stat_activity where ? = any(pg_blocking_pids(pid)))', Boolean, pid)
            }
            result
        }
        deletion.get(10, TimeUnit.SECONDS)

        then:
        def failure = thrown(ExecutionException)
        failure.cause instanceof InvalidBookInventoryException
        books.getById(201L).id == 201L

        when:
        jdbc.update("update borrows set status='OVERDUE' where book_id=201")
        books.delete(201L)

        then:
        thrown(InvalidBookInventoryException)

        when:
        def returned = loans.returnBook(loan.id)
        books.delete(201L)

        then:
        !books.getAll(page).content*.id.contains(201L)
        books.search('Sonnet', page).content.empty
        books.search('Bard', page).content.empty
        books.getByCategory(201L, page).content.empty
        loans.getMyBorrows(page).content == [returned]
        loans.getById(loan.id) == returned
        loans.returnBook(loan.id) == returned

        when:
        books.getById(201L)

        then:
        thrown(NotFoundException)

        when:
        loans.borrowBook(new BorrowRequest(201L))

        then:
        thrown(NotFoundException)

        cleanup:
        SecurityContextHolder.clearContext()
    }

    def "inventory eviction follows commit and category renames clear only book entries"() {
        given:
        def jdbc = context.getBean(JdbcTemplate)
        def books = context.getBean(BookService)
        def loans = context.getBean(BorrowService)
        def categories = context.getBean(CategoryService)
        def redis = context.getBean(StringRedisTemplate)
        def tx = new TransactionTemplate(context.getBean(PlatformTransactionManager))
        jdbc.execute("INSERT INTO categories(id,name) VALUES (301,'Computing'),(302,'Travel')")
        jdbc.execute("""INSERT INTO books(id,title,author,isbn,category_id,total_copies,available_copies)
                        VALUES (301,'Java','Writer','901',301,2,2),(302,'Guide','Writer','902',302,1,1)""")
        SecurityContextHolder.context.authentication = new UsernamePasswordAuthenticationToken(72L, null, [])
        redis.opsForValue().set('auth:revoked:test', '1')
        redis.opsForValue().set('denylist:user:123', '1')

        expect:
        books.getById(301L).availableCopies == 2
        books.getById(302L).availableCopies == 1
        redis.hasKey('books::301')
        redis.hasKey('books::302')

        when:
        tx.execute { status ->
            books.update(301L, new UpdateBookRequest(totalCopies: 9))
            status.setRollbackOnly()
        }

        then:
        redis.hasKey('books::301')
        books.getById(301L).availableCopies == 2

        when:
        def loan = tx.execute {
            def result = loans.borrowBook(new BorrowRequest(301L))
            assert redis.hasKey('books::301')
            result
        }

        then:
        !redis.hasKey('books::301')
        redis.hasKey('books::302')
        books.getById(301L).availableCopies == 1

        when:
        assert loans.returnBook(loan.id).bookId == 301L

        then:
        !redis.hasKey('books::301')
        redis.hasKey('books::302')
        books.getById(301L).availableCopies == 2

        when:
        categories.update(301L, new UpdateCategoryRequest(description: 'Technical books'))

        then:
        redis.hasKey('books::301')

        when:
        categories.update(301L, new UpdateCategoryRequest(name: 'Programming'))

        then:
        !redis.hasKey('books::301')
        !redis.hasKey('books::302')
        redis.hasKey('auth:revoked:test')
        redis.hasKey('denylist:user:123')
        books.getById(301L).categoryName == 'Programming'

        cleanup:
        SecurityContextHolder.clearContext()
    }

    def "unreachable Redis does not prevent reading and updating PostgreSQL books"() {
        given:
        def offline = startContext('1')
        def jdbc = offline.getBean(JdbcTemplate)
        def books = offline.getBean(BookService)
        jdbc.execute("INSERT INTO categories(id,name) VALUES (401,'Science')")
        jdbc.execute("""INSERT INTO books(id,title,author,isbn,category_id,total_copies,available_copies)
                        VALUES (401,'Physics','Writer','903',401,2,2)""")

        expect:
        books.getById(401L).availableCopies == 2
        books.update(401L, new UpdateBookRequest(totalCopies: 4)).availableCopies == 4
        books.getById(401L).availableCopies == 4

        cleanup:
        offline?.close()
    }

    def "loan and event roll back together and a committed loan stores its original timestamp"() {
        given:
        def jdbc = context.getBean(JdbcTemplate)
        def loans = context.getBean(BorrowService)
        def tx = new TransactionTemplate(context.getBean(PlatformTransactionManager))
        jdbc.execute("INSERT INTO categories(id,name) VALUES (601,'Outbox')")
        jdbc.execute("""INSERT INTO books(id,title,author,isbn,category_id,total_copies,available_copies)
                        VALUES (601,'Test','Writer','9601',601,1,1)""")
        SecurityContextHolder.context.authentication = new UsernamePasswordAuthenticationToken(61L, null, [])
        def count = "select count(*) from borrow_outbox where payload->>'bookId'='601'"

        when:
        tx.execute { status ->
            loans.borrowBook(new BorrowRequest(601L))
            assert jdbc.queryForObject(count, Integer) == 1
            status.setRollbackOnly()
        }

        then:
        jdbc.queryForObject(count, Integer) == 0
        jdbc.queryForObject('select count(*) from borrows where book_id=601', Integer) == 0
        jdbc.queryForObject('select available_copies from books where id=601', Integer) == 1

        when:
        def loan = loans.borrowBook(new BorrowRequest(601L))
        loans.returnBook(loan.id)

        then:
        jdbc.queryForObject(count, Integer) == 2
        jdbc.queryForObject("""select count(*) from borrow_outbox where borrow_id=? and status='PENDING'
                and payload->>'borrowedAt' is not null""", Integer, loan.id) == 2

        cleanup:
        SecurityContextHolder.clearContext()
    }

    def "exhausted deliveries survive retention and a manual retry publishes the same event"() {
        given:
        def jdbc = context.getBean(JdbcTemplate)
        def tx = new TransactionTemplate(context.getBean(PlatformTransactionManager))
        def rabbit = Mock(RabbitTemplate)
        def publisher = new OutboxPublisher(jdbc, tx, rabbit, context.getBean(ObjectMapper),
                context.getBean(MessagingProperties), context.getBean(OutboxProperties))
        def id = UUID.randomUUID()
        jdbc.execute("INSERT INTO categories(id,name) VALUES (701,'Delivery')")
        jdbc.execute("""INSERT INTO books(id,title,author,isbn,category_id,total_copies,available_copies)
                        VALUES (701,'Events','Writer','9701',701,1,0)""")
        jdbc.execute("INSERT INTO borrows(id,book_id,user_id,due_date) VALUES (701,701,71,current_date)")
        jdbc.update("""INSERT INTO borrow_outbox(id,borrow_id,event_type,payload,correlation_id,created_at,next_attempt_at)
                VALUES (?,701,'BORROWED','{"eventType":"BORROWED","borrowId":701}','test',now()-interval '9 days',now()-interval '1 day')""", id)
        // Keep the other test fixtures outside this worker's polling window.
        jdbc.update("UPDATE borrow_outbox SET next_attempt_at=now()+interval '1 day' WHERE id<>?", id)

        when:
        5.times {
            jdbc.update('UPDATE borrow_outbox SET next_attempt_at=now() WHERE id=?', id)
            publisher.publishPending()
        }
        publisher.cleanPublished()

        then:
        5 * rabbit.convertAndSend(_, _, _, _, _) >> { args ->
            args.last().future.complete(new CorrelationData.Confirm(false, 'nack'))
            null
        }
        jdbc.queryForObject("SELECT attempts FROM borrow_outbox WHERE id=? AND status='FAILED'", Integer, id) == 5

        when:
        jdbc.update("""UPDATE borrow_outbox SET status='PENDING', attempts=0, next_attempt_at=now(), last_error=NULL
                       WHERE id=? AND status='FAILED'""", id)
        publisher.publishPending()
        publisher.cleanPublished()

        then:
        1 * rabbit.convertAndSend(_, _, _, _, _) >> { args ->
            args.last().future.complete(new CorrelationData.Confirm(true, null))
            null
        }
        jdbc.queryForObject("SELECT status FROM borrow_outbox WHERE id=?", String, id) == 'PUBLISHED'

        when:
        jdbc.update("UPDATE borrow_outbox SET published_at=now()-interval '8 days' WHERE id=?", id)
        publisher.cleanPublished()

        then:
        jdbc.queryForObject("SELECT count(*) FROM borrow_outbox WHERE id=?", Integer, id) == 0
    }

    def "full pages count matching records and loan details include the book"() {
        given:
        def jdbc = context.getBean(JdbcTemplate)
        def books = context.getBean(BookService)
        def loans = context.getBean(BorrowService)
        def page = PageRequest.of(0, 1)
        jdbc.execute("INSERT INTO categories(id,name) VALUES (801,'Pagination')")
        jdbc.execute("""INSERT INTO books(id,title,author,isbn,category_id,total_copies,available_copies)
                        VALUES (801,'PageTest One','Writer','801',801,1,0),
                               (802,'PageTest Two','Writer','802',801,1,0)""")
        jdbc.execute("""INSERT INTO borrows(id,book_id,user_id,due_date,status)
                        VALUES (801,801,81,current_date-1,'OVERDUE'),(802,802,81,current_date-1,'OVERDUE')""")
        SecurityContextHolder.context.authentication = new UsernamePasswordAuthenticationToken(81L, null, [])

        expect:
        books.getAll(page).totalElements == jdbc.queryForObject('select count(*) from books where is_active', Long)
        books.search('PageTest', page).totalElements == 2
        books.getByCategory(801L, page).totalElements == 2
        loans.getMyBorrows(page).totalElements == 2
        loans.getAllOverdue(page).totalElements == jdbc.queryForObject("select count(*) from borrows where status='OVERDUE'", Long)
        loans.getById(801L).bookTitle == 'PageTest One'

        cleanup:
        SecurityContextHolder.clearContext()
    }
}
