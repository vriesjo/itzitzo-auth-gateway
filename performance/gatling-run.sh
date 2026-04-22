#!/usr/bin/env bash
set -euo pipefail

# performance/run.sh - convenience wrapper to run Gatling simulations via Gradle
#
# Usage:
#   ./performance/run.sh [options]
#
# Options (can also be provided as environment variables):
#   --simulation CLASS     Gatling simulation class (env: SIMULATION_CLASS)
#   --users N              Number of users (env: GATLING_USERS)
#   --ramp S               Ramp-up time in seconds (env: GATLING_RAMP)
#   --rps N                Target RPS (env: GATLING_RPS)
#   --duration S           Test duration in seconds (env: GATLING_DURATION)
#   --base-url URL         Target base URL (env: GATLING_BASE_URL)
#   -h, --help             Show this help

# Defaults
GATLING_USERS="${GATLING_USERS:-10}"
GATLING_RAMP="${GATLING_RAMP:-10}"
GATLING_RPS="${GATLING_RPS:-5}"
GATLING_DURATION="${GATLING_DURATION:-20}"
GATLING_BASE_URL="${GATLING_BASE_URL:-http://localhost:8080}"
SIMULATION_CLASS="${SIMULATION_CLASS:-nl.itzitzo.auth.gateway.performance.scenarios.SignupSimulation}"
GRADLEW="${GRADLEW:-./gradlew}"

print_usage() {
  sed -n '1,120p' "$0" | sed -n '1,40p'
}

# Simple arg parsing
while [[ $# -gt 0 ]]; do
  case "$1" in
    --simulation)
      SIMULATION_CLASS="$2"; shift 2;;
    --users)
      GATLING_USERS="$2"; shift 2;;
    --ramp)
      GATLING_RAMP="$2"; shift 2;;
    --rps)
      GATLING_RPS="$2"; shift 2;;
    --duration)
      GATLING_DURATION="$2"; shift 2;;
    --base-url)
      GATLING_BASE_URL="$2"; shift 2;;
    -h|--help)
      print_usage; exit 0;;
    *)
      echo "Unknown argument: $1" >&2; print_usage; exit 2;;
  esac
done

echo "Running Gatling simulation: ${SIMULATION_CLASS}"
echo "  GATLING_USERS=${GATLING_USERS}"
echo "  GATLING_RAMP=${GATLING_RAMP}s"
echo "  GATLING_RPS=${GATLING_RPS}"
echo "  GATLING_DURATION=${GATLING_DURATION}s"
echo "  GATLING_BASE_URL=${GATLING_BASE_URL}"

# Export environment variables for Gradle/Gatling to pick up
export GATLING_USERS GATLING_RAMP GATLING_RPS GATLING_DURATION GATLING_BASE_URL

if [[ ! -x "$GRADLEW" ]]; then
  echo "Gradle wrapper not found or not executable at: $GRADLEW" >&2
  echo "Try: ./gradlew in repository root or set GRADLEW env var to point to your gradle wrapper." >&2
  exit 3
fi

# Run Gatling via Gradle. Simulation class must be provided to the Gradle property.
"$GRADLEW" :performance:gatlingRun -Dgatling.simulationClass="$SIMULATION_CLASS"

echo "Gatling run finished. Reports (if generated) are under performance/build/reports/gatling or build/reports/gatling depending on configuration."
