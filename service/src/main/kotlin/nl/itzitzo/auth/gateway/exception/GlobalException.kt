package nl.itzitzo.auth.gateway.exception

import org.springframework.http.HttpStatus

class CustomException(
  message: String,
  val status: HttpStatus = HttpStatus.INTERNAL_SERVER_ERROR,
  val code: String? = null,
) : RuntimeException(message)

class FunctionalException(
  message: String,
  val status: HttpStatus = HttpStatus.BAD_REQUEST,
  val code: String? = null,
) : RuntimeException(message)
