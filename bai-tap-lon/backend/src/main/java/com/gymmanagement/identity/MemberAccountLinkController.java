package com.gymmanagement.identity;

import com.gymmanagement.common.ApiResponse;
import com.gymmanagement.common.PhaseActor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class MemberAccountLinkController {
    private final MemberAccountLinkService links;
    private final AuthRateLimiter limiter;

    MemberAccountLinkController(MemberAccountLinkService links, AuthRateLimiter limiter) {
        this.links = links;
        this.limiter = limiter;
    }

    @PostMapping("/members/{id}/account-link-codes")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'STAFF')")
    ApiResponse<MemberAccountLinkService.LinkCode> issue(@PathVariable long id, Authentication auth) {
        return ApiResponse.ok(links.issue(PhaseActor.from(auth), id));
    }

    @PostMapping("/auth/member-links")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('MEMBER')")
    void redeem(@Valid @RequestBody RedeemRequest input, Authentication auth) {
        limiter.enforce("member-link", auth.getName(), 12);
        links.redeem(PhaseActor.from(auth), input.code());
    }

    record RedeemRequest(@NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{43}") String code) {}
}
