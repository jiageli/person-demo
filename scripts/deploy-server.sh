#!/usr/bin/env bash
# 部署到目标服务器：同步产物 -> 服务器构建镜像 -> compose up -> 健康检查 -> 冒烟。
# 用法：
#   DEPLOY_HOST=36.137.99.178 DEPLOY_SSH_KEY=/root/.ssh/id_ed25519 \
#   HTTP_PORT=30030 APP_HOST_PORT=18080 ./scripts/deploy-server.sh
# 说明：
#   - 不在脚本中保存任何服务器密码或 token；SSH 使用密钥，密钥路径由环境变量给出。
#   - 目标机 deploy/.env 必须已存在（含数据库/Redis/JWT 等密钥），脚本不会创建或覆盖它。
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
HOST="${DEPLOY_HOST:?DEPLOY_HOST is required}"
PORT="${DEPLOY_PORT:-30000}"
USER_NAME="${DEPLOY_USER:-root}"
REMOTE_DIR="${DEPLOY_DIR:-/data/lixiangjia/dsh/project/person-demo}"
SSH_KEY="${DEPLOY_SSH_KEY:-$HOME/.ssh/id_ed25519}"
HTTP_PORT="${HTTP_PORT:-30030}"
APP_HOST_PORT="${APP_HOST_PORT:-18080}"
APP_TAG="${APP_TAG:-personnel-app:1.0.0}"
SMOKE_ADMIN_USER="${SMOKE_ADMIN_USER:-}"
SMOKE_ADMIN_PASSWORD="${SMOKE_ADMIN_PASSWORD:-}"

[[ -f "$SSH_KEY" ]] || { echo "DEPLOY_FAILED ssh key not found: $SSH_KEY" >&2; exit 2; }
[[ -f "$ROOT_DIR/backend/target/personnel-service.jar" ]] || { echo "DEPLOY_FAILED jar missing; run mvn package first" >&2; exit 2; }
[[ -d "$ROOT_DIR/frontend/dist" ]] || { echo "DEPLOY_FAILED frontend/dist missing; run npm run build first" >&2; exit 2; }

SSH=(ssh -p "$PORT" -i "$SSH_KEY" -o BatchMode=yes -o ConnectTimeout=10 -o StrictHostKeyChecking=accept-new)
SCP=(scp -P "$PORT" -i "$SSH_KEY" -o BatchMode=yes -o StrictHostKeyChecking=accept-new)
REMOTE="$USER_NAME@$HOST"
TAR="/tmp/person-demo-deploy-$$.tgz"
REMOTE_TAR="/tmp/person-demo-deploy-$$.tgz"
trap 'rm -f "$TAR"' EXIT

echo "DEPLOY_START host=$HOST dir=$REMOTE_DIR http_port=$HTTP_PORT app_port=$APP_HOST_PORT image=$APP_TAG"

tar czf "$TAR" \
  -C "$ROOT_DIR" \
  backend/Dockerfile \
  backend/target/personnel-service.jar \
  frontend/dist \
  deploy \
  scripts \
  docs/runbook.md \
  BUILD.md \
  README.md

"${SSH[@]}" "$REMOTE" "mkdir -p '$REMOTE_DIR'"
"${SCP[@]}" "$TAR" "$REMOTE:$REMOTE_TAR"
"${SSH[@]}" "$REMOTE" "tar xzf '$REMOTE_TAR' -C '$REMOTE_DIR' && rm -f '$REMOTE_TAR'"
echo "SYNC_OK dir=$REMOTE_DIR"

"${SSH[@]}" "$REMOTE" "set -e
cd '$REMOTE_DIR'
if [ ! -f deploy/.env ]; then echo 'DEPLOY_FAILED MISSING_ENV deploy/.env'; exit 2; fi
docker build -t '$APP_TAG' -f backend/Dockerfile backend
cd deploy
docker compose --env-file .env up -d mysql redis nacos
for i in \$(seq 1 24); do
  bad=0
  for c in personnel-mysql personnel-redis personnel-nacos; do
    st=\$(docker inspect -f '{{.State.Health.Status}}' \$c 2>/dev/null || echo missing)
    [ \"\$st\" = healthy ] || bad=1
  done
  [ \$bad -eq 0 ] && break
  sleep 5
done
docker compose --env-file .env up -d --force-recreate --no-deps app
docker compose --env-file .env up -d nginx
echo 'COMPOSE_UP_OK'"
echo "BUILD_OK image=$APP_TAG"

echo "WAIT_HEALTHY"
"${SSH[@]}" "$REMOTE" "set -e
for i in \$(seq 1 36); do
  bad=0
  for c in personnel-mysql personnel-redis personnel-nacos personnel-app; do
    st=\$(docker inspect -f '{{.State.Health.Status}}' \$c 2>/dev/null || echo missing)
    if [ \"\$st\" != healthy ]; then bad=1; echo \"\$c=\$st\"; fi
  done
  if [ \$bad -eq 0 ]; then echo ALL_HEALTHY; exit 0; fi
  sleep 5
done
echo 'DEPLOY_FAILED health timeout'; docker compose --env-file .env ps; exit 1"
echo "HEALTH_OK"

"${SSH[@]}" "$REMOTE" "set -e
curl -fsS -m 5 http://127.0.0.1:$APP_HOST_PORT/actuator/health | grep -q '\"status\":\"UP\"'
echo 'APP_HEALTH_OK'
code=\$(curl -sS -m 8 -o /dev/null -w '%{http_code}' http://127.0.0.1:$HTTP_PORT/)
[ \"\$code\" = 200 ] || { echo \"DEPLOY_FAILED index=\$code\"; exit 1; }
echo \"INDEX_OK code=\$code\"
code=\$(curl -sS -m 8 -o /dev/null -w '%{http_code}' http://127.0.0.1:$HTTP_PORT/api/employees)
[ \"\$code\" = 401 ] || { echo \"DEPLOY_FAILED anon_employees=\$code\"; exit 1; }
echo \"ANON_401_OK\""
echo "SMOKE_OK"

if [[ -n "$SMOKE_ADMIN_USER" && -n "$SMOKE_ADMIN_PASSWORD" ]]; then
  export SMOKE_ADMIN_USER SMOKE_ADMIN_PASSWORD HTTP_PORT
  TOKEN="$("${SSH[@]}" "$REMOTE" "curl -sS -m 8 -X POST http://127.0.0.1:$HTTP_PORT/api/auth/login \
    -H 'Content-Type: application/json' \
    -d '{\"username\":\"$SMOKE_ADMIN_USER\",\"password\":\"$SMOKE_ADMIN_PASSWORD\"}'" \
    | python3 -c 'import sys,json;print(json.load(sys.stdin).get("accessToken",""))')"
  [[ -n "$TOKEN" ]] || { echo "DEPLOY_FAILED login smoke failed" >&2; exit 1; }
  CODE="$("${SSH[@]}" "$REMOTE" "curl -sS -m 8 -o /dev/null -w '%{http_code}' http://127.0.0.1:$HTTP_PORT/api/employees -H 'Authorization: Bearer $TOKEN'")"
  [[ "$CODE" = 200 ]] || { echo "DEPLOY_FAILED admin_list=$CODE" >&2; exit 1; }
  echo "LOGIN_SMOKE_OK admin_list=200"
fi

echo "DEPLOY_OK host=$HOST http_port=$HTTP_PORT image=$APP_TAG"
