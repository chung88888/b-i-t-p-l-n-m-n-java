DROP ALL OBJECTS;
CREATE TABLE users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    email VARCHAR(254) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    display_name VARCHAR(180) NOT NULL,
    status VARCHAR(20) NOT NULL,
    token_version BIGINT NOT NULL DEFAULT 0
);
CREATE TABLE roles (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(24) NOT NULL UNIQUE
);
CREATE TABLE user_roles (
    user_id BIGINT NOT NULL REFERENCES users(id),
    role_id BIGINT NOT NULL REFERENCES roles(id),
    PRIMARY KEY (user_id, role_id)
);
CREATE TABLE auth_sessions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id),
    jti_hash CHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMP(6) NOT NULL,
    revoked_at TIMESTAMP(6)
);
CREATE TABLE members (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL UNIQUE REFERENCES users(id),
    code VARCHAR(48) NOT NULL UNIQUE,
    full_name VARCHAR(180) NOT NULL,
    phone VARCHAR(32),
    email VARCHAR(254),
    joined_on DATE NOT NULL,
    status VARCHAR(20) NOT NULL
);
CREATE TABLE trainers (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT UNIQUE REFERENCES users(id),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
);
CREATE TABLE staff_task_grants (
    user_id BIGINT NOT NULL REFERENCES users(id),
    capability VARCHAR(32) NOT NULL,
    PRIMARY KEY (user_id, capability)
);
INSERT INTO roles (code) VALUES ('MEMBER'), ('ADMIN'), ('MANAGER'), ('STAFF'), ('TRAINER');
CREATE TABLE password_reset_requests (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id),
    expires_at TIMESTAMP(6) NOT NULL,
    handled_at TIMESTAMP(6),
    handled_by_user_id BIGINT,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE password_reset_tokens (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id),
    request_id BIGINT NOT NULL UNIQUE REFERENCES password_reset_requests(id),
    token_hash CHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMP(6) NOT NULL,
    used_at TIMESTAMP(6)
);
CREATE TABLE audit_logs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    actor_user_id BIGINT,
    action VARCHAR(64) NOT NULL,
    object_type VARCHAR(48) NOT NULL,
    object_id BIGINT,
    outcome VARCHAR(32) NOT NULL
);
ALTER TABLE staff_task_grants ADD granted_by_user_id BIGINT NOT NULL;
