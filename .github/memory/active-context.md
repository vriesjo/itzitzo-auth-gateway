# Active Context

Tell us what is the current active context for the agent. This should include:
- Reference to the feature definition in `.github/memory/requirements-specification.md` in the `## Feature` section.
- Steps worked on, including brief summary of the AGENTS.md `Workflow orchestration` routine in the `### Steps worked on` section.
- If you have any suggestions for next steps, add them in the `### Next possible steps (suggestions)` section.

## Feature: Switch from symmetric secretKey used for signing and verifying to an asymmetric secretKey pair
- Reference: .github/memory/requirements-specification.md##Feature: Switch from symmetric secretKey used for signing and verifying to an asymmetric secretKey pair

### Steps worked on
- Created issue for Feature: Switch from symmetric secretKey used for signing and verifying to an asymmetric secretKey pair, including FR, NFR, plan, and architectural context.
- Updated status to In-progress in requirements-specification.md.
- Implemented RS256 JWT signing/verification using RSA private/public keys in `JwtTokenProvider`.
- Updated session public key endpoint flow to return PEM-formatted public key only.
- Added/updated focused tests for asymmetric JWT behavior and public key exposure.
- Updated memory docs (`architecture.md`, `scenarios.md`, issue technical implementation) with the new JWT flow.

### Next possible steps (suggestions)
- Run and verify targeted tests for the updated JWT/session components.
- If all validations pass, finalize the feature and update requirements status.

## Feature: Implement Kotlin Gatling tests for the login, verify and signup flows
- Reference: .github/memory/requirements-specification.md##Feature: Implement Kotlin Gatling tests for the login, verify and signup flows

### Steps worked on
- Created issue and technical plan at `.github/memory/issues/feature-kotlin-gatling-auth-tests.md`.
- Scanned `requirements-specification.md`, `scenarios.md`, and `architecture.md` for authentication flows and performance testing needs.

### Next possible steps (suggestions)
- Implement `performance/` module and shared helpers (BaseSimulation, AuthFeeder, SessionHelper).
- Implement scenario simulations (SignupSimulation, VerifySimulation, LoginSimulation) and parameterized injection profiles.
- Integrate performance runs into CI and ensure reports are archived; fail pipeline on threshold violations.

