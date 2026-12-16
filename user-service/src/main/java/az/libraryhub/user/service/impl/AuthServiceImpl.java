package az.libraryhub.user.service.impl;

import az.libraryhub.user.exception.DuplicateEmailException;
import az.libraryhub.user.exception.DuplicateUsernameException;
import az.libraryhub.user.mapper.UserMapper;
import az.libraryhub.user.model.enums.Role;
import az.libraryhub.user.model.request.LoginRequest;
import az.libraryhub.user.model.request.RegisterRequest;
import az.libraryhub.user.model.response.AuthResponse;
import az.libraryhub.user.model.response.UserResponse;
import az.libraryhub.user.repository.UserRepository;
import az.libraryhub.user.security.CustomUserDetails;
import az.libraryhub.user.security.JwtTokenProvider;
import az.libraryhub.user.security.Revocations;
import az.libraryhub.user.service.AuthService;
import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {
    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtTokenProvider jwtTokenProvider;
    private final Revocations revocations;

    @Override
    @Transactional
    public UserResponse register(RegisterRequest request) {
        if (userRepository.existsByUsername(request.getUsername())) {
            throw new DuplicateUsernameException(request.getUsername());
        }

        if (userRepository.existsByEmail(request.getEmail())) {
            throw new DuplicateEmailException(request.getEmail());
        }
        var user = userMapper.toEntity(request);
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setActive(true);
        user.setRole(Role.USER);

        return userMapper.toResponse(userRepository.save(user));
    }

    @Override
    @Transactional
    public AuthResponse login(LoginRequest request) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.getUsername(), request.getPassword())
        );

        CustomUserDetails userDetails = (CustomUserDetails) authentication.getPrincipal();

        if (userRepository.updateLastLoginAt(userDetails.getId(), LocalDateTime.now()) != 1) {
            throw new BadCredentialsException("Account unavailable");
        }

        String token = jwtTokenProvider.generateToken(userDetails);
        return AuthResponse.builder()
                .accessToken(token)
                .tokenType("Bearer")
                .expiresIn(jwtTokenProvider.getExpirationSeconds())
                .build();
    }

    @Override
    public void logout(Claims claims) {
        revocations.logout(claims);
    }
}
