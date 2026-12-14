package com.gymmanagement.members;

import com.gymmanagement.common.ApiResponse;
import com.gymmanagement.common.PageResponse;
import com.gymmanagement.common.PhaseActor;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/members/{memberId}/health-records")
class HealthRecordController {

    private final HealthRecordService records;

    HealthRecordController(HealthRecordService records) {
        this.records = records;
    }

    @GetMapping
    PageResponse<HealthRecordDtos.Summary> list(@PathVariable long memberId,
        @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int pageSize,
        Authentication auth) {
        return records.list(memberId, PhaseActor.from(auth), page, pageSize);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<HealthRecordDtos.Summary> create(@PathVariable long memberId,
        @Valid @RequestBody HealthRecordDtos.Write input, Authentication auth) {
        return ApiResponse.ok(records.create(memberId, PhaseActor.from(auth), input));
    }
}
