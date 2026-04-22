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
    // Retrieve the access token from the session parameters and add it to the Authorization header if present.
    // Higher-order function to add the Authorization header if the access token is present in the session parameters.
    // The serverWebExchange is passed to the headerValueConsumer by the calling function.
    val addAuthorizationHeaderProducer =
      addAuthorizationHeaderIfPresent("Authorization") { ex: ServerWebExchange ->
        val sessionParams = retrieveSessionParameters(ex)
        sessionParams.accessToken
          ?.takeIf { !it.isNullOrBlank() }
          ?.let { "Bearer $it" }
      }

    return chain.filter(addAuthorizationHeaderProducer(exchange))
  }

  // Higher-order function to add the Authorization header if the access token is present in the session parameters
  // Consumer function that retrieves the access token from the session parameters and formats it as a Bearer token
  // Returns a function that takes a ServerWebExchange and adds the Authorization header if the access token is present, otherwise returns the original exchange
  // Inline/crossinline to allow for better performance.
  private inline fun addAuthorizationHeaderIfPresent(
    headerKey: String,
    crossinline headerValueConsumer: (ServerWebExchange) -> String?,
  ): (ServerWebExchange) -> ServerWebExchange =
    { ex ->
      val value = headerValueConsumer(ex)
      if (value.isNullOrBlank()) {
        ex
      } else {
        ex
          .mutate()
          .request { request ->
            request.headers { headers -> headers.add(headerKey, value) }
          }.build()
      }
    }
}
