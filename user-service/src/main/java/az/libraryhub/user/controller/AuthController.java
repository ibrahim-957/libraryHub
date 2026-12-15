package az.libraryhub.user.controller;

import az.libraryhub.user.model.request.LoginRequest;
import az.libraryhub.user.model.request.RegisterRequest;
import az.libraryhub.user.model.response.ApiResponse;
import az.libraryhub.user.model.response.AuthResponse;
import az.libraryhub.user.model.response.UserResponse;
import az.libraryhub.user.service.AuthService;
import az.libraryhub.user.security.Revocations;
import io.jsonwebtoken.Claims;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {
    private final AuthService authService;
    private final Revocations revocations;

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@RequestAttribute("verifiedJwt") Claims claims) {
        revocations.logout(claims);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<UserResponse>> register(
            @Valid @RequestBody RegisterRequest request) {
        UserResponse response = authService.register(request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(response, "User registered"));
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> login(
            @Valid @RequestBody LoginRequest request) {
        AuthResponse response = authService.login(request);
        return ResponseEntity.ok(ApiResponse.success(response));
    }
}
