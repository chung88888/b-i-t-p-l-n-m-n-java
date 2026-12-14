package com.gymmanagement.common;

import java.util.List;
import java.util.Map;

public record ApiErrorResponse(Error error) {

    public static ApiErrorResponse of(
            String code, String message, Map<String, List<String>> fields, String requestId) {
        return new ApiErrorResponse(new Error(code, message, fields, requestId));
    }

    public record Error(String code, String message, Map<String, List<String>> fields, String requestId) {}
}
