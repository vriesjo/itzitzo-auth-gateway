# Feature: Adopt Virtual Threads via Coroutine Offloading for Blocking Persistence Paths

- Status: Draft
- Priority: P1
- Context: The gateway runs on WebFlux/Netty and currently combines reactive request handling with blocking JDBC repository access (jOOQ/JPA). This feature introduces a coroutine-first virtual-thread offloading approach so blocking persistence work no longer risks event-loop starvation, while keeping existing WebFlux/Gateway APIs unchanged.

## Functional Requirements (FR)

| ID | Title | Description |
|----|-------|-------------|
| FR-01 | Shared virtual-thread coroutine dispatcher | Provide one shared coroutine dispatcher backed by Java virtual threads for blocking persistence offloading. |
| FR-02 | Offload blocking repository calls from request paths | Ensure blocking PostgreSQL repository operations used during request handling are executed through coroutine offloading (`withContext(vtDispatcher)` or equivalent bridge), not on Netty event-loop threads. |
| FR-03 | Preserve current external API behavior | Keep existing REST endpoints, gateway routing behavior, and response contracts unchanged while introducing virtual-thread offloading internally. |
| FR-04 | Remove unsafe async/blocking anti-patterns | Remove fire-and-forget request-path side effects (for example unmanaged `subscribe()` in service logic) and prohibit `runBlocking` in request execution paths. |
| FR-05 | Verify thread-model safety and regression risk | Add focused tests/observability checks demonstrating request-path blocking work is offloaded and does not regress functional behavior or key latency/error expectations. |

### Plan

1. Add a virtual-thread-backed coroutine dispatcher bean and wire it as the standard dispatcher for blocking persistence sections.
2. Trace user/session request flows that currently touch blocking repositories and refactor them to coroutine-first offloading boundaries while preserving controller contracts.
3. Replace unmanaged async usage in request paths (for example service-level fire-and-forget subscription) with structured coroutine/reactive composition.
4. Add guardrails/documentation in code and tests to prevent `runBlocking` use on request paths.
5. Add focused integration/behavior checks plus lightweight observability assertions that confirm offloading behavior and no API contract regression.

## Non-Functional Requirements (NFR)

Not yet

## Technical Analysis

### Current implementation

- Runtime stack is Spring Boot 3.4 + Spring Cloud Gateway + WebFlux on JDK 21.
- Redis session persistence is reactive (`ReactiveRedisTemplate`), while PostgreSQL user persistence is blocking via JDBC-backed jOOQ/Hibernate adapters.
- Request paths include reactive filters (`SessionCookieFilter`) that call `SessionService.extendSessionCookie`, which invokes `userRepository.findUser(...)` during token rotation.
- `UserService.login` currently persists session updates using unmanaged fire-and-forget subscription (`saveSession(...).subscribe()`), which weakens request-path control.
- Existing API/flow contracts are documented in scenarios and should remain unchanged for this feature.

### Coupling points and likely files/components

- Dispatcher/config wiring: `service/src/main/kotlin/.../Application.kt` (or dedicated config package).
- Request-path reactive filters and session flow: `filter/web/SessionCookieFilter.kt`, `session/service/SessionService.kt`.
- User flows with blocking repository usage: `user/domain/service/UserService.kt`, `user/api/UserController.kt`.
- Blocking repositories: `user/infra/UserJooqRepository.kt`, `user/infra/UserHibernateRepository.kt`.
- Integration tests to protect behavior: existing user/session/filter integration tests under `service/src/test/kotlin/...`.

### Proposed implementation direction

- Introduce a shared virtual-thread-backed coroutine dispatcher (`vtDispatcher`) and use coroutine context boundaries (`withContext(vtDispatcher)`) around blocking JDBC repository calls reached from request execution.
- Keep WebFlux/Gateway interfaces and endpoint contracts unchanged, using bridges where needed between coroutine and Reactor pipelines.
- Replace unmanaged async subscription in request handling with structured composition to preserve completion/error propagation.
- Add targeted tests/observability checks that assert offloading boundaries and protect existing functional behavior.

### Material risks and compatibility considerations

- Incorrect bridge points can still execute blocking work on event-loop threads and degrade throughput.
- Mixing Reactor and coroutine code requires consistent error/cancellation propagation rules.
- Virtual-thread offloading may change latency distribution; verify with focused regression checks before broader rollout.

## Acceptance Criteria

- [ ] A shared virtual-thread-backed coroutine dispatcher exists and is used for blocking persistence offloading.
- [ ] Blocking repository work in request paths is offloaded off event-loop threads via coroutine boundaries.
- [ ] Existing endpoint contracts and gateway behavior remain unchanged.
- [ ] Unmanaged request-path subscription and `runBlocking` anti-patterns are removed/guarded in migrated flows.
- [ ] Focused tests/observability checks validate functional parity and thread-model safety.

---

*This document defines a specification only; implementation is not started by this workflow.*
