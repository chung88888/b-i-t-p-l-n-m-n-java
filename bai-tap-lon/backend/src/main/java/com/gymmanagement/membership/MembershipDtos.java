package com.gymmanagement.membership;

import com.gymmanagement.finance.InvoiceStore.InvoiceSummary;
import com.gymmanagement.membership.ClubHours.Window;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

final class MembershipDtos {

    private MembershipDtos() {}

    enum ServiceCode { GYM, PT, YOGA, GROUP_GYM, ZUMBA, BOXING }

    enum DurationUnit { DAY, MONTH }

    record PlanWrite(
            @Size(max = 48) @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9_-]*") String code,
            @Size(max = 160) @Pattern(regexp = ".*\\S.*") String name,
            @Size(max = 5000) String description,
            @Size(min = 1, max = 6) List<@NotNull ServiceCode> serviceCodes,
            @Positive @Max(1825) Integer durationValue,
            DurationUnit durationUnit,
            @Positive @Max(1000) Integer ptSessions,
            @Pattern(regexp = "[1-9][0-9]{0,18}") String priceVnd,
            @Size(max = 70) List<Window> accessWindows,
            Boolean isActive) {}

    record Plan(String id, String code, String name, String description, List<ServiceCode> serviceCodes,
                int durationValue, DurationUnit durationUnit, Integer ptSessions, String priceVnd,
                List<Window> accessWindows, boolean isActive) {

        PlanSnapshot snapshot() {
            return new PlanSnapshot(code, name, serviceCodes, durationValue, durationUnit, ptSessions, priceVnd,
                    accessWindows);
        }
    }

    record PlanSnapshot(String code, String name, List<ServiceCode> serviceCodes, int durationValue,
                        DurationUnit durationUnit, Integer ptSessions, String priceVnd, List<Window> accessWindows) {

        LocalDate endDate(LocalDate start) {
            return durationUnit == DurationUnit.MONTH ? start.plusMonths(durationValue) : start.plusDays(durationValue);
        }
    }

    record Membership(String id, String memberId, String planId, String planName, String status,
                      LocalDate startsOn, LocalDate endsOnExclusive, Integer remainingPtSessions,
                      int reservedPtSessions, List<ServiceCode> serviceCodes, InvoiceSummary invoice, boolean canCancelUnpaid) {}

    record Purchase(@NotNull @Positive Long planId,
                    LocalDate requestedStartOn) {}

    record Renewal(@NotNull @Positive Long planId) {}

    record Upgrade(@NotNull @Positive Long targetPlanId) {}

    record FreezeWrite(@NotNull LocalDate startOn, @NotNull LocalDate endOnExclusive,
                       @NotBlank @Size(max = 500) String reason) {}

    record ResumeWrite(@NotNull LocalDate resumedOn, @NotBlank @Size(max = 500) String reason) {}

    record Transfer(@NotNull @Positive Long targetMemberId,
                    @NotBlank @Size(max = 500) String reason) {}

    record Cancel(@NotBlank @Size(max = 500) String reason) {}

    record Freeze(String id, LocalDate startOn, LocalDate endOnExclusive, LocalDate resumedOn) {}

    record History(String id, String type, String relatedMembershipId, LocalDate effectiveOn,
                   String reason, Instant createdAt) {}

    record PurchaseResult(Membership membership, InvoiceSummary invoice) {}
}
