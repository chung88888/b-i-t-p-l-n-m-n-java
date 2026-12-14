package com.gymmanagement.commerce.retail;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class StockAllocation {
    private StockAllocation() {}

    static List<Take> select(int quantity, LocalDate today, List<Lot> lots) {
        List<Lot> eligible = lots.stream()
            .filter(lot -> lot.quantity() > 0 && (lot.expiresOn() == null || !lot.expiresOn().isBefore(today)))
            .sorted(Comparator.comparing(Lot::expiresOn, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparingLong(Lot::id))
            .toList();
        var selections = new ArrayList<Take>();
        int remaining = quantity;
        for (Lot lot : eligible) {
            int amount = Math.min(lot.quantity(), remaining);
            selections.add(new Take(lot, amount));
            remaining -= amount;
            if (remaining == 0) {
                return selections;
            }
        }
        throw RetailRules.conflict("INSUFFICIENT_STOCK", "Tồn khả dụng chưa hết hạn không đủ.");
    }

    record Lot(long id, LocalDate expiresOn, int quantity, BigDecimal unitCost) {}
    record Take(Lot lot, int quantity) {}
}
