package com.gymmanagement.commerce.retail;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.gymmanagement.common.ApiException;
import jakarta.validation.Validator;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Map;
import org.springframework.http.HttpStatus;

final class RetailRules {
    static final ZoneId CLUB_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private RetailRules() {}

    static ApiException invalid(String message) {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR", message);
    }

    static ApiException missing() {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy dữ liệu bán hàng hoặc kho.");
    }

    static ApiException conflict(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }

    static BigDecimal money(String amount, boolean canBeZero) {
        if (amount == null || !amount.matches("0|[1-9][0-9]{0,18}") || !canBeZero && "0".equals(amount)) {
            throw invalid("Số tiền VND phải là số nguyên hợp lệ.");
        }
        return new BigDecimal(amount);
    }

    static String nullable(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    static void dateRange(StringBuilder where, Map<String, Object> params, String column, String from, String to) {
        try {
            var first = from == null ? null : java.time.LocalDate.parse(from);
            var last = to == null ? null : java.time.LocalDate.parse(to);
            if (first != null && last != null && first.isAfter(last)) {
                throw invalid("Ngày bắt đầu không thể sau ngày kết thúc.");
            }
            if (first != null) {
                params.put("from", Timestamp.from(first.atStartOfDay(CLUB_ZONE).toInstant()));
                where.append(" AND ").append(column).append(" >= :from");
            }
            if (last != null) {
                params.put("to", Timestamp.from(last.plusDays(1).atStartOfDay(CLUB_ZONE).toInstant()));
                where.append(" AND ").append(column).append(" < :to");
            }
        } catch (java.time.DateTimeException error) {
            throw invalid("Khoảng ngày phải theo định dạng YYYY-MM-DD.");
        }
    }

    static <T> T patch(T current, ObjectNode updates, Class<T> type, ObjectMapper mapper, Validator validator) {
        ObjectNode merged = mapper.valueToTree(current);
        updates.fieldNames().forEachRemaining(field -> {
            if (!merged.has(field)) {
                throw invalid("Trường không được phép cập nhật: " + field);
            }
        });
        merged.setAll(updates);
        try {
            T input = mapper.treeToValue(merged, type);
            var violations = validator.validate(input);
            if (!violations.isEmpty()) {
                var violation = violations.iterator().next();
                throw invalid(violation.getPropertyPath() + " " + violation.getMessage());
            }
            return input;
        } catch (JsonProcessingException error) {
            throw invalid("Dữ liệu cập nhật không hợp lệ.");
        }
    }

    static Timestamp timestamp(Instant instant) {
        return Timestamp.from(instant);
    }
}
