package nl.itzitzo.auth.gateway.adapter.inbound.filter

import org.springframework.core.Ordered

/**
 * This object defines constants for ordering filters in the gateway.
 * The 'FIRST' constant is set to the highest precedence, ensuring that filters with this order run before others.
 * The 'SECOND' constant is set to a value slightly higher than 'FIRST', allowing filters with this order to run after those with 'FIRST'.
 */
object GatewayConstant {
  const val FIRST: Int = Ordered.HIGHEST_PRECEDENCE
  const val SECOND: Int = Ordered.HIGHEST_PRECEDENCE + 200
}
