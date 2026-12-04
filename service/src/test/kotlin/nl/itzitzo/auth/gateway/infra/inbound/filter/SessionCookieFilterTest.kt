package nl.itzitzo.auth.gateway.infra.inbound.filter

import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import nl.itzitzo.auth.gateway.adapter.inbound.filter.WebSessionCookieFilter
import nl.itzitzo.auth.gateway.application.CookieSettings
import nl.itzitzo.auth.gateway.domain.AuthGatewayException.InvalidSessionException
import nl.itzitzo.auth.gateway.domain.application.SessionService
import org.junit.jupiter.api.Test
import org.springframework.http.HttpCookie
import org.springframework.http.ResponseCookie
import org.springframework.mock.http.server.reactive.MockServerHttpRequest
import org.springframework.mock.web.server.MockServerWebExchange
import org.springframework.web.server.WebFilterChain
import reactor.core.publisher.Mono
import reactor.test.StepVerifier
import java.util.concurrent.atomic.AtomicBoolean

class SessionCookieFilterTest {
  private val sessionService = mockk<SessionService>()
  private val filter = WebSessionCookieFilter(sessionService, CookieSettings(name = "cookie-session"))

  @Test
  fun `does not create a session when the request has a bearer token and no cookie`() {
    val exchange =
      MockServerWebExchange.from(
        MockServerHttpRequest
          .get("/allocation_and_stock_projection")
          .header("Authorization", "Bearer access-token")
          .build(),
      )
    val chain = chain(exchange)

    StepVerifier.create(filter.filter(exchange, chain)).verifyComplete()

    coVerify(exactly = 0) { sessionService.createSessionCookie(any()) }
    coVerify(exactly = 0) { sessionService.extendSessionCookie(any(), any()) }
    verify(exactly = 1) { chain.filter(exchange) }
  }

  @Test
  fun `creates a session cookie when the request has none`() {
    val exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/gateway/login").build())
    val chain = chain(exchange)
    coEvery { sessionService.createSessionCookie(exchange) } returns sessionCookie("new")

    StepVerifier.create(filter.filter(exchange, chain)).verifyComplete()

    coVerify(exactly = 1) { sessionService.createSessionCookie(exchange) }
    coVerify(exactly = 0) { sessionService.extendSessionCookie(any(), any()) }
    verify(exactly = 1) { chain.filter(exchange) }
  }

  @Test
  fun `reloads a Redis session and prefixes a raw cookie value`() {
    val exchange = exchangeWithCookie("abc")
    val chain = chain(exchange)
    coEvery { sessionService.extendSessionCookie(exchange, "cookie-session:abc") } returns sessionCookie("abc")

    StepVerifier.create(filter.filter(exchange, chain)).verifyComplete()

    coVerify(exactly = 1) { sessionService.extendSessionCookie(exchange, "cookie-session:abc") }
    coVerify(exactly = 0) { sessionService.createSessionCookie(any()) }
    verify(exactly = 1) { chain.filter(exchange) }
  }

  @Test
  fun `keeps a cookie value that already contains the session prefix`() {
    val exchange = exchangeWithCookie("cookie-session:abc")
    val chain = chain(exchange)
    coEvery { sessionService.extendSessionCookie(exchange, "cookie-session:abc") } returns sessionCookie("abc")

    StepVerifier.create(filter.filter(exchange, chain)).verifyComplete()

    coVerify(exactly = 1) { sessionService.extendSessionCookie(exchange, "cookie-session:abc") }
  }

  @Test
  fun `skips session creation for the session lookup path`() {
    val exchange =
      MockServerWebExchange.from(
        MockServerHttpRequest
          .get("/gateway/session")
          .cookie(HttpCookie("cookie-session", "abc"))
          .build(),
      )
    val chain = chain(exchange)

    StepVerifier.create(filter.filter(exchange, chain)).verifyComplete()

    coVerify(exactly = 0) { sessionService.extendSessionCookie(any(), any()) }
    coVerify(exactly = 0) { sessionService.createSessionCookie(any()) }
    verify(exactly = 1) { chain.filter(exchange) }
  }

  @Test
  fun `skips session handling for swagger`() {
    val index = MockServerWebExchange.from(MockServerHttpRequest.get("/swagger-ui/index.html").build())
    val favicon =
      MockServerWebExchange.from(
        MockServerHttpRequest
          .get("/swagger-ui/favicon-16x16.png")
          .cookie(HttpCookie("cookie-session", "abc"))
          .build(),
      )
    val apiDocs = MockServerWebExchange.from(MockServerHttpRequest.get("/v3/api-docs").build())

    listOf(index, favicon, apiDocs).forEach { exchange ->
      val chain = chain(exchange)
      StepVerifier.create(filter.filter(exchange, chain)).verifyComplete()
      verify(exactly = 1) { chain.filter(exchange) }
    }

    coVerify(exactly = 0) { sessionService.extendSessionCookie(any(), any()) }
    coVerify(exactly = 0) { sessionService.createSessionCookie(any()) }
  }

  @Test
  fun `skips session handling for the favicon`() {
    val exchange =
      MockServerWebExchange.from(
        MockServerHttpRequest
          .get("/favicon.ico")
          .cookie(HttpCookie("cookie-session", "abc"))
          .build(),
      )
    val chain = chain(exchange)

    StepVerifier.create(filter.filter(exchange, chain)).verifyComplete()

    coVerify(exactly = 0) { sessionService.extendSessionCookie(any(), any()) }
    coVerify(exactly = 0) { sessionService.createSessionCookie(any()) }
    verify(exactly = 1) { chain.filter(exchange) }
  }

  @Test
  fun `skips session creation for account verify`() {
    val exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/gateway/verify").queryParam("token", "raw").build())
    val chain = chain(exchange)

    StepVerifier.create(filter.filter(exchange, chain)).verifyComplete()

    coVerify(exactly = 0) { sessionService.extendSessionCookie(any(), any()) }
    coVerify(exactly = 0) { sessionService.createSessionCookie(any()) }
    verify(exactly = 1) { chain.filter(exchange) }
  }

  @Test
  fun `rethrows when reloading the session fails and does not continue the chain`() {
    val exchange = exchangeWithCookie("abc")
    val chain = mockk<WebFilterChain>()
    val chainSubscribed = AtomicBoolean(false)
    every { chain.filter(exchange) } returns Mono.empty<Void>().doOnSubscribe { chainSubscribed.set(true) }
    coEvery { sessionService.extendSessionCookie(exchange, "cookie-session:abc") } throws
      InvalidSessionException("Session not found for sessionId: cookie-session:abc")

    StepVerifier
      .create(filter.filter(exchange, chain))
      .expectErrorMatches { it is InvalidSessionException && it.message!!.contains("Session not found") }
      .verify()

    coVerify(exactly = 0) { sessionService.createSessionCookie(any()) }
    chainSubscribed.get() shouldBe false
  }

  private fun exchangeWithCookie(value: String): MockServerWebExchange =
    MockServerWebExchange.from(
      MockServerHttpRequest
        .get("/gateway/login")
        .cookie(HttpCookie("cookie-session", value))
        .build(),
    )

  private fun chain(exchange: MockServerWebExchange): WebFilterChain {
    val chain = mockk<WebFilterChain>()
    every { chain.filter(exchange) } returns Mono.empty()
    return chain
  }

  private fun sessionCookie(value: String): ResponseCookie = ResponseCookie.from("cookie-session", value).path("/").build()
}
