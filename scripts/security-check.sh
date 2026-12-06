#!/usr/bin/env bash
# Lightweight repo hygiene checks for secrets and unsafe defaults.
# Exit non-zero on findings. Safe to run in CI or pre-push.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

fail=0

say() { printf '%s\n' "$*"; }
err() { printf 'SECURITY-CHECK: %s\n' "$*" >&2; fail=1; }

# 1) Real env files must not be tracked
while IFS= read -r path; do
  case "$path" in
    *.env.example) ;;
    *) err "tracked env file must not be committed: $path" ;;
  esac
done < <(git ls-files | grep -E '(^|/)\.env(\.|$)' || true)

# 2) No private Supabase project host hard-coded in source defaults
if git grep -n 'wmwrknemjkvnvjqsxwnn' -- ':!docs/**' ':!scripts/security-check.sh' >/dev/null 2>&1; then
  err "hard-coded Supabase project id found in the tree (remove defaults; use env vars)"
  git grep -n 'wmwrknemjkvnvjqsxwnn' -- ':!docs/**' ':!scripts/security-check.sh' || true
fi

# 3) Example env files exist
for f in .env.example backend/.env.example frontend/.env.example; do
  if [[ ! -f "$f" ]]; then
    err "missing $f"
  fi
done

# 4) .gitignore must ignore secrets but keep examples
if ! grep -q '^\.env$' .gitignore || ! grep -q '^!\.env\.example$' .gitignore; then
  err ".gitignore must contain '.env' and '!.env.example'"
fi

if [[ "$fail" -ne 0 ]]; then
  err "failed — fix the items above before merge"
  exit 1
fi

say "security-check: ok"
exit 0
