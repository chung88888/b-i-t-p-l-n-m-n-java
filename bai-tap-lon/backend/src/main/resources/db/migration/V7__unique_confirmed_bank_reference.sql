ALTER TABLE payments
    ADD COLUMN confirmed_bank_reference VARCHAR(120) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_as_ci
        GENERATED ALWAYS AS (
            CASE WHEN method = 'BANK_TRANSFER' AND status = 'CONFIRMED' THEN TRIM(reference) ELSE NULL END
        ) STORED,
    ADD UNIQUE KEY uq_payments_confirmed_bank_reference (confirmed_bank_reference);
