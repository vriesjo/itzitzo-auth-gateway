package nl.itzitzo.auth.gateway.infra.inbound.exception

import io.kotest.matchers.maps.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.mockk.every
import io.mockk.mockk
import jakarta.validation.ConstraintViolation
import jakarta.validation.ConstraintViolationException
import jakarta.validation.Path
import nl.itzitzo.auth.gateway.adapter.inbound.api.WebFluxGlobalException
import nl.itzitzo.auth.gateway.adapter.inbound.api.WebFluxGlobalExceptionHandler
import org.junit.jupiter.api.Test
import org.springframework.core.MethodParameter
import org.springframework.http.HttpStatus
import org.springframework.mock.http.server.reactive.MockServerHttpRequest
import org.springframework.mock.web.server.MockServerWebExchange
import org.springframework.validation.BeanPropertyBindingResult
import org.springframework.validation.FieldError
import org.springframework.web.bind.support.WebExchangeBindException
import org.springframework.web.server.ResponseStatusException
import org.springframework.web.server.ServerWebExchange
import org.springframework.web.server.ServerWebInputException

class WebFluxGlobalExceptionHandlerTest {
  private val handler = WebFluxGlobalExceptionHandler()
  private val exchange: ServerWebExchange =
    MockServerWebExchange.from(MockServerHttpRequest.get("/gateway/login").build())

  @Test
  fun `maps CustomException onto its status code and error body`() {
    val response =
      handler
        .handleTechnicalException(
          WebFluxGlobalException("decode Base64 issue, most likely invalid input", HttpStatus.BAD_REQUEST, "DECODE"),
          exchange,
        ).block()!!

    response.statusCode shouldBe HttpStatus.BAD_REQUEST
    response.body!!.httpStatus shouldBe 400
    response.body!!.error shouldBe "Bad Request"
    response.body!!.message shouldBe "decode Base64 issue, most likely invalid input"
    response.body!!.path shouldBe "/gateway/login"
    response.body!!.code shouldBe "DECODE"
  }

  @Test
  fun `maps one field error to HTTP 400`() {
    val body =
      handler
        .handleWebExchangeBindException(
          bindException(FieldError("auth", "email", "must not be blank")),
          exchange,
        ).block()!!
        .body!!

    body.httpStatus shouldBe 400
    body.error shouldBe "Bad Request"
    body.message shouldBe "must not be blank"
    body.path shouldBe "/gateway/login"
    body.details!! shouldContain ("fieldErrors" to mapOf("email" to "must not be blank"))
  }

  @Test
  fun `joins multiple field errors`() {
    val body =
      handler
        .handleWebExchangeBindException(
          bindException(
            FieldError("auth", "email", "must not be blank"),
            FieldError("auth", "password", "required"),
          ),
          exchange,
        ).block()!!
        .body!!

    body.message shouldBe "email: must not be blank; password: required"
    @Suppress("UNCHECKED_CAST")
    val fieldErrors = body.details!!["fieldErrors"] as Map<String, String>
    fieldErrors shouldBe mapOf("email" to "must not be blank", "password" to "required")
  }

  @Test
  fun `uses a fallback message when binding produced no field errors`() {
    val body = handler.handleWebExchangeBindException(bindException(), exchange).block()!!.body!!

    body.message shouldBe "Validation failed"
  }

  @Test
  fun `maps one constraint violation to HTTP 400`() {
    val body = handler.handleConstraintViolation(violations("email" to "must not be blank"), exchange).block()!!.body!!

    body.httpStatus shouldBe 400
    body.message shouldBe "must not be blank"
    body.path shouldBe "/gateway/login"
    body.details!! shouldContain ("violations" to mapOf("email" to "must not be blank"))
  }

  @Test
  fun `includes every constraint violation in the message`() {
    val body =
      handler
        .handleConstraintViolation(
          violations("email" to "must not be blank", "password" to "required"),
          exchange,
        ).block()!!
        .body!!

    body.message!! shouldContain "email: must not be blank"
    body.message!! shouldContain "password: required"
  }

  @Test
  fun `uses the bean name when a constraint violation has no path`() {
    val violation = mockk<ConstraintViolation<Any>>()
    every { violation.propertyPath } returns null
    every { violation.message } returns "must not be blank"
    every { violation.rootBeanClass } returns (String::class.java as Class<Any>)

    val body =
      handler
        .handleConstraintViolation(ConstraintViolationException(setOf(violation)), exchange)
        .block()!!
        .body!!

    body.message shouldBe "must not be blank"
    body.details!! shouldContain ("violations" to mapOf("String" to "must not be blank"))
  }

  @Test
  fun `uses a fallback message when there are no constraint violations`() {
    val body = handler.handleConstraintViolation(ConstraintViolationException(emptySet()), exchange).block()!!.body!!

    body.message shouldBe "Constraint violations"
  }

  @Test
  fun `maps a malformed body to HTTP 400`() {
    val body = handler.handleServerWebInputException(ServerWebInputException("bad json"), exchange).block()!!.body!!

    body.httpStatus shouldBe 400
    body.error shouldBe "Bad Request"
    body.message shouldBe "Malformed request body"
    body.path shouldBe "/gateway/login"
  }

  @Test
  fun `keeps a missing handler at HTTP 404`() {
    val body =
      handler
        .handleResponseStatus(ResponseStatusException(HttpStatus.NOT_FOUND), exchange)
        .block()!!
        .body!!

    body.httpStatus shouldBe 404
    body.error shouldBe "Not Found"
    body.message shouldBe "Not Found"
    body.path shouldBe "/gateway/login"
  }

  @Test
  fun `maps an unexpected exception to HTTP 500`() {
    val body = handler.handleAll(IllegalStateException("database down"), exchange).block()!!.body!!

    body.httpStatus shouldBe 500
    body.error shouldBe "Internal Server Error"
    body.message shouldBe "An unexpected error occurred"
    body.path shouldBe "/gateway/login"
  }

  private fun bindException(vararg fieldErrors: FieldError): WebExchangeBindException {
    val method = Sample::class.java.getDeclaredMethod("accept", String::class.java)
    val binding = BeanPropertyBindingResult("body", "body")
    fieldErrors.forEach(binding::addError)
    return WebExchangeBindException(MethodParameter(method, 0), binding)
  }

  private fun violations(vararg entries: Pair<String, String>): ConstraintViolationException {
    val violations =
      entries
        .map { (path, message) ->
          val violation = mockk<ConstraintViolation<Any>>()
          val propertyPath = mockk<Path>()
          every { propertyPath.toString() } returns path
          every { violation.propertyPath } returns propertyPath
          every { violation.message } returns message
          every { violation.rootBeanClass } returns (Sample::class.java as Class<Any>)
          violation
        }.toSet()
    return ConstraintViolationException(violations)
  }

  class Sample {
    @Suppress("UNUSED_PARAMETER")
    fun accept(body: String) = Unit
  }
}
