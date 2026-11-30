package nl.itzitzo.auth.gateway.infra.inbound.rest

import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.opentelemetry.api.OpenTelemetry
import kotlinx.coroutines.runBlocking
import nl.itzitzo.auth.gateway.SessionDetails
import nl.itzitzo.auth.gateway.SessionView
import nl.itzitzo.auth.gateway.application.CookieSettings
import nl.itzitzo.auth.gateway.application.OperationTelemetry
import nl.itzitzo.auth.gateway.domain.application.SessionService
import nl.itzitzo.auth.gateway.domain.provider.JwtTokenProvider
import nl.itzitzo.auth.gateway.infra.inbound.SessionController
import org.junit.jupiter.api.Test
import org.springframework.http.HttpCookie
import org.springframework.http.HttpStatus
import org.springframework.mock.http.server.reactive.MockServerHttpRequest
import org.springframework.mock.web.server.MockServerWebExchange
import java.time.ZonedDateTime

class SessionControllerTest {
  private val sessionService = mockk<SessionService>()
  private val jwtTokenProvider = mockk<JwtTokenProvider>()
  private val controller =
    SessionController(
      sessionService,
      CookieSettings(name = "cookie-session"),
      jwtTokenProvider,
      OperationTelemetry(OpenTelemetry.noop()),
    )

  @Test
  fun `getPublicKey returns the PEM body`() {
    every { jwtTokenProvider.getWrappedPublicKey() } returns "-----BEGIN PUBLIC KEY-----\nkey\n-----END PUBLIC KEY-----"

    val response = controller.getPublicKey()

    response.statusCode shouldBe HttpStatus.OK
    response.body shouldBe "-----BEGIN PUBLIC KEY-----\nkey\n-----END PUBLIC KEY-----"
  }

  @Test
  fun `verifyToken returns 200 when the bearer token is valid`() {
    every { jwtTokenProvider.validateToken("access-token") } returns true

    val response = controller.verifyToken("Bearer access-token")

    response.statusCode shouldBe HttpStatus.OK
  }

  @Test
  fun `verifyToken trims the token after the Bearer prefix`() {
    every { jwtTokenProvider.validateToken("access-token") } returns true

    controller.verifyToken("Bearer    access-token  ").statusCode shouldBe HttpStatus.OK
  }

  @Test
  fun `verifyToken returns 401 when the bearer token is invalid`() {
    every { jwtTokenProvider.validateToken("expired") } returns false

    controller.verifyToken("Bearer expired").statusCode shouldBe HttpStatus.UNAUTHORIZED
  }

  @Test
  fun `getSession returns the deserialized Redis session`() =
    runBlocking {
      val session = sessionDetails()
      coEvery { sessionService.getSessionCookieByName("dc3d6afd-ce1b-4953-a515-14fd48bdfacf") } returns session

      val response = controller.getSession(exchange("dc3d6afd-ce1b-4953-a515-14fd48bdfacf"))

      response.statusCode shouldBe HttpStatus.OK
      response.body shouldBe
        SessionView(
          userId = session.userId,
          authenticated = session.authenticated,
          csrfToken = session.csrfToken,
          sessionCookieExpiresAt = session.sessionCookieExpiresAt,
        )
    }

  @Test
  fun `getSession returns 404 when Redis has no document`() =
    runBlocking {
      coEvery { sessionService.getSessionCookieByName("missing") } returns null

      controller.getSession(exchange("missing")).statusCode shouldBe HttpStatus.NOT_FOUND
    }

  @Test
  fun `getSession returns 400 when the cookie is missing or blank`() =
    runBlocking {
      controller.getSession(exchange(null)).statusCode shouldBe HttpStatus.BAD_REQUEST
      controller.getSession(exchange("  ")).statusCode shouldBe HttpStatus.BAD_REQUEST
    }

  @Test
  fun `verifyToken returns 401 when the header is missing blank or not a bearer token`() {
    controller.verifyToken(null).statusCode shouldBe HttpStatus.UNAUTHORIZED
    controller.verifyToken("").statusCode shouldBe HttpStatus.UNAUTHORIZED
    controller.verifyToken("   ").statusCode shouldBe HttpStatus.UNAUTHORIZED
    controller.verifyToken("access-token").statusCode shouldBe HttpStatus.UNAUTHORIZED
    controller.verifyToken("bearer access-token").statusCode shouldBe HttpStatus.UNAUTHORIZED
  }

  private fun exchange(cookieValue: String?): MockServerWebExchange {
    val request = MockServerHttpRequest.get("/gateway/session")
    if (cookieValue != null) {
      request.cookie(HttpCookie("cookie-session", cookieValue))
    }
    return MockServerWebExchange.from(request.build())
  }

  private fun sessionDetails() =
    SessionDetails(
      sessionKey = "cookie-session:dc3d6afd-ce1b-4953-a515-14fd48bdfacf",
      userId = 4,
      authenticated = true,
      accessToken = "access",
      refreshToken = "refresh",
      csrfToken = "csrf",
      sessionCookieExpiresAt = ZonedDateTime.parse("2026-11-20T12:00:00Z"),
    )
}
