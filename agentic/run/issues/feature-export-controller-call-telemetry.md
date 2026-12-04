# Feature: Export controller call telemetry

## Status

Done

## Priority

P2

## Context

A `/gateway/*` call enters a WebFlux controller, then `UserService` or `SessionService`, then `UserJooqRepository` (blocking JDBC) or `SessionRedisRepository` (Reactor).

The service now creates those spans with a local OpenTelemetry SDK, exports OTLP, and ships with a collector and Prometheus for local use. It does not add a Java agent and it does not auto-instrument Spring, JDBC, or Redis. `:service:ktlintCheck` and `:service:test` passed. That span work is [manual-opentelemetry.plan.md](../../context/plans/manual-opentelemetry.plan.md). FR-01 through FR-07 are implemented.

This extension does not change span code. The collector writes the JSON file, exposes metrics on `:8889`, exports logs to Loki, and exports traces to Tempo. obseye is a separate Compose project on the `monitoring` network. This repository only changes the gateway collector so it can reach obseye through `host.docker.internal`. obseye's Prometheus scrape, Grafana datasources, and Tempo service are a later plan in that repository. The approved plan for this extension is [export-to-obseye.plan.md](../../context/plans/export-to-obseye.plan.md).

The later obseye plan has to match this contract: leave Loki on host `3100` (set `allow_structured_metadata: true` if Loki rejects the push), add Tempo with OTLP HTTP published as host `4418` to container `4318` and a Grafana Tempo datasource at `http://tempo:3200`, and scrape `host.docker.internal:8889`. It must not publish cAdvisor on `8080` or Prometheus on `9090`.

## Bounded context

Service request path from a controller method through the service method to the repository call. This extension is the collector export to Loki and Tempo. Gateway route filters and the UI are out of scope.

## Application contract

Not a REST contract. The service exports OTLP to `OTEL_EXPORTER_OTLP_ENDPOINT`, default `http://127.0.0.1:4318`. The collector accepts OTLP on gRPC `:4317` and HTTP `:4318`. It writes traces, metrics, and logs to `/data/my-telemetry-output.json` and exposes metrics on `:8889`. Prometheus scrapes `otel-collector:8889` every 5 seconds. Gateway Prometheus stays published on host `6060`.

The logs pipeline also exports OTLP HTTP to `http://host.docker.internal:3100/otlp`. The exporter appends `/v1/logs`. The traces pipeline also exports OTLP HTTP to `http://host.docker.internal:4418`. The exporter appends `/v1/traces`. The `otel-collector` service sets `extra_hosts` so `host.docker.internal` resolves to `host-gateway`. Metrics stay on `:8889` for the local scrape and for a later obseye scrape of `host.docker.internal:8889`.

## Functional requirements (FR)

| ID | Title | Description |
| --- | --- | --- |
| FR-01 | Manual spans | Create a custom span for each public method on `UserController`, `SessionController`, `UserService`, `SessionService`, and `UserJooqRepository`, and for `McpChatController.chat`. `logout` and `chat` are blocking. The other controller and service methods are suspending. |
| FR-02 | Nested call chain | A controller span is the parent of the service span, which is the parent of the repository span. Redis spans are opened in `SessionService` around the `await` of `SessionRedisRepository`, so the span covers the round-trip. |
| FR-03 | Operation metrics | The same helper records histogram `gateway.operation.duration` and counter `gateway.operation.count`. Attributes are the operation name and whether the call failed. |
| FR-04 | Log export | Existing Logback events are exported as OTLP logs and carry the active trace id. Console logging stays. |
| FR-05 | Collector file | `service/otel-collector-config.yaml` receives OTLP over gRPC and HTTP and writes traces, metrics, and logs through the file exporter to `/data/my-telemetry-output.json`, flushed every 5 seconds. |
| FR-06 | Prometheus scrape | The collector also exposes metrics on `0.0.0.0:8889`. `service/prometheus.yml` scrapes `otel-collector:8889` every 5 seconds. |
| FR-07 | Local stack | `otel-collector` and `prometheus` run on the `dev` and `local` Compose profiles, on `appnet`, with `4317`, `4318`, and `8889` published. `make up` starts them with Postgres and Redis. The image is `otel/opentelemetry-collector-contrib`. Gateway Prometheus stays on host `6060`. |
| FR-08 | Loki logs | The logs pipeline exports to the file exporter and to `otlp_http/loki` at `http://host.docker.internal:3100/otlp`. The exporter appends `/v1/logs`. |
| FR-09 | Tempo traces | The traces pipeline exports to the file exporter and to `otlp_http/tempo` at `http://host.docker.internal:4418`. The exporter appends `/v1/traces`. The `otel-collector` service sets `extra_hosts` so `host.docker.internal` resolves to `host-gateway`. |

