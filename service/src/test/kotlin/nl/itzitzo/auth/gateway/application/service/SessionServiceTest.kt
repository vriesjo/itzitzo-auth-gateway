package nl.itzitzo.auth.gateway.application.service

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import io.opentelemetry.api.OpenTelemetry
import kotlinx.coroutines.runBlocking
import nl.itzitzo.auth.gateway.SessionDetails
import nl.itzitzo.auth.gateway.application.CookieSettings
import nl.itzitzo.auth.gateway.application.OperationTelemetry
import nl.itzitzo.auth.gateway.domain.AuthGatewayException.NotNullException
import nl.itzitzo.auth.gateway.domain.application.SessionService
import nl.itzitzo.auth.gateway.domain.model.SessionParameters
import nl.itzitzo.auth.gateway.domain.model.SessionParameters.Companion.getSessionParametersAttribute
import nl.itzitzo.auth.gateway.domain.model.User
import nl.itzitzo.auth.gateway.domain.model.UserIdQuery
import nl.itzitzo.auth.gateway.domain.port.UserRepository
import nl.itzitzo.auth.gateway.domain.provider.JwtTokenProvider
import nl.itzitzo.auth.gateway.domain.provider.SessionCookieProvider
import nl.itzitzo.auth.gateway.domain.rotator.SessionTokenRotator
import nl.itzitzo.auth.gateway.infra.outbound.cache.SessionRedisRepository
import nl.itzitzo.auth.gateway.infra.redisJacksonObjectMapper
import org.junit.jupiter.api.Test
import org.springframework.mock.http.server.reactive.MockServerHttpRequest
import org.springframework.mock.web.server.MockServerWebExchange
import reactor.core.publisher.Mono
import java.time.Duration
import java.time.ZonedDateTime

class SessionServiceTest {
  private val redis = mockk<SessionRedisRepository>()
  private val rotator = mockk<SessionTokenRotator>()
  private val users = mockk<UserRepository>()
  private val jwt = mockk<JwtTokenProvider>()
  private val service =
    SessionService(
      sessionCookieProvider =
        SessionCookieProvider(
          CookieSettings(name = "cookie-session", httpOnly = true, secure = true, sameSite = "Lax", path = "/"),
        ),
      redisSessionRepository = redis,
      sessionTokenRotator = rotator,
      userRepository = users,
      jwtTokenProvider = jwt,
      telemetry = OperationTelemetry(OpenTelemetry.noop()),
    )

  @Test
  fun `createSessionCookie stores the cookie, the exchange session, and Redis`() {
    val exchange = exchange()
    val key = slot<String>()
    val json = slot<String>()
    val ttl = slot<Duration>()
    every { redis.save(capture(key), capture(json), capture(ttl)) } returns Mono.just(true)

    val cookie = runBlocking { service.createSessionCookie(exchange) }

    cookie.name shouldBe "cookie-session"
    cookie.isHttpOnly shouldBe true
    cookie.isSecure shouldBe true
    cookie.sameSite shouldBe "Lax"
    cookie.path shouldBe "/"
    cookie.maxAge shouldBe Duration.ofDays(10)
    exchange.response.cookies
      .getFirst("cookie-session")!!
      .value shouldBe cookie.value
    val stored = getSessionParametersAttribute(exchange)
    stored.cookieValue shouldBe cookie.value
    stored.accessToken shouldBe null
    key.captured shouldBe "cookie-session:${cookie.value}"
    json.captured shouldContain "cookie-session:${cookie.value}"
    val slack = ttl.captured.seconds - Duration.ofDays(10).seconds
    (slack >= 0 && slack <= 20) shouldBe true
  }

  @Test
  fun `extendSessionCookie reloads the user and leaves Redis unchanged when rotation is not needed`() {
    val exchange = exchange()
    val expiresAt = ZonedDateTime.now().plusHours(1)
    every { redis.find("cookie-session:abc") } returns Mono.just(sessionJson(userId = 7, expiresAt = expiresAt))
    every { users.findUser(UserIdQuery(7)) } returns user()
    every { rotator.rotate("user", "access", "refresh", "cookie-session:abc") } returns
      SessionTokenRotator.RotationResult.NotNeeded

    val cookie = runBlocking { service.extendSessionCookie(exchange, "cookie-session:abc") }

    cookie.value shouldBe "cookie-session:abc"
    val stored = getSessionParametersAttribute(exchange)
    stored.accessToken shouldBe "access"
    stored.refreshToken shouldBe "refresh"
    verify(exactly = 0) { redis.save(any(), any(), any()) }
  }

