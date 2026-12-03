# Feature: Switchable User Repository Implementations

- Status: Done
- Priority: P1
- Context: The service currently relies on a jOOQ-backed user repository. Supporting a Hibernate/JPA implementation will allow the persistence technology to be selected through runtime configuration, while keeping application services independent of either persistence framework.

## Functional Requirements (FR)

| ID | Title | Description |
|----|-------|-------------|
| FR-01 | Persistence-neutral user repository port | Refactor the shared `UserRepository` contract and its query/model types so they do not expose jOOQ-generated records, jOOQ conditions, or other persistence-specific types. |
| FR-02 | Multiple repository adapters | Provide jOOQ and Hibernate/JPA adapters that implement the same user operations, including create, delete, verification, lookup, filtering, counting, and pagination. |
| FR-03 | Runtime repository selection | Select exactly one adapter using Spring runtime configuration. Keep jOOQ as the default for existing deployments, support an explicit Hibernate/JPA choice, and fail clearly for an unsupported selection value. |
| FR-04 | Consistent repository behavior | Preserve the existing user query semantics and result behavior across both adapters so callers do not need implementation-specific branches. |

### Plan

1. Introduce persistence-neutral user and query types, then refactor `UserRepository`, `UserQuery`, and service callers to use them instead of jOOQ records, conditions, and generated table fields.
2. Update the jOOQ adapter to implement the persistence-neutral contract without changing the current default behavior.
3. Add Hibernate/JPA persistence dependencies and user entity mappings for the existing users table, then implement the same repository operations using Hibernate/JPA.
4. Configure mutually exclusive Spring repository beans using a runtime property (for example, `user.repository.type=jooq|hibernate`), with jOOQ as the default and invalid values rejected clearly.
5. Add focused repository behavior tests for both adapters and configuration tests for default, explicit Hibernate/JPA selection, and invalid selection.

## Non-Functional Requirements (NFR)

Not yet

## Technical Analysis

### Current implementation

- `user/domain/port/UserRepository.kt` exposes jOOQ-generated `UsersRecord` and accepts `org.jooq.Condition`, so the port itself is persistence-specific.
- `user/api/model/UserQuery.kt` imports the generated `Users` table and converts query objects into jOOQ `Condition` instances.
- `UserJooqRepository` implements CRUD, verification, query, count, and pagination with jOOQ.
- `UserService` constructs filters using generated table fields and maps `UsersRecord` values to API responses. `SessionService` also creates a generated-table condition for user ID lookup.
- Both services already inject the `UserRepository` abstraction, so the port-and-adapter architecture is established; its types and query construction need decoupling.
- The project has PostgreSQL, jOOQ, and Spring Data JDBC dependencies. No Hibernate/JPA entity or JPA dependency was present at analysis time.

### Proposed implementation

Replace jOOQ-facing repository inputs and outputs with persistence-neutral user and query types. Keep jOOQ translations inside the jOOQ adapter and implement the same contract with Hibernate/JPA. Configure Spring to activate exactly one adapter through a runtime property, retaining jOOQ as the default for existing deployments and rejecting unsupported values.

### Key considerations

- Preserve the existing users table schema, password hashing, verified-account behavior, supported query filters, and pagination semantics.
- Map `created_at` and nullable database defaults consistently across both persistence adapters.
- Both adapters use the application's JDBC `DataSource`; Hibernate/JPA transaction management must coexist with current jOOQ configuration.
- Repository behavior and adapter selection should be tested without relying on implementation-specific service branches.

## Acceptance Criteria

- [x] `UserRepository` and query/result types no longer expose jOOQ-specific types.
- [x] Both jOOQ and Hibernate/JPA implementations satisfy the shared repository contract and behavior.
- [x] Runtime configuration selects one implementation, with jOOQ as the default and invalid values rejected clearly.
- [x] Tests cover repository behavior and implementation selection.

---

*This feature is being implemented from the repository requirements and current port/adapter structure. Keep this analysis and acceptance criteria synchronized with implementation progress.*
