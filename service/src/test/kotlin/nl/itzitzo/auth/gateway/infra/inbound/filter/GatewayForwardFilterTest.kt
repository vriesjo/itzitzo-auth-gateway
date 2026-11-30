package nl.itzitzo.auth.gateway.infra.inbound.filter

import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import io.mockk.verifyOrder
import io.modelcontextprotocol.client.McpSyncClient
import io.modelcontextprotocol.spec.McpSchema
import nl.itzitzo.auth.gateway.adapter.inbound.filter.GatewayMcpToolFilter
import nl.itzitzo.auth.gateway.domain.model.SessionParameters
import nl.itzitzo.auth.gateway.domain.provider.JwtTokenProvider
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.cloud.gateway.filter.GatewayFilterChain
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.mock.http.server.reactive.MockServerHttpRequest
import org.springframework.mock.web.server.MockServerWebExchange
import org.springframework.web.server.ServerWebExchange
import reactor.core.publisher.Mono
import reactor.test.StepVerifier
import java.time.ZonedDateTime

class GatewayForwardFilterTest {
  private val jwt = mockk<JwtTokenProvider>(relaxed = true)
  private val filter = GatewayForwardFilter("http", jwt)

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
  fun `mcp adds a bearer Authorization header when the session has an access token`() {
    val exchange = exchangeWith(accessToken = "access-token")
    val chain = mockk<GatewayFilterChain>()
    lateinit var forwarded: ServerWebExchange
    every { chain.filter(any()) } answers {
      forwarded = firstArg()
      Mono.empty()
    }

    StepVerifier.create(GatewayForwardFilter("mcp", jwt).filter(exchange, chain)).verifyComplete()

    forwarded.request.headers.getFirst(HttpHeaders.AUTHORIZATION) shouldBe "Bearer access-token"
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
    ).setSessionParameterAttribute(exchange)
    return exchange
  }
}

class McpToolGatewayFilterTest {
  private val client = mockk<McpSyncClient>()
  private val filter = GatewayMcpToolFilter(client)
  private val chain = mockk<GatewayFilterChain>()

  @BeforeEach
  fun setUp() {
    every { client.isInitialized() } returns true
  }

  @Test
  fun `calls the tool named by the path and returns 204 when the tool has no content`() {
    val request = slot<McpSchema.CallToolRequest>()
    every { client.callTool(capture(request)) } returns toolResult()
    val exchange = exchange("POST", "/allocation_and_stock_projection", """{"sku":"a"}""")

    StepVerifier.create(filter.filter(exchange, chain)).verifyComplete()

    exchange.response.statusCode shouldBe HttpStatus.NO_CONTENT
    request.captured.name() shouldBe "allocation_and_stock_projection"
    request.captured.arguments() shouldBe mapOf("sku" to "a")
    verify(exactly = 0) { client.initialize() }
    verify(exactly = 0) { chain.filter(any()) }
  }

  @Test
  fun `initializes the client once before calling the tool`() {
    every { client.isInitialized() } returns false
    every { client.initialize() } returns mockk(relaxed = true)
    every { client.callTool(any()) } returns toolResult()
    val exchange = exchange("POST", "/allocation_and_stock_projection", """{"request":{}}""")

    StepVerifier.create(filter.filter(exchange, chain)).verifyComplete()

    verifyOrder {
      client.initialize()
      client.callTool(any())
    }
    verify(exactly = 1) { client.initialize() }
  }

  @Test
  fun `returns tool text when the tool has content`() {
    every { client.callTool(any()) } returns toolResult("/tmp/report.xlsx")
    val exchange = exchange("POST", "/generate_excel_report", "{}")

    StepVerifier.create(filter.filter(exchange, chain)).verifyComplete()

    exchange.response.statusCode shouldBe HttpStatus.OK
    exchange.response.bodyAsString.block() shouldBe "/tmp/report.xlsx"
    verify(exactly = 0) { chain.filter(any()) }
  }

  @Test
  fun `returns 502 when the tool result is an error`() {
    every { client.callTool(any()) } returns toolResult("failed", error = true)
    val exchange = exchange("POST", "/allocation_and_stock_projection", "{}")

    StepVerifier.create(filter.filter(exchange, chain)).verifyComplete()

    exchange.response.statusCode shouldBe HttpStatus.BAD_GATEWAY
    exchange.response.bodyAsString.block() shouldBe "failed"
  }

  @Test
  fun `treats an empty body as an empty argument object`() {
    val request = slot<McpSchema.CallToolRequest>()
    every { client.callTool(capture(request)) } returns toolResult()
    val exchange = exchange("POST", "/allocation_and_stock_projection", "")

    StepVerifier.create(filter.filter(exchange, chain)).verifyComplete()

    request.captured.arguments() shouldBe emptyMap()
    exchange.response.statusCode shouldBe HttpStatus.NO_CONTENT
  }

  @Test
  fun `returns 400 when the body is not a JSON object`() {
    val exchange = exchange("POST", "/allocation_and_stock_projection", "[1]")

    StepVerifier.create(filter.filter(exchange, chain)).verifyComplete()

    exchange.response.statusCode shouldBe HttpStatus.BAD_REQUEST
    exchange.response.bodyAsString.block() shouldBe "Tool arguments must be a JSON object"
    verify(exactly = 0) { client.callTool(any()) }
    verify(exactly = 0) { chain.filter(any()) }
  }

  @Test
  fun `returns 405 when the method is not POST`() {
    val exchange = exchange("GET", "/allocation_and_stock_projection", "")

    StepVerifier.create(filter.filter(exchange, chain)).verifyComplete()

    exchange.response.statusCode shouldBe HttpStatus.METHOD_NOT_ALLOWED
    verify(exactly = 0) { client.callTool(any()) }
    verify(exactly = 0) { chain.filter(any()) }
  }

  @Test
  fun `returns 404 when the path is not a single tool name`() {
    val exchange = exchange("POST", "/tools/allocation_and_stock_projection", "{}")

    StepVerifier.create(filter.filter(exchange, chain)).verifyComplete()

    exchange.response.statusCode shouldBe HttpStatus.NOT_FOUND
    verify(exactly = 0) { client.callTool(any()) }
  }

  private fun exchange(
    method: String,
    path: String,
    body: String,
  ): MockServerWebExchange {
    val request =
      MockServerHttpRequest
        .method(HttpMethod.valueOf(method), path)
        .contentType(MediaType.APPLICATION_JSON)
        .body(body)
    return MockServerWebExchange.from(request)
  }

  private fun toolResult(
    text: String? = null,
    error: Boolean = false,
  ): McpSchema.CallToolResult {
    val builder = McpSchema.CallToolResult.builder().isError(error)
    if (text != null) {
      builder.addTextContent(text)
    }
    return builder.build()
  }
}
