package nl.itzitzo.auth.gateway.config

import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.context.annotation.Configuration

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
