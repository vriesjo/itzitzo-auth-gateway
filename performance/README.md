# Performance module (Gatling Kotlin DSL)

This module contains Gatling simulations for:

- `POST /gateway/sign-up` (`SignupSimulation`)
- `POST /gateway/verify` (`VerifySimulation`)
- `POST /gateway/login` (`LoginSimulation`)

Note: current gateway behavior expects Base64-encoded passwords for `verify` and `login` requests, while `sign-up` uses plain password payloads.

## Local run

Run a single simulation:

```bash
./gradlew :performance:gatlingRun \
  -Dgatling.simulationClass=nl.itzitzo.auth.gateway.performance.scenarios.LoginSimulation \
  -Dgatling.baseUrl=http://localhost:8080
```

Smoke profile (quick validation):

```bash
GATLING_USERS=10 \
GATLING_RAMP=10 \
GATLING_RPS=5 \
GATLING_DURATION=20 \
GATLING_BASE_URL=http://localhost:8080 \
./gradlew :performance:gatlingRun \
  -Dgatling.simulationClass=nl.itzitzo.auth.gateway.performance.scenarios.SignupSimulation
```
or 

```bash
GATLING_USERS=10 \
GATLING_RAMP=10 \
GATLING_RPS=5 \
GATLING_DURATION=3 \
GATLING_BASE_URL=http://localhost:8080 \ 
./performance/gatling-run.sh
```


## Configuration

Injection profile and thresholds can be set by system properties or environment variables:

- Users: `gatling.users` / `GATLING_USERS`
- Ramp seconds: `gatling.ramp` / `GATLING_RAMP`
- RPS: `gatling.rps` / `GATLING_RPS`
- Duration seconds: `gatling.duration` / `GATLING_DURATION`
- Base URL: `gatling.baseUrl` / `GATLING_BASE_URL`

SLA thresholds (examples):

- `gatling.sla.login.p95.ms` / `GATLING_SLA_LOGIN_P95_MS`
- `gatling.sla.login.p99.ms` / `GATLING_SLA_LOGIN_P99_MS`
- `gatling.sla.login.failureRate.percent` / `GATLING_SLA_LOGIN_FAILURE_RATE_PERCENT`

Equivalent keys exist for `signup` and `verify`.

## Reports

Gatling HTML reports are generated in:

`performance/build/reports/gatling`
