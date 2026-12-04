package nl.itzitzo.auth.gateway.adapter.inbound.api

import jakarta.validation.ConstraintViolation
import jakarta.validation.ConstraintViolationException
import nl.itzitzo.auth.gateway.ErrorResponse
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.validation.FieldError
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.bind.support.WebExchangeBindException
import org.springframework.web.server.ResponseStatusException
import org.springframework.web.server.ServerWebExchange
import org.springframework.web.server.ServerWebInputException
import reactor.core.publisher.Mono

/**
 * Global exception handler for WebFlux applications
 * Catches various exceptions and returns structured error responses.
 */
@RestControllerAdvice
class WebFluxGlobalExceptionHandler {
  private val log = LoggerFactory.getLogger(javaClass)

  @ExceptionHandler(WebFluxGlobalException::class)
  fun handleTechnicalException(
    ex: WebFluxGlobalException,
    exchange: ServerWebExchange,
  ): Mono<ResponseEntity<ErrorResponse>> {
    log.info("Handle CustomException: {}", ex.message, ex)
    val body =
      ErrorResponse(
        httpStatus = ex.status.value(),
        error = ex.status.reasonPhrase,
        message = ex.message,
        path = exchange.request.uri.path,
        code = ex.code,
      )
    return Mono.just(ResponseEntity.status(ex.status).body(body))
  }

  @ExceptionHandler(WebExchangeBindException::class)
  fun handleWebExchangeBindException(
    ex: WebExchangeBindException,
    exchange: ServerWebExchange,
  ): Mono<ResponseEntity<ErrorResponse>> {
    log.warn("WebExchange binding/validation failed: {}", ex.message)
    val fieldErrors: Map<String, String> =
      ex.bindingResult.fieldErrors
        .groupBy(FieldError::getField)
        .mapValues { (_, errors) ->
          errors.joinToString("; ") { it.defaultMessage ?: "" }
        }

    // Build a concise message: if there's only one field error return that message, otherwise join them.
    val conciseMessage =
      when (fieldErrors.size) {
        0 -> "Validation failed"
        1 -> fieldErrors.values.first()
        else -> fieldErrors.entries.joinToString("; ") { "${it.key}: ${it.value}" }
      }

    val body =
      ErrorResponse(
        httpStatus = HttpStatus.BAD_REQUEST.value(),
        path = exchange.request.uri.path,
        error = HttpStatus.BAD_REQUEST.reasonPhrase,
        message = conciseMessage,
        details = mapOf("fieldErrors" to fieldErrors),
      )
    return Mono.just(ResponseEntity.badRequest().body(body))
  }

  @ExceptionHandler(ConstraintViolationException::class)
  fun handleConstraintViolation(
    ex: ConstraintViolationException,
    exchange: ServerWebExchange,
  ): Mono<ResponseEntity<ErrorResponse>> {
    log.warn("Constraint violations: {}", ex.message)
    val violations: Map<String, String> =
      ex.constraintViolations.associate { v: ConstraintViolation<*> ->
        val key = v.propertyPath?.toString() ?: v.rootBeanClass.simpleName
        key to v.message
      }

    val conciseMessage =
      when (violations.size) {
        0 -> "Constraint violations"
        1 -> violations.values.first()
        else -> violations.entries.joinToString("; ") { "${it.key}: ${it.value}" }
      }

    val body =
      ErrorResponse(
        httpStatus = HttpStatus.BAD_REQUEST.value(),
        error = HttpStatus.BAD_REQUEST.reasonPhrase,
        message = conciseMessage,
        path = exchange.request.uri.path,
        details = mapOf("violations" to violations),
      )
    return Mono.just(ResponseEntity.badRequest().body(body))
  }

  @ExceptionHandler(ServerWebInputException::class)
  fun handleServerWebInputException(
    ex: ServerWebInputException,
    exchange: ServerWebExchange,
  ): Mono<ResponseEntity<ErrorResponse>> {
    log.warn("Malformed request: {}", ex.message)
    val body =
      ErrorResponse(
        httpStatus = HttpStatus.BAD_REQUEST.value(),
        error = HttpStatus.BAD_REQUEST.reasonPhrase,
        message = "Malformed request body",
        path = exchange.request.uri.path,
      )
    return Mono.just(ResponseEntity.badRequest().body(body))
  }

  @ExceptionHandler(ResponseStatusException::class)
  fun handleResponseStatus(
    ex: ResponseStatusException,
    exchange: ServerWebExchange,
  ): Mono<ResponseEntity<ErrorResponse>> {
    val status = HttpStatus.resolve(ex.statusCode.value()) ?: HttpStatus.INTERNAL_SERVER_ERROR
    if (status.is5xxServerError) {
      log.error("Request failed: {}", ex.message)
    }
    val body =
      ErrorResponse(
        httpStatus = status.value(),
        error = status.reasonPhrase,
        message = status.reasonPhrase,
        path = exchange.request.uri.path,
      )
    return Mono.just(ResponseEntity.status(status).body(body))
  }

  @ExceptionHandler(RuntimeException::class)
  fun handleAll(
    ex: RuntimeException,
    exchange: ServerWebExchange,
  ): Mono<ResponseEntity<ErrorResponse>> {
    log.error("Unhandled exception: {}", ex.message, ex)
    val body =
      ErrorResponse(
        httpStatus = HttpStatus.INTERNAL_SERVER_ERROR.value(),
        error = HttpStatus.INTERNAL_SERVER_ERROR.reasonPhrase,
        message = "An unexpected error occurred",
        path = exchange.request.uri.path,
      )
    return Mono.just(ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(body))
  }
}

class WebFluxGlobalException(
  message: String,
  val status: HttpStatus = HttpStatus.INTERNAL_SERVER_ERROR,
  val code: String? = null,
) : RuntimeException(message)
