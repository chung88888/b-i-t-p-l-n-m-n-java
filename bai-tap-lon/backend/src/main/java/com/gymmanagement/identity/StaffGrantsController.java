package com.gymmanagement.identity;

import com.gymmanagement.common.ApiResponse;
import com.gymmanagement.identity.StaffGrantsService.Capability;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Set;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users/{userId}/staff-task-grants")
class StaffGrantsController {

    private final StaffGrantsService grants;

    StaffGrantsController(StaffGrantsService grants) {
        this.grants = grants;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    ApiResponse<StaffGrantsService.GrantSummary> get(@PathVariable long userId, Authentication caller) {
        boolean admin = caller.getAuthorities().stream()
            .anyMatch(authority -> authority.getAuthority().equals("ROLE_ADMIN"));
        return ApiResponse.ok(grants.get(userId, admin));
    }

    @PutMapping
    @PreAuthorize("hasRole('ADMIN')")
    ApiResponse<StaffGrantsService.GrantSummary> replace(@PathVariable long userId,
        @Valid @RequestBody GrantsWrite input, @AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.ok(grants.replace(userId, input.grants(), AuthService.userId(jwt)));
    }

    record GrantsWrite(@NotNull @Size(max = 6) Set<@NotNull Capability> grants) {}
}
