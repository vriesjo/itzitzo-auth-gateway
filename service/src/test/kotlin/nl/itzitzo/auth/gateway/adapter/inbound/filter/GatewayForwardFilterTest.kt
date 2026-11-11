package nl.itzitzo.auth.gateway.adapter.inbound.filter

import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import io.mockk.every
import io.mockk.mockk
import nl.itzitzo.auth.gateway.domain.model.SessionParameters
import org.junit.jupiter.api.Test
import org.springframework.cloud.gateway.filter.GatewayFilterChain
import org.springframework.http.HttpHeaders
import org.springframework.mock.http.server.reactive.MockServerHttpRequest
import org.springframework.mock.web.server.MockServerWebExchange
import org.springframework.web.server.ServerWebExchange
import reactor.core.publisher.Mono
import reactor.test.StepVerifier
import java.time.ZonedDateTime

class GatewayForwardFilterTest {
  private val filter = GatewayServiceFilter("http")

  @Test
  fun `forwards the same exchange when the session has no access token`() {
    val exchange = exchangeWith(accessToken = null)
    val forwarded = captureForwarded(exchange)

    forwarded.shouldBeSameInstanceAs(exchange)
    forwarded.request.headers.getFirst(HttpHeaders.AUTHORIZATION) shouldBe null
  }

  @Test
  fun `forwards the same exchange when the access token is blank`() {
    val exchange = exchangeWith(accessToken = "   ")
    val forwarded = captureForwarded(exchange)

    forwarded.shouldBeSameInstanceAs(exchange)
    forwarded.request.headers.getFirst(HttpHeaders.AUTHORIZATION) shouldBe null
  }

  @Test
  fun `mcp forwards the same exchange`() {
    val exchange = exchangeWith(accessToken = "access-token")
    val chain = mockk<GatewayFilterChain>()
    lateinit var forwarded: ServerWebExchange
    every { chain.filter(any()) } answers {
      forwarded = firstArg()
      Mono.empty()
    }

    StepVerifier.create(GatewayServiceFilter("mcp").filter(exchange, chain)).verifyComplete()

    forwarded.shouldBeSameInstanceAs(exchange)
    forwarded.request.headers.getFirst(HttpHeaders.AUTHORIZATION) shouldBe null
  }

  @Test
  fun `adds a bearer Authorization header when the session has an access token`() {
    val exchange = exchangeWith(accessToken = "access-token")
    val forwarded = captureForwarded(exchange)

    forwarded.request.headers.getFirst(HttpHeaders.AUTHORIZATION) shouldBe "Bearer access-token"
  }

  private fun captureForwarded(exchange: ServerWebExchange): ServerWebExchange {
    val chain = mockk<GatewayFilterChain>()
    lateinit var forwarded: ServerWebExchange
    every { chain.filter(any()) } answers {
      forwarded = firstArg()
      Mono.empty()
    }

    StepVerifier.create(filter.filter(exchange, chain)).verifyComplete()
    return forwarded
  }

  private fun exchangeWith(accessToken: String?): MockServerWebExchange {
    val exchange = MockServerWebExchange.from(MockServerHttpRequest.get("http://jobs.example/api").build())
    SessionParameters(
      cookieName = "cookie-session",
      cookieValue = "abc",
      cookieExpiresAt = ZonedDateTime.parse("2026-11-10T12:00:00Z"),
      accessToken = accessToken,
      csrfToken = "csrf",
    ).storeSessionParametersAsAttribute(exchange)
    return exchange
  }
}
