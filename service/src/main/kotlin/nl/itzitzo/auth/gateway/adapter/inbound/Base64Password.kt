package nl.itzitzo.auth.gateway.adapter.inbound

import nl.itzitzo.auth.gateway.adapter.inbound.api.CustomException
import org.springframework.http.HttpStatus
import java.util.Base64

fun encodeBase64(input: String): String = Base64.getEncoder().encodeToString(input.toByteArray())

fun decodeBase64(input: String): String {
  try {
    return String(Base64.getDecoder().decode(input))
  } catch (_: Exception) {
    throw CustomException("decode Base64 issue, most likely invalid input", HttpStatus.BAD_REQUEST)
  }
}
