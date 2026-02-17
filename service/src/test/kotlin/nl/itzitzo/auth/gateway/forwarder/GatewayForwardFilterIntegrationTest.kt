package nl.itzitzo.auth.gateway.forwarder

import io.zonky.test.db.AutoConfigureEmbeddedDatabase
import nl.itzitzo.auth.gateway.config.TestConfiguration
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.reactive.server.WebTestClient

@ActiveProfiles("test")
@SpringBootTest(classes = [TestConfiguration::class], webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@AutoConfigureEmbeddedDatabase
class GatewayForwardFilterIntegrationTest {
  @LocalServerPort
  private var port: Int = 0

  @Autowired
  private lateinit var webTestClient: WebTestClient

  @Test
  fun `should forward request to the backend service and get the mocked response`() {
    // Arrange: We are testing the route defined by r.host("*")
    // Act & Assert: Send a request to the Gateway and expect the response from the Mock Backend
    webTestClient
      // The path must match the rewrite path setup in the testRoutes override
      .get()
      .uri("/api/test/routed-path")
      .header("Host", "http://test-domain.com") // Host header is required for the .host("*") predicate
      .exchange()
      .expectStatus()
      .isOk
      .expectBody(String::class.java)
      .isEqualTo("Response from Mock Backend")
  }
}
