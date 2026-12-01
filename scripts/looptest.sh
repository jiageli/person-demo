#!/usr/bin/env bash
# LOOP「脚本校验」节点的真实执行体。
# 由 test 节点以 `bash scripts/looptest.sh` 调用，避免平台用 /bin/sh(dash) 执行 `set -o pipefail` 失败。
# 产物：/workspace/person-demo/test-report.md 与 /workspace/test-report.md 各一份。
set -euo pipefail

ROOT=/workspace
REPO=$ROOT/person-demo
if [ ! -f "$REPO/backend/pom.xml" ]; then
  echo '未找到 /workspace/person-demo/backend/pom.xml'
  exit 1
fi

cd "$REPO/backend"
echo '== backend: mvn -B -q verify =='
mvn -B -q verify

cd "$REPO/frontend"
echo '== frontend: npm ci / build / test =='
npm ci --no-audit --no-fund
npm run build
npm run test -- --run

cd "$REPO"
echo '== start app (test profile) =='
JAR=$(find backend/target -maxdepth 1 -name '*.jar' ! -name '*.original' -print -quit)
if [ ${#JAR} -eq 0 ]; then echo '未找到 backend/target/*.jar'; exit 1; fi
java -jar "$JAR" --spring.profiles.active=test --server.port=18080 --spring.cloud.nacos.config.enabled=false > /tmp/personnel-app.log 2>&1 &
APP=$!
trap 'kill $APP 2>/dev/null || true' EXIT
ready=0
for i in $(seq 1 120); do
  if curl -sf http://127.0.0.1:18080/actuator/health >/dev/null 2>&1; then ready=1; break; fi
  if ! kill -0 $APP 2>/dev/null; then echo '应用进程已退出'; tail -n 200 /tmp/personnel-app.log; exit 1; fi
  sleep 1
done
if [ $ready != 1 ]; then echo '服务 120 秒未就绪'; tail -n 200 /tmp/personnel-app.log; exit 1; fi

echo '== full-stack curl matrix =='
python3 - <<'PYEOF' | tee "$REPO/test-report.md" "$ROOT/test-report.md"
import json, sys, time, urllib.request, urllib.error

BASE = 'http://127.0.0.1:18080'
checks = []

def req(method, path, body=None, token=None):
    data = json.dumps(body).encode('utf-8') if body is not None else None
    headers = {'Accept': 'application/json'}
    if body is not None:
        headers['Content-Type'] = 'application/json; charset=utf-8'
    if token:
        headers['Authorization'] = 'Bearer ' + token
    r = urllib.request.Request(BASE + path, data=data, method=method, headers=headers)
    try:
        with urllib.request.urlopen(r, timeout=20) as resp:
            return resp.status, resp.read(), {k.lower(): v for k, v in resp.headers.items()}
    except urllib.error.HTTPError as e:
        return e.code, e.read(), {k.lower(): v for k, v in e.headers.items()}

def parse(raw):
    if not raw:
        return {}
    try:
        return json.loads(raw.decode('utf-8'))
    except Exception:
        return {'raw': raw.decode('utf-8', 'replace')}

def check(name, ok, detail=''):
    checks.append((name, bool(ok)))
    print(('PASS' if ok else 'FAIL'), name, detail)

def code_is(body, expected):
    return isinstance(body, dict) and str(body.get('code', '')).upper() == expected

def items(body):
    if isinstance(body, list):
        return body
    if not isinstance(body, dict):
        return []
    for k in ('items', 'records', 'list', 'employees', 'content', 'rows'):
        if isinstance(body.get(k), list):
            return body[k]
    data = body.get('data')
    if isinstance(data, list):
        return data
    if isinstance(data, dict):
        for k in ('items', 'records', 'list', 'employees', 'content', 'rows'):
            if isinstance(data.get(k), list):
                return data[k]
    return []

def total_of(body, fallback):
    if isinstance(body, dict):
        for k in ('total', 'totalElements', 'count'):
            if isinstance(body.get(k), int):
                return body[k]
        data = body.get('data')
        if isinstance(data, dict):
            for k in ('total', 'totalElements', 'count'):
                if isinstance(data.get(k), int):
                    return data[k]
    return fallback

def token_of(body):
    if not isinstance(body, dict):
        return None
    for k in ('accessToken', 'token'):
        if body.get(k):
            return body[k]
    data = body.get('data')
    if isinstance(data, dict):
        for k in ('accessToken', 'token'):
            if data.get(k):
                return data[k]
    return None

def login(user, pwd):
    s, raw, _ = req('POST', '/api/auth/login', {'username': user, 'password': pwd})
    b = parse(raw)
    return s, token_of(b), b

s, raw, _ = req('GET', '/api/employees')
b = parse(raw)
check('匿名 GET /api/employees 返回 401', s == 401, f'status={s}')
check('匿名 401 为 JSON 且 code=UNAUTHORIZED', code_is(b, 'UNAUTHORIZED'), f'body={str(b)[:200]}')

tokens = {}
for user, pwd in (('admin', 'Admin@12345'), ('hr01', 'Hr01@12345'), ('mgr01', 'Mgr01@12345'), ('emp01', 'Emp01@12345')):
    s, t, b = login(user, pwd)
    tokens[user] = t
    check(f'{user} 登录返回 200 + token', s == 200 and bool(t), f'status={s}')

admin = tokens.get('admin')
hr = tokens.get('hr01')
mgr = tokens.get('mgr01')
emp = tokens.get('emp01')

s, _, b = login('admin', 'WrongPass!123')
check('错误密码返回 401', s == 401, f'status={s}')
check('错误提示不泄露账号是否存在', '不存在' not in json.dumps(b, ensure_ascii=False) and 'not found' not in json.dumps(b, ensure_ascii=False).lower(), f'body={str(b)[:200]}')

if emp:
    s, _, _ = req('DELETE', '/api/employees/1', token=emp)
    check('EMPLOYEE 删除员工返回 403', s == 403, f'status={s}')

probe_ids = []
ts = str(int(time.time()))[-6:]
if hr:
    for dept in (2, 3):
        probe = {'employeeNo': 'E9' + ts + str(dept), 'name': '跨部门探针', 'departmentId': dept, 'title': 'QA', 'email': 'probe' + ts + str(dept) + '@example.com', 'phone': '13900000000', 'hiredOn': '2026-01-01'}
        s, raw, _ = req('POST', '/api/employees', probe, token=hr)
        b = parse(raw)
        pid = b.get('id') if isinstance(b, dict) else None
        if not pid and isinstance(b, dict) and isinstance(b.get('data'), dict):
            pid = b['data'].get('id')
        if s == 201 and pid:
            probe_ids.append(pid)

if mgr:
    s, raw, _ = req('GET', '/api/employees?page=1&size=100', token=mgr)
    mgr_items = items(parse(raw))
    check('MANAGER 列表返回 200', s == 200, f'status={s} count={len(mgr_items)}')
    mgr_ids = {e.get('id') for e in mgr_items if isinstance(e, dict)}
    cross = [pid for pid in probe_ids if pid not in mgr_ids]
    if cross:
        s, _, _ = req('GET', f'/api/employees/{cross[0]}', token=mgr)
        check('MANAGER 跨部门详情返回 403', s == 403, f'status={s} id={cross[0]}')
    else:
        check('MANAGER 跨部门详情返回 403', False, '探针均对 MANAGER 可见')
else:
    check('MANAGER 跨部门详情返回 403', False, 'mgr01 未登录')

for pid in probe_ids:
    req('DELETE', f'/api/employees/{pid}', token=hr)

payload = {'employeeNo': 'E9001', 'name': '测试员工', 'departmentId': 1, 'title': 'QA', 'email': 'qa@example.com', 'phone': '13800000000', 'hiredOn': '2026-01-01'}
s, raw, headers = req('POST', '/api/employees', payload, token=hr)
b = parse(raw)
eid = b.get('id') if isinstance(b, dict) else None
if not eid and isinstance(b, dict) and isinstance(b.get('data'), dict):
    eid = b['data'].get('id')
check('HR 新增返回 201', s == 201 and bool(eid), f'status={s} body={str(b)[:200]}')
check('新增响应带 Location', '/api/employees/' in headers.get('location', ''), 'location=' + headers.get('location', ''))

s, raw, _ = req('POST', '/api/employees', payload, token=hr)
check('重复工号返回 409 EMPLOYEE_NO_DUPLICATED', s == 409 and code_is(parse(raw), 'EMPLOYEE_NO_DUPLICATED'), f'status={s}')

dup_email = dict(payload)
dup_email['employeeNo'] = 'E9002'
s, raw, _ = req('POST', '/api/employees', dup_email, token=hr)
check('重复邮箱返回 409 EMAIL_DUPLICATED', s == 409 and code_is(parse(raw), 'EMAIL_DUPLICATED'), f'status={s}')

bad = dict(payload)
bad['employeeNo'] = 'E9003'
bad['email'] = 'not-an-email'
s, raw, _ = req('POST', '/api/employees', bad, token=hr)
check('非法邮箱返回 400 VALIDATION_FAILED', s == 400 and code_is(parse(raw), 'VALIDATION_FAILED'), f'status={s}')

s, _, _ = req('GET', '/api/employees/999999', token=hr)
check('不存在员工返回 404', s == 404, f'status={s}')

if eid:
    upd = dict(payload)
    upd['name'] = '测试员工改'
    upd['title'] = 'Senior QA'
    upd['departmentId'] = 2
    s, _, _ = req('PUT', f'/api/employees/{eid}', upd, token=hr)
    check('HR 编辑返回 200', s == 200, f'status={s}')
    s, raw, _ = req('GET', f'/api/employees/{eid}', token=hr)
    check('编辑后详情一致', s == 200 and '测试员工改' in json.dumps(parse(raw), ensure_ascii=False), f'status={s}')
    s, _, _ = req('DELETE', f'/api/employees/{eid}', token=hr)
    check('HR 软删返回 204', s == 204, f'status={s}')
    s, _, _ = req('GET', f'/api/employees/{eid}', token=hr)
    check('软删后详情 404', s == 404, f'status={s}')
    s, _, _ = req('POST', f'/api/employees/{eid}/restore', token=admin)
    check('ADMIN 恢复返回 200', s == 200, f'status={s}')
    s, _, _ = req('GET', f'/api/employees/{eid}', token=hr)
    check('恢复后详情 200', s == 200, f'status={s}')

s, raw, headers = req('GET', '/api/employees/export', token=hr)
check('HR 导出返回 200 text/csv', s == 200 and 'text/csv' in headers.get('content-type', ''), 'status=' + str(s) + ' content-type=' + headers.get('content-type', ''))
text = raw.decode('utf-8-sig', 'replace')
csv_rows = max(0, len([line for line in text.splitlines() if line.strip()]) - 1)
s, raw, _ = req('GET', '/api/employees?page=1&size=100', token=hr)
b = parse(raw)
hr_total = total_of(b, len(items(b)))
check('导出数据行数与 HR 数据范围一致', csv_rows == hr_total, f'csv_rows={csv_rows} list_total={hr_total}')

s, raw, _ = req('GET', '/api/audit-logs?page=1&size=200', token=admin)
b = parse(raw)
logs = items(b)
blob = json.dumps(logs, ensure_ascii=False).upper()
check('ADMIN 审计查询返回 200', s == 200, f'status={s}')
for action in ('DELETE', 'EXPORT', 'RESTORE'):
    check(f'审计记录包含 {action}', action in blob, f'records={len(logs)}')

s, _, _ = req('PUT', '/api/me/password', {}, token=emp)
check('本人改密接口存在且空参数 400', s == 400, f'status={s}')

statuses = []
last_body = {}
for _ in range(6):
    s, raw, _ = req('POST', '/api/auth/login', {'username': 'ghost_user', 'password': 'wrong'})
    statuses.append(s)
    last_body = parse(raw)
check('连续失败触发 429', statuses[-1] == 429, f'statuses={statuses}')
check('限流错误码 RATE_LIMITED', code_is(last_body, 'RATE_LIMITED'), f'body={str(last_body)[:160]}')

if eid and hr:
    req('DELETE', f'/api/employees/{eid}', token=hr)

total = len(checks)
passed = sum(1 for _, ok in checks if ok)
print()
print(f'测试汇总：{passed}/{total} 通过')
if passed != total:
    print('失败用例：')
    for name, ok in checks:
        if not ok:
            print(' - ' + name)
    sys.exit(1)
PYEOF

echo '脚本校验全部通过'
