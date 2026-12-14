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
