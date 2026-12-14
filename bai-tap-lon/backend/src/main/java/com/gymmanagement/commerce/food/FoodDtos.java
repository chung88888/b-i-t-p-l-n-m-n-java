package com.gymmanagement.commerce.food;

import com.gymmanagement.common.ApiException;
import com.gymmanagement.finance.InvoiceStore.InvoiceSummary;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;

final class FoodDtos {
    static final String ID = "[1-9][0-9]{0,18}";
    static final String CODE = "[A-Za-z0-9_-]{1,48}";

    private FoodDtos() {}

    enum State { PENDING, CONFIRMED, PREPARING, READY, COMPLETED, CANCELLED }
    enum Movement { RECEIPT, ISSUE, ADJUSTMENT, SALE }

    record CategoryWrite(@NotBlank @Pattern(regexp = CODE) String code,
                         @NotBlank @Size(max = 160) String name, @NotNull Boolean isActive) {}
    record Category(String id, String code, String name, boolean isActive) {
        CategoryWrite values() { return new CategoryWrite(code, name, isActive); }
    }

    record ItemWrite(@NotBlank @Pattern(regexp = CODE) String code, @NotBlank @Size(max = 160) String name,
        @NotBlank @Size(max = 4000) String description, @Size(max = 2048) String imageUrl,
        @NotEmpty @Size(max = 20) List<@NotNull @Pattern(regexp = ID) String> categoryIds,
        @NotBlank @Pattern(regexp = ID) String priceVnd,
        @NotNull @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal calories,
        @NotNull @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal proteinG,
        @NotNull @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal carbohydrateG,
        @NotNull @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal fatG,
        @NotNull Boolean tracksStock, @NotNull Boolean isAvailable) {}

    record Item(String id, String code, String name, String description, String imageUrl, List<String> categoryIds,
        String priceVnd, BigDecimal calories, BigDecimal proteinG, BigDecimal carbohydrateG, BigDecimal fatG,
        boolean tracksStock, boolean isAvailable, Integer stockQuantity) {
        ItemWrite values() {
            return new ItemWrite(code, name, description, imageUrl, categoryIds, priceVnd, calories, proteinG,
                carbohydrateG, fatG, tracksStock, isAvailable);
        }
    }

    record MovementWrite(@NotBlank @Pattern(regexp = ID) String foodItemId, @NotNull Movement type,
                         @NotNull @Min(1) @Max(1_000_000) Integer quantity, @Size(max = 500) String reason) {}
    record MovementRow(String id, String foodItemId, String foodItemName, Movement type, int quantity,
                       int quantityDelta, String reason, Instant createdAt) {}

    record LineWrite(@NotBlank @Pattern(regexp = ID) String foodItemId, @NotNull @Min(1) @Max(100) Integer quantity) {}
    record OrderWrite(@Pattern(regexp = ID) String memberId, @NotNull Instant pickupAt,
                      @NotEmpty @Size(max = 50) List<@NotNull @Valid LineWrite> items) {}
    record Change(@NotNull State toStatus, @Size(max = 500) String reason) {}
    record Cancel(@Size(max = 500) String reason) {}

    record Line(String id, String foodItemId, String foodName, String unitPriceVnd, int quantity,
                BigDecimal calories, BigDecimal proteinG, BigDecimal carbohydrateG, BigDecimal fatG) {}
    record Order(String id, String code, String memberId, String memberName, Instant pickupAt, State status,
                 Instant statusChangedAt, Instant createdAt, String totalVnd, BigDecimal totalCalories,
                 BigDecimal totalProteinG, BigDecimal totalCarbohydrateG, BigDecimal totalFatG,
                 List<Line> items, InvoiceSummary invoice) {}

    static long id(String raw) {
        try {
            long id = Long.parseLong(raw);
            if (id > 0) {
                return id;
            }
        } catch (NumberFormatException invalid) {
            // Return the same response for an ID outside BIGINT range.
        }
        throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR", "Mã định danh không hợp lệ.");
    }

    static ApiException invalid(String detail) {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR", detail);
    }

    static ApiException missing(String message) {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", message);
    }

    static ApiException conflict(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }

    static ApiException forbidden() {
        return new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Bạn không có quyền thực hiện thao tác này.");
    }
}
