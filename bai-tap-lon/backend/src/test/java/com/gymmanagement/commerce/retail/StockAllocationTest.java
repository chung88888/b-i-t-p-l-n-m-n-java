package com.gymmanagement.commerce.retail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.gymmanagement.common.ApiException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class StockAllocationTest {
    @Test
    void usesLotsInExpiryOrderWithUndatedLotsLastAndExcludesExpired() {
        LocalDate today = LocalDate.of(2040, 1, 3);
        var expired = lot(1, today.minusDays(1), 50);
        var availableLater = lot(2, today.plusDays(7), 2);
        var undated = lot(3, null, 3);
        var expiresToday = lot(4, today, 3);
        assertThat(StockAllocation.select(6, today, List.of(expired, availableLater, undated, expiresToday)))
            .containsExactly(new StockAllocation.Take(expiresToday, 3), new StockAllocation.Take(availableLater, 2),
                new StockAllocation.Take(undated, 1));
    }

    @Test
    void rejectsOrderWhenExpiryLeavesTooLittleStock() {
        LocalDate today = LocalDate.of(2040, 1, 3);
        assertThatThrownBy(() -> StockAllocation.select(5, today, List.of(
            lot(1, today.minusDays(1), 50), lot(2, today.plusDays(1), 4)
        ))).isInstanceOfSatisfying(ApiException.class, error -> assertThat(error.code()).isEqualTo("INSUFFICIENT_STOCK"));
    }

    private static StockAllocation.Lot lot(long id, LocalDate expiresOn, int quantity) {
        return new StockAllocation.Lot(id, expiresOn, quantity, BigDecimal.TEN);
    }
}
