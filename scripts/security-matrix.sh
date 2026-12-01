#!/usr/bin/env bash
# 对运行中的 test profile 实例执行权限/安全矩阵（curl 真实 HTTP）。
# 用法：BASE_URL=http://127.0.0.1:18080 ./scripts/security-matrix.sh
# 依赖：curl、python3（仅解析 JSON，不 mock 业务）。
# 注意：脚本会改 admin 密码/角色并触发登录限流，必须在干净的 test profile 实例上运行；
# 失败或重复运行时请重启实例（H2 内存库会重置）。
set -euo pipefail

BASE_URL="${BASE_URL:-http://127.0.0.1:18080}"
TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

PASS=0
FAIL=0

request() {
  local method="$1" path="$2" token="$3" data="$4" out="$5"
  local args=(-sS -m 15 -o "$out" -D "$out.headers" -w '%{http_code}' -X "$method" "$BASE_URL$path")
  if [[ -n "$token" ]]; then
    args+=(-H "Authorization: Bearer $token")
  fi
  if [[ -n "$data" ]]; then
    args+=(-H 'Content-Type: application/json' --data "$data")
  fi
  curl "${args[@]}"
}

json_value() {
  # json_value <file> <key>
  python3 - "$1" "$2" <<'PY'
import json, sys
try:
    with open(sys.argv[1], encoding='utf-8') as handle:
        data = json.load(handle)
    value = data.get(sys.argv[2], '') if isinstance(data, dict) else ''
except Exception:
    value = ''
print(value)
PY
}

assert_status() {
  local name="$1" expected="$2" actual="$3" body="$4"
  if [[ "$actual" == "$expected" ]]; then
    echo "PASS  $name  HTTP=$actual"
    PASS=$((PASS + 1))
  else
    echo "FAIL  $name  expected=$expected actual=$actual body=$(tr '\n' ' ' < "$body" 2>/dev/null | cut -c1-500)"
    FAIL=$((FAIL + 1))
  fi
}

assert_code() {
  local name="$1" expected="$2" body="$3"
  local actual
  actual="$(json_value "$body" code)"
  if [[ "$actual" == "$expected" ]]; then
    echo "PASS  $name  code=$actual"
    PASS=$((PASS + 1))
  else
    echo "FAIL  $name  expected_code=$expected actual_code=${actual:-<none>} body=$(tr '\n' ' ' < "$body" 2>/dev/null | cut -c1-500)"
    FAIL=$((FAIL + 1))
  fi
}

assert_eq() {
  local name="$1" expected="$2" actual="$3"
  if [[ "$actual" == "$expected" ]]; then
    echo "PASS  $name  value=$actual"
    PASS=$((PASS + 1))
  else
    echo "FAIL  $name  expected=$expected actual=${actual:-<none>}"
    FAIL=$((FAIL + 1))
  fi
}

login() {
  local username="$1" password="$2" out="$3"
  local code
  code="$(request POST /api/auth/login "" "{\"username\":\"$username\",\"password\":\"$password\"}" "$out")"
  if [[ "$code" != "200" ]]; then
    echo "FAIL  login $username HTTP=$code body=$(tr '\n' ' ' < "$out" | cut -c1-300)" >&2
    exit 1
  fi
  json_value "$out" accessToken
}

echo "== security matrix base_url=$BASE_URL =="

# 1. health 公开；匿名访问业务接口 401
code="$(request GET /actuator/health "" "" "$TMP_DIR/health.json")"
assert_status "GET /actuator/health (anonymous)" 200 "$code" "$TMP_DIR/health.json"
assert_eq "health status" "UP" "$(json_value "$TMP_DIR/health.json" status)"

code="$(request GET /api/employees "" "" "$TMP_DIR/anon.json")"
assert_status "GET /api/employees (anonymous)" 401 "$code" "$TMP_DIR/anon.json"
assert_code "anonymous error code" "UNAUTHORIZED" "$TMP_DIR/anon.json"

# 2. 登录与 JWT 8 小时
HR_TOKEN="$(login hr01 'Hr01@12345' "$TMP_DIR/login-hr.json")"
EMP_TOKEN="$(login emp01 'Emp01@12345' "$TMP_DIR/login-emp.json")"
MGR_TOKEN="$(login mgr01 'Mgr01@12345' "$TMP_DIR/login-mgr.json")"
ADMIN_TOKEN="$(login admin 'Admin@12345' "$TMP_DIR/login-admin.json")"
assert_eq "login expiresIn" "28800" "$(json_value "$TMP_DIR/login-hr.json" expiresIn)"
JWT_DELTA="$(python3 - "$HR_TOKEN" <<'PY'
import base64, json, sys
payload = sys.argv[1].split('.')[1]
payload += '=' * (-len(payload) % 4)
claims = json.loads(base64.urlsafe_b64decode(payload))
print(int(claims['exp']) - int(claims['iat']))
PY
)"
assert_eq "JWT exp-iat seconds" "28800" "$JWT_DELTA"

