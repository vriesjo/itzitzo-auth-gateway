# Feature: Introduce ktlint static analysis

## Status

Done

## Priority

P2

## Context

Hand-written Kotlin in `:api`, `:service`, `:ui`, and `:performance` follows the same ktlint setup as stockio. The root build is Groovy. Kotlin is 2.2.0 and the wrapper is Gradle 8.10.2. Plugin `org.jlleitschuh.gradle.ktlint` 14.2.0 is applied with the engine pinned to 1.8.0. CI runs `ktlintCheck` on pull requests to `main`, pushes to `main`, and manual dispatch.

jOOQ writes generated Kotlin to `service/build/generated-src/jooq/main` and adds that directory to the service main source set. ktlint drops that directory and does not depend on `jooqCodegen`. Gatling simulations live in `performance/src/test/kotlin`. The root build disables the performance `test` task. Build, test, Trivy, and image jobs stay on `workflow_dispatch` because of an Actions usage limit.

`./gradlew ktlintCheck` passed. Kotlin compilation passed for `:api`, `:service`, `:ui`, and `:performance`. `:service:ktlintCheck --dry-run` does not run `jooqCodegen`.

## Bounded context

Build and static analysis

## Application contract

Not applicable. The feature adds the Gradle tasks `ktlintCheck` and `ktlintFormat`. It does not add a REST endpoint, message contract, or other runtime interface.

## Functional requirements (FR)

| ID | Title | Description |
| --- | --- | --- |
| FR-01 | Gradle ktlint plugin | Declare `org.jlleitschuh.gradle.ktlint` 14.2.0 on the root build with `apply false`, apply it to every subproject, and pin the ktlint engine to 1.8.0. |
| FR-02 | Exclude generated sources | Exclude `**/generated/**` and `**/build/**` from format and check. Service main ktlint tasks also drop source directories under `/build/generated/` and `/build/generated-src/`. `ktlintCheck` does not depend on `jooqCodegen`. |
| FR-03 | EditorConfig | Keep the existing `[*]` and `[*.md]` sections. For `*.kt`, `*.kts`, and `*.kt.ftl`, set 2-space indent, `max_line_length` off, and disable trailing commas on call sites and declaration sites. Leave `ktlint_code_style` unset. Do not disable `import-ordering`. |
| FR-04 | Format existing Kotlin | Format hand-written Kotlin in `:api`, `:service`, `:ui`, and `:performance` so `ktlintCheck` passes with no baseline file. Do not format jOOQ output. |
| FR-05 | CI lint gate | Run `./gradlew ktlintCheck` on pull requests to `main`, pushes to `main`, and manual dispatch. That task covers all four modules and does not run Gatling. Build, test, Trivy, and image jobs stay on `workflow_dispatch`. |
| FR-06 | Document the tasks | After the tasks match this feature, name `ktlintCheck` and `ktlintFormat` in the architecture build line and in the README. |

## Non-functional requirements (NFR)

| ID | Title | Description |
| --- | --- | --- |
| NFR-01 | Style-only diff | Formatting changes indentation, imports, spacing, wrapping, and trailing commas. It does not change program behavior. |
| NFR-02 | Stable ktlint release | Use ktlint 1.8.0. Do not adopt a 2.0 alpha. |
| NFR-03 | Unset code style | Leave `ktlint_code_style` unset so ktlint 1.8 keeps `ktlint_official` for every rule that EditorConfig does not disable. |

## Plan

1. Declare plugin 14.2.0 with `apply false` in `build.gradle`. In `template-setup.gradle`, apply it on every subproject, pin `version.set("1.8.0")`, exclude `**/generated/**` and `**/build/**`, and remove the `disabledRules` try/catch.
2. On `:service`, remove the `runKtlintCheckOverMainSourceSet` dependency on `jooqCodegen`. Drop `/build/generated/` and `/build/generated-src/` directories from `BaseKtLintCheckTask` tasks whose name contains `MainSourceSet`.
3. Replace the `[*.{kt,kts}]` EditorConfig section with the stockio Kotlin section. Keep the existing `[*]` and `[*.md]` sections.
4. Run `ktlintFormat` on `:api`, `:service`, `:ui`, and `:performance`. Fix violations the formatter cannot correct.
5. Restore pull-request and `main` push triggers for the lint job only. Gate build, test, and security so they stay manual. Make the report job treat those skipped jobs as acceptable.
6. Update `agentic/context/architecture.md` and `README.md`, then run `ktlintCheck` and compile the Kotlin modules.

