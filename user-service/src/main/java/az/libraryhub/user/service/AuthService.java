package az.libraryhub.user.service;

import az.libraryhub.user.model.request.LoginRequest;
import az.libraryhub.user.model.request.RegisterRequest;
import az.libraryhub.user.model.response.AuthResponse;
import az.libraryhub.user.model.response.UserResponse;
import io.jsonwebtoken.Claims;

public interface AuthService {
    UserResponse register(RegisterRequest request);

    AuthResponse login(LoginRequest request);

    void logout(Claims claims);
}
