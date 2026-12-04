package nl.itzitzo.auth.gateway.infra.inbound.security

import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.string.shouldStartWith
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.AnnotationConfigApplicationContext
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Import
import org.springframework.core.env.MapPropertySource
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.test.web.reactive.server.WebTestClient
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.reactive.config.EnableWebFlux
import java.util.Base64

class PublicKeyBasicSecurityTest {
  private lateinit var context: AnnotationConfigApplicationContext
  private lateinit var client: WebTestClient

  @BeforeEach
  fun setUp() {
    context = AnnotationConfigApplicationContext()
    context.environment.propertySources.addFirst(
      MapPropertySource(
        "public-key-basic-test",
        mapOf(
          "public-key-basic.username" to "key-user",
          "public-key-basic.password" to "key-pass",
        ),
      ),
    )
    context.register(PublicKeySecuritySlice::class.java)
    context.refresh()
    client = WebTestClient.bindToApplicationContext(context).build()
  }

  @AfterEach
  fun tearDown() {
    context.close()
  }

  @Test
  fun `valid basic credentials return the public key`() {
    client
      .get()
      .uri("/gateway/session/public-key")
      .headers { it.setBasicAuth("key-user", "key-pass") }
      .exchange()
      .expectStatus()
      .isOk
      .expectBody(String::class.java)
      .isEqualTo("-----BEGIN PUBLIC KEY-----\npem\n-----END PUBLIC KEY-----")
  }

  @Test
  fun `a missing header is 401 with an empty body`() {
    val result =
      client
        .get()
        .uri("/gateway/session/public-key")
        .exchange()
        .expectStatus()
        .isUnauthorized
        .expectHeader()
        .value(HttpHeaders.WWW_AUTHENTICATE) { header ->
          header.shouldStartWith("Basic")
          header.shouldNotContain("key-pass")
        }.expectBody()
        .isEmpty
  }

  @Test
  fun `a non-basic scheme is 401`() {
    client
      .get()
      .uri("/gateway/session/public-key")
      .header(HttpHeaders.AUTHORIZATION, "Bearer access-token")
      .exchange()
      .expectStatus()
      .isUnauthorized
      .expectBody()
      .isEmpty
  }

  @Test
  fun `a wrong password is 401`() {
    client
      .get()
      .uri("/gateway/session/public-key")
      .headers { it.setBasicAuth("key-user", "wrong-pass") }
      .exchange()
      .expectStatus()
      .isUnauthorized
      .expectBody()
      .isEmpty
  }

  @Test
  fun `basic credentials on another route are ignored`() {
    val encoded = Base64.getEncoder().encodeToString("wrong:wrong".toByteArray())
    client
      .get()
      .uri("/gateway/session/verify")
      .header(HttpHeaders.AUTHORIZATION, "Basic $encoded")
      .exchange()
      .expectStatus()
      .isOk
  }

  @Test
  fun `a post to the public-key path is not challenged`() {
    client
      .post()
      .uri("/gateway/session/public-key")
      .exchange()
      .expectStatus()
      .isEqualTo(HttpStatus.METHOD_NOT_ALLOWED)
  }
}

@Configuration
@EnableWebFlux
@EnableConfigurationProperties(PublicKeyBasicSettings::class)
@Import(PublicKeyBasicSecurityConfig::class, PublicKeyProbeController::class)
private class PublicKeySecuritySlice

@RestController
private class PublicKeyProbeController {
  @GetMapping("/gateway/session/public-key")
  fun publicKey(): String = "-----BEGIN PUBLIC KEY-----\npem\n-----END PUBLIC KEY-----"

  @GetMapping("/gateway/session/verify")
  fun verify(): ResponseEntity<Void> = ResponseEntity.ok().build()
}
