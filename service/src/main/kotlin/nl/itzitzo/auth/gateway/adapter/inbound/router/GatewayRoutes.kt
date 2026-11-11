package nl.itzitzo.auth.gateway.adapter.inbound.router

import io.modelcontextprotocol.client.McpSyncClient
import nl.itzitzo.auth.gateway.adapter.inbound.filter.GatewayForwardFilter
import nl.itzitzo.auth.gateway.adapter.inbound.filter.McpToolGatewayFilter
import org.springframework.beans.factory.ObjectProvider
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.cloud.gateway.filter.GatewayFilter
import org.springframework.cloud.gateway.route.RouteLocator
import org.springframework.cloud.gateway.route.builder.GatewayFilterSpec
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/**
 * Configures dynamic routing for the Spring Cloud Gateway based on the provided gateway service definitions.
 *
 * An `http` service is proxied to `targetUri` through `GatewayForwardFilter`.
 * An `mcp` service calls one MCP tool through `McpToolGatewayFilter` and does not proxy `targetUri`.
 *
 * @property gatewayServices The configuration object containing the list of services to expose via the gateway.
 */
@Configuration
class GatewayRoutes(
  val gatewayServices: GatewayConfig.GatewayServices,
) {
  @Bean
  fun routes(
    builder: RouteLocatorBuilder,
    mcpSyncClients: ObjectProvider<List<McpSyncClient>>,
  ): RouteLocator {
    val routes = builder.routes()
    gatewayServices.services.forEach { service ->
      routes.route { r ->
        val route =
          r
            .host(*service.baseDomains.toTypedArray())
            .filters { filters -> filters.serviceFilters(filterFor(service, mcpSyncClients)) }
        when (service.protocol.lowercase()) {
          HTTP -> {
            route.uri(service.targetUri)
          }

          MCP -> {
            route.uri(MCP_ROUTE_URI)
          }

          else -> {
            error(
              "Unsupported gateway protocol '${service.protocol}' for service '${service.id}'. Supported values: http, mcp",
            )
          }
        }
      }
    }
    return routes.build()
  }

  private fun filterFor(
    service: GatewayConfig.GatewayServiceConfig,
    mcpSyncClients: ObjectProvider<List<McpSyncClient>>,
  ): GatewayFilter =
    when (service.protocol.lowercase()) {
      HTTP -> {
        GatewayForwardFilter()
      }

      MCP -> {
        McpToolGatewayFilter(requireMcpClient(service.id, mcpSyncClients))
      }

      else -> {
        error(
          "Unsupported gateway protocol '${service.protocol}' for service '${service.id}'. Supported values: http, mcp",
        )
      }
    }

  private fun requireMcpClient(
    serviceId: String,
    mcpSyncClients: ObjectProvider<List<McpSyncClient>>,
  ): McpSyncClient {
    val clients = mcpSyncClients.ifAvailable ?: emptyList()
    if (clients.size != 1) {
      error("MCP route '$serviceId' requires exactly one McpSyncClient, found ${clients.size}")
    }
    return clients.single()
  }

  private fun GatewayFilterSpec.serviceFilters(filter: GatewayFilter): GatewayFilterSpec =
    this
      .filter(filter)
      .dedupeResponseHeader("Access-Control-Allow-Origin", "RETAIN_UNIQUE")
      .dedupeResponseHeader("Access-Control-Allow-Methods", "RETAIN_UNIQUE")
      .dedupeResponseHeader("Access-Control-Allow-Headers", "RETAIN_UNIQUE")
      .dedupeResponseHeader("Access-Control-Allow-Credentials", "RETAIN_UNIQUE")

  private companion object {
    const val HTTP = "http"
    const val MCP = "mcp"
    const val MCP_ROUTE_URI = "no://op"
  }
}

/**
 * Configuration class for the API Gateway.
 * It can be set in the application's configuration file (e.g., application.yml or application-prod.yml).
 *
 * The `GatewayServices` data class represents a list of services that the gateway will route to, each defined by
 * an `id`, a list of `baseDomains` that it should match, and a `targetUri` to which requests should be forwarded.
 * `protocol` is `http` or `mcp`. `http` proxies `targetUri`. `mcp` calls the configured MCP server.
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
    val protocol: String = "http",
  )
}
