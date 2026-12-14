package com.gymmanagement.commerce.retail;

import com.gymmanagement.finance.InvoiceStore.InvoiceSummary;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

final class RetailDtos {
    private RetailDtos() {}

    enum MovementType { RECEIPT, ISSUE, SALE, ADJUSTMENT }
    enum OrderStatus { PENDING, CANCELLED, COMPLETED }

    record CategoryWrite(@NotBlank @Size(max = 48) String code, @NotBlank @Size(max = 160) String name, Boolean isActive) {}
    record Category(String id, String code, String name, boolean isActive) {}

    record SupplierWrite(@NotBlank @Size(max = 48) String code, @NotBlank @Size(max = 160) String name,
        @Size(max = 32) String phone, @Email @Size(max = 254) String email, @Size(max = 255) String address, Boolean isActive) {}
    record Supplier(String id, String code, String name, String phone, String email, String address, boolean isActive) {}

    record ProductWrite(@NotBlank @Size(max = 48) String code, @NotBlank @Size(max = 160) String name,
        @NotNull @Positive Long categoryId, @Positive Long supplierId, @NotBlank String costVnd, @NotBlank String priceVnd,
        @PositiveOrZero Integer lowStockThreshold, Boolean isActive) {}
    record Product(String id, String code, String name, String categoryId, String categoryName, String supplierId,
        String supplierName, String costVnd, String priceVnd, long stockQuantity, LocalDate nearestExpiryOn,
        int lowStockThreshold, boolean isActive, boolean lowStock) {}

    record MovementWrite(@NotNull @Positive Long productId, @NotNull MovementType type,
        @NotNull @Positive Integer quantity, @Size(max = 500) String reason, @Size(max = 48) String lotCode,
        @Positive Long supplierId, LocalDate expiresOn, String unitCostVnd) {}
    record Movement(String id, String productId, String productName, String lotId, String lotCode, String type,
        int quantityDelta, String unitCostVnd, String reason, Instant createdAt, LocalDate expiresOn, String orderDetailId) {}

    record OrderWrite(@Positive Long memberId, @NotNull @Size(min = 1, max = 100) List<@NotNull @Valid LineWrite> items) {}
    record LineWrite(@NotNull @Positive Long productId, @NotNull @Positive Integer quantity) {}
    record OrderLine(String id, String productId, String productName, String unitPriceVnd, int quantity, String lineTotalVnd) {}
    record Order(String id, String code, String orderNo, String memberId, String memberName, String status, Instant createdAt,
        String totalVnd, List<OrderLine> items, InvoiceSummary invoice) {}
    record CancelOrder(@Size(max = 500) String reason) {}
}