## Non-functional requirements (NFR)

| ID | Title | Description |
| --- | --- | --- |
| NFR-01 | Manual SDK only | Use the OpenTelemetry API and SDK directly. Do not attach the Java agent and do not auto-instrument Spring, JDBC, or Redis. |
| NFR-02 | No secrets | Span and metric attributes are the operation name and the error flag. Tokens, passwords, emails, and session ids are not recorded. |
| NFR-03 | Coroutine context | Suspend spans use `Span.asContextElement()` so the parent survives a coroutine thread hop. The function is local because the OpenTelemetry Kotlin extension 1.68 requires Kotlin 2.4. Blocking spans use `makeCurrent()`. |
| NFR-04 | Tests do not export | The test profile disables the SDK. The helper is tested with an in-memory exporter. |
| NFR-05 | Remote export is independent | A down Loki or Tempo does not stop the file exporter. Each remote exporter retries on its own. |

## Plan

1. Add the OpenTelemetry BOM, API, SDK, OTLP exporter, Kotlin context extension, and Logback appender to `:service`. Build one `OpenTelemetrySdk` bean from `OTEL_EXPORTER_OTLP_ENDPOINT` (default `http://127.0.0.1:4318`) and service name `itzitzo-auth-gateway`. Disable the SDK in `application-test.yml`.
2. Add the suspend and blocking span helper. Both record the exception, set error status, end the span, and record `gateway.operation.duration` and `gateway.operation.count`.
3. Wrap the controller, service, and jOOQ methods named in FR-01. Wrap each Redis call in `SessionService` around `await`.
4. Install `OpenTelemetryAppender` from the SDK bean and add it to `service/src/main/resources/logback-spring.xml`.
5. Add `service/otel-collector-config.yaml` and `service/prometheus.yml` as specified in FR-05 and FR-06.
6. Add the Compose services and extend `make up`. Ignore `service/telemetry/*.json`.
7. When the code matches FR-01 through FR-07, describe the local collector in `agentic/context/architecture.md`. This step is done.
8. Add `otlp_http/loki` at `http://host.docker.internal:3100/otlp` on the logs pipeline beside `file`, and `otlp_http/tempo` at `http://host.docker.internal:4418` on the traces pipeline beside `file`. Leave the metrics pipeline as `file` plus `prometheus`.
9. Set `extra_hosts` on the `otel-collector` service so `host.docker.internal` resolves to `host-gateway`.
10. When the collector config matches FR-08 and FR-09, update the telemetry bullet in `agentic/context/architecture.md`.

Agreed collector configuration:

```yaml
receivers:
  otlp:
    protocols:
      grpc:
        endpoint: 0.0.0.0:4317
      http:
        endpoint: 0.0.0.0:4318
exporters:
  file:
    path: /data/my-telemetry-output.json
    flush_interval: 5s
  prometheus:
    endpoint: 0.0.0.0:8889
  otlp_http/loki:
    endpoint: http://host.docker.internal:3100/otlp
  otlp_http/tempo:
    endpoint: http://host.docker.internal:4418
service:
  pipelines:
    traces:
      receivers: [otlp]
      exporters: [file, otlp_http/tempo]
    metrics:
      receivers: [otlp]
      exporters: [file, prometheus]
    logs:
      receivers: [otlp]
      exporters: [file, otlp_http/loki]
```

## Scenario 16: Export a controller call as OpenTelemetry signals

### Gherkin

**Given** the service exports OTLP to the local collector

**And** the collector writes traces, metrics, and logs to `service/telemetry/my-telemetry-output.json`

**And** Prometheus scrapes the collector on port 8889

**And** the collector exports logs to Loki at `http://host.docker.internal:3100/otlp`

**And** the collector exports traces to Tempo at `http://host.docker.internal:4418`

**When** a client posts a login to `/gateway/login`

**Then** the file contains a trace whose spans are `UserController.login`, `UserService.login`, and `UserJooqRepository.findUser`, nested in that order

**And** the file contains `gateway.operation.duration` and `gateway.operation.count` for those operations

**And** log events for that call carry the same trace id

**And** those log events are sent to the Loki endpoint

**And** that trace is sent to the Tempo endpoint

**And** a refused Loki or Tempo export still leaves the file records in place

