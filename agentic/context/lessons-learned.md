# Lessons learned

- For JWT changes, keep signing and verification keys separate (private/public) and ensure any key-discovery endpoint returns only public key material.
- Gatling module runs with `./gradlew :performance:gatlingRun -Dgatling.simulationClass=<fqcn>` and accepts env/system profile parameters (`GATLING_USERS`, `GATLING_RAMP`, `GATLING_RPS`, `GATLING_DURATION`, `GATLING_BASE_URL`).
- Use Gatling checks plus assertions (p95/p99/failure-rate) in simulations so CI fails automatically on SLA regressions.
- Keep auth performance feeders idempotent by generating unique emails per virtual user to avoid sign-up collisions under load.
- Memory specifications may contain repeated feature headings; verify the new feature is appended in the intended location using uniquely anchored context.
- For repeatable feature-spec drafting, use `.github/skills/feature-specification/SKILL.md` and keep requirements and issue-file content synchronized before any implementation starts.
- For Hibernate entities in this repo, provide an explicit no-arg constructor (or equivalent) so JPA can instantiate entities during adapter-backed tests and runtime operations.
- For repository-scoped Copilot CLI MCP servers, configure them in `.github/mcp.json` and specify the server type explicitly; instructions files alone do not register MCP servers.
- For virtual-thread planning in this repo, decide coroutine-first vs Reactor-first upfront and document whether API contracts must stay unchanged before writing FRs.
- Verify third-party GitHub Action tag spelling against upstream before using it; Trivy Action releases use a `v` prefix (for example, `@v0.28.0`).
- When a GitHub Action reads pull request metadata with the repository `GITHUB_TOKEN`, explicitly grant `pull-requests: read`; explicit job permissions disable all unspecified scopes.
- When broadening workflow push triggers for selected jobs, explicitly gate ancillary jobs and reports so they retain their intended branch scope.
- In UI adapters using `WebClient`, prefer suspend functions with `awaitSingleOrNull()` for request paths that need to remain non-blocking, and expose submitting state by awaiting endpoint promises in the view.
- With Gradle 9.x, Vaadin plugin `24.5.x` can fail in `vaadinPrepareFrontend` with `ResolvedConfiguration.getFiles()`; using `com.vaadin` plugin `24.10.10` resolves it while keeping the application BOM at `24.5.0` avoids Spring Security classpath regressions in UI tests.
- With Spring Boot 3.4.x, keep `vaadin-bom` on 24.5.x; if the Gradle Vaadin plugin is 24.10.x, explicitly align Hilla engine/runtime dependencies to 24.10.x to avoid startup runner mismatches.
