package com.gymmanagement.equipment;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.gymmanagement.common.ApiResponse;
import com.gymmanagement.common.PageResponse;
import com.gymmanagement.common.PhaseActor;
import com.gymmanagement.equipment.EquipmentDtos.*;
import jakarta.validation.Valid;
import java.time.LocalDate;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
class EquipmentController {

    private static final String OPERATE = "hasAnyRole('ADMIN','MANAGER','STAFF')";
    private static final String MANAGE = "hasAnyRole('ADMIN','MANAGER')";
    private final EquipmentService equipment;

    EquipmentController(EquipmentService equipment) {
        this.equipment = equipment;
    }

    @GetMapping("/equipment")
    @PreAuthorize(OPERATE)
    PageResponse<Item> list(@RequestParam(required = false) String q, @RequestParam(required = false) String type,
                            @RequestParam(required = false) Status status, @RequestParam(required = false) LocalDate maintenanceDueBefore,
                            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int pageSize) {
        return equipment.list(q, type, status, maintenanceDueBefore, page, pageSize);
    }

    @GetMapping("/equipment/{id}")
    @PreAuthorize(OPERATE)
    ApiResponse<Item> find(@PathVariable long id) {
        return ApiResponse.ok(equipment.find(id));
    }

    @PostMapping("/equipment")
    @PreAuthorize(MANAGE)
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<Item> create(@Valid @RequestBody Write input, Authentication actor) {
        return ApiResponse.ok(equipment.create(input, PhaseActor.from(actor).userId()));
    }

    @PatchMapping("/equipment/{id}")
    @PreAuthorize(MANAGE)
    ApiResponse<Item> update(@PathVariable long id, @RequestBody ObjectNode input, Authentication actor) {
        return ApiResponse.ok(equipment.update(id, input, PhaseActor.from(actor).userId()));
    }

    @DeleteMapping("/equipment/{id}")
    @PreAuthorize(MANAGE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@PathVariable long id, Authentication actor) {
        equipment.remove(id, PhaseActor.from(actor).userId());
    }

    @PostMapping("/equipment/{id}/fault-reports")
    @PreAuthorize(OPERATE)
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<Work> fault(@PathVariable long id, @Valid @RequestBody FaultWrite input, Authentication actor) {
        return ApiResponse.ok(equipment.fault(id, input, PhaseActor.from(actor).userId()));
    }

    @GetMapping("/equipment/{id}/maintenance-records")
    @PreAuthorize(OPERATE)
    PageResponse<Work> history(@PathVariable long id, @RequestParam(defaultValue = "1") int page,
                                @RequestParam(defaultValue = "20") int pageSize) {
        return equipment.history(id, page, pageSize);
    }

    @PostMapping("/equipment/{id}/maintenance-records")
    @PreAuthorize(MANAGE)
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<Work> schedule(@PathVariable long id, @Valid @RequestBody ScheduleWrite input, Authentication actor) {
        return ApiResponse.ok(equipment.schedule(id, input, PhaseActor.from(actor).userId()));
    }

    @PostMapping("/maintenance-records/{id}/completions")
    @PreAuthorize(MANAGE)
    ApiResponse<Work> complete(@PathVariable long id, @Valid @RequestBody CompletionWrite input, Authentication actor) {
        return ApiResponse.ok(equipment.complete(id, input, PhaseActor.from(actor).userId()));
    }
}
