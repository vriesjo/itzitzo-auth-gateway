package nl.itzitzo.auth.gateway.filter.gateway

import nl.itzitzo.auth.gateway.config.GatewayConfig
import org.springframework.cloud.gateway.route.RouteLocator
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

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
