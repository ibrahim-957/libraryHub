package az.libraryhub.user

import az.libraryhub.user.entity.User
import az.libraryhub.user.mapper.UserMapper
import az.libraryhub.user.model.enums.Role
import az.libraryhub.user.model.request.RegisterRequest
import az.libraryhub.user.model.response.UserResponse
import az.libraryhub.user.repository.BorrowHistoryRepository
import az.libraryhub.user.repository.UserRepository
import az.libraryhub.user.security.JwtTokenProvider
import az.libraryhub.user.service.impl.AuthServiceImpl
import az.libraryhub.user.service.impl.UserServiceImpl
import org.springframework.security.authentication.AuthenticationManager
import org.springframework.security.crypto.password.PasswordEncoder
import spock.lang.Specification
import spock.lang.Subject

class UserServiceSpec extends Specification {
    UserRepository userRepository = Mock()
    BorrowHistoryRepository borrowHistoryRepository = Mock()
    UserMapper userMapper = Mock()
    PasswordEncoder passwordEncoder = Mock()
    AuthenticationManager authenticationManager = Mock()
    JwtTokenProvider jwtTokenProvider = Mock()

    @Subject
    AuthServiceImpl authService = new AuthServiceImpl(
            userRepository, userMapper, passwordEncoder, authenticationManager, jwtTokenProvider
    )

    @Subject
    UserServiceImpl userService = new UserServiceImpl(
            userRepository, borrowHistoryRepository, userMapper
    )

    def "should register a new user successfully"() {
        given: "a valid register request"
        def request = new RegisterRequest("Salam", "yok@gmail.com", "123456789", "Salam 1")

        def userEntity = User.builder()
        .id(1L)
        .username("Salam")
        .email("yok@gmail.com")
        .password("123456789")
        .fullName("Salam 1")
        .role(Role.USER)
        .active(true)
        .build()

        def expectedResponse = UserResponse.builder()
        .id(1L)
        .username("Salam")
        .email("yok@gmail.com")
        .role(Role.USER)
        .build()

        and: "no duplicate username or email exists"
        userRepository.existsByUsername("Salam") >> false
        userRepository.existsByEmail("yok@gmail.com") >> false

        and: "mapper and encoder behave correctly"
        userMapper.toEntity(request) >> userEntity
        passwordEncoder.encode(_) >> "123456789"
        userRepository.save(_) >> userEntity
        userMapper.toResponse(userEntity) >> expectedResponse

        when: "register is called"
        def result = authService.register(request)

        then: "the response contains the registered user"
        result.username == "Salam"
        result.email == "yok@gmail.com"
        result.role == Role.USER
    }
}
