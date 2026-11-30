package nl.itzitzo.auth.gateway.application.service

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import io.opentelemetry.api.OpenTelemetry
import kotlinx.coroutines.runBlocking
import nl.itzitzo.auth.gateway.SessionDetails
import nl.itzitzo.auth.gateway.application.OperationTelemetry
import nl.itzitzo.auth.gateway.domain.application.SessionService
import nl.itzitzo.auth.gateway.domain.application.UserService
import nl.itzitzo.auth.gateway.domain.model.SessionParameters
import nl.itzitzo.auth.gateway.domain.model.User
import nl.itzitzo.auth.gateway.domain.model.UserLoginResult
import nl.itzitzo.auth.gateway.domain.model.UserLogoutResult
import nl.itzitzo.auth.gateway.domain.model.UserSignupResult
import nl.itzitzo.auth.gateway.domain.model.UserVerifyResult
import nl.itzitzo.auth.gateway.domain.port.UserRepository
import nl.itzitzo.auth.gateway.domain.provider.JwtTokenProvider
import nl.itzitzo.auth.gateway.infra.outbound.cache.VerifyTokenRepository
import nl.itzitzo.auth.gateway.util.checkPassword
import nl.itzitzo.auth.gateway.util.encodeBase64
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.mock.http.server.reactive.MockServerHttpRequest
import org.springframework.mock.web.server.MockServerWebExchange
import org.springframework.web.server.ServerWebExchange
import java.time.ZonedDateTime

class UserServiceTest {
  private lateinit var userRepository: UserRepository
  private lateinit var sessionService: SessionService
  private lateinit var jwtTokenProvider: JwtTokenProvider
  private lateinit var verifyTokenRepository: VerifyTokenRepository
  private lateinit var userService: UserService

  @BeforeEach
  fun setUp() {
    userRepository = mockk()
    sessionService = mockk()
    jwtTokenProvider = mockk()
    verifyTokenRepository = mockk()
    userService =
      UserService(
        userRepository,
        sessionService,
        jwtTokenProvider,
        verifyTokenRepository,
        OperationTelemetry(OpenTelemetry.noop()),
      )
  }

  @AfterEach
  fun tearDown() {
    unmockkAll()
  }

  @Test
  fun `login returns UserNotFound if user does not exist`() {
    every { userRepository.findUser(any()) } returns null
    val result = runBlocking { userService.login("notfound@example.com", "password", exchangeWith(null)) }
    assertTrue(result is UserLoginResult.UserNotFound)
  }

  @Test
  fun `login returns UserPasswordInvalid if password is incorrect`() {
    val user =
      User(
        id = 1,
        username = "user",
        email = "user@example.com",
        password = "hashed-password",
        verified = true,
        createdAt = null,
      )
    every { userRepository.findUser(any()) } returns user
    mockkStatic("nl.itzitzo.auth.gateway.util.CryptKt")
    every { checkPassword(any(), any()) } returns false
    val result = runBlocking { userService.login("user@example.com", "wrong-password", exchangeWith(null)) }
    assertTrue(result is UserLoginResult.UserPasswordInvalid)
  }

  @Test
  fun `login returns UserLoginSuccess with valid token if credentials are correct`() {
    val user =
      User(
        id = 42,
        username = "user",
        email = "user@example.com",
        password = "hashed-password",
        verified = true,
        createdAt = null,
      )
    every { userRepository.findUser(any()) } returns user
    val sessionParameters =
      mockk<SessionParameters> {
        every { accessToken } returns null
        every { refreshToken } returns null
        every { cookieName } returns "cookie-session"
        every { cookieValue } returns "abc"
        every { refreshSession(any(), any(), any()) } just Runs
        every { createSessionDetails() } returns
          SessionDetails(
            sessionKey = "cookie-session:abc",
            userId = 42,
            authenticated = true,
            accessToken = "jwt-token",
            refreshToken = "jwt-token",
            csrfToken = "csrf",
            sessionCookieExpiresAt = ZonedDateTime.parse("2026-11-10T12:00:00Z"),
          )
      }
    coEvery { sessionService.replaceAnonymousSession(any()) } returns sessionParameters
    coEvery { sessionService.saveSessionDetails(any()) } just Runs
    mockkStatic("nl.itzitzo.auth.gateway.util.CryptKt")
    every { checkPassword(any(), any()) } returns true
    every {
      jwtTokenProvider.createToken(
        "user",
        any(),
        JwtTokenProvider.TokenType.ACCESS,
        "cookie-session:abc",
      )
    } returns "jwt-token"
    every {
      jwtTokenProvider.createToken("user", any(), JwtTokenProvider.TokenType.REFRESH)
    } returns "jwt-token"
    val result =
      runBlocking { userService.login("user@example.com", encodeBase64("correct-password"), exchangeWith(null)) }
    assertTrue(result is UserLoginResult.UserLoginSuccess)
    val auth = (result as UserLoginResult.UserLoginSuccess).authentication
    assertEquals(42, auth.userId)
    assertEquals("jwt-token", auth.accessToken)
  }

