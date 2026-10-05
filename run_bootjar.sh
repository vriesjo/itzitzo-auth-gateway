#!/usr/bin/env bash
set -euo pipefail

# Purpose: build a runnable Spring Boot jar for :service and start it with java -jar
# Usage: ./run_bootjar.sh [--no-build] [extra java args...]

REPO_ROOT_DIR="$(cd "$(dirname "$0")" && pwd)"
ENV_FILE="$REPO_ROOT_DIR/.local.env.auth.gateway"
SKIP_BUILD=false

if [[ "${1:-}" == "--no-build" ]]; then
  SKIP_BUILD=true
  shift
fi

if [ -f "$ENV_FILE" ]; then
  echo "Loading environment variables from $ENV_FILE"
  set -a
  # shellcheck disable=SC1090
  . "$ENV_FILE"
  set +a
else
  echo "Warning: $ENV_FILE not found. Proceeding with current environment." >&2
fi

: "${SPRING_PROFILES_ACTIVE:=local,dev}"
export SPRING_PROFILES_ACTIVE
: "${JFR_START_OPTIONS:=-XX:StartFlightRecording=filename=pinning.jfr,settings=profile,threshold=0ms,dumponexit=true}"

if [ "$SKIP_BUILD" = false ]; then
  echo "Building service boot jar..."
  ./gradlew :service:bootJar
fi

JAR_FILE="$(ls "$REPO_ROOT_DIR"/service/build/libs/*.jar | grep -Ev -- '(-plain|-sources)\.jar$' | head -n1)"
if [ -z "$JAR_FILE" ]; then
  echo "No runnable boot jar found in service/build/libs" >&2
  exit 1
fi

echo "Starting $JAR_FILE with SPRING_PROFILES_ACTIVE=$SPRING_PROFILES_ACTIVE"
echo "Using JFR options: $JFR_START_OPTIONS"
exec java "$JFR_START_OPTIONS" -jar "$JAR_FILE" "$@"
