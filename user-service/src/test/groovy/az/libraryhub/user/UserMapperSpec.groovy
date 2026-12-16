package az.libraryhub.user

import az.libraryhub.user.mapper.UserMapper
import az.libraryhub.user.model.enums.Role
import az.libraryhub.user.model.request.RegisterRequest
import az.libraryhub.user.model.request.UpdateProfileRequest
import az.libraryhub.user.repository.UserRepository
import az.libraryhub.user.service.impl.AuthServiceImpl
import org.mapstruct.factory.Mappers
import org.springframework.security.crypto.password.PasswordEncoder
import spock.lang.Specification

class UserMapperSpec extends Specification {
    def mapper = Mappers.getMapper(UserMapper)
    def request = new RegisterRequest(username: 'reader', fullName: 'Reader',
            email: 'reader@example.org', password: 'test-input')

    def "registration mapping excludes the password"() {
        when:
        def user = mapper.toEntity(request)

        then:
        user.username == request.username
        user.fullName == request.fullName
        user.email == request.email
        user.password == null
    }

    def "registration encodes the request password before saving"() {
        given:
        def repository = Mock(UserRepository)
        def encoder = Mock(PasswordEncoder)
        def auth = new AuthServiceImpl(repository, mapper, encoder, null, null, null)

        when:
        auth.register(request)

        then:
        1 * encoder.encode(request.password) >> 'encoded-value'
        1 * repository.save({ user ->
            assert user.password == 'encoded-value'
            assert user.active
            assert user.role == Role.USER
        }) >> { args -> args[0] }
    }

    def "profile changes preserve credentials and omitted email"() {
        given:
        def user = mapper.toEntity(request)
        user.password = 'encoded-value'
        user.active = false

        when:
        mapper.updateUserFromRequest(new UpdateProfileRequest(fullName: 'New name'), user)

        then:
        user.fullName == 'New name'
        user.email == request.email
        user.password == 'encoded-value'
        !user.active
    }
}
