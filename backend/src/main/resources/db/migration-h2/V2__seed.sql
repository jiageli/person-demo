-- V2 (H2): 种子数据与 db/migration/V2__seed.sql 完全一致
INSERT INTO department (id, name) VALUES
    (1, '技术部'),
    (2, '产品部'),
    (3, '人事部');

INSERT INTO employee (id, employee_no, name, department_id, title, email, phone, hired_on, status, version) VALUES
    (1, 'E001', '张伟', 1, '后端工程师', 'zhangwei@example.com', '13800000001', '2020-03-01', 'ACTIVE', 1),
    (2, 'E002', '李娜', 1, '前端工程师', 'lina@example.com', '13800000002', '2021-07-15', 'ACTIVE', 1),
    (3, 'E003', '王强', 2, '产品经理', 'wangqiang@example.com', '13800000003', '2019-11-20', 'ACTIVE', 1),
    (4, 'E004', '赵敏', 2, '产品助理', 'zhaomin@example.com', '13800000004', '2022-05-10', 'ACTIVE', 1),
    (5, 'E005', '陈静', 3, '人事专员', 'chenjing@example.com', '13800000005', '2018-09-03', 'ACTIVE', 1);

INSERT INTO `role` (id, code, name) VALUES
    (1, 'ADMIN', '系统管理员'),
    (2, 'HR', '人力资源'),
    (3, 'MANAGER', '部门经理'),
    (4, 'EMPLOYEE', '普通员工');

INSERT INTO permission (id, code, name) VALUES
    (1, 'employee:read', '查看员工'),
    (2, 'employee:write', '新增/编辑员工'),
    (3, 'employee:delete', '软删员工'),
    (4, 'employee:export', '导出员工'),
    (5, 'employee:restore', '恢复员工'),
    (6, 'employee:read_self', '查看本人'),
    (7, 'user:manage', '用户角色管理'),
    (8, 'audit:read', '查看审计');

INSERT INTO role_permission (role_id, permission_id) VALUES
    (1, 1), (1, 2), (1, 3), (1, 4), (1, 5), (1, 7), (1, 8),
    (2, 1), (2, 2), (2, 3), (2, 4),
    (3, 1), (3, 2),
    (4, 6);

INSERT INTO app_user (id, username, password_hash, display_name, employee_id, department_id,
                      must_change_password, enabled) VALUES
    (1, 'admin', '$2a$10$kGyZwYBdGN8HLxQ/rOFRpOqiIQ97PrryBqZ.zCmJqkkEwH4jE0FlO', '系统管理员', NULL, NULL, 1, 1),
    (2, 'hr01', '$2a$10$43u6p9oJ8oeIrxVM6/WEVuGKAkSH4LLPNUaguW2NJ4mfQx6ZcL9Ty', '人事专员', 5, 3, 0, 1),
    (3, 'mgr01', '$2a$10$tYbxkiNsl/GxMaI3bLT2keUkO.tsIWBrkflCQ5OdPW.m6DgbTZ5H6', '技术经理', 2, 1, 0, 1),
    (4, 'emp01', '$2a$10$OrRc0R28e1bTEsFzJpw8L.foDowc1yp2ayfo0Dm68Mskd3.CytCiG', '张伟', 1, 1, 0, 1);

INSERT INTO user_role (user_id, role_id) VALUES
    (1, 1),
    (2, 2),
    (3, 3),
    (4, 4);

ALTER TABLE department ALTER COLUMN id RESTART WITH 100;
ALTER TABLE employee ALTER COLUMN id RESTART WITH 100;
ALTER TABLE app_user ALTER COLUMN id RESTART WITH 100;
ALTER TABLE `role` ALTER COLUMN id RESTART WITH 100;
ALTER TABLE permission ALTER COLUMN id RESTART WITH 100;
ALTER TABLE role_permission ALTER COLUMN id RESTART WITH 1000;
ALTER TABLE user_role ALTER COLUMN id RESTART WITH 1000;
ALTER TABLE audit_log ALTER COLUMN id RESTART WITH 1000;
