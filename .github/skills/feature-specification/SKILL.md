---
name: feature-specification
description: Prepare a repository feature specification after a plan is approved. Update agentic/context/specifications.md, agentic/context/scenarios.md, and the feature issue. Use when an agentic plan is approved, or when the user runs /feature-specification.
---

# Feature Specification Workflow

Use this skill to prepare feature-planning documents in this repository. The output is a specification for future implementation, not the implementation itself.

Follow the file map and section shape in the repository-root `AGENTS.md`. Do not copy paths from older issue files. Those notes record past sessions and still name files that are not in the repo.

Do not modify application code, create a remote GitHub issue, or begin implementation as part of this workflow unless the user separately asks for it.

## Workflow

### 1. Plan and analyze

1. Read `AGENTS.md` and `agentic/context/lessons-learned.md` first. Follow repository-specific instructions and avoid repeating known mistakes.
2. Inspect `agentic/context/specifications.md`, `agentic/context/architecture.md`, and `agentic/run/active-context.md`. Read `agentic/context/scenarios.md` when the feature refers to an existing scenario or changes a documented user flow.
3. Inspect relevant source, tests, configuration, and an existing issue file under `agentic/run/issues/`. Check `git status` before editing; preserve all unrelated and pre-existing changes.
4. Ask focused questions for missing decisions that materially affect scope, behavior, compatibility, status, or priority. Do not guess. If no status is provided, propose `Draft`; ask the user to choose a priority rather than inventing one.
5. Prepare a concise analysis containing the problem, current implementation and relevant files, requirements, proposed technical direction, dependencies/risks, and a sequenced implementation plan. Check the proposed direction against the architecture and relevant scenarios.
6. Present the analysis and proposed plan for user review. Wait for the user's approval before editing the specification, scenarios, or issue files. If the user has already explicitly approved a concrete plan in the conversation, continue without asking for redundant approval.

### 2. Update the specification

Append or update a feature section in `agentic/context/specifications.md`. Follow the feature shape in `AGENTS.md`:

- `## Feature: <clear feature title>`
- Status, priority, parent specs, bounded context, and a concise overview
- A functional requirements table with stable IDs (`FR-01`, `FR-02`, ...)
- Non-functional requirements, or an explicit `Not yet` when none are defined
- A sequenced plan
- A `Resources` section linking the scenario anchor and the feature issue when those files exist

Preserve the user's requested scope and terminology. Keep the plan high-level enough to guide implementation but specific to this repository. Do not mark a feature `In-progress` merely because its specification is being drafted.

When the feature introduces or changes a supported flow, add or update the scenario in `agentic/context/scenarios.md` using the repository template in `AGENTS.md`: Gherkin, high-level technical analysis, and acceptance criteria.

### 3. Create the feature implementation document

Create `agentic/run/issues/feature-<short-kebab-case-title>.md`. Use a relevant existing feature file for section order only. Take file paths from `AGENTS.md`, not from the older issue. Include:

- Feature title, status, priority, context, and bounded context
- The same FR table and implementation plan as `agentic/context/specifications.md`; keep the wording and IDs in sync
- Relevant NFRs, if defined
- The application contract when the feature has one
- The Gherkin scenario, or a link to it in `agentic/context/scenarios.md`
- A technical analysis covering the current code and configuration, coupling points, likely files, the proposed implementation, and material risks
- Acceptance criteria that can be checked during future implementation

Update `agentic/run/active-context.md` only when the feature status is `In-progress`. A `Draft` feature stays in `agentic/context/specifications.md` and is not added to the handoff. Link the specification, scenario, and issue. Make clear whether implementation has started; do not imply that code changes were made. Remove the feature from active context when its status becomes `Done`.

## Verification and handoff

- Re-read both new or updated feature sections and confirm the FR IDs, wording, status, priority, and plan match.
- Confirm the feature section is in `agentic/context/specifications.md`. Anchor edits on unique surrounding text and inspect the result.
- Review the resulting diff and run a whitespace and diff check. Do not run application tests for documentation-only changes.
- Update `agentic/context/lessons-learned.md` with a concise reusable lesson when this work reveals a new process pitfall.
- Report the specification path and issue-file path. State clearly that this workflow prepared specifications only.

## Invocation

`/agentic` calls this procedure after the plan is approved. Cursor uses this same procedure through `.cursor/skills/feature-specification/SKILL.md`.

In GitHub Copilot CLI, invoke this skill with the feature idea, for example:

```text
/feature-specification Add switchable user persistence with a Hibernate adapter alongside jOOQ.
```

If starting with no detailed description, invoke `/feature-specification` and provide the feature idea when prompted. Copilot CLI can reload project skills with `/skills reload`; use `/skills info feature-specification` to confirm it is available.