# 3. 员工删除 403（EMPLOYEE / MANAGER 均无 employee:delete）
code="$(request DELETE /api/employees/1 "$EMP_TOKEN" "" "$TMP_DIR/emp-delete.json")"
assert_status "DELETE /api/employees/1 (EMPLOYEE)" 403 "$code" "$TMP_DIR/emp-delete.json"
assert_code "EMPLOYEE delete error code" "FORBIDDEN" "$TMP_DIR/emp-delete.json"

code="$(request DELETE /api/employees/1 "$MGR_TOKEN" "" "$TMP_DIR/mgr-delete.json")"
assert_status "DELETE /api/employees/1 (MANAGER)" 403 "$code" "$TMP_DIR/mgr-delete.json"

# 4. MANAGER 跨部门详情 403；本部门列表仅 2 条
code="$(request GET /api/employees/3 "$MGR_TOKEN" "" "$TMP_DIR/mgr-cross.json")"
assert_status "GET /api/employees/3 (MANAGER cross-dept)" 403 "$code" "$TMP_DIR/mgr-cross.json"
assert_code "MANAGER cross-dept error code" "FORBIDDEN" "$TMP_DIR/mgr-cross.json"

code="$(request GET /api/employees "$MGR_TOKEN" "" "$TMP_DIR/mgr-list.json")"
assert_status "GET /api/employees (MANAGER own dept)" 200 "$code" "$TMP_DIR/mgr-list.json"
assert_eq "MANAGER visible total" "2" "$(json_value "$TMP_DIR/mgr-list.json" total)"

# 5. HR 增删改 200/201/204、重复工号 409、非法邮箱 400、不存在 404
code="$(request GET /api/employees "$HR_TOKEN" "" "$TMP_DIR/hr-list.json")"
assert_status "GET /api/employees (HR)" 200 "$code" "$TMP_DIR/hr-list.json"
assert_eq "HR visible total" "5" "$(json_value "$TMP_DIR/hr-list.json" total)"

UNIQUE="S$(date +%s)$RANDOM"
UNIQUE="${UNIQUE:0:20}"
CREATE_BODY="{\"employeeNo\":\"$UNIQUE\",\"name\":\"安全矩阵\",\"departmentId\":1,\"title\":\"测试\",\"email\":\"security-$UNIQUE@example.com\",\"phone\":\"13900001111\",\"hiredOn\":\"2025-01-15\"}"
code="$(request POST /api/employees "$HR_TOKEN" "$CREATE_BODY" "$TMP_DIR/hr-create.json")"
assert_status "POST /api/employees (HR)" 201 "$code" "$TMP_DIR/hr-create.json"
NEW_ID="$(json_value "$TMP_DIR/hr-create.json" id)"
LOCATION="$(grep -i '^Location:' "$TMP_DIR/hr-create.json.headers" | tr -d '\r' | awk '{print $2}' || true)"
assert_eq "create Location" "/api/employees/$NEW_ID" "$LOCATION"

UPDATE_BODY="{\"employeeNo\":\"$UNIQUE\",\"name\":\"安全矩阵\",\"departmentId\":1,\"title\":\"已更新\",\"email\":\"security-$UNIQUE@example.com\",\"phone\":\"13900001111\",\"hiredOn\":\"2025-01-15\",\"version\":1}"
code="$(request PUT "/api/employees/$NEW_ID" "$HR_TOKEN" "$UPDATE_BODY" "$TMP_DIR/hr-update.json")"
assert_status "PUT /api/employees/$NEW_ID (HR)" 200 "$code" "$TMP_DIR/hr-update.json"
assert_eq "update version" "2" "$(json_value "$TMP_DIR/hr-update.json" version)"

code="$(request DELETE "/api/employees/$NEW_ID" "$HR_TOKEN" "" "$TMP_DIR/hr-delete.json")"
assert_status "DELETE /api/employees/$NEW_ID (HR)" 204 "$code" "$TMP_DIR/hr-delete.json"

DUP_BODY="{\"employeeNo\":\"E001\",\"name\":\"重复\",\"departmentId\":1,\"title\":\"测试\",\"email\":\"dup-$UNIQUE@example.com\",\"phone\":\"13900001111\",\"hiredOn\":\"2025-01-15\"}"
code="$(request POST /api/employees "$HR_TOKEN" "$DUP_BODY" "$TMP_DIR/dup.json")"
assert_status "POST duplicate employeeNo E001 (HR)" 409 "$code" "$TMP_DIR/dup.json"
assert_code "duplicate employeeNo code" "EMPLOYEE_NO_DUPLICATED" "$TMP_DIR/dup.json"

