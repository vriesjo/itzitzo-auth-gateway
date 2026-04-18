package nl.itzitzo.auth.gateway.exception

import org.springframework.http.HttpStatus

// Custom runtime exception class that includes an HTTP status and an optional error code.
class CustomException(
  message: String,
  val status: HttpStatus = HttpStatus.INTERNAL_SERVER_ERROR,
  val code: String? = null,
) : RuntimeException(message)

