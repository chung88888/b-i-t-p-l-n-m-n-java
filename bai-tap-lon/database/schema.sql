-- Bản SQL đồng bộ với Flyway V1–V7, dành cho schema MySQL 8.4 trống dùng độc lập.
-- Chọn schema đích trước khi chạy. Ứng dụng thông thường khởi tạo schema bằng Flyway.
SET NAMES utf8mb4;
SET time_zone = '+00:00';

-- V1__identity_and_member_profiles.sql
CREATE TABLE users (
    id BIGINT NOT NULL AUTO_INCREMENT,
    email VARCHAR(254) COLLATE utf8mb4_0900_as_ci NOT NULL,
    password_hash VARCHAR(100) CHARACTER SET ascii NOT NULL,
    display_name VARCHAR(180) NOT NULL,
    status VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'ACTIVE',
    token_version BIGINT NOT NULL DEFAULT 0,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_users_email (email),
    CONSTRAINT ck_users_status CHECK (status IN ('ACTIVE', 'DISABLED')),
    CONSTRAINT ck_users_token_version CHECK (token_version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE roles (
    id BIGINT NOT NULL AUTO_INCREMENT,
    code VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    display_name VARCHAR(120) NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_roles_code (code),
    CONSTRAINT ck_roles_code CHECK (code IN ('ADMIN', 'MANAGER', 'STAFF', 'TRAINER', 'MEMBER'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO roles (code, display_name) VALUES
    ('ADMIN', 'Quản trị viên'),
    ('MANAGER', 'Quản lý'),
    ('STAFF', 'Nhân viên'),
    ('TRAINER', 'Huấn luyện viên'),
    ('MEMBER', 'Hội viên');

CREATE TABLE user_roles (
    user_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (user_id, role_id),
    KEY ix_user_roles_role_user (role_id, user_id),
    CONSTRAINT fk_user_roles_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_user_roles_role FOREIGN KEY (role_id) REFERENCES roles (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE staff_task_grants (
    user_id BIGINT NOT NULL,
    capability VARCHAR(40) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    granted_by_user_id BIGINT NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (user_id, capability),
    CONSTRAINT fk_staff_task_grants_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_staff_task_grants_actor FOREIGN KEY (granted_by_user_id) REFERENCES users (id),
    CONSTRAINT ck_staff_task_grants_capability CHECK (capability IN (
        'CHECKIN_WRITE', 'INVENTORY_WRITE', 'POS_WRITE', 'FOOD_ORDERS_MANAGE',
        'PAYMENTS_CONFIRM', 'HEALTH_RECORDS_WRITE'
    ))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE auth_sessions (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    jti_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    revoked_at DATETIME(6),
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_auth_sessions_jti_hash (jti_hash),
    KEY ix_auth_sessions_user_expiry (user_id, expires_at),
    CONSTRAINT fk_auth_sessions_user FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE password_reset_requests (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    handled_at DATETIME(6),
    handled_by_user_id BIGINT,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY ix_password_reset_requests_user_time (user_id, created_at, id),
    KEY ix_password_reset_requests_pending (handled_at, expires_at),
    CONSTRAINT fk_password_reset_requests_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_password_reset_requests_actor FOREIGN KEY (handled_by_user_id) REFERENCES users (id),
    CONSTRAINT ck_password_reset_requests_handler CHECK (
        (handled_at IS NULL) = (handled_by_user_id IS NULL)
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE password_reset_tokens (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    request_id BIGINT NOT NULL,
    token_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    used_at DATETIME(6),
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_password_reset_tokens_request (request_id),
    UNIQUE KEY uq_password_reset_tokens_hash (token_hash),
    KEY ix_password_reset_tokens_user_expiry (user_id, expires_at),
    CONSTRAINT fk_password_reset_tokens_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_password_reset_tokens_request FOREIGN KEY (request_id) REFERENCES password_reset_requests (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE employees (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    code VARCHAR(48) NOT NULL,
    phone VARCHAR(32),
    job_title VARCHAR(120),
    hired_on DATE NOT NULL,
    status VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_employees_user (user_id),
    UNIQUE KEY uq_employees_code (code),
    CONSTRAINT fk_employees_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT ck_employees_status CHECK (status IN ('ACTIVE', 'INACTIVE', 'ARCHIVED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE members (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT,
    code VARCHAR(48) NOT NULL,
    full_name VARCHAR(180) NOT NULL,
    birth_date DATE,
    gender VARCHAR(20),
    phone VARCHAR(32),
    email VARCHAR(254) COLLATE utf8mb4_0900_as_ci,
    address VARCHAR(255),
    joined_on DATE NOT NULL,
    status VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'ACTIVE',
    avatar_url VARCHAR(2048),
    note TEXT,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_members_user (user_id),
    UNIQUE KEY uq_members_code (code),
    KEY ix_members_status_joined (status, joined_on),
    KEY ix_members_phone (phone),
    KEY ix_members_full_name (full_name, id),
    CONSTRAINT fk_members_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT ck_members_status CHECK (status IN ('ACTIVE', 'DISABLED', 'ARCHIVED')),
    CONSTRAINT ck_members_birth_date CHECK (birth_date IS NULL OR birth_date < joined_on)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE health_records (
    id BIGINT NOT NULL AUTO_INCREMENT,
    member_id BIGINT NOT NULL,
    recorded_by_user_id BIGINT NOT NULL,
    measured_at DATETIME(6) NOT NULL,
    record_key CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    encrypted_payload MEDIUMBLOB NOT NULL,
    nonce BINARY(12) NOT NULL,
    key_id VARCHAR(40) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_health_records_record_key (record_key),
    UNIQUE KEY uq_health_records_nonce_per_key (key_id, nonce),
    KEY ix_health_records_member_measured (member_id, measured_at, id),
    CONSTRAINT fk_health_records_member FOREIGN KEY (member_id) REFERENCES members (id),
    CONSTRAINT fk_health_records_actor FOREIGN KEY (recorded_by_user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- V2__memberships_and_access.sql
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

-- V3__trainers_rooms_and_bookings.sql
CREATE TABLE trainers (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT,
    code VARCHAR(48) NOT NULL,
    full_name VARCHAR(180) NOT NULL,
    phone VARCHAR(32),
    email VARCHAR(254) COLLATE utf8mb4_0900_as_ci,
    specialties JSON NOT NULL,
    years_experience INT NOT NULL DEFAULT 0,
    status VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_trainers_user (user_id),
    UNIQUE KEY uq_trainers_code (code),
    KEY ix_trainers_status_name (status, full_name, id),
    CONSTRAINT fk_trainers_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT ck_trainers_experience CHECK (years_experience >= 0),
    CONSTRAINT ck_trainers_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT ck_trainers_specialties CHECK (JSON_TYPE(specialties) = 'ARRAY')
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE trainer_assignments (
    id BIGINT NOT NULL AUTO_INCREMENT,
    trainer_id BIGINT NOT NULL,
    member_id BIGINT NOT NULL,
    starts_on DATE NOT NULL,
    ends_on DATE,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_trainer_assignments_start (trainer_id, member_id, starts_on),
    KEY ix_trainer_assignments_trainer_range (trainer_id, starts_on, ends_on),
    KEY ix_trainer_assignments_member_range (member_id, starts_on, ends_on),
    CONSTRAINT fk_trainer_assignments_trainer FOREIGN KEY (trainer_id) REFERENCES trainers (id),
    CONSTRAINT fk_trainer_assignments_member FOREIGN KEY (member_id) REFERENCES members (id),
    CONSTRAINT ck_trainer_assignments_dates CHECK (ends_on IS NULL OR starts_on <= ends_on)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE trainer_compensation_settings (
    id BIGINT NOT NULL AUTO_INCREMENT,
    trainer_id BIGINT NOT NULL,
    effective_from DATE NOT NULL,
    monthly_base_salary DECIMAL(19,0) NOT NULL,
    pt_commission_rate DECIMAL(5,2) NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_trainer_compensation_effective (trainer_id, effective_from),
    CONSTRAINT fk_trainer_compensation_trainer FOREIGN KEY (trainer_id) REFERENCES trainers (id),
    CONSTRAINT ck_trainer_compensation_salary CHECK (monthly_base_salary >= 0),
    CONSTRAINT ck_trainer_compensation_rate CHECK (pt_commission_rate BETWEEN 0 AND 100)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE trainer_schedules (
    id BIGINT NOT NULL AUTO_INCREMENT,
    trainer_id BIGINT NOT NULL,
    starts_at DATETIME(6) NOT NULL,
    ends_at DATETIME(6) NOT NULL,
    status VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY ix_trainer_schedules_range (trainer_id, status, starts_at, ends_at),
    CONSTRAINT fk_trainer_schedules_trainer FOREIGN KEY (trainer_id) REFERENCES trainers (id),
    CONSTRAINT ck_trainer_schedules_time CHECK (starts_at < ends_at),
    CONSTRAINT ck_trainer_schedules_status CHECK (status IN ('ACTIVE', 'CANCELLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE rooms (
    id BIGINT NOT NULL AUTO_INCREMENT,
    code VARCHAR(48) NOT NULL,
    name VARCHAR(160) NOT NULL,
    capacity INT NOT NULL,
    status VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_rooms_code (code),
    CONSTRAINT ck_rooms_capacity CHECK (capacity > 0),
    CONSTRAINT ck_rooms_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE classes (
    id BIGINT NOT NULL AUTO_INCREMENT,
    trainer_id BIGINT NOT NULL,
    room_id BIGINT NOT NULL,
    name VARCHAR(160) NOT NULL,
    class_type VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    starts_at DATETIME(6) NOT NULL,
    ends_at DATETIME(6) NOT NULL,
    capacity INT NOT NULL,
    status VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'SCHEDULED',
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY ix_classes_trainer_time (trainer_id, status, starts_at, ends_at),
    KEY ix_classes_room_time (room_id, status, starts_at, ends_at),
    KEY ix_classes_time (starts_at, status),
    CONSTRAINT fk_classes_trainer FOREIGN KEY (trainer_id) REFERENCES trainers (id),
    CONSTRAINT fk_classes_room FOREIGN KEY (room_id) REFERENCES rooms (id),
    CONSTRAINT ck_classes_capacity CHECK (capacity > 0),
    CONSTRAINT ck_classes_time CHECK (starts_at < ends_at),
    CONSTRAINT ck_classes_type CHECK (class_type IN ('YOGA', 'GROUP_GYM', 'ZUMBA', 'BOXING')),
    CONSTRAINT ck_classes_status CHECK (status IN ('SCHEDULED', 'COMPLETED', 'CANCELLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE class_bookings (
    id BIGINT NOT NULL AUTO_INCREMENT,
    class_id BIGINT NOT NULL,
    member_id BIGINT NOT NULL,
    membership_id BIGINT NOT NULL,
    status VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'CONFIRMED',
    marked_by_user_id BIGINT,
    marked_at DATETIME(6),
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_class_bookings_class_member (class_id, member_id),
    KEY ix_class_bookings_class_status (class_id, status),
    KEY ix_class_bookings_member_status (member_id, status, class_id),
    CONSTRAINT fk_class_bookings_class FOREIGN KEY (class_id) REFERENCES classes (id),
    CONSTRAINT fk_class_bookings_member FOREIGN KEY (member_id) REFERENCES members (id),
    CONSTRAINT fk_class_bookings_membership_owner FOREIGN KEY (membership_id, member_id)
        REFERENCES member_memberships (id, member_id),
    CONSTRAINT fk_class_bookings_actor FOREIGN KEY (marked_by_user_id) REFERENCES users (id),
    CONSTRAINT ck_class_bookings_status CHECK (status IN ('CONFIRMED', 'ATTENDED', 'NO_SHOW', 'CANCELLED')),
    CONSTRAINT ck_class_bookings_attendance CHECK (
        (status IN ('ATTENDED', 'NO_SHOW') AND marked_by_user_id IS NOT NULL AND marked_at IS NOT NULL)
        OR (status IN ('CONFIRMED', 'CANCELLED') AND marked_by_user_id IS NULL AND marked_at IS NULL)
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE pt_sessions (
    id BIGINT NOT NULL AUTO_INCREMENT,
    trainer_id BIGINT NOT NULL,
    room_id BIGINT,
    member_id BIGINT NOT NULL,
    membership_id BIGINT NOT NULL,
    starts_at DATETIME(6) NOT NULL,
    ends_at DATETIME(6) NOT NULL,
    status VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'CONFIRMED',
    completed_by_user_id BIGINT,
    completed_at DATETIME(6),
    commission_amount DECIMAL(19,0),
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY ix_pt_sessions_trainer_time (trainer_id, status, starts_at, ends_at),
    KEY ix_pt_sessions_room_time (room_id, status, starts_at, ends_at),
    KEY ix_pt_sessions_member_time (member_id, status, starts_at, ends_at),
    KEY ix_pt_sessions_membership_status (membership_id, status),
    CONSTRAINT fk_pt_sessions_trainer FOREIGN KEY (trainer_id) REFERENCES trainers (id),
    CONSTRAINT fk_pt_sessions_room FOREIGN KEY (room_id) REFERENCES rooms (id),
    CONSTRAINT fk_pt_sessions_member FOREIGN KEY (member_id) REFERENCES members (id),
    CONSTRAINT fk_pt_sessions_membership_owner FOREIGN KEY (membership_id, member_id)
        REFERENCES member_memberships (id, member_id),
    CONSTRAINT fk_pt_sessions_actor FOREIGN KEY (completed_by_user_id) REFERENCES users (id),
    CONSTRAINT ck_pt_sessions_time CHECK (starts_at < ends_at),
    CONSTRAINT ck_pt_sessions_status CHECK (status IN ('CONFIRMED', 'COMPLETED', 'NO_SHOW', 'CANCELLED')),
    CONSTRAINT ck_pt_sessions_completion CHECK (
        (status = 'COMPLETED' AND completed_by_user_id IS NOT NULL AND completed_at IS NOT NULL AND commission_amount >= 0 AND commission_amount IS NOT NULL)
        OR (status <> 'COMPLETED' AND commission_amount IS NULL)
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- V4__retail_inventory_and_food.sql
CREATE TABLE categories (
    id BIGINT NOT NULL AUTO_INCREMENT,
    code VARCHAR(48) NOT NULL,
    name VARCHAR(160) NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_categories_code (code),
    CONSTRAINT ck_categories_active CHECK (is_active IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE suppliers (
    id BIGINT NOT NULL AUTO_INCREMENT,
    code VARCHAR(48) NOT NULL,
    name VARCHAR(160) NOT NULL,
    phone VARCHAR(32),
    email VARCHAR(254),
    address VARCHAR(255),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_suppliers_code (code),
    CONSTRAINT ck_suppliers_active CHECK (is_active IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE products (
    id BIGINT NOT NULL AUTO_INCREMENT,
    category_id BIGINT NOT NULL,
    default_supplier_id BIGINT,
    code VARCHAR(48) NOT NULL,
    name VARCHAR(160) NOT NULL,
    purchase_price DECIMAL(19,0) NOT NULL,
    sale_price DECIMAL(19,0) NOT NULL,
    reorder_level INT NOT NULL DEFAULT 0,
    status VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_products_code (code),
    KEY ix_products_category_status_name (category_id, status, name),
    CONSTRAINT fk_products_category FOREIGN KEY (category_id) REFERENCES categories (id),
    CONSTRAINT fk_products_supplier FOREIGN KEY (default_supplier_id) REFERENCES suppliers (id),
    CONSTRAINT ck_products_prices CHECK (purchase_price >= 0 AND sale_price > 0),
    CONSTRAINT ck_products_reorder_level CHECK (reorder_level >= 0),
    CONSTRAINT ck_products_status CHECK (status IN ('ACTIVE', 'INACTIVE', 'ARCHIVED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE inventory_lots (
    id BIGINT NOT NULL AUTO_INCREMENT,
    product_id BIGINT NOT NULL,
    supplier_id BIGINT,
    lot_code VARCHAR(48) NOT NULL,
    received_at DATETIME(6) NOT NULL,
    expires_on DATE,
    unit_cost DECIMAL(19,0) NOT NULL,
    quantity_available INT NOT NULL DEFAULT 0,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_inventory_lots_product_code (product_id, lot_code),
    KEY ix_inventory_lots_fefo (product_id, expires_on, id),
    CONSTRAINT fk_inventory_lots_product FOREIGN KEY (product_id) REFERENCES products (id),
    CONSTRAINT fk_inventory_lots_supplier FOREIGN KEY (supplier_id) REFERENCES suppliers (id),
    CONSTRAINT ck_inventory_lots_cost CHECK (unit_cost >= 0),
    CONSTRAINT ck_inventory_lots_quantity CHECK (quantity_available >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE orders (
    id BIGINT NOT NULL AUTO_INCREMENT,
    member_id BIGINT,
    created_by_user_id BIGINT NOT NULL,
    order_no VARCHAR(48) NOT NULL,
    status VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'PENDING',
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_orders_number (order_no),
    KEY ix_orders_status_created (status, created_at, id),
    KEY ix_orders_member_created (member_id, created_at, id),
    CONSTRAINT fk_orders_member FOREIGN KEY (member_id) REFERENCES members (id),
    CONSTRAINT fk_orders_actor FOREIGN KEY (created_by_user_id) REFERENCES users (id),
    CONSTRAINT ck_orders_status CHECK (status IN ('PENDING', 'COMPLETED', 'CANCELLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE order_details (
    id BIGINT NOT NULL AUTO_INCREMENT,
    order_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    product_name VARCHAR(160) NOT NULL,
    unit_price DECIMAL(19,0) NOT NULL,
    quantity INT NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_order_details_order_product (order_id, product_id),
    CONSTRAINT fk_order_details_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT fk_order_details_product FOREIGN KEY (product_id) REFERENCES products (id),
    CONSTRAINT ck_order_details_unit_price CHECK (unit_price > 0),
    CONSTRAINT ck_order_details_quantity CHECK (quantity > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE inventory_transactions (
    id BIGINT NOT NULL AUTO_INCREMENT,
    lot_id BIGINT NOT NULL,
    order_detail_id BIGINT,
    recorded_by_user_id BIGINT NOT NULL,
    type VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    quantity_delta INT NOT NULL,
    unit_cost DECIMAL(19,0) NOT NULL,
    note VARCHAR(500),
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_inventory_transactions_sale_lot (order_detail_id, lot_id),
    KEY ix_inventory_transactions_lot_time (lot_id, created_at, id),
    CONSTRAINT fk_inventory_transactions_lot FOREIGN KEY (lot_id) REFERENCES inventory_lots (id),
    CONSTRAINT fk_inventory_transactions_detail FOREIGN KEY (order_detail_id) REFERENCES order_details (id),
    CONSTRAINT fk_inventory_transactions_actor FOREIGN KEY (recorded_by_user_id) REFERENCES users (id),
    CONSTRAINT ck_inventory_transactions_cost CHECK (unit_cost >= 0),
    CONSTRAINT ck_inventory_transactions_delta CHECK (
        (type = 'RECEIPT' AND quantity_delta > 0 AND order_detail_id IS NULL)
        OR (type = 'ISSUE' AND quantity_delta < 0 AND order_detail_id IS NULL)
        OR (type = 'ADJUSTMENT' AND quantity_delta <> 0 AND order_detail_id IS NULL)
        OR (type = 'SALE' AND quantity_delta < 0 AND order_detail_id IS NOT NULL)
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE food_categories (
    id BIGINT NOT NULL AUTO_INCREMENT,
    code VARCHAR(48) NOT NULL,
    name VARCHAR(160) NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_food_categories_code (code),
    CONSTRAINT ck_food_categories_active CHECK (is_active IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE food_items (
    id BIGINT NOT NULL AUTO_INCREMENT,
    code VARCHAR(48) NOT NULL,
    name VARCHAR(160) NOT NULL,
    image_url VARCHAR(2048),
    description TEXT NOT NULL,
    sale_price DECIMAL(19,0) NOT NULL,
    calories DECIMAL(10,2) NOT NULL,
    protein_g DECIMAL(10,2) NOT NULL,
    carbs_g DECIMAL(10,2) NOT NULL,
    fat_g DECIMAL(10,2) NOT NULL,
    status VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'AVAILABLE',
    stock_quantity INT,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_food_items_code (code),
    KEY ix_food_items_status_calories (status, calories, id),
    KEY ix_food_items_name (name, id),
    CONSTRAINT ck_food_items_price CHECK (sale_price > 0),
    CONSTRAINT ck_food_items_nutrition CHECK (calories >= 0 AND protein_g >= 0 AND carbs_g >= 0 AND fat_g >= 0),
    CONSTRAINT ck_food_items_stock CHECK (stock_quantity IS NULL OR stock_quantity >= 0),
    CONSTRAINT ck_food_items_status CHECK (status IN ('AVAILABLE', 'UNAVAILABLE', 'ARCHIVED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE food_item_categories (
    food_item_id BIGINT NOT NULL,
    category_id BIGINT NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (food_item_id, category_id),
    KEY ix_food_item_categories_category_item (category_id, food_item_id),
    CONSTRAINT fk_food_item_categories_item FOREIGN KEY (food_item_id) REFERENCES food_items (id) ON DELETE CASCADE,
    CONSTRAINT fk_food_item_categories_category FOREIGN KEY (category_id) REFERENCES food_categories (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE food_orders (
    id BIGINT NOT NULL AUTO_INCREMENT,
    member_id BIGINT NOT NULL,
    created_by_user_id BIGINT NOT NULL,
    order_no VARCHAR(48) NOT NULL,
    pickup_at DATETIME(6) NOT NULL,
    status VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'PENDING',
    status_changed_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_food_orders_number (order_no),
    KEY ix_food_orders_member_created (member_id, created_at, id),
    KEY ix_food_orders_status_pickup (status, pickup_at, id),
    CONSTRAINT fk_food_orders_member FOREIGN KEY (member_id) REFERENCES members (id),
    CONSTRAINT fk_food_orders_actor FOREIGN KEY (created_by_user_id) REFERENCES users (id),
    CONSTRAINT ck_food_orders_status CHECK (status IN (
        'PENDING', 'CONFIRMED', 'PREPARING', 'READY', 'COMPLETED', 'CANCELLED'
    ))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE food_order_details (
    id BIGINT NOT NULL AUTO_INCREMENT,
    food_order_id BIGINT NOT NULL,
    food_item_id BIGINT NOT NULL,
    food_name VARCHAR(160) NOT NULL,
    unit_price DECIMAL(19,0) NOT NULL,
    quantity INT NOT NULL,
    calories DECIMAL(10,2) NOT NULL,
    protein_g DECIMAL(10,2) NOT NULL,
    carbs_g DECIMAL(10,2) NOT NULL,
    fat_g DECIMAL(10,2) NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_food_order_details_order_item (food_order_id, food_item_id),
    UNIQUE KEY uq_food_order_details_id_item (id, food_item_id),
    CONSTRAINT fk_food_order_details_order FOREIGN KEY (food_order_id) REFERENCES food_orders (id),
    CONSTRAINT fk_food_order_details_item FOREIGN KEY (food_item_id) REFERENCES food_items (id),
    CONSTRAINT ck_food_order_details_price CHECK (unit_price > 0),
    CONSTRAINT ck_food_order_details_quantity CHECK (quantity > 0),
    CONSTRAINT ck_food_order_details_nutrition CHECK (calories >= 0 AND protein_g >= 0 AND carbs_g >= 0 AND fat_g >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE food_inventory_transactions (
    id BIGINT NOT NULL AUTO_INCREMENT,
    food_item_id BIGINT NOT NULL,
    food_order_detail_id BIGINT,
    recorded_by_user_id BIGINT NOT NULL,
    quantity_delta INT NOT NULL,
    type VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    note VARCHAR(500),
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_food_inventory_transactions_sale (food_order_detail_id),
    KEY ix_food_inventory_transactions_item_time (food_item_id, created_at, id),
    CONSTRAINT fk_food_inventory_transactions_item FOREIGN KEY (food_item_id) REFERENCES food_items (id),
    CONSTRAINT fk_food_inventory_transactions_detail_item FOREIGN KEY (food_order_detail_id, food_item_id)
        REFERENCES food_order_details (id, food_item_id),
    CONSTRAINT fk_food_inventory_transactions_actor FOREIGN KEY (recorded_by_user_id) REFERENCES users (id),
    CONSTRAINT ck_food_inventory_transactions_delta CHECK (
        (type = 'RECEIPT' AND quantity_delta > 0 AND food_order_detail_id IS NULL)
        OR (type = 'ISSUE' AND quantity_delta < 0 AND food_order_detail_id IS NULL)
        OR (type = 'ADJUSTMENT' AND quantity_delta <> 0 AND food_order_detail_id IS NULL)
        OR (type = 'SALE' AND quantity_delta < 0 AND food_order_detail_id IS NOT NULL)
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- V5__invoices_payments_and_debts.sql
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

-- V6__equipment_notifications_and_settings.sql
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

ALTER TABLE payments
    ADD COLUMN confirmed_bank_reference VARCHAR(120) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_as_ci
        GENERATED ALWAYS AS (
            CASE WHEN method = 'BANK_TRANSFER' AND status = 'CONFIRMED' THEN TRIM(reference) ELSE NULL END
        ) STORED,
    ADD UNIQUE KEY uq_payments_confirmed_bank_reference (confirmed_bank_reference);

-- V8__member_account_link_codes.sql
CREATE TABLE member_account_link_codes (
    member_id BIGINT NOT NULL,
    code_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    email VARCHAR(254) COLLATE utf8mb4_0900_as_ci NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    used_at DATETIME(6),
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (member_id),
    UNIQUE KEY uq_member_account_link_code_hash (code_hash),
    CONSTRAINT fk_member_account_link_member FOREIGN KEY (member_id) REFERENCES members (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
