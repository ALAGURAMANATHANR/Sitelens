#!/usr/bin/env bash
# Verify the SQL-first Flyway layout: canonical files under database/migrations/,
# no duplicate V*.sql under the backend classpath source tree, and naming rules.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
fail=0
err() { printf 'MIGRATION-CHECK: %s\n' "$*" >&2; fail=1; }

CANON="database/migrations"
CLASS_SRC="backend/src/main/resources/db/migration"

if [[ ! -d "$CANON" ]]; then
  err "missing $CANON"
fi

shopt -s nullglob
files=("$CANON"/V*.sql)
if [[ ${#files[@]} -eq 0 ]]; then
  err "no V*.sql files in $CANON"
fi

prev=0
for f in $(printf '%s\n' "${files[@]}" | sort -V); do
  base="$(basename "$f")"
  if [[ ! "$base" =~ ^V([0-9]+)__[a-z0-9_]+\.sql$ ]]; then
    err "bad migration name (want V<n>__snake_case.sql): $base"
    continue
  fi
  n="${BASH_REMATCH[1]}"
  # strip leading zeros for numeric compare
  n=$((10#$n))
  if (( n <= prev )); then
    err "migration versions must be strictly increasing: $base"
  fi
  prev=$n
  # Quick ban on common Postgres-only tokens that break H2 PG mode
  if grep -nEi '\bJSONB\b|gen_random_uuid\s*\(|::(json|jsonb|uuid|text|int)|ILIKE\b|ON CONFLICT|RETURNING\b|CITEXT\b' "$f" >/dev/null; then
    err "Postgres-only syntax likely in $base (keep SQL H2 PG-mode portable)"
    grep -nEi '\bJSONB\b|gen_random_uuid\s*\(|::(json|jsonb|uuid|text|int)|ILIKE\b|ON CONFLICT|RETURNING\b|CITEXT\b' "$f" >&2 || true
  fi
done

# Classpath source tree must not carry its own V*.sql copies
dupes=("$CLASS_SRC"/V*.sql)
if [[ ${#dupes[@]} -gt 0 ]]; then
  err "do not commit V*.sql under $CLASS_SRC — Maven copies from $CANON"
  printf '  %s\n' "${dupes[@]}" >&2
fi

if [[ ! -f "$CLASS_SRC/README.md" ]]; then
  err "missing $CLASS_SRC/README.md pointer"
fi

if [[ "$fail" -ne 0 ]]; then
  err "failed"
  exit 1
fi
printf 'migration-check: ok (%d files in %s)\n' "${#files[@]}" "$CANON"
