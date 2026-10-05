---
name: feature-specification
description: Prepare a repository feature specification by analyzing the codebase, drafting requirements and an implementation plan, then updating the memory-bank requirements and feature issue documents. Use when asked to plan or prepare feature specs before implementation.
---

# Feature Specification Workflow

Use this skill to prepare feature-planning documents in this repository. The output is a specification for future implementation, not the implementation itself.

Do not modify application code, create a remote GitHub issue, or begin implementation as part of this workflow unless the user separately asks for it.

## Workflow

### 1. Plan and analyze

1. Read the repository-root `AGENTS.md` and `.github/memory/tasks/lessons/lessons.md` first. Follow repository-specific instructions and avoid repeating known mistakes.
2. Inspect `.github/memory/requirements-specification.md`, `.github/memory/active-context.md`, and `.github/memory/architecture.md`. Read `.github/memory/scenarios.md` when the feature refers to an existing scenario or changes a documented user flow.
3. Inspect relevant source, tests, configuration, and an existing issue file under `.github/memory/issues/`. Check `git status` before editing; preserve all unrelated and pre-existing changes.
4. Ask focused questions for missing decisions that materially affect scope, behavior, compatibility, status, or priority. Do not guess. If no status is provided, propose `Draft`; ask the user to choose a priority rather than inventing one.
5. Prepare a concise analysis containing the problem, current implementation and relevant files, requirements, proposed technical direction, dependencies/risks, and a sequenced implementation plan. Check the proposed direction against the architecture and relevant scenarios.
6. Present the analysis and proposed plan for user review. Wait for the user's approval before editing the memory-bank files. If the user has already explicitly approved a concrete plan in the conversation, continue without asking for redundant approval.

### 2. Update the requirements specification

Append a feature section to `.github/memory/requirements-specification.md` using the established format:

- `## Feature: <clear feature title>`
- Status, priority, and concise context
- A Functional Requirements table with stable IDs (`FR-01`, `FR-02`, ...)
- A sequenced `### Plan` section with actionable implementation steps
- A Non-Functional Requirements section when applicable; if none are defined yet, state that explicitly rather than inventing requirements

Preserve the user's requested scope and terminology. Keep the plan high-level enough to guide implementation but specific to this repository. Do not mark a feature `In-progress` merely because its specification is being drafted.

### 3. Create the feature implementation document

Create `.github/memory/issues/feature-<short-kebab-case-title>.md`. Use a relevant existing feature file as the structural reference. Include:

- Feature title, status, priority, and context/description
- The same FR table and implementation plan as the requirements specification; keep the wording and IDs in sync
- Relevant NFRs, if defined
- A **Technical Analysis** section covering the current code/configuration, coupling points and likely files/components involved, the proposed implementation, and material risks or compatibility considerations
- Acceptance criteria that can be checked during future implementation

When the feature maps to a scenario in `.github/memory/scenarios.md`, include or reference that scenario's Gherkin description, technical implementation, and acceptance criteria in the feature document, in line with `AGENTS.md`.

Update `.github/memory/active-context.md` to record that the feature specification was prepared and link its requirements and issue-file references. Make clear whether implementation has started; do not imply that code changes were made.

## Verification and handoff

- Re-read both new/updated feature sections and confirm the FR IDs, wording, status, priority, and plan match.
- Confirm the feature section is in the intended location. This repository's memory documents may repeat headings, so anchor edits on unique surrounding text and inspect the result.
- Review the resulting diff and run a whitespace/diff check. Do not run application tests for documentation-only changes.
- Update `.github/memory/tasks/lessons/lessons.md` with a concise reusable lesson when this work reveals a new process pitfall.
- Report the requirements path and issue-file path. State clearly that this workflow prepared specifications only.

## Invocation

In GitHub Copilot CLI, invoke this skill with the feature idea, for example:

```text
/feature-specification Add switchable user persistence with a Hibernate adapter alongside jOOQ.
```

If starting with no detailed description, invoke `/feature-specification` and provide the feature idea when prompted. Copilot CLI can reload project skills with `/skills reload`; use `/skills info feature-specification` to confirm it is available.
