package com.gymmanagement.members;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;

final class HealthRecordDtos {

    private HealthRecordDtos() {}

    record Write(
        @NotNull(message = "Vui lòng nhập thời điểm đo.") Instant measuredAt,
        @Digits(integer = 3, fraction = 2) @DecimalMin(value = "0", inclusive = false)
        @DecimalMax("300") BigDecimal heightCm,
        @Digits(integer = 3, fraction = 2) @DecimalMin(value = "0", inclusive = false)
        @DecimalMax("999") BigDecimal weightKg,
        @Digits(integer = 3, fraction = 2) @DecimalMin("0") @DecimalMax("100") BigDecimal bodyFatPercent,
        @Digits(integer = 3, fraction = 2) @DecimalMin("0") @DecimalMax("999") BigDecimal muscleMassKg,
        @Size(max = 2000) String healthNotes,
        @Size(max = 500) String healthStatus) {

        Payload payload() {
            return new Payload(heightCm, weightKg, bodyFatPercent, muscleMassKg, clean(healthNotes), clean(healthStatus));
        }

        private static String clean(String value) {
            return value == null || value.isBlank() ? null : value.strip();
        }
    }

    record Payload(BigDecimal heightCm, BigDecimal weightKg, BigDecimal bodyFatPercent, BigDecimal muscleMassKg,
                   String healthNotes, String healthStatus) {

        boolean isEmpty() {
            return heightCm == null && weightKg == null && bodyFatPercent == null && muscleMassKg == null
                && healthNotes == null && healthStatus == null;
        }
    }

    record Summary(String id, String memberId, Instant measuredAt,
                   BigDecimal heightCm, BigDecimal weightKg, BigDecimal bodyFatPercent, BigDecimal muscleMassKg,
                   @JsonInclude(JsonInclude.Include.NON_NULL) String healthNotes,
                   @JsonInclude(JsonInclude.Include.NON_NULL) String healthStatus) {

        static Summary from(long id, long memberId, Instant measuredAt, Payload payload, boolean measurementsOnly) {
            return new Summary(Long.toString(id), Long.toString(memberId), measuredAt, payload.heightCm(),
                payload.weightKg(), payload.bodyFatPercent(), payload.muscleMassKg(),
                measurementsOnly ? null : payload.healthNotes(), measurementsOnly ? null : payload.healthStatus());
        }
    }
}
