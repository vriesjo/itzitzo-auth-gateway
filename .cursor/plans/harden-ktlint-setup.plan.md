---
todos:
  - id: "docs"
    content: "Add Scenario 15, the specification entry, the issue doc, and an active-context note for the ktlint gate"
    status: completed
  - id: "gradle"
    content: "Match stockio: plugin 14.2.0 apply false, engine 1.8.0, generated and build excludes, drop jooqCodegen from ktlint"
    status: completed
  - id: "editorconfig"
    content: "Use stockio's Kotlin EditorConfig: 2-space indent, line length off, trailing commas disabled, code style unset"
    status: completed
  - id: "format"
    content: "Run ktlintFormat on hand-written api, service, ui, and performance Kotlin and fix anything the formatter cannot correct"
    status: completed
  - id: "ci"
    content: "Run ktlintCheck on PRs to main, pushes to main, and manual dispatch; keep build, test, security, and images manual"
    status: completed
  - id: "verify"
    content: "Run ktlintCheck, confirm jOOQ output is not linted, and compile the Kotlin modules"
    status: completed
isProject: false
---

# Introduce ktlint the way stockio does

Configure this repo like stockio: plugin `14.2.0`, ktlint `1.8.0`, the same EditorConfig, generated sources left out of the check, and a format of hand-written Kotlin so `ktlintCheck` passes with no baseline. Gateway behavior does not change. The diff is build config plus style.

## What stockio does

- Root plugins declare `org.jlleitschuh.gradle.ktlint` `14.2.0` with `apply false`. Every subproject applies it.
- The engine is pinned with `version.set('1.8.0')`. `ktlint_code_style` stays unset, so ktlint 1.8 keeps `ktlint_official` except where EditorConfig disables a rule. No 2.0 alpha.
- Filter excludes `**/generated/**` and `**/build/**`.
- Generated sources that are also on the main Kotlin source set are removed from `BaseKtLintCheckTask` tasks whose name contains `MainSourceSet`, so check and format do not read generator output.
- `ktlintCheck` is part of `check`. CI runs that check. The Gatling harness is linted with `ktlintCheck` only, not its test suite.
- EditorConfig is 2-space indent, `max_line_length = off`, and both trailing-comma rules disabled.
- Existing Kotlin was formatted. There is no baseline file.
- Architecture names the tasks. The README lists `./gradlew ktlintCheck` and `./gradlew ktlintFormat`.

## What this repo has today

- `build.gradle` applies plugin `13.1.0` on the root project. `template-setup.gradle` applies it again on every subproject and pins engine `1.8.0`.
- `disabledRules = ["import-ordering"]` sits in a try/catch. Plugin 13 does not support that property, so the disable does nothing. Stockio does not disable import ordering.
- jOOQ output is `service/build/generated-src/jooq/main` and is on the main Kotlin source set. `runKtlintCheckOverMainSourceSet` depends on `jooqCodegen`, so lint generates code and can check it. Stockio's path check looks for `/build/generated/`, which does not match `generated-src`.
- `.editorconfig` already sets Kotlin indent to 2, plus line endings and a 4-space default for other files. It does not set the stockio ktlint rules.
- `.github/workflows/ci.yml` is `workflow_dispatch` only, because of an Actions usage limit. The lint job also skips unless the event is a pull request or the ref is `main`.
- Gradle is 8.10.2. Plugin 14.2.0 supports that. No wrapper bump.

## Target behavior

- Same plugin, engine, EditorConfig rules, and generated-source exclusion as stockio.
- `ktlintFormat` rewrites hand-written Kotlin in `:api`, `:service`, `:ui`, and `:performance`. Generated jOOQ is not formatted. No baseline file.
- `./gradlew ktlintCheck` fails when hand-written Kotlin breaks those rules. It does not run `jooqCodegen` or Gatling.
- Automatic CI runs that lint command on pull requests to `main`, pushes to `main`, and manual dispatch. Build, test, Trivy, and image jobs stay on `workflow_dispatch`. Stockio has no usage pause; this repo does, so those other jobs stay gated.

## Steps

1. **Feature docs, before code.** Follow this repo's spec layout, using stockio's ktlint feature as the content model.
   - `docs/scenarios.md`: add `Scenario 15: Check Kotlin style with ktlint` (Gherkin, technical analysis, acceptance criteria).
   - `docs/specification.md`: add `Feature: Introduce ktlint static analysis` with status `In-progress`, priority `P2`, and FR/NFR entries for the plugin, generated-source exclusion, EditorConfig, format-without-baseline, CI lint gate, and the documented tasks.
   - `.github/memory/issues/feature-introduce-ktlint-static-analysis.md`: the same requirements, the stockio EditorConfig, and the jOOQ path note.
   - `.github/memory/active-context.md`: one current entry with links to the spec, scenario, and issue.

2. **Gradle, matching stockio.** In `build.gradle`, declare the plugin as `14.2.0` with `apply false`. In `template-setup.gradle`, apply it on subprojects, pin `version.set("1.8.0")`, and exclude `**/generated/**` and `**/build/**`. Delete the `disabledRules` try/catch.

   In the `:service` project, remove `runKtlintCheckOverMainSourceSet.dependsOn jooqCodegen`. Keep jOOQ on the main source set for compilation. Drop those directories from `BaseKtLintCheckTask` tasks whose name contains `MainSourceSet`. The path check must reject both `/build/generated/` and `/build/generated-src/`.

3. **EditorConfig.** Keep the existing `[*]` and `[*.md]` sections. Replace `[*.{kt,kts}]` with stockio's section: `max_line_length = off`, 2-space indent, and both trailing-comma rules disabled. Do not set `ktlint_code_style`. Do not disable `import-ordering`.

4. **Format.** Run `./gradlew ktlintFormat` for `:api`, `:service`, `:ui`, and `:performance`. Fix violations the formatter cannot correct. Do not format `service/build/generated-src`.

5. **CI lint gate.** Restore `pull_request` to `main` and `push` to `main`. Remove the lint job `if`, so `./gradlew ktlintCheck` runs for every trigger. Gate `build` and `test` to `workflow_dispatch`, and `security` to manual dispatch on `main`. Leave the image job dependent on build and test so it stays skipped. The report job must treat skipped build, test, and security as acceptable, and fail when lint is not success or those jobs actually fail.

6. **Close the docs.** Set the feature status to `Done` after verification. Name `ktlintCheck` and `ktlintFormat` in `docs/architecture.md` and add the two commands to `README.md`.

## Verification

- `./gradlew ktlintCheck --no-daemon` passes.
- `:service:ktlintCheck --dry-run` does not list `jooqCodegen`.
- If `service/build/generated-src` exists, the ktlint report has no files from it.
- Kotlin compilation passes for api, service, ui, and performance, including performance tests. Formatting must not change program behavior.
- `git diff --check` is clean.

## Risks

- `ktlintFormat` will touch most of the 77 Kotlin files. Review that diff as style only.
- Some ktlint 1.8 rules are not autocorrected. Those need a manual edit before `ktlintCheck` passes.
- Stockio's `/build/generated/` string does not match this repo's `generated-src` directory. Both strings stay in the path check.
- Restoring `pull_request` without gating build and test would start the paused jobs.
