package nl.itzitzo.auth.gateway.adapter.inbound.filter

import io.zonky.test.db.AutoConfigureEmbeddedDatabase
import nl.itzitzo.auth.gateway.AbstractIntegrationTest
import nl.itzitzo.auth.gateway.config.TestConfiguration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.context.ActiveProfiles
import org.testcontainers.junit.jupiter.Testcontainers
import reactor.test.StepVerifier

@ActiveProfiles("test")
@SpringBootTest(classes = [TestConfiguration::class], webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@AutoConfigureEmbeddedDatabase
@Testcontainers
class GatewayForwardFilterIntegrationTest : AbstractIntegrationTest() {
  @Test
  fun `test if zonky embedded postgres db is running`() {
    dataSource.connection.use { conn ->
      conn.createStatement().use { stmt ->
        stmt.executeQuery("SELECT 1").use { rs ->
          rs.next()
          val value = rs.getInt(1)
          assertEquals(1, value, "SELECT 1 should return 1 - embedded Postgres not available")
        }
      }
    }
  }

  @Test
  fun `test if redis container is running`() {
    val setter = reactiveRedisTemplate.opsForValue().set("user:123", "John Doe", java.time.Duration.ofMinutes(5))

    StepVerifier
      .create(setter)
      .expectNext(true)
      .verifyComplete()

    val result = reactiveRedisTemplate.opsForValue().get("user:123")

    StepVerifier
      .create(result)
      .expectNext("John Doe")
      .verifyComplete()
  }

  @Test
  fun `should forward request to the backend service and get the mocked response`() {
    // Arrange: We are testing the route defined by r.host("*")
    // Act & Assert: Send a request to the Gateway and expect the response from the Mock Backend
    webTestClient
      // The path must match the rewrite path setup in the testRoutes override
      .get()
      .uri("/api/test/routed-path")
      .header("Host", "services.dev.itzitzo.nl") // Host header is required for the .host("*") predicate
      .exchange()
      .expectStatus()
      .isOk
      .expectBody(String::class.java)
      .isEqualTo("Response from Mock Backend")
  }
}
