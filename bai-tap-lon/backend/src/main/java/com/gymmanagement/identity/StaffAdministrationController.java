package com.gymmanagement.identity;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.gymmanagement.common.ApiResponse;
import com.gymmanagement.common.PageResponse;
import com.gymmanagement.common.PhaseActor;
import com.gymmanagement.identity.StaffAdministrationDtos.AccountRole;
import com.gymmanagement.identity.StaffAdministrationDtos.EmployeeCreate;
import com.gymmanagement.identity.StaffAdministrationDtos.EmployeeStatus;
import com.gymmanagement.identity.StaffAdministrationDtos.EmployeeSummary;
import com.gymmanagement.identity.StaffAdministrationDtos.UserCreate;
import com.gymmanagement.identity.StaffAdministrationDtos.UserSummary;
import jakarta.validation.Valid;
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
@PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
class StaffAdministrationController {

    private final UserAdministration users;
    private final EmployeeAdministration employees;

    StaffAdministrationController(UserAdministration users, EmployeeAdministration employees) {
        this.users = users;
        this.employees = employees;
    }

    @GetMapping("/users")
    PageResponse<UserSummary> users(@RequestParam(required = false) String q, @RequestParam(required = false) AccountRole role,
        @RequestParam(required = false) Boolean isActive, @RequestParam(defaultValue = "1") int page,
        @RequestParam(defaultValue = "20") int pageSize, Authentication auth) {
        return users.list(PhaseActor.from(auth), q, role, isActive, page, pageSize);
    }

    @GetMapping("/users/{id}")
    ApiResponse<UserSummary> user(@PathVariable long id, Authentication auth) {
        return ApiResponse.ok(users.find(id, PhaseActor.from(auth)));
    }

    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<UserSummary> createUser(@Valid @RequestBody UserCreate input, Authentication auth) {
        return ApiResponse.ok(users.create(input, PhaseActor.from(auth)));
    }

    @PatchMapping("/users/{id}")
    ApiResponse<UserSummary> editUser(@PathVariable long id, @RequestBody ObjectNode changes, Authentication auth) {
        return ApiResponse.ok(users.update(id, changes, PhaseActor.from(auth)));
    }

    @GetMapping("/employees")
    PageResponse<EmployeeSummary> employees(@RequestParam(required = false) String q,
        @RequestParam(required = false) EmployeeStatus status, @RequestParam(required = false) AccountRole role,
        @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int pageSize, Authentication auth) {
        return employees.list(PhaseActor.from(auth), q, status, role, page, pageSize);
    }

    @GetMapping("/employees/{id}")
    ApiResponse<EmployeeSummary> employee(@PathVariable long id, Authentication auth) {
        return ApiResponse.ok(employees.find(id, PhaseActor.from(auth)));
    }

    @PostMapping("/employees")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<EmployeeSummary> createEmployee(@Valid @RequestBody EmployeeCreate input, Authentication auth) {
        return ApiResponse.ok(employees.create(input, PhaseActor.from(auth)));
    }

    @PatchMapping("/employees/{id}")
    ApiResponse<EmployeeSummary> editEmployee(@PathVariable long id, @RequestBody ObjectNode changes, Authentication auth) {
        return ApiResponse.ok(employees.update(id, changes, PhaseActor.from(auth)));
    }

    @DeleteMapping("/employees/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void archiveEmployee(@PathVariable long id, Authentication auth) {
        employees.archive(id, PhaseActor.from(auth));
    }
}
