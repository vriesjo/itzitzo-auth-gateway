package nl.itzitzo.auth.gateway.adapter.inbound.api

import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import nl.itzitzo.auth.gateway.domain.model.VerifyTokenResult
import nl.itzitzo.auth.gateway.domain.service.SessionService
import org.junit.jupiter.api.Test
import org.springframework.http.HttpStatus

class SessionControllerTest {
  private val sessionService = mockk<SessionService>()
  private val controller = SessionController(sessionService)

  @Test
  fun `getPublicKey returns the PEM body`() {
    every { sessionService.getPublicKey() } returns "-----BEGIN PUBLIC KEY-----\nkey\n-----END PUBLIC KEY-----"

    val response = controller.getPublicKey()

    response.statusCode shouldBe HttpStatus.OK
    response.body shouldBe "-----BEGIN PUBLIC KEY-----\nkey\n-----END PUBLIC KEY-----"
  }

  @Test
  fun `verifyToken returns 200 when the bearer token is valid`() {
    every { sessionService.verifyToken("access-token") } returns VerifyTokenResult.VerifyTokenValid

    val response = controller.verifyToken("Bearer access-token")

    response.statusCode shouldBe HttpStatus.OK
  }

  @Test
  fun `verifyToken trims the token after the Bearer prefix`() {
    every { sessionService.verifyToken("access-token") } returns VerifyTokenResult.VerifyTokenValid

    controller.verifyToken("Bearer    access-token  ").statusCode shouldBe HttpStatus.OK
  }

  @Test
  fun `verifyToken returns 401 when the bearer token is invalid`() {
    every { sessionService.verifyToken("expired") } returns VerifyTokenResult.VerifyTokenInvalid

    controller.verifyToken("Bearer expired").statusCode shouldBe HttpStatus.UNAUTHORIZED
  }

  @Test
  fun `verifyToken returns 401 when the header is missing blank or not a bearer token`() {
    controller.verifyToken(null).statusCode shouldBe HttpStatus.UNAUTHORIZED
    controller.verifyToken("").statusCode shouldBe HttpStatus.UNAUTHORIZED
    controller.verifyToken("   ").statusCode shouldBe HttpStatus.UNAUTHORIZED
    controller.verifyToken("access-token").statusCode shouldBe HttpStatus.UNAUTHORIZED
    controller.verifyToken("bearer access-token").statusCode shouldBe HttpStatus.UNAUTHORIZED
  }
}
