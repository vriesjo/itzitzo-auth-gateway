# Manual OpenTelemetry for controller calls

Local-only observability for the auth-gateway service. No Java agent. After this plan is approved, the next spec-driven step is the feature issue, the scenario, and the specification. Application code starts only after that feature is approved.

## Current behavior

The service has actuator and Logback, and no OpenTelemetry SDK, collector, or Prometheus. A `/gateway/*` call enters a WebFlux controller, then `UserService` or `SessionService`, then `UserJooqRepository` (blocking JDBC) or `SessionRedisRepository` (Reactor). There is no span around that chain.

## Target behavior

A controller call exports three signals to a local collector:

- A root span for the controller method, with child spans for the service method and the repository call.
- A duration histogram and a call counter for the same operations.
- Existing Logback events exported as OTLP logs, carrying the active trace id.

The collector writes traces, metrics, and logs to one file and exposes metrics on `:8889`. Prometheus scrapes that endpoint. Spring, JDBC, and Redis are not auto-instrumented.

Span and metric attributes are the operation name and error flag only. Tokens, passwords, emails, and session ids stay off the telemetry.

## Bounded context

Service module only:

- `UserController`, `SessionController`, and `McpAdminController.chat`
- `UserService` and `SessionService`
- `UserJooqRepository`
- Redis calls made from `SessionService`, because a span around `return redisTemplate...` would end before the reply

Gateway route filters and the UI are out of scope. Grafana is not added. Prometheus is the metrics database the collector exposes.

## Steps

1. Add the OpenTelemetry BOM, API, SDK, OTLP exporter, Kotlin context extension, and Logback appender to `:service`. Build one `OpenTelemetrySdk` bean from `OTEL_EXPORTER_OTLP_ENDPOINT` (default `http://127.0.0.1:4318`) and service name `itzitzo-auth-gateway`. Tests disable the SDK in `application-test.yml`.
2. Add a helper with two entry points. Suspend spans use `span.asContextElement()` so the parent survives coroutine thread hops. Blocking spans use `makeCurrent()` for jOOQ. Both record the exception, set error status, and end the span. The same helper records `gateway.operation.duration` and `gateway.operation.count`.
3. Wrap each public controller and service method, each `UserJooqRepository` method, and each `SessionRedisRepository` call inside `SessionService`. The Redis span starts before `await` and ends after it. Child spans use the parent context, so the trace is controller, then service, then repository.
4. Install `OpenTelemetryAppender` from the SDK bean and add it to `service/src/main/resources/logback-spring.xml`. Console logging stays as it is.
5. Add `service/otel-collector-config.yaml`. The image is `otel/opentelemetry-collector-contrib`, because the file and Prometheus exporters are not in the core collector image.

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
service:
  pipelines:
    traces:
      receivers: [otlp]
      exporters: [file]
    metrics:
      receivers: [otlp]
      exporters: [file, prometheus]
    logs:
      receivers: [otlp]
      exporters: [file]
```

6. Add `service/prometheus.yml` with `job_name: otel-collector`, `scrape_interval: 5s`, and target `otel-collector:8889`.
7. Add `otel-collector` and `prometheus` to the `dev` and `local` profiles in `service/docker-compose.yml` on `appnet`. Publish `4317`, `4318`, and `8889`. Bind-mount the collector config and `service/telemetry` onto `/data`. Bind-mount `prometheus.yml`. Ignore `service/telemetry/*.json`. Extend `make up` so the collector and Prometheus start with Postgres and Redis.

## Verification

- Unit-test the helper with an in-memory span exporter: a child span is parented correctly, an exception marks the span as error, and the histogram records one point. No collector required.
- `./gradlew :service:test` and `:service:ktlintCheck`.
- With the stack up, `POST /gateway/login` writes a trace whose spans are `UserController.login`, `UserService.login`, and `UserJooqRepository.findUser` into `service/telemetry/my-telemetry-output.json`, and Prometheus can scrape `localhost:8889`.

## Risks

- A span opened around `return redisTemplate...` ends before Redis replies. Redis spans wrap the `await` in `SessionService`.
- The file exporter buffers until `flush_interval`. A 5 second flush makes the file visible without stopping the container.
- Export must be disabled in tests, otherwise OTLP connection attempts slow or fail the suite.
