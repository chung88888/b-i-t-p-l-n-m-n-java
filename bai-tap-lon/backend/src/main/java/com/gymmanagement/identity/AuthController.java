package com.gymmanagement.identity;

import com.gymmanagement.common.ApiResponse;
import com.gymmanagement.identity.IdentityDtos.LoginRequest;
import com.gymmanagement.identity.IdentityDtos.PasswordChangeRequest;
import com.gymmanagement.identity.IdentityDtos.RegisterRequest;
import com.gymmanagement.identity.IdentityDtos.TokenResponse;
import com.gymmanagement.identity.IdentityDtos.UserSummary;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
class AuthController {

    private final AuthService auth;
    private final AuthRateLimiter limiter;

    AuthController(AuthService auth, AuthRateLimiter limiter) {
        this.auth = auth;
        this.limiter = limiter;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<UserSummary> register(@Valid @RequestBody RegisterRequest input, HttpServletRequest request) {
        limiter.enforce("register", request.getRemoteAddr(), 20);
        return ApiResponse.ok(auth.register(input));
    }

    @PostMapping("/login")
    ApiResponse<TokenResponse> login(@Valid @RequestBody LoginRequest input, HttpServletRequest request) {
        limiter.enforce("login-ip", request.getRemoteAddr(), 50);
        limiter.enforce("login-account", AuthService.normalizeEmail(input.email()), 12);
        return ApiResponse.ok(auth.login(input));
    }

    @GetMapping("/me")
    ApiResponse<UserSummary> me(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.ok(auth.currentUser(jwt));
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@AuthenticationPrincipal Jwt jwt) {
        auth.logout(jwt);
    }

    @PostMapping("/password-changes")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changePassword(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PasswordChangeRequest input) {
        limiter.enforce("password-change", jwt.getSubject(), 12);
        auth.changePassword(jwt, input);
    }
}
