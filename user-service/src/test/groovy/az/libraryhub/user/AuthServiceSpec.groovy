package az.libraryhub.user

import az.libraryhub.user.entity.User
import az.libraryhub.user.model.request.LoginRequest
import az.libraryhub.user.repository.UserRepository
import az.libraryhub.user.security.CustomUserDetails
import az.libraryhub.user.security.JwtTokenProvider
import az.libraryhub.user.security.Revocations
import az.libraryhub.user.service.impl.AuthServiceImpl
import io.jsonwebtoken.Claims
import org.springframework.security.authentication.AuthenticationManager
import org.springframework.security.authentication.BadCredentialsException
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import spock.lang.Specification

import java.time.LocalDateTime

class AuthServiceSpec extends Specification {
    def users = Mock(UserRepository)
    def authentication = Mock(AuthenticationManager)
    def tokens = Mock(JwtTokenProvider)
    def revocations = Mock(Revocations)
    def auth = new AuthServiceImpl(users, null, null, authentication, tokens, revocations)
    def details = new CustomUserDetails(new User(id: 42L, username: 'reader'))
    def request = new LoginRequest('reader', 'test-input')

    def setup() {
        authentication.authenticate(_) >> new UsernamePasswordAuthenticationToken(details, null, [])
    }

    def "login records activity by authenticated ID without reloading the user"() {
        when:
        def result = auth.login(request)

        then:
        1 * users.updateLastLoginAt(42L, _ as LocalDateTime) >> 1
        0 * users._
        1 * tokens.generateToken(details) >> 'test-token'
        result.accessToken == 'test-token'
    }

    def "no token is issued if the active account disappeared during login"() {
        when:
        auth.login(request)

        then:
        1 * users.updateLastLoginAt(42L, _ as LocalDateTime) >> 0
        thrown(BadCredentialsException)
        0 * tokens._
    }

    def "logout delegates the verified claims to Redis revocation"() {
        given:
        def claims = Stub(Claims)

        when:
        auth.logout(claims)

        then:
        1 * revocations.logout(claims)
        0 * users._
    }
}
