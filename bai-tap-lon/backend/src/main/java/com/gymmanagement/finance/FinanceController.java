package com.gymmanagement.finance;

import com.gymmanagement.common.ApiResponse;
import com.gymmanagement.common.PageResponse;
import com.gymmanagement.common.PhaseActor;
import com.gymmanagement.finance.InvoiceStore.InvoiceSummary;
import com.gymmanagement.finance.FinanceQueries.DebtSummary;
import com.gymmanagement.finance.FinanceQueries.PaymentSummary;
import com.gymmanagement.finance.PaymentService.PaymentResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
class FinanceController {

    private static final String FINANCE_VIEW = "hasAnyRole('ADMIN','MANAGER','MEMBER') or hasAuthority('PAYMENTS_CONFIRM')";
    private static final String COLLECT = "hasAnyRole('ADMIN','MANAGER') or hasAuthority('PAYMENTS_CONFIRM')";
    private final FinanceQueries queries;
    private final PaymentService payments;

    FinanceController(FinanceQueries queries, PaymentService payments) {
        this.queries = queries;
        this.payments = payments;
    }

    @PostMapping("/invoices/{id}/payments")
    @PreAuthorize(COLLECT)
    ApiResponse<PaymentResult> confirm(@PathVariable long id, @RequestHeader("Idempotency-Key") String key,
                                        @Valid @RequestBody PaymentWrite input, Authentication caller) {
        return ApiResponse.ok(payments.confirm(id, key, input.amountVnd(), input.method(), input.reference(),
                PhaseActor.from(caller)));
    }

    @GetMapping("/invoices/{id}")
    @PreAuthorize(FINANCE_VIEW)
    ApiResponse<InvoiceSummary> invoice(@PathVariable long id, Authentication caller) {
        return ApiResponse.ok(queries.invoice(id, PhaseActor.from(caller)));
    }

    @GetMapping("/invoices")
    @PreAuthorize(FINANCE_VIEW)
    PageResponse<InvoiceSummary> invoiceList(Authentication caller, @RequestParam(required = false) String type,
                                             @RequestParam(required = false) String status,
                                             @RequestParam(required = false) Long memberId,
                                             @RequestParam(required = false) LocalDate from,
                                             @RequestParam(required = false) LocalDate to,
                                             @RequestParam(defaultValue = "1") int page,
                                             @RequestParam(defaultValue = "20") int pageSize) {
        return queries.invoiceList(PhaseActor.from(caller), type, status, memberId, from, to, page, pageSize);
    }

    @GetMapping("/payments/{id}")
    @PreAuthorize(FINANCE_VIEW)
    ApiResponse<PaymentSummary> payment(@PathVariable long id, Authentication caller) {
        return ApiResponse.ok(queries.payment(id, PhaseActor.from(caller)));
    }

    @GetMapping("/payments")
    @PreAuthorize(FINANCE_VIEW)
    PageResponse<PaymentSummary> paymentList(Authentication caller, @RequestParam(required = false) String type,
                                             @RequestParam(required = false) String method,
                                             @RequestParam(required = false) Long memberId,
                                             @RequestParam(required = false) LocalDate from,
                                             @RequestParam(required = false) LocalDate to,
                                             @RequestParam(defaultValue = "1") int page,
                                             @RequestParam(defaultValue = "20") int pageSize) {
        return queries.paymentList(PhaseActor.from(caller), type, method, memberId, from, to, page, pageSize);
    }

    @GetMapping("/members/{id}/payments")
    @PreAuthorize(FINANCE_VIEW)
    PageResponse<PaymentSummary> memberPayments(@PathVariable long id, Authentication caller,
                                                @RequestParam(defaultValue = "1") int page,
                                                @RequestParam(defaultValue = "20") int pageSize) {
        return queries.memberPayments(id, PhaseActor.from(caller), page, pageSize);
    }

    @GetMapping("/debts")
    @PreAuthorize(FINANCE_VIEW)
    PageResponse<DebtSummary> debtList(Authentication caller, @RequestParam(required = false) String status,
                                       @RequestParam(required = false) Long memberId,
                                       @RequestParam(defaultValue = "1") int page,
                                       @RequestParam(defaultValue = "20") int pageSize) {
        return queries.debtList(PhaseActor.from(caller), status, memberId, page, pageSize);
    }

    @GetMapping("/debts/{id}")
    @PreAuthorize(FINANCE_VIEW)
    ApiResponse<DebtSummary> debt(@PathVariable long id, Authentication caller) {
        return ApiResponse.ok(queries.debt(id, PhaseActor.from(caller)));
    }

    record PaymentWrite(@NotBlank @Pattern(regexp = "[1-9][0-9]{0,18}") String amountVnd,
                        @NotNull PaymentService.Method method, @Size(max = 120) String reference) {}

}
