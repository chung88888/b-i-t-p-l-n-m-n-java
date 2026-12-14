package com.gymmanagement.access;

import com.gymmanagement.common.ApiException;
import com.gymmanagement.common.ApiResponse;
import com.gymmanagement.common.PageResponse;
import com.gymmanagement.common.PhaseActor;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class CheckinController {

    private final CheckinService checkins;

    CheckinController(CheckinService checkins) {
        this.checkins = checkins;
    }

    @PostMapping("/checkins")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<CheckinDtos.Summary> checkin(@Valid @RequestBody CheckinDtos.Write input,
        @RequestHeader("Idempotency-Key") String rawKey, Authentication auth) {
        UUID key;
        try {
            key = UUID.fromString(rawKey);
            if (!key.toString().equalsIgnoreCase(rawKey)) {
                throw new IllegalArgumentException();
            }
        } catch (IllegalArgumentException invalid) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR",
                "Idempotency-Key phải là UUID.");
        }
        PhaseActor actor = PhaseActor.from(auth);
        try {
            return ApiResponse.ok(checkins.checkin(input, key, actor));
        } catch (ApiException denied) {
            if (denied.status() == HttpStatus.CONFLICT || denied.status() == HttpStatus.NOT_FOUND) {
                checkins.recordDenial(actor, denied.code());
            }
            throw denied;
        }
    }

    @PostMapping("/members/{memberId}/checkin-credentials")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<CheckinDtos.QrCredential> issue(@PathVariable long memberId, Authentication auth) {
        return ApiResponse.ok(checkins.issue(memberId, PhaseActor.from(auth)));
    }

    @GetMapping("/checkins")
    PageResponse<CheckinDtos.Summary> list(
        @RequestParam(required = false) Long memberId, @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to, @RequestParam(defaultValue = "1") int page,
        @RequestParam(defaultValue = "20") int pageSize, Authentication auth) {
        return checkins.history(PhaseActor.from(auth), memberId, from, to, page, pageSize, false);
    }

    @GetMapping("/members/{memberId}/checkins")
    PageResponse<CheckinDtos.Summary> memberHistory(
        @PathVariable long memberId, @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to, @RequestParam(defaultValue = "1") int page,
        @RequestParam(defaultValue = "20") int pageSize, Authentication auth) {
        return checkins.history(PhaseActor.from(auth), memberId, from, to, page, pageSize, true);
    }
}
