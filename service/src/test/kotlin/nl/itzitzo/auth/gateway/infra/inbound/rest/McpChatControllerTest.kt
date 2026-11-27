package nl.itzitzo.auth.gateway.infra.inbound.rest

import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.opentelemetry.api.OpenTelemetry
import nl.itzitzo.auth.gateway.adapter.inbound.api.McpChatController
import nl.itzitzo.auth.gateway.adapter.inbound.api.McpChatRequest
import nl.itzitzo.auth.gateway.application.OperationTelemetry
import nl.itzitzo.auth.gateway.domain.model.SessionParameters
import org.junit.jupiter.api.Test
import org.springframework.ai.chat.client.ChatClient
import org.springframework.http.HttpStatus
import org.springframework.mock.http.server.reactive.MockServerHttpRequest
import org.springframework.mock.web.server.MockServerWebExchange
import java.time.ZonedDateTime

class McpChatControllerTest {
  private val chatClient = mockk<ChatClient>(relaxed = true)
  private val controller = McpChatController(chatClient, OperationTelemetry(OpenTelemetry.noop()))

  @Test
  fun `returns 401 when the session has no access token`() {
    val blank = exchange()
    session(accessToken = " ").setSessionParameterAttribute(blank)
    // Authorization header is present, but the session has no access token
    // Example: Authrization: Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiIxMjM0NTY3ODkwIiwibmFtZSI6IkpvaG4gRG9lIiwiaWF0IjoxNTE2MjM5MDIyfQ.SflKxwRJSMeKKF2QT4fwpMeJf36POk6yJV_adQssw5c
    controller
      .chat(
        "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiIxMjM0NT",
        McpChatRequest("allocate this demand"),
      ).block()!!
      .statusCode shouldBe HttpStatus.UNAUTHORIZED

    verify(exactly = 0) { chatClient.prompt() }
  }

  @Test
  fun `returns the model text when the session has an access token`() {
    val exchange = exchange()
    session(accessToken = "access-token").setSessionParameterAttribute(exchange)
    val requestSpec = mockk<ChatClient.ChatClientRequestSpec>()
    val callSpec = mockk<ChatClient.CallResponseSpec>()
    every { chatClient.prompt() } returns requestSpec
    every { requestSpec.user("allocate this demand") } returns requestSpec
    every { requestSpec.call() } returns callSpec
    every { callSpec.content() } returns "The allocation finished."

    val response =
      controller
        .chat(
          "Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiIxMjM0NTY3ODkwIiwibmFtZSI6IkpvaG4gRG9lIiwiaWF0IjoxNTE2MjM5MDIyfQ.SflKxwRJSMeKKF2QT4fwpMeJf36POk6yJV_adQssw5c",
          McpChatRequest("allocate this demand"),
        ).block()!!

    response.statusCode shouldBe HttpStatus.OK
    response.body shouldBe "The allocation finished."
  }

  private fun exchange(): MockServerWebExchange = MockServerWebExchange.from(MockServerHttpRequest.post("/gateway/mcp/chat").build())

  private fun session(accessToken: String?) =
    SessionParameters(
      cookieName = "cookie-session",
      cookieValue = "abc",
      cookieExpiresAt = ZonedDateTime.parse("2026-11-10T12:00:00Z"),
      accessToken = accessToken,
      csrfToken = "csrf",
    )
}
