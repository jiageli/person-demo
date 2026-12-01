#!/usr/bin/env bash
# 发布 app 服务：记录当前镜像 -> up -> 健康检查 -> 失败自动回滚上一镜像。
# 真实环境：APP_IMAGE=registry/personnel-app:<tag> ./scripts/deploy.sh
# 无 Docker daemon 的演练：PATH 桩替换 docker，并设置 COMPOSE_CMD / HEALTHCHECK_CMD。
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
COMPOSE_FILE="${COMPOSE_FILE:-$ROOT_DIR/deploy/docker-compose.yml}"
APP_SERVICE="${APP_SERVICE:-app}"
APP_IMAGE="${APP_IMAGE:-personnel-app:latest}"
DOCKER_BIN="${DOCKER_BIN:-docker}"
HEALTHCHECK_CMD="${HEALTHCHECK_CMD:-$SCRIPT_DIR/healthcheck.sh}"
STATE_DIR="${STATE_DIR:-$ROOT_DIR/.deploy}"
HEALTHCHECK_RETRIES="${HEALTHCHECK_RETRIES:-30}"
HEALTHCHECK_INTERVAL="${HEALTHCHECK_INTERVAL:-2}"
export HEALTHCHECK_RETRIES HEALTHCHECK_INTERVAL

mkdir -p "$STATE_DIR"
if [[ ! -x "$HEALTHCHECK_CMD" && ! -f "$HEALTHCHECK_CMD" ]]; then
  echo "ERROR: healthcheck command not found: $HEALTHCHECK_CMD" >&2
  exit 2
fi
if [[ ! -f "$COMPOSE_FILE" ]]; then
  echo "ERROR: compose file not found: $COMPOSE_FILE" >&2
  exit 2
fi

if [[ -n "${COMPOSE_CMD:-}" ]]; then
  # 允许显式指定（演练时使用桩命令），例如 COMPOSE_CMD="docker compose"
  read -r -a COMPOSE <<< "$COMPOSE_CMD"
elif "$DOCKER_BIN" compose version >/dev/null 2>&1; then
  COMPOSE=("$DOCKER_BIN" compose)
elif command -v docker-compose >/dev/null 2>&1; then
  COMPOSE=(docker-compose)
else
  echo "ERROR: neither 'docker compose' nor 'docker-compose' is available" >&2
  exit 2
fi

compose() { "${COMPOSE[@]}" -f "$COMPOSE_FILE" "$@"; }

PREVIOUS_IMAGE=""
CID="$(compose ps -q "$APP_SERVICE" 2>/dev/null | head -n 1 || true)"
if [[ -n "$CID" ]]; then
  PREVIOUS_IMAGE="$("$DOCKER_BIN" inspect --format '{{.Config.Image}}' "$CID" 2>/dev/null || true)"
fi
echo "$PREVIOUS_IMAGE" > "$STATE_DIR/previous-image"
echo "DEPLOY_START app_service=$APP_SERVICE new_image=$APP_IMAGE previous_image=${PREVIOUS_IMAGE:-none}"

rollback() {
  if [[ -z "$PREVIOUS_IMAGE" ]]; then
    echo "ROLLBACK_SKIPPED no previous image" >&2
    return 1
  fi
  echo "ROLLBACK_START image=$PREVIOUS_IMAGE"
  export APP_IMAGE="$PREVIOUS_IMAGE"
  if ! compose up -d --no-deps "$APP_SERVICE"; then
    echo "ROLLBACK_FAILED compose up failed" >&2
    return 2
  fi
  if "$HEALTHCHECK_CMD"; then
    echo "ROLLBACK_OK image=$PREVIOUS_IMAGE"
    return 0
  fi
  echo "ROLLBACK_FAILED healthcheck still failing" >&2
  return 2
}

export APP_IMAGE
if ! compose up -d --no-deps "$APP_SERVICE"; then
  echo "DEPLOY_FAILED compose up failed" >&2
  rollback || true
  exit 1
fi

if "$HEALTHCHECK_CMD"; then
  echo "DEPLOY_OK image=$APP_IMAGE"
  exit 0
fi

echo "DEPLOY_HEALTH_FAILED image=$APP_IMAGE" >&2
if rollback; then
  exit 1
else
  exit 2
fi
