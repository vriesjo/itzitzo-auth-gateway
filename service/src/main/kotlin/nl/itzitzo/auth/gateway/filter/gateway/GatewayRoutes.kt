package nl.itzitzo.auth.gateway.filter.gateway

import nl.itzitzo.auth.gateway.config.GatewayConfig
import org.springframework.cloud.gateway.route.RouteLocator
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/**
 * Configures dynamic routing for the Spring Cloud Gateway based on the provided gateway service definitions.
 *
 * This class reads the list of backend services from the GatewayConfig and creates corresponding routes.
 * Each route matches incoming requests by host (from the service's baseDomains) and forwards them to the
 * specified targetUri, applying a custom GatewayForwardFilter and deduplicating CORS-related response headers.
 *
 * @property gatewayServices The configuration object containing the list of services to expose via the gateway.
 */
@Configuration
class GatewayRoutes(
  val gatewayServices: GatewayConfig.GatewayServices,
) {
  @Bean
  fun routes(builder: RouteLocatorBuilder): RouteLocator {
    val routes = builder.routes()
    gatewayServices.services.forEach { service ->
      routes.route { r ->
        r
          .host(*service.baseDomains.toTypedArray())
          .filters { f ->
            f
              .filter(GatewayForwardFilter())
              .dedupeResponseHeader("Access-Control-Allow-Origin", "RETAIN_UNIQUE")
              .dedupeResponseHeader("Access-Control-Allow-Methods", "RETAIN_UNIQUE")
              .dedupeResponseHeader("Access-Control-Allow-Headers", "RETAIN_UNIQUE")
              .dedupeResponseHeader("Access-Control-Allow-Credentials", "RETAIN_UNIQUE")
          }.uri(service.targetUri)
      }
    }
    return routes.build()
  }
}