  @Test
  fun `extendSessionCookie saves rotated tokens`() {
    val exchange = exchange()
    val expiresAt = ZonedDateTime.now().plusHours(1)
    val json = slot<String>()
    every { redis.find("cookie-session:abc") } returns Mono.just(sessionJson(userId = 7, expiresAt = expiresAt))
    every { users.findUser(UserIdQuery(7)) } returns user()
    every { rotator.rotate("user", "access", "refresh", "cookie-session:abc") } returns
      SessionTokenRotator.RotationResult.Rotated(accessToken = "new-access", refreshToken = "refresh")
    every { redis.save(any(), capture(json), any()) } returns Mono.just(true)

    runBlocking { service.extendSessionCookie(exchange, "cookie-session:abc") }

    val stored = getSessionParametersAttribute(exchange)
    stored.accessToken shouldBe "new-access"
    stored.refreshToken shouldBe "refresh"
    json.captured shouldContain "\"accessToken\":\"new-access\""
  }

  @Test
  fun `extendSessionCookie expires the cookie when the session is invalid`() {
    val exchange = exchange()
    val expiresAt = ZonedDateTime.now().plusHours(1)
    every { redis.find("cookie-session:abc") } returns Mono.just(sessionJson(userId = 7, expiresAt = expiresAt))
    every { users.findUser(UserIdQuery(7)) } returns user()
    every { rotator.rotate("user", "access", "refresh", "cookie-session:abc") } returns
      SessionTokenRotator.RotationResult.SessionInvalid
    every { redis.save(any(), any(), any()) } returns Mono.just(true)

    runBlocking { service.extendSessionCookie(exchange, "cookie-session:abc") }

    exchange.response.cookies["cookie-session"]!!.any { it.maxAge == Duration.ZERO } shouldBe true
  }

  @Test
  fun `extendSessionCookie fails when Redis has no session`() {
    val exchange = exchange()
    every { redis.find("cookie-session:missing") } returns Mono.empty()

    shouldThrow<NotNullException> {
      runBlocking { service.extendSessionCookie(exchange, "cookie-session:missing") }
    }.message shouldBe "Session not found for sessionId: cookie-session:missing"
  }

  @Test
  fun `extendSessionCookie fails when the stored session has no user id`() {
    val exchange = exchange()
    every { redis.find("cookie-session:abc") } returns
      Mono.just(sessionJson(userId = null, expiresAt = ZonedDateTime.now().plusHours(1)))

    shouldThrow<NotNullException> {
      runBlocking { service.extendSessionCookie(exchange, "cookie-session:abc") }
    }.message shouldBe "User ID not found in session details for sessionId: cookie-session:abc"
  }

  @Test
  fun `extendSessionCookie fails when the user does not exist`() {
    val exchange = exchange()
    every { redis.find("cookie-session:abc") } returns
      Mono.just(sessionJson(userId = 7, expiresAt = ZonedDateTime.now().plusHours(1)))
    every { users.findUser(UserIdQuery(7)) } returns null

    shouldThrow<NotNullException> {
      runBlocking { service.extendSessionCookie(exchange, "cookie-session:abc") }
    }.message shouldBe "User not found for userId: 7"
  }

  @Test
  fun `reattachSessionFromBearer reissues the cookie for the session named by sid`() {
    val exchange = exchange()
    val expiresAt = ZonedDateTime.parse("2026-11-10T12:00:00Z")
    every { jwt.sessionId("access") } returns "cookie-session:abc"
    every { redis.find("cookie-session:abc") } returns Mono.just(sessionJson(userId = 4, expiresAt = expiresAt))

    val reattached = runBlocking { service.reattachSessionFromBearer(exchange, "access") }

    reattached shouldBe true
    exchange.response.cookies
      .getFirst("cookie-session")!!
      .value shouldBe "cookie-session:abc"
    val stored = getSessionParametersAttribute(exchange)
    stored.cookieName shouldBe "cookie-session"
    stored.cookieValue shouldBe "abc"
    stored.userId shouldBe 4
    stored.accessToken shouldBe "access"
    stored.refreshToken shouldBe "refresh"
    stored.csrfToken shouldBe "csrf"
    verify(exactly = 0) { redis.save(any(), any(), any()) }
  }

  @Test
  fun `reattachSessionFromBearer creates nothing when the token has no sid`() {
    val exchange = exchange()
    every { jwt.sessionId("access") } returns null

    val reattached = runBlocking { service.reattachSessionFromBearer(exchange, "access") }

    reattached shouldBe false
    exchange.response.cookies.isEmpty() shouldBe true
    verify(exactly = 0) { redis.find(any()) }
  }

