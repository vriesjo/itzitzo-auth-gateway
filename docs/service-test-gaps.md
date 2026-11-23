# Service test gaps

Checked `service/src/main/kotlin/nl/itzitzo/auth/gateway` against `service/src/test/kotlin/nl/itzitzo/auth/gateway`.

A test directory follows the source tree: `application`, `domain`, and `infra` (`inbound` / `outbound`). `AbstractIntegrationTest` is shared test support and stays in the root test package.

## Tests

- `UserServiceTest` and `SessionServiceTest` in `application.service`
- `SessionParametersTest`, `SessionConverterTest`, and `WebExchangeSessionStoreTest` in `domain.model`
- `JwtTokenProviderTest` and `SessionCookieFactoryTest` in `domain.provider`
- `SessionTokenRotatorTest` in `domain.rotator`
- `CryptTest` in `util`
- `UserControllerTest`, `SessionControllerTest`, `McpChatControllerTest`, and `UserFlowIntegrationTest` in `infra.inbound.rest` (`UserFlowIntegrationTest` is disabled; it calls `POST /gateway/login`)
- `WebFluxGlobalExceptionHandlerTest` in `infra.inbound.exception`
- `RequestLogFilterTest`, `SessionCookieFilterTest`, `GatewayForwardFilterTest`, `McpToolGatewayFilterTest`, and `GatewayForwardFilterIntegrationTest` in `infra.inbound.filter`
- `GatewayRoutesTest` and `GatewayConfigTest` in `infra.inbound.gateway`
- `RedisSessionRepositoryTest` and `RedisConfigTest` in `infra.outbound.cache`
- `UserRepositoryTypeConfigurationTest` and `UserRepositoryJooqIntegrationTest` in `infra.outbound.persistence`

## Still not executed

`UserFlowIntegrationTest` stays `@Disabled`. Its three login cases expect a full Spring context, a session attribute, a verified user, and a password hash for `123`. The checked-in `test-data.sql` inserts an unverified user, and the class does not start Redis. `UserControllerTest` covers the HTTP mapping for login, signup, verify, logout, delete, the user list, and the summary.

These files do not need a test of their own. A repository test, a service test, or Spring startup already uses them:

- `User`, `UserQuery`, `UserResults`, `PaginatedResult`
- `UserRepository` (the port; both adapters are tested)
- `UserJpaEntity`
- `CustomException`, `Logging`, `GatewayConstant`
- `Application`
