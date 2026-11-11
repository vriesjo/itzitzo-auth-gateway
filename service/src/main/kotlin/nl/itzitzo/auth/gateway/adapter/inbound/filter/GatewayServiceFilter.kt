package nl.itzitzo.auth.gateway.adapter.inbound.filter

import org.springframework.cloud.gateway.filter.GatewayFilter
import org.springframework.cloud.gateway.filter.GatewayFilterChain
import org.springframework.web.server.ServerWebExchange
import reactor.core.publisher.Mono

/**
 * Continues a configured gateway route.
 * `http` adds the session access token and continues the proxy chain.
 * `mcp` continues the chain so the route's tool filter can call the MCP server.
 */
class GatewayServiceFilter(
  val protocol: String,
) : GatewayFilter {
  override fun filter(
    exchange: ServerWebExchange,
    chain: GatewayFilterChain,
  ): Mono<Void> =
    when (protocol.lowercase()) {
      HTTP -> {
        chain.filter(withAuthorization(exchange))
      }

      MCP -> {
        chain.filter(withAuthorization(exchange))
      }

      else -> {
        Mono.error(
          IllegalStateException(
            "Unsupported gateway protocol '$protocol'. Supported values: http, mcp",
          ),
        )
      }
    }

  private fun withAuthorization(exchange: ServerWebExchange): ServerWebExchange {
    val token =
      retrieveSessionParameters(exchange)
        .accessToken
        ?.takeIf { it.isNotBlank() }
        ?: return exchange
    return exchange
      .mutate()
      .request { request ->
        request.headers { headers -> headers.add("Authorization", "Bearer $token") }
      }.build()
  }

  private companion object {
    const val HTTP = "http"
    const val MCP = "mcp"
  }
}