  @Test
  fun `signup returns UserUnverifiedSignupSuccess when user is created successfully`() {
    every { userRepository.createUser(any(), any()) } returns 123
    coEvery { verifyTokenRepository.issue(123, "newuser@example.com") } returns "raw-token"
    val result = runBlocking { userService.signup("newuser@example.com", "password") }
    assertTrue(result is UserSignupResult.UserUnverifiedSignupSuccess)
    val success = result as UserSignupResult.UserUnverifiedSignupSuccess
    assertEquals(123, success.authentication.userId)
    assertEquals("/gateway/verify?token=raw-token", success.redirectUrl)
  }

  @Test
  fun `signup returns UserVerifiedSignupFailed when exception is thrown`() {
    every { userRepository.createUser(any(), any()) } throws RuntimeException("DB error")
    val result = runBlocking { userService.signup("failuser@example.com", "password") }
    assertTrue(result === UserSignupResult.UserUnVerifiedSignupFailed)
  }

  @Test
  fun `verify returns UserVerifyFailed when the token is missing`() {
    coEvery { verifyTokenRepository.consume("missing") } returns null
    val result = runBlocking { userService.verify("missing") }
    assertTrue(result is UserVerifyResult.UserVerifyFailed)
  }

  @Test
  fun `verify returns UserVerifySuccess when the token names an unverified user`() {
    coEvery { verifyTokenRepository.consume("raw") } returns
      VerifyTokenRepository.VerifyTokenRecord(
        userId = 1,
        purpose = "verify",
        createdAt = "2026-11-30T00:00:00Z",
        email = "user@example.com",
      )
    every { userRepository.findUser(any()) } returns
      User(
        id = 1,
        username = "user",
        email = "user@example.com",
        password = "hashed-password",
        verified = false,
        createdAt = null,
      )
    every { userRepository.verifyUser("user@example.com") } returns true

    val result = runBlocking { userService.verify("raw") }

    assertTrue(result is UserVerifyResult.UserVerifySuccess)
  }

  @Test
  fun `verify returns UserVerifyFailed when the user row is not updated`() {
    coEvery { verifyTokenRepository.consume("raw") } returns
      VerifyTokenRepository.VerifyTokenRecord(
        userId = 1,
        purpose = "verify",
        createdAt = "2026-11-30T00:00:00Z",
        email = "user@example.com",
      )
    every { userRepository.findUser(any()) } returns
      User(
        id = 1,
        username = "user",
        email = "user@example.com",
        password = "hashed-password",
        verified = false,
        createdAt = null,
      )
    every { userRepository.verifyUser("user@example.com") } returns false

    val result = runBlocking { userService.verify("raw") }

    assertTrue(result is UserVerifyResult.UserVerifyFailed)
  }

  @Test
  fun `logout deletes the session`() {
    val exchange = exchangeWith(accessToken = "valid-token")
    every { sessionService.deleteSession(exchange) } returns Unit
    val result = userService.logout(exchange)
    assertTrue(result is UserLogoutResult.UserLogoutSuccess)
    verify(exactly = 1) { sessionService.deleteSession(exchange) }
  }

  @Test
  fun `delete returns id if sessionParameters is valid`() {
    val sessionParameters =
      mockk<SessionParameters> {
        every { userId } returns 1
      }
    every { userRepository.deleteUser(1) } returns 1
    runBlocking { userService.delete(sessionParameters) }
    verify(exactly = 1) { userRepository.deleteUser(1) }
  }

  @Test
  fun `delete does nothing if sessionParamater userId is null`() {
    val sessionParameters =
      mockk<SessionParameters> {
        every { userId } returns null
      }
    runBlocking { userService.delete(sessionParameters) }
    verify(exactly = 0) { userRepository.deleteUser(1) }
  }

  private fun exchangeWith(accessToken: String?): ServerWebExchange {
    val exchange = MockServerWebExchange.from(MockServerHttpRequest.post("/gateway/logout").build())
    SessionParameters(
      cookieName = "cookie-session",
      cookieValue = "abc",
      cookieExpiresAt = ZonedDateTime.parse("2026-11-10T12:00:00Z"),
      accessToken = accessToken,
      csrfToken = "csrf",
    ).setSessionParameterAttribute(exchange)
    return exchange
  }
}
