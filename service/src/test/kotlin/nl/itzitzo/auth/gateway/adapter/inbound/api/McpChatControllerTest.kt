package nl.itzitzo.auth.gateway.adapter.inbound.api

import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import nl.itzitzo.auth.gateway.adapter.inbound.filter.storeSessionParametersAsAttribute
import nl.itzitzo.auth.gateway.domain.model.SessionParameters
import org.junit.jupiter.api.Test
import org.springframework.ai.chat.client.ChatClient
import org.springframework.http.HttpStatus
import org.springframework.mock.http.server.reactive.MockServerHttpRequest
import org.springframework.mock.web.server.MockServerWebExchange
import java.time.ZonedDateTime

class McpChatControllerTest {
  private val chatClient = mockk<ChatClient>()
  private val controller = McpChatController(chatClient)

  @Test
  fun `returns 401 when the session has no access token`() {
    val missing = exchange()
    val blank = exchange()
    session(accessToken = " ").storeSessionParametersAsAttribute(blank)

    controller.chat(McpChatRequest("allocate this demand"), missing).block()!!.statusCode shouldBe HttpStatus.UNAUTHORIZED
    controller.chat(McpChatRequest("allocate this demand"), blank).block()!!.statusCode shouldBe HttpStatus.UNAUTHORIZED
    verify(exactly = 0) { chatClient.prompt() }
  }

  @Test
  fun `returns the model text when the session has an access token`() {
    val exchange = exchange()
    session(accessToken = "access-token").storeSessionParametersAsAttribute(exchange)
    val requestSpec = mockk<ChatClient.ChatClientRequestSpec>()
    val callSpec = mockk<ChatClient.CallResponseSpec>()
    every { chatClient.prompt() } returns requestSpec
    every { requestSpec.user("allocate this demand") } returns requestSpec
    every { requestSpec.call() } returns callSpec
    every { callSpec.content() } returns "The allocation finished."

    val response = controller.chat(McpChatRequest("allocate this demand"), exchange).block()!!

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
