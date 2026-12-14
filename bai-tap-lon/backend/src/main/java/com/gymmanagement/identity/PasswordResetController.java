package com.gymmanagement.identity;

import com.gymmanagement.common.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class PasswordResetController {

    private final PasswordResetService reset;
    private final AuthRateLimiter limiter;

    PasswordResetController(PasswordResetService reset, AuthRateLimiter limiter) {
        this.reset = reset;
        this.limiter = limiter;
    }

    @PostMapping("/auth/password-reset-requests")
    @ResponseStatus(HttpStatus.ACCEPTED)
    ApiResponse<Map<String, String>> request(@Valid @RequestBody ResetRequest input, HttpServletRequest request) {
        limiter.enforce("reset-request", request.getRemoteAddr(), 20);
        reset.request(input.email());
        return ApiResponse.ok(Map.of("message", "Nếu tài khoản tồn tại, yêu cầu đã được chuyển đến quầy FITZONE."));
    }

    @GetMapping("/password-reset-requests")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    PasswordResetService.Queue pending(@RequestParam(defaultValue = "1") int page,
                                       @RequestParam(defaultValue = "20") int pageSize,
                                       @AuthenticationPrincipal Jwt jwt, Authentication caller) {
        return reset.list(AuthService.userId(jwt), isAdmin(caller), page, pageSize);
    }

    @PostMapping("/password-reset-requests/{id}/grants")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<PasswordResetService.Grant> grant(@PathVariable long id, @AuthenticationPrincipal Jwt jwt,
                                                  Authentication caller) {
        limiter.enforce("reset-grant", jwt.getSubject(), 20);
        return ApiResponse.ok(reset.grant(id, AuthService.userId(jwt), isAdmin(caller)));
    }

    @PostMapping("/auth/password-resets")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void complete(@Valid @RequestBody ResetCompletion input, HttpServletRequest request) {
        limiter.enforce("reset-completion", request.getRemoteAddr(), 20);
        reset.reset(input.resetToken(), input.newPassword());
    }

    private static boolean isAdmin(Authentication caller) {
        return caller.getAuthorities().stream().anyMatch(authority -> authority.getAuthority().equals("ROLE_ADMIN"));
    }

    record ResetRequest(@NotBlank @Email @Size(max = 254) String email) {}

    record ResetCompletion(
        @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{43}") String resetToken,
        @NotBlank @Size(min = 8, max = 72) String newPassword) {}
}
