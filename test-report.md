PASS 匿名 GET /api/employees 返回 401 status=401
PASS 匿名 401 为 JSON 且 code=UNAUTHORIZED body={'code': 'UNAUTHORIZED', 'message': '未登录或登录已过期', 'requestId': 'd8d60a69-b1fb-4c82-89cc-d004f247a9b4'}
PASS admin 登录返回 200 + token status=200
PASS hr01 登录返回 200 + token status=200
PASS mgr01 登录返回 200 + token status=200
PASS emp01 登录返回 200 + token status=200
PASS 错误密码返回 401 status=401
PASS 错误提示不泄露账号是否存在 body={'code': 'UNAUTHORIZED', 'message': '用户名或密码错误', 'requestId': 'cfa7d108-8c17-4663-b83c-58d6ee12059a'}
PASS EMPLOYEE 删除员工返回 403 status=403
PASS MANAGER 列表返回 200 status=200 count=2
PASS MANAGER 跨部门详情返回 403 status=403 id=100
PASS HR 新增返回 201 status=201 body={'id': 102, 'employeeNo': 'E9001', 'name': '测试员工', 'departmentId': 1, 'departmentName': '技术部', 'title': 'QA', 'email': 'qa@example.com', 'phone': '13800000000', 'hiredOn': '2026-01-01', 'status': 'ACT
PASS 新增响应带 Location location=/api/employees/102
PASS 重复工号返回 409 EMPLOYEE_NO_DUPLICATED status=409
PASS 重复邮箱返回 409 EMAIL_DUPLICATED status=409
PASS 非法邮箱返回 400 VALIDATION_FAILED status=400
PASS 不存在员工返回 404 status=404
PASS HR 编辑返回 200 status=200
PASS 编辑后详情一致 status=200
PASS HR 软删返回 204 status=204
PASS 软删后详情 404 status=404
PASS ADMIN 恢复返回 200 status=200
PASS 恢复后详情 200 status=200
PASS HR 导出返回 200 text/csv status=200 content-type=text/csv;charset=UTF-8
PASS 导出数据行数与 HR 数据范围一致 csv_rows=6 list_total=6
PASS ADMIN 审计查询返回 200 status=200
PASS 审计记录包含 DELETE records=9
PASS 审计记录包含 EXPORT records=9
PASS 审计记录包含 RESTORE records=9
PASS 本人改密接口存在且空参数 400 status=400
PASS 连续失败触发 429 statuses=[401, 401, 401, 401, 401, 429]
PASS 限流错误码 RATE_LIMITED body={'code': 'RATE_LIMITED', 'message': '登录失败次数过多，请 15 分钟后再试', 'requestId': '3af3a401-5be1-458b-9c3d-7a44e9bee7bd'}

测试汇总：32/32 通过
