package com.gymmanagement.booking;

import static com.gymmanagement.booking.BookingCatalogController.CATALOG;
import static com.gymmanagement.booking.BookingCatalogController.MANAGE;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.gymmanagement.booking.BookingDtos.AttendanceWrite;
import com.gymmanagement.booking.BookingDtos.Booking;
import com.gymmanagement.booking.BookingDtos.CancelWrite;
import com.gymmanagement.booking.BookingDtos.ClassType;
import com.gymmanagement.booking.BookingDtos.ClassWrite;
import com.gymmanagement.booking.BookingDtos.GroupClass;
import com.gymmanagement.booking.BookingDtos.HistoryFilters;
import com.gymmanagement.booking.BookingDtos.PageRequest;
import com.gymmanagement.booking.BookingDtos.ParticipantWrite;
import com.gymmanagement.booking.BookingDtos.PtWrite;
import com.gymmanagement.common.ApiResponse;
import com.gymmanagement.common.PageResponse;
import com.gymmanagement.common.PhaseActor;
import jakarta.validation.Valid;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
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
@RequestMapping("/api/v1")
class BookingController {
    private static final String RESERVE_CLASS = "hasAnyRole('ADMIN','MANAGER','STAFF','MEMBER')";
    private static final String ATTENDANCE = "hasAnyRole('ADMIN','MANAGER','STAFF','TRAINER')";

    private final BookingScheduleService schedules;
    private final ReservationService reservations;

    BookingController(BookingScheduleService schedules, ReservationService reservations) {
        this.schedules = schedules;
        this.reservations = reservations;
    }

    @GetMapping("/classes")
    @PreAuthorize(CATALOG)
    PageResponse<GroupClass> classes(Authentication caller, @RequestParam(required = false) ClassType type,
        @RequestParam(required = false) Long trainerId, @RequestParam(required = false) Long roomId,
        @RequestParam(required = false) Instant from, @RequestParam(required = false) Instant to,
        @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int pageSize) {
        return schedules.classes(PhaseActor.from(caller), type, trainerId, roomId, from, to, new PageRequest(page, pageSize));
    }

    @GetMapping("/classes/{id}")
    @PreAuthorize(CATALOG)
    ApiResponse<GroupClass> groupClass(Authentication caller, @PathVariable long id) {
        return ApiResponse.ok(schedules.viewClass(PhaseActor.from(caller), id));
    }

    @PostMapping("/classes")
    @PreAuthorize(MANAGE)
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<GroupClass> createClass(Authentication caller, @Valid @RequestBody ClassWrite input) {
        return ApiResponse.ok(schedules.createClass(PhaseActor.from(caller), input));
    }

    @PatchMapping("/classes/{id}")
    @PreAuthorize(MANAGE)
    ApiResponse<GroupClass> updateClass(Authentication caller, @PathVariable long id, @RequestBody ObjectNode input) {
        return ApiResponse.ok(schedules.updateClass(PhaseActor.from(caller), id, input));
    }

    @DeleteMapping("/classes/{id}")
    @PreAuthorize(MANAGE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteClass(Authentication caller, @PathVariable long id) {
        schedules.deleteClass(PhaseActor.from(caller), id);
    }

    @GetMapping("/classes/{id}/bookings")
    @PreAuthorize(ATTENDANCE)
    PageResponse<Booking> classBookings(Authentication caller, @PathVariable long id,
        @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int pageSize) {
        return reservations.listClassBookings(PhaseActor.from(caller), id, new PageRequest(page, pageSize));
    }

    @PostMapping("/classes/{id}/bookings")
    @PreAuthorize(RESERVE_CLASS)
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<Booking> bookClass(Authentication caller, @PathVariable long id,
        @Valid @RequestBody(required = false) ParticipantWrite input) {
        return ApiResponse.ok(reservations.reserveClass(PhaseActor.from(caller), id,
            input == null ? null : input.memberId()));
    }

    @PostMapping("/class-bookings/{id}/cancellations")
    @PreAuthorize(RESERVE_CLASS)
    ApiResponse<Booking> cancelClass(Authentication caller, @PathVariable long id,
        @Valid @RequestBody(required = false) CancelWrite input) {
        return ApiResponse.ok(reservations.cancel(PhaseActor.from(caller), false, id, input == null ? null : input.reason()));
    }

    @PostMapping("/class-bookings/{id}/attendance")
    @PreAuthorize(ATTENDANCE)
    ApiResponse<Booking> attendClass(Authentication caller, @PathVariable long id,
        @Valid @RequestBody AttendanceWrite input) {
        return ApiResponse.ok(reservations.markAttendance(PhaseActor.from(caller), false, id, input.status()));
    }

    @GetMapping("/pt-sessions")
    @PreAuthorize(CATALOG)
    PageResponse<Booking> ptSessions(Authentication caller, @RequestParam(required = false) Long memberId,
        @RequestParam(required = false) Long trainerId, @RequestParam(required = false) Instant from,
        @RequestParam(required = false) Instant to, @RequestParam(required = false) String status,
        @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int pageSize) {
        return reservations.listPtSessions(PhaseActor.from(caller), new HistoryFilters(memberId, trainerId, from, to, status),
            new PageRequest(page, pageSize));
    }

    @PostMapping("/pt-sessions")
    @PreAuthorize(RESERVE_CLASS)
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<Booking> bookPt(Authentication caller, @Valid @RequestBody PtWrite input) {
        return ApiResponse.ok(reservations.reservePt(PhaseActor.from(caller), input));
    }

    @PostMapping("/pt-sessions/{id}/cancellations")
    @PreAuthorize(CATALOG)
    ApiResponse<Booking> cancelPt(Authentication caller, @PathVariable long id,
        @Valid @RequestBody(required = false) CancelWrite input) {
        return ApiResponse.ok(reservations.cancel(PhaseActor.from(caller), true, id, input == null ? null : input.reason()));
    }

    @PostMapping("/pt-sessions/{id}/attendance")
    @PreAuthorize(ATTENDANCE)
    ApiResponse<Booking> attendPt(Authentication caller, @PathVariable long id, @Valid @RequestBody AttendanceWrite input) {
        return ApiResponse.ok(reservations.markAttendance(PhaseActor.from(caller), true, id, input.status()));
    }

    @GetMapping("/members/{id}/bookings")
    @PreAuthorize(CATALOG)
    PageResponse<Booking> memberBookings(Authentication caller, @PathVariable long id,
        @RequestParam(required = false) Instant from, @RequestParam(required = false) Instant to,
        @RequestParam(required = false) String status, @RequestParam(defaultValue = "1") int page,
        @RequestParam(defaultValue = "20") int pageSize) {
        return reservations.listMemberBookings(PhaseActor.from(caller), id, new HistoryFilters(null, null, from, to, status),
            new PageRequest(page, pageSize));
    }
}
