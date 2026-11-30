package nl.itzitzo.auth.gateway.adapter.inbound.router

import io.modelcontextprotocol.client.McpSyncClient
import nl.itzitzo.auth.gateway.adapter.inbound.filter.GatewayMcpToolFilter
import nl.itzitzo.auth.gateway.domain.provider.JwtTokenProvider
import nl.itzitzo.auth.gateway.infra.inbound.filter.GatewayForwardFilter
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
 * `GatewayServiceFilter` continues the chain. An `http` service proxies `targetUri`.
 * An `mcp` service then runs `McpToolCallFilter` and does not proxy `targetUri`.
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
    jwtTokenProvider: JwtTokenProvider,
  ): RouteLocator {
    val routes = builder.routes()
    gatewayServices.services.forEach { service ->
      routes.route { r ->
        val route = r.host(*service.baseDomains.toTypedArray())
        when (service.protocol.lowercase()) {
          // For HTTP protocol, we simply forward the request to the target URI.
          HTTP -> {
            route
              .filters { filters ->
                filters.serviceFilters(
                  GatewayForwardFilter(HTTP, jwtTokenProvider),
                )
              }.uri(service.targetUri)
          }

          MCP -> {
            // For MCP protocol, we use a special URI that indicates the request should be handled by the MCP tool filter.
            route
              .filters { filters ->
                filters.serviceFilters(
                  GatewayForwardFilter(MCP, jwtTokenProvider),
                  GatewayMcpToolFilter(requireMcpClient(service.id, mcpSyncClients)),
                )
              }.uri(MCP_ROUTE_URI)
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

  // Retrieves the single MCP client for the given service ID. If there is not exactly one MCP client, an error is thrown.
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

  // Applies the provided filters to the GatewayFilterSpec and ensures that certain response headers are deduplicated.
  private fun GatewayFilterSpec.serviceFilters(vararg filters: GatewayFilter): GatewayFilterSpec =
    filters
      .fold(this) { spec, filter -> spec.filter(filter) }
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