BAD_EMAIL_BODY="{\"employeeNo\":\"S$RANDOM\",\"name\":\"非法邮箱\",\"departmentId\":1,\"title\":\"测试\",\"email\":\"not-an-email\",\"phone\":\"13900001111\",\"hiredOn\":\"2025-01-15\"}"
code="$(request POST /api/employees "$HR_TOKEN" "$BAD_EMAIL_BODY" "$TMP_DIR/bad-email.json")"
assert_status "POST invalid email (HR)" 400 "$code" "$TMP_DIR/bad-email.json"
assert_code "invalid email code" "VALIDATION_FAILED" "$TMP_DIR/bad-email.json"

code="$(request GET /api/employees/999999 "$HR_TOKEN" "" "$TMP_DIR/not-found.json")"
assert_status "GET missing employee" 404 "$code" "$TMP_DIR/not-found.json"
assert_code "missing employee code" "NOT_FOUND" "$TMP_DIR/not-found.json"

# 6. HR 导出 CSV（BOM、表头、行数=可见 total；已软删员工被排除）
code="$(request GET /api/employees/export "$HR_TOKEN" "" "$TMP_DIR/export.csv")"
assert_status "GET /api/employees/export (HR)" 200 "$code" "$TMP_DIR/export.csv"
EXPORT_TOTAL="$(json_value "$TMP_DIR/hr-list.json" total)"
if python3 - "$TMP_DIR/export.csv" "$EXPORT_TOTAL" <<'PY'
import sys
raw = open(sys.argv[1], 'rb').read()
expected = int(sys.argv[2])
assert raw[:3] == b'\xef\xbb\xbf', 'missing BOM'
text = raw.decode('utf-8-sig')
lines = text.splitlines()
assert lines[0] == 'employeeNo,name,department,title,email,phone,hiredOn,status', lines[0]
assert len(lines) - 1 == expected, 'rows=%d expected=%d' % (len(lines) - 1, expected)
PY
then
  echo "PASS  CSV BOM/header/rows=$EXPORT_TOTAL"
  PASS=$((PASS + 1))
else
  echo "FAIL  CSV BOM/header/rows=$EXPORT_TOTAL"
  FAIL=$((FAIL + 1))
fi

# 7. 恢复权限：HR 403、ADMIN 200、重复恢复 409
code="$(request POST "/api/employees/$NEW_ID/restore" "$HR_TOKEN" "" "$TMP_DIR/hr-restore.json")"
assert_status "POST restore (HR)" 403 "$code" "$TMP_DIR/hr-restore.json"

code="$(request POST "/api/employees/$NEW_ID/restore" "$ADMIN_TOKEN" "" "$TMP_DIR/admin-restore.json")"
assert_status "POST restore (ADMIN)" 200 "$code" "$TMP_DIR/admin-restore.json"
assert_eq "restored status" "ACTIVE" "$(json_value "$TMP_DIR/admin-restore.json" status)"

code="$(request POST "/api/employees/$NEW_ID/restore" "$ADMIN_TOKEN" "" "$TMP_DIR/admin-restore-again.json")"
assert_status "POST restore again (ADMIN)" 409 "$code" "$TMP_DIR/admin-restore-again.json"
assert_code "restore again code" "EMPLOYEE_NOT_DELETED" "$TMP_DIR/admin-restore-again.json"

# 8. 审计：HR 403、ADMIN 200，DELETE/EXPORT/RESTORE 均留痕
code="$(request GET /api/audit-logs "$HR_TOKEN" "" "$TMP_DIR/hr-audit.json")"
assert_status "GET /api/audit-logs (HR)" 403 "$code" "$TMP_DIR/hr-audit.json"

for action in DELETE EXPORT RESTORE; do
  code="$(request GET "/api/audit-logs?action=$action&size=100" "$ADMIN_TOKEN" "" "$TMP_DIR/audit-$action.json")"
  assert_status "GET /api/audit-logs?action=$action (ADMIN)" 200 "$code" "$TMP_DIR/audit-$action.json"
  TOTAL="$(json_value "$TMP_DIR/audit-$action.json" total)"
  if [[ "$TOTAL" =~ ^[0-9]+$ ]] && [[ "$TOTAL" -ge 1 ]]; then
    echo "PASS  audit contains action=$action total=$TOTAL"
    PASS=$((PASS + 1))
  else
    echo "FAIL  audit action=$action total=${TOTAL:-<none>}"
    FAIL=$((FAIL + 1))
  fi
done

# 9. 改角色：HR 403、ADMIN 200 且写 UPDATE_ROLE
code="$(request PUT /api/users/4/roles "$HR_TOKEN" '{"roleCodes":["EMPLOYEE"]}' "$TMP_DIR/hr-role.json")"
assert_status "PUT /api/users/4/roles (HR)" 403 "$code" "$TMP_DIR/hr-role.json"

