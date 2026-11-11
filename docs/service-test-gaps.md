# Service test gaps

Checked `service/src/main/kotlin/nl/itzitzo/auth/gateway` against `service/src/test/kotlin/nl/itzitzo/auth/gateway`.

A test is in the right directory when its package matches the production type it targets. `AbstractIntegrationTest` and `TestConfiguration` are test support. They do not mirror a production class and stay where they are.

## Tests in the right package

- `UserServiceTest` in `domain.service`
- `JwtTokenProviderTest` in `domain`
- `PasswordHashingTest` in `domain`
- `SessionServiceTest` in `domain.service`
- `SessionParametersTest` in `domain.model`
- `SessionConverterTest` in `domain.converter`
- `SessionCookieFactoryTest` in `domain.factory`
- `UserControllerTest` in `adapter.inbound.api`
- `SessionControllerTest` in `adapter.inbound.api`
- `WebFluxGlobalExceptionHandlerTest` in `adapter.inbound.api`
- `Base64PasswordTest` in `adapter.inbound`
- `UserFlowIntegrationTest` in `adapter.inbound.api` (disabled; it calls `POST /gateway/login`)
- `RequestLogFilterTest` in `adapter.inbound.filter`
- `SessionCookieFilterTest` in `adapter.inbound.filter`
- `WebExchangeSessionStoreTest` in `adapter.inbound.filter`
- `GatewayForwardFilterTest` in `adapter.inbound.filter` (`GatewayServiceFilter` with `protocol: http`)
- `GatewayForwardFilterIntegrationTest` in `adapter.inbound.filter`
- `GatewayRoutesTest` in `adapter.inbound.router`
- `GatewayConfigTest` in `adapter.inbound.router`
- `McpToolGatewayFilterTest` in `adapter.inbound.filter` (`GatewayServiceFilter` with `protocol: mcp`)
- `McpChatControllerTest` in `adapter.inbound.api`
- `UserRepositoryTypeConfigurationTest` in `infra`
- `UserRepositoryAdaptersIntegrationTest` in `infra` (`UserJooqRepository` and `UserHibernateRepository`)
- `RedisSessionRepositoryTest` in `infra` (`SessionRedisRepository`)
- `RedisConfigTest` in `infra`

## Still not executed

`UserFlowIntegrationTest` stays `@Disabled`. Its three login cases expect a full Spring context, a session attribute, a verified user, and a password hash for `123`. The checked-in `test-data.sql` inserts an unverified user, and the class does not start Redis. `UserControllerTest` covers the HTTP mapping for login, signup, verify, logout, delete, the user list, and the summary.

These files do not need a test of their own. A repository test, a service test, or Spring startup already uses them:

- `User`, `UserQuery`, `UserResults`, `PaginatedResult`
- `UserRepository` (the port; both adapters are tested)
- `UserJpaEntity`
- `CustomException`, `Logging`, `GatewayConstant`
- `Application`
