CREATE TABLE equipment (
    id BIGINT NOT NULL AUTO_INCREMENT,
    room_id BIGINT,
    code VARCHAR(48) NOT NULL,
    name VARCHAR(160) NOT NULL,
    equipment_type VARCHAR(48) NOT NULL,
    purchased_on DATE,
    purchase_price DECIMAL(19,0),
    status VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'AVAILABLE',
    next_maintenance_on DATE,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_equipment_code (code),
    KEY ix_equipment_status_maintenance (status, next_maintenance_on, id),
    CONSTRAINT fk_equipment_room FOREIGN KEY (room_id) REFERENCES rooms (id),
    CONSTRAINT ck_equipment_price CHECK (purchase_price IS NULL OR purchase_price >= 0),
    CONSTRAINT ck_equipment_status CHECK (status IN ('AVAILABLE', 'BROKEN', 'IN_MAINTENANCE', 'RETIRED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE maintenance_records (
    id BIGINT NOT NULL AUTO_INCREMENT,
    equipment_id BIGINT NOT NULL,
    created_by_user_id BIGINT NOT NULL,
    completed_by_user_id BIGINT,
    type VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    status VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    scheduled_at DATETIME(6) NOT NULL,
    finished_at DATETIME(6),
    estimated_cost DECIMAL(19,0),
    actual_cost DECIMAL(19,0),
    description VARCHAR(1000) NOT NULL,
    result VARCHAR(1000),
    next_maintenance_on DATE,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY ix_maintenance_records_equipment_time (equipment_id, scheduled_at, id),
    KEY ix_maintenance_records_status_time (status, scheduled_at),
    CONSTRAINT fk_maintenance_records_equipment FOREIGN KEY (equipment_id) REFERENCES equipment (id),
    CONSTRAINT fk_maintenance_records_creator FOREIGN KEY (created_by_user_id) REFERENCES users (id),
    CONSTRAINT fk_maintenance_records_completer FOREIGN KEY (completed_by_user_id) REFERENCES users (id),
    CONSTRAINT ck_maintenance_records_type CHECK (type IN ('FAULT', 'MAINTENANCE', 'REPAIR')),
    CONSTRAINT ck_maintenance_records_status CHECK (status IN ('REPORTED', 'SCHEDULED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED')),
    CONSTRAINT ck_maintenance_records_cost CHECK (
        (estimated_cost IS NULL OR estimated_cost >= 0) AND (actual_cost IS NULL OR actual_cost >= 0)
    ),
    CONSTRAINT ck_maintenance_records_completion CHECK (
        (status = 'COMPLETED' AND finished_at IS NOT NULL AND completed_by_user_id IS NOT NULL)
        OR (status <> 'COMPLETED' AND finished_at IS NULL AND completed_by_user_id IS NULL)
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE notifications (
    id BIGINT NOT NULL AUTO_INCREMENT,
    recipient_user_id BIGINT NOT NULL,
    type VARCHAR(48) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    title VARCHAR(180) NOT NULL,
    message VARCHAR(1000) NOT NULL,
    related_object_type VARCHAR(48) CHARACTER SET ascii,
    related_object_id BIGINT,
    dedupe_key VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    read_at DATETIME(6),
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_notifications_recipient_dedupe (recipient_user_id, dedupe_key),
    KEY ix_notifications_recipient_read_time (recipient_user_id, read_at, created_at, id),
    CONSTRAINT fk_notifications_recipient FOREIGN KEY (recipient_user_id) REFERENCES users (id),
    CONSTRAINT ck_notifications_related_object CHECK ((related_object_type IS NULL) = (related_object_id IS NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE audit_logs (
    id BIGINT NOT NULL AUTO_INCREMENT,
    actor_user_id BIGINT,
    action VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    object_type VARCHAR(48) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    object_id BIGINT,
    outcome VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    trace_id VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin,
    metadata JSON,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY ix_audit_logs_target_time (object_type, object_id, created_at),
    KEY ix_audit_logs_actor_time (actor_user_id, created_at),
    CONSTRAINT fk_audit_logs_actor FOREIGN KEY (actor_user_id) REFERENCES users (id),
    CONSTRAINT ck_audit_logs_metadata CHECK (metadata IS NULL OR JSON_TYPE(metadata) = 'OBJECT')
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE gym_settings (
    id BIGINT NOT NULL AUTO_INCREMENT,
    setting_key VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    setting_value JSON NOT NULL,
    updated_by_user_id BIGINT NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_gym_settings_key (setting_key),
    CONSTRAINT fk_gym_settings_actor FOREIGN KEY (updated_by_user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE club_opening_hours (
    id BIGINT NOT NULL AUTO_INCREMENT,
    weekday TINYINT NOT NULL,
    opens_minute SMALLINT NOT NULL,
    closes_minute SMALLINT NOT NULL,
    updated_by_user_id BIGINT NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_club_opening_hours_day_start (weekday, opens_minute),
    CONSTRAINT fk_club_opening_hours_actor FOREIGN KEY (updated_by_user_id) REFERENCES users (id),
    CONSTRAINT ck_club_opening_hours_window CHECK (
        weekday BETWEEN 1 AND 7 AND opens_minute >= 0 AND closes_minute <= 1440
        AND opens_minute < closes_minute
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