code="$(request PUT /api/users/4/roles "$ADMIN_TOKEN" '{"roleCodes":["EMPLOYEE"]}' "$TMP_DIR/admin-role.json")"
assert_status "PUT /api/users/4/roles (ADMIN)" 200 "$code" "$TMP_DIR/admin-role.json"
code="$(request GET "/api/audit-logs?action=UPDATE_ROLE&targetType=USER&targetId=4&size=100" "$ADMIN_TOKEN" "" "$TMP_DIR/audit-role.json")"
assert_status "GET audit UPDATE_ROLE (ADMIN)" 200 "$code" "$TMP_DIR/audit-role.json"
assert_eq "audit UPDATE_ROLE present" "1" "$(python3 - "$TMP_DIR/audit-role.json" <<'PY'
import json, sys
print(1 if json.load(open(sys.argv[1]))['total'] >= 1 else 0)
PY
)"

# 10. 改密：成功后 mustChangePassword=false；写 CHANGE_PASSWORD 审计
code="$(request PUT /api/me/password "$ADMIN_TOKEN" '{"oldPassword":"Admin@12345","newPassword":"NewPass@12345"}' "$TMP_DIR/password.json")"
assert_status "PUT /api/me/password (ADMIN)" 200 "$code" "$TMP_DIR/password.json"
ADMIN_NEW_TOKEN="$(login admin 'NewPass@12345' "$TMP_DIR/login-admin-new.json")"
assert_eq "password changed mustChangePassword" "False" "$(json_value "$TMP_DIR/login-admin-new.json" mustChangePassword)"
code="$(request GET "/api/audit-logs?action=CHANGE_PASSWORD&targetId=1&size=100" "$ADMIN_NEW_TOKEN" "" "$TMP_DIR/audit-password.json")"
assert_status "GET audit CHANGE_PASSWORD (ADMIN)" 200 "$code" "$TMP_DIR/audit-password.json"
assert_eq "audit CHANGE_PASSWORD present" "1" "$(python3 - "$TMP_DIR/audit-password.json" <<'PY'
import json, sys
print(1 if json.load(open(sys.argv[1]))['total'] >= 1 else 0)
PY
)"

# 11. 错误密码统一 401，不泄露账号是否存在；第 6 次失败 429
GHOST="ghost$(date +%s)$RANDOM"
code="$(request POST /api/auth/login "" "{\"username\":\"$GHOST\",\"password\":\"WrongPass1\"}" "$TMP_DIR/ghost-wrong.json")"
assert_status "login nonexistent user wrong password" 401 "$code" "$TMP_DIR/ghost-wrong.json"
GHOST_MSG="$(json_value "$TMP_DIR/ghost-wrong.json" message)"
code="$(request POST /api/auth/login "" "{\"username\":\"emp01\",\"password\":\"WrongPass1\"}" "$TMP_DIR/existing-wrong.json")"
assert_status "login existing user wrong password" 401 "$code" "$TMP_DIR/existing-wrong.json"
assert_eq "wrong-password message is unified" "$GHOST_MSG" "$(json_value "$TMP_DIR/existing-wrong.json" message)"
login emp01 'Emp01@12345' "$TMP_DIR/login-emp-reset.json" >/dev/null

for i in $(seq 1 4); do
  request POST /api/auth/login "" "{\"username\":\"$GHOST\",\"password\":\"WrongPass1\"}" "$TMP_DIR/rate-$i.json" >/dev/null
done
code="$(request POST /api/auth/login "" "{\"username\":\"$GHOST\",\"password\":\"WrongPass1\"}" "$TMP_DIR/rate-6.json")"
assert_status "sixth failed login (same username+IP)" 429 "$code" "$TMP_DIR/rate-6.json"
assert_code "rate limited code" "RATE_LIMITED" "$TMP_DIR/rate-6.json"

# 12. 登出写黑名单：登出后 token 立即 401；重复登出 204
code="$(request POST /api/auth/logout "$HR_TOKEN" "" "$TMP_DIR/logout.json")"
assert_status "POST /api/auth/logout" 204 "$code" "$TMP_DIR/logout.json"
code="$(request GET /api/me "$HR_TOKEN" "" "$TMP_DIR/after-logout.json")"
assert_status "GET /api/me with logged-out token" 401 "$code" "$TMP_DIR/after-logout.json"
code="$(request POST /api/auth/logout "$HR_TOKEN" "" "$TMP_DIR/logout-again.json")"
assert_status "POST /api/auth/logout again" 204 "$code" "$TMP_DIR/logout-again.json"

echo "== SUMMARY pass=$PASS fail=$FAIL =="
if [[ "$FAIL" -ne 0 ]]; then
  exit 1
fi
