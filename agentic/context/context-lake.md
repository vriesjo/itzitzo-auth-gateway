# Context lake

The context lake is the slice an agent reads and writes during spec-driven development. The loop itself stays in [spec-driven-design.md](../workflow/spec-driven-design.md). This file names the entities, the pack for each phase, and the catalog a later pass can generate.

Git is the ingest. The entities are files that already exist. The lake is a design-and-change catalog for this repository.

```mermaid
flowchart LR
    subgraph loop [SpecDrivenLoop]
        PlanNode[Plan]
        FeatureNode[FeatureIssue]
        ScenarioNode[Scenario]
        SpecNode[Specification]
        BuildNode[Implementation]
    end
    subgraph lake [ContextLake]
        CatalogNode[Catalog]
        HandoffNode[ActiveContext]
        LessonsNode[Lessons]
        SkillNode[FeatureSkill]
    end
    PlanNode --> FeatureNode
    FeatureNode --> ScenarioNode
    FeatureNode --> SpecNode
    SpecNode --> BuildNode
    CatalogNode --> PlanNode
    CatalogNode --> FeatureNode
    HandoffNode --> BuildNode
    LessonsNode --> PlanNode
    SkillNode --> FeatureNode
```

## Entities

- **Feature.** A `## Feature:` entry in [specifications.md](specifications.md). Fields: title, status (`Draft`, `Approved`, `In-progress`, `Done`), priority, bounded context, and a Resources section that links the scenario, the issue, and the plan.
- **Scenario.** A scenario in [scenarios.md](scenarios.md): Gherkin, technical analysis, and acceptance criteria.
- **Change.** The feature issue in [agentic/run/issues/](../run/issues/) and the approved plan in `plans/`.
- **System.** The boundaries for the bounded context in [architecture.md](architecture.md).
- **Handoff.** [agentic/run/active-context.md](../run/active-context.md). It lists only features whose specification status is `In-progress`.
- **Lesson.** [lessons-learned.md](lessons-learned.md).
- **Action.** The feature-specification skill at [.github/skills/feature-specification/SKILL.md](../../.github/skills/feature-specification/SKILL.md), reached from Cursor through [.cursor/skills/feature-specification/SKILL.md](../../.cursor/skills/feature-specification/SKILL.md). The ship gate uses the review guidelines in [docs/reviews/](../../docs/reviews/).

## Phase packs

Each phase loads one pack and writes one pack back.

- **Plan.** Read the architecture for the bounded context, the scenarios that flow touches, the lessons, and the handoff. Write a plan in `plans/`.
- **Define feature.** Read the approved plan and the matching scenario and specification sections. Write the issue, the scenario, the specification entry, and the links between them.
- **Build.** Read the approved issue, its scenario, its functional requirements, and the verification commands. Write the code and set the specification status to `In-progress`.
- **Ship.** Read the diff against those functional requirements and the guidelines in [docs/reviews/](../../docs/reviews/). Set the status to `Done`, remove the feature from the handoff, and add a lesson only when a new pitfall showed up.

## Catalog contract

A later pass generates `agentic/context/context.md` from the entity files. This design does not generate that file.

One row per feature: status, bounded context, scenario, issue, and plan. The same pass lists holes:

- an `In-progress` feature missing from the handoff
- a behavior feature with no scenario link
- a link that does not resolve

`context.md` is derived. The specification, the scenario, the issue, and the handoff stay the source of those facts.

## Out of scope

Ownership, production health, and compliance scorecards are out of scope. So are a second store and a catalog that spans repositories. Runtime telemetry stays on the existing export path.
