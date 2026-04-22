#!/usr/bin/env bash
set -euo pipefail

# Purpose: load local env file and run the service with SPRING_PROFILES_ACTIVE
# Usage: ./run.sh

REPO_ROOT_DIR="$(cd "$(dirname "$0")" && pwd)"
ENV_FILE="$REPO_ROOT_DIR/.local.env.auth.gateway"

if [ -f "$ENV_FILE" ]; then
  echo "Loading environment variables from $ENV_FILE"
  # Export variables defined in the file. Ignore lines starting with # and empty lines.
  set -a
  # shellcheck disable=SC1090
  . "$ENV_FILE"
  set +a
else
  echo "Warning: $ENV_FILE not found. Proceeding with current environment." >&2
fi

# Allow overriding SPRING_PROFILES_ACTIVE from the environment; default to local,dev
: "${SPRING_PROFILES_ACTIVE:=local,dev}"
export SPRING_PROFILES_ACTIVE

echo "Starting :service:bootRun with SPRING_PROFILES_ACTIVE=$SPRING_PROFILES_ACTIVE"

# Run Gradle bootRun for the service module
SPRING_PROFILES_ACTIVE="$SPRING_PROFILES_ACTIVE" ./gradlew :service:bootRun