  @Test
  fun `reattachSessionFromBearer creates nothing when Redis has no document`() {
    val exchange = exchange()
    every { jwt.sessionId("access") } returns "cookie-session:missing"
    every { redis.find("cookie-session:missing") } returns Mono.empty()

    runBlocking { service.reattachSessionFromBearer(exchange, "access") } shouldBe false
    exchange.response.cookies.isEmpty() shouldBe true
  }

  @Test
  fun `reattachSessionFromBearer creates nothing when the stored token differs`() {
    val exchange = exchange()
    every { jwt.sessionId("other-access") } returns "cookie-session:abc"
    every { redis.find("cookie-session:abc") } returns
      Mono.just(sessionJson(userId = 4, expiresAt = ZonedDateTime.parse("2026-11-10T12:00:00Z")))

    runBlocking { service.reattachSessionFromBearer(exchange, "other-access") } shouldBe false
    exchange.response.cookies.isEmpty() shouldBe true
  }

  @Test
  fun `expireCookie adds a cookie with max age zero`() {
    val exchange = exchange()
    sessionParameters(cookieValue = "abc").setSessionParameterAttribute(exchange)

    service.expireCookie(exchange)

    val cookie = exchange.response.cookies.getFirst("cookie-session")!!
    cookie.value shouldBe "abc"
    cookie.maxAge shouldBe Duration.ZERO
  }

  @Test
  fun `saveSessionDetails writes the session document and a ttl that includes ten extra seconds`() {
    val expiresAt = ZonedDateTime.now().plusHours(2)
    val session = sessionParameters(accessToken = "access", refreshToken = "refresh", userId = 4, expiresAt = expiresAt)
    val json = slot<String>()
    val ttl = slot<Duration>()
    every { redis.save("cookie-session:abc", capture(json), capture(ttl)) } returns Mono.just(true)

    runBlocking { service.saveSessionDetails(session.createSessionDetails()) }

    json.captured shouldContain "\"accessToken\":\"access\""
    json.captured shouldContain "\"userId\":4"
    val slack = ttl.captured.seconds - Duration.ofHours(2).seconds
    (slack >= 0 && slack <= 15) shouldBe true
  }

  @Test
  fun `getSessionCookieByName prefixes a raw cookie and deserializes the Redis document`() =
    runBlocking {
      val expiresAt = ZonedDateTime.parse("2026-11-10T12:00:00Z")
      every { redis.find("cookie-session:abc") } returns Mono.just(sessionJson(4, expiresAt))

      val session = service.getSessionCookieByName("abc")

      session!!.sessionKey shouldBe "cookie-session:abc"
      session.userId shouldBe 4
      session.accessToken shouldBe "access"
      session.refreshToken shouldBe "refresh"
    }

  @Test
  fun `getSessionCookieByName keeps a cookie value that already has the session prefix`() =
    runBlocking {
      every { redis.find("cookie-session:abc") } returns Mono.just(sessionJson(4, ZonedDateTime.parse("2026-11-10T12:00:00Z")))

      service.getSessionCookieByName("cookie-session:abc")!!.sessionKey shouldBe "cookie-session:abc"
    }

  @Test
  fun `getSessionCookieByName returns null when Redis has no document`() =
    runBlocking {
      every { redis.find("cookie-session:missing") } returns Mono.empty()

      service.getSessionCookieByName("missing") shouldBe null
    }

  private fun exchange() = MockServerWebExchange.from(MockServerHttpRequest.get("/gateway/login").build())

  private fun sessionJson(
    userId: Int?,
    expiresAt: ZonedDateTime,
  ): String =
    redisJacksonObjectMapper.writeValueAsString(
      SessionDetails(
        sessionKey = "cookie-session:abc",
        userId = userId,
        authenticated = true,
        accessToken = "access",
        refreshToken = "refresh",
        csrfToken = "csrf",
        sessionCookieExpiresAt = expiresAt,
      ),
    )

  private fun sessionParameters(
    cookieValue: String = "abc",
    accessToken: String? = null,
    refreshToken: String? = null,
    userId: Int? = null,
    expiresAt: ZonedDateTime = ZonedDateTime.parse("2026-11-10T12:00:00Z"),
  ) = SessionParameters(
    cookieName = "cookie-session",
    cookieValue = cookieValue,
    cookieExpiresAt = expiresAt,
    accessToken = accessToken,
    refreshToken = refreshToken,
    userId = userId,
    csrfToken = "csrf",
  )

  private fun user() =
    User(
      id = 7,
      username = "user",
      email = "user@example.com",
      password = "hashed",
      verified = true,
      createdAt = null,
    )
}
