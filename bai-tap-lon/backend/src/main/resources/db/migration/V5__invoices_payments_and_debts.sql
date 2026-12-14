CREATE TABLE invoices (
    id BIGINT NOT NULL AUTO_INCREMENT,
    invoice_no VARCHAR(48) NOT NULL,
    membership_transaction_id BIGINT,
    order_id BIGINT,
    food_order_id BIGINT,
    total_amount DECIMAL(19,0) NOT NULL,
    revenue_category VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    status VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'OPEN',
    issued_at DATETIME(6) NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_invoices_number (invoice_no),
    UNIQUE KEY uq_invoices_membership_transaction (membership_transaction_id),
    UNIQUE KEY uq_invoices_retail_order (order_id),
    UNIQUE KEY uq_invoices_food_order (food_order_id),
    KEY ix_invoices_category_issue (revenue_category, issued_at, id),
    KEY ix_invoices_status_issue (status, issued_at, id),
    CONSTRAINT fk_invoices_membership_transaction FOREIGN KEY (membership_transaction_id) REFERENCES membership_transactions (id),
    CONSTRAINT fk_invoices_retail_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT fk_invoices_food_order FOREIGN KEY (food_order_id) REFERENCES food_orders (id),
    CONSTRAINT ck_invoices_amount CHECK (total_amount > 0),
    CONSTRAINT ck_invoices_status CHECK (status IN ('OPEN', 'PARTIALLY_PAID', 'PAID', 'VOID')),
    CONSTRAINT ck_invoices_source CHECK (
        (revenue_category IN ('MEMBERSHIP', 'PT') AND membership_transaction_id IS NOT NULL AND order_id IS NULL AND food_order_id IS NULL)
        OR (revenue_category = 'RETAIL' AND membership_transaction_id IS NULL AND order_id IS NOT NULL AND food_order_id IS NULL)
        OR (revenue_category = 'FOOD' AND membership_transaction_id IS NULL AND order_id IS NULL AND food_order_id IS NOT NULL)
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE payments (
    id BIGINT NOT NULL AUTO_INCREMENT,
    invoice_id BIGINT NOT NULL,
    recorded_by_user_id BIGINT NOT NULL,
    amount DECIMAL(19,0) NOT NULL,
    method VARCHAR(24) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    status VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    confirmed_at DATETIME(6),
    idempotency_key VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    request_fingerprint CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    reference VARCHAR(120),
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_payments_invoice_idempotency (invoice_id, idempotency_key),
    KEY ix_payments_status_confirmation (status, confirmed_at, id),
    KEY ix_payments_invoice_status (invoice_id, status),
    CONSTRAINT fk_payments_invoice FOREIGN KEY (invoice_id) REFERENCES invoices (id),
    CONSTRAINT fk_payments_actor FOREIGN KEY (recorded_by_user_id) REFERENCES users (id),
    CONSTRAINT ck_payments_amount CHECK (amount > 0),
    CONSTRAINT ck_payments_method CHECK (
        method = 'CASH' OR (method = 'BANK_TRANSFER' AND reference IS NOT NULL AND CHAR_LENGTH(TRIM(reference)) > 0)
    ),
    CONSTRAINT ck_payments_confirmation CHECK (
        (status = 'CONFIRMED' AND confirmed_at IS NOT NULL)
        OR (status = 'FAILED' AND confirmed_at IS NULL)
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE debts (
    id BIGINT NOT NULL AUTO_INCREMENT,
    invoice_id BIGINT NOT NULL,
    due_on DATE,
    status VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'OPEN',
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_debts_invoice (invoice_id),
    KEY ix_debts_status_due (status, due_on, id),
    CONSTRAINT fk_debts_invoice FOREIGN KEY (invoice_id) REFERENCES invoices (id),
    CONSTRAINT ck_debts_status CHECK (status IN ('OPEN', 'SETTLED', 'VOID'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
