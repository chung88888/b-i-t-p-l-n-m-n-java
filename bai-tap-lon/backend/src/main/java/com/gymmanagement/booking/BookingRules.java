package com.gymmanagement.booking;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.gymmanagement.common.ApiException;
import jakarta.validation.Validator;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import org.springframework.http.HttpStatus;

final class BookingRules {
    private BookingRules() {}

    static ApiException invalid(String message) {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR", message);
    }

    static ApiException missing() {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy tài nguyên lịch tập.");
    }

    static ApiException conflict(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }

    static void interval(Instant startAt, Instant endAt) {
        if (startAt == null || endAt == null || !startAt.isBefore(endAt)) {
            throw invalid("Giờ kết thúc phải sau giờ bắt đầu.");
        }
        if (!startAt.equals(startAt.truncatedTo(ChronoUnit.MICROS))
            || !endAt.equals(endAt.truncatedTo(ChronoUnit.MICROS))) {
            throw invalid("Thời gian chỉ hỗ trợ tối đa sáu chữ số ở phần thập phân của giây.");
        }
    }

    static void future(Instant startAt, Instant now) {
        if (!startAt.isAfter(now)) {
            throw conflict("ILLEGAL_TRANSITION", "Giờ bắt đầu phải ở tương lai.");
        }
    }

    static void addRange(StringBuilder where, Map<String, Object> args, String startsColumn, String endsColumn,
                         Instant from, Instant to) {
        if (from != null && to != null) {
            interval(from, to);
        }
        if (from != null) {
            args.put("fromTime", timestamp(from));
            where.append(" AND ").append(endsColumn).append(" > :fromTime");
        }
        if (to != null) {
            args.put("toTime", timestamp(to));
            where.append(" AND ").append(startsColumn).append(" < :toTime");
        }
    }

    static Timestamp timestamp(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    static Long id(String value) {
        return value == null ? null : Long.valueOf(value);
    }

    static BigDecimal exactMoney(BigDecimal amount) {
        if (amount == null || amount.signum() < 0 || amount.stripTrailingZeros().scale() > 0
            || amount.compareTo(new BigDecimal("9999999999999999999")) > 0) {
            throw invalid("Lương phải là số nguyên VND không âm.");
        }
        return amount;
    }

    static <T> T patch(T current, ObjectNode updates, Class<T> type, ObjectMapper json, Validator validator) {
        ObjectNode merged = json.valueToTree(current);
        updates.fieldNames().forEachRemaining(field -> {
            if (!merged.has(field)) {
                throw invalid("Trường không được phép cập nhật: " + field);
            }
        });
        merged.setAll(updates);
        try {
            T input = json.treeToValue(merged, type);
            var violations = validator.validate(input);
            if (!violations.isEmpty()) {
                var violation = violations.iterator().next();
                throw invalid(violation.getPropertyPath() + " " + violation.getMessage());
            }
            return input;
        } catch (JsonProcessingException exception) {
            throw invalid("Dữ liệu cập nhật không đúng định dạng.");
        }
    }
}
