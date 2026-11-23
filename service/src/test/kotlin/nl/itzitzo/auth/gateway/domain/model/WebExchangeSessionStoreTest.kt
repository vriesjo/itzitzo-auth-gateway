package nl.itzitzo.auth.gateway.domain.model

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import nl.itzitzo.auth.gateway.domain.AuthGatewayException.InvalidSessionException
import nl.itzitzo.auth.gateway.domain.model.SessionParameters.Companion.getSessionParametersAttribute
import org.junit.jupiter.api.Test
import org.springframework.web.server.ServerWebExchange
import java.time.ZonedDateTime

class WebExchangeSessionStoreTest {
  @Test
  fun `stores and reads the same session parameters`() {
    val exchange = exchange()
    val session = sessionParameters()

    session.setSessionParameterAttribute(exchange)

    getSessionParametersAttribute(exchange) shouldBe session
  }

  @Test
  fun `reading without a stored session fails`() {
    val exception = shouldThrow<InvalidSessionException> { getSessionParametersAttribute(exchange()) }

    exception.message shouldBe "No session attribute found in the server web exchange."
  }

  @Test
  fun `reading a value that is not session parameters fails`() {
    val exchange = exchange()
    sessionParameters().setSessionParameterAttribute(exchange)
    val key = exchange.attributes.keys.single()
    exchange.attributes[key] = "other"

    val exception = shouldThrow<InvalidSessionException> { getSessionParametersAttribute(exchange) }

    exception.message shouldBe "No session attribute found in the server web exchange."
  }

  private fun exchange(): ServerWebExchange {
    val attributes = mutableMapOf<String, Any>()
    val exchange = mockk<ServerWebExchange>()
    every { exchange.attributes } returns attributes
    return exchange
  }

  private fun sessionParameters() =
    SessionParameters(
      cookieName = "cookie-session",
      cookieValue = "abc",
      cookieExpiresAt = ZonedDateTime.parse("2026-11-10T12:00:00Z"),
      csrfToken = "csrf",
    )
}
