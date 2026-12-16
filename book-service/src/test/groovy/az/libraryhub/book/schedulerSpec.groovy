package az.libraryhub.book

import az.libraryhub.book.repository.BorrowRepository
import az.libraryhub.book.scheduler.OverdueBorrowScheduler
import spock.lang.Specification
import spock.lang.Subject

import java.time.LocalDate

class SchedulerSpec extends Specification {
    BorrowRepository borrowRepository = Mock()

    @Subject
    OverdueBorrowScheduler scheduler = new OverdueBorrowScheduler(borrowRepository)

    def "should mark overdue borrows"() {
        given:
        borrowRepository.markOverDueBorrows(_ as LocalDate) >> 3

        when:
        scheduler.markOverdueBorrowed()

        then:
        1 * borrowRepository.markOverDueBorrows(_ as LocalDate)
    }

    def "should handle zero overdue borrows without error"() {
        given:
        borrowRepository.markOverDueBorrows(_ as LocalDate) >> 0

        when:
        scheduler.markOverdueBorrowed()

        then:
        noExceptionThrown()
    }

    def "startup checks overdue loans without waiting for the first cron trigger"() {
        when:
        scheduler.catchUpOnStartup()

        then:
        1 * borrowRepository.markOverDueBorrows(LocalDate.now()) >> 2
    }

    def "startup failure does not block a subsequent overdue check"() {
        when:
        scheduler.catchUpOnStartup()

        then:
        1 * borrowRepository.markOverDueBorrows(_) >> { throw new IllegalStateException('offline') }
        noExceptionThrown()

        when:
        scheduler.markOverdueBorrowed()

        then:
        1 * borrowRepository.markOverDueBorrows(_) >> 1
    }
}
