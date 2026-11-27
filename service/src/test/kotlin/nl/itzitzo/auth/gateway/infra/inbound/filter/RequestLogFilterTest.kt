package nl.itzitzo.auth.gateway.infra.inbound.filter

import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.string.shouldContain
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.opentelemetry.api.OpenTelemetry
import nl.itzitzo.auth.gateway.adapter.inbound.filter.RequestTelemetryFilter
import org.junit.jupiter.api.Test
import org.slf4j.LoggerFactory
import org.springframework.http.HttpCookie
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.mock.http.server.reactive.MockServerHttpRequest
import org.springframework.mock.web.server.MockServerWebExchange
import org.springframework.web.server.ServerWebExchange
import org.springframework.web.server.WebFilterChain
import reactor.core.publisher.Mono
import java.net.InetSocketAddress

class RequestLogFilterTest {
  private val filter = RequestTelemetryFilter(OpenTelemetry.noop())

  @Test
  fun `logs the request and the response status after the chain finishes`() {
    val exchange =
      exchange(
        MockServerHttpRequest
          .method(HttpMethod.POST, "/gateway/login")
          .remoteAddress(InetSocketAddress("10.1.2.3", 4242))
          .cookie(HttpCookie("cookie-session", "abc"))
          .build(),
      )
    val chain = chainThatSets(exchange, HttpStatus.CREATED)

    val events = captureLogs { filter.filter(exchange, chain).block() }

    verify(exactly = 1) { chain.filter(exchange) }
    events.shouldHaveSize(1)
    events.single().message.shouldContain("POST /gateway/login")
    events.single().message.shouldContain("status=201")
    events.single().message.shouldContain("remoteAddresses=10.1.2.3")
    events
      .single()
      .argumentArray
      .joinToString()
      .shouldContain("cookie-session")
  }

  @Test
  fun `logs X-Forwarded-For when that header is present`() {
    val exchange =
      exchange(
        MockServerHttpRequest
          .get("/gateway/users")
          .header("X-Forwarded-For", "203.0.113.5, 198.51.100.2")
          .build(),
      )
    val chain = chainThatSets(exchange, HttpStatus.OK)

    val events = captureLogs { filter.filter(exchange, chain).block() }

    events.single().message.shouldContain("remoteAddresses=203.0.113.5, 198.51.100.2")
    events.single().message.shouldContain("status=200")
  }

  @Test
  fun `logs unknown when no client address is available`() {
    val exchange = exchange(MockServerHttpRequest.get("/gateway/session/verify").build())
    val chain = chainThatSets(exchange, HttpStatus.UNAUTHORIZED)

    val events = captureLogs { filter.filter(exchange, chain).block() }

    events.single().message.shouldContain("remoteAddresses=unknown")
    events.single().message.shouldContain("status=401")
  }

  private fun exchange(request: MockServerHttpRequest): MockServerWebExchange = MockServerWebExchange.from(request)

  private fun chainThatSets(
    exchange: ServerWebExchange,
    status: HttpStatus,
  ): WebFilterChain {
    val chain = mockk<WebFilterChain>()
    every { chain.filter(exchange) } answers {
      exchange.response.statusCode = status
      Mono.empty()
    }
    return chain
  }

  private fun captureLogs(block: () -> Unit): List<ILoggingEvent> {
    val logger = LoggerFactory.getLogger(RequestTelemetryFilter::class.java) as Logger
    val appender = ListAppender<ILoggingEvent>()
    appender.start()
    logger.addAppender(appender)
    return try {
      block()
      appender.list.toList()
    } finally {
      logger.detachAppender(appender)
    }
  }
}
