package com.gymmanagement.booking;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.gymmanagement.common.PageResponse;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

final class BookingDtos {
    private BookingDtos() {}

    enum ClassType { YOGA, GROUP_GYM, ZUMBA, BOXING }
    enum Attendance { ATTENDED, COMPLETED, NO_SHOW }

    record TrainerWrite(@NotBlank @Size(max = 48) String code, @NotBlank @Size(max = 180) String fullName,
        @Size(max = 32) String phone, @Email @Size(max = 254) String email,
        @NotNull @Size(max = 20) List<@NotBlank @Size(max = 100) String> specialties,
        @NotNull @PositiveOrZero Integer yearsExperience,
        @NotNull @PositiveOrZero BigDecimal salaryVnd,
        @NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal commissionRate,
        Boolean isActive, @Positive Long userId) {}

    record RoomWrite(@NotBlank @Size(max = 48) String code, @NotBlank @Size(max = 160) String name,
        @NotNull @Positive Integer capacity, Boolean isActive) {}

    record AssignmentWrite(@NotNull @Positive Long memberId, @NotNull LocalDate startsOn, LocalDate endsOn) {}

    record ScheduleWrite(@NotNull Instant startAt, @NotNull Instant endAt) {}

    record ClassWrite(@NotBlank @Size(max = 160) String title, @NotNull ClassType type,
        @NotNull @Positive Long trainerId, @NotNull @Positive Long roomId, @NotNull Instant startAt,
        @NotNull Instant endAt, @NotNull @Positive Integer capacity) {}

    record ParticipantWrite(@Positive Long memberId) {}

    record PtWrite(@NotNull @Positive Long trainerId, @Positive Long roomId, @NotNull Instant startAt,
        @NotNull Instant endAt, @Positive Long memberId) {}

    record CancelWrite(@Size(max = 500) String reason) {}

    record AttendanceWrite(@NotNull Attendance status) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Trainer(String id, String code, String fullName, String phone, String email, List<String> specialties,
        int yearsExperience, String salaryVnd, BigDecimal commissionRate, boolean isActive, String userId) {}

    record Room(String id, String code, String name, int capacity, boolean isActive) {}

    record Assignment(String id, String trainerId, String memberId, String memberName, LocalDate startsOn,
        LocalDate endsOn) {}

    record Schedule(String id, String trainerId, Instant startAt, Instant endAt, String status) {}

    record GroupClass(String id, String title, String type, String trainerId, String trainerName, String roomId,
        String roomName, Instant startAt, Instant endAt, int capacity, long bookedCount, String status) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Booking(String id, String memberId, String memberName, String trainerId, String trainerName,
        Instant startAt, Instant endAt, String status, String classId, String roomId, String membershipId,
        String title, String type) {}

    record PageRequest(int page, int pageSize) {
        PageRequest {
            PageResponse.offset(page, pageSize);
        }

        int offset() {
            return PageResponse.offset(page, pageSize);
        }
    }

    record HistoryFilters(Long memberId, Long trainerId, Instant from, Instant to, String status) {}
}
