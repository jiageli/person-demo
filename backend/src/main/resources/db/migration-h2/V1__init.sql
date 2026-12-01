-- V1 (H2, MODE=MySQL): 与 db/migration/V1__init.sql 同构，仅方言差异
CREATE TABLE department (
    id          BIGINT       AUTO_INCREMENT PRIMARY KEY,
    name        VARCHAR(50)  NOT NULL,
    created_at  TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_department_name UNIQUE (name)
);

CREATE TABLE employee (
    id             BIGINT       AUTO_INCREMENT PRIMARY KEY,
    employee_no    VARCHAR(20)  NOT NULL,
    name           VARCHAR(50)  NOT NULL,
    department_id  BIGINT       NOT NULL,
    title          VARCHAR(50)  NULL,
    email          VARCHAR(100) NOT NULL,
    phone          VARCHAR(20)  NULL,
    hired_on       DATE         NOT NULL,
    status         VARCHAR(10)  NOT NULL DEFAULT 'ACTIVE',
    version        INT          NOT NULL DEFAULT 1,
    deleted_at     TIMESTAMP(3) NULL,
    created_at     TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_employee_no UNIQUE (employee_no),
    CONSTRAINT uk_email UNIQUE (email),
    CONSTRAINT fk_employee_department FOREIGN KEY (department_id) REFERENCES department (id)
);
CREATE INDEX idx_dept_status ON employee (department_id, status);
CREATE INDEX idx_status_hired ON employee (status, hired_on);

CREATE TABLE app_user (
    id                    BIGINT       AUTO_INCREMENT PRIMARY KEY,
    username              VARCHAR(50)  NOT NULL,
    password_hash         VARCHAR(100) NOT NULL,
    display_name          VARCHAR(50)  NOT NULL,
    employee_id           BIGINT       NULL,
    department_id         BIGINT       NULL,
    must_change_password  TINYINT(1)   NOT NULL DEFAULT 1,
    enabled               TINYINT(1)   NOT NULL DEFAULT 1,
    created_at            TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at            TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_username UNIQUE (username),
    CONSTRAINT uk_employee_id UNIQUE (employee_id)
);
CREATE INDEX idx_app_user_department ON app_user (department_id);

CREATE TABLE `role` (
    id          BIGINT       AUTO_INCREMENT PRIMARY KEY,
    code        VARCHAR(30)  NOT NULL,
    name        VARCHAR(50)  NOT NULL,
    created_at  TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_role_code UNIQUE (code)
);

CREATE TABLE permission (
    id          BIGINT       AUTO_INCREMENT PRIMARY KEY,
    code        VARCHAR(50)  NOT NULL,
    name        VARCHAR(50)  NOT NULL,
    created_at  TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_permission_code UNIQUE (code)
);

CREATE TABLE role_permission (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    role_id        BIGINT NOT NULL,
    permission_id  BIGINT NOT NULL,
    CONSTRAINT uk_role_permission UNIQUE (role_id, permission_id),
    CONSTRAINT fk_role_permission_role FOREIGN KEY (role_id) REFERENCES `role` (id),
    CONSTRAINT fk_role_permission_permission FOREIGN KEY (permission_id) REFERENCES permission (id)
);
CREATE INDEX idx_role_permission_permission ON role_permission (permission_id);

CREATE TABLE user_role (
    id       BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id  BIGINT NOT NULL,
    role_id  BIGINT NOT NULL,
    CONSTRAINT uk_user_role UNIQUE (user_id, role_id),
    CONSTRAINT fk_user_role_user FOREIGN KEY (user_id) REFERENCES app_user (id),
    CONSTRAINT fk_user_role_role FOREIGN KEY (role_id) REFERENCES `role` (id)
);
CREATE INDEX idx_user_role_role ON user_role (role_id);

CREATE TABLE audit_log (
    id              BIGINT       AUTO_INCREMENT PRIMARY KEY,
    actor_id        BIGINT       NULL,
    actor_username  VARCHAR(50)  NULL,
    action          VARCHAR(30)  NOT NULL,
    target_type     VARCHAR(30)  NULL,
    target_id       BIGINT       NULL,
    detail          CLOB         NULL,
    request_id      VARCHAR(64)  NULL,
    ip              VARCHAR(64)  NULL,
    created_at      TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_audit_actor_time ON audit_log (actor_id, created_at);
CREATE INDEX idx_audit_target ON audit_log (target_type, target_id);
CREATE INDEX idx_audit_action_time ON audit_log (action, created_at);
CREATE INDEX idx_audit_created ON audit_log (created_at);
