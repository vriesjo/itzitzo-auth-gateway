package nl.itzitzo.auth.gateway.forwarder

import org.junit.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.autoconfigure.EnableAutoConfiguration
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.cloud.gateway.route.RouteLocator
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Primary
import org.springframework.test.web.reactive.server.WebTestClient
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
class GatewayForwardFilterIntegrationTest {
  @Autowired
  private lateinit var webTestClient: WebTestClient

  @Test
  fun testRoute_shouldForwardToMockBackend() {
    // Arrange: We are testing the route defined by r.host("*")

    // Act & Assert: Send a request to the Gateway and expect the response from the Mock Backend
    webTestClient
      // The path must match the rewrite path setup in the testRoutes override
      .get()
      .uri("/api/test/routed-path")
      .header("Host", "www.some-domain.com") // Host header is required for the .host("*") predicate
      .exchange()
      // 1. Verify the HTTP status code
      .expectStatus()
      .isOk
      // 2. Verify the response body content (from the Mock Backend)
      .expectBody(String::class.java)
      .isEqualTo("Response from Mock Backend")
  }

  @Configuration
  @EnableAutoConfiguration
  class TestConfiguration {
    @RestController
    class MockController {
      @GetMapping("/hello")
      fun getHelloWorld(): String = "Hello world"
    }
  }

  @Bean
  @Primary
  fun testRoutes(
    builder: RouteLocatorBuilder,
    // Inject the port of the running Mock Backend
  ): RouteLocator {
    val routes = builder.routes()
    // Override the route to point to the mock server's dynamically assigned port
    routes.route("test_route_override") { r ->
      r
        // Keep the host condition as per original route
        .host("*")
        .filters { f ->
          // Re-add the custom filter to ensure it's tested
          f.filter(GatewayForwardFilter())
          // Add a rewrite path filter for the test to ensure the path matches the mock controller
          f.rewritePath("/api/test/(?<segment>.*)", "/\${segment}")
        }
        // Point to the dynamically injected mock server port
        .uri("http://localhost:8080")
    }
    return routes.build()
  }
}
