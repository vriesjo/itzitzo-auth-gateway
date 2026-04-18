# Auth-Gateway

<p align="center">
<i>It started as a Auth/JWT and API Gateway experiment.</i>
</p>

<p align="center">
<i>Soon it evolved into an automated spec-driven development project.</i>
</p>
<p align="center">
<i>Finally, a memory bank was introduced to prevent Copilot from “vibe coding.”</i>
</p>

## Agenda
- Introduction
- Architecture
- Scenarios
- The Memory Bank
- Demo (Live)

---

## Introduction
- **Auth-gateway** is a Spring Boot gateway for authentication, user management, and secure request forwarding. <br/> 
- **Key Technologies:** Spring Boot (Kotlin), Vaadin (React), JooQ, PostgreSQL, Redis.

*References: [README.md], [architecture.md]*

---

## Architecture
- **Component Overview:**

```mermaid
flowchart TD
	UI[Web UI Vaadin/Hilla]
	Gateway[Spring Boot Gateway]
	Redis[Redis - Session/Cache]
	Postgres[PostgreSQL DB]
	Downstream[Downstream Services]

	UI -- REST/BrowserCallable --> Gateway
	Gateway -- JDBC/jOOQ --> Postgres
	Gateway -- Redis Client --> Redis
	Gateway -- HTTP --> Downstream
```

- **Session Management:** Sessions are managed by secure cookies and stored in Redis.
- **JWT Key Management:** Asymmetric signing (RSA256), public key endpoint.
- **Design Patterns:** Hexagonal Architecture (Api, Ports, Infra), Filter chaining.

*References: [architecture.md]*

---

## Scenarios
- **User Login:** Authenticates and returns session token.
- **User Signup:** Registers new users.
- **Account Verification:** Verifies unverified accounts.
- **User Logout:** Ends session and invalidates token.
- **User Deletion:** Removes user account.
- **Get Users by Verification Status:** Lists users filtered by verification.
- **Retrieve JWT Public Key:** Exposes public key for token verification.
- Each scenario includes: Gherkin description, technical implementation, acceptance criteria.

*References: [scenarios.md]*

---

## The Memory Bank
- **What is the Memory Bank?** Centralized documentation and workflow orchestration for agents.
- **How it works:**
  - Agent builds a context by reading the memory bank before planning.
  - It adheres to the memory orchestration instructions (e.g):
    - Verification and testing routines.
    - Update documentation (architecture, scenarios) when needed.
    - Maintaining active context to keep focus. 
    - Self-Improvement loop for lessons learned.
- **Issue Creation Workflow:**
    - User creates a feature requirement referring to a scenario.
    - User creates a scenario with technical implementation and acceptance criteria.
    - Agent scans and creates issue in memory/issues folder.

---

## Demo (Live)
- **Demo Overview:**
  - Demo the user flows and show the downstream forwarding in action.
  - Showcasing the memory bank in action (optional).
