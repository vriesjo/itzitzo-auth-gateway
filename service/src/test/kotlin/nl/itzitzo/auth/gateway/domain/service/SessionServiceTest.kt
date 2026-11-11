package nl.itzitzo.auth.gateway.domain.service

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import nl.itzitzo.auth.gateway.SessionDetails
import nl.itzitzo.auth.gateway.adapter.inbound.filter.retrieveSessionParameters
import nl.itzitzo.auth.gateway.adapter.inbound.filter.storeSessionParametersAsAttribute
import nl.itzitzo.auth.gateway.domain.JwtTokenProvider
import nl.itzitzo.auth.gateway.domain.UserIdQuery
import nl.itzitzo.auth.gateway.domain.factory.CookieSettings
import nl.itzitzo.auth.gateway.domain.factory.SessionCookieFactory
import nl.itzitzo.auth.gateway.domain.model.SessionParameters
import nl.itzitzo.auth.gateway.domain.model.User
import nl.itzitzo.auth.gateway.domain.model.VerifyTokenResult
import nl.itzitzo.auth.gateway.domain.port.UserRepository
import nl.itzitzo.auth.gateway.infra.SessionRedisRepository
import nl.itzitzo.auth.gateway.infra.redisJacksonObjectMapper
import org.junit.jupiter.api.Test
import org.springframework.mock.http.server.reactive.MockServerHttpRequest
import org.springframework.mock.web.server.MockServerWebExchange
import org.springframework.test.util.ReflectionTestUtils
import reactor.core.publisher.Mono
import java.time.Duration
import java.time.ZonedDateTime

class SessionServiceTest {
  private val redis = mockk<SessionRedisRepository>()
  private val jwt = mockk<JwtTokenProvider>()
  private val users = mockk<UserRepository>()
  private val service =
    SessionService(
      sessionCookieFactory =
        SessionCookieFactory(
          CookieSettings(name = "cookie-session", httpOnly = true, secure = true, sameSite = "Lax", path = "/"),
        ),
      redisSessionRepository = redis,
      jwtTokenProvider = jwt,
      userRepository = users,
      vtDispatcher = Dispatchers.Unconfined,
    )

  @Test
  fun `getPublicKey should return PEM formatted public key`() {
    val mockPublicKeyBase64 = "A".repeat(140)
    ReflectionTestUtils.setField(service, "publicKeyBase64", mockPublicKeyBase64)
    val wrappedKey = mockPublicKeyBase64.chunked(64).joinToString("\n")

    service.getPublicKey() shouldBe "-----BEGIN PUBLIC KEY-----\n$wrappedKey\n-----END PUBLIC KEY-----"
  }

  @Test
  fun `getPublicKey rejects a blank key`() {
    ReflectionTestUtils.setField(service, "publicKeyBase64", " ")

    shouldThrow<IllegalArgumentException> { service.getPublicKey() }
      .message shouldBe "JWT public key must not be null or blank"
  }

  @Test
  fun `createSessionCookie stores the cookie, the exchange session, and Redis`() {
    val exchange = exchange()
    val key = slot<String>()
    val json = slot<String>()
    val ttl = slot<Duration>()
    every { redis.save(capture(key), capture(json), capture(ttl)) } returns Mono.just(true)

    val cookie = service.createSessionCookie(exchange).block()!!

    cookie.name shouldBe "cookie-session"
    cookie.isHttpOnly shouldBe true
    cookie.isSecure shouldBe true
    cookie.sameSite shouldBe "Lax"
    cookie.path shouldBe "/"
    cookie.maxAge shouldBe Duration.ofDays(10)
    exchange.response.cookies
      .getFirst("cookie-session")!!
      .value shouldBe cookie.value
    val stored = retrieveSessionParameters(exchange)
    stored.cookieValue shouldBe cookie.value
    stored.accessToken shouldBe null
    key.captured shouldBe "cookie-session:${cookie.value}"
    json.captured shouldContain "cookie-session:${cookie.value}"
    val slack = ttl.captured.seconds - Duration.ofDays(10).seconds
    (slack >= 0 && slack <= 20) shouldBe true
  }

  @Test
  fun `extendSessionCookie reloads the Redis session when both tokens are valid`() {
    val exchange = exchange()
    val expiresAt = ZonedDateTime.now().plusHours(1)
    every { redis.findById("cookie-session:abc") } returns Mono.just(sessionJson(userId = 7, expiresAt = expiresAt))
    every { jwt.validateToken("access") } returns true
    every { jwt.validateToken("refresh") } returns true

    val cookie = service.extendSessionCookie(exchange, "cookie-session:abc").block()!!

    cookie.value shouldBe "cookie-session:abc"
    val stored = retrieveSessionParameters(exchange)
    stored.userId shouldBe 7
    stored.accessToken shouldBe "access"
    stored.refreshToken shouldBe "refresh"
    verify(exactly = 0) { redis.save(any(), any(), any()) }
    verify(exactly = 0) { jwt.createToken(any(), any(), any()) }
  }

  @Test
  fun `extendSessionCookie fails when Redis has no session`() {
    val exchange = exchange()
    every { redis.findById("cookie-session:missing") } returns Mono.empty()

    shouldThrow<IllegalStateException> {
      service.extendSessionCookie(exchange, "cookie-session:missing").block()
    }.message shouldBe "Session not found for sessionId: cookie-session:missing"
  }

  @Test
  fun `extendSessionCookie fails when the stored session has no user id`() {
    val exchange = exchange()
    every { redis.findById("cookie-session:abc") } returns
      Mono.just(sessionJson(userId = null, expiresAt = ZonedDateTime.now().plusHours(1)))

    shouldThrow<IllegalStateException> {
      service.extendSessionCookie(exchange, "cookie-session:abc").block()
    }.message shouldBe "User ID not found in session details"
  }

