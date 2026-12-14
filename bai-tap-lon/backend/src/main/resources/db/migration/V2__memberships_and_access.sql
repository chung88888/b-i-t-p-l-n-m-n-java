CREATE TABLE membership_plans (
    id BIGINT NOT NULL AUTO_INCREMENT,
    code VARCHAR(48) NOT NULL,
    name VARCHAR(160) NOT NULL,
    description TEXT,
    duration_value INT NOT NULL,
    duration_unit VARCHAR(8) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    list_price DECIMAL(19,0) NOT NULL,
    pt_session_limit INT,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_membership_plans_code (code),
    CONSTRAINT ck_membership_plans_duration CHECK (duration_value > 0 AND duration_unit IN ('DAY', 'MONTH')),
    CONSTRAINT ck_membership_plans_price CHECK (list_price > 0),
    CONSTRAINT ck_membership_plans_pt_limit CHECK (pt_session_limit IS NULL OR pt_session_limit > 0),
    CONSTRAINT ck_membership_plans_active CHECK (is_active IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE membership_plan_entitlements (
    plan_id BIGINT NOT NULL,
    service_code VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (plan_id, service_code),
    CONSTRAINT fk_membership_plan_entitlements_plan FOREIGN KEY (plan_id)
        REFERENCES membership_plans (id) ON DELETE CASCADE,
    CONSTRAINT ck_membership_plan_entitlements_service CHECK (service_code IN (
        'GYM', 'PT', 'YOGA', 'GROUP_GYM', 'ZUMBA', 'BOXING'
    ))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE membership_plan_access_hours (
    id BIGINT NOT NULL AUTO_INCREMENT,
    plan_id BIGINT NOT NULL,
    weekday TINYINT NOT NULL,
    opens_minute SMALLINT NOT NULL,
    closes_minute SMALLINT NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_membership_plan_hours_day_start (plan_id, weekday, opens_minute),
    CONSTRAINT fk_membership_plan_hours_plan FOREIGN KEY (plan_id)
        REFERENCES membership_plans (id) ON DELETE CASCADE,
    CONSTRAINT ck_membership_plan_hours_window CHECK (
        weekday BETWEEN 1 AND 7 AND opens_minute >= 0 AND closes_minute <= 1440
        AND opens_minute < closes_minute
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE member_memberships (
    id BIGINT NOT NULL AUTO_INCREMENT,
    member_id BIGINT NOT NULL,
    plan_id BIGINT NOT NULL,
    predecessor_id BIGINT,
    starts_on DATE NOT NULL,
    ends_on_exclusive DATE NOT NULL,
    status VARCHAR(24) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'PENDING_PAYMENT',
    session_limit INT,
    plan_snapshot JSON NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_member_memberships_id_owner (id, member_id),
    KEY ix_member_memberships_owner_effective (member_id, status, starts_on, ends_on_exclusive),
    KEY ix_member_memberships_status_expiry (status, ends_on_exclusive),
    CONSTRAINT fk_member_memberships_member FOREIGN KEY (member_id) REFERENCES members (id),
    CONSTRAINT fk_member_memberships_plan FOREIGN KEY (plan_id) REFERENCES membership_plans (id),
    CONSTRAINT fk_member_memberships_predecessor FOREIGN KEY (predecessor_id) REFERENCES member_memberships (id),
    CONSTRAINT ck_member_memberships_status CHECK (status IN (
        'PENDING_PAYMENT', 'ACTIVE', 'SUPERSEDED', 'TRANSFERRED', 'CANCELLED'
    )),
    CONSTRAINT ck_member_memberships_dates CHECK (starts_on <= ends_on_exclusive AND (
        status IN ('SUPERSEDED', 'TRANSFERRED', 'CANCELLED') OR starts_on < ends_on_exclusive
    )),
    CONSTRAINT ck_member_memberships_session_limit CHECK (session_limit IS NULL OR session_limit >= 0),
    CONSTRAINT ck_member_memberships_snapshot CHECK (JSON_TYPE(plan_snapshot) = 'OBJECT')
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE membership_transactions (
    id BIGINT NOT NULL AUTO_INCREMENT,
    membership_id BIGINT NOT NULL,
    related_membership_id BIGINT,
    actor_id BIGINT NOT NULL,
    type VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    effective_on DATE NOT NULL,
    reason VARCHAR(500),
    event_payload JSON NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY ix_membership_transactions_timeline (membership_id, created_at, id),
    KEY ix_membership_transactions_type_effective (type, effective_on),
    CONSTRAINT fk_membership_transactions_membership FOREIGN KEY (membership_id) REFERENCES member_memberships (id),
    CONSTRAINT fk_membership_transactions_related FOREIGN KEY (related_membership_id) REFERENCES member_memberships (id),
    CONSTRAINT fk_membership_transactions_actor FOREIGN KEY (actor_id) REFERENCES users (id),
    CONSTRAINT ck_membership_transactions_type CHECK (type IN (
        'PURCHASE', 'RENEWAL', 'UPGRADE', 'FREEZE', 'UNFREEZE', 'TRANSFER', 'CANCEL'
    )),
    CONSTRAINT ck_membership_transactions_payload CHECK (JSON_TYPE(event_payload) = 'OBJECT')
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE membership_freezes (
    id BIGINT NOT NULL AUTO_INCREMENT,
    membership_id BIGINT NOT NULL,
    starts_on DATE NOT NULL,
    ends_on_exclusive DATE NOT NULL,
    resumed_on DATE,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_membership_freezes_start (membership_id, starts_on),
    KEY ix_membership_freezes_range (membership_id, starts_on, ends_on_exclusive),
    CONSTRAINT fk_membership_freezes_membership FOREIGN KEY (membership_id) REFERENCES member_memberships (id),
    CONSTRAINT ck_membership_freezes_range CHECK (starts_on < ends_on_exclusive AND (
        resumed_on IS NULL OR (resumed_on >= starts_on AND resumed_on <= ends_on_exclusive)
    ))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE checkin_credentials (
    id BIGINT NOT NULL AUTO_INCREMENT,
    member_id BIGINT NOT NULL,
    token_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    used_at DATETIME(6),
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_checkin_credentials_id_owner (id, member_id),
    UNIQUE KEY uq_checkin_credentials_token (token_hash),
    KEY ix_checkin_credentials_owner_expiry (member_id, expires_at),
    CONSTRAINT fk_checkin_credentials_member FOREIGN KEY (member_id) REFERENCES members (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE checkins (
    id BIGINT NOT NULL AUTO_INCREMENT,
    member_id BIGINT NOT NULL,
    membership_id BIGINT NOT NULL,
    checked_by_user_id BIGINT NOT NULL,
    credential_id BIGINT,
    checked_in_at DATETIME(6) NOT NULL,
    method VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    request_key CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    request_fingerprint CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_checkins_actor_request (checked_by_user_id, request_key),
    UNIQUE KEY uq_checkins_credential (credential_id),
    KEY ix_checkins_member_time (member_id, checked_in_at),
    KEY ix_checkins_time (checked_in_at, id),
    CONSTRAINT fk_checkins_member FOREIGN KEY (member_id) REFERENCES members (id),
    CONSTRAINT fk_checkins_membership_owner FOREIGN KEY (membership_id, member_id)
        REFERENCES member_memberships (id, member_id),
    CONSTRAINT fk_checkins_actor FOREIGN KEY (checked_by_user_id) REFERENCES users (id),
    CONSTRAINT fk_checkins_credential_owner FOREIGN KEY (credential_id, member_id)
        REFERENCES checkin_credentials (id, member_id),
    CONSTRAINT ck_checkins_method CHECK (
        (method = 'MEMBER_CODE' AND credential_id IS NULL)
        OR (method = 'DEMO_QR' AND credential_id IS NOT NULL)
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
