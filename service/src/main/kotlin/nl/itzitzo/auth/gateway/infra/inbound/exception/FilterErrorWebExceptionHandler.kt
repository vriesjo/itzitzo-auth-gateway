package nl.itzitzo.auth.gateway.adapter.inbound.api

import com.fasterxml.jackson.databind.ObjectMapper
import nl.itzitzo.auth.gateway.ErrorResponse
import nl.itzitzo.auth.gateway.domain.AuthGatewayException.InvalidSessionException
import nl.itzitzo.auth.gateway.domain.AuthGatewayException.NotNullException
import org.slf4j.LoggerFactory
import org.springframework.core.annotation.Order
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.stereotype.Component
import org.springframework.web.server.ResponseStatusException
import org.springframework.web.server.ServerWebExchange
import org.springframework.web.server.WebExceptionHandler
import reactor.core.publisher.Mono

/**
 * Handles exceptions that leave a WebFilter. [WebFluxGlobalExceptionHandler] only sees
 * exceptions thrown while the dispatcher is calling a controller.
 */
@Component
@Order(-2)
class FilterErrorWebExceptionHandler(
  private val objectMapper: ObjectMapper,
) : WebExceptionHandler {
  private val log = LoggerFactory.getLogger(javaClass)

  override fun handle(
    exchange: ServerWebExchange,
    ex: Throwable,
  ): Mono<Void> {
    if (exchange.response.isCommitted) {
      return Mono.error(ex)
    }
    val status = statusFor(ex) ?: return Mono.error(ex)
    if (status.is5xxServerError) {
      log.error("Request failed: {}", ex.message)
    }
    exchange.response.statusCode = status
    exchange.response.headers.contentType = MediaType.APPLICATION_JSON
    val body =
      ErrorResponse(
        httpStatus = status.value(),
        error = status.reasonPhrase,
        message = status.reasonPhrase,
        path = exchange.request.uri.path,
      )
    val bytes = objectMapper.writeValueAsBytes(body)
    val buffer = exchange.response.bufferFactory().wrap(bytes)
    return exchange.response.writeWith(Mono.just(buffer))
  }

  private fun statusFor(ex: Throwable): HttpStatus? =
    when (ex) {
      is ResponseStatusException -> {
        HttpStatus.resolve(ex.statusCode.value()) ?: HttpStatus.INTERNAL_SERVER_ERROR
      }

      is NotNullException, is InvalidSessionException -> {
        log.warn("Session request rejected: {}", ex.message)
        HttpStatus.UNAUTHORIZED
      }

      else -> {
        null
      }
    }
}
