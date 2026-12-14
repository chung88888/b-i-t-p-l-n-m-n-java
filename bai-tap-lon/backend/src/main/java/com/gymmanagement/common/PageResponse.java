package com.gymmanagement.common;

import java.util.List;
import org.springframework.http.HttpStatus;

public record PageResponse<T>(List<T> data, Pagination pagination) {

    public static int offset(int page, int pageSize) {
        if (page < 1 || pageSize < 1 || pageSize > 100 || (long) (page - 1) * pageSize > Integer.MAX_VALUE) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR", "Phân trang không hợp lệ.");
        }
        return (page - 1) * pageSize;
    }

    public static <T> PageResponse<T> of(List<T> data, int page, int pageSize, long totalItems) {
        offset(page, pageSize);
        long totalPages = totalItems / pageSize + (totalItems % pageSize == 0 ? 0 : 1);
        return new PageResponse<>(data, new Pagination(page, pageSize, totalItems, totalPages));
    }

    public record Pagination(int page, int pageSize, long totalItems, long totalPages) {}
}
