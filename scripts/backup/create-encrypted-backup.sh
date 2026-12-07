#!/usr/bin/env bash
set -euo pipefail

# Deliberately requires an operator/deployment scheduler to place the application
# in a write-quiesced state before snapshotting PostgreSQL and private files.
: "${BACKUP_QUIESCED:?Set BACKUP_QUIESCED=true after writes are paused}"
[[ "$BACKUP_QUIESCED" == "true" ]] || { echo "Refusing inconsistent live snapshot." >&2; exit 2; }
: "${BACKUP_DIRECTORY:?Set BACKUP_DIRECTORY to a private backup volume}"
: "${AGE_RECIPIENT:?Set AGE_RECIPIENT to the approved public encryption recipient}"
: "${PRIVATE_STORAGE_PATH:?Set PRIVATE_STORAGE_PATH to the private document/report artifact root}"
: "${PGHOST:?Set PostgreSQL connection variables (PGHOST, PGDATABASE, PGUSER)}"
: "${PGDATABASE:?Set PostgreSQL connection variables (PGHOST, PGDATABASE, PGUSER)}"
: "${PGUSER:?Set PostgreSQL connection variables (PGHOST, PGDATABASE, PGUSER)}"
command -v pg_dump >/dev/null || { echo "pg_dump is required." >&2; exit 2; }
command -v age >/dev/null || { echo "age is required." >&2; exit 2; }
[[ -d "$PRIVATE_STORAGE_PATH" ]] || { echo "Private storage path does not exist." >&2; exit 2; }

umask 077
mkdir -p "$BACKUP_DIRECTORY"
work_dir=$(mktemp -d "$BACKUP_DIRECTORY/.eduincluziv-backup.XXXXXX")
trap 'rm -rf "$work_dir"' EXIT
stamp=$(date -u +%Y%m%dT%H%M%SZ)
pg_dump --format=custom --no-owner --file="$work_dir/database.dump"
tar --acls --xattrs -C "$(dirname "$PRIVATE_STORAGE_PATH")" \
  -czf "$work_dir/private-storage.tar.gz" "$(basename "$PRIVATE_STORAGE_PATH")"
{
  printf 'created_utc=%s\n' "$stamp"
  printf 'database=%s\n' "$PGDATABASE"
  printf 'postgres_server_version='; psql -XAt -c 'show server_version'
  printf 'storage_root_basename=%s\n' "$(basename "$PRIVATE_STORAGE_PATH")"
  printf 'flyway_schema_version='; psql -XAt -c "select coalesce((select version from flyway_schema_history where success order by installed_rank desc limit 1), 'none')"
} > "$work_dir/manifest.txt"
(cd "$work_dir" && sha256sum database.dump private-storage.tar.gz manifest.txt > SHA256SUMS)
tar -C "$work_dir" -czf - . | age -r "$AGE_RECIPIENT" \
  > "$BACKUP_DIRECTORY/eduincluziv-$stamp.tar.gz.age"
chmod 600 "$BACKUP_DIRECTORY/eduincluziv-$stamp.tar.gz.age"
find "$BACKUP_DIRECTORY" -maxdepth 1 -type f -name 'eduincluziv-*.tar.gz.age' \
  -mtime +29 -delete
echo "Encrypted backup created: eduincluziv-$stamp.tar.gz.age"
