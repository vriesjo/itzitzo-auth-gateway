---
name: agentic
description: Start one pass through the spec-driven workflow and stop at the plan. Use when the user runs /agentic with a change, or asks to start an agentic run. A bugfix that leaves the current scenario unchanged does not use this skill.
---

# Agentic run

`/agentic` opens one pass through [agentic/workflow/spec-driven-design.md](../../../agentic/workflow/spec-driven-design.md). It does not invent a new workflow.

The same command is the entry in Cursor and in Copilot CLI. Cursor loads it through `.cursor/skills/agentic/SKILL.md`.

A bugfix that leaves the current scenario unchanged does not use this command. That change stays on the normal path in `AGENTS.md`.

The argument is the change, in the user's words. Example:

```text
/agentic Separate browser logout from the machine token path
```

## Plan

On the first invocation, run only the Plan phase.

1. Read `agentic/workflow/spec-driven-design.md`, `agentic/context/context-lake.md`, `agentic/run/active-context.md`, and `agentic/context/lessons-learned.md`.
2. Read the architecture in `agentic/context/architecture.md` and the scenarios in `agentic/context/scenarios.md` that this change touches.
3. Write `agentic/context/plans/<slug>.plan.md`. Include current behavior, target behavior, bounded context, steps, verification, and risks. Ask when status, priority, scope, compatibility, or behavior is materially ambiguous.
4. Stop. Do not write an issue. Do not edit a scenario or a specification. Do not edit application code.

Show the plan path and wait for the user to reply `approved`.

## Specify

When the user replies `approved` and the plan has no feature issue yet, follow `.github/skills/feature-specification/SKILL.md`. That skill writes the issue under `agentic/run/issues/`, the scenario, and the specification entry.

Stop again. Do not edit application code.

The open run is `agentic/run/active-context.md`. A `Draft` feature stays out of that handoff. The feature-specification skill adds it only when the status is `In-progress`.

## Build

A second `approved`, after the feature issue and the specification exist, allows the Build phase.

1. Re-read the approved issue, its scenario, its functional requirements, and `agentic/run/active-context.md`.
2. Set the feature status to `In-progress` in `agentic/context/specifications.md` and record the run in `agentic/run/active-context.md`.
3. Implement the smallest complete change that satisfies the approved requirements.
4. Stop for the ship review. Do not mark the feature `Done` in this step.

## Invocation

```text
/agentic Separate browser logout from the machine token path
```

Copilot CLI can reload project skills with `/skills reload`. Use `/skills info agentic` to confirm it is available.
