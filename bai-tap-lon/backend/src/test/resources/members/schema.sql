ALTER TABLE members ALTER COLUMN user_id DROP NOT NULL;
ALTER TABLE members ADD birth_date DATE;
ALTER TABLE members ADD gender VARCHAR(20);
ALTER TABLE members ADD address VARCHAR(255);
ALTER TABLE members ADD avatar_url VARCHAR(2048);
ALTER TABLE members ADD note VARCHAR(4000);
ALTER TABLE members ADD created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE members ADD updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP;
CREATE TABLE membership_plans (
    id BIGINT AUTO_INCREMENT PRIMARY KEY
);
CREATE TABLE member_memberships (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    member_id BIGINT NOT NULL REFERENCES members(id),
    plan_id BIGINT NOT NULL REFERENCES membership_plans(id),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    starts_on DATE NOT NULL DEFAULT DATE '2020-01-01',
    ends_on_exclusive DATE NOT NULL DEFAULT DATE '2099-01-01'
);
CREATE TABLE membership_transactions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    membership_id BIGINT NOT NULL REFERENCES member_memberships(id)
);
CREATE TABLE invoices (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    membership_transaction_id BIGINT REFERENCES membership_transactions(id),
    status VARCHAR(20) NOT NULL
);
CREATE TABLE trainer_assignments (
    trainer_id BIGINT NOT NULL REFERENCES trainers(id),
    member_id BIGINT NOT NULL REFERENCES members(id),
    starts_on DATE NOT NULL,
    ends_on DATE
);
CREATE TABLE health_records (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    member_id BIGINT NOT NULL REFERENCES members(id),
    recorded_by_user_id BIGINT NOT NULL REFERENCES users(id),
    measured_at TIMESTAMP(6) NOT NULL,
    record_key CHAR(36) UNIQUE NOT NULL,
    encrypted_payload BLOB NOT NULL,
    nonce BINARY(12) NOT NULL,
    key_id VARCHAR(40) NOT NULL,
    UNIQUE (key_id, nonce)
);
CREATE TABLE checkin_credentials (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    member_id BIGINT NOT NULL REFERENCES members(id),
    token_hash CHAR(64) UNIQUE NOT NULL,
    expires_at TIMESTAMP(6) NOT NULL,
    used_at TIMESTAMP(6)
);
CREATE TABLE checkins (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    member_id BIGINT NOT NULL REFERENCES members(id),
    membership_id BIGINT NOT NULL REFERENCES member_memberships(id),
    credential_id BIGINT UNIQUE REFERENCES checkin_credentials(id),
    checked_by_user_id BIGINT NOT NULL REFERENCES users(id),
    checked_in_at TIMESTAMP(6) NOT NULL,
    method VARCHAR(20) NOT NULL,
    request_key CHAR(36) NOT NULL,
    request_fingerprint CHAR(64) NOT NULL,
    UNIQUE (checked_by_user_id, request_key)
);
