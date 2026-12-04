# Export gateway telemetry for obseye

This plan is only the auth-gateway half. Obseye compose, Grafana, the Prometheus scrape, and Tempo itself are a later plan. After this plan is approved, the next spec-driven step is the feature issue, the scenario, and the specification. Application and collector changes start only after that feature update is approved.

## Current behavior

The service posts OTLP to `http://127.0.0.1:4318`. [service/otel-collector-config.yaml](../../../service/otel-collector-config.yaml) writes traces, metrics, and logs to `service/telemetry/my-telemetry-output.json` and exposes metrics on `:8889`. [service/prometheus.yml](../../../service/prometheus.yml) scrapes that endpoint, and Compose publishes Prometheus on host `6060`. The span work is implemented: [../specifications.md](../specifications.md), Scenario 16, [feature-export-controller-call-telemetry.md](../../run/issues/feature-export-controller-call-telemetry.md).

obseye cannot see those signals. Its Prometheus does not scrape `8889`, the collector never pushes logs to Loki (`:3100`), and there is no trace exporter. The two Compose projects stay on separate networks (`appnet` and `monitoring`), so the collector reaches obseye through `host.docker.internal`.

## Target behavior

```mermaid
flowchart LR
  service[AuthGateway] -->|OTLP_4318| collector[OtelCollector]
  collector -->|file| jsonFile[telemetry_json]
  collector -->|metrics_8889| localProm[GatewayPrometheus_6060]
  collector -->|logs_otlp| loki[ObseyeLoki_3100]
  collector -->|traces_otlp| tempo[ObseyeTempo_4418]
```

- Application code, span names, and the local file sink stay as they are.
- Logs pipeline exports to the file and to `http://host.docker.internal:3100/otlp` (Loki appends `/v1/logs`).
- Traces pipeline exports to the file and to `http://host.docker.internal:4418` (Tempo OTLP HTTP `/v1/traces`).
- Metrics stay on `0.0.0.0:8889`. Gateway Prometheus on host `6060` stays. obseye will scrape `host.docker.internal:8889` in its own plan.
- The collector service gets `extra_hosts: ["host.docker.internal:host-gateway"]` so the alias resolves from the container.

Contract the later obseye plan must match:

- Leave Loki on host `3100`. If Loki rejects the push, set `allow_structured_metadata: true` in obseye's Loki config.
- Add Tempo with OTLP HTTP published as host `4418` to container `4318`, and a Grafana Tempo datasource at `http://tempo:3200`.
- Scrape `host.docker.internal:8889`. Do not publish cAdvisor on `8080` or Prometheus on `9090` (gateway and MCP already use those ports).

## Bounded context

Collector export only: [service/otel-collector-config.yaml](../../../service/otel-collector-config.yaml) and the `otel-collector` service in [service/docker-compose.yml](../../../service/docker-compose.yml). Extend the existing feature. Do not add a second feature, change Kotlin, move ports, or edit `/Users/vriesjo/Development/Home/obseye`.

## Steps

1. Update the existing feature issue, Scenario 16, [../specifications.md](../specifications.md), and [active-context.md](../../run/active-context.md). Add FR entries for the Loki and Tempo exporters. Keep FR-05 (file) and FR-06 (Prometheus on `8889`). [../architecture.md](../architecture.md) stays on the implemented file and Prometheus sinks until the collector config matches the new requirements. Set status to approved only after the feature text is accepted.
2. Add `otlphttp/loki` and `otlphttp/tempo` to the collector config and attach them to the logs and traces pipelines beside `file`. Leave the metrics pipeline as `file` plus `prometheus`.
3. Add the `host.docker.internal` extra host on the collector service.

## Verification

- `docker compose -f service/docker-compose.yml --profile dev config` succeeds and the collector still publishes `4317`, `4318`, and `8889`.
- `make up` starts the collector. The JSON file still receives traces, metrics, and logs after a login.
- With obseye Loki already on `3100`, the same login's log lines are queryable in Loki. Until the obseye Tempo plan exists, the traces exporter retries and the file sink still records the trace.

## Risks

- Tempo is not in obseye yet, so the traces exporter will log retries until that plan lands. The file exporter is independent and keeps working.
- A down Loki does the same for logs.
- `host.docker.internal` is the Docker Desktop path on this Mac. It is not a Linux host alias unless `host-gateway` is set, which this plan adds on the collector.
