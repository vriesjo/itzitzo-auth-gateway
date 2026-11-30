package nl.itzitzo.auth.gateway.infra.inbound.filter

import nl.itzitzo.auth.gateway.domain.model.SessionParameters.Companion.findSessionParametersAttribute
import nl.itzitzo.auth.gateway.domain.provider.JwtTokenProvider
import org.springframework.cloud.gateway.filter.GatewayFilter
import org.springframework.cloud.gateway.filter.GatewayFilterChain
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.web.server.ServerWebExchange
import reactor.core.publisher.Mono

/**
 * Continues a configured gateway route.
 * A browser session contributes its Redis access token.
 * A request with no session keeps a valid incoming bearer token and does not read Redis.
 */
class GatewayForwardFilter(
  val protocol: String,
  private val jwtTokenProvider: JwtTokenProvider,
) : GatewayFilter {
  override fun filter(
    exchange: ServerWebExchange,
    chain: GatewayFilterChain,
  ): Mono<Void> {
    if (protocol.lowercase() != HTTP && protocol.lowercase() != MCP) {
      return Mono.error(
        IllegalStateException(
          "Unsupported gateway protocol '$protocol'. Supported values: http, mcp",
        ),
      )
    }
    val session = findSessionParametersAttribute(exchange)
    if (session == null) {
      val token = bearerToken(exchange)
      if (token != null && !jwtTokenProvider.validateToken(token)) {
        exchange.response.statusCode = HttpStatus.UNAUTHORIZED
        return Mono.empty()
      }
      return chain.filter(exchange)
    }
    return chain.filter(withSessionAuthorization(exchange, session.accessToken))
  }

  private fun withSessionAuthorization(
    exchange: ServerWebExchange,
    accessToken: String?,
  ): ServerWebExchange {
    val token = accessToken?.takeIf { it.isNotBlank() } ?: return withoutAuthorization(exchange)
    return exchange
      .mutate()
      .request { request ->
        request.headers { headers ->
          headers.set(HttpHeaders.AUTHORIZATION, "Bearer $token")
        }
      }.build()
  }

  private fun withoutAuthorization(exchange: ServerWebExchange): ServerWebExchange {
    if (exchange.request.headers.getFirst(HttpHeaders.AUTHORIZATION) == null) {
      return exchange
    }
    return exchange
      .mutate()
      .request { request ->
        request.headers { headers -> headers.remove(HttpHeaders.AUTHORIZATION) }
      }.build()
  }

  private fun bearerToken(exchange: ServerWebExchange): String? {
    val header = exchange.request.headers.getFirst(HttpHeaders.AUTHORIZATION) ?: return null
    if (!header.startsWith(BEARER_PREFIX)) {
      return null
    }
    return header.removePrefix(BEARER_PREFIX).trim().takeIf { it.isNotEmpty() }
  }

  private companion object {
    const val HTTP = "http"
    const val MCP = "mcp"
    const val BEARER_PREFIX = "Bearer "
  }
}
