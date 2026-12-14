package com.gymmanagement.settings;

import com.gymmanagement.common.ApiResponse;
import com.gymmanagement.common.PhaseActor;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/settings/club")
class ClubSettingsController {

    private final ClubSettings settings;

    ClubSettingsController(ClubSettings settings) {
        this.settings = settings;
    }

    @GetMapping
    ApiResponse<ClubSettings.Club> read() {
        return ApiResponse.ok(settings.current());
    }

    @PatchMapping
    @PreAuthorize("hasRole('ADMIN')")
    ApiResponse<ClubSettings.Club> update(@Valid @RequestBody ClubSettings.Patch input, Authentication caller) {
        return ApiResponse.ok(settings.update(input, PhaseActor.from(caller).userId()));
    }
}
