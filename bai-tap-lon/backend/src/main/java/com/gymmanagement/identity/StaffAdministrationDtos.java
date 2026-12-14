package com.gymmanagement.identity;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

final class StaffAdministrationDtos {
    private StaffAdministrationDtos() {}

    enum AccountRole { ADMIN, MANAGER, STAFF, TRAINER, MEMBER }
    enum EmployeeStatus { ACTIVE, INACTIVE, ARCHIVED }

    record UserCreate(
        @NotBlank @Size(max = 180) String fullName,
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(min = 8, max = 72) String password,
        @NotNull @Size(min = 1, max = 5) Set<@NotNull AccountRole> roles) {}

    record UserPatch(@NotBlank @Size(max = 180) String fullName,
                     @NotNull @Size(min = 1, max = 5) Set<@NotNull AccountRole> roles,
                     @NotNull Boolean isActive) {}

    record UserSummary(String id, String fullName, String email, List<AccountRole> roles, boolean isActive) {}

    record EmployeeCreate(@NotNull @Positive Long userId,
                          @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{1,48}") String code,
                          @Pattern(regexp = "\\+?[0-9]{8,15}") String phone,
                          @Size(max = 120) String jobTitle,
                          @NotNull LocalDate hiredOn, EmployeeStatus status) {}
    record EmployeePatch(@NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{1,48}") String code,
                         @Pattern(regexp = "\\+?[0-9]{8,15}") String phone,
                         @Size(max = 120) String jobTitle,
                         @NotNull LocalDate hiredOn, @NotNull EmployeeStatus status) {}
    record EmployeeSummary(String id, String userId, String code, String fullName, String email, String phone,
                           String jobTitle, LocalDate hiredOn, EmployeeStatus status, List<AccountRole> roles,
                           boolean accountActive) {}
}
