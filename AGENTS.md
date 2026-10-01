# AGENTS.md

When operating from an interactive chat session or executing an assigned issue, you must strictly follow the memory orchestration and operational standards defined below.

---

## Memory Orchestration & Execution Guidelines

### 1. Planning Mode
- **Default for Non-Trivial Tasks:** Always enter Planning Mode for tasks requiring 3+ steps, architectural decisions, or schema changes.
- **Verification Planning:** Use Planning Mode to verify existing code and proposed changes against:
    - Architectural patterns in [`architecture.md`](.github/memory/architecture.md)
    - Functional & non-functional requirements in [`requirements-specification.md`](.github/memory/requirements-specification.md)
- **Fallback Rule:** If execution deviates, fails, or encounters unexpected blockages, return to Planning Mode immediately to re-evaluate context and adjust the strategy.

---

### 2. Subagent Strategy
- **Delegation Threshold:** For any task requiring more than 3 distinct steps, delegate implementation to dedicated subagents.
- **Single Responsibility:** Assign exactly **one task per subagent** to ensure focused, isolated execution and clear context boundaries.

---

### 3. Continuous Self-Improvement
- **Pre-Task Check:** Always read [`lessons.md`](.github/memory/tasks/lessons/lessons.md) prior to starting any new task to avoid repeating past errors.
- **Feedback Loop:** Whenever a correction, fix, or optimization is made to the codebase, document the root cause and preventive rule in [`lessons.md`](.github/memory/tasks/lessons/lessons.md).

---

### 4. Quality Assurance & Verification
Before marking any task as complete, perform the following verification steps:
1. **Developer Benchmark:** Ask yourself: *"Would I merge this code to `main` if I were a human staff engineer?"*
2. **Code Style & Formatting:** Execute `ktlintCheck` and resolve all style violations.
3. **Testing & Validation:** Run test suites and verify that test logs clearly demonstrate correctness across edge cases and new behavioral paths.

---

### 5. Issue Management Lifecycle

#### Creating Issues (`/create issue ## Feature: ...`)
1. **Scan Specification:** Read [`requirements-specification.md`](.github/memory/requirements-specification.md) for the specified feature.
2. **Process Scenario Instructions:** If the prompt references `Revisit scenario` or `Take a look at ## Scenario`:
    - Locate the recipe in [`scenarios.md`](.github/memory/scenarios.md).
    - Extract the `Gherkin description`, `Technical Implementation`, and `Acceptance Criteria`.
    - Attach the extracted scenario along with the feature description and FR/NFR tables.
3. **Save Issue File:** Store the generated markdown file under `.github/memory/issues/`.

#### Pre-Execution Setup (On Issue Assignment)
Before writing or altering any code:
1. Read [`requirements-specification.md`](.github/memory/requirements-specification.md) for relevant feature scope.
2. Read [`active-context.md`](.github/memory/active-context.md) to align on current work-in-progress.
3. Read [`architecture.md`](.github/memory/architecture.md) to ensure adherence to established system patterns.
4. Update the feature status to `In-progress` in [`requirements-specification.md`](.github/memory/requirements-specification.md).
5. Update [`active-context.md`](.github/memory/active-context.md) to reflect current focus and intent.

#### Execution & Synchronization
- If architectural patterns change during execution, update [`architecture.md`](.github/memory/architecture.md) immediately and check if `README.md` requires updates.
- If user scenarios evolve, update [`scenarios.md`](.github/memory/scenarios.md) and sync the **Technical Implementation** section in the issue markdown accordingly.
