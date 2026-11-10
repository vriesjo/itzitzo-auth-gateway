package nl.itzitzo.auth.gateway.adapter.inbound.api

import io.zonky.test.db.AutoConfigureEmbeddedDatabase
import nl.itzitzo.auth.gateway.AuthRequest
import nl.itzitzo.auth.gateway.adapter.inbound.encodeBase64
import org.junit.jupiter.api.Disabled
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.MediaType
import org.springframework.test.context.jdbc.Sql
import org.springframework.test.web.reactive.server.WebTestClient

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@AutoConfigureEmbeddedDatabase
@Sql(scripts = ["/test-data.sql"])
@Disabled
class UserFlowIntegrationTest {
  private val statusPath = "$.httpStatus"
  private val authPath = "$.sessionDetails.authenticated"
  private val userIdPath = "$.sessionDetails.userId"

  @Autowired
  lateinit var webTestClient: WebTestClient

  @Test
  fun `when login and UserNotFound then 401 with some details`() {
    val request = AuthRequest("john_doe@company.io", encodeBase64("incorrect_password"))

    webTestClient
      .post()
      .uri("/gateway/login")
      .contentType(MediaType.APPLICATION_JSON)
      .bodyValue(request)
      .exchange()
      .expectStatus()
      .isUnauthorized
      .expectBody()
      .jsonPath(statusPath)
      .isEqualTo(401)
      .jsonPath(authPath)
      .isEqualTo(false)
      .jsonPath(userIdPath)
      .isEqualTo("-1")
  }

  @Test
  fun `when login and UserPasswordInvalid then 401 with some details`() {
    val request = AuthRequest("admin", "123")

    webTestClient
      .post()
      .uri("/gateway/login")
      .contentType(MediaType.APPLICATION_JSON)
      .bodyValue(request)
      .exchange()
      .expectStatus()
      .isUnauthorized
      .expectBody()
      .jsonPath(statusPath)
      .isEqualTo(401)
      .jsonPath(authPath)
      .isEqualTo(false)
      .jsonPath(userIdPath)
      .isEqualTo("-1")
  }

  @Test
  fun `when login and UserFound then 200 with some details`() {
    val request = AuthRequest("john_doe@company.io", encodeBase64("123"))

    webTestClient
      .post()
      .uri("/gateway/login")
      .contentType(MediaType.APPLICATION_JSON)
      .bodyValue(request)
      .exchange()
      .expectStatus()
      .is2xxSuccessful()
      .expectBody()
      .jsonPath(statusPath)
      .isEqualTo(200)
      .jsonPath(authPath)
      .isEqualTo(true)
      .jsonPath(userIdPath)
      .isEqualTo("1")
      .jsonPath("$.sessionDetails.accessToken")
      .isNotEmpty()
      .jsonPath("$.sessionDetails.csrfToken")
      .isNotEmpty()
      .jsonPath("$.sessionDetails.sessionCookieExpiresAt")
      .isNotEmpty()
  }
}
