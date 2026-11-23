package nl.itzitzo.auth.gateway.infra.inbound.filter

import com.sun.net.httpserver.HttpServer
import io.zonky.test.db.AutoConfigureEmbeddedDatabase
import nl.itzitzo.auth.gateway.AbstractIntegrationTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.testcontainers.junit.jupiter.Testcontainers
import reactor.test.StepVerifier
import java.net.InetSocketAddress

@ActiveProfiles("test")
@SpringBootTest(
  webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
  properties = [
    "security-jwt-token.privateKeyBase64=dGVzdC1wcml2YXRl",
    "security-jwt-token.publicKeyBase64=dGVzdC1wdWJsaWM=",
    "spring.ai.mcp.client.enabled=false",
  ],
)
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
    webTestClient
      .get()
      .uri("/api/test/routed-path")
      .header("Host", "services.dev.itzitzo.nl")
      .exchange()
      .expectStatus()
      .isOk
      .expectBody(String::class.java)
      .isEqualTo("Response from Mock Backend")
  }

  companion object {
    private val backend: HttpServer =
      HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/api/test/routed-path") { exchange ->
          val body = "Response from Mock Backend".toByteArray()
          exchange.sendResponseHeaders(200, body.size.toLong())
          exchange.responseBody.use { it.write(body) }
        }
        start()
      }

    @DynamicPropertySource
    @JvmStatic
    fun gatewayProperties(registry: DynamicPropertyRegistry) {
      registry.add("gateway.services[0].id") { "itzitzo" }
      registry.add("gateway.services[0].protocol") { "http" }
      registry.add("gateway.services[0].target-uri") { "http://127.0.0.1:${backend.address.port}" }
      registry.add("gateway.services[0].base-domains[0]") { "services.dev.itzitzo.nl" }
      registry.add("gateway.services[0].base-domains[1]") { "services.dev.itzitzo.nl:8080" }
    }
  }
}
