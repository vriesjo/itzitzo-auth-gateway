#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ENV_FILE="${SCRIPT_DIR}/.local.env.auth.gateway"

cd "${SCRIPT_DIR}"

if [ -f "$ENV_FILE" ]; then
  echo "Loading environment variables from $ENV_FILE"
  set -a
  # shellcheck disable=SC1090
  . "$ENV_FILE"
  set +a
else
  echo "Warning: $ENV_FILE not found. Proceeding with the current environment." >&2
fi

# The env file sets SPRING_PROFILE. Spring Boot reads SPRING_PROFILES_ACTIVE.
if [ -z "${SPRING_PROFILES_ACTIVE:-}" ]; then
  export SPRING_PROFILES_ACTIVE="${SPRING_PROFILE:-local,dev}"
fi

exec ./gradlew :service:bootRun "$@"
