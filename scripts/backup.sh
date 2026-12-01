#!/usr/bin/env bash
# 备份 MySQL/MariaDB 人员库：mysqldump + gzip + sha256 + 关键表行数清单。
# 用法：DB_HOST=127.0.0.1 DB_PORT=3306 DB_NAME=personnel DB_USER=root DB_PASSWORD=xxx ./scripts/backup.sh
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"

DB_HOST="${DB_HOST:-127.0.0.1}"
DB_PORT="${DB_PORT:-3306}"
DB_NAME="${DB_NAME:-personnel}"
DB_USER="${DB_USER:-personnel}"
DB_PASSWORD="${DB_PASSWORD:-}"
BACKUP_DIR="${BACKUP_DIR:-$ROOT_DIR/backups}"
TS="${TS:-$(date +%Y%m%d-%H%M%S)}"
OUT="$BACKUP_DIR/${DB_NAME}-${TS}.sql.gz"

mkdir -p "$BACKUP_DIR"
export MYSQL_PWD="$DB_PASSWORD"
MYSQL_ARGS=(--protocol=TCP -h "$DB_HOST" -P "$DB_PORT" -u "$DB_USER")

if ! mysql "${MYSQL_ARGS[@]}" -e "SELECT 1" "$DB_NAME" >/dev/null 2>&1; then
  echo "ERROR: cannot connect to $DB_HOST:$DB_PORT database $DB_NAME as $DB_USER" >&2
  exit 1
fi

TMP="$OUT.tmp"
if ! mysqldump "${MYSQL_ARGS[@]}" \
      --single-transaction --routines --triggers --no-tablespaces \
      --default-character-set=utf8mb4 \
      "$DB_NAME" | gzip -9 > "$TMP"; then
  rm -f "$TMP"
  echo "ERROR: mysqldump failed" >&2
  exit 1
fi
mv "$TMP" "$OUT"
gzip -t "$OUT"
sha256sum "$OUT" | awk '{print $1}' > "$OUT.sha256"

: > "$OUT.counts"
for table in department employee app_user role permission role_permission user_role audit_log; do
  count=$(mysql "${MYSQL_ARGS[@]}" -N -B -e "SELECT COUNT(*) FROM \`$table\`" "$DB_NAME")
  echo "$table=$count" >> "$OUT.counts"
done

echo "BACKUP_OK"
echo "file=$OUT"
echo "sha256=$(cat "$OUT.sha256")"
echo "size=$(stat -c '%s' "$OUT")"
echo "counts=$(tr '\n' ' ' < "$OUT.counts")"
