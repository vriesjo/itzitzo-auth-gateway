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
  private lateinit var userService: UserService

  @BeforeEach
  fun setUp() {
    userRepository = mockk()
    sessionService = mockk()
    jwtTokenProvider = mockk()
    userService = UserService(userRepository, sessionService, jwtTokenProvider, OperationTelemetry(OpenTelemetry.noop()))
  }

  @AfterEach
  fun tearDown() {
    unmockkAll()
  }

  @Test
  fun `login returns UserNotFound if user does not exist`() {
    every { userRepository.findUser(any()) } returns null
    val result = runBlocking { userService.login("notfound@example.com", "password", mockk()) }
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
    val result = runBlocking { userService.login("user@example.com", "wrong-password", mockk()) }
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
      runBlocking { userService.login("user@example.com", encodeBase64("correct-password"), sessionParameters) }
    assertTrue(result is UserLoginResult.UserLoginSuccess)
    val auth = (result as UserLoginResult.UserLoginSuccess).authentication
    assertEquals(42, auth.userId)
    assertEquals("jwt-token", auth.accessToken)
  }

  @Test
  fun `login returns the tokens already stored on the session`() {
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
    mockkStatic("nl.itzitzo.auth.gateway.util.CryptKt")
    every { checkPassword(any(), any()) } returns true
    val session =
      SessionParameters(
        cookieName = "cookie-session",
        cookieValue = "abc",
        cookieExpiresAt = ZonedDateTime.parse("2026-11-10T12:00:00Z"),
        accessToken = "existing-access",
        refreshToken = "existing-refresh",
        userId = 1,
        csrfToken = "csrf",
      )

    val result = runBlocking { userService.login("user@example.com", "correct-password", session) }

    val success = result.shouldBeInstanceOf<UserLoginResult.UserLoginSuccess>()
    success.authentication.userId shouldBe 42
    success.authentication.email shouldBe "user@example.com"
    success.authentication.accessToken shouldBe "existing-access"
    success.authentication.refreshToken shouldBe "existing-refresh"
    verify(exactly = 0) { jwtTokenProvider.createToken(any(), any(), any(), any()) }
    coVerify(exactly = 0) { sessionService.saveSessionDetails(any()) }
  }

  @Test
  fun `login fails when the session access token has no refresh token`() {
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
    mockkStatic("nl.itzitzo.auth.gateway.util.CryptKt")
    every { checkPassword(any(), any()) } returns true
    val session =
      SessionParameters(
        cookieName = "cookie-session",
        cookieValue = "abc",
        cookieExpiresAt = ZonedDateTime.parse("2026-11-10T12:00:00Z"),
        accessToken = "existing-access",
        csrfToken = "csrf",
      )

    val exception =
      shouldThrow<IllegalStateException> {
        runBlocking { userService.login("user@example.com", "correct-password", session) }
      }

    exception.message shouldBe
      "Refresh token not found in session parameters, but should be present if access token is present"
  }

  @Test
  fun `signup returns UserUnverifiedSignupSuccess when user is created successfully`() {
    every { userRepository.createUser(any(), any()) } returns 123
    val result = runBlocking { userService.signup("newuser@example.com", "password") }
    assertTrue(result is UserSignupResult.UserUnverifiedSignupSuccess)
    assertEquals(123, (result as UserSignupResult.UserUnverifiedSignupSuccess).authentication.userId)
  }

  @Test
  fun `signup returns UserVerifiedSignupFailed when exception is thrown`() {
    every { userRepository.createUser(any(), any()) } throws RuntimeException("DB error")
    val result = runBlocking { userService.signup("failuser@example.com", "password") }
    assertTrue(result === UserSignupResult.UserUnVerifiedSignupFailed)
  }

  @Test
  fun `verify returns UserVerifyFailed if user does not exist`() {
    every { userRepository.findUser(any()) } returns null
    val result = runBlocking { userService.verify("notfound@example.com", "password") }
    assertTrue(result is UserVerifyResult.UserVerifyFailed)
  }

  @Test
  fun `verify returns UserVerifyFailed if password is incorrect`() {
    val user =
      User(
        id = 1,
        username = "user",
        email = "user@example.com",
        password = "hashed-password",
        verified = false,
        createdAt = null,
      )
    every { userRepository.findUser(any()) } returns user
    mockkStatic("nl.itzitzo.auth.gateway.util.CryptKt")
    every { checkPassword(any(), any()) } returns false

    val result = runBlocking { userService.verify("user@example.com", "wrong-password") }

    assertTrue(result is UserVerifyResult.UserVerifyFailed)
  }

  @Test
  fun `verify returns UserVerifySuccess if credentials are valid and user is unverified`() {
    val user =
      User(
        id = 1,
        username = "user",
        email = "user@example.com",
        password = "hashed-password",
        verified = false,
        createdAt = null,
      )
    every { userRepository.findUser(any()) } returns user
    mockkStatic("nl.itzitzo.auth.gateway.util.CryptKt")
    every { checkPassword(any(), any()) } returns true
    every { userRepository.verifyUser("user@example.com") } returns true

    val result = runBlocking { userService.verify("user@example.com", "correct-password") }

    assertTrue(result is UserVerifyResult.UserVerifySuccess)
  }

  @Test
  fun `verify returns UserVerifyFailed if no user row is updated`() {
    val user =
      User(
        id = 1,
        username = "user",
        email = "user@example.com",
        password = "hashed-password",
        verified = false,
        createdAt = null,
      )
    every { userRepository.findUser(any()) } returns user
    mockkStatic("nl.itzitzo.auth.gateway.util.CryptKt")
    every { checkPassword(any(), any()) } returns true
    every { userRepository.verifyUser("user@example.com") } returns false

    val result = runBlocking { userService.verify("user@example.com", "correct-password") }

    assertTrue(result is UserVerifyResult.UserVerifyFailed)
  }

  @Test
  fun `logout returns UserLogoutFailed if no access token is present`() {
    val result = userService.logout(exchangeWith(accessToken = null))
    assertTrue(result is UserLogoutResult.UserLogoutFailed)
  }

  @Test
  fun `logout returns UserLogoutFailed if token is valid`() {
    every { jwtTokenProvider.validateToken("valid-token") } returns true
    val result = userService.logout(exchangeWith(accessToken = "valid-token"))
    assertTrue(result is UserLogoutResult.UserLogoutFailed)
  }

  @Test
  fun `logout returns UserLogoutSuccess if token is invalid and session is deleted`() {
    val exchange = exchangeWith(accessToken = "invalid-token")
    every { jwtTokenProvider.validateToken("invalid-token") } returns false
    every { sessionService.expireCookie(exchange) } returns Unit
    val result = userService.logout(exchange)
    assertTrue(result is UserLogoutResult.UserLogoutSuccess)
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
