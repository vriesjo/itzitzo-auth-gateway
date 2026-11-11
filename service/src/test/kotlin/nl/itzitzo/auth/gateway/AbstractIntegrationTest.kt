package nl.itzitzo.auth.gateway

import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.data.redis.core.ReactiveRedisTemplate
import org.springframework.test.web.reactive.server.WebTestClient
import org.testcontainers.containers.GenericContainer
import org.testcontainers.junit.jupiter.Container
import javax.sql.DataSource

abstract class AbstractIntegrationTest {
  @LocalServerPort
  private var port: Int = 0

  @Autowired
  protected lateinit var reactiveRedisTemplate: ReactiveRedisTemplate<String, String>

  @Autowired
  protected lateinit var dataSource: DataSource

  @Autowired
  protected lateinit var webTestClient: WebTestClient

  companion object {
    @Container
    @ServiceConnection
    val redis = GenericContainer("redis:7-alpine").withExposedPorts(6380)

    // This ensures the container stays alive until the JVM stops
    init {
      redis.start()
    }
  }
}
