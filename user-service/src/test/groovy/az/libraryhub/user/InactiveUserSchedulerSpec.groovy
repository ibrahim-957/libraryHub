package az.libraryhub.user

import az.libraryhub.user.config.properties.InactiveUserProperties
import az.libraryhub.user.repository.UserRepository
import az.libraryhub.user.scheduler.InactiveUserScheduler
import spock.lang.Specification

import java.time.LocalDateTime

class InactiveUserSchedulerSpec extends Specification {
    def "inactive user check honors configured days using local time"() {
        given:
        def users = Mock(UserRepository)
        def scheduler = new InactiveUserScheduler(users, new InactiveUserProperties(30))
        def earliest = LocalDateTime.now().minusDays(30)

        when:
        scheduler.logInactiveUser()

        then:
        1 * users.countInactiveUsersSince({ cutoff ->
            assert cutoff >= earliest
            assert cutoff <= LocalDateTime.now().minusDays(30)
        }) >> 1L
    }
}
