package nl.itzitzo.auth.gateway.filter.gateway

import nl.itzitzo.auth.gateway.helper.retrieveSessionParameters
import org.springframework.cloud.gateway.filter.GatewayFilter
import org.springframework.cloud.gateway.filter.GatewayFilterChain
import org.springframework.web.server.ServerWebExchange
import reactor.core.publisher.Mono

/**
 * A GatewayFilter that retrieves the access token from the session parameters and adds it to the Authorization header of the request.
 * If no access token is present, it simply forwards the request without modification.
 */
class GatewayForwardFilter : GatewayFilter {
  override fun filter(
    exchange: ServerWebExchange,
    chain: GatewayFilterChain,
  ): Mono<Void?> {
    val sessionParameters = retrieveSessionParameters(exchange)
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
