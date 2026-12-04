package nl.itzitzo.auth.gateway.infra.inbound.exception

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.SerializationFeature
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule
import com.fasterxml.jackson.module.kotlin.KotlinModule
import com.fasterxml.jackson.module.kotlin.readValue
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import nl.itzitzo.auth.gateway.ErrorResponse
import nl.itzitzo.auth.gateway.adapter.inbound.api.FilterErrorWebExceptionHandler
import nl.itzitzo.auth.gateway.domain.AuthGatewayException.InvalidSessionException
import nl.itzitzo.auth.gateway.domain.AuthGatewayException.NotNullException
import org.junit.jupiter.api.Test
import org.springframework.http.HttpStatus
import org.springframework.mock.http.server.reactive.MockServerHttpRequest
import org.springframework.mock.web.server.MockServerWebExchange
import org.springframework.web.server.ResponseStatusException
import reactor.test.StepVerifier

class FilterErrorWebExceptionHandlerTest {
  private val objectMapper =
    ObjectMapper()
      .registerModule(JavaTimeModule())
      .registerModule(KotlinModule.Builder().build())
      .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
  private val handler = FilterErrorWebExceptionHandler(objectMapper)

  @Test
  fun `a session without a user id is HTTP 401 and hides the session id`() {
    val exchange = exchange("/gateway/session/public-key")
    val message = "User ID not found in session details for sessionId: cookie-session:604fabe9"

    StepVerifier.create(handler.handle(exchange, NotNullException(message))).verifyComplete()

    val body = body(exchange)
    exchange.response.statusCode shouldBe HttpStatus.UNAUTHORIZED
    body.httpStatus shouldBe 401
    body.error shouldBe "Unauthorized"
    body.message shouldBe "Unauthorized"
    body.path shouldBe "/gateway/session/public-key"
    body.message.shouldNotContain("604fabe9")
  }

  @Test
  fun `an invalid session is HTTP 401`() {
    val exchange = exchange("/gateway/login")

    StepVerifier
      .create(handler.handle(exchange, InvalidSessionException("Session not found for sessionId: cookie-session:abc")))
      .verifyComplete()

    exchange.response.statusCode shouldBe HttpStatus.UNAUTHORIZED
    body(exchange).message shouldBe "Unauthorized"
  }

  @Test
  fun `a response status keeps its status`() {
    val exchange = exchange("/missing")

    StepVerifier.create(handler.handle(exchange, ResponseStatusException(HttpStatus.NOT_FOUND))).verifyComplete()

    exchange.response.statusCode shouldBe HttpStatus.NOT_FOUND
    body(exchange).httpStatus shouldBe 404
    body(exchange).message shouldBe "Not Found"
  }

  @Test
  fun `an unknown exception is left for the next handler`() {
    val exchange = exchange("/gateway/login")

    StepVerifier
      .create(handler.handle(exchange, IllegalStateException("database down")))
      .expectError(IllegalStateException::class.java)
      .verify()
  }

  @Test
  fun `a committed response is left for the next handler`() {
    val exchange = exchange("/gateway/login")
    exchange.response.setComplete().block()

    StepVerifier
      .create(handler.handle(exchange, NotNullException("User ID not found")))
      .expectError(NotNullException::class.java)
      .verify()
  }

  private fun exchange(path: String): MockServerWebExchange = MockServerWebExchange.from(MockServerHttpRequest.get(path).build())

  private fun body(exchange: MockServerWebExchange): ErrorResponse {
    val json = exchange.response.bodyAsString.block()!!
    return objectMapper.readValue(json)
  }
}