  @Test
  fun `rotateTokens keeps the session when the access token is valid`() {
    val session = sessionParameters(accessToken = "access", refreshToken = "refresh", userId = 7)
    every { jwt.validateToken("access") } returns true
    every { jwt.validateToken("refresh") } returns false

    runBlocking { with(service) { session.rotateTokens() } }

    session.accessToken shouldBe "access"
    session.refreshToken shouldBe "refresh"
    session.userId shouldBe 7
    verify(exactly = 0) { jwt.createToken(any(), any(), any()) }
  }

  @Test
  fun `rotateTokens issues a new access token when only the refresh token is valid`() {
    val session = sessionParameters(accessToken = "old-access", refreshToken = "refresh", userId = 7)
    every { jwt.validateToken("old-access") } returns false
    every { jwt.validateToken("refresh") } returns true
    every { users.findUser(UserIdQuery(7)) } returns user()
    every {
      jwt.createToken("user", mapOf("auth" to "ROLE_USER"), JwtTokenProvider.TokenType.ACCESS)
    } returns "new-access"

    runBlocking { with(service) { session.rotateTokens() } }

    session.userId shouldBe 7
    session.accessToken shouldBe "new-access"
    session.refreshToken shouldBe "refresh"
  }

  @Test
  fun `rotateTokens fails when the refresh token is valid but the user id is missing`() {
    val session = sessionParameters(accessToken = "old-access", refreshToken = "refresh", userId = null)
    every { jwt.validateToken("old-access") } returns false
    every { jwt.validateToken("refresh") } returns true

    shouldThrow<IllegalStateException> {
      runBlocking { with(service) { session.rotateTokens() } }
    }.message shouldBe "User id is missing in session"
  }

  @Test
  fun `rotateTokens fails when the refresh token is valid but the user does not exist`() {
    val session = sessionParameters(accessToken = "old-access", refreshToken = "refresh", userId = 7)
    every { jwt.validateToken("old-access") } returns false
    every { jwt.validateToken("refresh") } returns true
    every { users.findUser(UserIdQuery(7)) } returns null

    shouldThrow<IllegalStateException> {
      runBlocking { with(service) { session.rotateTokens() } }
    }.message shouldBe "User not found for userId: 7"
  }

  @Test
  fun `rotateTokens invalidates the session when both tokens are invalid`() {
    val session = sessionParameters(accessToken = "old-access", refreshToken = "old-refresh", userId = 7)
    every { jwt.validateToken(any()) } returns false

    runBlocking { with(service) { session.rotateTokens() } }

    session.userId shouldBe -1
    session.accessToken shouldBe null
    session.refreshToken shouldBe null
  }

  @Test
  fun `deleteSessionCookie adds a cookie with max age zero`() {
    val exchange = exchange()
    sessionParameters(cookieValue = "abc").store(exchange)

    service.deleteSessionCookie(exchange)

    val cookie = exchange.response.cookies.getFirst("cookie-session")!!
    cookie.value shouldBe "abc"
    cookie.maxAge shouldBe Duration.ZERO
  }

  @Test
  fun `saveSession writes the session document and a ttl that includes ten extra seconds`() {
    val expiresAt = ZonedDateTime.now().plusHours(2)
    val session = sessionParameters(accessToken = "access", refreshToken = "refresh", userId = 4, expiresAt = expiresAt)
    val json = slot<String>()
    val ttl = slot<Duration>()
    every { redis.save("cookie-session:abc", capture(json), capture(ttl)) } returns Mono.just(true)

    service.saveSession(session).block() shouldBe true

    json.captured shouldContain "\"accessToken\":\"access\""
    json.captured shouldContain "\"userId\":4"
    val slack = ttl.captured.seconds - Duration.ofHours(2).seconds
    (slack >= 0 && slack <= 15) shouldBe true
  }

  @Test
  fun `findSession prefixes a raw cookie and deserializes the Redis document`() =
    runBlocking {
      val expiresAt = ZonedDateTime.parse("2026-11-10T12:00:00Z")
      every { redis.findById("cookie-session:abc") } returns Mono.just(sessionJson(4, expiresAt))

      val session = service.findSession("abc")

      session!!.sessionKey shouldBe "cookie-session:abc"
      session.userId shouldBe 4
      session.accessToken shouldBe "access"
      session.refreshToken shouldBe "refresh"
    }

  @Test
  fun `findSession keeps a cookie value that already has the session prefix`() =
    runBlocking {
      every { redis.findById("cookie-session:abc") } returns Mono.just(sessionJson(4, ZonedDateTime.parse("2026-11-10T12:00:00Z")))

      service.findSession("cookie-session:abc")!!.sessionKey shouldBe "cookie-session:abc"
    }

  @Test
  fun `findSession returns null when Redis has no document`() =
    runBlocking {
      every { redis.findById("cookie-session:missing") } returns Mono.empty()

      service.findSession("missing") shouldBe null
    }

  @Test
  fun `verifyToken returns valid or invalid from the token provider`() {
    every { jwt.validateToken("good") } returns true
    every { jwt.validateToken("bad") } returns false

    service.verifyToken("good") shouldBe VerifyTokenResult.VerifyTokenValid
    service.verifyToken("bad") shouldBe VerifyTokenResult.VerifyTokenInvalid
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

  private fun SessionParameters.store(exchange: MockServerWebExchange) {
    storeSessionParametersAsAttribute(exchange)
  }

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
