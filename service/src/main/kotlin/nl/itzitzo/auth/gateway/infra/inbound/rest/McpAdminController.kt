package nl.itzitzo.auth.gateway.adapter.inbound.api

import nl.itzitzo.auth.gateway.application.OperationTelemetry
import nl.itzitzo.auth.gateway.domain.model.SessionParameters.Companion.getSessionParametersAttribute
import org.springframework.ai.chat.client.ChatClient
import org.springframework.ai.tool.ToolCallbackProvider
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpHeaders.AUTHORIZATION
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ServerWebExchange
import reactor.core.publisher.Mono
import reactor.core.scheduler.Schedulers

@Configuration
@ConditionalOnClass(ChatClient::class, ToolCallbackProvider::class)
class McpChatConfig {
  @Bean
  @ConditionalOnBean(ChatClient.Builder::class, ToolCallbackProvider::class)
  fun chatClient(
    builder: ChatClient.Builder,
    tools: ToolCallbackProvider,
  ): ChatClient = builder.defaultToolCallbacks(tools).build()
}

data class McpChatRequest(
  val prompt: String,
)

@RestController
@ConditionalOnBean(ChatClient::class)
class McpChatController(
  private val chatClient: ChatClient,
  private val telemetry: OperationTelemetry,
) {
  @PostMapping("/gateway/mcp/chat")
  fun chat(
    @RequestHeader(AUTHORIZATION, required = false) authorizationHeader: String?,
    @RequestBody request: McpChatRequest,
  ): Mono<ResponseEntity<String>> {
    if (authorizationHeader.isNullOrBlank() || !authorizationHeader.startsWith("Bearer ")) {
      return Mono.just(
        telemetry.spanBlocking("McpChatController.chat") {
          ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
        },
      )
    }
    return Mono
      .fromCallable {
        telemetry.spanBlocking("McpChatController.chat") {
          val text =
            chatClient
              .prompt()
              .user(request.prompt)
              .call()
              .content()
              .orEmpty()
          ResponseEntity.ok(text)
        }
      }.subscribeOn(Schedulers.boundedElastic())
  }

  private fun accessToken(exchange: ServerWebExchange): String? =
    try {
      getSessionParametersAttribute(exchange).accessToken?.takeIf { it.isNotBlank() }
    } catch (_: IllegalStateException) {
      null
    }
}