**And** the spans do not contain the password, token, email, or session id

### Technical analysis

- The service builds one `OpenTelemetrySdk` and exports OTLP. There is no Java agent. Spring, JDBC, and Redis are not auto-instrumented.
- Controller and service methods are suspending, except `UserController.logout` and `McpChatController.chat`. Suspend spans keep the parent with `Span.asContextElement()`. That function lives in the service because the OpenTelemetry Kotlin extension 1.68 is compiled for a newer Kotlin than 2.2. Blocking jOOQ spans use `makeCurrent()`.
- `SessionRedisRepository` returns Reactor types. A span around the method return would close before Redis replies, so `SessionService` opens the repository span around `await`.
- The collector image is `otel/opentelemetry-collector-contrib` because the file exporter and the Prometheus exporter are not in the core image. One file exporter serves the traces, metrics, and logs pipelines. The metrics pipeline also exports to Prometheus on `:8889`. Gateway Prometheus stays on host `6060`.
- The logs pipeline exports to the file and to `otlp_http/loki` at `http://host.docker.internal:3100/otlp`. The exporter appends `/v1/logs`, so the request path is `/otlp/v1/logs`. The traces pipeline exports to the file and to `otlp_http/tempo` at `http://host.docker.internal:4418`. The exporter appends `/v1/traces`. The `otel-collector` service maps `host.docker.internal` to `host-gateway`.
- obseye's Prometheus scrape of `host.docker.internal:8889`, its Grafana datasources, and its Tempo service are outside this repository.
- The test profile disables export. The span helper is covered with an in-memory exporter.

### Acceptance criteria

- `POST /gateway/login` writes a nested trace for `UserController.login`, `UserService.login`, and `UserJooqRepository.findUser` to `service/telemetry/my-telemetry-output.json` within the 5 second flush.
- The same file contains the duration histogram and the call counter for those operations, and Prometheus can scrape `localhost:8889`.
- Log events emitted during that call are in the file and carry the trace id. Console logging still works.
- A failed operation marks its span as error and increments the counter with the error flag set.
- Span and metric attributes do not include tokens, passwords, emails, or session ids.
- `:service:test` does not open an OTLP connection. The helper test proves parentage, error status, and one histogram point without a collector.
- The logs pipeline exporters are `file` and `otlp_http/loki` with endpoint `http://host.docker.internal:3100/otlp`.
- The traces pipeline exporters are `file` and `otlp_http/tempo` with endpoint `http://host.docker.internal:4418`.
- The metrics pipeline stays `file` and `prometheus` on `0.0.0.0:8889`.
- The `otel-collector` service maps `host.docker.internal` to `host-gateway`.
- With Loki listening on host port 3100, a login's log lines are accepted there, and the file still contains them.
- While nothing listens on host port 4418, the file still contains the login trace and the collector retries the Tempo export.

## Affected components

- [build.gradle](../../../build.gradle)
- [service/src/main/resources/logback-spring.xml](../../../service/src/main/resources/logback-spring.xml)
- [service/src/test/resources/application-test.yml](../../../service/src/test/resources/application-test.yml)
- [service/docker-compose.yml](../../../service/docker-compose.yml)
- [Makefile](../../../Makefile)
- `UserController`, `SessionController`, `McpAdminController`, `UserService`, `SessionService`, `UserJooqRepository`
- New collector and Prometheus files under `service/`

## Risks and compatibility

- A span opened around `return redisTemplate...` ends before Redis replies. Redis spans wrap the `await` in `SessionService`.
- The file exporter buffers until `flush_interval`. A 5 second flush makes the file visible without stopping the container.
- Export must be disabled in tests, otherwise OTLP connection attempts slow or fail the suite.
- `make up` will start two more containers. The published ports are `4317`, `4318`, and `8889`. Gateway Prometheus is on host `6060`.
- Tempo is not in obseye yet, so the traces exporter will log retries until that plan lands. The file exporter keeps working.
- A down Loki does the same for logs.
- `host.docker.internal` resolves from the collector only when `extra_hosts` maps it to `host-gateway`.

## Resources

- [Scenario 16: Export a controller call as OpenTelemetry signals](../../context/scenarios.md#scenario-16-export-a-controller-call-as-opentelemetry-signals)
- [Feature specification](../../context/specifications.md#feature-export-controller-call-telemetry)
- [Plan: manual spans](../../context/plans/manual-opentelemetry.plan.md)
- [Plan: export to obseye](../../context/plans/export-to-obseye.plan.md)
