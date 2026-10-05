# AGENTS.md

- When working from a chat session or an assigned issue, you must always follow the `Memory orchestration` instructions below.

## Memory orchestration 

### 1. During a chat session use Plan Mode as the Default
- Enter plan mode for ANY non-trivial tasks: 3+ tasks, or any task that requires architectural decisions or changes.
- If something goes sideways during the execution of a task, you should go back to plan mode to re-evaluate and adjust the plan.
- Use plan mode for verification tasks not just building: 
  - verify against architectural pattern ([architecture.md](.github/memory/architecture.md)), 
  - verify against requirements ([requirements-specification.md](.github/memory/requirements-specification.md)).

### 2. Subagents strategy
- For any task that requires more than 3 steps, you MUST create a subagent to handle each task.
- On task per subagent for focussed execution.

### 3. Self-Improvement loop
- After ANY correction or improvement to the codebase: update.
- Write rules for yourself in the [lessons.md](.github/memory/tasks/lessons/lessons.md) file in the memory bank. To prevent the same mistakes again.
- Always review the l[lessons.md](.github/memory/tasks/lessons/lessons.md) before starting a new task to ensure you are not repeating the same mistakes.

### 4. Verification and Testing
- Ask yourself: "Would I merge this code to main if I were a human developer?"
- Run ktlintCheck to ensure code style is correct.
- Run tests check logs demonstrate correctness.
- Add different behavioral tests for different types of code changes:

### 5. Issue Management
- If you get `/create issue ## Feature: ...` then scan [requirements-specification.md](.github/memory/requirements-specification.md)  
and create an issue based on FR and NFR description. If the description contains the phrase: `Revisit "scenario` or `Take a look at "## Scenario`. You MUST:
    - Scan [scenarios.md](.github/memory/scenarios.md) and take the recipe: `Gherkin description`, `Technical Implementation` and the `Acceptance Criteria` and use it to create the issue.
    - Also add the feature description and the FR and NFR tables to the issue. 
    - Create the issue *.md in the memory/issues folder.
- Before starting to work on any assigned issue you MUST do the following:
  - read [requirements-specification.md](.github/memory/requirements-specification.md) to scan for any references to the feature and its requirements (e.g ## Feature: XXXX).
  - read [active-context.md](.github/memory/active-context.md) to scan the current focus for the feature if already in progress (e.g ## Feature: XXXX).
  - read [architecture.md](.github/memory/architecture.md) and adhere to the architectural patterns and guidelines when working on the issue. 
  If you find that the issue requires an architectural change, please refer to the step below.
- If you make architectural changes, you MUST update the architecture.md immediately
after completing the task/session. Also see if the readme.md needs to be updated with new architectural patterns or changes.
- If the issue gets ASSIGNED to copilot agent to work on, during the execution of the issue, you MUST:
  - verify against architectural pattern ([architecture.md](.github/memory/architecture.md)) and update if necessary.,
  - verify against [scenarios.md](.github/memory/scenarios.md) and add or update scenarios when needed.
    - And then you MUST update the Technical Implementation section to the issue based on the ## Scenario - ### Technical Implementation when needed.
 - Update the status to `In-progress` of the feature in the [requirements-specification.md](.github/memory/requirements-specification.md) before starting your work.
- Update [active-context.md](.github/memory/active-context.md) to share the current focus and context of the work.
