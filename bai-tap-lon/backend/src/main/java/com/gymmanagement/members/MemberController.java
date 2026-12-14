package com.gymmanagement.members;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.gymmanagement.common.ApiResponse;
import com.gymmanagement.common.PageResponse;
import com.gymmanagement.common.PhaseActor;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/members")
class MemberController {

    private final MemberService members;

    MemberController(MemberService members) {
        this.members = members;
    }

    @GetMapping
    PageResponse<MemberDtos.Summary> list(@RequestParam(required = false) String q,
        @RequestParam(required = false) String status, @RequestParam(required = false) Long planId,
        @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int pageSize,
        @RequestParam(defaultValue = "createdAt") String sortBy, @RequestParam(defaultValue = "desc") String sortOrder,
        Authentication auth) {
        return members.list(PhaseActor.from(auth), q, status, planId, page, pageSize, sortBy, sortOrder);
    }

    @GetMapping("/{id}")
    ApiResponse<MemberDtos.Summary> get(@PathVariable long id, Authentication auth) {
        return ApiResponse.ok(members.get(id, PhaseActor.from(auth)));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<MemberDtos.Summary> create(@Valid @RequestBody MemberDtos.Write input, Authentication auth) {
        return ApiResponse.ok(members.create(input, PhaseActor.from(auth)));
    }

    @PatchMapping("/{id}")
    ApiResponse<MemberDtos.Summary> patch(@PathVariable long id, @RequestBody ObjectNode patch, Authentication auth) {
        return ApiResponse.ok(members.update(id, patch, PhaseActor.from(auth)));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable long id, Authentication auth) {
        members.archive(id, PhaseActor.from(auth));
    }
}
