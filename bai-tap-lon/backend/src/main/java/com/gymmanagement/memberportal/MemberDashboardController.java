package com.gymmanagement.memberportal;

import com.gymmanagement.common.ApiResponse;
import com.gymmanagement.common.PhaseActor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/dashboard/member")
class MemberDashboardController {

    private final MemberDashboard dashboard;

    MemberDashboardController(MemberDashboard dashboard) {
        this.dashboard = dashboard;
    }

    @GetMapping
    @PreAuthorize("hasRole('MEMBER')")
    ApiResponse<MemberDashboard.Overview> overview(Authentication authentication) {
        return ApiResponse.ok(dashboard.overview(PhaseActor.from(authentication).userId()));
    }
}
