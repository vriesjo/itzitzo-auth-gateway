package nl.itzitzo.auth.gateway.infra.inbound.filter

import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import nl.itzitzo.auth.gateway.adapter.inbound.filter.CsrfFilter
import nl.itzitzo.auth.gateway.application.CookieSettings
import nl.itzitzo.auth.gateway.domain.model.SessionParameters
import org.junit.jupiter.api.Test
import org.springframework.http.HttpCookie
import org.springframework.http.HttpStatus
import org.springframework.mock.http.server.reactive.MockServerHttpRequest
import org.springframework.mock.web.server.MockServerWebExchange
import org.springframework.web.server.WebFilterChain
import reactor.core.publisher.Mono
import reactor.test.StepVerifier
import java.time.ZonedDateTime

class CsrfFilterTest {
  private val filter = CsrfFilter(CookieSettings(name = "cookie-session"))

  @Test
  fun `rejects a mutating cookie request when the csrf header does not match`() {
    val exchange = exchange(header = "other")
    val chain = chain()

    StepVerifier.create(filter.filter(exchange, chain)).verifyComplete()

    exchange.response.statusCode shouldBe HttpStatus.FORBIDDEN
    verify(exactly = 0) { chain.filter(any()) }
  }

  @Test
  fun `continues when the csrf header matches the session`() {
    val exchange = exchange(header = "csrf")
    val chain = chain()
    every { chain.filter(exchange) } returns Mono.empty()

    StepVerifier.create(filter.filter(exchange, chain)).verifyComplete()

    verify(exactly = 1) { chain.filter(exchange) }
  }

  @Test
  fun `does not require the header on login`() {
    val exchange =
      MockServerWebExchange.from(
        MockServerHttpRequest
          .post("/gateway/login")
          .cookie(HttpCookie("cookie-session", "abc"))
          .build(),
      )
    session().setSessionParameterAttribute(exchange)
    val chain = chain()
    every { chain.filter(exchange) } returns Mono.empty()

    StepVerifier.create(filter.filter(exchange, chain)).verifyComplete()

    verify(exactly = 1) { chain.filter(exchange) }
  }

  private fun exchange(header: String): MockServerWebExchange {
    val exchange =
      MockServerWebExchange.from(
        MockServerHttpRequest
          .post("/allocation_and_stock_projection")
          .cookie(HttpCookie("cookie-session", "abc"))
          .header("X-CSRF-Token", header)
          .build(),
      )
    session().setSessionParameterAttribute(exchange)
    return exchange
  }

  private fun session() =
    SessionParameters(
      cookieName = "cookie-session",
      cookieValue = "abc",
      cookieExpiresAt = ZonedDateTime.parse("2026-12-02T10:17:11Z"),
      csrfToken = "csrf",
    )

  private fun chain(): WebFilterChain = mockk()
}
