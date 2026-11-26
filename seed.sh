#!/usr/bin/env bash
set -euo pipefail

SEED_DIR="${1:-seed_data}"


DB_CLIENT="${DB_CLIENT:-mysql}"
DB_HOST="${DB_HOST:-localhost}"
DB_PORT="${DB_PORT:-3306}"
DB_USER="${DB_USER:-root}"
DB_NAME="${DB_NAME:-moviedb}"

if [[ ! -d "$SEED_DIR" ]]; then
  echo "Error: Directory '$SEED_DIR' does not exist." >&2
  exit 1
fi

run_sql_file() {
  local file="$1"
  echo "Seeding: $file"

  if [[ "$DB_CLIENT" == "psql" ]]; then
    psql -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USER" -d "$DB_NAME" -v ON_ERROR_STOP=1 -f "$file"
  else
    mysql -h "$DB_HOST" -P "$DB_PORT" -u "$DB_USER" -p "$DB_NAME" < "$file"
  fi
}

standard_files=()
in_files=()

while IFS= read -r -d '' file; do
  base_name="$(basename "$file")"
  if [[ "$base_name" == *_in_* ]]; then
    in_files+=("$file")
  else
    standard_files+=("$file")
  fi
done < <(find "$SEED_DIR" -maxdepth 1 -type f -name "*.sql" -print0 | sort -z)

# Run non-_in_ SQL files first
for file in "${standard_files[@]}"; do
  run_sql_file "$file"
done

# Run _in_ join/relationship SQL files at the end
for file in "${in_files[@]}"; do
  run_sql_file "$file"
done

echo "Seeding completed successfully."