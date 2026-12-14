package com.gymmanagement.reporting;

import com.gymmanagement.common.ApiException;
import com.gymmanagement.common.ApiResponse;
import com.gymmanagement.common.PhaseActor;
import com.gymmanagement.reporting.ReportDtos.*;
import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class ReportController {

    private static final String MANAGE = "hasAnyRole('ADMIN','MANAGER')";
    private static final String OPERATE = "hasAnyRole('ADMIN','MANAGER','STAFF')";
    private static final MediaType XLSX = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final ReportService reports;
    private final RevenueWorkbook workbook;

    ReportController(ReportService reports, RevenueWorkbook workbook) {
        this.reports = reports;
        this.workbook = workbook;
    }

    @GetMapping("/dashboard")
    @PreAuthorize(OPERATE)
    ApiResponse<Dashboard> dashboard(@RequestParam(required = false) LocalDate from,
                                    @RequestParam(required = false) LocalDate to, Authentication actor) {
        return ApiResponse.ok(reports.dashboard(reports.range(from, to), PhaseActor.from(actor)));
    }

    @GetMapping("/reports/revenue")
    @PreAuthorize(MANAGE)
    ApiResponse<Revenue> revenue(@RequestParam(required = false) LocalDate from,
                                 @RequestParam(required = false) LocalDate to,
                                 @RequestParam(defaultValue = "DAY") GroupBy groupBy) {
        return ApiResponse.ok(reports.revenue(reports.range(from, to), groupBy));
    }

    @GetMapping("/reports/revenue/export")
    @PreAuthorize(MANAGE)
    ResponseEntity<byte[]> export(@RequestParam(required = false) LocalDate from,
                                  @RequestParam(required = false) LocalDate to,
                                  @RequestParam(defaultValue = "DAY") GroupBy groupBy,
                                  @RequestParam(defaultValue = "xlsx") String format) throws IOException {
        if (!"xlsx".equalsIgnoreCase(format)) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR", "Chọn định dạng XLSX.");
        }
        var report = reports.revenue(reports.range(from, to), groupBy);
        return ResponseEntity.ok().contentType(XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("fitzone-doanh-thu-" + report.from() + "-" + report.to() + ".xlsx").build().toString())
                .body(workbook.write(report));
    }

    @GetMapping("/reports/members")
    @PreAuthorize(MANAGE)
    ApiResponse<Members> members(@RequestParam(required = false) LocalDate from,
                                 @RequestParam(required = false) LocalDate to,
                                 @RequestParam(defaultValue = "MONTH") GroupBy groupBy) {
        return ApiResponse.ok(reports.members(reports.range(from, to), groupBy));
    }

    @GetMapping("/reports/top-items")
    @PreAuthorize(MANAGE)
    ApiResponse<List<TopItem>> top(@RequestParam(required = false) LocalDate from,
                                   @RequestParam(required = false) LocalDate to,
                                   @RequestParam ItemType type, @RequestParam(defaultValue = "10") int limit) {
        return ApiResponse.ok(reports.top(reports.range(from, to), type, limit));
    }

    @GetMapping("/reports/trainer-compensation")
    @PreAuthorize(MANAGE)
    ApiResponse<List<Compensation>> compensation(@RequestParam(required = false) LocalDate from,
                                                   @RequestParam(required = false) LocalDate to,
                                                   @RequestParam(required = false) Long trainerId) {
        return ApiResponse.ok(reports.compensation(reports.range(from, to), trainerId));
    }
}
