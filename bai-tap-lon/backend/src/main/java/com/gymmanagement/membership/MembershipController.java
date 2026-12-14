package com.gymmanagement.membership;

import com.gymmanagement.common.ApiResponse;
import com.gymmanagement.common.PageResponse;
import com.gymmanagement.common.PhaseActor;
import com.gymmanagement.membership.MembershipDtos.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
class MembershipController {

    private final PlanStore plans;
    private final MembershipService memberships;

    MembershipController(PlanStore plans, MembershipService memberships) {
        this.plans = plans;
        this.memberships = memberships;
    }

    @GetMapping("/membership-plans")
    PageResponse<Plan> plans(Authentication caller, @RequestParam(required = false) Boolean active,
                             @RequestParam(required = false) String q, @RequestParam(defaultValue = "1") int page,
                             @RequestParam(defaultValue = "20") int pageSize) {
        return plans.list(PhaseActor.from(caller), active, q, page, pageSize);
    }

    @GetMapping("/membership-plans/{id}")
    ApiResponse<Plan> plan(@PathVariable long id, Authentication caller) {
        return ApiResponse.ok(plans.get(id, PhaseActor.from(caller)));
    }

    @PostMapping("/membership-plans")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<Plan> createPlan(@Valid @RequestBody PlanWrite input) {
        return ApiResponse.ok(plans.create(input));
    }

    @PatchMapping("/membership-plans/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    ApiResponse<Plan> updatePlan(@PathVariable long id, @Valid @RequestBody PlanWrite input) {
        return ApiResponse.ok(plans.update(id, input));
    }

    @DeleteMapping("/membership-plans/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deletePlan(@PathVariable long id) {
        plans.delete(id);
    }

    @GetMapping("/members/{id}/memberships")
    PageResponse<Membership> memberships(@PathVariable long id, Authentication caller,
                                          @RequestParam(defaultValue = "1") int page,
                                          @RequestParam(defaultValue = "20") int pageSize) {
        return memberships.list(id, PhaseActor.from(caller), page, pageSize);
    }

    @PostMapping("/members/{id}/memberships")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<PurchaseResult> purchase(@PathVariable long id, @Valid @RequestBody Purchase input,
                                         Authentication caller) {
        return ApiResponse.ok(memberships.purchase(id, input, PhaseActor.from(caller)));
    }

    @GetMapping("/member-memberships/{id}")
    ApiResponse<Membership> membership(@PathVariable long id, Authentication caller) {
        return ApiResponse.ok(memberships.read(id, PhaseActor.from(caller)));
    }

    @GetMapping("/member-memberships/{id}/transactions")
    PageResponse<History> history(@PathVariable long id, Authentication caller,
                                   @RequestParam(defaultValue = "1") int page,
                                   @RequestParam(defaultValue = "20") int pageSize) {
        return memberships.history(id, PhaseActor.from(caller), page, pageSize);
    }

    @PostMapping("/member-memberships/{id}/renewals")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<PurchaseResult> renew(@PathVariable long id, @Valid @RequestBody Renewal input,
                                      Authentication caller) {
        return ApiResponse.ok(memberships.renew(id, input, PhaseActor.from(caller)));
    }

    @PostMapping("/member-memberships/{id}/upgrades")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<PurchaseResult> upgrade(@PathVariable long id, @Valid @RequestBody Upgrade input,
                                        Authentication caller) {
        return ApiResponse.ok(memberships.upgrade(id, input, PhaseActor.from(caller)));
    }

    @GetMapping("/member-memberships/{id}/freezes")
    PageResponse<Freeze> freezes(@PathVariable long id, Authentication caller,
                                 @RequestParam(defaultValue = "1") int page,
                                 @RequestParam(defaultValue = "20") int pageSize) {
        return memberships.freezes(id, PhaseActor.from(caller), page, pageSize);
    }

    @PostMapping("/member-memberships/{id}/freezes")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<Freeze> freeze(@PathVariable long id, @Valid @RequestBody FreezeWrite input, Authentication caller) {
        return ApiResponse.ok(memberships.freeze(id, input, PhaseActor.from(caller)));
    }

    @PostMapping("/member-memberships/{id}/freezes/{freezeId}/resumptions")
    ApiResponse<Freeze> resume(@PathVariable long id, @PathVariable long freezeId, @Valid @RequestBody ResumeWrite input,
                               Authentication caller) {
        return ApiResponse.ok(memberships.resume(id, freezeId, input, PhaseActor.from(caller)));
    }

    @PostMapping("/member-memberships/{id}/transfers")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<Membership> transfer(@PathVariable long id, @Valid @RequestBody Transfer input, Authentication caller) {
        return ApiResponse.ok(memberships.transfer(id, input, PhaseActor.from(caller)));
    }

    @PostMapping("/member-memberships/{id}/cancellations")
    ApiResponse<Membership> cancel(@PathVariable long id, @Valid @RequestBody Cancel input, Authentication caller) {
        return ApiResponse.ok(memberships.cancel(id, input, PhaseActor.from(caller)));
    }
}
