package nl.itzitzo.auth.gateway.user

import com.example.jooq.generated.tables.records.UsersRecord
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.verify
import nl.itzitzo.auth.gateway.filter.gateway.SessionParameters
import nl.itzitzo.auth.gateway.jwt.JwtTokenProvider
import nl.itzitzo.auth.gateway.session.service.SessionService
import nl.itzitzo.auth.gateway.user.domain.UserLoginSuccess
import nl.itzitzo.auth.gateway.user.domain.UserLogoutFailed
import nl.itzitzo.auth.gateway.user.domain.UserLogoutSuccess
import nl.itzitzo.auth.gateway.user.domain.UserNotFound
import nl.itzitzo.auth.gateway.user.domain.UserPasswordInvalid
import nl.itzitzo.auth.gateway.user.domain.service.UserService
import nl.itzitzo.auth.gateway.user.domain.UserUnVerifiedSignupFailed
import nl.itzitzo.auth.gateway.user.domain.UserUnverifiedSignupSuccess
import nl.itzitzo.auth.gateway.user.domain.UserVerifyFailed
import nl.itzitzo.auth.gateway.user.domain.UserVerifySuccess
import nl.itzitzo.auth.gateway.user.domain.port.UserRepository
import nl.itzitzo.auth.gateway.utils.checkPassword
import nl.itzitzo.auth.gateway.utils.decodeBase64
import nl.itzitzo.auth.gateway.utils.encodeBase64
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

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
    userService = UserService(userRepository, sessionService, jwtTokenProvider)
  }

  @Test
  fun `login returns UserNotFound if user does not exist`() {
    every { userRepository.findUser(any()) } returns null
    val result = userService.login("notfound@example.com", "password")
    assertTrue(result is UserNotFound)
  }

  @Test
  fun `login returns UserPasswordInvalid if password is incorrect`() {
    val user = mockk<UsersRecord>()
    every { user.password } returns "hashed-password"
    every { user.username } returns "user"
    every { user.id } returns 1
    every { userRepository.findUser(any()) } returns user
    mockkObject(SessionParameters.Companion)
    every { SessionParameters.getSessionParameters(any()) } returns mockk()
//    mockkStatic("nl.itzitzo.auth.gateway.utils.HashingKt")
    every { checkPassword(any(), any()) } returns false
    val result = userService.login("user@example.com", "wrong-password")
    assertTrue(result is UserPasswordInvalid)
  }

  @Test
  fun `login returns UserLoginSuccess with valid token if credentials are correct`() {
    val user = mockk<UsersRecord>()
    every { user.password } returns "hashed-password"
    every { user.username } returns "user"
    every { user.id } returns 42
    every { user.verified } returns true
    every { userRepository.findUser(any()) } returns user
    mockkObject(SessionParameters.Companion)
    every { SessionParameters.getSessionParameters(any()) } returns mockk()
    mockkStatic("nl.itzitzo.auth.gateway.utils.HashingKt")
    every { checkPassword(any(), any()) } returns true
    every { jwtTokenProvider.createToken("user", any()) } returns "jwt-token"
    val result = userService.login("user@example.com", encodeBase64("correct-password"))
    assertTrue(result is UserLoginSuccess)
    val auth = (result as UserLoginSuccess).authentication
    assertEquals(42, auth.userId)
    assertEquals("jwt-token", auth.accessToken)
  }

  @Test
  fun `signup returns UserUnverifiedSignupSuccess when user is created successfully`() {
    every { userRepository.createUser(any(), any()) } returns 123
    val result = userService.signup("newuser@example.com", "password")
    assertTrue(result is UserUnverifiedSignupSuccess)
    assertEquals(123, (result as UserUnverifiedSignupSuccess).authentication.userId)
  }

  @Test
  fun `signup returns UserVerifiedSignupFailed when exception is thrown`() {
    every { userRepository.createUser(any(), any()) } throws RuntimeException("DB error")
    val result = userService.signup("failuser@example.com", "password")
    assertTrue(result === UserUnVerifiedSignupFailed)
  }

  @Test
  fun `verify returns UserVerifyFailed if user does not exist`() {
    every { userRepository.findUser(any()) } returns null
    val result = userService.verify("notfound@example.com", "password")
    assertTrue(result is UserVerifyFailed)
  }

  @Test
  fun `verify returns UserVerifyFailed if password is incorrect`() {
    val user = mockk<UsersRecord>()
    every { user.password } returns "hashed-password"
    every { userRepository.findUser(any()) } returns user
    mockkStatic("nl.itzitzo.auth.gateway.utils.HashingKt")
    every { checkPassword(any(), any()) } returns false

    val result = userService.verify("user@example.com", "wrong-password")

    assertTrue(result is UserVerifyFailed)
  }

  @Test
  fun `verify returns UserVerifySuccess if credentials are valid and user is unverified`() {
    val user = mockk<UsersRecord>()
    every { user.password } returns "hashed-password"
    every { userRepository.findUser(any()) } returns user
    mockkStatic("nl.itzitzo.auth.gateway.utils.HashingKt")
    every { checkPassword(any(), any()) } returns true
    every { userRepository.verifyUser("user@example.com") } returns true

    val result = userService.verify("user@example.com", "correct-password")

    assertTrue(result is UserVerifySuccess)
  }

  @Test
  fun `verify returns UserVerifyFailed if no user row is updated`() {
    val user = mockk<UsersRecord>()
    every { user.password } returns "hashed-password"
    every { userRepository.findUser(any()) } returns user
    mockkStatic("nl.itzitzo.auth.gateway.utils.HashingKt")
    every { checkPassword(any(), any()) } returns true
    every { userRepository.verifyUser("user@example.com") } returns false

    val result = userService.verify("user@example.com", "correct-password")

    assertTrue(result is UserVerifyFailed)
  }

  @Test
  fun `logout returns UserLogoutFailed if no access token is present`() {
    val exchange = mockk<org.springframework.web.server.ServerWebExchange>()
    val sessionParams = mockk<SessionParameters>()
    every { sessionParams.accessToken } returns null
    mockkObject(SessionParameters.Companion)
    every { SessionParameters.getSessionParameters(exchange) } returns sessionParams
    val result = userService.logout(exchange)
    assertTrue(result is UserLogoutFailed)
  }

  @Test
  fun `logout returns UserLogoutFailed if token is valid`() {
    val exchange = mockk<org.springframework.web.server.ServerWebExchange>()
    val sessionParams = mockk<SessionParameters>()
    every { sessionParams.accessToken } returns "valid-token"
    mockkObject(SessionParameters.Companion)
    every { SessionParameters.getSessionParameters(exchange) } returns sessionParams
    every { jwtTokenProvider.validateToken("valid-token") } returns true
    val result = userService.logout(exchange)
    assertTrue(result is UserLogoutFailed)
  }

  @Test
  fun `logout returns UserLogoutSuccess if token is invalid and session is deleted`() {
    val exchange = mockk<org.springframework.web.server.ServerWebExchange>(relaxed = true)
    val sessionParams = mockk<SessionParameters>()
    every { sessionParams.accessToken } returns "invalid-token"
    mockkObject(SessionParameters.Companion)
    every { SessionParameters.getSessionParameters(exchange) } returns sessionParams
    every { jwtTokenProvider.validateToken("invalid-token") } returns false
    every { sessionService.deleteSessionCookie(exchange) } returns Unit
    val result = userService.logout(exchange)
    assertTrue(result is UserLogoutSuccess)
  }

  @Test
  fun `delete returns id if sessionParameters is valid`() {
    val sessionParameters =
      mockk<SessionParameters> {
        every { userId } returns 1
      }
    every { userRepository.deleteUser(1) } returns 1
    userService.delete(sessionParameters)
    verify(exactly = 1) { userRepository.deleteUser(1) }
  }

  @Test
  fun `delete does nothing if sessionParamater userId is null`() {
    val sessionParameters =
      mockk<SessionParameters> {
        every { userId } returns null
      }
    userService.delete(sessionParameters)
    verify(exactly = 0) { userRepository.deleteUser(1) }
  }
}
