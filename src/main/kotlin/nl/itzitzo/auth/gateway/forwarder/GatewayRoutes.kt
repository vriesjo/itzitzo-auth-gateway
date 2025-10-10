package nl.itzitzo.auth.gateway.forwarder

import org.springframework.cloud.gateway.route.RouteLocator
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class GatewayRoutes {
  @Bean
  fun routes(builder: RouteLocatorBuilder): RouteLocator {
    val routes = builder.routes()
    routes.route { r ->
      r
        .host("*")
        .filters { f ->
          f.filter(GatewayForwardFilter())
        }.uri("http://localhost:8080/login")
    }
    return routes.build()
  }
}
