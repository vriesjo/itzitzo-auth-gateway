package nl.itzitzo.auth.gateway.infra.inbound.rest

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.opentelemetry.api.OpenTelemetry
import kotlinx.coroutines.runBlocking
import nl.itzitzo.auth.gateway.AuthRequest
import nl.itzitzo.auth.gateway.UserResponse
import nl.itzitzo.auth.gateway.UserSummaryResponse
import nl.itzitzo.auth.gateway.application.OperationTelemetry
import nl.itzitzo.auth.gateway.domain.AuthGatewayException.InvalidCrypt
import nl.itzitzo.auth.gateway.domain.application.UserService
import nl.itzitzo.auth.gateway.domain.model.SessionParameters
import nl.itzitzo.auth.gateway.domain.model.UserAuthentication
import nl.itzitzo.auth.gateway.domain.model.UserLoginResult
import nl.itzitzo.auth.gateway.domain.model.UserLogoutResult
import nl.itzitzo.auth.gateway.domain.model.UserSignupResult
import nl.itzitzo.auth.gateway.domain.model.UserVerifyResult
import nl.itzitzo.auth.gateway.domain.model.VerifiedUserQuery
import nl.itzitzo.auth.gateway.infra.inbound.UserController
import nl.itzitzo.auth.gateway.util.encodeBase64
import org.junit.jupiter.api.Test
import org.springframework.http.HttpStatus
import org.springframework.mock.http.server.reactive.MockServerHttpRequest
import org.springframework.mock.web.server.MockServerWebExchange
import org.springframework.web.server.ServerWebExchange
import java.time.ZonedDateTime

class UserControllerTest {
  private val userService: UserService = mockk()
  private val userController = UserController(userService, OperationTelemetry(OpenTelemetry.noop()))

  @Test
  fun `login returns 200 and stores the issued tokens`() {
    val session = sessionParameters()
    val exchange = exchangeWith(session)
    val authentication =
      UserAuthentication(
        userId = 7,
        email = "user@example.com",
        accessToken = "access",
        refreshToken = "refresh",
      )
    coEvery { userService.login("user@example.com", "secret", session) } returns UserLoginResult.UserLoginSuccess(authentication)

    val response =
      runBlocking {
        userController.login(AuthRequest("user@example.com", encodeBase64("secret")), exchange)
      }

    response.statusCode shouldBe HttpStatus.OK
    response.body!!.httpStatus shouldBe 200
    response.body!!.sessionDetails!!.authenticated shouldBe true
    response.body!!.sessionDetails!!.userId shouldBe 7
    response.body!!.sessionDetails!!.accessToken shouldBe "access"
    response.body!!.sessionDetails!!.refreshToken shouldBe "refresh"
    session.userId shouldBe 7
    session.accessToken shouldBe "access"
    session.refreshToken shouldBe "refresh"
  }

  @Test
  fun `login returns 401 and invalidates the session when the user is missing`() {
    assertLoginRejected(UserLoginResult.UserNotFound)
  }

  @Test
  fun `login returns 401 and invalidates the session when the password is invalid`() {
    assertLoginRejected(UserLoginResult.UserPasswordInvalid)
  }

  @Test
  fun `login returns 401 and invalidates the session when the user is not verified`() {
    assertLoginRejected(UserLoginResult.UserNotVerified)
  }

  @Test
  fun `login rejects a password that is not Base64`() {
    val session = sessionParameters()
    val exchange = exchangeWith(session)

    val exception =
      shouldThrow<InvalidCrypt> {
        runBlocking { userController.login(AuthRequest("user@example.com", "%%%"), exchange) }
      }

    exception.message shouldBe "decode Base64 issue, most likely invalid input"
  }

  @Test
  fun `signUp returns 200 without decoding the password or changing the session`() {
    val session = sessionParameters(accessToken = "old", refreshToken = "old", userId = 1)
    val exchange = exchangeWith(session)
    coEvery { userService.signup("user@example.com", "c2VjcmV0") } returns
      UserSignupResult.UserUnverifiedSignupSuccess(UserAuthentication(userId = 3, email = "user@example.com"))

    val response =
      runBlocking {
        userController.signUp(AuthRequest("user@example.com", "c2VjcmV0"), exchange)
      }

    response.statusCode shouldBe HttpStatus.OK
    response.body!!.httpStatus shouldBe 200
    response.body!!.user shouldBe UserResponse(userId = 3, email = "user@example.com")
    session.userId shouldBe 1
    session.accessToken shouldBe "old"
    session.refreshToken shouldBe "old"
  }

