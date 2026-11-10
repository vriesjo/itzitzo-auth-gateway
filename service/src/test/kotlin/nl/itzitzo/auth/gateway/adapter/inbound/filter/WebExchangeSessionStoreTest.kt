package nl.itzitzo.auth.gateway.adapter.inbound.filter

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import nl.itzitzo.auth.gateway.domain.model.SessionParameters
import org.junit.jupiter.api.Test
import org.springframework.web.server.ServerWebExchange
import java.time.ZonedDateTime

class WebExchangeSessionStoreTest {
  @Test
  fun `stores and reads the same session parameters`() {
    val exchange = exchange()
    val session = sessionParameters()

    session.storeSessionParametersAsAttribute(exchange)

    retrieveSessionParameters(exchange) shouldBe session
  }

  @Test
  fun `reading without a stored session fails`() {
    val exception = shouldThrow<IllegalStateException> { retrieveSessionParameters(exchange()) }

    exception.message shouldBe "No session found"
  }

  @Test
  fun `reading a value that is not session parameters fails`() {
    val exchange = exchange()
    sessionParameters().storeSessionParametersAsAttribute(exchange)
    val key = exchange.attributes.keys.single()
    exchange.attributes[key] = "other"

    val exception = shouldThrow<IllegalStateException> { retrieveSessionParameters(exchange) }

    exception.message shouldBe "No session found"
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
