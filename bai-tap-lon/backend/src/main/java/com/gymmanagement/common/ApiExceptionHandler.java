package com.gymmanagement.common;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiErrorResponse> handleApiException(ApiException error) {
        return response(error.status(), error.code(), error.getMessage(), Map.of());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleValidation(MethodArgumentNotValidException error) {
        Map<String, List<String>> fields = new LinkedHashMap<>();
        error.getBindingResult().getFieldErrors().forEach(field ->
                fields.computeIfAbsent(field.getField(), ignored -> new ArrayList<>())
                        .add(field.getDefaultMessage()));
        return response(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR", "Dữ liệu không hợp lệ.", fields);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, TypeMismatchException.class})
    public ResponseEntity<ApiErrorResponse> handleMalformedRequest() {
        return response(HttpStatus.BAD_REQUEST, "MALFORMED_REQUEST", "Nội dung yêu cầu không hợp lệ.", Map.of());
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> handleDenied() {
        return response(HttpStatus.FORBIDDEN, "FORBIDDEN", "Bạn không có quyền thực hiện thao tác này.", Map.of());
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiErrorResponse> handleAuthentication() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).header("WWW-Authenticate", "Bearer")
                .body(ApiErrorResponse.of("UNAUTHORIZED", "Vui lòng đăng nhập.", Map.of(),
                        UUID.randomUUID().toString()));
    }

    private ResponseEntity<ApiErrorResponse> handleFrameworkError(ErrorResponse error) {
        if (error.getStatusCode().isSameCodeAs(HttpStatus.NOT_FOUND)) {
            return response(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy tài nguyên.", Map.of());
        }
        return ResponseEntity.status(error.getStatusCode()).headers(error.getHeaders())
                .body(ApiErrorResponse.of("REQUEST_ERROR", "Không xử lý được yêu cầu.", Map.of(),
                        UUID.randomUUID().toString()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleUnexpected(Exception error) {
        if (error instanceof ErrorResponse frameworkError && !frameworkError.getStatusCode().is5xxServerError()) {
            return handleFrameworkError(frameworkError);
        }
        String requestId = UUID.randomUUID().toString();
        LOGGER.error("Unhandled API error requestId={} type={}", requestId, error.getClass().getName());
        return ResponseEntity.internalServerError().body(ApiErrorResponse.of(
                "INTERNAL_ERROR", "Đã xảy ra lỗi hệ thống.", Map.of(), requestId));
    }

    private ResponseEntity<ApiErrorResponse> response(
            HttpStatus status, String code, String message, Map<String, List<String>> fields) {
        return ResponseEntity.status(status)
                .body(ApiErrorResponse.of(code, message, fields, UUID.randomUUID().toString()));
    }
}
