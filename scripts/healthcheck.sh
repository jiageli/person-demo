#!/usr/bin/env bash
# 健康检查：GET /actuator/health，要求 HTTP 200 且 status=UP。
# 用法：HEALTHCHECK_URL=http://127.0.0.1:18080/actuator/health ./scripts/healthcheck.sh
set -euo pipefail

URL="${HEALTHCHECK_URL:-http://127.0.0.1:18080/actuator/health}"
RETRIES="${HEALTHCHECK_RETRIES:-1}"
INTERVAL="${HEALTHCHECK_INTERVAL:-1}"
TIMEOUT="${HEALTHCHECK_TIMEOUT:-5}"
BODY_FILE="$(mktemp)"
trap 'rm -f "$BODY_FILE"' EXIT

for i in $(seq 1 "$RETRIES"); do
  code="$(curl -sS -m "$TIMEOUT" -o "$BODY_FILE" -w '%{http_code}' "$URL" 2>/dev/null || true)"
  if [[ "$code" == "200" ]] && grep -q '"status"[[:space:]]*:[[:space:]]*"UP"' "$BODY_FILE"; then
    echo "HEALTH_OK url=$URL attempt=$i body=$(cat "$BODY_FILE")"
    exit 0
  fi
  echo "health attempt $i/$RETRIES failed code=${code:-000} body=$(cat "$BODY_FILE" 2>/dev/null || true)"
  if [[ "$i" -lt "$RETRIES" ]]; then
    sleep "$INTERVAL"
  fi
done

echo "HEALTH_FAILED url=$URL" >&2
exit 1
