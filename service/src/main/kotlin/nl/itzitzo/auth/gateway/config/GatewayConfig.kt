package nl.itzitzo.auth.gateway.config

import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.context.annotation.Configuration

/**
 * Configuration class for the API Gateway.
 * It can be set in the application's configuration file (e.g., application.yml or application-prod.yml).
 *
 * The `GatewayServices` data class represents a list of services that the gateway will route to, each defined by
 * an `id`, a list of `baseDomains` that it should match, and a `targetUri` to which requests should be forwarded.
 */
@Configuration
class GatewayConfig {
  @ConfigurationProperties(prefix = "gateway")
  data class GatewayServices(
    val services: List<GatewayServiceConfig>,
  )

  data class GatewayServiceConfig(
    val id: String,
    val baseDomains: List<String>,
    val targetUri: String,
  )
}
