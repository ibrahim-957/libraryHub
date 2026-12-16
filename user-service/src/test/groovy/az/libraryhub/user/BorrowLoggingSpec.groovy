package az.libraryhub.user

import az.libraryhub.user.messaging.BorrowEventConsumer
import az.libraryhub.user.messaging.dto.BorrowEvent
import ch.qos.logback.classic.Logger
import ch.qos.logback.core.read.ListAppender
import org.slf4j.LoggerFactory
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.TransactionSystemException
import org.springframework.transaction.support.SimpleTransactionStatus
import org.springframework.transaction.support.TransactionTemplate
import spock.lang.Specification

import java.time.LocalDateTime

class BorrowLoggingSpec extends Specification {
    Logger logger = LoggerFactory.getLogger(BorrowEventConsumer)
    def capture = new ListAppender()
    def manager = Mock(PlatformTransactionManager)
    def jdbc = Stub(JdbcTemplate)
    def consumer = new BorrowEventConsumer(jdbc, new TransactionTemplate(manager))
    def event = new BorrowEvent(borrowId: 7L, eventType: 'BORROWED', timestamp: LocalDateTime.now())
    def id = UUID.randomUUID().toString()

    def setup() {
        capture.start()
        logger.addAppender(capture)
        manager.getTransaction(_) >> new SimpleTransactionStatus()
        jdbc.update(_, _ as Object[]) >> 1
    }

    def cleanup() {
        logger.detachAppender(capture)
        capture.stop()
    }

    def operations() {
        capture.list.collect { it.keyValuePairs.find { pair -> pair.key == 'operation' }.value }
    }

    def "receipt is visible before commit and success only afterwards"() {
        when:
        consumer.handleBorrowEvent(event, id, 'request-1')

        then:
        1 * manager.commit(_) >> { assert operations() == ['borrow.event.received'] }
        operations() == ['borrow.event.received', 'borrow.event.committed']
        capture.list.every { it.keyValuePairs.find { pair -> pair.key == 'event_id' }.value == id }
    }

    def "commit failure propagates without logging successful processing or raw details"() {
        when:
        consumer.handleBorrowEvent(event, 'sensitive', 'request-2')

        then:
        1 * manager.commit(_) >> { throw new TransactionSystemException('sensitive') }
        thrown(TransactionSystemException)
        operations() == ['borrow.event.received', 'borrow.event.failed']
        capture.list.every { !it.formattedMessage.contains('sensitive') && !it.keyValuePairs.toString().contains('sensitive') }
    }
}
