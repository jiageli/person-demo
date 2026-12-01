#!/usr/bin/env bash
# 恢复 MySQL/MariaDB 人员库：校验 sha256 -> 解压导入 -> 核对关键表行数。
# 用法：DB_NAME=personnel_restore DB_USER=root DB_PASSWORD=xxx ./scripts/restore.sh backups/personnel-xxx.sql.gz
set -euo pipefail

if [[ $# -lt 1 ]]; then
  echo "usage: $0 <dump.sql.gz>" >&2
  exit 2
fi
DUMP="$1"
DB_HOST="${DB_HOST:-127.0.0.1}"
DB_PORT="${DB_PORT:-3306}"
DB_NAME="${DB_NAME:-personnel}"
DB_USER="${DB_USER:-personnel}"
DB_PASSWORD="${DB_PASSWORD:-}"

[[ -f "$DUMP" ]] || { echo "ERROR: dump not found: $DUMP" >&2; exit 1; }
if [[ -f "$DUMP.sha256" ]]; then
  expected="$(cat "$DUMP.sha256")"
  actual="$(sha256sum "$DUMP" | awk '{print $1}')"
  if [[ "$expected" != "$actual" ]]; then
    echo "ERROR: sha256 mismatch expected=$expected actual=$actual" >&2
    exit 1
  fi
  echo "SHA256_OK $actual"
else
  echo "WARN: no .sha256 file, skip checksum"
fi
gzip -t "$DUMP"

export MYSQL_PWD="$DB_PASSWORD"
MYSQL_ARGS=(--protocol=TCP -h "$DB_HOST" -P "$DB_PORT" -u "$DB_USER")

mysql "${MYSQL_ARGS[@]}" -e \
  "CREATE DATABASE IF NOT EXISTS \`$DB_NAME\` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci"
gunzip -c "$DUMP" | mysql "${MYSQL_ARGS[@]}" "$DB_NAME"

failed=0
if [[ -f "$DUMP.counts" ]]; then
  echo "ROW_COUNT_CHECK"
  while IFS='=' read -r table expected; do
    [[ -z "$table" ]] && continue
    actual=$(mysql "${MYSQL_ARGS[@]}" -N -B -e "SELECT COUNT(*) FROM \`$table\`" "$DB_NAME")
    if [[ "$actual" == "$expected" ]]; then
      echo "  OK $table expected=$expected actual=$actual"
    else
      echo "  FAIL $table expected=$expected actual=$actual" >&2
      failed=1
    fi
  done < "$DUMP.counts"
else
  echo "WARN: no .counts file, print counts only"
  for table in department employee app_user role permission role_permission user_role audit_log; do
    actual=$(mysql "${MYSQL_ARGS[@]}" -N -B -e "SELECT COUNT(*) FROM \`$table\`" "$DB_NAME")
    echo "  $table=$actual"
  done
fi

if [[ "$failed" -ne 0 ]]; then
  echo "RESTORE_FAILED" >&2
  exit 1
fi
echo "RESTORE_OK database=$DB_NAME"
