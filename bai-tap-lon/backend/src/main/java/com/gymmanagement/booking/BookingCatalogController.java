package com.gymmanagement.booking;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.gymmanagement.booking.BookingDtos.Assignment;
import com.gymmanagement.booking.BookingDtos.AssignmentWrite;
import com.gymmanagement.booking.BookingDtos.PageRequest;
import com.gymmanagement.booking.BookingDtos.Room;
import com.gymmanagement.booking.BookingDtos.RoomWrite;
import com.gymmanagement.booking.BookingDtos.Schedule;
import com.gymmanagement.booking.BookingDtos.ScheduleWrite;
import com.gymmanagement.booking.BookingDtos.Trainer;
import com.gymmanagement.booking.BookingDtos.TrainerWrite;
import com.gymmanagement.common.ApiResponse;
import com.gymmanagement.common.PageResponse;
import com.gymmanagement.common.PhaseActor;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.List;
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
class BookingCatalogController {
    static final String CATALOG = "hasAnyRole('ADMIN','MANAGER','STAFF','TRAINER','MEMBER')";
    static final String MANAGE = "hasAnyRole('ADMIN','MANAGER')";
    private static final String PERSONAL_TRAINER = "hasAnyRole('ADMIN','MANAGER','TRAINER')";
    private final BookingCatalogService catalog;
    private final BookingScheduleService schedules;

    BookingCatalogController(BookingCatalogService catalog, BookingScheduleService schedules) {
        this.catalog = catalog;
        this.schedules = schedules;
    }

    @GetMapping("/trainers")
    @PreAuthorize(CATALOG)
    PageResponse<Trainer> trainers(Authentication caller, @RequestParam(required = false) String q,
        @RequestParam(required = false) Boolean isActive, @RequestParam(defaultValue = "1") int page,
        @RequestParam(defaultValue = "20") int pageSize) {
        return catalog.trainers(PhaseActor.from(caller), q, isActive, new PageRequest(page, pageSize));
    }

    @GetMapping("/trainers/{id}")
    @PreAuthorize(CATALOG)
    ApiResponse<Trainer> trainer(Authentication caller, @PathVariable long id) {
        return ApiResponse.ok(catalog.trainer(PhaseActor.from(caller), id));
    }

    @PostMapping("/trainers")
    @PreAuthorize(MANAGE)
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<Trainer> createTrainer(Authentication caller, @Valid @RequestBody TrainerWrite input) {
        return ApiResponse.ok(catalog.createTrainer(PhaseActor.from(caller), input));
    }

    @PatchMapping("/trainers/{id}")
    @PreAuthorize(MANAGE)
    ApiResponse<Trainer> updateTrainer(Authentication caller, @PathVariable long id, @RequestBody ObjectNode input) {
        return ApiResponse.ok(catalog.updateTrainer(PhaseActor.from(caller), id, input));
    }

    @DeleteMapping("/trainers/{id}")
    @PreAuthorize(MANAGE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deactivateTrainer(Authentication caller, @PathVariable long id) {
        catalog.deactivateTrainer(PhaseActor.from(caller), id);
    }

    @GetMapping("/rooms")
    @PreAuthorize(CATALOG)
    PageResponse<Room> rooms(Authentication caller, @RequestParam(required = false) String q,
        @RequestParam(required = false) Boolean isActive, @RequestParam(defaultValue = "1") int page,
        @RequestParam(defaultValue = "20") int pageSize) {
        return catalog.rooms(PhaseActor.from(caller), q, isActive, new PageRequest(page, pageSize));
    }

    @GetMapping("/rooms/{id}")
    @PreAuthorize(CATALOG)
    ApiResponse<Room> room(Authentication caller, @PathVariable long id) {
        return ApiResponse.ok(catalog.room(PhaseActor.from(caller), id));
    }

    @PostMapping("/rooms")
    @PreAuthorize(MANAGE)
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<Room> createRoom(Authentication caller, @Valid @RequestBody RoomWrite input) {
        return ApiResponse.ok(catalog.createRoom(PhaseActor.from(caller), input));
    }

    @PatchMapping("/rooms/{id}")
    @PreAuthorize(MANAGE)
    ApiResponse<Room> updateRoom(Authentication caller, @PathVariable long id, @RequestBody ObjectNode input) {
        return ApiResponse.ok(catalog.updateRoom(PhaseActor.from(caller), id, input));
    }

    @DeleteMapping("/rooms/{id}")
    @PreAuthorize(MANAGE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deactivateRoom(Authentication caller, @PathVariable long id) {
        catalog.deactivateRoom(PhaseActor.from(caller), id);
    }

    @GetMapping("/trainers/{id}/assignments")
    @PreAuthorize(PERSONAL_TRAINER)
    PageResponse<Assignment> assignments(Authentication caller, @PathVariable long id,
        @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int pageSize) {
        return catalog.assignments(PhaseActor.from(caller), id, new PageRequest(page, pageSize));
    }

    @PostMapping("/trainers/{id}/assignments")
    @PreAuthorize(MANAGE)
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<Assignment> createAssignment(Authentication caller, @PathVariable long id,
        @Valid @RequestBody AssignmentWrite input) {
        return ApiResponse.ok(catalog.createAssignment(PhaseActor.from(caller), id, input));
    }

    @PatchMapping("/trainers/{id}/assignments/{assignmentId}")
    @PreAuthorize(MANAGE)
    ApiResponse<Assignment> updateAssignment(Authentication caller, @PathVariable long id,
        @PathVariable long assignmentId, @RequestBody ObjectNode input) {
        return ApiResponse.ok(catalog.updateAssignment(PhaseActor.from(caller), id, assignmentId, input));
    }

    @GetMapping("/trainers/{id}/work-schedules")
    @PreAuthorize(PERSONAL_TRAINER)
    PageResponse<Schedule> schedules(Authentication caller, @PathVariable long id,
        @RequestParam(required = false) Instant from, @RequestParam(required = false) Instant to,
        @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int pageSize) {
        return schedules.shifts(PhaseActor.from(caller), id, from, to, new PageRequest(page, pageSize));
    }

    @PostMapping("/trainers/{id}/work-schedules")
    @PreAuthorize(PERSONAL_TRAINER)
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<Schedule> createSchedule(Authentication caller, @PathVariable long id,
        @Valid @RequestBody ScheduleWrite input) {
        return ApiResponse.ok(schedules.createShift(PhaseActor.from(caller), id, input));
    }

    @PatchMapping("/trainers/{id}/work-schedules/{scheduleId}")
    @PreAuthorize(PERSONAL_TRAINER)
    ApiResponse<Schedule> updateSchedule(Authentication caller, @PathVariable long id,
        @PathVariable long scheduleId, @RequestBody ObjectNode input) {
        return ApiResponse.ok(schedules.updateShift(PhaseActor.from(caller), id, scheduleId, input));
    }

    @DeleteMapping("/trainers/{id}/work-schedules/{scheduleId}")
    @PreAuthorize(PERSONAL_TRAINER)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancelSchedule(Authentication caller, @PathVariable long id, @PathVariable long scheduleId) {
        schedules.cancelShift(PhaseActor.from(caller), id, scheduleId);
    }

    @GetMapping("/trainers/{id}/availability")
    @PreAuthorize(CATALOG)
    ApiResponse<List<BookingTime>> availability(@PathVariable long id, @RequestParam Instant from,
        @RequestParam Instant to, @RequestParam(defaultValue = "60") int durationMinutes) {
        return ApiResponse.ok(schedules.availability(id, from, to, durationMinutes));
    }
}
