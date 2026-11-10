package nl.itzitzo.auth.gateway.domain.service

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import nl.itzitzo.auth.gateway.adapter.inbound.encodeBase64
import nl.itzitzo.auth.gateway.adapter.inbound.filter.retrieveSessionParameters
import nl.itzitzo.auth.gateway.domain.JwtTokenProvider
import nl.itzitzo.auth.gateway.domain.checkPassword
import nl.itzitzo.auth.gateway.domain.model.SessionParameters
import nl.itzitzo.auth.gateway.domain.model.User
import nl.itzitzo.auth.gateway.domain.model.UserLoginResult
import nl.itzitzo.auth.gateway.domain.model.UserLogoutResult
import nl.itzitzo.auth.gateway.domain.model.UserSignupResult
import nl.itzitzo.auth.gateway.domain.model.UserVerifyResult
import nl.itzitzo.auth.gateway.domain.port.UserRepository
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import reactor.core.publisher.Mono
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
    userService = UserService(userRepository, sessionService, jwtTokenProvider, Dispatchers.Unconfined)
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
    mockkStatic("nl.itzitzo.auth.gateway.adapter.inbound.filter.WebExchangeSessionStoreKt")
    every { retrieveSessionParameters(any()) } returns mockk()
    mockkStatic("nl.itzitzo.auth.gateway.domain.PasswordHashingKt")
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
        every { updateSession(any(), any(), any()) } just Runs
      }
    every { sessionService.saveSession(any()) } returns Mono.just(true)
    mockkStatic("nl.itzitzo.auth.gateway.domain.PasswordHashingKt")
    every { checkPassword(any(), any()) } returns true
    every { jwtTokenProvider.createToken("user", any(), any()) } returns "jwt-token"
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
    mockkStatic("nl.itzitzo.auth.gateway.domain.PasswordHashingKt")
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
    verify(exactly = 0) { jwtTokenProvider.createToken(any(), any(), any()) }
    verify(exactly = 0) { sessionService.saveSession(any()) }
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
    mockkStatic("nl.itzitzo.auth.gateway.domain.PasswordHashingKt")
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
    mockkStatic("nl.itzitzo.auth.gateway.domain.PasswordHashingKt")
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
    mockkStatic("nl.itzitzo.auth.gateway.domain.PasswordHashingKt")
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
    mockkStatic("nl.itzitzo.auth.gateway.domain.PasswordHashingKt")
    every { checkPassword(any(), any()) } returns true
    every { userRepository.verifyUser("user@example.com") } returns false

    val result = runBlocking { userService.verify("user@example.com", "correct-password") }

    assertTrue(result is UserVerifyResult.UserVerifyFailed)
  }

  @Test
  fun `logout returns UserLogoutFailed if no access token is present`() {
    val exchange = mockk<org.springframework.web.server.ServerWebExchange>()
    val sessionParams = mockk<SessionParameters>()
    every { sessionParams.accessToken } returns null
    mockkStatic("nl.itzitzo.auth.gateway.adapter.inbound.filter.WebExchangeSessionStoreKt")
    every { retrieveSessionParameters(exchange) } returns sessionParams
    val result = userService.logout(exchange)
    assertTrue(result is UserLogoutResult.UserLogoutFailed)
  }

  @Test
  fun `logout returns UserLogoutFailed if token is valid`() {
    val exchange = mockk<org.springframework.web.server.ServerWebExchange>()
    val sessionParams = mockk<SessionParameters>()
    every { sessionParams.accessToken } returns "valid-token"
    mockkStatic("nl.itzitzo.auth.gateway.adapter.inbound.filter.WebExchangeSessionStoreKt")
    every { retrieveSessionParameters(exchange) } returns sessionParams
    every { jwtTokenProvider.validateToken("valid-token") } returns true
    val result = userService.logout(exchange)
    assertTrue(result is UserLogoutResult.UserLogoutFailed)
  }

  @Test
  fun `logout returns UserLogoutSuccess if token is invalid and session is deleted`() {
    val exchange = mockk<org.springframework.web.server.ServerWebExchange>(relaxed = true)
    val sessionParams = mockk<SessionParameters>()
    every { sessionParams.accessToken } returns "invalid-token"
    mockkStatic("nl.itzitzo.auth.gateway.adapter.inbound.filter.WebExchangeSessionStoreKt")
    every { retrieveSessionParameters(exchange) } returns sessionParams
    every { jwtTokenProvider.validateToken("invalid-token") } returns false
    every { sessionService.deleteSessionCookie(exchange) } returns Unit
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
}
