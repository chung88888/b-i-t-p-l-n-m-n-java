CREATE TABLE employees (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL UNIQUE REFERENCES users(id),
    code VARCHAR(48) NOT NULL UNIQUE,
    phone VARCHAR(32),
    job_title VARCHAR(120),
    hired_on DATE NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
);
INSERT INTO users(id,email,password_hash,display_name,status) VALUES
    (41,'admin@example.test','unused','Quản trị','ACTIVE'),
    (42,'manager@example.test','unused','Quản lý','ACTIVE'),
    (43,'member@example.test','unused','Hội viên','ACTIVE');
INSERT INTO user_roles (user_id,role_id)
    SELECT 41,id FROM roles WHERE code='ADMIN'
    UNION ALL SELECT 42,id FROM roles WHERE code='MANAGER'
    UNION ALL SELECT 43,id FROM roles WHERE code='MEMBER';
