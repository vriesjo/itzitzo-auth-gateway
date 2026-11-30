package nl.itzitzo.auth.gateway.infra.inbound.gateway

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.mockk.mockk
import io.modelcontextprotocol.client.McpSyncClient
import nl.itzitzo.auth.gateway.adapter.inbound.filter.GatewayMcpToolFilter
import nl.itzitzo.auth.gateway.adapter.inbound.router.GatewayConfig
import nl.itzitzo.auth.gateway.adapter.inbound.router.GatewayRoutes
import nl.itzitzo.auth.gateway.domain.provider.JwtTokenProvider
import nl.itzitzo.auth.gateway.infra.inbound.filter.GatewayForwardFilter
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.ObjectProvider
import org.springframework.cloud.gateway.filter.OrderedGatewayFilter
import org.springframework.cloud.gateway.filter.factory.DedupeResponseHeaderGatewayFilterFactory
import org.springframework.cloud.gateway.handler.predicate.HostRoutePredicateFactory
import org.springframework.cloud.gateway.route.Route
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder
import org.springframework.context.annotation.AnnotationConfigApplicationContext
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpHeaders
import org.springframework.mock.http.server.reactive.MockServerHttpRequest
import org.springframework.mock.web.server.MockServerWebExchange
import reactor.core.publisher.Mono
import java.net.URI
import java.util.stream.Stream

class GatewayRoutesTest {
  @Test
  fun `builds one route per service and matches each configured host`() {
    val routes =
      routesFor(
        service("jobs", listOf("jobs.example", "jobs.example:8080"), "https://jobs.internal"),
        service("other", listOf("other.example"), "https://other.internal"),
      )

    routes.shouldHaveSize(2)
    val jobs = routes.first { it.targets("https://jobs.internal") }
    val other = routes.first { it.targets("https://other.internal") }

    jobs.matches("http://jobs.example/api") shouldBe true
    jobs.matches("http://jobs.example:8080/api") shouldBe true
    jobs.matches("http://other.example/api") shouldBe false
    other.matches("http://other.example/api") shouldBe true
    jobs.filters.count { it.unwrap() is GatewayForwardFilter } shouldBe 1
    other.filters.count { it.unwrap() is GatewayForwardFilter } shouldBe 1
    (jobs.filters.first { it.unwrap() is GatewayForwardFilter }.unwrap() as GatewayForwardFilter).protocol shouldBe "http"
  }

  @Test
  fun `builds no routes when the service list is empty`() {
    routesFor().shouldHaveSize(0)
  }

  @Test
  fun `mcp protocol calls the tool and does not proxy the target`() {
    val routes =
      routesFor(
        GatewayConfig.GatewayServiceConfig(
          id = "itzitzo",
          baseDomains = listOf("services.acc.itzitzo.nl"),
          targetUri = "http://127.0.0.1:9090",
          protocol = "mcp",
        ),
        clients = listOf(mockk(relaxed = true)),
      )

    routes.shouldHaveSize(1)
    routes.single().uri.toString() shouldBe "no://op"
    val filters = routes.single().filters.map { it.unwrap() }
    (filters.first { it is GatewayForwardFilter } as GatewayForwardFilter).protocol shouldBe "mcp"
    filters.count { it is GatewayMcpToolFilter } shouldBe 1
    routes.single().matches("http://services.acc.itzitzo.nl/allocation_and_stock_projection") shouldBe true
  }

  @Test
  fun `mcp protocol fails when the client list is not exactly one`() {
    val exception =
      shouldThrow<IllegalStateException> {
        routesFor(
          GatewayConfig.GatewayServiceConfig(
            id = "itzitzo",
            baseDomains = listOf("services.acc.itzitzo.nl"),
            targetUri = "http://127.0.0.1:9090",
            protocol = "mcp",
          ),
        )
      }

    exception.message shouldBe "MCP route 'itzitzo' requires exactly one McpSyncClient, found 0"
  }

  private fun routesFor(
    vararg services: GatewayConfig.GatewayServiceConfig,
    clients: List<McpSyncClient> = emptyList(),
  ): List<Route> {
    val context = AnnotationConfigApplicationContext(RouteBuilderConfiguration::class.java)
    return try {
      GatewayRoutes(GatewayConfig.GatewayServices(services.toList()))
        .routes(RouteLocatorBuilder(context), clientsProvider(clients), mockk<JwtTokenProvider>(relaxed = true))
        .routes
        .collectList()
        .block()!!
    } finally {
      context.close()
    }
  }

  private fun clientsProvider(clients: List<McpSyncClient>): ObjectProvider<List<McpSyncClient>> =
    object : ObjectProvider<List<McpSyncClient>> {
      override fun getObject(): List<McpSyncClient> = clients

      override fun getObject(vararg args: Any?): List<McpSyncClient> = clients

      override fun getIfAvailable(): List<McpSyncClient> = clients

      override fun getIfUnique(): List<McpSyncClient> = clients

      override fun iterator(): MutableIterator<List<McpSyncClient>> = mutableListOf(clients).iterator()

      override fun stream(): Stream<List<McpSyncClient>> = Stream.of(clients)
    }

  private fun service(
    id: String,
    hosts: List<String>,
    targetUri: String,
  ) = GatewayConfig.GatewayServiceConfig(id = id, baseDomains = hosts, targetUri = targetUri)

  private fun Route.targets(target: String): Boolean {
    val expected = URI.create(target)
    return uri.scheme == expected.scheme && uri.host == expected.host
  }

  private fun Route.matches(url: String): Boolean {
    val uri = URI.create(url)
    val host = if (uri.port == -1) uri.host else "${uri.host}:${uri.port}"
    val exchange =
      MockServerWebExchange.from(
        MockServerHttpRequest
          .get(url)
          .header(HttpHeaders.HOST, host)
          .build(),
      )
    return Mono.from(predicate.apply(exchange)).block() == true
  }

  private fun org.springframework.cloud.gateway.filter.GatewayFilter.unwrap() = if (this is OrderedGatewayFilter) delegate else this

  @Configuration
  class RouteBuilderConfiguration {
    @Bean
    fun hostRoutePredicateFactory(): HostRoutePredicateFactory = HostRoutePredicateFactory()

    @Bean
    fun dedupeResponseHeaderGatewayFilterFactory(): DedupeResponseHeaderGatewayFilterFactory = DedupeResponseHeaderGatewayFilterFactory()
  }
}
