package nl.itzitzo.auth.gateway.adapter.inbound.filter

import nl.itzitzo.auth.gateway.domain.model.SessionParameters
import org.springframework.web.server.ServerWebExchange

private const val AUTH_GATEWAY_SESSION_ATTRIBUTE_KEY: String = "auth-gateway-session-attribute-key-"

/**
 * Retrieves the SessionParameters instance from the given ServerWebExchange.
 *
 * @param exchange The ServerWebExchange to retrieve the session parameters from.
 * @return The SessionParameters instance stored in the exchange.
 * @throws IllegalStateException if no session is found.
 */
fun retrieveSessionParameters(exchange: ServerWebExchange): SessionParameters =
  exchange.attributes[AUTH_GATEWAY_SESSION_ATTRIBUTE_KEY]
    ?.takeIf { it is SessionParameters }
    ?.let { it as SessionParameters }
    ?: throw IllegalStateException("No session found")

/**
 * Stores this SessionParameters instance as an attribute in the given ServerWebExchange.
 *
 * @param exchange The ServerWebExchange to store the session parameters in.
 */
fun SessionParameters.storeSessionParametersAsAttribute(exchange: ServerWebExchange) {
  exchange.attributes[AUTH_GATEWAY_SESSION_ATTRIBUTE_KEY] = this
}