  @Test
  fun `signUp returns 401 when signup fails`() {
    coEvery { userService.signup("user@example.com", "secret") } returns UserSignupResult.UserUnVerifiedSignupFailed

    val response =
      runBlocking {
        userController.signUp(AuthRequest("user@example.com", "secret"), mockk())
      }

    response.statusCode shouldBe HttpStatus.UNAUTHORIZED
    response.body!!.httpStatus shouldBe 401
    response.body!!.user shouldBe null
  }

  @Test
  fun `verify returns 200 when verification succeeds`() {
    coEvery { userService.verify("user@example.com", "password") } returns UserVerifyResult.UserVerifySuccess

    val response = runBlocking { userController.verify(AuthRequest("user@example.com", encodeBase64("password"))) }

    response.statusCode shouldBe HttpStatus.OK
  }

  @Test
  fun `verify returns 401 when verification fails`() {
    coEvery { userService.verify("user@example.com", "password") } returns UserVerifyResult.UserVerifyFailed

    val response = runBlocking { userController.verify(AuthRequest("user@example.com", encodeBase64("password"))) }

    response.statusCode shouldBe HttpStatus.UNAUTHORIZED
  }

  @Test
  fun `logout delegates to the user service`() {
    val exchange = mockk<ServerWebExchange>()
    every { userService.logout(exchange) } returns UserLogoutResult.UserLogoutSuccess

    userController.logout(exchange)

    verify(exactly = 1) { userService.logout(exchange) }
  }

  @Test
  fun `delete passes the session stored on the exchange`() {
    val session = sessionParameters(userId = 7)
    val exchange = exchangeWith(session)
    coEvery { userService.delete(session) } returns Unit

    runBlocking { userController.delete(exchange) }

    coVerify(exactly = 1) { userService.delete(session) }
  }

  @Test
  fun `getUsers returns the service result for the verified query`() {
    val users = listOf(UserResponse(userId = 1, email = "user@example.com", verified = true))
    coEvery { userService.findUsersByQuery(VerifiedUserQuery(true)) } returns users

    runBlocking { userController.getUsers(true) } shouldBe users
  }

  @Test
  fun `getUserSummary returns 200 with the service summary`() {
    val summary = UserSummaryResponse(activeUsers = 2, expiredSignups = 1)
    coEvery { userService.getUserSummary() } returns summary

    val response = runBlocking { userController.getUserSummary() }

    response.statusCode shouldBe HttpStatus.OK
    response.body shouldBe summary
  }

  private fun assertLoginRejected(result: UserLoginResult) {
    val session = sessionParameters(accessToken = "old", refreshToken = "old", userId = 9)
    val exchange = exchangeWith(session)
    coEvery { userService.login("user@example.com", "secret", session) } returns result

    val response =
      runBlocking {
        userController.login(AuthRequest("user@example.com", encodeBase64("secret")), exchange)
      }

    response.statusCode shouldBe HttpStatus.UNAUTHORIZED
    response.body!!.httpStatus shouldBe 401
    response.body!!.sessionDetails!!.authenticated shouldBe false
    response.body!!.sessionDetails!!.userId shouldBe -1
    session.userId shouldBe -1
    session.accessToken shouldBe null
    session.refreshToken shouldBe null
  }

  private fun exchangeWith(session: SessionParameters): MockServerWebExchange {
    val exchange = MockServerWebExchange.from(MockServerHttpRequest.post("/gateway/login").build())
    session.setSessionParameterAttribute(exchange)
    return exchange
  }

  private fun sessionParameters(
    accessToken: String? = null,
    refreshToken: String? = null,
    userId: Int? = null,
  ) = SessionParameters(
    cookieName = "cookie-session",
    cookieValue = "abc",
    cookieExpiresAt = ZonedDateTime.parse("2026-11-10T12:00:00Z"),
    accessToken = accessToken,
    refreshToken = refreshToken,
    userId = userId,
    csrfToken = "csrf",
  )
}