Agreed Kotlin EditorConfig section:

```editorconfig
[{*.kt,*.kts,*.kt.ftl}]
max_line_length = off
indent_style = space
indent_size = 2
ktlint_standard_trailing-comma-on-call-site = disabled
ktlint_standard_trailing-comma-on-declaration-site = disabled
```

## Scenario 15: Check Kotlin style with ktlint

### Gherkin

**Given** hand-written Kotlin in `:api`, `:service`, `:ui`, and `:performance`

**And** jOOQ-generated Kotlin under `service/build/generated-src`

**When** a developer or CI runs `./gradlew ktlintCheck`

**Then** style violations in hand-written Kotlin fail the check

**And** generated jOOQ sources are not part of the check

**And** the check does not run `jooqCodegen` or Gatling

**And** `./gradlew ktlintFormat` rewrites hand-written Kotlin to the repository EditorConfig

### Technical analysis

- The root build declares `org.jlleitschuh.gradle.ktlint` 14.2.0 with `apply false`. `template-setup.gradle` applies it to every subproject and pins the engine with `version.set("1.8.0")`. Gradle 8.10.2 already satisfies that plugin.
- `ktlint_code_style` stays unset. ktlint 1.8 then uses `ktlint_official` except where EditorConfig disables a rule. The current `disabledRules = ["import-ordering"]` try/catch is removed. Plugin 13 does not honor that property.
- Filters exclude `**/generated/**` and `**/build/**`. Those filters are not enough for a source directory added to the main source set. Service main ktlint tasks therefore drop directories whose path contains `/build/generated/` or `/build/generated-src/`. Stockio only checks `/build/generated/`, which does not match this repo's jOOQ directory.
- `ktlintCheck` stays a dependency of `check`. The CI lint job runs `./gradlew ktlintCheck` and does not run `:performance` Gatling. Build, test, Trivy, and image jobs remain `workflow_dispatch` only.
- `AuthGatewayException` is declared in `AuthGatewayException.kt`. The previous filename failed the ktlint filename rule.

### Acceptance criteria

- `:api`, `:service`, `:ui`, and `:performance` fail `ktlintCheck` when hand-written Kotlin breaks the EditorConfig or the enabled ktlint rules.
- Generated jOOQ Kotlin is excluded from both format and check, and `ktlintCheck` does not run `jooqCodegen`.
- Hand-written Kotlin is formatted to the EditorConfig, including 2-space indentation and no required trailing commas, and no baseline file is required.
- CI runs `./gradlew ktlintCheck` on pull requests to `main`, pushes to `main`, and manual dispatch. It does not run Gatling. Build, test, Trivy, and image jobs stay manual.
- Kotlin compilation still succeeds after formatting.
- The architecture build line and the README name `ktlintCheck` and `ktlintFormat` only after those tasks match this feature.

## Affected components

- [build.gradle](../../../build.gradle)
- [template-setup.gradle](../../../template-setup.gradle)
- [.editorconfig](../../../.editorconfig)
- [.github/workflows/ci.yml](../../../.github/workflows/ci.yml)
- [architecture.md](../../context/architecture.md)
- [README.md](../../../README.md)
- Hand-written `*.kt` under `api`, `service`, `ui`, and `performance`

## Risks and compatibility

- `ktlintFormat` will rewrite most hand-written Kotlin files. The diff must stay limited to style.
- Some ktlint 1.8 rules are not autocorrected. Those need a manual edit before `ktlintCheck` can pass.
- A path check that only looks for `/build/generated/` would still lint `service/build/generated-src`.
- Restoring `pull_request` without gating build and test would start the paused CI jobs.
- Plugin 14.2.0 and engine 1.8.0 are the stockio versions. They run on Gradle 8.10.2. No wrapper bump is required.

## Resources

- [Scenario 15: Check Kotlin style with ktlint](../../context/scenarios.md#scenario-15-check-kotlin-style-with-ktlint)
- [Feature specification](../../context/specifications.md#feature-introduce-ktlint-static-analysis)
- [Plan](../../context/plans/harden-ktlint-setup.plan.md)
