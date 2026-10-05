# Concurrency and Virtual Threads Migration Notes

## 1) Starting point: architecture before optimization

Before migration, the service combined:

- **WebFlux + Netty** request handling (reactive event-loop model).
- **Blocking PostgreSQL persistence** (jOOQ/JPA over JDBC).
- **Reactive Redis** session operations.

This means request handling started on Netty `NioEventLoop` threads, but some business flows still invoked blocking repository calls.  
The key risk was event-loop blocking/pinning when blocking work was not explicitly offloaded.

## 2) Migration story (short version)

Feature reference:  
`.github/memory/issues/feature-virtual-threads-blocking-persistence.md`

What we changed:

1. Added a shared coroutine dispatcher backed by Java virtual threads (`vtDispatcher`).
2. Kept existing HTTP/gateway contracts unchanged.
3. Offloaded blocking repository calls using `withContext(vtDispatcher)` in request-path business logic.
4. Removed unmanaged fire-and-forget request-path behavior (`subscribe()` side effect in login flow) in favor of structured suspension.
5. Kept verification and behavior checks with lint/tests to ensure no API regression.

Resulting model:

- Netty event-loop still accepts/processes reactive pipeline stages.
- Blocking signup/login/verify repository segments are executed on virtual threads.
- This reduces risk that JDBC/password-hash workloads pin or block event-loop threads.

## 3) Commands to inspect pinned threads / execution paths

Commands are maintained in:  
`docs/concurrency/commands.md`

Key usage flow:

1. Check recording status and dump JFR explicitly.
2. Capture thread dumps during active load.
3. Grep for both infrastructure threads (`NioEventLoop`) and business/db stack markers.
4. Use `jq` on JSON-exported thread data to isolate signup/user/jdbc/jooq/virtual-thread traces.

### jq example used in this analysis

```bash
jq -r '[.. | objects | select(has("name") and has("stack"))][] | select(([.name] + .stack | join(" ")) | test("virtual|signup|register|usercontroller|userservice|jooq|postgres|jdbc|hikariproxy|preparedstatement|gateway"; "i")) | .name + "\n" + (.stack | join("\n")) + "\n"' threads_4.json
```

How to read it:

- If you see `UserService.signup` / `UserJooqRepository.createUser` under a virtual-thread execution path, offloading is active for that captured moment.
- If a dump only shows `NioEventLoop` and housekeeping (`HikariPool`, `LazyCleaner`) without business frames, it is inconclusive (sample timing issue).

## 4) Conclusions

- Seeing `NioEventLoop` threads in dumps is **expected** in WebFlux apps.
- A single dump is often insufficient; virtual threads can be short-lived under load.
- Best evidence comes from repeated captures during active Gatling runs and correlating business stack frames with virtual-thread execution.
- Our captured evidence confirmed signup path execution on virtual-thread-backed flow at snapshot time; DB-frame visibility still depends on sampling timing.
