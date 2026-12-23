#!/usr/bin/env bash
set -euo pipefail

if [[ -z "${AQUASENSE_DB_PASSWORD:-}" ]]; then
  echo "Set AQUASENSE_DB_PASSWORD to the runtime application role secret." >&2
  exit 1
fi

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
psql -v ON_ERROR_STOP=1 -v app_password="${AQUASENSE_DB_PASSWORD}" "$@" \
  -f "${SCRIPT_DIR}/create-aquasense-app-role.sql"