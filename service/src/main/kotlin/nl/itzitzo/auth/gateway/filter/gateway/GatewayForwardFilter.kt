package nl.itzitzo.auth.gateway.filter.gateway

import nl.itzitzo.auth.gateway.filter.gateway.SessionParameters.Companion.getSessionParameters
import org.springframework.cloud.gateway.filter.GatewayFilter
import org.springframework.cloud.gateway.filter.GatewayFilterChain
import org.springframework.web.server.ServerWebExchange
import reactor.core.publisher.Mono

class GatewayForwardFilter : GatewayFilter {
  override fun filter(
    exchange: ServerWebExchange,
    chain: GatewayFilterChain,
  ): Mono<Void?> {
    val sessionParameters = getSessionParameters(exchange)
    if (!sessionParameters.accessToken.isNullOrBlank()) {
      val newExchange =
        exchange.mutate().request { request ->
          request.headers { headers -> headers.add("Authorization", "Bearer ${sessionParameters.accessToken}") }
        }
      return chain.filter(newExchange.build())
    }
    return chain.filter(exchange)
  }
}
