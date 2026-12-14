package com.gymmanagement.equipment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;

final class EquipmentDtos {

    private EquipmentDtos() {}

    enum Status { AVAILABLE, BROKEN, IN_MAINTENANCE, RETIRED }

    record Write(@Size(max = 48) String code, @Size(max = 160) String name, @Size(max = 48) String type,
                 LocalDate purchasedOn, @Pattern(regexp = "0|[1-9][0-9]{0,18}") String costVnd,
                 Status status, LocalDate nextMaintenanceOn, @Positive Long roomId) {}

    record Item(String id, String code, String name, String type, LocalDate purchasedOn, String costVnd, Status status,
                LocalDate nextMaintenanceOn, String roomId, String roomName, boolean maintenanceDue) {}

    record FaultWrite(@NotBlank @Size(max = 1000) String description, Instant reportedAt) {}

    enum WorkType { MAINTENANCE, REPAIR }

    record ScheduleWrite(Instant scheduledAt, @NotBlank @Size(max = 1000) String description,
                         @Pattern(regexp = "0|[1-9][0-9]{0,18}") String estimatedCostVnd, WorkType type) {}

    record CompletionWrite(Instant finishedAt, @Pattern(regexp = "0|[1-9][0-9]{0,18}") String actualCostVnd,
                           @NotBlank @Size(max = 1000) String result, LocalDate nextMaintenanceOn) {}

    record Work(String id, String equipmentId, String type, String status, Instant scheduledAt, Instant finishedAt,
                String estimatedCostVnd, String actualCostVnd, String description, String result,
                LocalDate nextMaintenanceOn) {}
}
